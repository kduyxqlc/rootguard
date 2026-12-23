package io.github.kduyxqlc.rootguard;

/** Một dòng log (logcat -v threadtime hoặc dmesg). Thuần Java. */
final class LogLine {
    final String raw;
    final char level;      // V D I W E F
    final int pid, uid;    // -1 = không rõ
    LogLine(String raw, char level, int pid) { this(raw, level, pid, -1); }
    LogLine(String raw, char level, int pid, int uid) { this.raw = raw; this.level = level; this.pid = pid; this.uid = uid; }

    private static final java.util.regex.Pattern CAT = java.util.regex.Pattern.compile("^(\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d\\.\\d{3,9}) +(?:([A-Za-z0-9_]{1,16})[: ] *)?(\\d{1,9}) +\\d{1,9} ([VDIWEF]) ");
    /** "12-23 06:28:01.123 [uid] 1234  1250 E Tag: chữ". Cột uid (logcat -v uid) chỉ dùng để lọc theo app, bỏ khỏi dòng hiện ra */
    static LogLine cat(String l) {
        java.util.regex.Matcher m = CAT.matcher(l);
        if (!m.lookingAt()) return new LogLine(l, 'I', -1);
        String u = m.group(2), p = m.group(3);
        return new LogLine(u == null ? l : m.group(1) + " " + "     ".substring(Math.min(5, p.length())) + p + l.substring(m.end(3)),
                m.group(4).charAt(0), Integer.parseInt(p), u != null && u.matches("[0-9]{1,9}") ? Integer.parseInt(u) : -1);
    }
    /** dòng của app này: do chính app ghi (kể cả lần chạy trước đã văng, đổi PID), hoặc hệ thống nhắc tên gói (mở, đóng, treo, văng) */
    boolean of(String pkg, int appUid, java.util.Set<Integer> pids) {
        if (appUid >= 10000 && uid >= 0 && uid % 100000 == appUid % 100000 || pids.contains(pid)) return true;
        for (int i = raw.indexOf(pkg); i >= 0; i = raw.indexOf(pkg, i + 1)) {   // com.a không được khớp com.ab hay com.a.b
            int e = i + pkg.length();
            char c = e < raw.length() ? raw.charAt(e) : ' ', d = e + 1 < raw.length() ? raw.charAt(e + 1) : ' ', b = i > 0 ? raw.charAt(i - 1) : ' ';
            if (!Character.isLetterOrDigit(c) && c != '_' && !(c == '.' && Character.isLetterOrDigit(d)) && !Character.isLetterOrDigit(b) && b != '.' && b != '_') return true;
        }
        return false;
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

    private static final java.util.regex.Pattern HIDE = java.util.regex.Pattern.compile("(?i).*(superkey|super_key|skey=|totp_hex|/dev/\\.rgk_su_).*");
    /** dòng có thể chứa superkey / PIN: không bao giờ hiện, chép hay gửi */
    static boolean mustHide(String l) { return HIDE.matcher(l).matches(); }

    /** trước khi chép / gửi: che mật khẩu, mã, thư điện tử, số dài */
    static String clean(String l) {
        return l.replaceAll("(?i)\\b(password|passwd|pwd|token|secret|authorization|bearer|cookie|session_?id|api_?key|imei|imsi|iccid|phone)([\"']?\\s*[=: ]\\s*[\"']?)(?:(?:bearer|basic|digest)\\s+)?[^\\s\"',;&]+", "$1$2***")
                .replaceAll("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+\\.[A-Za-z.]{2,}", "***@***")
                .replaceAll("\\b[0-9]{14,20}\\b", "***");
    }
}
