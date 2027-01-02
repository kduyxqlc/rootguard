package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** Quản lý app (Apps), ls -l và dung lượng thư mục (Fs, DirSizes): phần chạy được trên JVM. */
public class AppsTest {
    @Test
    public void argsBuilt() {
        assertArrayEquals(new String[]{"stop", "com.x.y"}, Apps.args("stop", "com.x.y", false));
        assertArrayEquals(new String[]{"disable", "com.android.systemui", "-f"}, Apps.args("disable", "com.android.systemui", true));
        assertArrayEquals(new String[]{"grant", "com.x", "android.permission.CAMERA"}, Apps.args("grant", "com.x", false, "android.permission.CAMERA"));
        assertArrayEquals(new String[]{"appop", "com.x", "SYSTEM_ALERT_WINDOW", "ignore"}, Apps.args("appop", "com.x", false, "SYSTEM_ALERT_WINDOW", "ignore"));
        assertArrayEquals(new String[]{"watch-add", "com.x"}, Apps.args("watch-add", "com.x", false));
        assertArrayEquals(new String[]{"auto-del", "com.x"}, Apps.args("auto-del", "com.x", false));
        assertNull(Apps.args("auto-add", Apps.SELF, false));
    }

    @Test
    public void argsRefused() {
        // chính Root Guard: không gì cả; APatch: không phá huỷ, nhưng buộc dừng / quyền thì được
        assertNull(Apps.args("stop", Apps.SELF, false));
        for (String a : new String[]{"disable", "uninstall", "uninstall-user", "clear", "quarantine"}) assertNull(a, Apps.args(a, Apps.APATCH, true));
        assertArrayEquals(new String[]{"stop", Apps.APATCH}, Apps.args("stop", Apps.APATCH, false));
        // tên gói / quyền / op sai dạng, đối số kiểu tuỳ chọn, chèn lệnh
        for (String p : new String[]{"", "-f", "--user", "com.x;reboot", "com.x\nreboot", "com x", "$(id)", "../x", ".x", "1com", "com.x'", "com/x"})
            assertNull(p, Apps.args("stop", p, false));
        assertNull(Apps.args("grant", "com.x", false, "-g"));
        assertNull(Apps.args("grant", "com.x", false));
        assertNull(Apps.args("grant", "com.x", false, "a b"));
        assertNull(Apps.args("appop", "com.x", false, "camera", "allow"));
        assertNull(Apps.args("appop", "com.x", false, "CAMERA", "yes"));
        assertNull(Apps.args("stop", "com.x", false, "extra"));
        assertNull(Apps.args("rm", "com.x", false));
        assertNull(Apps.args("dump", "com.x", false));   // chỉ đọc: gọi thẳng, không qua args()
    }

    @Test
    public void core() {
        assertTrue(Apps.core("com.android.systemui", null));
        assertTrue(Apps.core("com.android.providers.calendar", null));
        assertTrue(Apps.core("com.nubia.launcher", "com.nubia.launcher"));
        assertFalse(Apps.core("com.example", "com.nubia.launcher"));
    }

    static final String DUMP = String.join("\n",
            "Packages:",
            "  Package [com.foo] (1a2b):",
            "    versionCode=12 minSdk=26 targetSdk=33",
            "    signatures=PackageSignatures{9f version:2, signatures:[a1b2c3], past signatures:[]}",
            "    installerPackageName=com.android.vending",
            "    install permissions:",
            "      android.permission.INTERNET: granted=true",
            "      android.permission.WAKE_LOCK: granted=true",
            "    User 0: ceDataInode=1 installed=true hidden=false suspended=false",
            "      gids=[3003]",
            "      runtime permissions:",
            "        android.permission.CAMERA: granted=true, flags=[ USER_SET ]",
            "        android.permission.READ_CONTACTS: granted=false, flags=[ ]",
            "        android.permission.POST_NOTIFICATIONS: granted=true, flags=[ SYSTEM_FIXED|GRANTED_BY_DEFAULT ]",
            "      disabledComponents:",
            "    User 10: ceDataInode=2 installed=true",
            "      runtime permissions:",
            "        android.permission.CAMERA: granted=false",
            "",
            "==APPOPS",
            "SYSTEM_ALERT_WINDOW: allow; time=+1d2h ago",
            "REQUEST_INSTALL_PACKAGES: deny",
            "CAMERA: allow",
            "==SPECIAL",
            "A11Y/com.bar/.Svc:com.foo/com.foo.A11y",
            "NL/null",
            "ADM/  admin=ComponentInfo{com.foo/com.foo.Admin}");

