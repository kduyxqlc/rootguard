package io.github.kduyxqlc.rootguard;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/**
 * Trang Phân vùng: mọi phân vùng, cỡ, mức nguy hiểm theo màu; sao lưu, xuất, nạp tệp. App không tự đọc hay ghi phân vùng nào: mọi việc do
 * "rguard part" làm (tự kiểm tệp, tự sao lưu, đọc lại so từng byte), và chỉ khi người dùng gõ đúng tên phân vùng.
 */
final class PvPane extends LinearLayout {
    static final int[] MAU = {0, 0xFF4CD07D, 0xFFE5C34B, 0xFFF08A3C, 0xFFFF5A52};
    private static final int[] TEN = {0, R.string.pv_1, R.string.pv_2, R.string.pv_3, R.string.pv_4};
    private final ToolsActivity a;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final LinearLayout body;
    private boolean on, dangLam;
    private int gen, loc;   // loc: 0 = tất cả, 1..4 = chỉ một mức
    private Chip.Bang b;

    PvPane(ToolsActivity a) {
        super(a);
        this.a = a;
        setOrientation(VERTICAL);
        body = Ui.col(a);
        body.setPadding(0, 0, 0, Ui.px(a, 96));
        ScrollView sv = new ScrollView(a);
        sv.addView(body);
        addView(sv, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
    }
    private String S(int id, Object... x) { return x.length == 0 ? a.getString(id) : a.getString(id, x); }

    void start() { on = true; load(); }
    void stop() { on = false; gen++; }

    /** bảng đang hiện là bảng thật; false = đang hiện thẻ báo lỗi, đọc lại thì phải thay ngay (nếu không, vừa mở cổng xong vẫn thấy "cần quyền root") */
    private boolean coBang;

    private void loi(String s, boolean root) {
        coBang = false;
        body.removeAllViews();
        LinearLayout c = Ui.card(a);
        TextView t = Ui.text(a, 15, Ui.TEXT);
        t.setText(s);
        c.addView(t);
        if (!root) { Button o = Ui.primary(a, S(R.string.t_open_gate)); o.setOnClickListener(v -> a.unlock()); LayoutParams lp = lp(12); lp.height = Ui.px(a, 48); c.addView(o, lp); }
        body.addView(c, Ui.cardLp(a));
    }
    private LayoutParams lp(int top) { LayoutParams l = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); l.topMargin = Ui.px(a, top); return l; }

    private void load() {
        final int g = ++gen;
        if (!coBang) { body.removeAllViews(); TextView t = Ui.text(a, 14, Ui.DIM); t.setText(S(R.string.m_dang_doc)); t.setPadding(Ui.px(a, 18), Ui.px(a, 18), Ui.px(a, 18), 0); body.addView(t); }
        new Thread(() -> {
            String o = Su.run(Su.CLEAN + " " + Su.RG + " part list may; true", 512 * 1024);
            h.post(() -> {
                if (g != gen || !on) return;
                if (o == null) { loi(S(R.string.s_need_root), false); return; }
                Chip.Bang x = Chip.bang(o);
                if (x.l.isEmpty()) { loi(o.contains("rguard part") || o.trim().isEmpty() ? S(R.string.pv_cu) : o.trim(), true); return; }
                b = x;
                coBang = true;
                ve();
            });
        }, "rg-pv").start();
    }

    /** thẻ kết luận: máy này nạp tệp tuỳ biến thì ra sao */
    static LinearLayout ketLuan(Context c, Chip.Bang b) {
        int m = MAU[b.ketLuan == 1 || b.ketLuan == 2 ? 2 : b.ketLuan == 5 ? 4 : 3];
        LinearLayout l = Ui.col(c);
        l.setBackground(Ui.outlined(c, Ui.alpha(m, 28), Ui.alpha(m, 150), Ui.R_CHIP));
        int p = Ui.px(c, 12);
        l.setPadding(p, p, p, p);
        l.addView(Ui.title(c, c.getString(b.ketLuan <= 2 ? R.string.pv_k_mo : b.ketLuan == 3 ? R.string.pv_k_khong_chan : b.ketLuan == 4 ? R.string.pv_k_chua_ro : b.ketLuan == 5 ? R.string.pv_k_chan : R.string.pv_k_khong_doc), 15));
        TextView t = Ui.text(c, 14, Ui.TEXT);
        t.setText(b.loi);
        t.setPadding(0, Ui.px(c, 4), 0, 0);
        l.addView(t);
        return l;
    }

