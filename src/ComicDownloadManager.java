import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Background manhwa/manga/manhua chapter downloader supporting:
 *  - Multiple storage volumes (Internal App Storage & removable SD Card on Android)
 *  - Multi-source chapters (Atsu, WeebCentral, MangaPill, MangaDex)
 *  - Pause / Resume / Cancel / Retry Failed queue controls
 *  - Wi-Fi-only gating and low-priority thread pool so reading & browsing remain lag-free
 *  - Local cover caching and zero-latency offline page serving
 *
 * Compatible with Desktop JDK 21 and Android API 26+ (no Path.of, readString, readAllBytes).
 */
public final class ComicDownloadManager {
    public record StorageVolume(String id, String label, Path rootDir, boolean removable, long freeBytes, long totalBytes) {}

    public interface StorageProvider {
        List<StorageVolume> getVolumes();
    }

    private static final long MIN_FREE_BYTES = 5L * 1024L * 1024L;
    private static final long LOW_FREE_CHECK_THRESHOLD = 200L * 1024L * 1024L;
    private static final int MAX_CONCURRENT_CHAPTERS = 6;
    private static final int PAGES_PER_CHAPTER = 16;
    private static final int GLOBAL_MAX_PAGES = 36;
    private static final long STORAGE_CACHE_TTL_MS = 3000L;
    private static final Pattern SAFE_SLUG = Pattern.compile("[^a-z0-9_-]+");

    private final Path projectRoot;
    private final Path settingsFile;
    private final StorageProvider storageProvider;
    private final BooleanSupplier wifiChecker;
    private final AtsuClient atsu;
    private final WeebCentralClient weebCentral;
    private final MangaPillClient mangaPill;
    private final MangaDexClient mangaDex;
    private final MgekoClient mgeko;
    private volatile FlameComicsClient flameComics;
    private volatile MangaKatanaClient mangaKatana;

