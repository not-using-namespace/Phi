import java.io.IOException;
import java.io.InputStream;
import java.net.Authenticator;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NoRouteToHostException;
import java.net.PasswordAuthentication;
import java.net.Proxy;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.security.cert.CertificateException;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Deque;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;

/**
 * Manually activated FortiGuard Network Compatibility, Diagnostics & Source Health Cache module.
 * - Pure java.net implementation (Desktop JDK 21 & Android API 26+ compatible).
 * - Never introduces hardcoded public proxies, VPN tunnels, DNS manipulation, or TLS bypasses.
 * - Never deletes, renames, or permanently disables any provider or library item.
 * - Zero overhead on the default direct path when gatewayEnabled is false.
 */
public final class NetworkCompatManager {
    public interface SecretStore {
        String getSecret(String key);
        void putSecret(String key, String value);
        void deleteSecret(String key);
    }

    public record ProviderSpec(
            String id,
            String name,
            String category,
            String probeUrl,
            String expectMode,     // "html" | "json" | "text_ok" | "anilist_graphql" | "api_optional_auth"
            boolean isMediaSource, // true for anime/manga/manhwa/manhua playback & reader providers
            String referer,
            String ua
    ) {}

    public record GatewayConfig(
            boolean diagnosticsEnabled,
            boolean gatewayEnabled,
            String gatewayType,      // "http" | "socks"
            String gatewayHost,
            int gatewayPort,
            String gatewayUsername,
            String bypassHosts,
            List<String> bypassRules
    ) {}

    public record HealthEntry(
            boolean ok,
            String category,
            String label,
            String message,
            int httpCode,
            int latencyMs,
            long checkedAt,
            long expiresAt
    ) {}

    public static final class HostStats {
        final AtomicInteger okCount = new AtomicInteger(0);
        final AtomicInteger failCount = new AtomicInteger(0);
        volatile double emaLatencyMs = 0.0;
        volatile long lastOkAt = 0L;
        volatile long lastFailAt = 0L;
        volatile String lastErrorCategory = "";

        synchronized void recordOk(int latencyMs) {
            okCount.incrementAndGet();
            lastOkAt = System.currentTimeMillis();
            if (latencyMs > 0) {
                emaLatencyMs = emaLatencyMs <= 0 ? latencyMs : (emaLatencyMs * 0.65 + latencyMs * 0.35);
            }
        }

        synchronized void recordFail(String category) {
            failCount.incrementAndGet();
            lastFailAt = System.currentTimeMillis();
            lastErrorCategory = category == null ? "" : category;
        }

        public double reliabilityScore() {
            int ok = okCount.get();
            int fail = failCount.get();
            int total = ok + fail;
            if (total == 0) return 0.72; // Neutral prior for untested hosts
            // Laplace-smoothed ratio so a single failure doesn't permanently sink a healthy host
            return (ok + 1.5) / (total + 2.5);
        }
    }

    private static final String SECRET_GATEWAY_PASS = "netcompat_gateway_password";
    private static final int MAX_LOGS = 120;
    private static final int PROBE_CONNECT_TIMEOUT_MS = 3800;
    private static final int PROBE_READ_TIMEOUT_MS = 5500;
    public static final long DEFAULT_OK_TTL_MS = 180_000L;   // 3 minutes
    public static final long DEFAULT_FAIL_TTL_MS = 30_000L;  // 30 seconds
    public static final long PLAYBACK_FAIL_TTL_MS = 45_000L; // 45 seconds cooldown after real playback failure

    public static final String USER_NETWORK_MESSAGE =
        "Connection restricted or unavailable on this network. Your library and downloaded content remain accessible.";

    public static final String NO_PLAYABLE_MESSAGE =
        "All registered sources are currently unavailable on this network. A network restriction, provider outage or connection problem may be responsible.";

    private static final List<ProviderSpec> PROVIDERS = List.of(
        new ProviderSpec("miruro", "Miruro", "Anime", "https://miruro.cx/search?q=one", "html", true, "https://miruro.cx/", HttpSupport.BROWSER_UA),
        new ProviderSpec("animeschedule", "AnimeSchedule", "Anime Schedule", "https://animeschedule.net/", "html", false, "https://animeschedule.net/", HttpSupport.BROWSER_UA),
        new ProviderSpec("atsu", "Atsu (Server 1)", "Manhwa / Manga / Manhua", "https://atsu.moe/collections/manga/documents/search?q=*&query_by=title&per_page=1", "json", true, "https://atsu.moe/", HttpSupport.APP_UA),
        new ProviderSpec("weebcentral", "WeebCentral (Server 2)", "Manhwa / Manga / Manhua", "https://weebcentral.com/", "html", true, "https://weebcentral.com/", HttpSupport.BROWSER_UA),
        new ProviderSpec("mangapill", "MangaPill (Server 3)", "Manga / Manhwa / Manhua", "https://mangapill.com/", "html", true, "https://mangapill.com/", HttpSupport.BROWSER_UA),
        new ProviderSpec("mangadex", "MangaDex (Server 4)", "Manga / Manhwa / Manhua API", "https://api.mangadex.org/ping", "text_ok", true, "", HttpSupport.APP_UA),
        new ProviderSpec("mgeko", "Mgeko (Server 5)", "Manhwa / Manga / Manhua", "https://www.mgeko.cc/", "html", true, "https://www.mgeko.cc/", HttpSupport.BROWSER_UA),
        new ProviderSpec("anilist", "AniList", "Metadata & Tracking", "https://graphql.anilist.co/", "anilist_graphql", false, "", HttpSupport.APP_UA),
        new ProviderSpec("jikan", "Jikan", "Metadata Fallback", "https://api.jikan.moe/v4/top/anime?limit=1", "json", false, "", HttpSupport.APP_UA),
        new ProviderSpec("mal", "MyAnimeList API", "Optional Tracker", "https://api.myanimelist.net/v2/anime/1", "api_optional_auth", false, "", HttpSupport.APP_UA),
        new ProviderSpec("google", "Google Drive API", "Optional Sync", "https://www.googleapis.com/discovery/v1/apis/drive/v3/rest", "json", false, "", HttpSupport.APP_UA)
    );

    private final Path configFile;
    private final SecretStore secretStore;
    private final Supplier<Map<String, Object>> platformNetInfoSupplier;
    private final Deque<Map<String, Object>> logs = new ArrayDeque<>(MAX_LOGS);
    private final ExecutorService probePool = Executors.newFixedThreadPool(6);

    // Intelligent Source Health Cache (per title/episode/chapter/host) & host reliability history
    private final Map<String, HealthEntry> healthCache = new ConcurrentHashMap<>();
    private final Map<String, HostStats> hostStats = new ConcurrentHashMap<>();
    private volatile long okTtlMs = DEFAULT_OK_TTL_MS;
    private volatile long failTtlMs = DEFAULT_FAIL_TTL_MS;
    private volatile String lastNetworkTransport = "";
    private volatile long cacheGeneration = 0L;

