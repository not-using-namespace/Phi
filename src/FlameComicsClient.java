import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * FlameComics extractor (from Keiyoushi extensions catalog, prefix "fc:").
 * Uses the public /api/series JSON catalog, Next.js __NEXT_DATA__ for series/chapters,
 * and direct WebP image strips served via cdn.flamecomics.xyz.
 * Pure Java 17 & Android API 26 compatible.
 */
public final class FlameComicsClient {
    public static final String BASE = "https://flamecomics.xyz";
    public static final String CDN = "https://cdn.flamecomics.xyz";
    private static final long CACHE_TTL_MS = 5 * 60 * 1000L;

    private static final Pattern NEXT_DATA = Pattern.compile("<script id=\"__NEXT_DATA__\"[^>]*>([\\s\\S]*?)</script>");
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");

    private record CacheEntry(long expiresAt, Object value) {}
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> loadCatalog() throws IOException, InterruptedException {
        String key = "fc|catalog";
        Object cached = getCached(key);
        if (cached != null) return (List<Map<String, Object>>) cached;

        String raw = HttpSupport.httpGetText(BASE + "/api/series", HttpSupport.BROWSER_UA, BASE + "/", BASE, Duration.ofSeconds(14));
        List<Object> arr = Json.asList(Json.parse(raw));
        List<Map<String, Object>> out = new ArrayList<>(arr.size());
        for (Object obj : arr) {
            Map<String, Object> m = Json.asMap(obj);
            String id = Json.str(m, "id");
            String label = Json.str(m, "label").trim();
            if (id.isEmpty() || label.isEmpty()) continue;
            String img = Json.str(m, "image").trim();
            String coverDirect = img.isEmpty() ? "" : (CDN + "/uploads/images/series/" + id + "/" + img);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("mangadexId", "fc:" + id);
            item.put("source", "flamecomics");
            item.put("title", label);
            item.put("mediaType", "manhwa");
            item.put("status", Json.str(m, "status"));
            item.put("chapterCount", parseIntSafe(Json.str(m, "chapter_count"), 0));
            item.put("coverUrl", coverDirect.isEmpty() ? "" : proxyImg(coverDirect));
            out.add(item);
        }
        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    public Map<String, Object> browse(String type, String query, String sort, int page, int limit)
            throws IOException, InterruptedException {
        int safePage = Math.max(1, page);
        int safeLimit = Math.max(1, Math.min(36, limit));
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<Map<String, Object>> catalog = loadCatalog();
        List<Map<String, Object>> filtered = new ArrayList<>();
        if (q.isEmpty()) {
            filtered.addAll(catalog);
        } else {
            String qNorm = ComicAliasResolver.norm(q);
            Set<String> qTokens = ComicAliasResolver.contentTokens(qNorm);
            for (Map<String, Object> it : catalog) {
                String t = Json.str(it, "title").toLowerCase(Locale.ROOT);
                String tNorm = ComicAliasResolver.norm(t);
                if (tNorm.equals(qNorm) || (qNorm.length() >= 4 && tNorm.contains(qNorm))) {
                    filtered.add(it);
                    continue;
                }
                if (qTokens.isEmpty()) continue;
                Set<String> tTokens = ComicAliasResolver.contentTokens(tNorm);
                int hits = 0;
                for (String tk : qTokens) {
                    if (tTokens.contains(tk)) hits++;
                }
                int needed = Math.max(1, (int) Math.ceil(qTokens.size() * 0.70));
                if (qTokens.size() >= 2 && hits < 2) continue;
                if (hits >= needed) filtered.add(it);
            }
            filtered.sort((a, b) -> {
                double sa = ComicAliasResolver.overlapScore(qNorm, ComicAliasResolver.norm(Json.str(a, "title")));
                double sb = ComicAliasResolver.overlapScore(qNorm, ComicAliasResolver.norm(Json.str(b, "title")));
                return Double.compare(sb, sa);
            });
        }
        int from = Math.min(filtered.size(), (safePage - 1) * safeLimit);
        int to = Math.min(filtered.size(), from + safeLimit);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("source", "flamecomics");
        res.put("page", safePage);
        res.put("limit", safeLimit);
        res.put("total", filtered.size());
        res.put("hasNext", to < filtered.size());
        res.put("items", filtered.subList(from, to));
        return res;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> fetchSeriesPageProps(String seriesId) throws IOException, InterruptedException {
        String key = "fc|sp|" + seriesId;
        Object cached = getCached(key);
        if (cached != null) return (Map<String, Object>) cached;

        String html = HttpSupport.httpGetText(BASE + "/series/" + seriesId, HttpSupport.BROWSER_UA, BASE + "/", BASE, Duration.ofSeconds(14));
        Matcher m = NEXT_DATA.matcher(html);
        if (!m.find()) throw new IOException("FlameComics __NEXT_DATA__ missing for series " + seriesId);
        Map<String, Object> root = Json.asMap(Json.parse(m.group(1)));
        Map<String, Object> pp = Json.asMap(Json.asMap(root.get("props")).get("pageProps"));
        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, pp));
        return pp;
    }

