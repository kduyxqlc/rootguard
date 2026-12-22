package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Thân báo lỗi công khai: lọc dữ liệu riêng tư và giới hạn độ dài URL (JVM thuần). */
public class ReportTest {
    static final String LOG = "== Root Guard selftest 20/12/2026 09:43:01 ==\n"
            + "máy: NX659J · Android 11\n### rguard test kpm\n[ĐẠT] a\n"
            + "### hiệu năng / ổn định\n2026-12-20 08:00:01 data_app_crash | Process: com.bank.vault | boom\n"
            + "Đã ghi log: /sdcard/Download/RootGuard_test_20261220_094301.txt\n"
            + "### tóm tắt\nsum test_kpm dat=8 truot=0 khac=0 ma=0 t=12.30s\n"
            + "sum test_su dat=3 truot=1 khac=2 ma=1 t=40.01s\n"
            + "sum evil;rm dat=1 truot=0 khac=0 ma=0 t=1.00s\n"
            + "perf crash48h=3 jank=10.00% open_us=2 secret=abc load=0.5;rm bogus app_displayed=412ms\n"
            + "total t=301.20s\n\n== hết ==\n";

    static Report.Info info() {
        Report.Info i = new Report.Info();
        i.model = "NX659J<script>"; i.android = "11"; i.sdk = 30; i.module = "v2.21.0"; i.kpm = "0.16.0"; i.app = "0.5.0";
        i.startup = "proc_ms=812 create_ms=140 app_ms=300";
        i.logName = "RootGuard_test_20261220_094301.txt";
        i.crash = "time=1766200000 app=0.5.0 thread=main\njava.lang.IllegalStateException: com.bank.vault not at /sdcard/Users/Duy/x.txt 192.168.1.5 aa:bb:cc:dd:ee:ff\n"
                + "\tat io.github.kduyxqlc.rootguard.MainActivity.fillHome(MainActivity.java:300)\n"
                + "pin=1234\nToken: abcdefghijklmnopqrstuvwxyz0123\nserialno 1234567890ABC\n";
        return i;
    }

