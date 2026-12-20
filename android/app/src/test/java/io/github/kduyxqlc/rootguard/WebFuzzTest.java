package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.*;
import org.junit.Test;

/** Địa chỉ / tên tệp / lệnh "hiểm" mà trang web có thể đưa vào trình duyệt. */
public class WebFuzzTest {
    @Test public void dangerousSchemesNeverLoad() {
        String[] bad = {"javascript:alert(1)", "JaVaScRiPt:alert(1)", " javascript:alert(1)", "data:text/html,<script>x</script>",
                "file:///data/data/io.github.kduyxqlc.rootguard/files/web_token", "content://io.github.kduyxqlc.rootguard.share/x",
                "view-source:https://a.com", "chrome://settings", "about:config", "jar:file:///x!/y",
                "intent://x#Intent;component=io.github.kduyxqlc.rootguard/.MainActivity;end", "http://example.com"};
        for (String u : bad) {
            WebPolicy.Kind k = WebPolicy.classify(u);
            System.out.println(k + "  <- " + u);
            assertNotEquals(u, WebPolicy.Kind.LOAD, k);
        }
    }
    @Test public void normalSitesLoad() {
        for (String u : new String[]{"https://www.google.com/search?q=module", "https://github.com/x/y/releases/download/v1/a.zip",
                "https://xn--80ak6aa92e.com/"})
            assertEquals(u, WebPolicy.Kind.LOAD, WebPolicy.classify(u));
    }
    /** tên miền Unicode thô (dễ giả mạo kiểu "аpple.com" chữ Kirin) bị chặn; WebView tự đưa liên kết thật về dạng xn-- */
    @Test public void rawUnicodeHostBlocked() {
        assertNotEquals(WebPolicy.Kind.LOAD, WebPolicy.classify("https://例え.jp/"));
        assertNotEquals(WebPolicy.Kind.LOAD, WebPolicy.classify("https://аpple.com/"));
    }
    @Test public void typedInput() {
        assertTrue(WebPolicy.fromInput("google.com").startsWith("https://google.com"));
        assertTrue(WebPolicy.fromInput("magisk module zygisk").contains("search?q=magisk+module+zygisk"));
        assertEquals("https://a.com/x", WebPolicy.fromInput("http://a.com/x"));
        String j = WebPolicy.fromInput("javascript:alert(1)");
        assertNotEquals(WebPolicy.Kind.LOAD, WebPolicy.classify(j));
    }
    @Test public void hostileFileNames() {
        String[] names = {"../../../../data/adb/service.d/x.sh", "..", ".", "/etc/passwd", "a\u202Egnp.sh", "a\u0000b.zip",
                "con.zip", "x".repeat(400) + ".zip", "mod ule$(id).zip", "\n.zip", "évil模块.zip"};
        for (String n : names) {
            String s = WebPolicy.safeFileName(n);
            System.out.println("[" + s + "] <- " + n.replace("\n", "\\n").replace("\0", "\\0"));
            assertNotNull(s);
            assertFalse(n, s.contains("/") || s.contains("\0") || s.contains("\n") || s.equals("..") || s.equals(".") || s.isEmpty());
            assertFalse(n, s.indexOf('\u202E') >= 0);
            assertTrue(n, s.length() <= 255);
        }
    }
    @Test public void pastedCommandsAreDefused() {
        String t = WebPolicy.forTerminal("echo hi\u200b\u202e; rm -rf /\r\n$ ls\n\u001b[31mred\u0007\nwhoami\n");
        System.out.println("[" + t.replace("\n", "\\n") + "]");
        assertFalse(t.contains("\n") && t.endsWith("\n"));
        for (char c : t.toCharArray()) assertTrue("ctl " + (int) c, c >= 0x20 && c != 0x7f && c != 0x202e && c != 0x200b);
    }
    @Test public void downloadPathsConfined() {
        assertNull(WebPolicy.downloadPath("/sdcard/Download/../../data/adb/x.zip"));
        assertNull(WebPolicy.downloadPath("/sdcard/Download/RootGuard/a.zip\n; reboot"));
        assertNull(WebPolicy.downloadPath("/data/adb/modules/x.zip"));
        assertNotNull(WebPolicy.downloadPath("/storage/emulated/0/Download/RootGuard/a.zip"));
    }
}
