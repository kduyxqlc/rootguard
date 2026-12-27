package io.github.kduyxqlc.rootguard;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalSession;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Mọi phiên terminal của app. Sống theo tiến trình, không theo màn hình: rời app, xoay máy hay cổng root đóng thì lệnh đang chạy vẫn chạy tiếp.
 * Cổng đóng: phiên root bị KHOÁ trên màn hình (không xem, không gõ được) tới khi mở lại bằng PIN, chứ không bị giết. Chỉ gọi từ luồng chính.
 */
final class Sessions implements TermClient.Host {
    interface Ui { void changed(); void output(Sess s); }

    static final Sessions I = new Sessions();
    static final int MAX = 12;
    static final long DONE_MS = 15000;       // việc dài hơn mức này mới báo khi xong
    static final long WARN_MS = 5 * 60000L;  // báo trước khi cổng đóng

    final List<Sess> all = new ArrayList<>();
    Sess cur;
    Ui ui;                 // màn hình đang mở (null = app ở nền)
    boolean visible;       // app đang hiện (màn hình nào cũng được)
    boolean term;          // trang Terminal đang hiện
    boolean away;          // đã rời app (từ onPause tới onResume)
    /** null = chưa biết; false = cổng đóng (phiên root phải khoá) */
    Boolean rootNow;
    String gate = "", rg;  // trạng thái Root Guard trả lời
    long until;            // cổng mở tới (ms), 0 = không rõ
    private int next = 1;
    /** số phiên liền nhau vừa mở đã chết: 1 = lần sau dùng shell có sẵn của máy, từ 3 = thôi tự mở (kẻo mở mãi không dừng) */
    int fails;
    /** loại phiên nào vừa chết ngay: shell thường hỏng thì không vì thế mà bỏ môi trường của shell root, và ngược lại */
    private boolean hongRoot, hongThuong;
    private Context app;
    private TermClient bg;
    private final Handler h = new Handler(Looper.getMainLooper());

    private Sessions() {}

    void init(Context c) { if (app == null) { app = c.getApplicationContext(); bg = new TermClient(app, this, 12); } }

    boolean anyBusy() { for (Sess s : all) if (s.busy) return true; return false; }
    boolean anyRoot() { for (Sess s : all) if (s.root) return true; return false; }
    boolean locked(Sess s) { return s != null && s.root && Boolean.FALSE.equals(rootNow); }

    Sess open(Context c) {
        if (all.size() >= MAX) return null;
        // bộ công cụ đi kèm (bash, nano, curl…): symlink files/bin -> nativeLibraryDir, giải nén terminfo… lần đầu
        Tools.setup(c);
        Tools.dotfiles(c);
        String home = c.getFilesDir().getAbsolutePath();
        // Shell thường (không root, dùng thư mục app được): tệp rc viết lại mỗi phiên, nạp ~/.bashrc rồi thêm hàm rguard báo cần mở cổng
        File rc = new File(c.getFilesDir(), ".rg_norootrc");
        Tools.writeNoRootRc(rc, c.getString(R.string.t_rguard_hint), Tools.motd("en".equals(Lang.current(c)), BuildConfigInfo.version(c), RgFiles.kv(c, "gate.txt").get("rg")));
        String bash = Tools.hasBash(c) ? new File(Tools.bin(c), "bash").getAbsolutePath() : null;
        if (fails == 0) hongRoot = hongThuong = false;
        if (hongThuong) bash = null;
        String shell = bash != null ? Fs.sq(bash) + " --rcfile " + Fs.sq(rc.getPath()) + " -i" : "/system/bin/sh -i";
        // Shell root KHÔNG dùng gì trong thư mục app (PATH files/bin, HOME, .bashrc: app ghi được, mã độc cùng uid có thể cài sẵn). rguard (tệp của root)
        // dựng môi trường sạch từ nativeLibraryDir + base.apk, xem cmd_term. Module trước 2.20 hay không có module: shell root tối giản.
        String clean = "/system/bin/env -i PATH=/data/adb/ap/bin:/data/adb/ksu/bin:/system/bin:/system/xbin:/vendor/bin TERM=xterm-256color LANG=C.UTF-8";
        String lib = Fs.sq(c.getApplicationInfo().nativeLibraryDir), mod = "/data/adb/modules/root_guard/bin/rg";
        String in = (hongRoot ? "" : "grep -q '^cmd_term()' " + mod + " 2>/dev/null && exec " + clean + " /system/bin/sh " + mod + " term " + lib + "; ")
                + "exec " + clean + " HOME=/ /system/bin/sh -i";
        // --no-pty: su của APatch mặc định đẻ thêm một "apd" đứng giữa để bơm chữ, RootGuardK coi mọi thứ dưới apd là script module nên không cho đổi gì
        // lúc bảo trì. Bản su không có lựa chọn này thì dùng như cũ.
        String script = "";
        for (String su : new String[]{"/system/bin/su --no-pty", "/system/bin/su"})
            script += "if " + clean + " " + su + " -c '[ \"$(/system/bin/id -u)\" = 0 ]' </dev/null >/dev/null 2>&1; then printf '\\033]0;rgroot\\007'; exec " + clean + " " + su + " -c " + Fs.sq(in) + "; fi\n";
        // ẩn lời chào thì vẫn nói rõ vì sao chưa có root
        script += "if [ -n \"$RG_NOMOTD\" ] || [ -e \"$HOME/.hushlogin\" ]; then\necho " + Fs.sq(c.getString(R.string.term_noroot1)) + "\necho " + Fs.sq(c.getString(R.string.term_noroot2)) + "\nfi\n"
                + "export ENV=" + Fs.sq(rc.getPath()) + "\nexec " + shell;   // mksh đọc ENV; bash dùng --rcfile
        List<String> env = new ArrayList<>(java.util.Arrays.asList("TERM=xterm-256color", "TMPDIR=" + c.getCacheDir().getAbsolutePath(),
                "LANG=C.UTF-8", "ANDROID_DATA=/data", "ANDROID_ROOT=/system"));
        env.addAll(Tools.env(c));
        TerminalSession t = new TerminalSession("/system/bin/sh", home, new String[]{"sh", "-c", script}, env.toArray(new String[0]), 10000, bg);
        Sess s = new Sess(t, next, String.valueOf(next));
        s.sauCong = Boolean.TRUE.equals(rootNow);
        next++;
        all.add(s);
        cur = s;
        changed();
        return s;
    }

