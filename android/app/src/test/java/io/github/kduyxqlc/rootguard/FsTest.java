package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * Tab Tệp: dựng đối số, trích dẫn, đọc kết quả, và chạy tập lệnh cố định thật (sh của máy dựng) với tên tệp lạ.
 * Lưu ý: máy dựng dùng GNU stat/tar, trên điện thoại là toybox - định dạng stat -c giống nhau.
 */
public class FsTest {
    private Path tmp;
    private String dir;

    @Before
    public void setUp() throws Exception {
        Fs.SH = "/bin/sh";
        tmp = Files.createTempDirectory("rgfs");
        dir = tmp.toRealPath().toString();
    }

    @After
    public void tearDown() throws Exception {
        new ProcessBuilder("/bin/rm", "-rf", dir).start().waitFor();
    }

    private void write(String rel, String body) throws Exception {
        // qua tập lệnh (UTF-8), không qua java.io: JVM của máy dựng có thể không dùng UTF-8 cho tên tệp
        File f = new File(dir, rel);
        f.getParentFile().mkdirs();
        Fs.Result r = Fs.run(false, body.getBytes(StandardCharsets.UTF_8), 1024, "newout", dir + "/" + rel);
        assertTrue(r.err, r.ok());
    }

    private static final String[] WEIRD = {"a b", "$(touch PWNED)", "-rf", "it's", "q\"uote", "back\\slash", "`id`", "ừ tiếng Việt", "*"};

    @Test
    public void scriptIsConstantAndArgsAreData() {
        assertTrue(Fs.SCRIPT.indexOf('\'') < 0);
        String[] c = Fs.command(true);
        assertEquals("/system/bin/env", c[0]);
        assertEquals("-i", c[1]);
        assertEquals("/system/bin/su", c[3]);
        assertTrue(c[5].contains("/system/bin/env -i") && c[5].contains("/system/bin/sh -c '" + Fs.SCRIPT + "' rgfs"));
        // lệnh su không bao giờ chứa đường dẫn: chỉ có tập lệnh cố định
        String[] c2 = Fs.command(true);
        assertEquals(c[5], c2[5]);
        byte[] r = Fs.request("x".getBytes(StandardCharsets.UTF_8), "ls", "/a b", "it's");
        assertEquals("3\nls\n/a b\nit's\nx", new String(r, StandardCharsets.UTF_8));
        for (String bad : new String[]{"/a\nb", "/a\rb", "/a\0b"}) {
            try { Fs.request(null, "ls", bad); throw new AssertionError("accepted " + bad); } catch (IllegalArgumentException ok) { }
            assertNotNull(Fs.check(bad));
        }
        Fs.Result res = Fs.run(false, null, 1024, "ls", "/a\nb", "0", "10");
        assertEquals(92, res.code);
    }

    @Test
    public void pathHelpers() {
        assertEquals("/a/c", Fs.norm("/a/./b/../c/"));
        assertEquals("/", Fs.norm("/../.."));
        assertNull(Fs.norm("rel/x"));
        assertEquals("/x", Fs.join("/", "x"));
        assertEquals("/a", Fs.parent("/a/b"));
        assertEquals("/", Fs.parent("/a"));
        assertTrue(Fs.critical("/data/adb/") && Fs.critical("/sdcard") && Fs.critical("/storage/emulated/0/../0"));
        assertFalse(Fs.critical("/data/adb/modules/x"));
        assertTrue(Fs.nameOk("a b.zip") && !Fs.nameOk("a/b") && !Fs.nameOk("..") && !Fs.nameOk("a\nb") && !Fs.nameOk(""));
        assertTrue(Fs.modeOk("755") && Fs.modeOk("0644") && !Fs.modeOk("8") && !Fs.modeOk("u+x"));
        assertEquals("rwxr-x---", Fs.rwx("750"));
        assertEquals("'it'\\''s'", Fs.sq("it's"));
        assertEquals("tgz", Fs.archiveKind("M.TAR.GZ"));
        assertEquals("zip", Fs.archiveKind("m.apk"));
        assertNull(Fs.archiveKind("m.txt"));
        assertEquals("mod", Fs.stripArchiveExt("mod.tar.gz"));
        assertTrue(Fs.unsafeEntry("../x") && Fs.unsafeEntry("/etc/x") && Fs.unsafeEntry("a/../../x") && Fs.unsafeEntry("a\\..\\x"));
        assertFalse(Fs.unsafeEntry("a/..b/x"));
        assertTrue(Fs.lockedHint("/data/adb/modules/x", "rm: Permission denied"));
        assertFalse(Fs.lockedHint("/sdcard/x", "Permission denied"));
        assertEquals("1.5 KB", Fs.human(1536));
    }

