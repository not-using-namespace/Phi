import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;

/**
 * Hybrid personalized recommendation engine for Phi.
 * Combines:
 *  - Collaborative item-to-item graph (AniList Media.recommendations edges)
 *  - Content-based similarity (weighted genres, non-spoiler tags, origin/type, staff overlap)
 *  - Recency decay (21-day half-life, floor 0.35), convergence bonus, and diversity interleaving
 * Separate tracks for "anime" and "comics" (never mixed).
 * Pure Java 17 & Android API 26 compatible.
 */
public final class RecommendationEngine {
    private static final long CACHE_TTL_MS = 25L * 60L * 1000L;
    private static final double HALF_LIFE_MS = 21.0 * 86400.0 * 1000.0;

    private final Path prefsFile;
    private final Path cacheFile;
    private final AniListClient aniList;
    private final AtsuClient atsu;
    private final LibraryStore store;
    private final ExecutorService enrichExec = Executors.newFixedThreadPool(4);
    private final Map<String, Map<String, Object>> memCache = new ConcurrentHashMap<>();

    private volatile boolean excludeRead = true;
    private final Set<String> dismissedAnime = ConcurrentHashMap.newKeySet();
    private final Set<String> dismissedComics = ConcurrentHashMap.newKeySet();
    private final java.util.concurrent.atomic.AtomicInteger refreshCounter = new java.util.concurrent.atomic.AtomicInteger(0);

    public RecommendationEngine(Path projectRoot, AniListClient aniList, AtsuClient atsu, LibraryStore store) throws IOException {
        Path dataDir = projectRoot.resolve("data");
        Files.createDirectories(dataDir);
        this.prefsFile = dataDir.resolve("rec_prefs.json");
        this.cacheFile = dataDir.resolve("recs_cache.json");
        this.aniList = aniList;
        this.atsu = atsu;
        this.store = store;
        loadPrefs();
        loadDiskCache();
    }

    private synchronized void loadPrefs() {
        try {
            if (!Files.isRegularFile(prefsFile)) return;
            Map<String, Object> m = Json.asMap(Json.parse(HttpSupport.readUtf8(prefsFile)));
            this.excludeRead = Json.boolVal(m.get("excludeRead"), true);
            for (Object o : Json.asList(m.get("dismissedAnime"))) {
                String s = Json.str(o).trim();
                if (!s.isEmpty()) dismissedAnime.add(s);
            }
            for (Object o : Json.asList(m.get("dismissedComics"))) {
                String s = Json.str(o).trim();
                if (!s.isEmpty()) dismissedComics.add(s);
            }
        } catch (Exception ignored) {}
    }

    private synchronized void savePrefs() {
        try {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("excludeRead", excludeRead);
            m.put("dismissedAnime", new ArrayList<>(dismissedAnime));
            m.put("dismissedComics", new ArrayList<>(dismissedComics));
            HttpSupport.writeUtf8(prefsFile, Json.stringify(m));
        } catch (Exception ignored) {}
    }

    @SuppressWarnings("unchecked")
    private synchronized void loadDiskCache() {
        try {
            if (!Files.isRegularFile(cacheFile)) return;
            Map<String, Object> root = Json.asMap(Json.parse(HttpSupport.readUtf8(cacheFile)));
            long now = System.currentTimeMillis();
            for (Map.Entry<String, Object> e : root.entrySet()) {
                Map<String, Object> payload = Json.asMap(e.getValue());
                long exp = Json.numLong(payload.get("expiresAt"), 0L);
                if (exp > now && !payload.isEmpty()) {
                    memCache.put(e.getKey(), payload);
                }
            }
        } catch (Exception ignored) {}
    }

    private synchronized void saveDiskCache() {
        try {
            HttpSupport.writeUtf8(cacheFile, Json.stringify(memCache));
        } catch (Exception ignored) {}
    }