    @Test public void kernelLevels() {
        assertEquals(KernelInfo.TESTED, KernelInfo.level("4.19.113-perf+"));
        for (String k : new String[]{"4.9", "5.18.1", "6.4.0", "", null, "linux"})
            assertEquals(String.valueOf(k), KernelInfo.UNTESTED, KernelInfo.level(k));
        for (String k : new String[]{"6.5.0", "6.11.1", "6.18.2", "7.0"}) assertEquals(k, KernelInfo.NO_LOCK, KernelInfo.level(k));
        for (String k : new String[]{"4.14.186", "5.4.61", "5.10.198-android12-9-gabc", "5.15.1", "6.1.75-android14", "6.6.50-android15", "6.12.23"}) assertEquals(k, KernelInfo.EMULATED, KernelInfo.level(k));
        // kết quả thử + đoạn sập: chỉ giữ dòng đúng khuôn, không lọt nội dung lạ ra bài đăng công khai
        String rs = KernelInfo.results("RootGuardK 0.20.0 · 5.10.198 · 22/12 19:20\n[ĐẠT] 5. Thư mục KPM được khoá\n[TRƯỢT] 14. Mở được phân vùng persist để ghi\n[ĐẠT] <script>\nemail a@b.c\n",
                "Unable to handle kernel paging request at virtual address 0000\n lock_check+0x10/0x20\nSĐT của tôi 0900\n```\n");
        assertTrue(rs, rs.contains("[TRƯỢT] 14.") && rs.contains("Đạt: 5") && rs.contains("lock_check+0x10") && !rs.contains("script") && !rs.contains("a@b.c") && !rs.contains("SĐT"));
        assertEquals("", KernelInfo.results(null, null));
        assertTrue(KernelInfo.sameKpm("RootGuardK 0.21.1 · 4.19.113 · 23/12 02:20\n", "0.21.1"));
        assertFalse(KernelInfo.sameKpm("RootGuardK 0.20.1 · 4.19.113 · 23/12 00:27\n", "0.21.0"));
        assertFalse(KernelInfo.sameKpm("RootGuardK 0.21.10 · 4.19.113 · 23/12 00:27\n", "0.21.1"));
        assertTrue(KernelInfo.sameKpm(null, "0.21.0"));
        assertTrue(KernelInfo.results("RootGuardK 0.21.1 · 4.19.113 · 23/12 02:20 · maint\n[TRƯỢT] 5. x\n", null).contains("· maint"));
        String b = KernelInfo.body(info(), "5.10.198-user@pc-gabcdef", "Xiaomi");
        assertTrue(b, b.contains("5.10.198\n") && b.contains("Xiaomi") && !b.contains("user@pc") && !b.contains("<script>") && !b.contains("com.bank"));
        assertTrue(Report.url(KernelInfo.title(info(), "5.10.198"), b).length() < Report.MAX_URL);
        String kf = "RootGuard_kernel_NX659J_4.19.113.gz 16 " + new String(new char[64]).replace('\0', 'a');
        assertEquals("RootGuard_kernel_NX659J_4.19.113.gz", KernelInfo.fileName("KERNEL_OUT " + kf));
        org.junit.Assert.assertNull(KernelInfo.fileName("KERNEL_OUT ../x.gz 1 aa"));
        assertTrue(KernelInfo.attach(kf).contains("Đính kèm tệp") && KernelInfo.attach("lạ").contains("chưa có"));
        // khám nhân: đủ thông tin phần cứng, bỏ tên người dựng ROM, bỏ dòng lạ, luôn vừa một link
        StringBuilder ck = new StringBuilder("ZTE NX659J · mã NX659J · chip kona\nroot APatch 11307 · KernelPatch 0.14.0\nemail a@b.c\n");
        for (int n = 0; n < 40; n++) ck.append("[THIẾU] Móc đã đặt nhưng KHÔNG chạy: rename setattr ptrace, lớp này đang mất tác dụng trên máy bạn ").append(n).append('\n');
        ck.append("[ĐẠT] <b>x</b>\n");
        ck.append("· nạp: post-fs-data ở giây 12 · máy đã chạy 35 phút · tự nạp: có · bảo trì: 0\n· lock4 sel=7ff/7ff sec=7ff/7ff khac=3d/7f kp=e00 fs=58000051/58000051\n· ghi chú `lạ` <x>\n");
        assertTrue(KernelInfo.checkup(ck.toString()).contains("khac=3d/7f") && KernelInfo.checkup(ck.toString()).contains("giây 12") && !KernelInfo.checkup(ck.toString()).contains("`lạ`"));
        String hw = KernelInfo.hardware("NX659J", "kona qcom", "RQ3A.eng.nguyenvana.2024", "2021-10-05");
        assertTrue(hw, hw.contains("chip kona qcom") && !hw.contains("nguyenvana"));
        String t2 = KernelInfo.title(info(), "4.19.113"), b2 = KernelInfo.fit(t2, KernelInfo.body(info(), "4.19.113-perf+", "nubia", null, null, hw, ck.toString()));
        assertTrue(b2, b2.contains("APatch 11307 · KernelPatch 0.14.0") && b2.contains("[THIẾU] Móc") && !b2.contains("a@b.c") && !b2.contains("<b>"));
        assertTrue(Report.url(t2, b2).length() < Report.MAX_URL);
        assertEquals("KernelSU 1.0.5 (nhân 12081) (đang chạy) · Magisk 27.0 (27000) · app SukiSU-Ultra", KernelInfo.root("root KernelSU 1.0.5 (nhân 12081) (đang chạy) · Magisk 27.0 (27000) · app SukiSU-Ultra\n"));
        assertEquals("", KernelInfo.root("root <b>x</b>\n"));
    }

    @Test public void parse() {
        Report.Parsed p = Report.parse(LOG);
        assertEquals(2, p.sums.size());
        assertEquals(11, p.ok());
        assertEquals(1, p.bad());
        assertEquals("20/12/2026 09:43", p.when);
        assertEquals("301.20s", p.total);
        assertEquals("3", p.perf.get("crash48h"));
        assertEquals("10.00%", p.perf.get("jank"));
        assertFalse(p.perf.containsKey("secret"));
        assertFalse(p.perf.containsKey("load"));   // giá trị lạ bị bỏ
    }

    @Test public void appSection() {
        String app = "\n### app\nphiên bản: 0.8.0\n[ĐẠT] Keystore: dùng được\n[TRƯỢT] Thông báo: đang tắt cho app\n[BỎ QUA] Tệp (root): cổng đóng\n"
                + "[PASS] x\n[FAIL] y\n[SKIP] z\n";
        Report.Parsed p = Report.parse(LOG + app);
        assertEquals(3, p.sums.size());
        Report.Sum a = p.sums.get(2);
        assertEquals("app", a.name);
        assertEquals(2, a.ok); assertEquals(2, a.bad); assertEquals(2, a.other);
        assertEquals(13, p.ok());
        assertEquals(3, p.bad());
        assertTrue(p.fails.contains("[TRƯỢT] Thông báo: đang tắt cho app"));
        String b = Report.body(info(), p, 0);
        assertTrue(b, b.contains("❌ app (tự kiểm trong app): 2 đạt, 2 trượt, 2 khác\n"));
        // chỉ có phần app (chưa chạy Test toàn bộ)
        assertEquals(1, Report.parse(app).sums.size());
    }