    @Test
    public void parsers() {
        Fs.Listing l = Fs.parseLs("41ed/4096/1700000000/755/root/root/./d\nLD/ln\na1ff/3/1700000001/777/u0/u0/./ln\n"
                + "81a4/12/1700000002/644/u0/u0/./a/b\n81a4/12/1700000002/644/u0/u0/./x/y z\nMORE/\nSKIP/2\n");
        assertEquals(2, l.entries.size());   // "a/b" bị loại (tên không chứa /)
        assertTrue(l.more);
        assertEquals(2, l.skipped);
        assertTrue(l.entries.get(0).isDir());
        assertTrue(l.entries.get(1).type == 'l' && l.entries.get(1).isDir());
        assertNull(Fs.parseStat("garbage"));
        String unzip = "Archive:  m.zip\n  Length      Date    Time    Name\n---------  ---------- -----   ----\n"
                + "      120  2024-01-02 10:00   module.prop\n        0  2024-01-02 10:00   system/\n"
                + "       12  01-02-2024 10:00   ../evil\n---------                     -------\n      132                     3 files\n";
        List<String> n = Fs.parseZipList(unzip);
        assertEquals(3, n.size());
        assertEquals("module.prop", n.get(0));
        assertEquals("../evil", n.get(2));
        assertTrue(Fs.tarHasLinks("-rw-r--r-- 0/0 1 a\nlrwxrwxrwx 0/0 0 b -> /etc\n"));
        assertFalse(Fs.tarHasLinks("-rw-r--r-- 0/0 1 a\ndrwxr-xr-x 0/0 0 d/\n"));
        assertTrue(Fs.statIsDir("41ed/1/2/755/r/r/0/0/2\nCTX/?\nDIR/\n"));
        List<Fs.Entry> es = new ArrayList<>(Fs.parseLs("81a4/5/3/644/u/u/./b\n81a4/9/1/644/u/u/./A\n41ed/0/2/755/u/u/./z\n").entries);
        io.github.kduyxqlc.rootguard.Files.sortEntries(es, 0);
        assertEquals("z", es.get(0).name);   // thư mục trước
        assertEquals("A", es.get(1).name);
        io.github.kduyxqlc.rootguard.Files.sortEntries(es, 2);
        assertEquals("A", es.get(1).name);   // lớn trước
        io.github.kduyxqlc.rootguard.Files.sortEntries(es, 3);
        assertEquals("b", es.get(1).name);   // mới trước
    }

