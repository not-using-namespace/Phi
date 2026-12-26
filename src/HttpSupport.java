import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure java.net HTTP/HTTPS utilities (compatible with Desktop JDK 21 and Android API 26+),
 * MangaDex image proxy allowlisting, and tokenized HLS/asset stream proxy.
 */
public final class HttpSupport {
    public static final String BROWSER_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
    public static final String APP_UA = "PhiReader/1.0";

    private static final int MAX_PROXY_ENTRIES = 24000;
    private static final long MAX_IMG_CACHE_BYTES = 16L * 1024 * 1024;
    private static final long IMG_CACHE_TTL_MS = 10 * 60 * 1000L;
    private static final Map<String, ProxyTarget> TOKEN_TO_TARGET = new ConcurrentHashMap<>();
    private static final Map<String, String> KEY_TO_TOKEN = new ConcurrentHashMap<>();
    private static final Pattern URI_ATTR_PATTERN = Pattern.compile("URI=\"([^\"]+)\"");

    private record CachedImage(byte[] bytes, String contentType, long expiresAt) {}
    private record CachedPlaylist(String raw, long expiresAt) {}
    private static final Map<String, CachedImage> IMG_CACHE = new LinkedHashMap<>(64, 0.75f, true);
    private static final Map<String, CachedPlaylist> PLAYLIST_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Long> UNHEALTHY_HOSTS = new ConcurrentHashMap<>();
    private static long imgCacheBytes = 0L;
    private static volatile NetworkCompatManager networkCompat;

    public static void setNetworkCompat(NetworkCompatManager manager) {
        networkCompat = manager;
    }

    public static NetworkCompatManager getNetworkCompat() {
        return networkCompat;
    }

    public static HttpURLConnection openConnection(URL url) throws IOException {
        NetworkCompatManager nc = networkCompat;
        if (nc != null && nc.isGatewayActive()) {
            return nc.openConnection(url);
        }
        return (HttpURLConnection) url.openConnection();
    }

    public record ProxyTarget(String url, String referer, String origin, boolean playlist, boolean vtt, long createdAt) {}

    private HttpSupport() {}

    public static String readUtf8(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    public static void writeUtf8(Path path, String text) throws IOException {
        if (path.getParent() != null) Files.createDirectories(path.getParent());
        Files.write(path, (text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
    }

    public static String urlEncode(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return "";
        }
    }

    public static String urlDecode(String s) {
        try {
            return URLDecoder.decode(s == null ? "" : s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return s == null ? "" : s;
        }
    }

    public static Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> params = new LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) return params;
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            if (eq >= 0) {
                params.put(urlDecode(pair.substring(0, eq)), urlDecode(pair.substring(eq + 1)));
            } else if (!pair.isEmpty()) {
                params.put(urlDecode(pair), "");
            }
        }
        return params;
    }

    public static void sendJson(MiniHttpServer.HttpContext ctx, int status, Object payload) throws IOException {
        byte[] bytes = Json.stringify(payload).getBytes(StandardCharsets.UTF_8);
        ctx.setHeader("Cache-Control", "no-store");
        addCors(ctx);
        ctx.sendBytes(status, "application/json; charset=utf-8", bytes);
    }

    public static void addCors(MiniHttpServer.HttpContext ctx) {
        ctx.setHeader("Access-Control-Allow-Origin", "*");
        ctx.setHeader("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS");
        ctx.setHeader("Access-Control-Allow-Headers", "Content-Type, Range");
    }

