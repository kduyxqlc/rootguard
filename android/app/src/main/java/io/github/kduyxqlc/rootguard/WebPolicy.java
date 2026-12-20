package io.github.kduyxqlc.rootguard;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.Locale;

/**
 * Luật của trình duyệt trong app (không phụ thuộc Android: kiểm bằng JVM, xem WebPolicyTest).
 * Chỉ https; http tự nâng lên https; intent://, market://, mailto:… phải hỏi người dùng; file:, content:,
 * javascript:, data: (khung chính) bị chặn. Chữ gửi vào terminal được làm sạch và gộp thành MỘT dòng (không tự chạy).
 */
final class WebPolicy {
    private WebPolicy() {}

    enum Kind { LOAD, UPGRADE, EXTERNAL, BLOCK }

    static final String HOME = "https://github.com/kduyxqlc/rootguard";
    static final String SEARCH = "https://www.google.com/search?q=";        // mặc định (đổi trong menu)
    static final String SEARCH_DDG = "https://duckduckgo.com/?q=";
    /** công cụ: {tên, trang chủ, tiền tố tìm kiếm} - người dùng chọn trong Menu › Trang chủ & tìm kiếm */
    static final String[][] ENGINES = {
            {"Google", "https://www.google.com/", SEARCH},
            {"DuckDuckGo", "https://duckduckgo.com/", SEARCH_DDG},
            {"Bing", "https://www.bing.com/", "https://www.bing.com/search?q="},
    };
    /** công cụ tìm kiếm đang chọn (WebActivity đặt theo menu) */
    static String search = SEARCH;
    /** thư mục tải về (dưới Download của bộ nhớ trong) */
    static final String DL_SUBDIR = "RootGuard";
    static final String[] SDCARDS = {"/storage/emulated/0/", "/sdcard/"};

    /** dấu trang có sẵn: {nhãn vi, nhãn en, url} */
    static final String[][] BOOKMARKS = {
            {"Root Guard (GitHub)", "Root Guard (GitHub)", HOME},
            {"Bản phát hành", "Releases", HOME + "/releases"},
            {"Tài liệu", "Docs", HOME + "/tree/main/docs"},
            {"Báo lỗi", "Issues", HOME + "/issues"},
    };

    static String scheme(String url) {
        if (url == null) return null;
        int c = url.indexOf(':');
        if (c <= 0) return null;
        String s = url.substring(0, c);
        if (!s.matches("[A-Za-z][A-Za-z0-9+.-]{0,30}")) return null;
        return s.toLowerCase(Locale.ROOT);
    }

    static Kind classify(String url) {
        if (url == null || url.length() > 16384) return Kind.BLOCK;
        for (int i = 0; i < url.length(); i++) if (url.charAt(i) < 0x20) return Kind.BLOCK;
        String s = scheme(url);
        if (s == null) return Kind.BLOCK;
        switch (s) {
            case "https": return hostOf(url) != null ? Kind.LOAD : Kind.BLOCK;
            case "http": return hostOf(url) != null ? Kind.UPGRADE : Kind.BLOCK;
            case "about": return "about:blank".equalsIgnoreCase(url) ? Kind.LOAD : Kind.BLOCK;
            case "blob": return url.regionMatches(true, 0, "blob:https://", 0, 13) ? Kind.LOAD : Kind.BLOCK;
            case "file": case "content": case "javascript": case "data": case "chrome": case "view-source":
            case "filesystem": case "ws": case "wss": case "jar": case "resource": case "android-app":
            case "vbscript": case "ftp":
                return Kind.BLOCK;
            default: return Kind.EXTERNAL;
        }
    }

    /** host của url http(s) (chữ thường) hoặc null */
    static String hostOf(String url) {
        String s = scheme(url);
        if (!"https".equals(s) && !"http".equals(s)) return null;
        String r = url.substring(s.length() + 1);
        if (!r.startsWith("//")) return null;
        r = r.substring(2);
        int e = r.length();
        for (char ch : new char[]{'/', '?', '#'}) { int i = r.indexOf(ch); if (i >= 0 && i < e) e = i; }
        String auth = r.substring(0, e);
        int at = auth.lastIndexOf('@');
        if (at >= 0) auth = auth.substring(at + 1);
        if (auth.startsWith("[")) { int b = auth.indexOf(']'); return b > 1 ? auth.substring(0, b + 1).toLowerCase(Locale.ROOT) : null; }
        int colon = auth.indexOf(':');
        if (colon >= 0) auth = auth.substring(0, colon);
        if (!auth.matches("[A-Za-z0-9._~%-]{1,253}")) return null;
        return auth.toLowerCase(Locale.ROOT);
    }

