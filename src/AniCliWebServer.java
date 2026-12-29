
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/**
 * Main HTTP server uniting the ani-cli anime bridge, AniList metadata,
 * MangaDex Manga/Manhwa reader APIs, HLS/image proxies, and static frontend.
 */
public final class AniCliWebServer {
    private final Path projectRoot;
    private final Path publicDir;
    private volatile AssetProvider assets;
    private final Map<String, byte[]> staticCache = new ConcurrentHashMap<>();
    private final Map<String, Object[]> suggestCache = new ConcurrentHashMap<>();
    private final Map<String, Object[]> adaptCache = new ConcurrentHashMap<>();
    private final Map<String, Object[]> animeDetailCache = new ConcurrentHashMap<>();
    private final ExecutorService bgExec = Executors.newCachedThreadPool();
    private final AniCliEngine aniCli;
    private final AniListClient aniList;
    private final MangaDexClient mangaDex;
    private final AtsuClient atsu;
    private final WeebCentralClient weebCentral;
    private final MangaPillClient mangaPill;
    private final MgekoClient mgeko;
    private final FlameComicsClient flameComics;
    private final MangaKatanaClient mangaKatana;
    private final ComicAliasResolver aliasResolver;
    private final RoyalRoadClient royalRoad;
    private final BakaTsukiClient bakaTsuki;
    private final RanobeDbClient ranobeDb;
    private final SyosetuClient syosetu;
    private final NovelDownloadManager novelDownloads;
    private final Map<String, String> comicTitleCache = new ConcurrentHashMap<>();
    private final Map<String, Object[]> chapterFillCache = new ConcurrentHashMap<>();
    public interface DownloadNotifier {
        void onStateChanged(Map<String, Object> activeSnapshot);
        void onTerminalEvent(Map<String, Object> event);
    }

    private static volatile ComicDownloadManager.StorageProvider sharedStorageProvider;
    private static volatile BooleanSupplier sharedWifiChecker;
    private static volatile NetworkCompatManager.SecretStore sharedSecretStore;
    private static volatile java.util.function.Supplier<Map<String, Object>> sharedNetInfoSupplier;
    private static volatile DownloadNotifier sharedDownloadNotifier;
    private static volatile AniCliWebServer activeInstance;

    public static void configureDownloadNotifier(DownloadNotifier notifier) {
        sharedDownloadNotifier = notifier;
        AniCliWebServer inst = activeInstance;
        if (inst != null && notifier != null) {
            notifier.onStateChanged(inst.buildActiveDownloadSnapshot());
        }
    }

    public static Map<String, Object> getActiveDownloadSnapshot() {
        AniCliWebServer inst = activeInstance;
        return inst != null ? inst.buildActiveDownloadSnapshot() : Map.of("activeCount", 0, "animeActive", 0, "comicActive", 0, "percent", 0, "detail", "");
    }

    public static void restartDownloadByType(String mediaType, String id) {
        AniCliWebServer inst = activeInstance;
        if (inst == null || id == null || id.trim().isEmpty()) return;
        if ("anime".equalsIgnoreCase(mediaType)) {
            inst.downloads.restartDownload(id);
        } else {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("action", "resume");
            body.put("id", id);
            inst.comicDownloads.control(body);
        }
    }

    public static void pauseComicQueue() {
        AniCliWebServer inst = activeInstance;
        if (inst == null) return;
        inst.comicDownloads.control(Map.of("action", "pause"));
    }

    private Map<String, Object> buildActiveDownloadSnapshot() {
        int[] an = downloads.getActiveProgress();
        int[] cm = comicDownloads.getActiveProgress();
        int totalActive = an[0] + cm[0];
        int avgPct = totalActive > 0 ? Math.min(100, ((an[1] * an[0]) + (cm[1] * cm[0])) / totalActive) : 0;
        String detail = "";
        if (totalActive == 1) {
            detail = an[0] > 0 ? downloads.getFirstActiveLabel() : comicDownloads.getFirstActiveLabel();
        } else if (totalActive > 1) {
            StringBuilder sb = new StringBuilder();
            if (an[0] > 0) sb.append(an[0]).append(" anime");
            if (cm[0] > 0) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(cm[0]).append(" manga/manhwa");
            }
            detail = sb.toString();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("activeCount", totalActive);
        out.put("animeActive", an[0]);
        out.put("comicActive", cm[0]);
        out.put("percent", avgPct);
        out.put("detail", detail);
        return out;
    }

    private void emitDownloadStateChanged() {
        DownloadNotifier n = sharedDownloadNotifier;
        if (n == null) return;
        try { n.onStateChanged(buildActiveDownloadSnapshot()); } catch (Throwable ignored) {}
    }

    private void emitDownloadTerminalEvent(Map<String, Object> ev) {
        DownloadNotifier n = sharedDownloadNotifier;
        if (n == null) return;
        try { n.onTerminalEvent(ev); } catch (Throwable ignored) {}
    }

    public static void notifyNetworkChanged(String transport) {
        AniCliWebServer inst = activeInstance;
        if (inst != null) {
            inst.netCompat.onNetworkChanged(transport);
            inst.aniCli.clearCaches();
            inst.animeDetailCache.clear();
        }
    }

    private final LibraryStore store;
    private final RecommendationEngine recs;
    private final TrackerClient trackers;
    private final DownloadManager downloads;
    private final ComicDownloadManager comicDownloads;
    private final NetworkCompatManager netCompat;
    private final Map<String, String> lastTrackerPush = new ConcurrentHashMap<>();
    private volatile Map<String, Object> cachedHomeData;
    private volatile long homeCacheExpiresAt = 0L;

    public static void configureAndroidBridges(
            ComicDownloadManager.StorageProvider storageProvider,
            BooleanSupplier wifiChecker
    ) {
        sharedStorageProvider = storageProvider;
        sharedWifiChecker = wifiChecker;
    }

    public static void configureNetworkCompatBridges(
            NetworkCompatManager.SecretStore secretStore,
            java.util.function.Supplier<Map<String, Object>> netInfoSupplier
    ) {
        sharedSecretStore = secretStore;
        sharedNetInfoSupplier = netInfoSupplier;
    }

    public AniCliWebServer(Path projectRoot) throws IOException {
        this.projectRoot = projectRoot;
        this.publicDir = projectRoot.resolve("public").normalize();
        this.netCompat = new NetworkCompatManager(projectRoot, sharedSecretStore, sharedNetInfoSupplier);
        HttpSupport.setNetworkCompat(this.netCompat);
        this.aniCli = new AniCliEngine(projectRoot);
        this.aniList = new AniListClient();
        this.mangaDex = new MangaDexClient();
        this.atsu = new AtsuClient();
        this.weebCentral = new WeebCentralClient();
        this.mangaPill = new MangaPillClient();
        this.mgeko = new MgekoClient();
        this.flameComics = new FlameComicsClient();
        this.mangaKatana = new MangaKatanaClient();
        this.aliasResolver = new ComicAliasResolver(this.aniList, this.bgExec);
        this.royalRoad = new RoyalRoadClient();
        this.bakaTsuki = new BakaTsukiClient();
        this.ranobeDb = new RanobeDbClient();
        this.syosetu = new SyosetuClient();
        this.novelDownloads = new NovelDownloadManager(projectRoot);
        this.store = new LibraryStore(projectRoot);
        this.recs = new RecommendationEngine(projectRoot, this.aniList, this.atsu, this.store);
        this.trackers = new TrackerClient(projectRoot);
        this.downloads = new DownloadManager(projectRoot);
        this.comicDownloads = new ComicDownloadManager(
            projectRoot, sharedStorageProvider, sharedWifiChecker,
            this.atsu, this.weebCentral, this.mangaPill, this.mangaDex, this.mgeko
        );
        this.comicDownloads.setExtraClients(this.flameComics, this.mangaKatana);
        this.downloads.setListeners(this::emitDownloadStateChanged, this::emitDownloadTerminalEvent);
        this.comicDownloads.setListeners(this::emitDownloadStateChanged, this::emitDownloadTerminalEvent);
        activeInstance = this;
    }

    public static void main(String[] args) throws Exception {
        int port = 4862;
        String envPort = System.getenv("PORT");
        if (envPort != null && !envPort.isBlank()) {
            port = Integer.parseInt(envPort.trim());
        } else if (args.length > 0) {
            port = Integer.parseInt(args[0].trim());
        }

        Path root = Paths.get("").toAbsolutePath().normalize();
        if (!Files.isDirectory(root.resolve("public")) && Files.isDirectory(root.getParent().resolve("public"))) {
            root = root.getParent();
        }
        MiniHttpServer server = startServer(root, port, null);
        System.out.println("PSI_WEB_READY http://127.0.0.1:" + server.getPort());
    }

    public void setAssetProvider(AssetProvider assets) {
        this.assets = assets;
        this.staticCache.clear();
    }

    public static MiniHttpServer startServer(Path projectRoot, int port, AssetProvider assets) throws IOException {
        try { System.setProperty("http.maxConnections", "32"); } catch (Exception ignored) {}
        AniCliWebServer app = new AniCliWebServer(projectRoot);
        if (assets != null) app.setAssetProvider(assets);
        MiniHttpServer server = new MiniHttpServer("127.0.0.1", port, app::handleApi, app::handleStatic);
        server.start();
        return server;
    }