    public Map<String, Object> feedback(Map<String, Object> body) {
        String kind = "anime".equalsIgnoreCase(Json.str(body, "kind")) ? "anime" : "comics";
        String action = Json.str(body, "action").toLowerCase(Locale.ROOT);
        Set<String> dismissed = "anime".equals(kind) ? dismissedAnime : dismissedComics;

        switch (action) {
            case "dismiss" -> {
                String key = Json.str(body, "key").trim();
                String title = Json.str(body, "title").trim();
                int alId = Json.numInt(body.get("anilistId"), 0);
                if (!key.isEmpty()) dismissed.add(key);
                if (alId > 0) dismissed.add("al:" + alId);
                if (!title.isEmpty()) dismissed.add("t:" + normTitle(title));
            }
            case "reset" -> dismissed.clear();
            case "toggle_exclude" -> {
                if (body.containsKey("excludeRead")) {
                    excludeRead = Json.boolVal(body.get("excludeRead"), !excludeRead);
                } else {
                    excludeRead = !excludeRead;
                }
            }
            default -> {}
        }
        savePrefs();
        invalidate(kind);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("kind", kind);
        out.put("excludeRead", excludeRead);
        out.put("dismissedCount", dismissed.size());
        return out;
    }

    public void invalidate(String kind) {
        if (kind == null || kind.isEmpty() || "all".equalsIgnoreCase(kind)) {
            memCache.clear();
        } else {
            String pref = "anime".equalsIgnoreCase(kind) ? "anime|" : "comics|";
            memCache.keySet().removeIf(k -> k.startsWith(pref));
        }
        saveDiskCache();
    }

    private static final class Seed {
        int anilistId;
        String title;
        String mediaType;
        double weight;
        long updatedAt;
    }

