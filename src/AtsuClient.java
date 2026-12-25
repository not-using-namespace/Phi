import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/**
 * Atsu (https://atsu.moe) client providing fast Typesense search across 41,000+ comics,
 * full multi-scanlation-group chapter lists, and high-res CDN page extraction.
 */
public final class AtsuClient {
    public static final String BASE = "https://atsu.moe";
    public static final String CDN = "https://cdn.atsu.moe";
    private static final long CACHE_TTL_MS = 4 * 60 * 1000L;

    private record CacheEntry(long expiresAt, Object value) {}
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private final Map<String, Object> pageLocks = new ConcurrentHashMap<>();
    private final ExecutorService exec = Executors.newCachedThreadPool();

    private static final Map<String, String> BROAD_TAGS;
    private static final Map<String, int[]> TAG_ID_MAP;
    static {
        Map<String, String> bt = new LinkedHashMap<>();
        String[] broad = {
            "Action", "Adventure", "Boys' Love", "Comedy", "Drama", "Fantasy",
            "Girls' Love", "Historical", "Horror", "Martial Arts", "Mystery",
            "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Supernatural",
            "Thriller", "Tragedy"
        };
        for (String b : broad) bt.put(b.toLowerCase(Locale.ROOT), b);
        BROAD_TAGS = bt;

        Map<String, int[]> tm = new LinkedHashMap<>();
        tm.put("seinen", new int[]{8});
        tm.put("shounen", new int[]{38});
        tm.put("shoujo", new int[]{40});
        tm.put("josei", new int[]{43});
        tm.put("mecha", new int[]{11});
        tm.put("genderswap", new int[]{12, 3020});
        tm.put("magical girls", new int[]{17});
        tm.put("harem", new int[]{20, 163});
        tm.put("female harem", new int[]{163});
        tm.put("ecchi", new int[]{21});
        tm.put("music", new int[]{27});
        tm.put("sports", new int[]{30});
        tm.put("school life", new int[]{42});
        tm.put("school", new int[]{107});
        tm.put("academy", new int[]{854});
        tm.put("isekai", new int[]{94});
        tm.put("magic", new int[]{121});
        tm.put("love triangle", new int[]{125});
        tm.put("reincarnation", new int[]{126});
        tm.put("demons", new int[]{160});
        tm.put("male harem", new int[]{164});
        tm.put("reverse harem", new int[]{164, 165});
        tm.put("crossdressing", new int[]{167});
        tm.put("ghosts", new int[]{229});
        tm.put("military", new int[]{230});
        tm.put("delinquents", new int[]{239});
        tm.put("time travel", new int[]{249});
        tm.put("vampires", new int[]{252});
        tm.put("gore", new int[]{262});
        tm.put("survival", new int[]{265});
        tm.put("villainess", new int[]{266});
        tm.put("video games", new int[]{267});
        tm.put("animals", new int[]{278});
        tm.put("crime", new int[]{288});
        tm.put("aliens", new int[]{296});
        tm.put("police", new int[]{314});
        tm.put("samurai", new int[]{343});
        tm.put("medical", new int[]{350});
        tm.put("mafia", new int[]{353});
        tm.put("gyaru", new int[]{358});
        tm.put("cultivation", new int[]{363});
        tm.put("monster girls", new int[]{385});
        tm.put("post-apocalyptic", new int[]{390});
        tm.put("monsters", new int[]{395});
        tm.put("zombies", new int[]{413});
        tm.put("superhero", new int[]{420});
        tm.put("office workers", new int[]{429});
        tm.put("philosophical", new int[]{458});
        tm.put("mahjong", new int[]{465});
        tm.put("dungeon", new int[]{500});
        tm.put("ninja", new int[]{501});
        tm.put("wuxia", new int[]{505});
        tm.put("time loop", new int[]{525});
        tm.put("virtual reality", new int[]{594});
        tm.put("cooking", new int[]{669});
        tm.put("age regression", new int[]{748});
        tm.put("harem subtext", new int[]{1939});
        tm.put("system", new int[]{3081});
        tm.put("traditional games", new int[]{3251, 5276, 465, 2512});
        tm.put("murim", new int[]{3336});
        tm.put("yaoi", new int[]{16});
        tm.put("yuri", new int[]{33});
        TAG_ID_MAP = tm;
    }