    @Test
    public void dumpParsed() {
        Apps.Detail d = Apps.parseDump(DUMP, "com.foo");
        assertEquals(3, d.runtime.size());
        assertEquals("android.permission.CAMERA", d.runtime.get(0).name);
        assertTrue(d.runtime.get(0).granted);
        assertFalse(d.runtime.get(1).granted);
        assertTrue(d.runtime.get(2).fixed);
        assertEquals(2, d.install.size());
        assertEquals("allow", d.ops.get("SYSTEM_ALERT_WINDOW"));
        assertEquals("deny", d.ops.get("REQUEST_INSTALL_PACKAGES"));
        assertTrue(d.a11y);
        assertFalse(d.listener);
        assertTrue(d.admin);
        assertEquals("a1b2c3", d.sig);
        assertEquals("com.android.vending", d.installer);
        assertFalse(Apps.hasComponent("com.foobar/x", "com.foo"));
        assertEquals("CAMERA", Apps.shortPerm("android.permission.CAMERA"));
    }

    @Test
    public void infoParsed() {
        Apps.State s = Apps.parseInfo("RG/1\nSU/com.x\nSU/bad pkg\nPR/10234\nWA/com.w\nQU/com.q\nAU/com.x\nAU/bad;pkg\nPK/com.hidden 10999\nPK/x;y 1\n");
        assertTrue(s.rg);
        assertFalse(s.fw);
        assertEquals(1, s.su.size());
        assertTrue(s.prot.contains(10234));
        assertTrue(s.watch.contains("com.w"));
        assertTrue(s.quar.contains("com.q"));
        assertEquals(Integer.valueOf(10999), s.uids.get("com.hidden"));
        assertEquals(1, s.uids.size());
        assertEquals(java.util.Collections.singleton("com.x"), s.auto);
        java.util.Set<String> au = new java.util.HashSet<>();
        Apps.autoApp("com.x\toff\n", au);
        Apps.autoApp("com.y\n", au);
        assertTrue(au.isEmpty());   // đã thu hồi, hoặc dòng thiếu trạng thái: không coi là đang được phép
        Apps.autoApp("com.x\tok\n", au);
        assertTrue(au.contains("com.x"));
        List<Apps.Info> l = new ArrayList<>();
        l.add(info("com.x", "Xa", 10001, false));
        l.add(info("com.w", "Wb", 10234, false));
        l.add(info("com.q", "Sys", 1000, true));
        Apps.mark(l, s);
        Apps.sort(l);
        assertEquals("Sys", l.get(0).label);
        assertEquals(1, Apps.filter(l, Apps.F_ROOT, "").size());
        assertEquals(1, Apps.filter(l, Apps.F_PROT, "").size());
        assertEquals(1, Apps.filter(l, Apps.F_WATCH, "").size());
        assertEquals(1, Apps.filter(l, Apps.F_QUAR, "").size());
        assertEquals(2, Apps.filter(l, Apps.F_USER, "").size());
        assertEquals(1, Apps.filter(l, Apps.F_ALL, "10234").size());
        assertEquals(1, Apps.filter(l, Apps.F_ALL, "xa").size());
    }

    static Apps.Info info(String pkg, String label, int uid, boolean sys) {
        Apps.Info i = new Apps.Info();
        i.pkg = pkg;
        i.label = label;
        i.uid = uid;
        i.system = sys;
        return i;
    }

    /** chạy SCRIPT thật bằng /bin/sh (không có module ở /data/adb: nhánh làm thẳng) */
    private static String sh(String... args) {
        Apps.TEST_SH = "/bin/sh";
        try {
            return Apps.last(Apps.run(64 * 1024, args).out);
        } finally {
            Apps.TEST_SH = null;
        }
    }

