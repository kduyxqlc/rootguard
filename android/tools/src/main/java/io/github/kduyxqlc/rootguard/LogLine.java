package io.github.kduyxqlc.rootguard;

/** Một dòng log (logcat -v threadtime hoặc dmesg). Thuần Java. */
final class LogLine {
    final String raw;
    final char level;      // V D I W E F
    final int pid;
    LogLine(String raw, char level, int pid) { this.raw = raw; this.level = level; this.pid = pid; }

    /** "12-23 06:28:01.123  1234  1250 E Tag: chữ" */
    static LogLine cat(String l) {
        String[] f = l.length() > 30 ? l.substring(0, Math.min(60, l.length())).trim().split("\\s+", 6) : new String[0];
        if (f.length >= 5 && f[2].matches("[0-9]+") && f[4].length() == 1 && "VDIWEF".indexOf(f[4].charAt(0)) >= 0) {
            try { return new LogLine(l, f[4].charAt(0), Integer.parseInt(f[2])); } catch (NumberFormatException ignored) { }
        }
        return new LogLine(l, 'I', -1);
    }
    /** dmesg: "<3>[  12.3] chữ" (mức 0-3 = lỗi, 4 = cảnh báo) hoặc không có mức */
    static LogLine kernel(String l) {
        char v = 'I';
        if (l.matches("<[0-9]{1,3}>.*")) {
            int n = Integer.parseInt(l.substring(1, l.indexOf('>'))) & 7;
            v = n <= 3 ? 'E' : n == 4 ? 'W' : 'I';
            l = l.substring(l.indexOf('>') + 1);
        } else if (l.matches("(?i).*\\b(panic|BUG:|Oops|Unable to handle|error|failed)\\b.*")) v = 'E';
        return new LogLine(l, v, -1);
    }
    static int rank(char c) { return "VDIWEF".indexOf(c); }

    private static final java.util.regex.Pattern SECRET = java.util.regex.Pattern.compile("(?i).*(superkey|super_key|skey=|totp_hex|/dev/\\.rgk_su_).*");
    /** dòng có thể chứa superkey / PIN: không bao giờ hiện, chép hay gửi */
    static boolean secret(String l) { return SECRET.matcher(l).matches(); }

    /** trước khi chép / gửi: che mật khẩu, mã, thư điện tử, số dài */
    static String clean(String l) {
        return l.replaceAll("(?i)\\b(password|passwd|pwd|token|secret|authorization|bearer|cookie|session_?id|api_?key|imei|imsi|iccid|phone)([\"']?\\s*[=: ]\\s*[\"']?)(?:(?:bearer|basic|digest)\\s+)?[^\\s\"',;&]+", "$1$2***")
                .replaceAll("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+\\.[A-Za-z.]{2,}", "***@***")
                .replaceAll("\\b[0-9]{14,20}\\b", "***");
    }
}