    private static final class Cand {
        Map<String, Object> item;
        double score;
        Set<String> seedTitles = new LinkedHashSet<>();
        String primarySeed = "";
        int primarySeedId = 0;
        boolean collaborative;
        Set<String> matchedGenres = new LinkedHashSet<>();
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> recommend(String kindRaw, int limitRaw, boolean forceRefresh) {
        String kind = "anime".equalsIgnoreCase(kindRaw) ? "anime" : "comics";
        boolean isAnime = "anime".equals(kind);
        int limit = Math.max(4, Math.min(24, limitRaw));
        Set<String> dismissed = isAnime ? dismissedAnime : dismissedComics;

        Map<String, Object> lib = store.loadLibrary();
        List<Seed> seeds = extractSeeds(lib, isAnime);
        Set<String> excludedTitles = new HashSet<>();
        Set<Integer> excludedIds = new HashSet<>();
        collectExclusions(lib, isAnime, excludedIds, excludedTitles);

        String sig = buildSignature(kind, seeds, dismissed, excludeRead, limit);
        int refreshSeed = forceRefresh ? refreshCounter.incrementAndGet() : 0;
        if (!forceRefresh) {
            Map<String, Object> cached = memCache.get(sig);
            if (cached != null && System.currentTimeMillis() < Json.numLong(cached.get("expiresAt"), 0L)) {
                return rehydrateProxyTokens(cached);
            }
        } else {
            memCache.remove(sig);
        }

        // Cold start when user has no history yet
        if (seeds.isEmpty()) {
            Map<String, Object> cold = buildColdStart(kind, isAnime, limit, dismissed, excludedIds, excludedTitles);
            if (refreshSeed > 0) {
                List<Object> coldList = new ArrayList<>(Json.asList(cold.get("items")));
                if (coldList.size() > 1) Collections.shuffle(coldList, new Random(System.nanoTime() ^ refreshSeed));
                cold.put("items", coldList);
            }
            cold.put("generatedAt", System.currentTimeMillis());
            cold.put("expiresAt", System.currentTimeMillis() + CACHE_TTL_MS);
            memCache.put(sig, cold);
            saveDiskCache();
            return cold;
        }

        try {
            // Sort seeds by weight and keep top 8
            seeds.sort((a, b) -> Double.compare(b.weight, a.weight));
            List<String> titlesNeedingId = new ArrayList<>();
            for (Seed s : seeds) {
                if (s.anilistId <= 0 && !s.title.isEmpty() && titlesNeedingId.size() < 10) {
                    titlesNeedingId.add(s.title);
                }
            }
            if (!titlesNeedingId.isEmpty()) {
                try {
                    Map<String, Integer> resolved = aniList.resolveMediaIdsByTitle(titlesNeedingId, isAnime ? "ANIME" : "MANGA");
                    for (Seed s : seeds) {
                        if (s.anilistId <= 0) {
                            Integer rid = resolved.get(s.title);
                            if (rid != null && rid > 0) {
                                s.anilistId = rid;
                                if (excludeRead) excludedIds.add(rid);
                            }
                        }
                    }
                } catch (Exception ignored) {}
            }

            List<Integer> seedIds = new ArrayList<>();
            Map<Integer, Seed> seedById = new LinkedHashMap<>();
            for (Seed s : seeds) {
                if (s.anilistId > 0 && !seedById.containsKey(s.anilistId)) {
                    seedIds.add(s.anilistId);
                    seedById.put(s.anilistId, s);
                    if (seedIds.size() >= 8) break;
                }
            }

            Map<String, Double> genrePref = new HashMap<>();
            Map<String, Double> tagPref = new HashMap<>();
            Map<String, Double> countryPref = new HashMap<>();
            Map<String, Double> staffPref = new HashMap<>();
            Map<String, Cand> candidates = new LinkedHashMap<>();

            if (!seedIds.isEmpty()) {
                Map<Integer, Map<String, Object>> graph = aniList.mediaSignalsAndRecs(seedIds, isAnime ? "ANIME" : "MANGA");
                for (Map.Entry<Integer, Map<String, Object>> ge : graph.entrySet()) {
                    Seed seed = seedById.get(ge.getKey());
                    if (seed == null) continue;
                    Map<String, Object> sigMap = ge.getValue();
                    String sTitle = !Json.str(sigMap, "title").isEmpty() ? Json.str(sigMap, "title") : seed.title;
                    String sCountry = Json.str(sigMap, "countryOfOrigin");
                    if (!sCountry.isEmpty()) countryPref.merge(sCountry, seed.weight, Double::sum);

                    for (Object gObj : Json.asList(sigMap.get("genres"))) {
                        String g = Json.str(gObj);
                        if (!g.isEmpty()) genrePref.merge(g.toLowerCase(Locale.ROOT), seed.weight, Double::sum);
                    }
                    for (Object tObj : Json.asList(sigMap.get("tags"))) {
                        Map<String, Object> tm = Json.asMap(tObj);
                        String tn = Json.str(tm, "name").toLowerCase(Locale.ROOT);
                        double rk = Json.numInt(tm.get("rank"), 50) / 100.0;
                        if (!tn.isEmpty()) tagPref.merge(tn, seed.weight * rk, Double::sum);
                    }
                    for (Object stObj : Json.asList(sigMap.get("staff"))) {
                        String sn = Json.str(stObj).toLowerCase(Locale.ROOT);
                        if (!sn.isEmpty()) staffPref.merge(sn, seed.weight * 0.9, Double::sum);
                    }

                    // Collaborative item-to-item edge scoring
                    for (Object rObj : Json.asList(sigMap.get("recommendations"))) {
                        Map<String, Object> rm = Json.asMap(rObj);
                        int alId = Json.numInt(rm.get("anilistId"), 0);
                        String rTitle = Json.str(rm, "title");
                        if (alId <= 0 || rTitle.isEmpty()) continue;
                        if (isExcluded(alId, rTitle, "al:" + alId, excludedIds, excludedTitles, dismissed)) continue;

                        String cKey = "al:" + alId;
                        int rating = Math.max(0, Json.numInt(rm.get("recRating"), 0));
                        double edgeScore = seed.weight * (2.5 + Math.log1p(rating) * 2.2);
                        Cand c = candidates.get(cKey);
                        if (c == null) {
                            c = new Cand();
                            c.item = new LinkedHashMap<>(rm);
                            c.score = edgeScore;
                            c.primarySeed = sTitle;
                            c.primarySeedId = seed.anilistId;
                            c.collaborative = true;
                            c.seedTitles.add(sTitle);
                            candidates.put(cKey, c);
                        } else {
                            c.score += edgeScore + 3.5; // convergence bonus
                            c.seedTitles.add(sTitle);
                            if (rating > 0 && c.primarySeed.isEmpty()) {
                                c.primarySeed = sTitle;
                                c.primarySeedId = seed.anilistId;
                            }
                        }
                    }
                }
            }

            // Content-based candidate pool
            List<String> topGenres = topKeys(genrePref, 3);
            String topCountry = topKeys(countryPref, 1).isEmpty() ? "" : topKeys(countryPref, 1).get(0);
            try {
                if (isAnime) {
                    List<Map<String, Object>> disc = aniList.discoverByGenres("ANIME", titleCaseList(topGenres), "", excludedIds, 24);
                    for (Map<String, Object> m : disc) {
                        addContentCandidate(candidates, m, true, excludedIds, excludedTitles, dismissed, genrePref, tagPref, countryPref, staffPref, seeds);
                    }
                } else {
                    String prefType = "KR".equalsIgnoreCase(topCountry) ? "manhwa" : ("CN".equalsIgnoreCase(topCountry) ? "manhua" : "all");
                    Map<String, String> af = new LinkedHashMap<>();
                    af.put("type", prefType);
                    af.put("contentRating", "safe_suggestive");
                    af.put("sort", "rating");
                    af.put("limit", "20");
                    if (!topGenres.isEmpty()) af.put("genres", titleCaseList(topGenres).get(0));
                    Map<String, Object> br = atsu.browseAdvanced(af);
                    for (Object o : Json.asList(br.get("items"))) {
                        addContentCandidate(candidates, Json.asMap(o), false, excludedIds, excludedTitles, dismissed, genrePref, tagPref, countryPref, staffPref, seeds);
                    }
                }
            } catch (Exception ignored) {}

            // Apply final ranking boost from content similarity + quality prior
            for (Cand c : candidates.values()) {
                double norm = computeContentBonus(c.item, genrePref, tagPref, countryPref, staffPref, c.matchedGenres);
                double quality = Json.numInt(c.item.get("averageScore"), 0) / 100.0;
                c.score += norm + quality * 1.4;
            }

            List<Cand> ranked = new ArrayList<>(candidates.values());
            ranked.sort((a, b) -> Double.compare(b.score, a.score));

            // On manual Refresh, rotate/shuffle within the top high-quality pool so fresh titles surface
            List<Cand> picked;
            if (refreshSeed > 0 && ranked.size() > limit) {
                int poolSize = Math.min(ranked.size(), Math.max(limit * 3, 40));
                List<Cand> topPool = new ArrayList<>(ranked.subList(0, poolSize));
                Collections.shuffle(topPool, new Random(System.nanoTime() ^ (refreshSeed * 2654435761L)));
                picked = interleaveBySeed(topPool, limit);
            } else {
                picked = interleaveBySeed(ranked, limit);
            }

            // Playable Atsu enrichment for non-at: comic recommendations (bounded 3.8s deadline)
            if (!isAnime) {
                enrichComicsWithAtsu(picked);
            }

            List<Map<String, Object>> outItems = new ArrayList<>();
            for (Cand c : picked) {
                Map<String, Object> m = new LinkedHashMap<>(c.item);
                m.put("mediaType", isAnime ? "anime" : (Json.str(m, "mediaType").isEmpty() ? "manhwa" : Json.str(m, "mediaType")));
                if (!c.primarySeed.isEmpty() && c.collaborative) {
                    m.put("reason", (isAnime ? "Because you watched " : "Because you read ") + c.primarySeed);
                } else if (!c.matchedGenres.isEmpty()) {
                    List<String> gs = new ArrayList<>(c.matchedGenres);
                    m.put("reason", "Matches your " + titleCase(gs.get(0)) + " taste");
                } else {
                    m.put("reason", isAnime ? "Popular match for you" : "Top-rated pick for you");
                }
                if (c.seedTitles.size() >= 2) {
                    m.put("reasonMatches", c.seedTitles.size());
                }
                outItems.add(m);
            }

            if (outItems.isEmpty()) {
                return buildColdStart(kind, isAnime, limit, dismissed, excludedIds, excludedTitles);
            }

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("kind", kind);
            out.put("coldStart", false);
            out.put("excludeRead", excludeRead);
            out.put("dismissedCount", dismissed.size());
            out.put("seedCount", seedIds.size());
            out.put("generatedAt", System.currentTimeMillis());
            out.put("expiresAt", System.currentTimeMillis() + CACHE_TTL_MS);
            out.put("items", outItems);
            memCache.put(sig, out);
            saveDiskCache();
            return out;
        } catch (Exception e) {
            return buildColdStart(kind, isAnime, limit, dismissed, excludedIds, excludedTitles);
        }
    }

