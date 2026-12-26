import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Strict allowlist HTML sanitizer for third-party light novel chapter HTML.
 * Strips scripts, styles, iframes, objects, forms, event handlers, and unsafe URLs
 * before content is rendered inside the WebView (which hosts PsiAndroid bridges).
 * Compatible with JDK 17 and Android API 26+.
 */
public final class NovelHtmlSanitizer {
    private static final Pattern STRIP_BLOCKS = Pattern.compile(
        "(?is)<(script|style|iframe|object|embed|noscript|svg|canvas|form|nav|header|footer|aside|button|select|textarea|meta|link|title)[^>]*>.*?</\\1>"
        + "|<(script|style|iframe|object|embed|noscript|form|input|meta|link|base)[^>]*/?>"
        + "|<!--.*?-->"
    );
    private static final Pattern TAG_PATTERN = Pattern.compile("(?is)<(/?)([a-zA-Z0-9]+)((?:[^\"'>]|\"[^\"]*\"|'[^']*')*)>");
    private static final Pattern ATTR_SRC = Pattern.compile("(?is)\\bsrc\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))");
    private static final Pattern ATTR_ALT = Pattern.compile("(?is)\\balt\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))");
    private static final Pattern NUM_ENTITY = Pattern.compile("&#(x?[0-9a-fA-F]+);");
    private static final Pattern ALL_TAGS = Pattern.compile("(?is)<[^>]+>");
    private static final Pattern MULTI_BR = Pattern.compile("(?is)(?:<br\\s*/?>\\s*){3,}");
    private static final Pattern EMPTY_P = Pattern.compile("(?is)<p>\\s*(?:&nbsp;|\\u00a0|\\s)*</p>");

    private static final Set<String> ALLOWED_TAGS = new HashSet<>(Arrays.asList(
        "p", "br", "hr", "div", "span",
        "em", "i", "strong", "b", "u", "s", "del", "sub", "sup", "small",
        "blockquote", "pre", "code",
        "h1", "h2", "h3", "h4", "h5", "h6",
        "ul", "ol", "li", "table", "thead", "tbody", "tr", "th", "td",
        "figure", "figcaption", "img"
    ));

    private static final Set<String> VOID_TAGS = new HashSet<>(Arrays.asList("br", "hr", "img"));

    private NovelHtmlSanitizer() {}

    public static String sanitize(String rawHtml) {
        if (rawHtml == null || rawHtml.isEmpty()) return "";
        String s = STRIP_BLOCKS.matcher(rawHtml).replaceAll("");

        Matcher m = TAG_PATTERN.matcher(s);
        StringBuffer out = new StringBuffer(s.length());
        while (m.find()) {
            boolean closing = "/".equals(m.group(1));
            String tag = m.group(2).toLowerCase(Locale.ROOT);
            String attrs = m.group(3) == null ? "" : m.group(3);
            if (!ALLOWED_TAGS.contains(tag)) {
                m.appendReplacement(out, "");
                continue;
            }
            if ("div".equals(tag)) tag = "p";
            if ("span".equals(tag)) {
                m.appendReplacement(out, "");
                continue;
            }
            if (closing) {
                if (VOID_TAGS.contains(tag)) {
                    m.appendReplacement(out, "");
                } else {
                    m.appendReplacement(out, Matcher.quoteReplacement("</" + tag + ">"));
                }
                continue;
            }
            if ("br".equals(tag) || "hr".equals(tag)) {
                m.appendReplacement(out, Matcher.quoteReplacement("<" + tag + ">"));
                continue;
            }
            if ("img".equals(tag)) {
                String src = extractAttr(ATTR_SRC, attrs);
                if (isSafeImageUrl(src)) {
                    String alt = escapeAttr(decodeEntities(extractAttr(ATTR_ALT, attrs)));
                    String safeSrc = escapeAttr(src.trim());
                    m.appendReplacement(out, Matcher.quoteReplacement(
                        "<img src=\"" + safeSrc + "\" alt=\"" + alt + "\" loading=\"lazy\">"
                    ));
                } else {
                    m.appendReplacement(out, "");
                }
                continue;
            }
            m.appendReplacement(out, Matcher.quoteReplacement("<" + tag + ">"));
        }
        m.appendTail(out);

        String clean = out.toString();
        clean = MULTI_BR.matcher(clean).replaceAll("<br><br>");
        clean = EMPTY_P.matcher(clean).replaceAll("");
        return clean.trim();
    }

    public static String toPlainText(String html) {
        if (html == null || html.isEmpty()) return "";
        String s = html
            .replaceAll("(?is)</?(p|div|h[1-6]|li|tr|blockquote|br|hr)[^>]*>", "\n")
            .replaceAll("(?is)<script[^>]*>.*?</script>", " ")
            .replaceAll("(?is)<style[^>]*>.*?</style>", " ");
        s = ALL_TAGS.matcher(s).replaceAll("");
        s = decodeEntities(s);
        s = s.replace("\r\n", "\n").replace('\r', '\n');
        s = s.replaceAll("[ \\t]+", " ");
        s = s.replaceAll("\\n{3,}", "\n\n");
        return s.trim();
    }

