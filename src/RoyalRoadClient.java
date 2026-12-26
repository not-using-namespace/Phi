import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java client for Royal Road (keyless RSS syndication + HTML chapters).
 * Free, zero-server English web fiction source.
 * Compatible with JDK 17 and Android API 26+.
 */
public final class RoyalRoadClient {
    private static final String BASE = "https://www.royalroad.com";
    private static final long CACHE_TTL_MS = 10L * 60L * 1000L;
    private static final long CH_CACHE_TTL_MS = 30L * 60L * 1000L;
    private static final Pattern LIST_ITEM = Pattern.compile("(?is)<div[^>]*class=\"[^\"]*fiction-list-item[^\"]*\"[^>]*>(.*?)</div>\\s*(?=<div[^>]*class=\"[^\"]*fiction-list-item|<ul class=\"pagination|</div\\s*>\\s*</div)");
    private static final Pattern TITLE_LINK = Pattern.compile("(?is)<h2[^>]*class=\"[^\"]*fiction-title[^\"]*\"[^>]*>\\s*<a[^>]*href=\"/fiction/(\\d+)[^\"]*\"[^>]*>(.*?)</a>");
    private static final Pattern IMG_SRC = Pattern.compile("(?is)<img[^>]*src=\"([^\"]+)\"");
    private static final Pattern DESC_DIV = Pattern.compile("(?is)<div[^>]*id=\"description-\\d+\"[^>]*>(.*?)</div>");
    private static final Pattern TAG_SPAN = Pattern.compile("(?is)class=\"[^\"]*fiction-tag[^\"]*\"[^>]*>(.*?)</a>");
    private static final Pattern DETAIL_TITLE = Pattern.compile("(?is)<h1[^>]*property=\"name\"[^>]*>(.*?)</h1>|<h1[^>]*>(.*?)</h1>");
    private static final Pattern DETAIL_AUTHOR = Pattern.compile("(?is)<a[^>]*property=\"author\"[^>]*>(.*?)</a>|href=\"/profile/\\d+\"[^>]*>(.*?)</a>");
    private static final Pattern DETAIL_COVER = Pattern.compile("(?is)<img[^>]*property=\"image\"[^>]*src=\"([^\"]+)\"|<img[^>]*class=\"[^\"]*thumbnail[^\"]*\"[^>]*src=\"([^\"]+)\"");
    private static final Pattern RSS_ITEM = Pattern.compile("(?is)<item>(.*?)</item>");
    private static final Pattern RSS_TITLE = Pattern.compile("(?is)<title>(?:<!\\[CDATA\\[)?(.*?)(?:\\]\\]>)?</title>");
    private static final Pattern RSS_LINK = Pattern.compile("(?is)<link>(.*?)</link>");
    private static final Pattern RSS_PUB = Pattern.compile("(?is)<pubDate>(.*?)</pubDate>");
    private static final Pattern TOC_ROW = Pattern.compile("(?is)<tr[^>]*data-url=\"(/fiction/\\d+/[^\"/]+/chapter/(\\d+)/[^\"]*)\"[^>]*>(.*?)</tr>");
    private static final Pattern CH_TITLE = Pattern.compile("(?is)<h1[^>]*class=\"[^\"]*font-white[^\"]*\"[^>]*>(.*?)</h1>|<h1[^>]*>(.*?)</h1>");

    private static final class CacheEntry {
        final long expiresAt;
        final Object value;
        CacheEntry(long expiresAt, Object value) { this.expiresAt = expiresAt; this.value = value; }
    }

    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private final Object rateLock = new Object();
    private long lastRequestAt = 0L;

