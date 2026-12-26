import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java client for Shousetsuka ni Narou (raw Japanese web novels).
 * Pairs official keyless GET API (api.syosetu.com) with polite throttled HTML chapter fetches.
 * Compatible with JDK 17 and Android API 26+.
 */
public final class SyosetuClient {
    private static final String API = "https://api.syosetu.com/novelapi/api/";
    private static final String NCODE_BASE = "https://ncode.syosetu.com/";
    private static final long CACHE_TTL_MS = 10L * 60L * 1000L;
    private static final long CH_CACHE_TTL_MS = 45L * 60L * 1000L;

    private static final Pattern CH_TITLE_P = Pattern.compile("(?is)<(?:h1|p)[^>]*class=\"[^\"]*(?:p-novel__title|novel_subtitle)[^\"]*\"[^>]*>(.*?)</(?:h1|p)>");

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
            long wait = 550L - (now - lastRequestAt);
            if (wait > 0) {
                try { Thread.sleep(wait); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
            }
            lastRequestAt = System.currentTimeMillis();
        }
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> browse(String query, String sort, int page) throws IOException {
        String q = query == null ? "" : query.trim();
        int lim = 20;
        int st = 1 + Math.max(0, (Math.max(1, page) - 1) * lim);
        String order = "hyoka";
        String s = sort == null ? "" : sort.toLowerCase(Locale.ROOT);
        if (s.contains("trend") || s.contains("pop")) order = "weeklypoint";
        else if (s.contains("new") || s.contains("date")) order = "new";

        String url = API + "?out=json&lim=" + lim + "&st=" + st + "&order=" + order
            + "&of=t-n-w-s-ga-e-gp";
        if (!q.isEmpty()) url += "&word=" + HttpSupport.urlEncode(q);

        String key = "syo_list|" + url;
        Object cached = getCached(key);
        if (cached != null) return (List<Map<String, Object>>) cached;

        throttle();
        String raw = HttpSupport.httpGetText(url, HttpSupport.APP_UA, NCODE_BASE, "https://ncode.syosetu.com", Duration.ofSeconds(12));
        List<Object> arr = Json.asList(Json.parse(raw));
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 1; i < arr.size(); i++) {
            Map<String, Object> item = Json.asMap(arr.get(i));
            String ncode = Json.str(item, "ncode").toLowerCase(Locale.ROOT).trim();
            String title = Json.str(item, "title").trim();
            if (ncode.isEmpty() || title.isEmpty()) continue;

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", "syo:" + ncode);
            m.put("rawId", ncode);
            m.put("source", "syosetu");
            m.put("mediaType", "novel");
            m.put("format", "WEB_NOVEL");
            m.put("title", title);
            m.put("author", Json.str(item, "writer"));
            m.put("coverUrl", "");
            m.put("description", Json.str(item, "story"));
            m.put("genres", Collections.singletonList("JP Web Novel"));
            m.put("language", "ja");
            m.put("chapterCount", Json.numInt(item.get("general_all_no"), 0));
            m.put("status", Json.numInt(item.get("end"), 1) == 0 ? "COMPLETED" : "ONGOING");
            m.put("sourceUrl", NCODE_BASE + ncode + "/");
            out.add(m);
        }
        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> detail(String rawOrPrefixedId) throws IOException {
        String ncode = rawOrPrefixedId.startsWith("syo:") ? rawOrPrefixedId.substring(4) : rawOrPrefixedId;
        ncode = ncode.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (ncode.isEmpty()) throw new IOException("Invalid Syosetu ncode");

        String key = "syo_det|" + ncode;
        Object cached = getCached(key);
        if (cached != null) return (Map<String, Object>) cached;

        throttle();
        String apiUrl = API + "?out=json&ncode=" + HttpSupport.urlEncode(ncode) + "&of=t-n-w-s-ga-e-gp";
        String raw = HttpSupport.httpGetText(apiUrl, HttpSupport.APP_UA, NCODE_BASE, "https://ncode.syosetu.com", Duration.ofSeconds(12));
        List<Object> arr = Json.asList(Json.parse(raw));
        if (arr.size() < 2) throw new IOException("Syosetu novel not found: " + ncode);
        Map<String, Object> item = Json.asMap(arr.get(1));

        int total = Math.min(2000, Math.max(0, Json.numInt(item.get("general_all_no"), 0)));
        List<Map<String, Object>> chapters = new ArrayList<>();
        if (total == 0) {
            Map<String, Object> ch = new LinkedHashMap<>();
            ch.put("id", "syo:" + ncode + ":1");
            ch.put("chapter", "1");
            ch.put("title", "Read (Short Story)");
            ch.put("url", NCODE_BASE + ncode + "/");
            ch.put("source", "syosetu");
            chapters.add(ch);
        } else {
            for (int i = 1; i <= total; i++) {
                Map<String, Object> ch = new LinkedHashMap<>();
                ch.put("id", "syo:" + ncode + ":" + i);
                ch.put("chapter", String.valueOf(i));
                ch.put("title", "Episode " + i);
                ch.put("url", NCODE_BASE + ncode + "/" + i + "/");
                ch.put("source", "syosetu");
                chapters.add(ch);
            }
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", "syo:" + ncode);
        out.put("rawId", ncode);
        out.put("source", "syosetu");
        out.put("mediaType", "novel");
        out.put("format", "WEB_NOVEL");
        out.put("title", Json.str(item, "title"));
        out.put("author", Json.str(item, "writer"));
        out.put("coverUrl", "");
        out.put("description", Json.str(item, "story"));
        out.put("genres", Collections.singletonList("JP Web Novel"));
        out.put("language", "ja");
        out.put("status", Json.numInt(item.get("end"), 1) == 0 ? "COMPLETED" : "ONGOING");
        out.put("sourceUrl", NCODE_BASE + ncode + "/");
        out.put("chapterCount", chapters.size());
        out.put("chapters", chapters);

        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> chapter(String urlOrId) throws IOException {
        String url = urlOrId == null ? "" : urlOrId.trim();
        if (url.startsWith("syo:")) {
            String[] p = url.split(":");
            if (p.length >= 3) url = NCODE_BASE + p[1] + "/" + p[2] + "/";
            else if (p.length == 2) url = NCODE_BASE + p[1] + "/";
        }
        if (!url.startsWith("https://ncode.syosetu.com/")) {
            throw new IOException("Unsupported Syosetu chapter URL");
        }
        String key = "syo_ch|" + url;
        Object cached = getCached(key);
        if (cached != null) return (Map<String, Object>) cached;

        throttle();
        String html = HttpSupport.httpGetText(url, HttpSupport.BROWSER_UA, NCODE_BASE, "https://ncode.syosetu.com", Duration.ofSeconds(14));
        String body = NovelHtmlSanitizer.extractDivByClass(html, "p-novel__text");
        if (body.isEmpty()) body = NovelHtmlSanitizer.extractById(html, "div", "novel_honbun");
        if (body.isEmpty()) {
            throw new IOException("Could not extract chapter text from Syosetu");
        }

        String title = "";
        Matcher tm = CH_TITLE_P.matcher(html);
        if (tm.find()) title = NovelHtmlSanitizer.stripTags(tm.group(1));

        String cleanHtml = NovelHtmlSanitizer.sanitize(body);
        String plain = NovelHtmlSanitizer.toPlainText(cleanHtml);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("source", "syosetu");
        out.put("url", url);
        out.put("title", title);
        out.put("html", cleanHtml);
        out.put("wordCount", NovelHtmlSanitizer.estimateWordCount(plain));
        out.put("language", "ja");

        cache.put(key, new CacheEntry(System.currentTimeMillis() + CH_CACHE_TTL_MS, out));
        return out;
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
