package ht.wow.downloads;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URLDecoder;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Ti fonksyon sou lyen yo. Pa gen anyen Android ladan, konsa nou ka teste l sou òdinatè. */
final class Links {
    private static final Pattern URL = Pattern.compile("https?://[^\\s<>\"]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern META = Pattern.compile("<meta\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern CONTENT = Pattern.compile("content\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')", Pattern.CASE_INSENSITIVE);
    private static final Pattern OG = Pattern.compile("(?:property|name)\\s*=\\s*[\"'](?:og:image(?::secure_url|:url)?|twitter:image)[\"']", Pattern.CASE_INSENSITIVE);

    /** Vre sèlman nan tès lokal yo. */
    static volatile boolean allowHttp;

    /** Toujou pase pa yon koneksyon ki chifre. */
    static String secure(String u) {
        return allowHttp || !u.regionMatches(true, 0, "http://", 0, 7) ? u : "https://" + u.substring(7);
    }

    /** Jwenn premye lyen ki nan yon tèks yo pataje. */
    static String find(String text) {
        if (text == null) return "";
        String t = text.trim();
        if (t.startsWith("data:image/")) return t;
        Matcher m = URL.matcher(t);
        if (m.find()) return secure(unwrap(m.group().replaceAll("[).,;!]+$", "")));
        if (t.matches("(?i)[a-z0-9-]+(\\.[a-z0-9-]+)+(/\\S*)?")) return secure(unwrap("https://" + t));
        return "";
    }

    /** Google mete vrè lyen an anndan lyen pa l. */
    static String unwrap(String u) {
        if (!host(u).matches("(.+\\.)?google\\.[a-z.]+")) return u;
        for (String key : new String[]{"imgurl", "url", "q"}) {
            Matcher m = Pattern.compile("[?&]" + key + "=([^&#]+)").matcher(u);
            if (m.find()) {
                try {
                    String v = URLDecoder.decode(m.group(1), "UTF-8");
                    if (v.matches("(?i)https?://.+")) return v;
                } catch (UnsupportedEncodingException | IllegalArgumentException ignored) { }
            }
        }
        return u;
    }

    static String host(String u) {
        try {
            String h = new URI(u.replaceAll("[|{}\\\\^`\\[\\] ]", "_")).getHost();
            return h == null ? "" : h.toLowerCase(Locale.ROOT);
        } catch (Exception e) { return ""; }
    }

    static boolean isHost(String u, String domain) {
        String h = host(u);
        return h.equals(domain) || h.endsWith("." + domain);
    }

    /** Vre si se paj dakèy yon sit, kote ki poko gen videyo chwazi. */
    static boolean isFrontPage(String u) {
        String rest = u.replaceFirst("(?i)^https?://[^/?#]+", "").replaceFirst("[?#].*$", "");
        boolean site = isHost(u, "youtube.com") || isHost(u, "facebook.com") || isHost(u, "tiktok.com") || isHost(u, "instagram.com") || host(u).contains("google.") || host(u).contains("pinterest.");
        return site && (rest.isEmpty() || rest.equals("/") || rest.equals("/search") || rest.equals("/results") || rest.equals("/foryou") || rest.equals("/explore/") || rest.equals("/accounts/login/") || rest.equals("/watch/") || rest.equals("/home.php"));
    }

    static String ogImage(String html) {
        Matcher m = META.matcher(html);
        while (m.find()) {
            String tag = m.group();
            if (!OG.matcher(tag).find()) continue;
            Matcher c = CONTENT.matcher(tag);
            if (c.find()) {
                String v = (c.group(1) != null ? c.group(1) : c.group(2)).replace("&amp;", "&").replace("&#x2F;", "/").trim();
                if (!v.isEmpty()) return v;
            }
        }
        return "";
    }

    static String mime(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        switch (n.substring(n.lastIndexOf('.') + 1)) {
            case "mp4": case "m4v": return "video/mp4";
            case "webm": return "video/webm";
            case "mkv": return "video/x-matroska";
            case "mov": return "video/quicktime";
            case "3gp": return "video/3gpp";
            case "flv": return "video/x-flv";
            case "mp3": return "audio/mpeg";
            case "m4a": return "audio/mp4";
            case "opus": case "ogg": return "audio/ogg";
            case "jpg": case "jpeg": return "image/jpeg";
            case "png": return "image/png";
            case "webp": return "image/webp";
            case "gif": return "image/gif";
            default: return "";
        }
    }

    static String imageExt(String mime) {
        switch (mime) {
            case "image/jpeg": case "image/jpg": return "jpg";
            case "image/png": return "png";
            case "image/webp": return "webp";
            case "image/gif": return "gif";
            default: return "";
        }
    }

    /** «…/releases/tag/v1.2.9» bay «v1.2.9». */
    static String releaseTag(String location) {
        Matcher m = Pattern.compile("/releases/tag/(v\\d+\\.\\d+\\.\\d{1,8})$").matcher(location == null ? "" : location);
        return m.find() ? m.group(1) : "";
    }

    /** Dènye chif vèsyon an se nimewo konstriksyon an. */
    static int build(String tag) { return tag.isEmpty() ? 0 : Integer.parseInt(tag.substring(tag.lastIndexOf('.') + 1)); }

    static String cleanName(String s) {
        String n = s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        return n.length() > 80 ? n.substring(0, 80).trim() : n;
    }

    /** Tounen yon kòd erè. Se lang.js ki gen fraz la nan chak lang: «kòd» oswa «unknown|detay». */
    static String explain(String err) {
        String e = err == null ? "" : err;
        String l = e.toLowerCase(Locale.ROOT);
        if (l.equals("perm")) return "perm";
        if (l.contains("no space left") || l.contains("enospc")) return "space";
        if (l.contains("not a bot") || l.contains("http error 429")) return "bot";
        if (l.contains("drm")) return "drm";
        if (l.contains("unsupported url") || l.contains("is not a valid url") || l.contains("no video formats") || l.contains("there is no video")) return "unsupported";
        if (l.contains("private") || l.contains("log in") || l.contains("login") || l.contains("sign in") || l.contains("logged in") || l.contains("cookies") || l.contains("empty media response")) return "private";
        if (l.contains("failed to resolve") || l.contains("no address associated") || l.contains("network is unreachable") || l.contains("timed out") || l.contains("connection re") || l.contains("unknownhost") || l.contains("unable to resolve host")) return "network";
        if (l.contains("unavailable") || l.contains("not available") || l.contains("removed") || l.contains("http error 404")) return "gone";
        String line = "";
        for (String s : e.split("\n")) if (s.startsWith("ERROR:")) line = s.substring(6).trim();
        if (line.isEmpty()) line = e.trim();
        if (line.length() > 180) line = line.substring(0, 180) + "…";
        return line.isEmpty() ? "unknown" : "unknown|" + line;
    }
    private Links() { }
}