    static String upgrade(String httpUrl) {
        return "https" + httpUrl.substring(4);
    }

    /** chữ trong thanh địa chỉ -> url để mở (https) hoặc url tìm kiếm; null nếu trống */
    static String fromInput(String in) {
        if (in == null) return null;
        String t = in.trim();
        if (t.isEmpty()) return null;
        String s = scheme(t);
        if (s != null && (t.regionMatches(true, s.length(), "://", 0, 3)
                || java.util.Arrays.asList("intent", "market", "mailto", "tel", "sms", "geo", "about", "javascript", "file",
                "content", "data", "blob", "view-source", "chrome").contains(s))) {
            return "http".equals(s) ? upgrade(t) : t;
        }
        if (t.indexOf(' ') < 0 && t.matches("(?i)([a-z0-9-]{1,63}\\.)+[a-z][a-z0-9-]{1,62}(:[0-9]{1,5})?([/?#].*)?")) return "https://" + t;
        try {
            return search + URLEncoder.encode(t, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return null;
        }
    }

    /** liên kết mở app khác (đã tách, chỉ giữ phần an toàn: VIEW + data + gói; bỏ component/extra/cờ) */
    static final class Ext {
        String scheme, data, pkg, fallback;
        boolean blocked;
        /** mô tả cho hộp thoại hỏi người dùng */
        String describe() {
            StringBuilder b = new StringBuilder();
            if (pkg != null) b.append(pkg);
            if (data != null) {
                if (b.length() > 0) b.append('\n');
                b.append(data.length() > 200 ? data.substring(0, 200) + "…" : data);
            }
            return b.toString();
        }
    }

    static Ext parseExternal(String url, String selfPkg) {
        Ext e = new Ext();
        String s = scheme(url);
        if (s == null) { e.blocked = true; return e; }
        if (!"intent".equals(s)) {
            e.scheme = s;
            e.data = url;
            e.blocked = classify(url) != Kind.EXTERNAL;
            return e;
        }
        // intent://host/path#Intent;scheme=x;package=y;S.browser_fallback_url=z;end
        int h = url.indexOf("#Intent;");
        String body = h >= 0 ? url.substring(7, h) : url.substring(7);
        String frag = h >= 0 ? url.substring(h + 8) : "";
        String compPkg = null;
        for (String kv : frag.split(";")) {
            int i = kv.indexOf('=');
            if (i <= 0) continue;
            String k = kv.substring(0, i), v = kv.substring(i + 1);
            if (k.equals("scheme")) e.scheme = v.toLowerCase(Locale.ROOT);
            else if (k.equals("package")) e.pkg = v;
            else if (k.equals("component")) { int sl = v.indexOf('/'); compPkg = sl > 0 ? v.substring(0, sl) : v; }
            else if (k.equals("S.browser_fallback_url")) {
                try {
                    String f = URLDecoder.decode(v, "UTF-8");
                    if (classify(f) == Kind.LOAD && f.startsWith("https://")) e.fallback = f;
                } catch (Exception ignored) { }
            }
        }
        if (e.pkg != null && !e.pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+") || e.pkg != null && e.pkg.length() > 200) e.pkg = null;
        if (e.pkg == null && compPkg != null && compPkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")) e.pkg = compPkg;
        if (selfPkg != null && (selfPkg.equals(e.pkg) || selfPkg.equals(compPkg))) e.blocked = true;
        if (e.scheme != null) {
            if (!e.scheme.matches("[a-z][a-z0-9+.-]{0,30}")) { e.blocked = true; return e; }
            e.data = e.scheme + ":" + body;
            Kind k = classify(e.data);
            // intent:// trỏ về https/http: mở ngay trong trình duyệt thay vì app khác; file/content/javascript: chặn
            if (k == Kind.LOAD || k == Kind.UPGRADE) { if (e.fallback == null) e.fallback = k == Kind.UPGRADE ? upgrade(e.data) : e.data; }
            else if (k == Kind.BLOCK) e.blocked = true;
        } else if (e.pkg == null) e.blocked = true;
        return e;
    }

    /** tên tệp tải về an toàn: không thư mục, không ký tự điều khiển/ẩn, không bắt đầu bằng dấu chấm */
    static String safeFileName(String n) {
        if (n == null) n = "";
        n = n.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            if (c < 0x20 || c == 0x7f || invisible(c) || "<>:\"|?*".indexOf(c) >= 0) continue;
            b.append(c);
        }
        String r = b.toString().trim();
        while (r.startsWith(".")) r = r.substring(1);
        if (r.length() > 120) {
            int dot = r.lastIndexOf('.');
            String ext = dot > 0 && r.length() - dot <= 10 ? r.substring(dot) : "";
            r = r.substring(0, 120 - ext.length()) + ext;
        }
        return r.isEmpty() ? "download.bin" : r;
    }

    /** ký tự ẩn/đảo chiều (giấu lệnh thật sau chữ trông vô hại) */
    static boolean invisible(char c) {
        return c >= 0x80 && c <= 0x9f || c >= 0x200b && c <= 0x200f || c >= 0x202a && c <= 0x202e
                || c >= 0x2066 && c <= 0x2069 || c == 0xfeff || c == 0x00ad || c == 0x2028 || c == 0x2029;
    }

    /**
     * Chữ chọn trên web -> MỘT dòng lệnh để dán vào terminal (không có Enter nên không tự chạy).
     * Bỏ ký tự điều khiển/ẩn, dòng trống, dòng chú thích, dấu nhắc "$ "; nối dòng bằng " ; " (hoặc khoảng trắng
     * sau \, &&, ||, |, then, do, {…). Không có gì dùng được -> "".
     */
    static String forTerminal(String text) {
        if (text == null) return "";
        String t = text.replace("\r\n", "\n").replace('\r', '\n');
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == '\n') clean.append('\n');
            else if (c == '\t' || c == 0xa0) clean.append(' ');
            else if (c < 0x20 || c == 0x7f || invisible(c)) continue;
            else clean.append(c);
        }
        StringBuilder out = new StringBuilder();
        boolean glue = true;
        for (String raw : clean.toString().split("\n")) {
            String l = raw.replaceAll("\\s+$", "");
            String lt = l.trim();
            if (lt.isEmpty() || lt.startsWith("#")) continue;
            if (lt.startsWith("$ ")) lt = lt.substring(2).trim();
            else if (lt.equals("$")) continue;
            boolean cont = lt.endsWith("\\");
            if (cont) lt = lt.substring(0, lt.length() - 1).trim();
            if (lt.isEmpty()) { glue = true; continue; }
            if (out.length() > 0) out.append(glue ? " " : " ; ");
            out.append(lt);
            glue = cont || lt.endsWith("&&") || lt.endsWith("||") || lt.endsWith("|") || lt.endsWith("{") || lt.endsWith("(")
                    || lt.endsWith(";") || lt.matches(".*(^|[\\s;])(then|do|else|in)$");
            if (out.length() > 8000) break;
        }
        String r = out.length() > 8000 ? out.substring(0, 8000) : out.toString();
        while (r.endsWith("\\")) r = r.substring(0, r.length() - 1);
        return r.trim();
    }

    /** đường tệp tải về hợp lệ cho lệnh quét/cài: nằm dưới Download của bộ nhớ trong, đã chuẩn hoá */
    static String downloadPath(String p) {
        if (p == null || p.indexOf('\0') >= 0 || p.indexOf('\n') >= 0 || p.indexOf('\r') >= 0 || p.length() > 1000) return null;
        String n = Fs.norm(p);
        if (n == null || !n.equals(p.replaceAll("/+$", "").replaceAll("/{2,}", "/"))) return null;
        for (String sd : SDCARDS) if (n.startsWith(sd + "Download/") && n.length() > sd.length() + 9) return n;
        return null;
    }
}
