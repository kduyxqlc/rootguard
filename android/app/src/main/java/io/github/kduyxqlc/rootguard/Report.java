package io.github.kduyxqlc.rootguard;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Soạn báo lỗi CÔNG KHAI trên GitHub từ log selftest (không phụ thuộc Android: kiểm bằng JVM).
 * Chỉ lấy số đếm/số đo từ phần "### tóm tắt"; mọi chữ tự do đều qua {@link #redact}.
 */
final class Report {
    private Report() {}

    static final String REPO = "https://github.com/kduyxqlc/rootguard/issues/new";
    static final int MAX_URL = 7000;

    /** khoá hiệu năng được phép đăng (giá trị chỉ là số/đơn vị) */
    static final String[] PERF_KEYS = {"zygote", "boot_ready", "boot_check", "crash48h", "anr48h", "flagged", "rg_crash",
            "app_displayed", "jank", "open_us", "devnull_us", "stat_us", "load", "thermal", "memavail_mb"};
    private static final Pattern VAL = Pattern.compile("[0-9A-Za-z.%?]{1,12}");
    private static final Pattern SUM = Pattern.compile(
            "^sum ([a-z_]{1,20}) dat=(\\d{1,4}) truot=(\\d{1,4}) khac=(\\d{1,4}) ma=(\\d{1,3}) t=([0-9.]{1,10}s)$");
    private static final Pattern VER = Pattern.compile("[A-Za-z0-9.+_-]{1,24}");

    static final class Sum {
        final String name; final int ok, bad, other, code; final String time;
        Sum(String n, int o, int b, int q, int c, String t) { name = n; ok = o; bad = b; other = q; code = c; time = t; }
    }

    /** tên tệp log theo giờ chạy ghi ở dòng đầu (khớp tệp rguard lưu trong Download, lệch tối đa vài giây) */
    static String logName(String log) {
        Matcher m = log == null ? null : Pattern.compile("selftest (\\d\\d)/(\\d\\d)/(\\d{4}) (\\d\\d):(\\d\\d):(\\d\\d)").matcher(log);
        return m != null && m.find() ? "RootGuard_test_" + m.group(3) + m.group(2) + m.group(1) + "_" + m.group(4) + m.group(5) + m.group(6) + ".txt" : null;
    }

    /** phiên bản module lúc chạy log */
    static String logModule(String log) {
        Matcher m = log == null ? null : Pattern.compile("(?m)^module: (v[0-9.]{1,12})").matcher(log);
        return m != null && m.find() ? m.group(1) : null;
    }

    static final class Parsed {
        final List<Sum> sums = new ArrayList<>();
        final Map<String, String> perf = new LinkedHashMap<>();
        String total, when;
        /** dòng lỗi để người không rành lệnh thấy ngay chỗ hỏng ([TRƯỢT]/[FAIL]/[LỌT]/[LEAK]), tối đa 6 */
        final List<String> fails = new ArrayList<>();
        int ok() { int n = 0; for (Sum s : sums) n += s.ok; return n; }
        int bad() { int n = 0; for (Sum s : sums) n += s.bad; return n; }
    }

    static Parsed parse(String log) {
        Parsed p = new Parsed();
        if (log == null) return p;
        boolean inSum = false, inApp = false;
        int aOk = 0, aBad = 0, aSkip = 0;
        for (String l : log.split("\n")) {
            l = l.trim();
            if (l.startsWith("== Root Guard selftest ")) {
                Matcher m = Pattern.compile("(\\d\\d/\\d\\d/\\d{4} \\d\\d:\\d\\d)").matcher(l);
                if (m.find()) p.when = m.group(1);
            }
            if (l.startsWith("### ")) { inSum = l.equals("### tóm tắt") || l.equals("### summary"); inApp = l.equals("### app"); continue; }
            // phần kiểm của app (AppCheck): đếm nhãn của cả hai ngôn ngữ
            if (inApp) {
                if (l.startsWith("[ĐẠT]") || l.startsWith("[PASS]")) aOk++;
                else if (l.startsWith("[TRƯỢT]") || l.startsWith("[FAIL]")) aBad++;
                else if (l.startsWith("[BỎ QUA]") || l.startsWith("[SKIP]")) aSkip++;
            }
            if (!inSum && p.fails.size() < 6 && l.matches("^\\[(TRƯỢT|FAIL|LỌT|LEAK)\\].*")) p.fails.add(l.length() > 140 ? l.substring(0, 140) + "…" : l);
            if (!inSum) continue;
            Matcher m = SUM.matcher(l);
            if (m.matches()) {
                p.sums.add(new Sum(m.group(1), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)),
                        Integer.parseInt(m.group(4)), Integer.parseInt(m.group(5)), m.group(6)));
            } else if (l.startsWith("perf ")) {
                for (String kv : l.substring(5).split(" ")) {
                    int i = kv.indexOf('=');
                    if (i <= 0) continue;
                    String k = kv.substring(0, i), v = kv.substring(i + 1);
                    for (String ok : PERF_KEYS) if (ok.equals(k) && VAL.matcher(v).matches()) p.perf.put(k, v);
                }
            } else if (l.startsWith("total t=") && l.substring(8).matches("[0-9.]{1,10}s")) p.total = l.substring(8);
        }
        if (aOk + aBad + aSkip > 0) p.sums.add(new Sum("app", Math.min(aOk, 9999), Math.min(aBad, 9999), Math.min(aSkip, 9999), 0, "-"));
        return p;
    }

    // ---------------- đọc kết quả rguard check (vi hoặc en) ----------------
    /** dòng đầu "== [giờ] Root Guard: N nguy hiểm, M chú ý ==" / "... N danger, M warning ==" */
    private static final Pattern COUNTS = Pattern.compile("Root Guard: (\\d{1,5}) [^,\\n]{1,20}, (\\d{1,5}) ");

    /** {nguy hiểm, chú ý} hoặc null nếu tệp rỗng/hỏng */
    static int[] counts(String status) {
        if (status == null) return null;
        Matcher m = COUNTS.matcher(status);
        return m.find() ? new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))} : null;
    }

    /** mọi dòng cảnh báo của báo cáo, NGUY HIỂM trước CHÚ Ý */
    static java.util.List<String> alerts(String status) {
        java.util.List<String> d = new java.util.ArrayList<>(), w = new java.util.ArrayList<>();
        if (status != null) for (String l : status.split("\n")) { int v = level(l); if (v == 2) d.add(l); else if (v == 1) w.add(l); }
        d.addAll(w);
        return d;
    }

    /** 2 nguy hiểm, 1 chú ý, 0 khác, theo nhãn đầu dòng của cả hai ngôn ngữ */
    static int level(String line) {
        if (line == null) return 0;
        if (line.startsWith("[NGUY HIỂM]") || line.startsWith("[DANGER]")) return 2;
        if (line.startsWith("[CHÚ Ý]") || line.startsWith("[WARN]")) return 1;
        return 0;
    }

    // ---------------- lọc dữ liệu riêng tư ----------------
    private static final Pattern DROP_LINE = Pattern.compile(
            "(?i).*(\\b(serial(no)?|imei|meid|iccid|imsi|android_id|ssaid|pin2?|totp|otp|superkey|secret|token|password|passwd|keybox|cookie|sha256|sha1|md5|hash)\\b|key=).*");
    private static final Pattern PKG = Pattern.compile("\\b[a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z][a-zA-Z0-9_$]*){2,}\\b");
    private static final String[] PKG_OK = {"io.github.kduyxqlc.rootguard", "com.termux.", "java.", "javax.", "android.",
            "com.android.internal.", "com.android.server.", "dalvik.", "libcore.", "sun.", "kotlin.", "androidx."};
    private static final Pattern PATH = Pattern.compile("(?:/sdcard|/storage|/mnt|/data)(?:/[^\\s'\"):,]*)?");
    private static final Pattern MAC = Pattern.compile("\\b(?:[0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}\\b");
    private static final Pattern IP6 = Pattern.compile(
            "\\b(?:[0-9A-Fa-f]{1,4}:){3,7}[0-9A-Fa-f]{1,4}\\b|\\b[0-9A-Fa-f]{1,4}(?::[0-9A-Fa-f]{1,4})*::(?:[0-9A-Fa-f]{1,4}(?::[0-9A-Fa-f]{1,4})*)?");
    private static final Pattern IP4 = Pattern.compile("\\b\\d{1,3}(?:\\.\\d{1,3}){3}\\b");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.-]+");
    private static final Pattern HEX = Pattern.compile("\\b(?:0x)?[0-9a-fA-F]{12,}\\b");
    private static final Pattern LONGNUM = Pattern.compile("\\b\\d{9,}\\b");
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9+/=_-]{24,}");

    /** Bỏ dòng nhạy cảm; thay tên gói app người dùng, đường dẫn, IP/MAC, email, mã băm/số dài. */
    static String redact(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder();
        for (String line : s.split("\n", -1)) {
            if (DROP_LINE.matcher(line).matches()) continue;
            String l = MAC.matcher(line).replaceAll("<mac>");
            l = EMAIL.matcher(l).replaceAll("<email>");
            l = PATH.matcher(l).replaceAll("<đường dẫn>");
            l = IP4.matcher(l).replaceAll("<ip>");
            l = IP6.matcher(l).replaceAll("<ip>");
            l = HEX.matcher(l).replaceAll("<mã>");
            l = LONGNUM.matcher(l).replaceAll("<số>");
            Matcher m = PKG.matcher(l);
            StringBuffer sb = new StringBuffer();
            while (m.find()) {
                String g = m.group();
                boolean ok = false;
                for (String pre : PKG_OK) if (g.startsWith(pre)) { ok = true; break; }
                m.appendReplacement(sb, Matcher.quoteReplacement(ok ? g : "<app>"));
            }
            m.appendTail(sb);
            l = TOKEN.matcher(sb.toString()).replaceAll("<ẩn>");
            if (out.length() > 0) out.append('\n');
            out.append(l);
        }
        return out.toString();
    }

    static String safeVer(String v) { return v != null && VER.matcher(v).matches() ? v : "?"; }

    /** tên máy: chỉ chữ/số/khoảng trắng/-_ , tối đa 30 ký tự */
    static String safeModel(String m) {
        if (m == null) return "?";
        String s = m.replaceAll("[^A-Za-z0-9 _-]", "").trim();
        if (s.length() > 30) s = s.substring(0, 30);
        return s.isEmpty() ? "?" : s;
    }

    static final class Info {
        String model, android, module, kpm, app, logName;
        int sdk;
        String startup;   // "proc_ms=.. create_ms=.." (số)
        String crash;     // nội dung crash.txt (sẽ lọc)
    }

    static String title(Info i, Parsed p) {
        String t = "[Báo lỗi] " + safeModel(i.model) + " · app " + safeVer(i.app);
        if (!p.sums.isEmpty()) t += " · " + p.bad() + " trượt";
        return t;
    }

    static String label(String n) {
        switch (n) {
            case "log_verify": return "log verify";
            case "check": return "rguard check";
            case "app": return "app (tự kiểm trong app)";
            default: return n.startsWith("test_") ? "test " + n.substring(5) : n;
        }
    }

    /** level: 0 đầy đủ, 1 bỏ chi tiết văng, 2 bỏ hiệu năng, 3 chỉ tổng */
    static String body(Info i, Parsed p, int level) {
        StringBuilder b = new StringBuilder();
        b.append("**Thiết bị:** ").append(safeModel(i.model)).append(" · Android ").append(safeVer(i.android))
                .append(" (SDK ").append(i.sdk).append(")\n");
        b.append("**Phiên bản:** module ").append(safeVer(i.module)).append(" · KPM ").append(safeVer(i.kpm))
                .append(" · app ").append(safeVer(i.app)).append("\n\n");
        if (p.sums.isEmpty()) {
            b.append("**Tự kiểm:** chưa có (chưa chạy Test toàn bộ).\n");
        } else {
            b.append("**Tự kiểm**").append(p.when != null ? " (" + p.when + ")" : "").append(": ")
                    .append(p.ok()).append(" đạt, ").append(p.bad()).append(" trượt")
                    .append(p.total != null ? ", " + p.total : "").append("\n");
            if (level < 3) for (Sum s : p.sums)
                b.append("- ").append(s.bad > 0 || s.code != 0 ? "❌ " : "✅ ").append(label(s.name)).append(": ")
                        .append(s.ok).append(" đạt, ").append(s.bad).append(" trượt")
                        .append(s.other > 0 ? ", " + s.other + " khác" : "")
                        .append(s.code != 0 ? ", mã " + s.code : "").append("-".equals(s.time) ? "" : " (" + s.time + ")").append("\n");
        }
        if (level < 2 && !p.perf.isEmpty()) {
            b.append("\n**Hiệu năng / ổn định:** ");
            boolean first = true;
            for (Map.Entry<String, String> e : p.perf.entrySet()) {
                if (!first) b.append(" · ");
                b.append(e.getKey()).append('=').append(e.getValue());
                first = false;
            }
            b.append('\n');
        }
        if (i.startup != null && i.startup.matches("[a-z_=0-9 ]{1,80}"))
            b.append("\n**App khởi động:** ").append(i.startup).append('\n');
        if (i.crash != null && !i.crash.trim().isEmpty()) {
            b.append("\n**App văng gần nhất:**");
            if (level < 1) {
                String c = redact(i.crash.trim());
                String[] ls = c.split("\n");
                StringBuilder cc = new StringBuilder();
                for (int k = 0; k < ls.length && k < 10; k++) cc.append(ls[k].length() > 160 ? ls[k].substring(0, 160) : ls[k]).append('\n');
                b.append("\n```\n").append(cc.toString().replace("```", "'''")).append("```\n");
            } else b.append(" có (xem tệp log)\n");
        }
        b.append("\n**Log đầy đủ:** vui lòng đính kèm tệp `")
                .append(i.logName != null && i.logName.matches("RootGuard_test_[0-9_]{1,20}\\.txt") ? i.logName : "RootGuard_test_<giờ>.txt")
                .append("` trong thư mục Download (kéo thả vào ô này) hoặc dán nội dung. Xem lại tệp trước khi đăng: "
                        + "có thể có tên app và đường dẫn trên máy bạn.\n");
        b.append("\n**Mô tả lỗi:** (bạn đang làm gì, lỗi hiện ra thế nào)\n");
        return b.toString();
    }

    static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    static String url(String title, String body) {
        return REPO + "?labels=bug&title=" + enc(title) + "&body=" + enc(body);
    }

    /** Thân issue lớn nhất mà URL vẫn < MAX_URL (giảm dần chi tiết; cùng lắm cắt bớt) */
    static String fitBody(Info i, Parsed p) {
        String t = title(i, p);
        for (int level = 0; level <= 3; level++) {
            String b = body(i, p, level);
            if (url(t, b).length() < MAX_URL) return b;
        }
        String b = body(i, p, 3);
        while (b.length() > 0 && url(t, b + "\n…").length() >= MAX_URL) b = b.substring(0, b.length() * 9 / 10);
        return b + "\n…";
    }
}
