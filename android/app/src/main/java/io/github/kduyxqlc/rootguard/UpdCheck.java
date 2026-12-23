package io.github.kduyxqlc.rootguard;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

/**
 * Hỏi GitHub có bản mới không, ngay trong app: không cần root nên cổng đóng vẫn biết (rguard chỉ hỏi được khi cổng mở). Chỉ ĐỌC số phiên bản;
 * tải và cài vẫn do rguard làm (kiểm SHA256, chữ ký). Chỉ hỏi khi người dùng đang mở app, tối đa mỗi giờ một lần, không gửi gì về máy.
 */
final class UpdCheck {
    private UpdCheck() {}

    static final String API = "https://api.github.com/repos/kduyxqlc/rootguard/releases/latest";
    private static final String PFX = "https://github.com/kduyxqlc/rootguard/releases/download/";
    static final long OK_GAP = 3600_000L, FAIL_GAP = 600_000L;

    /** JSON của release -> "tag module kpm app tools" ("-" = không kèm); null = không đọc được. Tên lạ, sai nơi phát hành thì bỏ. */
    static String parse(String json) {
        if (json == null) return null;
        Matcher t = Pattern.compile("\"tag_name\"\\s*:\\s*\"(v[0-9][0-9.]{0,20})\"").matcher(json);
        if (!t.find()) return null;
        String m = "-", k = "-", a = "-", l = "-";
        Matcher u = Pattern.compile("\"browser_download_url\"\\s*:\\s*\"([^\"]{1,300})\"").matcher(json);
        while (u.find()) {
            String s = u.group(1);
            if (!s.startsWith(PFX)) continue;
            Matcher n = Pattern.compile("/(?:root_guard_(v[0-9.]{1,20})\\.zip|RootGuardK[-_]([0-9.]{1,20})\\.kpm|RootGuard_app_([0-9.]{1,20})\\.apk|RootGuard_tools_([0-9.]{1,20})\\.apk)$").matcher(s);
            if (!n.find()) continue;
            if (n.group(1) != null) m = n.group(1); else if (n.group(2) != null) k = n.group(2); else if (n.group(3) != null) a = n.group(3); else l = n.group(4);
        }
        return "-".equals(m) && "-".equals(k) && "-".equals(a) ? null : t.group(1) + " " + m + " " + k + " " + a + " " + l;
    }

    /** a mới hơn b? So từng số; b trống (chưa cài) = không coi là có bản mới */
    static boolean newer(String a, String b) {
        if (a == null || b == null || !a.matches("v?[0-9.]{1,24}") || !b.matches("v?[0-9.]{1,24}.*")) return false;
        String[] x = a.replaceFirst("^v", "").split("\\."), y = b.replaceFirst("^v", "").replaceFirst("[^0-9.].*$", "").split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            long p = num(x, i), q = num(y, i);
            if (p != q) return p > q;
        }
        return false;
    }

    private static long num(String[] v, int i) {
        return i < v.length && v[i].matches("[0-9]{1,9}") ? Long.parseLong(v[i]) : 0;
    }

    /** cùng khuôn với dòng rguard gửi, tính theo bản ĐANG cài nên không bao giờ cũ; null = không có gì mới */
    static String line(String rel, String mod, String kpm, String app) {
        String[] r = rel == null ? new String[0] : rel.split(" ");
        if (r.length != 5) return null;
        String m = newer(r[1], mod) ? r[1] : "-", k = newer(r[2], kpm) ? r[2] : "-", a = newer(r[3], app) ? r[3] : "-";
        return "-".equals(m) && "-".equals(k) && "-".equals(a) ? null : "UPDATE_AVAILABLE module=" + m + " kpm=" + k + " app=" + a + " tag=" + r[0];
    }

    /** phiên bản Root Guard Tools trong bản phát hành mới nhất, null = không có */
    static String tools(String rel) { String[] r = rel == null ? new String[0] : rel.split(" "); return r.length == 5 && !"-".equals(r[4]) ? r[4] : null; }

    /** gọi ở luồng nền; null = mất mạng / GitHub từ chối */
    static String fetch() {
        HttpsURLConnection c = null;
        try {
            c = (HttpsURLConnection) new URL(API).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent", "RootGuard");
            c.setRequestProperty("Accept", "application/vnd.github+json");
            if (c.getResponseCode() != 200) return null;
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            try (InputStream in = c.getInputStream()) {
                for (int n; (n = in.read(b)) > 0; ) { o.write(b, 0, n); if (o.size() > 1 << 20) return null; }
            }
            return parse(o.toString("UTF-8"));
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