    private void addContentCandidate(
            Map<String, Cand> candidates,
            Map<String, Object> m,
            boolean isAnime,
            Set<Integer> excludedIds,
            Set<String> excludedTitles,
            Set<String> dismissed,
            Map<String, Double> genrePref,
            Map<String, Double> tagPref,
            Map<String, Double> countryPref,
            Map<String, Double> staffPref,
            List<Seed> seeds
    ) {
        int alId = Json.numInt(m.get("anilistId"), 0);
        String mdId = Json.str(m, "mangadexId");
        String title = Json.str(m, "title");
        if (title.isEmpty()) return;
        String key = alId > 0 ? ("al:" + alId) : (!mdId.isEmpty() ? mdId : ("t:" + normTitle(title)));
        if (isExcluded(alId, title, key, excludedIds, excludedTitles, dismissed)) return;
        if (candidates.containsKey(key)) return;
        Cand c = new Cand();
        c.item = new LinkedHashMap<>(m);
        c.score = 1.2;
        c.collaborative = false;
        c.primarySeed = seeds.isEmpty() ? "" : seeds.get(0).title;
        candidates.put(key, c);
    }

    private static double computeContentBonus(
            Map<String, Object> item,
            Map<String, Double> genrePref,
            Map<String, Double> tagPref,
            Map<String, Double> countryPref,
            Map<String, Double> staffPref,
            Set<String> matchedGenresOut
    ) {
        double score = 0.0;
        double maxG = maxVal(genrePref);
        if (maxG > 0) {
            for (Object gObj : Json.asList(item.get("genres"))) {
                String g = Json.str(gObj).toLowerCase(Locale.ROOT);
                Double w = genrePref.get(g);
                if (w != null && w > 0) {
                    score += (w / maxG) * 2.2;
                    if (matchedGenresOut.size() < 2) matchedGenresOut.add(g);
                }
            }
        }
        double maxT = maxVal(tagPref);
        if (maxT > 0) {
            for (Object tObj : Json.asList(item.get("tags"))) {
                String t = Json.str(tObj).toLowerCase(Locale.ROOT);
                Double w = tagPref.get(t);
                if (w != null && w > 0) score += (w / maxT) * 1.1;
            }
        }
        String cty = Json.str(item, "countryOfOrigin");
        if (!cty.isEmpty() && countryPref.containsKey(cty)) {
            score += 0.9;
        }
        return Math.min(8.0, score);
    }