    @Test
    public void listingWithWeirdNames() throws Exception {
        for (String w : WEIRD) write(w, "x");
        write(".hidden", "h");
        write("sub/inner", "i");
        new ProcessBuilder("/bin/sh", "-c", "printf n > \"$1/nl\nname\"", "sh", dir).start().waitFor();
        Files.createSymbolicLink(new File(dir, "lnk").toPath(), new File(dir, "sub").toPath());
        Fs.Result r = Fs.run(false, null, 1 << 20, "ls", dir, "0", "5000");
        assertEquals(r.err, 0, r.code);
        Fs.Listing l = Fs.parseLs(r.out);
        List<String> names = new ArrayList<>();
        for (Fs.Entry e : l.entries) names.add(e.name);
        for (String w : WEIRD) assertTrue(w + " in " + names, names.contains(w));
        assertFalse(names.contains(".hidden"));
        assertEquals(1, l.skipped);
        assertFalse(new File(dir, "PWNED").exists());
        Fs.Entry lk = null;
        for (Fs.Entry e : l.entries) if (e.name.equals("lnk")) lk = e;
        assertTrue(lk != null && lk.type == 'l' && lk.isDir());
        // ẩn + giới hạn số mục
        l = Fs.parseLs(Fs.run(false, null, 1 << 20, "ls", dir, "1", "3").out);
        assertTrue(l.more);
        assertEquals(3, l.entries.size());
        l = Fs.parseLs(Fs.run(false, null, 1 << 20, "ls", dir, "1", "5000").out);
        boolean hid = false;
        for (Fs.Entry e : l.entries) hid |= e.name.equals(".hidden");
        assertTrue(hid);
        assertEquals(2, Fs.run(false, null, 1024, "ls", dir + "/nope", "0", "10").code);
    }

    @Test
    public void operations() throws Exception {
        write("t/$(touch PWNED) it's", "hello");
        write("keep/secret", "s");
        String t = dir + "/t";
        String f = t + "/$(touch PWNED) it's";
        // đọc / ghi / sha
        assertEquals("hel", Fs.run(false, null, 1024, "read", f, "3").out);
        assertTrue(Fs.run(false, "nội dung\n".getBytes(StandardCharsets.UTF_8), 1024, "write", f).ok());
        assertEquals("nội dung\n", new String(Files.readAllBytes(new File(f).toPath()), StandardCharsets.UTF_8));
        assertEquals(64, Fs.run(false, null, 1024, "sha", f).out.trim().length());
        // mkdir / touch không đè
        assertTrue(Fs.run(false, null, 1024, "mkdir", t + "/-n d").ok());
        assertEquals(17, Fs.run(false, null, 1024, "mkdir", t + "/-n d").code);
        assertTrue(Fs.run(false, null, 1024, "touch", t + "/new").ok());
        assertEquals(17, Fs.run(false, null, 1024, "touch", f).code);
        // đổi tên, chép, chuyển (không đè)
        assertTrue(Fs.run(false, null, 1024, "rename", t + "/new", t + "/-new 2").ok());
        assertTrue(Fs.run(false, null, 1024, "cp", t + "/-n d", f, t + "/-new 2").ok());
        assertTrue(new File(t + "/-n d/-new 2").isFile());
        Fs.Result ex = Fs.run(false, null, 1024, "cp", t + "/-n d", f);
        assertEquals(17, ex.code);
        assertTrue(ex.err.startsWith("EXISTS"));
        assertTrue(Fs.run(false, null, 1024, "mv", dir, t + "/-new 2").ok());
        assertTrue(new File(dir, "-new 2").isFile() && !new File(t, "-new 2").exists());
        // xoá liên kết: chỉ xoá chính nó, không xoá nơi nó trỏ tới
        Files.createSymbolicLink(new File(t, "ln").toPath(), new File(dir, "keep").toPath());
        assertTrue(Fs.run(false, null, 1024, "rm", t + "/ln").ok());
        assertTrue(new File(dir, "keep/secret").isFile());
        // stat
        Fs.Result st = Fs.run(false, null, 4096, "stat", t);
        assertTrue(st.ok() && Fs.statIsDir(st.out));
        assertFalse(Fs.statIsDir(Fs.run(false, null, 4096, "stat", f).out));
        assertTrue(Fs.run(false, null, 1024, "chmod", "600", f).ok());
        assertTrue(Fs.run(false, null, 4096, "stat", f).out.split("/")[3].equals("600"));
        // tar + liệt kê + giải nén
        assertTrue(Fs.run(false, null, 4096, "tar", t, dir + "/o.tar.gz", "./-n d", "./" + new File(f).getName()).ok());
        assertEquals(17, Fs.run(false, null, 4096, "tar", t, dir + "/o.tar.gz", "./-n d").code);
        Fs.Result tn = Fs.run(false, null, 65536, "tnames", dir + "/o.tar.gz");
        assertTrue(tn.out, tn.out.contains("-n d/-new 2"));
        for (String n : tn.out.split("\n")) assertFalse(Fs.unsafeEntry(n));
        assertTrue(Fs.run(false, null, 4096, "untar", dir + "/o.tar.gz", dir + "/x y").ok());
        assertTrue(new File(dir + "/x y/-n d/-new 2").isFile());
        // files (cho zip): F/ và D/
        Fs.Result fl = Fs.run(false, null, 65536, "files", t, "./-n d");
        assertTrue(fl.out, fl.out.contains("D/./-n d\n") && fl.out.contains("F/./-n d/-new 2\n"));
        // xoá đệ quy
        assertTrue(Fs.run(false, null, 1024, "rm", t + "/-n d", f).ok());
        assertFalse(new File(t + "/-n d").exists());
        assertFalse(new File(dir, "PWNED").exists());
        assertFalse(new File(t, "PWNED").exists());
        assertEquals(91, Fs.run(false, null, 1024, "bogus").code);
    }

