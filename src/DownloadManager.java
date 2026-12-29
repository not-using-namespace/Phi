import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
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
    private static final int HLS_CONCURRENCY_PER_EP = 12;

    private final Path downloadsRoot;
    private final Path indexFile;
    private final Map<String, Map<String, Object>> jobs = new ConcurrentHashMap<>();
    private final Map<String, RestartSpec> restartSpecs = new ConcurrentHashMap<>();
    private final Set<String> pausedIds = ConcurrentHashMap.newKeySet();
    private final Set<String> deletedIds = ConcurrentHashMap.newKeySet();
    private final Map<String, Set<Future<?>>> activeFutures = new ConcurrentHashMap<>();
    private volatile Runnable onProgressListener;
    private volatile Consumer<Map<String, Object>> onTerminalListener;
    private final AtomicLong lastProgressEmitAt = new AtomicLong(0L);
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "phi-dl");
        t.setDaemon(true);
        return t;
    });
    private final ExecutorService cleanupExec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "phi-dl-cleanup");
        t.setDaemon(true);
        return t;
    });

    private record RestartSpec(String directUrl, String audioUrl, String format, String referer, String origin, String subUrl, String mode) {}

    public void setListeners(Runnable onProgress, Consumer<Map<String, Object>> onTerminal) {
        this.onProgressListener = onProgress;
        this.onTerminalListener = onTerminal;
    }

    private void cancelJobFutures(String id) {
        Set<Future<?>> set = activeFutures.remove(id);
        if (set == null) return;
        for (Future<?> f : set) {
            try { f.cancel(true); } catch (Throwable ignored) {}
        }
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
        String title = Json.str(finishedJob, "title");
        String miruroId = Json.str(finishedJob, "miruroId");
        int stillActive = 0;
        int doneCount = 0;
        int failedCount = 0;
        for (Map<String, Object> j : jobs.values()) {
            boolean same = (!miruroId.isEmpty() && miruroId.equals(Json.str(j, "miruroId")))
                || (!title.isEmpty() && title.equalsIgnoreCase(Json.str(j, "title")));
            if (!same) continue;
            String st = Json.str(j, "status");
            if ("downloading".equals(st)) stillActive++;
            else if ("completed".equals(st)) doneCount++;
            else if ("failed".equals(st)) failedCount++;
        }
        // Only notify once every active episode of this anime has finished
        if (stillActive > 0) return;

        Consumer<Map<String, Object>> c = this.onTerminalListener;
        if (c == null) return;
        String label = doneCount <= 1
            ? ("EP " + Json.str(finishedJob, "episode"))
            : (doneCount + " episodes saved" + (failedCount > 0 ? (" (" + failedCount + " failed)") : ""));
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("status", "completed");
        ev.put("mediaType", "anime");
        ev.put("id", "anime|" + (miruroId.isEmpty() ? title : miruroId));
        ev.put("title", title);
        ev.put("episode", Json.str(finishedJob, "episode"));
        ev.put("mode", Json.str(finishedJob, "mode"));
        ev.put("quality", Json.str(finishedJob, "quality"));
        ev.put("miruroId", miruroId);
        ev.put("anilistId", Json.str(finishedJob, "anilistId"));
        ev.put("source", "anime");
        ev.put("label", label);
        ev.put("error", "");
        ev.put("canRestart", false);
        try { c.accept(ev); } catch (Throwable ignored) {}
    }

    private void emitTerminal(Map<String, Object> job, String status, String error) {
        Consumer<Map<String, Object>> c = this.onTerminalListener;
        if (c == null) return;
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("status", status);
        ev.put("mediaType", "anime");
        ev.put("id", Json.str(job, "id"));
        ev.put("title", Json.str(job, "title"));
        ev.put("episode", Json.str(job, "episode"));
        ev.put("mode", Json.str(job, "mode"));
        ev.put("quality", Json.str(job, "quality"));
        ev.put("miruroId", Json.str(job, "miruroId"));
        ev.put("anilistId", Json.str(job, "anilistId"));
        ev.put("source", "anime");
        ev.put("label", "EP " + Json.str(job, "episode"));
        ev.put("error", error == null ? "" : error);
        ev.put("canRestart", restartSpecs.containsKey(Json.str(job, "id")));
        try { c.accept(ev); } catch (Throwable ignored) {}
    }

    public int[] getActiveProgress() {
        int active = 0;
        int pctSum = 0;
        for (Map<String, Object> j : jobs.values()) {
            if ("downloading".equals(Json.str(j, "status"))) {
                active++;
                pctSum += Json.numInt(j.get("percent"), 0);
            }
        }
        return new int[]{ active, active > 0 ? Math.min(100, pctSum / active) : 0 };
    }

    public String getFirstActiveLabel() {
        for (Map<String, Object> j : jobs.values()) {
            if ("downloading".equals(Json.str(j, "status"))) {
                return Json.str(j, "title") + " · EP " + Json.str(j, "episode") + " (" + Json.numInt(j.get("percent"), 0) + "%)";
            }
        }
        return "";
    }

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
            Map<String, Object> copy = new LinkedHashMap<>(j);
            copy.put("canRestart", restartSpecs.containsKey(Json.str(j, "id")));
            list.add(copy);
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
        job.put("createdAt", System.currentTimeMillis());
        job.put("localUrl", "");
        job.put("localSubUrl", "");
        job.put("error", "");

        jobs.put(id, job);
        pausedIds.remove(id);
        deletedIds.remove(id);
        restartSpecs.put(id, new RestartSpec(directUrl, audioUrl, format, referer, origin, subUrl, Json.str(req, "mode")));
        persistIndex();
        emitProgress(true);

        Future<?> mainFut = executor.submit(() -> runDownloadJob(id, job, directUrl, audioUrl, format, referer, origin, subUrl, Json.str(req, "mode")));
        activeFutures.computeIfAbsent(id, k -> ConcurrentHashMap.newKeySet()).add(mainFut);
        Map<String, Object> out = new LinkedHashMap<>(job);
        out.put("canRestart", true);
        return out;
    }

    public Map<String, Object> pauseDownload(String rawId) {
        String id = sanitizeId(rawId == null ? "" : rawId);
        Map<String, Object> job = jobs.get(id);
        if (job == null) throw new IllegalArgumentException("Download job not found");
        if (!"downloading".equals(Json.str(job, "status"))) return new LinkedHashMap<>(job);
        pausedIds.add(id);
        job.put("status", "paused");
        job.put("error", "");
        cancelJobFutures(id);
        persistIndex();
        emitProgress(true);
        Map<String, Object> out = new LinkedHashMap<>(job);
        out.put("canRestart", restartSpecs.containsKey(id));
        return out;
    }

    public Map<String, Object> restartDownload(String rawId) {
        String id = sanitizeId(rawId == null ? "" : rawId);
        Map<String, Object> job = jobs.get(id);
        if (job == null) {
            throw new IllegalArgumentException("Download job not found");
        }
        if ("downloading".equals(Json.str(job, "status"))) {
            return new LinkedHashMap<>(job);
        }
        RestartSpec spec = restartSpecs.get(id);
        if (spec == null || spec.directUrl().isEmpty()) {
            throw new IllegalArgumentException("Source link expired — open the episode to pick a server and restart");
        }
        pausedIds.remove(id);
        deletedIds.remove(id);
        job.put("status", "downloading");
        job.put("error", "");
        persistIndex();
        emitProgress(true);
        Future<?> mainFut = executor.submit(() -> runDownloadJob(id, job, spec.directUrl(), spec.audioUrl(), spec.format(), spec.referer(), spec.origin(), spec.subUrl(), spec.mode()));
        activeFutures.computeIfAbsent(id, k -> ConcurrentHashMap.newKeySet()).add(mainFut);
        Map<String, Object> out = new LinkedHashMap<>(job);
        out.put("canRestart", true);
        return out;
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
                downloadMp4Direct(directUrl, referer, origin, dir, job);
                job.put("format", "mp4");
                job.put("localUrl", "/api/downloads/file/" + id + "/video.mp4");
                job.put("status", "completed");
                persistIndex();
                emitProgress(true);
                maybeEmitSeriesCompleted(job);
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
            AtomicInteger done = new AtomicInteger(0);
            AtomicLong totalBytes = new AtomicLong(0);
            ExecutorCompletionService<Void> ecs = new ExecutorCompletionService<>(executor);

            int nextIdx = 0;
            int inFlight = 0;
            Throwable firstErr = null;
            Set<Future<?>> jobFuts = activeFutures.computeIfAbsent(id, k -> ConcurrentHashMap.newKeySet());
            while ((nextIdx < tasks.size() && firstErr == null) || inFlight > 0) {
                while (inFlight < HLS_CONCURRENCY_PER_EP && nextIdx < tasks.size() && firstErr == null) {
                    if (pausedIds.contains(id) || deletedIds.contains(id) || Thread.currentThread().isInterrupted()) {
                        nextIdx = tasks.size();
                        break;
                    }
                    final DownloadTask t = tasks.get(nextIdx++);
                    inFlight++;
                    Future<Void> sf = ecs.submit(() -> {
                        if (pausedIds.contains(id) || deletedIds.contains(id) || Thread.currentThread().isInterrupted()) {
                            return null;
                        }
                        // Reuse already-downloaded complete segments when resuming after Pause
                        if (Files.isRegularFile(t.dest())) {
                            long exSz = Files.size(t.dest());
                            if (exSz >= 64L) {
                                long b = totalBytes.addAndGet(exSz);
                                int d = done.incrementAndGet();
                                job.put("doneSegments", d);
                                job.put("bytes", b);
                                job.put("percent", Math.min(99, (d * 100) / tasks.size()));
                                emitProgress(false);
                                return null;
                            }
                        }
                        byte[] data = fetchBytesWithRetry(t.url(), referer, origin, 3);
                        if (pausedIds.contains(id) || deletedIds.contains(id)) return null;
                        writeAtomically(t.dest(), data);
                        long b = totalBytes.addAndGet(data.length);
                        int d = done.incrementAndGet();
                        job.put("doneSegments", d);
                        job.put("bytes", b);
                        job.put("percent", Math.min(99, (d * 100) / tasks.size()));
                        emitProgress(false);
                        return null;
                    });
                    jobFuts.add(sf);
                }
                if (inFlight > 0) {
                    Future<Void> f = ecs.take();
                    inFlight--;
                    jobFuts.remove(f);
                    try {
                        if (!f.isCancelled()) f.get();
                    } catch (CancellationException ignored) {
                    } catch (ExecutionException ex) {
                        if (firstErr == null && !pausedIds.contains(id) && !deletedIds.contains(id)) {
                            firstErr = ex.getCause() != null ? ex.getCause() : ex;
                        }
                    }
                }
            }
            if (deletedIds.contains(id)) {
                return;
            }
            if (pausedIds.contains(id)) {
                job.put("status", "paused");
                persistIndex();
                emitProgress(true);
                return;
            }
            if (firstErr != null) {
                if (firstErr instanceof Exception ex) throw ex;
                throw new IOException(firstErr);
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
            job.put("percent", 100);
            job.put("status", "completed");
            activeFutures.remove(id);
            persistIndex();
            emitProgress(true);
            maybeEmitSeriesCompleted(job);
        } catch (Exception e) {
            activeFutures.remove(id);
            if (deletedIds.contains(id) || !jobs.containsKey(id)) {
                return;
            }
            if (pausedIds.contains(id) || e instanceof InterruptedException) {
                job.put("status", "paused");
                persistIndex();
                emitProgress(true);
                return;
            }
            String msg = e.getMessage() != null ? e.getMessage() : e.toString();
            job.put("status", "failed");
            job.put("error", msg);
            persistIndex();
            emitProgress(true);
            emitTerminal(job, "failed", msg);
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
        deletedIds.add(clean);
        pausedIds.add(clean);
        cancelJobFutures(clean);
        restartSpecs.remove(clean);
        Map<String, Object> removed = jobs.remove(clean);
        persistIndex();
        emitProgress(true);
        Path dir = downloadsRoot.resolve(clean);
        if (Files.isDirectory(dir)) {
            cleanupExec.submit(() -> {
                try (var walk = Files.walk(dir)) {
                    walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                        try { Files.deleteIfExists(p); } catch (IOException ignored) {}
                    });
                } catch (IOException ignored) {}
            });
        }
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

    private void downloadMp4Direct(
            String directUrl, String referer, String origin, Path dir, Map<String, Object> job
    ) throws IOException {
        Path finalFile = dir.resolve("video.mp4");
        Path partFile = dir.resolve("video.mp4.part");
        job.put("totalSegments", 1);
        java.net.HttpURLConnection conn = null;
        boolean err = false;
        try {
            conn = HttpSupport.openFollowingRedirects(directUrl, "GET", HttpSupport.BROWSER_UA, referer, origin, null, Duration.ofSeconds(45));
            int status = conn.getResponseCode();
            if (status >= 400) {
                err = true;
                throw new IOException("HTTP " + status + " from " + NetworkCompatManager.sanitizeUrlForLog(directUrl));
            }
            long expected = conn.getContentLengthLong();
            long written = 0L;
            byte[] buf = new byte[65536];
            try (InputStream in = new BufferedInputStream(conn.getInputStream(), 65536);
                 OutputStream out = new BufferedOutputStream(Files.newOutputStream(partFile), 65536)) {
                int n;
                long lastUi = 0L;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    written += n;
                    long now = System.currentTimeMillis();
                    if (now - lastUi >= 250L) {
                        lastUi = now;
                        job.put("bytes", written);
                        if (expected > 0) {
                            job.put("percent", Math.min(99, (int) ((written * 100L) / expected)));
                        }
                        emitProgress(false);
                    }
                }
            }
            if (expected > 0 && written != expected) {
                err = true;
                throw new IOException("Truncated video download: got " + written + " of " + expected + " bytes");
            }
            if (written == 0) {
                err = true;
                throw new IOException("Empty video response from " + HttpSupport.hostOf(directUrl));
            }
            moveAtomically(partFile, finalFile);
            job.put("doneSegments", 1);
            job.put("bytes", written);
            job.put("percent", 100);
        } catch (IOException e) {
            err = true;
            try { Files.deleteIfExists(partFile); } catch (IOException ignored) {}
            throw e;
        } finally {
            if (err && conn != null) conn.disconnect();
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

    private static byte[] fetchBytesWithRetry(String url, String referer, String origin, int retries)
            throws IOException, InterruptedException {
        IOException last = null;
        long[] backoffs = { 200L, 450L, 900L };
        for (int i = 0; i <= retries; i++) {
            try {
                return HttpSupport.httpGetBytesVerified(url, HttpSupport.BROWSER_UA, referer, origin, Duration.ofSeconds(25));
            } catch (IOException e) {
                last = e;
                if (i < retries) {
                    Thread.sleep(backoffs[Math.min(i, backoffs.length - 1)]);
                }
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