    private void handleApi(MiniHttpServer.HttpContext ex) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(ex.method())) {
            HttpSupport.addCors(ex);
            ex.sendEmpty(204);
            return;
        }
        String path = ex.path();
        Map<String, String> q = HttpSupport.parseQuery(ex.rawQuery());
        try {
            switch (path) {
                case "/api/system/status" -> {
                    Map<String, Object> cfg = store.loadConfig();
                    Map<String, Object> env = aniCli.detectEnvironment(cfg);
                    env.put("config", cfg);
                    env.put("aniHsts", store.readAniHsts());
                    env.put("netCompat", netCompat.getSummary());
                    HttpSupport.sendJson(ex, 200, env);
                }
                case "/api/system/config" -> {
                    if (!"POST".equalsIgnoreCase(ex.method())) {
                        HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
                        return;
                    }
                    Map<String, Object> incoming = Json.asMap(Json.parse(ex.bodyString()));
                    Map<String, Object> saved = store.saveConfig(incoming);
                    Map<String, Object> env = aniCli.detectEnvironment(saved);
                    env.put("config", saved);
                    env.put("netCompat", netCompat.getSummary());
                    HttpSupport.sendJson(ex, 200, env);
                }
                case "/api/netcompat/status" -> HttpSupport.sendJson(ex, 200, netCompat.getStatus());
                case "/api/netcompat/config" -> {
                    if (!"POST".equalsIgnoreCase(ex.method())) {
                        HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
                        return;
                    }
                    Map<String, Object> body = ex.bodyString().isBlank() ? Map.of() : Json.asMap(Json.parse(ex.bodyString()));
                    HttpSupport.sendJson(ex, 200, netCompat.updateConfig(body));
                }
                case "/api/netcompat/test" -> {
                    if (!"POST".equalsIgnoreCase(ex.method())) {
                        HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
                        return;
                    }
                    boolean failedOnly = "1".equals(q.get("failedOnly")) || "true".equalsIgnoreCase(q.get("failedOnly"));
                    if (!failedOnly && !ex.bodyString().isBlank()) {
                        Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
                        failedOnly = Json.boolVal(body.get("failedOnly"), false);
                    }
                    HttpSupport.sendJson(ex, 200, netCompat.runDiagnostics(failedOnly));
                }
                case "/api/netcompat/cache/invalidate" -> {
                    if (!"POST".equalsIgnoreCase(ex.method())) {
                        HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
                        return;
                    }
                    netCompat.invalidateHealthCache("Manual cache reset");
                    aniCli.clearCaches();
                    animeDetailCache.clear();
                    HttpSupport.sendJson(ex, 200, netCompat.getStatus());
                }
                case "/api/netcompat/source/report-failure" -> {
                    if (!"POST".equalsIgnoreCase(ex.method())) {
                        HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
                        return;
                    }
                    Map<String, Object> body = ex.bodyString().isBlank() ? Map.of() : Json.asMap(Json.parse(ex.bodyString()));
                    String scopeKey = Json.str(body, "scopeKey");
                    String host = Json.str(body, "host");
                    String rawUrl = Json.str(body, "url");
                    if (host.isEmpty() && !rawUrl.isEmpty()) host = HttpSupport.hostOf(rawUrl);
                    String category = Json.str(body, "category");
                    String reason = NetworkCompatManager.sanitizeTextForLog(Json.str(body, "reason"));
                    String miruroId = Json.str(body, "miruroId");
                    String ep = Json.str(body, "ep");
                    String mode = Json.str(body, "mode");
                    String chId = Json.str(body, "chapterId");
                    String src = Json.str(body, "source");
                    if (scopeKey.isEmpty()) {
                        if (!miruroId.isEmpty() && !host.isEmpty()) {
                            scopeKey = "anime:" + miruroId + ":" + (ep.isEmpty() ? "1" : ep) + ":" + ("dub".equalsIgnoreCase(mode) ? "dub" : "sub") + ":" + host;
                        } else if (!chId.isEmpty()) {
                            scopeKey = "comic:" + (src.isEmpty() ? inferComicSource(chId) : src) + ":" + chId;
                        }
                    }
                    netCompat.reportPlaybackFailure(scopeKey, host, category.isEmpty() ? "API_FAILURE" : category, reason);
                    if (!miruroId.isEmpty()) {
                        aniCli.invalidateStreamCache(miruroId, ep, mode);
                    }
                    HttpSupport.sendJson(ex, 200, Map.of("ok", true, "scopeKey", scopeKey, "host", host));
                }
                case "/api/netcompat/logs/clear" -> {
                    if (!"POST".equalsIgnoreCase(ex.method())) {
                        HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
                        return;
                    }
                    netCompat.clearLogs();
                    HttpSupport.sendJson(ex, 200, netCompat.getStatus());
                }
                case "/api/home" -> handleHome(ex);
                case "/api/search/suggest" -> HttpSupport.sendJson(ex, 200, handleSearchSuggest(q));
                case "/api/anime/trending" -> {
                    int page = parseInt(q.get("page"), 1);
                    String sort = q.getOrDefault("sort", "TRENDING_DESC");
                    List<Map<String, Object>> items;
                    try { items = aniList.trending("ANIME", sort, page, 24, ""); }
                    catch (Exception e) { items = fetchJikanTrendingAnime(); }
                    HttpSupport.sendJson(ex, 200, Map.of("items", items));
                }
                case "/api/anime/browse" -> {
                    Set<Integer> exclIds = resolveExcludedAnimeIds(q.getOrDefault("excludeList", ""));
                    Map<String, Object> result;
                    try {
                        result = new LinkedHashMap<>(aniList.browseAnime(q, exclIds));
                    } catch (Exception e) {
                        List<Map<String, Object>> fb = fetchJikanTrendingAnime();
                        result = new LinkedHashMap<>();
                        result.put("items", fb);
                        result.put("page", parseInt(q.get("page"), 1));
                        result.put("total", fb.size());
                        result.put("hasNextPage", false);
                        result.put("source", "jikan");
                    }
                    String lang = q.getOrDefault("language", "").trim().toLowerCase(Locale.ROOT);
                    String qKw = q.getOrDefault("q", "").trim();
                    if ("dub".equals(lang) && qKw.isEmpty()) {
                        result.put("languageNote", "Enter a title keyword to verify dubbed audio availability per anime.");
                    } else if (("dub".equals(lang) || "sub".equals(lang)) && !qKw.isEmpty()) {
                        try {
                            List<Map<String, Object>> mir = aniCli.search(qKw);
                            Map<String, Map<String, Object>> byTitle = new HashMap<>();
                            for (Map<String, Object> mr : mir) {
                                byTitle.put(normalizeTitle(Json.str(mr, "title")), mr);
                            }
                            List<Map<String, Object>> filtered = new ArrayList<>();
                            for (Object obj : Json.asList(result.get("items"))) {
                                Map<String, Object> it = Json.asMap(obj);
                                Map<String, Object> mr = byTitle.get(normalizeTitle(Json.str(it, "title")));
                                if (mr == null) { filtered.add(it); continue; }
                                int dubC = Json.numInt(mr.get("dubCount"), 0);
                                int subC = Json.numInt(mr.get("subCount"), 0);
                                if ("dub".equals(lang) && dubC > 0) filtered.add(it);
                                else if ("sub".equals(lang) && (subC > 0 || dubC == 0)) filtered.add(it);
                            }
                            if (!filtered.isEmpty()) result.put("items", filtered);
                        } catch (Exception ignored) {}
                    }
                    HttpSupport.sendJson(ex, 200, result);
                }
                case "/api/anime/lucky" -> {
                    Set<Integer> exclIds = resolveExcludedAnimeIds(q.getOrDefault("excludeList", ""));
                    Map<String, String> f = new LinkedHashMap<>(q);
                    f.put("limit", "20");
                    int page = 1 + new Random().nextInt(4);
                    f.put("page", String.valueOf(page));
                    Map<String, Object> res = aniList.browseAnime(f, exclIds);
                    List<Object> items = Json.asList(res.get("items"));
                    if (items.isEmpty() && page > 1) {
                        f.put("page", "1");
                        res = aniList.browseAnime(f, exclIds);
                        items = Json.asList(res.get("items"));
                    }
                    Map<String, Object> pick = items.isEmpty() ? Map.of() : Json.asMap(items.get(new Random().nextInt(items.size())));
                    HttpSupport.sendJson(ex, 200, Map.of("item", pick, "source", "anilist"));
                }
                case "/api/recommendations" -> {
                    String kind = q.getOrDefault("kind", "comics");
                    int limit = parseInt(q.get("limit"), 15);
                    boolean refresh = "1".equals(q.get("refresh")) || "true".equalsIgnoreCase(q.get("refresh"));
                    HttpSupport.sendJson(ex, 200, recs.recommend(kind, limit, refresh));
                }
                case "/api/recommendations/feedback" -> {
                    if (!"POST".equalsIgnoreCase(ex.method())) {
                        HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
                        return;
                    }
                    Map<String, Object> body = ex.bodyString().trim().isEmpty() ? Map.of() : Json.asMap(Json.parse(ex.bodyString()));
                    HttpSupport.sendJson(ex, 200, recs.feedback(body));
                }
                case "/api/manga/filters" -> HttpSupport.sendJson(ex, 200, buildFilterMetadata());
                case "/api/manga/lucky" -> {
                    String source = q.getOrDefault("source", "weebcentral").toLowerCase(Locale.ROOT);
                    String genresParam = q.getOrDefault("genres", q.getOrDefault("genre", ""));
                    String demographic = q.getOrDefault("demographic", "");
                    if ("atsu".equals(source) && AtsuClient.supportsAllFilters(genresParam, demographic)) {
                        HttpSupport.sendJson(ex, 200, atsu.lucky(q));
                    } else if ("mgeko".equals(source)) {
                        Map<String, String> f = new LinkedHashMap<>(q);
                        f.put("page", String.valueOf(1 + new Random().nextInt(5)));
                        List<Object> items = Json.asList(mgeko.browseAdvanced(f).get("items"));
                        Map<String, Object> pick = items.isEmpty() ? Map.of() : Json.asMap(items.get(new Random().nextInt(items.size())));
                        HttpSupport.sendJson(ex, 200, Map.of("item", pick, "source", "mgeko"));
                    } else {
                        Map<String, String> f = new LinkedHashMap<>(q);
                        f.put("limit", "20");
                        f.put("page", String.valueOf(1 + new Random().nextInt(3)));
                        List<Object> items = Json.asList(mangaDex.browseAdvanced(f).get("items"));
                        if (items.isEmpty()) {
                            f.put("page", "1");
                            items = Json.asList(mangaDex.browseAdvanced(f).get("items"));
                        }
                        Map<String, Object> pick = items.isEmpty() ? Map.of() : Json.asMap(items.get(new Random().nextInt(items.size())));
                        HttpSupport.sendJson(ex, 200, Map.of("item", pick, "source", "mangadex"));
                    }
                }
                case "/api/anime/search" -> {
                    String query = q.getOrDefault("q", "").trim();
                    if (query.isEmpty()) {
                        HttpSupport.sendJson(ex, 200, Map.of("items", List.of()));
                        return;
                    }
                    HttpSupport.sendJson(ex, 200, Map.of("items", aniCli.search(query)));
                }
                case "/api/anime/detail" -> handleAnimeDetail(ex, q);
                case "/api/anime/episodes" -> {
                    String miruroId = q.getOrDefault("id", "").trim();
                    if (miruroId.isEmpty()) {
                        HttpSupport.sendJson(ex, 400, Map.of("error", "Missing miruro id"));
                        return;
                    }
                    HttpSupport.sendJson(ex, 200, aniCli.episodes(miruroId));
                }
                case "/api/anime/stream" -> handleAnimeStream(ex, q);
                case "/api/anime/nextep" -> {
                    String query = q.getOrDefault("q", "").trim();
                    List<Map<String, Object>> items = query.isEmpty()
                        ? aniList.upcomingCountdowns(24)
                        : aniList.searchSchedule(query);
                    HttpSupport.sendJson(ex, 200, Map.of("items", items));
                }
                case "/api/schedule/week" -> {
                    long nowSec = System.currentTimeMillis() / 1000L;
                    long start = parseLong(q.get("start"), nowSec - 7L * 86400L);
                    long end = parseLong(q.get("end"), start + 8L * 86400L);
                    List<Map<String, Object>> items = aniList.weeklySchedule(start, end);
                    HttpSupport.sendJson(ex, 200, Map.of("start", start, "end", end, "items", items));
                }
                case "/api/anime/launch-external" -> {
                    if (!"POST".equalsIgnoreCase(ex.method())) {
                        HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
                        return;
                    }
                    Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
                    HttpSupport.sendJson(ex, 200, aniCli.launchExternalPlayer(body, store.loadConfig()));
                }
                case "/api/proxy/m3u8" -> HttpSupport.handleProxyM3u8(ex);
                case "/api/proxy/asset" -> HttpSupport.handleProxyAsset(ex);
                case "/api/manga/browse" -> {
                    String source = q.getOrDefault("source", "weebcentral").toLowerCase(Locale.ROOT);
                    String type = q.getOrDefault("type", "all");
                    String query = q.getOrDefault("q", "");
                    int page = parseInt(q.get("page"), 1);
                    String genresParam = q.getOrDefault("genres", q.getOrDefault("genre", ""));
                    String demographic = q.getOrDefault("demographic", "");
                    String routedFor = "";
                    String effectiveSource = source;
                    if ("atsu".equals(source) && !AtsuClient.supportsAllFilters(genresParam, demographic)) {
                        effectiveSource = "mangadex";
                        routedFor = (demographic != null && !demographic.trim().isEmpty()) ? "demographic" : "genre";
                    }
                    Map<String, Object> result = new LinkedHashMap<>(switch (effectiveSource) {
                        case "weebcentral" -> weebCentral.browseAdvanced(q);
                        case "flamecomics" -> flameComics.browse(type, query, q.getOrDefault("sort", "popular"), page, 24);
                        case "mangakatana" -> mangaKatana.browse(type, query, page);
                        case "mangapill" -> mangaPill.browse(type, query, page);
                        case "mangadex" -> mangaDex.browseAdvanced(q);
                        case "mgeko" -> mgeko.browseAdvanced(q);
                        default -> atsu.browseAdvanced(q);
                    });
                    result.put("effectiveSource", effectiveSource);
                    if (!routedFor.isEmpty()) result.put("routedForFilter", routedFor);
                    HttpSupport.sendJson(ex, 200, result);
                }
                case "/api/manga/detail" -> {
                    String id = q.getOrDefault("id", "").trim();
                    if (id.isEmpty()) {
                        HttpSupport.sendJson(ex, 400, Map.of("error", "Missing manga id"));
                        return;
                    }
                    Map<String, Object> detail = id.startsWith("at:")
                        ? new LinkedHashMap<>(atsu.detail(id))
                        : (id.startsWith("fc:")
                            ? new LinkedHashMap<>(flameComics.detail(id))
                            : (id.startsWith("mk:")
                                ? new LinkedHashMap<>(mangaKatana.detail(id))
                                : (id.startsWith("mg:")
                                    ? new LinkedHashMap<>(mgeko.detail(id))
                                    : (id.startsWith("wc:")
                                        ? new LinkedHashMap<>(weebCentral.detail(id))
                                        : (id.startsWith("mp:")
                                            ? new LinkedHashMap<>(mangaPill.detail(id))
                                            : new LinkedHashMap<>(mangaDex.detail(id)))))));
                    String dTitleCache = Json.str(detail, "title").trim();
                    if (!dTitleCache.isEmpty()) comicTitleCache.put(id, dTitleCache);

                    int alId = parseInt(Json.str(detail, "anilistId"), 0);
                    String adaptKey = alId > 0 ? ("id:" + alId) : ("title:" + Json.str(detail, "title").toLowerCase(Locale.ROOT).trim());
                    Object[] cachedAdapt = !adaptKey.endsWith(":") ? adaptCache.get(adaptKey) : null;
                    if (cachedAdapt != null && System.currentTimeMillis() < (Long) cachedAdapt[0]) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> prevAdapt = (Map<String, Object>) cachedAdapt[1];
                        if (!prevAdapt.isEmpty()) detail.put("animeAdaptation", prevAdapt);
                    } else if (!adaptKey.endsWith(":")) {
                        Future<Map<String, Object>> adaptFut = null;
                        if (alId > 0) {
                            final int fAlId = alId;
                            adaptFut = bgExec.submit(() -> {
                                try { return findBestAnimeAdaptation(aniList.detail(fAlId)); }
                                catch (Exception e) { return null; }
                            });
                        } else if (!id.startsWith("wc:") || Boolean.TRUE.equals(detail.get("hasAnimeFlag"))) {
                            final String dTitle = Json.str(detail, "title");
                            adaptFut = bgExec.submit(() -> {
                                try { return findBestAnimeAdaptation(aniList.findAnimeAdaptationByTitle(dTitle)); }
                                catch (Exception e) { return null; }
                            });
                        }
                        if (adaptFut != null) {
                            try {
                                Map<String, Object> adapt = adaptFut.get(2800, TimeUnit.MILLISECONDS);
                                adaptCache.put(adaptKey, new Object[]{
                                    System.currentTimeMillis() + 10 * 60 * 1000L,
                                    adapt != null ? adapt : Map.of()
                                });
                                if (adapt != null) detail.put("animeAdaptation", adapt);
                            } catch (TimeoutException te) {
                                adaptFut.cancel(true);
                            } catch (Exception ignored) {
                                adaptFut.cancel(true);
                                adaptCache.put(adaptKey, new Object[]{ System.currentTimeMillis() + 2 * 60 * 1000L, Map.of() });
                            }
                        }
                    }
                    HttpSupport.sendJson(ex, 200, detail);
                }
                case "/api/manga/chapters" -> {
                    String id = q.getOrDefault("id", "").trim();
                    if (id.isEmpty()) {
                        HttpSupport.sendJson(ex, 400, Map.of("error", "Missing manga id"));
                        return;
                    }
                    String lang = q.getOrDefault("lang", "en");
                    String order = q.getOrDefault("order", "asc");
                    int offset = parseInt(q.get("offset"), 0);
                    int limit = parseInt(q.get("limit"), 250);
                    String titleHint = q.getOrDefault("title", "").trim();
                    String typeHint = q.getOrDefault("type", "").trim();
                    String fillMode = q.getOrDefault("fill", "auto").trim().toLowerCase(Locale.ROOT);
                    if (!titleHint.isEmpty()) comicTitleCache.put(id, titleHint);
                    else titleHint = comicTitleCache.getOrDefault(id, "");

                    Map<String, Object> ch = new LinkedHashMap<>(fetchChaptersById(id, lang, order, offset, limit));
                    String primarySrc = inferComicSource(id);
                    List<Map<String, Object>> baseList = new ArrayList<>();
                    for (Object o : Json.asList(ch.get("chapters"))) baseList.add(new LinkedHashMap<>(Json.asMap(o)));
                    int primaryTotal = baseList.size();

                    Set<Integer> readableInts = new HashSet<>();
                    int maxInt = 0;
                    for (Map<String, Object> row : baseList) {
                        if (!Json.boolVal(row.get("readable"), true)) continue;
                        int iv = parseChapterFloorInt(Json.str(row, "chapter"));
                        if (iv > 0) {
                            readableInts.add(iv);
                            if (iv > maxInt) maxInt = iv;
                        }
                    }
                    boolean hasGaps = maxInt > 0 && readableInts.size() < maxInt;
                    boolean shouldFill = !"0".equals(fillMode) && !"false".equals(fillMode)
                        && !titleHint.isEmpty()
                        && ("1".equals(fillMode) || "true".equals(fillMode) || readableInts.size() <= 10 || hasGaps);

                    int filledMissingCount = 0;
                    List<String> filledSources = new ArrayList<>();
                    boolean checkedAllSources = false;
                    if (shouldFill) {
                        checkedAllSources = true;
                        String fk = id + "|" + canonicalComicTitle(titleHint) + "|" + primarySrc;
                        Object[] fc = chapterFillCache.get(fk);
                        List<Map<String, Object>> extras = null;
                        if (fc != null && System.currentTimeMillis() < (Long) fc[0] && !"1".equals(fillMode)) {
                            @SuppressWarnings("unchecked")
                            List<Map<String, Object>> cachedEx = (List<Map<String, Object>>) fc[1];
                            extras = cachedEx;
                        } else {
                            extras = collectMissingChaptersAcrossSources(primarySrc, titleHint, typeHint, readableInts, order);
                            chapterFillCache.put(fk, new Object[]{ System.currentTimeMillis() + 4L * 60L * 1000L, extras });
                        }
                        if (extras != null && !extras.isEmpty()) {
                            Set<String> srcSet = new LinkedHashSet<>();
                            for (Map<String, Object> exRow : extras) {
                                int iv = parseChapterFloorInt(Json.str(exRow, "chapter"));
                                if (iv > 0 && readableInts.contains(iv)) continue;
                                baseList.add(exRow);
                                if (iv > 0) readableInts.add(iv);
                                filledMissingCount++;
                                String fs = Json.str(exRow, "filledFrom");
                                if (!fs.isEmpty()) srcSet.add(fs);
                            }
                            filledSources.addAll(srcSet);
                            boolean desc = "desc".equalsIgnoreCase(order);
                            baseList.sort((a, b) -> {
                                double na = parseChapterDouble(Json.str(a, "chapter"));
                                double nb = parseChapterDouble(Json.str(b, "chapter"));
                                int cmp = desc ? Double.compare(nb, na) : Double.compare(na, nb);
                                if (cmp != 0) return cmp;
                                return Json.str(a, "group").compareToIgnoreCase(Json.str(b, "group"));
                            });
                        }
                    }

                    ch.put("chapters", baseList);
                    ch.put("total", baseList.size());
                    ch.put("primaryTotal", primaryTotal);
                    ch.put("filledMissingCount", filledMissingCount);
                    ch.put("filledSources", filledSources);
                    ch.put("checkedAllSources", checkedAllSources);
                    HttpSupport.sendJson(ex, 200, ch);
                }
                case "/api/manga/pages" -> handleMangaPages(ex, q);
                case "/api/manga/sources" -> handleMangaSourcesLookup(ex, q);
                case "/api/manga/image" -> HttpSupport.handleMangaImageProxy(ex);
                case "/api/novel/catalog" -> handleNovelCatalog(ex, q);
                case "/api/novel/detail" -> handleNovelDetail(ex, q);
                case "/api/novel/chapter" -> handleNovelChapter(ex, q);
                case "/api/novel/asset" -> handleNovelAsset(ex, q);
                case "/api/novel/downloads" -> HttpSupport.sendJson(ex, 200, Map.of("items", novelDownloads.listDownloads()));
                case "/api/novel/downloads/enqueue" -> handleNovelDownloadEnqueue(ex);
                case "/api/novel/downloads/delete" -> handleNovelDownloadDelete(ex, q);
                case "/api/novel/import" -> handleNovelImport(ex);
                case "/api/library" -> handleLibrary(ex);
                case "/api/library/export" -> handleLibraryExport(ex, q);
                case "/api/library/import" -> handleLibraryImport(ex);
                case "/api/library/progress" -> {
                    Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
                    Map<String, Object> lib = store.recordProgress(body);
                    HttpSupport.sendJson(ex, 200, lib);
                    String key = Json.str(body, "key");
                    Map<String, Object> trackedMap = Json.asMap(lib.get("trackedItems"));
                    Map<String, Object> tr = Json.asMap(trackedMap.get(key));
                    if (!tr.isEmpty()) {
                        String sig = Json.str(tr, "status") + "|" + Json.numInt(tr.get("progress"), 0);
                        if (!sig.equals(lastTrackerPush.get(key))) {
                            lastTrackerPush.put(key, sig);
                            bgExec.submit(() -> trackers.pushAsyncToConnectedTrackers(aniList, tr));
                        }
                    }
                }
                case "/api/library/track" -> {
                    Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
                    Map<String, Object> lib = store.upsertTracked(body);
                    recs.invalidate("anime".equalsIgnoreCase(Json.str(body, "mediaType")) ? "anime" : "comics");
                    HttpSupport.sendJson(ex, 200, lib);
                    String key = Json.str(body, "key");
                    Map<String, Object> tr = Json.asMap(Json.asMap(lib.get("trackedItems")).get(key));
                    if (!tr.isEmpty()) {
                        bgExec.submit(() -> trackers.pushAsyncToConnectedTrackers(aniList, tr));
                    }
                }
                case "/api/trackers/status" -> HttpSupport.sendJson(ex, 200, trackers.getPublicStatus());
                case "/api/trackers/connect" -> handleTrackerConnect(ex);
                case "/api/trackers/disconnect" -> {
                    Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
                    HttpSupport.sendJson(ex, 200, trackers.disconnect(Json.str(body, "service")));
                }
                case "/api/trackers/sync" -> handleTrackerSync(ex);
                case "/api/trackers/mal/callback" -> handleMalOAuthCallback(ex, q);
                case "/api/library/bookmark" -> {
                    Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
                    recs.invalidate("anime".equalsIgnoreCase(Json.str(body, "mediaType")) ? "anime" : "comics");
                    HttpSupport.sendJson(ex, 200, store.toggleBookmark(body));
                }
                case "/api/library/remove" -> {
                    Map<String, Object> body = ex.bodyString().isBlank() ? Map.of() : Json.asMap(Json.parse(ex.bodyString()));
                    String key = !Json.str(body, "key").isEmpty() ? Json.str(body, "key") : q.getOrDefault("key", "");
                    String list = !Json.str(body, "list").isEmpty() ? Json.str(body, "list") : q.getOrDefault("list", "all");
                    HttpSupport.sendJson(ex, 200, store.removeItem(key, list));
                }
                case "/api/downloads" -> HttpSupport.sendJson(ex, 200, Map.of("items", downloads.listDownloads()));
                case "/api/downloads/start" -> {
                    if (!"POST".equalsIgnoreCase(ex.method())) {
                        HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
                        return;
                    }
                    Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
                    HttpSupport.sendJson(ex, 200, downloads.startDownload(body));
                }
                case "/api/downloads/restart" -> {
                    if (!"POST".equalsIgnoreCase(ex.method())) {
                        HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
                        return;
                    }
                    Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
                    HttpSupport.sendJson(ex, 200, downloads.restartDownload(Json.str(body, "id")));
                }
                case "/api/downloads/pause" -> {
                    if (!"POST".equalsIgnoreCase(ex.method())) {
                        HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
                        return;
                    }
                    Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
                    HttpSupport.sendJson(ex, 200, downloads.pauseDownload(Json.str(body, "id")));
                }
                case "/api/downloads/resume" -> {
                    if (!"POST".equalsIgnoreCase(ex.method())) {
                        HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
                        return;
                    }
                    Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
                    HttpSupport.sendJson(ex, 200, downloads.restartDownload(Json.str(body, "id")));
                }
                case "/api/downloads/delete" -> {
                    String id = q.getOrDefault("id", "").trim();
                    HttpSupport.sendJson(ex, 200, Map.of("deleted", downloads.deleteDownload(id)));
                }
                case "/api/storage/info" -> {
                    long animeBytes = 0L;
                    for (Map<String, Object> d : downloads.listDownloads()) {
                        animeBytes += Json.numLong(d.get("bytes"), 0L);
                    }
                    Map<String, Object> cs = comicDownloads.getStatusSummary();
                    Map<String, Object> out = new LinkedHashMap<>();
                    out.put("volumes", cs.get("storage"));
                    out.put("defaultStorageId", cs.get("defaultStorageId"));
                    out.put("wifiOnly", cs.get("wifiOnly"));
                    out.put("isWifi", cs.get("isWifi"));
                    out.put("totalAnimeBytes", animeBytes);
                    out.put("totalComicBytes", cs.get("totalBytes"));
                    HttpSupport.sendJson(ex, 200, out);
                }
                case "/api/manga-downloads" -> HttpSupport.sendJson(ex, 200, comicDownloads.getStatusSummary());
                case "/api/manga-downloads/enqueue" -> {
                    if (!"POST".equalsIgnoreCase(ex.method())) {
                        HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
                        return;
                    }
                    Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
                    HttpSupport.sendJson(ex, 200, comicDownloads.enqueue(body));
                }
                case "/api/manga-downloads/control" -> {
                    if (!"POST".equalsIgnoreCase(ex.method())) {
                        HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
                        return;
                    }
                    Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
                    HttpSupport.sendJson(ex, 200, comicDownloads.control(body));
                }
                case "/api/manga-downloads/switch-source" -> {
                    if (!"POST".equalsIgnoreCase(ex.method())) {
                        HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
                        return;
                    }
                    Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
                    String jobId = Json.str(body, "id").trim();
                    String newSource = Json.str(body, "source").trim().toLowerCase(Locale.ROOT);
                    Map<String, Object> job = comicDownloads.getJobSnapshot(jobId);
                    if (job == null) {
                        HttpSupport.sendJson(ex, 404, Map.of("error", "Download job not found"));
                        return;
                    }
                    String title = Json.str(job, "seriesTitle");
                    String chNum = Json.str(job, "chapter");
                    List<String> seedAliases = new ArrayList<>();
                    seedAliases.addAll(comicDownloads.getSeriesAliases(jobId));
                    for (Object o : Json.asList(body.get("aliases"))) {
                        String s = Json.str(o).trim();
                        if (!s.isEmpty()) seedAliases.add(s);
                    }
                    String[] found = resolveChapterOnSourceDetailed(newSource, title, chNum, seedAliases);
                    String newChId = found[0];
                    if (newChId.isEmpty()) {
                        String reason = !found[1].isEmpty() ? found[1] : ("Chapter " + chNum + " was not found on " + newSource);
                        HttpSupport.sendJson(ex, 404, Map.of("error", reason));
                        return;
                    }
                    Map<String, Object> summary = comicDownloads.requeueWithNewSource(jobId, newSource, newChId);
                    HttpSupport.sendJson(ex, 200, Map.of("switched", true, "source", newSource, "chapterId", newChId, "summary", summary));
                }
                case "/api/manga-downloads/delete" -> {
                    Map<String, Object> body = ex.bodyString().isBlank() ? Map.of() : Json.asMap(Json.parse(ex.bodyString()));
                    String sk = !Json.str(body, "seriesKey").isEmpty() ? Json.str(body, "seriesKey") : q.getOrDefault("seriesKey", "");
                    String cid = !Json.str(body, "chapterId").isEmpty() ? Json.str(body, "chapterId") : q.getOrDefault("chapterId", "");
                    boolean deleted = comicDownloads.delete(sk, cid);
                    Map<String, Object> res = new LinkedHashMap<>();
                    res.put("deleted", deleted);
                    res.put("summary", comicDownloads.getStatusSummary());
                    HttpSupport.sendJson(ex, 200, res);
                }
                default -> {
                    if (path.startsWith("/api/downloads/file/")) {
                        downloads.handleFileRequest(ex, path.substring("/api/downloads/file/".length()));
                    } else if (path.startsWith("/api/manga-downloads/file/")) {
                        comicDownloads.handleFileRequest(ex, path.substring("/api/manga-downloads/file/".length()));
                    } else {
                        HttpSupport.sendJson(ex, 404, Map.of("error", "Unknown API route: " + path));
                    }
                }
            }
        } catch (IllegalArgumentException | IllegalStateException e) {
            HttpSupport.sendJson(ex, 400, Map.of("error", e.getMessage()));
        } catch (Exception e) {
            HttpSupport.sendJson(ex, 502, Map.of("error", e.getMessage() != null ? e.getMessage() : e.toString()));
        }
    }

    private void handleHome(MiniHttpServer.HttpContext ex) throws Exception {
        Map<String, String> q = HttpSupport.parseQuery(ex.rawQuery());
        boolean forceRefresh = "1".equals(q.get("refresh"));
        long now = System.currentTimeMillis();
        Map<String, Object> base = forceRefresh ? null : cachedHomeData;

        // On APK and Desktop cold start, return saved disk cache immediately and refresh in background
        if (base == null && !forceRefresh) {
            Map<String, Object> disk = readHomeDiskCache();
            if (!Json.asList(disk.get("trendingAnime")).isEmpty() || !Json.asList(disk.get("topManhwa")).isEmpty()) {
                bgExec.submit(() -> {
                    try { buildFreshHomeData(); } catch (Exception ignored) {}
                });
                Map<String, Object> out = new LinkedHashMap<>(disk);
                out.remove("proxyTargets");
                out.put("stale", true);
                out.put("offline", false);
                out.put("library", store.loadLibrary());
                HttpSupport.sendJson(ex, 200, out);
                return;
            }
        }

        if (base == null || now > homeCacheExpiresAt) {
            base = buildFreshHomeData();
        }

        Map<String, Object> out = new LinkedHashMap<>(base);
        out.put("library", store.loadLibrary());
        HttpSupport.sendJson(ex, 200, out);
    }

    private Map<String, Object> buildFreshHomeData() {
        long now = System.currentTimeMillis();
        var animeFuture = bgExec.submit(() -> {
            try { return aniList.trending("ANIME", "TRENDING_DESC", 1, 14, ""); }
            catch (Exception e) { return fetchJikanTrendingAnime(); }
        });
        var manhwaFuture = bgExec.submit(() -> {
            try { return atsu.browse("manhwa", "", "followedCount", 1, 12); }
            catch (Exception e) {
                try { return weebCentral.browse("manhwa", "", "followedCount", 1, 12); }
                catch (Exception e2) { return Map.<String, Object>of("items", List.of(), "failed", true); }
            }
        });
        var mangaFuture = bgExec.submit(() -> {
            try { return atsu.browse("manga", "", "followedCount", 1, 12); }
            catch (Exception e) {
                try { return weebCentral.browse("manga", "", "followedCount", 1, 12); }
                catch (Exception e2) { return Map.<String, Object>of("items", List.of(), "failed", true); }
            }
        });
        var scheduleFuture = bgExec.submit(() -> {
            try { return aniList.upcomingCountdowns(12); }
            catch (Exception e) { return List.<Map<String, Object>>of(); }
        });

        List<Object> animeList = List.of();
        List<Object> manhwaList = List.of();
        List<Object> mangaList = List.of();
        List<Map<String, Object>> schedList = List.of();
        boolean anyLiveOk = false;

        try {
            List<Map<String, Object>> gotAnime = animeFuture.get(7, TimeUnit.SECONDS);
            if (gotAnime != null && !gotAnime.isEmpty()) {
                animeList = new ArrayList<>(gotAnime);
                anyLiveOk = true;
            }
        } catch (Exception ignored) {}

        try {
            Map<String, Object> mw = manhwaFuture.get(7, TimeUnit.SECONDS);
            List<Object> gotMw = Json.asList(mw.get("items"));
            if (!gotMw.isEmpty()) {
                manhwaList = gotMw;
                anyLiveOk = true;
            }
        } catch (Exception ignored) {}

        try {
            Map<String, Object> mg = mangaFuture.get(7, TimeUnit.SECONDS);
            List<Object> gotMg = Json.asList(mg.get("items"));
            if (!gotMg.isEmpty()) {
                mangaList = gotMg;
                anyLiveOk = true;
            }
        } catch (Exception ignored) {}

        try {
            schedList = scheduleFuture.get(2200, TimeUnit.MILLISECONDS);
        } catch (Exception ignored) {}

        Map<String, Object> diskCache = readHomeDiskCache();
        if (animeList.isEmpty()) animeList = Json.asList(diskCache.get("trendingAnime"));
        if (manhwaList.isEmpty()) manhwaList = Json.asList(diskCache.get("topManhwa"));
        if (mangaList.isEmpty()) mangaList = Json.asList(diskCache.get("topManga"));
        if (schedList.isEmpty()) {
            List<Map<String, Object>> cachedSched = new ArrayList<>();
            for (Object sObj : Json.asList(diskCache.get("schedule"))) {
                cachedSched.add(Json.asMap(sObj));
            }
            schedList = cachedSched;
        }

        Map<String, Object> fresh = new LinkedHashMap<>();
        fresh.put("trendingAnime", animeList);
        fresh.put("topManhwa", manhwaList);
        fresh.put("topManga", mangaList);
        fresh.put("schedule", schedList);
        fresh.put("offline", !anyLiveOk);

        if (anyLiveOk) {
            writeHomeDiskCache(fresh);
            cachedHomeData = fresh;
            homeCacheExpiresAt = now + 2 * 60 * 1000L;
        } else {
            homeCacheExpiresAt = 0L;
        }
        return fresh;
    }

    private List<Map<String, Object>> fetchJikanTrendingAnime() {
        try {
            String raw = HttpSupport.httpGetText(
                "https://api.jikan.moe/v4/top/anime?filter=airing&limit=14",
                HttpSupport.APP_UA, null, null, java.time.Duration.ofSeconds(10)
            );
            Map<String, Object> root = Json.asMap(Json.parse(raw));
            List<Map<String, Object>> out = new ArrayList<>();
            for (Object itemObj : Json.asList(root.get("data"))) {
                Map<String, Object> a = Json.asMap(itemObj);
                String title = !Json.str(a, "title_english").isEmpty() ? Json.str(a, "title_english") : Json.str(a, "title");
                Map<String, Object> images = Json.asMap(Json.asMap(a.get("images")).get("jpg"));
                String cover = !Json.str(images, "large_image_url").isEmpty()
                    ? Json.str(images, "large_image_url")
                    : Json.str(images, "image_url");
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("anilistId", 0);
                m.put("mediaType", "anime");
                m.put("title", title);
                m.put("coverUrl", cover);
                m.put("bannerUrl", cover);
                m.put("format", Json.str(a, "type").isEmpty() ? "TV" : Json.str(a, "type"));
                m.put("status", Json.str(a, "status"));
                m.put("episodeCount", Json.numInt(a.get("episodes"), 0));
                double sc = Json.numDouble(a.get("score"), 0.0);
                m.put("averageScore", sc > 0 ? (int) Math.round(sc * 10.0) : 0);
                m.put("seasonYear", Json.numInt(a.get("year"), 0));
                m.put("description", Json.str(a, "synopsis"));
                out.add(m);
            }
            return out;
        } catch (Exception e) {
            return List.of();
        }
    }

    private Map<String, Object> readHomeDiskCache() {
        try {
            Path f = projectRoot.resolve("data").resolve("home_cache.json");
            if (Files.isRegularFile(f)) {
                Map<String, Object> disk = Json.asMap(Json.parse(HttpSupport.readUtf8(f)));
                for (Object ptObj : Json.asList(disk.get("proxyTargets"))) {
                    Map<String, Object> pt = Json.asMap(ptObj);
                    String directUrl = Json.str(pt, "url");
                    if (!directUrl.isEmpty()) {
                        HttpSupport.registerProxyTarget(
                            directUrl,
                            Json.str(pt, "referer"),
                            Json.str(pt, "origin"),
                            false,
                            false
                        );
                    }
                }
                return disk;
            }
        } catch (Exception ignored) {}
        return Map.of();
    }

    private void writeHomeDiskCache(Map<String, Object> fresh) {
        try {
            Path f = projectRoot.resolve("data").resolve("home_cache.json");
            Map<String, Object> copy = new LinkedHashMap<>(fresh);
            copy.remove("offline");
            List<Map<String, String>> proxyTargets = new ArrayList<>();
            Set<String> seenTokens = new HashSet<>();
            for (String key : List.of("trendingAnime", "topManhwa", "topManga")) {
                for (Object obj : Json.asList(fresh.get(key))) {
                    String cov = Json.str(Json.asMap(obj), "coverUrl");
                    if (cov.startsWith("/api/proxy/asset?t=")) {
                        String tok = cov.substring("/api/proxy/asset?t=".length());
                        int amp = tok.indexOf('&');
                        if (amp >= 0) tok = tok.substring(0, amp);
                        if (seenTokens.add(tok)) {
                            HttpSupport.ProxyTarget pt = HttpSupport.resolveToken(tok);
                            if (pt != null && !pt.url().isBlank()) {
                                Map<String, String> rec = new LinkedHashMap<>();
                                rec.put("url", pt.url());
                                if (!pt.referer().isEmpty()) rec.put("referer", pt.referer());
                                if (!pt.origin().isEmpty()) rec.put("origin", pt.origin());
                                proxyTargets.add(rec);
                            }
                        }
                    }
                }
            }
            copy.put("proxyTargets", proxyTargets);
            HttpSupport.writeUtf8(f, Json.stringify(copy));
        } catch (Exception ignored) {}
    }

    private void handleAnimeDetail(MiniHttpServer.HttpContext ex, Map<String, String> q) throws Exception {
        String miruroId = q.getOrDefault("id", "").trim();
        int alId = parseInt(q.get("anilistId"), 0);
        String title = q.getOrDefault("title", "").trim();
        String cacheKey = miruroId + "|" + alId + "|" + title.toLowerCase(Locale.ROOT);
        Object[] cachedEntry = animeDetailCache.get(cacheKey);
        if (cachedEntry == null && miruroId.isEmpty() && alId > 0) cachedEntry = animeDetailCache.get("al:" + alId);
        if (cachedEntry == null && !miruroId.isEmpty()) cachedEntry = animeDetailCache.get("id:" + miruroId);
        if (cachedEntry != null && System.currentTimeMillis() <= (Long) cachedEntry[0]) {
            @SuppressWarnings("unchecked")
            Map<String, Object> cachedDetail = (Map<String, Object>) cachedEntry[1];
            String cMiruro = Json.str(cachedDetail, "miruroId");
            if (!cMiruro.isEmpty() && !Json.asList(cachedDetail.get("episodes")).isEmpty()) {
                String cEp = q.getOrDefault("ep", "").trim();
                if (cEp.isEmpty()) cEp = Json.str(Json.asList(cachedDetail.get("episodes")).get(0));
                String cMode = "dub".equalsIgnoreCase(q.getOrDefault("mode", "sub")) && Json.boolVal(cachedDetail.get("hasDub"), false) ? "dub" : "sub";
                final String fcMiruro = cMiruro;
                final String fcEp = cEp.isEmpty() ? "1" : cEp;
                final String fcMode = cMode;
                bgExec.submit(() -> aniCli.prewarmStreams(fcMiruro, fcEp, fcMode));
            }
            HttpSupport.sendJson(ex, 200, cachedDetail);
            return;
        }

        final String initMiruroId = miruroId;
        final String initTitle = title;
        final java.util.concurrent.atomic.AtomicBoolean searchFailed = new java.util.concurrent.atomic.AtomicBoolean(false);
        final java.util.concurrent.atomic.AtomicBoolean epsFailed = new java.util.concurrent.atomic.AtomicBoolean(false);
        // Run AniList metadata, Miruro search (when miruroId missing), and Miruro episodes (when miruroId known) in parallel
        Future<Map<String, Object>> alFuture = alId > 0 ? bgExec.submit(() -> {
            try { return aniList.detail(alId); } catch (Exception e) { return Map.<String, Object>of(); }
        }) : null;
        Future<List<Map<String, Object>>> searchFuture = (initMiruroId.isEmpty() && !initTitle.isEmpty()) ? bgExec.submit(() -> {
            try { return aniCli.search(initTitle); } catch (Exception e) { searchFailed.set(true); return List.<Map<String, Object>>of(); }
        }) : null;
        Future<Map<String, Object>> epsFuture = !initMiruroId.isEmpty() ? bgExec.submit(() -> {
            try { return aniCli.episodes(initMiruroId); } catch (Exception e) { epsFailed.set(true); return Map.<String, Object>of(); }
        }) : null;

        Map<String, Object> detail = new LinkedHashMap<>();
        int resolvedAlId = alId;
        String resolvedTitle = title;
        if (alFuture != null) {
            try {
                Map<String, Object> alDetail = alFuture.get();
                if ("MANGA".equalsIgnoreCase(Json.str(alDetail, "aniListType"))) {
                    Map<String, Object> adapt = findBestAnimeAdaptation(alDetail);
                    if (adapt != null) {
                        resolvedAlId = Json.numInt(adapt.get("id"), 0);
                        resolvedTitle = Json.str(adapt, "title");
                        alDetail = resolvedAlId > 0 ? aniList.detail(resolvedAlId) : Map.of();
                        if (searchFuture != null) searchFuture = null;
                    } else {
                        detail.putAll(alDetail);
                        detail.put("miruroId", "");
                        detail.put("episodes", List.of());
                        detail.put("totalEpisodes", 0);
                        detail.put("hasDub", false);
                        detail.put("dubCount", 0);
                        detail.put("noAnimeAdaptation", true);
                        animeDetailCache.put(cacheKey, new Object[]{ System.currentTimeMillis() + 3 * 60_000L, detail });
                        HttpSupport.sendJson(ex, 200, detail);
                        return;
                    }
                }
                detail.putAll(alDetail);
            } catch (Exception ignored) {}
        }

        // Resolve miruroId strictly by AniList ID or exact normalized title (never blind fuzzy hit[0])
        String searchTitle = !Json.str(detail, "title").isEmpty() ? Json.str(detail, "title") : resolvedTitle;
        int searchDubCount = -1;
        if (miruroId.isEmpty() && !searchTitle.isEmpty()) {
            Set<String> wantedTitles = new HashSet<>();
            addNormalizedTitle(wantedTitles, resolvedTitle);
            addNormalizedTitle(wantedTitles, Json.str(detail, "title"));
            addNormalizedTitle(wantedTitles, Json.str(detail, "romajiTitle"));

            Map<String, Object> best = null;
            if (searchFuture != null) {
                List<Map<String, Object>> initHits = searchFuture.get();
                best = matchMiruroHit(initHits, resolvedAlId, wantedTitles);
            }
            if (best == null && (searchFuture == null || searchFailed.get() || !searchTitle.equalsIgnoreCase(resolvedTitle))) {
                try {
                    searchFailed.set(false);
                    List<Map<String, Object>> hits = aniCli.search(searchTitle);
                    best = matchMiruroHit(hits, resolvedAlId, wantedTitles);
                } catch (Exception e) {
                    searchFailed.set(true);
                }
            }
            if (best != null) {
                miruroId = Json.str(best, "miruroId");
                searchDubCount = Json.numInt(best.get("dubCount"), -1);
                if (detail.isEmpty()) detail.putAll(best);
                detail.put("searchIndex", best.get("searchIndex"));
            }
        }
        if (!miruroId.isEmpty()) {
            detail.put("miruroId", miruroId);
            Map<String, Object> eps = epsFuture != null ? epsFuture.get() : aniCli.episodes(miruroId);
            detail.put("episodes", eps.getOrDefault("episodes", List.of()));
            detail.put("totalEpisodes", eps.getOrDefault("totalEpisodes", 0));
            boolean epsHasDub = Json.boolVal(eps.get("hasDub"), false);
            int dubCount = Json.numInt(eps.get("dubCount"), 0);
            if (searchDubCount >= 0 && dubCount == 0) dubCount = searchDubCount;
            detail.put("dubCount", dubCount);
            boolean hasDub = epsHasDub || dubCount > 0;
            detail.put("hasDub", hasDub);
            List<Object> epObjs = Json.asList(detail.get("episodes"));
            if (!epObjs.isEmpty()) {
                String warmEp = q.getOrDefault("ep", "").trim();
                if (warmEp.isEmpty()) warmEp = Json.str(epObjs.get(0));
                String warmMode = ("dub".equalsIgnoreCase(q.getOrDefault("mode", "sub")) && hasDub) ? "dub" : "sub";
                final String fMiruro = miruroId;
                final String fEp = warmEp.isEmpty() ? "1" : warmEp;
                final String fMode = warmMode;
                bgExec.submit(() -> aniCli.prewarmStreams(fMiruro, fEp, fMode));
            }
        } else {
            if (resolvedAlId <= 0 && !searchTitle.isEmpty()) {
                try {
                    Map<String, Object> mangaAdapt = aniList.findAnimeAdaptationByTitle(searchTitle);
                    if (mangaAdapt.containsKey("relations")) {
                        detail.put("title", searchTitle);
                        detail.put("noAnimeAdaptation", findBestAnimeAdaptation(mangaAdapt) == null);
                    }
                } catch (Exception ignored) {}
            }
            detail.put("miruroId", "");
            detail.put("episodes", List.of());
            detail.put("totalEpisodes", 0);
            detail.put("dubCount", 0);
            detail.put("hasDub", false);
        }
        boolean transientMiss = (miruroId.isEmpty() && searchFailed.get())
            || (!miruroId.isEmpty() && (epsFailed.get() || Json.asList(detail.get("episodes")).isEmpty()));
        if (!transientMiss) {
            Object[] stored = new Object[]{ System.currentTimeMillis() + 2 * 60_000L, detail };
            animeDetailCache.put(cacheKey, stored);
            if (resolvedAlId > 0) {
                animeDetailCache.put("al:" + resolvedAlId, stored);
            }
            if (!miruroId.isEmpty()) {
                animeDetailCache.put("id:" + miruroId, stored);
            }
        }
        HttpSupport.sendJson(ex, 200, detail);
    }

    private static Map<String, Object> matchMiruroHit(List<Map<String, Object>> hits, int resolvedAlId, Set<String> wantedTitles) {
        if (hits == null || hits.isEmpty()) return null;
        for (Map<String, Object> h : hits) {
            if (resolvedAlId > 0 && String.valueOf(resolvedAlId).equals(Json.str(h, "anilistId"))) {
                return h;
            }
        }
        for (Map<String, Object> h : hits) {
            if (wantedTitles.contains(normalizeTitle(Json.str(h, "title")))
                    || wantedTitles.contains(normalizeTitle(Json.str(h, "romajiTitle")))) {
                return h;
            }
        }
        return null;
    }

    private static Map<String, Object> findBestAnimeAdaptation(Map<String, Object> alDetail) {
        Map<String, Object> best = null;
        int bestScore = -1;
        for (Object rObj : Json.asList(alDetail.get("relations"))) {
            Map<String, Object> rel = Json.asMap(rObj);
            if (!"ANIME".equalsIgnoreCase(Json.str(rel, "type"))) continue;
            String relType = Json.str(rel, "relationType");
            if (!"ADAPTATION".equalsIgnoreCase(relType) && !"SOURCE".equalsIgnoreCase(relType)) continue;
            String status = Json.str(rel, "status");
            String format = Json.str(rel, "format");
            int score = 0;
            if (!"NOT_YET_RELEASED".equalsIgnoreCase(status)) score += 100;
            if ("TV".equalsIgnoreCase(format)) score += 30;
            else if ("ONA".equalsIgnoreCase(format)) score += 20;
            else if ("MOVIE".equalsIgnoreCase(format)) score += 10;
            if (score > bestScore) {
                bestScore = score;
                best = rel;
            }
        }
        return best;
    }

    private static void addNormalizedTitle(Set<String> set, String title) {
        String norm = normalizeTitle(title);
        if (!norm.isEmpty()) set.add(norm);
    }

    private static String normalizeTitle(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    private void handleAnimeStream(MiniHttpServer.HttpContext ex, Map<String, String> q) throws Exception {
        String miruroId = q.getOrDefault("id", "").trim();
        String ep = q.getOrDefault("ep", "1").trim();
        String mode = q.getOrDefault("mode", "sub").trim();
        String quality = q.getOrDefault("quality", "best").trim();
        String title = q.getOrDefault("title", "").trim();
        int nth = parseInt(q.get("nth"), 1);
        boolean forceRetry = "1".equals(q.get("forceRetry")) || "true".equalsIgnoreCase(q.get("forceRetry"));

        if (miruroId.isEmpty()) {
            HttpSupport.sendJson(ex, 400, Map.of("error", "Missing miruro id"));
            return;
        }
        Map<String, Object> cfg = store.loadConfig();
        HttpSupport.sendJson(ex, 200, aniCli.resolveStreams(miruroId, ep, mode, quality, title, nth, cfg, forceRetry));
    }

    private static String inferComicSource(String id) {
        if (id == null) return "atsu";
        if (id.startsWith("fc:")) return "flamecomics";
        if (id.startsWith("mk:")) return "mangakatana";
        if (id.startsWith("at:")) return "atsu";
        if (id.startsWith("mg:")) return "mgeko";
        if (id.startsWith("wc:")) return "weebcentral";
        if (id.startsWith("mp:")) return "mangapill";
        return "mangadex";
    }

    private static String prettyComicSource(String src) {
        return switch (src == null ? "" : src.toLowerCase(Locale.ROOT)) {
            case "atsu" -> "Server 1";
            case "weebcentral" -> "Server 2";
            case "mangapill" -> "Server 3";
            case "mangadex" -> "Server 4";
            case "mgeko" -> "Server 5";
            case "flamecomics" -> "FlameComics";
            case "mangakatana" -> "MangaKatana";
            default -> "Server 1";
        };
    }

    private Map<String, Object> fetchChaptersById(String id, String lang, String order, int offset, int limit) throws Exception {
        if (id.startsWith("fc:")) return flameComics.chapters(id, order);
        if (id.startsWith("mk:")) return mangaKatana.chapters(id, order);
        if (id.startsWith("at:")) return atsu.chapters(id, order);
        if (id.startsWith("mg:")) return mgeko.chapters(id, order);
        if (id.startsWith("wc:")) return weebCentral.chapters(id, order);
        if (id.startsWith("mp:")) return mangaPill.chapters(id, order);
        return mangaDex.chapters(id, lang, order, offset, limit);
    }

    private Map<String, Object> fetchComicPagesRaw(String chId, boolean saver) throws Exception {
        return chId.startsWith("fc:")
            ? flameComics.pages(chId)
            : (chId.startsWith("mk:")
                ? mangaKatana.pages(chId)
                : (chId.startsWith("at:")
                    ? atsu.pages(chId)
                    : (chId.startsWith("mg:")
                        ? mgeko.pages(chId)
                        : (chId.startsWith("wc:")
                            ? weebCentral.pages(chId)
                            : (chId.startsWith("mp:")
                                ? mangaPill.pages(chId)
                                : mangaDex.pages(chId, saver))))));
    }

    private Set<Integer> resolveExcludedAnimeIds(String excludeListCsv) {
        Set<Integer> out = new HashSet<>();
        if (excludeListCsv == null || excludeListCsv.trim().isEmpty()) return out;
        Set<String> want = new HashSet<>();
        for (String p : excludeListCsv.split(",")) {
            String k = p.trim().toLowerCase(Locale.ROOT);
            if (!k.isEmpty()) want.add(k);
        }
        if (want.isEmpty()) return out;
        Map<String, Object> lib = store.loadLibrary();
        if (want.contains("bookmarked")) {
            for (Object obj : Json.asList(lib.get("bookmarks"))) {
                Map<String, Object> b = Json.asMap(obj);
                if ("anime".equalsIgnoreCase(Json.str(b, "mediaType"))) {
                    int id = Json.numInt(b.get("anilistId"), 0);
                    if (id > 0) out.add(id);
                }
            }
        }
        for (Object obj : Json.asMap(lib.get("trackedItems")).values()) {
            Map<String, Object> tr = Json.asMap(obj);
            if (!"anime".equalsIgnoreCase(Json.str(tr, "mediaType"))) continue;
            String st = Json.str(tr, "status").toLowerCase(Locale.ROOT);
            boolean match = want.contains(st)
                || ("plan_to_watch".equals(st) && want.contains("planning"))
                || ("plan_to".equals(st) && want.contains("planning"));
            if (match) {
                int id = Json.numInt(tr.get("anilistId"), 0);
                if (id > 0) out.add(id);
            }
        }
        return out;
    }

    private Map<String, Object> buildFilterMetadata() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("comicGenres", List.of(
            "Action", "Adventure", "Boys' Love", "Comedy", "Crime", "Drama", "Fantasy",
            "Girls' Love", "Historical", "Horror", "Isekai", "Magical Girls", "Mecha",
            "Medical", "Mystery", "Philosophical", "Psychological", "Romance", "Sci-Fi",
            "Slice of Life", "Sports", "Superhero", "Thriller", "Tragedy", "Wuxia"
        ));
        out.put("comicThemes", List.of(
            "Aliens", "Animals", "Cooking", "Crossdressing", "Delinquents", "Demons",
            "Genderswap", "Ghosts", "Gyaru", "Harem", "Mafia", "Magic", "Mahjong",
            "Martial Arts", "Military", "Monster Girls", "Monsters", "Music", "Ninja",
            "Office Workers", "Police", "Post-Apocalyptic", "Reincarnation", "Reverse Harem",
            "Samurai", "School Life", "Supernatural", "Survival", "Time Travel",
            "Traditional Games", "Vampires", "Video Games", "Villainess", "Virtual Reality", "Zombies"
        ));
        out.put("animeGenres", AniListClient.ANIME_GENRES);
        out.put("animeThemes", AniListClient.ANIME_THEMES);
        out.put("demographics", List.of("shounen", "seinen", "shoujo", "josei"));
        out.put("sources", List.of(
            Map.of("id", "atsu", "label", "Server 1 (Atsu)"),
            Map.of("id", "weebcentral", "label", "Server 2 (WeebCentral)"),
            Map.of("id", "mangapill", "label", "Server 3 (MangaPill)"),
            Map.of("id", "mangadex", "label", "Server 4 (MangaDex)"),
            Map.of("id", "mgeko", "label", "Server 5 (Mgeko)")
        ));
        return out;
    }

    private static String canonicalComicTitle(String title) {
        if (title == null) return "";
        String s = title.toLowerCase(Locale.ROOT)
            .replaceAll("\\b(manhwa|manhua|manga|webtoon|official|colored|color|raw|uncensored)\\b", " ")
            .replaceAll("[^a-z0-9]+", " ")
            .trim()
            .replaceAll("\\s+", "");
        return s;
    }

    private static int parseChapterFloorInt(String s) {
        double d = parseChapterDouble(s);
        return d > 0 ? (int) Math.floor(d) : 0;
    }

    private static double parseChapterDouble(String s) {
        if (s == null || s.trim().isEmpty()) return -1.0;
        String clean = s.trim().replaceAll("[^0-9.]", "");
        if (clean.isEmpty()) return -1.0;
        try { return Double.parseDouble(clean); }
        catch (Exception e) { return -1.0; }
    }

    private List<Map<String, Object>> collectMissingChaptersAcrossSources(
            String primarySrc, String title, String typeHint, Set<Integer> existingInts, String order
    ) {
        String canonWant = canonicalComicTitle(title);
        if (canonWant.isEmpty()) return List.of();
        List<String> priority = List.of("weebcentral", "flamecomics", "mangakatana", "mgeko", "mangapill", "mangadex", "atsu");
        Map<String, Future<List<Map<String, Object>>>> futures = new LinkedHashMap<>();
        for (String src : priority) {
            if (src.equals(primarySrc)) continue;
            futures.put(src, bgExec.submit(() -> {
                try {
                    String t = typeHint.isEmpty() ? "all" : typeHint;
                    Map<String, Object> br = switch (src) {
                        case "flamecomics" -> flameComics.browse("all", title, "popular", 1, 6);
                        case "mangakatana" -> mangaKatana.browse("all", title, 1);
                        case "mgeko" -> mgeko.browse(t, title, "popular", 1, 6);
                        case "weebcentral" -> weebCentral.browse(t, title, "popular", 1, 6);
                        case "mangapill" -> mangaPill.browse(t, title, 1);
                        case "mangadex" -> mangaDex.browse(t, title, "popular", 1, 6);
                        default -> atsu.browse(t, title, "popular", 1, 6);
                    };
                    Map<String, Object> exact = null;
                    for (Object obj : Json.asList(br.get("items"))) {
                        Map<String, Object> it = Json.asMap(obj);
                        if (canonicalComicTitle(Json.str(it, "title")).equals(canonWant)) {
                            exact = it;
                            break;
                        }
                    }
                    if (exact == null) return List.<Map<String, Object>>of();
                    String cid = Json.str(exact, "mangadexId");
                    Map<String, Object> chRes = fetchChaptersById(cid, "en", order, 0, 250);
                    List<Map<String, Object>> rows = new ArrayList<>();
                    for (Object cObj : Json.asList(chRes.get("chapters"))) {
                        Map<String, Object> r = new LinkedHashMap<>(Json.asMap(cObj));
                        if (!Json.boolVal(r.get("readable"), true)) continue;
                        r.put("source", src);
                        r.put("filledFrom", src);
                        r.put("scanId", "fill:" + src);
                        String grp = Json.str(r, "group");
                        r.put("group", (grp.isEmpty() ? prettyComicSource(src) : grp) + " · via " + prettyComicSource(src));
                        rows.add(r);
                    }
                    return rows;
                } catch (Exception ignored) {
                    return List.<Map<String, Object>>of();
                }
            }));
        }

        List<Map<String, Object>> extras = new ArrayList<>();
        Set<Integer> claimed = new HashSet<>(existingInts);
        long deadline = System.currentTimeMillis() + 5000L;
        for (String src : priority) {
            Future<List<Map<String, Object>>> f = futures.get(src);
            if (f == null) continue;
            long rem = Math.max(50L, deadline - System.currentTimeMillis());
            try {
                List<Map<String, Object>> srcRows = f.get(rem, TimeUnit.MILLISECONDS);
                Set<Integer> addedFromSrc = new HashSet<>();
                for (Map<String, Object> r : srcRows) {
                    int iv = parseChapterFloorInt(Json.str(r, "chapter"));
                    if (iv <= 0 || claimed.contains(iv)) continue;
                    extras.add(r);
                    addedFromSrc.add(iv);
                }
                claimed.addAll(addedFromSrc);
            } catch (Exception ignored) {
                f.cancel(true);
            }
        }
        return extras;
    }

    private String[] resolveProbeTargetFromPageUrl(String pageUrl) {
        if (pageUrl == null || pageUrl.isEmpty()) return null;
        if (pageUrl.startsWith("/api/proxy/asset?")) {
            Map<String, String> pq = HttpSupport.parseQuery(pageUrl.substring(pageUrl.indexOf('?') + 1));
            HttpSupport.ProxyTarget pt = HttpSupport.resolveToken(pq.get("t"));
            if (pt != null && !pt.url().isEmpty()) {
                return new String[]{ pt.url(), pt.referer(), pt.origin() };
            }
        } else if (pageUrl.startsWith("/api/manga/image?")) {
            Map<String, String> pq = HttpSupport.parseQuery(pageUrl.substring(pageUrl.indexOf('?') + 1));
            String u = pq.getOrDefault("url", "");
            if (!u.isEmpty()) return new String[]{ u, "", "" };
        } else if (pageUrl.startsWith("http://") || pageUrl.startsWith("https://")) {
            return new String[]{ pageUrl, "", "" };
        }
        return null;
    }

    private Map<String, Object> verifyComicPages(String source, String chId, boolean saver, boolean forceRetry) {
        String scopeKey = "comic:" + source + ":" + chId;
        NetworkCompatManager.HealthEntry cached = !forceRetry ? netCompat.getCachedHealth(scopeKey) : null;
        boolean usingGw = netCompat.isGatewayActive();
        long t0 = System.currentTimeMillis();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("source", source);
        result.put("chapterId", chId);

        if (cached != null && !cached.ok()) {
            result.put("verified", false);
            result.put("verificationLevel", "none");
            result.put("verifiedAt", cached.checkedAt());
            result.put("cacheGen", netCompat.getCacheGeneration());
            result.put("providerAvailable", !"DNS_FAILURE".equals(cached.category()) && !"TIMEOUT".equals(cached.category()) && !"CONNECTION_REFUSED".equals(cached.category()) && !"PROVIDER_DOWN".equals(cached.category()));
            result.put("titleAvailable", !"MISSING_CONTENT".equals(cached.category()));
            result.put("chapterAvailable", false);
            result.put("pages", List.of());
            result.put("category", cached.category());
            result.put("label", cached.label());
            result.put("reason", NetworkCompatManager.sanitizeTextForLog(cached.message()));
            result.put("latencyMs", cached.latencyMs());
            result.put("host", "");
            return result;
        }

        try {
            Map<String, Object> raw = fetchComicPagesRaw(chId, saver);
            List<Object> pages = Json.asList(raw.get("pages"));
            if (pages.isEmpty()) {
                int ms = (int) Math.max(1L, System.currentTimeMillis() - t0);
                String msg = "No readable pages returned by " + source + " for this chapter.";
                netCompat.recordSourceFailure(scopeKey, source, "MISSING_CONTENT", 404, ms, msg);
                result.put("verified", false);
                result.put("verificationLevel", "none");
                result.put("verifiedAt", System.currentTimeMillis());
                result.put("cacheGen", netCompat.getCacheGeneration());
                result.put("providerAvailable", true);
                result.put("titleAvailable", true);
                result.put("chapterAvailable", false);
                result.put("pages", List.of());
                result.put("category", "MISSING_CONTENT");
                result.put("label", NetworkCompatManager.categoryLabel("MISSING_CONTENT", 404));
                result.put("reason", msg);
                result.put("latencyMs", ms);
                result.put("host", source);
                return result;
            }

            String firstPageUrl = Json.str(pages.get(0));
            String[] target = resolveProbeTargetFromPageUrl(firstPageUrl);
            if (target == null) {
                int ms = (int) Math.max(1L, System.currentTimeMillis() - t0);
                String msg = "Unsupported format: could not resolve a verifiable chapter page URL from " + source + ".";
                netCompat.recordSourceFailure(scopeKey, source, "UNSUPPORTED_FORMAT", 0, ms, msg);
                result.put("verified", false);
                result.put("verificationLevel", "none");
                result.put("verifiedAt", System.currentTimeMillis());
                result.put("cacheGen", netCompat.getCacheGeneration());
                result.put("providerAvailable", true);
                result.put("titleAvailable", true);
                result.put("chapterAvailable", false);
                result.put("pages", List.of());
                result.put("category", "UNSUPPORTED_FORMAT");
                result.put("label", NetworkCompatManager.categoryLabel("UNSUPPORTED_FORMAT", 0));
                result.put("reason", msg);
                result.put("latencyMs", ms);
                result.put("host", source);
                return result;
            }
            String host = HttpSupport.hostOf(target[0]);

            if (cached != null && cached.ok()) {
                result.putAll(raw);
                result.put("verified", true);
                result.put("verificationLevel", "image_probe");
                result.put("verifiedAt", cached.checkedAt());
                result.put("cacheGen", netCompat.getCacheGeneration());
                result.put("providerAvailable", true);
                result.put("titleAvailable", true);
                result.put("chapterAvailable", true);
                result.put("source", source);
                result.put("host", host);
                result.put("latencyMs", cached.latencyMs());
                result.put("reliabilityPct", Math.round(netCompat.getHostReliability(host) * 100));
                return result;
            }

            if (target != null) {
                String ua = target[0].contains("atsu.moe") ? HttpSupport.APP_UA : HttpSupport.BROWSER_UA;
                HttpSupport.httpProbeImage(target[0], ua, target[1], target[2], java.time.Duration.ofMillis(2200));
            }
            int ms = (int) Math.max(1L, System.currentTimeMillis() - t0);
            netCompat.recordSourceSuccess(scopeKey, host, ms);
            result.putAll(raw);
            result.put("verified", true);
            result.put("verificationLevel", "image_probe");
            result.put("verifiedAt", System.currentTimeMillis());
            result.put("cacheGen", netCompat.getCacheGeneration());
            result.put("providerAvailable", true);
            result.put("titleAvailable", true);
            result.put("chapterAvailable", true);
            result.put("source", source);
            result.put("host", host);
            result.put("latencyMs", ms);
            result.put("reliabilityPct", Math.round(netCompat.getHostReliability(host) * 100));
            return result;
        } catch (Exception ex) {
            int ms = (int) Math.max(1L, System.currentTimeMillis() - t0);
            String host = source;
            String[] cls = NetworkCompatManager.classifyFailure(ex, host, usingGw);
            netCompat.recordSourceFailure(scopeKey, host, cls[0], 0, ms, cls[2]);
            result.put("verified", false);
            result.put("verificationLevel", "none");
            result.put("verifiedAt", System.currentTimeMillis());
            result.put("cacheGen", netCompat.getCacheGeneration());
            result.put("pages", List.of());
            result.put("providerAvailable", !"DNS_FAILURE".equals(cls[0]) && !"TIMEOUT".equals(cls[0]) && !"CONNECTION_REFUSED".equals(cls[0]) && !"PROVIDER_DOWN".equals(cls[0]));
            result.put("titleAvailable", !"MISSING_CONTENT".equals(cls[0]));
            result.put("chapterAvailable", false);
            result.put("category", cls[0]);
            result.put("label", cls[1]);
            result.put("reason", NetworkCompatManager.sanitizeTextForLog(cls[2]));
            result.put("latencyMs", ms);
            result.put("host", host);
            return result;
        }
    }

    private Map<String, Object> findBestComicFallback(
            String title,
            String chapterStr,
            String type,
            Set<String> excludedSources,
            boolean saver,
            boolean forceRetry
    ) {
        if (title == null || title.isBlank() || chapterStr == null || chapterStr.isBlank()) {
            return null;
        }
        String normWanted = normalizeTitle(title);
        double targetChNum = -1.0;
        List<String> aliases = aliasResolver.getSearchAliases(ComicAliasResolver.cleanTitle(title), List.of(title));
        final double fChNum = extractChapterNumber(chapterStr);
        final String fChStr = chapterStr.trim();

        List<String> allSources = List.of("weebcentral", "flamecomics", "mangakatana", "mgeko", "mangapill", "mangadex", "atsu");
        List<Callable<Map<String, Object>>> tasks = new ArrayList<>();
        for (String src : allSources) {
            if (excludedSources.contains(src)) continue;
            tasks.add(() -> {
                long t0 = System.currentTimeMillis();
                try {
                    Map<String, Object> match = findBestTitleAcrossAliases(src, aliases);
                    if (match == null) {
                        return Map.of("source", src, "verified", false, "category", "MISSING_CONTENT",
                            "label", "Playback resource unavailable", "reason", "Title not found on " + src + " (tried " + aliases.size() + " names).");
                    }
                    String cid = Json.str(match, "mangadexId");
                    Map<String, Object> chRes = switch (src) {
                        case "flamecomics" -> flameComics.chapters(cid, "asc");
                        case "mangakatana" -> mangaKatana.chapters(cid, "asc");
                        case "mgeko" -> mgeko.chapters(cid, "asc");
                        case "weebcentral" -> weebCentral.chapters(cid, "asc");
                        case "mangapill" -> mangaPill.chapters(cid, "asc");
                        case "mangadex" -> mangaDex.chapters(cid, "en", "asc", 0, 250);
                        default -> atsu.chapters(cid, "asc");
                    };
                    Map<String, Object> bestCh = null;
                    for (Object cObj : Json.asList(chRes.get("chapters"))) {
                        Map<String, Object> ch = Json.asMap(cObj);
                        if (!Json.boolVal(ch.get("readable"), true)) continue;
                        String cs = Json.str(ch, "chapter").trim();
                        if (cs.equals(fChStr)) { bestCh = ch; break; }
                        if (fChNum >= 0) {
                            try {
                                if (Math.abs(Double.parseDouble(cs) - fChNum) < 1e-4) { bestCh = ch; break; }
                            } catch (NumberFormatException ignored) {}
                        }
                    }
                    if (bestCh == null) {
                        return Map.of("source", src, "verified", false, "category", "MISSING_CONTENT",
                            "label", "Playback resource unavailable", "reason", "Chapter " + fChStr + " not found on " + src + ".");
                    }
                    String altChId = Json.str(bestCh, "id");
                    Map<String, Object> verified = verifyComicPages(src, altChId, saver, forceRetry);
                    verified.put("comicId", cid);
                    verified.put("chapter", Json.str(bestCh, "chapter"));
                    verified.put("group", Json.str(bestCh, "group"));
                    verified.put("scanId", Json.str(bestCh, "scanId"));
                    verified.put("elapsedMs", (int) Math.max(1L, System.currentTimeMillis() - t0));
                    return verified;
                } catch (Exception ex) {
                    String[] cls = NetworkCompatManager.classifyFailure(ex, src, netCompat.isGatewayActive());
                    return Map.of("source", src, "verified", false, "category", cls[0], "label", cls[1], "reason", cls[2]);
                }
            });
        }
        if (tasks.isEmpty()) return null;

        try {
            List<Future<Map<String, Object>>> futs = bgExec.invokeAll(tasks, 8, TimeUnit.SECONDS);
            List<Map<String, Object>> okList = new ArrayList<>();
            List<Map<String, Object>> failList = new ArrayList<>();
            for (Future<Map<String, Object>> f : futs) {
                if (f.isCancelled()) continue;
                try {
                    Map<String, Object> r = f.get();
                    if (Json.boolVal(r.get("verified"), false) && !Json.asList(r.get("pages")).isEmpty()) {
                        okList.add(r);
                    } else {
                        failList.add(r);
                    }
                } catch (Exception ignored) {}
            }
            if (!okList.isEmpty()) {
                okList.sort((a, b) -> {
                    double ra = netCompat.getHostReliability(Json.str(a, "host"));
                    double rb = netCompat.getHostReliability(Json.str(b, "host"));
                    double sa = (ra * 100.0) - (Json.numInt(a.get("latencyMs"), 1500) / 40.0);
                    double sb = (rb * 100.0) - (Json.numInt(b.get("latencyMs"), 1500) / 40.0);
                    return Double.compare(sb, sa);
                });
                Map<String, Object> winner = new LinkedHashMap<>(okList.get(0));
                winner.put("fallbackUsed", true);
                winner.put("alternateUnavailable", failList);
                return winner;
            }
            return Map.of("fallbackUsed", false, "verified", false, "alternateUnavailable", failList);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private static double extractChapterNumber(String s) {
        if (s == null) return -1.0;
        String clean = s.trim();
        try { return Double.parseDouble(clean); } catch (NumberFormatException ignored) {}
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+(?:\\.\\d+)?)").matcher(clean);
        if (m.find()) {
            try { return Double.parseDouble(m.group(1)); } catch (NumberFormatException ignored) {}
        }
        return -1.0;
    }

    private static double titleOverlapScore(String wantedNorm, String candNorm) {
        if (wantedNorm.isEmpty() || candNorm.isEmpty()) return 0.0;
        if (candNorm.equals(wantedNorm)) return 1.0;
        if (candNorm.contains(wantedNorm) || wantedNorm.contains(candNorm)) return 0.85;
        Set<String> wt = new HashSet<>(Arrays.asList(wantedNorm.split("\\s+")));
        Set<String> ct = new HashSet<>(Arrays.asList(candNorm.split("\\s+")));
        wt.remove("");
        ct.remove("");
        if (wt.isEmpty() || ct.isEmpty()) return 0.0;
        int hits = 0;
        for (String w : wt) if (ct.contains(w)) hits++;
        return (double) hits / Math.max(1, Math.min(wt.size(), ct.size()));
    }

    private void handleMangaSourcesLookup(MiniHttpServer.HttpContext ex, Map<String, String> q) throws IOException {
        String title = q.getOrDefault("title", "").trim();
        String currentId = q.getOrDefault("id", "").trim();
        String currentSrc = q.getOrDefault("source", "").trim().toLowerCase(Locale.ROOT);
        if (currentSrc.isEmpty() && !currentId.isEmpty()) currentSrc = inferComicSource(currentId);
        if (title.isEmpty() && !currentId.isEmpty()) title = comicTitleCache.getOrDefault(currentId, "");
        if (title.isEmpty()) {
            HttpSupport.sendJson(ex, 400, Map.of("error", "Missing title"));
            return;
        }

        List<String> seedAliases = new ArrayList<>();
        String rawAliases = q.getOrDefault("aliases", "").trim();
        if (!rawAliases.isEmpty()) {
            for (String s : rawAliases.split("\\|\\|")) {
                String t = s.trim();
                if (!t.isEmpty()) seedAliases.add(t);
            }
        }
        if (!currentId.isEmpty()) seedAliases.addAll(comicDownloads.getSeriesAliases(currentId));
        List<String> allAliases = aliasResolver.getAllAliases(title, seedAliases);
        List<String> searchAliases = aliasResolver.getSearchAliases(title, seedAliases);
        if (searchAliases.isEmpty()) searchAliases = List.of(title);
        final List<String> fAliases = searchAliases;
        final String fTitle = title;
        final String fCurId = currentId;
        final String fCurSrc = currentSrc;

        List<String> order = List.of("weebcentral", "flamecomics", "mangakatana", "mgeko", "mangapill", "mangadex", "atsu");
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put("weebcentral", "WeebCentral");
        labels.put("flamecomics", "FlameComics");
        labels.put("mangakatana", "MangaKatana");
        labels.put("mgeko", "Mgeko");
        labels.put("mangapill", "MangaPill");
        labels.put("mangadex", "MangaDex");
        labels.put("atsu", "Atsu");

        List<Future<Map<String, Object>>> futs = new ArrayList<>();
        for (String src : order) {
            futs.add(bgExec.submit(() -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("source", src);
                row.put("label", labels.getOrDefault(src, src));
                if (src.equals(fCurSrc) && !fCurId.isEmpty()) {
                    row.put("found", true);
                    row.put("current", true);
                    row.put("mangadexId", fCurId);
                    row.put("matchedTitle", fTitle);
                    row.put("matchedAlias", fTitle);
                    return row;
                }
                Map<String, Object> match = findBestTitleAcrossAliases(src, fAliases);
                if (match != null) {
                    String mid = Json.str(match, "mangadexId");
                    int chCnt = Json.numInt(match.get("chapterCount"), 0);
                    // Fetch real chapter total from matched source so dropdown shows accurate chapter counts
                    try {
                        Map<String, Object> chRes = switch (src) {
                            case "flamecomics" -> flameComics.chapters(mid, "asc");
                            case "mangakatana" -> mangaKatana.chapters(mid, "asc");
                            case "mgeko" -> mgeko.chapters(mid, "asc");
                            case "weebcentral" -> weebCentral.chapters(mid, "asc");
                            case "mangapill" -> mangaPill.chapters(mid, "asc");
                            case "mangadex" -> mangaDex.chapters(mid, "en", "asc", 0, 1);
                            default -> atsu.chapters(mid, "asc");
                        };
                        int total = Json.numInt(chRes.get("total"), 0);
                        if (total <= 0) total = Json.asList(chRes.get("chapters")).size();
                        if (total > 0) chCnt = total;
                    } catch (Exception ignored) {}
                    row.put("found", true);
                    row.put("current", false);
                    row.put("mangadexId", mid);
                    row.put("matchedTitle", Json.str(match, "title"));
                    row.put("matchedAlias", Json.str(match, "_matchedAlias"));
                    row.put("chapterCount", chCnt);
                    row.put("score", match.get("_matchScore"));
                } else {
                    row.put("found", false);
                    row.put("current", false);
                }
                return row;
            }));
        }

        List<Map<String, Object>> sources = new ArrayList<>();
        long deadline = System.currentTimeMillis() + 9000L;
        for (int i = 0; i < futs.size(); i++) {
            String src = order.get(i);
            long rem = Math.max(100L, deadline - System.currentTimeMillis());
            try {
                sources.add(futs.get(i).get(rem, TimeUnit.MILLISECONDS));
            } catch (Exception ex2) {
                futs.get(i).cancel(true);
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("source", src);
                row.put("label", labels.getOrDefault(src, src));
                row.put("found", false);
                row.put("current", false);
                row.put("error", "Timed out");
                sources.add(row);
            }
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("title", title);
        out.put("aliases", allAliases.size() > 16 ? allAliases.subList(0, 16) : allAliases);
        out.put("searchAliases", searchAliases);
        out.put("sources", sources);
        HttpSupport.sendJson(ex, 200, out);
    }

    private Map<String, Object> findBestTitleAcrossAliases(String src, List<String> aliases) {
        List<String> normAliases = new ArrayList<>(aliases.size());
        for (String a : aliases) {
            String na = ComicAliasResolver.norm(a);
            if (!na.isEmpty()) normAliases.add(na);
        }
        Map<String, Object> best = null;
        double bestScore = 0.0;
        String matchedAlias = "";
        int attempts = 0;
        for (String alias : aliases) {
            if (attempts++ >= 8) break; // check up to 8 distinct alternate names per source
            try {
                Map<String, Object> br = switch (src) {
                    case "flamecomics" -> flameComics.browse("all", alias, "popular", 1, 10);
                    case "mangakatana" -> mangaKatana.browse("all", alias, 1);
                    case "mgeko" -> mgeko.browse("all", alias, "followedCount", 1, 10);
                    case "weebcentral" -> weebCentral.browse("all", alias, "followedCount", 1, 10);
                    case "mangapill" -> mangaPill.browse("all", alias, 1);
                    case "mangadex" -> mangaDex.browse("all", alias, "followedCount", 1, 10);
                    default -> atsu.browse("all", alias, "followedCount", 1, 10);
                };
                for (Object obj : Json.asList(br.get("items"))) {
                    Map<String, Object> it = Json.asMap(obj);
                    String itNorm = ComicAliasResolver.norm(Json.str(it, "title"));
                    for (String na : normAliases) {
                        double sc = ComicAliasResolver.overlapScore(na, itNorm);
                        if (sc > bestScore) {
                            bestScore = sc;
                            best = new LinkedHashMap<>(it);
                            matchedAlias = alias;
                        }
                    }
                }
                if (best != null && bestScore >= 0.85) break;
            } catch (Exception ignored) {}
        }
        if (best == null || bestScore < 0.68) return null;
        best.put("_matchedAlias", matchedAlias);
        best.put("_matchScore", Math.round(bestScore * 100.0) / 100.0);
        return best;
    }

    private String[] resolveChapterOnSourceDetailed(String src, String title, String chapterStr, Collection<String> extraAliases) {
        if (src == null || src.isEmpty() || title == null || title.isEmpty() || chapterStr == null || chapterStr.isEmpty()) {
            return new String[]{ "", "Missing series title or chapter number." };
        }
        String cleanedTitle = ComicAliasResolver.cleanTitle(title);
        List<String> seed = new ArrayList<>();
        seed.add(title);
        if (extraAliases != null) seed.addAll(extraAliases);
        List<String> aliases = aliasResolver.getSearchAliases(cleanedTitle, seed);
        double targetChNum = extractChapterNumber(chapterStr);
        String fChStr = chapterStr.trim();

        Map<String, Object> bestMatch = findBestTitleAcrossAliases(src, aliases);
        if (bestMatch == null) {
            return new String[]{ "", "Title \"" + cleanedTitle + "\" (checked " + aliases.size() + " alternate names) was not found on " + src + "." };
        }

        String cid = Json.str(bestMatch, "mangadexId");
        String matchedTitle = Json.str(bestMatch, "title");
        try {
            List<Object> allChapters = new ArrayList<>();
            if ("mangadex".equals(src)) {
                for (int off = 0; off < 1000; off += 250) {
                    Map<String, Object> pageRes = mangaDex.chapters(cid, "en", "asc", off, 250);
                    List<Object> pageChs = Json.asList(pageRes.get("chapters"));
                    allChapters.addAll(pageChs);
                    if (pageChs.size() < 250) break;
                }
            } else {
                Map<String, Object> chRes = switch (src) {
                    case "flamecomics" -> flameComics.chapters(cid, "asc");
                    case "mangakatana" -> mangaKatana.chapters(cid, "asc");
                    case "mgeko" -> mgeko.chapters(cid, "asc");
                    case "weebcentral" -> weebCentral.chapters(cid, "asc");
                    case "mangapill" -> mangaPill.chapters(cid, "asc");
                    default -> atsu.chapters(cid, "asc");
                };
                allChapters.addAll(Json.asList(chRes.get("chapters")));
            }
            for (Object cObj : allChapters) {
                Map<String, Object> ch = Json.asMap(cObj);
                if (!Json.boolVal(ch.get("readable"), true)) continue;
                String cs = Json.str(ch, "chapter").trim();
                if (cs.equals(fChStr)) return new String[]{ Json.str(ch, "id"), "" };
                double cn = extractChapterNumber(cs);
                if (targetChNum >= 0 && cn >= 0 && Math.abs(cn - targetChNum) < 1e-4) {
                    return new String[]{ Json.str(ch, "id"), "" };
                }
            }
            return new String[]{ "", "Found \"" + matchedTitle + "\" on " + src + " (" + allChapters.size() + " chapters), but Ch. " + fChStr + " is missing there." };
        } catch (Exception ex) {
            String err = ex.getMessage() != null ? ex.getMessage() : ex.toString();
            return new String[]{ "", "Failed loading chapters from " + src + ": " + NetworkCompatManager.sanitizeTextForLog(err) };
        }
    }

    private String findChapterIdOnSource(String src, String title, String chapterStr, String type) {
        return resolveChapterOnSourceDetailed(src, title, chapterStr, List.of())[0];
    }

    private Map<String, Object> fetchComicPagesFromSource(
            String src,
            String title,
            String chapterStr,
            String type,
            boolean saver,
            boolean forceRetry
    ) {
        if (src == null || src.trim().isEmpty() || title == null || title.trim().isEmpty() || chapterStr == null || chapterStr.trim().isEmpty()) {
            return Map.of("source", src == null ? "" : src, "verified", false, "category", "MISSING_CONTENT",
                "label", "Unavailable", "reason", "Missing title or chapter number.");
        }
        List<String> aliases = aliasResolver.getSearchAliases(ComicAliasResolver.cleanTitle(title), List.of(title));
        double targetChNum = extractChapterNumber(chapterStr);
        final String fChStr = chapterStr.trim();
        long t0 = System.currentTimeMillis();
        try {
            Map<String, Object> match = findBestTitleAcrossAliases(src, aliases);
            if (match == null) {
                return Map.of("source", src, "verified", false, "category", "MISSING_CONTENT",
                    "label", "Not found", "reason", "Title not found on " + src + " (tried " + aliases.size() + " alternate names).");
            }
            String cid = Json.str(match, "mangadexId");
            Map<String, Object> chRes = switch (src) {
                case "flamecomics" -> flameComics.chapters(cid, "asc");
                case "mangakatana" -> mangaKatana.chapters(cid, "asc");
                case "mgeko" -> mgeko.chapters(cid, "asc");
                case "weebcentral" -> weebCentral.chapters(cid, "asc");
                case "mangapill" -> mangaPill.chapters(cid, "asc");
                case "mangadex" -> mangaDex.chapters(cid, "en", "asc", 0, 250);
                default -> atsu.chapters(cid, "asc");
            };
            Map<String, Object> bestCh = null;
            for (Object cObj : Json.asList(chRes.get("chapters"))) {
                Map<String, Object> ch = Json.asMap(cObj);
                if (!Json.boolVal(ch.get("readable"), true)) continue;
                String cs = Json.str(ch, "chapter").trim();
                if (cs.equals(fChStr)) { bestCh = ch; break; }
                if (targetChNum >= 0) {
                    try {
                        if (Math.abs(Double.parseDouble(cs) - targetChNum) < 1e-4) { bestCh = ch; break; }
                    } catch (NumberFormatException ignored) {}
                }
            }
            if (bestCh == null) {
                return Map.of("source", src, "verified", false, "category", "MISSING_CONTENT",
                    "label", "Not found", "reason", "Chapter " + fChStr + " not found on " + src + ".");
            }
            String altChId = Json.str(bestCh, "id");
            Map<String, Object> verified = verifyComicPages(src, altChId, saver, forceRetry);
            verified.put("comicId", cid);
            verified.put("chapter", Json.str(bestCh, "chapter"));
            verified.put("group", Json.str(bestCh, "group"));
            verified.put("scanId", Json.str(bestCh, "scanId"));
            verified.put("elapsedMs", (int) Math.max(1L, System.currentTimeMillis() - t0));
            return verified;
        } catch (Exception ex) {
            String[] cls = NetworkCompatManager.classifyFailure(ex, src, netCompat.isGatewayActive());
            return Map.of("source", src, "verified", false, "category", cls[0], "label", cls[1], "reason", cls[2]);
        }
    }

    private void handleNovelCatalog(MiniHttpServer.HttpContext ex, Map<String, String> q) throws IOException {
        String source = q.getOrDefault("source", "anilist").trim().toLowerCase(Locale.ROOT);
        String sort = q.getOrDefault("sort", "TRENDING_DESC").trim();
        String query = q.getOrDefault("q", "").trim();
        int page = Math.max(1, parseInt(q.get("page"), 1));
        try {
            List<Map<String, Object>> items;
            if ("royalroad".equals(source)) {
                items = royalRoad.browse(query, sort, page);
            } else if ("bakatsuki".equals(source)) {
                items = bakaTsuki.browse(query, page);
            } else if ("ranobedb".equals(source)) {
                items = ranobeDb.browse(query, sort, page);
            } else if ("syosetu".equals(source)) {
                items = syosetu.browse(query, sort, page);
            } else if ("local".equals(source)) {
                items = novelDownloads.listDownloads();
            } else {
                items = aniList.browseNovels(sort, query, page, 24);
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("source", source);
            out.put("page", page);
            out.put("items", items);
            out.put("localItems", novelDownloads.listDownloads());
            HttpSupport.sendJson(ex, 200, out);
        } catch (Exception e) {
            HttpSupport.sendJson(ex, 502, Map.of("error", "Novel catalog error: " + NetworkCompatManager.sanitizeTextForLog(e.getMessage())));
        }
    }

    private void handleNovelDetail(MiniHttpServer.HttpContext ex, Map<String, String> q) throws IOException {
        String id = q.getOrDefault("id", "").trim();
        String source = q.getOrDefault("source", "").trim().toLowerCase(Locale.ROOT);
        String titleHint = q.getOrDefault("title", "").trim();
        int alIdHint = parseInt(q.get("anilistId"), 0);

        if (source.isEmpty()) {
            if (id.startsWith("rr:")) source = "royalroad";
            else if (id.startsWith("bt:")) source = "bakatsuki";
            else if (id.startsWith("syo:")) source = "syosetu";
            else if (id.startsWith("rdb:")) source = "ranobedb";
            else if (id.startsWith("local:")) source = "local";
            else if (id.startsWith("al:") || alIdHint > 0) source = "anilist";
        }

        try {
            Map<String, Object> detail;
            if ("local".equals(source)) {
                detail = novelDownloads.getSeriesDetail(id);
                if (detail == null) {
                    HttpSupport.sendJson(ex, 404, Map.of("error", "Offline novel not found"));
                    return;
                }
            } else if ("royalroad".equals(source)) {
                detail = royalRoad.detail(id);
            } else if ("bakatsuki".equals(source)) {
                detail = bakaTsuki.detail(id);
            } else if ("syosetu".equals(source)) {
                detail = syosetu.detail(id);
            } else if ("ranobedb".equals(source)) {
                detail = ranobeDb.detail(id);
            } else {
                int alId = alIdHint > 0 ? alIdHint : parseInt(id.startsWith("al:") ? id.substring(3) : id, 0);
                if (alId > 0) {
                    detail = new LinkedHashMap<>(aniList.detail(alId));
                    detail.put("id", "al:" + alId);
                    detail.put("source", "anilist");
                    detail.put("mediaType", "novel");
                    detail.put("format", "NOVEL");
                    detail.put("metadataOnly", true);
                    detail.put("chapters", Collections.emptyList());
                    if (titleHint.isEmpty()) titleHint = Json.str(detail, "title");
                } else {
                    detail = new LinkedHashMap<>();
                    detail.put("id", "search:" + titleHint);
                    detail.put("source", "anilist");
                    detail.put("mediaType", "novel");
                    detail.put("format", "NOVEL");
                    detail.put("title", titleHint.isEmpty() ? "Light Novel" : titleHint);
                    detail.put("metadataOnly", true);
                    detail.put("chapters", Collections.emptyList());
                }
            }

            // Merge offline availability badge on chapters if already saved locally
            String sid = Json.str(detail, "id");
            Map<String, Object> localMatch = novelDownloads.getSeriesDetail(sid);
            if (localMatch != null) {
                Set<String> offIds = new HashSet<>();
                for (Object lo : Json.asList(localMatch.get("chapters"))) {
                    offIds.add(Json.str(Json.asMap(lo), "id"));
                }
                List<Map<String, Object>> mergedCh = new ArrayList<>();
                for (Object co : Json.asList(detail.get("chapters"))) {
                    Map<String, Object> row = new LinkedHashMap<>(Json.asMap(co));
                    if (offIds.contains(Json.str(row, "id"))) row.put("offline", true);
                    mergedCh.add(row);
                }
                detail.put("chapters", mergedCh);
                detail.put("offlineCount", offIds.size());
            }

            // For metadata-only entries (AniList / RanobeDB), offer quick live source matches from Royal Road & Baka-Tsuki
            String qTitle = !titleHint.isEmpty() ? titleHint : Json.str(detail, "title");
            if (Boolean.TRUE.equals(detail.get("metadataOnly")) && !qTitle.isEmpty()) {
                List<Map<String, Object>> matches = new ArrayList<>();
                Future<List<Map<String, Object>>> btFut = bgExec.submit(() -> {
                    try { return bakaTsuki.browse(qTitle, 1); }
                    catch (Exception ignored) { return Collections.emptyList(); }
                });
                Future<List<Map<String, Object>>> rrFut = bgExec.submit(() -> {
                    try { return royalRoad.browse(qTitle, "trending", 1); }
                    catch (Exception ignored) { return Collections.emptyList(); }
                });
                try {
                    List<Map<String, Object>> btRes = btFut.get(3500, TimeUnit.MILLISECONDS);
                    for (int i = 0; i < Math.min(3, btRes.size()); i++) matches.add(btRes.get(i));
                } catch (Exception ignored) { btFut.cancel(true); }
                try {
                    List<Map<String, Object>> rrRes = rrFut.get(3500, TimeUnit.MILLISECONDS);
                    for (int i = 0; i < Math.min(3, rrRes.size()); i++) matches.add(rrRes.get(i));
                } catch (Exception ignored) { rrFut.cancel(true); }
                detail.put("sourceMatches", matches);
            }

            HttpSupport.sendJson(ex, 200, detail);
        } catch (Exception e) {
            HttpSupport.sendJson(ex, 502, Map.of("error", "Novel detail error: " + NetworkCompatManager.sanitizeTextForLog(e.getMessage())));
        }
    }

    private void handleNovelChapter(MiniHttpServer.HttpContext ex, Map<String, String> q) throws IOException {
        String seriesId = q.getOrDefault("seriesId", "").trim();
        String chapterId = q.getOrDefault("chapterId", "").trim();
        String source = q.getOrDefault("source", "").trim().toLowerCase(Locale.ROOT);
        String url = q.getOrDefault("url", "").trim();
        boolean preferOffline = !"0".equals(q.getOrDefault("preferOffline", "1"));

        if (preferOffline && !seriesId.isEmpty() && !chapterId.isEmpty()) {
            Map<String, Object> off = novelDownloads.getOfflineChapter(seriesId, chapterId);
            if (off != null && !Json.str(off, "html").isEmpty()) {
                Map<String, Object> copy = new LinkedHashMap<>(off);
                copy.put("offline", true);
                HttpSupport.sendJson(ex, 200, copy);
                return;
            }
        }
        if ("local".equals(source) || seriesId.startsWith("local:")) {
            HttpSupport.sendJson(ex, 404, Map.of("error", "Offline chapter not found"));
            return;
        }
        if (source.isEmpty()) {
            if (chapterId.startsWith("rr:") || url.contains("royalroad.com")) source = "royalroad";
            else if (chapterId.startsWith("bt:") || url.contains("baka-tsuki.org")) source = "bakatsuki";
            else if (chapterId.startsWith("syo:") || url.contains("syosetu.com")) source = "syosetu";
        }
        try {
            Map<String, Object> ch;
            String target = !url.isEmpty() ? url : chapterId;
            if ("royalroad".equals(source)) {
                ch = royalRoad.chapter(target);
            } else if ("bakatsuki".equals(source)) {
                ch = bakaTsuki.chapter(chapterId.isEmpty() ? target : chapterId);
            } else if ("syosetu".equals(source)) {
                ch = syosetu.chapter(target);
            } else {
                HttpSupport.sendJson(ex, 400, Map.of("error", "Unsupported novel source: " + source));
                return;
            }
            ch.put("id", chapterId);
            ch.put("seriesId", seriesId);
            ch.put("offline", false);
            HttpSupport.sendJson(ex, 200, ch);
        } catch (Exception e) {
            HttpSupport.sendJson(ex, 502, Map.of("error", "Novel chapter error: " + NetworkCompatManager.sanitizeTextForLog(e.getMessage())));
        }
    }

    private void handleNovelDownloadEnqueue(MiniHttpServer.HttpContext ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.method())) {
            HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
            return;
        }
        Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
        Map<String, Object> sMeta = Json.asMap(body.get("series"));
        List<Object> chList = Json.asList(body.get("chapters"));
        String src = Json.str(sMeta, "source").toLowerCase(Locale.ROOT);
        if (sMeta.isEmpty() || chList.isEmpty()) {
            HttpSupport.sendJson(ex, 400, Map.of("error", "Missing series or chapters"));
            return;
        }
        int saved = 0;
        int failed = 0;
        String lastErr = "";
        int maxBatch = Math.min(25, chList.size());
        for (int i = 0; i < maxBatch; i++) {
            Map<String, Object> cMeta = Json.asMap(chList.get(i));
            String cid = Json.str(cMeta, "id");
            String url = Json.str(cMeta, "url");
            String cSrc = !Json.str(cMeta, "source").isEmpty() ? Json.str(cMeta, "source").toLowerCase(Locale.ROOT) : src;
            try {
                Map<String, Object> data;
                if ("royalroad".equals(cSrc)) data = royalRoad.chapter(!url.isEmpty() ? url : cid);
                else if ("bakatsuki".equals(cSrc)) data = bakaTsuki.chapter(cid);
                else if ("syosetu".equals(cSrc)) data = syosetu.chapter(!url.isEmpty() ? url : cid);
                else throw new IOException("Unsupported offline download source: " + cSrc);
                novelDownloads.saveChapter(sMeta, cMeta, data);
                saved++;
            } catch (Exception e) {
                failed++;
                lastErr = e.getMessage() == null ? "Failed" : e.getMessage();
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("saved", saved);
        out.put("failed", failed);
        if (!lastErr.isEmpty()) out.put("lastError", NetworkCompatManager.sanitizeTextForLog(lastErr));
        out.put("items", novelDownloads.listDownloads());
        HttpSupport.sendJson(ex, saved > 0 ? 200 : 502, out);
    }

    private void handleNovelDownloadDelete(MiniHttpServer.HttpContext ex, Map<String, String> q) throws IOException {
        String sid = q.getOrDefault("id", "").trim();
        boolean ok = novelDownloads.deleteSeries(sid);
        HttpSupport.sendJson(ex, 200, Map.of("deleted", ok, "items", novelDownloads.listDownloads()));
    }

    private void handleNovelAsset(MiniHttpServer.HttpContext ex, Map<String, String> q) throws IOException {
        String sid = q.getOrDefault("seriesId", "").trim();
        String file = q.getOrDefault("file", "").trim();
        java.io.File f = novelDownloads.getLocalAsset(sid, file);
        if (f == null || !f.isFile()) {
            HttpSupport.sendJson(ex, 404, Map.of("error", "Asset not found"));
            return;
        }
        String low = f.getName().toLowerCase(Locale.ROOT);
        String ct = "application/octet-stream";
        if (low.endsWith(".jpg") || low.endsWith(".jpeg")) ct = "image/jpeg";
        else if (low.endsWith(".png")) ct = "image/png";
        else if (low.endsWith(".webp")) ct = "image/webp";
        else if (low.endsWith(".gif")) ct = "image/gif";
        ex.setHeader("Cache-Control", "public, max-age=86400");
        byte[] data = java.nio.file.Files.readAllBytes(f.toPath());
        ex.sendBytes(200, ct, data);
    }

    private void handleNovelImport(MiniHttpServer.HttpContext ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.method())) {
            HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
            return;
        }
        try {
            Map<String, String> q = HttpSupport.parseQuery(ex.rawQuery());
            String ct = ex.header("content-type");
            byte[] bytes;
            String filename;
            if (ct != null && ct.toLowerCase(Locale.ROOT).contains("application/json")) {
                Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
                filename = Json.str(body, "filename");
                String b64 = Json.str(body, "contentBase64");
                if (b64.isEmpty()) {
                    HttpSupport.sendJson(ex, 400, Map.of("error", "Missing file data"));
                    return;
                }
                int comma = b64.indexOf(',');
                if (comma >= 0) b64 = b64.substring(comma + 1);
                bytes = Base64.getDecoder().decode(b64);
            } else {
                filename = q.getOrDefault("filename", "novel.epub");
                bytes = ex.bodyBytes();
            }
            Map<String, Object> imported = novelDownloads.importLocalFile(filename, bytes);
            HttpSupport.sendJson(ex, 200, Map.of("series", imported, "items", novelDownloads.listDownloads()));
        } catch (Exception e) {
            HttpSupport.sendJson(ex, 400, Map.of("error", "Import failed: " + NetworkCompatManager.sanitizeTextForLog(e.getMessage())));
        }
    }

    private void handleMangaPages(MiniHttpServer.HttpContext ex, Map<String, String> q) throws Exception {
        String chId = q.getOrDefault("chapterId", "").trim();
        if (chId.isEmpty()) {
            HttpSupport.sendJson(ex, 400, Map.of("error", "Missing chapterId"));
            return;
        }
        // Offline chapters always serve instantaneously with zero network dependency
        if (!"0".equals(q.get("preferOffline"))) {
            Map<String, Object> offline = comicDownloads.getOfflineChapterPages(chId);
            if (offline != null) {
                Map<String, Object> offOut = new LinkedHashMap<>(offline);
                offOut.put("verified", true);
                offOut.put("verificationLevel", "offline_disk");
                offOut.put("verifiedAt", System.currentTimeMillis());
                offOut.put("cacheGen", netCompat.getCacheGeneration());
                offOut.put("providerAvailable", true);
                offOut.put("titleAvailable", true);
                offOut.put("chapterAvailable", true);
                offOut.put("noPlayableSources", false);
                offOut.put("latencyMs", 0);
                HttpSupport.sendJson(ex, 200, offOut);
                return;
            }
        }
        boolean saver = "true".equalsIgnoreCase(q.get("saver")) || "1".equals(q.get("saver"));
        boolean forceRetry = "1".equals(q.get("forceRetry")) || "true".equalsIgnoreCase(q.get("forceRetry"));
        boolean autoFallback = "1".equals(q.get("autoFallback")) || "true".equalsIgnoreCase(q.get("autoFallback"));
        String preferSource = q.getOrDefault("preferSource", "").trim().toLowerCase(Locale.ROOT);
        String fbTitle = q.getOrDefault("title", "").trim();
        String fbChapter = q.getOrDefault("chapter", "").trim();
        String fbType = q.getOrDefault("type", "all").trim();
        String primarySource = inferComicSource(chId);
        Set<String> excluded = new HashSet<>();
        String exclRaw = q.getOrDefault("excludeSources", "").trim();
        if (!exclRaw.isEmpty()) {
            for (String s : exclRaw.split(",")) {
                String t = s.trim().toLowerCase(Locale.ROOT);
                if (!t.isEmpty()) excluded.add(t);
            }
        }

        List<Map<String, Object>> unavailable = new ArrayList<>();
        // Deprioritize Atsu unless explicitly selected by user (avoids Atsu's sliced/cropped webtoon panels)
        if (preferSource.isEmpty() && "atsu".equals(primarySource) && autoFallback && !fbTitle.isEmpty() && !fbChapter.isEmpty()) {
            Set<String> nonAtsuExcl = new HashSet<>(excluded);
            nonAtsuExcl.add("atsu");
            Map<String, Object> cleanAlt = findBestComicFallback(fbTitle, fbChapter, fbType, nonAtsuExcl, saver, forceRetry);
            if (cleanAlt != null && Json.boolVal(cleanAlt.get("verified"), false) && !Json.asList(cleanAlt.get("pages")).isEmpty()) {
                cleanAlt.put("noPlayableSources", false);
                cleanAlt.put("fallbackUsed", true);
                cleanAlt.put("unavailableSources", unavailable);
                HttpSupport.sendJson(ex, 200, cleanAlt);
                return;
            }
        }
        // If user explicitly requested a different provider, query that exact provider first!
        if (!preferSource.isEmpty() && !preferSource.equals(primarySource)) {
            Map<String, Object> prefRes = new LinkedHashMap<>(fetchComicPagesFromSource(preferSource, fbTitle, fbChapter, fbType, saver, forceRetry));
            if (Json.boolVal(prefRes.get("verified"), false) && !Json.asList(prefRes.get("pages")).isEmpty()) {
                prefRes.put("noPlayableSources", false);
                prefRes.put("fallbackUsed", false);
                prefRes.put("switchedByUser", true);
                prefRes.put("unavailableSources", unavailable);
                HttpSupport.sendJson(ex, 200, prefRes);
                return;
            }
            unavailable.add(Map.of(
                "provider", preferSource,
                "server", preferSource,
                "host", Json.str(prefRes, "host"),
                "category", Json.str(prefRes, "category"),
                "label", Json.str(prefRes, "label"),
                "reason", NetworkCompatManager.sanitizeTextForLog(Json.str(prefRes, "reason"))
            ));
            excluded.add(preferSource);
            if (!autoFallback) {
                Map<String, Object> failOut = new LinkedHashMap<>(prefRes);
                failOut.put("noPlayableSources", true);
                failOut.put("verified", false);
                failOut.put("unavailableSources", unavailable);
                failOut.put("emptyMessage", Json.str(prefRes, "reason").isEmpty()
                    ? ("Chapter not available on " + preferSource + ".")
                    : Json.str(prefRes, "reason"));
                HttpSupport.sendJson(ex, 200, failOut);
                return;
            }
        }

        if (!excluded.contains(primarySource)) {
            Map<String, Object> primary = verifyComicPages(primarySource, chId, saver, forceRetry);
            if (Json.boolVal(primary.get("verified"), false) && !Json.asList(primary.get("pages")).isEmpty()) {
                primary.put("noPlayableSources", false);
                primary.put("fallbackUsed", !preferSource.isEmpty() && !preferSource.equals(primarySource));
                primary.put("unavailableSources", unavailable);
                HttpSupport.sendJson(ex, 200, primary);
                return;
            }
            unavailable.add(Map.of(
                "provider", primarySource,
                "server", primarySource,
                "host", Json.str(primary, "host"),
                "category", Json.str(primary, "category"),
                "label", Json.str(primary, "label"),
                "reason", NetworkCompatManager.sanitizeTextForLog(Json.str(primary, "reason"))
            ));
            excluded.add(primarySource);
        }

        // Only search alternate registered comic sources when primary fails or was excluded (zero cost on healthy chapters!)
        if (autoFallback) {
            Map<String, Object> fb = findBestComicFallback(fbTitle, fbChapter, fbType, excluded, saver, forceRetry);
            if (fb != null) {
                for (Object uObj : Json.asList(fb.get("alternateUnavailable"))) {
                    Map<String, Object> u = Json.asMap(uObj);
                    unavailable.add(Map.of(
                        "provider", Json.str(u, "source"),
                        "server", Json.str(u, "source"),
                        "host", Json.str(u, "source"),
                        "category", Json.str(u, "category"),
                        "label", Json.str(u, "label"),
                        "reason", NetworkCompatManager.sanitizeTextForLog(Json.str(u, "reason"))
                    ));
                }
                if (Json.boolVal(fb.get("verified"), false) && !Json.asList(fb.get("pages")).isEmpty()) {
                    fb.remove("alternateUnavailable");
                    fb.put("noPlayableSources", false);
                    fb.put("unavailableSources", unavailable);
                    HttpSupport.sendJson(ex, 200, fb);
                    return;
                }
            }
        }

        String primaryCat = "API_FAILURE";
        String primaryReason = NetworkCompatManager.NO_PLAYABLE_MESSAGE;
        for (Map<String, Object> u : unavailable) {
            String cat = Json.str(u, "category");
            if ("POSSIBLE_FILTERING".equals(cat)) { primaryCat = cat; primaryReason = Json.str(u, "reason"); break; }
            if ("DNS_FAILURE".equals(cat) || "TLS_ERROR".equals(cat) || "CLOUDFLARE_BOT".equals(cat)
                    || "PROVIDER_DOWN".equals(cat) || "TIMEOUT".equals(cat) || "MISSING_CONTENT".equals(cat)) {
                primaryCat = cat;
                primaryReason = Json.str(u, "reason");
            }
        }
        Map<String, Object> emptyOut = new LinkedHashMap<>();
        emptyOut.put("noPlayableSources", true);
        emptyOut.put("verified", false);
        emptyOut.put("verificationLevel", "none");
        emptyOut.put("verifiedAt", System.currentTimeMillis());
        emptyOut.put("cacheGen", netCompat.getCacheGeneration());
        emptyOut.put("chapterAvailable", false);
        emptyOut.put("pages", List.of());
        emptyOut.put("source", primarySource);
        emptyOut.put("unavailableSources", unavailable);
        emptyOut.put("primaryCategory", primaryCat);
        emptyOut.put("primaryLabel", NetworkCompatManager.categoryLabel(primaryCat, 0));
        emptyOut.put("primaryReason", primaryReason);
        emptyOut.put("emptyMessage", NetworkCompatManager.NO_PLAYABLE_MESSAGE);
        HttpSupport.sendJson(ex, 200, emptyOut);
    }

    private void handleLibrary(MiniHttpServer.HttpContext ex) throws IOException {
        if ("DELETE".equalsIgnoreCase(ex.method())) {
            HttpSupport.sendJson(ex, 200, store.clearHistory());
        } else {
            HttpSupport.sendJson(ex, 200, store.loadLibrary());
        }
    }

    private void handleLibraryExport(MiniHttpServer.HttpContext ex, Map<String, String> q) throws IOException {
        Map<String, Object> payload = store.exportBackup();
        if ("1".equals(q.get("download"))) {
            ex.setHeader("Content-Disposition", "attachment; filename=\"phi-library-backup.json\"");
        }
        HttpSupport.sendJson(ex, 200, payload);
    }

    private void handleLibraryImport(MiniHttpServer.HttpContext ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.method())) {
            HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
            return;
        }
        Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
        boolean merge = !"replace".equalsIgnoreCase(Json.str(body, "mode"))
            && (!body.containsKey("merge") || Json.boolVal(body.get("merge"), true));
        HttpSupport.sendJson(ex, 200, store.importBackup(body, merge));
    }

    private Map<String, Object> handleSearchSuggest(Map<String, String> q) throws Exception {
        String query = q.getOrDefault("q", "").trim();
        String scope = q.getOrDefault("scope", "all").trim().toLowerCase(Locale.ROOT);
        String source = q.getOrDefault("source", "atsu").trim().toLowerCase(Locale.ROOT);
        if (query.length() < 2) {
            return Map.of("items", List.of(), "query", query, "scope", scope, "source", source);
        }
        String cacheKey = scope + "|" + source + "|" + query.toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        Object[] cached = suggestCache.get(cacheKey);
        if (cached != null && now < (Long) cached[0]) {
            @SuppressWarnings("unchecked")
            Map<String, Object> val = (Map<String, Object>) cached[1];
            return val;
        }

        boolean wantAnime = "all".equals(scope) || "anime".equals(scope);
        boolean wantComics = !"anime".equals(scope);
        Future<List<Map<String, Object>>> animeFut = wantAnime ? bgExec.submit(() -> {
            try { return aniList.suggestAnime(query, "anime".equals(scope) ? 8 : 5); }
            catch (Exception e) { return List.<Map<String, Object>>of(); }
        }) : null;
        Future<List<Map<String, Object>>> comicFut = wantComics ? bgExec.submit(() -> {
            try { return suggestComics(scope, source, query, "all".equals(scope) ? 6 : 8); }
            catch (Exception e) { return List.<Map<String, Object>>of(); }
        }) : null;

        List<Map<String, Object>> combined = new ArrayList<>();
        if (animeFut != null) combined.addAll(animeFut.get());
        if (comicFut != null) combined.addAll(comicFut.get());

        String qNorm = normalizeTitle(query);
        combined.sort((a, b) -> Integer.compare(scoreSuggestion(qNorm, b), scoreSuggestion(qNorm, a)));
        int maxItems = "all".equals(scope) ? 10 : 8;
        if (combined.size() > maxItems) {
            combined = new ArrayList<>(combined.subList(0, maxItems));
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("items", combined);
        res.put("query", query);
        res.put("scope", scope);
        res.put("source", source);
        suggestCache.put(cacheKey, new Object[]{ now + 2 * 60 * 1000L, res });
        return res;
    }

    private List<Map<String, Object>> suggestComics(String scope, String source, String query, int limit) throws Exception {
        String type = "all".equals(scope) ? "all" : scope;
        Map<String, Object> raw = switch (source) {
            case "flamecomics" -> {
                try { yield flameComics.browse(type, query, "popular", 1, limit); }
                catch (Exception e) { yield atsu.browse(type, query, "followedCount", 1, limit); }
            }
            case "mangakatana" -> {
                try { yield mangaKatana.browse(type, query, 1); }
                catch (Exception e) { yield atsu.browse(type, query, "followedCount", 1, limit); }
            }
            case "mgeko" -> {
                try { yield mgeko.browse(type, query, "followedCount", 1, limit); }
                catch (Exception e) { yield atsu.browse(type, query, "followedCount", 1, limit); }
            }
            case "weebcentral" -> {
                try { yield weebCentral.browse(type, query, "followedCount", 1, limit); }
                catch (Exception e) { yield atsu.browse(type, query, "followedCount", 1, limit); }
            }
            case "mangapill" -> {
                try { yield mangaPill.browse(type, query, limit); }
                catch (Exception e) { yield atsu.browse(type, query, "followedCount", 1, limit); }
            }
            case "mangadex" -> {
                try { yield mangaDex.browse(type, query, "followedCount", 1, limit); }
                catch (Exception e) { yield atsu.browse(type, query, "followedCount", 1, limit); }
            }
            default -> atsu.browse(type, query, "followedCount", 1, limit);
        };
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object obj : Json.asList(raw.get("items"))) {
            out.add(Json.asMap(obj));
        }
        return out;
    }

    private static int scoreSuggestion(String qNorm, Map<String, Object> item) {
        String t = normalizeTitle(Json.str(item, "title"));
        String r = normalizeTitle(Json.str(item, "romajiTitle"));
        int s = 0;
        if (!qNorm.isEmpty()) {
            if (t.equals(qNorm) || r.equals(qNorm)) s += 1000;
            else if (t.startsWith(qNorm) || r.startsWith(qNorm)) s += 500;
            else if (t.contains(qNorm) || r.contains(qNorm)) s += 200;
        }
        s += Json.numInt(item.get("averageScore"), 0);
        return s;
    }

    private void handleStatic(MiniHttpServer.HttpContext ex) throws IOException {
        String reqPath = ex.path();
        if (reqPath == null || reqPath.equals("/") || reqPath.isEmpty()) {
            reqPath = "/index.html";
        }
        String rel = reqPath.startsWith("/") ? reqPath.substring(1) : reqPath;
        if (rel.contains("..")) rel = "index.html";

        byte[] bytes = loadStaticAsset(rel);
        String servedName = rel;
        if (bytes == null) {
            servedName = "index.html";
            bytes = loadStaticAsset("index.html");
        }
        if (bytes == null) {
            ex.sendEmpty(404);
            return;
        }
        ex.setHeader("Cache-Control", servedName.equals("hls.min.js") || servedName.equals("logo.png") || servedName.equals("loading.gif")
            ? "public, max-age=86400" : "no-store");
        ex.sendBytes(200, HttpSupport.mimeType(servedName), bytes);
    }

    private byte[] loadStaticAsset(String rel) throws IOException {
        if (assets != null) {
            byte[] cached = staticCache.get(rel);
            if (cached != null) return cached;
            try {
                byte[] loaded = assets.loadAsset(rel);
                if (loaded != null) {
                    staticCache.put(rel, loaded);
                    return loaded;
                }
            } catch (IOException ignored) {}
            return null;
        }
        Path target = publicDir.resolve(rel).normalize();
        if (!target.startsWith(publicDir) || !Files.isRegularFile(target)) {
            return null;
        }
        return Files.readAllBytes(target);
    }

    private void handleTrackerConnect(MiniHttpServer.HttpContext ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.method())) {
            HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
            return;
        }
        Map<String, Object> body = Json.asMap(Json.parse(ex.bodyString()));
        String service = Json.str(body, "service").trim().toLowerCase(Locale.ROOT);
        String action = Json.str(body, "action").trim().toLowerCase(Locale.ROOT);
        Map<String, Object> res = switch (service) {
            case "anilist" -> !Json.str(body, "code").isEmpty()
                ? trackers.connectAniListCode(Json.str(body, "clientId"), Json.str(body, "clientSecret"), Json.str(body, "code"), Json.str(body, "redirectUri"))
                : trackers.connectAniListToken(Json.str(body, "token"));
            case "mal" -> "start-pkce".equals(action)
                ? trackers.startMalOAuth(Json.str(body, "clientId"), Json.str(body, "redirectUri"))
                : (!Json.str(body, "code").isEmpty()
                    ? trackers.finishMalOAuth(Json.str(body, "code"), Json.str(body, "redirectUri"))
                    : trackers.connectMalToken(Json.str(body, "token")));
            case "google" -> trackers.connectGoogleToken(Json.str(body, "token"));
            default -> throw new IllegalArgumentException("Unknown tracker service: " + service);
        };
        HttpSupport.sendJson(ex, 200, res);
    }

    private void handleTrackerSync(MiniHttpServer.HttpContext ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.method())) {
            HttpSupport.sendJson(ex, 405, Map.of("error", "POST required"));
            return;
        }
        Map<String, Object> body = ex.bodyString().isBlank() ? Map.of() : Json.asMap(Json.parse(ex.bodyString()));
        String service = Json.str(body, "service").trim().toLowerCase(Locale.ROOT);
        String mode = Json.str(body, "mode").trim();
        Map<String, Object> out = switch (service) {
            case "anilist" -> trackers.pullAniList(store);
            case "mal" -> trackers.pullMal(store);
            case "google" -> trackers.syncGoogleDrive(store, mode.isEmpty() ? "sync" : mode);
            case "all" -> {
                Map<String, Object> st = trackers.getPublicStatus();
                int total = 0;
                List<String> synced = new ArrayList<>();
                if (Json.boolVal(Json.asMap(st.get("anilist")).get("connected"), false)) {
                    Map<String, Object> r = trackers.pullAniList(store);
                    total += Json.numInt(r.get("syncedCount"), 0);
                    synced.add("anilist");
                }
                if (Json.boolVal(Json.asMap(st.get("mal")).get("connected"), false)) {
                    Map<String, Object> r = trackers.pullMal(store);
                    total += Json.numInt(r.get("syncedCount"), 0);
                    synced.add("mal");
                }
                if (Json.boolVal(Json.asMap(st.get("google")).get("connected"), false)) {
                    trackers.syncGoogleDrive(store, "sync");
                    synced.add("google");
                }
                yield Map.of("ok", true, "syncedServices", synced, "syncedCount", total, "status", trackers.getPublicStatus(), "library", store.loadLibrary());
            }
            default -> throw new IllegalArgumentException("Unknown sync service: " + service);
        };
        HttpSupport.sendJson(ex, 200, out);
    }

    private void handleMalOAuthCallback(MiniHttpServer.HttpContext ex, Map<String, String> q) throws IOException {
        String code = q.getOrDefault("code", "");
        String err = q.getOrDefault("error", "");
        String msg;
        int status = 200;
        if (!err.isEmpty()) {
            status = 400;
            msg = "MyAnimeList sign-in cancelled: " + err;
        } else if (code.isEmpty()) {
            status = 400;
            msg = "Missing authorization code from MyAnimeList.";
        } else {
            try {
                trackers.finishMalOAuth(code, "");
                msg = "MyAnimeList connected to Phi! You can close this window and return to Phi.";
            } catch (Exception e) {
                status = 500;
                msg = "MyAnimeList connection error: " + e.getMessage();
            }
        }
        String html = "<!doctype html><html><body style='background:#140f0a;color:#fff8ee;font-family:sans-serif;padding:32px;text-align:center'>"
            + "<h2>Phi Tracker Link</h2><p>" + msg.replace("<", "&lt;") + "</p>"
            + "<script>try{if(window.opener){window.opener.postMessage({type:'psi-mal-connected'},'*');}setTimeout(()=>window.close(),1500);}catch(e){}</script>"
            + "</body></html>";
        ex.setHeader("Cache-Control", "no-store");
        ex.sendBytes(status, "text/html; charset=utf-8", html.getBytes(StandardCharsets.UTF_8));
    }

    private static int parseInt(String val, int fallback) {
        if (val == null || val.isBlank()) return fallback;
        try { return Integer.parseInt(val.trim()); }
        catch (NumberFormatException e) { return fallback; }
    }

    private static long parseLong(String val, long fallback) {
        if (val == null || val.isBlank()) return fallback;
        try { return Long.parseLong(val.trim()); }
        catch (NumberFormatException e) { return fallback; }
    }
}