    Sess find(TerminalSession t) { for (Sess s : all) if (s.term == t) return s; return null; }

    /** Shell root chạy bằng uid 0, app không giết bằng tín hiệu được: gửi Ctrl+C và exit cho shell tự thoát rồi mới đóng pty (pty đóng = SIGHUP). */
    void close(Sess s) {
        if (!all.remove(s)) return;
        if (cur == s) cur = all.isEmpty() ? null : all.get(all.size() - 1);
        s.term.updateTerminalSessionClient(bg);
        if (TermClient.killable(s.term.getPid()) && s.term.isRunning()) {
            byte[] b = "\u0003\u0003\r exit\r exit\r".getBytes(StandardCharsets.UTF_8);
            try { s.term.write(b, 0, b.length); } catch (Exception ignored) { }
            final int pid = s.term.getPid();
            h.postDelayed(() -> { if (TermClient.killable(s.term.getPid())) s.term.finishIfRunning(); }, 400);
            // Lệnh còn chạy ngầm sau khi đóng phiên thường vẫn mang uid của app, tức có root ngay lúc cổng mở: dừng hết những gì phiên này để lại
            if (!s.root) {
                h.postDelayed(() -> don(pid, 1), 500);
                h.postDelayed(() -> don(pid, 9), 1500);
            }
        }
        changed();
    }

    /** gửi tín hiệu cho mọi tiến trình còn lại của phiên (session id = pid của shell). Không bao giờ đụng chính app hay nhóm của app. */
    static void don(int phien, int tin) {
        if (!TermClient.killable(phien) || phien == android.os.Process.myPid()) return;
        String[] l = new File("/proc").list();
        if (l != null) for (String p : l) {
            if (!p.matches("[1-9][0-9]{0,8}")) continue;
            int n = Integer.parseInt(p);
            if (n <= 1 || n == android.os.Process.myPid() || phienCua(CrashLog.read(new File("/proc/" + p + "/stat"))) != phien) continue;
            try { android.os.Process.sendSignal(n, tin); } catch (Exception ignored) { }
        }
    }
    /** session id trong /proc/pid/stat (trường thứ 6; tên lệnh có thể chứa dấu cách và ngoặc nên đếm từ dấu ngoặc đóng cuối cùng); -1 = không đọc được */
    static int phienCua(String stat) {
        int i = stat == null ? -1 : stat.lastIndexOf(')');
        if (i < 0) return -1;
        String[] f = stat.substring(i + 1).trim().split(" +");
        try { return f.length > 3 ? Integer.parseInt(f[3]) : -1; } catch (NumberFormatException e) { return -1; }
    }