    private volatile GatewayConfig config;
    private volatile Proxy activeProxy = Proxy.NO_PROXY;
    private volatile String cachedGatewayPassword = "";
    private volatile List<Map<String, Object>> lastResults = List.of();
    private volatile long lastRunAt = 0L;
    private volatile boolean testInProgress = false;

    public NetworkCompatManager(
            Path projectRoot,
            SecretStore androidSecretStore,
            Supplier<Map<String, Object>> platformNetInfoSupplier
    ) throws IOException {
        Path dataDir = projectRoot.resolve("data");
        Files.createDirectories(dataDir);
        this.configFile = dataDir.resolve("netcompat.json");
        this.secretStore = androidSecretStore != null ? androidSecretStore : new FileSecretStore(dataDir.resolve("netcompat.secret"));
        this.platformNetInfoSupplier = platformNetInfoSupplier;
        this.config = loadConfigFromDisk();
        rebuildProxyState();
        installScopedProxyAuthenticator();
    }

    private void installScopedProxyAuthenticator() {
        try {
            Authenticator.setDefault(new Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                    if (getRequestorType() != RequestorType.PROXY) return null;
                    GatewayConfig cfg = NetworkCompatManager.this.config;
                    String pass = NetworkCompatManager.this.cachedGatewayPassword;
                    if (cfg == null || !cfg.gatewayEnabled() || cfg.gatewayUsername().isEmpty() || pass == null || pass.isEmpty()) {
                        return null;
                    }
                    String reqHost = getRequestingHost() == null ? "" : getRequestingHost().trim();
                    if (!reqHost.isEmpty() && !reqHost.equalsIgnoreCase(cfg.gatewayHost())) {
                        return null;
                    }
                    if (getRequestingPort() > 0 && getRequestingPort() != cfg.gatewayPort()) {
                        return null;
                    }
                    return new PasswordAuthentication(cfg.gatewayUsername(), pass.toCharArray());
                }
            });
        } catch (Throwable ignored) {}
    }

    private GatewayConfig loadConfigFromDisk() {
        if (!Files.exists(configFile)) {
            return defaultGatewayConfig();
        }
        try {
            Map<String, Object> raw = Json.asMap(Json.parse(HttpSupport.readUtf8(configFile)));
            boolean diag = Json.boolVal(raw.get("diagnosticsEnabled"), false);
            boolean gwEnabled = Json.boolVal(raw.get("gatewayEnabled"), false);
            String type = normalizeType(Json.str(raw, "gatewayType"));
            String host = normalizeHost(Json.str(raw, "gatewayHost"));
            int port = clampPort(Json.numInt(raw.get("gatewayPort"), 0));
            String user = Json.str(raw, "gatewayUsername").trim();
            String bypass = Json.str(raw, "bypassHosts").trim();
            int okSec = Json.numInt(raw.get("okCacheSec"), (int) (DEFAULT_OK_TTL_MS / 1000L));
            int failSec = Json.numInt(raw.get("failCacheSec"), (int) (DEFAULT_FAIL_TTL_MS / 1000L));
            this.okTtlMs = Math.max(30_000L, Math.min(600_000L, okSec * 1000L));
            this.failTtlMs = Math.max(10_000L, Math.min(180_000L, failSec * 1000L));
            if (host.isEmpty() || port <= 0) {
                gwEnabled = false;
            }
            return new GatewayConfig(diag, gwEnabled, type, host, port, user, bypass, parseBypassRules(bypass));
        } catch (Exception ignored) {
            return defaultGatewayConfig();
        }
    }

    private static GatewayConfig defaultGatewayConfig() {
        return new GatewayConfig(false, false, "http", "", 0, "", "", List.of());
    }

    private synchronized void persistConfigToDisk(GatewayConfig cfg) throws IOException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("diagnosticsEnabled", cfg.diagnosticsEnabled());
        m.put("gatewayEnabled", cfg.gatewayEnabled());
        m.put("gatewayType", cfg.gatewayType());
        m.put("gatewayHost", cfg.gatewayHost());
        m.put("gatewayPort", cfg.gatewayPort());
        m.put("gatewayUsername", cfg.gatewayUsername());
        m.put("bypassHosts", cfg.bypassHosts());
        m.put("okCacheSec", (int) (this.okTtlMs / 1000L));
        m.put("failCacheSec", (int) (this.failTtlMs / 1000L));
        HttpSupport.writeUtf8(configFile, Json.stringify(m));
    }

    private void rebuildProxyState() {
        GatewayConfig cfg = this.config;
        if (cfg != null && cfg.gatewayEnabled() && !cfg.gatewayHost().isEmpty() && cfg.gatewayPort() > 0) {
            Proxy.Type pt = "socks".equalsIgnoreCase(cfg.gatewayType()) ? Proxy.Type.SOCKS : Proxy.Type.HTTP;
            this.activeProxy = new Proxy(pt, InetSocketAddress.createUnresolved(cfg.gatewayHost(), cfg.gatewayPort()));
            String pw = "";
            try {
                String stored = secretStore.getSecret(SECRET_GATEWAY_PASS);
                pw = stored == null ? "" : stored;
            } catch (Throwable ignored) {}
            this.cachedGatewayPassword = pw;
            setPasswordRedactionRef(pw);
        } else {
            this.activeProxy = Proxy.NO_PROXY;
            this.cachedGatewayPassword = "";
            setPasswordRedactionRef("");
        }
    }

    // ---------- Source Health Cache API ----------

    public long getCacheGeneration() {
        return cacheGeneration;
    }

    public HealthEntry getCachedHealth(String scopeKey) {
        if (scopeKey == null || scopeKey.isEmpty()) return null;
        HealthEntry e = healthCache.get(scopeKey);
        if (e == null) return null;
        if (System.currentTimeMillis() > e.expiresAt()) {
            healthCache.remove(scopeKey, e);
            return null;
        }
        return e;
    }

    public void recordSourceSuccess(String scopeKey, String host, int latencyMs) {
        long now = System.currentTimeMillis();
        String normHost = host == null ? "" : host.toLowerCase(Locale.ROOT);
        if (!normHost.isEmpty()) {
            hostStats.computeIfAbsent(normHost, k -> new HostStats()).recordOk(latencyMs);
            HttpSupport.markHostHealthy(normHost);
        }
        if (scopeKey != null && !scopeKey.isEmpty()) {
            trimHealthCacheIfNeeded();
            healthCache.put(scopeKey, new HealthEntry(
                true, "OK", "Available", "Verified playable (" + Math.max(1, latencyMs) + " ms)",
                200, Math.max(1, latencyMs), now, now + okTtlMs
            ));
        }
    }

    public void recordSourceFailure(String scopeKey, String host, String category, int httpCode, int latencyMs, String message) {
        long now = System.currentTimeMillis();
        String normHost = host == null ? "" : host.toLowerCase(Locale.ROOT);
        String cat = (category == null || category.isEmpty()) ? "API_FAILURE" : category;
        String msg = safeShort(message);
        if (!normHost.isEmpty()) {
            hostStats.computeIfAbsent(normHost, k -> new HostStats()).recordFail(cat);
        }
        if (scopeKey != null && !scopeKey.isEmpty()) {
            trimHealthCacheIfNeeded();
            healthCache.put(scopeKey, new HealthEntry(
                false, cat, categoryLabel(cat, httpCode), msg,
                httpCode, Math.max(0, latencyMs), now, now + failTtlMs
            ));
        }
        if (config.diagnosticsEnabled()) {
            addLog("health", normHost, isGatewayActive() ? "GATEWAY" : "DIRECT", cat, httpCode, latencyMs, msg);
        }
    }

    public void reportPlaybackFailure(String scopeKey, String host, String category, String message) {
        long now = System.currentTimeMillis();
        String normHost = host == null ? "" : host.toLowerCase(Locale.ROOT);
        String cat = (category == null || category.isEmpty()) ? "API_FAILURE" : category;
        String msg = safeShort(message);
        if (!normHost.isEmpty()) {
            hostStats.computeIfAbsent(normHost, k -> new HostStats()).recordFail(cat);
            HttpSupport.markHostUnhealthy(normHost, PLAYBACK_FAIL_TTL_MS);
        }
        if (scopeKey != null && !scopeKey.isEmpty()) {
            healthCache.put(scopeKey, new HealthEntry(
                false, cat, categoryLabel(cat, 0), msg.isEmpty() ? "Failed during playback" : msg,
                0, 0, now, now + PLAYBACK_FAIL_TTL_MS
            ));
        }
        addLog("playback-fallback", normHost, isGatewayActive() ? "GATEWAY" : "DIRECT", cat, 0, 0,
            msg.isEmpty() ? "Runtime playback failure; marked temporarily unavailable." : msg);
    }

    public double getHostReliability(String host) {
        if (host == null || host.isEmpty()) return 0.72;
        HostStats st = hostStats.get(host.toLowerCase(Locale.ROOT));
        return st == null ? 0.72 : st.reliabilityScore();
    }

    public HostStats getHostStats(String host) {
        if (host == null || host.isEmpty()) return null;
        return hostStats.get(host.toLowerCase(Locale.ROOT));
    }

    public void onNetworkChanged(String transport) {
        String clean = transport == null ? "" : transport.trim();
        if (!clean.isEmpty() && clean.equalsIgnoreCase(lastNetworkTransport)) {
            return;
        }
        lastNetworkTransport = clean;
        invalidateHealthCache("Network changed to " + (clean.isEmpty() ? "new connection" : clean));
    }

    public void invalidateHealthCache(String reason) {
        healthCache.clear();
        HttpSupport.clearUnhealthyHosts();
        cacheGeneration++;
        if (config.diagnosticsEnabled() || (reason != null && reason.startsWith("Manual"))) {
            addLog("cache", "all", isGatewayActive() ? "GATEWAY" : "DIRECT", "INFO", 0, 0,
                "Invalidated source health cache (" + safeShort(reason) + ")");
        }
    }

    private void trimHealthCacheIfNeeded() {
        if (healthCache.size() > 800) {
            long now = System.currentTimeMillis();
            healthCache.entrySet().removeIf(e -> now > e.getValue().expiresAt());
            if (healthCache.size() > 800) {
                healthCache.clear();
            }
        }
    }

    // ---------- Gateway & Config API ----------

    public boolean isDiagnosticsEnabled() {
        return config.diagnosticsEnabled();
    }

    public boolean isGatewayActive() {
        GatewayConfig cfg = this.config;
        return cfg.gatewayEnabled() && !cfg.gatewayHost().isEmpty() && cfg.gatewayPort() > 0 && activeProxy != Proxy.NO_PROXY;
    }

    public String getGatewayLabel() {
        GatewayConfig cfg = this.config;
        if (!isGatewayActive()) return "";
        return cfg.gatewayType().toUpperCase(Locale.ROOT) + " " + cfg.gatewayHost() + ":" + cfg.gatewayPort();
    }

    public Map<String, Object> getSummary() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("diagnosticsEnabled", config.diagnosticsEnabled());
        out.put("gatewayActive", isGatewayActive());
        out.put("gatewayLabel", getGatewayLabel());
        out.put("cacheGeneration", cacheGeneration);
        return out;
    }

    /**
     * Zero-overhead connection factory used by HttpSupport.
     * When no approved gateway is active, calls url.openConnection() directly.
     */
    public HttpURLConnection openConnection(URL url) throws IOException {
        GatewayConfig cfg = this.config;
        if (!cfg.gatewayEnabled() || activeProxy == Proxy.NO_PROXY || url == null) {
            return (HttpURLConnection) url.openConnection();
        }
        String host = url.getHost() == null ? "" : url.getHost().trim().toLowerCase(Locale.ROOT);
        if (shouldBypassHost(host, cfg.bypassRules())) {
            return (HttpURLConnection) url.openConnection(Proxy.NO_PROXY);
        }
        return (HttpURLConnection) url.openConnection(activeProxy);
    }

    public static boolean shouldBypassHost(String host, List<String> rules) {
        if (host == null || host.isEmpty()) return true;
        String h = host.toLowerCase(Locale.ROOT);
        if ("localhost".equals(h) || "127.0.0.1".equals(h) || "::1".equals(h) || "[::1]".equals(h) || h.startsWith("127.")) {
            return true;
        }
        if (rules == null || rules.isEmpty()) return false;
        for (String rule : rules) {
            if (rule.isEmpty()) continue;
            if (rule.equals(h)) return true;
            if (rule.startsWith("*.")) {
                String suffix = rule.substring(1);
                if (h.endsWith(suffix) || h.equals(rule.substring(2))) return true;
            } else if (rule.startsWith(".")) {
                if (h.endsWith(rule) || h.equals(rule.substring(1))) return true;
            } else if (rule.endsWith("*")) {
                if (h.startsWith(rule.substring(0, rule.length() - 1))) return true;
            }
        }
        return false;
    }

    public synchronized Map<String, Object> updateConfig(Map<String, Object> incoming) throws IOException {
        GatewayConfig prev = this.config;
        boolean diag = incoming.containsKey("diagnosticsEnabled")
            ? Json.boolVal(incoming.get("diagnosticsEnabled"), prev.diagnosticsEnabled())
            : prev.diagnosticsEnabled();
        boolean gwEnabled = incoming.containsKey("gatewayEnabled")
            ? Json.boolVal(incoming.get("gatewayEnabled"), prev.gatewayEnabled())
            : prev.gatewayEnabled();
        String type = incoming.containsKey("gatewayType")
            ? normalizeType(Json.str(incoming, "gatewayType"))
            : prev.gatewayType();
        String host = incoming.containsKey("gatewayHost")
            ? normalizeHost(Json.str(incoming, "gatewayHost"))
            : prev.gatewayHost();
        int port = incoming.containsKey("gatewayPort")
            ? clampPort(Json.numInt(incoming.get("gatewayPort"), 0))
            : prev.gatewayPort();
        String user = incoming.containsKey("gatewayUsername")
            ? Json.str(incoming, "gatewayUsername").trim()
            : prev.gatewayUsername();
        String bypass = incoming.containsKey("bypassHosts")
            ? Json.str(incoming, "bypassHosts").trim()
            : prev.bypassHosts();

        if (incoming.containsKey("okCacheSec")) {
            int s = Json.numInt(incoming.get("okCacheSec"), (int) (this.okTtlMs / 1000L));
            this.okTtlMs = Math.max(30_000L, Math.min(600_000L, s * 1000L));
        }
        if (incoming.containsKey("failCacheSec")) {
            int s = Json.numInt(incoming.get("failCacheSec"), (int) (this.failTtlMs / 1000L));
            this.failTtlMs = Math.max(10_000L, Math.min(180_000L, s * 1000L));
        }

        if (Boolean.TRUE.equals(incoming.get("disableAll"))) {
            diag = false;
            gwEnabled = false;
        }
        if (gwEnabled) {
            if (host.isEmpty() || host.contains(" ") || host.contains("/") || host.contains("://")) {
                throw new IllegalArgumentException("Enter a valid approved gateway hostname or IP address (without http:// or paths).");
            }
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException("Enter a valid gateway port between 1 and 65535.");
            }
        }

        boolean clearPass = Json.boolVal(incoming.get("clearPassword"), false);
        if (clearPass) {
            secretStore.deleteSecret(SECRET_GATEWAY_PASS);
        } else if (incoming.containsKey("gatewayPassword")) {
            String newPass = Json.str(incoming, "gatewayPassword");
            if (!newPass.isEmpty()) {
                secretStore.putSecret(SECRET_GATEWAY_PASS, newPass);
            }
        }

        if (Json.boolVal(incoming.get("clearLogs"), false)) {
            clearLogs();
        }

        boolean routeChanged = prev.gatewayEnabled() != gwEnabled
            || !prev.gatewayHost().equalsIgnoreCase(host)
            || prev.gatewayPort() != port
            || !prev.gatewayType().equalsIgnoreCase(type)
            || !prev.bypassHosts().equals(bypass);

        GatewayConfig next = new GatewayConfig(diag, gwEnabled, type, host, port, user, bypass, parseBypassRules(bypass));
        persistConfigToDisk(next);
        this.config = next;
        rebuildProxyState();
        if (routeChanged) {
            invalidateHealthCache("Gateway route updated");
        }

        String modeLabel = isGatewayActive() ? ("GATEWAY " + getGatewayLabel()) : "DIRECT";
        addLog("config", "system", modeLabel, "INFO", 0, 0,
            "Updated settings · Diagnostics=" + (diag ? "ON" : "OFF") + " · Gateway=" + (gwEnabled ? modeLabel : "OFF"));

        return getStatus();
    }

    public Map<String, Object> getStatus() {
        GatewayConfig cfg = this.config;
        boolean hasPassword = false;
        try {
            String pw = secretStore.getSecret(SECRET_GATEWAY_PASS);
            hasPassword = pw != null && !pw.isEmpty();
        } catch (Throwable ignored) {}

        Map<String, Object> cfgOut = new LinkedHashMap<>();
        cfgOut.put("diagnosticsEnabled", cfg.diagnosticsEnabled());
        cfgOut.put("gatewayEnabled", cfg.gatewayEnabled());
        cfgOut.put("gatewayType", cfg.gatewayType());
        cfgOut.put("gatewayHost", cfg.gatewayHost());
        cfgOut.put("gatewayPort", cfg.gatewayPort());
        cfgOut.put("gatewayUsername", cfg.gatewayUsername());
        cfgOut.put("bypassHosts", cfg.bypassHosts());
        cfgOut.put("hasPassword", hasPassword);
        cfgOut.put("okCacheSec", (int) (this.okTtlMs / 1000L));
        cfgOut.put("failCacheSec", (int) (this.failTtlMs / 1000L));

        List<Map<String, Object>> results = this.lastResults;
        if (results.isEmpty()) {
            List<Map<String, Object>> pending = new ArrayList<>();
            for (ProviderSpec p : PROVIDERS) {
                Map<String, Object> row = new LinkedHashMap<>();
                String h = safeHost(p.probeUrl());
                row.put("id", p.id());
                row.put("name", p.name());
                row.put("category", p.category());
                row.put("host", h);
                row.put("isMediaSource", p.isMediaSource());
                row.put("status", "UNTESTED");
                row.put("statusLabel", "Not Tested");
                row.put("httpCode", 0);
                row.put("latencyMs", 0);
                row.put("reliabilityPct", Math.round(getHostReliability(h) * 100));
                row.put("route", isGatewayActive() ? "GATEWAY" : "DIRECT");
                row.put("message", "Tap Test All Sources to check availability.");
                pending.add(row);
            }
            results = pending;
        }

        int filteringCount = 0;
        int okCount = 0;
        int failCount = 0;
        int playbackReadyCount = 0;
        int mediaTotalCount = 0;
        for (ProviderSpec p : PROVIDERS) {
            if (p.isMediaSource()) mediaTotalCount++;
        }
        for (Map<String, Object> r : results) {
            String st = Json.str(r, "status");
            boolean isMedia = Json.boolVal(r.get("isMediaSource"), false);
            if ("POSSIBLE_FILTERING".equals(st)) filteringCount++;
            if ("OK".equals(st)) {
                okCount++;
                if (isMedia) playbackReadyCount++;
            } else if (!"UNTESTED".equals(st)) {
                failCount++;
            }
        }

        long now = System.currentTimeMillis();
        int cacheOk = 0;
        int cacheFail = 0;
        for (HealthEntry he : healthCache.values()) {
            if (now <= he.expiresAt()) {
                if (he.ok()) cacheOk++;
                else cacheFail++;
            }
        }

        Map<String, Object> cacheStats = new LinkedHashMap<>();
        cacheStats.put("entries", cacheOk + cacheFail);
        cacheStats.put("okEntries", cacheOk);
        cacheStats.put("failEntries", cacheFail);
        cacheStats.put("okTtlSec", (int) (okTtlMs / 1000L));
        cacheStats.put("failTtlSec", (int) (failTtlMs / 1000L));
        cacheStats.put("generation", cacheGeneration);

        Map<String, Object> netInfo = new LinkedHashMap<>();
        if (platformNetInfoSupplier != null) {
            try {
                Map<String, Object> got = platformNetInfoSupplier.get();
                if (got != null) netInfo.putAll(got);
            } catch (Throwable ignored) {}
        }
        if (netInfo.isEmpty()) {
            netInfo.put("platform", "desktop");
            netInfo.put("transport", "System Network");
            netInfo.put("validated", true);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("config", cfgOut);
        out.put("gatewayActive", isGatewayActive());
        out.put("gatewayLabel", getGatewayLabel());
        out.put("secretBackend", secretStore instanceof FileSecretStore ? "local-protected-file" : "android-keystore");
        out.put("networkInfo", netInfo);
        out.put("testInProgress", testInProgress);
        out.put("lastRunAt", lastRunAt);
        out.put("totalRegistered", PROVIDERS.size());
        out.put("mediaTotalCount", mediaTotalCount);
        out.put("availableCount", okCount);
        out.put("unavailableCount", failCount);
        out.put("playbackReadyCount", playbackReadyCount);
        out.put("okCount", okCount);
        out.put("failCount", failCount);
        out.put("filteringCount", filteringCount);
        out.put("hasFilteringSignal", filteringCount > 0);
        out.put("healthCache", cacheStats);
        out.put("verificationNote", "Provider checks reflect endpoint reachability. Individual title, episode, and chapter playback checks run per resource.");
        out.put("providers", results);
        out.put("logs", getLogsSnapshot());
        out.put("notice", USER_NETWORK_MESSAGE);
        return out;
    }

    public Map<String, Object> runAllDiagnostics() {
        return runDiagnostics(false);
    }

    public Map<String, Object> runDiagnostics(boolean failedOnly) {
        if (!config.diagnosticsEnabled()) {
            throw new IllegalStateException("Enable FortiGuard diagnostics first before testing sources.");
        }
        synchronized (this) {
            if (testInProgress) return getStatus();
            testInProgress = true;
        }
        try {
            List<Map<String, Object>> prev = this.lastResults;
            Map<String, Map<String, Object>> prevById = new LinkedHashMap<>();
            for (Map<String, Object> row : prev) {
                prevById.put(Json.str(row, "id"), row);
            }

            List<ProviderSpec> toProbe = new ArrayList<>();
            for (ProviderSpec spec : PROVIDERS) {
                if (!failedOnly) {
                    toProbe.add(spec);
                } else {
                    Map<String, Object> old = prevById.get(spec.id());
                    if (old == null || !"OK".equals(Json.str(old, "status"))) {
                        toProbe.add(spec);
                    }
                }
            }
            if (toProbe.isEmpty()) {
                return getStatus();
            }

            String route = isGatewayActive() ? ("GATEWAY " + getGatewayLabel()) : "DIRECT";
            addLog("diagnostics", failedOnly ? "failed-only" : "all", route, "INFO", 0, 0,
                "Running connectivity checks across " + toProbe.size() + " source(s)...");

            List<Callable<Map<String, Object>>> tasks = new ArrayList<>();
            for (ProviderSpec spec : toProbe) {
                tasks.add(() -> probeProvider(spec));
            }
            List<Future<Map<String, Object>>> futures = probePool.invokeAll(tasks, 14, TimeUnit.SECONDS);
            Map<String, Map<String, Object>> freshById = new LinkedHashMap<>(prevById);
            for (int i = 0; i < toProbe.size(); i++) {
                ProviderSpec spec = toProbe.get(i);
                Future<Map<String, Object>> f = futures.get(i);
                try {
                    if (f.isCancelled()) {
                        freshById.put(spec.id(), buildResult(spec, "TIMEOUT", "Timeout", 0, PROBE_READ_TIMEOUT_MS,
                            route, "Diagnostic probe exceeded 14s deadline."));
                    } else {
                        freshById.put(spec.id(), f.get());
                    }
                } catch (Exception e) {
                    freshById.put(spec.id(), buildResult(spec, "API_FAILURE", "Probe Error", 0, 0,
                        route, safeShort(e.getMessage())));
                }
            }

            List<Map<String, Object>> ordered = new ArrayList<>(PROVIDERS.size());
            for (ProviderSpec spec : PROVIDERS) {
                Map<String, Object> row = freshById.get(spec.id());
                if (row != null) ordered.add(row);
            }
            this.lastResults = Collections.unmodifiableList(ordered);
            this.lastRunAt = System.currentTimeMillis();
            return getStatus();
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Diagnostics interrupted.");
        } finally {
            testInProgress = false;
        }
    }

    private Map<String, Object> probeProvider(ProviderSpec spec) {
        String host = safeHost(spec.probeUrl());
        boolean usingGateway = isGatewayActive() && !shouldBypassHost(host, config.bypassRules());
        String route = usingGateway ? "GATEWAY" : "DIRECT";
        String scopeKey = "provider:" + spec.id();
        long t0 = System.currentTimeMillis();

        if (!usingGateway) {
            try {
                InetAddress.getByName(host);
            } catch (UnknownHostException uhe) {
                int ms = elapsed(t0);
                String msg = "Could not resolve hostname " + host + ".";
                recordSourceFailure(scopeKey, host, "DNS_FAILURE", 0, ms, msg);
                return buildResult(spec, "DNS_FAILURE", "DNS Failed", 0, ms, route, msg);
            } catch (Throwable ignored) {}
        }

        HttpURLConnection conn = null;
        try {
            URL url = new URL(spec.probeUrl());
            conn = openConnection(url);
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(PROBE_CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(PROBE_READ_TIMEOUT_MS);
            conn.setUseCaches(false);
            conn.setRequestProperty("User-Agent", spec.ua().isEmpty() ? HttpSupport.BROWSER_UA : spec.ua());
            if (!spec.referer().isEmpty()) {
                conn.setRequestProperty("Referer", spec.referer());
            }

            if ("anilist_graphql".equals(spec.expectMode())) {
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("Accept", "application/json");
                byte[] body = "{\"query\":\"{ __typename }\"}".getBytes(StandardCharsets.UTF_8);
                conn.getOutputStream().write(body);
            } else {
                conn.setRequestMethod("GET");
            }

            int code = conn.getResponseCode();
            int ms = elapsed(t0);
            String ct = conn.getContentType() == null ? "" : conn.getContentType();
            Map<String, List<String>> hdrs = conn.getHeaderFields();
            String finalHost = conn.getURL() != null ? safeHost(conn.getURL().toString()) : host;

            byte[] sampleBytes = readSample(code >= 400 ? conn.getErrorStream() : conn.getInputStream(), 8192);
            String sampleText = new String(sampleBytes, StandardCharsets.UTF_8);

            // 1. Strict FortiGuard / Fortinet signature check (NEVER plain HTTP 403)
            String fgHint = detectFortiGuardSignature(hdrs, finalHost, sampleText, ct);
            if (fgHint != null) {
                recordSourceFailure(scopeKey, host, "POSSIBLE_FILTERING", code, ms, fgHint);
                return buildResult(spec, "POSSIBLE_FILTERING", "Possible Filtering", code, ms, route, fgHint);
            }

            // 2. Cloudflare / bot challenge check (distinct from FortiGuard!)
            String cfHint = detectBotProtection(hdrs, finalHost, sampleText, code);
            if (cfHint != null) {
                recordSourceFailure(scopeKey, host, "CLOUDFLARE_BOT", code, ms, cfHint);
                return buildResult(spec, "CLOUDFLARE_BOT", "Bot Protection", code, ms, route, cfHint);
            }

            // 3. Gateway auth error
            if (code == 407) {
                String msg = "Approved gateway rejected credentials (HTTP 407 Proxy Auth Required).";
                recordSourceFailure(scopeKey, host, "PROXY_ERROR", code, ms, msg);
                return buildResult(spec, "PROXY_ERROR", "Gateway Auth Error", code, ms, route, msg);
            }

            // 4. Upstream provider downtime
            if (code >= 500 && code <= 599) {
                String msg = "Provider returned HTTP " + code + " (upstream downtime or server error).";
                recordSourceFailure(scopeKey, host, "PROVIDER_DOWN", code, ms, msg);
                return buildResult(spec, "PROVIDER_DOWN", "Provider Down (" + code + ")", code, ms, route, msg);
            }

            // 5. Optional OAuth API endpoint returning JSON 401/403
            if ("api_optional_auth".equals(spec.expectMode()) && (code == 401 || code == 403)) {
                String trim = sampleText.trim();
                boolean looksHtml = ct.toLowerCase(Locale.ROOT).contains("html") || trim.startsWith("<!") || trim.toLowerCase(Locale.ROOT).startsWith("<html");
                if (!looksHtml) {
                    String msg = "Reachable (HTTP " + code + " · API requires OAuth token).";
                    recordSourceSuccess(scopeKey, host, ms);
                    return buildResult(spec, "OK", "OK (Auth Req.)", code, ms, route, msg);
                }
            }

            if (code == 404 || code == 410) {
                String msg = "HTTP " + code + " (endpoint or resource not found on " + host + ").";
                recordSourceFailure(scopeKey, host, "MISSING_CONTENT", code, ms, msg);
                return buildResult(spec, "MISSING_CONTENT", "Not Found (" + code + ")", code, ms, route, msg);
            }

            if (code >= 400) {
                String detail = (code == 403)
                    ? "HTTP 403 (Provider access denied — no FortiGuard signature detected)."
                    : "HTTP " + code + " returned by " + host + ".";
                recordSourceFailure(scopeKey, host, "HTTP_ERROR", code, ms, detail);
                return buildResult(spec, "HTTP_ERROR", "HTTP " + code, code, ms, route, detail);
            }

            // 6. Content/API payload validation (prevents captive-portal HTML 200 OK from faking availability)
            if ("json".equals(spec.expectMode()) || "anilist_graphql".equals(spec.expectMode())) {
                String trimmed = sampleText.trim();
                if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) {
                    String msg = "API response failure: expected JSON, received " + (ct.isEmpty() ? "non-JSON content" : ct) + ".";
                    recordSourceFailure(scopeKey, host, "API_FAILURE", code, ms, msg);
                    return buildResult(spec, "API_FAILURE", "API Error", code, ms, route, msg);
                }
            } else if ("text_ok".equals(spec.expectMode())) {
                if (!sampleText.trim().toLowerCase(Locale.ROOT).contains("pong")) {
                    String msg = "API response failure: unexpected ping payload from " + host + ".";
                    recordSourceFailure(scopeKey, host, "API_FAILURE", code, ms, msg);
                    return buildResult(spec, "API_FAILURE", "API Error", code, ms, route, msg);
                }
            } else if ("html".equals(spec.expectMode()) && sampleText.trim().isEmpty()) {
                String msg = "Empty response returned by " + host + ".";
                recordSourceFailure(scopeKey, host, "API_FAILURE", code, ms, msg);
                return buildResult(spec, "API_FAILURE", "Empty Response", code, ms, route, msg);
            }

            String okMsg = spec.isMediaSource()
                ? "Verified endpoint reachable (" + ms + " ms · HTTP " + code + ")"
                : "Reachable (" + ms + " ms · HTTP " + code + ")";
            recordSourceSuccess(scopeKey, host, ms);
            return buildResult(spec, "OK", spec.isMediaSource() ? "Available" : "Reachable", code, ms, route, okMsg);
        } catch (Throwable ex) {
            int ms = elapsed(t0);
            String[] cls = classifyThrowable(ex, host, usingGateway);
            recordSourceFailure(scopeKey, host, cls[0], 0, ms, cls[2]);
            return buildResult(spec, cls[0], cls[1], 0, ms, route, cls[2]);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /**
     * Strict FortiGuard / Fortinet filtering detector.
     * Never classifies plain HTTP 403 or Cloudflare denials as FortiGuard.
     */
    public static String detectFortiGuardSignature(
            Map<String, List<String>> headers,
            String host,
            String bodySample,
            String contentType
    ) {
        if (headers != null) {
            for (Map.Entry<String, List<String>> e : headers.entrySet()) {
                String k = e.getKey() == null ? "" : e.getKey().toLowerCase(Locale.ROOT);
                String vals = e.getValue() == null ? "" : String.join(" ", e.getValue()).toLowerCase(Locale.ROOT);
                if (k.contains("fortigate") || k.contains("fortiguard")) {
                    return "Possible FortiGuard filtering header detected while accessing " + host + ".";
                }
                if ("location".equals(k) && (vals.contains("fortiguard.com") || (vals.contains("fortinet") && vals.contains("block")))) {
                    return "Possible FortiGuard redirect detected while accessing " + host + ".";
                }
            }
        }
        String ct = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        if (!ct.isEmpty() && !ct.contains("html") && !ct.contains("text")) return null;
        if (bodySample == null || bodySample.isEmpty()) return null;
        String low = bodySample.toLowerCase(Locale.ROOT);
        boolean hasFgWord = low.contains("fortiguard");
        boolean hasFortinet = low.contains("fortinet");
        boolean hasBlockWords = low.contains("web page blocked")
            || low.contains("web filter")
            || low.contains("intrusion prevention")
            || low.contains("category:")
            || low.contains("blocked by")
            || low.contains("url is blocked")
            || low.contains("high security alert");
        if ((hasFgWord && (hasBlockWords || low.contains("block") || low.contains("violation") || hasFortinet))
                || (hasFortinet && low.contains("web page blocked"))) {
            return "Suspected network restriction (FortiGuard page signature) accessing " + host + ".";
        }
        return null;
    }

    /**
     * Distinguishes Cloudflare / bot-protection challenges from network firewall filtering.
     */
    public static String detectBotProtection(
            Map<String, List<String>> headers,
            String host,
            String bodySample,
            int httpCode
    ) {
        boolean hasCfHeader = false;
        boolean hasMitigatedHeader = false;
        if (headers != null) {
            for (Map.Entry<String, List<String>> e : headers.entrySet()) {
                String k = e.getKey() == null ? "" : e.getKey().toLowerCase(Locale.ROOT);
                String vals = e.getValue() == null ? "" : String.join(" ", e.getValue()).toLowerCase(Locale.ROOT);
                if ("cf-ray".equals(k) || ("server".equals(k) && vals.contains("cloudflare"))) {
                    hasCfHeader = true;
                }
                if ("cf-mitigated".equals(k) && vals.contains("challenge")) {
                    hasMitigatedHeader = true;
                }
            }
        }
        if (hasMitigatedHeader) {
            return "Cloudflare bot protection challenge on " + host + " (HTTP " + httpCode + ").";
        }
        if (bodySample == null || bodySample.isEmpty()) return null;
        String low = bodySample.toLowerCase(Locale.ROOT);
        boolean hasChallengeText = low.contains("just a moment...")
            || low.contains("cf-chl-")
            || low.contains("cdn-cgi/challenge-platform")
            || low.contains("checking your browser before accessing")
            || (low.contains("attention required") && low.contains("cloudflare"));
        if (hasChallengeText && (hasCfHeader || httpCode == 403 || httpCode == 503 || httpCode == 429)) {
            return "Cloudflare or bot protection challenge on " + host + " (HTTP " + httpCode + ").";
        }
        return null;
    }

    public static String[] classifyFailure(Throwable ex, String host, boolean usingGateway) {
        return classifyThrowable(ex, host, usingGateway);
    }

    public static String[] classifyHttpError(int status, Map<String, List<String>> headers, String host, String body, String contentType) {
        String fg = detectFortiGuardSignature(headers, host, body, contentType);
        if (fg != null) return new String[]{ "POSSIBLE_FILTERING", "Suspected network restriction", fg };
        String cf = detectBotProtection(headers, host, body, status);
        if (cf != null) return new String[]{ "CLOUDFLARE_BOT", "Bot protection", cf };
        if (status == 407) return new String[]{ "PROXY_ERROR", "Gateway auth error", "Approved gateway rejected credentials (HTTP 407)." };
        if (status == 404 || status == 410) return new String[]{ "MISSING_CONTENT", "Resource unavailable", "HTTP " + status + " from " + host + "." };
        if (status >= 500) return new String[]{ "PROVIDER_DOWN", "Provider unavailable", "Provider returned HTTP " + status + " on " + host + "." };
        if (status == 403) return new String[]{ "HTTP_ERROR", "Access denied (HTTP 403)", "Provider returned HTTP 403 on " + host + " (not identified as FortiGuard filtering)." };
        return new String[]{ "HTTP_ERROR", "HTTP " + status, "Provider returned HTTP " + status + " on " + host + "." };
    }

    public static String categoryLabel(String category, int httpCode) {
        return switch (category == null ? "" : category) {
            case "OK" -> "Available";
            case "POSSIBLE_FILTERING" -> "Suspected network restriction";
            case "CLOUDFLARE_BOT" -> "Bot protection";
            case "DNS_FAILURE" -> "DNS failure";
            case "TIMEOUT" -> "Connection timeout";
            case "CONNECTION_REFUSED" -> "Unreachable";
            case "TLS_ERROR" -> "TLS error";
            case "PROVIDER_DOWN" -> "Provider unavailable";
            case "MISSING_CONTENT" -> "Playback resource unavailable";
            case "UNSUPPORTED_FORMAT" -> "Unsupported format";
            case "PROXY_ERROR" -> "Gateway error";
            case "HTTP_ERROR" -> httpCode > 0 ? ("HTTP " + httpCode) : "HTTP error";
            default -> "Unavailable";
        };
    }

    private static String[] classifyThrowable(Throwable ex, String host, boolean usingGateway) {
        String raw = safeShort(ex == null ? "" : ex.getMessage());
        String low = raw.toLowerCase(Locale.ROOT);

        if (ex instanceof UnknownHostException || low.contains("unknownhost")) {
            String msg = usingGateway
                ? "Approved gateway hostname could not be resolved (" + raw + ")."
                : "DNS resolution failed for " + host + ".";
            return new String[]{ usingGateway ? "PROXY_ERROR" : "DNS_FAILURE", usingGateway ? "Gateway DNS Error" : "DNS failure", msg };
        }
        if (ex instanceof SocketTimeoutException || low.contains("timed out")) {
            String msg = usingGateway
                ? "Connection timed out via approved gateway while reaching " + host + "."
                : "Connection timed out reaching " + host + ".";
            return new String[]{ "TIMEOUT", "Connection timeout", msg };
        }
        if (ex instanceof SSLHandshakeException || ex instanceof CertificateException || ex instanceof SSLException) {
            boolean looksIntercepted = low.contains("fortinet") || low.contains("fortigate") || low.contains("fortiguard");
            if (looksIntercepted) {
                return new String[]{
                    "POSSIBLE_FILTERING", "Suspected network restriction",
                    "TLS certificate mentions Fortinet/FortiGate while reaching " + host + " (strict validation kept enabled)."
                };
            }
            return new String[]{
                "TLS_ERROR", "TLS error",
                "TLS/certificate validation failed for " + host + " (" + raw + ")."
            };
        }
        if (ex instanceof ConnectException || ex instanceof NoRouteToHostException) {
            String msg = usingGateway
                ? "Could not connect to approved gateway (" + raw + ")."
                : "Connection refused or unreachable host (" + host + ").";
            return new String[]{ usingGateway ? "PROXY_ERROR" : "CONNECTION_REFUSED", usingGateway ? "Gateway Unreachable" : "Unreachable", msg };
        }
        if (low.contains("fortiguard")) {
            return new String[]{ "POSSIBLE_FILTERING", "Suspected network restriction", raw };
        }
        if (low.contains("cloudflare") || low.contains("bot protection")) {
            return new String[]{ "CLOUDFLARE_BOT", "Bot protection", raw };
        }
        if (low.contains("unsupported format") || low.contains("received html instead of image") || low.contains("invalid child playlist") || low.contains("not an image")) {
            return new String[]{ "UNSUPPORTED_FORMAT", "Unsupported format", raw };
        }
        if (low.contains("http 404") || low.contains("http 410") || low.contains("no episodes") || low.contains("no pages")) {
            return new String[]{ "MISSING_CONTENT", "Playback resource unavailable", raw };
        }
        if (low.contains("http 500") || low.contains("http 502") || low.contains("http 503") || low.contains("http 504")) {
            return new String[]{ "PROVIDER_DOWN", "Provider unavailable", raw };
        }
        if (low.contains("http 403")) {
            return new String[]{ "HTTP_ERROR", "Access denied (HTTP 403)", raw.contains("FortiGuard") ? raw : (raw + " (not identified as FortiGuard filtering)") };
        }
        return new String[]{ "API_FAILURE", "Error", "Request failed for " + host + ": " + raw };
    }

    public void recordRuntimeEvent(String host, String category, int httpCode, String message) {
        if (!config.diagnosticsEnabled()) return;
        String route = isGatewayActive() ? "GATEWAY" : "DIRECT";
        addLog("runtime", host == null ? "" : host, route, category, httpCode, 0, safeShort(message));
    }

    private void addLog(String source, String host, String route, String category, int httpCode, int latencyMs, String message) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("ts", formatNowLocal());
        entry.put("source", source);
        entry.put("host", host);
        entry.put("route", route);
        entry.put("category", category);
        entry.put("httpCode", httpCode);
        entry.put("latencyMs", latencyMs);
        entry.put("message", safeShort(message));
        synchronized (logs) {
            logs.addFirst(entry);
            while (logs.size() > MAX_LOGS) {
                logs.removeLast();
            }
        }
    }

    public List<Map<String, Object>> getLogsSnapshot() {
        synchronized (logs) {
            return new ArrayList<>(logs);
        }
    }

    public void clearLogs() {
        synchronized (logs) {
            logs.clear();
        }
    }

    private Map<String, Object> buildResult(
            ProviderSpec spec,
            String status,
            String statusLabel,
            int httpCode,
            int latencyMs,
            String route,
            String message
    ) {
        String h = safeHost(spec.probeUrl());
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", spec.id());
        row.put("name", spec.name());
        row.put("category", spec.category());
        row.put("host", h);
        row.put("isMediaSource", spec.isMediaSource());
        row.put("status", status);
        row.put("statusLabel", statusLabel);
        row.put("httpCode", httpCode);
        row.put("latencyMs", latencyMs);
        row.put("reliabilityPct", Math.round(getHostReliability(h) * 100));
        row.put("route", route);
        row.put("message", message);
        return row;
    }

    private static byte[] readSample(InputStream in, int maxBytes) {
        if (in == null) return new byte[0];
        try (InputStream stream = in) {
            byte[] buf = new byte[Math.min(maxBytes, 8192)];
            int off = 0;
            while (off < buf.length) {
                int r = stream.read(buf, off, buf.length - off);
                if (r < 0) break;
                off += r;
            }
            return Arrays.copyOf(buf, off);
        } catch (IOException ignored) {
            return new byte[0];
        }
    }

    private static String normalizeType(String s) {
        String v = s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
        return "socks".equals(v) ? "socks" : "http";
    }

    private static String normalizeHost(String s) {
        if (s == null) return "";
        return s.trim();
    }

    private static int clampPort(int p) {
        return (p >= 1 && p <= 65535) ? p : 0;
    }

    private static List<String> parseBypassRules(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        List<String> out = new ArrayList<>();
        for (String part : raw.split("[,;\\s]+")) {
            String t = part.trim().toLowerCase(Locale.ROOT);
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    private static String safeHost(String url) {
        try {
            URI u = URI.create(url);
            return u.getHost() == null ? url : u.getHost().toLowerCase(Locale.ROOT);
        } catch (Exception e) {
            return url;
        }
    }

    private static int elapsed(long t0) {
        return (int) Math.max(1L, System.currentTimeMillis() - t0);
    }

    private static final java.util.regex.Pattern URL_IN_TEXT = java.util.regex.Pattern.compile("https?://[^\\s\"'<>),;]+");
    private static final java.util.regex.Pattern HEADER_SECRET = java.util.regex.Pattern.compile(
        "(?i)(authorization|proxy-authorization|cookie|set-cookie|x-auth-token|x-api-key)\\s*[:=]\\s*[^\\r\\n;,]+");
    private static final java.util.regex.Pattern QUERY_SECRET = java.util.regex.Pattern.compile(
        "(?i)([?&](?:token|access_token|auth|sig|signature|key|apikey|api_key|secret|password|pass|exp|expires|policy|hdnts|session|sid|jwt|cookie|x-amz-[^=]+)=)[^&#\\s]+");

    private static volatile String activePasswordForRedaction = "";

    public static void setPasswordRedactionRef(String pw) {
        activePasswordForRedaction = (pw == null || pw.length() < 3) ? "" : pw;
    }

    /**
     * Strips signed query parameters, auth tokens, cookies, fragments, opaque path tokens,
     * and any configured gateway password before logging or showing diagnostics.
     */
    public static String sanitizeUrlForLog(String rawUrl) {
        if (rawUrl == null || rawUrl.isEmpty()) return "";
        String s = rawUrl.trim();
        try {
            URI u = URI.create(s);
            String scheme = u.getScheme();
            String host = u.getHost();
            if (scheme == null || host == null) return safeHost(s);
            int port = u.getPort();
            String portPart = (port > 0 && port != 80 && port != 443) ? (":" + port) : "";
            String path = u.getRawPath();
            String cleanPath = "";
            if (path != null && !path.isEmpty() && !"/".equals(path)) {
                String[] parts = path.split("/");
                StringBuilder pb = new StringBuilder();
                int kept = 0;
                for (String seg : parts) {
                    if (seg.isEmpty()) continue;
                    // Redact long opaque token/signature segments (base64/hex >= 28 chars)
                    if (seg.length() >= 28 || (seg.length() >= 18 && seg.matches(".*[A-Za-z0-9_-]{18,}.*") && seg.matches(".*\\d.*"))) {
                        pb.append("/<redacted>");
                        break;
                    }
                    pb.append('/').append(seg);
                    kept++;
                    if (kept >= 3) {
                        if (parts.length > kept + 1) pb.append("/...");
                        break;
                    }
                }
                cleanPath = pb.toString();
            }
            String qPart = (u.getRawQuery() != null && !u.getRawQuery().isEmpty()) ? "?<redacted>" : "";
            return scheme + "://" + host.toLowerCase(Locale.ROOT) + portPart + cleanPath + qPart;
        } catch (Exception e) {
            return safeHost(s);
        }
    }

    public static String sanitizeTextForLog(String text) {
        if (text == null || text.isEmpty()) return "";
        String s = text.replace('\r', ' ').replace('\n', ' ').trim();
        String pw = activePasswordForRedaction;
        if (!pw.isEmpty()) {
            s = s.replace(pw, "<redacted>");
        }
        s = HEADER_SECRET.matcher(s).replaceAll("$1: <redacted>");
        s = QUERY_SECRET.matcher(s).replaceAll("$1<redacted>");
        java.util.regex.Matcher m = URL_IN_TEXT.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(sanitizeUrlForLog(m.group(0))));
        }
        m.appendTail(sb);
        String out = sb.toString();
        return out.length() > 220 ? out.substring(0, 220) + "..." : out;
    }

    private static String safeShort(String s) {
        return sanitizeTextForLog(s);
    }

    private static String formatNowLocal() {
        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm:ss", Locale.US);
        sdf.setTimeZone(TimeZone.getDefault());
        return sdf.format(new Date());
    }

    private static final class FileSecretStore implements SecretStore {
        private final Path file;

        FileSecretStore(Path file) {
            this.file = file;
        }

        private synchronized Map<String, String> load() {
            Map<String, String> map = new LinkedHashMap<>();
            if (!Files.exists(file)) return map;
            try {
                Map<String, Object> parsed = Json.asMap(Json.parse(HttpSupport.readUtf8(file)));
                for (Map.Entry<String, Object> e : parsed.entrySet()) {
                    if (e.getValue() != null) map.put(e.getKey(), String.valueOf(e.getValue()));
                }
            } catch (Exception ignored) {}
            return map;
        }

        private synchronized void save(Map<String, String> map) {
            try {
                HttpSupport.writeUtf8(file, Json.stringify(map));
                try {
                    Set<PosixFilePermission> perms = EnumSet.of(
                        PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE
                    );
                    Files.setPosixFilePermissions(file, perms);
                } catch (Throwable ignored) {}
            } catch (Exception ignored) {}
        }

        @Override
        public String getSecret(String key) {
            return load().getOrDefault(key, "");
        }

        @Override
        public void putSecret(String key, String value) {
            Map<String, String> m = load();
            m.put(key, value);
            save(m);
        }

        @Override
        public void deleteSecret(String key) {
            Map<String, String> m = load();
            if (m.remove(key) != null) save(m);
        }
    }
}