    public static boolean supportsAllFilters(String genresParam, String demographic) {
        if (demographic != null && !demographic.trim().isEmpty()) {
            for (String d : demographic.split(",")) {
                String k = d.trim().toLowerCase(Locale.ROOT);
                if (!k.isEmpty() && !"all".equals(k) && !TAG_ID_MAP.containsKey(k)) return false;
            }
        }
        if (genresParam != null && !genresParam.trim().isEmpty()) {
            for (String g : genresParam.split(",")) {
                String k = g.trim().toLowerCase(Locale.ROOT);
                if (k.isEmpty()) continue;
                if (!BROAD_TAGS.containsKey(k) && !TAG_ID_MAP.containsKey(k)) return false;
            }
        }
        return true;
    }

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
        String qClean = trimSafe(f.get("q"));
        String typeRaw = trimSafe(f.get("type"));
        if (typeRaw.isEmpty()) typeRaw = "all";
        String sortRaw = trimSafe(f.get("sort")).toLowerCase(Locale.ROOT);
        String contentRating = trimSafe(f.get("contentRating")).toLowerCase(Locale.ROOT);
        if (contentRating.isEmpty()) contentRating = "safe_suggestive";
        String genresRaw = trimSafe(f.get("genres"));
        if (genresRaw.isEmpty()) genresRaw = trimSafe(f.get("genre"));
        String excludeGenresRaw = trimSafe(f.get("excludeGenres"));
        if (excludeGenresRaw.isEmpty()) excludeGenresRaw = trimSafe(f.get("excludeGenre"));
        String demoRaw = trimSafe(f.get("demographic")).toLowerCase(Locale.ROOT);
        String statusRaw = trimSafe(f.get("status")).toLowerCase(Locale.ROOT);
        int chMin = parseIntSafe(f.get("chaptersMin"), 0);
        int chMax = parseIntSafe(f.get("chaptersMax"), 0);
        int yearFrom = parseIntSafe(f.get("yearFrom"), 0);
        int yearTo = parseIntSafe(f.get("yearTo"), 0);
        String author = trimSafe(f.get("author"));
        String artist = trimSafe(f.get("artist"));
        String creator = !author.isEmpty() ? author : artist;
        boolean isRandom = "random".equals(sortRaw) || "lucky".equals(sortRaw);

        String cacheKey = "at|adv|" + typeRaw + "|" + qClean + "|" + sortRaw + "|" + contentRating
            + "|" + genresRaw + "|" + excludeGenresRaw + "|" + demoRaw + "|" + statusRaw
            + "|" + chMin + "|" + chMax + "|" + yearFrom + "|" + yearTo + "|" + author + "|" + artist
            + "|" + safePage + "|" + safeLimit;
        if (!isRandom) {
            Object cached = getCached(cacheKey);
            if (cached != null) return (Map<String, Object>) cached;
        }

        StringBuilder filter = new StringBuilder("hidden:=false&&isAdult:=false");
        switch (contentRating) {
            case "safe" -> filter.append("&&mbContentRating:=Safe");
            case "suggestive" -> filter.append("&&mbContentRating:=Suggestive");
            default -> filter.append("&&mbContentRating:=[Safe,Suggestive]");
        }

        // Multi-value CSV type support
        Set<String> typeValues = new LinkedHashSet<>();
        for (String t : typeRaw.toLowerCase(Locale.ROOT).split(",")) {
            String tc = t.trim();
            if ("manhwa".equals(tc) || "manwha".equals(tc)) { typeValues.add("Manwha"); typeValues.add("Manhwa"); }
            else if ("manga".equals(tc)) typeValues.add("Manga");
            else if ("manhua".equals(tc)) typeValues.add("Manhua");
        }
        if (!typeValues.isEmpty()) {
            filter.append("&&type:=[").append(String.join(",", typeValues)).append("]");
        }

