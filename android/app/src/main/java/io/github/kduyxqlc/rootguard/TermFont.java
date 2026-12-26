package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * Phông của Terminal. Danh sách theo NewTerm, chỉ giữ phông đủ chữ tiếng Việt và khung kẻ
 * (Fira Code, Hack, Anonymous Pro, Ubuntu Mono thiếu khoảng 50 chữ có dấu; SF Mono, Menlo, Courier là phông riêng của Apple và Monotype).
 */
final class TermFont {
    static final String KEY = "term_font", TRY = "term_font_thu";
    static final int REQ = 0x7041, MAX = 16 << 20;

    final String id, name;
    private final String asset, axes;
    private TermFont(String id, String name, String asset, String axes) { this.id = id; this.name = name; this.asset = asset; this.axes = axes; }

    static final TermFont[] ALL = {
            new TermFont("system", null, null, null),
            new TermFont("jetbrains", "JetBrains Mono", "JetBrainsMono.ttf", null),
            new TermFont("cascadia", "Cascadia Code", "CascadiaCode.ttf", "'wght' 350"),
            new TermFont("sourcecode", "Source Code Pro", "SourceCodePro.otf", null),
            new TermFont("inconsolata", "Inconsolata", "Inconsolata.ttf", null),
            new TermFont("inconsolata-hep", "Inconsolata Condensed", "Inconsolata.ttf", "'wdth' 75"),
            new TermFont("inconsolata-rong", "Inconsolata Expanded", "Inconsolata.ttf", "'wdth' 125"),
            new TermFont("fixedsys", "Fixedsys Excelsior", "FixedsysExcelsior.ttf", null),
    };

    private static final java.util.Map<String, Typeface> da = new java.util.concurrent.ConcurrentHashMap<>();

    static File dir(Context c) { return new File(c.getFilesDir(), "phong"); }

    /** mã phông đang dùng; chưa chọn thì theo giao diện: kiểu iOS dùng JetBrains Mono, Root Guard dùng phông máy */
    static String id(Context c) {
        String s = TermTheme.prefs(c).getString(KEY, "");
        if (s.startsWith("tep:") && new File(dir(c), s.substring(4)).isFile()) return s;
        for (TermFont f : ALL) if (f.id.equals(s)) return s;
        return TermTheme.saved(c).ios() ? "jetbrains" : "system";
    }

    static String name(Context c, String id) {
        if (id.startsWith("tep:")) return id.substring(4).replaceFirst("\\.[a-z]+$", "");
        for (TermFont f : ALL) if (f.id.equals(id) && f.name != null) return f.name;
        return c.getString(R.string.tt_font_system);
    }

    static Typeface get(Context c) { return load(c, id(c)); }

    static synchronized Typeface load(Context c, String id) {
        if ("system".equals(id)) return Ui.MONO;
        Typeface t = da.get(id);
        if (t != null) return t;
        try {
            if (id.startsWith("tep:")) {
                // phông lạ hỏng có thể làm văng app ngay khi đọc: đánh dấu trước, lần mở sau thấy dấu còn nguyên thì bỏ phông đó
                android.content.SharedPreferences p = TermTheme.prefs(c);
                if (id.equals(p.getString(TRY, ""))) { p.edit().remove(TRY).remove(KEY).commit(); return Ui.MONO; }
                p.edit().putString(TRY, id).commit();
                t = new Typeface.Builder(new File(dir(c), id.substring(4))).build();
                if (t != null) { Paint q = new Paint(); q.setTypeface(t); q.setTextSize(40); q.measureText("Wiạ"); }
                p.edit().remove(TRY).commit();
            } else for (TermFont f : ALL) if (f.id.equals(id)) {
                Typeface.Builder b = new Typeface.Builder(c.getAssets(), "fonts/" + f.asset);
                if (f.axes != null) b.setFontVariationSettings(f.axes);
                t = b.build();
            }
        } catch (RuntimeException e) { t = null; }
        if (t == null) return Ui.MONO;
        da.put(id, t);
        return t;
    }

