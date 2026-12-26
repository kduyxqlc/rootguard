package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import com.termux.terminal.TerminalSession;
import com.termux.view.TerminalView;
import java.nio.charset.StandardCharsets;

/** Khung terminal: màn hình, thanh cuộn, bôi đen, hai hàng phím + hàng ký hiệu. Phiên do Sessions giữ, khung này chỉ hiển thị. */
final class TermPane extends LinearLayout {
    private final Activity a;
    final TermClient termClient;
    final TerminalView termView;
    TerminalSession session;
    private View termThumb;
    private Button termBottom, ctrlKey, altKey;
    private final java.util.List<Button> keyList = new java.util.ArrayList<>(), symList = new java.util.ArrayList<>();
    private final LinearLayout findBar;
    private final View screen;
    private android.widget.EditText findBox;
    TermTheme theme;
    private android.graphics.Typeface font;
    private final View symRow, keyRows;
    /** bảng lệnh rguard hay dùng */
    Runnable onQuick;

    TermPane(Activity a, TermClient.Host host, int sp) {
        super(a);
        this.a = a;
        setOrientation(VERTICAL);
        int ts = (int) (sp * getResources().getDisplayMetrics().scaledDensity);
        termClient = new TermClient(a, host, ts);
        termView = new TerminalView(a, null);
        termView.setTerminalViewClient(termClient);
        termView.setTextSize(ts);
        termView.setTypeface(font = TermFont.get(a));
        termView.setFocusable(true);
        termView.setFocusableInTouchMode(true);
        termClient.view = termView;
        termClient.onModifiersChanged = this::paintModifiers;
        termClient.onCopied = () -> Tip.makeText(a, S(R.string.term_copied), Tip.LENGTH_SHORT).show();

        addView(findBar = findBar());
        FrameLayout tf = new FrameLayout(a);
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        tl.setMargins(Ui.px(a, 5), 0, Ui.px(a, 3), 0);   // chữ không dính mép màn hình
        tf.addView(termView, tl);
        screen = tf;
        termThumb = new View(a);
        termThumb.setBackground(Ui.round(a, Ui.alpha(Ui.TEXT, 0x70), 3));
        FrameLayout.LayoutParams thl = new FrameLayout.LayoutParams(Ui.px(a, 5), Ui.px(a, 40), Gravity.END | Gravity.TOP);
        thl.setMargins(0, 0, Ui.px(a, 3), 0);
        termThumb.setVisibility(View.GONE);
        tf.addView(termThumb, thl);
        View track = new View(a);   // vùng kéo thanh cuộn (chỉ bắt chạm gần thanh, còn lại để terminal nhận)
        track.setOnTouchListener(this::onTrackTouch);
        tf.addView(track, new FrameLayout.LayoutParams(Ui.px(a, 28), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END));
        termBottom = Ui.primary(a, "↓");
        termBottom.setTextSize(20);
        termBottom.setContentDescription(S(R.string.term_to_bottom));
        termBottom.setBackground(Ui.pressable(a, Ui.round(a, Ui.alpha(Ui.RED, 0xE6), 24)));
        termBottom.setElevation(Ui.px(a, 4));
        termBottom.setOnClickListener(v -> toBottom());
        termBottom.setVisibility(View.GONE);
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(Ui.px(a, 48), Ui.px(a, 48), Gravity.END | Gravity.BOTTOM);
        bl.setMargins(0, 0, Ui.px(a, 24), Ui.px(a, 92));   // trên nút nổi (góc dưới)
        tf.addView(termBottom, bl);
        termView.getViewTreeObserver().addOnPreDrawListener(() -> { paintScroll(); return true; });
        addView(tf, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        // hàng ký hiệu: thứ khó gõ trên bàn phím điện thoại
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout q = new LinearLayout(a);
        q.setPadding(Ui.px(a, 6), Ui.px(a, 4), Ui.px(a, 6), 0);
        hs.addView(q);
        sym(q, S(R.string.tt_find), v -> showFind(findBar.getVisibility() != View.VISIBLE)).setTextColor(Ui.RED);
        sym(q, S(R.string.term_select), v -> startSelect()).setTextColor(Ui.RED);
        sym(q, S(R.string.term_copy), v -> copyTerm()).setTextColor(Ui.RED);
        sym(q, S(R.string.key_clear), v -> clearScreen()).setTextColor(Ui.RED);
        sym(q, "rguard …", v -> { if (onQuick != null) onQuick.run(); }).setTypeface(Ui.MONO);
        for (String c : new String[]{"/", "-", "|", "~", "$", "&", ";", "*", "\"", "'", "<", ">", "=", "\\", "{", "}", "[", "]", "`", "#"}) sym(q, c, v -> type(c));
        int[] kc = {KeyEvent.KEYCODE_MOVE_HOME, KeyEvent.KEYCODE_MOVE_END, KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_FORWARD_DEL};
        String[] kn = {"Home", "End", "PgUp", "PgDn", "Del"};
        for (int i = 0; i < kc.length; i++) { final int k = kc[i]; sym(q, kn[i], v -> press(k)); }
        for (int i = 1; i <= 12; i++) { final int k = KeyEvent.KEYCODE_F1 + i - 1; sym(q, "F" + i, v -> press(k)); }
        addView(hs);
        symRow = hs;

        LinearLayout keys = Ui.col(a);
        keys.setPadding(Ui.px(a, 3), Ui.px(a, 3), Ui.px(a, 3), Ui.px(a, 3));
        LinearLayout r1 = new LinearLayout(a), r2 = new LinearLayout(a);
        r1.setBaselineAligned(false);
        r2.setBaselineAligned(false);
        keys.addView(r1);
        keys.addView(r2);
        key(r1, S(R.string.key_stop), v -> writeBytes(new byte[]{3})).setTextColor(Ui.RED);
        key(r1, "Esc", v -> writeBytes(new byte[]{27}));
        key(r1, "TAB", v -> press(KeyEvent.KEYCODE_TAB));
        arrow(key(r1, "↑", v -> { if (!selMove(0, -1)) press(KeyEvent.KEYCODE_DPAD_UP); }), R.string.tt_up);
        key(r1, S(R.string.key_paste), v -> termClient.onPasteTextFromClipboard(session));
        key(r1, "Enter", v -> writeBytes(new byte[]{13})).setTextColor(Ui.RED);
        ctrlKey = key(r2, "CTRL", v -> { termClient.ctrl = !termClient.ctrl; paintModifiers(); });
        altKey = key(r2, "ALT", v -> { termClient.alt = !termClient.alt; paintModifiers(); });
        arrow(key(r2, "←", v -> { if (!selMove(-1, 0)) press(KeyEvent.KEYCODE_DPAD_LEFT); }), R.string.tt_left);
        arrow(key(r2, "↓", v -> { if (!selMove(0, 1)) press(KeyEvent.KEYCODE_DPAD_DOWN); }), R.string.tt_down);
        arrow(key(r2, "→", v -> { if (!selMove(1, 0)) press(KeyEvent.KEYCODE_DPAD_RIGHT); }), R.string.tt_right);
        key(r2, "⌨", v -> {
            termView.requestFocus();
            android.view.inputmethod.InputMethodManager im = a.getSystemService(android.view.inputmethod.InputMethodManager.class);
            if (im != null) im.toggleSoftInput(android.view.inputmethod.InputMethodManager.SHOW_FORCED, 0);
        }).setContentDescription(S(R.string.tt_keyboard));
        addView(keys);
        keyRows = keys;
        applyTheme();
    }

    /** đọc lại theme, phông, cách gõ từ Cài đặt rồi tô lại */
    void applyTheme() {
        theme = TermTheme.saved(a);
        theme.apply(Sessions.I.all);
        termView.setBackgroundColor(theme.bg);
        screen.setBackgroundColor(theme.bg);
        android.graphics.Typeface tf = TermFont.get(a);
        if (tf != font) termView.setTypeface(font = tf);
        termView.setVietnamese(TermTheme.prefs(a).getBoolean(TermTheme.VI, false));
        termThumb.setBackground(Ui.round(a, Ui.alpha(theme.ios() ? theme.fg : Ui.TEXT, 0x70), 3));
        symRow.setBackgroundColor(theme.bar());
        keyRows.setBackgroundColor(theme.bar());
        for (Button b : keyList) { b.setBackground(theme.key(a, false)); paintKey(b); }
        for (Button b : symList) { b.setBackground(theme.ios() ? theme.key(a, false) : Ui.pressable(a, Ui.outlined(a, Ui.CARD2, Ui.LINE, Ui.R_CHIP))); paintKey(b); }
        paintModifiers();
        termView.invalidate();
    }

    /** màu chữ gốc của phím (vd Dừng màu đỏ) cất ở tag, để đổi về giao diện Root Guard thì trả lại đúng */
    private void paintKey(Button b) {
        if (b.getTag() == null) b.setTag(b.getCurrentTextColor());
        b.setTextColor(theme.ios() ? theme.keyText() : (Integer) b.getTag());
    }

    /** phím phụ, kèm CTRL/ALT đang bật (CTRL+← nhảy một từ) */
    private void press(int code) {
        termView.imeReset();
        termView.handleKeyCode(code, (termClient.ctrl ? com.termux.terminal.KeyHandler.KEYMOD_CTRL : 0) | (termClient.alt ? com.termux.terminal.KeyHandler.KEYMOD_ALT : 0));
    }

    /** giữ phím mũi tên thì lặp lại */
    private void arrow(Button b, int label) {
        b.setContentDescription(S(label));
        b.setOnLongClickListener(v -> {
            v.postDelayed(new Runnable() {
                @Override public void run() { if (v.isPressed() && v.isAttachedToWindow()) { v.callOnClick(); v.postDelayed(this, 55); } }
            }, 55);
            return true;
        });
    }

    // ---- tìm chữ ----
    private LinearLayout findBar() {
        LinearLayout f = new LinearLayout(a);
        f.setGravity(Gravity.CENTER_VERTICAL);
        f.setPadding(Ui.px(a, 10), Ui.px(a, 4), Ui.px(a, 6), Ui.px(a, 4));
        f.setBackgroundColor(Ui.CARD);
        findBox = new android.widget.EditText(a);
        findBox.setSingleLine(true);
        findBox.setTextSize(15);
        findBox.setTextColor(Ui.TEXT);
        findBox.setHintTextColor(Ui.DIM);
        findBox.setHint(R.string.tt_find_hint);
        findBox.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        findBox.setOnEditorActionListener((v, id, e) -> { if (e == null || e.getAction() == KeyEvent.ACTION_DOWN) find(true); return true; });
        // Enter của bàn phím rời: tự xử lý trọn cả nhấn lẫn nhả, không để Android chuyển ô rồi phím rơi vào shell
        findBox.setOnKeyListener((v, k, e) -> {
            if (k != KeyEvent.KEYCODE_ENTER && k != KeyEvent.KEYCODE_NUMPAD_ENTER) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) find(!e.isShiftPressed());
            return true;
        });
        f.addView(findBox, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        String[] t = {"↑", "↓", "✕"};
        int[] d = {R.string.tt_find_up, R.string.tt_find_down, R.string.tt_find_close};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            Button b = Ui.chip(a, t[i]);
            b.setContentDescription(S(d[i]));
            b.setOnClickListener(v -> { if (k == 2) showFind(false); else find(k == 0); });
            LayoutParams lp = new LayoutParams(Ui.px(a, 46), Ui.px(a, 44));
            lp.setMargins(Ui.px(a, 4), 0, 0, 0);
            f.addView(b, lp);
        }
        f.setVisibility(View.GONE);
        return f;
    }

