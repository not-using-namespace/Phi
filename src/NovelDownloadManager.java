import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Pure-Java offline Light Novel storage & local EPUB/TXT importer.
 * Zero external libraries (uses JDK ZipFile + DOM XML parser).
 * Stores sanitized JSON chapters in data/novel_downloads/<seriesId>/.
 * Compatible with JDK 17 and Android API 26+.
 */
public final class NovelDownloadManager {
    private static final Pattern SAFE_ID = Pattern.compile("[^a-zA-Z0-9_-]+");
    private static final Pattern BODY_CONTENT = Pattern.compile("(?is)<body[^>]*>(.*?)</body>");
    private static final Pattern TITLE_TAG = Pattern.compile("(?is)<title[^>]*>(.*?)</title>");
    private static final Pattern H1_H2_TAG = Pattern.compile("(?is)<h[12][^>]*>(.*?)</h[12]>");
    private static final Pattern IMG_SRC_ATTR = Pattern.compile("(?is)(<img\\b[^>]*?\\bsrc\\s*=\\s*[\"'])([^\"']+)([\"'])");
    private static final long MAX_IMPORT_BYTES = 60L * 1024L * 1024L;
    private static final int MAX_EMBEDDED_IMAGES = 120;

    private final Path baseDir;
    private final Map<String, Map<String, Object>> index = new ConcurrentHashMap<>();

    public NovelDownloadManager(Path projectRoot) throws IOException {
        this.baseDir = projectRoot.resolve("data").resolve("novel_downloads");
        Files.createDirectories(baseDir);
        loadIndex();
    }

    private void loadIndex() {
        File[] dirs = baseDir.toFile().listFiles(File::isDirectory);
        if (dirs == null) return;
        for (File d : dirs) {
            File metaFile = new File(d, "meta.json");
            if (!metaFile.isFile()) continue;
            try {
                Map<String, Object> m = Json.asMap(Json.parse(HttpSupport.readUtf8(metaFile.toPath())));
                String id = Json.str(m, "id");
                if (!id.isEmpty()) index.put(id, m);
            } catch (Exception ignored) {}
        }
    }