    /**
     * Gõ một lệnh (enter) hoặc dán chữ vào chỗ con trỏ. Lệnh vào phiên đang rảnh, không có thì mở phiên mới, và chờ tới khi shell in dấu nhắc.
     * Trả null = đã nhận, hoặc câu báo vì sao không.
     */
    String run(Context c, String cmd, boolean enter) {
        // tên tệp có ký tự điều khiển (Ctrl+C, Enter giấu trong tên) sẽ thành phím bấm trong terminal root: không gõ
        if (Fs.hasControl(cmd)) return c.getString(R.string.term_bad_name);
        Sess s = cur;
        // phiên đang chạy lệnh (có thể đang chờ gõ y/n): gõ chồng vào là hỏng cả hai. Phiên thường mà giờ đã có root: mở phiên root.
        if (s == null || locked(s) || enter && (s.busy || s.ready && !atPrompt(s) || s.ready && !s.root && Boolean.TRUE.equals(rootNow))) s = open(c);
        if (s == null) return c.getString(R.string.t_max, MAX);
        cur = s;
        s.cho++;
        pend(s, cmd, enter, 0);
        changed();
        return null;
    }
    /** chờ dấu nhắc rồi mới gửi. Sau 15 giây shell vẫn không có dấu nhắc quen thuộc thì gửi luôn; phiên bị khoá hay đã đóng thì bỏ */
    private void pend(Sess s, String text, boolean enter, int n) {
        TerminalEmulator e = s.term.getEmulator();
        boolean drop = !all.contains(s) || locked(s) || n > 240;
        if (!drop && (e == null || !atPrompt(s) && n < 60)) { h.postDelayed(() -> pend(s, text, enter, n + 1), 250); return; }
        s.cho--;
        if (!drop) {
            if (!enter) e.paste(text);
            else {
                byte[] b = ("\u0015" + text + "\r").getBytes(StandardCharsets.UTF_8);   // Ctrl+U: bỏ chữ đang gõ dở trước lệnh
                s.term.write(b, 0, b.length);
            }
        }
        changed();
    }

    // ---- việc chạy tại trang (JobRunner) và terminal hiện cùng một đầu ra ----
    private final Runnable mirrorTry = this::mirror;

    /**
     * Việc bấm từ trang cũng hiện trong Terminal: gõ "rguard job xem" (chỉ đọc tệp đầu ra của việc đang chạy). Chỉ khi phiên đang xem là root và ở dấu
     * nhắc trống, mỗi việc một lần, để không chen vào lệnh bạn đang gõ.
     */
    void mirror() {
        h.removeCallbacks(mirrorTry);
        Job j = JobRunner.job;
        Sess s = cur;
        if (app == null || s == null || j == null || !j.started || j.inTerm || !RgFiles.atLeast(app, 2, 42)) return;
        if (j.running()) h.postDelayed(mirrorTry, 1000);   // lúc này chưa chen vào được (đang có lệnh, chưa có root…): thử lại tới khi việc xong
        // việc vừa xong mà Terminal chưa kịp hiện: mở Terminal ra vẫn thấy đầu ra của nó
        else if (!term || !RgFiles.atLeast(app, 2, 43) || System.currentTimeMillis() - j.t1 > 600000L) return;
        if (!s.root || !s.ready || s.cho > 0 || locked(s) || !TermClient.looksLikePrompt(line(s))) return;
        j.inTerm = true;
        h.removeCallbacks(mirrorTry);
        byte[] b = " rguard job xem\r".getBytes(StandardCharsets.UTF_8);
        s.term.write(b, 0, b.length);
    }
    /** việc gõ trong terminal: trang nối vào xem cùng một đầu ra */
    @Override public void onJobTitle(TerminalSession t, String cmd) {
        Sess s = find(t);
        if (s != null && s.root && !locked(s) && !JobRunner.busy() && Job.fits(cmd)) JobRunner.reattach(cmd, true);
    }

    /** Terminal mở lúc cổng còn đóng rồi cổng được mở (ở app, nút APatch, dòng lệnh): shell vẫn không có root. Đang rảnh thì đổi sang phiên root. */
    private void rootAgain() {
        Sess s = cur;
        if (app == null || !Boolean.TRUE.equals(rootNow) || s == null || s.root || s.sauCong || !s.ready || s.cho > 0 || !TermClient.looksLikePrompt(line(s))) return;
        if (open(Lang.wrap(app)) != null && !s.dung) close(s);   // phiên đã dùng thì giữ lại, chỉ thêm phiên root bên cạnh
    }

    /** màn hình rời đi: phiên quay về máy khách nền (không giữ Activity cũ) */
    void detach(Ui u) { if (ui != u) return; ui = null; for (Sess s : all) s.term.updateTerminalSessionClient(bg); }