    void showFind(boolean on) {
        findBar.setVisibility(on ? View.VISIBLE : View.GONE);
        termView.setMark(null);
        android.view.inputmethod.InputMethodManager im = a.getSystemService(android.view.inputmethod.InputMethodManager.class);
        if (on) { findBox.requestFocus(); if (im != null) im.showSoftInput(findBox, 0); }
        else termView.requestFocus();
    }
    boolean finding() { return findBar.getVisibility() == View.VISIBLE; }

    private void find(boolean up) {
        if (termView.mEmulator == null) return;
        String q = findBox.getText().toString();
        if (q.isEmpty()) return;
        int[] from = termView.getMark();
        int[] m = com.termux.terminal.RgText.find(termView.mEmulator, q, from, up);
        if (m == null && from != null) m = com.termux.terminal.RgText.find(termView.mEmulator, q, null, up);   // hết thì vòng lại
        if (m == null) Tip.makeText(a, S(R.string.tt_find_none), Tip.LENGTH_SHORT).show();
        termView.setMark(m);
        findBox.requestFocus();
    }

    /** chiều cao hai hàng phím + hàng ký hiệu: nút nổi đứng trên phần này */
    int keysHeight() { return symRow.getHeight() + keyRows.getHeight(); }

    private String S(int id) { return a.getString(id); }