    private List<Cand> interleaveBySeed(List<Cand> ranked, int limit) {
        List<Cand> pool = new ArrayList<>(ranked);
        List<Cand> out = new ArrayList<>();
        String lastSeed = "";
        int run = 0;
        while (out.size() < limit && !pool.isEmpty()) {
            int pickIdx = 0;
            if (run >= 2 && !lastSeed.isEmpty()) {
                for (int i = 0; i < pool.size(); i++) {
                    if (!lastSeed.equals(pool.get(i).primarySeed)) {
                        pickIdx = i;
                        break;
                    }
                }
            }
            Cand chosen = pool.remove(pickIdx);
            if (!chosen.primarySeed.isEmpty() && chosen.primarySeed.equals(lastSeed)) run++;
            else { lastSeed = chosen.primarySeed; run = 1; }
            out.add(chosen);
        }
        return out;
    }

    private void enrichComicsWithAtsu(List<Cand> picked) {
        List<Future<?>> futures = new ArrayList<>();
        for (Cand c : picked) {
            String mdId = Json.str(c.item, "mangadexId");
            if (mdId.startsWith("at:")) continue;
            final String title = Json.str(c.item, "title");
            final String country = Json.str(c.item, "countryOfOrigin");
            final String prefType = "KR".equalsIgnoreCase(country) ? "manhwa" : ("CN".equalsIgnoreCase(country) ? "manhua" : "manga");
            futures.add(enrichExec.submit(() -> {
                Map<String, Object> match = atsu.findBestMatchByTitle(title, prefType);
                if (match != null && !match.isEmpty()) {
                    c.item.put("mangadexId", Json.str(match, "mangadexId"));
                    c.item.put("source", "atsu");
                    int ch = Json.numInt(match.get("chapterCount"), 0);
                    if (ch > 0) {
                        c.item.put("chapterCount", ch);
                        c.item.put("lastChapter", String.valueOf(ch));
                    }
                    long upd = Json.numLong(match.get("updatedAt"), 0L);
                    if (upd > 0) c.item.put("updatedAt", upd);
                    String cv = Json.str(match, "coverUrl");
                    if (!cv.isEmpty()) c.item.put("coverUrl", cv);
                    c.item.put("mediaType", Json.str(match, "mediaType"));
                }
            }));
        }
        long deadline = System.currentTimeMillis() + 3800L;
        for (Future<?> f : futures) {
            long rem = Math.max(50L, deadline - System.currentTimeMillis());
            try { f.get(rem, TimeUnit.MILLISECONDS); }
            catch (Exception ignored) { f.cancel(true); }
        }
    }

