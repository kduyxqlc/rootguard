package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.Dialog;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Thẻ "Mạng & trình duyệt" ở Trang chủ và màn Tường lửa theo app (biểu tượng + tên app, công tắc chặn mạng). */
final class NetUi {
    private NetUi() {}

    private static String S(Activity a, int id, Object... x) { return x.length == 0 ? a.getString(id) : a.getString(id, x); }

    /** chữ trạng thái tường lửa cho thẻ / màn hình */
    static String fwStateText(Activity a) {
        String st = Fw.state(a);
        int n = Fw.blocked(a).size();
        if (st == null) return S(a, R.string.fw_state_unknown);
        switch (st) {
            case "on": return S(a, R.string.fw_state_on, n);
            case "off": return S(a, R.string.fw_state_off, n);
            case "broken": return S(a, R.string.fw_state_broken, n);
            case "na": return S(a, R.string.fw_state_na);
            default: return S(a, R.string.fw_state_idle);
        }
    }

    static void addCard(Activity a, LinearLayout homeCol) {
        LinearLayout c = Ui.card(a);
        c.addView(Ui.title(a, S(a, R.string.net_title), 16));
        TextView t = Ui.text(a, 13, Ui.DIM);
        String wv = WebBridge.webViewVersion(a);
        int major = WebBridge.webViewMajor(wv);
        String st = Fw.state(a);
        t.setText(fwStateText(a) + "\n" + (wv == null ? S(a, R.string.net_webview_none)
                : S(a, R.string.net_webview, wv.substring(wv.indexOf(' ') + 1))));
        if ("broken".equals(st) || wv == null || major > 0 && major < WebBridge.WEBVIEW_MIN) t.setTextColor(Ui.WARN);
        t.setPadding(0, Ui.px(a, 4), 0, Ui.px(a, 10));
        c.addView(t);
        if (major > 0 && major < WebBridge.WEBVIEW_MIN) {
            TextView w = Ui.text(a, 13, Ui.WARN);
            w.setText(S(a, R.string.net_webview_old, WebBridge.WEBVIEW_MIN));
            w.setPadding(0, 0, 0, Ui.px(a, 10));
            c.addView(w);
        }
        LinearLayout r = new LinearLayout(a);
        Button web = Ui.primary(a, S(a, R.string.net_btn_browser));
        web.setOnClickListener(v -> WebBridge.openUrl(a, null));
        Button fw = Ui.secondary(a, S(a, R.string.net_btn_firewall));
        fw.setOnClickListener(v -> firewall(a));
        r.addView(web, new LinearLayout.LayoutParams(0, Ui.px(a, 48), 1));
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, Ui.px(a, 48), 1);
        l2.setMargins(Ui.px(a, 8), 0, 0, 0);
        r.addView(fw, l2);
        c.addView(r);
        homeCol.addView(c, Ui.cardLp(a));
    }

    // =================== màn Tường lửa ===================
    static final class AppRow {
        String pkg, label;
        boolean system;
    }

    /** danh sách app có quyền Internet mà app thấy được (+ app trong danh sách chặn, + gói lấy bằng root nếu có) */
    static List<AppRow> loadApps(Activity a, List<String> rootPkgs) {
        PackageManager pm = a.getPackageManager();
        HashMap<String, AppRow> m = new HashMap<>();
        List<ApplicationInfo> all;
        try {
            all = pm.getInstalledApplications(0);
        } catch (Exception e) {
            all = new ArrayList<>();
        }
        for (ApplicationInfo ai : all) {
            if (ai.uid % 100000 < 10000) continue;   // uid hệ thống: rguard không cho chặn
            if (ai.packageName.equals(a.getPackageName())) continue;   // chính Root Guard (trình duyệt cần mạng; ép chặn: rguard fw block … -f)
            if (pm.checkPermission("android.permission.INTERNET", ai.packageName) != PackageManager.PERMISSION_GRANTED) continue;
            AppRow r = new AppRow();
            r.pkg = ai.packageName;
            CharSequence l = null;
            try { l = ai.loadLabel(pm); } catch (Exception ignored) { }
            r.label = l != null ? l.toString() : ai.packageName;
            r.system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
            m.put(r.pkg, r);
        }
        if (rootPkgs != null) for (String p : rootPkgs) if (!m.containsKey(p) && !p.equals(a.getPackageName())) {
            AppRow r = new AppRow();
            r.pkg = p; r.label = p; r.system = true;   // app không hiện với Android 11+: thường là thành phần hệ thống
            m.put(p, r);
        }
        for (Fw.Entry e : Fw.blocked(a).values()) {
            String k = e.pkg != null ? e.pkg : "uid:" + e.uid;
            if (m.containsKey(k)) continue;
            AppRow r = new AppRow();
            r.pkg = k; r.label = e.pkg != null ? e.pkg : "uid " + e.uid; r.system = false;
            m.put(k, r);
        }
        ArrayList<AppRow> l = new ArrayList<>(m.values());
        Collections.sort(l, (x, y) -> x.label.compareToIgnoreCase(y.label));
        return l;
    }

    static Dialog firewall(Activity a) {
        final Dialog d = new Dialog(a, android.R.style.Theme_DeviceDefault_NoActionBar);
        MainActivity.secure(d.getWindow());
        final Handler ui = new Handler(Looper.getMainLooper());
        final ExecutorService io = Executors.newSingleThreadExecutor();
        final Map<String, Drawable> icons = new HashMap<>();
        final HashSet<String> loadingIcons = new HashSet<>();
        final HashSet<String> busy = new HashSet<>();
        final List<AppRow> apps = new ArrayList<>();
        final List<AppRow> shown = new ArrayList<>();
        final Map<String, Fw.Entry>[] blocked = new Map[]{Fw.blocked(a)};
        final boolean[] showSys = {false};
        final boolean open = Fw.gateOpen(a);
        final String[] filter = {""};

        LinearLayout root = Ui.col(a);
        root.setBackgroundColor(Ui.BG);
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.px(a, 16);
        head.setPadding(p, Ui.px(a, 12), Ui.px(a, 8), Ui.px(a, 4));
        TextView title = Ui.title(a, S(a, R.string.fw_title), 20);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button close = Ui.secondary(a, S(a, R.string.btn_close));
        close.setOnClickListener(v -> d.dismiss());
        head.addView(close, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(a, 44)));
        root.addView(head);

        final TextView status = Ui.text(a, 13, Ui.DIM);
        status.setPadding(p, 0, p, Ui.px(a, 6));
        root.addView(status);
        if (!open) {
            TextView hint = Ui.text(a, 13, Ui.WARN);
            hint.setText(S(a, R.string.fw_need_gate));
            hint.setPadding(p, 0, p, Ui.px(a, 6));
            root.addView(hint);
        }

        LinearLayout master = new LinearLayout(a);
        master.setGravity(Gravity.CENTER_VERTICAL);
        master.setPadding(p, 0, p, 0);
        TextView ml = Ui.text(a, 15, Ui.TEXT);
        ml.setText(S(a, R.string.fw_master));
        master.addView(ml, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final Switch ms = new Switch(a);
        ms.setChecked(!"off".equals(Fw.state(a)));
        ms.setEnabled(open);
        ms.setMinHeight(Ui.px(a, 48));
        master.addView(ms);
        root.addView(master, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 52)));

        EditText q = new EditText(a);
        q.setHint(S(a, R.string.fw_search));
        q.setSingleLine(true);
        q.setTextColor(Ui.TEXT);
        q.setHintTextColor(Ui.DIM);
        q.setBackground(Ui.round(a, Ui.CARD2, 12));
        q.setPadding(p, 0, p, 0);
        LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 48));
        ql.setMargins(Ui.px(a, 12), Ui.px(a, 4), Ui.px(a, 12), Ui.px(a, 4));
        root.addView(q, ql);
        CheckBox sys = new CheckBox(a);
        sys.setText(S(a, R.string.fw_show_system));
        sys.setTextColor(Ui.DIM);
        sys.setMinHeight(Ui.px(a, 48));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(a, 48));
        sl.setMargins(Ui.px(a, 8), 0, 0, 0);
        root.addView(sys, sl);

        final ListView lv = new ListView(a);
        lv.setDivider(new android.graphics.drawable.ColorDrawable(Ui.LINE));
        lv.setDividerHeight(1);
        root.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        final TextView empty = Ui.text(a, 14, Ui.DIM);
        empty.setText(S(a, R.string.fw_loading));
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(p, p, p, p);
        root.addView(empty);
        lv.setEmptyView(empty);

        final Runnable[] refilter = new Runnable[1];
        final BaseAdapter ad = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int i) { return shown.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View cv, ViewGroup parent) {
                final AppRow r = shown.get(i);
                LinearLayout row = new LinearLayout(a);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Ui.px(a, 16), Ui.px(a, 8), Ui.px(a, 12), Ui.px(a, 8));
                row.setMinimumHeight(Ui.px(a, 64));
                ImageView ic = new ImageView(a);
                Drawable dr = icons.get(r.pkg);
                if (dr != null) ic.setImageDrawable(dr);
                else {
                    ic.setImageResource(android.R.drawable.sym_def_app_icon);
                    if (!r.pkg.startsWith("uid:") && loadingIcons.add(r.pkg)) io.execute(() -> {
                        Drawable x = null;
                        try { x = a.getPackageManager().getApplicationIcon(r.pkg); } catch (Exception ignored) { }
                        final Drawable fx = x;
                        ui.post(() -> { if (fx != null) { icons.put(r.pkg, fx); notifyDataSetChanged(); } });
                    });
                }
                row.addView(ic, new LinearLayout.LayoutParams(Ui.px(a, 40), Ui.px(a, 40)));
                LinearLayout tc = Ui.col(a);
                tc.setPadding(Ui.px(a, 12), 0, Ui.px(a, 8), 0);
                TextView n = Ui.text(a, 15, Ui.TEXT);
                n.setText(r.label);
                tc.addView(n);
                Fw.Entry e = blocked[0].get(r.pkg);
                TextView sub = Ui.text(a, 12, e != null && e.quarantine ? Ui.WARN : Ui.DIM);
                sub.setText(r.pkg.equals(r.label) ? "" : r.pkg);
                if (e != null && e.quarantine) sub.setText((r.pkg.equals(r.label) ? "" : r.pkg + " · ") + S(a, R.string.fw_tag_quarantine));
                if (sub.getText().length() > 0) tc.addView(sub);
                row.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                Switch sw = new Switch(a);
                sw.setText(S(a, R.string.fw_block));
                sw.setTextColor(Ui.DIM);
                sw.setChecked(e != null);
                sw.setEnabled(open && !busy.contains(r.pkg) && !r.pkg.startsWith("uid:"));
                sw.setMinHeight(Ui.px(a, 48));
                sw.setOnCheckedChangeListener((b, on) -> {
                    busy.add(r.pkg);
                    b.setEnabled(false);
                    io.execute(() -> {
                        String res = Fw.set(r.pkg, on ? "block" : "allow");
                        ui.post(() -> {
                            busy.remove(r.pkg);
                            if (!"OK".equals(res)) Toast.makeText(a, res == null ? S(a, R.string.fw_noroot)
                                    : S(a, R.string.fw_err, res.replaceFirst("^LOI ?", "")), Toast.LENGTH_LONG).show();
                            else Toast.makeText(a, S(a, on ? R.string.fw_done_block : R.string.fw_done_allow, r.label), Toast.LENGTH_SHORT).show();
                            blocked[0] = Fw.blocked(a);
                            status.setText(fwStateText(a));
                            refilter[0].run();
                        });
                    });
                });
                row.addView(sw);
                return row;
            }
        };
        lv.setAdapter(ad);
        refilter[0] = () -> {
            shown.clear();
            String f = filter[0];
            ArrayList<AppRow> top = new ArrayList<>(), rest = new ArrayList<>();
            for (AppRow r : apps) {
                boolean b = blocked[0].containsKey(r.pkg);
                if (!b && r.system && !showSys[0]) continue;
                if (!f.isEmpty() && !r.label.toLowerCase(Locale.ROOT).contains(f) && !r.pkg.toLowerCase(Locale.ROOT).contains(f)) continue;
                (b ? top : rest).add(r);   // app đang bị chặn lên đầu: dễ thấy, dễ gỡ
            }
            shown.addAll(top);
            shown.addAll(rest);
            ad.notifyDataSetChanged();
        };
        q.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void afterTextChanged(Editable e) { filter[0] = e.toString().trim().toLowerCase(Locale.ROOT); refilter[0].run(); }
        });
        sys.setOnCheckedChangeListener((b, on) -> { showSys[0] = on; refilter[0].run(); });
        ms.setOnCheckedChangeListener((b, on) -> {
            b.setEnabled(false);
            io.execute(() -> {
                String res = Fw.onOff(on);
                ui.post(() -> {
                    b.setEnabled(true);
                    if (!"OK".equals(res)) {
                        Toast.makeText(a, res == null ? S(a, R.string.fw_noroot) : S(a, R.string.fw_err, res.replaceFirst("^LOI ?", "")), Toast.LENGTH_LONG).show();
                    }
                    status.setText(fwStateText(a));
                });
            });
        });
        status.setText(fwStateText(a));
        d.setContentView(root);
        d.setOnDismissListener(x -> io.shutdownNow());
        d.show();
        io.execute(() -> {
            List<String> rp = open ? Gate.packagesAsRoot() : null;
            List<AppRow> l = loadApps(a, rp);
            ui.post(() -> {
                apps.clear();
                apps.addAll(l);
                empty.setText(S(a, R.string.fw_empty));
                refilter[0].run();
            });
        });
        return d;
    }
}
