package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Tên app theo gói / uid, và bảng chọn app có ô tìm. */
final class Apps2 {
    private Apps2() {}
    interface Pick { void on(String pkg); }
    private static final Map<Integer, String> UID = new HashMap<>();

    /** uid -> tên hiển thị; nhiều app chung uid thì lấy app đầu + "…" */
    static String uid(Context c, int uid) {
        synchronized (UID) {
            String s = UID.get(uid);
            if (s != null) return s;
            PackageManager pm = c.getPackageManager();
            String[] p = pm.getPackagesForUid(uid);
            if (p == null || p.length == 0) s = uid == 0 ? "root" : uid == 1000 ? c.getString(R.string.s_system) : "uid " + uid;
            else if (uid < 10000) s = uid == 1000 ? c.getString(R.string.s_system) : p[0];
            else s = label(pm, p[0]) + (p.length > 1 ? "…" : "");
            UID.put(uid, s);
            return s;
        }
    }
    static String pkg(Context c, int uid) {
        String[] p = uid >= 10000 ? c.getPackageManager().getPackagesForUid(uid) : null;
        return p == null || p.length == 0 ? null : p[0];
    }
    static String label(PackageManager pm, String pkg) {
        try { return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0))); } catch (Exception e) { return pkg; }
    }

    static void pick(Activity a, Pick done) {
        Tip.makeText(a, a.getString(R.string.fm_loading), Tip.LENGTH_SHORT).show();
        new Thread(() -> {
            PackageManager pm = a.getPackageManager();
            List<String[]> l = new ArrayList<>();
            for (ApplicationInfo i : pm.getInstalledApplications(0))
                l.add(new String[]{String.valueOf(pm.getApplicationLabel(i)), i.packageName, (i.flags & ApplicationInfo.FLAG_SYSTEM) == 0 ? "0" : "1"});
            l.sort((x, y) -> { int k = x[2].compareTo(y[2]); return k != 0 ? k : x[0].compareToIgnoreCase(y[0]); });
            a.runOnUiThread(() -> { if (!a.isFinishing() && !a.isDestroyed()) show(a, l, done); });
        }, "rg-apps").start();
    }
    private static void show(Activity a, List<String[]> all, Pick done) {
        android.widget.LinearLayout col = Ui.col(a);
        android.widget.EditText f = new android.widget.EditText(a);
        f.setHint(R.string.s_find_app);
        f.setSingleLine(true);
        f.setTextColor(Ui.TEXT);
        f.setHintTextColor(Ui.DIM);
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(-1, Ui.px(a, 50));
        lp.setMargins(Ui.px(a, 16), Ui.px(a, 8), Ui.px(a, 16), 0);
        col.addView(f, lp);
        android.widget.ListView lv = new android.widget.ListView(a);
        final List<String[]> cur = new ArrayList<>(all);
        android.widget.ArrayAdapter<String[]> ad = new android.widget.ArrayAdapter<String[]>(a, 0, cur) {
            @Override public android.view.View getView(int i, android.view.View v, android.view.ViewGroup g) {
                android.widget.TextView t = v instanceof android.widget.TextView ? (android.widget.TextView) v : Ui.text(a, 15, Ui.TEXT);
                t.setPadding(Ui.px(a, 18), Ui.px(a, 8), Ui.px(a, 18), Ui.px(a, 8));
                String n = cur.get(i)[0], p = cur.get(i)[1];
                android.text.SpannableString s = new android.text.SpannableString(n + "\n" + p);
                s.setSpan(new android.text.style.ForegroundColorSpan(Ui.DIM), n.length(), s.length(), 0);
                s.setSpan(new android.text.style.RelativeSizeSpan(0.8f), n.length(), s.length(), 0);
                t.setText(s);
                return t;
            }
        };
        lv.setAdapter(ad);
        col.addView(lv, new android.widget.LinearLayout.LayoutParams(-1, Ui.px(a, 420)));
        AlertDialog d = Ui.show(a, new AlertDialog.Builder(a).setTitle(R.string.s_pick_app).setView(col).setNegativeButton(R.string.btn_cancel, null));
        lv.setOnItemClickListener((x, v, i, id) -> { d.dismiss(); done.on(cur.get(i)[1]); });
        f.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) { }
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) { }
            @Override public void afterTextChanged(android.text.Editable e) {
                String q = e.toString().trim().toLowerCase(java.util.Locale.ROOT);
                cur.clear();
                for (String[] s : all) if (q.isEmpty() || s[0].toLowerCase(java.util.Locale.ROOT).contains(q) || s[1].contains(q)) cur.add(s);
                ad.notifyDataSetChanged();
            }
        });
    }
}
