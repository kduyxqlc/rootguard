package io.github.kduyxqlc.rootguard;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import com.termux.terminal.TerminalColors;
import com.termux.terminal.TextStyle;
import com.termux.view.TerminalRenderer;

/**
 * Giao diện của trang Terminal: màu chữ, nền, hàng phím, phông.
 * 12 bộ màu lấy từ NewTerm (terminal của iOS jailbreak): github.com/hbang/NewTerm, tệp Resources/Themes.plist, Apache-2.0.
 * Bộ không ghi 16 màu ANSI thì NewTerm dùng màu hệ thống của iOS, ở đây cũng vậy.
 */
final class TermTheme {
    static final String KEY = "term_theme", FONT = "term_ios_font", VI = "term_vi", COPY = "term_osc52";

    final String id, name;
    final int bg, fg, bold, cursor;
    private final int[] ansi;
    final boolean dark;

    private TermTheme(String id, String name, int bg, int fg, int bold, int cursor, boolean dark, int[] ansi) {
        this.id = id; this.name = name; this.bg = 0xFF000000 | bg; this.fg = 0xFF000000 | fg; this.bold = 0xFF000000 | bold; this.cursor = 0xFF000000 | cursor;
        this.dark = dark; this.ansi = ansi;
    }

    static final TermTheme[] ALL = {
            new TermTheme("rootguard", "Root Guard", 0x06070A, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, true, null),
            new TermTheme("basic", "Basic", 0xffffff, 0x000000, 0x000000, 0x7f7f7f, false, null),
            new TermTheme("basic-dark", "Basic (Dark)", 0x1e1e1e, 0xffffff, 0xffffff, 0x9d9d9d, true, null),
            new TermTheme("grass", "Grass", 0x13773d, 0xfff0a5, 0xffb03b, 0x8e2800, false, null),
            new TermTheme("homebrew", "Homebrew", 0x000000, 0x13773d, 0x00ff00, 0x38fe27, true, null),
            new TermTheme("kirb", "kirb", 0x0f0f0f, 0xf2f2f2, 0xffffff, 0x00d900, true, new int[]{
                    0x000000, 0xea2305, 0x63c33a, 0xf0d200, 0x0093cb, 0x8e65cb, 0x00c2ea, 0xcacaca,
                    0x797979, 0xff290d, 0x00db00, 0xeae600, 0x00a9fe, 0x7b4ebd, 0x00e8ea, 0xeaeaea}),
            new TermTheme("man-page", "Man Page", 0xfef49c, 0x000000, 0x000000, 0x7f7f7f, false, null),
            new TermTheme("novel", "Novel", 0xdfdbc3, 0x3b2322, 0x7f2a19, 0x3a2322, false, null),
            new TermTheme("ocean", "Ocean", 0x224fbc, 0xffffff, 0xffffff, 0x7f7f7f, true, null),
            new TermTheme("pro", "Pro", 0x000000, 0xf2f2f2, 0xffffff, 0x4d4d4d, true, null),
            new TermTheme("red-sands", "Red Sands", 0x7a251e, 0xd7c9a7, 0xdfbd22, 0xffffff, true, null),
            new TermTheme("silver-aerogel", "Silver Aerogel", 0x808080, 0x000000, 0xffffff, 0xd9d9d9, false, null),
            new TermTheme("vscode", "VSCode", 0x1e1e1e, 0xffffff, 0xcccccc, 0x0dbc79, true, new int[]{
                    0x000000, 0xcd3131, 0x0dbc79, 0xe5e510, 0x2472c8, 0xbc3fbc, 0x11a8cd, 0xe5e5e5,
                    0x666666, 0xf14c4c, 0x23d18b, 0xf5f543, 0x3b8eea, 0xd670d6, 0x29b8db, 0xe5e5e5}),
    };