    private void ve() {
        body.removeAllViews();
        LinearLayout.LayoutParams k = Ui.cardLp(a);
        body.addView(ketLuan(a, b), k);
        body.addView(chuGiai(), Ui.cardLp(a));
        for (Chip.Pv p : b.l) if (loc == 0 || loc == p.muc) body.addView(hang(p));
    }

    /** chấm màu nghĩa là gì, nạp sai thì máy ra sao: câu chữ theo trạng thái khoá của chính máy này. Chạm một dòng để chỉ xem mức đó */
    private LinearLayout chuGiai() {
        LinearLayout c = Ui.card(a);
        c.addView(Ui.title(a, S(R.string.pv_cg_ten), 15));
        boolean mo = b.ketLuan == 1 || b.ketLuan == 2;
        int[] giai = {0, R.string.pv_cg_1, mo ? R.string.pv_cg_2_mo : R.string.pv_cg_2, mo ? R.string.pv_cg_3_mo : R.string.pv_cg_3, b.ketLuan == 5 ? R.string.pv_cg_4_chan : R.string.pv_cg_4};
        for (int i = 1; i <= 4; i++) {
            final int m = i;
            int n = 0;
            for (Chip.Pv p : b.l) if (p.muc == i) n++;
            LinearLayout r = new LinearLayout(a);
            r.setPadding(Ui.px(a, 8), Ui.px(a, 8), Ui.px(a, 8), Ui.px(a, 8));
            r.setMinimumHeight(Ui.px(a, 48));
            View o = new View(a);
            o.setBackground(Ui.round(a, MAU[i], 7));
            LayoutParams ol = new LayoutParams(Ui.px(a, 14), Ui.px(a, 14));
            ol.setMargins(0, Ui.px(a, 4), Ui.px(a, 12), 0);
            r.addView(o, ol);
            LinearLayout t = Ui.col(a);
            TextView u = Ui.text(a, 15, MAU[i]), v = Ui.text(a, 14, Ui.TEXT);
            u.setText(S(TEN[i]) + " · " + n);
            u.setTypeface(Ui.MEDIUM);
            v.setText(S(giai[i]));
            t.addView(u);
            t.addView(v);
            r.addView(t, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            r.setBackground(Ui.pressable(a, loc == i ? Ui.outlined(a, Ui.alpha(MAU[i], 36), MAU[i], Ui.R_CHIP) : null));
            r.setContentDescription(S(TEN[i]) + ", " + n + ". " + S(giai[i]));
            r.setOnClickListener(x -> { loc = loc == m ? 0 : m; ve(); });
            c.addView(r, lp(4));
        }
        TextView g = Ui.text(a, 13, Ui.DIM);
        g.setText(S(R.string.pv_cg_ghi));
        c.addView(g, lp(8));
        return c;
    }

    /** một dòng: tên tô theo màu nguy hiểm, cỡ bên phải. Công dụng và mức nguy hiểm bằng chữ nằm trong hộp mở ra khi chạm */
    private View hang(Chip.Pv p) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.px(a, 46));
        r.setPadding(Ui.px(a, 18), 0, Ui.px(a, 18), 0);
        TextView n = Ui.text(a, 16, MAU[p.muc]), z = Ui.text(a, 14, Ui.DIM);
        n.setText(p.ten);
        n.setTypeface(Ui.MEDIUM);
        r.addView(n, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        z.setText(Chip.co(p.kb));
        z.setTypeface(Ui.MONO);
        r.addView(z);
        r.setContentDescription(p.ten + ", " + S(TEN[p.muc]) + ", " + Chip.co(p.kb));   // không phân biệt được màu thì trình đọc màn hình vẫn nói mức
        r.setBackground(Ui.pressable(a, null));
        r.setOnClickListener(v -> mo(p));
        return r;
    }

