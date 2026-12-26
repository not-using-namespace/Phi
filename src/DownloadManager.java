import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Downloads anime episodes (HLS playlists + segments + VTT subtitles, or direct MP4)
 * to data/downloads/<id>/ for offline playback in the browser.
 */
public final class DownloadManager {
    private static final Pattern URI_ATTR = Pattern.compile("URI=\"([^\"]+)\"");
    private static final Pattern STREAM_INF_RES = Pattern.compile("RESOLUTION\\s*=\\s*(\\d+)x(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern EXT_X_AUDIO_URI = Pattern.compile("^#EXT-X-MEDIA:.*TYPE=AUDIO.*URI=\"([^\"]+)\"");
    private static final int MAX_CONCURRENT_EPISODES = 3;
    private static final int HLS_WORKERS_SOLO = 10;
    private static final int HLS_WORKERS_PARALLEL = 6;
    private static final int MAX_PER_HOST_CONCURRENCY = 6;
    private static final int MP4_RANGE_WORKERS = 6;
    private static final long MP4_RANGE_THRESHOLD = 2L * 1024L * 1024L;

    private final Path downloadsRoot;
    private final Path indexFile;
    private final Map<String, Map<String, Object>> jobs = new ConcurrentHashMap<>();
    private final Map<String, Semaphore> hostSemaphores = new ConcurrentHashMap<>();
    private final Map<String, Long> hostCooldownUntil = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newFixedThreadPool(MAX_CONCURRENT_EPISODES);
    private final AtomicInteger activeEpisodes = new AtomicInteger(0);

    public DownloadManager(Path projectRoot) throws IOException {
        this.downloadsRoot = projectRoot.resolve("data").resolve("downloads");
        Files.createDirectories(downloadsRoot);
        this.indexFile = downloadsRoot.resolve("index.json");
        loadIndex();
    }

    private synchronized void loadIndex() {
        if (!Files.exists(indexFile)) return;
        try {
            List<Object> arr = Json.asList(Json.parse(HttpSupport.readUtf8(indexFile)));
            for (Object obj : arr) {
                Map<String, Object> item = new LinkedHashMap<>(Json.asMap(obj));
                String id = Json.str(item, "id");
                if (!id.isEmpty()) {
                    if ("downloading".equals(Json.str(item, "status"))) {
                        item.put("status", "failed");
                        item.put("error", "Interrupted before completion");
                    }
                    jobs.put(id, item);
                }
            }
        } catch (Exception ignored) {}
    }

    private synchronized void persistIndex() {
        try {
            List<Map<String, Object>> list = listDownloads();
            HttpSupport.writeUtf8(indexFile, Json.stringify(list));
        } catch (IOException ignored) {}
    }

    public List<Map<String, Object>> listDownloads() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> j : jobs.values()) {
            list.add(new LinkedHashMap<>(j));
        }
        list.sort((a, b) -> Long.compare(
            ((Number) b.getOrDefault("createdAt", 0L)).longValue(),
            ((Number) a.getOrDefault("createdAt", 0L)).longValue()
        ));
        return list;
    }

    public Map<String, Object> startDownload(Map<String, Object> req) {
        String miruroId = Json.str(req, "miruroId");
        String anilistId = Json.str(req, "anilistId");
        String title = Json.str(req, "title");
        String episode = Json.str(req, "episode");
        String mode = Json.str(req, "mode");
        String quality = Json.str(req, "quality");
        String coverUrl = Json.str(req, "coverUrl");
        String directUrl = Json.str(req, "directUrl");
        String audioUrl = Json.str(req, "audioUrl");
        String format = Json.str(req, "format");
        String referer = Json.str(req, "referer");
        String origin = Json.str(req, "origin");
        String subUrl = Json.str(req, "subUrl");

        if (directUrl.isEmpty() || title.isEmpty()) {
            throw new IllegalArgumentException("Missing stream directUrl or title");
        }

        String id = sanitizeId(title + "_ep" + episode + "_" + mode);
        Map<String, Object> existing = jobs.get(id);
        if (existing != null && "downloading".equals(Json.str(existing, "status"))) {
            return existing;
        }

        Map<String, Object> job = new ConcurrentHashMap<>();
        job.put("id", id);
        job.put("miruroId", miruroId);
        job.put("anilistId", anilistId);
        job.put("title", title);
        job.put("episode", episode);
        job.put("mode", mode.isEmpty() ? "sub" : mode);
        job.put("quality", quality.isEmpty() ? "best" : quality);
        job.put("coverUrl", coverUrl);
        job.put("format", format.isEmpty() ? "hls" : format);
        job.put("status", "downloading");
        job.put("percent", 0);
        job.put("doneSegments", 0);
        job.put("totalSegments", 0);
        job.put("bytes", 0L);
        job.put("speedBps", 0L);
        job.put("etaSec", -1);
        job.put("createdAt", System.currentTimeMillis());
        job.put("localUrl", "");
        job.put("localSubUrl", "");
        job.put("directUrl", directUrl);
        job.put("audioUrl", audioUrl);
        job.put("referer", referer);
        job.put("origin", origin);
        job.put("subUrl", subUrl);
        job.put("error", "");

        jobs.put(id, job);
        persistIndex();

        executor.submit(() -> runDownloadJob(id, job, directUrl, audioUrl, format, referer, origin, subUrl, Json.str(req, "mode")));
        return new LinkedHashMap<>(job);
    }

    public Map<String, Object> resumeDownload(String rawId) {
        String id = sanitizeId(rawId);
        Map<String, Object> job = jobs.get(id);
        if (job == null) {
            throw new IllegalArgumentException("Download job not found");
        }
        if ("downloading".equals(Json.str(job, "status"))) {
            return new LinkedHashMap<>(job);
        }
        String directUrl = Json.str(job, "directUrl");
        if (directUrl.isEmpty()) {
            throw new IllegalArgumentException("No saved source URL to resume; please delete and re-download");
        }
        String audioUrl = Json.str(job, "audioUrl");
        String format = Json.str(job, "format");
        String referer = Json.str(job, "referer");
        String origin = Json.str(job, "origin");
        String subUrl = Json.str(job, "subUrl");
        String mode = Json.str(job, "mode");
        job.put("status", "downloading");
        job.put("error", "");
        job.put("speedBps", 0L);
        job.put("etaSec", -1);
        persistIndex();
        executor.submit(() -> runDownloadJob(id, job, directUrl, audioUrl, format, referer, origin, subUrl, mode));
        return new LinkedHashMap<>(job);
    }

    private void runDownloadJob(
            String id,
            Map<String, Object> job,
            String directUrl,
            String suppliedAudioUrl,
            String format,
            String referer,
            String origin,
            String subUrl,
            String mode
    ) {
        Path dir = downloadsRoot.resolve(id);
        try {
            Files.createDirectories(dir);

            if (!subUrl.isEmpty()) {
                try {
                    String rawVtt = new String(fetchBytes(subUrl, referer, origin), StandardCharsets.UTF_8);
                    HttpSupport.writeUtf8(dir.resolve("sub.vtt"), HttpSupport.normalizeVttPositions(rawVtt));
                    job.put("localSubUrl", "/api/downloads/file/" + id + "/sub.vtt");
                } catch (Exception ignored) {}
            }

            boolean isHls = "hls".equalsIgnoreCase(format) || directUrl.contains(".m3u8");
            if (!isHls) {
                downloadMp4Accelerated(directUrl, referer, origin, dir, job);
                job.put("format", "mp4");
                job.put("localUrl", "/api/downloads/file/" + id + "/video.mp4");
                job.put("speedBps", 0L);
                job.put("etaSec", 0);
                job.put("status", "completed");
                persistIndex();
                return;
            }

            // If master playlist, resolve the requested quality variant (not blindly 1080p!) AND any separate AUDIO track.
            // If downloading a fixed child variant playlist, also honor suppliedAudioUrl so downloads never lose audio!
            String mediaPlaylistUrl = directUrl;
            String rawPlaylist = HttpSupport.httpGetText(mediaPlaylistUrl, HttpSupport.BROWSER_UA, referer, origin, Duration.ofSeconds(15));
            String audioPlaylistUrl = suppliedAudioUrl != null ? suppliedAudioUrl.trim() : "";
            String wantedQ = Json.str(job, "quality");
            if (rawPlaylist.contains("#EXT-X-STREAM-INF:")) {
                String fromMaster = pickPreferredAudioUrl(rawPlaylist, mediaPlaylistUrl, mode);
                if (!fromMaster.isEmpty()) audioPlaylistUrl = fromMaster;
                String picked = pickVariantUrlForQuality(rawPlaylist, mediaPlaylistUrl, wantedQ);
                if (!picked.isEmpty()) {
                    mediaPlaylistUrl = picked;
                    rawPlaylist = HttpSupport.httpGetText(mediaPlaylistUrl, HttpSupport.BROWSER_UA, referer, origin, Duration.ofSeconds(15));
                }
            }

            List<DownloadTask> tasks = new ArrayList<>();
            String localVideoPl = collectMediaTasks(rawPlaylist, mediaPlaylistUrl, dir, "seg_", "vasset_", tasks);
            String localAudioPl = "";
            if (!audioPlaylistUrl.isEmpty()) {
                String audioRaw = HttpSupport.httpGetText(audioPlaylistUrl, HttpSupport.BROWSER_UA, referer, origin, Duration.ofSeconds(15));
                localAudioPl = collectMediaTasks(audioRaw, audioPlaylistUrl, dir, "aseg_", "aasset_", tasks);
            }

            if (tasks.isEmpty()) {
                throw new IOException("No media segments found in HLS playlist");
            }

            job.put("totalSegments", tasks.size());
            int epWorkers = activeEpisodes.incrementAndGet() <= 1 ? HLS_WORKERS_SOLO : HLS_WORKERS_PARALLEL;
            ExecutorService jobPool = Executors.newFixedThreadPool(epWorkers);
            AtomicInteger done = new AtomicInteger(0);
            AtomicLong totalBytes = new AtomicLong(0);
            AtomicLong recentBytes = new AtomicLong(0);
            AtomicLong speedWindowStart = new AtomicLong(System.currentTimeMillis());

            List<Future<?>> futures = new ArrayList<>(tasks.size());
            try {
                for (DownloadTask t : tasks) {
                    futures.add(jobPool.submit(() -> {
                        // Resume support: skip complete non-empty segments already persisted on disk
                        try {
                            if (Files.isRegularFile(t.dest())) {
                                long existingSize = Files.size(t.dest());
                                if (existingSize >= 64L) {
                                    long b = totalBytes.addAndGet(existingSize);
                                    int d = done.incrementAndGet();
                                    job.put("doneSegments", d);
                                    job.put("bytes", b);
                                    job.put("percent", Math.min(99, (d * 100) / tasks.size()));
                                    return null;
                                }
                            }
                        } catch (IOException ignored) {}

                        byte[] data = fetchVerifiedWithBackoff(t.url(), referer, origin, 6);
                        writeAtomically(t.dest(), data);
                        long b = totalBytes.addAndGet(data.length);
                        recentBytes.addAndGet(data.length);
                        int d = done.incrementAndGet();
                        job.put("doneSegments", d);
                        job.put("bytes", b);
                        job.put("percent", Math.min(99, (d * 100) / tasks.size()));
                        long now = System.currentTimeMillis();
                        long elapsed = now - speedWindowStart.get();
                        if (elapsed >= 600L) {
                            long rb = recentBytes.getAndSet(0L);
                            speedWindowStart.set(now);
                            long bps = (rb * 1000L) / Math.max(1L, elapsed);
                            job.put("speedBps", bps);
                            int remSegs = Math.max(0, tasks.size() - d);
                            long avgSeg = d > 0 ? (b / d) : 0L;
                            job.put("etaSec", (bps > 0 && avgSeg > 0) ? (int) Math.min(36000, (remSegs * avgSeg) / bps) : -1);
                        }
                        return null;
                    }));
                }

                for (Future<?> f : futures) {
                    f.get();
                }
            } catch (Exception segErr) {
                for (Future<?> f : futures) f.cancel(true);
                throw segErr;
            } finally {
                activeEpisodes.decrementAndGet();
                jobPool.shutdownNow();
            }

            if (!localAudioPl.isEmpty()) {
                HttpSupport.writeUtf8(dir.resolve("video.m3u8"), localVideoPl);
                HttpSupport.writeUtf8(dir.resolve("audio.m3u8"), localAudioPl);
                String langTag = "dub".equalsIgnoreCase(mode) ? "eng" : "jpn";
                String nameTag = "dub".equalsIgnoreCase(mode) ? "English" : "Japanese";
                String masterOut = "#EXTM3U\n"
                    + "#EXT-X-VERSION:4\n"
                    + "#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"audio\",LANGUAGE=\"" + langTag + "\",NAME=\"" + nameTag + "\",DEFAULT=YES,AUTOSELECT=YES,URI=\"audio.m3u8\"\n"
                    + "#EXT-X-STREAM-INF:BANDWIDTH=3000000,AUDIO=\"audio\"\n"
                    + "video.m3u8\n";
                HttpSupport.writeUtf8(dir.resolve("playlist.m3u8"), masterOut);
            } else {
                HttpSupport.writeUtf8(dir.resolve("playlist.m3u8"), localVideoPl);
            }
            job.put("format", "hls");
            job.put("localUrl", "/api/downloads/file/" + id + "/playlist.m3u8");
            job.put("speedBps", 0L);
            job.put("etaSec", 0);
            job.put("percent", 100);
            job.put("status", "completed");
            persistIndex();
        } catch (Exception e) {
            job.put("status", "failed");
            job.put("error", e.getMessage() != null ? e.getMessage() : e.toString());
            persistIndex();
        }
    }

    private static String collectMediaTasks(
            String rawPlaylist,
            String baseUrl,
            Path dir,
            String segPrefix,
            String assetPrefix,
            List<DownloadTask> tasks
    ) {
        URI base = URI.create(baseUrl);
        String[] lines = rawPlaylist.replace("\r\n", "\n").split("\n", -1);
        StringBuilder out = new StringBuilder(rawPlaylist.length());
        int segIdx = 0;
        int assetIdx = 0;
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                out.append('\n');
                continue;
            }
            if (trimmed.startsWith("#")) {
                if (trimmed.contains("URI=\"")) {
                    Matcher m = URI_ATTR.matcher(trimmed);
                    StringBuilder sb = new StringBuilder();
                    while (m.find()) {
                        String abs = HttpSupport.resolveAbsoluteUrl(base, m.group(1));
                        String localName = assetPrefix + (assetIdx++) + ".bin";
                        tasks.add(new DownloadTask(abs, dir.resolve(localName)));
                        m.appendReplacement(sb, Matcher.quoteReplacement("URI=\"" + localName + "\""));
                    }
                    m.appendTail(sb);
                    out.append(sb).append('\n');
                } else {
                    out.append(line).append('\n');
                }
            } else {
                String abs = HttpSupport.resolveAbsoluteUrl(base, trimmed);
                String localName = String.format("%s%05d.ts", segPrefix, segIdx++);
                tasks.add(new DownloadTask(abs, dir.resolve(localName)));
                out.append(localName).append('\n');
            }
        }
        return out.toString();
    }

    private static String pickPreferredAudioUrl(String master, String masterUrl, String mode) {
        URI base = URI.create(masterUrl);
        String fallback = "";
        boolean wantDub = "dub".equalsIgnoreCase(mode);
        for (String line : master.replace("\r\n", "\n").split("\n")) {
            String l = line.trim();
            Matcher m = EXT_X_AUDIO_URI.matcher(l);
            if (!m.find()) continue;
            String abs = HttpSupport.resolveAbsoluteUrl(base, m.group(1));
            if (fallback.isEmpty()) fallback = abs;
            String lower = l.toLowerCase(Locale.ROOT);
            if (wantDub && (lower.contains("eng") || lower.contains("english"))) return abs;
            if (!wantDub && (lower.contains("jpn") || lower.contains("japanese") || lower.contains("default=yes"))) return abs;
        }
        return fallback;
    }

    public boolean deleteDownload(String id) throws IOException {
        String clean = sanitizeId(id);
        Map<String, Object> removed = jobs.remove(clean);
        Path dir = downloadsRoot.resolve(clean);
        if (Files.isDirectory(dir)) {
            try (var walk = Files.walk(dir)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                    try { Files.deleteIfExists(p); } catch (IOException ignored) {}
                });
            }
        }
        persistIndex();
        return removed != null;
    }

    public void handleFileRequest(MiniHttpServer.HttpContext ctx, String subPath) throws IOException {
        // subPath format: <id>/<filename>
        int slash = subPath.indexOf('/');
        if (slash <= 0 || slash >= subPath.length() - 1) {
            HttpSupport.sendJson(ctx, 404, Map.of("error", "Invalid download path"));
            return;
        }
        String id = subPath.substring(0, slash);
        String file = subPath.substring(slash + 1);
        Path target = downloadsRoot.resolve(id).resolve(file).normalize();
        if (!target.startsWith(downloadsRoot) || !Files.isRegularFile(target)) {
            HttpSupport.sendJson(ctx, 404, Map.of("error", "Downloaded file not found"));
            return;
        }
        String ct = file.endsWith(".m3u8")
            ? "application/vnd.apple.mpegurl; charset=utf-8"
            : (file.endsWith(".ts") ? "video/mp2t" : HttpSupport.mimeType(file));
        HttpSupport.addCors(ctx);
        ctx.setHeader("Cache-Control", "no-store");
        ctx.setHeader("Accept-Ranges", "bytes");
        ctx.setHeader("Content-Type", ct);

        long totalLen = Files.size(target);
        String rangeHeader = ctx.header("range");
        long start = 0L;
        long end = totalLen - 1L;
        boolean isPartial = false;

        if (rangeHeader != null && rangeHeader.startsWith("bytes=") && totalLen > 0) {
            String spec = rangeHeader.substring("bytes=".length()).trim();
            int comma = spec.indexOf(',');
            if (comma >= 0) spec = spec.substring(0, comma);
            int dash = spec.indexOf('-');
            if (dash >= 0) {
                try {
                    String sPart = spec.substring(0, dash).trim();
                    String ePart = spec.substring(dash + 1).trim();
                    if (!sPart.isEmpty()) {
                        start = Math.max(0L, Long.parseLong(sPart));
                        end = ePart.isEmpty() ? (totalLen - 1L) : Math.min(totalLen - 1L, Long.parseLong(ePart));
                    } else if (!ePart.isEmpty()) {
                        long suffix = Long.parseLong(ePart);
                        start = Math.max(0L, totalLen - suffix);
                        end = totalLen - 1L;
                    }
                    if (start <= end && start < totalLen) {
                        isPartial = true;
                    }
                } catch (NumberFormatException ignored) {}
            }
        }

        if (isPartial) {
            long contentLen = (end - start) + 1L;
            ctx.setHeader("Content-Range", "bytes " + start + "-" + end + "/" + totalLen);
            try (RandomAccessFile raf = new RandomAccessFile(target.toFile(), "r")) {
                raf.seek(start);
                InputStream bounded = new InputStream() {
                    long remaining = contentLen;
                    @Override public int read() throws IOException {
                        if (remaining <= 0) return -1;
                        int b = raf.read();
                        if (b >= 0) remaining--;
                        return b;
                    }
                    @Override public int read(byte[] b, int off, int len) throws IOException {
                        if (remaining <= 0) return -1;
                        int n = raf.read(b, off, (int) Math.min(len, remaining));
                        if (n > 0) remaining -= n;
                        return n;
                    }
                };
                ctx.sendStream(206, contentLen, bounded);
            }
            return;
        }

        try (InputStream in = new BufferedInputStream(Files.newInputStream(target), 32768)) {
            ctx.sendStream(200, totalLen, in);
        }
    }

    private void downloadMp4Accelerated(
            String directUrl, String referer, String origin, Path dir, Map<String, Object> job
    ) throws Exception {
        Path finalFile = dir.resolve("video.mp4");
        Path partFile = dir.resolve("video.mp4.part");
        long[] rangeInfo = HttpSupport.probeRangeSupport(directUrl, HttpSupport.BROWSER_UA, referer, origin, Duration.ofSeconds(6));
        boolean supportsRange = rangeInfo[0] == 1L;
        long totalLen = rangeInfo[1];
        AtomicLong downloaded = new AtomicLong(0L);
        long startAt = System.currentTimeMillis();

        if (supportsRange && totalLen >= MP4_RANGE_THRESHOLD) {
            int chunks = MP4_RANGE_WORKERS;
            long chunkSize = (totalLen + chunks - 1L) / chunks;
            job.put("totalSegments", chunks);
            AtomicInteger doneChunks = new AtomicInteger(0);
            ExecutorService mp4Pool = Executors.newFixedThreadPool(chunks);
            try (RandomAccessFile raf = new RandomAccessFile(partFile.toFile(), "rw")) {
                raf.setLength(totalLen);
                ScheduledExecutorService ticker = Executors.newSingleThreadScheduledExecutor();
                ticker.scheduleAtFixedRate(() -> {
                    long b = downloaded.get();
                    long elapsed = Math.max(1L, System.currentTimeMillis() - startAt);
                    long bps = (b * 1000L) / elapsed;
                    job.put("bytes", b);
                    job.put("speedBps", bps);
                    job.put("percent", Math.min(99, (int) ((b * 100L) / totalLen)));
                    job.put("etaSec", bps > 0 ? (int) Math.min(36000, Math.max(0L, totalLen - b) / bps) : -1);
                }, 400, 500, TimeUnit.MILLISECONDS);
                List<Future<?>> futs = new ArrayList<>(chunks);
                try {
                    for (int c = 0; c < chunks; c++) {
                        final long s = c * chunkSize;
                        final long e = Math.min(totalLen - 1L, s + chunkSize - 1L);
                        if (s > e) break;
                        futs.add(mp4Pool.submit(() -> {
                            IOException last = null;
                            for (int att = 0; att < 3; att++) {
                                try {
                                    HttpSupport.httpGetRangeToFile(directUrl, HttpSupport.BROWSER_UA, referer, origin, s, e, raf, Duration.ofSeconds(40), downloaded);
                                    job.put("doneSegments", doneChunks.incrementAndGet());
                                    return null;
                                } catch (IOException ex) {
                                    last = ex;
                                    Thread.sleep(300L * (att + 1));
                                }
                            }
                            throw last;
                        }));
                    }
                    for (Future<?> f : futs) f.get();
                } catch (Exception ex) {
                    for (Future<?> f : futs) f.cancel(true);
                    throw ex;
                } finally {
                    ticker.shutdownNow();
                    mp4Pool.shutdownNow();
                }
            }
            moveAtomically(partFile, finalFile);
            job.put("bytes", totalLen);
            job.put("percent", 100);
            return;
        }

        // Single-stream fallback written straight to disk (zero full-file RAM buffer)
        job.put("totalSegments", 1);
        try (RandomAccessFile raf = new RandomAccessFile(partFile.toFile(), "rw")) {
            raf.setLength(0L);
            long written = HttpSupport.httpGetRangeToFile(directUrl, HttpSupport.BROWSER_UA, referer, origin, -1L, -1L, raf, Duration.ofSeconds(60), downloaded);
            moveAtomically(partFile, finalFile);
            job.put("doneSegments", 1);
            job.put("bytes", written);
            job.put("percent", 100);
        }
    }

    private static void writeAtomically(Path dest, byte[] data) throws IOException {
        Path tmp = dest.resolveSibling(dest.getFileName().toString() + ".part");
        Files.write(tmp, data);
        moveAtomically(tmp, dest);
    }

    private static void moveAtomically(Path src, Path dst) throws IOException {
        try {
            Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String pickVariantUrlForQuality(String master, String masterUrl, String qualityPref) {
        URI base = URI.create(masterUrl);
        String[] lines = master.replace("\r\n", "\n").split("\n");
        int wantH = 0;
        if (qualityPref != null) {
            Matcher qm = Pattern.compile("(\\d{3,4})").matcher(qualityPref);
            if (qm.find()) wantH = Integer.parseInt(qm.group(1));
        }
        int bestH = -1;
        String bestUrl = "";
        int fallback720H = -1;
        String fallback720Url = "";
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i].trim();
            if (l.startsWith("#EXT-X-STREAM-INF:")) {
                String next = "";
                int j = i + 1;
                while (j < lines.length) {
                    String cand = lines[j].trim();
                    if (cand.startsWith("#EXT-X-STREAM-INF:")) break;
                    if (!cand.isEmpty() && !cand.startsWith("#")) {
                        next = cand;
                        break;
                    }
                    j++;
                }
                if (next.isEmpty()) continue;
                i = j;
                int h = 0;
                Matcher m = STREAM_INF_RES.matcher(l);
                if (m.find()) h = Integer.parseInt(m.group(2));
                String abs = HttpSupport.resolveAbsoluteUrl(base, next);
                if (wantH > 0 && Math.abs(h - wantH) <= 40) return abs;
                if (h > 0 && h <= 720 && h > fallback720H) {
                    fallback720H = h;
                    fallback720Url = abs;
                }
                if (h > bestH) {
                    bestH = h;
                    bestUrl = abs;
                }
            }
        }
        return !fallback720Url.isEmpty() ? fallback720Url : bestUrl;
    }

    private Semaphore hostGate(String url) {
        String host = HttpSupport.hostOf(url);
        if (host.isEmpty()) host = "default";
        return hostSemaphores.computeIfAbsent(host, k -> new Semaphore(MAX_PER_HOST_CONCURRENCY));
    }

    private void awaitHostCooldown(String host) throws InterruptedException {
        if (host.isEmpty()) return;
        Long until = hostCooldownUntil.get(host);
        if (until == null) return;
        long waitMs = until - System.currentTimeMillis();
        if (waitMs > 0) {
            Thread.sleep(Math.min(waitMs, 15_000L));
        }
    }

    private byte[] fetchVerifiedWithBackoff(String url, String referer, String origin, int retries)
            throws IOException, InterruptedException {
        String host = HttpSupport.hostOf(url);
        Semaphore gate = hostGate(url);
        IOException last = null;
        for (int i = 0; i <= retries; i++) {
            awaitHostCooldown(host);
            gate.acquire();
            try {
                return HttpSupport.httpGetBytesVerified(url, HttpSupport.BROWSER_UA, referer, origin, Duration.ofSeconds(25));
            } catch (IOException e) {
                last = e;
                String msg = e.getMessage() == null ? "" : e.getMessage();
                boolean rateLimited = msg.contains("HTTP 429") || msg.contains("HTTP 503");
                if (i < retries) {
                    long backoffMs = rateLimited
                        ? Math.min(15_000L, 2000L * (1L << Math.min(i, 3)))
                        : Math.min(3_000L, 350L * (1L << Math.min(i, 3)));
                    if (rateLimited && !host.isEmpty()) {
                        long target = System.currentTimeMillis() + backoffMs;
                        hostCooldownUntil.merge(host, target, Math::max);
                    }
                    Thread.sleep(backoffMs);
                }
            } finally {
                gate.release();
            }
        }
        throw last;
    }

    private static byte[] fetchBytes(String url, String referer, String origin) throws IOException {
        return HttpSupport.httpGetBytes(url, HttpSupport.BROWSER_UA, referer, origin, Duration.ofSeconds(25));
    }

    private static String sanitizeId(String raw) {
        return raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "_").replaceAll("^_+|_+$", "");
    }

    private record DownloadTask(String url, Path dest) {}
}