    public static HttpURLConnection openFollowingRedirects(
            String urlStr,
            String method,
            String ua,
            String referer,
            String origin,
            String range,
            Duration timeout
    ) throws IOException {
        String cur = urlStr;
        int ms = (int) Math.max(1200, timeout.toMillis());
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection conn = openConnection(new URL(cur));
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod(method);
            conn.setConnectTimeout(Math.min(3500, ms));
            conn.setReadTimeout(ms);
            String lowerUrl = cur.toLowerCase(Locale.ROOT);
            boolean isDynamic = !"GET".equals(method)
                || lowerUrl.contains(".m3u8")
                || lowerUrl.contains("miruro.cx")
                || lowerUrl.contains("graphql.anilist.co")
                || lowerUrl.contains("/api/")
                || lowerUrl.contains("/collections/");
            conn.setUseCaches(!isDynamic);
            conn.setRequestProperty("User-Agent", ua != null ? ua : BROWSER_UA);
            if (referer != null && !referer.isBlank()) conn.setRequestProperty("Referer", referer);
            if (origin != null && !origin.isBlank()) conn.setRequestProperty("Origin", origin);
            if (range != null && !range.isBlank()) conn.setRequestProperty("Range", range);
            conn.setRequestProperty("Accept-Encoding", "identity");
            conn.setRequestProperty("Connection", "keep-alive");

            if ("GET".equals(method)) {
                int code = conn.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = conn.getHeaderField("Location");
                    conn.disconnect();
                    if (loc == null || loc.isBlank()) throw new IOException("Redirect without Location from " + cur);
                    cur = resolveAbsoluteUrl(URI.create(cur), loc);
                    continue;
                }
            }
            return conn;
        }
        throw new IOException("Too many redirects for " + urlStr);
    }

    private static String detectFirewallBlock(String url, byte[] data, String contentType, Map<String, List<String>> headers, int status) {
        String sample = (data == null || data.length == 0)
            ? ""
            : new String(data, 0, Math.min(data.length, 8192), StandardCharsets.UTF_8);
        String sig = NetworkCompatManager.detectFortiGuardSignature(headers, hostOf(url), sample, contentType);
        if (sig != null) {
            return NetworkCompatManager.USER_NETWORK_MESSAGE + " (" + sig + ")";
        }
        String cf = NetworkCompatManager.detectBotProtection(headers, hostOf(url), sample, status);
        if (cf != null) {
            return cf;
        }
        return null;
    }

    private static void logNetError(String url, String category, int httpCode, String message) {
        NetworkCompatManager nc = networkCompat;
        if (nc != null && nc.isDiagnosticsEnabled()) {
            nc.recordRuntimeEvent(hostOf(url), category, httpCode, message);
        }
    }

    static {
        try {
            System.setProperty("http.keepAlive", "true");
            System.setProperty("http.maxConnections", "48");
        } catch (Throwable ignored) {}
    }

    public static byte[] httpGetBytesVerified(String url, String ua, String referer, String origin, Duration timeout)
            throws IOException {
        HttpURLConnection conn = null;
        boolean err = false;
        try {
            conn = openFollowingRedirects(url, "GET", ua, referer, origin, null, timeout);
            int status = conn.getResponseCode();
            if (status >= 400) {
                err = true;
                throw new IOException("HTTP " + status + " from " + NetworkCompatManager.sanitizeUrlForLog(url));
            }
            long expectedLen = conn.getContentLengthLong();
            String ct = conn.getContentType() == null ? "" : conn.getContentType().toLowerCase(Locale.ROOT);
            if (ct.contains("text/html") || ct.contains("application/xhtml")) {
                err = true;
                throw new IOException("Unexpected HTML response instead of media from " + hostOf(url));
            }
            try (InputStream stream = conn.getInputStream()) {
                int hint = (expectedLen > 0 && expectedLen <= 16L * 1024L * 1024L) ? (int) expectedLen : 65536;
                byte[] data = stream != null ? readAll(stream, hint) : new byte[0];
                if (expectedLen > 0 && data.length != expectedLen) {
                    err = true;
                    throw new IOException("Truncated media segment: got " + data.length + " of " + expectedLen + " bytes");
                }
                if (data.length == 0) {
                    err = true;
                    throw new IOException("Empty media segment from " + hostOf(url));
                }
                return data;
            }
        } catch (IOException e) {
            err = true;
            throw e;
        } finally {
            if (err && conn != null) conn.disconnect();
        }
    }

    public static long[] probeRangeSupport(String url, String ua, String referer, String origin, Duration timeout) {
        HttpURLConnection conn = null;
        try {
            conn = openFollowingRedirects(url, "GET", ua, referer, origin, "bytes=0-0", timeout);
            int status = conn.getResponseCode();
            if (status == 206) {
                String cr = conn.getHeaderField("Content-Range");
                if (cr != null) {
                    int slash = cr.lastIndexOf('/');
                    if (slash >= 0) {
                        String totalStr = cr.substring(slash + 1).trim();
                        if (!totalStr.equals("*")) {
                            return new long[] { 1L, Long.parseLong(totalStr) };
                        }
                    }
                }
            }
            long cl = conn.getContentLengthLong();
            return new long[] { 0L, cl > 0 ? cl : -1L };
        } catch (Exception ignored) {
            return new long[] { 0L, -1L };
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public static long httpGetRangeToFile(
            String url, String ua, String referer, String origin,
            long start, long end, java.io.RandomAccessFile raf,
            Duration timeout, java.util.concurrent.atomic.AtomicLong progressCounter
    ) throws IOException {
        HttpURLConnection conn = null;
        boolean err = false;
        try {
            String range = (start >= 0 && end >= start) ? ("bytes=" + start + "-" + end) : null;
            conn = openFollowingRedirects(url, "GET", ua, referer, origin, range, timeout);
            int status = conn.getResponseCode();
            if (status >= 400) {
                err = true;
                throw new IOException("HTTP " + status + " from " + NetworkCompatManager.sanitizeUrlForLog(url));
            }
            if (range != null && status != 206) {
                err = true;
                throw new IOException("Server did not honor byte range (HTTP " + status + ")");
            }
            long expected = (end >= start && start >= 0) ? (end - start + 1L) : conn.getContentLengthLong();
            long written = 0L;
            byte[] buf = new byte[65536];
            try (InputStream in = conn.getInputStream()) {
                int n;
                while ((n = in.read(buf)) != -1) {
                    synchronized (raf) {
                        raf.seek(Math.max(0L, start) + written);
                        raf.write(buf, 0, n);
                    }
                    written += n;
                    if (progressCounter != null) progressCounter.addAndGet(n);
                }
            }
            if (expected > 0 && written != expected) {
                err = true;
                throw new IOException("Truncated range: got " + written + " of " + expected + " bytes");
            }
            return written;
        } catch (IOException e) {
            err = true;
            throw e;
        } finally {
            if (err && conn != null) conn.disconnect();
        }
    }

    public static byte[] httpGetBytes(String url, String ua, String referer, String origin, Duration timeout)
            throws IOException {
        boolean allowRetry = timeout.toMillis() >= 5000L;
        int maxAttempts = allowRetry ? 2 : 1;
        IOException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            Duration attemptTimeout = (allowRetry && attempt == 1)
                ? Duration.ofMillis(Math.min(timeout.toMillis(), 4500L))
                : timeout;
            HttpURLConnection conn = null;
            boolean err = false;
            try {
                conn = openFollowingRedirects(url, "GET", ua, referer, origin, null, attemptTimeout);
                int status = conn.getResponseCode();
                try (InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream()) {
                    byte[] data = stream != null ? readAll(stream) : new byte[0];
                    String blocked = detectFirewallBlock(url, data, conn.getContentType(), conn.getHeaderFields(), status);
                    if (blocked != null) {
                        err = true;
                        String bcat = blocked.toLowerCase(Locale.ROOT).contains("cloudflare") ? "CLOUDFLARE_BOT" : "POSSIBLE_FILTERING";
                        logNetError(url, bcat, status, blocked);
                        throw new IOException(blocked);
                    }
                    if (status >= 400) {
                        err = true;
                        String cat = status == 407 ? "PROXY_ERROR" : (status >= 500 ? "PROVIDER_DOWN" : "HTTP_ERROR");
                        String safeUrl = NetworkCompatManager.sanitizeUrlForLog(url);
                        logNetError(url, cat, status, "HTTP " + status + " from " + hostOf(url));
                        throw new IOException("HTTP " + status + " from " + safeUrl);
                    }
                    return data;
                }
            } catch (IOException e) {
                err = true;
                last = e;
                String em = e.getMessage() == null ? "" : e.getMessage().toLowerCase(Locale.ROOT);
                boolean transientNet = e instanceof java.net.SocketTimeoutException
                    || e instanceof java.net.ConnectException
                    || em.contains("timed out");
                if (attempt >= maxAttempts || !transientNet || em.contains("fortiguard")) {
                    if (!em.contains("fortiguard") && !em.startsWith("http ")) {
                        String cat = e instanceof java.net.UnknownHostException ? "DNS_FAILURE"
                            : (e instanceof javax.net.ssl.SSLException ? "TLS_ERROR"
                                : (transientNet ? "TIMEOUT" : "API_FAILURE"));
                        logNetError(url, cat, 0, e.getMessage());
                    }
                    throw e;
                }
            } finally {
                if (err && conn != null) conn.disconnect();
            }
        }
        throw last != null ? last : new IOException("Network error contacting " + url);
    }

    public static String httpGetText(String url, String ua, String referer, String origin, Duration timeout)
            throws IOException {
        return new String(httpGetBytes(url, ua, referer, origin, timeout), StandardCharsets.UTF_8);
    }

    /**
     * Probes the first bytes of a media segment to verify CDN reachability (e.g., catch HTTP 403/timeout before playback).
     */
    public static int httpProbeSegment(String url, String ua, String referer, String origin, Duration timeout)
            throws IOException {
        String[] ranges = { "bytes=0-63", null };
        for (int attempt = 0; attempt < ranges.length; attempt++) {
            String range = ranges[attempt];
            HttpURLConnection conn = openFollowingRedirects(url, "GET", ua, referer, origin, range, timeout);
            boolean err = false;
            try {
                int status = conn.getResponseCode();
                if (attempt == 0 && (status == 405 || status == 416 || status == 501)) {
                    err = true;
                    continue;
                }
                if (status >= 400) {
                    err = true;
                    throw new IOException("HTTP " + status + " from " + NetworkCompatManager.sanitizeUrlForLog(url));
                }
                try (InputStream in = conn.getInputStream()) {
                    if (in != null) {
                        byte[] buf = new byte[64];
                        if (range == null) {
                            err = true; // abort full-body fetch cleanly after confirming readable bytes
                            in.read(buf, 0, 1);
                        } else {
                            int n = 0;
                            while (n < buf.length) {
                                int r = in.read(buf, n, buf.length - n);
                                if (r < 0) break;
                                n += r;
                            }
                        }
                    }
                }
                markHostHealthy(url);
                return status;
            } catch (IOException e) {
                err = true;
                throw e;
            } finally {
                if (err) conn.disconnect();
            }
        }
        throw new IOException("Failed to probe segment " + url);
    }

    /**
     * Lightweight non-destructive probe verifying a manga/manhwa/manhua page image URL actually returns image bytes
     * (and not a 403/5xx/HTML block page/captive portal).
     */
    public static int httpProbeImage(String url, String ua, String referer, String origin, Duration timeout)
            throws IOException {
        String[] ranges = { "bytes=0-63", null };
        for (int attempt = 0; attempt < ranges.length; attempt++) {
            String range = ranges[attempt];
            HttpURLConnection conn = openFollowingRedirects(url, "GET", ua, referer, origin, range, timeout);
            boolean err = false;
            try {
                int status = conn.getResponseCode();
                String ct = conn.getContentType() == null ? "" : conn.getContentType().toLowerCase(Locale.ROOT);
                if (attempt == 0 && (status == 405 || status == 416 || status == 501)) {
                    err = true;
                    continue;
                }
                if (status >= 400 || ct.contains("text/html") || ct.contains("application/xhtml")) {
                    byte[] sample = new byte[0];
                    try (InputStream s = status >= 400 ? conn.getErrorStream() : conn.getInputStream()) {
                        if (s != null) {
                            byte[] buf = new byte[4096];
                            int off = 0;
                            while (off < buf.length) {
                                int r = s.read(buf, off, buf.length - off);
                                if (r < 0) break;
                                off += r;
                            }
                            sample = Arrays.copyOf(buf, off);
                        }
                    } catch (IOException ignored) {}
                    String blocked = detectFirewallBlock(url, sample, ct, conn.getHeaderFields(), status);
                    err = true;
                    if (blocked != null) throw new IOException(blocked);
                    if (status >= 400) throw new IOException("HTTP " + status + " from " + NetworkCompatManager.sanitizeUrlForLog(url));
                    throw new IOException("Unsupported format: received HTML instead of image from " + hostOf(url));
                }
                byte[] magic = new byte[16];
                int readN = 0;
                try (InputStream in = conn.getInputStream()) {
                    if (in != null) {
                        while (readN < magic.length) {
                            int r = in.read(magic, readN, magic.length - readN);
                            if (r < 0) break;
                            readN += r;
                        }
                        if (range == null) err = true;
                    }
                }
                if (readN == 0) {
                    err = true;
                    throw new IOException("Empty image response from " + hostOf(url));
                }
                boolean looksImgMime = ct.startsWith("image/") || ct.contains("octet-stream") || ct.isEmpty();
                boolean looksImgMagic = hasImageMagic(magic, readN);
                if (!looksImgMime && !looksImgMagic) {
                    err = true;
                    throw new IOException("Unsupported format: unexpected content type " + ct + " from " + hostOf(url));
                }
                if (readN >= 5 && magic[0] == '<' && (magic[1] == '!' || magic[1] == 'h' || magic[1] == 'H')) {
                    err = true;
                    throw new IOException("Unsupported format: received HTML instead of image from " + hostOf(url));
                }
                markHostHealthy(url);
                return status;
            } catch (IOException e) {
                err = true;
                throw e;
            } finally {
                if (err) conn.disconnect();
            }
        }
        throw new IOException("Failed to probe image " + url);
    }

    /**
     * Lightweight subtitle availability check (confirms VTT/SRT URL responds cleanly without HTML block pages).
     */
    public static boolean httpProbeSubtitle(String url, String ua, String referer, String origin, Duration timeout) {
        HttpURLConnection conn = null;
        try {
            conn = openFollowingRedirects(url, "GET", ua, referer, origin, "bytes=0-255", timeout);
            int status = conn.getResponseCode();
            if (status >= 400) return false;
            String ct = conn.getContentType() == null ? "" : conn.getContentType().toLowerCase(Locale.ROOT);
            if (ct.contains("text/html") || ct.contains("application/xhtml")) return false;
            try (InputStream in = conn.getInputStream()) {
                if (in == null) return false;
                byte[] buf = new byte[256];
                int n = in.read(buf);
                if (n <= 0) return false;
                String head = new String(buf, 0, n, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
                return !head.contains("fortiguard") && !head.contains("<!doctype html") && !head.contains("<html");
            }
        } catch (IOException e) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    static boolean hasImageMagic(byte[] b, int len) {
        if (len < 4) return false;
        // JPEG
        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return true;
        // PNG
        if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return true;
        // GIF
        if (b[0] == 'G' && b[1] == 'I' && b[2] == 'F') return true;
        // WEBP (RIFF....WEBP)
        if (len >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return true;
        // AVIF / HEIF (ftyp)
        if (len >= 8 && b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p') return true;
        return false;
    }

    public record HttpResponseData(int status, String body) {}

    public static HttpResponseData httpRequest(
            String method,
            String url,
            Map<String, String> headers,
            byte[] bodyBytes,
            Duration timeout
    ) throws IOException {
        int ms = (int) Math.max(3000, timeout.toMillis());
        HttpURLConnection conn = openConnection(new URL(url));
        conn.setRequestMethod(method);
        conn.setConnectTimeout(Math.min(7000, ms));
        conn.setReadTimeout(ms);
        conn.setRequestProperty("User-Agent", APP_UA);
        conn.setRequestProperty("Accept", "application/json");
        if (headers != null) {
            for (Map.Entry<String, String> h : headers.entrySet()) {
                if (h.getKey() != null && h.getValue() != null) {
                    conn.setRequestProperty(h.getKey(), h.getValue());
                }
            }
        }
        if (bodyBytes != null) {
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bodyBytes);
            }
        }
        try {
            int status = conn.getResponseCode();
            InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String respBody = stream != null ? new String(readAll(stream), StandardCharsets.UTF_8) : "";
            return new HttpResponseData(status, respBody);
        } finally {
            conn.disconnect();
        }
    }

    public static String httpPostJson(String url, String jsonBody, Duration timeout) throws IOException {
        IOException last = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            if (attempt > 0) {
                try { Thread.sleep(250); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
            }
            int ms = (int) Math.max(3000, timeout.toMillis());
            HttpURLConnection conn = openConnection(new URL(url));
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(ms);
            conn.setReadTimeout(ms);
            conn.setRequestProperty("User-Agent", APP_UA);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Accept", "application/json");
            byte[] payload = jsonBody.getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
            }
            try {
                int status = conn.getResponseCode();
                InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
                String body = stream != null ? new String(readAll(stream), StandardCharsets.UTF_8) : "";
                if (status >= 400) {
                    throw new IOException("HTTP " + status + " from " + url + ": " + body);
                }
                return body;
            } catch (java.net.UnknownHostException e) {
                last = e;
            } finally {
                conn.disconnect();
            }
        }
        throw last != null ? last : new IOException("Network error contacting " + url);
    }

    public static String registerProxyTarget(String url, String referer, String origin, boolean playlist, boolean vtt) {
        if (url == null || url.isBlank()) return "";
        String key = (playlist ? "P|" : (vtt ? "V|" : "A|")) + url + "|" + safe(referer) + "|" + safe(origin);
        String existing = KEY_TO_TOKEN.get(key);
        if (existing != null && TOKEN_TO_TARGET.containsKey(existing)) {
            return existing;
        }
        if (TOKEN_TO_TARGET.size() > MAX_PROXY_ENTRIES) {
            trimOldTokens();
        }
        String token = shortHash(key);
        TOKEN_TO_TARGET.put(token, new ProxyTarget(url, safe(referer), safe(origin), playlist, vtt, System.currentTimeMillis()));
        KEY_TO_TOKEN.put(key, token);
        return token;
    }

    public static void cachePlaylist(String url, String referer, String origin, String raw) {
        if (url == null || url.isBlank() || raw == null || raw.isBlank()) return;
        String key = url + "|" + safe(referer) + "|" + safe(origin);
        if (PLAYLIST_CACHE.size() > 256) {
            long now = System.currentTimeMillis();
            PLAYLIST_CACHE.entrySet().removeIf(e -> now > e.getValue().expiresAt());
        }
        PLAYLIST_CACHE.put(key, new CachedPlaylist(raw, System.currentTimeMillis() + 45_000L));
    }

    public static void cachePinnedPlaylist(String url, String referer, String origin, String raw) {
        if (url == null || url.isBlank() || raw == null || raw.isBlank()) return;
        String key = url + "|" + safe(referer) + "|" + safe(origin);
        PLAYLIST_CACHE.put(key, new CachedPlaylist(raw, System.currentTimeMillis() + 3L * 3600_000L));
    }

    public static void markHostUnhealthy(String urlOrHost) {
        markHostUnhealthy(urlOrHost, 45_000L);
    }

    public static void markHostUnhealthy(String urlOrHost, long ttlMs) {
        if (urlOrHost == null || urlOrHost.isBlank()) return;
        String host = extractHost(urlOrHost);
        if (!host.isEmpty()) {
            UNHEALTHY_HOSTS.put(host, System.currentTimeMillis() + Math.max(10_000L, ttlMs));
        }
    }

    public static void clearUnhealthyHosts() {
        UNHEALTHY_HOSTS.clear();
    }

    public static void markHostHealthy(String urlOrHost) {
        if (urlOrHost == null || urlOrHost.isBlank()) return;
        String host = extractHost(urlOrHost);
        if (!host.isEmpty()) {
            UNHEALTHY_HOSTS.remove(host);
        }
    }

    public static String hostOf(String urlOrHost) {
        return urlOrHost == null ? "" : extractHost(urlOrHost);
    }

    public static boolean isHostUnhealthy(String urlOrHost) {
        String host = extractHost(urlOrHost);
        if (host.isEmpty()) return false;
        Long until = UNHEALTHY_HOSTS.get(host);
        if (until == null) return false;
        if (System.currentTimeMillis() > until) {
            UNHEALTHY_HOSTS.remove(host);
            return false;
        }
        return true;
    }

    private static String extractHost(String urlOrHost) {
        try {
            if (urlOrHost.contains("://")) {
                String h = URI.create(urlOrHost).getHost();
                return h == null ? "" : h.toLowerCase(Locale.ROOT);
            }
            return urlOrHost.trim().toLowerCase(Locale.ROOT);
        } catch (Exception e) {
            return "";
        }
    }

    public static ProxyTarget resolveToken(String token) {
        return token == null ? null : TOKEN_TO_TARGET.get(token);
    }

    public static void handleProxyM3u8(MiniHttpServer.HttpContext ctx) throws IOException {
        Map<String, String> q = parseQuery(ctx.rawQuery());
        ProxyTarget target = resolveToken(q.get("t"));
        if (target == null) {
            sendJson(ctx, 404, Map.of("error", "Unknown or expired stream token"));
            return;
        }
        try {
            String key = target.url() + "|" + safe(target.referer()) + "|" + safe(target.origin());
            CachedPlaylist cached = PLAYLIST_CACHE.get(key);
            String raw;
            if (cached != null && System.currentTimeMillis() <= cached.expiresAt()) {
                raw = cached.raw();
            } else {
                raw = httpGetText(target.url(), BROWSER_UA, target.referer(), target.origin(), Duration.ofSeconds(8));
                if (raw.contains("#EXTM3U")) {
                    PLAYLIST_CACHE.put(key, new CachedPlaylist(raw, System.currentTimeMillis() + 45_000L));
                }
            }
            String rewritten = rewriteM3u8(raw, target.url(), target.referer(), target.origin());
            ctx.setHeader("Cache-Control", "no-store");
            addCors(ctx);
            ctx.sendBytes(200, "application/vnd.apple.mpegurl; charset=utf-8", rewritten.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            markHostUnhealthy(target.url());
            sendJson(ctx, 502, Map.of("error", "Failed to fetch playlist: " + NetworkCompatManager.sanitizeTextForLog(e.getMessage())));
        }
    }

    public static void handleProxyAsset(MiniHttpServer.HttpContext ctx) throws IOException {
        Map<String, String> q = parseQuery(ctx.rawQuery());
        String tok = q.get("t");
        ProxyTarget target = resolveToken(tok);
        if (target == null) {
            sendJson(ctx, 404, Map.of("error", "Unknown or expired asset token"));
            return;
        }
        String range = ctx.header("range");
        boolean bypassCache = q.containsKey("_r");
        if (!target.vtt() && !target.playlist() && range == null && !bypassCache) {
            CachedImage cached = getCachedImage("tok:" + tok);
            if (cached != null) {
                addCors(ctx);
                ctx.setHeader("Cache-Control", "public, max-age=3600");
                ctx.sendBytes(200, cached.contentType(), cached.bytes());
                return;
            }
        }

        String lowerTargetUrl = target.url() != null ? target.url().toLowerCase(Locale.ROOT) : "";
        int qPos = lowerTargetUrl.indexOf('?');
        String targetPath = qPos >= 0 ? lowerTargetUrl.substring(0, qPos) : lowerTargetUrl;
        boolean looksLikeImage = !target.vtt() && !target.playlist() && range == null
            && (targetPath.endsWith(".jpg") || targetPath.endsWith(".jpeg") || targetPath.endsWith(".png")
                || targetPath.endsWith(".webp") || targetPath.endsWith(".gif") || targetPath.endsWith(".avif"));
        boolean looksLikeMediaSeg = !target.vtt() && !target.playlist() && range == null && !looksLikeImage
            && (targetPath.endsWith(".ts") || targetPath.endsWith(".m4s") || targetPath.endsWith(".aac")
                || targetPath.endsWith(".key") || targetPath.endsWith(".cmfv") || targetPath.endsWith(".cmfa")
                || targetPath.contains("seg-") || targetPath.contains("/hls/"));
        int maxAttempts = (looksLikeMediaSeg || looksLikeImage) ? 3 : 2;

        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            HttpURLConnection conn = null;
            boolean closeUpstream = false;
            boolean streamingStarted = false;
            try {
                String ua = target.url().contains("atsu.moe") ? APP_UA : BROWSER_UA;
                conn = openFollowingRedirects(target.url(), "GET", ua, target.referer(), target.origin(), range, Duration.ofSeconds(18));
                int status = conn.getResponseCode();
                addCors(ctx);
                if (target.vtt() && status < 400) {
                    try (InputStream in = conn.getInputStream()) {
                        String rawVtt = in != null ? new String(readAll(in), StandardCharsets.UTF_8) : "";
                        String cleanVtt = normalizeVttPositions(rawVtt);
                        ctx.setHeader("Cache-Control", "no-store");
                        streamingStarted = true;
                        ctx.sendBytes(200, "text/vtt; charset=utf-8", cleanVtt.getBytes(StandardCharsets.UTF_8));
                        return;
                    }
                }
                String ct = target.vtt() ? "text/vtt; charset=utf-8" : conn.getContentType();
                String lowCt = ct != null ? ct.toLowerCase(Locale.ROOT) : "";
                long len = conn.getContentLengthLong();
                boolean isMediaSegType = status == 200 && range == null && !target.playlist() && !target.vtt()
                    && (looksLikeMediaSeg || lowCt.contains("mp2t") || lowCt.contains("iso.segment") || lowCt.contains("octet-stream"))
                    && (len < 0 || len <= 10_000_000L);
                boolean isCacheableImg = status == 200 && range == null && !target.playlist() && !looksLikeMediaSeg
                    && lowCt.startsWith("image/")
                    && (len < 0 || len <= 6_000_000L);

                try (InputStream in = status >= 400 ? conn.getErrorStream() : conn.getInputStream()) {
                    if (status >= 400) {
                        closeUpstream = true;
                        if (!target.vtt() && (status == 403 || status >= 500)) {
                            markHostUnhealthy(target.url());
                        }
                    }
                    if (in == null) {
                        streamingStarted = true;
                        if (ct != null && !ct.trim().isEmpty()) ctx.setHeader("Content-Type", ct);
                        ctx.sendEmpty(status);
                        return;
                    } else if (isMediaSegType) {
                        ByteArrayOutputStream segBuf = new ByteArrayOutputStream(len > 0 ? (int) Math.min(len, 10_000_000L) : 262144);
                        byte[] tmp = new byte[16384];
                        int n;
                        int totalRead = 0;
                        boolean exceeded = false;
                        while ((n = in.read(tmp)) != -1) {
                            totalRead += n;
                            if (totalRead > 10_000_000) {
                                exceeded = true;
                                break;
                            }
                            segBuf.write(tmp, 0, n);
                        }
                        if (!exceeded) {
                            if (len >= 0 && totalRead != len) {
                                closeUpstream = true;
                                if (attempt + 1 < maxAttempts) continue;
                                sendJson(ctx, 502, Map.of("error", "Truncated media segment (" + totalRead + "/" + len + ")"));
                                return;
                            }
                            byte[] segBytes = segBuf.toByteArray();
                            if (ct != null && !ct.trim().isEmpty()) ctx.setHeader("Content-Type", ct);
                            ctx.setHeader("Cache-Control", "no-store");
                            streamingStarted = true;
                            ctx.sendBytes(200, ct, segBytes);
                            return;
                        }
                        // Segment unexpectedly >10MB: fall back to direct streaming with already-read prefix
                        if (ct != null && !ct.trim().isEmpty()) ctx.setHeader("Content-Type", ct);
                        String cr = conn.getHeaderField("Content-Range");
                        if (cr != null) ctx.setHeader("Content-Range", cr);
                        String ar = conn.getHeaderField("Accept-Ranges");
                        if (ar != null) ctx.setHeader("Accept-Ranges", ar);
                        streamingStarted = true;
                        InputStream combined = new SequenceInputStream(new ByteArrayInputStream(segBuf.toByteArray()), in);
                        ctx.sendStream(status, len, combined);
                        return;
                    } else if (isCacheableImg) {
                        byte[] imgBytes = readAll(in);
                        // Reject truncated upstream images before caching so manhwa strips never cut off mid-panel
                        if (imgBytes.length == 0 || (len > 0 && imgBytes.length != len)) {
                            closeUpstream = true;
                            if (attempt + 1 < maxAttempts) continue;
                            ctx.setHeader("Cache-Control", "no-store");
                            sendJson(ctx, 502, Map.of("error", "Incomplete image (" + imgBytes.length + "/" + len + ")"));
                            return;
                        }
                        if (imgBytes.length <= 4_000_000) {
                            putCachedImage("tok:" + tok, imgBytes, ct);
                        }
                        ctx.setHeader("Cache-Control", "public, max-age=3600");
                        streamingStarted = true;
                        ctx.sendBytes(200, ct, imgBytes);
                        return;
                    } else {
                        if (ct != null && !ct.trim().isEmpty()) {
                            ctx.setHeader("Content-Type", ct);
                            if (lowCt.startsWith("image/")) {
                                ctx.setHeader("Cache-Control", "public, max-age=3600");
                            }
                        }
                        String cr = conn.getHeaderField("Content-Range");
                        if (cr != null) ctx.setHeader("Content-Range", cr);
                        String ar = conn.getHeaderField("Accept-Ranges");
                        if (ar != null) ctx.setHeader("Accept-Ranges", ar);
                        streamingStarted = true;
                        ctx.sendStream(status, len, in);
                        return;
                    }
                }
            } catch (Exception e) {
                closeUpstream = true;
                if (!streamingStarted && attempt + 1 < maxAttempts) {
                    continue;
                }
                if (!streamingStarted) {
                    if (!target.vtt()) markHostUnhealthy(target.url());
                    sendJson(ctx, 502, Map.of("error", "Asset proxy error: " + NetworkCompatManager.sanitizeTextForLog(e.getMessage())));
                }
                return;
            } finally {
                if (conn != null && closeUpstream) conn.disconnect();
            }
        }
    }

    public static void handleMangaImageProxy(MiniHttpServer.HttpContext ctx) throws IOException {
        Map<String, String> q = parseQuery(ctx.rawQuery());
        String rawUrl = q.get("url");
        if (rawUrl == null || rawUrl.isBlank()) {
            sendJson(ctx, 400, Map.of("error", "Missing url"));
            return;
        }
        URI uri;
        try {
            uri = URI.create(rawUrl);
        } catch (Exception e) {
            sendJson(ctx, 400, Map.of("error", "Invalid url"));
            return;
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (!isAllowedMangaImageHost(host)) {
            sendJson(ctx, 403, Map.of("error", "Host not allowlisted for manga proxy"));
            return;
        }
        boolean bypassCache = q.containsKey("_r");
        CachedImage cached = bypassCache ? null : getCachedImage("url:" + rawUrl);
        if (cached != null) {
            addCors(ctx);
            ctx.setHeader("Cache-Control", "public, max-age=3600");
            ctx.sendBytes(200, cached.contentType(), cached.bytes());
            return;
        }
        for (int attempt = 0; attempt < 3; attempt++) {
        HttpURLConnection conn = null;
        boolean closeUpstream = false;
        try {
            conn = openFollowingRedirects(rawUrl, "GET", APP_UA, null, null, null, Duration.ofSeconds(15));
            int status = conn.getResponseCode();
            addCors(ctx);
            String ct = conn.getContentType();
            String finalCt = (ct != null && !ct.isBlank()) ? ct : "image/jpeg";
            ctx.setHeader("Content-Type", finalCt);
            ctx.setHeader("Cache-Control", "public, max-age=3600");
            long len = conn.getContentLengthLong();
            try (InputStream in = status >= 400 ? conn.getErrorStream() : conn.getInputStream()) {
                if (status >= 400 || (ct != null && ct.toLowerCase(Locale.ROOT).contains("text/html"))) {
                    closeUpstream = true;
                    byte[] errData = in != null ? readAll(in) : new byte[0];
                    String blocked = detectFirewallBlock(rawUrl, errData, finalCt, conn.getHeaderFields(), status);
                    if (blocked != null) {
                        logNetError(rawUrl, blocked.toLowerCase(Locale.ROOT).contains("cloudflare") ? "CLOUDFLARE_BOT" : "POSSIBLE_FILTERING", status, blocked);
                        sendJson(ctx, 502, Map.of("error", blocked));
                        return;
                    }
                    if (status >= 400) {
                        if (status >= 500 || status == 403) markHostUnhealthy(rawUrl, 30_000L);
                        logNetError(rawUrl, status >= 500 ? "PROVIDER_DOWN" : "HTTP_ERROR", status, "HTTP " + status + " image from " + host);
                        sendJson(ctx, status, Map.of("error", "HTTP " + status + " from " + host));
                        return;
                    }
                    sendJson(ctx, 502, Map.of("error", "Unsupported format: received HTML instead of image from " + host));
                    return;
                }
                if (in == null) {
                    ctx.sendEmpty(status);
                    return;
                } else if (status == 200 && (len < 0 || len <= 6_000_000L)) {
                    byte[] imgBytes = readAll(in);
                    if (imgBytes.length == 0 || (len > 0 && imgBytes.length != len)) {
                        closeUpstream = true;
                        if (attempt + 1 < 3) continue;
                        ctx.setHeader("Cache-Control", "no-store");
                        sendJson(ctx, 502, Map.of("error", "Incomplete image (" + imgBytes.length + "/" + len + ")"));
                        return;
                    }
                    if (imgBytes.length <= 4_000_000) {
                        putCachedImage("url:" + rawUrl, imgBytes, finalCt);
                    }
                    ctx.sendBytes(200, finalCt, imgBytes);
                    return;
                } else {
                    ctx.sendStream(status, len, in);
                    return;
                }
            }
        } catch (Exception e) {
            closeUpstream = true;
            if (attempt + 1 < 3) continue;
            sendJson(ctx, 502, Map.of("error", "Manga image fetch failed: " + NetworkCompatManager.sanitizeTextForLog(e.getMessage())));
            return;
        } finally {
            if (conn != null && closeUpstream) conn.disconnect();
        }
        }
    }

    private static synchronized CachedImage getCachedImage(String key) {
        CachedImage e = IMG_CACHE.get(key);
        if (e == null) return null;
        if (System.currentTimeMillis() > e.expiresAt()) {
            IMG_CACHE.remove(key);
            imgCacheBytes -= e.bytes().length;
            return null;
        }
        return e;
    }

    private static synchronized void putCachedImage(String key, byte[] bytes, String ct) {
        if (bytes == null || bytes.length == 0 || bytes.length > 1_500_000) return;
        CachedImage prev = IMG_CACHE.remove(key);
        if (prev != null) imgCacheBytes -= prev.bytes().length;
        IMG_CACHE.put(key, new CachedImage(bytes, ct != null ? ct : "image/jpeg", System.currentTimeMillis() + IMG_CACHE_TTL_MS));
        imgCacheBytes += bytes.length;
        Iterator<Map.Entry<String, CachedImage>> it = IMG_CACHE.entrySet().iterator();
        while ((imgCacheBytes > MAX_IMG_CACHE_BYTES || IMG_CACHE.size() > 128) && it.hasNext()) {
            Map.Entry<String, CachedImage> eldest = it.next();
            imgCacheBytes -= eldest.getValue().bytes().length;
            it.remove();
        }
    }

    private static boolean isAllowedMangaImageHost(String host) {
        return host.equals("uploads.mangadex.org")
            || host.equals("mangadex.org")
            || host.endsWith(".mangadex.network")
            || host.endsWith(".anilist.co");
    }

    public static String rewriteM3u8(String content, String baseUrl, String referer, String origin) {
        URI base = URI.create(baseUrl);
        String[] lines = content.replace("\r\n", "\n").split("\n", -1);
        StringBuilder out = new StringBuilder(content.length() + 512);
        boolean nextLineIsStreamPlaylist = false;

        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                out.append('\n');
                continue;
            }
            if (trimmed.startsWith("#")) {
                if (trimmed.startsWith("#EXT-X-STREAM-INF:")) {
                    nextLineIsStreamPlaylist = true;
                }
                if (trimmed.contains("URI=\"")) {
                    boolean subPlaylistAttr = trimmed.startsWith("#EXT-X-MEDIA:");
                    Matcher m = URI_ATTR_PATTERN.matcher(trimmed);
                    StringBuilder sb = new StringBuilder();
                    while (m.find()) {
                        String abs = resolveAbsoluteUrl(base, m.group(1));
                        boolean isPl = subPlaylistAttr || abs.contains(".m3u8");
                        String tok = registerProxyTarget(abs, referer, origin, isPl, false);
                        String proxied = (isPl ? "/api/proxy/m3u8?t=" : "/api/proxy/asset?t=") + tok;
                        m.appendReplacement(sb, Matcher.quoteReplacement("URI=\"" + proxied + "\""));
                    }
                    m.appendTail(sb);
                    out.append(sb).append('\n');
                } else {
                    out.append(line).append('\n');
                }
            } else {
                String abs = resolveAbsoluteUrl(base, trimmed);
                boolean isPlaylist = nextLineIsStreamPlaylist || abs.toLowerCase(Locale.ROOT).contains(".m3u8");
                nextLineIsStreamPlaylist = false;
                String tok = registerProxyTarget(abs, referer, origin, isPlaylist, false);
                out.append(isPlaylist ? "/api/proxy/m3u8?t=" : "/api/proxy/asset?t=").append(tok).append('\n');
            }
        }
        return out.toString();
    }

    public static String normalizeVttPositions(String vtt) {
        if (vtt == null || vtt.isEmpty()) return "";
        String[] lines = vtt.replace("\r\n", "\n").split("\n", -1);
        StringBuilder out = new StringBuilder(vtt.length());
        for (String line : lines) {
            if (line.contains("-->")) {
                String cleaned = line.replaceAll("\\s+(?:line|position|align|vertical):\\S+", "");
                out.append(cleaned).append('\n');
            } else {
                out.append(line).append('\n');
            }
        }
        return out.toString();
    }

    public static String resolveAbsoluteUrl(URI base, String ref) {
        if (ref.startsWith("http://") || ref.startsWith("https://")) return ref;
        if (ref.startsWith("//")) return base.getScheme() + ":" + ref;
        return base.resolve(ref).toString();
    }

    public static String mimeType(String filename) {
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".html")) return "text/html; charset=utf-8";
        if (lower.endsWith(".css")) return "text/css; charset=utf-8";
        if (lower.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (lower.endsWith(".json")) return "application/json; charset=utf-8";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".avif")) return "image/avif";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".vtt")) return "text/vtt; charset=utf-8";
        return "application/octet-stream";
    }

    public static byte[] readAll(InputStream in) throws IOException {
        return readAll(in, 65536);
    }

    public static byte[] readAll(InputStream in, int sizeHint) throws IOException {
        int init = sizeHint > 0 && sizeHint <= 16 * 1024 * 1024 ? sizeHint : 65536;
        ByteArrayOutputStream out = new ByteArrayOutputStream(init);
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private static synchronized void trimOldTokens() {
        List<Map.Entry<String, ProxyTarget>> entries = new ArrayList<>(TOKEN_TO_TARGET.entrySet());
        entries.sort(Comparator.comparingLong(e -> e.getValue().createdAt()));
        int toRemove = entries.size() / 2;
        for (int i = 0; i < toRemove; i++) {
            TOKEN_TO_TARGET.remove(entries.get(i).getKey());
        }
        KEY_TO_TOKEN.values().removeIf(tok -> !TOKEN_TO_TARGET.containsKey(tok));
    }

    private static String shortHash(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(digest, 15));
        } catch (Exception e) {
            return UUID.randomUUID().toString().replace("-", "");
        }
    }
}
