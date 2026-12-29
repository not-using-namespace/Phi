import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * MangaKatana extractor (from Keiyoushi extensions catalog, prefix "mk:").
 * Covers large English Manhwa, Manga, and Manhua libraries with direct CDN image arrays
 * parsed from chapter var thzq = [...]. Pure Java 17 & Android API 26 compatible.
 */
public final class MangaKatanaClient {
    public static final String BASE = "https://mangakatana.com";
    private static final long CACHE_TTL_MS = 4 * 60 * 1000L;

    private static final Pattern BOOK_LIST = Pattern.compile("id=\"book_list\"[^>]*>([\\s\\S]*?)(?:<ul class=\"uk-pagination\"|</main>|id=\"sidebar\")");
    private static final Pattern ITEM_BLOCK = Pattern.compile("<div class=\"item\"[^>]*data-id=\"\\d+\"[^>]*>([\\s\\S]*?)(?=<div class=\"item\"[^>]*data-id=\"|$)");
    private static final Pattern MANGA_URL = Pattern.compile("href=\"https://mangakatana\\.com/manga/([^\"/?#]+)\"");
    private static final Pattern IMG_SRC = Pattern.compile("<img[^>]+src=\"(https?://[^\"]+)\"");
    private static final Pattern TITLE_LINK = Pattern.compile("<h3 class=\"title\"[^>]*>[\\s\\S]*?<a[^>]*>([^<]+)</a>");
    private static final Pattern STATUS_DIV = Pattern.compile("<div class=\"status ([^\"]+)\"");

    private static final Pattern DETAIL_H1 = Pattern.compile("<h1 class=\"heading\"[^>]*>([^<]+)</h1>|<h1[^>]*>([^<]+)</h1>");
    private static final Pattern DETAIL_COVER = Pattern.compile("<div class=\"cover\"[^>]*>[\\s\\S]*?<img[^>]+src=\"(https?://[^\"]+)\"");
    private static final Pattern DETAIL_SUMMARY = Pattern.compile("<div class=\"summary\"[^>]*>[\\s\\S]*?<p[^>]*>([\\s\\S]*?)</p>");
    private static final Pattern DETAIL_STATUS = Pattern.compile("<div class=\"value status[^\"]*\"[^>]*>([^<]+)</div>");
    private static final Pattern DETAIL_GENRE = Pattern.compile("href=\"https://mangakatana\\.com/genre/[^\"]+\"[^>]*>([^<]+)</a>");