    // ---- trang chọn ----
    static void pick(Activity a, Runnable done) {
        LinearLayout l = Ui.col(a);
        int p = Ui.px(a, 14);
        l.setPadding(p, Ui.px(a, 6), p, p);
        ScrollView sv = new ScrollView(a);
        sv.addView(l);
        android.app.AlertDialog[] d = new android.app.AlertDialog[1];
        fill(a, l, d);
        d[0] = Ui.show(a, new android.app.AlertDialog.Builder(a).setTitle(R.string.tt_font_title).setView(sv).setPositiveButton(R.string.btn_close, null));
        d[0].setOnDismissListener(x -> done.run());
    }

    static void fill(Activity a, LinearLayout l, android.app.AlertDialog[] d) {
        l.removeAllViews();
        android.content.SharedPreferences sp = TermTheme.prefs(a);
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Ui.text(a, 15, Ui.TEXT);
        t.setText(a.getString(R.string.set_term_font));
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        TextView n = Ui.text(a, 15, Ui.TEXT);
        n.setText(String.valueOf(ToolsActivity.sp(a)));
        n.setGravity(Gravity.CENTER);
        for (int k : new int[]{-1, 1}) {
            Button b = Ui.chip(a, k < 0 ? "−" : "+");
            b.setContentDescription(a.getString(k < 0 ? R.string.tt_smaller : R.string.tt_bigger));
            b.setOnClickListener(v -> { sp.edit().putInt("term_sp", Math.max(8, Math.min(28, ToolsActivity.sp(a) + k))).apply(); fill(a, l, d); });
            if (k > 0) r.addView(n, new LinearLayout.LayoutParams(Ui.px(a, 44), -2));
            r.addView(b, new LinearLayout.LayoutParams(Ui.px(a, 48), Ui.px(a, 44)));
        }
        l.addView(r, new LinearLayout.LayoutParams(-1, -2));
        String now = id(a);
        java.util.List<String> ids = new java.util.ArrayList<>();
        for (TermFont f : ALL) ids.add(f.id);
        String[] own = dir(a).list();
        if (own != null) { java.util.Arrays.sort(own); for (String s : own) if (!s.startsWith(".")) ids.add("tep:" + s); }
        for (String id : ids) {
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView v = Ui.text(a, ToolsActivity.sp(a), Ui.TEXT);
            v.setTypeface(id.startsWith("tep:") && !id.equals(now) ? Ui.MONO : load(a, id));
            v.setText((id.equals(now) ? "✓ " : "") + name(a, id) + "\nTiếng Việt đủ dấu 0Oo 1lI {}[]");
            int q = Ui.px(a, 12);
            v.setPadding(q, q, q, q);
            v.setBackground(Ui.pressable(a, Ui.outlined(a, Ui.CARD2, id.equals(now) ? Ui.RED : Ui.LINE, 12)));
            v.setContentDescription(name(a, id) + (id.equals(now) ? ", " + a.getString(R.string.tt_on) : ""));
            v.setOnClickListener(x -> { sp.edit().putString(KEY, id).commit(); fill(a, l, d); });
            row.addView(v, new LinearLayout.LayoutParams(0, -2, 1));
            if (id.startsWith("tep:")) {
                Button b = Ui.chip(a, "✕");
                b.setContentDescription(a.getString(R.string.tt_font_del, name(a, id)));
                b.setOnClickListener(x -> {
                    new File(dir(a), id.substring(4)).delete();
                    da.remove(id);
                    if (id.equals(sp.getString(KEY, ""))) sp.edit().remove(KEY).commit();
                    fill(a, l, d);
                });
                LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(Ui.px(a, 48), Ui.px(a, 48));
                bl.setMargins(Ui.px(a, 6), 0, 0, 0);
                row.addView(b, bl);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, Ui.px(a, 8), 0, 0);
            l.addView(row, lp);
        }
        Button add = Ui.secondary(a, a.getString(R.string.tt_font_add));
        add.setOnClickListener(v -> {
            if (d[0] != null) d[0].dismiss();
            try { a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ); }
            catch (RuntimeException e) { Tip.makeText(a, a.getString(R.string.totp_err_picker), Tip.LENGTH_LONG).show(); }
        });
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, Ui.px(a, 48));
        al.setMargins(0, Ui.px(a, 12), 0, 0);
        l.addView(add, al);
        TextView note = Ui.text(a, 13, Ui.DIM);
        note.setText(R.string.tt_font_note);
        note.setPadding(0, Ui.px(a, 8), 0, 0);
        l.addView(note);
    }

    // ---- cài từ tệp ----
    /** kết quả chọn tệp; trả true nếu là của trang này */
    static boolean onResult(Activity a, int req, int res, Intent data, Runnable done) {
        if (req != REQ) return false;
        Uri u = res == Activity.RESULT_OK && data != null ? data.getData() : null;
        if (u == null) return true;
        String ten = tenTep(a, u);
        new Thread(() -> {
            int msg;
            try (InputStream in = a.getContentResolver().openInputStream(u)) { msg = install(a, in, ten); } catch (Exception e) { msg = R.string.tt_font_bad; }
            final int m = msg;
            a.runOnUiThread(() -> { if (a.isDestroyed()) return; Tip.makeText(a, a.getString(m), Tip.LENGTH_LONG).show(); done.run(); });
        }, "cai-phong").start();
        return true;
    }

    private static String tenTep(Context c, Uri u) {
        try (android.database.Cursor q = c.getContentResolver().query(u, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (q != null && q.moveToFirst() && q.getString(0) != null) return q.getString(0);
        } catch (RuntimeException ignored) { }
        return "phong";
    }

    /** tên tệp an toàn: chỉ chữ, số, dấu cách, gạch; đuôi theo loại phông thật */
    static String safe(String n, boolean otf) {
        String s = n.replaceFirst("\\.[A-Za-z0-9]{1,5}$", "").replaceAll("[^\\p{L}\\p{N} _-]", "").trim();
        if (s.length() > 40) s = s.substring(0, 40).trim();
        return (s.isEmpty() ? "phong" : s) + (otf ? ".otf" : ".ttf");
    }

    /** kiểm chữ ký tệp và cỡ, thử đọc, rồi mới đặt vào chỗ; trả mã chuỗi để báo */
    static int install(Context c, InputStream in, String ten) throws java.io.IOException {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while (in != null && (n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > MAX) return R.string.tt_font_big; }
        byte[] f = o.toByteArray();
        if (f.length < 1000) return R.string.tt_font_bad;
        int m = (f[0] & 0xFF) << 24 | (f[1] & 0xFF) << 16 | (f[2] & 0xFF) << 8 | f[3] & 0xFF;
        boolean otf = m == 0x4F54544F;
        if (!otf && m != 0x00010000 && m != 0x74727565) return R.string.tt_font_bad;
        File d = dir(c);
        d.mkdirs();
        String t = safe(ten, otf);
        File tmp = new File(d, ".moi");
        try (FileOutputStream w = new FileOutputStream(tmp)) { w.write(f); }
        // đọc thử ở tên tạm: tệp hỏng không đè lên phông tốt cùng tên, lỡ văng lúc đọc thì cũng chưa cài gì
        Typeface thu = null;
        try { thu = new Typeface.Builder(tmp).build(); if (thu != null) { Paint q = new Paint(); q.setTypeface(thu); q.setTextSize(40); q.measureText("Wiạ"); } } catch (RuntimeException ignored) { }
        if (thu == null) { tmp.delete(); return R.string.tt_font_bad; }
        if (!tmp.renameTo(new File(d, t))) { tmp.delete(); return R.string.tt_font_bad; }
        String id = "tep:" + t;
        da.remove(id);
        Typeface tf = load(c, id);
        if (tf == Ui.MONO) { new File(d, t).delete(); return R.string.tt_font_bad; }
        TermTheme.prefs(c).edit().putString(KEY, id).commit();
        Paint p = new Paint();
        p.setTypeface(tf);
        p.setTextSize(100);
        if (Math.abs(p.measureText("i") - p.measureText("W")) > 1) return R.string.tt_font_uneven;
        for (char x : "ạếộửỹđơư".toCharArray()) if (!p.hasGlyph(String.valueOf(x)) || Math.abs(p.measureText(String.valueOf(x)) - p.measureText("W")) > 1) return R.string.tt_font_novi;
        return R.string.tt_font_ok;
    }
}