    private void throttle() {
        synchronized (rateLock) {
            long now = System.currentTimeMillis();
            long wait = 450L - (now - lastRequestAt);
            if (wait > 0) {
                try { Thread.sleep(wait); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
            }
            lastRequestAt = System.currentTimeMillis();
        }
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> browse(String query, String sort, int page) throws IOException {
        String q = query == null ? "" : query.trim();
        int safePage = Math.max(1, page);
        String url;
        if (!q.isEmpty()) {
            url = BASE + "/fictions/search?title=" + HttpSupport.urlEncode(q) + "&page=" + safePage;
        } else {
            String s = sort == null ? "trending" : sort.toLowerCase(Locale.ROOT);
            if (s.contains("score") || s.contains("top") || s.contains("best")) {
                url = BASE + "/fictions/best-rated?page=" + safePage;
            } else if (s.contains("pop")) {
                url = BASE + "/fictions/active-popular?page=" + safePage;
            } else {
                url = BASE + "/fictions/trending?page=" + safePage;
            }
        }
        String key = "rr_list|" + url;
        Object cached = getCached(key);
        if (cached != null) return (List<Map<String, Object>>) cached;

        throttle();
        String html = HttpSupport.httpGetText(url, HttpSupport.BROWSER_UA, BASE + "/", BASE, Duration.ofSeconds(12));
        List<Map<String, Object>> items = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        Matcher tm = TITLE_LINK.matcher(html);
        while (tm.find()) {
            String bookId = tm.group(1);
            if (!seen.add(bookId)) continue;
            String title = NovelHtmlSanitizer.stripTags(tm.group(2));
            if (title.isEmpty()) continue;
            int chunkStart = Math.max(0, tm.start() - 500);
            int chunkEnd = Math.min(html.length(), tm.end() + 1800);
            String chunk = html.substring(chunkStart, chunkEnd);

            String cover = "";
            Matcher im = IMG_SRC.matcher(html.substring(chunkStart, Math.min(html.length(), tm.end() + 100)));
            while (im.find()) {
                String c = im.group(1);
                if (c != null && !c.contains("avatar") && !c.contains("logo") && c.startsWith("http")) {
                    cover = c;
                }
            }
            if (cover.isEmpty()) {
                Matcher im2 = IMG_SRC.matcher(chunk);
                if (im2.find() && im2.group(1).startsWith("http")) cover = im2.group(1);
            }

            String desc = "";
            Matcher dm = DESC_DIV.matcher(chunk);
            if (dm.find()) desc = NovelHtmlSanitizer.stripTags(dm.group(1));

            List<String> tags = new ArrayList<>();
            Matcher tagM = TAG_SPAN.matcher(chunk);
            while (tagM.find() && tags.size() < 5) {
                String tg = NovelHtmlSanitizer.stripTags(tagM.group(1));
                if (!tg.isEmpty() && !tags.contains(tg)) tags.add(tg);
            }

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", "rr:" + bookId);
            m.put("rawId", bookId);
            m.put("source", "royalroad");
            m.put("mediaType", "novel");
            m.put("format", "WEB_NOVEL");
            m.put("title", title);
            m.put("coverUrl", cover);
            m.put("description", desc);
            m.put("genres", tags);
            m.put("language", "en");
            m.put("status", "ONGOING");
            m.put("sourceUrl", BASE + "/fiction/" + bookId);
            items.add(m);
            if (items.size() >= 24) break;
        }
        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, items));
        return items;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> detail(String rawOrPrefixedId) throws IOException {
        String bookId = rawOrPrefixedId.startsWith("rr:") ? rawOrPrefixedId.substring(3) : rawOrPrefixedId;
        bookId = bookId.replaceAll("[^0-9]", "");
        if (bookId.isEmpty()) throw new IOException("Invalid Royal Road id");

        String key = "rr_det|" + bookId;
        Object cached = getCached(key);
        if (cached != null) return (Map<String, Object>) cached;

        throttle();
        String pageUrl = BASE + "/fiction/" + bookId;
        String html = HttpSupport.httpGetText(pageUrl, HttpSupport.BROWSER_UA, BASE + "/", BASE, Duration.ofSeconds(12));

        String title = "";
        Matcher tm = DETAIL_TITLE.matcher(html);
        if (tm.find()) title = NovelHtmlSanitizer.stripTags(tm.group(1) != null ? tm.group(1) : tm.group(2));

        String author = "";
        Matcher am = DETAIL_AUTHOR.matcher(html);
        if (am.find()) author = NovelHtmlSanitizer.stripTags(am.group(1) != null ? am.group(1) : am.group(2));

        String cover = "";
        Matcher cm = DETAIL_COVER.matcher(html);
        if (cm.find()) cover = cm.group(1) != null ? cm.group(1) : cm.group(2);
        if (cover != null && cover.startsWith("/")) cover = BASE + cover;

        String descHtml = NovelHtmlSanitizer.extractDivByClass(html, "description");
        String desc = NovelHtmlSanitizer.stripTags(descHtml);

        List<String> tags = new ArrayList<>();
        Matcher tagM = TAG_SPAN.matcher(html);
        while (tagM.find() && tags.size() < 8) {
            String tg = NovelHtmlSanitizer.stripTags(tagM.group(1));
            if (!tg.isEmpty() && !tags.contains(tg)) tags.add(tg);
        }

        // Parse full chapter TOC from fiction page HTML (chronological ascending)
        List<Map<String, Object>> chapters = new ArrayList<>();
        Matcher rm = TOC_ROW.matcher(html);
        int idx = 1;
        while (rm.find()) {
            String relUrl = rm.group(1);
            String chId = rm.group(2);
            String rowHtml = rm.group(3);
            String chTitle = "";
            Matcher cmTitle = Pattern.compile("(?is)<a[^>]*href=\"" + Pattern.quote(relUrl) + "\"[^>]*>(.*?)</a>").matcher(rowHtml);
            if (cmTitle.find()) chTitle = NovelHtmlSanitizer.stripTags(cmTitle.group(1));
            if (chTitle.isEmpty()) chTitle = "Chapter " + idx;
            Map<String, Object> ch = new LinkedHashMap<>();
            ch.put("id", "rr:" + bookId + ":" + chId);
            ch.put("chapter", String.valueOf(idx));
            ch.put("title", chTitle);
            ch.put("url", BASE + relUrl);
            ch.put("source", "royalroad");
            chapters.add(ch);
            idx++;
        }

        // Fallback to keyless RSS syndication feed if HTML TOC wasn't matched
        if (chapters.isEmpty()) {
            try {
                throttle();
                String rss = HttpSupport.httpGetText(BASE + "/fiction/syndication/" + bookId, HttpSupport.BROWSER_UA, BASE + "/", BASE, Duration.ofSeconds(10));
                Matcher im = RSS_ITEM.matcher(rss);
                List<Map<String, Object>> rssList = new ArrayList<>();
                while (im.find()) {
                    String blk = im.group(1);
                    String cTitle = extractFirst(RSS_TITLE, blk);
                    String cLink = extractFirst(RSS_LINK, blk);
                    String cDate = extractFirst(RSS_PUB, blk);
                    if (cLink.isEmpty()) continue;
                    Matcher idm = Pattern.compile("/chapter/(\\d+)").matcher(cLink);
                    String cid = idm.find() ? idm.group(1) : String.valueOf(Math.abs(cLink.hashCode()));
                    Map<String, Object> ch = new LinkedHashMap<>();
                    ch.put("id", "rr:" + bookId + ":" + cid);
                    ch.put("title", NovelHtmlSanitizer.decodeEntities(cTitle));
                    ch.put("url", cLink.trim());
                    ch.put("date", cDate.trim());
                    ch.put("source", "royalroad");
                    rssList.add(ch);
                }
                Collections.reverse(rssList);
                for (int i = 0; i < rssList.size(); i++) {
                    rssList.get(i).put("chapter", String.valueOf(i + 1));
                }
                chapters.addAll(rssList);
            } catch (Exception ignored) {}
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", "rr:" + bookId);
        out.put("rawId", bookId);
        out.put("source", "royalroad");
        out.put("mediaType", "novel");
        out.put("format", "WEB_NOVEL");
        out.put("title", title.isEmpty() ? ("Royal Road #" + bookId) : title);
        out.put("author", author);
        out.put("coverUrl", cover == null ? "" : cover);
        out.put("description", desc);
        out.put("genres", tags);
        out.put("language", "en");
        out.put("status", "ONGOING");
        out.put("sourceUrl", pageUrl);
        out.put("chapterCount", chapters.size());
        out.put("chapters", chapters);

        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> chapter(String urlOrChapterId) throws IOException {
        String url = urlOrChapterId == null ? "" : urlOrChapterId.trim();
        if (url.startsWith("rr:")) {
            String[] parts = url.split(":");
            if (parts.length >= 3) {
                url = BASE + "/fiction/" + parts[1] + "/chapter/" + parts[2];
            }
        }
        if (!url.startsWith("https://www.royalroad.com/") && !url.startsWith("https://royalroad.com/")) {
            throw new IOException("Unsupported Royal Road chapter URL");
        }
        String key = "rr_ch|" + url;
        Object cached = getCached(key);
        if (cached != null) return (Map<String, Object>) cached;

        throttle();
        String html = HttpSupport.httpGetText(url, HttpSupport.BROWSER_UA, BASE + "/", BASE, Duration.ofSeconds(14));
        String rawBody = NovelHtmlSanitizer.extractDivByClass(html, "chapter-content");
        if (rawBody.isEmpty()) {
            rawBody = NovelHtmlSanitizer.extractDivByClass(html, "chapter-inner");
        }
        if (rawBody.isEmpty()) {
            throw new IOException("Chapter text container not found on Royal Road");
        }

        String title = "";
        Matcher tm = CH_TITLE.matcher(html);
        if (tm.find()) title = NovelHtmlSanitizer.stripTags(tm.group(1) != null ? tm.group(1) : tm.group(2));

        String cleanHtml = NovelHtmlSanitizer.sanitize(rawBody);
        String plain = NovelHtmlSanitizer.toPlainText(cleanHtml);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("source", "royalroad");
        out.put("url", url);
        out.put("title", title);
        out.put("html", cleanHtml);
        out.put("wordCount", NovelHtmlSanitizer.estimateWordCount(plain));
        out.put("language", "en");

        cache.put(key, new CacheEntry(System.currentTimeMillis() + CH_CACHE_TTL_MS, out));
        return out;
    }

    private static String extractFirst(Pattern p, String s) {
        Matcher m = p.matcher(s);
        return m.find() ? (m.group(1) == null ? "" : m.group(1).trim()) : "";
    }

    private Object getCached(String key) {
        CacheEntry e = cache.get(key);
        if (e == null) return null;
        if (System.currentTimeMillis() > e.expiresAt) {
            cache.remove(key);
            return null;
        }
        return e.value;
    }
}