    private Map<String, Object> buildColdStart(
            String kind, boolean isAnime, int limit,
            Set<String> dismissed, Set<Integer> excludedIds, Set<String> excludedTitles
    ) {
        List<Map<String, Object>> outItems = new ArrayList<>();
        try {
            if (isAnime) {
                List<Map<String, Object>> trend = aniList.trending("ANIME", "SCORE_DESC", 1, Math.min(30, limit + 8), "");
                for (Map<String, Object> m : trend) {
                    int alId = Json.numInt(m.get("anilistId"), 0);
                    String title = Json.str(m, "title");
                    if (isExcluded(alId, title, "al:" + alId, excludedIds, excludedTitles, dismissed)) continue;
                    Map<String, Object> copy = new LinkedHashMap<>(m);
                    copy.put("mediaType", "anime");
                    copy.put("reason", "Top-rated starter pick");
                    outItems.add(copy);
                    if (outItems.size() >= limit) break;
                }
            } else {
                Map<String, String> af = new LinkedHashMap<>();
                af.put("type", "all");
                af.put("contentRating", "safe_suggestive");
                af.put("sort", "rating");
                af.put("limit", String.valueOf(Math.min(30, limit + 8)));
                Map<String, Object> br = atsu.browseAdvanced(af);
                for (Object o : Json.asList(br.get("items"))) {
                    Map<String, Object> m = Json.asMap(o);
                    String mdId = Json.str(m, "mangadexId");
                    String title = Json.str(m, "title");
                    if (isExcluded(0, title, mdId, excludedIds, excludedTitles, dismissed)) continue;
                    Map<String, Object> copy = new LinkedHashMap<>(m);
                    copy.put("reason", "Top-rated starter pick");
                    outItems.add(copy);
                    if (outItems.size() >= limit) break;
                }
            }
        } catch (Exception ignored) {}

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("kind", kind);
        out.put("coldStart", true);
        out.put("excludeRead", excludeRead);
        out.put("dismissedCount", dismissed.size());
        out.put("seedCount", 0);
        out.put("generatedAt", System.currentTimeMillis());
        out.put("items", outItems);
        return out;
    }