    @Test public void redact() {
        String r = Report.redact("Process: com.bank.vault at /sdcard/Download/Duy/a.txt ip 10.0.0.2 mac 01:23:45:67:89:ab "
                + "fe80::1ff:fe23:4567:890a mail a.b@c.com id 0123456789abcdef0123 num 356938035643809 at 10:00:01\n"
                + "imei 3569 hash ffff\n"
                + "pin2=xyz\nsuperkey abc\nandroid_id: 9774d56d682e549c\n\tat io.github.kduyxqlc.rootguard.Ui.text(Ui.java:5)\n"
                + "java.lang.NullPointerException in com.termux.app.X");
        assertFalse(r, r.contains("com.bank"));
        assertFalse(r, r.contains("/sdcard"));
        assertFalse(r, r.contains("Duy"));
        assertFalse(r, r.contains("10.0.0.2"));
        assertFalse(r, r.contains("01:23:45"));
        assertFalse(r, r.contains("fe80"));
        assertFalse(r, r.contains("a.b@c.com"));
        assertFalse(r, r.contains("0123456789abcdef"));
        assertFalse(r, r.contains("356938035643809"));
        assertFalse(r, r.contains("xyz"));
        assertFalse(r, r.contains("superkey"));
        assertFalse(r, r.contains("3569 "));
        assertFalse(r, r.contains("ffff"));
        assertFalse(r, r.contains("9774d56d"));
        assertTrue(r, r.contains("10:00:01"));
        assertTrue(r, r.contains("io.github.kduyxqlc.rootguard.Ui.text"));
        assertTrue(r, r.contains("java.lang.NullPointerException"));
        assertTrue(r, r.contains("com.termux.app.X"));
    }

    @Test public void body() {
        Report.Info i = info();
        Report.Parsed p = Report.parse(LOG);
        String t = Report.title(i, p), b = Report.fitBody(i, p);
        assertEquals("[Báo lỗi] NX659Jscript · app 0.5.0 · 1 trượt", t);
        for (String bad : new String[]{"com.bank", "/sdcard", "Duy", "192.168", "aa:bb", "1234", "abcdefghijklmnop", "evil", "1234567890ABC"})
            assertFalse(bad + "\n" + b, b.contains(bad));
        assertTrue(b, b.contains("test kpm: 8 đạt, 0 trượt (12.30s)"));
        assertTrue(b, b.contains("❌ test su"));
        assertTrue(b, b.contains("crash48h=3"));
        assertTrue(b, b.contains("RootGuard_test_20261220_094301.txt"));
        assertTrue(b, b.contains("proc_ms=812"));
        assertTrue(b, b.contains("io.github.kduyxqlc.rootguard.MainActivity.fillHome"));
        String u = Report.url(t, b);
        assertTrue(u.startsWith("https://github.com/kduyxqlc/rootguard/issues/new?labels=bug&title="));
        assertFalse(u.contains("+"));
        assertTrue(u.length() < Report.MAX_URL);
    }

    @Test public void urlLimit() {
        Report.Info i = info();
        StringBuilder log = new StringBuilder("### tóm tắt\n");
        for (int k = 0; k < 400; k++) log.append("sum test_x").append(" dat=1 truot=1 khac=1 ma=1 t=1.00s\n");
        StringBuilder cr = new StringBuilder();
        for (int k = 0; k < 50; k++) cr.append("\tat io.github.kduyxqlc.rootguard.Very.long(Line.java:").append(k).append(") ąęółżź\n");
        i.crash = cr.toString();
        Report.Parsed p = Report.parse(log.toString());
        String b = Report.fitBody(i, p);
        assertTrue(Report.url(Report.title(i, p), b).length() < Report.MAX_URL);
        assertTrue(b.contains("400 đạt, 400 trượt"));
        Report.Parsed empty = Report.parse(null);
        String e = Report.fitBody(i, empty);
        assertTrue(e.contains("chưa có"));
    }

    @Test
    public void statusBothLanguages() {
        int[] v = Report.counts("== 20/12 05:19 Root Guard: 1 nguy hiểm, 2 chú ý ==\n[OK] x");
        assertEquals(1, v[0]); assertEquals(2, v[1]);
        int[] e = Report.counts("== Root Guard: 3 danger, 0 warning ==\n");
        assertEquals(3, e[0]); assertEquals(0, e[1]);
        assertEquals(null, Report.counts("rác"));
        assertEquals(2, Report.level("[DANGER] x")); assertEquals(2, Report.level("[NGUY HIỂM] x"));
        assertEquals(1, Report.level("[WARN] x")); assertEquals(1, Report.level("[CHÚ Ý] x"));
        assertEquals(0, Report.level("[OK] x")); assertEquals(0, Report.level("[INFO] x"));
        Report.Parsed p = Report.parse(LOG.replace("### tóm tắt", "### summary"));
        assertEquals(2, p.sums.size());
    }
}
