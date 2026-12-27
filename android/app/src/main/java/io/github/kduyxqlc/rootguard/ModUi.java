package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Kiểm tra › Mô-đun: cùng danh sách với SukiSU / APatch. Bật, tắt, gỡ do "rguard module" làm qua công cụ của chính trình quản lý root, nên đổi ở
 * đâu cũng thấy ở cả hai nơi. Nói rõ ai đã tắt và vì sao; mô-đun do Root Guard tắt thì xem lý do rồi "Tin và bật lại".
 */
final class ModUi {
    static final class Mod {
        String id, name, ver, state, by, why, desc;
        long when;
        boolean pend;
        boolean on() { return "on".equals(state); }
    }

    /** modules.txt / "rguard module may": 9 cột cách nhau bằng TAB; dòng sai dạng hoặc id lạ bị bỏ (id được ghép vào lệnh) */
    static List<Mod> parse(String t) {
        List<Mod> l = new ArrayList<>();
        if (t == null) return l;
        for (String s : t.split("\n")) {
            String[] f = s.split("\t", -1);
            if (f.length < 9 || !RgFiles.safeId(f[0]) || !f[3].matches("on|off|rm|new")) continue;
            Mod m = new Mod();
            m.id = f[0]; m.name = f[1].trim().isEmpty() ? f[0] : f[1].trim(); m.ver = f[2].trim(); m.state = f[3]; m.by = f[4];
            m.when = f[5].matches("[0-9]{1,12}") ? Long.parseLong(f[5]) : 0;
            m.pend = "1".equals(f[6]); m.why = f[7].trim(); m.desc = f[8].trim();
            l.add(m);
        }
        // cần để ý lên đầu: bị tắt, đang chờ; còn lại theo tên
        l.sort((a, b) -> rank(a) != rank(b) ? rank(a) - rank(b) : a.name.compareToIgnoreCase(b.name));
        return l;
    }
    private static int rank(Mod m) { return "rg".equals(m.by) ? 0 : m.pend ? 1 : m.on() ? 3 : 2; }

    /** một dòng tóm tắt cho thẻ ở trang Kiểm tra */
    static String summary(Activity a, List<Mod> l) {
        int on = 0, off = 0, rg = 0;
        for (Mod m : l) { if (m.on()) on++; else if ("off".equals(m.state)) off++; if ("rg".equals(m.by)) rg++; }
        return a.getString(R.string.mu_sum, on, off) + (rg > 0 ? " · " + a.getString(R.string.mu_sum_rg, rg) : "");
    }

    static void show(Activity a, String focus, Runnable reboot, Runnable changed) { new ModUi(a, reboot, changed).open(focus); }

    private final Activity a;
    private final Runnable reboot, changed;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final String mgr;
    private Dialog d;
    private LinearLayout list, bar;
    private TextView hint;
    private String busy;
    private boolean dirty;
    private List<Mod> mods;

    private ModUi(Activity a, Runnable reboot, Runnable changed) {
        this.a = a; this.reboot = reboot; this.changed = changed;
        mgr = "ap".equals(RgFiles.kv(a, "gate.txt").get("root")) ? "APatch" : "SukiSU";
    }
    private String S(int id, Object... x) { return x.length == 0 ? a.getString(id) : a.getString(id, x); }