        // Broad tags via tags:=["..."] AND granular themes/demographics via tagIds:=[...]
        List<String> broadIn = new ArrayList<>();
        for (String g : splitCsv(genresRaw)) {
            String k = g.toLowerCase(Locale.ROOT);
            String broad = BROAD_TAGS.get(k);
            if (broad != null) {
                if (!broadIn.contains(broad)) broadIn.add(broad);
            } else {
                int[] ids = TAG_ID_MAP.get(k);
                if (ids != null && ids.length > 0) {
                    filter.append("&&tagIds:=[").append(joinInts(ids)).append("]");
                }
            }
        }
        if (!broadIn.isEmpty()) {
            StringBuilder tb = new StringBuilder();
            for (int i = 0; i < broadIn.size(); i++) {
                if (i > 0) tb.append(',');
                tb.append('"').append(broadIn.get(i).replace("\"", "")).append('"');
            }
            filter.append("&&tags:=[").append(tb).append("]");
        }

        if (!demoRaw.isEmpty() && !"all".equals(demoRaw)) {
            for (String d : demoRaw.split(",")) {
                int[] ids = TAG_ID_MAP.get(d.trim().toLowerCase(Locale.ROOT));
                if (ids != null && ids.length > 0) {
                    filter.append("&&tagIds:=[").append(joinInts(ids)).append("]");
                }
            }
        }

        // Exclusions (mapped tagIds excluded natively + unmapped post-filtered)
        Set<String> postExclude = new HashSet<>();
        for (String eg : splitCsv(excludeGenresRaw)) {
            String k = eg.toLowerCase(Locale.ROOT);
            int[] ids = TAG_ID_MAP.get(k);
            if (ids != null && ids.length > 0) {
                filter.append("&&tagIds:!=").append("[").append(joinInts(ids)).append("]");
            }
            postExclude.add(k);
        }

        if (!statusRaw.isEmpty() && !"all".equals(statusRaw)) {
            String mapped = switch (statusRaw) {
                case "ongoing", "releasing" -> "Ongoing";
                case "completed", "complete", "finished" -> "Completed";
                case "hiatus" -> "Hiatus";
                case "cancelled", "canceled" -> "Canceled";
                default -> "";
            };
            if (!mapped.isEmpty()) filter.append("&&status:=").append(mapped);
        }
        if (chMin > 0) filter.append("&&chapterCount:>=").append(chMin);
        if (chMax > 0) filter.append("&&chapterCount:<=").append(chMax);
        if (yearFrom > 0) filter.append("&&releaseYear:>=").append(yearFrom);
        if (yearTo > 0) filter.append("&&releaseYear:<=").append(yearTo);
        if (!creator.isEmpty() && !qClean.isEmpty()) {
            filter.append("&&authors:=[\"").append(creator.replace("\"", "")).append("\"]");
        }

        String sortBy;
        if (isRandom) {
            sortBy = "shuffleA:asc";
        } else if (!qClean.isEmpty()) {
            sortBy = "_text_match:desc,views:desc";
        } else {
            sortBy = switch (sortRaw) {
                case "latestuploadedchapter", "latest" -> "dateAdded:desc";
                case "trending", "trending_desc" -> "trending:desc,views:desc";
                case "rating", "score" -> "mbRating:desc";
                case "newest", "year" -> "released:desc";
                case "chapters" -> "chapterCount:desc";
                default -> "views:desc";
            };
        }

        String qParam = qClean.isEmpty() ? (creator.isEmpty() ? "*" : creator) : qClean;
        String queryBy = (qClean.isEmpty() && !creator.isEmpty())
            ? "authors"
            : "title,englishTitle,otherNames,acronyms";

