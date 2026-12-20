package io.github.kduyxqlc.rootguard;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Màu theo logo (khiên đỏ trên nền than) và vài khối giao diện dùng chung. */
final class Ui {
    static final int BG = 0xFF0E1013, CARD = 0xFF1C1F25, CARD2 = 0xFF262A32, LINE = 0xFF3A3F48;
    static final int RED = 0xFFE53935, RED_DARK = 0xFFC81E1E, TEXT = 0xFFECEFF1, DIM = 0xFF8A929C;
    static final int OK = 0xFF43A047, WARN = 0xFFFFB300;

    private Ui() {}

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

    static LinearLayout card(Context c) {
        LinearLayout l = col(c);
        l.setBackground(round(c, CARD, 16));
        int p = px(c, 16);
        l.setPadding(p, p, p, p);
        return l;
    }

    static LinearLayout.LayoutParams cardLp(Context c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        int m = px(c, 12);
        lp.setMargins(m, px(c, 10), m, 0);
        return lp;
    }

    static TextView text(Context c, float sp, int color) {
        TextView t = new TextView(c);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    static TextView title(Context c, String s, float sp) {
        TextView t = text(c, sp, TEXT);
        t.setText(s);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** nút chính: nền đỏ, chữ trắng */
    static Button primary(Context c, String s) {
        Button b = base(c, s);
        b.setBackground(round(c, RED, 24));
        b.setTextColor(0xFFFFFFFF);
        return b;
    }

    /** nút phụ: nền xám, chữ sáng */
    static Button secondary(Context c, String s) {
        Button b = base(c, s);
        b.setBackground(round(c, CARD2, 24));
        b.setTextColor(TEXT);
        return b;
    }

    /** chip nhỏ cho hàng lệnh nhanh */
    static Button chip(Context c, String s) {
        Button b = base(c, s);
        b.setBackground(round(c, CARD2, 14));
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
        sw.setTextSize(14);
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
        return b;
    }
}
