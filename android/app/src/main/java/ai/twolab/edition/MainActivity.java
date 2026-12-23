package ai.twolab.edition;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * The one screen. Three layers in a frame: the page, a "connecting" cover, and the server prompt.
 * The prompt is laid over a running page and never replaces it, so closing it needs no reload.
 */
public final class MainActivity extends Activity implements EditionPage.Host, ServerPrompt.Listener {
    static final String ACTION_CHANGE_SERVER = "ai.twolab.edition.CHANGE_SERVER";

    /** The server that is opened on launch. Written only after Edition has started from it. */
    private static final String PREF_SERVER = "server_url";
    /** What the reader last submitted, working or not. Only ever used to fill in the prompt. */
    private static final String PREF_LAST_ADDRESS = "last_address";

    private static final String STATE_SERVER = "server";
    private static final String STATE_CHOSEN = "chosen";
    private static final String STATE_HAS_PAGE = "hasPage";
    private static final String STATE_PAGE = "page";
    private static final String STATE_PROMPT = "prompt";
    private static final String STATE_PROMPT_REQUESTED = "promptRequested";

    private static final int REQUEST_FILES = 1;

    private final Runnable readThemeColor = this::readThemeColor;
    private SharedPreferences prefs;
    private FrameLayout root;
    private View connecting;
    private ServerPrompt prompt;
    private EditionPage page;
    private String server;
    /** The reader typed this server and Edition has not started from it yet. */
    private boolean chosen;
    /** The reader asked for the prompt; otherwise it is there because a connection failed. */
    private boolean promptRequested;
    private int pageColor;
    /** What the native layers were built for. */
    private int densityDpi;
    private int nightMode;
    private ValueCallback<Uri[]> fileCallback;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getPreferences(MODE_PRIVATE);
        densityDpi = getResources().getConfiguration().densityDpi;
        nightMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        setContentView(R.layout.main);
        root = findViewById(R.id.root);
        SystemBars.install(getWindow(), root);
        inflatePanels();
        if (saved == null) {
            openFirstPage(getIntent());
        } else {
            restore(saved);
        }
        updateCover();
    }

    private void openFirstPage(Intent intent) {
        String debugUrl = debugUrl(intent);
        String address = debugUrl != null
                ? debugUrl : prefs.getString(PREF_SERVER, BuildConfig.DEFAULT_SERVER_URL);
        EditionUrls.Address parsed = EditionUrls.parseServer(address);
        if (parsed.problem == EditionUrls.Problem.NONE) {
            connect(parsed.url, false);
            if (ACTION_CHANGE_SERVER.equals(intent.getAction())) openPrompt(server, true);
        } else if (parsed.problem == EditionUrls.Problem.EMPTY) {
            openPrompt(prefs.getString(PREF_LAST_ADDRESS, ""), false);
        } else {
            openPrompt(address, false);
            prompt.setMessage(getText(ServerPrompt.problemText(parsed.problem)), null);
        }
    }

    /** Any app can start this activity, so an address in the intent counts in debug builds only. */
    private static String debugUrl(Intent intent) {
        return BuildConfig.DEBUG ? intent.getDataString() : null;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        EditionUrls.Address debug = EditionUrls.parseServer(debugUrl(intent));
        if (ACTION_CHANGE_SERVER.equals(intent.getAction())) {
            if (!prompt.isOpen()) openPrompt(server == null ? "" : server, true);
        } else if (debug.url != null) {
            connect(debug.url, false);
        }
    }

    // --- The page -------------------------------------------------------------------------------

    private void connect(String url, boolean chosenByReader) {
        server = url;
        chosen = chosenByReader;
        prompt.hide();
        addPage();
        page.load();
    }

    private void addPage() {
        closePage();
        page = new EditionPage(this, server, this);
        root.addView(page.view, 0, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void closePage() {
        if (page == null) return;
        finishFileChoice(null);
        page.close();
        page = null;
    }

    private boolean isPageUsable() {
        return page != null && page.isUsable();
    }

    @Override
    public void onPageLoading() {
        View content = connecting.findViewById(R.id.connecting_content);
        ((TextView) connecting.findViewById(R.id.connecting_text))
                .setText(getString(R.string.connecting, EditionUrls.host(server)));
        connecting.setVisibility(View.VISIBLE);
        // A cached page is there almost at once; do not flash a message for it.
        content.animate().cancel();
        content.setAlpha(0);
        content.animate().alpha(1).setStartDelay(400).setDuration(150);
        updateCover();
    }

    @Override
    public void onPageReady(boolean started) {
        if (started && chosen) {
            prefs.edit().putString(PREF_SERVER, server).apply();
            chosen = false;
        }
        connecting.setVisibility(View.GONE);
        if (prompt.isOpen()) {
            // It started after all. Leave the prompt alone if the reader is using it.
            if (promptRequested || prompt.isEdited()) {
                prompt.setMessage(null, null);
            } else {
                closePrompt();
            }
        }
        updateCover();
    }

    @Override
    public void onPageFailed(String message) {
        connecting.setVisibility(View.GONE);
        if (!page.isAlive()) closePage();
        if (!prompt.isOpen()) openPrompt(server, false);
        prompt.setMessage(message, server);
        updateCover();
    }

    @Override
    public void onPageReclaimed() {
        addPage();
        page.load();
    }

    @Override
    public void onPageColor(int color) {
        pageColor = color;
        updateCover();
    }

    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        // The tap may have been on Edition's own theme switch.
        readThemeColorSoon();
    }

    /** The page needs a moment to put its new theme on, and a busy phone needs longer. */
    private void readThemeColorSoon() {
        root.removeCallbacks(readThemeColor);
        for (int delay : new int[] {700, 2_500, 6_000}) root.postDelayed(readThemeColor, delay);
    }

    private void readThemeColor() {
        if (page != null) page.readThemeColor();
    }

    @Override
    public void openOutside(Uri target) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, target)
                    .addCategory(Intent.CATEGORY_BROWSABLE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.no_app_for_link, Toast.LENGTH_LONG).show();
        }
    }

    /** Only the server gets the session cookie; any other address is the browser's business. */
    @Override
    public void download(String url, String userAgent, String disposition, String mimeType) {
        if (!EditionUrls.sameOrigin(server, url)) {
            openOutside(Uri.parse(url));
            return;
        }
        String name = URLUtil.guessFileName(url, disposition, mimeType);
        DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url))
                .addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url))
                .addRequestHeader("User-Agent", userAgent)
                .setMimeType(mimeType)
                .setTitle(name)
                .setNotificationVisibility(
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        // Before Android 10 the shared folder needs a storage permission; the app's own does not.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
        } else {
            request.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, name);
        }
        getSystemService(DownloadManager.class).enqueue(request);
        Toast.makeText(this, getString(R.string.downloading, name), Toast.LENGTH_LONG).show();
    }

    // --- The prompt -----------------------------------------------------------------------------

    private void inflatePanels() {
        connecting = getLayoutInflater().inflate(R.layout.connecting, root, false);
        connecting.findViewById(R.id.connecting_change)
                .setOnClickListener(v -> openPrompt(server, true));
        root.addView(connecting);
        prompt = new ServerPrompt(this, root, this);
        root.addView(prompt.view);
    }

    private void openPrompt(String address, boolean requested) {
        promptRequested = requested;
        prompt.show(address.endsWith("/") ? address.substring(0, address.length() - 1) : address);
        updateCover();
    }

    private void closePrompt() {
        prompt.hide();
        page.view.requestFocus();
        updateCover();
    }

    @Override
    public void onAddress(String url) {
        prefs.edit().putString(PREF_LAST_ADDRESS, url).apply();
        connect(url, true);
    }

    @Override
    public void onOtherServer() {
        if (isPageUsable()) {
            closePrompt();
        } else {
            connect(savedServer(), false);
        }
    }

    private String savedServer() {
        return EditionUrls.parseServer(
                prefs.getString(PREF_SERVER, BuildConfig.DEFAULT_SERVER_URL)).url;
    }

    /** Brings everything that depends on which layer is on top into line. */
    private void updateCover() {
        boolean promptOpen = prompt.isOpen();
        boolean covered = promptOpen || connecting.getVisibility() == View.VISIBLE;
        if (page != null) hideFromAccessibility(page.view, covered);
        hideFromAccessibility(connecting, promptOpen);
        SystemBars.setColor(getWindow(), root,
                covered || pageColor == 0 ? getColor(R.color.paper) : pageColor);
        if (!promptOpen) return;
        String saved = savedServer();
        if (isPageUsable()) {
            prompt.setOther(getString(R.string.prompt_back_to, EditionUrls.host(server)));
        } else if (saved != null && !saved.equals(server)) {
            prompt.setOther(getString(R.string.prompt_use, EditionUrls.host(saved)));
        } else {
            prompt.setOther(null);
        }
    }

    private static void hideFromAccessibility(View view, boolean hidden) {
        view.setImportantForAccessibility(hidden
                ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    }

    /**
     * Predictive back is off in the manifest, so this runs on every Android version. Leaving keeps
     * the page alive in the background: the default would finish the activity on Android 11 and
     * older, and on later versions too unless it was opened from the home screen.
     */
    @Override
    @SuppressWarnings({"deprecation", "MissingSuperCall"})
    public void onBackPressed() {
        if (prompt.isOpen() && isPageUsable()) {
            closePrompt();
        } else if (!prompt.isOpen() && page != null && page.view.canGoBack()) {
            page.view.goBack();
        } else {
            moveTaskToBack(true);
        }
    }

    // --- Files ----------------------------------------------------------------------------------

    @Override
    public void chooseFiles(WebChromeClient.FileChooserParams params, ValueCallback<Uri[]> callback) {
        finishFileChoice(null);
        fileCallback = callback;
        try {
            startActivityForResult(FilePicker.intent(params), REQUEST_FILES);
        } catch (ActivityNotFoundException e) {
            finishFileChoice(null);
            Toast.makeText(this, R.string.no_file_picker, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_FILES) finishFileChoice(FilePicker.result(resultCode, data));
    }

    /** The page ignores every later tap on a file input until the last one got an answer. */
    private void finishFileChoice(Uri[] files) {
        if (fileCallback == null) return;
        ValueCallback<Uri[]> callback = fileCallback;
        fileCallback = null;
        callback.onReceiveValue(files);
    }

    // --- Lifecycle ------------------------------------------------------------------------------

    @Override
    public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        int night = config.uiMode & Configuration.UI_MODE_NIGHT_MASK;
        if (config.densityDpi == densityDpi && night == nightMode) return;
        // The page adapts itself and keeps its place. The native layers keep their old pixel sizes
        // and colours unless rebuilt.
        densityDpi = config.densityDpi;
        nightMode = night;
        readThemeColorSoon();
        Bundle openPrompt = prompt.isOpen() ? prompt.save() : null;
        boolean loading = connecting.getVisibility() == View.VISIBLE;
        root.removeView(connecting);
        root.removeView(prompt.view);
        inflatePanels();
        if (loading) onPageLoading();
        if (openPrompt != null) prompt.restore(openPrompt);
        updateCover();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(STATE_SERVER, server);
        out.putBoolean(STATE_CHOSEN, chosen);
        out.putBoolean(STATE_HAS_PAGE, page != null);
        if (page != null) out.putBundle(STATE_PAGE, page.save());
        if (prompt.isOpen()) out.putBundle(STATE_PROMPT, prompt.save());
        out.putBoolean(STATE_PROMPT_REQUESTED, promptRequested);
    }

    private void restore(Bundle saved) {
        server = saved.getString(STATE_SERVER);
        chosen = saved.getBoolean(STATE_CHOSEN);
        if (saved.getBoolean(STATE_HAS_PAGE)) {
            addPage();
            Bundle history = saved.getBundle(STATE_PAGE);
            if (history == null || !page.restore(history)) page.load();
        }
        promptRequested = saved.getBoolean(STATE_PROMPT_REQUESTED);
        Bundle openPrompt = saved.getBundle(STATE_PROMPT);
        if (openPrompt != null) prompt.restore(openPrompt);
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Cookies are written lazily; a sign-in must survive the process being killed.
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onDestroy() {
        root.removeCallbacks(readThemeColor);
        finishFileChoice(null);
        closePage();
        super.onDestroy();
    }
}