    boolean ios() { return this != ALL[0]; }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(ThemeSpec.PREFS, 0); }

    static TermTheme saved(Context c) {
        String id = prefs(c).getString(KEY, "");
        for (TermTheme t : ALL) if (t.id.equals(id)) return t;
        return ALL[0];
    }

    // ---- màu ----
    // màu hệ thống của iOS: đỏ, lục, vàng, lam, tím, lam ngọc
    private static final int[] SYS_LIGHT = {0xFF3B30, 0x34C759, 0xFFCC00, 0x007AFF, 0xAF52DE, 0x32ADE6}, SYS_DARK = {0xFF453A, 0x30D158, 0xFFD60A, 0x0A84FF, 0xBF5AF2, 0x64D2FF};

    /** 16 màu ANSI. NewTerm cho "trắng" trùng màu chữ nên chữ trên nền trắng mất hút: ở đây lùi đi một chút. Màu nào chìm vào nền (vd chữ lam trên nền lam của Ocean) thì đẩy sáng/tối thêm cho đọc được. */
    int[] ansi16() {
        int[] a = new int[16];
        int[] sys = dark ? SYS_DARK : SYS_LIGHT;
        for (int i = 0; i < 16; i++) {
            int c = ansi != null ? ansi[i] : i == 0 ? 0x000000 : i == 7 ? (dark ? mix(fg, bg, 0.2f) : 0x8E8E93) : i == 8 ? (dark ? 0x8E8E93 : 0x6E6E73) : i == 15 ? bold : sys[i % 8 - 1];
            c |= 0xFF000000;
            a[i] = i == 0 || i == 15 ? c : readable(c, bg, 3.0);
        }
        return a;
    }

    /** độ sáng tương đối theo WCAG */
    static double lum(int c) {
        double s = 0;
        double[] k = {0.2126, 0.7152, 0.0722};
        for (int i = 0; i < 3; i++) {
            double v = ((c >> (16 - 8 * i)) & 0xFF) / 255.0;
            s += k[i] * (v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4));
        }
        return s;
    }
    static double contrast(int a, int b) { double x = lum(a), y = lum(b); return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05); }

    static int mix(int a, int b, float t) {
        int r = 0xFF;
        for (int i = 16; i >= 0; i -= 8) r = r << 8 | Math.round(((a >> i) & 0xFF) * (1 - t) + ((b >> i) & 0xFF) * t);
        return r;
    }

    /** giữ nguyên nếu đủ rõ, không thì trộn dần với trắng hoặc đen (bên nào tương phản với nền hơn) tới khi đủ */
    static int readable(int c, int bg, double min) {
        int to = contrast(0xFFFFFFFF, bg) >= contrast(0xFF000000, bg) ? 0xFFFFFFFF : 0xFF000000;
        for (int i = 0; i <= 20; i++) {
            int m = mix(c, to, i / 20f);
            if (contrast(m, bg) >= min) return m;
        }
        return to;
    }

    /** đặt màu cho mọi phiên đang mở và phiên mở sau */
    void apply(Iterable<Sess> open) {
        int[] d = TerminalColors.COLOR_SCHEME.mDefaultColors;
        TerminalColors.COLOR_SCHEME.updateWith(new java.util.Properties());   // về bộ gốc của Termux
        if (ios()) System.arraycopy(ansi16(), 0, d, 0, 16);
        d[TextStyle.COLOR_INDEX_FOREGROUND] = fg;
        d[TextStyle.COLOR_INDEX_BACKGROUND] = bg;
        d[TextStyle.COLOR_INDEX_CURSOR] = readable(cursor, bg, 2.0);
        TerminalRenderer.sBoldColor = bold == fg ? 0 : bold;
        for (Sess s : open) if (s.term.getEmulator() != null) s.term.getEmulator().mColors.reset();
    }

    // ---- hàng phím ----
    int bar() { return !ios() ? Ui.CARD : dark ? 0xFF1C1C1E : 0xFFCACDD3; }
    int keyBg() { return !ios() ? Ui.CARD2 : dark ? 0xFF59595B : 0xFFFFFFFF; }
    int keyText() { return !ios() ? Ui.TEXT : dark ? 0xFFFFFFFF : 0xFF000000; }
    /** phím CTRL/ALT đang bật */
    int keyOnBg() { return !ios() ? Ui.CARD2 : dark ? 0xFFD9D9DA : 0xFF7F8796; }
    int keyOnText() { return !ios() ? Ui.RED : dark ? 0xFF000000 : 0xFFFFFFFF; }

    android.graphics.drawable.Drawable key(Context c, boolean on) {
        if (!ios()) return Ui.pressable(c, Ui.outlined(c, Ui.CARD2, Ui.LINE, 9));
        // phím iOS: bo góc nhỏ, không viền, bóng cứng 1 điểm ở mép dưới
        android.graphics.drawable.LayerDrawable l = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{
                Ui.round(c, dark ? 0xCC000000 : 0xFF898A8D, 6), Ui.round(c, on ? keyOnBg() : keyBg(), 6)});
        l.setLayerInset(0, 0, Ui.px(c, 1), 0, 0);
        l.setLayerInset(1, 0, 0, 0, Ui.px(c, 1));
        return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x22000000), l, null);
    }

    // ---- phông ----
    private static Typeface iosFont;
    static boolean iosFont(Context c) { return prefs(c).getBoolean(FONT, saved(c).ios()); }

    /** DejaVu Sans Mono: cùng gốc với Menlo của Apple, đủ chữ tiếng Việt, giấy phép tự do */
    static Typeface font(Context c) {
        if (!iosFont(c)) return Ui.MONO;
        return iosFontOr(c);
    }

    // ---- chọn ----
    /** danh sách xem trước, mỗi dòng vẽ bằng chính màu của nó */
    static void pick(android.app.Activity a, Runnable done) {
        android.widget.LinearLayout l = Ui.col(a);
        int p = Ui.px(a, 14);
        l.setPadding(p, p, p, p);
        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.addView(l);
        android.app.AlertDialog[] d = new android.app.AlertDialog[1];
        String now = saved(a).id;
        for (TermTheme t : ALL) {
            android.widget.TextView v = t.preview(a, t.id.equals(now));
            v.setOnClickListener(x -> {
                prefs(a).edit().putString(KEY, t.id).apply();
                if (d[0] != null) d[0].dismiss();
                done.run();
            });
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, 0, 0, Ui.px(a, 10));
            l.addView(v, lp);
        }
        d[0] = Ui.show(a, new android.app.AlertDialog.Builder(a).setTitle(R.string.tt_title).setView(sv).setNegativeButton(R.string.btn_cancel, null));
    }

    android.widget.TextView preview(Context c, boolean on) {
        int[] k = ios() ? ansi16() : new int[]{0, 0xFFCD0000, 0xFF00CD00, 0xFFCDCD00, 0xFF6495ED, 0xFFCD00CD, 0xFF00CDCD, 0, 0, 0xFFFF0000, 0xFF00FF00, 0xFFFFFF00, 0xFF5C5CFF, 0xFFFF00FF, 0xFF00FFFF, 0};
        android.text.SpannableStringBuilder s = new android.text.SpannableStringBuilder();
        put(s, (on ? "✓ " : "") + name + "\n", bold, true);
        put(s, "root", k[9], true); put(s, ":", fg, false); put(s, "~", k[12], true); put(s, "# ls  ", fg, false);
        put(s, "Android ", k[4], true); put(s, "gh.sh ", k[2], true); put(s, "tiếng Việt", k[3], false);
        android.widget.TextView v = Ui.text(c, 13, fg);
        v.setTypeface(ios() ? iosFontOr(c) : Ui.MONO);
        v.setText(s);
        v.setSingleLine(false);
        int p = Ui.px(c, 12);
        v.setPadding(p, p, p, p);
        v.setBackground(Ui.pressable(c, Ui.outlined(c, bg, on ? Ui.RED : Ui.LINE, 12)));
        v.setContentDescription(name + (on ? ", " + c.getString(R.string.tt_on) : ""));
        return v;
    }
    private static Typeface iosFontOr(Context c) {
        if (iosFont == null) try { iosFont = Typeface.createFromAsset(c.getApplicationContext().getAssets(), "fonts/DejaVuSansMono.ttf"); } catch (RuntimeException e) { return Ui.MONO; }
        return iosFont;
    }
    private static void put(android.text.SpannableStringBuilder s, String t, int color, boolean b) {
        int i = s.length();
        s.append(t);
        s.setSpan(new android.text.style.ForegroundColorSpan(color), i, s.length(), 0);
        if (b) s.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), i, s.length(), 0);
    }
}