    static boolean atPrompt(Sess s) {
        TerminalEmulator e = s.term.getEmulator();
        if (e == null || e.isAlternateBufferActive()) return false;
        return TermClient.hasPrompt(line(s));
    }
    /** dòng đang có con trỏ */
    static String line(Sess s) {
        TerminalEmulator e = s.term.getEmulator();
        if (e == null || e.isAlternateBufferActive()) return "";
        try { return String.valueOf(e.getScreen().getSelectedText(0, e.getCursorRow(), e.mColumns, e.getCursorRow())); } catch (Exception x) { return ""; }
    }

    // ---- TermClient.Host ----
    private final java.util.HashMap<Integer, Runnable> settle = new java.util.HashMap<>();
    @Override public void onOutput(TerminalSession t) {
        Sess s = find(t);
        if (s == null) return;
        if (ui != null) ui.output(s);
        Runnable r = settle.get(s.id);
        if (r == null) { r = () -> { if (!s.root && line(s).trim().endsWith("#")) { s.root = true; changed(); } boolean p = atPrompt(s); if (p) ready(s); setBusy(s, !p); }; settle.put(s.id, r); }
        h.removeCallbacks(r);
        h.postDelayed(r, 700);   // chờ đầu ra lắng xuống rồi mới xem dòng con trỏ
    }
    @Override public void onPrompt(TerminalSession t, int code) { Sess s = find(t); if (s != null) { s.code = code; ready(s); setBusy(s, false); } }
    private void ready(Sess s) { if (s.ready) return; s.ready = true; h.postDelayed(mirrorTry, 300); }
    static final long MO_ROOT_MS = 20000;
    /**
     * Tiêu đề "rgroot" do kịch bản mở phiên in ra trước khi vào su. Bất cứ thứ gì hiện trong terminal cũng đặt được tiêu đề (cat một tệp lạ), nên chỉ tin
     * lúc phiên vừa mở, chưa có dấu nhắc, và không coi đó là bằng chứng cổng đang mở: nếu không, tệp độc làm lộ phiên root đang khoá. Hỏi su thật.
     */
    @Override public void onRootShell(TerminalSession t) {
        Sess s = find(t);
        if (s == null || s.root || s.ready || System.currentTimeMillis() - s.born > MO_ROOT_MS) return;
        s.root = true;
        if (!Boolean.TRUE.equals(rootNow)) new Thread(() -> { boolean r = Su.hasRoot(); h.post(() -> { rootNow = r; changed(); }); }, "rg-hoi").start();
        changed();
    }
    @Override public void onSessionEnded(TerminalSession t) {
        Sess s = find(t);
        if (s == null) return;
        if (System.currentTimeMillis() - s.born < 2500) { fails++; if (s.root) hongRoot = true; else hongThuong = true; } else fails = 0;
        setBusy(s, false);
        all.remove(s);
        settle.remove(s.id);
        if (cur == s) cur = all.isEmpty() ? null : all.get(all.size() - 1);
        changed();
    }

    private void setBusy(Sess s, boolean b) {
        if (s.busy == b || !all.contains(s)) return;
        s.busy = b;
        if (b && s.ready) s.dung = true;
        long now = System.currentTimeMillis();
        if (b) { s.busyAt = now; s.code = -1; }
        else if (!visible && now - s.busyAt >= DONE_MS && app != null) KeepService.done(Lang.wrap(app), s, now - s.busyAt);
        changed();
    }

    void changed() { if (ui != null) ui.changed(); if (!visible && app != null) KeepService.sync(app); }

    // ---- cổng root ----
    private final Runnable warn = () -> { if (app != null && !visible && anyRoot() && until > System.currentTimeMillis()) KeepService.closing(Lang.wrap(app)); changed(); };
    private final Runnable expire = () -> { lockIfExpired(); changed(); };

    /** quay lại app: đồng hồ hẹn giờ đứng yên lúc máy ngủ sâu, nên tự xem giờ thật trước khi hiện phiên root */
    void lockIfExpired() { if (until > 0 && System.currentTimeMillis() >= until && anyRoot()) rootNow = false; }

    void setGate(String g, long u, String rgv, Boolean root) {
        gate = g; until = u; rg = rgv;
        if (root != null) rootNow = root;
        h.removeCallbacks(warn);
        h.removeCallbacks(expire);
        long left = u - System.currentTimeMillis();
        if (left > 0) { h.postDelayed(expire, left + 1000); if (left > WARN_MS) h.postDelayed(warn, left - WARN_MS); }
        rootAgain();
        changed();
    }
}
