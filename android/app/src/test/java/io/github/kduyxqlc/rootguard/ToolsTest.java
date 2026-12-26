package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.*;
import org.junit.Test;

public class ToolsTest {
    static String st(int pid, String n, long u, long s, long rss) {
        return pid + " (" + n + ") S 1 1 1 0 -1 4194560 1 0 0 0 " + u + " " + s + " 0 0 10 -10 5 0 100 5000 " + rss + " 184 0";
    }
    @Test public void cpuPerProcessNeedsTwoSamples() {
        String a = "cpu  100 0 100 800 0 0 0 0 0 0\nMemTotal: 8000 kB\nMemAvailable: 3000 kB\n@ps\n  PID   UID NAME\n   10 10123 com.a.b\n   11     0 kworker/u16:1\n@st\n"
                + st(10, "a) b (c", 10, 10, 50) + "\n" + st(11, "kworker", 5, 5, 0) + "\n@th\ncpu-0-0 45200\nvbat 99000\nskin 38\n";
        SysInfo.Sample s1 = SysInfo.parse(a, null);
        assertEquals(-1, s1.cpu, 0);
        assertEquals(45.2, s1.hot, 0.01);
        assertEquals(200, s1.procs.get(10).rss);
        SysInfo.Sample s2 = SysInfo.parse(a.replace("cpu  100 0 100 800", "cpu  200 0 200 1600").replace("10 10 0 0 10", "60 10 0 0 10"), s1);
        assertEquals(20, s2.cpu, 0.01);
        assertEquals(5, s2.procs.get(10).cpu, 0.01);
        assertEquals(10, SysInfo.top(s2, false, "", 5).get(0).pid);
        assertEquals(1, SysInfo.top(s2, false, "kwork", 5).size());
    }
    @Test public void readsConnections() {
        String o = "@tcp\n  sl  local_address rem_address   st tx_queue rx_queue tr tm->when retrnsmt   uid  timeout inode\n"
                + "   0: 0100007F:1F90 00000000:0000 0A 00000000:00000000 00:00000000 00000000  2000        0 1 1\n"
                + "@tcp6\n   1: 0000000000000000FFFF00000A00A8C0:9C40 0000000000000000FFFF00004E17D9AC:01BB 01 00000000:00000000 00:00000000 00000000 10282        0 2 1\n"
                + "   2: 00000000000000000000000000000000:0035 00000000000000000000000000000000:0000 0A 00000000:00000000 00:00000000 00000000 0        0 2 1\n";
        java.util.List<SysInfo.Conn> c = SysInfo.conns(o);
        assertEquals(3, c.size());
        assertEquals("127.0.0.1", c.get(0).local); assertEquals(8080, c.get(0).lport); assertEquals("LISTEN", c.get(0).state);
        assertEquals("172.217.23.78", c.get(1).remote); assertEquals(443, c.get(1).rport); assertEquals(10282, c.get(1).uid);
        assertEquals("::", c.get(2).local);
        assertTrue(SysInfo.lan("192.168.0.10")); assertTrue(SysInfo.lan("::1")); assertFalse(SysInfo.lan("172.217.23.78")); assertFalse(SysInfo.lan("2404:6800:4005::1"));
    }
    @Test public void giat() {
        String a = "cpu  1000 0 0 1000 0 0 0 0\nMemTotal: 8000000 kB\nMemAvailable: 3000000 kB\n@ps\n  PID   UID NAME\n    5 10100 com.nang\n    6     0 sh\n    7     0 logcat\n    8 10200 com.khac\n@st\n",
                z = " 0 0 0 0 0 0 0 0 100";
        String t = "5 (com.nang) S 1 0 0 0 0 0 0 0 0 0 %d 0 0 0 0 0 0 0 0 0 100\n6 (sh) S 1 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 9\n7 (logcat) S 6 0 0 0 0 0 0 0 0 0 %d 0 0 0 0 0 0 0 0 0 9\n8 (com.khac) S 1 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 9\n@th\n";
        String o = a + String.format(t, 0, 0) + "\n@@\n" + a.replace("cpu  1000 0 0 1000", "cpu  1600 0 0 1200") + String.format(t, 200, 8)
                + "@rg\n  PID  PPID ARGS\n 5 1 com.nang\n 6 1 sh /data/adb/modules/root_guard/bin/rg privacy run\n 7 6 logcat -T 1\n@gfx\nTotal frames rendered: 4\nJanky frames: 4 (100.00%)\nTotal frames rendered: 500\nJanky frames: 100 (20.00%)\nJanky frames (legacy): 300 (60.00%)\n95th percentile: 28ms\n@xung\n1200000 2400000\n1800000 1800000\n";
        Giat.Kq k = Giat.doc(o, 8);
        assertEquals(500, k.khung); assertEquals(100, k.tre); assertEquals(28, k.p95); assertEquals(20, k.tre(), 0.01); assertEquals(50, k.xung); assertEquals(75, k.may, 0.1);
        assertEquals(1, k.top.size()); assertEquals("com.nang", k.top.get(0).name); assertEquals(200, k.top.get(0).cpu, 0.1);   // 200/800 nhịp x 8 nhân = 2 nhân
        assertEquals(8, k.rg, 0.1);   // logcat là con của rguard: tính cho Root Guard
        assertNull(Giat.doc("hong", 8));
    }
    @Test public void logLines() {
        LogLine l = LogLine.cat("12-23 06:28:01.123  1234  1250 E ActivityManager: ANR in com.x");
        assertEquals('E', l.level); assertEquals(1234, l.pid);
        assertEquals(-1, LogLine.cat("--------- beginning of main").pid);
        String plain = "12-23 06:28:01.123  1234  1250 E AndroidRuntime: boom";
        for (String u : new String[]{" 10234  1234  1250", " 10234: 1234  1250", " root   1234  1250", "  1234  1250"}) {   // mọi kiểu cột uid: dòng hiện ra như nhau
            LogLine x = LogLine.cat("12-23 06:28:01.123" + u + " E AndroidRuntime: boom");
            assertEquals(plain, x.raw); assertEquals(1234, x.pid); assertEquals('E', x.level); assertEquals(u.contains("10234") ? 10234 : -1, x.uid);
        }
        assertEquals(12345, LogLine.cat("12-23 06:28:01.123 10234 12345 12350 I T: x").pid);
        java.util.Set<Integer> no = java.util.Collections.emptySet();
        // app đã văng (không còn tiến trình) vẫn phải thấy log của nó
        assertTrue(LogLine.cat("12-23 06:28:01.123 10234  1234  1250 E AndroidRuntime: boom").of("com.a", 10234, no));
        assertTrue(LogLine.cat("12-23 06:28:01.123  1000   900   950 I ActivityManager: Process com.a (pid 1234) has died").of("com.a", 10234, no));
        assertFalse(LogLine.cat("12-23 06:28:01.123  1000   900   950 I ActivityManager: Start proc 77:com.ab/u0a9").of("com.a", 10234, no));
        assertFalse(LogLine.cat("12-23 06:28:01.123  1000   900   950 I ActivityManager: Start proc 77:com.a.b/u0a9").of("com.a", 10234, no));
        assertFalse(LogLine.cat("12-23 06:28:01.123 10235  1234  1250 E T: x").of("com.a", 10234, no));
        assertFalse(LogLine.cat("12-23 06:28:01.123  1000  1234  1250 E T: x").of("android.x", 1000, no));
        assertEquals('E', LogLine.kernel("<3>[ 1.0] boom").level);
        assertEquals('W', LogLine.kernel("<4>[ 1.0] hmm").level);
        assertEquals("[ 1.0] hmm", LogLine.kernel("<4>[ 1.0] hmm").raw);
        assertTrue(LogLine.mustHide("KP superkey: abc")); assertTrue(LogLine.mustHide("open /dev/.rgk_su_31323334"));
    }
    @Test public void hidesPrivateDataWhenSharing() {
        String c = LogLine.clean("login token=abc123 user me.x@gmail.com imei: 356938035643809 Authorization: Bearer zzTOPzz end");
        for (String x : new String[]{"abc123", "gmail", "zzTOPzz", "356938035643809"}) assertFalse(c, c.contains(x));
        assertEquals("pid 1234 uid 10282", LogLine.clean("pid 1234 uid 10282"));
    }
    @Test public void promptTitles() {
        final int[] got = {-1};
        assertTrue(TermClient.hasPrompt("root:~# "));
        assertTrue(TermClient.hasPrompt("root:/data# ls"));
        assertFalse(TermClient.hasPrompt(""));
        assertEquals("3m 5s", KeepService.span(185000));
    }