    private List<Seed> extractSeeds(Map<String, Object> lib, boolean isAnime) {
        Map<String, Seed> byKey = new LinkedHashMap<>();
        long now = System.currentTimeMillis();

        for (Object obj : Json.asList(lib.get("continueItems"))) {
            Map<String, Object> it = Json.asMap(obj);
            boolean itemAnime = isAnimeItem(it);
            if (itemAnime != isAnime) continue;
            long upd = Json.numLong(it.get("updatedAt"), now);
            double w = 1.35 * recencyDecay(now, upd);
            addSeed(byKey, it, w, upd);
        }
        for (Object obj : Json.asList(lib.get("bookmarks"))) {
            Map<String, Object> it = Json.asMap(obj);
            if (isAnimeItem(it) != isAnime) continue;
            long upd = Json.numLong(it.get("updatedAt"), now);
            double w = 1.15 * recencyDecay(now, upd);
            addSeed(byKey, it, w, upd);
        }
        Map<String, Object> tracked = Json.asMap(lib.get("trackedItems"));
        for (Object obj : tracked.values()) {
            Map<String, Object> tr = Json.asMap(obj);
            if (isAnimeItem(tr) != isAnime) continue;
            String st = Json.str(tr, "status").toLowerCase(Locale.ROOT);
            if ("dropped".equals(st) || st.startsWith("plan")) continue;
            double base = switch (st) {
                case "watching", "reading" -> 1.4;
                case "completed" -> 1.25;
                case "on_hold" -> 0.65;
                default -> 0.8;
            };
            double score = Json.numDouble(tr.get("score"), 0.0);
            if (score >= 9.0) base *= 1.45;
            else if (score >= 7.0) base *= 1.2;
            else if (score > 0.0 && score <= 4.0) base *= 0.35;
            long upd = Json.numLong(tr.get("updatedAt"), now);
            addSeed(byKey, tr, base * recencyDecay(now, upd), upd);
        }
        return new ArrayList<>(byKey.values());
    }

    private void addSeed(Map<String, Seed> byKey, Map<String, Object> it, double weight, long upd) {
        String title = Json.str(it, "title").trim();
        int alId = Json.numInt(it.get("anilistId"), 0);
        if (title.isEmpty() && alId <= 0) return;
        String k = alId > 0 ? ("al:" + alId) : ("t:" + normTitle(title));
        Seed s = byKey.get(k);
        if (s == null) {
            s = new Seed();
            s.anilistId = alId;
            s.title = title;
            s.mediaType = Json.str(it, "mediaType");
            s.weight = weight;
            s.updatedAt = upd;
            byKey.put(k, s);
        } else {
            if (weight > s.weight) s.weight = weight;
            if (s.anilistId <= 0 && alId > 0) s.anilistId = alId;
            if (s.title.isEmpty() && !title.isEmpty()) s.title = title;
        }
    }