    private void mo(Chip.Pv p) {
        StringBuilder m = new StringBuilder(S(R.string.pv_chi_tiet, Chip.co(p.kb), String.format(java.util.Locale.ROOT, "%,d", p.kb * 1024), S(TEN[p.muc]))).append("\n\n").append(p.ghi).append('.');
        if (p.co('a')) m.append("\n\n").append(S(R.string.pv_khe)).append('.');
        if (p.co('m')) m.append("\n\n").append(S(R.string.pv_khong_ghi));
        else if (p.co('x')) m.append("\n\n").append(S(R.string.pv_chi_ban_sao));
        LinearLayout c = Ui.col(a);
        c.setPadding(Ui.px(a, 24), Ui.px(a, 10), Ui.px(a, 24), Ui.px(a, 4));
        TextView t = Ui.text(a, 15, Ui.TEXT);
        t.setText(m);
        c.addView(t);
        ScrollView sv = new ScrollView(a);
        sv.addView(c);
        AlertDialog d = new AlertDialog.Builder(a).setTitle(p.ten).setView(sv).setNegativeButton(R.string.btn_close, null).create();
        boolean dl = p.ten.equals("userdata") || p.kb > 8388608;
        if (!dl) {
            nut(c, R.string.pv_sao, false, () -> { d.dismiss(); viec("save", p.ten); });
            nut(c, R.string.pv_xuat, false, () -> { d.dismiss(); viec("export", p.ten); });
        }
        if (!p.co('m')) nut(c, R.string.pv_nap, true, () -> { d.dismiss(); chonTep(p); });
        Ui.secure(a, d.getWindow());
        d.show();
    }
    private void nut(LinearLayout c, int s, boolean chinh, Runnable r) {
        Button b = chinh ? Ui.primary(a, S(s)) : Ui.secondary(a, S(s));
        b.setOnClickListener(v -> r.run());
        LayoutParams l = lp(10);
        l.height = Ui.px(a, 48);
        c.addView(b, l);
    }