    private final ExecutorService chapterPool;
    private final ExecutorService pagePool;
    private final ExecutorService cleanupExec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "psi-comic-cleanup");
        t.setDaemon(true);
        return t;
    });
    private final Object persistLock = new Object();
    private final Map<String, Set<Future<?>>> activeFutures = new ConcurrentHashMap<>();
    private volatile Runnable onProgressListener;
    private volatile Consumer<Map<String, Object>> onTerminalListener;
    private final AtomicLong lastProgressEmitAt = new AtomicLong(0L);

    public void setExtraClients(FlameComicsClient flameComics, MangaKatanaClient mangaKatana) {
        this.flameComics = flameComics;
        this.mangaKatana = mangaKatana;
    }

    private void cancelJobFutures(String jobId) {
        Set<Future<?>> set = activeFutures.remove(jobId);
        if (set == null) return;
        for (Future<?> f : set) {
            try { f.cancel(true); } catch (Throwable ignored) {}
        }
    }
    private final Map<String, Boolean> atomicMoveSupported = new ConcurrentHashMap<>();
    private volatile List<Map<String, Object>> cachedStorageInfo = null;
    private volatile long cachedStorageAt = 0L;
    private final Map<String, Map<String, Object>> seriesMeta = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Object>> chapters = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<String> queue = new ConcurrentLinkedQueue<>();
    private final Set<String> queuedOrActive = ConcurrentHashMap.newKeySet();
    private final Set<String> cancelledIds = ConcurrentHashMap.newKeySet();

    private volatile boolean queuePaused = false;
    private volatile boolean wifiOnly = false;
    private volatile String defaultStorageId = "internal";
    private volatile boolean running = true;
    private final AtomicInteger activeWorkers = new AtomicInteger(0);
    private final Thread dispatcherThread;

    public ComicDownloadManager(
            Path projectRoot,
            StorageProvider storageProvider,
            BooleanSupplier wifiChecker,
            AtsuClient atsu,
            WeebCentralClient weebCentral,
            MangaPillClient mangaPill,
            MangaDexClient mangaDex
    ) throws IOException {
        this(projectRoot, storageProvider, wifiChecker, atsu, weebCentral, mangaPill, mangaDex, null);
    }

    public ComicDownloadManager(
            Path projectRoot,
            StorageProvider storageProvider,
            BooleanSupplier wifiChecker,
            AtsuClient atsu,
            WeebCentralClient weebCentral,
            MangaPillClient mangaPill,
            MangaDexClient mangaDex,
            MgekoClient mgeko
    ) throws IOException {
        this.projectRoot = projectRoot;
        this.settingsFile = projectRoot.resolve("data").resolve("comic_downloads_cfg.json");
        this.storageProvider = storageProvider != null ? storageProvider : () -> defaultDesktopVolumes(projectRoot);
        this.wifiChecker = wifiChecker != null ? wifiChecker : () -> true;
        this.atsu = atsu;
        this.weebCentral = weebCentral;
        this.mangaPill = mangaPill;
        this.mangaDex = mangaDex;
        this.mgeko = mgeko;

        this.chapterPool = Executors.newFixedThreadPool(MAX_CONCURRENT_CHAPTERS, r -> {
            Thread t = new Thread(r, "psi-comic-dl-ch");
            t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY);
            return t;
        });
        this.pagePool = Executors.newFixedThreadPool(GLOBAL_MAX_PAGES, r -> {
            Thread t = new Thread(r, "psi-comic-dl-pg");
            t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY);
            return t;
        });

        loadSettings();
        loadAllIndexes();

        this.dispatcherThread = new Thread(this::dispatchLoop, "psi-comic-dl-dispatch");
        this.dispatcherThread.setDaemon(true);
        this.dispatcherThread.start();
    }

    public static List<StorageVolume> defaultDesktopVolumes(Path projectRoot) {
        Path internal = projectRoot.resolve("data").resolve("manga_downloads");
        try { Files.createDirectories(internal); } catch (IOException ignored) {}
        File f = internal.toFile();
        return List.of(new StorageVolume("internal", "Internal Storage", internal, false, f.getUsableSpace(), f.getTotalSpace()));
    }

    private void loadSettings() {
        try {
            if (!Files.isRegularFile(settingsFile)) return;
            Map<String, Object> m = Json.asMap(Json.parse(HttpSupport.readUtf8(settingsFile)));
            this.wifiOnly = Json.boolVal(m.get("wifiOnly"), false);
            String st = Json.str(m, "defaultStorageId");
            if (!st.isEmpty()) this.defaultStorageId = st;
        } catch (Exception ignored) {}
    }

    private synchronized void saveSettings() {
        try {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("wifiOnly", wifiOnly);
            m.put("defaultStorageId", defaultStorageId);
            HttpSupport.writeUtf8(settingsFile, Json.stringify(m));
        } catch (IOException ignored) {}
    }

    public List<Map<String, Object>> getStorageInfo() {
        long now = System.currentTimeMillis();
        List<Map<String, Object>> cached = cachedStorageInfo;
        if (cached != null && (now - cachedStorageAt) < STORAGE_CACHE_TTL_MS) {
            return cached;
        }
        Map<String, Long> usedByRoot = new HashMap<>();
        for (Map<String, Object> cm : chapters.values()) {
            String sid = Json.str(cm, "storageId");
            usedByRoot.merge(sid, Json.numLong(cm.get("bytes"), 0L), Long::sum);
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (StorageVolume v : storageProvider.getVolumes()) {
            if (!Files.isDirectory(v.rootDir())) {
                try { Files.createDirectories(v.rootDir()); } catch (IOException ignored) {}
            }
            File f = v.rootDir().toFile();
            long free = v.freeBytes() > 0 ? v.freeBytes() : f.getUsableSpace();
            long total = v.totalBytes() > 0 ? v.totalBytes() : f.getTotalSpace();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", v.id());
            m.put("label", v.label());
            m.put("removable", v.removable());
            m.put("freeBytes", Math.max(0L, free));
            m.put("totalBytes", Math.max(0L, total));
            m.put("usedByComics", usedByRoot.getOrDefault(v.id(), 0L));
            m.put("available", Files.isDirectory(v.rootDir()) && f.canWrite());
            list.add(m);
        }
        cachedStorageInfo = list;
        cachedStorageAt = now;
        return list;
    }

    private StorageVolume resolveVolume(String requestedId) {
        List<StorageVolume> vols = storageProvider.getVolumes();
        if (vols.isEmpty()) {
            return defaultDesktopVolumes(projectRoot).get(0);
        }
        String want = (requestedId != null && !requestedId.isBlank()) ? requestedId.trim() : defaultStorageId;
        for (StorageVolume v : vols) {
            if (v.id().equalsIgnoreCase(want)) return v;
        }
        return vols.get(0);
    }

    private StorageVolume findVolumeExact(String id) {
        for (StorageVolume v : storageProvider.getVolumes()) {
            if (v.id().equalsIgnoreCase(id)) return v;
        }
        return null;
    }

    private synchronized void loadAllIndexes() {
        seriesMeta.clear();
        chapters.clear();
        for (StorageVolume v : storageProvider.getVolumes()) {
            Path idx = v.rootDir().resolve("index.json");
            if (!Files.isRegularFile(idx)) continue;
            try {
                Map<String, Object> data = Json.asMap(Json.parse(HttpSupport.readUtf8(idx)));
                for (Object sObj : Json.asList(data.get("series"))) {
                    Map<String, Object> sm = new LinkedHashMap<>(Json.asMap(sObj));
                    String sk = Json.str(sm, "seriesKey");
                    if (!sk.isEmpty()) {
                        sm.put("storageId", v.id());
                        seriesMeta.putIfAbsent(sk, sm);
                    }
                }
                for (Object cObj : Json.asList(data.get("chapters"))) {
                    Map<String, Object> cm = new ConcurrentHashMap<>(Json.asMap(cObj));
                    String id = Json.str(cm, "id");
                    if (id.isEmpty()) continue;
                    cm.put("storageId", v.id());
                    String st = Json.str(cm, "status");
                    if ("downloading".equals(st) || "queued".equals(st)) {
                        cm.put("status", "paused");
                        cm.put("error", "Paused when app closed — tap Resume to continue");
                    }
                    chapters.put(id, cm);
                }
            } catch (Exception ignored) {}
        }
    }

    private void persistRootIndex(String storageId) {
        StorageVolume vol = findVolumeExact(storageId);
        if (vol == null) return;
        synchronized (persistLock) {
            try {
                if (!Files.isDirectory(vol.rootDir())) Files.createDirectories(vol.rootDir());
                List<Map<String, Object>> rootSeries = new ArrayList<>();
                Set<String> seenSeries = new HashSet<>();
                List<Map<String, Object>> rootChs = new ArrayList<>();
                for (Map<String, Object> cm : chapters.values()) {
                    if (!storageId.equals(Json.str(cm, "storageId"))) continue;
                    rootChs.add(new LinkedHashMap<>(cm));
                    String sk = Json.str(cm, "seriesKey");
                    if (!sk.isEmpty() && seenSeries.add(sk)) {
                        Map<String, Object> sm = seriesMeta.get(sk);
                        if (sm != null) rootSeries.add(new LinkedHashMap<>(sm));
                    }
                }
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("series", rootSeries);
                payload.put("chapters", rootChs);
                Path idx = vol.rootDir().resolve("index.json");
                Path tmp = vol.rootDir().resolve("index.json.tmp");
                HttpSupport.writeUtf8(tmp, Json.stringify(payload));
                moveFileFast(storageId, tmp, idx);
                cachedStorageAt = 0L;
            } catch (IOException ignored) {}
        }
    }

    private void persistAllIndexes() {
        for (StorageVolume v : storageProvider.getVolumes()) {
            persistRootIndex(v.id());
        }
    }

    public void setListeners(Runnable onProgress, Consumer<Map<String, Object>> onTerminal) {
        this.onProgressListener = onProgress;
        this.onTerminalListener = onTerminal;
    }

    private void emitProgress(boolean force) {
        Runnable r = this.onProgressListener;
        if (r == null) return;
        long now = System.currentTimeMillis();
        long prev = lastProgressEmitAt.get();
        if (!force && (now - prev) < 900L) return;
        if (force || lastProgressEmitAt.compareAndSet(prev, now)) {
            if (force) lastProgressEmitAt.set(now);
            try { r.run(); } catch (Throwable ignored) {}
        }
    }

    private void maybeEmitSeriesCompleted(Map<String, Object> finishedJob) {
        String sk = Json.str(finishedJob, "seriesKey");
        if (sk.isEmpty()) {
            emitTerminal(finishedJob, "completed", "");
            return;
        }
        int stillActive = 0;
        int doneCount = 0;
        int failedCount = 0;
        for (Map<String, Object> cm : chapters.values()) {
            if (!sk.equals(Json.str(cm, "seriesKey"))) continue;
            String st = Json.str(cm, "status");
            if ("downloading".equals(st) || "queued".equals(st) || "waiting_wifi".equals(st)) {
                stillActive++;
            } else if ("completed".equals(st)) {
                doneCount++;
            } else if ("failed".equals(st)) {
                failedCount++;
            }
        }
        // Only send a push notification once the entire manhwa/manga batch has finished
        if (stillActive > 0) return;

        Consumer<Map<String, Object>> c = this.onTerminalListener;
        if (c == null) return;
        Map<String, Object> sm = seriesMeta.get(sk);
        String mediaType = sm != null ? Json.str(sm, "mediaType") : "";
        if (mediaType.isEmpty() && sk.contains(":")) mediaType = sk.substring(0, sk.indexOf(':'));
        if (mediaType.isEmpty()) mediaType = "manhwa";
        String label = doneCount <= 1
            ? ("Ch. " + Json.str(finishedJob, "chapter"))
            : (doneCount + " chapters saved" + (failedCount > 0 ? (" (" + failedCount + " failed)") : ""));
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("status", "completed");
        ev.put("mediaType", mediaType);
        ev.put("id", "series|" + sk);
        ev.put("seriesKey", sk);
        ev.put("title", Json.str(finishedJob, "seriesTitle"));
        ev.put("chapter", Json.str(finishedJob, "chapter"));
        ev.put("chapterId", Json.str(finishedJob, "chapterId"));
        ev.put("source", Json.str(finishedJob, "source"));
        ev.put("label", label);
        ev.put("error", "");
        ev.put("aliases", getSeriesAliases(sk));
        ev.put("canRestart", false);
        try { c.accept(ev); } catch (Throwable ignored) {}
    }

    private void emitTerminal(Map<String, Object> job, String status, String error) {
        Consumer<Map<String, Object>> c = this.onTerminalListener;
        if (c == null) return;
        String sk = Json.str(job, "seriesKey");
        Map<String, Object> sm = seriesMeta.get(sk);
        String mediaType = sm != null ? Json.str(sm, "mediaType") : "";
        if (mediaType.isEmpty() && sk.contains(":")) mediaType = sk.substring(0, sk.indexOf(':'));
        if (mediaType.isEmpty()) mediaType = "manhwa";
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("status", status);
        ev.put("mediaType", mediaType);
        ev.put("id", Json.str(job, "id"));
        ev.put("seriesKey", sk);
        ev.put("title", Json.str(job, "seriesTitle"));
        ev.put("chapter", Json.str(job, "chapter"));
        ev.put("chapterId", Json.str(job, "chapterId"));
        ev.put("source", Json.str(job, "source"));
        ev.put("label", "Ch. " + Json.str(job, "chapter"));
        ev.put("error", error == null ? "" : error);
        ev.put("aliases", getSeriesAliases(sk));
        ev.put("canRestart", true);
        try { c.accept(ev); } catch (Throwable ignored) {}
    }

    public List<String> getSeriesAliases(String jobIdOrSeriesKeyOrChId) {
        if (jobIdOrSeriesKeyOrChId == null || jobIdOrSeriesKeyOrChId.isEmpty()) return List.of();
        Map<String, Object> sm = seriesMeta.get(jobIdOrSeriesKeyOrChId);
        if (sm == null) {
            String jid = findJobId(jobIdOrSeriesKeyOrChId);
            if (jid != null) {
                Map<String, Object> cm = chapters.get(jid);
                if (cm != null) sm = seriesMeta.get(Json.str(cm, "seriesKey"));
            }
        }
        if (sm == null) {
            for (Map<String, Object> cm : chapters.values()) {
                if (jobIdOrSeriesKeyOrChId.equals(Json.str(cm, "chapterId"))
                        || jobIdOrSeriesKeyOrChId.equals(Json.str(cm, "seriesSlug"))) {
                    sm = seriesMeta.get(Json.str(cm, "seriesKey"));
                    if (sm != null) break;
                }
            }
        }
        if (sm == null) return List.of();
        List<String> out = new ArrayList<>();
        for (Object o : Json.asList(sm.get("aliases"))) {
            String s = Json.str(o).trim();
            if (!s.isEmpty() && !out.contains(s)) out.add(s);
        }
        return out;
    }

    public int[] getActiveProgress() {
        int active = 0;
        int pctSum = 0;
        for (Map<String, Object> cm : chapters.values()) {
            String st = Json.str(cm, "status");
            if ("downloading".equals(st) || "queued".equals(st)) {
                active++;
                pctSum += Json.numInt(cm.get("percent"), 0);
            }
        }
        return new int[]{ active, active > 0 ? Math.min(100, pctSum / active) : 0 };
    }

    public String getFirstActiveLabel() {
        for (Map<String, Object> cm : chapters.values()) {
            if ("downloading".equals(Json.str(cm, "status"))) {
                return Json.str(cm, "seriesTitle") + " · Ch. " + Json.str(cm, "chapter") + " (" + Json.numInt(cm.get("percent"), 0) + "%)";
            }
        }
        for (Map<String, Object> cm : chapters.values()) {
            if ("queued".equals(Json.str(cm, "status"))) {
                return Json.str(cm, "seriesTitle") + " · Ch. " + Json.str(cm, "chapter") + " (queued)";
            }
        }
        return "";
    }

    public Map<String, Object> getJobSnapshot(String jobId) {
        Map<String, Object> cm = chapters.get(jobId);
        if (cm == null) return null;
        Map<String, Object> copy = new LinkedHashMap<>(cm);
        copy.remove("pageFiles");
        String sk = Json.str(cm, "seriesKey");
        Map<String, Object> sm = seriesMeta.get(sk);
        if (sm != null) {
            copy.put("mediaType", Json.str(sm, "mediaType"));
        }
        return copy;
    }

    public Map<String, Object> requeueWithNewSource(String jobIdOrChId, String newSource, String newChapterId) {
        String jobId = findJobId(jobIdOrChId);
        if (jobId == null) {
            throw new IllegalArgumentException("Comic download job not found");
        }
        Map<String, Object> cm = chapters.get(jobId);
        if (cm == null) {
            throw new IllegalArgumentException("Comic download job not found");
        }
        String src = newSource == null ? "" : newSource.trim().toLowerCase(Locale.ROOT);
        if (src.isEmpty() || newChapterId == null || newChapterId.trim().isEmpty()) {
            throw new IllegalArgumentException("Missing source or chapter id");
        }
        cancelledIds.add(jobId);
        cancelJobFutures(jobId);
        queuedOrActive.remove(jobId);

        // Move to a fresh chapter folder so old pages from the previous source can never mix
        StorageVolume oldVol = findVolumeExact(Json.str(cm, "storageId"));
        String oldSlug = Json.str(cm, "chapterSlug");
        String seriesSlug = Json.str(cm, "seriesSlug");
        if (oldVol != null && !oldSlug.isEmpty() && !seriesSlug.isEmpty()) {
            Path oldDir = oldVol.rootDir().resolve(seriesSlug).resolve(oldSlug);
            cleanupExec.submit(() -> deleteTree(oldDir));
        }

        String chNum = Json.str(cm, "chapter");
        String newSlug = sanitizeSlug("ch_" + (chNum.isEmpty() ? "x" : chNum) + "_" + shortTag(src + ":" + newChapterId));
        cm.put("source", src);
        cm.put("chapterId", newChapterId.trim());
        cm.put("chapterSlug", newSlug);
        cm.put("status", (wifiOnly && !isWifiConnected()) ? "waiting_wifi" : "queued");
        cm.put("error", "");
        cm.put("donePages", 0);
        cm.put("totalPages", 0);
        cm.put("percent", 0);
        cm.put("bytes", 0L);
        cm.put("pageFiles", new ArrayList<>());
        cancelledIds.remove(jobId);
        if (queuedOrActive.add(jobId)) queue.offer(jobId);
        queuePaused = false;
        persistRootIndex(Json.str(cm, "storageId"));
        synchronized (this) { notifyAll(); }
        emitProgress(true);
        return getStatusSummary();
    }

    public boolean isWifiConnected() {
        try { return wifiChecker.getAsBoolean(); }
        catch (Exception e) { return true; }
    }

    public Map<String, Object> getStatusSummary() {
        Map<String, List<Map<String, Object>>> bySeries = new LinkedHashMap<>();
        long totalBytes = 0L;
        int activeCount = 0;
        int queuedCount = 0;
        int failedCount = 0;
        int pausedCount = 0;
        int completedCount = 0;

        List<Map<String, Object>> allJobs = new ArrayList<>();
        for (Map<String, Object> cm : chapters.values()) {
            Map<String, Object> copy = new LinkedHashMap<>(cm);
            copy.remove("pageFiles");
            allJobs.add(copy);
            String st = Json.str(copy, "status");
            totalBytes += Json.numLong(copy.get("bytes"), 0L);
            if ("downloading".equals(st)) activeCount++;
            else if ("queued".equals(st) || "waiting_wifi".equals(st)) queuedCount++;
            else if ("failed".equals(st)) failedCount++;
            else if ("paused".equals(st)) pausedCount++;
            else if ("completed".equals(st)) completedCount++;

            String sk = Json.str(copy, "seriesKey");
            bySeries.computeIfAbsent(sk, k -> new ArrayList<>()).add(copy);
        }

        List<Map<String, Object>> seriesList = new ArrayList<>();
        for (Map.Entry<String, List<Map<String, Object>>> entry : bySeries.entrySet()) {
            String sk = entry.getKey();
            List<Map<String, Object>> chList = entry.getValue();
            chList.sort((a, b) -> Double.compare(parseChNum(Json.str(a, "chapter")), parseChNum(Json.str(b, "chapter"))));
            Map<String, Object> sm = new LinkedHashMap<>(seriesMeta.getOrDefault(sk, Map.of()));
            long sBytes = 0L;
            int doneCnt = 0;
            int downCnt = 0;
            int qCnt = 0;
            int failCnt = 0;
            int pCnt = 0;
            Set<String> storageIds = new LinkedHashSet<>();
            for (Map<String, Object> c : chList) {
                sBytes += Json.numLong(c.get("bytes"), 0L);
                String st = Json.str(c, "status");
                if ("completed".equals(st)) doneCnt++;
                else if ("downloading".equals(st)) downCnt++;
                else if ("queued".equals(st) || "waiting_wifi".equals(st)) qCnt++;
                else if ("failed".equals(st)) failCnt++;
                else if ("paused".equals(st)) pCnt++;
                storageIds.add(Json.str(c, "storageId"));
            }
            sm.put("seriesKey", sk);
            sm.put("chapterCount", chList.size());
            sm.put("completedCount", doneCnt);
            sm.put("downloadingCount", downCnt);
            sm.put("queuedCount", qCnt);
            sm.put("failedCount", failCnt);
            sm.put("pausedCount", pCnt);
            sm.put("totalBytes", sBytes);
            sm.put("storageIds", new ArrayList<>(storageIds));
            sm.put("storageId", storageIds.isEmpty() ? defaultStorageId : storageIds.iterator().next());
            sm.put("chapters", chList);
            seriesList.add(sm);
        }
        seriesList.sort((a, b) -> Long.compare(
            Json.numLong(b.get("updatedAt"), 0L),
            Json.numLong(a.get("updatedAt"), 0L)
        ));

        allJobs.sort((a, b) -> Long.compare(
            Json.numLong(b.get("createdAt"), 0L),
            Json.numLong(a.get("createdAt"), 0L)
        ));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("queuePaused", queuePaused);
        out.put("wifiOnly", wifiOnly);
        out.put("isWifi", isWifiConnected());
        out.put("defaultStorageId", resolveVolume(defaultStorageId).id());
        out.put("activeCount", activeCount);
        out.put("queuedCount", queuedCount);
        out.put("failedCount", failedCount);
        out.put("pausedCount", pausedCount);
        out.put("completedCount", completedCount);
        out.put("totalBytes", totalBytes);
        out.put("storage", getStorageInfo());
        out.put("series", seriesList);
        out.put("jobs", allJobs);
        return out;
    }

    public Map<String, Object> getOfflineChapterPages(String chapterId) {
        if (chapterId == null || chapterId.isBlank()) return null;
        for (Map<String, Object> cm : chapters.values()) {
            if (!"completed".equals(Json.str(cm, "status"))) continue;
            if (!chapterId.equals(Json.str(cm, "chapterId")) && !chapterId.equals(Json.str(cm, "id"))) continue;
            String storageId = Json.str(cm, "storageId");
            String seriesSlug = Json.str(cm, "seriesSlug");
            String chSlug = Json.str(cm, "chapterSlug");
            StorageVolume vol = findVolumeExact(storageId);
            if (vol == null) continue;
            Path chDir = vol.rootDir().resolve(seriesSlug).resolve(chSlug);
            if (!Files.isDirectory(chDir)) continue;
            @SuppressWarnings("unchecked")
            List<String> files = new ArrayList<>();
            for (Object fObj : Json.asList(cm.get("pageFiles"))) {
                String fn = Json.str(fObj);
                if (!fn.isEmpty() && Files.isRegularFile(chDir.resolve(fn))) {
                    files.add("/api/manga-downloads/file/" + storageId + "/" + seriesSlug + "/" + chSlug + "/" + fn);
                }
            }
            if (files.isEmpty()) continue;
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("chapterId", Json.str(cm, "chapterId"));
            out.put("source", Json.str(cm, "source"));
            out.put("offline", true);
            out.put("storageId", storageId);
            out.put("pageCount", files.size());
            out.put("pages", files);
            return out;
        }
        return null;
    }

    public Map<String, Object> enqueue(Map<String, Object> req) {
        String title = Json.str(req, "title").trim();
        String source = Json.str(req, "source").trim().toLowerCase(Locale.ROOT);
        if (source.isEmpty()) source = "atsu";
        String mediaType = Json.str(req, "mediaType").trim().toLowerCase(Locale.ROOT);
        if (mediaType.isEmpty()) mediaType = "manhwa";
        String mangadexId = Json.str(req, "mangadexId").trim();
        String seriesKey = Json.str(req, "seriesKey").trim();
        if (seriesKey.isEmpty()) seriesKey = mediaType + ":" + (!mangadexId.isEmpty() ? mangadexId : sanitizeSlug(title));
        String coverUrl = Json.str(req, "coverUrl").trim();
        String coverDirect = resolveDirectCoverUrl(coverUrl);
        boolean dataSaver = Json.boolVal(req.get("dataSaver"), false);
        boolean force = Json.boolVal(req.get("force"), false);

        if (req.containsKey("wifiOnly")) {
            this.wifiOnly = Json.boolVal(req.get("wifiOnly"), this.wifiOnly);
        }
        String reqStorageId = Json.str(req, "storageId").trim();
        StorageVolume vol = resolveVolume(reqStorageId);
        if (!reqStorageId.isEmpty()) {
            this.defaultStorageId = vol.id();
        }
        saveSettings();

        if (title.isEmpty()) throw new IllegalArgumentException("Missing series title");
        long free = vol.rootDir().toFile().getUsableSpace();
        if (free > 0 && free < MIN_FREE_BYTES) {
            throw new IllegalStateException("Not enough free space on " + vol.label() + " (< 5 MB free).");
        }

        List<Object> reqChapters = Json.asList(req.get("chapters"));
        if (reqChapters.isEmpty()) {
            throw new IllegalArgumentException("No chapters selected to download");
        }

        String seriesSlug = sanitizeSlug(seriesKey + "_" + title);
        if (seriesSlug.length() > 72) seriesSlug = seriesSlug.substring(0, 72);
        Path seriesDir = vol.rootDir().resolve(seriesSlug);
        try { Files.createDirectories(seriesDir); } catch (IOException ignored) {}

        // Cache local cover asynchronously so Offline tab renders instantaneously with no internet
        String localCoverUrl = "";
        Map<String, Object> existingMeta = seriesMeta.get(seriesKey);
        if (existingMeta != null) localCoverUrl = Json.str(existingMeta, "localCoverUrl");
        final String fCoverDirect = coverDirect;
        final String fSeriesKey = seriesKey;
        final String fSeriesSlug = seriesSlug;
        final StorageVolume fVol = vol;

        Map<String, Object> sm = new LinkedHashMap<>(existingMeta != null ? existingMeta : Map.of());
        sm.put("seriesKey", seriesKey);
        sm.put("mangadexId", mangadexId);
        sm.put("title", title);
        sm.put("mediaType", mediaType);
        sm.put("source", source);
        sm.put("seriesSlug", seriesSlug);
        sm.put("storageId", vol.id());
        if (!localCoverUrl.isEmpty()) sm.put("localCoverUrl", localCoverUrl);
        if (!coverUrl.isEmpty()) sm.put("coverUrl", coverUrl);
        LinkedHashSet<String> mergedAliases = new LinkedHashSet<>();
        for (Object o : Json.asList(sm.get("aliases"))) {
            String s = Json.str(o).trim();
            if (!s.isEmpty()) mergedAliases.add(s);
        }
        for (Object o : Json.asList(req.get("aliases"))) {
            String s = Json.str(o).trim();
            if (!s.isEmpty()) mergedAliases.add(s);
        }
        if (!mergedAliases.isEmpty()) {
            sm.put("aliases", new ArrayList<>(mergedAliases));
        }
        sm.put("updatedAt", System.currentTimeMillis());
        seriesMeta.put(seriesKey, sm);

        if (localCoverUrl.isEmpty() && !fCoverDirect.isEmpty()) {
            Thread coverThread = new Thread(() -> saveLocalCover(fVol, fSeriesKey, fSeriesSlug, fCoverDirect), "psi-comic-cover");
            coverThread.setDaemon(true);
            coverThread.start();
        }

        int added = 0;
        int skipped = 0;
        long now = System.currentTimeMillis();
        for (Object obj : reqChapters) {
            Map<String, Object> ch = Json.asMap(obj);
            String chId = Json.str(ch, "id").trim();
            if (chId.isEmpty()) continue;
            String chNum = Json.str(ch, "chapter").trim();
            String chTitle = Json.str(ch, "title").trim();
            String group = Json.str(ch, "group").trim();
            String chSource = Json.str(ch, "source").trim().toLowerCase(Locale.ROOT);
            if (chSource.isEmpty()) chSource = source;
            String jobId = sanitizeSlug(chSource + "_" + chId);

            Map<String, Object> prev = chapters.get(jobId);
            if (prev != null && !force) {
                String pst = Json.str(prev, "status");
                if ("completed".equals(pst) || "downloading".equals(pst) || "queued".equals(pst)) {
                    skipped++;
                    continue;
                }
            }

            String chSlug = sanitizeSlug("ch_" + (chNum.isEmpty() ? "x" : chNum) + "_" + shortTag(chId));
            Map<String, Object> job = new ConcurrentHashMap<>();
            job.put("id", jobId);
            job.put("seriesKey", seriesKey);
            job.put("seriesTitle", title);
            job.put("seriesSlug", seriesSlug);
            job.put("chapterId", chId);
            job.put("chapter", chNum);
            job.put("chapterTitle", chTitle);
            job.put("group", group);
            job.put("source", chSource);
            job.put("storageId", vol.id());
            job.put("chapterSlug", chSlug);
            job.put("dataSaver", dataSaver);
            job.put("status", (wifiOnly && !isWifiConnected()) ? "waiting_wifi" : "queued");
            job.put("donePages", 0);
            job.put("totalPages", Math.max(0, Json.numInt(ch.get("pages"), 0)));
            job.put("percent", 0);
            job.put("bytes", 0L);
            job.put("pageFiles", new ArrayList<>());
            job.put("error", "");
            job.put("createdAt", now + added);
            chapters.put(jobId, job);
            cancelledIds.remove(jobId);
            if (queuedOrActive.add(jobId)) {
                queue.offer(jobId);
            }
            added++;
        }

        if (added > 0) {
            queuePaused = false;
            persistRootIndex(vol.id());
            synchronized (this) { notifyAll(); }
            emitProgress(true);
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("added", added);
        res.put("skipped", skipped);
        res.put("storageId", vol.id());
        res.put("storageLabel", vol.label());
        res.put("summary", getStatusSummary());
        return res;
    }

    public Map<String, Object> control(Map<String, Object> body) {
        String action = Json.str(body, "action").trim().toLowerCase(Locale.ROOT);
        String id = Json.str(body, "id").trim();
        switch (action) {
            case "pause" -> {
                if (!id.isEmpty()) {
                    Map<String, Object> cm = chapters.get(id);
                    if (cm != null && ("queued".equals(Json.str(cm, "status")) || "downloading".equals(Json.str(cm, "status")) || "waiting_wifi".equals(Json.str(cm, "status")))) {
                        cm.put("status", "paused");
                        cancelledIds.add(id);
                        cancelJobFutures(id);
                        queuedOrActive.remove(id);
                        persistRootIndex(Json.str(cm, "storageId"));
                    }
                } else {
                    queuePaused = true;
                    for (Map<String, Object> cm : chapters.values()) {
                        String st = Json.str(cm, "status");
                        if ("queued".equals(st) || "waiting_wifi".equals(st)) {
                            cm.put("status", "paused");
                        }
                    }
                    persistAllIndexes();
                }
            }
            case "resume" -> {
                if (!id.isEmpty()) {
                    Map<String, Object> cm = chapters.get(id);
                    if (cm != null && !"completed".equals(Json.str(cm, "status"))) {
                        cancelledIds.remove(id);
                        cm.put("status", (wifiOnly && !isWifiConnected()) ? "waiting_wifi" : "queued");
                        cm.put("error", "");
                        if (queuedOrActive.add(id)) queue.offer(id);
                        queuePaused = false;
                        persistRootIndex(Json.str(cm, "storageId"));
                    }
                } else {
                    queuePaused = false;
                    for (Map<String, Object> cm : chapters.values()) {
                        String st = Json.str(cm, "status");
                        if ("paused".equals(st) || "waiting_wifi".equals(st) || "queued".equals(st)) {
                            String cid = Json.str(cm, "id");
                            cancelledIds.remove(cid);
                            cm.put("status", (wifiOnly && !isWifiConnected()) ? "waiting_wifi" : "queued");
                            if (queuedOrActive.add(cid)) queue.offer(cid);
                        }
                    }
                    persistAllIndexes();
                }
                synchronized (this) { notifyAll(); }
            }
            case "retry_failed" -> {
                for (Map<String, Object> cm : chapters.values()) {
                    if ("failed".equals(Json.str(cm, "status"))) {
                        String cid = Json.str(cm, "id");
                        cancelledIds.remove(cid);
                        cm.put("status", (wifiOnly && !isWifiConnected()) ? "waiting_wifi" : "queued");
                        cm.put("error", "");
                        if (queuedOrActive.add(cid)) queue.offer(cid);
                    }
                }
                queuePaused = false;
                persistAllIndexes();
                synchronized (this) { notifyAll(); }
            }
            case "cancel" -> {
                if (!id.isEmpty()) {
                    cancelledIds.add(id);
                    queuedOrActive.remove(id);
                    deleteChapterInternal(id);
                } else {
                    for (Map<String, Object> cm : new ArrayList<>(chapters.values())) {
                        String st = Json.str(cm, "status");
                        if (!"completed".equals(st)) {
                            String cid = Json.str(cm, "id");
                            cancelledIds.add(cid);
                            queuedOrActive.remove(cid);
                            deleteChapterInternal(cid);
                        }
                    }
                }
            }
            case "set_wifi_only" -> {
                this.wifiOnly = Json.boolVal(body.get("value"), false);
                saveSettings();
                for (Map<String, Object> cm : chapters.values()) {
                    String st = Json.str(cm, "status");
                    if (this.wifiOnly && !isWifiConnected() && "queued".equals(st)) {
                        cm.put("status", "waiting_wifi");
                    } else if ((!this.wifiOnly || isWifiConnected()) && "waiting_wifi".equals(st)) {
                        cm.put("status", "queued");
                        String cid = Json.str(cm, "id");
                        if (queuedOrActive.add(cid)) queue.offer(cid);
                    }
                }
                synchronized (this) { notifyAll(); }
            }
            case "set_storage" -> {
                String stId = Json.str(body, "value");
                if (!stId.isEmpty()) {
                    this.defaultStorageId = resolveVolume(stId).id();
                    saveSettings();
                }
            }
            default -> throw new IllegalArgumentException("Unknown download control action: " + action);
        }
        emitProgress(true);
        return getStatusSummary();
    }

    public boolean delete(String seriesKey, String chapterIdOrJobId) throws IOException {
        if (chapterIdOrJobId != null && !chapterIdOrJobId.isBlank()) {
            String targetJob = findJobId(chapterIdOrJobId);
            if (targetJob == null) return false;
            return deleteChapterInternal(targetJob);
        }
        if (seriesKey != null && !seriesKey.isBlank()) {
            boolean any = false;
            Set<String> touchedRoots = new HashSet<>();
            List<Path> dirsToDelete = new ArrayList<>();
            for (Map<String, Object> cm : new ArrayList<>(chapters.values())) {
                if (seriesKey.equals(Json.str(cm, "seriesKey"))) {
                    String cid = Json.str(cm, "id");
                    cancelledIds.add(cid);
                    cancelJobFutures(cid);
                    queuedOrActive.remove(cid);
                    touchedRoots.add(Json.str(cm, "storageId"));
                    chapters.remove(cid);
                    StorageVolume vol = findVolumeExact(Json.str(cm, "storageId"));
                    if (vol != null) {
                        dirsToDelete.add(vol.rootDir().resolve(Json.str(cm, "seriesSlug")).resolve(Json.str(cm, "chapterSlug")));
                    }
                    any = true;
                }
            }
            Map<String, Object> sm = seriesMeta.remove(seriesKey);
            if (sm != null) {
                String slug = Json.str(sm, "seriesSlug");
                for (StorageVolume v : storageProvider.getVolumes()) {
                    dirsToDelete.add(v.rootDir().resolve(slug));
                    touchedRoots.add(v.id());
                }
                any = true;
            }
            for (String rid : touchedRoots) persistRootIndex(rid);
            emitProgress(true);
            if (!dirsToDelete.isEmpty()) {
                cleanupExec.submit(() -> {
                    for (Path d : dirsToDelete) {
                        if (Files.isDirectory(d)) deleteTree(d);
                    }
                });
            }
            return any;
        }
        return false;
    }

    private String findJobId(String idOrChId) {
        if (chapters.containsKey(idOrChId)) return idOrChId;
        for (Map<String, Object> cm : chapters.values()) {
            if (idOrChId.equals(Json.str(cm, "chapterId"))) return Json.str(cm, "id");
        }
        return null;
    }

    private boolean deleteChapterInternal(String jobId) {
        cancelledIds.add(jobId);
        cancelJobFutures(jobId);
        queuedOrActive.remove(jobId);
        Map<String, Object> removed = chapters.remove(jobId);
        if (removed == null) return false;
        String storageId = Json.str(removed, "storageId");
        String seriesKey = Json.str(removed, "seriesKey");
        List<Path> dirsToDelete = new ArrayList<>();
        StorageVolume vol = findVolumeExact(storageId);
        if (vol != null) {
            dirsToDelete.add(vol.rootDir().resolve(Json.str(removed, "seriesSlug")).resolve(Json.str(removed, "chapterSlug")));
        }
        boolean hasSiblings = false;
        for (Map<String, Object> cm : chapters.values()) {
            if (seriesKey.equals(Json.str(cm, "seriesKey"))) {
                hasSiblings = true;
                break;
            }
        }
        if (!hasSiblings) {
            Map<String, Object> sm = seriesMeta.remove(seriesKey);
            if (sm != null && vol != null) {
                dirsToDelete.add(vol.rootDir().resolve(Json.str(sm, "seriesSlug")));
            }
        }
        persistRootIndex(storageId);
        emitProgress(true);
        if (!dirsToDelete.isEmpty()) {
            cleanupExec.submit(() -> {
                for (Path d : dirsToDelete) {
                    if (Files.isDirectory(d)) deleteTree(d);
                }
            });
        }
        return true;
    }

    private void deleteChapterFiles(Map<String, Object> cm) {
        StorageVolume vol = findVolumeExact(Json.str(cm, "storageId"));
        if (vol == null) return;
        Path dir = vol.rootDir().resolve(Json.str(cm, "seriesSlug")).resolve(Json.str(cm, "chapterSlug"));
        if (Files.isDirectory(dir)) deleteTree(dir);
    }

    public void handleFileRequest(MiniHttpServer.HttpContext ctx, String subPath) throws IOException {
        // Format: <storageId>/<seriesSlug>/<chapterSlugOrCover>/<filename>
        String[] parts = subPath.split("/");
        if (parts.length < 3 || parts.length > 4) {
            HttpSupport.sendJson(ctx, 404, Map.of("error", "Invalid comic download path"));
            return;
        }
        StorageVolume vol = findVolumeExact(parts[0]);
        if (vol == null) {
            HttpSupport.sendJson(ctx, 404, Map.of("error", "Storage volume unavailable"));
            return;
        }
        Path base = vol.rootDir().toAbsolutePath().normalize();
        Path target = base;
        for (int i = 1; i < parts.length; i++) {
            target = target.resolve(parts[i]);
        }
        target = target.normalize();
        if (!target.startsWith(base) || !Files.isRegularFile(target)) {
            HttpSupport.sendJson(ctx, 404, Map.of("error", "Offline page not found"));
            return;
        }
        HttpSupport.addCors(ctx);
        ctx.setHeader("Cache-Control", "public, max-age=86400");
        ctx.setHeader("Content-Type", HttpSupport.mimeType(target.getFileName().toString()));
        long len = Files.size(target);
        try (InputStream in = new BufferedInputStream(Files.newInputStream(target), 32768)) {
            ctx.sendStream(200, len, in);
        }
    }

    private void dispatchLoop() {
        while (running) {
            try {
                if (queuePaused || activeWorkers.get() >= MAX_CONCURRENT_CHAPTERS) {
                    synchronized (this) { wait(350L); }
                    continue;
                }
                if (wifiOnly && !isWifiConnected()) {
                    for (Map<String, Object> cm : chapters.values()) {
                        if ("queued".equals(Json.str(cm, "status"))) cm.put("status", "waiting_wifi");
                    }
                    synchronized (this) { wait(2000L); }
                    continue;
                }
                String jobId = queue.poll();
                if (jobId == null) {
                    // Check if any waiting_wifi items can now run
                    for (Map<String, Object> cm : chapters.values()) {
                        if ("waiting_wifi".equals(Json.str(cm, "status")) && (!wifiOnly || isWifiConnected())) {
                            String cid = Json.str(cm, "id");
                            cm.put("status", "queued");
                            if (queuedOrActive.add(cid)) queue.offer(cid);
                        }
                    }
                    if (queue.isEmpty()) {
                        synchronized (this) { wait(800L); }
                    }
                    continue;
                }
                Map<String, Object> job = chapters.get(jobId);
                if (job == null || cancelledIds.contains(jobId) || "completed".equals(Json.str(job, "status"))) {
                    queuedOrActive.remove(jobId);
                    continue;
                }
                if (queuePaused || "paused".equals(Json.str(job, "status"))) {
                    queuedOrActive.remove(jobId);
                    continue;
                }
                activeWorkers.incrementAndGet();
                chapterPool.submit(() -> {
                    try {
                        runChapterDownload(jobId, job);
                    } finally {
                        activeWorkers.decrementAndGet();
                        queuedOrActive.remove(jobId);
                        synchronized (this) { notifyAll(); }
                    }
                });
            } catch (InterruptedException ie) {
                break;
            } catch (Throwable ignored) {}
        }
    }

    private void runChapterDownload(String jobId, Map<String, Object> job) {
        String storageId = Json.str(job, "storageId");
        StorageVolume vol = findVolumeExact(storageId);
        if (vol == null) {
            job.put("status", "failed");
            job.put("error", "Target storage not mounted");
            return;
        }
        Path chDir = vol.rootDir().resolve(Json.str(job, "seriesSlug")).resolve(Json.str(job, "chapterSlug"));
        try {
            Files.createDirectories(chDir);
            job.put("status", "downloading");
            job.put("error", "");
            emitProgress(true);

            String chId = Json.str(job, "chapterId");
            String source = resolveSourceForChapter(chId, Json.str(job, "source"), "atsu");
            boolean dataSaver = Json.boolVal(job.get("dataSaver"), false);

            Map<String, Object> pagesRes = fetchPagesForSource(source, chId, dataSaver);
            List<Object> rawPages = Json.asList(pagesRes.get("pages"));
            if (rawPages.isEmpty()) {
                throw new IOException("Source returned 0 pages for Ch." + Json.str(job, "chapter"));
            }

            long startFree = vol.rootDir().toFile().getUsableSpace();
            if (startFree > 0 && startFree < MIN_FREE_BYTES) {
                throw new IOException("Storage full (< 5 MB left on " + vol.label() + ")");
            }
            final boolean checkLowSpace = startFree > 0 && startFree < LOW_FREE_CHECK_THRESHOLD;

            // Single directory scan upfront avoids 6 FUSE stat syscalls per page on removable SD cards
            Map<Integer, String> existingPages = listExistingPages(chDir);

            List<String> pageFiles = new ArrayList<>(Collections.nCopies(rawPages.size(), ""));
            job.put("totalPages", rawPages.size());
            AtomicInteger done = new AtomicInteger(0);
            AtomicLong bytes = new AtomicLong(0L);
            List<String> currentRawPages = new ArrayList<>(rawPages.size());
            for (Object rp : rawPages) currentRawPages.add(Json.str(rp));

            List<Integer> pending = new ArrayList<>(currentRawPages.size());
            for (int i = 0; i < currentRawPages.size(); i++) pending.add(i);

            String firstFailureMsg = null;
            for (int pass = 0; pass < 2 && !pending.isEmpty(); pass++) {
                if (pass == 1) {
                    if (cancelledIds.contains(jobId) || queuePaused || (wifiOnly && !isWifiConnected())) break;
                    try { Thread.sleep(250L); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); break; }
                }
                List<Integer> failedThisPass = Collections.synchronizedList(new ArrayList<>());
                java.util.concurrent.atomic.AtomicReference<String> passErr = new java.util.concurrent.atomic.AtomicReference<>(null);
                java.util.concurrent.atomic.AtomicBoolean tokenRefreshed = new java.util.concurrent.atomic.AtomicBoolean(false);
                ExecutorCompletionService<Void> ecs = new ExecutorCompletionService<>(pagePool);

                Set<Future<?>> chFuts = activeFutures.computeIfAbsent(jobId, k -> ConcurrentHashMap.newKeySet());
                int nextIdx = 0;
                int inFlight = 0;
                while (nextIdx < pending.size() || inFlight > 0) {
                    while (inFlight < PAGES_PER_CHAPTER && nextIdx < pending.size()) {
                        if (cancelledIds.contains(jobId) || queuePaused || (wifiOnly && !isWifiConnected())) {
                            nextIdx = pending.size();
                            break;
                        }
                        final int idx = pending.get(nextIdx++);
                        inFlight++;
                        Future<Void> pf = ecs.submit(() -> {
                            try {
                                if (cancelledIds.contains(jobId) || queuePaused || (wifiOnly && !isWifiConnected())) {
                                    return null;
                                }
                                String existingFn = existingPages.get(idx + 1);
                                if (existingFn != null) {
                                    long sz = Files.size(chDir.resolve(existingFn));
                                    if (sz >= 12L) {
                                        pageFiles.set(idx, existingFn);
                                        bytes.addAndGet(sz);
                                        int d = done.incrementAndGet();
                                        job.put("donePages", d);
                                        job.put("bytes", bytes.get());
                                        job.put("percent", Math.min(99, (d * 100) / currentRawPages.size()));
                                        return null;
                                    }
                                }
                                if (checkLowSpace && idx > 0 && idx % 50 == 0) {
                                    long free = vol.rootDir().toFile().getUsableSpace();
                                    if (free > 0 && free < MIN_FREE_BYTES) {
                                        throw new IOException("Storage full (< 5 MB left on " + vol.label() + ")");
                                    }
                                }

                                String pageRef = currentRawPages.get(idx);
                                DownloadedImage img = null;
                                HttpSupport.CachedAsset memCached = HttpSupport.getCachedAssetForRef(pageRef);
                                if (memCached != null && memCached.bytes() != null && memCached.bytes().length >= 12) {
                                    img = new DownloadedImage(memCached.bytes(), guessExt(pageRef, memCached.contentType(), memCached.bytes()));
                                }
                                if (img == null) {
                                    String[] targetInfo = resolvePageTarget(pageRef);
                                    if (!targetInfo[0].startsWith("http://") && !targetInfo[0].startsWith("https://")) {
                                        if (tokenRefreshed.compareAndSet(false, true)) {
                                            Map<String, Object> refreshed = fetchPagesForSource(source, chId, dataSaver);
                                            List<Object> rps = Json.asList(refreshed.get("pages"));
                                            if (rps.size() == currentRawPages.size()) {
                                                for (int r = 0; r < rps.size(); r++) {
                                                    currentRawPages.set(r, Json.str(rps.get(r)));
                                                }
                                                pageRef = currentRawPages.get(idx);
                                                targetInfo = resolvePageTarget(pageRef);
                                            }
                                        }
                                        if (!targetInfo[0].startsWith("http://") && !targetInfo[0].startsWith("https://")) {
                                            throw new IOException("Expired page proxy token on page " + (idx + 1));
                                        }
                                    }
                                    img = fetchImageWithRetry(targetInfo[0], targetInfo[1], targetInfo[2], 2);
                                }
                                String fileName = String.format(Locale.ROOT, "page_%04d.%s", idx + 1, img.ext());
                                Path finalPath = chDir.resolve(fileName);
                                Path tmpPath = chDir.resolve(fileName + ".tmp");
                                Files.write(tmpPath, img.bytes());
                                moveFileFast(storageId, tmpPath, finalPath);
                                pageFiles.set(idx, fileName);
                                existingPages.put(idx + 1, fileName);
                                bytes.addAndGet(img.bytes().length);
                                int d = done.incrementAndGet();
                                job.put("donePages", d);
                                job.put("bytes", bytes.get());
                                job.put("percent", Math.min(99, (d * 100) / currentRawPages.size()));
                                emitProgress(false);
                            } catch (Exception pageEx) {
                                failedThisPass.add(idx);
                                String pm = pageEx.getMessage() != null ? pageEx.getMessage() : pageEx.toString();
                                passErr.compareAndSet(null, "Page " + (idx + 1) + ": " + pm);
                            }
                            return null;
                        });
                        chFuts.add(pf);
                    }
                    if (inFlight > 0) {
                        Future<Void> finished = ecs.take();
                        inFlight--;
                        chFuts.remove(finished);
                        try {
                            if (!finished.isCancelled()) finished.get();
                        } catch (Exception ignored) {}
                    }
                }
                activeFutures.remove(jobId);
                pending = failedThisPass;
                if (passErr.get() != null) firstFailureMsg = passErr.get();
            }

            if (cancelledIds.contains(jobId) || queuePaused || (wifiOnly && !isWifiConnected())) {
                if (chapters.containsKey(jobId)) {
                    job.put("status", (wifiOnly && !isWifiConnected()) ? "waiting_wifi" : "paused");
                    persistRootIndex(storageId);
                }
                return;
            }

            List<String> finalFiles = new ArrayList<>();
            for (String fn : pageFiles) {
                if (fn != null && !fn.isEmpty()) finalFiles.add(fn);
            }
            if (finalFiles.size() != currentRawPages.size()) {
                job.put("donePages", finalFiles.size());
                job.put("bytes", bytes.get());
                throw new IOException("Incomplete chapter (" + finalFiles.size() + "/" + currentRawPages.size() + " pages)"
                    + (firstFailureMsg != null ? " — " + firstFailureMsg : ""));
            }

            job.put("pageFiles", finalFiles);
            job.put("donePages", finalFiles.size());
            job.put("bytes", bytes.get());
            job.put("percent", 100);
            job.put("status", "completed");
            job.put("completedAt", System.currentTimeMillis());
            persistRootIndex(storageId);
            emitProgress(true);
            maybeEmitSeriesCompleted(job);
        } catch (Exception e) {
            if (!chapters.containsKey(jobId)) return;
            if (cancelledIds.contains(jobId)) {
                job.put("status", "paused");
                persistRootIndex(storageId);
                emitProgress(true);
            } else {
                String msg = e.getCause() != null && e.getCause().getMessage() != null ? e.getCause().getMessage() : e.getMessage();
                String errText = msg != null ? msg : e.toString();
                job.put("status", "failed");
                job.put("error", errText);
                persistRootIndex(storageId);
                emitProgress(true);
                emitTerminal(job, "failed", errText);
            }
        }
    }

    private void saveLocalCover(StorageVolume vol, String seriesKey, String seriesSlug, String directUrl) {
        try {
            DownloadedImage img = fetchImageWithRetry(directUrl, "", "", 1);
            Path sDir = vol.rootDir().resolve(seriesSlug);
            Files.createDirectories(sDir);
            String fn = "cover." + img.ext();
            Files.write(sDir.resolve(fn), img.bytes());
            Map<String, Object> sm = seriesMeta.get(seriesKey);
            if (sm != null) {
                sm.put("localCoverUrl", "/api/manga-downloads/file/" + vol.id() + "/" + seriesSlug + "/" + fn);
                persistRootIndex(vol.id());
            }
        } catch (Exception ignored) {}
    }

    private record DownloadedImage(byte[] bytes, String ext) {}

    private static DownloadedImage fetchImageWithRetry(String url, String referer, String origin, int retries) throws IOException {
        IOException last = null;
        long[] backoffs = { 150L, 400L, 900L };
        for (int i = 0; i <= retries; i++) {
            HttpURLConnection conn = null;
            boolean closeOnError = false;
            long retryAfterMs = 0L;
            try {
                String ua = url.contains("atsu.moe") ? HttpSupport.APP_UA : HttpSupport.BROWSER_UA;
                conn = HttpSupport.openFollowingRedirects(url, "GET", ua, referer, origin, null, Duration.ofSeconds(10));
                int code = conn.getResponseCode();
                String ct = conn.getContentType();
                int cl = conn.getContentLength();
                if (code >= 400) {
                    closeOnError = true;
                    String errBody = "";
                    try (InputStream es = conn.getErrorStream()) {
                        if (es != null) {
                            byte[] eb = HttpSupport.readAll(es, 4096);
                            errBody = new String(eb, 0, Math.min(eb.length, 4096), StandardCharsets.UTF_8);
                        }
                    } catch (IOException ignored) {}
                    String fg = NetworkCompatManager.detectFortiGuardSignature(conn.getHeaderFields(), HttpSupport.hostOf(url), errBody, ct);
                    if (fg != null) throw new NonRetryableImageException(fg);
                    String cf = NetworkCompatManager.detectBotProtection(conn.getHeaderFields(), HttpSupport.hostOf(url), errBody, code);
                    if (cf != null) throw new NonRetryableImageException(cf);
                    if (code == 429 || code == 503) {
                        retryAfterMs = parseRetryAfterMs(conn.getHeaderField("Retry-After"));
                    }
                    if (code == 404 || code == 410 || (code == 403 && !url.contains("mangadex"))) {
                        throw new NonRetryableImageException("HTTP " + code + " fetching page");
                    }
                    throw new IOException("HTTP " + code + " fetching page");
                }
                byte[] data;
                try (InputStream in = conn.getInputStream()) {
                    data = in != null ? HttpSupport.readAll(in, cl) : new byte[0];
                }
                if (cl > 0 && data.length < cl) {
                    closeOnError = true;
                    throw new IOException("Truncated image response (" + data.length + "/" + cl + " bytes)");
                }
                if (data.length == 0) {
                    closeOnError = true;
                    throw new IOException("Empty image response (0 bytes)");
                }
                String ctLow = ct == null ? "" : ct.toLowerCase(Locale.ROOT);
                if (ctLow.contains("text/html") || ctLow.contains("application/xhtml")) {
                    closeOnError = true;
                    String sample = new String(data, 0, Math.min(data.length, 4096), StandardCharsets.UTF_8);
                    String fg = NetworkCompatManager.detectFortiGuardSignature(conn.getHeaderFields(), HttpSupport.hostOf(url), sample, ct);
                    if (fg != null) throw new NonRetryableImageException(fg);
                    String cf = NetworkCompatManager.detectBotProtection(conn.getHeaderFields(), HttpSupport.hostOf(url), sample, code);
                    if (cf != null) throw new NonRetryableImageException(cf);
                    throw new NonRetryableImageException("Unsupported format: received HTML instead of image");
                }
                boolean validMagic = HttpSupport.hasImageMagic(data, data.length);
                boolean validImgMime = ctLow.startsWith("image/");
                if (!validMagic && !(validImgMime && data.length >= 12)) {
                    closeOnError = true;
                    throw new IOException("Invalid image response (" + data.length + " bytes, " + (ctLow.isEmpty() ? "unknown type" : ctLow) + ")");
                }
                return new DownloadedImage(data, guessExt(url, ct, data));
            } catch (NonRetryableImageException nre) {
                closeOnError = true;
                throw nre;
            } catch (IOException e) {
                closeOnError = true;
                last = e;
                if (i < retries) {
                    long delay = retryAfterMs > 0L ? retryAfterMs : backoffs[Math.min(i, backoffs.length - 1)];
                    try { Thread.sleep(delay); } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw e;
                    }
                }
            } finally {
                if (closeOnError && conn != null) conn.disconnect();
            }
        }
        throw last != null ? last : new IOException("Failed to fetch image");
    }

    private static final class NonRetryableImageException extends IOException {
        NonRetryableImageException(String msg) { super(msg); }
    }

    private static long parseRetryAfterMs(String header) {
        if (header == null || header.isBlank()) return 0L;
        try {
            long sec = Long.parseLong(header.trim());
            return Math.min(4000L, Math.max(250L, sec * 1000L));
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    private static String[] resolvePageTarget(String pageRef) {
        if (pageRef.startsWith("/api/proxy/asset?t=")) {
            String tok = pageRef.substring("/api/proxy/asset?t=".length());
            int amp = tok.indexOf('&');
            if (amp >= 0) tok = tok.substring(0, amp);
            HttpSupport.ProxyTarget pt = HttpSupport.resolveToken(tok);
            if (pt != null && !pt.url().isBlank()) {
                return new String[]{ pt.url(), pt.referer(), pt.origin() };
            }
        }
        if (pageRef.startsWith("/api/manga/image?url=")) {
            String encoded = pageRef.substring("/api/manga/image?url=".length());
            int amp = encoded.indexOf('&');
            if (amp >= 0) encoded = encoded.substring(0, amp);
            return new String[]{ HttpSupport.urlDecode(encoded), "", "" };
        }
        return new String[]{ pageRef, "", "" };
    }

    private static String resolveDirectCoverUrl(String coverUrl) {
        if (coverUrl == null || coverUrl.isBlank()) return "";
        if (coverUrl.startsWith("http://") || coverUrl.startsWith("https://")) return coverUrl;
        String[] resolved = resolvePageTarget(coverUrl);
        return resolved[0].startsWith("http") ? resolved[0] : "";
    }

    private void moveFileFast(String storageId, Path tmpPath, Path finalPath) throws IOException {
        boolean tryAtomic = atomicMoveSupported.getOrDefault(storageId, true);
        if (tryAtomic) {
            try {
                Files.move(tmpPath, finalPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                return;
            } catch (AtomicMoveNotSupportedException | UnsupportedOperationException unsupported) {
                atomicMoveSupported.put(storageId, false);
            } catch (IOException ignored) {
                // Fall back to regular replace without permanently disabling atomic move
            }
        }
        Files.move(tmpPath, finalPath, StandardCopyOption.REPLACE_EXISTING);
    }

    private static Map<Integer, String> listExistingPages(Path chDir) {
        Map<Integer, String> map = new ConcurrentHashMap<>();
        try (var stream = Files.list(chDir)) {
            stream.forEach(p -> {
                String fn = p.getFileName().toString();
                if (!fn.startsWith("page_") || fn.endsWith(".tmp")) return;
                int dot = fn.indexOf('.');
                if (dot <= 5) return;
                try {
                    int idx = Integer.parseInt(fn.substring(5, dot));
                    map.putIfAbsent(idx, fn);
                } catch (NumberFormatException ignored) {}
            });
        } catch (IOException ignored) {}
        return map;
    }

    private static String guessExt(String url, String ct, byte[] data) {
        if (ct != null) {
            String c = ct.toLowerCase(Locale.ROOT);
            if (c.contains("webp")) return "webp";
            if (c.contains("avif")) return "avif";
            if (c.contains("png")) return "png";
            if (c.contains("gif")) return "gif";
            if (c.contains("jpeg") || c.contains("jpg")) return "jpg";
        }
        if (data != null && data.length >= 12) {
            if (data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                    && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') return "webp";
            if (data[4] == 'f' && data[5] == 't' && data[6] == 'y' && data[7] == 'p') return "avif";
            if ((data[0] & 0xFF) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G') return "png";
            if (data[0] == 'G' && data[1] == 'I' && data[2] == 'F') return "gif";
        }
        String lower = url.toLowerCase(Locale.ROOT);
        int q = lower.indexOf('?');
        if (q >= 0) lower = lower.substring(0, q);
        if (lower.endsWith(".webp")) return "webp";
        if (lower.endsWith(".avif")) return "avif";
        if (lower.endsWith(".png")) return "png";
        if (lower.endsWith(".gif")) return "gif";
        return "jpg";
    }

    private long computeRootComicBytes(String storageId) {
        long sum = 0L;
        for (Map<String, Object> cm : chapters.values()) {
            if (storageId.equals(Json.str(cm, "storageId"))) {
                sum += Json.numLong(cm.get("bytes"), 0L);
            }
        }
        return sum;
    }

    private static void deleteTree(Path dir) {
        if (!Files.exists(dir)) return;
        try (var walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try { Files.deleteIfExists(p); } catch (IOException ignored) {}
            });
        } catch (IOException ignored) {}
    }

    private static String sanitizeSlug(String raw) {
        String s = SAFE_SLUG.matcher(raw == null ? "" : raw.toLowerCase(Locale.ROOT)).replaceAll("_");
        s = s.replaceAll("^_+|_+$", "");
        return s.isEmpty() ? "item" : s;
    }

    private static String shortTag(String raw) {
        int h = (raw == null ? "" : raw).hashCode() & 0x7fffffff;
        return Integer.toString(h, 36);
    }

    private String resolveSourceForChapter(String chId, String explicit, String fallback) {
        if (chId != null) {
            if (chId.startsWith("fc:")) return "flamecomics";
            if (chId.startsWith("mk:")) return "mangakatana";
            if (chId.startsWith("at:")) return "atsu";
            if (chId.startsWith("mg:")) return "mgeko";
            if (chId.startsWith("wc:")) return "weebcentral";
            if (chId.startsWith("mp:")) return "mangapill";
        }
        if (explicit != null && !explicit.trim().isEmpty()) {
            return explicit.trim().toLowerCase(Locale.ROOT);
        }
        return fallback == null || fallback.isEmpty() ? "mangadex" : fallback;
    }

    private Map<String, Object> fetchPagesForSource(String source, String chId, boolean dataSaver)
            throws IOException, InterruptedException {
        String s = resolveSourceForChapter(chId, source, "atsu");
        return switch (s) {
            case "flamecomics" -> {
                if (flameComics == null) throw new IOException("FlameComics source unavailable");
                yield flameComics.pages(chId);
            }
            case "mangakatana" -> {
                if (mangaKatana == null) throw new IOException("MangaKatana source unavailable");
                yield mangaKatana.pages(chId);
            }
            case "weebcentral" -> weebCentral.pages(chId);
            case "mangapill" -> mangaPill.pages(chId);
            case "mgeko" -> {
                if (mgeko == null) throw new IOException("Mgeko source unavailable");
                yield mgeko.pages(chId);
            }
            case "mangadex" -> mangaDex.pages(chId, dataSaver);
            default -> atsu.pages(chId);
        };
    }

    private static double parseChNum(String ch) {
        try { return Double.parseDouble(ch); }
        catch (Exception e) { return 0.0; }
    }

    public void shutdown() {
        running = false;
        queuePaused = true;
        synchronized (this) { notifyAll(); }
        chapterPool.shutdownNow();
        pagePool.shutdownNow();
    }
}
