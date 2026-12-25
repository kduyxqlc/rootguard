package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Cài đặt › Mức giám sát › "Danh sách bỏ qua thông báo": app không bị báo khi dùng root lúc cổng mở (rguard alerts root)
 * hoặc khi bật camera/micro (rguard privacy allow). Đọc alerts.txt (rootok=, mgr=) và cammic.txt (ok=) do rguard app_sync ghi.
 * Tên gói lọc bằng RgFiles.safeId trước khi ghép vào lệnh.
 */
final class IgnoreUi {
    interface Runner { void run(String cmd); }
    private IgnoreUi() {}

    static void show(Activity a, Runner run) {
        Map<String, String> kinds = new LinkedHashMap<>();
        java.util.List<String> mgr = new java.util.ArrayList<>();
        String al = RgFiles.read(a, "alerts.txt"), cm = RgFiles.read(a, "cammic.txt");
        if (al != null) for (String l : al.split("\n")) {
            if (l.startsWith("rootok=") && RgFiles.safeId(l.substring(7).trim())) kinds.merge(l.substring(7).trim(), "r", String::concat);
            else if (l.startsWith("mgr=") && RgFiles.safeId(l.substring(4).trim())) mgr.add(l.substring(4).trim());
        }
        if (cm != null) for (String l : cm.split("\n"))
            if (l.startsWith("ok=") && RgFiles.safeId(l.substring(3).trim())) kinds.merge(l.substring(3).trim(), "c", String::concat);
        LinearLayout col = Ui.col(a);
        int pad = Ui.px(a, 16);
        col.setPadding(pad, Ui.px(a, 8), pad, Ui.px(a, 8));
        TextView h = Ui.text(a, 13, Ui.DIM);
        h.setText(a.getString(R.string.ign_hint));
        col.addView(h);
        final AlertDialog[] d = new AlertDialog[1];
        for (String m : mgr) {
            TextView t = Ui.text(a, 14, Ui.OK);
            t.setText(a.getString(R.string.ign_mgr, m));
            t.setPadding(0, Ui.px(a, 10), 0, 0);
            col.addView(t);
        }
        if (kinds.isEmpty()) {
            TextView e = Ui.text(a, 13, Ui.DIM);
            e.setText(a.getString(R.string.ign_empty));
            e.setPadding(0, Ui.px(a, 10), 0, 0);
            col.addView(e);
        }
        for (Map.Entry<String, String> en : kinds.entrySet()) {
            final String p = en.getKey(), k = en.getValue();
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, Ui.px(a, 10), 0, 0);
            TextView t = Ui.text(a, 14, Ui.TEXT);
            String what = (k.contains("r") ? a.getString(R.string.ign_root) : "") + (k.contains("r") && k.contains("c") ? " + " : "")
                    + (k.contains("c") ? a.getString(R.string.ign_cam) : "");
            t.setText(p + "\n" + what);
            row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            Button rm = Ui.chip(a, a.getString(R.string.ign_remove));
            rm.setOnClickListener(v -> {
                d[0].dismiss();
                run.run((k.contains("r") ? "rguard alerts root unallow " + p : "true") + " ; " + (k.contains("c") ? "rguard privacy unallow " + p : "true"));
            });
            row.addView(rm);
            col.addView(row);
        }
        ScrollView sv = new ScrollView(a);
        sv.addView(col);
        d[0] = new AlertDialog.Builder(a).setTitle(R.string.ign_title).setView(sv)
                .setPositiveButton(R.string.ign_add, (x, y) -> AppManager.protectPicker(a, new java.util.HashSet<>(), true, "",
                        (pkg, label, add) -> { if (add && RgFiles.safeId(pkg))
                            run.run("rguard alerts root allow " + pkg + " ; rguard privacy allow " + pkg); }))
                .setNegativeButton(android.R.string.cancel, null).create();
        Ui.secure(a, d[0].getWindow());
        d[0].show();
    }
}
