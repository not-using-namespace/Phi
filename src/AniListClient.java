import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cached AniList GraphQL client for rich anime/manga/manhwa discovery,
 * cover/banner art, synopsis, and cross-media adaptation relations.
 */
public final class AniListClient {
    private static final String ENDPOINT = "https://graphql.anilist.co";
    private static final long CACHE_TTL_MS = 5 * 60 * 1000L;

    public static final List<String> ANIME_GENRES = List.of(
        "Action", "Adventure", "Comedy", "Drama", "Ecchi", "Fantasy",
        "Horror", "Mahou Shoujo", "Mecha", "Music", "Mystery",
        "Psychological", "Romance", "Sci-Fi", "Slice of Life",
        "Sports", "Supernatural", "Thriller"
    );

    public static final List<String> ANIME_THEMES = List.of(
        "Academy", "Aliens", "Animals", "Cooking", "Crossdressing",
        "Delinquents", "Demons", "Genderswap", "Ghosts", "Gore",
        "Harem", "Historical", "Isekai", "Magic", "Martial Arts",
        "Military", "Monsters", "Ninja", "Office Workers", "Police",
        "Post-Apocalyptic", "Reincarnation", "Reverse Harem", "Samurai",
        "School Life", "Space", "Super Power", "Survival", "Time Travel",
        "Vampires", "Video Games", "Villainess", "Zombies"
    );

    private static final Set<String> ANIME_GENRE_SET;
    private static final Map<String, String> ANIME_TAG_ALIASES;
    static {
        Set<String> gs = new HashSet<>();
        for (String g : ANIME_GENRES) gs.add(g.toLowerCase(Locale.ROOT));
        ANIME_GENRE_SET = gs;
        Map<String, String> aliases = new LinkedHashMap<>();
        aliases.put("harem", "Female Harem");
        aliases.put("female harem", "Female Harem");
        aliases.put("reverse harem", "Male Harem");
        aliases.put("male harem", "Male Harem");
        aliases.put("mixed gender harem", "Mixed Gender Harem");
        aliases.put("girls' love", "Yuri");
        aliases.put("boys' love", "Yaoi");
        aliases.put("cooking", "Food");
        aliases.put("zombies", "Zombie");
        aliases.put("vampires", "Vampire");
        aliases.put("time travel", "Time Manipulation");
        aliases.put("school life", "School");
        aliases.put("office workers", "Work");
        aliases.put("regression", "Age Regression");
        aliases.put("age regression", "Age Regression");
        aliases.put("monsters", "Monster");
        aliases.put("magical girls", "Mahou Shoujo");
        aliases.put("academy", "School");
        aliases.put("delinquents", "Delinquents");
        aliases.put("video games", "Video Games");
        aliases.put("martial arts", "Martial Arts");
        aliases.put("post-apocalyptic", "Post-Apocalyptic");
        aliases.put("super power", "Super Power");
        ANIME_TAG_ALIASES = aliases;
    }

    public static String mapToAniListTag(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        if (t.isEmpty()) return "";
        String mapped = ANIME_TAG_ALIASES.get(t.toLowerCase(Locale.ROOT));
        return mapped != null ? mapped : t;
    }

    public static boolean isAnimeGenre(String name) {
        if (name == null) return false;
        return ANIME_GENRE_SET.contains(name.trim().toLowerCase(Locale.ROOT));
    }

