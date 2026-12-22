package io.github.kduyxqlc.rootguard;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Nhân của máy đã được thử với RootGuardK chưa (thuần Java, kiểm bằng JVM). Mức phải khớp kn_level trong bin/rg:
 * TESTED: đã thử trên máy thật (4.19). EMULATED: mới đạt trong máy ảo (nhân Google hoặc nhân của vài máy). NO_LOCK: đời nhân chưa đo bố cục, tự tắt khoá tệp.
 */
final class KernelInfo {
    private KernelInfo() {}

    static final int TESTED = 0, UNTESTED = 1, NO_LOCK = 2, EMULATED = 3;

    /** "5.10.198-android12-9-g…" -> "5.10.198"; lạ -> "?" (phần sau có thể chứa tên người dựng, không đăng) */
    static String shortVer(String osVersion) {
        Matcher m = osVersion == null ? null : Pattern.compile("^(\\d{1,2}\\.\\d{1,3}(?:\\.\\d{1,4})?)").matcher(osVersion);
        return m != null && m.find() ? m.group(1) : "?";
    }

    static int level(String osVersion) {
        String[] p = shortVer(osVersion).split("\\.");
        if (p.length < 2) return UNTESTED;
        int a = Integer.parseInt(p[0]), b = Integer.parseInt(p[1]);
        if (a == 4 && b == 19) return TESTED;
        if (a == 4 && b == 14 || a == 5 && (b == 4 || b == 10 || b == 15) || a == 6 && (b == 1 || b == 6 || b == 12)) return EMULATED;
        return a > 6 || a == 6 && b >= 5 ? NO_LOCK : UNTESTED;
    }

    static String title(Report.Info i, String kernel) {
        return "[Hỗ trợ máy] " + Report.safeModel(i.model) + " · nhân " + shortVer(kernel);
    }

    /** kết quả "rguard test kpm" và đoạn sập nhân do rguard gửi: chỉ giữ dòng đúng khuôn, phần còn lại bỏ (nội dung sẽ đăng công khai) */
    static String results(String test, String crash) {
        StringBuilder o = new StringBuilder();
        int n = 0;
        StringBuilder pass = new StringBuilder();   // bài đạt gom vào một dòng: chừa chỗ trong link cho phần chẩn đoán
        for (String l : (test == null ? "" : test).split("\n"))
            if (n < 24 && l.length() <= 160 && l.matches("RootGuardK [0-9.]+ · [0-9.]+ · [0-9/]+ [0-9:]+( · maint)?|\\[(ĐẠT|TRƯỢT|\\?|PASS|FAIL)\\] [0-9]{1,2}(-[0-9]{1,2})?\\. [^`<>@]*")) {
                n++;
                Matcher ps = PASS.matcher(l);
                if (ps.find()) pass.append(pass.length() > 0 ? ", " : "").append(ps.group(1)); else o.append(l).append('\n');
            }
        if (pass.length() > 0) o.append("Đạt: ").append(pass).append('\n');
        StringBuilder c = new StringBuilder();
        n = 0;
        for (String l : (crash == null ? "" : crash).split("\n"))
            if (n < 40 && l.length() <= 160 && l.matches("[ A-Za-z0-9_.$+/:#,()\\[\\]=*-]+")) { c.append(l).append('\n'); n++; }
        return (o.length() > 0 ? "\n**Kết quả thử:**\n```\n" + o + "```\n" : "") + (c.length() > 0 ? "\n**Lần sập gần nhất của nhân:**\n```\n" + c + "```\n" : "");
    }

    private static String hw(String v) {
        String s = v == null ? "" : v.replaceAll("eng\\.[A-Za-z0-9_-]*", "eng").replaceAll("[^A-Za-z0-9 ._()+-]", "").trim();
        return s.length() > 60 ? s.substring(0, 60) : s;
    }

    /** mã máy, chip, bản ROM: đủ để tìm đúng boot.img gốc. Không có số máy; tên người dựng ROM (eng.<tên>) bị bỏ */
    static String hardware(String device, String chip, String rom, String patch) {
        return "**Mã máy:** " + hw(device) + " · chip " + hw(chip) + "\n**Bản ROM:** " + hw(rom) + " · vá " + hw(patch) + "\n";
    }

    private static final Pattern PASS = Pattern.compile("^\\[(?:ĐẠT|PASS)\\] ([0-9]{1,2}(?:-[0-9]{1,2})?)\\.");
    /** dòng chi tiết cho người sửa lỗi (rg kn_diag) */
    private static final String DIAG = "· [\\p{L}0-9_=/ .,:()·?-]{1,200}";

