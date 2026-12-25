package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Danh sách công cụ, một nơi duy nhất: nút nổi, bảng chọn và thẻ Công cụ trong Cài đặt đều đọc từ đây. Tên mục (id) được lưu lại nên không đổi.
 * Quét virus không nằm ở đây: có sẵn ở tab Kiểm tra.
 */
final class CongCu {
    private CongCu() {}
    static final String TERM = "term", FILES = "files", LOG = "log", APPS = "apps", FW = "fw", SYS = "sys", JANK = "jank", APP = "app", APK = "apk", FIX = "fix", PKG = "pkg", MAY = "may", PV = "pv";
    private static final String[] ID = {TERM, FILES, LOG, APPS, FW, MAY, SYS, JANK, APP, APK, FIX, PKG, PV};
    private static final int[] TEN = {R.string.n_term, R.string.n_files, R.string.n_log, R.string.n_apps, R.string.n_fw, R.string.n_may, R.string.n_sys, R.string.n_jank, R.string.n_app, R.string.n_apk, R.string.n_fix, R.string.n_pkg, R.string.n_pv};
    private static final int[] HINH = {R.drawable.ic_n_term, R.drawable.ic_n_tep, R.drawable.ic_n_log, R.drawable.ic_n_app, R.drawable.ic_n_lua, R.drawable.ic_n_may, R.drawable.ic_n_nen, R.drawable.ic_n_giat, R.drawable.ic_n_kiem, R.drawable.ic_n_apk, R.drawable.ic_n_sua, R.drawable.ic_n_goi, R.drawable.ic_n_pv};

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(ThemeSpec.PREFS, 0); }
    static boolean bat(Context c) { return prefs(c).getBoolean("nut_bat", true); }
    static boolean trai(Context c) { return prefs(c).getBoolean("nut_trai", false); }
    static boolean voTan(Context c) { return prefs(c).getBoolean("nut_vo_tan", false); }
    static int ten(String id) { return TEN[Arrays.asList(ID).indexOf(id)]; }

    /** thứ tự người dùng đã xếp; mục lạ hay trùng thì bỏ, mục mới của bản sau thì thêm vào cuối */
    static List<String> thuTu(Context c) {
        List<String> co = Arrays.asList(ID), r = new ArrayList<>();
        for (String s : prefs(c).getString("nut_thu_tu", "").split(",")) if (co.contains(s) && !r.contains(s)) r.add(s);
        for (String s : ID) if (!r.contains(s)) r.add(s);
        return r;
    }
    static void luu(Context c, List<String> l) { prefs(c).edit().putString("nut_thu_tu", String.join(",", l)).apply(); }

    /** mở một công cụ từ màn hình nào cũng được. Quản lý app, tường lửa, gói lệnh mở ngay tại chỗ; còn lại nằm ở ToolsActivity */
    static void mo(Activity a, String id) {
        if (a instanceof ToolsActivity) ((ToolsActivity) a).mo(id);
        else if (!(a instanceof MainActivity) || !((MainActivity) a).mo(id)) App.go(a, ToolsActivity.class, id);
    }

    /** bảng chọn: dùng khi tắt nút nổi */
    static AlertDialog bang(Activity a) {
        final List<String> l = thuTu(a);
        String[] n = new String[l.size()];
        for (int i = 0; i < n.length; i++) n[i] = a.getString(ten(l.get(i)));
        return Ui.show(a, new AlertDialog.Builder(a).setTitle(R.string.quick_title).setItems(n, (d, i) -> mo(a, l.get(i))).setNegativeButton(R.string.btn_close, null));
    }

    /** nút nổi đang gắn trên một màn hình */
    static final class Nut {
        private final NutNoi v;
        private final String kieu;
        private Nut(NutNoi v, String kieu) { this.v = v; this.kieu = kieu; }
        /** hien = false: ẩn (đang nhập PIN, đang gõ phím); day = chỗ chừa dưới đáy, tính bằng điểm ảnh */
        void dat(boolean hien, int day) {
            if (v.cachDay != day) { v.cachDay = day; v.invalidate(); }
            if (hien != (v.getVisibility() == View.VISIBLE)) v.an(!hien);
        }
        /** đóng bánh xe (nút Quay lại); false = vốn đang đóng */
        boolean dong() { return v.back(); }
        private int gom;
        /** trang cuộn thêm d điểm ảnh, đang ở vị trí y: cuộn xuống thì nút né đi để không che nội dung, cuộn lên hoặc về đầu trang thì hiện lại */
        void cuon(int y, int d) {
            gom = d > 0 == gom > 0 ? gom + d : d;
            int m = Ui.px(v.getContext(), 24);
            if (y <= m || gom < -m) neDi(false); else if (gom > m) neDi(true);
        }
        void neDi(boolean n) { if (v.ne(n)) gom = 0; }
        /** bàn phím rời, điều khiển: xoay và chọn mục khi bánh xe đang mở */
        boolean phim(android.view.KeyEvent e) { return v.phim(e); }
    }

    /** gắn nút nổi lên trên cùng của khung; cài đặt không đổi thì giữ nút cũ. Trả null khi người dùng đã tắt nút */
    static Nut gan(Activity a, FrameLayout khung, Nut cu) {
        List<String> l = thuTu(a);
        String kieu = bat(a) ? trai(a) + "" + voTan(a) + String.join(",", l) : "";
        if (cu != null && cu.kieu.equals(kieu)) return cu;
        if (cu != null) khung.removeView(cu.v);
        if (kieu.isEmpty()) return null;
        NutNoi.Muc[] m = new NutNoi.Muc[l.size()];
        for (int i = 0; i < m.length; i++) {
            final String id = l.get(i);
            int k = Arrays.asList(ID).indexOf(id);
            m[i] = new NutNoi.Muc(a, TEN[k], HINH[k], () -> mo(a, id));
        }
        NutNoi v = new NutNoi(a, m);
        v.trai = trai(a);
        v.voTan = voTan(a);
        khung.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return new Nut(v, kieu);
    }

    // ---------- Cài đặt ----------
    /** thẻ "Nút nổi": bật/tắt, bên trái/phải, thứ tự. doi = gọi lại khi có thay đổi */
    static LinearLayout the(Activity a, Runnable doi) {
        LinearLayout c = Ui.card(a);
        c.addView(Ui.title(a, a.getString(R.string.nut_title), 16));
        TextView t = Ui.text(a, 13, Ui.DIM);
        t.setText(R.string.nut_cach);
        t.setPadding(0, Ui.px(a, 4), 0, Ui.px(a, 4));
        c.addView(t);
        c.addView(Ui.toggle(a, a.getString(R.string.nut_bat), bat(a), null, null, (v, on) -> { prefs(a).edit().putBoolean("nut_bat", on).apply(); doi.run(); }));
        if (!bat(a)) return c;
        c.addView(Ui.toggle(a, a.getString(R.string.nut_trai), trai(a), null, null, (v, on) -> { prefs(a).edit().putBoolean("nut_trai", on).apply(); doi.run(); }));
        c.addView(Ui.toggle(a, a.getString(R.string.nut_vo_tan), voTan(a), null, null, (v, on) -> { prefs(a).edit().putBoolean("nut_vo_tan", on).apply(); doi.run(); }));
        Button b = Ui.secondary(a, a.getString(R.string.nut_xep));
        b.setOnClickListener(v -> xep(a, doi));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 44));
        lp.topMargin = Ui.px(a, 8);
        c.addView(b, lp);
        return c;
    }

    /** thẻ "Công cụ": cùng các mục, dạng nút thường (khi tắt nút nổi) */
    static LinearLayout luoi(Activity a) {
        LinearLayout c = Ui.card(a);
        c.addView(Ui.title(a, a.getString(R.string.quick_title), 16));
        List<String> l = thuTu(a);
        for (int i = 0; i < l.size(); i += 2) {
            LinearLayout r = new LinearLayout(a);
            for (int k = i; k < i + 2; k++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.px(a, 44), 1);
                if (k > i) lp.leftMargin = Ui.px(a, 8);
                if (k >= l.size()) { r.addView(new View(a), lp); continue; }
                final String id = l.get(k);
                Button b = Ui.secondary(a, a.getString(ten(id)));
                b.setOnClickListener(v -> mo(a, id));
                r.addView(b, lp);
            }
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rl.topMargin = Ui.px(a, i == 0 ? 10 : 8);
            c.addView(r, rl);
        }
        return c;
    }

    /** sắp xếp các mục bằng ▲ ▼; đổi là lưu ngay */
    static AlertDialog xep(Activity a, Runnable doi) {
        LinearLayout col = Ui.col(a);
        col.setPadding(Ui.px(a, 20), Ui.px(a, 8), Ui.px(a, 16), 0);
        hang(a, col, thuTu(a), doi);
        ScrollView sv = new ScrollView(a);
        sv.addView(col);
        return Ui.show(a, new AlertDialog.Builder(a).setTitle(R.string.nut_xep).setView(sv).setPositiveButton(R.string.btn_close, null)
                .setNeutralButton(R.string.nut_goc, (d, w) -> { prefs(a).edit().remove("nut_thu_tu").apply(); doi.run(); }));
    }
    private static void hang(Activity a, LinearLayout col, List<String> l, Runnable doi) {
        col.removeAllViews();
        for (int i = 0; i < l.size(); i++) {
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = Ui.text(a, 15, Ui.TEXT);
            String ten = a.getString(ten(l.get(i)));
            t.setText((i + 1) + ". " + ten);
            r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            for (int d : new int[]{-1, 1}) {
                final int tu = i, toi = i + d;
                Button b = Ui.chip(a, d < 0 ? "▲" : "▼");
                b.setContentDescription(a.getString(d < 0 ? R.string.nut_len : R.string.nut_xuong, ten));
                boolean duoc = toi >= 0 && toi < l.size();
                b.setEnabled(duoc);
                b.setAlpha(duoc ? 1f : 0.35f);
                b.setOnClickListener(v -> { java.util.Collections.swap(l, tu, toi); luu(a, l); hang(a, col, l, doi); doi.run(); });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(a, 48), Ui.px(a, 44));
                lp.setMargins(Ui.px(a, 6), Ui.px(a, 2), 0, Ui.px(a, 2));
                r.addView(b, lp);
            }
            col.addView(r);
        }
    }
}
