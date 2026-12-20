package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/**
 * Nút "Gói thêm" (thẻ chẩn đoán ở Trang chủ): danh sách gói của kho pkgs-v* và nút Cài/Gỡ, chạy lệnh
 * rguard pkg … trong terminal (root tải, kiểm SHA256, cài). App chỉ đọc files/rg.../pkgs.txt do rguard đưa vào
 * (tên<TAB>bản-trong-kho<TAB>bản-đang-cài<TAB>mô-tả); app không có quyền Internet và không tự tải gì.
 */
final class PkgUi {
    interface Runner { void run(String cmd); }

    static final class Pkg {
        final String name, ver, installed, desc;
        Pkg(String name, String ver, String installed, String desc) {
            this.name = name; this.ver = ver; this.installed = installed; this.desc = desc;
        }
        boolean isInstalled() { return !installed.isEmpty(); }
        boolean hasUpdate() { return isInstalled() && !"-".equals(ver) && !ver.equals(installed); }
    }

    private PkgUi() {}

    /** đọc pkgs.txt; dòng sai dạng hoặc tên lạ bị bỏ (tên được ghép vào lệnh) */
    static List<Pkg> parse(String t) {
        List<Pkg> out = new ArrayList<>();
        if (t == null) return out;
        for (String l : t.split("\n")) {
            String[] f = l.split("\t", -1);
            if (f.length < 4 || !RgFiles.safeId(f[0])) continue;
            out.add(new Pkg(f[0], f[1].trim(), f[2].trim(), f[3].trim()));
        }
        return out;
    }

    static void addButton(Activity a, LinearLayout card, Runner run) {
        Button b = Ui.secondary(a, a.getString(R.string.pkg_btn));
        b.setOnClickListener(v -> show(a, run));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 44));
        lp.setMargins(0, Ui.px(a, 8), 0, 0);
        card.addView(b, lp);
    }

    static void show(Activity a, Runner run) {
        List<Pkg> ps = parse(RgFiles.read(a, "pkgs.txt"));
        LinearLayout col = Ui.col(a);
        int pad = Ui.px(a, 16);
        col.setPadding(pad, Ui.px(a, 8), pad, Ui.px(a, 8));
        TextView hint = Ui.text(a, 13, Ui.DIM);
        hint.setText(a.getString(ps.isEmpty() ? R.string.pkg_empty : R.string.pkg_hint));
        col.addView(hint);
        final AlertDialog[] d = new AlertDialog[1];
        for (Pkg p : ps) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, Ui.px(a, 10), 0, 0);
            TextView t = Ui.text(a, 14, Ui.TEXT);
            String st = p.hasUpdate() ? a.getString(R.string.pkg_state_update, p.installed)
                    : p.isInstalled() ? a.getString(R.string.pkg_state_installed) : "";
            t.setText(p.name + " " + p.ver + st + (p.desc.isEmpty() || "-".equals(p.desc) ? "" : "\n" + p.desc));
            row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            if (!p.isInstalled() || p.hasUpdate()) {
                Button in = Ui.chip(a, a.getString(p.hasUpdate() ? R.string.pkg_update_one : R.string.pkg_install));
                in.setOnClickListener(v -> { d[0].dismiss(); run.run("rguard pkg install " + p.name); });
                row.addView(in);
            }
            if (p.isInstalled()) {
                Button rm = Ui.chip(a, a.getString(R.string.pkg_remove));
                rm.setOnClickListener(v -> new AlertDialog.Builder(a)
                        .setMessage(a.getString(R.string.pkg_remove_q, p.name))
                        .setPositiveButton(R.string.pkg_remove, (x, y) -> { d[0].dismiss(); run.run("rguard pkg remove " + p.name); })
                        .setNegativeButton(android.R.string.cancel, null).show());
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                l.setMargins(Ui.px(a, 6), 0, 0, 0);
                row.addView(rm, l);
            }
            col.addView(row);
        }
        ScrollView sv = new ScrollView(a);
        sv.addView(col);
        d[0] = new AlertDialog.Builder(a)
                .setTitle(R.string.pkg_title)
                .setView(sv)
                .setPositiveButton(R.string.pkg_refresh, (x, y) -> run.run("rguard pkg list"))
                .setNeutralButton(R.string.pkg_update_all, (x, y) -> run.run("rguard pkg update"))
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        d[0].show();
    }
}
