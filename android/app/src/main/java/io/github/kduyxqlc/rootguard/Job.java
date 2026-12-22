package io.github.kduyxqlc.rootguard;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Một lệnh rguard chạy ngay tại trang (module v2.38: rguard job). Thuần Java: đọc từng dòng, giữ tiến độ, log ngắn, kết quả.
 * Dòng máy: @S đã chạy · @P xong tổng nhãn · @L bước|bước · @B việc đang bận · @C lệnh (khi nối lại) · @E mã thoát.
 */
final class Job {
    enum State { RUN, OK, FAIL, STOPPED, NOROOT, BUSY }

    static final int MAX_LINES = 400;
    /** dòng dành cho máy trong đầu ra rguard (AV_SCAN 47 0 0, UPDATE_DONE …): không hiện ở log ngắn */
    private static final Pattern MACHINE = Pattern.compile("^[A-Z]{2,}(_[A-Z]+)+( .*)?$");
    /** lệnh con không hỏi phím: chạy được tại trang. Còn lại (đặt PIN, run, modinstall, test sugate…) mở terminal. */
    private static final Pattern FITS = Pattern.compile("^rguard (check|baseline( -y)?|test (redteam|chucnang( -v)?|kpm|protect|su|canhbao|fw)"
            + "|av( .*)?|rules update|update( (install|on|off|reboot))?|selftest|kernel( xuat)?|status|approve .*|log verify|alerts .*|passive .*|privacy .*"
            + "|strict (on|off)|sugate (mode (pin|pin\\+totp)|off)|kpm (park|restore|why)|splash (tao|restore)|bl (on|off)|pkg .*|scan .*|app (stop|disable|enable|uninstall|quarantine|unquarantine) .*)$");
    static final Pattern HIT = Pattern.compile("^\\[(NGUY HIỂM|DANGER|CHÚ Ý|WARN)\\] (.+?)(?: \\((?:nghi vấn|suspicious)\\))?: (.*)$");

    final String cmd;      // "rguard av scan …"
    final String slot;     // thẻ hiện việc này: dev, av, mod, upd, diag, misc
    State state = State.RUN;
    boolean started;
    int done = -1, total, rc = -1;
    String label = "", busyWith;
    List<String> plan = new ArrayList<>();
    final List<String> lines = new ArrayList<>();
    long t0, t1;
    boolean detail, stopping;
    boolean inTerm;        // terminal của app đang hiện cùng đầu ra này

    Job(String cmd, long now) { this.cmd = cmd; this.slot = slotOf(cmd); t0 = now; }

    /** lệnh chạy được tại trang: một lệnh duy nhất, không ghép (dấu ; & | ngoài nháy đơn) */
    static boolean fits(String cmd) {
        if (cmd == null || !FITS.matcher(cmd).matches()) return false;
        boolean q = false;
        for (int i = 0; i < cmd.length(); i++) {
            char c = cmd.charAt(i);
            if (c == '\\' && !q) { i++; continue; }
            if (c == '\'') q = !q;
            else if (!q && ";&|<>$`()\n\"".indexOf(c) >= 0) return false;
        }
        return !q;
    }

    static String slotOf(String c) {
        if (c.matches("rguard (check|baseline.*|test redteam)")) return "dev";
        if (c.startsWith("rguard av")) return "av";
        if (c.matches("rguard (rules|scan|status|approve)( .*)?")) return "mod";
        if (c.matches("rguard update( install| reboot)?")) return "upd";
        if (c.startsWith("rguard kernel")) return "kpm";      // hiện ngay trong thẻ RootGuardK, nơi có nút
        if (c.matches("rguard (selftest|test .*)")) return "diag";
        return "misc";
    }

    boolean running() { return state == State.RUN; }

    void feed(String l) {
        if (l.startsWith("@")) {
            if (l.equals("@S")) { started = true; return; }
            if (l.startsWith("@P ")) {
                String[] f = l.split(" ", 4);
                if (f.length < 3) return;
                try { done = Integer.parseInt(f[1]); total = Integer.parseInt(f[2]); } catch (NumberFormatException e) { done = -1; total = 0; }
                if (total <= 0 || done < 0 || done > total) { done = -1; total = 0; }
                label = f.length > 3 ? f[3] : "";
                return;
            }
            if (l.startsWith("@L ")) { plan = Arrays.asList(l.substring(3).split("\\|")); return; }
            if (l.startsWith("@B")) { state = State.BUSY; busyWith = l.length() > 3 ? "rguard " + l.substring(3) : "rguard"; return; }
            if (l.matches("@E [0-9]{1,3}")) { rc = Integer.parseInt(l.substring(3)); return; }
            if (l.startsWith("@C ")) return;
        }
        lines.add(l);
        if (lines.size() > MAX_LINES) lines.remove(0);
    }

