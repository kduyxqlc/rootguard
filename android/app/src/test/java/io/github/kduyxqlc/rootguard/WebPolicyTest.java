package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.kduyxqlc.rootguard.WebPolicy.Kind;
import java.io.File;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

/** luật URL / intent / chữ gửi terminal của trình duyệt (JVM thuần) */
public class WebPolicyTest {
    private static final String SELF = "io.github.kduyxqlc.rootguard";

    @Test
    public void classify() {
        assertEquals(Kind.LOAD, WebPolicy.classify("https://github.com/kduyxqlc/rootguard"));
        assertEquals(Kind.UPGRADE, WebPolicy.classify("http://example.com/x"));
        assertEquals(Kind.LOAD, WebPolicy.classify("about:blank"));
        assertEquals(Kind.LOAD, WebPolicy.classify("blob:https://github.com/1234"));
        for (String u : new String[]{"file:///sdcard/x", "content://io.github.kduyxqlc.rootguard.share/x", "javascript:alert(1)",
                "JavaScript:alert(1)", "data:text/html,<b>x", "chrome://settings", "view-source:https://a.com", "about:config",
                "blob:http://a.com/x", "ftp://a.com", "https://", "https://a.com\n.evil", "", "nocolon", "ws://a.com"})
            assertEquals(u, Kind.BLOCK, WebPolicy.classify(u));
        for (String u : new String[]{"intent://scan/#Intent;scheme=zxing;package=com.x;end", "market://details?id=com.x",
                "mailto:a@b.c", "tel:123", "tg://resolve?domain=x"})
            assertEquals(u, Kind.EXTERNAL, WebPolicy.classify(u));
    }

    @Test
    public void host() {
        assertEquals("github.com", WebPolicy.hostOf("https://GitHub.com/a?b#c"));
        assertEquals("a.com", WebPolicy.hostOf("https://user:pw@a.com:8443/x"));
        assertEquals("[::1]", WebPolicy.hostOf("https://[::1]/"));
        assertNull(WebPolicy.hostOf("https://a b.com/"));
        assertNull(WebPolicy.hostOf("file:///x"));
    }

    @Test
    public void input() {
        assertEquals("https://github.com", WebPolicy.fromInput("  github.com "));
        assertEquals("https://example.com/a", WebPolicy.fromInput("http://example.com/a"));
        assertEquals("https://example.com/a", WebPolicy.fromInput("HTTP://example.com/a"));
        assertEquals("https://a.b.co:8443/x?y", WebPolicy.fromInput("a.b.co:8443/x?y"));
        assertTrue(WebPolicy.fromInput("root guard apatch").startsWith(WebPolicy.SEARCH + "root+guard"));
        assertTrue(WebPolicy.fromInput("readme.md lỗi").startsWith(WebPolicy.SEARCH));
        assertEquals("javascript:alert(1)", WebPolicy.fromInput("javascript:alert(1)"));   // rồi classify chặn
        assertEquals(Kind.BLOCK, WebPolicy.classify(WebPolicy.fromInput("file:///data/data/x")));
        assertNull(WebPolicy.fromInput("   "));
    }

    @Test
    public void intents() {
        WebPolicy.Ext e = WebPolicy.parseExternal("intent://scan/#Intent;scheme=zxing;package=com.google.zxing.client.android;"
                + "S.browser_fallback_url=https%3A%2F%2Fexample.com%2Fz;end", SELF);
        assertFalse(e.blocked);
        assertEquals("zxing://scan/", e.data);
        assertEquals("com.google.zxing.client.android", e.pkg);
        assertEquals("https://example.com/z", e.fallback);
        // trỏ về chính app (MainActivity nhận intent từ ngoài): chặn, kể cả qua component
        assertTrue(WebPolicy.parseExternal("intent://x#Intent;scheme=a;package=" + SELF + ";end", SELF).blocked);
        assertTrue(WebPolicy.parseExternal("intent://x#Intent;scheme=a;component=" + SELF + "/.MainActivity;end", SELF).blocked);
        // intent dẫn tới file/content/javascript: chặn
        assertTrue(WebPolicy.parseExternal("intent:///sdcard/x#Intent;scheme=file;end", SELF).blocked);
        assertTrue(WebPolicy.parseExternal("intent://x#Intent;scheme=content;package=com.a.b;end", SELF).blocked);
        assertTrue(WebPolicy.parseExternal("intent://x#Intent;scheme=javascript;end", SELF).blocked);
        // fallback không phải https: bỏ
        assertNull(WebPolicy.parseExternal("intent://x#Intent;scheme=a;package=com.a.b;S.browser_fallback_url=javascript%3Aalert(1);end", SELF).fallback);
        assertNull(WebPolicy.parseExternal("intent://x#Intent;scheme=a;package=com.a.b;S.browser_fallback_url=http%3A%2F%2Fa.com;end", SELF).fallback);
        // intent://...;scheme=https -> mở ngay trong trình duyệt
        WebPolicy.Ext h = WebPolicy.parseExternal("intent://github.com/x#Intent;scheme=https;end", SELF);
        assertEquals("https://github.com/x", h.fallback);
        // gói sai định dạng bị bỏ; không gói không scheme -> chặn
        assertNull(WebPolicy.parseExternal("intent://x#Intent;scheme=a;package=a;b;end", SELF).pkg);
        assertTrue(WebPolicy.parseExternal("intent://x#Intent;end", SELF).blocked);
        WebPolicy.Ext m = WebPolicy.parseExternal("market://details?id=com.x", SELF);
        assertFalse(m.blocked);
        assertEquals("market://details?id=com.x", m.data);
        assertTrue(WebPolicy.parseExternal("javascript:alert(1)", SELF).blocked);
    }

