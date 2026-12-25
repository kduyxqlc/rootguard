package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Nút nổi › "Gói lệnh": đánh dấu nhiều gói rồi cài một lượt, tiến độ hiện ngay trong hộp này, không bị đưa sang terminal.
 * App không tự tải gói: mọi việc hỏi kho, tải, kiểm SHA256, cài đều do "rguard pkg" làm (qua rguard job nên app đóng giữa chừng vẫn cài tiếp).
 */
final class PkgUi {
    static final class Pkg {
        final String name, ver, desc;
        final int kb;
        String installed;
        Pkg(String name, String ver, String installed, String desc, int kb) {
            this.name = name; this.ver = ver; this.installed = installed; this.desc = desc; this.kb = kb;
        }
        boolean isInstalled() { return !installed.isEmpty(); }
        boolean hasUpdate() { return isInstalled() && !"-".equals(ver) && !ver.equals(installed); }
        /** cài hoặc cập nhật được */
        boolean canGet() { return !"-".equals(ver) && (!isInstalled() || hasUpdate()); }
    }

    /** bảng gói (pkgs.txt, hoặc đầu ra "rguard pkg may" có "K<TAB>" ở đầu dòng); dòng sai dạng hoặc tên lạ bị bỏ (tên được ghép vào lệnh) */
    static List<Pkg> parse(String t) {
        List<Pkg> out = new ArrayList<>();
        if (t == null) return out;
        for (String l : t.split("\n")) {
            if (l.startsWith("K\t")) l = l.substring(2);
            String[] f = l.split("\t", -1);
            if (f.length < 4 || !RgFiles.safeId(f[0])) continue;
            out.add(new Pkg(f[0], f[1].trim(), f[2].trim(), f[3].trim(), f.length > 4 && f[4].trim().matches("[0-9]{1,7}") ? Integer.parseInt(f[4].trim()) : 0));
        }
        return out;
    }

    /** lệnh cài các gói đã đánh dấu */
    static String cmd(Iterable<String> names) {
        StringBuilder s = new StringBuilder("rguard pkg install");
        for (String n : names) if (RgFiles.safeId(n)) s.append(' ').append(n);
        return s.toString();
    }

    static void show(Activity a) { new PkgUi(a).open(); }

    private final Activity a;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Set<String> chon = new LinkedHashSet<>();
    private List<Pkg> ps;
    private AlertDialog d;
    private TextView trangThai;
    private ProgressBar thanh;
    private LinearLayout ds;
    private Button tat, cai;
    private boolean dangTai, moi;
    private Job viec;
    private int daDoc;

    private PkgUi(Activity a) { this.a = a; }
    private String S(int id, Object... x) { return x.length == 0 ? a.getString(id) : a.getString(id, x); }