    /** đầu ra đã hết: chốt trạng thái */
    void end(long now) {
        t1 = now;
        if (state == State.BUSY) return;
        if (!started) state = State.NOROOT;
        else if (stopping) state = State.STOPPED;
        else state = rc == 0 ? State.OK : State.FAIL;
    }

    /** -1 = chưa đo được */
    int percent() { return total > 0 ? Math.min(100, done * 100 / total) : -1; }

    /** giây còn lại ước theo tốc độ tới giờ; -1 nếu chưa đủ dữ liệu */
    long secondsLeft(long now) {
        long el = (now - t0) / 1000;
        if (total <= 0 || done <= 0 || el < 8 || done * 20 < total) return -1;
        return el * (total - done) / done;
    }

    static boolean machine(String l) { return MACHINE.matcher(l).matches(); }

    /** n dòng cuối cho người đọc */
    List<String> tail(int n) {
        List<String> r = new ArrayList<>();
        for (int i = lines.size() - 1; i >= 0 && r.size() < n; i--) {
            String l = lines.get(i);
            if (!l.trim().isEmpty() && !machine(l)) r.add(0, l.trim());
        }
        return r;
    }

    String find(String prefix) {
        for (int i = lines.size() - 1; i >= 0; i--) if (lines.get(i).startsWith(prefix)) return lines.get(i);
        return null;
    }

    /** {số mục, nguy hiểm, nghi vấn} của lượt quét virus, hoặc null */
    int[] avResult() {
        String l = find("AV_SCAN ");
        Matcher m = l == null ? null : Pattern.compile("AV_SCAN (\\d{1,6}) (\\d{1,6}) (\\d{1,6})").matcher(l);
        return m != null && m.matches() ? new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3))} : null;
    }

    /** mục bị báo của lượt quét: {mức 2|1, tên, lý do} */
    List<String[]> hits() {
        List<String[]> r = new ArrayList<>();
        for (String l : lines) {
            Matcher m = HIT.matcher(l);
            if (m.matches()) r.add(new String[]{String.valueOf(Report.level(l)), m.group(2), m.group(3)});
        }
        r.sort((a, b) -> b[0].compareTo(a[0]));
        return r;
    }

    /** mức của lượt soát / quét một tệp: 0 sạch, 1 cần xem, 2 nguy hiểm; -1 = không đọc được kết quả (không coi là sạch) */
    int scanLevel() {
        if (cmd.startsWith("rguard av scan")) {
            // đang bám theo lượt quét khác thì tệp này CHƯA được quét
            for (String l : lines) if (l.contains("CHƯA được quét") || l.startsWith("A scan is already running")) return -1;
            int[] r = avResult();
            return r == null || r[0] == 0 ? -1 : r[1] > 0 ? 2 : r[2] > 0 ? 1 : 0;
        }
        for (int i = lines.size() - 1; i >= 0; i--) {
            String l = lines.get(i);
            if (!l.startsWith("Kết luận: ") && !l.startsWith("Verdict: ")) continue;
            String v = l.substring(l.indexOf(' ', 4) + 1);
            if (v.contains("NGUY HIỂM") || v.contains("DANGER")) return 2;
            if (v.contains("CẦN XEM KỸ") || v.contains("REVIEW")) return 1;
            if (v.matches(".*(Ít rủi ro|Sạch|Low risk|Clean).*")) return 0;
            return -1;
        }
        return -1;
    }

    /** một dòng lý do nặng nhất, bỏ nhãn */
    String scanWhy() {
        String best = "";
        int lv = 0;
        for (String l : lines) {
            String t = l.trim();
            int k = Report.level(t);
            if (k > lv) { lv = k; best = t.substring(t.indexOf(']') + 1).trim(); }
        }
        return best.length() > 160 ? best.substring(0, 160) + "…" : best;
    }

    /** {đạt, trượt} của bài diễn tập */
    int[] testResult() {
        int ok = 0, bad = 0;
        for (String l : lines) {
            if (l.matches("^ *\\[(ĐẠT|PASS|CHẶN|BLOCKED|BẮT ĐƯỢC|CAUGHT|ĐÚNG|CORRECT)\\].*")) ok++;
            else if (l.matches("^ *\\[(TRƯỢT|FAIL|LỌT|LEAK|SAI|WRONG|SÓT|MISSED)\\].*")) bad++;
        }
        return new int[]{ok, bad};
    }
}
