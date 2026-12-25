import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MangaDex v5 public API client supporting Manga (ja), Manhwa (ko), and Manhua (zh).
 * All cover and chapter page URLs are wrapped through /api/manga/image for reliable loading.
 */
public final class MangaDexClient {
    private static final String BASE = "https://api.mangadex.org";
    private static final long CACHE_TTL_MS = 4 * 60 * 1000L;

    private record CacheEntry(long expiresAt, Object value) {}
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private volatile Map<String, String> tagUuidMap = Map.of();
    private volatile long tagMapExpiresAt = 0L;

    @SuppressWarnings("unchecked")
    public Map<String, Object> browse(String type, String query, String sort, int page, int limit)
            throws IOException, InterruptedException {
        Map<String, String> f = new LinkedHashMap<>();
        if (type != null) f.put("type", type);
        if (query != null) f.put("q", query);
        if (sort != null) f.put("sort", sort);
        f.put("page", String.valueOf(page));
        f.put("limit", String.valueOf(limit));
        return browseAdvanced(f);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> browseAdvanced(Map<String, String> filters)
            throws IOException, InterruptedException {
        Map<String, String> f = filters == null ? Collections.emptyMap() : filters;
        int safeLimit = Math.max(1, Math.min(parseIntSafe(f.get("limit"), 24), 36));
        int safePage = Math.max(1, parseIntSafe(f.get("page"), 1));
        int offset = (safePage - 1) * safeLimit;

        String type = trimSafe(f.get("type"));
        String query = trimSafe(f.get("q"));
        String sort = trimSafe(f.get("sort")).toLowerCase(Locale.ROOT);
        String contentRating = trimSafe(f.get("contentRating")).toLowerCase(Locale.ROOT);
        String genresRaw = trimSafe(f.get("genres"));
        if (genresRaw.isEmpty()) genresRaw = trimSafe(f.get("genre"));
        String excludeGenresRaw = trimSafe(f.get("excludeGenres"));
        if (excludeGenresRaw.isEmpty()) excludeGenresRaw = trimSafe(f.get("excludeGenre"));
        String demoRaw = trimSafe(f.get("demographic")).toLowerCase(Locale.ROOT);
        String statusRaw = trimSafe(f.get("status")).toLowerCase(Locale.ROOT);
        int yearFrom = parseIntSafe(f.get("yearFrom"), 0);
        int yearTo = parseIntSafe(f.get("yearTo"), 0);
        int chMin = parseIntSafe(f.get("chaptersMin"), 0);
        int chMax = parseIntSafe(f.get("chaptersMax"), 0);
        String author = trimSafe(f.get("author"));
        String artist = trimSafe(f.get("artist"));

        String key = "md|adv|" + type + "|" + query + "|" + sort + "|" + contentRating
            + "|" + genresRaw + "|" + excludeGenresRaw + "|" + demoRaw + "|" + statusRaw
            + "|" + yearFrom + "|" + yearTo + "|" + chMin + "|" + chMax + "|" + author + "|" + artist
            + "|" + safePage + "|" + safeLimit;
        Object cached = getCached(key);
        if (cached != null) return (Map<String, Object>) cached;

        StringBuilder qs = new StringBuilder();
        qs.append("limit=").append(safeLimit);
        qs.append("&offset=").append(offset);
        qs.append("&includes%5B%5D=cover_art");
        qs.append("&includes%5B%5D=author");
        qs.append("&includes%5B%5D=artist");
        qs.append("&hasAvailableChapters=true");
        qs.append("&availableTranslatedLanguage%5B%5D=en");

        if ("safe".equals(contentRating)) {
            qs.append("&contentRating%5B%5D=safe");
        } else if ("suggestive".equals(contentRating)) {
            qs.append("&contentRating%5B%5D=suggestive");
        } else {
            qs.append("&contentRating%5B%5D=safe&contentRating%5B%5D=suggestive");
        }

        if (!query.isEmpty()) {
            qs.append("&title=").append(HttpSupport.urlEncode(query));
        }

        for (String t : type.toLowerCase(Locale.ROOT).split(",")) {
            String tc = t.trim();
            if ("manhwa".equals(tc)) qs.append("&originalLanguage%5B%5D=ko");
            else if ("manga".equals(tc)) qs.append("&originalLanguage%5B%5D=ja");
            else if ("manhua".equals(tc)) qs.append("&originalLanguage%5B%5D=zh&originalLanguage%5B%5D=zh-hk");
        }

        if (!demoRaw.isEmpty() && !"all".equals(demoRaw)) {
            for (String d : demoRaw.split(",")) {
                String dc = d.trim();
                if (List.of("shounen", "seinen", "shoujo", "josei").contains(dc)) {
                    qs.append("&publicationDemographic%5B%5D=").append(dc);
                }
            }
        }

        if (!statusRaw.isEmpty() && !"all".equals(statusRaw)) {
            String mdStatus = switch (statusRaw) {
                case "ongoing", "releasing" -> "ongoing";
                case "completed", "complete", "finished" -> "completed";
                case "hiatus" -> "hiatus";
                case "cancelled", "canceled" -> "cancelled";
                default -> "";
            };
            if (!mdStatus.isEmpty()) qs.append("&status%5B%5D=").append(mdStatus);
        }

        if (!genresRaw.isEmpty() || !excludeGenresRaw.isEmpty()) {
            Map<String, String> tMap = ensureTagMap();
            boolean anyIncluded = false;
            for (String g : genresRaw.split(",")) {
                String uid = tMap.get(g.trim().toLowerCase(Locale.ROOT));
                if (uid != null && !uid.isEmpty()) {
                    qs.append("&includedTags%5B%5D=").append(HttpSupport.urlEncode(uid));
                    anyIncluded = true;
                }
            }
            if (anyIncluded) qs.append("&includedTagsMode=AND");
            for (String eg : excludeGenresRaw.split(",")) {
                String uid = tMap.get(eg.trim().toLowerCase(Locale.ROOT));
                if (uid != null && !uid.isEmpty()) {
                    qs.append("&excludedTags%5B%5D=").append(HttpSupport.urlEncode(uid));
                }
            }
        }

        if (yearFrom > 0 && yearFrom == yearTo) {
            qs.append("&year=").append(yearFrom);
        }

        if (!author.isEmpty()) {
            String aid = resolveBestAuthorUuid(author);
            if (!aid.isEmpty()) qs.append("&authors%5B%5D=").append(HttpSupport.urlEncode(aid));
        }
        if (!artist.isEmpty()) {
            String artId = resolveBestAuthorUuid(artist);
            if (!artId.isEmpty()) qs.append("&artists%5B%5D=").append(HttpSupport.urlEncode(artId));
        }

        String orderField = switch (sort) {
            case "latestuploadedchapter", "latest" -> "latestUploadedChapter";
            case "rating", "score" -> "rating";
            case "newest", "year" -> "year";
            case "trending", "trending_desc" -> "followedCount";
            default -> "followedCount";
        };
        qs.append("&order%5B").append(orderField).append("%5D=desc");

        String raw = HttpSupport.httpGetText(BASE + "/manga?" + qs, HttpSupport.APP_UA, null, null, Duration.ofSeconds(15));
        Map<String, Object> json = Json.asMap(Json.parse(raw));
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object obj : Json.asList(json.get("data"))) {
            Map<String, Object> it = normalizeManga(Json.asMap(obj));
            int yr = Json.numInt(it.get("seasonYear"), 0);
            if (yearFrom > 0 && yr > 0 && yr < yearFrom) continue;
            if (yearTo > 0 && yr > 0 && yr > yearTo) continue;
            int lastCh = parseChapterInt(Json.str(it, "lastChapter"));
            if (chMin > 0 && lastCh > 0 && lastCh < chMin) continue;
            if (chMax > 0 && lastCh > 0 && lastCh > chMax) continue;
            items.add(it);
        }
        int total = Json.numInt(json.get("total"), items.size());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", items);
        out.put("source", "mangadex");
        out.put("total", total);
        out.put("page", safePage);
        out.put("limit", safeLimit);
        out.put("hasNextPage", (offset + safeLimit) < total);
        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    private synchronized Map<String, String> ensureTagMap() {
        if (!tagUuidMap.isEmpty() && System.currentTimeMillis() < tagMapExpiresAt) {
            return tagUuidMap;
        }
        try {
            String raw = HttpSupport.httpGetText(BASE + "/manga/tag", HttpSupport.APP_UA, null, null, Duration.ofSeconds(10));
            Map<String, Object> json = Json.asMap(Json.parse(raw));
            Map<String, String> map = new HashMap<>();
            for (Object obj : Json.asList(json.get("data"))) {
                Map<String, Object> t = Json.asMap(obj);
                String uid = Json.str(t, "id");
                String name = Json.str(Json.asMap(Json.path(t, "attributes", "name")), "en");
                if (!uid.isEmpty() && !name.isEmpty()) {
                    map.put(name.trim().toLowerCase(Locale.ROOT), uid);
                }
            }
            if (!map.isEmpty()) {
                tagUuidMap = map;
                tagMapExpiresAt = System.currentTimeMillis() + 24L * 60L * 60L * 1000L;
            }
        } catch (Exception ignored) {}
        return tagUuidMap;
    }

    public String resolveBestAuthorUuid(String name) {
        String clean = trimSafe(name);
        if (clean.isEmpty()) return "";
        String ck = "authorUuid|" + clean.toLowerCase(Locale.ROOT);
        Object cached = getCached(ck);
        if (cached instanceof String s) return s;
        try {
            String url = BASE + "/author?limit=8&name=" + HttpSupport.urlEncode(clean);
            String raw = HttpSupport.httpGetText(url, HttpSupport.APP_UA, null, null, Duration.ofSeconds(10));
            Map<String, Object> json = Json.asMap(Json.parse(raw));
            String want = clean.toLowerCase(Locale.ROOT);
            String bestId = "";
            int bestScore = -1;
            for (Object obj : Json.asList(json.get("data"))) {
                Map<String, Object> a = Json.asMap(obj);
                String id = Json.str(a, "id");
                String aName = Json.str(Json.asMap(a.get("attributes")), "name").toLowerCase(Locale.ROOT);
                int relCount = Json.asList(a.get("relationships")).size();
                int score = relCount;
                if (aName.equals(want)) score += 10000;
                else if (aName.contains(want)) score += 1000;
                if (score > bestScore && !id.isEmpty()) {
                    bestScore = score;
                    bestId = id;
                }
            }
            cache.put(ck, new CacheEntry(System.currentTimeMillis() + 6L * 60L * 60L * 1000L, bestId));
            return bestId;
        } catch (Exception ignored) {
            return "";
        }
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> detail(String id) throws IOException, InterruptedException {
        String key = "detail|" + id;
        Object cached = getCached(key);
        if (cached != null) return (Map<String, Object>) cached;

        String url = BASE + "/manga/" + HttpSupport.urlEncode(id)
            + "?includes%5B%5D=cover_art&includes%5B%5D=author&includes%5B%5D=artist";
        String raw = HttpSupport.httpGetText(url, HttpSupport.APP_UA, null, null, Duration.ofSeconds(15));
        Map<String, Object> json = Json.asMap(Json.parse(raw));
        Map<String, Object> out = normalizeManga(Json.asMap(json.get("data")));
        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    public Map<String, Object> chapters(String id, String lang, String order, int offset, int limit)
            throws IOException, InterruptedException {
        int safeLimit = Math.max(1, Math.min(limit, 500));
        int safeOffset = Math.max(0, offset);
        String sortOrder = "desc".equalsIgnoreCase(order) ? "desc" : "asc";

        StringBuilder qs = new StringBuilder();
        qs.append("limit=").append(safeLimit);
        qs.append("&offset=").append(safeOffset);
        qs.append("&includes%5B%5D=scanlation_group");
        qs.append("&contentRating%5B%5D=safe");
        qs.append("&contentRating%5B%5D=suggestive");
        qs.append("&contentRating%5B%5D=erotica");
        qs.append("&order%5Bvolume%5D=").append(sortOrder);
        qs.append("&order%5Bchapter%5D=").append(sortOrder);
        if (lang != null && !lang.isBlank() && !"all".equalsIgnoreCase(lang)) {
            qs.append("&translatedLanguage%5B%5D=").append(HttpSupport.urlEncode(lang));
        }

        String raw = HttpSupport.httpGetText(
            BASE + "/manga/" + HttpSupport.urlEncode(id) + "/feed?" + qs,
            HttpSupport.APP_UA, null, null, Duration.ofSeconds(15)
        );
        Map<String, Object> json = Json.asMap(Json.parse(raw));
        List<Map<String, Object>> chapters = new ArrayList<>();
        int hostedCount = 0;
        for (Object obj : Json.asList(json.get("data"))) {
            Map<String, Object> ch = Json.asMap(obj);
            Map<String, Object> attr = Json.asMap(ch.get("attributes"));
            String groupName = "";
            for (Object relObj : Json.asList(ch.get("relationships"))) {
                Map<String, Object> rel = Json.asMap(relObj);
                if ("scanlation_group".equals(Json.str(rel, "type"))) {
                    groupName = Json.str(Json.asMap(rel.get("attributes")), "name");
                    break;
                }
            }
            int pages = Json.numInt(attr.get("pages"), 0);
            String extUrl = Json.str(attr, "externalUrl");
            boolean readable = pages > 0 && extUrl.isEmpty();
            if (readable) hostedCount++;

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", Json.str(ch, "id"));
            item.put("chapter", Json.str(attr, "chapter"));
            item.put("volume", Json.str(attr, "volume"));
            item.put("title", Json.str(attr, "title"));
            item.put("language", Json.str(attr, "translatedLanguage"));
            item.put("pages", pages);
            item.put("externalUrl", extUrl);
            item.put("readable", readable);
            item.put("group", groupName.isEmpty() ? "Independent" : groupName);
            item.put("publishAt", Json.str(attr, "publishAt"));
            chapters.add(item);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mangaId", id);
        out.put("total", Json.numInt(json.get("total"), chapters.size()));
        out.put("hostedCount", hostedCount);
        out.put("chapters", chapters);
        return out;
    }

    public Map<String, Object> pages(String chapterId, boolean dataSaver) throws IOException, InterruptedException {
        String raw = HttpSupport.httpGetText(
            BASE + "/at-home/server/" + HttpSupport.urlEncode(chapterId),
            HttpSupport.APP_UA, null, null, Duration.ofSeconds(15)
        );
        Map<String, Object> json = Json.asMap(Json.parse(raw));
        String baseUrl = Json.str(json, "baseUrl");
        Map<String, Object> ch = Json.asMap(json.get("chapter"));
        String hash = Json.str(ch, "hash");
        List<Object> files = Json.asList(dataSaver ? ch.get("dataSaver") : ch.get("data"));
        if (files.isEmpty()) {
            files = Json.asList(ch.get("data"));
            dataSaver = false;
        }
        String qualityFolder = dataSaver ? "data-saver" : "data";

        List<String> pageUrls = new ArrayList<>();
        for (Object f : files) {
            String direct = baseUrl + "/" + qualityFolder + "/" + hash + "/" + Json.str(f);
            pageUrls.add("/api/manga/image?url=" + HttpSupport.urlEncode(direct));
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("chapterId", chapterId);
        out.put("dataSaver", dataSaver);
        out.put("pageCount", pageUrls.size());
        out.put("pages", pageUrls);
        return out;
    }

    private static Map<String, Object> normalizeManga(Map<String, Object> m) {
        String id = Json.str(m, "id");
        Map<String, Object> attr = Json.asMap(m.get("attributes"));
        Map<String, Object> titleMap = Json.asMap(attr.get("title"));
        String title = pickLocalized(titleMap, attr.get("altTitles"));
        String origLang = Json.str(attr, "originalLanguage");
        String mediaType = switch (origLang) {
            case "ko" -> "manhwa";
            case "zh", "zh-hk" -> "manhua";
            default -> "manga";
        };

        String coverFile = "";
        List<String> authors = new ArrayList<>();
        for (Object relObj : Json.asList(m.get("relationships"))) {
            Map<String, Object> rel = Json.asMap(relObj);
            String rType = Json.str(rel, "type");
            if ("cover_art".equals(rType)) {
                coverFile = Json.str(Json.asMap(rel.get("attributes")), "fileName");
            } else if ("author".equals(rType) || "artist".equals(rType)) {
                String name = Json.str(Json.asMap(rel.get("attributes")), "name");
                if (!name.isEmpty() && !authors.contains(name)) authors.add(name);
            }
        }
        String directCover = coverFile.isEmpty()
            ? ""
            : "https://uploads.mangadex.org/covers/" + id + "/" + coverFile + ".512.jpg";
        String coverUrl = directCover.isEmpty() ? "" : "/api/manga/image?url=" + HttpSupport.urlEncode(directCover);

        List<String> genres = new ArrayList<>();
        for (Object tObj : Json.asList(attr.get("tags"))) {
            String tName = Json.str(Json.asMap(Json.path(tObj, "attributes", "name")), "en");
            if (!tName.isEmpty()) genres.add(tName);
        }

        Map<String, Object> descMap = Json.asMap(attr.get("description"));
        String desc = !Json.str(descMap, "en").isEmpty() ? Json.str(descMap, "en") : firstNonEmptyValue(descMap);
        Map<String, Object> links = Json.asMap(attr.get("links"));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mangadexId", id);
        out.put("anilistId", Json.str(links, "al"));
        out.put("malId", Json.str(links, "mal"));
        out.put("mediaType", mediaType);
        out.put("originalLanguage", origLang);
        out.put("title", title);
        out.put("coverUrl", coverUrl);
        out.put("status", Json.str(attr, "status").toUpperCase(Locale.ROOT));
        out.put("seasonYear", Json.numInt(attr.get("year"), 0));
        out.put("demographic", Json.str(attr, "publicationDemographic"));
        out.put("lastChapter", Json.str(attr, "lastChapter"));
        out.put("updatedAt", parseIsoMillis(Json.str(attr, "updatedAt")));
        out.put("authors", authors);
        out.put("genres", genres);
        out.put("description", desc);
        return out;
    }

    private static long parseIsoMillis(String iso) {
        if (iso == null || iso.trim().isEmpty()) return 0L;
        try { return java.time.Instant.parse(iso.trim()).toEpochMilli(); }
        catch (Exception e) {
            try { return java.time.OffsetDateTime.parse(iso.trim()).toInstant().toEpochMilli(); }
            catch (Exception e2) { return 0L; }
        }
    }

    private static int parseChapterInt(String s) {
        if (s == null || s.trim().isEmpty()) return 0;
        try { return (int) Math.floor(Double.parseDouble(s.trim())); }
        catch (Exception e) { return 0; }
    }

    private static String trimSafe(String s) {
        return s == null ? "" : s.trim();
    }

    private static int parseIntSafe(String s, int def) {
        if (s == null || s.trim().isEmpty()) return def;
        try { return Integer.parseInt(s.trim()); }
        catch (NumberFormatException e) { return def; }
    }

    private static String pickLocalized(Map<String, Object> titleMap, Object altTitlesObj) {
        if (!Json.str(titleMap, "en").isEmpty()) return Json.str(titleMap, "en");
        for (Object altObj : Json.asList(altTitlesObj)) {
            String en = Json.str(Json.asMap(altObj), "en");
            if (!en.isEmpty()) return en;
        }
        for (String key : List.of("ja-ro", "ko-ro", "zh-ro")) {
            if (!Json.str(titleMap, key).isEmpty()) return Json.str(titleMap, key);
        }
        return firstNonEmptyValue(titleMap);
    }

    private static String firstNonEmptyValue(Map<String, Object> map) {
        for (Object v : map.values()) {
            String s = Json.str(v);
            if (!s.isEmpty()) return s;
        }
        return "";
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