    public List<Map<String, Object>> listDownloads() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> m : index.values()) {
            Map<String, Object> copy = new LinkedHashMap<>(m);
            Path sDir = seriesDir(Json.str(m, "id"));
            long bytes = dirSize(sDir.toFile());
            copy.put("bytes", bytes);
            out.add(copy);
        }
        out.sort((a, b) -> Long.compare(
            Json.numLong(b.get("updatedAt"), 0L),
            Json.numLong(a.get("updatedAt"), 0L)
        ));
        return out;
    }

    public Map<String, Object> getSeriesDetail(String seriesId) {
        Map<String, Object> m = index.get(seriesId);
        if (m == null) return null;
        return new LinkedHashMap<>(m);
    }

    public Map<String, Object> getOfflineChapter(String seriesId, String chapterId) {
        if (seriesId == null || chapterId == null) return null;
        Path f = seriesDir(seriesId).resolve(safeName(chapterId) + ".json");
        if (!Files.isRegularFile(f)) return null;
        try {
            return Json.asMap(Json.parse(HttpSupport.readUtf8(f)));
        } catch (Exception e) {
            return null;
        }
    }

    public synchronized void saveChapter(Map<String, Object> seriesMeta, Map<String, Object> chapterMeta, Map<String, Object> chapterData) throws IOException {
        String sid = Json.str(seriesMeta, "id");
        if (sid.isEmpty()) throw new IOException("Missing series id");
        String cid = Json.str(chapterMeta, "id");
        if (cid.isEmpty()) cid = Json.str(chapterMeta, "chapter");
        if (cid.isEmpty()) throw new IOException("Missing chapter id");

        Path sDir = seriesDir(sid);
        Files.createDirectories(sDir);

        Map<String, Object> chPayload = new LinkedHashMap<>();
        chPayload.put("id", cid);
        chPayload.put("source", Json.str(chapterData, "source"));
        chPayload.put("title", Json.str(chapterData, "title").isEmpty() ? Json.str(chapterMeta, "title") : Json.str(chapterData, "title"));
        chPayload.put("html", Json.str(chapterData, "html"));
        chPayload.put("wordCount", Json.numInt(chapterData.get("wordCount"), 0));
        chPayload.put("language", Json.str(chapterData, "language"));
        chPayload.put("savedAt", System.currentTimeMillis());

        HttpSupport.writeUtf8(sDir.resolve(safeName(cid) + ".json"), Json.stringify(chPayload));

        Map<String, Object> meta = index.containsKey(sid) ? new LinkedHashMap<>(index.get(sid)) : new LinkedHashMap<>();
        meta.put("id", sid);
        meta.put("source", Json.str(seriesMeta, "source").isEmpty() ? "local" : Json.str(seriesMeta, "source"));
        meta.put("mediaType", "novel");
        meta.put("title", Json.str(seriesMeta, "title"));
        if (!Json.str(seriesMeta, "author").isEmpty()) meta.put("author", Json.str(seriesMeta, "author"));
        if (!Json.str(seriesMeta, "coverUrl").isEmpty()) meta.put("coverUrl", Json.str(seriesMeta, "coverUrl"));
        if (!Json.str(seriesMeta, "description").isEmpty()) meta.put("description", Json.str(seriesMeta, "description"));
        if (!Json.str(seriesMeta, "language").isEmpty()) meta.put("language", Json.str(seriesMeta, "language"));

        List<Map<String, Object>> chapters = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Object o : Json.asList(meta.get("chapters"))) {
            Map<String, Object> row = Json.asMap(o);
            String existingId = Json.str(row, "id");
            if (existingId.equals(cid)) {
                Map<String, Object> updated = new LinkedHashMap<>(row);
                updated.put("offline", true);
                chapters.add(updated);
                seen.add(cid);
            } else if (!existingId.isEmpty()) {
                chapters.add(row);
                seen.add(existingId);
            }
        }
        if (!seen.contains(cid)) {
            Map<String, Object> newRow = new LinkedHashMap<>();
            newRow.put("id", cid);
            newRow.put("chapter", Json.str(chapterMeta, "chapter").isEmpty() ? String.valueOf(chapters.size() + 1) : Json.str(chapterMeta, "chapter"));
            newRow.put("title", Json.str(chPayload, "title"));
            newRow.put("url", Json.str(chapterMeta, "url"));
            newRow.put("source", Json.str(meta, "source"));
            newRow.put("offline", true);
            chapters.add(newRow);
        }
        meta.put("chapters", chapters);
        meta.put("chapterCount", chapters.size());
        meta.put("completedCount", chapters.size());
        meta.put("updatedAt", System.currentTimeMillis());

        HttpSupport.writeUtf8(sDir.resolve("meta.json"), Json.stringify(meta));
        index.put(sid, meta);
    }

    public synchronized Map<String, Object> importLocalFile(String filename, byte[] fileBytes) throws IOException {
        if (fileBytes == null || fileBytes.length == 0) throw new IOException("Empty file");
        if (fileBytes.length > MAX_IMPORT_BYTES) throw new IOException("File too large (max 60 MB)");
        String low = (filename == null ? "novel.txt" : filename.toLowerCase(Locale.ROOT)).trim();
        if (low.endsWith(".epub") || looksLikeZip(fileBytes)) {
            return importEpub(filename, fileBytes);
        }
        return importTxt(filename, fileBytes);
    }

    public File getLocalAsset(String seriesId, String assetName) {
        if (seriesId == null || seriesId.isEmpty() || assetName == null || assetName.isEmpty()) return null;
        String clean = assetName.replace('\\', '/').trim();
        while (clean.startsWith("/")) clean = clean.substring(1);
        if (clean.isEmpty() || clean.contains("..") || clean.contains(":")) return null;
        Path sDir = seriesDir(seriesId).toAbsolutePath().normalize();
        Path target = sDir.resolve("assets").resolve(clean).toAbsolutePath().normalize();
        if (!target.startsWith(sDir)) return null;
        File f = target.toFile();
        return f.isFile() ? f : null;
    }

    private static boolean looksLikeZip(byte[] b) {
        return b != null && b.length >= 4 && b[0] == 'P' && b[1] == 'K' && (b[2] == 3 || b[2] == 5 || b[2] == 7);
    }

    private Map<String, Object> importTxt(String filename, byte[] bytes) throws IOException {
        String baseName = stripExtension(filename == null ? "Imported Novel" : filename);
        String seriesId = "local:txt_" + Long.toHexString(System.currentTimeMillis());
        String text = new String(bytes, StandardCharsets.UTF_8);
        String html = NovelHtmlSanitizer.plainTextToHtml(text);

        Map<String, Object> sMeta = new LinkedHashMap<>();
        sMeta.put("id", seriesId);
        sMeta.put("source", "local");
        sMeta.put("mediaType", "novel");
        sMeta.put("format", "EPUB_LOCAL");
        sMeta.put("title", baseName);
        sMeta.put("author", "Local TXT Import");
        sMeta.put("language", "en");
        sMeta.put("status", "LOCAL");
        sMeta.put("description", "Imported from local file " + filename);

        Map<String, Object> cMeta = new LinkedHashMap<>();
        cMeta.put("id", seriesId + ":1");
        cMeta.put("chapter", "1");
        cMeta.put("title", baseName);

        Map<String, Object> cData = new LinkedHashMap<>();
        cData.put("source", "local");
        cData.put("title", baseName);
        cData.put("html", html);
        cData.put("wordCount", NovelHtmlSanitizer.estimateWordCount(text));
        cData.put("language", "en");

        saveChapter(sMeta, cMeta, cData);
        return getSeriesDetail(seriesId);
    }

    private Map<String, Object> importEpub(String filename, byte[] bytes) throws IOException {
        Path tmp = Files.createTempFile("phi_epub_", ".epub");
        try {
            Files.write(tmp, bytes);
            String seriesId = "local:epub_" + Long.toHexString(System.currentTimeMillis());
            String title = stripExtension(filename == null ? "Imported EPUB" : filename);
            String author = "Local EPUB";
            String desc = "";
            String lang = "en";
            String coverHref = "";
            String ncxHref = "";
            String navHref = "";
            List<String> spineHrefs = new ArrayList<>();
            Map<String, String> manifest = new LinkedHashMap<>();
            Map<String, String> allManifest = new LinkedHashMap<>();
            Map<String, String> tocTitles = new HashMap<>();
            Path sDir = seriesDir(seriesId);
            Path assetsDir = sDir.resolve("assets");
            Files.createDirectories(assetsDir);
            String savedCoverUrl = "";
            int savedImgCount = 0;

            try (ZipFile zip = new ZipFile(tmp.toFile())) {
                // 1) Locate OPF path via META-INF/container.xml
                String opfPath = "";
                ZipEntry container = zip.getEntry("META-INF/container.xml");
                if (container != null) {
                    try (InputStream in = zip.getInputStream(container)) {
                        Document doc = parseXmlSafe(in);
                        NodeList roots = doc.getElementsByTagName("rootfile");
                        if (roots.getLength() > 0) {
                            opfPath = ((Element) roots.item(0)).getAttribute("full-path");
                        }
                    } catch (Exception ignored) {}
                }
                if (opfPath.isEmpty()) {
                    Enumeration<? extends ZipEntry> en = zip.entries();
                    while (en.hasMoreElements()) {
                        String n = en.nextElement().getName();
                        if (n.toLowerCase(Locale.ROOT).endsWith(".opf")) {
                            opfPath = n;
                            break;
                        }
                    }
                }
                String opfDir = "";
                int slash = opfPath.lastIndexOf('/');
                if (slash >= 0) opfDir = opfPath.substring(0, slash + 1);

                // 2) Parse metadata, manifest, cover, TOC refs & spine from OPF
                String coverMetaId = "";
                if (!opfPath.isEmpty()) {
                    ZipEntry opfEntry = findZipEntry(zip, opfPath);
                    if (opfEntry != null) {
                        try (InputStream in = zip.getInputStream(opfEntry)) {
                            Document doc = parseXmlSafe(in);
                            String t = firstTagText(doc, "dc:title");
                            if (t.isEmpty()) t = firstTagText(doc, "title");
                            if (!t.isEmpty()) title = t;
                            String a = firstTagText(doc, "dc:creator");
                            if (a.isEmpty()) a = firstTagText(doc, "creator");
                            if (!a.isEmpty()) author = a;
                            String d = firstTagText(doc, "dc:description");
                            if (!d.isEmpty()) desc = NovelHtmlSanitizer.stripTags(d);
                            String lg = firstTagText(doc, "dc:language");
                            if (!lg.isEmpty()) lang = lg;

                            NodeList metas = doc.getElementsByTagName("meta");
                            for (int i = 0; i < metas.getLength(); i++) {
                                Element me = (Element) metas.item(i);
                                if ("cover".equalsIgnoreCase(me.getAttribute("name"))) {
                                    String cv = me.getAttribute("content");
                                    if (!cv.isEmpty()) coverMetaId = cv;
                                }
                            }

                            NodeList items = doc.getElementsByTagName("item");
                            for (int i = 0; i < items.getLength(); i++) {
                                Element el = (Element) items.item(i);
                                String id = el.getAttribute("id");
                                String href = el.getAttribute("href");
                                String mt = el.getAttribute("media-type").toLowerCase(Locale.ROOT);
                                String props = el.getAttribute("properties").toLowerCase(Locale.ROOT);
                                if (id.isEmpty() || href.isEmpty()) continue;
                                String fullHref = resolveZipPath(opfDir, href);
                                allManifest.put(id, fullHref);
                                if (mt.contains("html") || mt.contains("xml") || href.toLowerCase(Locale.ROOT).endsWith(".xhtml") || href.toLowerCase(Locale.ROOT).endsWith(".html")) {
                                    if (!mt.contains("ncx")) {
                                        manifest.put(id, fullHref);
                                    }
                                }
                                if (props.contains("nav")) navHref = fullHref;
                                if (mt.contains("dtbncx") || fullHref.toLowerCase(Locale.ROOT).endsWith(".ncx")) ncxHref = fullHref;
                                if (mt.startsWith("image/")) {
                                    String lowId = id.toLowerCase(Locale.ROOT);
                                    String lowH = fullHref.toLowerCase(Locale.ROOT);
                                    if (props.contains("cover-image") || (!coverMetaId.isEmpty() && id.equals(coverMetaId))) {
                                        coverHref = fullHref;
                                    } else if (coverHref.isEmpty() && (lowId.contains("cover") || lowH.contains("cover"))) {
                                        coverHref = fullHref;
                                    }
                                }
                            }
                            NodeList itemrefs = doc.getElementsByTagName("itemref");
                            for (int i = 0; i < itemrefs.getLength(); i++) {
                                Element el = (Element) itemrefs.item(i);
                                String idref = el.getAttribute("idref");
                                if (manifest.containsKey(idref)) spineHrefs.add(manifest.get(idref));
                            }
                        } catch (Exception ignored) {}
                    }
                }

                // 2b) Extract cover image if found (or first image with "cover" in zip)
                if (coverHref.isEmpty()) {
                    Enumeration<? extends ZipEntry> en = zip.entries();
                    while (en.hasMoreElements()) {
                        ZipEntry ze = en.nextElement();
                        String n = ze.getName().toLowerCase(Locale.ROOT);
                        if (!ze.isDirectory() && n.contains("cover") && isImageExt(n)) {
                            coverHref = ze.getName();
                            break;
                        }
                    }
                }
                if (!coverHref.isEmpty()) {
                    ZipEntry ce = findZipEntry(zip, coverHref);
                    if (ce != null) {
                        String ext = fileExt(coverHref, "jpg");
                        String coverFileName = "cover." + ext;
                        try (InputStream in = zip.getInputStream(ce)) {
                            byte[] imgBytes = HttpSupport.readAll(in);
                            if (imgBytes.length > 0 && imgBytes.length <= 10 * 1024 * 1024) {
                                Files.write(assetsDir.resolve(coverFileName), imgBytes);
                                savedCoverUrl = "/api/novel/asset?seriesId=" + HttpSupport.urlEncode(seriesId)
                                        + "&file=" + HttpSupport.urlEncode(coverFileName);
                            }
                        } catch (Exception ignored) {}
                    }
                }

                // 2c) Parse TOC titles from NCX or EPUB3 nav.xhtml
                if (!ncxHref.isEmpty()) parseNcxTitles(zip, ncxHref, tocTitles);
                if (tocTitles.isEmpty() && !navHref.isEmpty()) parseNavTitles(zip, navHref, tocTitles);

                // Fallback: collect all xhtml/html entries sorted by name
                if (spineHrefs.isEmpty()) {
                    Enumeration<? extends ZipEntry> en = zip.entries();
                    while (en.hasMoreElements()) {
                        ZipEntry ze = en.nextElement();
                        String n = ze.getName().toLowerCase(Locale.ROOT);
                        if (!ze.isDirectory() && (n.endsWith(".xhtml") || n.endsWith(".html") || n.endsWith(".htm")) && !n.contains("nav.")) {
                            spineHrefs.add(ze.getName());
                        }
                    }
                    Collections.sort(spineHrefs);
                }

                Map<String, Object> sMeta = new LinkedHashMap<>();
                sMeta.put("id", seriesId);
                sMeta.put("source", "local");
                sMeta.put("mediaType", "novel");
                sMeta.put("format", "EPUB_LOCAL");
                sMeta.put("title", title);
                sMeta.put("author", author);
                sMeta.put("description", desc);
                sMeta.put("language", lang);
                sMeta.put("status", "LOCAL");
                if (!savedCoverUrl.isEmpty()) sMeta.put("coverUrl", savedCoverUrl);

                int chNum = 1;
                Map<String, String> extractedImgUrls = new HashMap<>();
                for (String href : spineHrefs) {
                    if (chNum > 600) break;
                    if (!navHref.isEmpty() && href.equalsIgnoreCase(navHref)) continue;
                    ZipEntry ze = findZipEntry(zip, href);
                    if (ze == null) continue;
                    String rawHtml;
                    try (InputStream in = zip.getInputStream(ze)) {
                        rawHtml = new String(HttpSupport.readAll(in), StandardCharsets.UTF_8);
                    }
                    String body = rawHtml;
                    Matcher bm = BODY_CONTENT.matcher(rawHtml);
                    if (bm.find()) body = bm.group(1);

                    // Extract inline chapter images safely before sanitizing
                    String chDir = "";
                    int sl = href.lastIndexOf('/');
                    if (sl >= 0) chDir = href.substring(0, sl + 1);
                    StringBuffer imgRewritten = new StringBuffer();
                    Matcher im = IMG_SRC_ATTR.matcher(body);
                    while (im.find()) {
                        String rawSrc = im.group(2).trim();
                        if (rawSrc.startsWith("http://") || rawSrc.startsWith("https://") || rawSrc.startsWith("data:") || rawSrc.startsWith("/api/")) {
                            im.appendReplacement(imgRewritten, Matcher.quoteReplacement(im.group(0)));
                            continue;
                        }
                        int hashIdx = rawSrc.indexOf('#');
                        if (hashIdx >= 0) rawSrc = rawSrc.substring(0, hashIdx);
                        String imgZipPath = resolveZipPath(chDir, rawSrc);
                        String localUrl = extractedImgUrls.get(imgZipPath);
                        if (localUrl == null && savedImgCount < MAX_EMBEDDED_IMAGES) {
                            ZipEntry ie = findZipEntry(zip, imgZipPath);
                            if (ie != null && isImageExt(imgZipPath)) {
                                try (InputStream iin = zip.getInputStream(ie)) {
                                    byte[] ib = HttpSupport.readAll(iin);
                                    if (ib.length > 0 && ib.length <= 6 * 1024 * 1024) {
                                        savedImgCount++;
                                        String ext = fileExt(imgZipPath, "jpg");
                                        String outName = "img_" + savedImgCount + "." + ext;
                                        Files.write(assetsDir.resolve(outName), ib);
                                        localUrl = "/api/novel/asset?seriesId=" + HttpSupport.urlEncode(seriesId)
                                                + "&file=" + HttpSupport.urlEncode(outName);
                                        extractedImgUrls.put(imgZipPath, localUrl);
                                    }
                                } catch (Exception ignored) {}
                            }
                        }
                        if (localUrl != null) {
                            im.appendReplacement(imgRewritten, Matcher.quoteReplacement(im.group(1) + localUrl + im.group(3)));
                        } else {
                            im.appendReplacement(imgRewritten, Matcher.quoteReplacement(im.group(0)));
                        }
                    }
                    im.appendTail(imgRewritten);
                    body = imgRewritten.toString();

                    String cleanHtml = NovelHtmlSanitizer.sanitize(body);
                    String plain = NovelHtmlSanitizer.toPlainText(cleanHtml);
                    if (plain.length() < 40 && !cleanHtml.contains("<img")) continue;

                    String chTitle = lookupTocTitle(tocTitles, href);
                    if (chTitle.isEmpty()) {
                        Matcher hm = H1_H2_TAG.matcher(body);
                        if (hm.find()) chTitle = NovelHtmlSanitizer.stripTags(hm.group(1));
                    }
                    if (chTitle.isEmpty()) {
                        Matcher tm = TITLE_TAG.matcher(rawHtml);
                        if (tm.find()) chTitle = NovelHtmlSanitizer.stripTags(tm.group(1));
                    }
                    if (chTitle.isEmpty() || chTitle.length() > 120) chTitle = "Chapter " + chNum;

                    Map<String, Object> cMeta = new LinkedHashMap<>();
                    cMeta.put("id", seriesId + ":" + chNum);
                    cMeta.put("chapter", String.valueOf(chNum));
                    cMeta.put("title", chTitle);

                    Map<String, Object> cData = new LinkedHashMap<>();
                    cData.put("source", "local");
                    cData.put("title", chTitle);
                    cData.put("html", cleanHtml);
                    cData.put("wordCount", NovelHtmlSanitizer.estimateWordCount(plain));
                    cData.put("language", lang);

                    saveChapter(sMeta, cMeta, cData);
                    chNum++;
                }
                if (chNum == 1) throw new IOException("No readable chapters found inside EPUB");
            }
            return getSeriesDetail(seriesId);
        } finally {
            try { Files.deleteIfExists(tmp); } catch (IOException ignored) {}
        }
    }

    public synchronized boolean deleteSeries(String seriesId) {
        if (seriesId == null || seriesId.trim().isEmpty()) return false;
        index.remove(seriesId);
        Path dir = seriesDir(seriesId);
        if (!Files.exists(dir)) return false;
        deleteRecursive(dir.toFile());
        return true;
    }

    private Path seriesDir(String seriesId) {
        return baseDir.resolve(safeName(seriesId));
    }

    private static String safeName(String s) {
        String c = SAFE_ID.matcher(s == null ? "item" : s).replaceAll("_");
        if (c.length() > 96) c = c.substring(0, 64) + "_" + Integer.toHexString(s.hashCode());
        return c;
    }

    private static String stripExtension(String fn) {
        int dot = fn.lastIndexOf('.');
        String s = dot > 0 ? fn.substring(0, dot) : fn;
        s = s.replace('_', ' ').replace('-', ' ').trim();
        return s.isEmpty() ? "Imported Novel" : s;
    }

    private static ZipEntry findZipEntry(ZipFile zip, String path) {
        if (path == null || path.isEmpty()) return null;
        ZipEntry ze = zip.getEntry(path);
        if (ze != null) return ze;
        String dec = HttpSupport.urlDecode(path);
        ze = zip.getEntry(dec);
        if (ze != null) return ze;
        String norm = path.replace('\\', '/');
        while (norm.startsWith("./")) norm = norm.substring(2);
        while (norm.startsWith("/")) norm = norm.substring(1);
        ze = zip.getEntry(norm);
        if (ze != null) return ze;
        Enumeration<? extends ZipEntry> en = zip.entries();
        while (en.hasMoreElements()) {
            ZipEntry cand = en.nextElement();
            if (cand.getName().equalsIgnoreCase(norm) || cand.getName().equalsIgnoreCase(dec)) {
                return cand;
            }
        }
        return null;
    }

    private static String resolveZipPath(String baseDir, String rel) {
        String r = (rel == null ? "" : rel).replace('\\', '/').trim();
        if (r.startsWith("/")) r = r.substring(1);
        String combined = (baseDir == null ? "" : baseDir.replace('\\', '/')) + r;
        String[] parts = combined.split("/");
        Deque<String> stack = new ArrayDeque<>();
        for (String p : parts) {
            if (p.isEmpty() || ".".equals(p)) continue;
            if ("..".equals(p)) {
                if (!stack.isEmpty()) stack.pollLast();
            } else {
                stack.addLast(p);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String p : stack) {
            if (sb.length() > 0) sb.append('/');
            sb.append(p);
        }
        return sb.toString();
    }

    private static boolean isImageExt(String path) {
        String n = (path == null ? "" : path).toLowerCase(Locale.ROOT);
        return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png")
                || n.endsWith(".webp") || n.endsWith(".gif");
    }

    private static String fileExt(String path, String fallback) {
        if (path == null) return fallback;
        int dot = path.lastIndexOf('.');
        if (dot < 0 || dot == path.length() - 1) return fallback;
        String ext = path.substring(dot + 1).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return ext.isEmpty() ? fallback : ext;
    }

    private static void parseNcxTitles(ZipFile zip, String ncxPath, Map<String, String> out) {
        ZipEntry ze = findZipEntry(zip, ncxPath);
        if (ze == null) return;
        String ncxDir = "";
        int sl = ncxPath.lastIndexOf('/');
        if (sl >= 0) ncxDir = ncxPath.substring(0, sl + 1);
        try (InputStream in = zip.getInputStream(ze)) {
            Document doc = parseXmlSafe(in);
            NodeList navPoints = doc.getElementsByTagName("navPoint");
            for (int i = 0; i < navPoints.getLength(); i++) {
                Element np = (Element) navPoints.item(i);
                NodeList labels = np.getElementsByTagName("text");
                NodeList contents = np.getElementsByTagName("content");
                if (labels.getLength() == 0 || contents.getLength() == 0) continue;
                String lbl = labels.item(0).getTextContent();
                String src = ((Element) contents.item(0)).getAttribute("src");
                if (lbl == null || src == null || src.isEmpty()) continue;
                lbl = lbl.trim();
                int h = src.indexOf('#');
                String cleanSrc = h >= 0 ? src.substring(0, h) : src;
                String resolved = resolveZipPath(ncxDir, cleanSrc).toLowerCase(Locale.ROOT);
                if (!lbl.isEmpty() && !out.containsKey(resolved)) {
                    out.put(resolved, lbl);
                }
            }
        } catch (Exception ignored) {}
    }

    private static void parseNavTitles(ZipFile zip, String navPath, Map<String, String> out) {
        ZipEntry ze = findZipEntry(zip, navPath);
        if (ze == null) return;
        String navDir = "";
        int sl = navPath.lastIndexOf('/');
        if (sl >= 0) navDir = navPath.substring(0, sl + 1);
        try (InputStream in = zip.getInputStream(ze)) {
            String html = new String(HttpSupport.readAll(in), StandardCharsets.UTF_8);
            Pattern linkPat = Pattern.compile("(?is)<a\\b[^>]*href\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>(.*?)</a>");
            Matcher m = linkPat.matcher(html);
            while (m.find()) {
                String src = m.group(1).trim();
                String lbl = NovelHtmlSanitizer.stripTags(m.group(2)).trim();
                if (lbl.isEmpty() || src.isEmpty()) continue;
                int h = src.indexOf('#');
                String cleanSrc = h >= 0 ? src.substring(0, h) : src;
                String resolved = resolveZipPath(navDir, cleanSrc).toLowerCase(Locale.ROOT);
                if (!out.containsKey(resolved)) {
                    out.put(resolved, lbl);
                }
            }
        } catch (Exception ignored) {}
    }

    private static String lookupTocTitle(Map<String, String> toc, String href) {
        if (toc == null || toc.isEmpty() || href == null) return "";
        String key = href.replace('\\', '/').toLowerCase(Locale.ROOT);
        String hit = toc.get(key);
        if (hit != null && !hit.isEmpty()) return hit;
        String dec = HttpSupport.urlDecode(key).toLowerCase(Locale.ROOT);
        hit = toc.get(dec);
        if (hit != null && !hit.isEmpty()) return hit;
        int sl = key.lastIndexOf('/');
        String base = sl >= 0 ? key.substring(sl + 1) : key;
        for (Map.Entry<String, String> e : toc.entrySet()) {
            if (e.getKey().endsWith("/" + base) || e.getKey().equals(base)) {
                return e.getValue();
            }
        }
        return "";
    }

    private static Document parseXmlSafe(InputStream in) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(false);
        try { dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true); } catch (Exception ignored) {}
        try { dbf.setFeature("http://xml.org/sax/features/external-general-entities", false); } catch (Exception ignored) {}
        try { dbf.setFeature("http://xml.org/sax/features/external-parameter-entities", false); } catch (Exception ignored) {}
        return dbf.newDocumentBuilder().parse(in);
    }

    private static String firstTagText(Document doc, String tag) {
        NodeList nl = doc.getElementsByTagName(tag);
        if (nl.getLength() == 0) return "";
        String t = nl.item(0).getTextContent();
        return t == null ? "" : t.trim();
    }

    private static long dirSize(File f) {
        if (f == null || !f.exists()) return 0L;
        if (f.isFile()) return f.length();
        long sum = 0L;
        File[] list = f.listFiles();
        if (list != null) {
            for (File c : list) sum += dirSize(c);
        }
        return sum;
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] list = f.listFiles();
            if (list != null) {
                for (File c : list) deleteRecursive(c);
            }
        }
        f.delete();
    }
}