    private static final Pattern CH_LINK = Pattern.compile("href=\"https://mangakatana\\.com/manga/([^\"/?#]+)/(c[0-9.]+[^\"]*)\"[^>]*>([^<]+)</a>");
    private static final Pattern CH_NUM = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)");
    private static final Pattern THZQ_ARR = Pattern.compile("var\\s+thzq\\s*=\\s*\\[([\\s\\S]*?)\\]");
    private static final Pattern SINGLE_URL = Pattern.compile("'(https?://[^']+)'");
    private static final Pattern DOUBLE_URL = Pattern.compile("\"(https?://[^\"]+)\"");
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");

    private record CacheEntry(long expiresAt, Object value) {}
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    public Map<String, Object> browse(String type, String query, int page)
            throws IOException, InterruptedException {
        int safePage = Math.max(1, page);
        String q = query == null ? "" : query.trim();
        String cacheKey = "mk|br|" + q.toLowerCase(Locale.ROOT) + "|" + safePage;
        Object cached = getCached(cacheKey);
        if (cached != null) return (Map<String, Object>) cached;

        String url;
        if (!q.isEmpty()) {
            url = BASE + "/page/" + safePage + "?search=" + HttpSupport.urlEncode(q) + "&search_by=book_name";
        } else {
            url = BASE + "/manga/page/" + safePage + "?order=numc";
        }
        String html = HttpSupport.httpGetText(url, HttpSupport.BROWSER_UA, BASE + "/", BASE, Duration.ofSeconds(14));

        // Direct redirect page when search matches a single exact title
        List<Map<String, Object>> items = new ArrayList<>();
        Matcher blm = BOOK_LIST.matcher(html);
        String scope = blm.find() ? blm.group(1) : html;
        Matcher im = ITEM_BLOCK.matcher(scope);
        Set<String> seen = new HashSet<>();
        while (im.find()) {
            String blk = im.group(1);
            Matcher um = MANGA_URL.matcher(blk);
            if (!um.find()) continue;
            String slug = um.group(1).trim();
            if (slug.isEmpty() || !seen.add(slug)) continue;
            String title = "";
            Matcher tm = TITLE_LINK.matcher(blk);
            if (tm.find()) title = decodeHtml(tm.group(1).trim());
            if (title.isEmpty()) continue;
            String cover = "";
            Matcher cm = IMG_SRC.matcher(blk);
            if (cm.find()) cover = proxyImg(cm.group(1).trim());
            String status = "";
            Matcher sm = STATUS_DIV.matcher(blk);
            if (sm.find()) status = sm.group(1).trim();

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("mangadexId", "mk:" + slug);
            item.put("source", "mangakatana");
            item.put("title", title);
            item.put("mediaType", "manhwa".equalsIgnoreCase(type) ? "manhwa" : "manga");
            item.put("status", status);
            item.put("coverUrl", cover);
            items.add(item);
        }

        // Handle direct manga detail redirect on single-result search
        if (items.isEmpty() && html.contains("id=\"single_book\"")) {
            Matcher canon = Pattern.compile("rel=\"canonical\"\\s+href=\"https://mangakatana\\.com/manga/([^\"/?#]+)\"").matcher(html);
            if (canon.find()) {
                String slug = canon.group(1).trim();
                Map<String, Object> d = parseDetailHtml(slug, html);
                items.add(d);
            }
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("source", "mangakatana");
        out.put("page", safePage);
        out.put("hasNext", items.size() >= 18);
        out.put("items", items);
        cache.put(cacheKey, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    @SuppressWarnings("unchecked")
    private String fetchMangaHtml(String slug) throws IOException, InterruptedException {
        String key = "mk|html|" + slug;
        Object cached = getCached(key);
        if (cached instanceof String s) return s;
        String html = HttpSupport.httpGetText(BASE + "/manga/" + slug, HttpSupport.BROWSER_UA, BASE + "/", BASE, Duration.ofSeconds(14));
        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, html));
        return html;
    }

    private Map<String, Object> parseDetailHtml(String slug, String html) {
        String title = "";
        Matcher hm = DETAIL_H1.matcher(html);
        if (hm.find()) title = decodeHtml(firstNonEmpty(hm.group(1), hm.group(2)));
        String cover = "";
        Matcher cm = DETAIL_COVER.matcher(html);
        if (cm.find()) cover = proxyImg(cm.group(1).trim());
        String desc = "";
        Matcher sm = DETAIL_SUMMARY.matcher(html);
        if (sm.find()) desc = decodeHtml(HTML_TAG.matcher(sm.group(1)).replaceAll(" ").replaceAll("\\s+", " ").trim());
        String status = "";
        Matcher stm = DETAIL_STATUS.matcher(html);
        if (stm.find()) status = decodeHtml(stm.group(1).trim());
        List<String> tags = new ArrayList<>();
        Matcher gm = DETAIL_GENRE.matcher(html);
        while (gm.find() && tags.size() < 12) {
            String g = decodeHtml(gm.group(1).trim());
            if (!g.isEmpty() && !tags.contains(g)) tags.add(g);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mangadexId", "mk:" + slug);
        out.put("source", "mangakatana");
        out.put("title", title);
        out.put("mediaType", tags.stream().anyMatch(t -> t.toLowerCase(Locale.ROOT).contains("webtoon") || t.toLowerCase(Locale.ROOT).contains("manhwa")) ? "manhwa" : "manga");
        out.put("status", status);
        out.put("description", desc);
        out.put("tags", tags);
        out.put("coverUrl", cover);
        return out;
    }

    public Map<String, Object> detail(String rawId) throws IOException, InterruptedException {
        String slug = stripPrefix(rawId);
        return parseDetailHtml(slug, fetchMangaHtml(slug));
    }

    public Map<String, Object> chapters(String rawId, String order) throws IOException, InterruptedException {
        String slug = stripPrefix(rawId);
        String html = fetchMangaHtml(slug);
        List<Map<String, Object>> list = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Matcher m = CH_LINK.matcher(html);
        while (m.find()) {
            String mSlug = m.group(1).trim();
            String chSlug = m.group(2).trim();
            if (!mSlug.equals(slug) || !seen.add(chSlug)) continue;
            String label = decodeHtml(m.group(3).trim());
            String num = "";
            Matcher sm = Pattern.compile("(?i)^c([0-9]+(?:[._-][0-9]+)?)").matcher(chSlug);
            if (sm.find()) {
                num = sm.group(1).replace('_', '.').replace('-', '.');
            } else {
                Matcher lm = Pattern.compile("(?i)(?:chapter|ch\\.?)\\s*([0-9]+(?:\\.[0-9]+)?)").matcher(label);
                if (lm.find()) num = lm.group(1);
            }
            if (!num.isEmpty()) {
                try {
                    double d = Double.parseDouble(num);
                    if (Math.abs(d - Math.rint(d)) < 1e-6) num = String.valueOf((long) Math.rint(d));
                    else num = new java.math.BigDecimal(num).stripTrailingZeros().toPlainString();
                } catch (NumberFormatException ignored) {}
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", "mk:" + slug + "/" + chSlug);
            row.put("chapter", num);
            row.put("title", label);
            row.put("group", "MangaKatana");
            row.put("source", "mangakatana");
            row.put("readable", true);
            list.add(row);
        }
        boolean desc = "desc".equalsIgnoreCase(order);
        list.sort((a, b) -> {
            double da = parseDoubleSafe(Json.str(a, "chapter"));
            double db = parseDoubleSafe(Json.str(b, "chapter"));
            return desc ? Double.compare(db, da) : Double.compare(da, db);
        });
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mangadexId", "mk:" + slug);
        out.put("source", "mangakatana");
        out.put("total", list.size());
        out.put("chapters", list);
        return out;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> pages(String rawChapterId) throws IOException, InterruptedException {
        String clean = stripPrefix(rawChapterId);
        int slash = clean.indexOf('/');
        if (slash <= 0 || slash >= clean.length() - 1) {
            throw new IllegalArgumentException("Invalid MangaKatana chapter id: " + rawChapterId);
        }
        String slug = clean.substring(0, slash);
        String chSlug = clean.substring(slash + 1);
        String key = "mk|pg|" + slug + "|" + chSlug;
        Object cached = getCached(key);
        if (cached != null) return (Map<String, Object>) cached;

        String url = BASE + "/manga/" + slug + "/" + chSlug;
        String html = HttpSupport.httpGetText(url, HttpSupport.BROWSER_UA, BASE + "/manga/" + slug, BASE, Duration.ofSeconds(14));
        Matcher tm = THZQ_ARR.matcher(html);
        List<String> pages = new ArrayList<>();
        if (tm.find()) {
            String arr = tm.group(1);
            Matcher um = SINGLE_URL.matcher(arr);
            while (um.find()) pages.add(proxyImg(um.group(1)));
            if (pages.isEmpty()) {
                Matcher dm = DOUBLE_URL.matcher(arr);
                while (dm.find()) pages.add(proxyImg(dm.group(1)));
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("chapterId", "mk:" + slug + "/" + chSlug);
        out.put("source", "mangakatana");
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
        return s.startsWith("mk:") ? s.substring(3) : s;
    }

    private static String firstNonEmpty(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        return b == null ? "" : b.trim();
    }

    private static String decodeHtml(String s) {
        if (s == null) return "";
        return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&#039;", "'")
            .replace("&rsquo;", "'").replace("&ndash;", "-").replace("&nbsp;", " ").trim();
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