    public static String plainTextToHtml(String text) {
        if (text == null || text.trim().isEmpty()) return "";
        String[] blocks = text.replace("\r\n", "\n").replace('\r', '\n').split("\\n\\s*\\n");
        StringBuilder sb = new StringBuilder(text.length() + 128);
        for (String b : blocks) {
            String trimmed = b.trim();
            if (trimmed.isEmpty()) continue;
            if (trimmed.matches("^[-*_=~]{3,}$")) {
                sb.append("<hr>");
                continue;
            }
            String esc = escapeHtml(trimmed).replace("\n", "<br>");
            sb.append("<p>").append(esc).append("</p>");
        }
        return sb.toString();
    }

    public static String extractDivByClass(String html, String classToken) {
        if (html == null || html.isEmpty() || classToken == null || classToken.isEmpty()) return "";
        Pattern openP = Pattern.compile("(?is)<div[^>]*\\bclass\\s*=\\s*[\"'][^\"']*\\b" + Pattern.quote(classToken) + "\\b[^\"']*[\"'][^>]*>");
        Matcher m = openP.matcher(html);
        if (!m.find()) return "";
        int start = m.end();
        int depth = 1;
        Pattern tagP = Pattern.compile("(?is)<(/?)div\\b[^>]*>");
        Matcher tm = tagP.matcher(html);
        tm.region(start, html.length());
        while (tm.find()) {
            String raw = tm.group(0);
            if ("/".equals(tm.group(1))) {
                depth--;
                if (depth == 0) {
                    return html.substring(start, tm.start());
                }
            } else if (!raw.endsWith("/>")) {
                depth++;
            }
        }
        return html.substring(start, Math.min(html.length(), start + 250000));
    }

    public static String extractById(String html, String tagName, String idValue) {
        if (html == null || html.isEmpty()) return "";
        Pattern openP = Pattern.compile("(?is)<" + Pattern.quote(tagName) + "[^>]*\\bid\\s*=\\s*[\"']" + Pattern.quote(idValue) + "[\"'][^>]*>");
        Matcher m = openP.matcher(html);
        if (!m.find()) return "";
        int start = m.end();
        int depth = 1;
        Pattern tagP = Pattern.compile("(?is)<(/?)" + Pattern.quote(tagName) + "\\b[^>]*>");
        Matcher tm = tagP.matcher(html);
        tm.region(start, html.length());
        while (tm.find()) {
            String raw = tm.group(0);
            if ("/".equals(tm.group(1))) {
                depth--;
                if (depth == 0) {
                    return html.substring(start, tm.start());
                }
            } else if (!raw.endsWith("/>")) {
                depth++;
            }
        }
        return html.substring(start, Math.min(html.length(), start + 250000));
    }

    public static String stripTags(String s) {
        if (s == null || s.isEmpty()) return "";
        return decodeEntities(ALL_TAGS.matcher(s).replaceAll("")).replaceAll("\\s+", " ").trim();
    }

    public static String decodeEntities(String s) {
        if (s == null || s.isEmpty()) return "";
        String r = s
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&rsquo;", "\u2019")
            .replace("&lsquo;", "\u2018")
            .replace("&rdquo;", "\u201d")
            .replace("&ldquo;", "\u201c")
            .replace("&hellip;", "\u2026")
            .replace("&mdash;", "\u2014")
            .replace("&ndash;", "\u2013");
        Matcher m = NUM_ENTITY.matcher(r);
        StringBuffer sb = new StringBuffer(r.length());
        while (m.find()) {
            try {
                String tok = m.group(1);
                int cp = (tok.startsWith("x") || tok.startsWith("X"))
                    ? Integer.parseInt(tok.substring(1), 16)
                    : Integer.parseInt(tok, 10);
                if (cp > 0 && cp <= 0x10FFFF) {
                    m.appendReplacement(sb, Matcher.quoteReplacement(new String(Character.toChars(cp))));
                    continue;
                }
            } catch (Exception ignored) {}
            m.appendReplacement(sb, Matcher.quoteReplacement(m.group(0)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    public static String escapeHtml(String s) {
        if (s == null || s.isEmpty()) return "";
        return s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;");
    }

    private static String escapeAttr(String s) {
        return escapeHtml(s == null ? "" : s.trim());
    }

    private static String extractAttr(Pattern p, String attrs) {
        Matcher m = p.matcher(attrs);
        if (!m.find()) return "";
        for (int i = 1; i <= 3; i++) {
            String g = m.group(i);
            if (g != null) return g;
        }
        return "";
    }

    private static boolean isSafeImageUrl(String src) {
        if (src == null) return false;
        String s = src.trim().toLowerCase(Locale.ROOT);
        if (s.startsWith("https://") || s.startsWith("http://")) return true;
        if (s.startsWith("/api/")) return true;
        return false;
    }

    public static int estimateWordCount(String plainText) {
        if (plainText == null || plainText.trim().isEmpty()) return 0;
        String[] parts = plainText.trim().split("\\s+");
        return parts.length;
    }
}
