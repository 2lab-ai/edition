package ai.twolab.edition;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.Parcel;
import android.os.SystemClock;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SslErrorHandler;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebBackForwardList;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One attempt at one server: a WebView, the watch that tells whether Edition really started in it,
 * and the rule for links. A new address or a retry gets a new EditionPage, so nothing an old
 * attempt reports late can be mistaken for the current one, and its history starts empty.
 */
final class EditionPage {
    interface Host {
        /** A page of the server is loading and has nothing to show yet. */
        void onPageLoading();

        /** Something usable is on screen. {@code started} is false for a sign-in page. */
        void onPageReady(boolean started);

        /**
         * The page is not usable. When {@link #isAlive()} it is still trying, and onPageReady can
         * follow: a service worker answers from its cache only after the network has given up.
         */
        void onPageFailed(String message);

        /** Android took the page's process back to free memory. */
        void onPageReclaimed();

        /** The page's own theme colour, or 0 when it has none. */
        void onPageColor(int color);

        void openOutside(Uri target);

        void download(String url, String userAgent, String disposition, String mimeType);

        void chooseFiles(WebChromeClient.FileChooserParams params, ValueCallback<Uri[]> callback);
    }

    private enum State { LOADING, READY, DEAD }

    private static final long CONNECT_LIMIT_MS = 20_000;
    /** How long the app may take to render after the page and its scripts have loaded. */
    private static final long START_LIMIT_MS = 5_000;
    /** How long to keep watching for a late start after a failure was shown. */
    private static final long LATE_START_LIMIT_MS = 180_000;
    private static final long POLL_MS = 150;
    private static final long LATE_POLL_MS = 1_000;
    /** Android kills an app whose saved state is near 1 MB. */
    private static final int MAX_SAVED_BYTES = 300_000;

    private static final String ROOT_STATE = "(function(){var r=document.getElementById('root');"
            + "return r?(r.childElementCount>0?'started':'empty'):'none'})()";
    private static final String THEME_COLOR = "(function(){var m=document.querySelector("
            + "'meta[name=\"theme-color\"]');return m?m.content:''})()";
    private static final Pattern HEX_COLOR = Pattern.compile("\"(#[0-9a-fA-F]{6})\"");

    final WebView view;
    private final Activity activity;
    private final String serverUrl;
    private final Host host;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private State state = State.LOADING;
    private long loadingSince;
    /** URL of the document on screen; null until the first one arrives. */
    private String pageUrl;
    private boolean newDocument;
    /** When the current document finished loading, or 0. */
    private long finishedAt;
    private boolean failureShown;
    private boolean wasReady;
    /** Cancels polls that belong to an earlier document. */
    private int document;
    private WebView popup;

    EditionPage(Activity activity, String serverUrl, Host host) {
        this.activity = activity;
        this.serverUrl = serverUrl;
        this.host = host;
        view = new WebView(activity);
        configure();
    }

    void load() {
        startWatch();
        view.loadUrl(serverUrl);
    }

    /** @return false when there was no history to restore; call {@link #load()} then */
    boolean restore(Bundle saved) {
        WebBackForwardList history = view.restoreState(saved);
        if (history == null || history.getSize() == 0) return false;
        startWatch();
        return true;
    }

    /** True until the page has failed for good or was closed. */
    boolean isAlive() {
        return state != State.DEAD;
    }

    /** True while the page is on screen, or still on its way there without a failure. */
    boolean isUsable() {
        return state == State.READY || (state == State.LOADING && !failureShown);
    }

    /** @return history and scroll position, or null when a plain load is the better way back */
    Bundle save() {
        Bundle saved = new Bundle();
        if (state != State.READY || view.saveState(saved) == null) return null;
        Parcel parcel = Parcel.obtain();
        try {
            parcel.writeBundle(saved);
            return parcel.dataSize() <= MAX_SAVED_BYTES ? saved : null;
        } finally {
            parcel.recycle();
        }
    }

    /** Safe to call from the WebView's own callbacks: the view is destroyed after they return. */
    void close() {
        state = State.DEAD;
        handler.removeCallbacksAndMessages(null);
        closePopup();
        view.stopLoading();
        if (view.getParent() != null) ((ViewGroup) view.getParent()).removeView(view);
        handler.post(view::destroy);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configure() {
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        // window.open() and target=_blank arrive in onCreateWindow, which knows about the tap.
        settings.setSupportMultipleWindows(true);
        if (isFoldable(activity)) {
            settings.setUserAgentString(settings.getUserAgentString() + " EditionFold/1");
        }
        CookieManager.getInstance().setAcceptCookie(true);
        // The session cookie is first-party and sign-in is a full-page redirect, so nothing needs
        // third-party cookies.
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, false);
        view.setWebViewClient(new PageClient());
        view.setWebChromeClient(new ChromeClient());
        // Without this a download link, such as Export OPML, does nothing at all.
        view.setDownloadListener((url, userAgent, disposition, mimeType, length) ->
                host.download(url, userAgent, disposition, mimeType));
    }

