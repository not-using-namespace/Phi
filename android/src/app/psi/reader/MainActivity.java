package app.psi.reader;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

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
    private volatile boolean serverBooting = false;
    private volatile boolean webLoaded = false;
    private volatile boolean videoModeActive = false;
    private volatile String serverOriginUrl = "";
    private volatile int bootRetryCount = 0;
    private ConnectivityManager.NetworkCallback networkCallback;
    private volatile String lastTransportKey = "";
    private final Map<String, byte[]> apkAssetCache = new ConcurrentHashMap<>();
    private ValueCallback<Uri[]> filePathCallback;
    private String pendingExportJson = "";
    private static final int REQ_IMPORT_JSON = 4101;
    private static final int REQ_EXPORT_JSON = 4102;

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
        public boolean isApp() {
            return true;
        }

        @JavascriptInterface
        public boolean isWifiConnected() {
            return checkWifiConnected();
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
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        try {
            installDiskHttpCache();

            // Start local HTTP server immediately in parallel with WebView initialization
            ensureServerStarted(true);

            rootContainer = new FrameLayout(this);
            rootContainer.setBackgroundColor(Color.parseColor("#140f0a"));

            webView = new WebView(this);
            webView.setBackgroundColor(Color.parseColor("#140f0a"));
            webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);

            WebSettings ws = webView.getSettings();
            ws.setJavaScriptEnabled(true);
            ws.setDomStorageEnabled(true);
            ws.setDatabaseEnabled(true);
            ws.setCacheMode(WebSettings.LOAD_DEFAULT);
            ws.setMediaPlaybackRequiresUserGesture(false);
            ws.setUseWideViewPort(true);
            ws.setLoadWithOverviewMode(true);
            ws.setSupportZoom(true);
            ws.setBuiltInZoomControls(true);
            ws.setDisplayZoomControls(false);
            ws.setSupportMultipleWindows(false);
            ws.setOffscreenPreRaster(true);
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
                        intent.setType("*/*");
                        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain"});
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

        TextView tv = new TextView(this);
        tv.setText("Phi");
        tv.setTextColor(Color.parseColor("#e53935"));
        tv.setTextSize(22f);
        LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tvLp.topMargin = (int) (12 * getResources().getDisplayMetrics().density);
        stack.addView(tv, tvLp);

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

        try { System.setProperty("http.maxConnections", "32"); } catch (Throwable ignored) {}
        final AssetManager am = getAssets();
        final File appRoot = getFilesDir();
        new File(appRoot, "public").mkdirs();

        // Register real Android Internal + Removable SD Card storage volumes & Wi-Fi checker
        AniCliWebServer.configureAndroidBridges(this::detectStorageVolumes, this::checkWifiConnected);
        // Register AndroidKeyStore AES-GCM secret store & read-only network transport diagnostics
        AniCliWebServer.configureNetworkCompatBridges(createAndroidSecretStore(), this::readAndroidNetworkInfo);
        registerNetworkChangeCallback();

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
                final MiniHttpServer srv = AniCliWebServer.startServer(appRoot.toPath(), 0, assets);
                MainActivity.this.server = srv;
                final String url = "http://127.0.0.1:" + srv.getPort() + "/";
                MainActivity.this.serverOriginUrl = url;
                runOnUiThread(() -> {
                    if (webView != null && !webLoaded) {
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
        try { if (webView != null) webView.onPause(); } catch (Throwable ignored) {}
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
            if (webView != null) {
                webView.destroy();
                webView = null;
            }
        } catch (Throwable ignored) {}
        try {
            if (server != null) {
                server.stop();
                server = null;
            }
        } catch (Throwable ignored) {}
        super.onDestroy();
    }
}