    private void collectExclusions(Map<String, Object> lib, boolean isAnime, Set<Integer> ids, Set<String> titles) {
        Map<String, Object> tracked = Json.asMap(lib.get("trackedItems"));
        for (Object obj : tracked.values()) {
            Map<String, Object> tr = Json.asMap(obj);
            if (isAnimeItem(tr) != isAnime) continue;
            String st = Json.str(tr, "status").toLowerCase(Locale.ROOT);
            boolean isDropped = "dropped".equals(st);
            if (isDropped || excludeRead) {
                int alId = Json.numInt(tr.get("anilistId"), 0);
                if (alId > 0) ids.add(alId);
                String t = normTitle(Json.str(tr, "title"));
                if (!t.isEmpty()) titles.add(t);
            }
        }
        if (!excludeRead) return;
        for (Object obj : Json.asList(lib.get("continueItems"))) {
            Map<String, Object> it = Json.asMap(obj);
            if (isAnimeItem(it) != isAnime) continue;
            int alId = Json.numInt(it.get("anilistId"), 0);
            if (alId > 0) ids.add(alId);
            String t = normTitle(Json.str(it, "title"));
            if (!t.isEmpty()) titles.add(t);
        }
        for (Object obj : Json.asList(lib.get("bookmarks"))) {
            Map<String, Object> it = Json.asMap(obj);
            if (isAnimeItem(it) != isAnime) continue;
            int alId = Json.numInt(it.get("anilistId"), 0);
            if (alId > 0) ids.add(alId);
            String t = normTitle(Json.str(it, "title"));
            if (!t.isEmpty()) titles.add(t);
        }
    }

    private static boolean isExcluded(
            int alId, String title, String key,
            Set<Integer> excludedIds, Set<String> excludedTitles, Set<String> dismissed
    ) {
        if (alId > 0 && (excludedIds.contains(alId) || dismissed.contains("al:" + alId))) return true;
        if (key != null && !key.isEmpty() && dismissed.contains(key)) return true;
        String nt = normTitle(title);
        if (!nt.isEmpty() && (excludedTitles.contains(nt) || dismissed.contains("t:" + nt))) return true;
        return false;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> rehydrateProxyTokens(Map<String, Object> cached) {
        // Disk-loaded Atsu items keep coverUrl; return as-is if token still valid or client handles fallback
        return cached;
    }

    private static double recencyDecay(long now, long updatedAt) {
        if (updatedAt <= 0 || updatedAt > now) return 1.0;
        double age = (double) (now - updatedAt);
        return Math.max(0.35, Math.pow(0.5, age / HALF_LIFE_MS));
    }

    private static boolean isAnimeItem(Map<String, Object> item) {
        String mt = Json.str(item, "mediaType").toLowerCase(Locale.ROOT);
        if ("anime".equals(mt)) return true;
        String k = Json.str(item, "key").toLowerCase(Locale.ROOT);
        return k.startsWith("anime:");
    }

    private static String buildSignature(String kind, List<Seed> seeds, Set<String> dismissed, boolean excl, int limit) {
        List<String> sp = new ArrayList<>();
        for (Seed s : seeds) sp.add(s.anilistId + ":" + normTitle(s.title) + ":" + Math.round(s.weight * 10));
        Collections.sort(sp);
        List<String> dp = new ArrayList<>(dismissed);
        Collections.sort(dp);
        return kind + "|" + excl + "|" + limit + "|" + sp.hashCode() + "|" + dp.hashCode() + "|" + sp.size();
    }

    private static List<String> topKeys(Map<String, Double> map, int n) {
        List<Map.Entry<String, Double>> entries = new ArrayList<>(map.entrySet());
        entries.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(n, entries.size()); i++) out.add(entries.get(i).getKey());
        return out;
    }

    private static List<String> titleCaseList(List<String> in) {
        List<String> out = new ArrayList<>();
        for (String s : in) out.add(titleCase(s));
        return out;
    }

    private static String titleCase(String s) {
        if (s == null || s.isEmpty()) return "";
        String[] parts = s.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1));
        }
        return sb.toString();
    }

    private static double maxVal(Map<String, Double> m) {
        double mx = 0.0;
        for (double v : m.values()) if (v > mx) mx = v;
        return mx;
    }

    private static String normTitle(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "");
    }
}
