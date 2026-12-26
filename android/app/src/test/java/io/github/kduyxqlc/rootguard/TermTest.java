package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.*;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalSession;
import com.termux.terminal.TextStyle;
import com.termux.view.TerminalView;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/** Trang Terminal với phiên giả (không chạy shell thật): theme, gõ tiếng Việt, cuộn, dán, tìm, liên kết. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 30, qualifiers = "vi-w411dp-h891dp-xxhdpi")
public class TermTest {
    private ToolsActivity a;
    private TermPane p;
    private TerminalSession s;
    private TerminalEmulator e;
    private TerminalView v;

    private static Field f(Class<?> c, String n) throws Exception { Field x = c.getDeclaredField(n); x.setAccessible(true); return x; }

    @Before public void setUp() {
        Sessions.I.all.clear(); Sessions.I.cur = null; Sessions.I.fails = 3; Sessions.I.rootNow = null;
        org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences(ThemeSpec.PREFS, 0).edit().clear().commit();
    }

    /** mở trang Terminal rồi gắn một phiên không có tiến trình thật */
    private void open() throws Exception {
        android.content.Intent i = new android.content.Intent(org.robolectric.RuntimeEnvironment.getApplication(), ToolsActivity.class).putExtra(App.MO, CongCu.SYS);
        a = Robolectric.buildActivity(ToolsActivity.class, i).setup().get();
        ShadowLooper.idleMainLooper();
        Sessions.I.fails = 3;
        View[] pages = (View[]) f(ToolsActivity.class, "pages").get(a);
        for (int k = 0; k < pages.length; k++) pages[k].setVisibility(k == ToolsActivity.TERM ? View.VISIBLE : View.GONE);
        a.page = ToolsActivity.TERM;
        p = (TermPane) f(ToolsActivity.class, "term").get(a);
        v = p.termView;
        layout();
        s = new TerminalSession("/system/bin/sh", "/", new String[0], new String[0], 2000, p.termClient);
        Object r = f(TerminalView.class, "mRenderer").get(v);
        float fw = f(r.getClass(), "mFontWidth").getFloat(r);
        int ls = f(r.getClass(), "mFontLineSpacing").getInt(r), as = f(r.getClass(), "mFontLineSpacingAndAscent").getInt(r);
        e = new TerminalEmulator(s, (int) (v.getWidth() / fw), (v.getHeight() - as) / ls, (int) fw, ls, 2000, p.termClient);
        f(TerminalSession.class, "mEmulator").set(s, e);
        f(TerminalSession.class, "mShellPid").setInt(s, 4242);
        f(TermPane.class, "session").set(p, s);
        f(TerminalView.class, "mTermSession").set(v, s);
        v.mEmulator = e;
        Sess x = new Sess(s, 1, "1");
        x.root = true;
        Sess y = new Sess(new TerminalSession("/system/bin/sh", "/", new String[0], new String[0], 2000, p.termClient), 2, "2");
        Sessions.I.all.add(x); Sessions.I.all.add(y);
        Sessions.I.cur = x;
        a.changed();
        ((View) f(ToolsActivity.class, "lock").get(a)).setVisibility(View.GONE);
    }
    private void layout() {
        View root = a.getWindow().getDecorView();
        root.measure(View.MeasureSpec.makeMeasureSpec(1233, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2673, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 1233, 2673);
        ShadowLooper.idleMainLooper();
    }
    private void out(String t) { byte[] b = t.getBytes(StandardCharsets.UTF_8); e.append(b, b.length); v.onScreenUpdated(); }
    /** những gì đã gửi tới shell */
    private String sent() throws Exception {
        Object q = f(TerminalSession.class, "mTerminalToProcessIOQueue").get(s);
        byte[] b = new byte[4096];
        java.lang.reflect.Method m = q.getClass().getDeclaredMethod("read", byte[].class, boolean.class);
        m.setAccessible(true);
        int n = (Integer) m.invoke(q, b, false);
        return n <= 0 ? "" : new String(b, 0, n, StandardCharsets.UTF_8);
    }
    /** shell xử lý xoá lùi như readline: mỗi 0x7f bỏ một ký tự */
    private static String line(String sent) {
        StringBuilder o = new StringBuilder();
        int c = 0;
        for (int i = 0; i < sent.length(); i++) {
            char x = sent.charAt(i);
            if (x == 0x7f) { if (c > 0) o.deleteCharAt(--c); }
            else if (x == 0x1b && i + 2 < sent.length()) { i += 2; if (sent.charAt(i) == 'D') c--; else if (sent.charAt(i) == 'C') c++; }
            else o.insert(c++, x);
        }
        return o.toString();
    }

    @Test public void themesAreComplete() {
        assertEquals(13, TermTheme.ALL.length);   // 12 của NewTerm + mặc định
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (TermTheme t : TermTheme.ALL) {
            assertTrue(ids.add(t.id));
            assertTrue(t.name + " chữ thường", TermTheme.contrast(t.fg, t.bg) >= 3.0);
            int[] c = t.ansi16();
            for (int i = 1; i < 15; i++) assertTrue(t.name + " màu " + i, TermTheme.contrast(c[i], t.bg) >= 3.0);
        }
        assertEquals(0xFF0000FF, TermTheme.readable(0xFF0000FF, 0xFFFFFFFF, 3));   // đủ rõ thì giữ nguyên
    }

    @Test public void themeReachesOpenSessions() throws Exception {
        TermTheme.prefs(org.robolectric.RuntimeEnvironment.getApplication()).edit().putString(TermTheme.KEY, "kirb").putString(TermFont.KEY, "system").commit();
        open();
        p.applyTheme();
        assertEquals(0xFF0F0F0F, e.mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND]);
        assertEquals(0xFF00DB00, e.mColors.mCurrentColors[10]);
        TermTheme.prefs(a).edit().putString(TermTheme.KEY, "rootguard").commit();
        p.applyTheme();
        assertEquals(Ui.TERM_BG, e.mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND]);
        assertEquals(0, com.termux.view.TerminalRenderer.sBoldColor);
    }

    /** bàn phím ghép "tieengs" thành "tiếng" bằng setComposingText rồi commit */
    @Test public void telex() throws Exception {
        TermTheme.prefs(org.robolectric.RuntimeEnvironment.getApplication()).edit().putBoolean(TermTheme.VI, true).commit();
        open();
        EditorInfo ei = new EditorInfo();
        InputConnection c = v.onCreateInputConnection(ei);
        assertEquals(android.text.InputType.TYPE_CLASS_TEXT, ei.inputType & android.text.InputType.TYPE_MASK_CLASS);
        assertTrue((ei.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0);
        for (String x : new String[]{"t", "ti", "tie", "tiê", "tiên", "tiêng", "tiếng"}) c.setComposingText(x, 1);
        c.commitText("tiếng", 1);
        c.commitText(" ", 1);
        for (String x : new String[]{"V", "Vi", "Vie", "Viê", "Viêt", "Việt"}) c.setComposingText(x, 1);
        c.finishComposingText();
        assertEquals("tiếng Việt", line(sent()));
        // sửa chữ rồi Enter: đúng thứ tự, chữ sau không xoá nhầm chữ trước
        c.setComposingText("a", 1);
        c.sendKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_ENTER));
        c.setComposingText("b", 1);
        assertEquals("a\rb", sent());
    }

    /** Gboard Telex: mỗi phím một commitText, bỏ dấu bằng cách xoá rồi chèn lại, và phải đọc được chữ đứng trước con trỏ */
    @Test public void gboardTelex() throws Exception {
        TermTheme.prefs(org.robolectric.RuntimeEnvironment.getApplication()).edit().putBoolean(TermTheme.VI, true).commit();
        open();
        InputConnection c = v.onCreateInputConnection(new EditorInfo());
        for (String x : new String[]{"e", "c", "h", "o", " ", "c", "h", "a", "o"}) c.commitText(x, 1);
        assertEquals("echo chao", c.getTextBeforeCursor(50, 0).toString());
        c.deleteSurroundingText(2, 0);
        c.commitText("ào", 1);
        assertEquals("echo chào", c.getTextBeforeCursor(50, 0).toString());
        c.commitText(" ", 1);
        // xoá lùi bằng phím, sửa lại cả từ bằng setComposingRegion
        c.sendKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DEL));
        c.sendKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_DEL));
        c.setComposingRegion(5, 9);
        c.setComposingText("cháo", 1);
        c.finishComposingText();
        assertEquals("echo cháo", line(sent()));
        c.commitText("e\u0302\u0301", 1);   // bàn phím gửi dấu rời: gộp lại
        assertEquals("ế", sent());
        c.commitText("\n", 1);
        assertEquals("\r", sent());
        assertEquals("", c.getTextBeforeCursor(50, 0).toString());
        c.deleteSurroundingText(1, 0);   // đầu dòng mới vẫn xoá được thứ bàn phím không biết
        assertEquals("\u007f", sent());
    }

    /** Android tạo kết nối mới rồi mới đóng cái cũ (gọi finishComposingText trên cái cũ): dòng lệnh không được vào shell lần nữa */
    @Test public void oldConnectionSendsNothing() throws Exception {
        TermTheme.prefs(org.robolectric.RuntimeEnvironment.getApplication()).edit().putBoolean(TermTheme.VI, true).commit();
        open();
        InputConnection cu = v.onCreateInputConnection(new EditorInfo());
        cu.commitText("rm a", 1);
        InputConnection moi = v.onCreateInputConnection(new EditorInfo());   // bấm Enter ở hàng phím phụ
        cu.finishComposingText();
        cu.commitText("x", 1);
        assertEquals("rm a", sent());
        moi.commitText("b", 1);   // không xoá nhầm dòng cũ
        assertEquals("b", sent());
        // CTRL đang bật, xoá lùi không gửi chữ nào: không được gọi vòng mãi
        p.termClient.ctrl = true;
        moi.deleteSurroundingText(1, 0);
        moi.finishComposingText();
        p.termClient.ctrl = false;
        // phím số gửi dạng phím
        InputConnection c = v.onCreateInputConnection(new EditorInfo());
        sent();
        c.commitText("viet", 1);
        c.sendKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_1));
        assertEquals("", c.getTextBeforeCursor(9, 0).toString());
    }

    /** Enter trong ô Tìm chỉ tìm: không rời ô, không gửi gì vào shell */
    @Test public void findBoxEnter() throws Exception {
        open();
        for (int i = 0; i < 300; i++) out("dong" + i + "\r\n");
        v.requestFocus();
        f(TerminalSession.class, "mShellPid").setInt(s, -1);   // đổi cỡ không gọi mã C
        p.showFind(true);
        layout();
        f(TerminalSession.class, "mShellPid").setInt(s, 4242);
        android.widget.EditText b = (android.widget.EditText) f(TermPane.class, "findBox").get(p);
        assertTrue(b.isFocused());
        b.setText("dong77");
        for (int act = 0; act < 2; act++) a.dispatchKeyEvent(new android.view.KeyEvent(act, android.view.KeyEvent.KEYCODE_ENTER));
        ShadowLooper.idleMainLooper();
        System.out.println("mark " + java.util.Arrays.toString(v.getMark()) + " top " + v.getTopRow() + " focus " + a.getCurrentFocus());
        assertTrue(b.isFocused());
        assertEquals("", sent());
        assertNotNull(v.getMark());
        assertTrue(com.termux.terminal.RgText.at(e, v.getMark()[0]).text.startsWith("dong77"));
        assertTrue(v.getTopRow() < 0);
    }

    /** tệp hỏng trùng tên không được làm mất phông đang tốt */
    @Test public void badFontKeepsGoodOne() throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        assertEquals(R.string.tt_font_ok, TermFont.install(c, new java.io.ByteArrayInputStream(asset("SourceCodePro.otf")), "abc.otf"));
        byte[] hong = new byte[4000];
        hong[0] = 'O'; hong[1] = 'T'; hong[2] = 'T'; hong[3] = 'O';
        assertEquals(R.string.tt_font_bad, TermFont.install(c, new java.io.ByteArrayInputStream(hong), "abc.otf"));
        assertTrue(new File(TermFont.dir(c), "abc.otf").length() > 100000);
        assertFalse(new File(TermFont.dir(c), ".moi").exists());
        assertEquals("tep:abc.otf", TermFont.id(c));
    }

    /** giữ phím cách rồi kéo: con trỏ vào giữa dòng, sửa ở đó, rồi về cuối gõ tiếp */
    @Test public void spaceTrackpadEditsMiddle() throws Exception {
        TermTheme.prefs(org.robolectric.RuntimeEnvironment.getApplication()).edit().putBoolean(TermTheme.VI, true).commit();
        open();
        InputConnection c = v.onCreateInputConnection(new EditorInfo());
        c.commitText("ls anh meo", 1);
        for (int i = 9; i >= 6; i--) c.setSelection(i, i);
        c.deleteSurroundingText(3, 0);
        c.commitText("ảnh", 1);
        String all = sent();
        assertEquals("ls ảnh meo", line(all));
        c.setSelection(10, 10);
        c.deleteSurroundingText(2, 0);
        c.commitText("èo", 1);
        c.commitText(".", 1);
        all += sent();
        assertEquals("ls ảnh mèo.", line(all));
        c.setSelection(0, 0);
        c.sendKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_RIGHT));
        c.deleteSurroundingText(0, 1);
        assertEquals("l ảnh mèo.", line(all + sent()));
    }

    private static byte[] asset(String n) throws Exception {
        try (java.io.InputStream in = org.robolectric.RuntimeEnvironment.getApplication().getAssets().open("fonts/" + n)) {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int k; (k = in.read(b)) > 0; ) o.write(b, 0, k);
            return o.toByteArray();
        }
    }

    @Test public void bundledFontsCoverVietnamese() throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        for (TermFont f : TermFont.ALL) {
            if (f.id.equals("system")) continue;
            android.graphics.Typeface t = TermFont.load(c, f.id);
            assertNotSame(f.id, Ui.MONO, t);
            android.graphics.Paint q = new android.graphics.Paint();
            q.setTypeface(t);
            q.setTextSize(100);
            float w = q.measureText("W");
            for (char x = 0x1EA0; x <= 0x1EF9; x++) assertEquals(f.id + " " + x, w, q.measureText(String.valueOf(x)), 1);
            for (char x : "ơưđƠƯĐi.─│".toCharArray()) assertEquals(f.id + " " + x, w, q.measureText(String.valueOf(x)), 1);
        }
    }

    @Test public void installFont() throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        assertEquals("a b.ttf", TermFont.safe("../../a b.TTF", false));
        assertEquals("phong.otf", TermFont.safe("///.otf", true));
        assertEquals(R.string.tt_font_bad, TermFont.install(c, new java.io.ByteArrayInputStream(new byte[5000]), "x.ttf"));
        assertEquals("system", TermFont.id(c));
        assertEquals(R.string.tt_font_ok, TermFont.install(c, new java.io.ByteArrayInputStream(asset("SourceCodePro.otf")), "../của tôi.otf"));
        assertEquals("tep:của tôi.otf", TermFont.id(c));
        assertEquals("của tôi", TermFont.name(c, TermFont.id(c)));
        // lần trước văng khi đọc phông này: tự về phông của máy
        TermTheme.prefs(c).edit().putString(TermFont.TRY, "tep:hong.ttf").putString(TermFont.KEY, "tep:hong.ttf").commit();
        assertTrue(new File(TermFont.dir(c), "của tôi.otf").renameTo(new File(TermFont.dir(c), "hong.ttf")));
        assertSame(Ui.MONO, TermFont.get(c));
        assertEquals("system", TermFont.id(c));
    }

    /** bấm phím phụ giữa chừng: chữ gõ sau không được xoá nhầm chữ trước */
    @Test public void helperKeyForgetsWord() throws Exception {
        TermTheme.prefs(org.robolectric.RuntimeEnvironment.getApplication()).edit().putBoolean(TermTheme.VI, true).commit();
        open();
        InputConnection c = v.onCreateInputConnection(new EditorInfo());
        c.setComposingText("tie", 1);
        p.type("/");
        c = v.onCreateInputConnection(new EditorInfo());   // restartInput
        c.setComposingText("a", 1);
        c.setComposingText("â", 1);
        assertEquals("tie/â", line(sent()));
    }

    /** kiểu bàn phím sửa bằng deleteSurroundingText + commitText: xoá phải tới trước chữ mới */
    @Test public void deleteThenCommitKeepsOrder() throws Exception {
        open();
        InputConnection c = v.onCreateInputConnection(new EditorInfo());
        c.commitText("ca", 1);
        c.deleteSurroundingText(1, 0);
        c.commitText("â", 1);
        c.deleteSurroundingTextInCodePoints(1, 0);
        c.sendKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DEL));
        c.commitText("x", 1);
        assertEquals("ca\u007fâ\u007f\u007fx", sent());
    }

    @Test public void scrollStaysWhileOutputArrives() throws Exception {
        open();
        for (int i = 0; i < 200; i++) out("dòng " + i + "\r\n");
        java.lang.reflect.Method m = TerminalView.class.getDeclaredMethod("scrollPx", float.class);
        m.setAccessible(true);
        m.invoke(v, -505f);
        int top = v.getTopRow();
        float px = f(TerminalView.class, "mScrollPx").getFloat(v);
        assertTrue(top < 0 && px > 0);
        String seen = com.termux.terminal.RgText.at(e, top).text.trim();
        out("mới\r\nmới\r\n");
        assertEquals(top - 2, v.getTopRow());
        assertEquals(seen, com.termux.terminal.RgText.at(e, v.getTopRow()).text.trim());
        assertEquals(px, f(TerminalView.class, "mScrollPx").getFloat(v), 0);
        m.invoke(v, -1e7f);
        assertEquals(-e.getScreen().getActiveTranscriptRows(), v.getTopRow());
        p.type("a");   // gõ thì về cuối
        assertEquals(0, v.getTopRow());
        m.invoke(v, 1e7f);
        assertEquals(0, v.getTopRow());
        assertEquals(0, f(TerminalView.class, "mScrollPx").getFloat(v), 0);
    }

    @Test public void pasteAndClipboard() throws Exception {
        assertTrue(TermClient.runsNow("ls\n", false));
        assertFalse(TermClient.runsNow("ls\nrm x\n", true));
        assertFalse(TermClient.runsNow("ls -l", false));
        open();
        android.content.ClipboardManager cm = a.getSystemService(android.content.ClipboardManager.class);
        cm.setPrimaryClip(android.content.ClipData.newPlainText("x", "của tôi"));
        String osc = "\033]52;c;" + android.util.Base64.encodeToString("xấu".getBytes(StandardCharsets.UTF_8), android.util.Base64.NO_WRAP) + "\007";
        out(osc);
        assertEquals("của tôi", cm.getPrimaryClip().getItemAt(0).getText().toString());
        TermTheme.prefs(a).edit().putBoolean(TermTheme.COPY, true).commit();
        out(osc);
        assertEquals("xấu", cm.getPrimaryClip().getItemAt(0).getText().toString());
        // dán nhiều dòng vào shell chạy ngay: phải hỏi, chưa gửi gì
        cm.setPrimaryClip(android.content.ClipData.newPlainText("x", "ls\nid\n"));
        sent();
        p.termClient.onPasteTextFromClipboard(s);
        assertEquals("", sent());
        android.app.AlertDialog d = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        Sessions.I.rootNow = false;   // cổng đóng đúng lúc đang hỏi: phiên root đã khoá thì không được dán vào
        d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals("", sent());
        Sessions.I.rootNow = true;
        p.termClient.onPasteTextFromClipboard(s);
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals("ls\rid\r", sent());
    }

    /** dán đoạn rất dài: đủ chữ, đúng thứ tự, dấu kết thúc khối dán đứng cuối (chen ngang là shell chạy ngay từng dòng) */
    @Test public void hugePasteKeepsOrder() throws Exception {
        open();
        out("\033[?2004h");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 20000; i++) b.append("rm ").append(i).append('\n');
        java.io.ByteArrayOutputStream got = new java.io.ByteArrayOutputStream();
        Object q = f(TerminalSession.class, "mTerminalToProcessIOQueue").get(s);
        java.lang.reflect.Method rd = q.getClass().getDeclaredMethod("read", byte[].class, boolean.class);
        rd.setAccessible(true);
        e.paste(b.toString());
        s.write("x");
        String want = "\033[200~" + b.toString().replace('\n', '\r') + "\033[201~x";
        byte[] buf = new byte[3000];
        long end = System.currentTimeMillis() + 20000;
        while (got.size() < want.length() && System.currentTimeMillis() < end) { int n = (Integer) rd.invoke(q, buf, false); if (n > 0) got.write(buf, 0, n); else Thread.sleep(1); }
        assertEquals(want, got.toString("UTF-8"));
    }

    /** đổi qua giao diện sáng rồi về mặc định: chữ trên phím phải trả lại như cũ */
    @Test public void keysComeBackAfterIosTheme() throws Exception {
        open();
        java.util.List<?> k = (java.util.List<?>) f(TermPane.class, "keyList").get(p);
        java.util.List<Integer> before = new java.util.ArrayList<>();
        for (Object x : k) before.add(((android.widget.Button) x).getCurrentTextColor());
        for (String id : new String[]{"basic", "rootguard"}) {
            TermTheme.prefs(a).edit().putString(TermTheme.KEY, id).putString(TermFont.KEY, "system").commit();
            p.applyTheme();
        }
        for (int i = 0; i < k.size(); i++) assertEquals((int) before.get(i), ((android.widget.Button) k.get(i)).getCurrentTextColor());
    }

    private static final String MAU = "\033[1;31mroot\033[0m:\033[1;34m~\033[0m# rguard check\r\n"
            + "\033[32m[ĐẠT]\033[0m Cổng root đang đóng, PIN đã đặt\r\n\033[32m[ĐẠT]\033[0m RootGuardK 0.23.0 đang chạy\r\n\033[33m[CHÚ Ý]\033[0m 2 app có quyền trợ năng\r\n\033[31m[NGUY HIỂM]\033[0m không có\r\n"
            + "\033[1;31mroot\033[0m:\033[1;34m~\033[0m# ls\r\n\033[1;34mAndroid\033[0m  \033[1;34mDCIM\033[0m  \033[1;32mgh.sh\033[0m  \033[36mlien-ket\033[0m  \033[35manh.png\033[0m  ghi-chú.txt\r\n"
            + "\033[1mChữ đậm\033[0m, chữ thường, \033[4mgạch chân\033[0m, \033[7mđảo màu\033[0m\r\n"
            + "\033[30;47m 0 \033[0;41m 1 \033[42m 2 \033[43m 3 \033[44m 4 \033[45m 5 \033[46m 6 \033[47m 7 \033[0m\r\n"
            + "┌──────────┬─────────┐\r\n│ Mục      │ Kết quả │\r\n└──────────┴─────────┘\r\nhttps://github.com/kduyxqlc/rootguard\r\n\033[1;31mroot\033[0m:\033[1;34m~\033[0m# ";

    private void shot(String name) throws Exception {
        View root = a.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(1233, 2673, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        File dir = new File(System.getProperty("rg.shots", "build/ui-shots"));
        dir.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void shots() throws Exception {
        for (TermTheme t : TermTheme.ALL) {
            Sessions.I.all.clear(); Sessions.I.cur = null;
            TermTheme.prefs(org.robolectric.RuntimeEnvironment.getApplication()).edit().putString(TermTheme.KEY, t.id).commit();
            open();
            out(MAU);
            p.termClient.ctrl = t.id.equals("kirb");
            java.lang.reflect.Method m = TermPane.class.getDeclaredMethod("paintModifiers");
            m.setAccessible(true);
            m.invoke(p);
            ((android.widget.TextView) f(ToolsActivity.class, "title").get(a)).setText(R.string.nav_term);
            layout();
            shot("term-" + t.id);
        }
    }

    /** bảng chọn giao diện */
    @Test public void pickerShot() throws Exception {
        open();
        android.widget.LinearLayout l = Ui.col(a);
        l.setBackgroundColor(Ui.BG);
        for (TermTheme t : TermTheme.ALL) { android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(-1, -2); lp.setMargins(40, 14, 40, 14); l.addView(t.preview(a, t.id.equals("kirb")), lp); }
        l.measure(View.MeasureSpec.makeMeasureSpec(1233, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        l.layout(0, 0, 1233, l.getMeasuredHeight());
        Bitmap b = Bitmap.createBitmap(1233, l.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
        l.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(System.getProperty("rg.shots", "build/ui-shots"), "term-chon.png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void fontPickerShot() throws Exception {
        TermFont.install(org.robolectric.RuntimeEnvironment.getApplication(), new java.io.ByteArrayInputStream(asset("Inconsolata.ttf")), "Phông của tôi.ttf");
        open();
        android.widget.LinearLayout l = Ui.col(a);
        l.setBackgroundColor(Ui.CARD);
        l.setPadding(40, 40, 40, 40);
        TermFont.fill(a, l, new android.app.AlertDialog[1]);
        l.measure(View.MeasureSpec.makeMeasureSpec(1233, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        l.layout(0, 0, 1233, l.getMeasuredHeight());
        Bitmap b = Bitmap.createBitmap(1233, l.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
        l.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(System.getProperty("rg.shots", "build/ui-shots"), "term-phong.png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