    private static AppRules.Phone phone() {
        AppRules.Phone p = new AppRules.Phone();
        p.sdk = 30; p.release = "11"; p.abis = java.util.Arrays.asList("arm64-v8a", "armeabi-v7a"); p.gl = 0x30002; p.gms = p.gmsOn = true;
        p.features.add("android.hardware.camera");
        return p;
    }
    private static boolean has(java.util.List<AppRules.Hit> l, int title, int level) { for (AppRules.Hit h : l) if (h.title == title && h.level == level) return true; return false; }
    @Test public void saysExactlyWhatIsMissing() {
        ApkInfo a = new ApkInfo();
        a.min = 33; a.target = 34; a.abis.add("x86_64"); a.libs.add("com.sec.android.app.multiwindow"); a.features.put("android.hardware.nfc", true); a.features.put("android.hardware.gps", false); a.gms = true;
        AppRules.Phone p = phone();
        java.util.List<AppRules.Hit> r = AppRules.check(a, p, null, 0);
        assertTrue(has(r, R.string.c_min, 2)); assertTrue(has(r, R.string.c_abi, 2)); assertTrue(has(r, R.string.c_lib, 2)); assertTrue(has(r, R.string.c_feat, 1));
        assertEquals(4, r.size());                                     // GPS không bắt buộc, Google có sẵn: không báo
        assertEquals(2, r.get(0).level);
        ApkInfo ok = new ApkInfo(); ok.min = 24; ok.target = 33; ok.abis.add("arm64-v8a"); ok.features.put("android.hardware.camera", true);
        assertTrue(AppRules.check(ok, p, new AppRules.State(), 0).isEmpty());
        ok.gms = true; p.gms = p.gmsOn = false;
        assertTrue(has(AppRules.check(ok, p, null, 0), R.string.c_gms, 1));
    }
    @Test public void apkFileAgainstInstalledVersion() {
        ApkInfo a = new ApkInfo(); a.min = 21; a.target = 22; a.code = 5;
        AppRules.State s = new AppRules.State(); s.apk = true; s.code = 9; s.sameSign = false;
        AppRules.Phone p = phone(); p.sdk = 34; p.release = "14"; p.free = 1 << 20;
        java.util.List<AppRules.Hit> r = AppRules.check(a, p, s, 5 << 20);
        for (int t : new int[]{R.string.c_low, R.string.c_sign, R.string.c_down}) assertTrue(has(r, t, 2));
        assertTrue(has(r, R.string.c_space, 1));
    }
    @Test public void crashCauseIsTheDeepestOneAndNeverInvented() {
        String log = "E/AndroidRuntime: FATAL EXCEPTION: main\nE/AndroidRuntime: Process: com.a, PID: 1\nE/AndroidRuntime: java.lang.RuntimeException: Unable to start\n"
                + "E/AndroidRuntime: \tat android.app.X.y(X.java:1)\nE/AndroidRuntime: Caused by: java.lang.UnsatisfiedLinkError: dlopen failed: library \"libx.so\" not found\n";
        java.util.List<AppRules.Hit> r = AppRules.crash(AppCheck2.lastCrash(log, "com.a"));
        assertEquals(1, r.size()); assertEquals(R.string.c_x_lib, r.get(0).fix); assertTrue(String.valueOf(r.get(0).args[0]).startsWith("java.lang.UnsatisfiedLinkError: dlopen"));
        assertEquals("", AppCheck2.lastCrash(log, "com.b"));
        assertEquals(R.string.c_x_other, AppRules.crash("E/x: com.foo.WeirdException: hm").get(0).fix);
        assertTrue(AppRules.crash("").isEmpty());
    }
    @Test public void readsARealApk() throws Exception {
        String f = System.getProperty("rg.apk", "");
        org.junit.Assume.assumeTrue(new java.io.File(f).isFile());
        ApkInfo i = ApkInfo.read(new java.io.File(f), new java.util.ArrayList<>());
        System.out.println("APK " + i.pkg + " " + i.version + " " + i.code + " min " + i.min + " target " + i.target + " abi " + i.abis + " feat " + i.features + " perm " + i.perms.size());
        assertEquals("io.github.kduyxqlc.rootguard", i.pkg); assertEquals(26, i.min); assertTrue(i.target >= 34); assertTrue(i.perms.contains("android.permission.INTERNET") || i.perms.size() > 0);
        assertFalse(i.integrity);
    }
    @Test public void brokenManifestIsRejectedNotRead() {
        for (byte[] b : new byte[][]{new byte[0], new byte[7], "not an xml at all".getBytes(), new byte[]{3, 0, 8, 0, 8, 0, 0, 0, 1, 0, 28, 0, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x7f}})
            try { Axml.parse(b); fail(); } catch (IllegalArgumentException | IndexOutOfBoundsException e) { assertNotNull(e); }
    }

