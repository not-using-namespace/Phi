import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mgeko (https://www.mgeko.cc) mirror extractor (Server 5, prefix "mg:").
 * Uses JSON catalog browse (/browse-comics/data/), HTML search/detail/chapters,
 * and proxies chapter images with required Referer/Origin headers.
 * Compatible with pure Java 17 & Android API 26+.
 */
public final class MgekoClient {
    public static final String BASE = "https://www.mgeko.cc";
    private static final long CACHE_TTL_MS = 4 * 60 * 1000L;

    private static final Pattern NOVEL_ITEM = Pattern.compile("<li class=\"novel-item\"[^>]*>([\\s\\S]*?)</li>");
    private static final Pattern MANGA_HREF = Pattern.compile("href=\"(?:/manga/|https://www\\.mgeko\\.cc/manga/)([^\"/?#]+)/?\"");
    private static final Pattern IMG_ATTR = Pattern.compile("(?:data-src|src)=\"(https?://[^\"]+|/[^\"]+)\"");
    private static final Pattern TITLE_ATTR = Pattern.compile("title=\"([^\"]+)\"");
    private static final Pattern H4_TEXT = Pattern.compile("<h4[^>]*>([\\s\\S]*?)</h4>");

    private static final Pattern DETAIL_H1 = Pattern.compile("<h1[^>]*class=\"[^\"]*novel-title[^\"]*\"[^>]*>([\\s\\S]*?)</h1>|<h1[^>]*>([\\s\\S]*?)</h1>");
    private static final Pattern DETAIL_COVER = Pattern.compile("<figure class=\"cover\"[^>]*>[\\s\\S]*?(?:data-src|src)=\"(https?://[^\"]+|/[^\"]+)\"");
    private static final Pattern DETAIL_SUMMARY = Pattern.compile("<p class=\"description\"[^>]*>([\\s\\S]*?)</p>|<div class=\"content\"[^>]*>([\\s\\S]*?)</div>");
    private static final Pattern DETAIL_AUTHOR = Pattern.compile("itemprop=\"author\"[^>]*>([^<]+)</span>|author[^>]*>([^<]+)</a>");
    private static final Pattern DETAIL_STATUS = Pattern.compile("<strong class=\"(?:ongoing|completed|hiatus|cancelled)\"[^>]*>([^<]+)</strong>");
    private static final Pattern DETAIL_GENRE = Pattern.compile("property=\"genre\"[^>]*>([^<]+)</a>|include_genres=[^\"]*\"[^>]*>([^<]+)</a>");

    private static final Pattern CH_LINK = Pattern.compile("href=\"(?:/reader/en/|https://www\\.mgeko\\.cc/reader/en/)([^\"/?#]+)/?\"[^>]*>([\\s\\S]*?)</a>");
    private static final Pattern CH_NUM = Pattern.compile("chapter[-_\\s]*([0-9]+(?:[._-][0-9]+)?)", Pattern.CASE_INSENSITIVE);
    private static final Pattern CH_TITLE_STRONG = Pattern.compile("<strong class=\"chapter-title\"[^>]*>([\\s\\S]*?)</strong>");
    private static final Pattern CH_TIME = Pattern.compile("datetime=\"([^\"]+)\"");
    private static final Pattern READER_BLOCK = Pattern.compile("id=\"chapter-reader\"[^>]*>([\\s\\S]*?)</div>");
    private static final Pattern ANY_IMG_SRC = Pattern.compile("<img[^>]+(?:data-src|src)=\"(https?://[^\"]+|/[^\"]+)\"");

    private record CacheEntry(long expiresAt, Object value) {}
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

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
        int safePage = Math.max(1, parseIntSafe(f.get("page"), 1));
        int safeLimit = Math.max(1, Math.min(36, parseIntSafe(f.get("limit"), 24)));
        String query = trimSafe(f.get("q"));
        String sort = trimSafe(f.get("sort")).toLowerCase(Locale.ROOT);
        String genres = trimSafe(f.get("genres"));
        if (genres.isEmpty()) genres = trimSafe(f.get("genre"));
        String excludeGenres = trimSafe(f.get("excludeGenres"));
        if (excludeGenres.isEmpty()) excludeGenres = trimSafe(f.get("excludeGenre"));

        String cacheKey = "mg|adv|" + query.toLowerCase(Locale.ROOT) + "|" + sort + "|" + genres
            + "|" + excludeGenres + "|" + safePage + "|" + safeLimit;
        Object cached = getCached(cacheKey);
        if (cached != null) return (Map<String, Object>) cached;

        List<Map<String, Object>> items = new ArrayList<>();
        int total = 0;
        boolean hasNext = false;

        if (!query.isEmpty()) {
            String url = BASE + "/search/?search=" + HttpSupport.urlEncode(query);
            String html = HttpSupport.httpGetText(url, HttpSupport.BROWSER_UA, BASE + "/", BASE, Duration.ofSeconds(14));
            Matcher nm = NOVEL_ITEM.matcher(html);
            Set<String> seen = new HashSet<>();
            while (nm.find()) {
                String block = nm.group(1);
                Matcher hm = MANGA_HREF.matcher(block);
                if (!hm.find()) continue;
                String slug = hm.group(1).trim();
                if (slug.isEmpty() || !seen.add(slug)) continue;
                String title = decodeHtml(stripTags(firstNonEmpty(firstMatch(H4_TEXT, block, 1), firstMatch(TITLE_ATTR, block, 1))));
                if (title.isEmpty()) title = humanizeSlug(slug);
                String imgRaw = firstMatch(IMG_ATTR, block, 1);
                String coverUrl = imgRaw.isEmpty() ? "" : proxyImg(resolveAbsUrl(imgRaw));
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("mangadexId", "mg:" + slug);
                item.put("source", "mgeko");
                item.put("mediaType", guessTypeFromSlug(slug));
                item.put("title", title);
                item.put("coverUrl", coverUrl);
                item.put("status", "");
                item.put("seasonYear", 0);
                item.put("authors", List.of());
                item.put("genres", List.of());
                items.add(item);
                if (items.size() >= safeLimit) break;
            }
            total = items.size();
            hasNext = false;
        } else {
            String mgSort = switch (sort) {
                case "latest", "latestuploadedchapter", "updated" -> "Updated";
                case "newest", "year", "new" -> "New";
                default -> "views";
            };
            StringBuilder url = new StringBuilder(BASE)
                .append("/browse-comics/data/?results=").append(safePage)
                .append("&filter=").append(HttpSupport.urlEncode(mgSort));
            if (!genres.isEmpty()) {
                url.append("&include_genres=").append(HttpSupport.urlEncode(genres));
            }
            if (!excludeGenres.isEmpty()) {
                url.append("&exclude_genres=").append(HttpSupport.urlEncode(excludeGenres));
            }
            String raw = HttpSupport.httpGetText(url.toString(), HttpSupport.BROWSER_UA, BASE + "/browse-comics/", BASE, Duration.ofSeconds(14));
            String html = raw;
            if (raw.trim().startsWith("{")) {
                Map<String, Object> json = Json.asMap(Json.parse(raw));
                html = Json.str(json, "results_html");
                total = Json.numInt(json.get("num_filtered"), 0);
                hasNext = total > 0 ? (safePage * 24 < total) : false;
            }
            Matcher nm = NOVEL_ITEM.matcher(html);
            Set<String> seen = new HashSet<>();
            while (nm.find()) {
                String block = nm.group(1);
                Matcher hm = MANGA_HREF.matcher(block);
                if (!hm.find()) continue;
                String slug = hm.group(1).trim();
                if (slug.isEmpty() || !seen.add(slug)) continue;
                String title = decodeHtml(stripTags(firstNonEmpty(firstMatch(H4_TEXT, block, 1), firstMatch(TITLE_ATTR, block, 1))));
                if (title.isEmpty()) title = humanizeSlug(slug);
                String imgRaw = firstMatch(IMG_ATTR, block, 1);
                String coverUrl = imgRaw.isEmpty() ? "" : proxyImg(resolveAbsUrl(imgRaw));
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("mangadexId", "mg:" + slug);
                item.put("source", "mgeko");
                item.put("mediaType", "manhwa");
                item.put("title", title);
                item.put("coverUrl", coverUrl);
                item.put("status", "");
                item.put("seasonYear", 0);
                item.put("authors", List.of());
                item.put("genres", List.of());
                items.add(item);
                if (items.size() >= safeLimit) break;
            }
            if (total <= 0) total = items.size();
            if (!hasNext && items.size() >= 20) hasNext = true;
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", items);
        out.put("source", "mgeko");
        out.put("total", total);
        out.put("page", safePage);
        out.put("limit", safeLimit);
        out.put("hasNextPage", hasNext);
        cache.put(cacheKey, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> detail(String rawId) throws IOException, InterruptedException {
        String slug = stripPrefix(rawId);
        String cacheKey = "mg|detail|" + slug;
        Object cached = getCached(cacheKey);
        if (cached != null) return (Map<String, Object>) cached;

        String url = BASE + "/manga/" + HttpSupport.urlEncode(slug) + "/";
        String html = HttpSupport.httpGetText(url, HttpSupport.BROWSER_UA, BASE + "/", BASE, Duration.ofSeconds(14));

        String title = "";
        Matcher tm = DETAIL_H1.matcher(html);
        if (tm.find()) {
            title = decodeHtml(stripTags(firstNonEmpty(tm.group(1), tm.group(2))));
        }
        if (title.isEmpty()) title = humanizeSlug(slug);

        String coverRaw = firstMatch(DETAIL_COVER, html, 1);
        String desc = "";
        Matcher sm = DETAIL_SUMMARY.matcher(html);
        if (sm.find()) {
            desc = decodeHtml(stripTags(firstNonEmpty(sm.group(1), sm.group(2))));
        }
        List<String> authors = new ArrayList<>();
        Matcher am = DETAIL_AUTHOR.matcher(html);
        while (am.find()) {
            String a = decodeHtml(stripTags(firstNonEmpty(am.group(1), am.group(2))));
            if (!a.isEmpty() && !authors.contains(a)) authors.add(a);
        }
        String status = decodeHtml(stripTags(firstMatch(DETAIL_STATUS, html, 1))).toUpperCase(Locale.ROOT);
        List<String> genres = new ArrayList<>();
        Matcher gm = DETAIL_GENRE.matcher(html);
        while (gm.find()) {
            String g = decodeHtml(stripTags(firstNonEmpty(gm.group(1), gm.group(2))));
            if (!g.isEmpty() && !genres.contains(g)) genres.add(g);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mangadexId", "mg:" + slug);
        out.put("source", "mgeko");
        out.put("mediaType", guessTypeFromSlug(slug));
        out.put("title", title);
        out.put("coverUrl", coverRaw.isEmpty() ? "" : proxyImg(resolveAbsUrl(coverRaw)));
        out.put("status", status);
        out.put("seasonYear", 0);
        out.put("authors", authors);
        out.put("genres", genres);
        out.put("description", desc);
        cache.put(cacheKey, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> chapters(String rawId, String order) throws IOException, InterruptedException {
        String slug = stripPrefix(rawId);
        String cacheKey = "mg|chapters|" + slug;
        List<Map<String, Object>> baseList = (List<Map<String, Object>>) getCached(cacheKey);

        if (baseList == null) {
            String url = BASE + "/manga/" + HttpSupport.urlEncode(slug) + "/all-chapters/";
            String html = HttpSupport.httpGetText(url, HttpSupport.BROWSER_UA, BASE + "/manga/" + slug + "/", BASE, Duration.ofSeconds(15));
            baseList = new ArrayList<>();
            Set<String> seenSlugs = new HashSet<>();
            Matcher m = CH_LINK.matcher(html);
            while (m.find()) {
                String chSlug = m.group(1).trim();
                String inner = m.group(2);
                if (chSlug.isEmpty() || !seenSlugs.add(chSlug)) continue;

                String labelRaw = decodeHtml(stripTags(firstNonEmpty(firstMatch(CH_TITLE_STRONG, inner, 1), inner))).trim();
                String numStr = extractChapterNumber(chSlug, labelRaw);
                double numVal = parseDoubleSafe(numStr, -1.0);
                String pub = firstMatch(CH_TIME, inner, 1);

                Map<String, Object> ch = new LinkedHashMap<>();
                ch.put("id", "mg:" + chSlug);
                ch.put("chapter", numStr.isEmpty() ? labelRaw : numStr);
                ch.put("chapterNum", numVal >= 0 ? numVal : 0.0);
                ch.put("volume", "");
                ch.put("title", "");
                ch.put("language", "en");
                ch.put("pages", 0);
                ch.put("externalUrl", "");
                ch.put("readable", true);
                ch.put("scanId", "mgeko");
                ch.put("group", "Mgeko (Server 5)");
                ch.put("publishAt", pub);
                ch.put("source", "mgeko");
                baseList.add(ch);
            }
            cache.put(cacheKey, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, baseList));
        }

        List<Map<String, Object>> sorted = new ArrayList<>(baseList);
        boolean desc = "desc".equalsIgnoreCase(order);
        sorted.sort((a, b) -> {
            double na = Json.numDouble(a.get("chapterNum"), 0.0);
            double nb = Json.numDouble(b.get("chapterNum"), 0.0);
            int cmp = desc ? Double.compare(nb, na) : Double.compare(na, nb);
            if (cmp != 0) return cmp;
            return Json.str(a, "id").compareToIgnoreCase(Json.str(b, "id"));
        });

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mangaId", "mg:" + slug);
        out.put("source", "mgeko");
        out.put("total", sorted.size());
        out.put("hostedCount", sorted.size());
        out.put("chapters", sorted);
        return out;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> pages(String rawChapterId) throws IOException, InterruptedException {
        String chSlug = stripPrefix(rawChapterId);
        String cacheKey = "mg|pages|" + chSlug;
        Object cached = getCached(cacheKey);
        if (cached != null) return (Map<String, Object>) cached;

        String url = BASE + "/reader/en/" + HttpSupport.urlEncode(chSlug) + "/";
        String html = HttpSupport.httpGetText(url, HttpSupport.BROWSER_UA, BASE + "/", BASE, Duration.ofSeconds(15));

        String readerHtml = firstMatch(READER_BLOCK, html, 1);
        if (readerHtml.isEmpty()) readerHtml = html;

        List<String> pages = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Matcher im = ANY_IMG_SRC.matcher(readerHtml);
        while (im.find()) {
            String src = im.group(1).trim();
            String low = src.toLowerCase(Locale.ROOT);
            if (src.isEmpty() || low.startsWith("data:")
                    || low.contains("credits-mgeko")
                    || low.contains("loading")
                    || low.contains("logo")
                    || low.contains("avatar")
                    || low.contains("banner")) {
                continue;
            }
            if (!low.contains("imgsrv") && !low.contains("mgeko") && !low.contains("/media/")) {
                if (readerHtml == html) continue;
            }
            String abs = resolveAbsUrl(src);
            if (!seen.add(abs)) continue;
            pages.add(proxyImg(abs));
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("chapterId", "mg:" + chSlug);
        out.put("source", "mgeko");
        out.put("pageCount", pages.size());
        out.put("pages", pages);
        cache.put(cacheKey, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    private static String proxyImg(String directUrl) {
        String tok = HttpSupport.registerProxyTarget(directUrl, BASE + "/", BASE, false, false);
        return "/api/proxy/asset?t=" + tok;
    }

    private static String resolveAbsUrl(String src) {
        if (src.startsWith("http://") || src.startsWith("https://")) return src;
        if (src.startsWith("//")) return "https:" + src;
        if (src.startsWith("/")) return BASE + src;
        return BASE + "/" + src;
    }

    private static String stripPrefix(String id) {
        if (id == null) return "";
        String s = id.trim();
        return s.startsWith("mg:") ? s.substring(3) : s;
    }

    private static String extractChapterNumber(String slug, String label) {
        String raw = "";
        Matcher m1 = CH_NUM.matcher(label == null ? "" : label);
        if (m1.find()) raw = m1.group(1).replace('_', '.').replace('-', '.');
        if (raw.isEmpty()) {
            Matcher m2 = CH_NUM.matcher(slug == null ? "" : slug);
            if (m2.find()) raw = m2.group(1).replace('_', '.').replace('-', '.');
        }
        if (raw.isEmpty()) return "";
        try {
            double d = Double.parseDouble(raw);
            if (Math.abs(d - Math.rint(d)) < 1e-6) return String.valueOf((long) Math.rint(d));
            return new java.math.BigDecimal(raw).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException ignored) {
            return raw;
        }
    }

    private static String guessTypeFromSlug(String slug) {
        String low = slug == null ? "" : slug.toLowerCase(Locale.ROOT);
        if (low.contains("manhua")) return "manhua";
        if (low.contains("manga")) return "manga";
        return "manhwa";
    }

    private static String humanizeSlug(String slug) {
        if (slug == null) return "";
        String[] parts = slug.replaceAll("[-_]+", " ").trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1));
        }
        return sb.toString();
    }

    private static String firstMatch(Pattern p, String text, int group) {
        if (text == null || text.isEmpty()) return "";
        Matcher m = p.matcher(text);
        return m.find() && m.group(group) != null ? m.group(group) : "";
    }

    private static String firstNonEmpty(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a;
        return b == null ? "" : b;
    }

    private static String stripTags(String s) {
        return s == null ? "" : s.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
    }

    private static String decodeHtml(String s) {
        if (s == null) return "";
        return s.replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .trim();
    }

    private static String trimSafe(String s) {
        return s == null ? "" : s.trim();
    }

    private static int parseIntSafe(String s, int def) {
        if (s == null || s.trim().isEmpty()) return def;
        try { return Integer.parseInt(s.trim()); }
        catch (NumberFormatException e) { return def; }
    }

    private static double parseDoubleSafe(String s, double def) {
        if (s == null || s.trim().isEmpty()) return def;
        try { return Double.parseDouble(s.trim()); }
        catch (NumberFormatException e) { return def; }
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