    private void open() {
        ps = parse(RgFiles.read(a, "pkgs.txt"));
        int p = Ui.px(a, 20);
        LinearLayout c = Ui.col(a);
        c.setPadding(p, Ui.px(a, 8), p, 0);
        trangThai = Ui.text(a, 14, Ui.DIM);
        c.addView(trangThai);
        thanh = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        thanh.setProgressTintList(ColorStateList.valueOf(Ui.RED));
        thanh.setIndeterminateTintList(ColorStateList.valueOf(Ui.RED));
        c.addView(thanh, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 14)));
        ds = Ui.col(a);
        ScrollView sv = new ScrollView(a);
        sv.addView(ds);
        c.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout r = new LinearLayout(a);
        r.setPadding(0, Ui.px(a, 10), 0, 0);
        tat = Ui.secondary(a, "");
        cai = Ui.primary(a, "");
        tat.setOnClickListener(v -> { chonTat(); });
        cai.setOnClickListener(v -> { if (!chon.isEmpty()) chay(cmd(chon)); });
        r.addView(tat, new LinearLayout.LayoutParams(0, Ui.px(a, 48), 2));
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, Ui.px(a, 48), 3);
        l.setMargins(Ui.px(a, 8), 0, 0, 0);
        r.addView(cai, l);
        c.addView(r);
        d = Ui.show(a, new AlertDialog.Builder(a).setTitle(R.string.pkg_title).setView(c).setNegativeButton(R.string.btn_close, null));
        d.setOnDismissListener(x -> h.removeCallbacksAndMessages(null));
        ve();
        Job j = JobRunner.job;
        if (j != null && j.running() && j.cmd.startsWith("rguard pkg ")) { theo(j); } else tai(null);   // việc cài đang dở: nối vào, không chạy bản thứ hai
    }

    private boolean con() { return d != null && d.isShowing() && !a.isDestroyed() && !a.isFinishing(); }

    /** hỏi kho gói. loi: câu cần giữ lại trên màn sau khi tải xong (kết quả lượt cài vừa rồi) */
    private void tai(String loi) {
        dangTai = true;
        ve();
        new Thread(() -> {
            String o = Su.run(Su.CLEAN + " " + Su.RG + " pkg may; true", 256 * 1024);
            h.post(() -> {
                if (!con()) return;
                dangTai = false;
                String s = loi;
                if (o == null) s = S(R.string.pkg_can_root);
                else {
                    List<Pkg> x = o.contains("K\t") ? parse(o) : new ArrayList<>();
                    if (!x.isEmpty()) { ps = x; moi = true; }
                    for (String l : o.split("\n")) if (l.startsWith("E\t") && s == null) s = l.substring(2);
                    if (x.isEmpty() && !o.contains("E\t")) s = S(R.string.pkg_module_cu);
                }
                chon.removeIf(n -> { for (Pkg k : ps) if (k.name.equals(n)) return !k.canGet(); return true; });
                ve();
                if (s != null) trangThai.setText(s);
            });
        }, "rg-pkg").start();
    }

    private void chonTat() {
        boolean het = true;
        for (Pkg p : ps) if (p.canGet() && !chon.contains(p.name)) het = false;
        chon.clear();
        if (!het) for (Pkg p : ps) if (p.canGet()) chon.add(p.name);
        ve();
    }

    private void ve() {
        ds.removeAllViews();
        int n = 0, get = 0, up = 0, kb = 0, upSel = 0;
        for (Pkg p : ps) {
            if (p.isInstalled()) n++;
            if (p.canGet()) get++;
            if (p.hasUpdate()) up++;
            if (chon.contains(p.name)) { kb += p.kb; if (p.hasUpdate()) upSel++; }
            ds.addView(hang(p));
        }
        boolean chay = viec != null;
        thanh.setVisibility(chay || dangTai ? View.VISIBLE : View.INVISIBLE);
        if (!chay) {
            thanh.setIndeterminate(true);
            trangThai.setText(ps.isEmpty() ? S(dangTai ? R.string.pkg_dang_hoi : R.string.pkg_trong)
                    : S(R.string.pkg_dem, n, ps.size()) + (up > 0 ? " · " + S(R.string.pkg_co_moi, up) : ""));
        }
        boolean het = get > 0 && chon.size() == get;
        tat.setText(S(het ? R.string.pkg_bo_chon : R.string.pkg_chon_tat));
        bat(tat, get > 0 && !chay);
        cai.setText(chon.isEmpty() ? S(R.string.pkg_install) : S(upSel == chon.size() ? R.string.pkg_nut_moi : R.string.pkg_nut_cai, chon.size(), Chip.co(kb)));
        bat(cai, !chon.isEmpty() && !chay);
    }
    private static void bat(Button b, boolean on) { b.setEnabled(on); b.setAlpha(on ? 1f : 0.45f); }

    private View hang(Pkg p) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.px(a, 56));
        CheckBox k = null;
        if (p.canGet()) {
            k = new CheckBox(a);
            k.setButtonTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{Ui.RED, Ui.DIM}));
            k.setChecked(chon.contains(p.name));
            k.setClickable(false);   // cả dòng là chỗ bấm
            k.setFocusable(false);
            r.addView(k, new LinearLayout.LayoutParams(Ui.px(a, 40), ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            TextView v = Ui.text(a, 18, Ui.OK);
            v.setText("✓");
            v.setGravity(Gravity.CENTER);
            r.addView(v, new LinearLayout.LayoutParams(Ui.px(a, 40), ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        LinearLayout c = Ui.col(a);
        TextView t = Ui.text(a, 16, Ui.TEXT), m = Ui.text(a, 13, Ui.DIM);
        t.setText(p.name);
        t.setTypeface(Ui.MEDIUM);
        m.setText((p.desc.isEmpty() || "-".equals(p.desc) ? "" : p.desc + "\n") + (p.hasUpdate() ? p.installed + " → " + p.ver : "-".equals(p.ver) ? p.installed : p.ver)
                + (p.kb > 0 ? " · " + Chip.co(p.kb) : ""));
        c.addView(t);
        c.addView(m);
        c.setPadding(0, Ui.px(a, 6), Ui.px(a, 6), Ui.px(a, 6));
        r.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        boolean ranh = viec == null;
        if (p.isInstalled()) {
            Button g = Ui.chip(a, S(R.string.pkg_remove));
            bat(g, ranh);
            g.setOnClickListener(v -> Ui.show(a, new AlertDialog.Builder(a).setMessage(S(R.string.pkg_remove_q, p.name))
                    .setPositiveButton(R.string.pkg_remove, (x, y) -> chay("rguard pkg remove " + p.name)).setNegativeButton(R.string.btn_cancel, null)));
            r.addView(g);
        }
        if (p.canGet() && ranh) {
            r.setBackground(Ui.pressable(a, null));
            r.setContentDescription(p.name + ". " + m.getText());
            r.setOnClickListener(v -> { if (!chon.remove(p.name)) chon.add(p.name); ve(); });
        }
        return r;
    }

    // ---------- chạy và theo dõi ----------
    private void chay(String cmd) {
        if (JobRunner.busy()) { trangThai.setText(S(R.string.pv_ban)); return; }
        JobRunner.start(cmd);
        theo(JobRunner.job);
    }

    private void theo(Job j) {
        viec = j;
        daDoc = 0;
        ve();
        trangThai.setText(S(j.cmd.startsWith("rguard pkg remove") ? R.string.pkg_dang_go : R.string.pkg_dang_hoi));
        h.post(this::nhip);
    }

    private void nhip() {
        Job j = viec;
        if (j == null || !con()) return;
        boolean doi = false;
        for (; daDoc < j.lines.size(); daDoc++) {   // gói nào xong thì dòng đó đổi ngay
            String l = j.lines.get(daDoc);
            if (!l.startsWith("PKG_OK ")) continue;
            for (Pkg p : ps) if (p.name.equals(l.substring(7).trim())) { p.installed = p.ver; chon.remove(p.name); doi = true; }
        }
        if (doi) ve();
        if (j.running()) {
            int pc = j.percent();
            thanh.setIndeterminate(pc < 0);
            if (pc >= 0) thanh.setProgress(pc);
            if (!j.label.isEmpty()) trangThai.setText(S(R.string.pkg_tien_do, j.label, Math.min(j.done + 1, j.total), j.total));
            h.postDelayed(this::nhip, 250);
            return;
        }
        viec = null;
        String s = null;
        if (j.state == Job.State.NOROOT) s = S(R.string.pkg_can_root);
        else if (j.state == Job.State.BUSY) s = S(R.string.pv_ban);
        else if (j.state != Job.State.OK) s = loi(j.lines);
        JobRunner.clear();   // kết quả đã hiện ở đây, không để lại thẻ ở trang chính
        tai(s == null ? null : s);
    }

    /** các câu báo lỗi trong đầu ra của rguard pkg, bỏ dòng dành cho máy và dòng gói đã xong */
    static String loi(List<String> lines) {
        StringBuilder b = new StringBuilder();
        for (String l : lines) {
            String t = l.trim();
            if (t.isEmpty() || Job.machine(t) || t.startsWith("[OK]") || !(t.startsWith("[") || t.matches("(?s)(Chưa|Không|Could|No |Not |Another|Một lệnh|Gói|Package|Mất|GitHub).*"))) continue;
            if (b.length() > 0) b.append('\n');
            b.append(t.replaceFirst("^\\[(!!|--)\\] *", ""));
        }
        if (b.length() == 0 && !lines.isEmpty()) for (int i = lines.size() - 1; i >= 0; i--) if (!lines.get(i).trim().isEmpty() && !Job.machine(lines.get(i).trim())) return lines.get(i).trim();
        return b.length() > 600 ? b.substring(0, 600) + "…" : b.toString();
    }
}
