package io.github.kduyxqlc.rootguard;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Nhân của máy đã được thử với RootGuardK chưa (thuần Java, kiểm bằng JVM). Mức phải khớp kn_level trong bin/rg:
 * TESTED chỉ dòng 4.19 (máy thử của dự án); từ 6.5 RootGuardK tự tắt phần khoá tệp.
 */
final class KernelInfo {
    private KernelInfo() {}

    static final int TESTED = 0, UNTESTED = 1, NO_LOCK = 2;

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
        return a > 6 || a == 6 && b >= 5 ? NO_LOCK : UNTESTED;
    }

    static String title(Report.Info i, String kernel) {
        return "[Hỗ trợ máy] " + Report.safeModel(i.model) + " · nhân " + shortVer(kernel);
    }

    static String body(Report.Info i, String kernel, String brand) {
        return "**Máy:** " + Report.safeModel(brand) + " " + Report.safeModel(i.model) + " · Android " + Report.safeVer(i.android) + " (SDK " + i.sdk + ")\n"
                + "**Nhân:** " + shortVer(kernel) + "\n"
                + "**Phiên bản:** module " + Report.safeVer(i.module) + " · KPM " + Report.safeVer(i.kpm) + " · app " + Report.safeVer(i.app) + "\n\n"
                + "**Trình root và phiên bản:** (vd APatch 11307, KernelPatch 0.14.0)\n"
                + "**Hệ điều hành của hãng:** (vd HyperOS 2, One UI 7)\n"
                + "**Đã Load thử RootGuardK chưa, kết quả:** (chạy `rguard test kpm` rồi dán vào đây; máy treo thì ghi rõ)\n";
    }
}