    @Test public void chiTietApp() {
        String[] v = {"com.viettel.appviettel"};
        assertTrue(SysInfo.muonTen("com.android.launcher", v, false, n -> false));
        assertTrue(SysInfo.muonTen("com.nganhang.app", v, false, n -> true));        // trùng app khác đang cài
        assertFalse(SysInfo.muonTen("com.viettel.appviettel:push", v, false, n -> true));
        assertFalse(SysInfo.muonTen("ten.rieng.nao.do", v, false, n -> false));
        assertFalse(SysInfo.muonTen("com.android.launcher", v, true, n -> true));    // app của máy
        assertFalse(SysInfo.muonTen("com.google.process.gapps", new String[]{"com.google.android.gms"}, false, n -> false));
        java.util.Map<Integer, Long> m = SysInfo.daDung("Uid mode: COARSE_LOCATION: foreground\nFINE_LOCATION: allow; time=+2h3m0s5ms ago; duration=+1s\nCOARSE_LOCATION: allow; time=+5m0s0ms ago\n"
                + "CAMERA: ignore; rejectTime=+1h0m0s0ms ago\nREAD_CONTACTS: allow; time=+9d1h0m0s0ms ago\nREAD_CLIPBOARD: allow; time=+30s12ms ago; rejectTime=+1d ago\nVIBRATE: allow; time=+1s ago\n");
        assertEquals("{0=300000, 7=30012}", m.toString());
        assertTrue(SysPane.nang(12.9, 8)); assertFalse(SysPane.nang(8, 8)); assertTrue(SysPane.nang(16, 1));
    }

