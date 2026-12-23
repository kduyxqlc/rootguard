package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cài đặt › Công cụ › "Camera & mic": chọn chế độ báo ngay (mỗi lần / chỉ lần đầu / tắt), danh sách app có quyền camera/micro,
 * nút Thu hồi và Duyệt (không báo nữa). Đọc files/rg…/cammic.txt do rguard app_sync ghi; mọi thay đổi chạy
 * rguard privacy … trong terminal root (tên gói đã lọc bằng RgFiles.safeId trước khi ghép vào lệnh).
 */
final class CamMicUi {
    interface Runner { void run(String cmd); }
    private CamMicUi() {}

    static void show(Activity a, Runner run) {
        String t = RgFiles.read(a, "cammic.txt");
        String mode = "now";
        List<String> ok = new ArrayList<>();
        Map<String, String> g = new LinkedHashMap<>();
        if (t != null) for (String l : t.split("\n")) {
            if (l.startsWith("mode=")) mode = l.substring(5).trim();
            else if (l.startsWith("ok=") && RgFiles.safeId(l.substring(3).trim())) ok.add(l.substring(3).trim());
            else if (l.startsWith("g=")) {
                String[] f = l.substring(2).split("\t");
                if (f.length == 2 && RgFiles.safeId(f[0]) && f[1].matches("cam|mic")) {
                    String k = f[1].equals("cam") ? a.getString(R.string.cm_cam) : a.getString(R.string.cm_mic);
                    g.put(f[0], g.containsKey(f[0]) ? g.get(f[0]) + " + " + k : k);
                }
            }
        }
        LinearLayout col = Ui.col(a);
        int pad = Ui.px(a, 16);
        col.setPadding(pad, Ui.px(a, 8), pad, Ui.px(a, 8));
        TextView hint = Ui.text(a, 13, Ui.DIM);
        hint.setText(a.getString(R.string.cm_hint));
        col.addView(hint);
        col.addView(Need.line(a, Need.ROOT, Need.gate(a), 4, false));
        final AlertDialog[] d = new AlertDialog[1];
        String[] modes = {"now", "change", "off"};
        int[] labels = {R.string.cm_mode_now, R.string.cm_mode_change, R.string.cm_mode_off};
        LinearLayout mr = new LinearLayout(a);
        mr.setOrientation(LinearLayout.HORIZONTAL);
        mr.setPadding(0, Ui.px(a, 8), 0, Ui.px(a, 4));
        for (int i = 0; i < 3; i++) {
            final String m = modes[i];
            Button b = Ui.chip(a, (m.equals(mode) ? "● " : "") + a.getString(labels[i]));
            b.setOnClickListener(v -> { d[0].dismiss(); run.run("rguard privacy mode " + m); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            lp.setMargins(0, 0, Ui.px(a, 4), 0);
            mr.addView(b, lp);
        }
        col.addView(mr);
        if (!"off".equals(mode)) {
            String raw = RgFiles.read(a, "cammic.txt");
            boolean mic = raw != null && ("\n" + raw).contains("\nmic=on\n");
            col.addView(Ui.toggle(a, a.getString(R.string.cm_mic_all), mic, null, null, (v, c) -> { d[0].dismiss(); run.run("rguard privacy mic " + (c ? "on" : "off")); }));
        }
        if (g.isEmpty()) {
            TextView e = Ui.text(a, 13, Ui.DIM);
            e.setText(a.getString(R.string.cm_empty));
            col.addView(e);
        }
        for (Map.Entry<String, String> en : g.entrySet()) {
            final String p = en.getKey();
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, Ui.px(a, 10), 0, 0);
            TextView tv = Ui.text(a, 14, Ui.TEXT);
            tv.setText(p + "\n" + en.getValue() + (ok.contains(p) ? " · " + a.getString(R.string.cm_allowed) : ""));
            row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            Button rv = Ui.chip(a, a.getString(R.string.cm_revoke));
            rv.setOnClickListener(v -> new AlertDialog.Builder(a).setMessage(a.getString(R.string.cm_revoke_q, p))
                    .setPositiveButton(R.string.cm_revoke, (x, y) -> { d[0].dismiss(); run.run("rguard privacy revoke " + p); })
                    .setNegativeButton(android.R.string.cancel, null).show());
            row.addView(rv);
            boolean al = ok.contains(p);
            Button ab = Ui.chip(a, a.getString(al ? R.string.cm_unallow : R.string.cm_allow));
            ab.setOnClickListener(v -> { d[0].dismiss(); run.run("rguard privacy " + (al ? "unallow " : "allow ") + p); });
            LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            l2.setMargins(Ui.px(a, 6), 0, 0, 0);
            row.addView(ab, l2);
            col.addView(row);
        }
        ScrollView sv = new ScrollView(a);
        sv.addView(col);
        d[0] = new AlertDialog.Builder(a).setTitle(R.string.cm_title).setView(sv)
                .setPositiveButton(R.string.cm_details, (x, y) -> run.run("rguard privacy"))
                .setNegativeButton(android.R.string.cancel, null).create();
        d[0].show();
    }
}
