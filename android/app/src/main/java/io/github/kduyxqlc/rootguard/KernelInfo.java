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
        for (String l : (test == null ? "" : test).split("\n"))
            if (n < 24 && l.length() <= 160 && l.matches("RootGuardK [0-9.]+ · [0-9.]+ · [0-9/]+ [0-9:]+|\\[(ĐẠT|TRƯỢT|\\?|PASS|FAIL)\\] [0-9]{1,2}(-[0-9]{1,2})?\\. [^`<>@]*")) { o.append(l).append('\n'); n++; }
        StringBuilder c = new StringBuilder();
        n = 0;
        for (String l : (crash == null ? "" : crash).split("\n"))
            if (n < 40 && l.length() <= 160 && l.matches("[ A-Za-z0-9_.$+/:#,()\\[\\]=*-]+")) { c.append(l).append('\n'); n++; }
        return (o.length() > 0 ? "\n**Kết quả thử:**\n```\n" + o + "```\n" : "") + (c.length() > 0 ? "\n**Lần sập gần nhất của nhân:**\n```\n" + c + "```\n" : "");
    }

    static String body(Report.Info i, String kernel, String brand) { return body(i, kernel, brand, null, null); }

    static String body(Report.Info i, String kernel, String brand, String test, String crash) {
        String rs = results(test, crash);
        return "**Máy:** " + Report.safeModel(brand) + " " + Report.safeModel(i.model) + " · Android " + Report.safeVer(i.android) + " (SDK " + i.sdk + ")\n"
                + "**Nhân:** " + shortVer(kernel) + "\n"
                + "**Phiên bản:** module " + Report.safeVer(i.module) + " · KPM " + Report.safeVer(i.kpm) + " · app " + Report.safeVer(i.app) + "\n\n"
                + "**Trình root và phiên bản:** (vd APatch 11307, KernelPatch 0.14.0)\n"
                + "**Hệ điều hành của hãng:** (vd HyperOS 2, One UI 7)\n"
                + (rs.isEmpty() ? "**Đã Load thử RootGuardK chưa, kết quả:** (chạy `rguard test kpm` rồi dán vào đây; máy treo thì ghi rõ)\n" : rs + "\n**Có gì bất thường không:** (treo, nóng, app hãng lỗi…)\n");
    }
}