    @Test
    public void installCommandQuotesPath() throws Exception {
        String p = "/sdcard/Download/$(id) it's.zip";
        String cmd = io.github.kduyxqlc.rootguard.Files.installCmd(p, "Cài? ", "lỗi 'x'");
        // v2.28: chép vào thư mục chỉ root đọc, quét và cài đúng bản chép (rguard modinstall)
        assertEquals("rguard modinstall " + Fs.sq(p), cmd);
        // chạy thử với rguard giả: đường dẫn đến nguyên vẹn, không bị shell phân tích
        String stub = "rguard() { printf 'MI<%s>\\n' \"$2\"; }\n" + cmd + "\n";
        Process pr = new ProcessBuilder("/bin/sh", "-c", stub).start();
        String out = new String(pr.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        pr.waitFor();
        assertTrue(out, out.contains("MI<" + p + ">"));
    }

    /** hàm tiện ích terminal: bản trong app (shell thường) và trong rg (shell root) phải giống hệt */
    @Test
    public void helpersSameInBothShells() throws Exception {
        File rg = new File("../../modules/root_guard/bin/rg");
        if (!rg.isFile()) rg = new File("../modules/root_guard/bin/rg");
        String s = new String(Files.readAllBytes(rg.toPath()), StandardCharsets.UTF_8);
        int a = s.indexOf("# rg-helpers-begin"), b = s.indexOf("# rg-helpers-end");
        assertTrue(a > 0 && b > a);
        String inRg = s.substring(a, b + "# rg-helpers-end".length()) + "\n";
        assertEquals(Tools.HELPERS, inRg);
        // chạy được bằng sh, và x/pack/sha hoạt động với tên có dấu cách
        write("in dir/a b.txt", "hi");
        String sc = Tools.HELPERS + "cd \"$1\" && pack 'o k.tar.gz' 'in dir' && x 'o k.tar.gz' out && sha 'out/in dir/a b.txt' && fm 'no such'; echo rc=$?";
        Process pr = new ProcessBuilder("/bin/sh", "-c", sc, "sh", dir).redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        pr.waitFor();
        assertTrue(out, out.contains("out/in dir/a b.txt") && out.contains("not found") && out.contains("rc=1"));
    }

    @Test
    public void avScanCommand() {
        assertEquals("rguard av scan 'com.a' '/sdcard/a '\\''b|.apk'", io.github.kduyxqlc.rootguard.Files.avScanCmd(java.util.Arrays.asList("com.a", "/sdcard/a 'b|.apk")));
        assertNull(io.github.kduyxqlc.rootguard.Files.avScanCmd(new java.util.ArrayList<>()));
        java.util.List<String> many = new java.util.ArrayList<>();
        for (int i = 0; i < 300; i++) many.add("com.example.app" + i);
        assertNull(io.github.kduyxqlc.rootguard.Files.avScanCmd(many));   // quá dài: báo người dùng, không cắt bớt
    }

    @Test
    public void controlCharsInNames() {
        assertTrue(Fs.hasControl("a\u0003b.zip"));
        assertTrue(Fs.hasControl("a\rreboot\r.zip"));
        assertTrue(Fs.hasControl("a\u001b[A"));
        assertFalse(Fs.hasControl("rguard scan '/sdcard/tệp có dấu [1].zip'"));
    }

    @Test
    public void promptAndUpdate() {
        for (String x : new String[]{"root:~# ", "root:~# rgua", "bash-5.2$ ", "NX659J:/ $ ls -", "1|NX659J:/ # "}) assertTrue(x, TermClient.hasPrompt(x));
        for (String x : new String[]{"Vẫn chạy? Gõ \"chay\" để chạy: ", "Cập nhật ngay? [y/n] ", "  ClamAV 12/47 ", "", "[OK] xong"}) assertFalse(x, TermClient.hasPrompt(x));
        String u = "UPDATE_AVAILABLE module=v2.37.0 kpm=- app=0.14.0 tag=v0.30.0\ntime=1\n";
        assertTrue(MainActivity.updatePending(u, "v2.36.0", "0.14.0"));
        assertFalse(MainActivity.updatePending(u, "v2.37.0", "0.14.0"));   // đã cài xong: tắt nút
        assertFalse(MainActivity.updatePending("UPDATE_NONE tag=v0.30.0\n", "v1", "1"));
        assertFalse(MainActivity.updatePending(null, "v1", "1"));
        // RootGuardK mới: thẻ riêng, không bao giờ bật nút cài
        String k = "UPDATE_AVAILABLE module=- kpm=0.19.1 app=- tag=v0.35.0\ntime=1\n";
        assertFalse(MainActivity.updatePending(k, "v2.41.0", "0.18.0"));
        assertEquals("new", MainActivity.kpmNews(k + "kf=0.19.0\n", "0.19.0")[1]);
        assertEquals("got", MainActivity.kpmNews(k + "kd=1\nkf=0.19.0\n", "0.19.0")[1]);
        assertEquals("try", MainActivity.kpmNews(k + "kd=1\nkf=0.19.0\n", "0.19.1")[1]);
        assertNull(MainActivity.kpmNews(k + "kd=1\nkf=0.19.1\n", "0.19.1"));
        assertNull(MainActivity.kpmNews(u, "0.19.0"));
        assertNull(MainActivity.kpmNews(null, null));
        // app tự hỏi GitHub: cổng đóng, rguard chưa gửi gì vẫn biết có bản mới
        String D = "https://github.com/kduyxqlc/rootguard/releases/download/v0.35.0/";
        String js = "{\"tag_name\": \"v0.35.0\",\"assets\":[{\"browser_download_url\":\"" + D + "root_guard_v2.41.0.zip\"},{\"browser_download_url\":\"" + D
                + "RootGuardK-0.20.0.kpm\"},{\"browser_download_url\":\"" + D + "RootGuard_app_0.18.0.apk\"},{\"browser_download_url\":\"https://evil.example/RootGuard_app_9.9.9.apk\"}]}";
        String rel = UpdCheck.parse(js);
        assertEquals("v0.35.0 v2.41.0 0.20.0 0.18.0", rel);
        assertEquals(rel, UpdCheck.parse(js.replace("]}", ",{\"browser_download_url\":\"" + D + "RootGuard_tools_0.1.0.apk\"}]}")));   // app Tools không còn được mời cài
        String own = UpdCheck.line(rel, "v2.40.0", "0.19.0", "0.17.1");
        assertEquals("UPDATE_AVAILABLE module=v2.41.0 kpm=0.20.0 app=0.18.0 tag=v0.35.0", own);
        assertTrue(MainActivity.updatePending(own, "v2.40.0", "0.17.1"));
        assertNull(UpdCheck.line(rel, "v2.41.0", "0.20.0", "0.18.0"));
        assertNull(UpdCheck.line(rel, "v2.42.0", null, "0.18.1"));                  // bản đang dùng mới hơn, hoặc không cài KPM: không báo
        assertNull(UpdCheck.parse("<html>"));
        assertTrue(UpdCheck.newer("0.10.0", "0.9.9") && !UpdCheck.newer("0.9.9", "0.10.0") && !UpdCheck.newer("1.0", null));
        String onlyK = UpdCheck.line(rel, "v2.41.0", "0.19.0", "0.18.0");
        assertEquals("new", MainActivity.kpmNews("UPDATE_NONE tag=v0.34.0\nkf=0.19.0\n", onlyK, "0.19.0")[1]);
        assertNull(MainActivity.kpmNews("UPDATE_NONE tag=v0.34.0\nkf=0.20.0\n", onlyK, "0.19.0"));     // đã Install, chờ khởi động lại
        assertEquals("got", MainActivity.kpmNews(k.replace("0.19.1", "0.20.0") + "kd=1\nkf=0.19.0\n", onlyK, "0.19.0")[1]);  // rguard biết đã tải rồi
    }

    @Test
    public void writeKeepsOldFileWhenItCannotFinish() throws Exception {
        java.nio.file.Path d = java.nio.file.Files.createTempDirectory("rgwr");
        java.nio.file.Path f = d.resolve("a.txt");
        java.nio.file.Files.write(f, "cu".getBytes(StandardCharsets.UTF_8));
        assertTrue(Fs.run(false, "mới".getBytes(StandardCharsets.UTF_8), 1024, "write", f.toString()).ok());
        assertEquals("mới", new String(java.nio.file.Files.readAllBytes(f), StandardCharsets.UTF_8));
        try (java.util.stream.Stream<java.nio.file.Path> l = java.nio.file.Files.list(d)) { assertEquals(1, l.count()); }   // không sót tệp tạm
        // tệp nén đã có: "newout" phải từ chối, không đụng tệp cũ
        assertEquals(17, Fs.run(false, new byte[200000], 1024, "newout", f.toString()).code);
        assertEquals("mới", new String(java.nio.file.Files.readAllBytes(f), StandardCharsets.UTF_8));
    }

    /** app Tools hỏi cổng: bên nào mới hơn (gate.txt do rguard gửi, hay lần app tự mở / đóng) thì tin bên đó */
    @Test
    public void gateLinkTrustsTheNewerSide() {
        java.util.Map<String, String> g = new java.util.HashMap<>();
        g.put("state", "open"); g.put("time", "1000"); g.put("left", "600");
        assertEquals("open", GateLink.pick(g, null, 0, 0, 1_100_000L)[0]);
        assertEquals(1_600_000L, GateLink.pick(g, null, 0, 0, 1_100_000L)[1]);
        assertEquals("closed", GateLink.pick(g, null, 0, 0, 1_700_000L)[0]);
        assertEquals("closed", GateLink.pick(g, "closed", 0, 1_050_000L, 1_100_000L)[0]);
        assertEquals(9_000_000L, GateLink.pick(g, "open", 9_000_000L, 1_050_000L, 1_700_000L)[1]);
        assertEquals("open", GateLink.pick(g, "closed", 0, 900_000L, 1_100_000L)[0]);
        g.put("state", "off");
        assertEquals("off", GateLink.pick(g, "open", 9_000_000L, 1_050_000L, 1_100_000L)[0]);
        // SukiSU: nạp KPM bằng tay sau khi rguard đã báo "chưa có cổng"
        assertTrue(GateLink.lostNow(g, 1_050_000L, 1_100_000L, 900_000L));
        assertFalse(GateLink.lostNow(g, 950_000L, 1_100_000L, 900_000L));      // rguard đã báo lại sau đó
        assertFalse(GateLink.lostNow(g, 1_050_000L, 1_100_000L, 1_060_000L));  // đã khởi động lại
        g.put("state", "closed");
        assertFalse(GateLink.lostNow(g, 1_050_000L, 1_100_000L, 900_000L));
    }
}
