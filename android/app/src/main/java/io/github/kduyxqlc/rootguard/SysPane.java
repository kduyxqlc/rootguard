package io.github.kduyxqlc.rootguard;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

/** Trang Máy: ai đang ngốn CPU / bộ nhớ, máy nóng chỗ nào, app nào giữ máy thức, app nào đang nối đi đâu. Chỉ đọc khi trang đang mở. */
final class SysPane extends LinearLayout {
    private static final int EVERY = 3000;
    private final ToolsActivity a;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final LinearLayout body;
    private final Button[] tabs = new Button[4];
    private int tab;            // 0 CPU, 1 RAM, 2 mạng, 3 giữ thức
    private boolean on, busy;
    private SysInfo.Sample last;
    private int gen;
    private final Runnable tick = this::load;

    SysPane(ToolsActivity a) {
        super(a);
        this.a = a;
        setOrientation(VERTICAL);
        long pg = android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE);
        if (pg >= 4096) SysInfo.pageKb = (int) (pg / 1024);
        body = Ui.col(a);
        Button why = Ui.primary(a, S(R.string.c_btn));
        why.setOnClickListener(v -> Apps2.pick(a, p -> AppCheck2.app(a, p)));
        LayoutParams wl = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 48));
        wl.setMargins(Ui.px(a, 12), Ui.px(a, 8), Ui.px(a, 12), 0);
        addView(why, wl);
        Button giat = Ui.secondary(a, S(R.string.g_btn));
        giat.setOnClickListener(v -> Giat.mo(a));
        LayoutParams gl = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 48));
        gl.setMargins(Ui.px(a, 12), Ui.px(a, 8), Ui.px(a, 12), 0);
        addView(giat, gl);
        Button ask = Ui.secondary(a, S(R.string.h_btn));
        ask.setOnClickListener(v -> TroLy.mo(a));
        LayoutParams al = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 48));
        al.setMargins(Ui.px(a, 12), Ui.px(a, 8), Ui.px(a, 12), 0);
        addView(ask, al);
        LinearLayout r = new LinearLayout(a);
        r.setPadding(Ui.px(a, 8), Ui.px(a, 8), Ui.px(a, 8), Ui.px(a, 4));
        int[] n = {R.string.s_cpu, R.string.s_ram, R.string.s_net, R.string.s_wake};
        for (int i = 0; i < 4; i++) {
            final int k = i;
            tabs[i] = Ui.chip(a, S(n[i]));
            tabs[i].setOnClickListener(v -> { tab = k; gen++; busy = false; paintTabs(); body.removeAllViews(); load(); });
            LayoutParams lp = new LayoutParams(0, Ui.px(a, 44), 1);
            lp.setMargins(Ui.px(a, 3), 0, Ui.px(a, 3), 0);
            r.addView(tabs[i], lp);
        }
        addView(r);
        body.setPadding(0, 0, 0, Ui.px(a, 24));
        ScrollView sv = new ScrollView(a);
        sv.addView(body);
        addView(sv, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        paintTabs();
    }

    private String S(int id, Object... x) { return a.getString(id, x); }
    private void paintTabs() { for (int i = 0; i < 4; i++) tabs[i].setTextColor(i == tab ? Ui.RED : Ui.TEXT); }

    void start() { on = true; busy = false; gen++; load(); }
    void stop() { on = false; gen++; h.removeCallbacks(tick); }

    private void load() {
        h.removeCallbacks(tick);
        if (!on || busy) return;
        busy = true;
        final int g = gen, t = tab;
        new Thread(() -> {
            String cmd = t <= 1 ? SysInfo.SCRIPT : t == 2 ? SysInfo.NET : SysInfo.WAKE;
            final String o = Su.run(Su.CLEAN + " /system/bin/sh -c " + Fs.sq(cmd), 4 * 1024 * 1024);
            h.post(() -> {
                if (g != gen || !on) return;
                busy = false;
                if (o == null) { needRoot(); return; }
                if (t <= 1) { SysInfo.Sample s = SysInfo.parse(o, last); last = s; procs(s, t == 1); }
                else if (t == 2) net(SysInfo.conns(o));
                else wake(o);
                h.postDelayed(tick, t <= 1 ? s1st() : 5000);
            });
        }, "rg-sys").start();
    }
    /** lần đầu chưa có % CPU: đo lại sớm */
    private int s1st() { return last != null && last.cpu < 0 ? 900 : EVERY; }

    private void needRoot() {
        body.removeAllViews();
        LinearLayout c = Ui.card(a);
        TextView t = Ui.text(a, 15, Ui.TEXT);
        t.setText(S(R.string.s_need_root));
        c.addView(t);
        Button b = Ui.primary(a, S(R.string.t_open_gate));
        b.setOnClickListener(v -> a.unlock());
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 48));
        lp.topMargin = Ui.px(a, 12);
        c.addView(b, lp);
        body.addView(c, Ui.cardLp(a));
    }

    private void head(String s) {
        TextView t = Ui.text(a, 14, Ui.DIM);
        t.setText(s);
        t.setPadding(Ui.px(a, 18), Ui.px(a, 8), Ui.px(a, 18), Ui.px(a, 8));
        body.addView(t);
    }
    /** một hàng: tên to, dòng phụ mờ, số bên phải */
    private void row(String name, String sub, String val, int color, OnClickListener l) {
        LinearLayout r = new LinearLayout(a);
        r.setPadding(Ui.px(a, 18), Ui.px(a, 9), Ui.px(a, 18), Ui.px(a, 9));
        r.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout c = Ui.col(a);
        TextView n = Ui.text(a, 15, Ui.TEXT);
        n.setText(name);
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        c.addView(n);
        if (sub != null) { TextView s = Ui.text(a, 12, Ui.DIM); s.setText(sub); c.addView(s); }
        r.addView(c, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (val != null) { TextView v = Ui.text(a, 15, color); v.setTypeface(Ui.MONO, Typeface.BOLD); v.setText(val); v.setPadding(Ui.px(a, 10), 0, 0, 0); r.addView(v); }
        if (l != null) { r.setBackground(Ui.pressable(a, null)); r.setOnClickListener(l); }
        body.addView(r);
    }

    private static String mb(long kb) { return kb >= 1048576 ? String.format(Locale.ROOT, "%.1f GB", kb / 1048576.0) : kb / 1024 + " MB"; }

    private void procs(SysInfo.Sample s, boolean ram) {
        body.removeAllViews();
        StringBuilder b = new StringBuilder();
        b.append(S(R.string.s_line_cpu, s.cpu < 0 ? "…" : Math.round(s.cpu) + "%")).append(" · ")
                .append(S(R.string.s_line_ram, mb(s.memTotal - s.memFree), mb(s.memTotal)));
        if (s.swapTotal > 0) b.append(" · swap ").append(mb(s.swapTotal - s.swapFree));
        b.append('\n');
        if (s.hot > 0) b.append(S(R.string.s_line_hot, Math.round(s.hot), s.hotName)).append(" · ");
        Intent i = a.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i != null) {
            int ua = a.getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            int ma = Math.abs(ua) > 20000 ? ua / 1000 : ua;   // có máy trả µA, có máy trả mA
            b.append(S(R.string.s_line_bat, i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0), i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0, ma));
        }
        head(b.toString());
        for (SysInfo.Proc p : SysInfo.top(s, ram, "", 40)) {
            String who = Apps2.uid(a, p.uid);
            boolean app = p.uid >= 10000;
            row(app ? who : p.name, app ? p.name + " · " + p.pid : who + " · " + p.pid, ram ? mb(p.rss) : String.format(Locale.ROOT, "%.1f%%", p.cpu),
                    !ram && p.cpu >= 15 ? Ui.WARN : Ui.TEXT, v -> proc(p));
        }
    }

    private void proc(SysInfo.Proc p) {
        String pkg = Apps2.pkg(a, p.uid);
        String m = p.name + "\nPID " + p.pid + " · uid " + p.uid + (pkg == null ? "" : "\n" + pkg) + "\n" + S(R.string.s_ram) + ": " + mb(p.rss);
        AlertDialog.Builder b = new AlertDialog.Builder(a).setTitle(Apps2.uid(a, p.uid)).setMessage(m).setNegativeButton(R.string.btn_close, null);
        if (pkg != null) {
            b.setPositiveButton(R.string.s_see_log, (d, w) -> a.logOf(pkg));
            if (!pkg.equals(a.getPackageName()) && !pkg.equals(ToolsActivity.CORE)) b.setNeutralButton(R.string.s_stop, (d, w) -> new AlertDialog.Builder(a)
                    .setMessage(S(R.string.s_stop_ask, Apps2.uid(a, p.uid))).setNegativeButton(R.string.btn_cancel, null)
                    .setPositiveButton(R.string.s_stop, (d2, w2) -> new Thread(() -> {
                        boolean ok = pkg.matches("[A-Za-z0-9._]{1,200}") && Su.run(Su.CLEAN + " /system/bin/am force-stop " + pkg, 1024) != null;
                        h.post(() -> Tip.makeText(a, S(ok ? R.string.s_stopped : R.string.s_need_root), Tip.LENGTH_SHORT).show());
                    }).start()).show());
        }
        b.show();
    }

    private void net(List<SysInfo.Conn> l) {
        body.removeAllViews();
        TreeMap<String, List<SysInfo.Conn>> out = new TreeMap<>(String.CASE_INSENSITIVE_ORDER), in = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (SysInfo.Conn c : l) {
            if ("TIME_WAIT".equals(c.state) || "CLOSE".equals(c.state)) continue;
            boolean li = "LISTEN".equals(c.state);
            if (!li && c.remote.matches("(127\\..*|::1)")) continue;
            if (li && c.proto.equals("UDP")) continue;   // cổng UDP chờ: hầu như app nào cũng có, chỉ làm rối
            (li ? in : out).computeIfAbsent(Apps2.uid(a, c.uid), k -> new ArrayList<>()).add(c);
        }
        head(S(R.string.s_net_out));
        if (out.isEmpty()) row(S(R.string.s_none), null, null, 0, null);
        out.forEach((n, cs) -> {
            StringBuilder b = new StringBuilder();
            int k = 0;
            for (SysInfo.Conn c : cs) if (k++ < 12) b.append(b.length() == 0 ? "" : "\n").append(c.proto).append(' ').append(c.remote.contains(":") ? "[" + c.remote + "]" : c.remote).append(':').append(c.rport)
                    .append(SysInfo.lan(c.remote) ? " " + S(R.string.s_lan) : "").append("ESTABLISHED".equals(c.state) ? "" : " " + c.state);
            if (k > 12) b.append("\n… +").append(k - 12);
            row(n, b.toString(), String.valueOf(cs.size()), Ui.TEXT, v -> copy(b.toString()));
        });
        head(S(R.string.s_net_in));
        if (in.isEmpty()) row(S(R.string.s_none), null, null, 0, null);
        in.forEach((n, cs) -> {
            StringBuilder b = new StringBuilder();
            boolean open = false;
            for (SysInfo.Conn c : cs) {
                boolean self = c.local.matches("(127\\..*|::1|::ffff:127\\..*)");
                open |= !self;
                b.append(b.length() == 0 ? "" : ", ").append(c.lport).append(self ? "" : " " + S(R.string.s_exposed));
            }
            row(n, S(R.string.s_ports, b), null, open ? Ui.WARN : Ui.TEXT, v -> copy(b.toString()));
        });
    }
    private void copy(String s) {
        a.getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("net", s));
        Tip.makeText(a, S(R.string.term_copied), Tip.LENGTH_SHORT).show();
    }

    private void wake(String o) {
        body.removeAllViews();
        head(S(R.string.s_wake_head));
        int n = 0;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\s+(\\S*WAKE_LOCK|DRAW_WAKE_LOCK)\\s+'([^']*)'(.*)$", java.util.regex.Pattern.MULTILINE).matcher(o);
        while (m.find()) {
            java.util.regex.Matcher u = java.util.regex.Pattern.compile("uid=([0-9]+)").matcher(m.group(3));
            java.util.regex.Matcher q = java.util.regex.Pattern.compile("ACQ=-?([0-9a-z]+)").matcher(m.group(3));
            row(u.find() ? Apps2.uid(a, Integer.parseInt(u.group(1))) : "?", m.group(2) + "\n" + m.group(1).replace("_WAKE_LOCK", ""), q.find() ? q.group(1).replaceAll("[0-9]+ms$", "") : null, Ui.TEXT, null);
            n++;
        }
        if (n == 0) row(S(R.string.s_wake_none), null, null, 0, null);
    }
}
