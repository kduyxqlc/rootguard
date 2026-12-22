package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class JobTest {
    private static Job job(String cmd, String... l) { Job j = new Job(cmd, 0); for (String x : l) j.feed(x); return j; }

    @Test
    public void onlySafeSingleCommandsRunInPage() {
        for (String c : new String[]{"rguard check", "rguard av scan", "rguard av scan com.a.b '/sdcard/a b;c.apk'", "rguard update install", "rguard selftest",
                "rguard scan '/sdcard/it'\\''s.sh'", "rguard alerts level strict", "rguard sugate mode pin+totp"}) assertTrue(c, Job.fits(c));
        for (String c : new String[]{"rguard sugate setup", "rguard test sugate", "rguard run '/x'", "rguard modinstall '/x'", "nano '/x'", "cd '/x'", "rguard check; id",
                "rguard av scan $(id)", "rguard av scan 'a' | sh", "rguard scan 'a", "rguard av scan a&", "rguard scan a\nid", "rguard term"}) assertFalse(c, Job.fits(c));
    }

    @Test
    public void progressAndEnd() {
        Job j = job("rguard av scan", "@S", "== Quét virus ==", "@P 261 470 ClamAV 29/47 com.zing.zalo");
        assertTrue(j.started && j.running());
        assertEquals(55, j.percent());
        assertEquals("ClamAV 29/47 com.zing.zalo", j.label);
        assertEquals(80, j.secondsLeft(100000));
        j.feed("[NGUY HIỂM] com.bad.app [split_a.apk]: ClamAV:Andr.X;");
        j.feed("[CHÚ Ý] com.odd.app (nghi vấn): RG_Y;");
        j.feed("AV_SCAN 47 1 1");
        j.feed("@E 0");
        j.end(100000);
        assertEquals(Job.State.OK, j.state);
        assertArrayEquals(new int[]{47, 1, 1}, j.avResult());
        assertEquals("com.bad.app", JobUi.pkgOf(j.hits().get(0)[1]));
        assertEquals("com.odd.app", j.hits().get(1)[1]);
        assertNull(JobUi.pkgOf("game.apk"));
        assertFalse(j.tail(3).contains("AV_SCAN 47 1 1"));
    }

    @Test
    public void unmeasuredClosedGateStopBusy() {
        Job j = job("rguard rules update", "@S", "@P - - tải");
        assertEquals(-1, j.percent());
        j.feed("@P 9 3 sai"); assertEquals(-1, j.percent());
        Job g = job("rguard check", "su: Permission denied"); g.end(1); assertEquals(Job.State.NOROOT, g.state);
        Job s = job("rguard check", "@S"); s.stopping = true; s.feed("@E 143"); s.end(1); assertEquals(Job.State.STOPPED, s.state);
        Job b = job("rguard check", "@B av scan"); b.end(1); assertEquals(Job.State.BUSY, b.state); assertEquals("rguard av scan", b.busyWith);
        Job f = job("rguard approve x", "@S", "lỗi"); f.end(1); assertEquals(Job.State.FAIL, f.state);
    }

    @Test
    public void needsModule238() {
        assertTrue(MainActivity.jobReady("v2.38.0") && MainActivity.jobReady("v3.0.0"));
        assertFalse(MainActivity.jobReady("v2.37.0") || MainActivity.jobReady(null) || MainActivity.jobReady("?"));
    }

    @Test
    public void logNameAndVersion() {
        String l = "== Root Guard selftest 22/12/2026 09:05:20 ==\nmáy: X\nmodule: v2.37.0 · uid: 0\n";
        assertEquals("RootGuard_test_20261222_090520.txt", Report.logName(l));
        assertTrue(Report.logName(l).matches(ShareProvider.LOG_NAME));
        assertEquals("v2.37.0", Report.logModule(l));
        assertNull(Report.logName("x"));
    }

    private static int lv(String cmd, String... ls) { Job j = new Job(cmd, 0); for (String l : ls) j.feed(l); return j.scanLevel(); }

    /** kết quả quét tệp tải về: không đọc được thì KHÔNG coi là sạch */
    /** đang xoá mà trình duyệt vẫn ghi tệp mới vào: vẫn phải sạch, không đụng thư mục của cửa sổ thường */
    @Test
    public void privateDirWipedWhileWriting() throws Exception {
        final java.io.File root = java.nio.file.Files.createTempDirectory("rgpriv").toFile(), d = new java.io.File(root, "app_webview_priv"), keep = new java.io.File(root, "app_webview");
        assertTrue(new java.io.File(d, "Default/Cache").mkdirs() && keep.mkdirs() && new java.io.File(keep, "a").createNewFile());
        for (int i = 0; i < 400; i++) assertTrue(new java.io.File(d, "Default/Cache/f" + i).createNewFile());
        final boolean[] stop = {false};
        Thread w = new Thread(() -> { for (int i = 0; !stop[0]; i++) try { new java.io.File(d, "Default/Cache/n" + i).createNewFile(); } catch (java.io.IOException ignored) { } });
        w.start();
        boolean ok = WebBridge.wipeDirs(root);
        stop[0] = true;
        w.join();
        assertTrue(ok && !d.exists() && root.list().length == 1 && new java.io.File(keep, "a").exists());
    }

    @Test public void scanLevel() {
        String z = "/storage/emulated/0/Download/RootGuard/a b'c.zip";
        for (String c : ScanService.commands(z, true)) assertTrue(c, Job.fits(c));
        assertEquals(2, ScanService.commands(z, true).size());
        assertEquals(1, ScanService.commands("/sdcard/Download/x.apk", true).size());
        assertEquals(0, ScanService.commands("/sdcard/Download/x.apk", false).size());
        assertEquals(0, lv("rguard scan 'x'", "Kết luận: Sạch (0 dấu hiệu)"));
        assertEquals(0, lv("rguard scan 'x'", "Verdict: Low risk (1 signs)"));
        assertEquals(1, lv("rguard scan 'x'", "Kết luận: CẦN XEM KỸ (2 dấu hiệu)"));
        assertEquals(2, lv("rguard scan 'x'", "Kết luận: Sạch (0 dấu hiệu)", "Verdict: DANGER - do not run (3 signs)"));
        assertEquals(-1, lv("rguard scan 'x'", "Không giải nén được x"));
        assertEquals(0, lv("rguard av scan 'x'", "AV_SCAN 1 0 0"));
        assertEquals(2, lv("rguard av scan 'x'", "AV_SCAN 1 1 0"));
        assertEquals(1, lv("rguard av scan 'x'", "AV_SCAN 1 0 1"));
        assertEquals(-1, lv("rguard av scan 'x'", "AV_SCAN 0 0 0"));
        assertEquals(-1, lv("rguard av scan 'x'"));
        assertEquals(-1, lv("rguard av scan 'x'", "Đang có một lượt quét chạy (dừng: rguard av stop). Theo dõi lượt đó, các mục bạn vừa chọn CHƯA được quét:", "AV_SCAN 47 0 0"));
        assertTrue(WebBridge.isPrivateDir("app_webview_priv") && WebBridge.isPrivateDir("WebView_priv") && !WebBridge.isPrivateDir("app_webview") && !WebBridge.isPrivateDir("app_webview_web"));
    }

    /** kill(0, SIGKILL) = tự giết app: phiên terminal chưa hiện ra màn hình có PID 0 */
    @Test
    public void neverKillsOwnProcessGroup() {
        for (int p : new int[]{0, -1, 1, -500}) org.junit.Assert.assertFalse(TermClient.killable(p));
        assertTrue(TermClient.killable(4242));
    }

    @Test
    public void jobTitleOnlyKnownCommands() {
        org.junit.Assert.assertEquals("rguard av scan all", TermClient.jobTitle("rgjob 1766425000 rguard av scan all"));
        for (String t : new String[]{null, "", "bash", "rgjob 1 rguard av scan x; id", "rgjob 1 rguard run x.sh", "rgjob 1 su -c id", "rgjob x rguard check"})
            org.junit.Assert.assertNull(t, TermClient.jobTitle(t));
    }

    @Test
    public void appCheckReadable() {
        String t = "\n### app\nphiên bản: 1\n[ĐẠT] Keystore: ok\n[TRƯỢT] Vân tay: hỏng\n[BỎ QUA] Cập nhật: chưa\n";
        org.junit.Assert.assertArrayEquals(new int[]{1, 1}, AppCheck.tally(t));
        String p = AppCheck.pretty(t);
        assertTrue(p, p.startsWith("✗  Vân tay: hỏng\n✓  Keystore: ok\n–  Cập nhật: chưa") && p.contains("phiên bản: 1") && !p.contains("###"));
    }
}
