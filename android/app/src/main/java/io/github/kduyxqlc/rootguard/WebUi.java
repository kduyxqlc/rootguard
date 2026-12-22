package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** Mảnh ghép giao diện của trình duyệt: bảng trượt từ dưới lên, ô biểu tượng, hàng công tắc. Không chạm WebView. */
final class WebUi {
    private WebUi() {}

    /** màu của chế độ riêng tư: nhìn là biết đang ở đâu */
    static final int PRIVATE = 0xFFA78BFA;

    /** bảng nằm sát đáy, gần ngón tay; nội dung dài thì cuộn */
    static Dialog sheet(Activity a, View body) {
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = Ui.col(a);
        float r = Ui.px(a, 22);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Ui.CARD);
        g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        box.setBackground(g);
        View grip = new View(a);
        grip.setBackground(Ui.round(a, Ui.LINE, 2));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(Ui.px(a, 36), Ui.px(a, 4));
        gl.gravity = Gravity.CENTER_HORIZONTAL;
        gl.setMargins(0, Ui.px(a, 10), 0, Ui.px(a, 6));
        box.addView(grip, gl);
        ScrollView sv = new ScrollView(a);
        sv.addView(body);
        box.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        d.setContentView(box);
        d.setCanceledOnTouchOutside(true);
        Window w = d.getWindow();
        MainActivity.secure(w);
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.setGravity(Gravity.BOTTOM);
        w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        w.setWindowAnimations(android.R.style.Animation_InputMethod);
        return d;
    }

    static LinearLayout body(Activity a) {
        LinearLayout c = Ui.col(a);
        c.setPadding(Ui.px(a, 16), Ui.px(a, 4), Ui.px(a, 16), Ui.px(a, 18));
        return c;
    }

    static ImageView icon(Activity a, int res, int color) {
        ImageView v = new ImageView(a);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(color));
        return v;
    }

    /** ô vuông: biểu tượng trên, chữ dưới; bốn ô một hàng */
    static void tile(Activity a, LinearLayout row, int res, String label, View.OnClickListener l) {
        LinearLayout t = Ui.col(a);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.pressable(a, Ui.outlined(a, Ui.CARD2, Ui.LINE, 16)));
        t.setMinimumHeight(Ui.px(a, 76));
        t.setPadding(Ui.px(a, 4), Ui.px(a, 12), Ui.px(a, 4), Ui.px(a, 8));
        t.addView(icon(a, res, Ui.TEXT), new LinearLayout.LayoutParams(Ui.px(a, 24), Ui.px(a, 24)));
        TextView x = Ui.text(a, 12, Ui.TEXT);
        x.setText(label);
        x.setGravity(Gravity.CENTER);
        x.setMaxLines(2);
        x.setPadding(0, Ui.px(a, 6), 0, 0);
        t.addView(x);
        t.setClickable(true);
        t.setFocusable(true);
        t.setContentDescription(label);
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        if (row.getChildCount() > 0) lp.setMargins(Ui.px(a, 8), 0, 0, 0);
        row.addView(t, lp);
    }

    /** nhóm các hàng trong một khung bo góc */
    static LinearLayout group(Activity a, LinearLayout parent) {
        LinearLayout g = Ui.col(a);
        g.setBackground(Ui.outlined(a, Ui.CARD2, Ui.LINE, 16));
        g.setPadding(Ui.px(a, 4), Ui.px(a, 4), Ui.px(a, 4), Ui.px(a, 4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.px(a, 12), 0, 0);
        parent.addView(g, lp);
        return g;
    }

    /** hàng: biểu tượng · tên + dòng phụ · phần cuối (công tắc, mũi tên, nút) */
    static LinearLayout row(Activity a, LinearLayout g, int res, int tint, String name, String sub, View end, View.OnClickListener l) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.px(a, 52));
        r.setPadding(Ui.px(a, 12), Ui.px(a, 6), Ui.px(a, 8), Ui.px(a, 6));
        r.addView(icon(a, res, tint), new LinearLayout.LayoutParams(Ui.px(a, 22), Ui.px(a, 22)));
        LinearLayout c = Ui.col(a);
        c.setPadding(Ui.px(a, 14), 0, Ui.px(a, 8), 0);
        TextView n = Ui.text(a, 15, Ui.TEXT);
        n.setText(name);
        c.addView(n);
        if (sub != null) {
            TextView s = Ui.text(a, 12, Ui.DIM);
            s.setText(sub);
            c.addView(s);
        }
        r.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (end != null) r.addView(end);
        if (l != null) {
            r.setBackground(Ui.pressable(a, Ui.round(a, 0, 12)));
            r.setClickable(true);
            r.setFocusable(true);
            r.setOnClickListener(l);
        }
        g.addView(r);
        return r;
    }

    /** hàng có công tắc: chạm cả hàng hay chạm công tắc đều được. off != null: không dùng được, nói rõ vì sao */
    static Switch toggle(Activity a, LinearLayout g, int res, int tint, String name, String sub, boolean on, String off, CompoundButton.OnCheckedChangeListener l) {
        Switch s = new Switch(a);
        int[][] st = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(st, new int[]{tint, Ui.DIM}));
        s.setTrackTintList(new ColorStateList(st, new int[]{Ui.alpha(tint, 0x80), 0x40FFFFFF}));
        s.setMinHeight(Ui.px(a, 48));
        s.setMinWidth(Ui.px(a, 52));
        s.setContentDescription(name);
        s.setChecked(off == null && on);
        s.setEnabled(off == null);
        if (off == null) s.setOnCheckedChangeListener(l);
        LinearLayout r = row(a, g, res, off == null && tint != Ui.RED ? tint : Ui.DIM, name, off != null ? off : sub, s, off == null ? v -> s.toggle() : null);
        if (off != null) r.setAlpha(0.6f);
        return s;
    }

    /** chữ đầu của tên trang trong ô tròn màu (không tải biểu tượng của trang) */
    static TextView badge(Activity a, String host) {
        String h = host == null ? "" : host.startsWith("www.") ? host.substring(4) : host;
        int[] c = {0xFF2563EB, 0xFF059669, 0xFFB45309, 0xFFBE185D, 0xFF7C3AED, 0xFF0E7490};
        TextView t = Ui.text(a, 16, 0xFFFFFFFF);
        t.setTypeface(Ui.MEDIUM);
        t.setText(h.isEmpty() ? "•" : h.substring(0, 1).toUpperCase(java.util.Locale.ROOT));
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(a, h.isEmpty() ? Ui.LINE : c[(h.hashCode() & 0x7fffffff) % c.length], 12));
        return t;
    }

    static TextView oneLine(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    static TextView note(Activity a, LinearLayout c, String s, int color) {
        TextView t = Ui.text(a, 13, color);
        t.setText(s);
        t.setPadding(0, Ui.px(a, 8), 0, 0);
        c.addView(t);
        return t;
    }
}