        StringBuilder url = new StringBuilder(BASE)
            .append("/collections/manga/documents/search")
            .append("?q=").append(HttpSupport.urlEncode(qParam))
            .append("&query_by=").append(HttpSupport.urlEncode(queryBy))
            .append("&filter_by=").append(HttpSupport.urlEncode(filter.toString()))
            .append("&sort_by=").append(HttpSupport.urlEncode(sortBy))
            .append("&page=").append(safePage)
            .append("&per_page=").append(safeLimit);

        String raw = HttpSupport.httpGetText(url.toString(), HttpSupport.APP_UA, null, null, Duration.ofSeconds(12));
        Map<String, Object> json = Json.asMap(Json.parse(raw));
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object hitObj : Json.asList(json.get("hits"))) {
            Map<String, Object> doc = Json.asMap(Json.asMap(hitObj).get("document"));
            if (doc.isEmpty()) continue;
            if (!postExclude.isEmpty()) {
                boolean skip = false;
                for (Object tg : Json.asList(doc.get("tags"))) {
                    if (postExclude.contains(Json.str(tg).toLowerCase(Locale.ROOT))) { skip = true; break; }
                }
                if (skip) continue;
            }
            items.add(normalizeDoc(doc));
        }

        int found = Json.numInt(json.get("found"), items.size());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", items);
        out.put("source", "atsu");
        out.put("total", found);
        out.put("page", safePage);
        out.put("limit", safeLimit);
        out.put("hasNextPage", (safePage * safeLimit) < found);
        if (!isRandom) {
            cache.put(cacheKey, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        }
        return out;
    }

    public Map<String, Object> lucky(Map<String, String> filters) throws IOException, InterruptedException {
        Map<String, String> f = new LinkedHashMap<>(filters == null ? Collections.emptyMap() : filters);
        f.put("sort", "random");
        f.put("limit", "12");
        int randPage = 1 + new Random().nextInt(12);
        f.put("page", String.valueOf(randPage));
        Map<String, Object> res = browseAdvanced(f);
        List<Object> items = Json.asList(res.get("items"));
        if (items.isEmpty() && randPage > 1) {
            f.put("page", "1");
            res = browseAdvanced(f);
            items = Json.asList(res.get("items"));
        }
        if (items.isEmpty()) return Map.of("item", Map.of(), "source", "atsu");
        Map<String, Object> pick = Json.asMap(items.get(new Random().nextInt(items.size())));
        return Map.of("item", pick, "source", "atsu");
    }

    public Map<String, Object> findBestMatchByTitle(String title, String preferredType) {
        String clean = trimSafe(title);
        if (clean.isEmpty()) return null;
        try {
            Map<String, Object> res = browse(preferredType == null ? "all" : preferredType, clean, "popular", 1, 6);
            List<Object> items = Json.asList(res.get("items"));
            if (items.isEmpty() && preferredType != null && !"all".equalsIgnoreCase(preferredType)) {
                res = browse("all", clean, "popular", 1, 6);
                items = Json.asList(res.get("items"));
            }
            String want = normKey(clean);
            Map<String, Object> best = null;
            for (Object obj : items) {
                Map<String, Object> it = Json.asMap(obj);
                String t = normKey(Json.str(it, "title"));
                if (t.equals(want)) return it;
                if (best == null && !want.isEmpty() && (t.contains(want) || want.contains(t))) {
                    best = it;
                }
            }
            return best;
        } catch (Exception ignored) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> detail(String rawId) throws IOException, InterruptedException {
        String id = stripPrefix(rawId);
        String cacheKey = "at|detail|" + id;
        Object cached = getCached(cacheKey);
        if (cached != null) return (Map<String, Object>) cached;

        // Fetch Typesense metadata document + mangaPage scanlators concurrently
        Future<Map<String, Object>> mpFut = exec.submit(() -> {
            try { return fetchMangaPage(id); }
            catch (Exception e) { return Map.<String, Object>of(); }
        });

        String docUrl = BASE + "/collections/manga/documents/search?q=*&query_by=title&filter_by="
            + HttpSupport.urlEncode("id:=" + id) + "&per_page=1";
        String docRaw = HttpSupport.httpGetText(docUrl, HttpSupport.APP_UA, null, null, Duration.ofSeconds(10));
        Map<String, Object> docJson = Json.asMap(Json.parse(docRaw));
        List<Object> hits = Json.asList(docJson.get("hits"));
        Map<String, Object> doc = hits.isEmpty() ? Map.of() : Json.asMap(Json.asMap(hits.get(0)).get("document"));

        Map<String, Object> out = new LinkedHashMap<>(normalizeDoc(doc));
        if (out.isEmpty()) {
            out.put("mangadexId", "at:" + id);
            out.put("source", "atsu");
            out.put("mediaType", "manhwa");
            out.put("title", id);
        }
        String wcId = Json.str(doc, "weebCentralId");
        if (!wcId.isEmpty()) out.put("weebCentralId", wcId);

        try {
            Map<String, Object> mp = mpFut.get(8, TimeUnit.SECONDS);
            out.put("scanlators", extractScanlators(mp));
        } catch (Exception ignored) {
            out.put("scanlators", List.of());
        }

        cache.put(cacheKey, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> chapters(String rawId, String order) throws IOException, InterruptedException {
        String id = stripPrefix(rawId);
        String cacheKey = "at|chapters|" + id;
        Map<String, Object> baseData = (Map<String, Object>) getCached(cacheKey);

        if (baseData == null) {
            Future<Map<String, Object>> mpFut = exec.submit(() -> {
                try { return fetchMangaPage(id); }
                catch (Exception e) { return Map.<String, Object>of(); }
            });
            String chRaw = HttpSupport.httpGetText(
                BASE + "/api/manga/allChapters?mangaId=" + HttpSupport.urlEncode(id),
                HttpSupport.APP_UA, null, null, Duration.ofSeconds(12)
            );
            Map<String, Object> mp = Map.of();
            try { mp = mpFut.get(8, TimeUnit.SECONDS); } catch (Exception ignored) {}
            List<Map<String, Object>> scanlators = extractScanlators(mp);
            Map<String, String> scanNames = new HashMap<>();
            for (Map<String, Object> sc : scanlators) {
                scanNames.put(Json.str(sc, "id"), Json.str(sc, "name"));
            }

            Map<String, Object> chJson = Json.asMap(Json.parse(chRaw));
            List<Map<String, Object>> chapters = new ArrayList<>();
            for (Object cObj : Json.asList(chJson.get("chapters"))) {
                Map<String, Object> c = Json.asMap(cObj);
                String chId = Json.str(c, "id");
                String scanId = Json.str(c, "scanlationMangaId");
                String rawTitle = Json.str(c, "title");
                Object numObj = c.get("number");
                String numStr = formatChapterNumber(numObj);
                String group = scanNames.getOrDefault(scanId, scanId.isEmpty() ? "Official" : "Scanlation");

                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("id", "at:" + id + "/" + chId);
                entry.put("chapter", numStr);
                entry.put("chapterNum", Json.numDouble(numObj, 0.0));
                entry.put("volume", "");
                entry.put("title", cleanChapterTitle(rawTitle, numStr));
                entry.put("language", "en");
                entry.put("pages", Json.numInt(c.get("pageCount"), 0));
                entry.put("externalUrl", "");
                entry.put("readable", true);
                entry.put("scanId", scanId);
                entry.put("group", group);
                entry.put("createdAt", c.get("createdAt") instanceof Number n ? n.longValue() : 0L);
                entry.put("publishAt", String.valueOf(entry.get("createdAt")));
                chapters.add(entry);
            }

            baseData = new LinkedHashMap<>();
            baseData.put("mangaId", "at:" + id);
            baseData.put("source", "atsu");
            baseData.put("scanlators", scanlators);
            baseData.put("chapters", chapters);
            cache.put(cacheKey, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, baseData));
        }

        List<Map<String, Object>> sorted = new ArrayList<>((List<Map<String, Object>>) baseData.get("chapters"));
        boolean desc = "desc".equalsIgnoreCase(order);
        sorted.sort((a, b) -> {
            double na = Json.numDouble(a.get("chapterNum"), 0.0);
            double nb = Json.numDouble(b.get("chapterNum"), 0.0);
            int cmp = desc ? Double.compare(nb, na) : Double.compare(na, nb);
            if (cmp != 0) return cmp;
            return Json.str(a, "group").compareToIgnoreCase(Json.str(b, "group"));
        });

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mangaId", "at:" + id);
        out.put("source", "atsu");
        out.put("total", sorted.size());
        out.put("hostedCount", sorted.size());
        out.put("scanlators", baseData.get("scanlators"));
        out.put("chapters", sorted);
        return out;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> pages(String rawChapterId) throws IOException, InterruptedException {
        String clean = stripPrefix(rawChapterId);
        int slash = clean.indexOf('/');
        if (slash <= 0 || slash >= clean.length() - 1) {
            throw new IllegalArgumentException("Invalid Atsu chapter id: " + rawChapterId);
        }
        String mangaId = clean.substring(0, slash);
        String chapterId = clean.substring(slash + 1);

        String cacheKey = "at|pages|" + mangaId + "|" + chapterId;
        Object cached = getCached(cacheKey);
        if (cached != null) return (Map<String, Object>) cached;

        String url = BASE + "/api/read/chapter?mangaId=" + HttpSupport.urlEncode(mangaId)
            + "&chapterId=" + HttpSupport.urlEncode(chapterId);
        String raw = HttpSupport.httpGetText(url, HttpSupport.APP_UA, null, null, Duration.ofSeconds(15));
        Map<String, Object> json = Json.asMap(Json.parse(raw));
        Map<String, Object> rc = Json.asMap(json.get("readChapter"));

        List<String> pages = new ArrayList<>();
        for (Object pObj : Json.asList(rc.get("pages"))) {
            String imgPath = Json.str(Json.asMap(pObj), "image");
            if (imgPath.isEmpty()) continue;
            String abs = imgPath.startsWith("http") ? imgPath : (CDN + (imgPath.startsWith("/") ? "" : "/") + imgPath);
            pages.add(proxyImg(abs));
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("chapterId", rawChapterId);
        out.put("source", "atsu");
        out.put("pageCount", pages.size());
        out.put("pages", pages);
        cache.put(cacheKey, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> fetchMangaPage(String id) throws IOException, InterruptedException {
        String cacheKey = "at|mp|" + id;
        Object cached = getCached(cacheKey);
        if (cached != null) return (Map<String, Object>) cached;
        Object lock = pageLocks.computeIfAbsent(id, k -> new Object());
        synchronized (lock) {
            cached = getCached(cacheKey);
            if (cached != null) return (Map<String, Object>) cached;
            String raw = HttpSupport.httpGetText(
                BASE + "/api/manga/page?id=" + HttpSupport.urlEncode(id),
                HttpSupport.APP_UA, null, null, Duration.ofSeconds(12)
            );
            Map<String, Object> mp = Json.asMap(Json.asMap(Json.parse(raw)).get("mangaPage"));
            cache.put(cacheKey, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, mp));
            return mp;
        }
    }

    private static List<Map<String, Object>> extractScanlators(Map<String, Object> mp) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Object sObj : Json.asList(mp.get("scanlators"))) {
            Map<String, Object> s = Json.asMap(sObj);
            String sid = Json.str(s, "id");
            String name = Json.str(s, "name");
            if (sid.isEmpty() || name.isEmpty()) continue;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", sid);
            item.put("name", name);
            item.put("chapterCount", Json.numInt(s.get("chapterCount"), 0));
            list.add(item);
        }
        return list;
    }

    private static Map<String, Object> normalizeDoc(Map<String, Object> doc) {
        if (doc == null || doc.isEmpty()) return Map.of();
        String id = Json.str(doc, "id");
        String rawType = Json.str(doc, "type").toLowerCase(Locale.ROOT);
        String mediaType = switch (rawType) {
            case "manwha", "manhwa", "webtoon" -> "manhwa";
            case "manhua" -> "manhua";
            default -> "manga";
        };
        String poster = !Json.str(doc, "posterMedium").isEmpty()
            ? Json.str(doc, "posterMedium")
            : Json.str(doc, "poster");
        String coverUrl = "";
        if (!poster.isEmpty()) {
            String abs = poster.startsWith("http") ? poster : (BASE + (poster.startsWith("/") ? "" : "/") + poster);
            coverUrl = proxyImg(abs);
        }

        double rating = Json.numDouble(doc.get("mbRating"), 0.0);
        int avgScore = rating > 0 ? (int) Math.round(rating * 10.0) : 0;
        int chapterCount = Json.numInt(doc.get("chapterCount"), 0);
        long dateAdded = Json.numLong(doc.get("dateAdded"), 0L);
        long released = Json.numLong(doc.get("released"), 0L);
        long updatedMs = dateAdded > 0 ? dateAdded : released;
        if (updatedMs > 0 && updatedMs < 10_000_000_000L) updatedMs *= 1000L;

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mangadexId", "at:" + id);
        out.put("source", "atsu");
        out.put("mediaType", mediaType);
        out.put("title", !Json.str(doc, "englishTitle").isEmpty() ? Json.str(doc, "englishTitle") : Json.str(doc, "title"));
        out.put("coverUrl", coverUrl);
        out.put("status", Json.str(doc, "status").toUpperCase(Locale.ROOT));
        out.put("seasonYear", Json.numInt(doc.get("year"), Json.numInt(doc.get("releaseYear"), 0)));
        out.put("chapterCount", chapterCount);
        out.put("lastChapter", String.valueOf(chapterCount));
        out.put("contentRating", Json.str(doc, "mbContentRating"));
        out.put("views", Json.numLong(doc.get("views"), 0L));
        out.put("trending", Json.numLong(doc.get("trending"), 0L));
        out.put("updatedAt", updatedMs);
        out.put("averageScore", avgScore);
        out.put("authors", Json.asList(doc.get("authors")));
        out.put("genres", Json.asList(doc.get("tags")));
        out.put("description", Json.str(doc, "synopsis"));
        return out;
    }

    private static String joinInts(int[] arr) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(arr[i]);
        }
        return sb.toString();
    }

    private static List<String> splitCsv(String csv) {
        List<String> out = new ArrayList<>();
        if (csv == null || csv.trim().isEmpty()) return out;
        for (String p : csv.split(",")) {
            String t = p.trim();
            if (!t.isEmpty() && !out.contains(t)) out.add(t);
        }
        return out;
    }

    private static String trimSafe(String s) {
        return s == null ? "" : s.trim();
    }

    private static String normKey(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "");
    }

    private static int parseIntSafe(String s, int def) {
        if (s == null || s.trim().isEmpty()) return def;
        try { return Integer.parseInt(s.trim()); }
        catch (NumberFormatException e) { return def; }
    }

    private static String proxyImg(String directUrl) {
        String tok = HttpSupport.registerProxyTarget(directUrl, null, null, false, false);
        return "/api/proxy/asset?t=" + tok;
    }

    private static String stripPrefix(String id) {
        return id != null && id.startsWith("at:") ? id.substring(3) : (id == null ? "" : id);
    }

    private static String formatChapterNumber(Object numObj) {
        if (numObj instanceof Number n) {
            double d = n.doubleValue();
            if (d == Math.rint(d)) return String.valueOf((long) d);
            return String.valueOf(d);
        }
        return numObj == null ? "" : String.valueOf(numObj);
    }

    private static String cleanChapterTitle(String title, String numStr) {
        if (title == null) return "";
        String t = title.trim();
        if (t.equalsIgnoreCase("Chapter " + numStr) || t.equalsIgnoreCase("Ch." + numStr) || t.equalsIgnoreCase("Ch. " + numStr)) {
            return "";
        }
        return t.replaceFirst("(?i)^Chapter\\s+" + java.util.regex.Pattern.quote(numStr) + "\\s*[:\\-—]?\\s*", "").trim();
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
