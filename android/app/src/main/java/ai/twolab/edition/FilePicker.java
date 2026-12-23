package ai.twolab.edition;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.webkit.WebChromeClient.FileChooserParams;

import java.util.ArrayList;
import java.util.List;

/** Translates between a page's file input and the system file picker. */
final class FilePicker {
    private FilePicker() { }

    /**
     * FileChooserParams.createIntent() turns accept=".opml,.xml,text/xml" into one broken MIME type.
     * The picker cannot filter by file extension either, so such an input gets every file.
     */
    static Intent intent(FileChooserParams params) {
        List<String> types = new ArrayList<>();
        boolean filterable = true;
        for (String accept : params.getAcceptTypes()) {
            for (String type : accept.split(",")) {
                String trimmed = type.trim();
                if (trimmed.isEmpty()) continue;
                types.add(trimmed);
                filterable &= trimmed.contains("/");
            }
        }
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(filterable && types.size() == 1 ? types.get(0) : "*/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE,
                        params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
        if (filterable && types.size() > 1) {
            intent.putExtra(Intent.EXTRA_MIME_TYPES, types.toArray(new String[0]));
        }
        return intent;
    }

    /** @return the chosen files, or null when the picker was cancelled */
    static Uri[] result(int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null) return null;
        ClipData clip = data.getClipData();
        if (clip != null && clip.getItemCount() > 0) {
            Uri[] files = new Uri[clip.getItemCount()];
            for (int i = 0; i < files.length; i++) files[i] = clip.getItemAt(i).getUri();
            return files;
        }
        return data.getData() == null ? null : new Uri[] {data.getData()};
    }
}