    private void open(String focus) {
        d = new Dialog(a, android.R.style.Theme_DeviceDefault_NoActionBar);
        Ui.secure(a, d.getWindow());
        LinearLayout root = Ui.col(a);
        root.setBackgroundColor(Ui.BG);
        int p = Ui.px(a, 16);
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(p, Ui.px(a, 12), Ui.px(a, 8), Ui.px(a, 4));
        head.addView(Ui.title(a, S(R.string.mu_title), 20), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button close = Ui.secondary(a, S(R.string.btn_close));
        close.setOnClickListener(v -> d.dismiss());
        head.addView(close, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(a, 44)));
        root.addView(head);
        hint = Ui.text(a, 13, Ui.DIM);
        hint.setPadding(p, 0, p, Ui.px(a, 6));
        root.addView(hint);
        ScrollView sv = new ScrollView(a);
        list = Ui.col(a);
        list.setPadding(0, 0, 0, Ui.px(a, 24));
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        bar = new LinearLayout(a);
        bar.setPadding(p, Ui.px(a, 8), p, Ui.px(a, 12));
        Button rb = Ui.primary(a, S(R.string.mu_reboot));
        rb.setOnClickListener(v -> Ui.show(a, new AlertDialog.Builder(a).setMessage(R.string.mu_reboot_ask).setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.mu_reboot, (x, i) -> { d.dismiss(); reboot.run(); })));
        bar.addView(rb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 48)));
        root.addView(bar);
        mods = parse(RgFiles.read(a, "modules.txt"));
        fill();
        d.setContentView(root);
        d.setOnDismissListener(x -> { io.shutdown(); if (dirty) changed.run(); });
        d.show();
        reload(focus);
    }

    /** hỏi lại máy (cần root); không có root thì giữ danh sách của lần gần nhất và khoá các công tắc */
    private void reload(String focus) {
        io.execute(() -> {
            String t = Gate.runRoot(Gate.CLEAN + " " + Gate.RG + " module may 2>/dev/null; true", 256 * 1024);
            ui.post(() -> {
                if (!d.isShowing()) return;
                noRoot = t == null;
                if (t != null) mods = parse(t);
                fill();
                if (focus != null) for (Mod m : mods) if (m.id.equals(focus)) detail(m);
            });
        });
    }
    private boolean noRoot;

    /** ai tắt, vì sao; rỗng = đang chạy bình thường */
    static String status(Activity a, Mod m, String mgr) {
        switch (m.state) {
            case "rm": return a.getString(R.string.mu_s_rm);
            case "new": return a.getString(R.string.mu_s_new);
            case "off":
                String at = m.when > 0 ? " (" + new java.text.SimpleDateFormat("HH:mm dd/MM", java.util.Locale.ROOT).format(new java.util.Date(m.when * 1000)) + ")" : "";
                if ("rg".equals(m.by)) return a.getString(R.string.mu_by_rg, m.why);
                if ("app".equals(m.by)) return a.getString(R.string.mu_by_app) + at;
                if ("boot".equals(m.by)) return a.getString(R.string.mu_by_boot);
                return a.getString(R.string.mu_by_other, mgr) + at;
            default:
                if ("cho".equals(m.by)) return a.getString(R.string.mu_s_wait);
                return m.pend ? a.getString(R.string.mu_warn, m.why) : "";
        }
    }

    private void fill() {
        hint.setText(noRoot ? S(R.string.mu_noroot) : S(R.string.mu_hint, mgr));
        hint.setTextColor(noRoot ? Ui.WARN : Ui.DIM);
        bar.setVisibility(dirty ? View.VISIBLE : View.GONE);
        list.removeAllViews();
        for (Mod m : mods) list.addView(row(m), Ui.cardLp(a));
        if (mods.isEmpty()) {
            TextView e = Ui.text(a, 14, Ui.DIM);
            e.setText(S(noRoot ? R.string.mu_none_yet : R.string.mu_none));
            int p = Ui.px(a, 16);
            e.setPadding(p, p, p, p);
            list.addView(e);
        }
    }

    private View row(Mod m) {
        LinearLayout c = Ui.card(a);
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tc = Ui.col(a);
        tc.addView(Ui.title(a, m.name, 15));
        TextView sub = Ui.text(a, 12, Ui.DIM);
        sub.setText((m.ver.isEmpty() ? "" : m.ver + " · ") + m.id);
        tc.addView(sub);
        r.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Switch sw = new Switch(a);
        sw.setChecked(m.on());
        sw.setContentDescription(m.name);
        sw.setMinHeight(Ui.px(a, 48));
        sw.setEnabled(!noRoot && busy == null && !"root_guard".equals(m.id) && (m.on() || "off".equals(m.state)));
        sw.setOnCheckedChangeListener((b, on) -> {
            if (on == m.on()) return;
            if (on && "rg".equals(m.by)) { b.setChecked(false); detail(m); return; }   // Root Guard tắt: xem lý do trước đã
            act(m, on ? "on" : "off");
        });
        r.addView(sw);
        c.addView(r);
        String st = status(a, m, mgr);
        if (!st.isEmpty()) {
            TextView t = Ui.text(a, 13, "rg".equals(m.by) || m.on() && m.pend && !"cho".equals(m.by) ? Ui.WARN : Ui.DIM);
            t.setText(st);
            t.setPadding(0, Ui.px(a, 4), 0, 0);
            c.addView(t);
        }
        c.setOnClickListener(v -> detail(m));
        return c;
    }

    private void detail(Mod m) {
        LinearLayout b = Ui.col(a);
        int p = Ui.px(a, 20);
        b.setPadding(p, Ui.px(a, 8), p, 0);
        String st = status(a, m, mgr);
        TextView t = Ui.text(a, 14, Ui.TEXT);
        t.setText(((m.ver.isEmpty() ? "" : m.ver + " · ") + m.id) + (m.desc.isEmpty() ? "" : "\n\n" + m.desc) + (st.isEmpty() ? "" : "\n\n" + st));
        t.setTextIsSelectable(true);
        b.addView(t);
        final TextView rep = Ui.text(a, 12, Ui.DIM);
        rep.setTypeface(Typeface.MONOSPACE);
        rep.setTextIsSelectable(true);
        rep.setPadding(0, Ui.px(a, 10), 0, 0);
        if (m.pend) {
            b.addView(rep);
            rep.setText(S(R.string.mu_loading));
            io.execute(() -> {
                String o = Gate.runRoot(Gate.CLEAN + " " + Gate.RG + " module info " + m.id + " 2>/dev/null; true", 16384);
                ui.post(() -> rep.setText(o == null || o.trim().isEmpty() ? S(R.string.mu_noreport) : o.trim()));
            });
        }
        ScrollView sv = new ScrollView(a);
        sv.addView(b);
        AlertDialog.Builder x = new AlertDialog.Builder(a).setTitle(m.name).setView(sv).setNegativeButton(R.string.btn_close, null);
        boolean can = !noRoot && busy == null && !"root_guard".equals(m.id);
        if (can && "rm".equals(m.state)) x.setPositiveButton(R.string.mu_undo, (q, i) -> act(m, "undo"));
        else if (can && "rg".equals(m.by)) x.setPositiveButton(R.string.mu_trust, (q, i) -> act(m, "on"));
        if (can && !"rm".equals(m.state)) x.setNeutralButton(R.string.mu_remove, (q, i) -> Ui.show(a, new AlertDialog.Builder(a).setTitle(m.name).setMessage(R.string.mu_remove_ask)
                .setNegativeButton(R.string.btn_cancel, null).setPositiveButton(R.string.mu_remove, (w, k) -> act(m, "rm"))));
        Ui.show(a, x);
    }

    private void act(Mod m, String what) {
        if (busy != null || !RgFiles.safeId(m.id)) return;
        busy = m.id;
        fill();
        io.execute(() -> {
            String o = Gate.runRoot(Gate.CLEAN + " " + Gate.RG + " module " + what + " " + m.id + " 2>&1; true", 8192);
            ui.post(() -> {
                busy = null;
                if (!d.isShowing()) return;
                String[] l = o == null ? new String[0] : o.trim().split("\n");
                boolean ok = l.length > 0 && l[l.length - 1].trim().equals("OK");
                if (ok) dirty = true;
                String msg = l.length > 1 ? l[l.length - 2].trim() : S(o == null ? R.string.mu_noroot : R.string.mu_fail);
                Tip.makeText(a, msg, Tip.LENGTH_LONG).show();
                fill();
                reload(null);
            });
        });
    }
}