    /** The feature flag alone misses devices: the Android 16 foldable emulator has only the sensor. */
    private static boolean isFoldable(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false;
        return context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE)
                || context.getSystemService(SensorManager.class)
                        .getDefaultSensor(Sensor.TYPE_HINGE_ANGLE) != null;
    }

    // --- Has Edition started? -----------------------------------------------------------------

    private void startWatch() {
        state = State.LOADING;
        failureShown = false;
        loadingSince = SystemClock.uptimeMillis();
        host.onPageLoading();
        handler.postDelayed(this::onConnectLimit, CONNECT_LIMIT_MS);
    }

    private void onConnectLimit() {
        if (state != State.LOADING || failureShown) return;
        softFail(activity.getString(
                pageUrl == null ? R.string.reason_timeout : R.string.reason_not_started));
    }

    private void onDocument(String url) {
        pageUrl = url;
        finishedAt = 0;
        document++;
        host.onPageColor(0);
        if (!EditionUrls.sameOrigin(serverUrl, url)) {
            // A sign-in page has no #root to wait for, and it must be visible to be used.
            becomeReady(false);
            return;
        }
        if (state == State.READY) {
            handler.removeCallbacksAndMessages(null);
            startWatch();
        }
        poll(document);
    }

    private void poll(int polled) {
        if (state != State.LOADING || polled != document) return;
        view.evaluateJavascript(ROOT_STATE, result -> {
            if (state == State.LOADING && polled == document) onRootState(result);
        });
    }

    private void onRootState(String result) {
        if ("\"started\"".equals(result)) {
            becomeReady(true);
            return;
        }
        long now = SystemClock.uptimeMillis();
        boolean noRoot = "\"none\"".equals(result);
        if (finishedAt > 0 && noRoot && wasReady) {
            // A plain page of the server, reached from inside the app.
            becomeReady(false);
            return;
        }
        if (finishedAt > 0 && now - finishedAt >= START_LIMIT_MS && !failureShown) {
            softFail(activity.getString(noRoot ? R.string.reason_not_edition : R.string.reason_not_started));
        }
        if (now - loadingSince < LATE_START_LIMIT_MS) {
            int current = document;
            handler.postDelayed(() -> poll(current), failureShown ? LATE_POLL_MS : POLL_MS);
        }
    }

    private void becomeReady(boolean started) {
        state = State.READY;
        wasReady = true;
        handler.removeCallbacksAndMessages(null);
        host.onPageReady(started);
        if (started) readThemeColor();
    }

    /** Reports a failure but keeps the page loading behind the message. */
    private void softFail(String reason) {
        failureShown = true;
        host.onPageFailed(message(serverUrl, reason));
    }

    private void fail(String failedUrl, String reason) {
        if (state == State.DEAD) return;
        state = State.DEAD;
        handler.removeCallbacksAndMessages(null);
        host.onPageFailed(message(failedUrl, reason));
    }

    private String message(String failedUrl, String reason) {
        return activity.getString(R.string.failed, EditionUrls.host(failedUrl), reason);
    }

    /** Edition has its own light/dark setting, so the bars follow the page and not the system. */
    void readThemeColor() {
        if (state != State.READY || !EditionUrls.sameOrigin(serverUrl, pageUrl)) return;
        int asked = document;
        view.evaluateJavascript(THEME_COLOR, result -> {
            if (state != State.READY || asked != document) return;
            Matcher color = HEX_COLOR.matcher(String.valueOf(result));
            host.onPageColor(color.matches() ? Color.parseColor(color.group(1)) : 0);
        });
    }

    // --- Links --------------------------------------------------------------------------------

    /** @return true when the WebView must not follow the link itself */
    private boolean leaves(Uri target, boolean mainFrame, boolean gesture, boolean redirect) {
        EditionUrls.Route route = EditionUrls.route(
                serverUrl, pageUrl, target.toString(), mainFrame, gesture, redirect);
        if (route == EditionUrls.Route.OUTSIDE) host.openOutside(target);
        return route != EditionUrls.Route.STAY;
    }

    /**
     * Android does not say which address a new window is for. A WebView that is never shown takes
     * the window, reports the first address it is sent to, and is thrown away.
     */
    private void openPopup(Message result) {
        closePopup();
        WebView window = new WebView(activity);
        window.getSettings().setAllowFileAccess(false);
        window.getSettings().setAllowContentAccess(false);
        window.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return onPopupTarget(window, request.getUrl());
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap icon) {
                onPopupTarget(window, Uri.parse(url));
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                if (window == popup) closePopup();
                return true;
            }
        });
        popup = window;
        ((WebView.WebViewTransport) result.obj).setWebView(window);
        result.sendToTarget();
    }

    /** @return false while the window is still empty: a script can open it first and fill it later */
    private boolean onPopupTarget(WebView window, Uri target) {
        if (target.toString().equals("about:blank")) return false;
        if (window != popup) return true;
        closePopup();
        // What stays inside replaces the page, but only a web page may.
        if (!leaves(target, true, true, false) && URLUtil.isNetworkUrl(target.toString())) {
            view.loadUrl(target.toString());
        }
        return true;
    }

    private void closePopup() {
        if (popup == null) return;
        WebView window = popup;
        popup = null;
        window.stopLoading();
        // Not on this page's handler: close() and becomeReady() clear that one.
        new Handler(Looper.getMainLooper()).post(window::destroy);
    }

    private final class ChromeClient extends WebChromeClient {
        @Override
        public boolean onCreateWindow(WebView view, boolean dialog, boolean gesture, Message result) {
            if (!gesture || state == State.DEAD) return false;
            openPopup(result);
            return true;
        }

        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                         FileChooserParams params) {
            host.chooseFiles(params, callback);
            return true;
        }
    }

    private final class PageClient extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return leaves(request.getUrl(), request.isForMainFrame(),
                    request.hasGesture(), request.isRedirect());
        }

        @Override
        public void onPageStarted(WebView view, String url, Bitmap icon) {
            newDocument = true;
        }

        /** Called when a page has arrived, and also for history.pushState() inside a page. */
        @Override
        public void doUpdateVisitedHistory(WebView view, String url, boolean reload) {
            if (state == State.DEAD) return;
            if (newDocument || pageUrl == null) {
                newDocument = false;
                onDocument(url);
            } else {
                pageUrl = url;
            }
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            if (state == State.LOADING && pageUrl != null && finishedAt == 0) {
                finishedAt = SystemClock.uptimeMillis();
            }
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            String code = String.valueOf(error.getDescription());
            // An aborted load was replaced by another one or became a download.
            if (!request.isForMainFrame() || code.equals("net::ERR_ABORTED")) return;
            fail(request.getUrl().toString(), activity.getString(R.string.reason_with_code,
                    activity.getString(reason(error.getErrorCode(), code)), code));
        }

        private int reason(int error, String code) {
            if (code.contains("INTERNET_DISCONNECTED")) return R.string.reason_offline;
            switch (error) {
                case ERROR_HOST_LOOKUP: return R.string.reason_name;
                case ERROR_CONNECT:
                case ERROR_IO:
                case ERROR_TIMEOUT: return R.string.reason_connect;
                case ERROR_FAILED_SSL_HANDSHAKE: return R.string.reason_certificate;
                default: return R.string.reason_other;
            }
        }

        @Override
        public void onReceivedHttpError(WebView view, WebResourceRequest request,
                                        WebResourceResponse response) {
            // A sign-in service may answer 4xx with a page that is meant to be read.
            String url = request.getUrl().toString();
            if (!request.isForMainFrame() || !EditionUrls.sameOrigin(serverUrl, url)) return;
            fail(url, activity.getString(R.string.reason_http, response.getStatusCode()));
        }

        @Override
        public void onReceivedSslError(WebView view, SslErrorHandler ssl, SslError error) {
            ssl.cancel();
            // Normally onReceivedError follows. This covers a WebView that stays silent instead.
            if (pageUrl != null || !EditionUrls.sameOrigin(serverUrl, error.getUrl())) return;
            handler.postDelayed(() -> {
                if (pageUrl == null) fail(serverUrl, activity.getString(R.string.reason_certificate));
            }, 1_000);
        }

        @Override
        public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            // Returning false would take the whole app down. A crash asks before trying again, so a
            // page that always crashes cannot loop.
            if (state == State.DEAD) return true;
            if (detail.didCrash()) {
                fail(serverUrl, activity.getString(R.string.reason_crashed));
            } else {
                state = State.DEAD;
                host.onPageReclaimed();
            }
            return true;
        }
    }
}
