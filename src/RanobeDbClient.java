import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pure-Java client for RanobeDB v0 keyless metadata API (https://ranobedb.org/api/v0).
 * Provides dedicated light novel catalog, ISBNs, publishers, and descriptions (ODbL/DbCL).
 * Metadata only — pairs with Royal Road, Baka-Tsuki, or local EPUBs for reading text.
 * Compatible with JDK 17 and Android API 26+.
 */
public final class RanobeDbClient {
    private static final String API = "https://ranobedb.org/api/v0";
    private static final String IMG_BASE = "https://images.ranobedb.org/";
    private static final long CACHE_TTL_MS = 10L * 60L * 1000L;

    private static final class CacheEntry {
        final long expiresAt;
        final Object value;
        CacheEntry(long expiresAt, Object value) { this.expiresAt = expiresAt; this.value = value; }
    }

    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> browse(String query, String sort, int page) throws IOException {
        String q = query == null ? "" : query.trim();
        int safePage = Math.max(1, page);
        String url = API + "/series?limit=24&page=" + safePage;
        if (!q.isEmpty()) {
            url += "&q=" + HttpSupport.urlEncode(q);
        } else {
            String s = sort == null ? "" : sort.toLowerCase(Locale.ROOT);
            if (s.contains("date") || s.contains("new")) url += "&sort=Start+date+desc";
            else url += "&sort=Num.+books+desc";
        }

        String key = "rdb_list|" + url;
        Object cached = getCached(key);
        if (cached != null) return (List<Map<String, Object>>) cached;

        String raw = HttpSupport.httpGetText(url, HttpSupport.APP_UA, "https://ranobedb.org/", "https://ranobedb.org", Duration.ofSeconds(10));
        Map<String, Object> root = Json.asMap(Json.parse(raw));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object o : Json.asList(root.get("series"))) {
            Map<String, Object> s = Json.asMap(o);
            String id = Json.str(s, "id");
            String title = Json.str(s, "title").trim();
            if (id.isEmpty() || title.isEmpty()) continue;

            String cover = "";
            Map<String, Object> book = Json.asMap(s.get("book"));
            if (!book.isEmpty()) {
                Map<String, Object> img = Json.asMap(book.get("image"));
                String fn = Json.str(img, "filename");
                if (!fn.isEmpty()) cover = IMG_BASE + fn;
            }
            if (cover.isEmpty()) {
                String fn = Json.str(Json.asMap(s.get("image")), "filename");
                if (!fn.isEmpty()) cover = IMG_BASE + fn;
            }

            List<String> tags = new ArrayList<>();
            for (Object to : Json.asList(s.get("tags"))) {
                String tn = Json.str(Json.asMap(to), "name").trim();
                if (!tn.isEmpty() && tags.size() < 6) tags.add(tn);
            }

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", "rdb:" + id);
            m.put("rawId", id);
            m.put("source", "ranobedb");
            m.put("mediaType", "novel");
            m.put("format", "NOVEL");
            m.put("title", title);
            m.put("coverUrl", cover);
            m.put("description", NovelHtmlSanitizer.stripTags(Json.str(s, "description")));
            m.put("genres", tags);
            m.put("language", Json.str(s, "lang").isEmpty() ? "ja" : Json.str(s, "lang"));
            m.put("status", Json.str(s, "publication_status").toUpperCase(Locale.ROOT));
            m.put("chapterCount", Json.numInt(s.get("c_num_books"), 0));
            m.put("metadataOnly", true);
            m.put("sourceUrl", "https://ranobedb.org/series/" + id);
            out.add(m);
        }
        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
        return out;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> detail(String rawOrPrefixedId) throws IOException {
        String id = rawOrPrefixedId.startsWith("rdb:") ? rawOrPrefixedId.substring(4) : rawOrPrefixedId;
        id = id.replaceAll("[^0-9]", "");
        if (id.isEmpty()) throw new IOException("Invalid RanobeDB series id");

        String key = "rdb_det|" + id;
        Object cached = getCached(key);
        if (cached != null) return (Map<String, Object>) cached;

        String raw = HttpSupport.httpGetText(API + "/series/" + id, HttpSupport.APP_UA, "https://ranobedb.org/", "https://ranobedb.org", Duration.ofSeconds(10));
        Map<String, Object> root = Json.asMap(Json.parse(raw));
        Map<String, Object> s = Json.asMap(root.get("series"));
        if (s.isEmpty()) s = root;

        String title = Json.str(s, "title").trim();
        List<String> tags = new ArrayList<>();
        for (Object to : Json.asList(s.get("tags"))) {
            String tn = Json.str(Json.asMap(to), "name").trim();
            if (!tn.isEmpty() && tags.size() < 8) tags.add(tn);
        }

        String cover = "";
        for (Object bo : Json.asList(s.get("books"))) {
            Map<String, Object> b = Json.asMap(bo);
            String fn = Json.str(Json.asMap(b.get("image")), "filename");
            if (!fn.isEmpty()) {
                cover = IMG_BASE + fn;
                break;
            }
        }

        String author = "";
        for (Object sto : Json.asList(s.get("staff"))) {
            Map<String, Object> st = Json.asMap(sto);
            String name = Json.str(st, "name");
            if (!name.isEmpty()) {
                author = name;
                break;
            }
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", "rdb:" + id);
        out.put("rawId", id);
        out.put("source", "ranobedb");
        out.put("mediaType", "novel");
        out.put("format", "NOVEL");
        out.put("title", title.isEmpty() ? ("RanobeDB #" + id) : title);
        out.put("author", author);
        out.put("coverUrl", cover);
        out.put("description", NovelHtmlSanitizer.stripTags(Json.str(s, "description")));
        out.put("genres", tags);
        out.put("language", "en");
        out.put("status", Json.str(s, "publication_status").toUpperCase(Locale.ROOT));
        out.put("sourceUrl", "https://ranobedb.org/series/" + id);
        out.put("metadataOnly", true);
        out.put("chapterCount", Json.asList(s.get("books")).size());
        out.put("chapters", Collections.emptyList());

        cache.put(key, new CacheEntry(System.currentTimeMillis() + CACHE_TTL_MS, out));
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
