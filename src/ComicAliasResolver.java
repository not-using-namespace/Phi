import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/**
 * Resolves alternate English/Romaji/scanlation titles ("aliases") for the same
 * manhwa/manga/manhua across three free, no-auth public indexes in parallel:
 *   1. MangaUpdates API v1 (associated titles — gold standard for manhwa aliases)
 *   2. AniList GraphQL (english, romaji, synonyms)
 *   3. MangaDex API (attributes.title + attributes.altTitles)
 *
 * Pure Java 17 & Android API 26 compatible.
 */
public final class ComicAliasResolver {
    private static final long CACHE_TTL_MS = 60L * 60L * 1000L; // 1 hour
    private static final String MU_SEARCH = "https://api.mangaupdates.com/v1/series/search";
    private static final String MU_SERIES = "https://api.mangaupdates.com/v1/series/";
    private static final String MD_SEARCH = "https://api.mangadex.org/manga?limit=3&title=";

    private record Entry(long expiresAt, List<String> allAliases, List<String> searchAliases) {}

    private final AniListClient aniList;
    private final ExecutorService exec;
    private final Map<String, Entry> cache = new ConcurrentHashMap<>();

    public ComicAliasResolver(AniListClient aniList, ExecutorService exec) {
        this.aniList = aniList;
        this.exec = exec;
    }

    /** Returns up to 10 deduplicated Latin-script aliases suitable for querying English comic sources. */
    public List<String> getSearchAliases(String title, Collection<String> seedAliases) {
        Entry e = resolveInternal(title, seedAliases);
        return e.searchAliases();
    }

    /** Returns all unique aliases (including native scripts) for UI display. */
    public List<String> getAllAliases(String title, Collection<String> seedAliases) {
        Entry e = resolveInternal(title, seedAliases);
        return e.allAliases();
    }

    private Entry resolveInternal(String title, Collection<String> seedAliases) {
        String clean = cleanTitle(title);
        if (clean.isEmpty()) return new Entry(0L, List.of(), List.of());
        String key = norm(clean);
        Entry hit = cache.get(key);
        if (hit != null && System.currentTimeMillis() < hit.expiresAt()) {
            return hit;
        }

        LinkedHashMap<String, String> allByNorm = new LinkedHashMap<>();
        addAlias(allByNorm, title);
        addAlias(allByNorm, clean);
        if (seedAliases != null) {
            for (String s : seedAliases) addAlias(allByNorm, s);
        }

        List<Future<List<String>>> futs = new ArrayList<>(3);
        futs.add(exec.submit(() -> fetchMangaUpdatesAliases(clean)));
        futs.add(exec.submit(() -> aniList != null ? aniList.findComicAliases(clean) : List.<String>of()));
        futs.add(exec.submit(() -> fetchMangaDexAliases(clean)));

        long deadline = System.currentTimeMillis() + 4500L;
        for (Future<List<String>> f : futs) {
            long rem = deadline - System.currentTimeMillis();
            if (rem <= 50L) { f.cancel(true); continue; }
            try {
                for (String a : f.get(rem, TimeUnit.MILLISECONDS)) {
                    addAlias(allByNorm, a);
                }
            } catch (Exception ignored) {
                f.cancel(true);
            }
        }

        List<String> all = new ArrayList<>(allByNorm.values());
        // Prioritize clean Latin/ASCII aliases for English comic sites (avoid junking searches with Hangul/Kanji unless nothing else exists)
        List<String> search = new ArrayList<>();
        for (String a : all) {
            if (search.size() >= 10) break;
            if (isMostlyLatin(a) && a.length() >= 2 && a.length() <= 90) {
                search.add(a);
            }
        }
        // Also add a shortened core-title variant (first 4 words) if primary title is long
        String[] words = norm(clean).split("\\s+");
        if (words.length > 4 && search.size() < 10) {
            String core = String.join(" ", Arrays.copyOf(words, 4));
            boolean exists = false;
            for (String s : search) {
                if (norm(s).equals(norm(core))) { exists = true; break; }
            }
            if (!exists) search.add(core);
        }
        if (search.isEmpty() && !clean.isEmpty()) search.add(clean);

        Entry entry = new Entry(System.currentTimeMillis() + CACHE_TTL_MS, all, search);
        cache.put(key, entry);
        return entry;
    }

    private static List<String> fetchMangaUpdatesAliases(String title) {
        List<String> out = new ArrayList<>();
        try {
            String body = Json.stringify(Map.of("search", title, "perpage", 3));
            String raw = HttpSupport.httpPostJson(MU_SEARCH, body, Duration.ofSeconds(4));
            Map<String, Object> root = Json.asMap(Json.parse(raw));
            List<Object> results = Json.asList(root.get("results"));
            if (results.isEmpty()) return out;

            String want = norm(title);
            Map<String, Object> bestRec = null;
            double bestScore = -1.0;
            for (Object obj : results) {
                Map<String, Object> rec = Json.asMap(Json.asMap(obj).get("record"));
                double sc = overlapScore(want, norm(Json.str(rec, "title")));
                if (sc > bestScore) { bestScore = sc; bestRec = rec; }
            }
            if (bestRec == null || bestScore < 0.65) return out;
            String recTitle = Json.str(bestRec, "title").trim();
            if (!recTitle.isEmpty()) out.add(recTitle);

            long sid = Json.numLong(bestRec.get("series_id"), 0L);
            if (sid <= 0L) return out;
            String dRaw = HttpSupport.httpGetText(MU_SERIES + sid, HttpSupport.APP_UA, "", "", Duration.ofSeconds(4));
            Map<String, Object> detail = Json.asMap(Json.parse(dRaw));
            for (Object aObj : Json.asList(detail.get("associated"))) {
                String at = Json.str(Json.asMap(aObj), "title").trim();
                if (!at.isEmpty()) out.add(at);
            }
        } catch (Exception ignored) {}
        return out;
    }

