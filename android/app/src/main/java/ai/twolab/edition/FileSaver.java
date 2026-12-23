package ai.twolab.edition;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.webkit.CookieManager;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Saves a file from the server, such as the OPML export. Android's DownloadManager is not used: it
 * repeats every header after a redirect, so a sign-in gateway in front of the server would be sent
 * the session cookie, and its login page would be saved under the file's name.
 */
final class FileSaver {
    private FileSaver() { }

    static void save(Activity activity, String url, String userAgent, String name) {
        Context app = activity.getApplicationContext();
        String cookie = CookieManager.getInstance().getCookie(url);
        new Thread(() -> {
            int result;
            try {
                fetch(app, url, userAgent, cookie, name);
                result = R.string.download_saved;
            } catch (IOException | RuntimeException e) {
                result = R.string.download_failed;
            }
            String text = app.getString(result, name);
            activity.runOnUiThread(() -> Toast.makeText(app, text, Toast.LENGTH_LONG).show());
        }).start();
    }

    private static void fetch(Context app, String url, String userAgent, String cookie, String name)
            throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15_000);
            connection.setReadTimeout(30_000);
            connection.setRequestProperty("User-Agent", userAgent);
            if (cookie != null) connection.setRequestProperty("Cookie", cookie);
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) throw new IOException("HTTP " + status);
            try (InputStream in = connection.getInputStream()) {
                write(app, in, name);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static void write(Context app, InputStream in, String name) throws IOException {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            // The shared folder needs a storage permission here; the app's own folder does not.
            File folder = app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            try (OutputStream out = new FileOutputStream(new File(folder, name))) {
                copy(in, out);
            }
            return;
        }
        ContentResolver resolver = app.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, name);
        // A type that Android does not pair with .opml would get a second extension added.
        values.put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream");
        values.put(MediaStore.Downloads.IS_PENDING, 1);
        Uri file = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (file == null) throw new IOException("No Downloads folder");
        try {
            try (OutputStream out = resolver.openOutputStream(file)) {
                copy(in, out);
            }
            values.clear();
            values.put(MediaStore.Downloads.IS_PENDING, 0);
            resolver.update(file, values, null, null);
        } catch (IOException | RuntimeException e) {
            resolver.delete(file, null, null);
            throw e;
        }
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[16 * 1024];
        for (int read = in.read(buffer); read >= 0; read = in.read(buffer)) out.write(buffer, 0, read);
    }
}