    public Map<String, Object> detail(String rawId) throws IOException, InterruptedException {
        String sid = stripPrefix(rawId);
        Map<String, Object> pp = fetchSeriesPageProps(sid);
        Map<String, Object> s = Json.asMap(pp.get("series"));
        String title = Json.str(s, "title").trim();
        String img = Json.str(s, "cover").trim();
        if (img.isEmpty()) img = Json.str(s, "image").trim();
        String coverDirect = img.isEmpty() ? "" : (img.startsWith("http") ? img : (CDN + "/uploads/images/series/" + sid + "/" + img));
        String desc = cleanHtml(Json.str(s, "description"));
        List<String> tags = new ArrayList<>();
        for (Object g : Json.asList(s.get("tags"))) {
            String gs = Json.str(g).trim();
            if (!gs.isEmpty()) tags.add(gs);
        }
        List<Object> chArr = Json.asList(pp.get("chapters"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mangadexId", "fc:" + sid);
        out.put("source", "flamecomics");
        out.put("title", title);
        out.put("mediaType", "manhwa");
        out.put("status", Json.str(s, "status"));
        out.put("author", Json.str(s, "author"));
        out.put("description", desc);
        out.put("tags", tags);
        out.put("chapterCount", chArr.size());
        out.put("coverUrl", coverDirect.isEmpty() ? "" : proxyImg(coverDirect));
        return out;
    }

    public Map<String, Object> chapters(String rawId, String order) throws IOException, InterruptedException {
        String sid = stripPrefix(rawId);
        Map<String, Object> pp = fetchSeriesPageProps(sid);
        List<Object> chArr = Json.asList(pp.get("chapters"));
        List<Map<String, Object>> list = new ArrayList<>(chArr.size());
        for (Object obj : chArr) {
            Map<String, Object> c = Json.asMap(obj);
            String tok = Json.str(c, "token").trim();
            if (tok.isEmpty()) continue;
            String chNum = formatChapterNum(Json.str(c, "chapter"));
            String chTitle = Json.str(c, "title").trim();
            long relSec = Json.numLong(c.get("release_date"), 0L);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", "fc:" + sid + "/" + tok);
            row.put("chapter", chNum);
            row.put("title", chTitle);
            row.put("group", "FlameComics");
            row.put("source", "flamecomics");
            row.put("readable", true);
            row.put("publishedAt", relSec > 0 ? relSec * 1000L : 0L);
            list.add(row);
        }
        boolean desc = "desc".equalsIgnoreCase(order);
        list.sort((a, b) -> {
            double da = parseDoubleSafe(Json.str(a, "chapter"));
            double db = parseDoubleSafe(Json.str(b, "chapter"));
            return desc ? Double.compare(db, da) : Double.compare(da, db);
        });
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mangadexId", "fc:" + sid);
        out.put("source", "flamecomics");
        out.put("total", list.size());
        out.put("chapters", list);
        return out;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> pages(String rawChapterId) throws IOException, InterruptedException {
        String clean = stripPrefix(rawChapterId);
        int slash = clean.indexOf('/');
        if (slash <= 0 || slash >= clean.length() - 1) {
            throw new IllegalArgumentException("Invalid FlameComics chapter id: " + rawChapterId);
        }
        String sid = clean.substring(0, slash);
        String tok = clean.substring(slash + 1);

        String key = "fc|pg|" + sid + "|" + tok;
        Object cached = getCached(key);
        if (cached != null) return (Map<String, Object>) cached;

        String html = HttpSupport.httpGetText(BASE + "/series/" + sid + "/" + tok, HttpSupport.BROWSER_UA, BASE + "/series/" + sid, BASE, Duration.ofSeconds(14));
        Matcher m = NEXT_DATA.matcher(html);
        if (!m.find()) throw new IOException("FlameComics chapter __NEXT_DATA__ missing");
        Map<String, Object> root = Json.asMap(Json.parse(m.group(1)));
        Map<String, Object> pp = Json.asMap(Json.asMap(root.get("props")).get("pageProps"));
        Map<String, Object> ch = Json.asMap(pp.get("chapter"));
        Map<String, Object> images = Json.asMap(ch.get("images"));

        List<Map.Entry<String, Object>> sorted = new ArrayList<>(images.entrySet());
        sorted.sort((a, b) -> Integer.compare(parseIntSafe(a.getKey(), 0), parseIntSafe(b.getKey(), 0)));

        List<String> pages = new ArrayList<>(sorted.size());
        for (Map.Entry<String, Object> e : sorted) {
            Map<String, Object> im = Json.asMap(e.getValue());
            String name = Json.str(im, "name").trim();
            if (name.isEmpty()) continue;
            String abs = CDN + "/uploads/images/series/" + sid + "/" + tok + "/" + HttpSupport.urlEncode(name).replace("+", "%20");
            pages.add(proxyImg(abs));
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("chapterId", "fc:" + sid + "/" + tok);
        out.put("source", "flamecomics");
        out.put("pageCount", pages.size());
        out.put("pages", pages);
        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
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

    private static String stripPrefix(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        return s.startsWith("fc:") ? s.substring(3) : s;
    }

    private static String formatChapterNum(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        try {
            double d = Double.parseDouble(s);
            if (Math.abs(d - Math.rint(d)) < 1e-6) return String.valueOf((long) Math.rint(d));
            return new java.math.BigDecimal(s).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException ignored) {
            return s;
        }
    }

    private static String cleanHtml(String html) {
        if (html == null) return "";
        return HTML_TAG.matcher(html).replaceAll(" ")
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ")
            .replaceAll("\\s+", " ").trim();
    }

    private static int parseIntSafe(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    private static double parseDoubleSafe(String s) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return 0.0; }
    }

    private static String proxyImg(String directUrl) {
        if (directUrl == null || directUrl.isEmpty()) return "";
        String tok = HttpSupport.registerProxyTarget(directUrl, BASE + "/", BASE, false, false);
        return "/api/proxy/asset?t=" + tok;
    }
}