    private static List<String> fetchMangaDexAliases(String title) {
        List<String> out = new ArrayList<>();
        try {
            String url = MD_SEARCH + HttpSupport.urlEncode(title);
            String raw = HttpSupport.httpGetText(url, HttpSupport.APP_UA, "", "", Duration.ofSeconds(4));
            Map<String, Object> root = Json.asMap(Json.parse(raw));
            String want = norm(title);
            Map<String, Object> bestAttr = null;
            double bestScore = -1.0;
            for (Object obj : Json.asList(root.get("data"))) {
                Map<String, Object> attr = Json.asMap(Json.asMap(obj).get("attributes"));
                double sc = 0.0;
                for (Object v : Json.asMap(attr.get("title")).values()) {
                    sc = Math.max(sc, overlapScore(want, norm(Json.str(v))));
                }
                for (Object aObj : Json.asList(attr.get("altTitles"))) {
                    for (Object v : Json.asMap(aObj).values()) {
                        sc = Math.max(sc, overlapScore(want, norm(Json.str(v))));
                    }
                }
                if (sc > bestScore) { bestScore = sc; bestAttr = attr; }
            }
            if (bestAttr == null || bestScore < 0.65) return out;
            for (Object v : Json.asMap(bestAttr.get("title")).values()) {
                String s = Json.str(v).trim();
                if (!s.isEmpty()) out.add(s);
            }
            for (Object aObj : Json.asList(bestAttr.get("altTitles"))) {
                for (Object v : Json.asMap(aObj).values()) {
                    String s = Json.str(v).trim();
                    if (!s.isEmpty()) out.add(s);
                }
            }
        } catch (Exception ignored) {}
        return out;
    }

    private static void addAlias(LinkedHashMap<String, String> map, String raw) {
        if (raw == null) return;
        String clean = raw.trim();
        if (clean.length() < 2) return;
        String k = norm(clean);
        if (k.isEmpty()) return;
        map.putIfAbsent(k, clean);
    }

    public static String cleanTitle(String title) {
        if (title == null) return "";
        String s = title.replaceAll("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]", " ").replaceAll("\\s+", " ").trim();
        return s.isEmpty() ? title.trim() : s;
    }

    public static String norm(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    public static boolean isMostlyLatin(String s) {
        if (s == null || s.isEmpty()) return false;
        int latin = 0;
        int letters = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetter(c)) {
                letters++;
                if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= 0x00C0 && c <= 0x024F)) {
                    latin++;
                }
            }
        }
        return letters > 0 && ((double) latin / letters) >= 0.7;
    }

    private static final Set<String> STOPWORDS = Set.of(
        "the", "of", "a", "an", "to", "in", "on", "for", "with", "and", "or",
        "is", "are", "was", "were", "be", "my", "your", "his", "her", "its",
        "by", "at", "from", "as", "i", "s", "no", "na", "wa", "ga", "wo", "ni",
        "de", "mo", "official", "colored", "color", "webtoon", "manhwa", "manhua", "manga", "raw"
    );

    public static Set<String> contentTokens(String normStr) {
        Set<String> out = new LinkedHashSet<>();
        if (normStr == null || normStr.isEmpty()) return out;
        for (String tok : normStr.split("\\s+")) {
            if (tok.length() <= 1) continue;
            if (STOPWORDS.contains(tok)) continue;
            out.add(tok);
        }
        return out;
    }

    public static double overlapScore(String wantedNorm, String candNorm) {
        if (wantedNorm == null || candNorm == null || wantedNorm.isEmpty() || candNorm.isEmpty()) return 0.0;
        if (candNorm.equals(wantedNorm)) return 1.0;

        Set<String> wt = contentTokens(wantedNorm);
        Set<String> ct = contentTokens(candNorm);
        if (wt.isEmpty() || ct.isEmpty()) return 0.0;

        int hits = 0;
        for (String w : wt) if (ct.contains(w)) hits++;
        if (hits == 0) return 0.0;

        int minSize = Math.min(wt.size(), ct.size());
        int maxSize = Math.max(wt.size(), ct.size());
        int unionSize = wt.size() + ct.size() - hits;
        double jaccard = (double) hits / Math.max(1, unionSize);
        double contain = (double) hits / Math.max(1, minSize);

        // Require exact phrase containment to also share substantial distinctive content words
        if ((candNorm.contains(wantedNorm) || wantedNorm.contains(candNorm))
                && minSize >= 2 && hits == minSize && ((double) minSize / maxSize) >= 0.50) {
            return 0.90;
        }
        // Single-word titles must match the exact distinctive word set
        if (minSize == 1) {
            return (maxSize == 1 && hits == 1) ? 1.0 : 0.0;
        }
        // Multi-word titles MUST share at least 2 distinctive (non-stopword) words
        if (hits < 2) return 0.0;
        // High Jaccard similarity (true match / minor wording difference)
        if (jaccard >= 0.60) return jaccard;
        // Strong subset containment (e.g. subtitle omitted on mirror site)
        if (contain >= 0.80 && ((double) minSize / maxSize) >= 0.50) return contain * 0.82;
        return 0.0;
    }
}