    @Test
    public void fileNames() {
        assertEquals("passwd", WebPolicy.safeFileName("../../etc/passwd"));
        assertEquals("a.zip", WebPolicy.safeFileName("..\\..\\a.zip"));
        assertEquals("bashrc", WebPolicy.safeFileName(".bashrc"));
        assertEquals("evilgpj.apk", WebPolicy.safeFileName("evil\u202Egpj.apk"));
        assertEquals("download.bin", WebPolicy.safeFileName("\u0000\n"));
        String longName = new String(new char[300]).replace('\0', 'a') + ".zip";
        String r = WebPolicy.safeFileName(longName);
        assertTrue(r.length() <= 120 && r.endsWith(".zip"));
    }

    @Test
    public void terminal() {
        assertEquals("pkg install git", WebPolicy.forTerminal("$ pkg install git\n"));
        assertEquals("cd /x ; make ; make install", WebPolicy.forTerminal("cd /x\n\n# build\nmake\nmake install\n"));
        assertEquals("curl -L https://a.com/x -o x", WebPolicy.forTerminal("curl -L https://a.com/x \\\n  -o x"));
        assertEquals("if [ -f a ]; then echo y ; fi", WebPolicy.forTerminal("if [ -f a ]; then\n  echo y\nfi"));
        assertEquals("a && b", WebPolicy.forTerminal("a &&\nb"));
        assertEquals("f() { echo hi ; }", WebPolicy.forTerminal("f() {\n echo hi\n}"));
        // không bao giờ còn xuống dòng/ký tự điều khiển (không tự chạy, không thoát chế độ dán)
        String t = WebPolicy.forTerminal("echo a\r\nrm -rf x\u001b[201~\u0007\nls\u200b\u202e");
        assertFalse(t.contains("\n") || t.contains("\r") || t.contains("\u001b") || t.contains("\u0007") || t.contains("\u200b") || t.contains("\u202e"));
        assertEquals("echo a ; rm -rf x[201~ ; ls", t);
        assertEquals("", WebPolicy.forTerminal("\n# only comment\n$\n"));
        assertFalse(WebPolicy.forTerminal("echo x \\").endsWith("\\"));
    }

    @Test
    public void downloadPaths() {
        assertEquals("/storage/emulated/0/Download/RootGuard/a.zip", WebPolicy.downloadPath("/storage/emulated/0/Download/RootGuard/a.zip"));
        assertNull(WebPolicy.downloadPath("/storage/emulated/0/Download/../../../data/adb/x.zip"));
        assertNull(WebPolicy.downloadPath("/data/adb/modules/x.zip"));
        assertNull(WebPolicy.downloadPath("/storage/emulated/0/Download/a\n.zip"));
        assertNull(WebPolicy.downloadPath("/storage/emulated/0/Download/"));
        assertNull(WebPolicy.downloadPath(null));
    }

    @Test
    public void fwParse() {
        java.util.Map<String, Fw.Entry> m = Fw.parse("10123\tcom.example.bad\tq\n10200\t-\t\nbad line\n10300\tx;rm\t\n");
        assertTrue(m.get("com.example.bad").quarantine && m.get("com.example.bad").uid == 10123);
        assertTrue(m.containsKey("uid:10200") && m.containsKey("uid:10300"));
        assertEquals(3, m.size());
    }

    /** WebView chỉ ở tiến trình ":web"; không export; tiến trình chính không có process riêng; chỉ https */
    @Test
    public void manifest() throws Exception {
        File f = new File("src/main/AndroidManifest.xml");
        if (!f.isFile()) f = new File("app/src/main/AndroidManifest.xml");
        String m = new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        int i = m.indexOf("android:name=\".WebActivity\"");
        assertTrue(i > 0);
        String web = m.substring(i, m.indexOf("</activity>", i));
        assertTrue(web.contains("android:process=\":web\""));
        assertTrue(web.contains("android:exported=\"false\""));
        int pi = m.indexOf("android:name=\".PrivateWebActivity\"");
        String pv = m.substring(pi, m.indexOf("/>", pi));
        assertTrue(pv.contains("android:process=\":webp\"") && pv.contains("android:exported=\"false\""));
        assertTrue(m.contains("<service android:name=\".ScanService\" android:exported=\"false\" />"));
        int j = m.indexOf("android:name=\".MainActivity\"");
        String main = m.substring(j, m.indexOf("</activity>", j));
        assertFalse(main.contains("android:process"));
        assertTrue(m.contains("android:usesCleartextTraffic=\"false\""));
        String nsc = new String(java.nio.file.Files.readAllBytes(new File(f.getParentFile(), "res/xml/network_security_config.xml").toPath()), StandardCharsets.UTF_8);
        assertTrue(nsc.contains("cleartextTrafficPermitted=\"false\"") && !nsc.contains("src=\"user\""));
        // không lớp nào ngoài WebActivity/WebBridge chạm android.webkit (trừ MimeTypeMap)
        File dir = new File(f.getParentFile(), "java/io/github/kduyxqlc/rootguard");
        for (File s : dir.listFiles()) {
            String n = s.getName();
            if (n.equals("WebActivity.java") || n.equals("WebBridge.java") || n.equals("PrivateWebActivity.java")) continue;
            String src = new String(java.nio.file.Files.readAllBytes(s.toPath()), StandardCharsets.UTF_8);
            assertFalse(n, src.replace("android.webkit.MimeTypeMap", "").contains("android.webkit"));
        }
    }
}