    void show(TerminalSession s) {
        if (session == s) return;
        session = s;
        termClient.ctrl = termClient.alt = false;
        paintModifiers();
        if (s == null) return;
        s.updateTerminalSessionClient(termClient);
        termView.attachSession(s);
        termView.onScreenUpdated();
    }

    void setTextSp(int sp) {
        int px = (int) (sp * getResources().getDisplayMetrics().scaledDensity);
        termClient.setTextSize(px);
        termView.setTextSize(px);
    }

    /** gõ chữ như từ bàn phím (tôn trọng CTRL/ALT đang bật trên hàng phím) */
    void type(String t) {
        if (session == null) return;
        termView.imeReset();
        for (int i = 0; i < t.length(); i++) termView.inputCodePoint(TerminalView.KEY_EVENT_SOURCE_SOFT_KEYBOARD, t.charAt(i), false, false);
    }

    private Button sym(LinearLayout q, String label, OnClickListener l) {
        Button b = Ui.chip(a, label);
        if (label.length() < 5) b.setTypeface(Ui.MONO);
        b.setMinWidth(Ui.px(a, 44));
        b.setMinimumWidth(Ui.px(a, 44));
        b.setOnClickListener(v -> { if (session != null && session.getEmulator() != null) l.onClick(v); });
        symList.add(b);
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(a, 44));
        lp.setMargins(Ui.px(a, 2), 0, Ui.px(a, 2), 0);
        q.addView(b, lp);
        return b;
    }

    private Button key(LinearLayout row, String label, OnClickListener l) {
        Button k = new Button(a);
        k.setText(label);
        k.setAllCaps(false);
        k.setTextColor(Ui.TEXT);
        k.setTextSize(label.length() == 1 ? 22 : 13);
        k.setTypeface(Ui.MEDIUM);
        k.setStateListAnimator(null);
        keyList.add(k);
        k.setMinWidth(0);
        k.setMinimumWidth(0);
        k.setMinHeight(0);
        k.setMinimumHeight(0);
        k.setPadding(0, 0, 0, 0);
        k.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);   // theo cài đặt rung khi chạm của máy
            if (session == null || session.getEmulator() == null) return;
            l.onClick(v);
            if (v != ctrlKey && v != altKey && (termClient.ctrl || termClient.alt)) { termClient.ctrl = termClient.alt = false; paintModifiers(); }
        });
        LayoutParams lp = new LayoutParams(0, Ui.px(a, 46), 1);
        int m = Ui.px(a, 3);
        lp.setMargins(m, m, m, m);
        row.addView(k, lp);
        return k;
    }

    /** vị trí thanh cuộn + nút xuống cuối (gọi trước mỗi khung hình; chỉ đổi khi cần) */
    private void paintScroll() {
        if (termView == null || termThumb == null) return;
        com.termux.terminal.TerminalEmulator e = termView.mEmulator;
        int tr = e == null ? 0 : e.getScreen().getActiveTranscriptRows();
        int top = termView.getTopRow();
        boolean show = tr > 0 && termView.getHeight() > 0;
        int vis = show ? View.VISIBLE : View.GONE;
        if (termThumb.getVisibility() != vis) termThumb.setVisibility(vis);
        int bv = show && top < 0 ? View.VISIBLE : View.GONE;
        if (termBottom.getVisibility() != bv) termBottom.setVisibility(bv);
        if (!show) return;
        int h = termView.getHeight(), rows = e.mRows;
        int th = Math.max(Ui.px(a, 36), h * rows / (rows + tr));
        if (termThumb.getLayoutParams().height != th) {
            termThumb.getLayoutParams().height = th;   // không xin xếp lại cả trang mỗi lần lịch sử dài thêm
            termThumb.setBottom(termThumb.getTop() + th);
        }
        float f = (float) (top + tr) / tr;   // 0 = đầu, 1 = cuối
        float y = (h - th) * f;
        if (termThumb.getTranslationY() != y) termThumb.setTranslationY(y);
        float a = top < 0 ? 1f : 0.45f;
        if (termThumb.getAlpha() != a) termThumb.setAlpha(a);
    }

    private boolean trackDrag;

    /** kéo thanh cuộn: chỉ nhận khi chạm gần thanh (còn lại trả false để terminal nhận chạm) */
    private boolean onTrackTouch(View v, android.view.MotionEvent ev) {
        com.termux.terminal.TerminalEmulator e = termView.mEmulator;
        if (e == null || termThumb.getVisibility() != View.VISIBLE) return false;
        int tr = e.getScreen().getActiveTranscriptRows();
        int h = termView.getHeight(), th = termThumb.getLayoutParams().height;
        if (ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
            float ty = termThumb.getTranslationY(), slop = Ui.px(a, 24);
            trackDrag = ev.getY() >= ty - slop && ev.getY() <= ty + th + slop;
            if (!trackDrag) return false;
            termView.stopFling();
        }
        if (!trackDrag) return false;
        float f = Math.max(0f, Math.min(1f, (ev.getY() - th / 2f) / Math.max(1, h - th)));
        termView.setTopRow(Math.round(-tr * (1 - f)));
        termView.invalidate();
        if (ev.getActionMasked() == android.view.MotionEvent.ACTION_UP || ev.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL) trackDrag = false;
        return true;
    }

    private void toBottom() {
        termView.toBottom();
    }

    /** xoá màn và phần đã cuộn (chỉ phía hiển thị, không gõ lệnh: chạy được cả khi đang có lệnh chạy), rồi vẽ lại dấu nhắc */
    private void clearScreen() {
        if (session == null || session.getEmulator() == null) return;
        termView.setMark(null);
        com.termux.terminal.TerminalEmulator e = session.getEmulator();
        byte[] b = "\u001b[H\u001b[2J".getBytes(StandardCharsets.UTF_8);
        e.append(b, b.length);
        e.getScreen().clearTranscript();
        toBottom();
        termView.onScreenUpdated();
        writeBytes(new byte[]{12});   // Ctrl+L: shell in lại dấu nhắc
    }

    /** bắt đầu bôi đen ở dòng con trỏ (cũng có thể chạm giữ lên chữ); kéo hai đầu rồi bấm Sao chép */
    private long selTapAt;
    /** Chọn chữ: chạm 1 lần = bắt đầu chọn; chạm 2 lần nhanh = chọn tất cả; đang chọn mà chạm lại = bỏ chọn */
    private void startSelect() {
        if (termView.mEmulator == null) return;
        long now = android.os.SystemClock.uptimeMillis();
        boolean dbl = now - selTapAt < 400;
        selTapAt = now;
        if (dbl && termView.isSelectingText()) { selectAll(); return; }
        if (termView.isSelectingText()) { termView.stopTextSelectionMode(); return; }
        // dòng ngay trên dấu nhắc (thường là dòng kết quả cuối); getPointY nhận số dòng tuyệt đối
        int row = Math.max(0, termView.mEmulator.getCursorRow() - 1);
        float y = Math.max(1, Math.min(termView.getHeight() - 2, termView.getPointY(row) + Ui.px(a, 6)));
        long t = android.os.SystemClock.uptimeMillis();
        android.view.MotionEvent ev = android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, Ui.px(a, 16), y, 0);
        try { termView.startTextSelectionMode(ev); } catch (Exception ignored) { } finally { ev.recycle(); }
        Tip.makeText(a, S(R.string.term_select_hint), Tip.LENGTH_LONG).show();
    }

    // vùng chọn của TerminalView (thư viện để private): đọc/ghi qua phản chiếu
    private Object selCtl() {
        try {
            java.lang.reflect.Method m = termView.getClass().getDeclaredMethod("getTextSelectionCursorController");
            m.setAccessible(true);
            return m.invoke(termView);
        } catch (Throwable t) { return null; }
    }
    private void selSet(String f, int v) throws Exception {
        Object c = selCtl();
        java.lang.reflect.Field x = c.getClass().getDeclaredField(f);
        x.setAccessible(true);
        x.setInt(c, v);
    }
    private int selGet(String f) throws Exception {
        Object c = selCtl();
        java.lang.reflect.Field x = c.getClass().getDeclaredField(f);
        x.setAccessible(true);
        return x.getInt(c);
    }
    private void selRender() {
        try { Object c = selCtl(); c.getClass().getMethod("render").invoke(c); } catch (Throwable ignored) { }
        termView.invalidate();
    }
    /** Sao chép: đang chọn thì chép vùng chọn, không thì chép cả màn hình + lịch sử cuộn */
    private void copyTerm() {
        if (termView == null || termView.mEmulator == null) return;
        String t = null;
        try {
            if (termView.isSelectingText()) {
                t = termView.mEmulator.getSelectedText(selGet("mSelX1"), selGet("mSelY1"), selGet("mSelX2"), selGet("mSelY2"));
                termView.stopTextSelectionMode();
            } else t = termView.mEmulator.getScreen().getTranscriptText();
        } catch (Throwable ignored) { }
        if (t == null || t.trim().isEmpty()) return;
        android.content.ClipboardManager cm = (android.content.ClipboardManager) a.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("terminal", t.trim()));
        Tip.makeText(a, S(R.string.term_copied), Tip.LENGTH_SHORT).show();
    }

    private void selectAll() {
        try {
            int top = -termView.mEmulator.getScreen().getActiveTranscriptRows();
            selSet("mSelX1", 0); selSet("mSelY1", top);
            selSet("mSelX2", termView.mEmulator.mColumns - 1); selSet("mSelY2", termView.mEmulator.mRows - 1);
            selRender();
        } catch (Throwable ignored) { }
    }
    /** phím mũi tên khi đang chọn: kéo đầu cuối vùng chọn (←→ một ký tự, ↑↓ một dòng) */
    private boolean selMove(int dx, int dy) {
        if (termView == null || !termView.isSelectingText() || termView.mEmulator == null) return false;
        try {
            int cols = termView.mEmulator.mColumns, rows = termView.mEmulator.mRows;
            int top = -termView.mEmulator.getScreen().getActiveTranscriptRows();
            int x = selGet("mSelX2") + dx, y = selGet("mSelY2") + dy;
            if (x < 0) { if (y > top) { y--; x = cols - 1; } else x = 0; }
            if (x >= cols) { if (y < rows - 1) { y++; x = 0; } else x = cols - 1; }
            y = Math.max(top, Math.min(rows - 1, y));
            int y1 = selGet("mSelY1"), x1 = selGet("mSelX1");
            if (y < y1 || (y == y1 && x < x1)) return true;   // không kéo qua đầu vùng chọn
            selSet("mSelX2", x); selSet("mSelY2", y);
            selRender();
        } catch (Throwable ignored) { }
        return true;
    }

    private void writeBytes(byte[] b) {
        if (session == null || !session.isRunning()) return;
        termView.imeReset();
        termView.toBottom();
        session.write(b, 0, b.length);
    }

    private void paintModifiers() {
        if (ctrlKey == null || altKey == null) return;
        if (theme == null) return;
        for (Button b : new Button[]{ctrlKey, altKey}) {
            boolean on = b == ctrlKey ? termClient.ctrl : termClient.alt;
            b.setTextColor(on ? theme.keyOnText() : theme.keyText());
            if (theme.ios()) b.setBackground(theme.key(a, on));
            b.setSelected(on);
        }
    }
}