    private record CacheEntry(long expiresAt, Object value) {}
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> trending(String type, String sort, int page, int perPage, String country)
            throws IOException, InterruptedException {
        String key = "trend|" + type + "|" + sort + "|" + page + "|" + perPage + "|" + country;
        Object cached = getCached(key);
        if (cached != null) return (List<Map<String, Object>>) cached;

        String countryArg = (country != null && !country.isBlank()) ? ", countryOfOrigin: \"" + country + "\"" : "";
        String gql = String.format(Locale.US, """
            query ($page: Int, $perPage: Int, $type: MediaType, $sort: [MediaSort]) {
              Page(page: $page, perPage: $perPage) {
                media(type: $type, sort: $sort, isAdult: false%s) {
                  id
                  idMal
                  title { english romaji native }
                  coverImage { extraLarge large color }
                  bannerImage
                  format
                  status
                  episodes
                  chapters
                  averageScore
                  seasonYear
                  countryOfOrigin
                  genres
                  description(asHtml: false)
                }
              }
            }
            """, countryArg);

        Map<String, Object> vars = Map.of(
            "page", page,
            "perPage", perPage,
            "type", type,
            "sort", List.of(sort)
        );
        Map<String, Object> res = query(gql, vars);
        List<Map<String, Object>> list = new ArrayList<>();
        for (Object obj : Json.asList(Json.path(res, "data", "Page", "media"))) {
            list.add(normalizeMedia(Json.asMap(obj)));
        }
        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, list));
        return list;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> detail(int id) throws IOException, InterruptedException {
        String key = "detail|" + id;
        Object cached = getCached(key);
        if (cached != null) return (Map<String, Object>) cached;

        String gql = """
            query ($id: Int) {
              Media(id: $id) {
                id
                idMal
                type
                title { english romaji native }
                coverImage { extraLarge large color }
                bannerImage
                format
                status
                episodes
                chapters
                duration
                averageScore
                popularity
                season
                seasonYear
                countryOfOrigin
                genres
                studios(isMain: true) { nodes { name } }
                nextAiringEpisode { episode timeUntilAiring airingAt }
                description(asHtml: false)
                relations {
                  edges {
                    relationType
                    node {
                      id
                      type
                      format
                      status
                      season
                      seasonYear
                      episodes
                      countryOfOrigin
                      title { english romaji }
                      coverImage { large }
                      bannerImage
                    }
                  }
                }
              }
            }
            """;
        Map<String, Object> res = query(gql, Map.of("id", id));
        Map<String, Object> raw = Json.asMap(Json.path(res, "data", "Media"));
        if (raw.isEmpty()) return Map.of();

        Map<String, Object> out = normalizeMedia(raw);
        List<String> studios = new ArrayList<>();
        for (Object st : Json.asList(Json.path(raw, "studios", "nodes"))) {
            String n = Json.str(Json.asMap(st), "name");
            if (!n.isEmpty()) studios.add(n);
        }
        out.put("studios", studios);
        out.put("nextAiringEpisode", raw.get("nextAiringEpisode"));

        List<Map<String, Object>> rels = new ArrayList<>();
        Map<Integer, Map<String, Object>> animeById = new LinkedHashMap<>();
        Map<Integer, Map<String, Object>> adaptationById = new LinkedHashMap<>();
        Map<String, Object> curMeta = normalizeRelationNode(raw, "CURRENT");
        if ("ANIME".equalsIgnoreCase(Json.str(raw, "type"))) {
            animeById.put(id, curMeta);
        }

        List<Integer> queue = new ArrayList<>();
        Set<Integer> visited = new HashSet<>();
        visited.add(id);

        for (Object eObj : Json.asList(Json.path(raw, "relations", "edges"))) {
            Map<String, Object> edge = Json.asMap(eObj);
            Map<String, Object> node = Json.asMap(edge.get("node"));
            String relType = Json.str(edge, "relationType");
            int nid = Json.numInt(node.get("id"), 0);
            if (nid <= 0) continue;
            String nType = Json.str(node, "type");
            if ("ADAPTATION".equals(relType) || "SOURCE".equals(relType) || "SEQUEL".equals(relType) || "PREQUEL".equals(relType)) {
                Map<String, Object> r = normalizeRelationNode(node, relType);
                rels.add(r);
                if (("PREQUEL".equals(relType) || "SEQUEL".equals(relType)) && "ANIME".equalsIgnoreCase(nType)) {
                    animeById.putIfAbsent(nid, r);
                    if (visited.add(nid)) queue.add(nid);
                } else if (("ADAPTATION".equals(relType) || "SOURCE".equals(relType)) && "MANGA".equalsIgnoreCase(nType)) {
                    adaptationById.putIfAbsent(nid, r);
                }
            }
        }

        // Walk remaining PREQUEL/SEQUEL hops so all seasons & Season-1 source manga/manhwa are discovered
        if ("ANIME".equalsIgnoreCase(Json.str(raw, "type")) && !queue.isEmpty()) {
            String hopGql = """
                query ($id: Int) {
                  Media(id: $id) {
                    id
                    relations {
                      edges {
                        relationType
                        node {
                          id
                          type
                          format
                          status
                          season
                          seasonYear
                          episodes
                          countryOfOrigin
                          title { english romaji }
                          coverImage { large }
                          bannerImage
                        }
                      }
                    }
                  }
                }
                """;
            int hops = 0;
            while (!queue.isEmpty() && hops < 8) {
                int nextId = queue.remove(0);
                hops++;
                try {
                    String hopKey = "relhop|" + nextId;
                    Object hopCached = getCached(hopKey);
                    Map<String, Object> hopRaw;
                    if (hopCached != null) {
                        hopRaw = (Map<String, Object>) hopCached;
                    } else {
                        Map<String, Object> hopRes = query(hopGql, Map.of("id", nextId));
                        hopRaw = Json.asMap(Json.path(hopRes, "data", "Media"));
                        if (!hopRaw.isEmpty()) {
                            cache.put(hopKey, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, hopRaw));
                        }
                    }
                    for (Object eObj : Json.asList(Json.path(hopRaw, "relations", "edges"))) {
                        Map<String, Object> edge = Json.asMap(eObj);
                        Map<String, Object> node = Json.asMap(edge.get("node"));
                        String relType = Json.str(edge, "relationType");
                        int nid = Json.numInt(node.get("id"), 0);
                        if (nid <= 0) continue;
                        String nType = Json.str(node, "type");
                        if (("PREQUEL".equals(relType) || "SEQUEL".equals(relType)) && "ANIME".equalsIgnoreCase(nType)) {
                            animeById.putIfAbsent(nid, normalizeRelationNode(node, relType));
                            if (visited.add(nid) && animeById.size() < 16) queue.add(nid);
                        } else if (("ADAPTATION".equals(relType) || "SOURCE".equals(relType)) && "MANGA".equalsIgnoreCase(nType)) {
                            adaptationById.putIfAbsent(nid, normalizeRelationNode(node, relType));
                        }
                    }
                } catch (Exception ignored) {
                    // Best-effort chain expansion; keep what we already found
                }
            }
        }

        // Only include available/released anime seasons (exclude NOT_YET_RELEASED / CANCELLED)
        List<Map<String, Object>> animeSeasons = new ArrayList<>();
        for (Map<String, Object> a : animeById.values()) {
            String st = Json.str(a, "status").toUpperCase(Locale.ROOT);
            if ("NOT_YET_RELEASED".equals(st) || "CANCELLED".equals(st)) continue;
            Map<String, Object> copy = new LinkedHashMap<>(a);
            copy.put("isCurrent", Json.numInt(a.get("id"), 0) == id);
            animeSeasons.add(copy);
        }
        animeSeasons.sort((a, b) -> {
            int ya = Json.numInt(a.get("seasonYear"), 0);
            int yb = Json.numInt(b.get("seasonYear"), 0);
            if (ya == 0) ya = 9999;
            if (yb == 0) yb = 9999;
            if (ya != yb) return Integer.compare(ya, yb);
            int sa = seasonOrderIndex(Json.str(a, "season"));
            int sb = seasonOrderIndex(Json.str(b, "season"));
            if (sa != sb) return Integer.compare(sa, sb);
            return Integer.compare(Json.numInt(a.get("id"), 0), Json.numInt(b.get("id"), 0));
        });
        int tvSeasonIdx = 0;
        for (Map<String, Object> a : animeSeasons) {
            String fmt = Json.str(a, "format").toUpperCase(Locale.ROOT);
            if ("TV".equals(fmt) || "TV_SHORT".equals(fmt) || "ONA".equals(fmt)) {
                tvSeasonIdx++;
                a.put("seasonNumber", tvSeasonIdx);
            }
        }

        // Sort adaptations: Manga/Manhwa/Manhua before Light Novel
        List<Map<String, Object>> adaptations = new ArrayList<>(adaptationById.values());
        adaptations.sort((a, b) -> {
            int na = "NOVEL".equalsIgnoreCase(Json.str(a, "format")) ? 1 : 0;
            int nb = "NOVEL".equalsIgnoreCase(Json.str(b, "format")) ? 1 : 0;
            if (na != nb) return Integer.compare(na, nb);
            return Integer.compare(Json.numInt(a.get("id"), 0), Json.numInt(b.get("id"), 0));
        });

        out.put("relations", rels);
        out.put("animeSeasons", animeSeasons);
        out.put("adaptations", adaptations);
        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    private static int seasonOrderIndex(String season) {
        if (season == null) return 9;
        String s = season.toUpperCase(Locale.ROOT);
        if ("WINTER".equals(s)) return 1;
        if ("SPRING".equals(s)) return 2;
        if ("SUMMER".equals(s)) return 3;
        if ("FALL".equals(s)) return 4;
        return 9;
    }

    private static Map<String, Object> normalizeRelationNode(Map<String, Object> node, String relType) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("relationType", relType == null ? "" : relType);
        r.put("id", Json.numInt(node.get("id"), 0));
        r.put("type", Json.str(node, "type"));
        r.put("format", Json.str(node, "format"));
        r.put("status", Json.str(node, "status"));
        r.put("season", Json.str(node, "season"));
        r.put("seasonYear", Json.numInt(node.get("seasonYear"), 0));
        r.put("episodeCount", Json.numInt(node.get("episodes"), 0));
        r.put("countryOfOrigin", Json.str(node, "countryOfOrigin"));
        Map<String, Object> t = Json.asMap(node.get("title"));
        String eng = Json.str(t, "english");
        String rom = Json.str(t, "romaji");
        r.put("title", !eng.isEmpty() ? eng : rom);
        Map<String, Object> cov = Json.asMap(node.get("coverImage"));
        String covUrl = Json.str(cov, "extraLarge");
        if (covUrl.isEmpty()) covUrl = Json.str(cov, "large");
        r.put("coverUrl", covUrl);
        r.put("bannerUrl", Json.str(node, "bannerImage"));
        return r;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> findAnimeAdaptationByTitle(String title) throws IOException, InterruptedException {
        if (title == null || title.isBlank()) return Map.of();
        String key = "adaptTitle|" + title.toLowerCase(Locale.ROOT).trim();
        Object cached = getCached(key);
        if (cached != null) return (Map<String, Object>) cached;

        String gql = """
            query ($search: String) {
              Media(search: $search, type: MANGA) {
                id
                title { english romaji }
                relations {
                  edges {
                    relationType
                    node {
                      id
                      type
                      format
                      status
                      title { english romaji }
                      coverImage { large }
                    }
                  }
                }
              }
            }
            """;
        Map<String, Object> res = query(gql, Map.of("search", title.trim()));
        Map<String, Object> media = Json.asMap(Json.path(res, "data", "Media"));
        Map<String, Object> out = new LinkedHashMap<>();
        if (!media.isEmpty()) {
            List<Map<String, Object>> rels = new ArrayList<>();
            for (Object eObj : Json.asList(Json.path(media, "relations", "edges"))) {
                Map<String, Object> edge = Json.asMap(eObj);
                Map<String, Object> node = Json.asMap(edge.get("node"));
                String relType = Json.str(edge, "relationType");
                if (("ADAPTATION".equals(relType) || "SOURCE".equals(relType))
                        && "ANIME".equalsIgnoreCase(Json.str(node, "type"))) {
                    Map<String, Object> r = new LinkedHashMap<>();
                    r.put("relationType", relType);
                    r.put("id", Json.numInt(node.get("id"), 0));
                    r.put("type", "ANIME");
                    r.put("format", Json.str(node, "format"));
                    r.put("status", Json.str(node, "status"));
                    Map<String, Object> t = Json.asMap(node.get("title"));
                    r.put("title", !Json.str(t, "english").isEmpty() ? Json.str(t, "english") : Json.str(t, "romaji"));
                    r.put("coverUrl", Json.str(Json.asMap(node.get("coverImage")), "large"));
                    rels.add(r);
                }
            }
            out.put("relations", rels);
        }
        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    @SuppressWarnings("unchecked")
    public List<String> findComicAliases(String title) {
        if (title == null || title.trim().isEmpty()) return List.of();
        String key = "comicAlias|" + title.toLowerCase(Locale.ROOT).trim();
        Object cached = getCached(key);
        if (cached instanceof List<?> l) return (List<String>) l;
        List<String> out = new ArrayList<>();
        try {
            String gql = """
                query ($search: String) {
                  Media(search: $search, type: MANGA) {
                    title { english romaji native }
                    synonyms
                  }
                }
                """;
            Map<String, Object> res = query(gql, Map.of("search", title.trim()));
            Map<String, Object> media = Json.asMap(Json.path(res, "data", "Media"));
            if (!media.isEmpty()) {
                Map<String, Object> t = Json.asMap(media.get("title"));
                for (String k : new String[]{ "english", "romaji", "native" }) {
                    String v = Json.str(t, k).trim();
                    if (!v.isEmpty()) out.add(v);
                }
                for (Object s : Json.asList(media.get("synonyms"))) {
                    String v = Json.str(s).trim();
                    if (!v.isEmpty()) out.add(v);
                }
            }
        } catch (Exception ignored) {}
        cache.put(key, new CacheEntry(System.currentTimeMillis() + (60L * 60L * 1000L), out));
        return out;
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> suggestAnime(String search, int limit) throws IOException, InterruptedException {
        String clean = search == null ? "" : search.trim();
        if (clean.isEmpty()) return List.of();
        int safeLimit = Math.max(1, Math.min(limit, 12));
        String key = "suggest|ANIME|" + clean.toLowerCase(Locale.ROOT) + "|" + safeLimit;
        Object cached = getCached(key);
        if (cached != null) return (List<Map<String, Object>>) cached;

        String gql = """
            query ($search: String, $perPage: Int) {
              Page(page: 1, perPage: $perPage) {
                media(search: $search, type: ANIME, sort: [SEARCH_MATCH, POPULARITY_DESC], isAdult: false) {
                  id
                  idMal
                  type
                  format
                  status
                  episodes
                  averageScore
                  seasonYear
                  countryOfOrigin
                  title { romaji english native }
                  coverImage { extraLarge large color }
                }
              }
            }
            """;
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("search", clean);
        vars.put("perPage", safeLimit);

        Map<String, Object> root = query(gql, vars);
        Map<String, Object> data = Json.asMap(root.get("data"));
        Map<String, Object> pageData = Json.asMap(data.get("Page"));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object item : Json.asList(pageData.get("media"))) {
            Map<String, Object> norm = normalizeMedia(Json.asMap(item));
            norm.put("mediaType", "anime");
            out.add(norm);
        }
        cache.put(key, new CacheEntry(System.currentTimeMillis() + 2 * 60 * 1000L, out));
        return out;
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> weeklySchedule(long startEpochSec, long endEpochSec)
            throws IOException, InterruptedException {
        long s = Math.max(0L, startEpochSec);
        long e = Math.max(s + 3600L, endEpochSec);
        // Bucket key by hour-boundary range for high cache hit rate
        String cacheKey = "weekSched|" + (s / 3600L) + "|" + (e / 3600L);
        Object cached = getCached(cacheKey);
        if (cached != null) return (List<Map<String, Object>>) cached;

        String gql = """
            query ($page: Int, $s: Int, $e: Int) {
              Page(page: $page, perPage: 50) {
                pageInfo { hasNextPage }
                airingSchedules(airingAt_greater: $s, airingAt_lesser: $e, sort: TIME) {
                  id
                  episode
                  airingAt
                  timeUntilAiring
                  media {
                    id
                    idMal
                    isAdult
                    format
                    episodes
                    averageScore
                    title { english romaji native }
                    coverImage { large color }
                  }
                }
              }
            }
            """;

        List<Map<String, Object>> all = new ArrayList<>();
        Map<String, Object> pg1 = query(gql, Map.of("page", 1, "s", (int) s, "e", (int) e));
        Map<String, Object> pageObj1 = Json.asMap(Json.path(pg1, "data", "Page"));
        appendScheduleEntries(all, pageObj1);
        boolean hasNext = Json.boolVal(Json.path(pageObj1, "pageInfo", "hasNextPage"), false);
        if (hasNext) {
            var f2 = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                try { return query(gql, Map.of("page", 2, "s", (int) s, "e", (int) e)); }
                catch (Exception ex) { return Map.<String, Object>of(); }
            });
            var f3 = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                try { return query(gql, Map.of("page", 3, "s", (int) s, "e", (int) e)); }
                catch (Exception ex) { return Map.<String, Object>of(); }
            });
            Map<String, Object> pageObj2 = Json.asMap(Json.path(f2.join(), "data", "Page"));
            appendScheduleEntries(all, pageObj2);
            if (Json.boolVal(Json.path(pageObj2, "pageInfo", "hasNextPage"), false)) {
                Map<String, Object> pageObj3 = Json.asMap(Json.path(f3.join(), "data", "Page"));
                appendScheduleEntries(all, pageObj3);
            }
        }
        cache.put(cacheKey, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, all));
        return all;
    }

    private static void appendScheduleEntries(List<Map<String, Object>> dest, Map<String, Object> pageObj) {
        for (Object itemObj : Json.asList(pageObj.get("airingSchedules"))) {
            Map<String, Object> sc = Json.asMap(itemObj);
            Map<String, Object> media = Json.asMap(sc.get("media"));
            if (media.isEmpty() || Boolean.TRUE.equals(media.get("isAdult"))) continue;
            dest.add(normalizeScheduleEntry(sc, media));
        }
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> upcomingCountdowns(int limit) throws IOException, InterruptedException {
        int safeLim = Math.max(4, Math.min(limit, 36));
        String cacheKey = "upcoming|" + safeLim;
        Object cached = getCached(cacheKey);
        if (cached != null) return (List<Map<String, Object>>) cached;

        long nowSec = System.currentTimeMillis() / 1000L;
        long endSec = nowSec + 7L * 86400L;
        String gql = """
            query ($s: Int, $e: Int, $perPage: Int) {
              Page(page: 1, perPage: $perPage) {
                airingSchedules(airingAt_greater: $s, airingAt_lesser: $e, sort: TIME) {
                  id
                  episode
                  airingAt
                  timeUntilAiring
                  media {
                    id
                    idMal
                    isAdult
                    format
                    episodes
                    averageScore
                    title { english romaji native }
                    coverImage { large color }
                  }
                }
              }
            }
            """;
        Map<String, Object> res = query(gql, Map.of("s", (int) nowSec, "e", (int) endSec, "perPage", 36));
        List<Map<String, Object>> out = new ArrayList<>();
        Set<Integer> seenAnime = new HashSet<>();
        for (Object itemObj : Json.asList(Json.path(res, "data", "Page", "airingSchedules"))) {
            Map<String, Object> sc = Json.asMap(itemObj);
            Map<String, Object> media = Json.asMap(sc.get("media"));
            if (media.isEmpty() || Boolean.TRUE.equals(media.get("isAdult"))) continue;
            int alId = Json.numInt(media.get("id"), 0);
            if (alId > 0 && !seenAnime.add(alId)) continue;
            out.add(normalizeScheduleEntry(sc, media));
            if (out.size() >= safeLim) break;
        }
        cache.put(cacheKey, new CacheEntry(System.currentTimeMillis() + 2 * 60 * 1000L, out));
        return out;
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> searchSchedule(String query) throws IOException, InterruptedException {
        String clean = query == null ? "" : query.trim();
        if (clean.isEmpty()) return upcomingCountdowns(24);
        String cacheKey = "searchSched|" + clean.toLowerCase(Locale.ROOT);
        Object cached = getCached(cacheKey);
        if (cached != null) return (List<Map<String, Object>>) cached;

        String gql = """
            query ($search: String) {
              Page(page: 1, perPage: 16) {
                media(search: $search, type: ANIME, sort: [SEARCH_MATCH, POPULARITY_DESC], isAdult: false) {
                  id
                  idMal
                  format
                  status
                  episodes
                  averageScore
                  title { english romaji native }
                  coverImage { large color }
                  nextAiringEpisode { episode airingAt timeUntilAiring }
                }
              }
            }
            """;
        Map<String, Object> res = query(gql, Map.of("search", clean));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object mObj : Json.asList(Json.path(res, "data", "Page", "media"))) {
            Map<String, Object> m = Json.asMap(mObj);
            Map<String, Object> nextEp = Json.asMap(m.get("nextAiringEpisode"));
            if (nextEp.isEmpty()) continue;
            out.add(normalizeScheduleEntry(nextEp, m));
        }
        out.sort(Comparator.comparingLong(a -> Json.numLong(a.get("airingAt"), Long.MAX_VALUE)));
        cache.put(cacheKey, new CacheEntry(System.currentTimeMillis() + 3 * 60 * 1000L, out));
        return out;
    }

    private static Map<String, Object> normalizeScheduleEntry(Map<String, Object> sched, Map<String, Object> media) {
        Map<String, Object> titleMap = Json.asMap(media.get("title"));
        String eng = Json.str(titleMap, "english");
        String rom = Json.str(titleMap, "romaji");
        String nat = Json.str(titleMap, "native");
        String display = !eng.isEmpty() ? eng : (!rom.isEmpty() ? rom : nat);
        long airingAt = Json.numLong(sched.get("airingAt"), 0L);
        String iso = airingAt > 0 ? java.time.Instant.ofEpochSecond(airingAt).toString() : "";

        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("anilistId", Json.numInt(media.get("id"), 0));
        entry.put("malId", Json.numInt(media.get("idMal"), 0));
        entry.put("mediaType", "anime");
        entry.put("title", display);
        entry.put("romajiTitle", rom);
        entry.put("format", Json.str(media, "format").isEmpty() ? "TV" : Json.str(media, "format"));
        entry.put("episode", Json.numInt(sched.get("episode"), 1));
        entry.put("episodes", Json.numInt(media.get("episodes"), 0));
        entry.put("averageScore", Json.numInt(media.get("averageScore"), 0));
        entry.put("airingAt", airingAt);
        entry.put("airingIso", iso);
        entry.put("subTime", iso);
        entry.put("jpnTime", iso);
        entry.put("timeUntilAiring", Json.numLong(sched.get("timeUntilAiring"), 0L));
        entry.put("coverUrl", Json.str(Json.asMap(media.get("coverImage")), "large"));
        entry.put("imageUrl", Json.str(Json.asMap(media.get("coverImage")), "large"));
        entry.put("status", "Airing");
        entry.put("subExists", true);
        return entry;
    }

    private Map<String, Object> query(String gql, Map<String, Object> vars) throws IOException, InterruptedException {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("query", gql);
        payload.put("variables", vars);
        String raw = HttpSupport.httpPostJson(ENDPOINT, Json.stringify(payload), Duration.ofSeconds(15));
        return Json.asMap(Json.parse(raw));
    }

    private static Map<String, Object> normalizeMedia(Map<String, Object> m) {
        Map<String, Object> titleMap = Json.asMap(m.get("title"));
        String english = Json.str(titleMap, "english");
        String romaji = Json.str(titleMap, "romaji");
        String nativeTitle = Json.str(titleMap, "native");
        String display = !english.isEmpty() ? english : (!romaji.isEmpty() ? romaji : nativeTitle);

        Map<String, Object> cover = Json.asMap(m.get("coverImage"));
        String coverUrl = !Json.str(cover, "extraLarge").isEmpty() ? Json.str(cover, "extraLarge") : Json.str(cover, "large");
        long updSec = Json.numLong(m.get("updatedAt"), 0L);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("anilistId", Json.numInt(m.get("id"), 0));
        out.put("malId", Json.numInt(m.get("idMal"), 0));
        out.put("aniListType", Json.str(m, "type"));
        out.put("title", display);
        out.put("romajiTitle", romaji);
        out.put("nativeTitle", nativeTitle);
        out.put("coverUrl", coverUrl);
        out.put("coverColor", Json.str(cover, "color"));
        out.put("bannerUrl", Json.str(m, "bannerImage"));
        out.put("format", Json.str(m, "format"));
        out.put("status", Json.str(m, "status"));
        out.put("season", Json.str(m, "season"));
        out.put("sourceMaterial", Json.str(m, "source"));
        out.put("popularity", Json.numInt(m.get("popularity"), 0));
        out.put("episodeCount", Json.numInt(m.get("episodes"), 0));
        out.put("chapterCount", Json.numInt(m.get("chapters"), 0));
        out.put("averageScore", Json.numInt(m.get("averageScore"), 0));
        out.put("seasonYear", Json.numInt(m.get("seasonYear"), 0));
        out.put("countryOfOrigin", Json.str(m, "countryOfOrigin"));
        out.put("genres", Json.asList(m.get("genres")));
        out.put("description", cleanHtml(Json.str(m, "description")));
        if (updSec > 0L) out.put("updatedAt", updSec * 1000L);
        Map<String, Object> nextEp = Json.asMap(m.get("nextAiringEpisode"));
        if (!nextEp.isEmpty()) out.put("nextAiringEpisode", nextEp);
        return out;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> browseAnime(Map<String, String> filters, Set<Integer> excludeIds)
            throws IOException, InterruptedException {
        Map<String, String> f = filters == null ? Collections.emptyMap() : filters;
        int page = Math.max(1, parseIntSafe(f.get("page"), 1));
        int limit = Math.max(1, Math.min(36, parseIntSafe(f.get("limit"), 24)));
        String qText = trimSafe(f.get("q"));
        String genreCsv = trimSafe(f.get("genre"));
        if (genreCsv.isEmpty()) genreCsv = trimSafe(f.get("genres"));
        String excludeGenreCsv = trimSafe(f.get("excludeGenre"));
        if (excludeGenreCsv.isEmpty()) excludeGenreCsv = trimSafe(f.get("excludeGenres"));
        String season = trimSafe(f.get("season")).toUpperCase(Locale.ROOT);
        int year = parseIntSafe(f.get("year"), 0);
        String format = trimSafe(f.get("type")).toUpperCase(Locale.ROOT);
        if (format.isEmpty()) format = trimSafe(f.get("format")).toUpperCase(Locale.ROOT);
        String status = trimSafe(f.get("status")).toUpperCase(Locale.ROOT);
        String source = trimSafe(f.get("source")).toUpperCase(Locale.ROOT);
        String sortRaw = trimSafe(f.get("sort")).toUpperCase(Locale.ROOT);
        int scoreMin = parseIntSafe(f.get("scoreMin"), 0);
        if (scoreMin <= 0) {
            String rStr = trimSafe(f.get("rating"));
            if (!rStr.isEmpty()) {
                try {
                    double rv = Double.parseDouble(rStr.replace("+", ""));
                    scoreMin = rv <= 10.0 ? (int) Math.round(rv * 10.0) : (int) Math.round(rv);
                } catch (NumberFormatException ignored) {}
            }
        }
        int epMin = parseIntSafe(f.get("epMin"), 0);
        int epMax = parseIntSafe(f.get("epMax"), 0);
        String epRange = trimSafe(f.get("epRange"));
        if (!epRange.isEmpty() && epMin <= 0 && epMax <= 0) {
            switch (epRange) {
                case "1" -> { epMin = 1; epMax = 1; }
                case "1-12" -> { epMin = 1; epMax = 12; }
                case "13-26" -> { epMin = 13; epMax = 26; }
                case "27-50" -> { epMin = 27; epMax = 50; }
                case "51+" -> { epMin = 51; epMax = 0; }
                default -> {}
            }
        }

        List<String> genreIn = new ArrayList<>();
        List<String> tagIn = new ArrayList<>();
        for (String item : splitCsv(genreCsv)) {
            if (isAnimeGenre(item)) genreIn.add(canonicalGenre(item));
            else {
                String t = mapToAniListTag(item);
                if (!t.isEmpty() && !tagIn.contains(t)) tagIn.add(t);
            }
        }
        List<String> genreNotIn = new ArrayList<>();
        List<String> tagNotIn = new ArrayList<>();
        for (String item : splitCsv(excludeGenreCsv)) {
            if (isAnimeGenre(item)) genreNotIn.add(canonicalGenre(item));
            else {
                String t = mapToAniListTag(item);
                if (!t.isEmpty() && !tagNotIn.contains(t)) tagNotIn.add(t);
            }
        }

        List<Integer> exclList = new ArrayList<>();
        if (excludeIds != null && !excludeIds.isEmpty()) {
            for (Integer id : excludeIds) {
                if (id != null && id > 0) exclList.add(id);
                if (exclList.size() >= 250) break;
            }
            Collections.sort(exclList);
        }

        String sortEnum = switch (sortRaw) {
            case "POPULARITY", "POPULARITY_DESC", "POPULAR" -> "POPULARITY_DESC";
            case "SCORE", "SCORE_DESC", "RATING" -> "SCORE_DESC";
            case "START_DATE", "START_DATE_DESC", "NEWEST" -> "START_DATE_DESC";
            case "UPDATED", "UPDATED_AT_DESC", "LATEST" -> "UPDATED_AT_DESC";
            case "FAVOURITES", "FAVOURITES_DESC" -> "FAVOURITES_DESC";
            case "TITLE", "TITLE_ROMAJI" -> "TITLE_ROMAJI";
            case "DEFAULT" -> qText.isEmpty() ? "TRENDING_DESC" : "SEARCH_MATCH";
            default -> "TRENDING_DESC";
        };
        List<String> sortList = new ArrayList<>();
        if (!qText.isEmpty() && "DEFAULT".equals(sortRaw)) {
            sortList.add("SEARCH_MATCH");
            sortList.add("POPULARITY_DESC");
        } else {
            sortList.add(sortEnum);
        }

        String cacheKey = "browseAnime|" + page + "|" + limit + "|" + qText.toLowerCase(Locale.ROOT)
            + "|" + genreIn + "|" + tagIn + "|" + genreNotIn + "|" + tagNotIn
            + "|" + season + "|" + year + "|" + format + "|" + status + "|" + source
            + "|" + scoreMin + "|" + epMin + "|" + epMax + "|" + sortList + "|" + exclList.hashCode() + "|" + exclList.size();
        Object cached = getCached(cacheKey);
        if (cached != null) return (Map<String, Object>) cached;

        StringBuilder varDefs = new StringBuilder("$page: Int, $perPage: Int, $sort: [MediaSort]");
        StringBuilder args = new StringBuilder("type: ANIME, isAdult: false, sort: $sort");
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("page", page);
        vars.put("perPage", limit);
        vars.put("sort", sortList);

        if (!qText.isEmpty()) {
            varDefs.append(", $search: String");
            args.append(", search: $search");
            vars.put("search", qText);
        }
        if (!genreIn.isEmpty()) {
            varDefs.append(", $genreIn: [String]");
            args.append(", genre_in: $genreIn");
            vars.put("genreIn", genreIn);
        }
        if (!tagIn.isEmpty()) {
            varDefs.append(", $tagIn: [String]");
            args.append(", tag_in: $tagIn");
            vars.put("tagIn", tagIn);
        }
        if (!genreNotIn.isEmpty()) {
            varDefs.append(", $genreNotIn: [String]");
            args.append(", genre_not_in: $genreNotIn");
            vars.put("genreNotIn", genreNotIn);
        }
        if (!tagNotIn.isEmpty()) {
            varDefs.append(", $tagNotIn: [String]");
            args.append(", tag_not_in: $tagNotIn");
            vars.put("tagNotIn", tagNotIn);
        }
        if (!season.isEmpty() && List.of("WINTER", "SPRING", "SUMMER", "FALL").contains(season)) {
            varDefs.append(", $season: MediaSeason");
            args.append(", season: $season");
            vars.put("season", season);
        }
        if (year >= 1940 && year <= 2035) {
            varDefs.append(", $seasonYear: Int");
            args.append(", seasonYear: $seasonYear");
            vars.put("seasonYear", year);
        }
        if (!format.isEmpty() && List.of("TV", "TV_SHORT", "MOVIE", "OVA", "ONA", "SPECIAL", "MUSIC").contains(format)) {
            varDefs.append(", $format: MediaFormat");
            args.append(", format: $format");
            vars.put("format", format);
        }
        if (!status.isEmpty() && List.of("RELEASING", "FINISHED", "NOT_YET_RELEASED", "CANCELLED", "HIATUS").contains(status)) {
            varDefs.append(", $status: MediaStatus");
            args.append(", status: $status");
            vars.put("status", status);
        }
        if (!source.isEmpty() && List.of("ORIGINAL", "MANGA", "LIGHT_NOVEL", "VISUAL_NOVEL", "VIDEO_GAME", "OTHER", "NOVEL", "DOUJINSHI", "ANIME", "WEB_NOVEL", "LIVE_ACTION", "GAME", "COMIC", "MULTIMEDIA_PROJECT", "PICTURE_BOOK").contains(source)) {
            varDefs.append(", $source: MediaSource");
            args.append(", source: $source");
            vars.put("source", source);
        }
        if (scoreMin > 0) {
            int gt = Math.max(0, scoreMin - 1);
            varDefs.append(", $scoreGt: Int");
            args.append(", averageScore_greater: $scoreGt");
            vars.put("scoreGt", gt);
        }
        if (epMin > 0) {
            varDefs.append(", $epGt: Int");
            args.append(", episodes_greater: $epGt");
            vars.put("epGt", Math.max(0, epMin - 1));
        }
        if (epMax > 0) {
            varDefs.append(", $epLt: Int");
            args.append(", episodes_lesser: $epLt");
            vars.put("epLt", epMax + 1);
        }
        if (!exclList.isEmpty()) {
            varDefs.append(", $excl: [Int]");
            args.append(", id_not_in: $excl");
            vars.put("excl", exclList);
        }

        String gql = "query (" + varDefs + ") {\n"
            + "  Page(page: $page, perPage: $perPage) {\n"
            + "    pageInfo { total currentPage lastPage hasNextPage }\n"
            + "    media(" + args + ") {\n"
            + "      id idMal type\n"
            + "      title { english romaji native }\n"
            + "      coverImage { extraLarge large color }\n"
            + "      bannerImage format status season seasonYear source popularity updatedAt\n"
            + "      episodes chapters averageScore countryOfOrigin genres description(asHtml: false)\n"
            + "      nextAiringEpisode { episode airingAt timeUntilAiring }\n"
            + "    }\n"
            + "  }\n"
            + "}";

        Map<String, Object> res = query(gql, vars);
        Map<String, Object> pageObj = Json.asMap(Json.path(res, "data", "Page"));
        Map<String, Object> pageInfo = Json.asMap(pageObj.get("pageInfo"));
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object obj : Json.asList(pageObj.get("media"))) {
            Map<String, Object> item = normalizeMedia(Json.asMap(obj));
            if (scoreMin > 0 && Json.numInt(item.get("averageScore"), 0) < scoreMin) continue;
            item.put("mediaType", "anime");
            items.add(item);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", items);
        out.put("page", page);
        out.put("limit", limit);
        out.put("total", Json.numInt(pageInfo.get("total"), items.size()));
        out.put("hasNextPage", Json.boolVal(pageInfo.get("hasNextPage"), items.size() >= limit));
        out.put("source", "anilist");
        cache.put(cacheKey, new CacheEntry(System.currentTimeMillis() + 4 * 60 * 1000L, out));
        return out;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Integer> resolveMediaIdsByTitle(List<String> titles, String mediaType)
            throws IOException, InterruptedException {
        Map<String, Integer> result = new LinkedHashMap<>();
        if (titles == null || titles.isEmpty()) return result;
        String mType = "ANIME".equalsIgnoreCase(mediaType) ? "ANIME" : "MANGA";

        List<String> toFetch = new ArrayList<>();
        for (String t : titles) {
            String clean = trimSafe(t);
            if (clean.isEmpty()) continue;
            String ck = "resId|" + mType + "|" + clean.toLowerCase(Locale.ROOT);
            Object cached = getCached(ck);
            if (cached instanceof Integer cid) {
                if (cid > 0) result.put(clean, cid);
            } else if (!toFetch.contains(clean) && toFetch.size() < 12) {
                toFetch.add(clean);
            }
        }
        if (toFetch.isEmpty()) return result;

        StringBuilder varDefs = new StringBuilder();
        StringBuilder fields = new StringBuilder();
        Map<String, Object> vars = new LinkedHashMap<>();
        for (int i = 0; i < toFetch.size(); i++) {
            if (i > 0) varDefs.append(", ");
            varDefs.append("$s").append(i).append(": String");
            fields.append("  m").append(i).append(": Media(search: $s").append(i)
                .append(", type: ").append(mType).append(") { id }\n");
            vars.put("s" + i, toFetch.get(i));
        }
        String gql = "query (" + varDefs + ") {\n" + fields + "}";
        Map<String, Object> res = query(gql, vars);
        Map<String, Object> data = Json.asMap(res.get("data"));
        long ttl = 6L * 60L * 60L * 1000L;
        for (int i = 0; i < toFetch.size(); i++) {
            String clean = toFetch.get(i);
            int id = Json.numInt(Json.asMap(data.get("m" + i)).get("id"), 0);
            cache.put("resId|" + mType + "|" + clean.toLowerCase(Locale.ROOT), new CacheEntry(System.currentTimeMillis() + ttl, id));
            if (id > 0) result.put(clean, id);
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    public Map<Integer, Map<String, Object>> mediaSignalsAndRecs(List<Integer> seedIds, String mediaType)
            throws IOException, InterruptedException {
        Map<Integer, Map<String, Object>> out = new LinkedHashMap<>();
        if (seedIds == null || seedIds.isEmpty()) return out;
        String mType = "ANIME".equalsIgnoreCase(mediaType) ? "ANIME" : "MANGA";

        List<Integer> unique = new ArrayList<>();
        for (Integer id : seedIds) {
            if (id != null && id > 0 && !unique.contains(id)) unique.add(id);
            if (unique.size() >= 8) break;
        }
        if (unique.isEmpty()) return out;
        List<Integer> sorted = new ArrayList<>(unique);
        Collections.sort(sorted);
        String cacheKey = "sigRecs|" + mType + "|" + sorted;
        Object cached = getCached(cacheKey);
        if (cached != null) return (Map<Integer, Map<String, Object>>) cached;

        StringBuilder varDefs = new StringBuilder();
        StringBuilder fields = new StringBuilder();
        Map<String, Object> vars = new LinkedHashMap<>();
        for (int i = 0; i < unique.size(); i++) {
            if (i > 0) varDefs.append(", ");
            varDefs.append("$id").append(i).append(": Int");
            vars.put("id" + i, unique.get(i));
            fields.append("  s").append(i).append(": Media(id: $id").append(i).append(", type: ").append(mType).append(") {\n")
                .append("    id countryOfOrigin genres\n")
                .append("    title { english romaji }\n")
                .append("    tags { name rank isGeneralSpoiler isMediaSpoiler isAdult }\n")
                .append("    staff(perPage: 4, sort: [RELEVANCE]) { nodes { name { full } } }\n")
                .append("    recommendations(perPage: 12, sort: [RATING_DESC]) {\n")
                .append("      nodes {\n")
                .append("        rating\n")
                .append("        mediaRecommendation {\n")
                .append("          id idMal type format status isAdult countryOfOrigin\n")
                .append("          title { english romaji native }\n")
                .append("          coverImage { extraLarge large color }\n")
                .append("          episodes chapters averageScore seasonYear popularity updatedAt genres\n")
                .append("          tags { name rank isGeneralSpoiler isMediaSpoiler isAdult }\n")
                .append("          description(asHtml: false)\n")
                .append("        }\n")
                .append("      }\n")
                .append("    }\n")
                .append("  }\n");
        }
        String gql = "query (" + varDefs + ") {\n" + fields + "}";
        Map<String, Object> res = query(gql, vars);
        Map<String, Object> data = Json.asMap(res.get("data"));
        for (int i = 0; i < unique.size(); i++) {
            Map<String, Object> m = Json.asMap(data.get("s" + i));
            if (m.isEmpty()) continue;
            int id = Json.numInt(m.get("id"), unique.get(i));
            Map<String, Object> sig = new LinkedHashMap<>();
            sig.put("id", id);
            sig.put("countryOfOrigin", Json.str(m, "countryOfOrigin"));
            sig.put("genres", Json.asList(m.get("genres")));
            Map<String, Object> tm = Json.asMap(m.get("title"));
            sig.put("title", !Json.str(tm, "english").isEmpty() ? Json.str(tm, "english") : Json.str(tm, "romaji"));

            List<Map<String, Object>> tags = new ArrayList<>();
            for (Object tObj : Json.asList(m.get("tags"))) {
                Map<String, Object> tg = Json.asMap(tObj);
                if (Json.boolVal(tg.get("isAdult"), false)
                        || Json.boolVal(tg.get("isGeneralSpoiler"), false)
                        || Json.boolVal(tg.get("isMediaSpoiler"), false)) continue;
                int rank = Json.numInt(tg.get("rank"), 0);
                if (rank < 45) continue;
                String tName = Json.str(tg, "name");
                if (!tName.isEmpty()) tags.add(Map.of("name", tName, "rank", rank));
            }
            sig.put("tags", tags);

            List<String> staffNames = new ArrayList<>();
            for (Object snObj : Json.asList(Json.path(m, "staff", "nodes"))) {
                String full = Json.str(Json.asMap(Json.asMap(snObj).get("name")), "full");
                if (!full.isEmpty() && !staffNames.contains(full)) staffNames.add(full);
            }
            sig.put("staff", staffNames);

            List<Map<String, Object>> recs = new ArrayList<>();
            for (Object rnObj : Json.asList(Json.path(m, "recommendations", "nodes"))) {
                Map<String, Object> rn = Json.asMap(rnObj);
                Map<String, Object> recMedia = Json.asMap(rn.get("mediaRecommendation"));
                if (recMedia.isEmpty() || Json.boolVal(recMedia.get("isAdult"), false)) continue;
                Map<String, Object> norm = normalizeMedia(recMedia);
                norm.put("recRating", Json.numInt(rn.get("rating"), 0));
                List<String> rTags = new ArrayList<>();
                for (Object rtObj : Json.asList(recMedia.get("tags"))) {
                    Map<String, Object> rt = Json.asMap(rtObj);
                    if (Json.boolVal(rt.get("isAdult"), false) || Json.numInt(rt.get("rank"), 0) < 45) continue;
                    String rnName = Json.str(rt, "name");
                    if (!rnName.isEmpty()) rTags.add(rnName);
                }
                norm.put("tags", rTags);
                recs.add(norm);
            }
            sig.put("recommendations", recs);
            out.put(id, sig);
        }
        cache.put(cacheKey, new CacheEntry(System.currentTimeMillis() + 25L * 60L * 1000L, out));
        return out;
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> discoverByGenres(
            String mediaType,
            List<String> genres,
            String country,
            Set<Integer> excludeIds,
            int perPage
    ) throws IOException, InterruptedException {
        String mType = "ANIME".equalsIgnoreCase(mediaType) ? "ANIME" : "MANGA";
        int safeLim = Math.max(4, Math.min(36, perPage));
        List<String> gClean = new ArrayList<>();
        if (genres != null) {
            for (String g : genres) {
                String c = trimSafe(g);
                if (!c.isEmpty() && !gClean.contains(c)) gClean.add(c);
                if (gClean.size() >= 3) break;
            }
        }
        List<Integer> excl = new ArrayList<>();
        if (excludeIds != null) {
            for (Integer id : excludeIds) {
                if (id != null && id > 0) excl.add(id);
                if (excl.size() >= 150) break;
            }
            Collections.sort(excl);
        }
        String cClean = trimSafe(country).toUpperCase(Locale.ROOT);
        String cacheKey = "disc|" + mType + "|" + gClean + "|" + cClean + "|" + excl.hashCode() + "|" + safeLim;
        Object cached = getCached(cacheKey);
        if (cached != null) return (List<Map<String, Object>>) cached;

        StringBuilder varDefs = new StringBuilder("$perPage: Int");
        StringBuilder args = new StringBuilder("type: " + mType + ", isAdult: false, sort: [SCORE_DESC, POPULARITY_DESC]");
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("perPage", safeLim);
        if (!gClean.isEmpty()) {
            varDefs.append(", $genres: [String]");
            args.append(", genre_in: $genres");
            vars.put("genres", gClean);
        }
        if (!cClean.isEmpty() && List.of("JP", "KR", "CN", "TW").contains(cClean)) {
            varDefs.append(", $country: CountryCode");
            args.append(", countryOfOrigin: $country");
            vars.put("country", cClean);
        }
        if (!excl.isEmpty()) {
            varDefs.append(", $excl: [Int]");
            args.append(", id_not_in: $excl");
            vars.put("excl", excl);
        }
        String gql = "query (" + varDefs + ") {\n"
            + "  Page(page: 1, perPage: $perPage) {\n"
            + "    media(" + args + ") {\n"
            + "      id idMal type format status seasonYear countryOfOrigin popularity updatedAt\n"
            + "      title { english romaji native }\n"
            + "      coverImage { extraLarge large color }\n"
            + "      episodes chapters averageScore genres description(asHtml: false)\n"
            + "    }\n"
            + "  }\n"
            + "}";
        Map<String, Object> res = query(gql, vars);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object obj : Json.asList(Json.path(res, "data", "Page", "media"))) {
            out.add(normalizeMedia(Json.asMap(obj)));
        }
        cache.put(cacheKey, new CacheEntry(System.currentTimeMillis() + 10L * 60L * 1000L, out));
        return out;
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> browseNovels(String sort, String search, int page, int perPage)
            throws IOException, InterruptedException {
        String sNorm = trimSafe(sort).toUpperCase(Locale.ROOT);
        if (sNorm.isEmpty() || "TRENDING".equals(sNorm)) sNorm = "TRENDING_DESC";
        else if ("POPULAR".equals(sNorm)) sNorm = "POPULARITY_DESC";
        else if ("TOP".equals(sNorm) || "SCORE".equals(sNorm)) sNorm = "SCORE_DESC";
        else if (!Arrays.asList("TRENDING_DESC", "POPULARITY_DESC", "SCORE_DESC", "UPDATED_AT_DESC", "START_DATE_DESC").contains(sNorm)) {
            sNorm = "TRENDING_DESC";
        }
        String qClean = trimSafe(search);
        int safePage = Math.max(1, page);
        int safePer = Math.max(1, Math.min(36, perPage));
        String key = "novels|" + sNorm + "|" + qClean + "|" + safePage + "|" + safePer;
        Object cached = getCached(key);
        if (cached != null) return (List<Map<String, Object>>) cached;

        String varDefs = "$page: Int, $perPage: Int, $sort: [MediaSort]" + (qClean.isEmpty() ? "" : ", $search: String");
        String searchArg = qClean.isEmpty() ? "" : ", search: $search";
        String gql = "query (" + varDefs + ") {\n"
            + "  Page(page: $page, perPage: $perPage) {\n"
            + "    media(type: MANGA, format: NOVEL, sort: $sort, isAdult: false" + searchArg + ") {\n"
            + "      id idMal type format status seasonYear countryOfOrigin popularity\n"
            + "      title { english romaji native }\n"
            + "      coverImage { extraLarge large color }\n"
            + "      bannerImage chapters volumes averageScore genres description(asHtml: false)\n"
            + "    }\n"
            + "  }\n"
            + "}";
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("page", safePage);
        vars.put("perPage", safePer);
        vars.put("sort", Collections.singletonList(sNorm));
        if (!qClean.isEmpty()) vars.put("search", qClean);

        Map<String, Object> res = query(gql, vars);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object obj : Json.asList(Json.path(res, "data", "Page", "media"))) {
            Map<String, Object> item = new LinkedHashMap<>(normalizeMedia(Json.asMap(obj)));
            String alId = Json.str(item, "anilistId");
            item.put("id", "al:" + alId);
            item.put("source", "anilist");
            item.put("mediaType", "novel");
            item.put("format", "NOVEL");
            item.put("metadataOnly", true);
            out.add(item);
        }
        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    private static String canonicalGenre(String raw) {
        String low = raw.trim().toLowerCase(Locale.ROOT);
        for (String g : ANIME_GENRES) {
            if (g.toLowerCase(Locale.ROOT).equals(low)) return g;
        }
        return raw.trim();
    }

    private static List<String> splitCsv(String csv) {
        List<String> out = new ArrayList<>();
        if (csv == null || csv.trim().isEmpty()) return out;
        for (String part : csv.split(",")) {
            String t = part.trim();
            if (!t.isEmpty() && !out.contains(t)) out.add(t);
        }
        return out;
    }

    private static String trimSafe(String s) {
        return s == null ? "" : s.trim();
    }

    private static int parseIntSafe(String s, int def) {
        if (s == null || s.trim().isEmpty()) return def;
        try { return Integer.parseInt(s.trim()); }
        catch (NumberFormatException e) { return def; }
    }

    private static String cleanHtml(String s) {
        return s.replaceAll("<br\\s*/?>", "\n").replaceAll("<[^>]+>", "").trim();
    }

    private Object getCached(String key) {
        CacheEntry e = cache.get(key);
        if (e == null) return null;
        if (System.currentTimeMillis() > e.expiresAt()) {
            cache.remove(key);
            return null;
        }
        return e.value();
    }
}
