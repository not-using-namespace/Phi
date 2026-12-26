import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java client for Baka-Tsuki's public keyless MediaWiki API.
 * Serves unlicensed fan-translated light novels cleanly without HTML scraping of search pages.
 * Compatible with JDK 17 and Android API 26+.
 */
public final class BakaTsukiClient {
    private static final String API = "https://www.baka-tsuki.org/project/api.php";
    private static final String BASE = "https://www.baka-tsuki.org";
    private static final long CACHE_TTL_MS = 15L * 60L * 1000L;
    private static final long CH_CACHE_TTL_MS = 45L * 60L * 1000L;

    private static final Pattern WIKI_LINK = Pattern.compile("(?is)<a[^>]*href=\"/project/index\\.php\\?title=([^\"#&]+)\"[^>]*>(.*?)</a>");
    private static final Pattern IMG_SRC = Pattern.compile("(?is)<img[^>]*src=\"([^\"]+)\"");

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
            long wait = 350L - (now - lastRequestAt);
            if (wait > 0) {
                try { Thread.sleep(wait); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
            }
            lastRequestAt = System.currentTimeMillis();
        }
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> browse(String query, int page) throws IOException {
        String q = query == null ? "" : query.trim();
        int offset = Math.max(0, (Math.max(1, page) - 1) * 20);
        String url;
        if (!q.isEmpty()) {
            url = API + "?action=query&list=search&srnamespace=0&srlimit=20&sroffset=" + offset
                + "&srsearch=" + HttpSupport.urlEncode(q + " Volume") + "&format=json";
        } else {
            url = API + "?action=query&list=categorymembers&cmtitle=Category:Light_novel_(English)&cmtype=page&cmlimit=24&format=json";
        }
        String key = "bt_list|" + url;
        Object cached = getCached(key);
        if (cached != null) return (List<Map<String, Object>>) cached;

        throttle();
        String raw = fetchApi(url);
        Map<String, Object> root = Json.asMap(Json.parse(raw));
        List<Map<String, Object>> items = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        List<Object> rows = !q.isEmpty()
            ? Json.asList(Json.path(root, "query", "search"))
            : Json.asList(Json.path(root, "query", "categorymembers"));

        for (Object o : rows) {
            Map<String, Object> row = Json.asMap(o);
            String rawTitle = Json.str(row, "title").trim();
            if (rawTitle.isEmpty()) continue;
            // Normalize subpage titles like "Series:Volume 1 Chapter 1" -> base project "Series"
            int colon = rawTitle.indexOf(':');
            String proj = (colon > 0 && !rawTitle.startsWith("Category:") && !rawTitle.startsWith("File:"))
                ? rawTitle.substring(0, colon).trim()
                : rawTitle;
            if (proj.isEmpty() || proj.startsWith("Category:") || proj.startsWith("Talk:") || proj.startsWith("User:")) continue;
            if (!seen.add(proj.toLowerCase(Locale.ROOT))) continue;

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", "bt:" + proj);
            m.put("rawId", proj);
            m.put("source", "bakatsuki");
            m.put("mediaType", "novel");
            m.put("format", "NOVEL");
            m.put("title", proj.replace('_', ' '));
            m.put("coverUrl", "");
            m.put("description", NovelHtmlSanitizer.stripTags(Json.str(row, "snippet")));
            m.put("genres", Collections.singletonList("Light Novel"));
            m.put("language", "en");
            m.put("status", "FAN_TL");
            m.put("sourceUrl", BASE + "/project/index.php?title=" + HttpSupport.urlEncode(proj.replace(' ', '_')));
            items.add(m);
            if (items.size() >= 24) break;
        }

        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, items));
        return items;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> detail(String rawOrPrefixedId) throws IOException {
        String pageTitle = rawOrPrefixedId.startsWith("bt:") ? rawOrPrefixedId.substring(3) : rawOrPrefixedId;
        pageTitle = pageTitle.trim().replace(' ', '_');
        if (pageTitle.isEmpty()) throw new IOException("Invalid Baka-Tsuki title");

        String key = "bt_det|" + pageTitle;
        Object cached = getCached(key);
        if (cached != null) return (Map<String, Object>) cached;

        throttle();
        String url = API + "?action=parse&page=" + HttpSupport.urlEncode(pageTitle)
            + "&prop=text|displaytitle&redirects=1&format=json";
        Map<String, Object> root = Json.asMap(Json.parse(fetchApi(url)));
        if (root.containsKey("error")) {
            throw new IOException("Baka-Tsuki: " + Json.str(Json.asMap(root.get("error")), "info"));
        }
        String html = Json.str(Json.asMap(Json.path(root, "parse", "text")), "*");
        String dispTitle = NovelHtmlSanitizer.stripTags(Json.str(Json.asMap(root.get("parse")), "displaytitle"));
        if (dispTitle.isEmpty()) dispTitle = pageTitle.replace('_', ' ');

        String cover = "";
        Matcher im = IMG_SRC.matcher(html);
        while (im.find()) {
            String src = im.group(1);
            if (src != null && !src.toLowerCase(Locale.ROOT).contains("icon") && !src.contains("Math") && src.contains("/project/images/")) {
                cover = src.startsWith("//") ? ("https:" + src) : (src.startsWith("/") ? (BASE + src) : src);
                break;
            }
        }

        // Extract chapter links belonging to this series page
        String prefixEnc = pageTitle.toLowerCase(Locale.ROOT);
        List<Map<String, Object>> chapters = new ArrayList<>();
        Set<String> seenCh = new HashSet<>();
        Matcher lm = WIKI_LINK.matcher(html);
        int idx = 1;
        while (lm.find()) {
            String targetEnc = lm.group(1);
            String label = NovelHtmlSanitizer.stripTags(lm.group(2));
            String decoded = HttpSupport.urlDecode(targetEnc).trim();
            String decLow = decoded.toLowerCase(Locale.ROOT);
            if (decoded.isEmpty() || label.isEmpty()) continue;
            if (decLow.contains("redlink=1") || decLow.startsWith("file:") || decLow.startsWith("template:")
                || decLow.startsWith("category:") || decLow.startsWith("user:") || decLow.startsWith("special:")
                || decLow.startsWith("talk:") || decLow.contains("registration") || decLow.contains("guidelines")) {
                continue;
            }
            boolean matchesSeries = decLow.startsWith(prefixEnc + ":") || decLow.startsWith(prefixEnc + "/");
            boolean looksChapter = matchesSeries && !decLow.contains("illustrations") && !label.toLowerCase(Locale.ROOT).contains("full text");
            if (!looksChapter) continue;
            if (!seenCh.add(decLow)) continue;

            Map<String, Object> ch = new LinkedHashMap<>();
            ch.put("id", "bt:" + decoded);
            ch.put("chapter", String.valueOf(idx));
            ch.put("title", label);
            ch.put("url", BASE + "/project/index.php?title=" + HttpSupport.urlEncode(decoded));
            ch.put("source", "bakatsuki");
            chapters.add(ch);
            idx++;
            if (chapters.size() >= 350) break;
        }

        // Extract brief synopsis from first substantive paragraph
        String desc = "";
        Matcher pm = Pattern.compile("(?is)<p[^>]*>(.*?)</p>").matcher(html);
        while (pm.find()) {
            String txt = NovelHtmlSanitizer.stripTags(pm.group(1));
            if (txt.length() >= 80 && !txt.toLowerCase(Locale.ROOT).startsWith("this page")) {
                desc = txt.length() > 600 ? txt.substring(0, 600) + "..." : txt;
                break;
            }
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", "bt:" + pageTitle);
        out.put("rawId", pageTitle);
        out.put("source", "bakatsuki");
        out.put("mediaType", "novel");
        out.put("format", "NOVEL");
        out.put("title", dispTitle);
        out.put("author", "Baka-Tsuki Fan Translation");
        out.put("coverUrl", cover);
        out.put("description", desc);
        out.put("genres", Collections.singletonList("Light Novel"));
        out.put("language", "en");
        out.put("status", "FAN_TL");
        out.put("sourceUrl", BASE + "/project/index.php?title=" + HttpSupport.urlEncode(pageTitle));
        out.put("chapterCount", chapters.size());
        out.put("chapters", chapters);

        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> chapter(String chapterPage) throws IOException {
        String page = chapterPage == null ? "" : chapterPage.trim();
        if (page.startsWith("bt:")) page = page.substring(3);
        if (page.isEmpty()) throw new IOException("Invalid Baka-Tsuki chapter");

        String key = "bt_ch|" + page;
        Object cached = getCached(key);
        if (cached != null) return (Map<String, Object>) cached;

        throttle();
        String url = API + "?action=parse&page=" + HttpSupport.urlEncode(page)
            + "&prop=text|displaytitle&redirects=1&format=json";
        Map<String, Object> root = Json.asMap(Json.parse(fetchApi(url)));
        if (root.containsKey("error")) {
            throw new IOException("Baka-Tsuki: " + Json.str(Json.asMap(root.get("error")), "info"));
        }
        String html = Json.str(Json.asMap(Json.path(root, "parse", "text")), "*");
        String dispTitle = NovelHtmlSanitizer.stripTags(Json.str(Json.asMap(root.get("parse")), "displaytitle"));

        // Fix protocol-relative or root-relative image paths before sanitizing
        html = html
            .replace("src=\"//", "src=\"https://")
            .replace("src=\"/", "src=\"" + BASE + "/")
            .replaceAll("(?is)<span class=\"mw-editsection\">.*?</span>", "")
            .replaceAll("(?is)<div id=\"toc\"[^>]*>.*?</div>", "");

        String cleanHtml = NovelHtmlSanitizer.sanitize(html);
        String plain = NovelHtmlSanitizer.toPlainText(cleanHtml);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("source", "bakatsuki");
        out.put("url", BASE + "/project/index.php?title=" + HttpSupport.urlEncode(page));
        out.put("title", dispTitle.isEmpty() ? page.replace('_', ' ') : dispTitle);
        out.put("html", cleanHtml);
        out.put("wordCount", NovelHtmlSanitizer.estimateWordCount(plain));
        out.put("language", "en");

        cache.put(key, new CacheEntry(System.currentTimeMillis() + CH_CACHE_TTL_MS, out));
        return out;
    }

    private String fetchApi(String url) throws IOException {
        try {
            return HttpSupport.httpGetText(url, HttpSupport.APP_UA, BASE + "/", BASE, Duration.ofSeconds(14));
        } catch (IOException e) {
            String msg = e.getMessage() == null ? "" : e.getMessage();
            if (msg.contains("503") || msg.contains("502") || msg.contains("504")) {
                throw new IOException("Baka-Tsuki is temporarily down for maintenance. Please try another source.");
            }
            throw e;
        }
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
