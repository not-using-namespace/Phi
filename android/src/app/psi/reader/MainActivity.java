package app.psi.reader;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.res.AssetManager;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.ProxyInfo;
import android.net.Uri;
import android.net.http.HttpResponseCache;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Embedded launcher Activity running Psi's local Java server inside the Android app,
 * serving APK assets directly via WebView shouldInterceptRequest, caching HTTP responses,
 * and applying proper system WindowInsets and fullscreen immersive controls.
 */
public final class MainActivity extends Activity {
    private FrameLayout rootContainer;
    private WebView webView;
    private FrameLayout splashOverlay;
    private FrameLayout fullscreenContainer;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private volatile MiniHttpServer server;
    private static volatile MiniHttpServer sharedServer;
    private static volatile String sharedServerOriginUrl = "";
    private volatile boolean serverBooting = false;
    private volatile boolean webLoaded = false;
    private volatile boolean videoModeActive = false;
    private volatile String serverOriginUrl = "";
    private volatile String pendingDlNotifRoute = "";
    private volatile String pendingDlNotifAction = "";
    private volatile String pendingDlNotifEventJson = "";
    private volatile int bootRetryCount = 0;
    private ConnectivityManager.NetworkCallback networkCallback;
    private volatile String lastTransportKey = "";
    private TextToSpeech novelTts;
    private volatile boolean novelTtsReady = false;
    private final Map<String, byte[]> apkAssetCache = new ConcurrentHashMap<>();
    private ValueCallback<Uri[]> filePathCallback;
    private String pendingExportJson = "";
    private static final int REQ_IMPORT_JSON = 4101;
    private static final int REQ_EXPORT_JSON = 4102;
    private static final int REQ_NATIVE_PLAYER = 4103;
    private static final int REQ_POST_NOTIFICATIONS = 4104;
    private static final String UPDATE_VERSION_JSON_URL = "https://github.com/not-using-namespace/Phi/releases/latest/download/version.json";
    private static final String UPDATE_API_LATEST_URL = "https://api.github.com/repos/not-using-namespace/Phi/releases/latest";
    private static final String UPDATE_DEFAULT_APK_URL = "https://github.com/not-using-namespace/Phi/releases/latest/download/Phi.apk";
    private volatile boolean updateInProgress = false;

    public final class PsiAndroidBridge {
        @JavascriptInterface
        public void setVideoMode(boolean active) {
            videoModeActive = active;
            setKeepScreenOn(active);
        }

        @JavascriptInterface
        public void setKeepScreenOn(boolean keepOn) {
            runOnUiThread(() -> {
                try {
                    if (keepOn) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                } catch (Throwable ignored) {}
            });
        }

        @JavascriptInterface
        public void setZoomEnabled(boolean enabled) {
            runOnUiThread(() -> {
                try {
                    if (webView != null) {
                        WebSettings ws = webView.getSettings();
                        ws.setSupportZoom(enabled);
                        ws.setBuiltInZoomControls(enabled);
                        ws.setDisplayZoomControls(false);
                    }
                } catch (Throwable ignored) {}
            });
        }

        @JavascriptInterface
        public boolean isApp() {
            return true;
        }

        @JavascriptInterface
        public int getAndroidSdkInt() {
            return Build.VERSION.SDK_INT;
        }

        @JavascriptInterface
        public boolean isLowApiDevice() {
            return Build.VERSION.SDK_INT <= 32;
        }

        @JavascriptInterface
        public boolean isWifiConnected() {
            return checkWifiConnected();
        }

        @JavascriptInterface
        public String getNetworkTransport() {
            try {
                Map<String, Object> info = readAndroidNetworkInfo();
                return String.valueOf(info.getOrDefault("transport", "Unknown"));
            } catch (Throwable ignored) {
                return "Unknown";
            }
        }

        @JavascriptInterface
        public boolean ttsIsAvailable() {
            return true;
        }

        @JavascriptInterface
        public void ttsSpeak(String text, float rate) {
            final String safeText = text == null ? "" : text.trim();
            final float safeRate = Math.max(0.5f, Math.min(2.2f, rate <= 0f ? 1.0f : rate));
            if (safeText.isEmpty()) return;
            runOnUiThread(() -> {
                try {
                    if (novelTts == null) {
                        novelTts = new TextToSpeech(MainActivity.this, status -> {
                            novelTtsReady = (status == TextToSpeech.SUCCESS);
                            if (novelTtsReady && novelTts != null) {
                                try {
                                    novelTts.setLanguage(Locale.getDefault());
                                    novelTts.setSpeechRate(safeRate);
                                    novelTts.speak(safeText, TextToSpeech.QUEUE_FLUSH, null, "phi_novel_tts");
                                } catch (Throwable ignored) {}
                            }
                        });
                    } else if (novelTtsReady) {
                        novelTts.setSpeechRate(safeRate);
                        novelTts.speak(safeText, TextToSpeech.QUEUE_FLUSH, null, "phi_novel_tts");
                    }
                } catch (Throwable ignored) {}
            });
        }

        @JavascriptInterface
        public void ttsStop() {
            runOnUiThread(() -> {
                try {
                    if (novelTts != null) novelTts.stop();
                } catch (Throwable ignored) {}
            });
        }

        @JavascriptInterface
        public void setFullscreenMode(boolean enable) {
            runOnUiThread(() -> {
                try {
                    if (enable) {
                        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                        setFullscreenImmersive(true);
                    } else {
                        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                        setFullscreenImmersive(false);
                    }
                } catch (Throwable ignored) {}
            });
        }

        @JavascriptInterface
        public void exportJsonFile(String filename, String jsonContent) {
            final String safeName = (filename == null || filename.isBlank()) ? "phi-library-backup.json" : filename;
            pendingExportJson = jsonContent == null ? "{}" : jsonContent;
            runOnUiThread(() -> {
                try {
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/json");
                    intent.putExtra(Intent.EXTRA_TITLE, safeName);
                    startActivityForResult(intent, REQ_EXPORT_JSON);
                } catch (Throwable ignored) {}
            });
        }

        @JavascriptInterface
        public String getAppVersion() {
            try {
                JSONObject obj = new JSONObject();
                obj.put("versionName", getInstalledVersionName());
                obj.put("versionCode", getInstalledVersionCode());
                return obj.toString();
            } catch (Throwable ignored) {
                return "{\"versionName\":\"1.0.0\",\"versionCode\":1}";
            }
        }

        @JavascriptInterface
        public void checkForAppUpdate() {
            startUpdateCheck();
        }

        @JavascriptInterface
        public void downloadAndInstallUpdate(String apkUrl, String expectedSha256) {
            startUpdateDownload(apkUrl, expectedSha256);
        }

        @JavascriptInterface
        public void installDownloadedUpdate() {
            runOnUiThread(() -> triggerApkInstall(new File(new File(getFilesDir(), "updates"), UpdateFileProvider.UPDATE_FILE_NAME)));
        }

        @JavascriptInterface
        public void ensureNotificationPermission() {
            runOnUiThread(() -> {
                try {
                    DownloadService.ensureChannels(MainActivity.this);
                    if (Build.VERSION.SDK_INT >= 33
                            && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{ android.Manifest.permission.POST_NOTIFICATIONS }, REQ_POST_NOTIFICATIONS);
                    }
                } catch (Throwable ignored) {}
            });
        }