    // ---------- chạy một việc ----------
    interface Xong { void nhan(String o); }
    /** chạy "rguard job part …": việc nằm ngoài app nên app bị đóng giữa chừng cũng không làm dở việc ghi */
    private void chay(String lenh, int chu, Xong x) {
        if (dangLam) return;
        dangLam = true;
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Ui.px(a, 24), Ui.px(a, 22), Ui.px(a, 24), Ui.px(a, 22));
        r.addView(new ProgressBar(a), new LayoutParams(Ui.px(a, 36), Ui.px(a, 36)));
        TextView t = Ui.text(a, 15, Ui.TEXT);
        t.setText(S(chu));
        t.setPadding(Ui.px(a, 16), 0, 0, 0);
        r.addView(t);
        AlertDialog d = Ui.show(a, new AlertDialog.Builder(a).setView(r).setCancelable(false));
        new Thread(() -> {
            String o = Su.run(Su.CLEAN + " " + Su.RG + " job part " + lenh + "; true", 256 * 1024);
            h.post(() -> {
                dangLam = false;
                if (a.isDestroyed() || a.isFinishing()) return;
                d.dismiss();
                if (o == null) bao(S(R.string.s_need_root)); else if (o.startsWith("@B") || o.contains("\n@B")) bao(S(R.string.pv_ban)); else x.nhan(o);
            });
        }, "rg-pv-viec").start();
    }
    /** bỏ dòng dành cho máy */
    static String chu(String o) {
        StringBuilder s = new StringBuilder();
        for (String l : o.split("\n")) if (!l.startsWith("@") && !l.startsWith("PART_") && !l.trim().isEmpty()) s.append(s.length() == 0 ? "" : "\n\n").append(l.trim());
        return s.toString();
    }
    private void bao(String s) { Ui.show(a, new AlertDialog.Builder(a).setMessage(s).setPositiveButton(R.string.btn_close, null)); }
    private void viec(String v, String ten) { chay(v + " " + ten, R.string.pv_dang_chep, o -> bao(chu(o))); }

    private void chonTep(Chip.Pv p) {
        new Thread(() -> {
            String o = Su.run(Su.CLEAN + " " + Su.RG + " part files " + p.ten + "; true", 256 * 1024);
            h.post(() -> {
                if (a.isDestroyed() || a.isFinishing()) return;
                if (o == null) { bao(S(R.string.s_need_root)); return; }
                List<String> duong = new ArrayList<>(), nhan = new ArrayList<>();
                for (String l : o.split("\n")) {
                    String[] f = l.split("\t", -1);
                    if (f.length != 4 || !f[0].equals("F") || !f[1].matches("[0-9]{1,15}")) continue;
                    boolean sao = f[3].equals("sao");
                    if (!sao && p.co('x')) continue;
                    if (Long.parseLong(f[1]) > p.kb * 1024) continue;
                    duong.add(f[2]);
                    nhan.add((sao ? S(R.string.pv_ban_sao) + " " : "") + f[2].substring(f[2].lastIndexOf('/') + 1) + "\n" + Chip.co(Long.parseLong(f[1]) / 1024) + (sao ? "" : " · " + f[2].replaceFirst("^/(sdcard|storage/emulated/0)/", "").replaceFirst("/[^/]*$", "")));
                }
                if (duong.isEmpty()) { bao(S(p.co('x') ? R.string.pv_chua_sao : R.string.pv_khong_tep)); return; }
                Ui.show(a, new AlertDialog.Builder(a).setTitle(S(R.string.pv_chon, p.ten)).setItems(nhan.toArray(new String[0]), (d, i) ->
                        chay("check " + p.ten + " " + Fs.sq(duong.get(i)), R.string.pv_dang_kiem, k -> kiem(p, k))).setNegativeButton(R.string.btn_cancel, null));
            });
        }, "rg-pv-tep").start();
    }

    private static final java.util.regex.Pattern SAN = java.util.regex.Pattern.compile("(?m)^PART_READY (\\S+) ([0-9a-f]{64}) [1-4]$");
    private void kiem(Chip.Pv p, String o) {
        java.util.regex.Matcher m = SAN.matcher(o);
        if (!m.find() || !m.group(1).equals(p.ten)) { bao(chu(o)); return; }
        final String ma = m.group(2);
        LinearLayout c = Ui.col(a);
        c.setPadding(Ui.px(a, 24), Ui.px(a, 10), Ui.px(a, 24), Ui.px(a, 4));
        TextView t = Ui.text(a, 14, Ui.TEXT);
        t.setText(chu(o) + "\n\n" + S(R.string.pv_go_ten, p.ten));
        c.addView(t);
        EditText e = new EditText(a);
        e.setSingleLine(true);
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(Ui.DIM);
        e.setHint(p.ten);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        c.addView(e);
        ScrollView sv = new ScrollView(a);
        sv.addView(c);
        AlertDialog d = Ui.show(a, new AlertDialog.Builder(a).setTitle(S(R.string.pv_xac, p.ten)).setView(sv).setCancelable(false).setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.pv_ghi, (x, w) -> ghi(p, ma)));
        Button g = d.getButton(AlertDialog.BUTTON_POSITIVE);
        g.setEnabled(false);
        g.setAlpha(0.4f);
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int i, int n, int k) { }
            @Override public void onTextChanged(CharSequence s, int i, int n, int k) { }
            @Override public void afterTextChanged(Editable s) { boolean ok = s.toString().trim().equals(p.ten); g.setEnabled(ok); g.setAlpha(ok ? 1f : 0.4f); }
        });
    }

    private void ghi(Chip.Pv p, String ma) {
        chay("write " + p.ten + " " + ma, R.string.pv_dang_ghi, o -> {
            if (!o.contains("PART_LOCKED")) { bao(chu(o)); load(); return; }
            // nhân đang khoá: sang APatch gõ maint het rồi quay lại bấm tiếp, không phải chọn lại tệp
            Intent i = a.getPackageManager().getLaunchIntentForPackage("me.bmax.apatch");
            AlertDialog d = Ui.show(a, new AlertDialog.Builder(a).setMessage(chu(o)).setCancelable(false).setNegativeButton(R.string.btn_cancel, null)
                    .setPositiveButton(R.string.pv_thu_lai, (x, w) -> ghi(p, ma)).setNeutralButton(i == null ? null : S(R.string.pv_mo_apatch), null));
            Button n = d.getButton(AlertDialog.BUTTON_NEUTRAL);
            if (i != null && n != null) n.setOnClickListener(v -> a.startActivity(i));   // hộp này vẫn mở để quay lại bấm tiếp
        });
    }
}
