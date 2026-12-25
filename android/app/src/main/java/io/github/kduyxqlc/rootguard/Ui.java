package io.github.kduyxqlc.rootguard;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Khối giao diện dùng chung. Màu/bo góc/kiểu chữ là token lấy từ {@link ThemeSpec} (đổi chủ đề = gọi {@link #apply}
 * trước khi dựng màn hình). Tên cũ (BG, CARD, RED…) giữ nguyên để mọi tab dùng chung.
 */
final class Ui {
    static int BG, CARD, CARD2, LINE, RED, RED_DARK, TEXT, DIM, OK, WARN, TERM_BG;
    static float R_CARD, R_BTN, R_CHIP;
    static Typeface SANS, MEDIUM, MONO;
    static ThemeSpec theme;
    static { apply(ThemeSpec.DEFAULT); }

    static void apply(ThemeSpec t) {
        theme = t;
        BG = t.bg; CARD = t.surface; CARD2 = t.surface2; LINE = t.line; RED = t.accent; RED_DARK = t.accentDark;
        TEXT = t.text; DIM = t.dim; OK = t.ok; WARN = t.warn; TERM_BG = t.termBg;
        R_CARD = t.radiusCard; R_BTN = t.radiusButton; R_CHIP = t.radiusChip;
        SANS = Typeface.create(t.sans, Typeface.NORMAL);
        MEDIUM = Typeface.create(t.sansMedium, Typeface.NORMAL);
        MONO = Typeface.create(t.mono, Typeface.NORMAL);
    }

    /** chỉ màn công cụ (ToolsActivity: terminal, tệp, log) cho chụp để người dùng gửi ảnh; còn lại đều chặn, kể cả khi không rõ của màn nào */
    static boolean open(Context c) {
        while (c instanceof android.content.ContextWrapper) {
            if (c instanceof ToolsActivity) return true;
            if (c instanceof android.app.Activity) return false;
            c = ((android.content.ContextWrapper) c).getBaseContext();
        }
        return false;
    }

    /** tạo hộp thoại, chặn chụp nếu thuộc màn hình cần chặn, rồi hiện. Mọi hộp thoại của app đi qua đây hoặc {@link #secure} */
    static android.app.AlertDialog show(Context c, android.app.AlertDialog.Builder b) {
        android.app.AlertDialog d = b.create();
        secure(c, d.getWindow());
        d.show();
        return d;
    }

    /** chặn chụp/quay màn hình và ảnh xem trước ở Gần đây (PIN, trạng thái bảo mật) */
    static void secure(Context c, android.view.Window w) {
        if (open(c)) return;
        if (w != null) w.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        // Android 12+: ẩn lớp phủ của app khác trên cửa sổ Root Guard (chống lừa bấm)
        if (w != null && android.os.Build.VERSION.SDK_INT >= 31) {
            try { w.getClass().getMethod("setHideOverlayWindows", boolean.class).invoke(w, true); } catch (Throwable ignored) { }
        }
    }

    private Ui() {}

    /** màu c với độ đục a (0-255) */
    static int alpha(int c, int a) { return (c & 0x00FFFFFF) | (a << 24); }

    static int px(Context c, float dp) { return (int) (dp * c.getResources().getDisplayMetrics().density + 0.5f); }

    static GradientDrawable round(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(px(c, radiusDp));
        return g;
    }

    static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    /** nền bo góc có viền mảnh */
    static GradientDrawable outlined(Context c, int fill, int stroke, float radiusDp) {
        GradientDrawable g = round(c, fill, radiusDp);
        g.setStroke(Math.max(1, px(c, 1)), stroke);
        return g;
    }

    /** nền có hiệu ứng chạm (gợn) */
    static android.graphics.drawable.Drawable pressable(Context c, android.graphics.drawable.Drawable bg) {
        return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33FFFFFF), bg, null);
    }

    static LinearLayout card(Context c) {
        LinearLayout l = col(c);
        l.setBackground(outlined(c, CARD, LINE, R_CARD));
        int p = px(c, 16);
        l.setPadding(p, p, p, p);
        return l;
    }

    static LinearLayout.LayoutParams cardLp(Context c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        int m = px(c, 14);
        lp.setMargins(m, px(c, 12), m, 0);
        return lp;
    }

    static TextView text(Context c, float sp, int color) {
        TextView t = new TextView(c);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(SANS);
        t.setLineSpacing(0, 1.12f);
        return t;
    }

    static TextView title(Context c, String s, float sp) {
        TextView t = text(c, sp, TEXT);
        t.setText(s);
        t.setTypeface(MEDIUM, Typeface.BOLD);
        t.setLetterSpacing(-0.01f);
        return t;
    }

    /** nhãn nhóm nhỏ, chữ hoa, giãn chữ (đầu mỗi phần của Cài đặt) */
    static TextView section(Context c, String s) {
        TextView t = text(c, 12, DIM);
        t.setText(s.toUpperCase(java.util.Locale.ROOT));
        t.setTypeface(MEDIUM);
        t.setLetterSpacing(0.1f);
        t.setPadding(px(c, 18), px(c, 18), px(c, 18), 0);
        return t;
    }

    /** nút chính: nền đỏ, chữ trắng */
    static Button primary(Context c, String s) {
        Button b = base(c, s);
        b.setBackground(pressable(c, round(c, RED, R_BTN)));
        b.setTextColor(0xFFFFFFFF);
        return b;
    }

    /** nút phụ: nền xám, chữ sáng */
    static Button secondary(Context c, String s) {
        Button b = base(c, s);
        b.setBackground(pressable(c, outlined(c, CARD2, LINE, R_BTN)));
        b.setTextColor(TEXT);
        return b;
    }

    /** chip nhỏ cho hàng lệnh nhanh */
    static Button chip(Context c, String s) {
        Button b = base(c, s);
        b.setBackground(pressable(c, outlined(c, CARD2, LINE, R_CHIP)));
        b.setTextColor(TEXT);
        b.setTextSize(13);
        b.setMinHeight(px(c, 40));
        b.setMinimumHeight(px(c, 40));
        int h = px(c, 12), v = px(c, 6);
        b.setPadding(h, v, h, v);
        return b;
    }

    /**
     * Công tắc tuỳ chọn. missing == null: dùng được. missing != null: công tắc mờ (không bật được) + một dòng nói rõ
     * thiếu gì; chạm cả khối -> fix (mở đúng chỗ sửa), fix == null thì chỉ là chữ giải thích.
     */
    static LinearLayout toggle(Context c, String label, boolean checked, String missing, Runnable fix,
                               android.widget.CompoundButton.OnCheckedChangeListener l) {
        LinearLayout box = col(c);
        android.widget.Switch sw = new android.widget.Switch(c);
        sw.setText(label);
        sw.setTextSize(15);
        sw.setTypeface(SANS);
        sw.setMinHeight(px(c, 48));
        int[][] st = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new android.content.res.ColorStateList(st, new int[]{RED, DIM}));
        sw.setTrackTintList(new android.content.res.ColorStateList(st, new int[]{0x80E53935, 0x40FFFFFF}));
        box.addView(sw, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        if (missing == null) {
            sw.setTextColor(TEXT);
            sw.setChecked(checked);
            sw.setOnCheckedChangeListener(l);
            return box;
        }
        // mờ: không cho bật, chạm chuyển cho khối cha (disabled + không clickable thì sự kiện chạm đi lên cha)
        sw.setChecked(false);
        sw.setEnabled(false);
        sw.setClickable(false);
        sw.setFocusable(false);
        sw.setTextColor(DIM);
        sw.setAlpha(0.6f);
        TextView h = text(c, 13, fix != null ? WARN : DIM);
        h.setText(fix != null ? missing + " ›" : missing);
        h.setPadding(0, 0, 0, px(c, 6));
        box.addView(h);
        box.setContentDescription(label + ". " + missing);
        if (fix != null) {
            box.setClickable(true);
            box.setFocusable(true);
            box.setMinimumHeight(px(c, 48));
            box.setOnClickListener(v -> fix.run());
        }
        return box;
    }

    private static Button base(Context c, String s) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER);
        b.setStateListAnimator(null);
        b.setTypeface(MEDIUM);
        b.setTextSize(14);
        return b;
    }
}