    /** kết quả "rguard kernel": chỉ dòng đúng khuôn */
    static String checkup(String t) {
        StringBuilder o = new StringBuilder();
        int n = 0;
        for (String l : (t == null ? "" : t).split("\n"))
            if (n < 16 && l.length() <= 300 && l.matches("(\\[(THIẾU|CHÚ Ý|MISSING|WARN)\\] |== (Kết luận|Verdict): )[^`<>@]*")) { o.append(l.length() > 170 ? l.substring(0, 170) + "…" : l).append('\n'); n++; }
        n = 0;
        for (String l : (t == null ? "" : t).split("\n")) if (n < 14 && l.matches(DIAG)) { o.append(l).append('\n'); n++; }
        return o.length() == 0 ? "" : "\n**Khám nhân:**\n```\n" + o + "```\n";
    }

    private static final Pattern KFILE = Pattern.compile("(?:KERNEL_OUT )?(RootGuard_kernel_[A-Za-z0-9_.-]{1,60}\\.gz) ([0-9]{1,4}) ([0-9a-f]{64})");

    /** tên tệp nhân gốc vừa xuất (rguard kernel xuat); lạ thì null */
    static String fileName(String l) {
        Matcher m = l == null ? null : KFILE.matcher(l.trim());
        return m != null && m.matches() ? m.group(1) : null;
    }

    /** phần cuối bài: nhắc đính kèm tệp, có mã để đối chiếu */
    static String attach(String l) {
        Matcher m = l == null ? null : KFILE.matcher(l.trim());
        if (m == null || !m.matches()) return "\n**Nhân gốc của máy:** (chưa có. App › Cài đặt › RootGuardK › Lấy nhân gốc, rồi đính kèm vào đây)\n";
        return "\n**Nhân gốc của máy:** `" + m.group(1) + "` (" + m.group(2) + " MB, đã gỡ APatch)\nSHA256 `" + m.group(3) + "`\n"
                + "👉 Đính kèm tệp trong Download/RootGuard_kernel vào ngay dưới dòng này rồi mới gửi:\n\n";
    }

    /** "root APatch 11307 · KernelPatch 0.14.0" do rguard ghi */
    static String root(String t) {
        for (String l : (t == null ? "" : t).split("\n")) if (l.matches("root [\\p{L}0-9 .·()_+-]{3,200}")) return l.substring(5).trim();
        return "";
    }

    /** vừa một đường link GitHub: quá dài thì bỏ dòng đạt trước, rồi mới cắt */
    /** kết quả thử của bản RootGuardK khác bản đang chạy thì không gửi: người đọc tưởng bản mới hỏng (đã gặp ở issue #130) */
    static boolean sameKpm(String test, String kpm) {
        if (test == null || kpm == null || !kpm.matches("[0-9]+(\\.[0-9]+)+")) return true;
        return test.startsWith("RootGuardK " + kpm + " ") || !test.startsWith("RootGuardK ");
    }

    static String fit(String title, String b) {
        if (Report.url(title, b).length() < Report.MAX_URL) return b;
        b = b.replaceAll("(?m)^\\[(ĐẠT|PASS)\\] .*\n", "");
        while (b.length() > 0 && Report.url(title, b + "\n…").length() >= Report.MAX_URL) b = b.substring(0, b.length() * 9 / 10);
        return b;
    }

    static String body(Report.Info i, String kernel, String brand) { return body(i, kernel, brand, null, null); }

    static String body(Report.Info i, String kernel, String brand, String test, String crash) { return body(i, kernel, brand, test, crash, "", null); }

    static String body(Report.Info i, String kernel, String brand, String test, String crash, String hw, String check) {
        String rs = results(sameKpm(test, i.kpm) ? test : null, crash), rt = root(check);
        return "**Máy:** " + Report.safeModel(brand) + " " + Report.safeModel(i.model) + " · Android " + Report.safeVer(i.android) + " (SDK " + i.sdk + ")\n"
                + "**Nhân:** " + shortVer(kernel) + (kernel != null && kernel.matches(".*android1[2-9]-.*") ? " (GKI)" : "") + "\n" + hw
                + "**Phiên bản:** module " + Report.safeVer(i.module) + " · KPM " + Report.safeVer(i.kpm) + " · app " + Report.safeVer(i.app) + "\n\n"
                + "**Trình root và phiên bản:** " + (rt.isEmpty() ? "(vd APatch 11307, KernelPatch 0.14.0)" : rt) + "\n"
                + "**Hệ điều hành của hãng:** (vd HyperOS 2, One UI 7)\n" + checkup(check)
                + (rs.isEmpty() ? "**Đã Load thử RootGuardK chưa, kết quả:** (chạy `rguard test kpm` rồi dán vào đây; máy treo thì ghi rõ)\n" : rs + "\n**Có gì bất thường không:** (treo, nóng, app hãng lỗi…)\n");
    }
}