        @JavascriptInterface
        public void openExternalUrl(String url) {
            if (url == null) return;
            final String trimmed = url.trim();
            if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) return;
            runOnUiThread(() -> {
                try {
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(trimmed));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                } catch (Throwable t) {
                    android.widget.Toast.makeText(MainActivity.this,
                            "Could not open link", android.widget.Toast.LENGTH_SHORT).show();
                }
            });
        }

        @JavascriptInterface
        public String getInstalledExternalPlayers() {
            JSONArray out = new JSONArray();
            String[][] known = new String[][]{
                    {"mpv", "mpv", "is.xyz.mpv"},
                    {"vlc", "VLC", "org.videolan.vlc"},
                    {"mx-pro", "MX Player Pro", "com.mxtech.videoplayer.pro"},
                    {"mx", "MX Player", "com.mxtech.videoplayer.ad"}
            };
            android.content.pm.PackageManager pm = getPackageManager();
            for (String[] row : known) {
                try {
                    pm.getPackageInfo(row[2], 0);
                    JSONObject o = new JSONObject();
                    o.put("id", row[0]);
                    o.put("label", row[1]);
                    o.put("pkg", row[2]);
                    out.put(o);
                } catch (Throwable ignored) {}
            }
            return out.toString();
        }

        @JavascriptInterface
        public String openExternalPlayer(String url, String title, String referer, String origin, String subUrl, String preferredPkg) {
            final String fullUrl = resolveLoopbackUrl(url);
            final String fullSub = resolveLoopbackUrl(subUrl);
            try {
                runOnUiThread(() -> launchExternalPlayerStatic(
                        MainActivity.this, fullUrl, title, referer, origin, fullSub, preferredPkg));
                JSONObject ok = new JSONObject();
                ok.put("ok", true);
                return ok.toString();
            } catch (Throwable t) {
                try {
                    JSONObject err = new JSONObject();
                    err.put("ok", false);
                    err.put("error", String.valueOf(t.getMessage()));
                    return err.toString();
                } catch (Throwable ignored) {
                    return "{\"ok\":false}";
                }
            }
        }

        @JavascriptInterface
        public String openNativePlayer(String jsonArgs) {
            try {
                JSONObject o = new JSONObject(jsonArgs == null ? "{}" : jsonArgs);
                final String url = resolveLoopbackUrl(o.optString("url", ""));
                if (url.isEmpty()) {
                    return "{\"ok\":false,\"error\":\"Missing stream URL\"}";
                }
                final String title = o.optString("title", "Phi Player");
                final String ep = o.optString("episode", "");
                final String quality = o.optString("quality", "");
                final String format = o.optString("format", "");
                final String referer = o.optString("referer", "");
                final String origin = o.optString("origin", "");
                final String ua = o.optString("userAgent", "");
                final String decoderMode = o.optString("decoderMode", "auto");
                final long resumeMs = Math.max(0L, o.optLong("resumeMs", 0L));
                final boolean hasPrev = o.optBoolean("hasPrev", false);
                final boolean hasNext = o.optBoolean("hasNext", false);
                JSONArray subsIn = o.optJSONArray("subtitles");
                JSONArray subsOut = new JSONArray();
                if (subsIn != null) {
                    for (int i = 0; i < subsIn.length(); i++) {
                        JSONObject s = subsIn.optJSONObject(i);
                        if (s == null) continue;
                        JSONObject copy = new JSONObject();
                        String su = s.optString("url", "");
                        if (su.isEmpty()) su = s.optString("proxyUrl", "");
                        if (su.isEmpty()) su = s.optString("directUrl", "");
                        copy.put("url", resolveLoopbackUrl(su));
                        copy.put("label", s.optString("label", ""));
                        copy.put("language", s.optString("language", "en"));
                        copy.put("isDefault", s.optBoolean("isDefault", false));
                        subsOut.put(copy);
                    }
                }
                final String subsJson = subsOut.toString();
                runOnUiThread(() -> {
                    try {
                        Intent intent = new Intent(MainActivity.this, NativePlayerActivity.class);
                        intent.putExtra(NativePlayerActivity.EXTRA_URL, url);
                        intent.putExtra(NativePlayerActivity.EXTRA_TITLE, title);
                        intent.putExtra(NativePlayerActivity.EXTRA_EPISODE, ep);
                        intent.putExtra(NativePlayerActivity.EXTRA_QUALITY, quality);
                        intent.putExtra(NativePlayerActivity.EXTRA_FORMAT, format);
                        intent.putExtra(NativePlayerActivity.EXTRA_REFERER, referer);
                        intent.putExtra(NativePlayerActivity.EXTRA_ORIGIN, origin);
                        intent.putExtra(NativePlayerActivity.EXTRA_USER_AGENT, ua);
                        intent.putExtra(NativePlayerActivity.EXTRA_SUBTITLES_JSON, subsJson);
                        intent.putExtra(NativePlayerActivity.EXTRA_DECODER_MODE, decoderMode);
                        intent.putExtra(NativePlayerActivity.EXTRA_RESUME_MS, resumeMs);
                        intent.putExtra(NativePlayerActivity.EXTRA_HAS_PREV, hasPrev);
                        intent.putExtra(NativePlayerActivity.EXTRA_HAS_NEXT, hasNext);
                        startActivityForResult(intent, REQ_NATIVE_PLAYER);
                    } catch (Throwable t) {
                        android.widget.Toast.makeText(MainActivity.this,
                                "Native player failed: " + t.getMessage(),
                                android.widget.Toast.LENGTH_LONG).show();
                    }
                });
                return "{\"ok\":true}";
            } catch (Throwable t) {
                try {
                    JSONObject err = new JSONObject();
                    err.put("ok", false);
                    err.put("error", String.valueOf(t.getMessage()));
                    return err.toString();
                } catch (Throwable ignored) {
                    return "{\"ok\":false}";
                }
            }
        }
    }

    private String resolveLoopbackUrl(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        if (s.startsWith("/")) {
            String base = serverOriginUrl == null ? "" : serverOriginUrl.trim();
            if (base.isEmpty() && server != null) {
                base = "http://127.0.0.1:" + server.getPort();
            }
            if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
            return base + s;
        }
        return s;
    }

    static void launchExternalPlayerStatic(Activity activity, String url, String title,
                                           String referer, String origin, String subUrl,
                                           String preferredPkg) {
        if (url == null || url.trim().isEmpty()) {
            android.widget.Toast.makeText(activity, "No stream URL available", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        Uri uri = Uri.parse(url.trim());
        String lower = url.toLowerCase(Locale.ROOT);
        String mime = lower.contains(".m3u8") ? "application/vnd.apple.mpegurl" : "video/*";
        String pkg = preferredPkg == null ? "" : preferredPkg.trim();
        String safeTitle = title == null ? "" : title.trim();
        String safeRef = referer == null ? "" : referer.trim();
        String safeOrg = origin == null ? "" : origin.trim();
        String safeSub = subUrl == null ? "" : subUrl.trim();

        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, mime);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!safeTitle.isEmpty()) {
            intent.putExtra("title", safeTitle);
        }
        if (!pkg.isEmpty()) {
            intent.setPackage(pkg);
            if ("is.xyz.mpv".equals(pkg)) {
                if (!safeSub.isEmpty()) {
                    intent.putExtra("subs", new android.os.Parcelable[]{Uri.parse(safeSub)});
                    intent.putExtra("subs.enable", new android.os.Parcelable[]{Uri.parse(safeSub)});
                }
                List<String> hdrs = new ArrayList<>();
                if (!safeRef.isEmpty()) hdrs.add("Referer:" + safeRef);
                if (!safeOrg.isEmpty()) hdrs.add("Origin:" + safeOrg);
                if (!hdrs.isEmpty()) intent.putExtra("headers", hdrs.toArray(new String[0]));
            } else if ("org.videolan.vlc".equals(pkg)) {
                intent.putExtra("from_start", false);
                if (!safeSub.isEmpty()) {
                    intent.putExtra("subtitles_location", safeSub);
                }
            } else if (pkg.startsWith("com.mxtech.videoplayer.")) {
                List<String> hdrs = new ArrayList<>();
                if (!safeRef.isEmpty()) {
                    hdrs.add("Referer");
                    hdrs.add(safeRef);
                }
                if (!safeOrg.isEmpty()) {
                    hdrs.add("Origin");
                    hdrs.add(safeOrg);
                }
                if (!hdrs.isEmpty()) intent.putExtra("headers", hdrs.toArray(new String[0]));
                if (!safeSub.isEmpty()) {
                    Uri su = Uri.parse(safeSub);
                    intent.putExtra("subs", new android.os.Parcelable[]{su});
                    intent.putExtra("subs.enable", new android.os.Parcelable[]{su});
                }
            }
            try {
                activity.startActivity(intent);
                return;
            } catch (Throwable ignored) {
                // Fall through to generic chooser
            }
        }

        Intent chooserIntent = new Intent(Intent.ACTION_VIEW);
        chooserIntent.setDataAndType(uri, mime);
        chooserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!safeTitle.isEmpty()) chooserIntent.putExtra("title", safeTitle);
        if (!safeSub.isEmpty()) chooserIntent.putExtra("subtitles_location", safeSub);
        Intent chooser = Intent.createChooser(chooserIntent, "Open video with");
        try {
            activity.startActivity(chooser);
        } catch (Throwable t) {
            android.widget.Toast.makeText(activity,
                    "No external video player found", android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        try {
            DownloadService.ensureChannels(this);
            captureNotificationIntent(getIntent());
            installDiskHttpCache();

            // Start local HTTP server immediately in parallel with WebView initialization
            ensureServerStarted(true);

            rootContainer = new FrameLayout(this);
            rootContainer.setBackgroundColor(Color.parseColor("#140f0a"));

            webView = new WebView(this);
            webView.setBackgroundColor(Color.parseColor("#140f0a"));
            webView.setLayerType(View.LAYER_TYPE_NONE, null);

            WebSettings ws = webView.getSettings();
            ws.setJavaScriptEnabled(true);
            ws.setDomStorageEnabled(true);
            ws.setDatabaseEnabled(true);
            ws.setCacheMode(WebSettings.LOAD_DEFAULT);
            ws.setMediaPlaybackRequiresUserGesture(false);
            ws.setUseWideViewPort(true);
            ws.setLoadWithOverviewMode(true);
            ws.setSupportZoom(false);
            ws.setBuiltInZoomControls(false);
            ws.setDisplayZoomControls(false);
            ws.setSupportMultipleWindows(false);
            // Disabled: on Android 13+ API 33+, offscreen pre-raster on 200k-px manhwa strips blows GPU tile memory and drops tiles
            ws.setOffscreenPreRaster(false);
            ws.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

            webView.addJavascriptInterface(new PsiAndroidBridge(), "PsiAndroid");

            webView.setWebViewClient(new WebViewClient() {
                @Override
                public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                    Uri uri = request.getUrl();
                    String host = uri.getHost();
                    if ("127.0.0.1".equals(host) || "localhost".equals(host)) {
                        String path = uri.getPath();
                        if (path == null || path.isEmpty() || "/".equals(path)) {
                            path = "/index.html";
                        }
                        if (!path.startsWith("/api/") && "GET".equalsIgnoreCase(request.getMethod())) {
                            WebResourceResponse fast = serveLocalApkAsset(path.substring(1));
                            if (fast != null) return fast;
                        }
                    }
                    return null;
                }

                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    Uri uri = request.getUrl();
                    String host = uri.getHost();
                    if ("127.0.0.1".equals(host) || "localhost".equals(host)) {
                        return false;
                    }
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (Throwable ignored) {}
                    return true;
                }

                @Override
                public void onPageFinished(WebView view, String url) {
                    webLoaded = true;
                    if (splashOverlay != null) {
                        splashOverlay.setVisibility(View.GONE);
                    }
                    flushPendingNotificationIntent();
                }

                @Override
                public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                    if (request != null && request.isForMainFrame() && !serverOriginUrl.isEmpty() && !webLoaded && bootRetryCount < 10) {
                        int attempt = ++bootRetryCount;
                        long delayMs = Math.min(1200L, 250L * attempt);
                        view.postDelayed(() -> {
                            if (webView != null && !webLoaded) {
                                webView.loadUrl(serverOriginUrl);
                            }
                        }, delayMs);
                    }
                }

                @Override
                public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                    try {
                        if (webView != null && !serverOriginUrl.isEmpty()) {
                            webLoaded = false;
                            bootRetryCount = 0;
                            webView.reload();
                            return true;
                        }
                    } catch (Throwable ignored) {}
                    return false;
                }
            });

            webView.setWebChromeClient(new WebChromeClient() {
                @Override
                public boolean onShowFileChooser(
                        WebView view,
                        ValueCallback<Uri[]> callback,
                        FileChooserParams params
                ) {
                    if (filePathCallback != null) {
                        try { filePathCallback.onReceiveValue(null); } catch (Throwable ignored) {}
                    }
                    filePathCallback = callback;
                    try {
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        String[] accepts = params != null ? params.getAcceptTypes() : null;
                        boolean wantsEpub = false;
                        if (accepts != null) {
                            for (String a : accepts) {
                                if (a != null) {
                                    String low = a.toLowerCase(Locale.ROOT);
                                    if (low.contains("epub") || low.contains("zip")) {
                                        wantsEpub = true;
                                        break;
                                    }
                                }
                            }
                        }
                        intent.setType("*/*");
                        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain"});
                        if (wantsEpub) {
                            intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                                    "application/epub+zip",
                                    "application/zip",
                                    "application/x-zip-compressed",
                                    "application/octet-stream",
                                    "text/plain"
                            });
                        } else {
                            intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                                    "application/json",
                                    "text/plain"
                            });
                        }
                        startActivityForResult(intent, REQ_IMPORT_JSON);
                        return true;
                    } catch (Throwable t) {
                        filePathCallback = null;
                        return false;
                    }
                }

                @Override
                public void onShowCustomView(View view, CustomViewCallback callback) {
                    if (customView != null) {
                        callback.onCustomViewHidden();
                        return;
                    }
                    customView = view;
                    customViewCallback = callback;
                    fullscreenContainer = new FrameLayout(MainActivity.this);
                    fullscreenContainer.setBackgroundColor(Color.BLACK);
                    fullscreenContainer.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                    rootContainer.setPadding(0, 0, 0, 0);
                    rootContainer.addView(fullscreenContainer, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                    setFullscreenImmersive(true);
                    if (videoModeActive) {
                        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                    }
                }

                @Override
                public void onHideCustomView() {
                    if (customView == null) return;
                    webView.setVisibility(View.VISIBLE);
                    if (fullscreenContainer != null) {
                        rootContainer.removeView(fullscreenContainer);
                        fullscreenContainer = null;
                    }
                    customView = null;
                    if (customViewCallback != null) {
                        customViewCallback.onCustomViewHidden();
                        customViewCallback = null;
                    }
                    setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                    setFullscreenImmersive(false);
                    try { rootContainer.requestApplyInsets(); } catch (Throwable ignored) {}
                }
            });

            rootContainer.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            splashOverlay = createSplashOverlay();
            rootContainer.addView(splashOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            setContentView(rootContainer);
            configureSystemBars();
            applyWindowInsetsPadding();
            if (server != null && server.isRunning() && !serverOriginUrl.isEmpty() && !webLoaded) {
                webView.loadUrl(serverOriginUrl);
            }
        } catch (Throwable t) {
            showFatalFallback(t);
        }
    }

    private void installDiskHttpCache() {
        try {
            if (HttpResponseCache.getInstalled() == null) {
                File cacheDir = new File(getCacheDir(), "psi_http_cache");
                HttpResponseCache.install(cacheDir, 64L * 1024L * 1024L);
            }
        } catch (Throwable ignored) {}
    }

    private WebResourceResponse serveLocalApkAsset(String rel) {
        try {
            String clean = rel.contains("..") ? "index.html" : rel;
            byte[] bytes = loadApkAssetBytes(clean);
            if (bytes == null) {
                clean = "index.html";
                bytes = loadApkAssetBytes(clean);
            }
            if (bytes == null) return null;

            String lower = clean.toLowerCase();
            String mime = "application/octet-stream";
            String encoding = null;
            if (lower.endsWith(".html")) { mime = "text/html"; encoding = "utf-8"; }
            else if (lower.endsWith(".css")) { mime = "text/css"; encoding = "utf-8"; }
            else if (lower.endsWith(".js")) { mime = "application/javascript"; encoding = "utf-8"; }
            else if (lower.endsWith(".png")) { mime = "image/png"; }
            else if (lower.endsWith(".gif")) { mime = "image/gif"; }
            else if (lower.endsWith(".svg")) { mime = "image/svg+xml"; encoding = "utf-8"; }
            else if (lower.endsWith(".json")) { mime = "application/json"; encoding = "utf-8"; }

            Map<String, String> headers = new HashMap<>();
            headers.put("Access-Control-Allow-Origin", "*");
            headers.put("Cache-Control", lower.endsWith(".png") || lower.endsWith(".gif") || lower.contains("hls.min.js")
                ? "public, max-age=86400" : "no-store");

            return new WebResourceResponse(mime, encoding, 200, "OK", headers, new ByteArrayInputStream(bytes));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private byte[] loadApkAssetBytes(String rel) {
        byte[] cached = apkAssetCache.get(rel);
        if (cached != null) return cached;
        try (InputStream in = getAssets().open("public/" + rel)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            byte[] data = out.toByteArray();
            if ("index.html".equals(rel)) {
                String html = new String(data, StandardCharsets.UTF_8);
                if (!html.contains("android-bridge.js")) {
                    html = html.replace("<script src=\"/app.js\"></script>",
                        "<script src=\"/app.js\"></script>\n  <script src=\"/android-bridge.js\"></script>");
                    data = html.getBytes(StandardCharsets.UTF_8);
                }
            }
            apkAssetCache.put(rel, data);
            return data;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void showFatalFallback(Throwable t) {
        try {
            StringWriter sw = new StringWriter();
            t.printStackTrace(new PrintWriter(sw));
            ScrollView scroll = new ScrollView(this);
            scroll.setBackgroundColor(Color.parseColor("#140f0a"));
            TextView tv = new TextView(this);
            tv.setTextColor(Color.parseColor("#fff5eb"));
            tv.setTextSize(13f);
            tv.setPadding(40, 80, 40, 40);
            tv.setText("Phi Startup Diagnostic:\n\n" + sw.toString());
            scroll.addView(tv);
            setContentView(scroll);
        } catch (Throwable ignored) {}
    }

    @SuppressWarnings("deprecation")
    private void configureSystemBars() {
        try {
            Window w = getWindow();
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(Color.parseColor("#000000"));
            w.setNavigationBarColor(Color.parseColor("#000000"));
            if (Build.VERSION.SDK_INT >= 30) {
                Api30Compat.clearLightBars(w);
            }
            w.getDecorView().setOnSystemUiVisibilityChangeListener(visibility -> {
                if (customView != null && (visibility & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0) {
                    setFullscreenImmersive(true);
                }
            });
        } catch (Throwable ignored) {}
    }

    @SuppressWarnings("deprecation")
    private void applyWindowInsetsPadding() {
        try {
            rootContainer.setOnApplyWindowInsetsListener((v, insets) -> {
                try {
                    if (customView != null) {
                        v.setPadding(0, 0, 0, 0);
                        return insets;
                    }
                    if (Build.VERSION.SDK_INT >= 30) {
                        return Api30Compat.applyPadding(v, insets);
                    } else {
                        v.setPadding(
                            insets.getSystemWindowInsetLeft(),
                            insets.getSystemWindowInsetTop(),
                            insets.getSystemWindowInsetRight(),
                            insets.getSystemWindowInsetBottom()
                        );
                        return insets.consumeSystemWindowInsets();
                    }
                } catch (Throwable ignored) {
                    return insets;
                }
            });
            rootContainer.requestApplyInsets();
        } catch (Throwable ignored) {}
    }

    @SuppressWarnings("deprecation")
    private void setFullscreenImmersive(boolean enable) {
        try {
            Window w = getWindow();
            if (Build.VERSION.SDK_INT >= 30) {
                Api30Compat.setImmersive(w, enable);
            } else {
                View decor = w.getDecorView();
                if (enable) {
                    decor.setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    );
                } else {
                    decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static final class Api30Compat {
        static void setImmersive(Window w, boolean enable) {
            try {
                android.view.WindowInsetsController ctrl = w.getInsetsController();
                if (ctrl != null) {
                    if (enable) {
                        ctrl.hide(WindowInsets.Type.systemBars());
                        ctrl.setSystemBarsBehavior(
                            android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        );
                    } else {
                        ctrl.show(WindowInsets.Type.systemBars());
                    }
                }
            } catch (Throwable ignored) {}
        }

        static void clearLightBars(Window w) {
            try {
                android.view.WindowInsetsController ctrl = w.getInsetsController();
                if (ctrl != null) {
                    ctrl.setSystemBarsAppearance(0,
                        android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
                }
            } catch (Throwable ignored) {}
        }

        static WindowInsets applyPadding(View v, WindowInsets insets) {
            android.graphics.Insets bars = insets.getInsets(
                WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout()
                    | WindowInsets.Type.ime()
            );
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsets.CONSUMED;
        }
    }

    private static final class Api28Compat {
        static long getVersionCode(PackageInfo pi) {
            return pi.getLongVersionCode();
        }
    }

    @SuppressWarnings("deprecation")
    private long getInstalledVersionCode() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= 28) {
                return Api28Compat.getVersionCode(pi);
            }
            return (long) pi.versionCode;
        } catch (Throwable ignored) {
            return 1L;
        }
    }

    private String getInstalledVersionName() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (pi.versionName != null && !pi.versionName.trim().isEmpty()) {
                return pi.versionName.trim();
            }
        } catch (Throwable ignored) {}
        return "1.0.0";
    }

    private static boolean isAllowedUpdateHost(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.US);
        return "github.com".equals(h)
            || "api.github.com".equals(h)
            || "objects.githubusercontent.com".equals(h)
            || "release-assets.githubusercontent.com".equals(h)
            || h.endsWith(".githubusercontent.com");
    }

    private static HttpURLConnection openUpdateConnection(
            String urlStr,
            String acceptHeader,
            int connectTimeoutMs,
            int readTimeoutMs
    ) throws Exception {
        String current = urlStr;
        for (int hop = 0; hop < 6; hop++) {
            URL url = new URL(current);
            if (!"https".equalsIgnoreCase(url.getProtocol())) {
                throw new SecurityException("Only HTTPS update URLs are allowed");
            }
            if (!isAllowedUpdateHost(url.getHost())) {
                throw new SecurityException("Untrusted update host: " + url.getHost());
            }
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "Phi-Android-Updater/1.0");
            if (acceptHeader != null && !acceptHeader.isEmpty()) {
                conn.setRequestProperty("Accept", acceptHeader);
            }
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307
                    || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.trim().isEmpty()) {
                    throw new Exception("Redirect missing Location header");
                }
                URL next = new URL(url, loc.trim());
                current = next.toString();
                continue;
            }
            return conn;
        }
        throw new Exception("Too many redirects while fetching update");
    }

    private static String readUpdateBodyUtf8(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream(4096);
        byte[] buf = new byte[4096];
        int total = 0;
        int n;
        while ((n = in.read(buf)) != -1) {
            total += n;
            if (total > 512 * 1024) {
                throw new Exception("Update metadata too large");
            }
            out.write(buf, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String stripVersionPrefix(String v) {
        if (v == null) return "";
        String s = v.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        int dash = s.indexOf('-');
        if (dash >= 0) s = s.substring(0, dash);
        return s.trim();
    }

    private static int compareVersionNames(String a, String b) {
        String[] pa = stripVersionPrefix(a).split("\\.");
        String[] pb = stripVersionPrefix(b).split("\\.");
        int len = Math.max(pa.length, pb.length);
        for (int i = 0; i < len; i++) {
            int na = 0;
            int nb = 0;
            if (i < pa.length) {
                try { na = Integer.parseInt(pa[i].replaceAll("[^0-9]", "")); } catch (Throwable ignored) {}
            }
            if (i < pb.length) {
                try { nb = Integer.parseInt(pb[i].replaceAll("[^0-9]", "")); } catch (Throwable ignored) {}
            }
            if (na != nb) return na > nb ? 1 : -1;
        }
        return 0;
    }

    private static String bytesToHexLower(byte[] bytes) {
        char[] hex = "0123456789abcdef".toCharArray();
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = hex[v >>> 4];
            out[i * 2 + 1] = hex[v & 0x0F];
        }
        return new String(out);
    }

    private void emitUpdateCheckJson(JSONObject payload) {
        final String js = "window.__onPhiUpdateCheck && window.__onPhiUpdateCheck(" + payload.toString() + ");";
        runOnUiThread(() -> {
            try {
                if (webView != null) webView.evaluateJavascript(js, null);
            } catch (Throwable ignored) {}
        });
    }

    private void emitUpdateProgress(int pct, long done, long total, String status, String message) {
        final String safeStatus = JSONObject.quote(status == null ? "" : status);
        final String safeMsg = JSONObject.quote(message == null ? "" : message);
        final String js = "window.__onPhiUpdateProgress && window.__onPhiUpdateProgress("
            + pct + "," + done + "," + total + "," + safeStatus + "," + safeMsg + ");";
        runOnUiThread(() -> {
            try {
                if (webView != null) webView.evaluateJavascript(js, null);
            } catch (Throwable ignored) {}
        });
    }

    private void startUpdateCheck() {
        new Thread(() -> {
            String installedName = getInstalledVersionName();
            long installedCode = getInstalledVersionCode();
            JSONObject result = new JSONObject();
            try {
                result.put("installedVersion", installedName);
                result.put("installedCode", installedCode);

                String latestName = "";
                long latestCode = 0L;
                String apkUrl = "";
                String sha256 = "";
                String notes = "";
                String publishedAt = "";
                boolean parsed = false;

                // 1) Try direct version.json release asset first
                HttpURLConnection conn = null;
                try {
                    conn = openUpdateConnection(UPDATE_VERSION_JSON_URL, "application/json", 10000, 10000);
                    int code = conn.getResponseCode();
                    if (code >= 200 && code < 300) {
                        try (InputStream in = conn.getInputStream()) {
                            JSONObject meta = new JSONObject(readUpdateBodyUtf8(in));
                            latestName = meta.optString("versionName", meta.optString("version", meta.optString("tag", "")));
                            latestCode = meta.optLong("versionCode", 0L);
                            apkUrl = meta.optString("apkUrl", UPDATE_DEFAULT_APK_URL);
                            sha256 = meta.optString("sha256", "").trim();
                            notes = meta.optString("notes", meta.optString("changelog", ""));
                            publishedAt = meta.optString("publishedAt", "");
                            parsed = !latestName.trim().isEmpty();
                        }
                    }
                } catch (Throwable ignored) {
                } finally {
                    if (conn != null) conn.disconnect();
                }

                // 2) Fallback to GitHub Releases API
                if (!parsed) {
                    HttpURLConnection apiConn = null;
                    try {
                        apiConn = openUpdateConnection(UPDATE_API_LATEST_URL, "application/vnd.github+json", 10000, 10000);
                        int code = apiConn.getResponseCode();
                        if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                            result.put("ok", true);
                            result.put("updateAvailable", false);
                            result.put("noReleases", true);
                            result.put("message", "No published GitHub releases yet.");
                            emitUpdateCheckJson(result);
                            return;
                        }
                        if (code < 200 || code >= 300) {
                            throw new Exception("GitHub returned HTTP " + code);
                        }
                        try (InputStream in = apiConn.getInputStream()) {
                            JSONObject rel = new JSONObject(readUpdateBodyUtf8(in));
                            latestName = rel.optString("tag_name", rel.optString("name", ""));
                            notes = rel.optString("body", "");
                            publishedAt = rel.optString("published_at", "");
                            JSONArray assets = rel.optJSONArray("assets");
                            if (assets != null) {
                                String fallbackApk = "";
                                for (int i = 0; i < assets.length(); i++) {
                                    JSONObject a = assets.optJSONObject(i);
                                    if (a == null) continue;
                                    String aName = a.optString("name", "");
                                    String aUrl = a.optString("browser_download_url", "");
                                    if ("Phi.apk".equalsIgnoreCase(aName) && !aUrl.isEmpty()) {
                                        apkUrl = aUrl;
                                        break;
                                    }
                                    if (fallbackApk.isEmpty() && aName.toLowerCase(Locale.US).endsWith(".apk") && !aUrl.isEmpty()) {
                                        fallbackApk = aUrl;
                                    }
                                }
                                if (apkUrl.isEmpty()) apkUrl = fallbackApk;
                            }
                            parsed = !latestName.trim().isEmpty();
                        }
                    } finally {
                        if (apiConn != null) apiConn.disconnect();
                    }
                }

                if (!parsed) {
                    throw new Exception("Could not read latest release information.");
                }
                if (apkUrl == null || apkUrl.trim().isEmpty()) {
                    throw new Exception("Latest release does not include an APK asset.");
                }
                URL parsedApkUrl = new URL(apkUrl.trim());
                if (!"https".equalsIgnoreCase(parsedApkUrl.getProtocol()) || !isAllowedUpdateHost(parsedApkUrl.getHost())) {
                    throw new SecurityException("Blocked untrusted APK download URL.");
                }

                String cleanLatest = stripVersionPrefix(latestName);
                boolean available;
                if (latestCode > 0L && installedCode > 0L) {
                    available = latestCode > installedCode;
                } else {
                    available = compareVersionNames(cleanLatest, installedName) > 0;
                }

                result.put("ok", true);
                result.put("updateAvailable", available);
                result.put("latestVersion", cleanLatest.isEmpty() ? latestName : cleanLatest);
                result.put("latestCode", latestCode);
                result.put("apkUrl", apkUrl.trim());
                result.put("sha256", sha256);
                result.put("notes", notes);
                result.put("publishedAt", publishedAt);
                emitUpdateCheckJson(result);
            } catch (Throwable e) {
                try {
                    result.put("ok", false);
                    result.put("updateAvailable", false);
                    result.put("error", e.getMessage() != null ? e.getMessage() : e.toString());
                } catch (Throwable ignored) {}
                emitUpdateCheckJson(result);
            }
        }, "phi-update-check").start();
    }

    private void startUpdateDownload(String apkUrl, String expectedSha256) {
        if (updateInProgress) {
            emitUpdateProgress(0, 0L, 0L, "error", "An update download is already in progress.");
            return;
        }
        final String targetUrl = apkUrl == null ? "" : apkUrl.trim();
        final String expectedHex = expectedSha256 == null ? "" : expectedSha256.trim().toLowerCase(Locale.US);
        try {
            URL u = new URL(targetUrl);
            if (!"https".equalsIgnoreCase(u.getProtocol()) || !isAllowedUpdateHost(u.getHost())) {
                emitUpdateProgress(0, 0L, 0L, "error", "Blocked untrusted update download URL.");
                return;
            }
        } catch (Throwable t) {
            emitUpdateProgress(0, 0L, 0L, "error", "Invalid update download URL.");
            return;
        }

        updateInProgress = true;
        new Thread(() -> {
            HttpURLConnection conn = null;
            File updatesDir = new File(getFilesDir(), "updates");
            if (!updatesDir.exists()) updatesDir.mkdirs();
            File tmpFile = new File(updatesDir, UpdateFileProvider.UPDATE_FILE_NAME + ".tmp");
            File finalFile = new File(updatesDir, UpdateFileProvider.UPDATE_FILE_NAME);
            if (tmpFile.exists()) tmpFile.delete();

            try {
                emitUpdateProgress(0, 0L, 0L, "downloading", "Connecting to GitHub Releases...");
                conn = openUpdateConnection(targetUrl, "application/octet-stream", 15000, 30000);
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    throw new Exception("Download failed (HTTP " + code + ")");
                }
                long total = conn.getContentLengthLong();
                long done = 0L;
                long lastEmitMs = 0L;
                MessageDigest digest = MessageDigest.getInstance("SHA-256");

                try (InputStream in = new BufferedInputStream(conn.getInputStream(), 16384);
                     FileOutputStream out = new FileOutputStream(tmpFile)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        out.write(buf, 0, n);
                        digest.update(buf, 0, n);
                        done += n;
                        long now = System.currentTimeMillis();
                        if (now - lastEmitMs >= 150L) {
                            int pct = total > 0 ? (int) Math.min(99L, (done * 100L) / total) : 0;
                            emitUpdateProgress(pct, done, total, "downloading", "Downloading update...");
                            lastEmitMs = now;
                        }
                    }
                    out.flush();
                }

                emitUpdateProgress(100, done, total > 0 ? total : done, "verifying", "Verifying update package...");
                if (done < 100L * 1024L) {
                    throw new Exception("Downloaded APK is unexpectedly small.");
                }
                byte[] magic = new byte[4];
                try (FileInputStream fin = new FileInputStream(tmpFile)) {
                    if (fin.read(magic) != 4 || magic[0] != 'P' || magic[1] != 'K' || magic[2] != 0x03 || magic[3] != 0x04) {
                        throw new Exception("Downloaded file is not a valid APK package.");
                    }
                }
                if (!expectedHex.isEmpty()) {
                    String actualHex = bytesToHexLower(digest.digest());
                    if (!expectedHex.equals(actualHex)) {
                        throw new Exception("SHA-256 verification failed. Update discarded.");
                    }
                }

                if (finalFile.exists()) finalFile.delete();
                if (!tmpFile.renameTo(finalFile)) {
                    try (FileInputStream fis = new FileInputStream(tmpFile);
                         FileOutputStream fos = new FileOutputStream(finalFile)) {
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = fis.read(buf)) != -1) {
                            fos.write(buf, 0, n);
                        }
                        fos.flush();
                    }
                    tmpFile.delete();
                }

                final long finalDone = done;
                final long finalTotal = total > 0 ? total : done;
                runOnUiThread(() -> triggerApkInstall(finalFile, finalDone, finalTotal));
            } catch (Throwable e) {
                try { if (tmpFile.exists()) tmpFile.delete(); } catch (Throwable ignored) {}
                String msg = e.getMessage() != null ? e.getMessage() : e.toString();
                emitUpdateProgress(0, 0L, 0L, "error", msg);
            } finally {
                if (conn != null) conn.disconnect();
                updateInProgress = false;
            }
        }, "phi-update-download").start();
    }

    private void triggerApkInstall(File apkFile) {
        long len = (apkFile != null && apkFile.isFile()) ? apkFile.length() : 0L;
        triggerApkInstall(apkFile, len, len);
    }

    private void triggerApkInstall(File apkFile, long done, long total) {
        try {
            if (apkFile == null || !apkFile.isFile()) {
                emitUpdateProgress(0, 0L, 0L, "error", "Downloaded update file not found. Please download again.");
                return;
            }
            if (!getPackageManager().canRequestPackageInstalls()) {
                emitUpdateProgress(100, done, total, "permission_required",
                    "Allow 'Install unknown apps' for Phi, then tap Install Update.");
                try {
                    Intent perm = new Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())
                    );
                    perm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(perm);
                } catch (Throwable ignored) {}
                return;
            }
            Uri contentUri = Uri.parse("content://" + UpdateFileProvider.AUTHORITY + "/" + UpdateFileProvider.UPDATE_FILE_NAME);
            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(contentUri, "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(install);
            emitUpdateProgress(100, done, total, "installing", "Opening Android installer...");
        } catch (Throwable e) {
            emitUpdateProgress(100, done, total, "error",
                "Could not open installer: " + (e.getMessage() != null ? e.getMessage() : e.toString()));
        }
    }

    private FrameLayout createSplashOverlay() {
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(Color.parseColor("#000000"));

        LinearLayout stack = new LinearLayout(this);
        stack.setOrientation(LinearLayout.VERTICAL);
        stack.setGravity(Gravity.CENTER_HORIZONTAL);

        boolean logoShown = false;
        try (InputStream in = getAssets().open("public/logo.png")) {
            Bitmap logo = BitmapFactory.decodeStream(in);
            if (logo != null) {
                ImageView iv = new ImageView(this);
                iv.setAdjustViewBounds(true);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                iv.setImageBitmap(logo);
                int size = (int) (220 * getResources().getDisplayMetrics().density);
                LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(size, size);
                stack.addView(iv, ivLp);
                logoShown = true;
            }
        } catch (Throwable ignored) {}

        if (!logoShown) {
            ProgressBar pb = new ProgressBar(this);
            LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            stack.addView(pb, pbLp);
        }

        FrameLayout.LayoutParams stackLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        overlay.addView(stack, stackLp);
        return overlay;
    }

    private synchronized void ensureServerStarted(boolean loadIntoWebView) {
        if (server != null && server.isRunning()) {
            if (loadIntoWebView && !webLoaded && webView != null && !serverOriginUrl.isEmpty()) {
                runOnUiThread(() -> {
                    if (webView != null) webView.loadUrl(serverOriginUrl);
                });
            }
            return;
        }
        if (serverBooting) return;
        serverBooting = true;

        try { System.setProperty("http.maxConnections", "48"); } catch (Throwable ignored) {}
        final AssetManager am = getAssets();
        final File appRoot = getFilesDir();
        new File(appRoot, "public").mkdirs();

        // Register real Android Internal + Removable SD Card storage volumes & Wi-Fi checker
        AniCliWebServer.configureAndroidBridges(this::detectStorageVolumes, this::checkWifiConnected);
        // Register AndroidKeyStore AES-GCM secret store & read-only network transport diagnostics
        AniCliWebServer.configureNetworkCompatBridges(createAndroidSecretStore(), this::readAndroidNetworkInfo);
        // Register background foreground-service notification bridge for anime, manga, and manhwa downloads
        final Context appCtx = getApplicationContext();
        AniCliWebServer.configureDownloadNotifier(new AniCliWebServer.DownloadNotifier() {
            @Override
            public void onStateChanged(Map<String, Object> activeSnapshot) {
                DownloadService.syncState(appCtx, activeSnapshot);
            }

            @Override
            public void onTerminalEvent(Map<String, Object> event) {
                DownloadService.postTerminalNotification(appCtx, event);
                try {
                    JSONObject obj = new JSONObject();
                    for (Map.Entry<String, Object> e : event.entrySet()) {
                        obj.put(e.getKey(), e.getValue());
                    }
                    final String json = obj.toString();
                    runOnUiThread(() -> {
                        try {
                            if (webView != null && webLoaded) {
                                webView.evaluateJavascript(
                                    "window.__psiOnDownloadEvent && window.__psiOnDownloadEvent(" + json + ");",
                                    null
                                );
                            }
                        } catch (Throwable ignored) {}
                    });
                } catch (Throwable ignored) {}
            }
        });
        registerNetworkChangeCallback();

        // Reuse already-running server kept alive by DownloadService during background downloads
        if (sharedServer != null && sharedServer.isRunning() && !sharedServerOriginUrl.isEmpty()) {
            this.server = sharedServer;
            this.serverOriginUrl = sharedServerOriginUrl;
            final String reuseUrl = sharedServerOriginUrl;
            serverBooting = false;
            runOnUiThread(() -> {
                if (webView != null && !webLoaded) {
                    webView.loadUrl(reuseUrl);
                }
            });
            return;
        }

        AssetProvider assets = relPath -> {
            String clean = relPath.startsWith("/") ? relPath.substring(1) : relPath;
            byte[] cached = apkAssetCache.get(clean);
            if (cached != null) return cached;
            try (InputStream in = am.open("public/" + clean)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                }
                return out.toByteArray();
            }
        };

        new Thread(() -> {
            try {
                final String prevOrigin = MainActivity.this.serverOriginUrl;
                MiniHttpServer srv;
                try {
                    srv = AniCliWebServer.startServer(appRoot.toPath(), 4862, assets);
                } catch (Throwable bindErr) {
                    srv = AniCliWebServer.startServer(appRoot.toPath(), 0, assets);
                }
                MainActivity.this.server = srv;
                sharedServer = srv;
                final String url = "http://127.0.0.1:" + srv.getPort() + "/";
                MainActivity.this.serverOriginUrl = url;
                sharedServerOriginUrl = url;
                final boolean portChanged = prevOrigin != null && !prevOrigin.isEmpty() && !prevOrigin.equals(url);
                runOnUiThread(() -> {
                    if (webView != null && (!webLoaded || portChanged)) {
                        webLoaded = false;
                        webView.loadUrl(url);
                    }
                });
            } catch (Throwable e) {
                final String msg = e.getMessage() != null ? e.getMessage() : e.toString();
                runOnUiThread(() -> {
                    if (splashOverlay != null) splashOverlay.setVisibility(View.GONE);
                    if (webView != null) {
                        webView.loadData(
                            "<html><body style='background:#140f0a;color:#fff;font-family:sans-serif;padding:24px'>"
                            + "<h3>Startup Error</h3><p>" + msg + "</p></body></html>",
                            "text/html", "UTF-8");
                    }
                });
            } finally {
                serverBooting = false;
            }
        }, "psi-server-boot").start();
    }

    private List<ComicDownloadManager.StorageVolume> detectStorageVolumes() {
        List<ComicDownloadManager.StorageVolume> vols = new ArrayList<>();
        try {
            File internalDir = new File(getFilesDir(), "manga_downloads");
            internalDir.mkdirs();
            long[] intSpace = readSpace(internalDir);
            vols.add(new ComicDownloadManager.StorageVolume(
                "internal", "Internal Storage", internalDir.toPath(), false, intSpace[0], intSpace[1]
            ));
        } catch (Throwable ignored) {}

        try {
            File[] extDirs = getExternalFilesDirs(null);
            if (extDirs != null) {
                int sdIdx = 0;
                for (int i = 0; i < extDirs.length; i++) {
                    File d = extDirs[i];
                    if (d == null) continue;
                    String state = Environment.getExternalStorageState(d);
                    if (!Environment.MEDIA_MOUNTED.equals(state)) continue;
                    boolean removable = false;
                    try { removable = Environment.isExternalStorageRemovable(d); } catch (Throwable ignored) {}
                    if (!removable && i == 0) continue; // Primary emulated shares Internal partition
                    File comicDir = new File(d, "manga_downloads");
                    comicDir.mkdirs();
                    if (!comicDir.isDirectory() || !comicDir.canWrite()) continue;
                    sdIdx++;
                    String id = sdIdx == 1 ? "sdcard" : ("sdcard" + sdIdx);
                    String label = sdIdx == 1 ? "SD Card" : ("SD Card " + sdIdx);
                    long[] sp = readSpace(comicDir);
                    vols.add(new ComicDownloadManager.StorageVolume(
                        id, label, comicDir.toPath(), true, sp[0], sp[1]
                    ));
                }
            }
        } catch (Throwable ignored) {}
        return vols;
    }

    private static long[] readSpace(File dir) {
        try {
            StatFs sf = new StatFs(dir.getAbsolutePath());
            return new long[]{ sf.getAvailableBytes(), sf.getTotalBytes() };
        } catch (Throwable t) {
            return new long[]{ Math.max(0L, dir.getUsableSpace()), Math.max(0L, dir.getTotalSpace()) };
        }
    }

    private boolean checkWifiConnected() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            Network net = cm.getActiveNetwork();
            if (net == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(net);
            if (caps == null) return false;
            return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                || caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
        } catch (Throwable ignored) {
            return true;
        }
    }

    private Map<String, Object> readAndroidNetworkInfo() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("platform", "android");
        info.put("sdkInt", Build.VERSION.SDK_INT);
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                info.put("transport", "Unknown");
                info.put("validated", false);
                return info;
            }
            Network net = cm.getActiveNetwork();
            if (net == null) {
                info.put("transport", "Offline");
                info.put("validated", false);
                info.put("metered", false);
                return info;
            }
            NetworkCapabilities caps = cm.getNetworkCapabilities(net);
            String transport = "Connected";
            boolean validated = false;
            boolean metered = true;
            if (caps != null) {
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) transport = "Wi-Fi";
                else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) transport = "Cellular";
                else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) transport = "Ethernet";
                else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) transport = "System VPN";
                validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
            }
            info.put("transport", transport);
            info.put("validated", validated);
            info.put("metered", metered);

            LinkProperties lp = cm.getLinkProperties(net);
            if (lp != null) {
                ProxyInfo pi = lp.getHttpProxy();
                if (pi != null && pi.getHost() != null && !pi.getHost().isEmpty()) {
                    info.put("systemProxy", pi.getHost() + ":" + pi.getPort());
                }
            }
        } catch (Throwable ignored) {
            info.put("transport", "Unknown");
        }
        return info;
    }

    private NetworkCompatManager.SecretStore createAndroidSecretStore() {
        final String prefsName = "psi_netcompat_secrets";
        final String keyAlias = "psi_netcompat_aes_key";
        final String transform = "AES/GCM/NoPadding";

        return new NetworkCompatManager.SecretStore() {
            private SecretKey getOrCreateKey() throws Exception {
                KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
                ks.load(null);
                if (ks.containsAlias(keyAlias)) {
                    KeyStore.Entry entry = ks.getEntry(keyAlias, null);
                    if (entry instanceof KeyStore.SecretKeyEntry) {
                        return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
                    }
                }
                KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
                KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                    keyAlias,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build();
                kg.init(spec);
                return kg.generateKey();
            }

            @Override
            public String getSecret(String key) {
                try {
                    SharedPreferences prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE);
                    String packed = prefs.getString(key, "");
                    if (packed == null || packed.isEmpty()) return "";
                    int dot = packed.indexOf(':');
                    if (dot <= 0) return "";
                    byte[] iv = Base64.decode(packed.substring(0, dot), Base64.NO_WRAP);
                    byte[] ct = Base64.decode(packed.substring(dot + 1), Base64.NO_WRAP);
                    Cipher cipher = Cipher.getInstance(transform);
                    cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), new GCMParameterSpec(128, iv));
                    byte[] pt = cipher.doFinal(ct);
                    return new String(pt, StandardCharsets.UTF_8);
                } catch (Throwable ignored) {
                    return "";
                }
            }

            @Override
            public void putSecret(String key, String value) {
                if (value == null || value.isEmpty()) {
                    deleteSecret(key);
                    return;
                }
                try {
                    Cipher cipher = Cipher.getInstance(transform);
                    cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
                    byte[] iv = cipher.getIV();
                    byte[] ct = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
                    String packed = Base64.encodeToString(iv, Base64.NO_WRAP)
                        + ":" + Base64.encodeToString(ct, Base64.NO_WRAP);
                    getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                        .edit()
                        .putString(key, packed)
                        .apply();
                } catch (Throwable ignored) {}
            }

            @Override
            public void deleteSecret(String key) {
                try {
                    getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                        .edit()
                        .remove(key)
                        .apply();
                } catch (Throwable ignored) {}
            }
        };
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (customView != null && webView != null && webView.getWebChromeClient() != null) {
                webView.getWebChromeClient().onHideCustomView();
                return true;
            }
            if (webView != null) {
                try {
                    webView.evaluateJavascript(
                        "(window.__psiHandleBack ? window.__psiHandleBack() : false)",
                        val -> {
                            if (!"true".equals(val)) {
                                moveTaskToBack(true);
                            }
                        }
                    );
                } catch (Throwable t) {
                    moveTaskToBack(true);
                }
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_IMPORT_JSON) {
            ValueCallback<Uri[]> cb = filePathCallback;
            filePathCallback = null;
            if (cb != null) {
                Uri[] results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
                if (results == null && resultCode == RESULT_OK && data != null && data.getData() != null) {
                    results = new Uri[]{data.getData()};
                }
                try { cb.onReceiveValue(results); } catch (Throwable ignored) {}
            }
            return;
        }
        if (requestCode == REQ_EXPORT_JSON) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                    if (out != null) {
                        out.write(pendingExportJson.getBytes(StandardCharsets.UTF_8));
                        out.flush();
                    }
                } catch (Throwable ignored) {}
            }
            pendingExportJson = "";
            return;
        }
        if (requestCode == REQ_NATIVE_PLAYER) {
            if (resultCode == RESULT_OK && data != null && webView != null) {
                try {
                    JSONObject payload = new JSONObject();
                    payload.put("positionMs", data.getLongExtra(NativePlayerActivity.RESULT_POSITION_MS, 0L));
                    payload.put("durationMs", data.getLongExtra(NativePlayerActivity.RESULT_DURATION_MS, 0L));
                    payload.put("episode", data.getStringExtra(NativePlayerActivity.RESULT_EPISODE));
                    payload.put("action", data.getStringExtra(NativePlayerActivity.RESULT_ACTION));
                    payload.put("decoderMode", data.getStringExtra(NativePlayerActivity.RESULT_DECODER_MODE));
                    final String js = "window.__psiOnNativePlayerResult && window.__psiOnNativePlayerResult(" + payload.toString() + ");";
                    runOnUiThread(() -> {
                        try { webView.evaluateJavascript(js, null); } catch (Throwable ignored) {}
                    });
                } catch (Throwable ignored) {}
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onPause() {
        try {
            if (webView != null && webLoaded) {
                webView.evaluateJavascript("window.__psiFlushProgress && window.__psiFlushProgress();", null);
            }
        } catch (Throwable ignored) {}
        super.onPause();
        // Keep WebView network/JS running when background downloads are active so UI/polling stays warm
        if (!DownloadService.isRunning()) {
            try { if (webView != null) webView.onPause(); } catch (Throwable ignored) {}
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            if (webView != null) {
                webView.onResume();
                ensureServerStarted(true);
                if (webLoaded) {
                    webView.evaluateJavascript("window.__psiOnAppResume && window.__psiOnAppResume();", null);
                }
            }
        } catch (Throwable ignored) {}
    }

    private void registerNetworkChangeCallback() {
        if (networkCallback != null) return;
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return;
            networkCallback = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    emitTransportChange();
                }

                @Override
                public void onLost(Network network) {
                    emitTransportChange();
                }

                @Override
                public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                    emitTransportChange();
                }
            };
            cm.registerDefaultNetworkCallback(networkCallback);
        } catch (Throwable ignored) {}
    }

    private void emitTransportChange() {
        try {
            Map<String, Object> info = readAndroidNetworkInfo();
            String key = String.valueOf(info.getOrDefault("transport", ""))
                + "|" + String.valueOf(info.getOrDefault("validated", false))
                + "|" + String.valueOf(info.getOrDefault("systemProxy", ""));
            if (!key.equals(lastTransportKey)) {
                lastTransportKey = key;
                final String t = String.valueOf(info.getOrDefault("transport", "Network"));
                AniCliWebServer.notifyNetworkChanged(t);
                runOnUiThread(() -> {
                    try {
                        if (webView != null && webLoaded) {
                            String safeT = t.replace("'", "");
                            webView.evaluateJavascript("window.__psiOnNetworkChanged && window.__psiOnNetworkChanged('" + safeT + "');", null);
                        }
                    } catch (Throwable ignored) {}
                });
            }
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        captureNotificationIntent(intent);
        flushPendingNotificationIntent();
    }

    private void captureNotificationIntent(Intent intent) {
        if (intent == null) return;
        String route = intent.getStringExtra(DownloadService.EXTRA_ROUTE);
        String action = intent.getStringExtra(DownloadService.EXTRA_ACTION);
        String evJson = intent.getStringExtra(DownloadService.EXTRA_EVENT_JSON);
        if (route != null && !route.isEmpty()) {
            pendingDlNotifRoute = route;
            pendingDlNotifAction = action == null ? "" : action;
            pendingDlNotifEventJson = evJson == null ? "" : evJson;
            intent.removeExtra(DownloadService.EXTRA_ROUTE);
            intent.removeExtra(DownloadService.EXTRA_ACTION);
            intent.removeExtra(DownloadService.EXTRA_EVENT_JSON);
        }
    }

    private void flushPendingNotificationIntent() {
        if (!webLoaded || webView == null) return;
        final String route = pendingDlNotifRoute;
        if (route == null || route.isEmpty()) return;
        final String action = pendingDlNotifAction;
        final String evJson = pendingDlNotifEventJson;
        pendingDlNotifRoute = "";
        pendingDlNotifAction = "";
        pendingDlNotifEventJson = "";
        try {
            JSONObject payload = new JSONObject();
            payload.put("route", route);
            if (action != null && !action.isEmpty()) payload.put("action", action);
            if (evJson != null && !evJson.isEmpty()) payload.put("event", new JSONObject(evJson));
            final String js = "window.__psiOnDownloadNotificationTap && window.__psiOnDownloadNotificationTap(" + payload.toString() + ");";
            webView.post(() -> {
                try {
                    if (webView != null) webView.evaluateJavascript(js, null);
                } catch (Throwable ignored) {}
            });
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onDestroy() {
        try {
            if (networkCallback != null) {
                ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
                if (cm != null) cm.unregisterNetworkCallback(networkCallback);
                networkCallback = null;
            }
        } catch (Throwable ignored) {}
        try {
            HttpResponseCache cache = HttpResponseCache.getInstalled();
            if (cache != null) cache.flush();
        } catch (Throwable ignored) {}
        try {
            if (novelTts != null) {
                novelTts.stop();
                novelTts.shutdown();
                novelTts = null;
                novelTtsReady = false;
            }
        } catch (Throwable ignored) {}
        try {
            if (webView != null) {
                webView.destroy();
                webView = null;
            }
        } catch (Throwable ignored) {}
        try {
            // Keep the local server alive while DownloadService is running background downloads
            if (server != null && !DownloadService.isRunning()) {
                server.stop();
                if (sharedServer == server) {
                    sharedServer = null;
                    sharedServerOriginUrl = "";
                }
                server = null;
            }
        } catch (Throwable ignored) {}
        super.onDestroy();
    }
}
