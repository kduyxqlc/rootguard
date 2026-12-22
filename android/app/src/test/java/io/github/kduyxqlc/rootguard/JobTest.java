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


    /** bỏ trình duyệt: dấu trang của người dùng phải xuất ra được, tên có ký tự lạ không phá tệp */
    @Test public void oldBookmarks() {
        String h = OldWeb.html("Tin <b>\thttps://a.vn/?x=1&y=\"2\"\nxấu\tjavascript:alert(1)\n\nB\thttps://b.vn/");
        assertTrue(h.contains("HREF=\"https://a.vn/?x=1&amp;y=&quot;2&quot;\">Tin &lt;b&gt;</A>") && h.contains("https://b.vn/") && !h.contains("javascript"));
        org.junit.Assert.assertNull(OldWeb.html(""));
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