    @Test
    public void scriptGuards() throws Exception {
        assertEquals("CAM", sh("stop", Apps.SELF));
        assertEquals("CAM", sh("uninstall", Apps.APATCH));
        assertEquals("CAM", sh("clear", "com.android.systemui"));
        assertEquals("LOI bad argument", sh("grant", "com.x", "-g"));
        assertEquals("LOI bad argument", sh("stop", "-x"));
        assertEquals("LOI bad package", sh("stop", "1x"));
        assertEquals("LOI bad permission", sh("grant", "com.x", "a$b"));
        assertEquals("NORG", sh("watch-add", "com.x"));
        assertEquals("NORG", sh("auto-add", "com.x"));
        assertEquals("LOI bad op", sh("evil", "com.x"));
        // đối số là dữ liệu: không bao giờ chạy thành lệnh, kể cả khi bỏ qua kiểm tra ở Java
        File mark = new File(System.getProperty("java.io.tmpdir"), "rg_apps_pwn_" + System.nanoTime());
        assertTrue(sh("stop", "$(touch " + mark + ")").startsWith("LOI bad"));
        assertTrue(sh("stop", "`touch${IFS}" + mark + "`").startsWith("LOI bad"));
        assertTrue(sh("appop", "com.x", "CAMERA", "$(touch${IFS}" + mark + ")").startsWith("LOI bad"));
        assertTrue(sh("grant", "com.x", "a;touch${IFS}" + mark).startsWith("LOI bad"));
        assertFalse(mark.exists());
        // gói lõi chỉ qua được khi có -f (máy dựng không có pm: lỗi chạy lệnh, không phải CAM)
        assertTrue(sh("clear", "com.android.systemui", "-f").startsWith("LOI"));
    }

    @Test
    public void lsLong() throws Exception {
        Fs.SH = "/bin/sh";
        java.nio.file.Path d = Files.createTempDirectory("rgls");
        Files.write(d.resolve("a.txt"), new byte[3000]);
        new File(d.toFile(), "dir").mkdirs();
        Files.createSymbolicLink(d.resolve("ln"), d.resolve("dir"));
        Files.createSymbolicLink(d.resolve("broken"), new File("/nonexistent/x y").toPath());
        Fs.Listing l = Fs.parseLs(Fs.run(false, null, 1 << 20, "ls", d.toString(), "0", "100").out);
        assertEquals(4, l.entries.size());
        for (Fs.Entry e : l.entries) {
            if (e.name.equals("ln")) { assertEquals(d.resolve("dir").toString(), e.target); assertTrue(e.linkDir); assertTrue(Fs.lsMode(e).startsWith("l")); }
            if (e.name.equals("broken")) assertEquals("/nonexistent/x y", e.target);
            if (e.name.equals("dir")) assertTrue(Fs.lsMode(e).startsWith("d"));
            if (e.name.equals("a.txt")) { assertTrue(Fs.lsMode(e).startsWith("-rw")); assertNull(e.target); }
        }
        Fs.Entry s = new Fs.Entry();
        s.type = 'f';
        s.perm = "4755";
        assertEquals("-rwsr-xr-x", Fs.lsMode(s));
        s.type = 'd';
        s.perm = "1777";
        assertEquals("drwxrwxrwt", Fs.lsMode(s));
        s.perm = "2750";
        assertEquals("drwxr-s---", Fs.lsMode(s));
        // dung lượng thư mục (op dus): KB -> byte; quá giờ -> TO
        assertEquals(DirSizes.TIMEOUT, DirSizes.parse("TO"));
        assertEquals(DirSizes.TIMEOUT, DirSizes.parse(""));
        assertEquals(4096, DirSizes.parse("4\n"));
        long sz = DirSizes.measure(d.toString(), false);
        assertTrue(String.valueOf(sz), sz >= 3000);
        assertTrue(DirSizes.skip("/proc/1"));
        assertFalse(DirSizes.skip("/storage/emulated/0/Download"));
        new ProcessBuilder("/bin/rm", "-rf", d.toString()).start().waitFor();
    }
}
