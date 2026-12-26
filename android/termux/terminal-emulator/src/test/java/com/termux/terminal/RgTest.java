package com.termux.terminal;

/** Các bản vá riêng của Root Guard. */
public class RgTest extends TerminalTestCase {

    /** ảnh trong terminal tắt: không cấp phát, không đổi con trỏ, chữ sau đó vẫn hiện */
    public void testImagesOff() {
        boolean was = TerminalEmulator.sImagesEnabled;
        TerminalEmulator.sImagesEnabled = false;
        try {
            withTerminalSized(10, 3);
            enterString("a\033]1337;File=inline=1:iVBORw0KGgo=\007b\033Pq#0;2;0;0;0~~@@\033\\c");
            assertLinesAre("abc       ", "          ", "          ");
            assertEquals("", mOutput.getOutputAndClear());
        } finally { TerminalEmulator.sImagesEnabled = was; }
    }

    public void testPasteDropsHiddenKeys() {
        withTerminalSized(10, 3);
        mTerminal.paste("ls\u0003\u0004\u007f\ta\r\nb\u001b[A");
        assertEquals("ls\ta\rb[A", mOutput.getOutputAndClear());
    }

    /** dòng dài bị ngắt vẫn là một liên kết; dấu câu ở cuối không dính vào */
    public void testUrlAcrossWrappedLines() {
        withTerminalSized(10, 6);
        enterString("x (https://ab.vn/q?a=(1)).\r\nend");
        RgText t = RgText.at(mTerminal, 1);
        assertEquals("https://ab.vn/q?a=(1)", t.urlAt(1, 0));
        assertEquals("https://ab.vn/q?a=(1)", t.urlAt(0, 3));
        assertNull(t.urlAt(0, 0));
        assertNull(RgText.at(mTerminal, 3).urlAt(3, 0));
        assertNull(RgText.at(mTerminal, 99));
    }

    public void testNoUrlForOtherSchemes() {
        withTerminalSized(40, 3);
        enterString("file:///data/x intent://a#b https://");
        RgText t = RgText.at(mTerminal, 0);
        for (int i = 0; i < 40; i++) assertNull(t.urlAt(0, i));
    }

    /** tìm ngược lên phần đã cuộn, chữ có dấu, chữ rộng hai cột, rồi đi xuống lại */
    public void testFind() {
        withTerminalSized(12, 3);
        enterString("Lỗi một\r\n漢字 lỗi\r\nab\r\ncd\r\nef");
        int[] a = RgText.find(mTerminal, "lỗi", null, true);
        assertEquals("-1 -1 5 7", a[0] + " " + a[1] + " " + a[2] + " " + a[3]);
        int[] b = RgText.find(mTerminal, "lỗi", a, true);
        assertEquals("-2 -2 0 2", b[0] + " " + b[1] + " " + b[2] + " " + b[3]);
        assertNull(RgText.find(mTerminal, "lỗi", b, true));
        assertEquals(-1, RgText.find(mTerminal, "LỖI", b, false)[0]);
        assertNull(RgText.find(mTerminal, "không có đâu nhé dài hơn", null, true));
    }

    /** chuỗi làm văng bản gốc */
    public void testHostileSequencesDoNotCrash() {
        for (String x : new String[]{"\033]104;x\007", "\033]104;999\007", "\033]104;1;\007", "\033]104;;;-1;5\007",
                "\033[?69h\033[5;10s\b\033H", "\033[?69h\033[5;10s\b\033[K", "\033[?69h\033[5;10s\b\033[X", "\033[?69h\033[1;10s\033[999G\u4e2d", "\033[9999b", "\033[9999S"}) {
            withTerminalSized(20, 5);
            enterString("ab" + x + "z");
        }
        withTerminalSized(5, 2);
        StringBuilder m = new StringBuilder("ab");
        for (int i = 0; i < 40; i++) m.append('\u0301');
        enterString(m.toString());
        mTerminal.getScreen().getSelectedText(5, 0, 5, 0);
    }

    /** chữ hiện trên màn hình không được tự gõ phím điều khiển vào shell */
    public void testTermcapReplyHasNoControlBytes() {
        withTerminalSized(20, 5);
        enterString("\033P+q\003\025reboot #\033\\");
        String o = mOutput.getOutputAndClear();
        assertFalse(o.contains("reboot") || o.indexOf(3) >= 0 || o.indexOf(0x15) >= 0);
        enterString("\033P+q544e\033\\");   // TN: câu hỏi hợp lệ vẫn được trả lời
        assertTrue(mOutput.getOutputAndClear().startsWith("\033P1+r544e="));
    }

    public void testGraphicsCharsNeverCopyAsNewline() {
        withTerminalSized(20, 5);
        enterString("ls\033(0hd\033(B id");
        assertEquals("ls\u2424\u240d id", mTerminal.getScreen().getSelectedText(0, 0, 19, 0));
    }

    public void testRepeatWideAndClearAreFast() {
        withTerminalSized(60, 40);
        StringBuilder b = new StringBuilder("\u4e2d");
        for (int i = 0; i < 2000; i++) b.append("\033[9999b");
        for (int i = 0; i < 200; i++) b.append("\u4e2d\033[60b\033[2J\033[9999S");
        long t = System.nanoTime();
        enterString(b.toString());
        assertTrue((System.nanoTime() - t) / 1e9 < 8);
    }

    public void testQueueNeverWaitsWhenFull() {
        ByteQueue q = new ByteQueue(8);
        assertTrue(q.offer(new byte[6], 0, 6));
        assertFalse(q.offer(new byte[3], 0, 3));
        assertTrue(q.offer(new byte[2], 0, 2));
        q.close();
        assertFalse(q.offer(new byte[1], 0, 1));
    }
}
