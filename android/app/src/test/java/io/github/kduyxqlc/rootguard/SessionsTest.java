package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class SessionsTest {
    /** đóng phiên thường phải dọn lệnh chạy ngầm của đúng phiên đó, không đụng tới thứ khác */
    @Test public void sessionIdFromStat() {
        assertEquals(777, Sessions.phienCua("812 (sleep) S 800 812 777 34816 812 4194304 1"));
        assertEquals(777, Sessions.phienCua("812 (a) b (c) 1 2 3) S 800 812 777 34816 812"));
        assertEquals(-1, Sessions.phienCua(null));
        assertEquals(-1, Sessions.phienCua(""));
        assertEquals(-1, Sessions.phienCua("812 (x) S 1"));
        assertFalse(TermClient.killable(0));
        assertFalse(TermClient.killable(-1));
        assertFalse(TermClient.killable(1));
    }

    /** "rgroot" do một tệp in ra không được mở khoá phiên root đang bị khoá */
    @Test public void rootTitleFromOutputDoesNotUnlock() {
        Sessions s = Sessions.I;
        com.termux.terminal.TerminalSession t = new com.termux.terminal.TerminalSession("/system/bin/sh", "/", new String[]{"sh"}, new String[0], 100, null);
        Sess x = new Sess(t, 99, "x");
        x.root = true; x.ready = true;
        s.all.add(x);
        Boolean cu = s.rootNow;
        try {
            s.rootNow = false;
            s.onRootShell(t);
            assertTrue(s.locked(x));
            Sess y = new Sess(new com.termux.terminal.TerminalSession("/system/bin/sh", "/", new String[]{"sh"}, new String[0], 100, null), 98, "y");
            y.ready = true;
            s.all.add(y);
            s.onRootShell(y.term);
            assertFalse(y.root);
            s.all.remove(y);
        } finally { s.all.remove(x); s.rootNow = cu; }
    }
}
