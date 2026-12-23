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
 * Mọi phiên terminal của app Tools. Sống theo tiến trình, không theo màn hình: rời app, xoay máy hay cổng root đóng thì lệnh đang chạy vẫn chạy tiếp.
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
    boolean visible;
    boolean away;          // đã rời màn hình (từ onPause tới onResume)
    /** null = chưa biết; false = cổng đóng (phiên root phải khoá) */
    Boolean rootNow;
    String gate = "", rg;  // trạng thái Root Guard trả lời
    long until;            // cổng mở tới (ms), 0 = không rõ
    private int next = 1;
    /** số phiên liền nhau vừa mở đã chết: 1 = lần sau dùng shell có sẵn của máy, từ 3 = thôi tự mở (kẻo mở mãi không dừng) */
    int fails;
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
        Tools.setup(c);
        Tools.dotfiles(c);
        String home = c.getFilesDir().getAbsolutePath();
        File rc = new File(c.getFilesDir(), ".rg_norootrc");
        Tools.writeNoRootRc(rc, c.getString(R.string.t_rguard_hint), c.getString(R.string.t_motd, BuildConfigInfo.version(c)) + "\n\n");
        String bash = Tools.hasBash(c) ? new File(Tools.bin(c), "bash").getAbsolutePath() : null;
        if (fails > 0) bash = null;
        String shell = bash != null ? Fs.sq(bash) + " --rcfile " + Fs.sq(rc.getPath()) + " -i" : "/system/bin/sh -i";
        // shell root không dùng gì trong thư mục app: rguard dựng môi trường riêng từ APK (xem cmd_term). Máy không có module: shell root tối giản.
        String clean = "/system/bin/env -i PATH=/data/adb/ap/bin:/system/bin:/system/xbin:/vendor/bin TERM=xterm-256color LANG=C.UTF-8";
        String lib = Fs.sq(c.getApplicationInfo().nativeLibraryDir), mod = "/data/adb/modules/root_guard/bin/rg";
        String in = (fails > 0 ? "" : "grep -q '^TOOLS_PKG=' " + mod + " 2>/dev/null && exec " + clean + " /system/bin/sh " + mod + " term " + lib + "; ")
                + "exec " + clean + " HOME=/ /system/bin/sh -i";
        String script = "if " + clean + " /system/bin/su -c true </dev/null >/dev/null 2>&1; then printf '\\033]0;rgroot\\007'; exec " + clean + " /system/bin/su -c " + Fs.sq(in) + "; fi\n"
                + "export ENV=" + Fs.sq(rc.getPath()) + "\nexec " + shell;
        List<String> env = new ArrayList<>(java.util.Arrays.asList("TERM=xterm-256color", "TMPDIR=" + c.getCacheDir().getAbsolutePath(),
                "LANG=C.UTF-8", "ANDROID_DATA=/data", "ANDROID_ROOT=/system"));
        env.addAll(Tools.env(c));
        TerminalSession t = new TerminalSession("/system/bin/sh", home, new String[]{"sh", "-c", script}, env.toArray(new String[0]), 10000, bg);
        Sess s = new Sess(t, next, String.valueOf(next));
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
            h.postDelayed(() -> { if (TermClient.killable(s.term.getPid())) s.term.finishIfRunning(); }, 400);
        }
        changed();
    }

    /** gõ một lệnh vào phiên đang rảnh; không có thì mở phiên mới. Lệnh chờ tới khi shell in dấu nhắc. */
    void run(Context c, String cmd, boolean enter) {
        Sess s = cur;
        if (s == null || locked(s) || enter && s.busy) s = open(c);
        if (s == null) return;
        cur = s;
        pend(s, cmd + (enter ? "\r" : ""), 0);
        changed();
    }
    private void pend(Sess s, String text, int n) {
        if (!all.contains(s) || n > 60) return;
        if (n > 0 || s.term.getEmulator() != null) if (atPrompt(s) || !text.endsWith("\r")) {
            byte[] b = text.getBytes(StandardCharsets.UTF_8);
            s.term.write(b, 0, b.length);
            return;
        }
        h.postDelayed(() -> pend(s, text, n + 1), 250);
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
        if (r == null) { r = () -> { if (!s.root && line(s).trim().endsWith("#")) { s.root = true; changed(); } setBusy(s, !atPrompt(s)); }; settle.put(s.id, r); }
        h.removeCallbacks(r);
        h.postDelayed(r, 700);   // chờ đầu ra lắng xuống rồi mới xem dòng con trỏ
    }
    @Override public void onPrompt(TerminalSession t, int code) { Sess s = find(t); if (s != null) { s.code = code; setBusy(s, false); } }
    @Override public void onRootShell(TerminalSession t) { Sess s = find(t); if (s != null) { s.root = true; rootNow = true; changed(); } }
    @Override public void onSessionEnded(TerminalSession t) {
        Sess s = find(t);
        if (s == null) return;
        fails = System.currentTimeMillis() - s.born < 2500 ? fails + 1 : 0;
        setBusy(s, false);
        all.remove(s);
        settle.remove(s.id);
        if (cur == s) cur = all.isEmpty() ? null : all.get(all.size() - 1);
        changed();
    }

    private void setBusy(Sess s, boolean b) {
        if (s.busy == b || !all.contains(s)) return;
        s.busy = b;
        long now = System.currentTimeMillis();
        if (b) { s.busyAt = now; s.code = -1; }
        else if (!visible && now - s.busyAt >= DONE_MS && app != null) KeepService.done(app, s, now - s.busyAt);
        changed();
    }

    void changed() { if (ui != null) ui.changed(); if (!visible && app != null) KeepService.sync(app); }

    // ---- cổng root ----
    private final Runnable warn = () -> { if (app != null && !visible && anyRoot() && until > System.currentTimeMillis()) KeepService.closing(app); changed(); };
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
        changed();
    }
}