    private static SysInfo.Sample mau(double cpu, Object... x) {
        SysInfo.Sample s = new SysInfo.Sample();
        s.cpu = cpu;
        for (int i = 0; i < x.length; i += 2) { SysInfo.Proc p = new SysInfo.Proc(); p.pid = i + 1; p.uid = (Integer) x[i]; p.cpu = (Double) x[i + 1]; s.procs.put(p.pid, p); }
        return s;
    }
    @Test public void appLamNangMay() {
        SysInfo.TrungBinh t = new SysInfo.TrungBinh();
        t.them(mau(-1), 0);
        assertFalse(t.du());
        // 10282 ăn trọn một nhân đều đều; 10151 chỉ loé lên một lần; hệ thống và chính mình không tính
        for (int i = 1; i <= 10; i++) t.them(mau(30, 10282, 7.0, 10282, 5.5, 10151, i == 5 ? 40.0 : 0.1, 1000, 20.0, 10220, 25.0), i * 3000L);
        assertTrue(t.du()); assertEquals(30, t.giay());
        java.util.List<double[]> l = t.nang(8, 10220);
        assertEquals(1, l.size()); assertEquals(10282, (int) l.get(0)[0]); assertEquals(1.0, l.get(0)[1], 0.01);
        for (int i = 11; i <= 40; i++) t.them(mau(5, 10282, 0.1), i * 3000L);   // đã dừng: quá một phút là hết báo
        assertTrue(t.nang(8, 10220).isEmpty()); assertEquals(60, t.giay());
        t.them(mau(5), 40 * 3000L + 60000);   // rời trang rồi quay lại: đo lại từ đầu
        assertFalse(t.du());
    }
    @Test public void cpuTuLucBatMay() {
        String o = "12000.5 80000.1\n0: 5000000000 1\n10282: 660000000 6000000 \n10151: 90000000 1000000\n99012: 800000000 1\n10220: 900000000 1\n10300: 10 10\nrac\n";
        SysInfo.Sample s = new SysInfo.Sample();
        s.total = 9600000; s.idle = 9000000;   // máy đã dùng 6000 giây CPU
        SysInfo.Proc p = new SysInfo.Proc(); p.pid = 9; p.uid = 10300; p.ticks = 45000; s.procs.put(9, p);
        java.util.List<long[]> l = SysInfo.tich(o, s, 8, 10220, 5);
        assertEquals(3, l.size()); assertEquals(12000, l.get(0)[1]); assertEquals(10282, l.get(1)[0]); assertEquals(666, l.get(1)[1]); assertEquals(10151, l.get(2)[0]);
        // số gần 0 (nhân Android 10 ảo), đơn vị lạ, hoặc không có tệp: cộng từ tiến trình đang sống
        for (String x : new String[]{"12000 1\n10282: 5000 1\n1000: 9000 1\n", "12000 1\n10282: 99000000000000 1\n", "12000 1\n"}) {
            l = SysInfo.tich(x, s, 8, 0, 5);
            assertEquals(2, l.size()); assertEquals(10300, l.get(1)[0]); assertEquals(450, l.get(1)[1]);
        }
        assertTrue(SysInfo.tich("", s, 8, 0, 5).isEmpty());
    }
}
