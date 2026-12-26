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

/** Trang Tiến trình nền: ai đang ngốn CPU / bộ nhớ, máy nóng chỗ nào, app nào giữ máy thức, app nào đang nối đi đâu. Chỉ đọc khi trang đang mở. */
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
    private final SysInfo.TrungBinh tb = new SysInfo.TrungBinh();
    private List<long[]> tich = new ArrayList<>();
    private long tichLuc = -60000;
    private final Runnable tick = this::load;

    SysPane(ToolsActivity a) {
        super(a);
        this.a = a;
        setOrientation(VERTICAL);
        long pg = android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE);
        if (pg >= 4096) SysInfo.pageKb = (int) (pg / 1024);
        body = Ui.col(a);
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
        body.setPadding(0, 0, 0, Ui.px(a, 96));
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
            boolean ct = t == 0 && android.os.SystemClock.elapsedRealtime() - tichLuc >= 30000;
            String cmd = t <= 1 ? SysInfo.SCRIPT + (ct ? "\necho @@tich; " + SysInfo.TICH : "") : t == 2 ? SysInfo.NET : SysInfo.WAKE;
            final String o = Su.run(Su.CLEAN + " /system/bin/sh -c " + Fs.sq(cmd), 4 * 1024 * 1024);
            h.post(() -> {
                if (g != gen || !on) return;
                busy = false;
                if (o == null) { needRoot(); return; }
                if (t <= 1) {
                    int k = o.indexOf("@@tich\n");
                    SysInfo.Sample s = SysInfo.parse(k < 0 ? o : o.substring(0, k), last);
                    if (k >= 0) { tich = SysInfo.tich(o.substring(k + 7), s, NHAN, android.os.Process.myUid(), 5); tichLuc = android.os.SystemClock.elapsedRealtime(); }
                    last = s;
                    tb.them(s, android.os.SystemClock.elapsedRealtime());
                    procs(s, t == 1);
                }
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
        if (!ram) { theNang(s); head(S(R.string.s_tung_tt)); }
        for (SysInfo.Proc p : SysInfo.top(s, ram, "", 40)) {
            String who = Apps2.uid(a, p.uid);
            boolean app = p.uid >= 10000;
            row(app ? who : p.name, (app ? p.name + " · " + p.pid : who + " · " + p.pid) + (p.cpu * NHAN >= 80 ? "\n" + S(R.string.s_tron_nhan) : "") + (muonTen(p) ? "\n" + S(R.string.s_ten_tu_dat) : ""),
                    ram ? mb(p.rss) : String.format(Locale.ROOT, "%.1f%%", p.cpu), !ram && nang(p.cpu, NHAN) ? Ui.WARN : Ui.TEXT, v -> proc(p));
        }
    }

    /** Thẻ đứng yên cho người mới: nói thẳng app nào đang làm nặng máy, rồi app nào dùng CPU nhiều nhất từ lúc bật máy. */
    private void theNang(SysInfo.Sample s) {
        LinearLayout c = Ui.card(a);
        TextView t = Ui.text(a, 17, Ui.TEXT);
        t.setTypeface(null, Typeface.BOLD);
        t.setText(S(R.string.s_nang_hoi));
        c.addView(t);
        List<double[]> l = tb.nang(NHAN, android.os.Process.myUid());
        if (!tb.du()) dong(c, null, S(R.string.s_nang_do));
        else if (l.isEmpty()) dong(c, null, S(R.string.s_nang_khong, tb.giay())).setTextColor(Ui.OK);
        else {
            for (double[] x : l) nut(c, S(x[1] >= 0.8 ? R.string.s_nang_co : R.string.s_nang_vua, ten(s, (int) x[0]), String.format(Locale.getDefault(), "%.1f", x[1])), Ui.WARN, s, (int) x[0]);
            dong(c, S(R.string.s_nang_goi_y, tb.giay()), "").setVisibility(View.GONE);
        }
        if (tich.size() > 1) {
            dong(c, S(R.string.s_tich, thoiGian(tich.get(0)[1])), "").setVisibility(View.GONE);
            for (long[] x : tich) if (x[0] >= 0) nut(c, ten(s, (int) x[0]) + " · " + thoiGian(x[1]), Ui.TEXT, s, (int) x[0]);
            dong(c, S(R.string.s_tich_ghi), "").setVisibility(View.GONE);
        }
        body.addView(c, Ui.cardLp(a));
    }
    private String thoiGian(long s) { return s < 60 ? S(R.string.s_t_giay, s) : s < 3600 ? S(R.string.s_t_phut, s / 60) : S(R.string.s_t_gio, s / 3600, s % 3600 / 60); }
    private String ten(SysInfo.Sample s, int uid) {
        if (Apps2.pkg(a, uid) != null) return Apps2.uid(a, uid);
        SysInfo.Proc p = nangNhat(s, uid);   // uid cách ly (tiến trình con của trình duyệt…) không có gói
        return p == null ? "uid " + uid : p.name;
    }
    private static SysInfo.Proc nangNhat(SysInfo.Sample s, int uid) {
        SysInfo.Proc r = null;
        for (SysInfo.Proc p : s.procs.values()) if (p.uid == uid && (r == null || p.cpu > r.cpu || p.cpu == r.cpu && p.rss > r.rss)) r = p;
        return r;
    }
    /** một dòng bấm được: mở chi tiết app */
    private void nut(LinearLayout c, String s, int mau, SysInfo.Sample m, int uid) {
        TextView t = Ui.text(a, 15, mau);
        t.setText(S(R.string.s_mui_ten, s));
        t.setMinHeight(Ui.px(a, 44));
        t.setGravity(android.view.Gravity.CENTER_VERTICAL);
        t.setBackground(Ui.pressable(a, null));
        t.setOnClickListener(v -> {
            SysInfo.Proc p = nangNhat(m, uid);
            if (p == null) { p = new SysInfo.Proc(); p.uid = uid; p.name = String.valueOf(Apps2.pkg(a, uid)); }
            proc(p);
        });
        c.addView(t);
    }

    /** chiếm gần trọn một nhân: máy 8 nhân thì chỉ là 12% cả máy nên dễ bị bỏ qua */
    private static final int NHAN = Math.max(1, Runtime.getRuntime().availableProcessors());
    static boolean nang(double cpu, int nhan) { return cpu >= 15 || cpu * nhan >= 80; }

    private final java.util.Map<String, Boolean> daXet = new java.util.HashMap<>();   // bảng vẽ lại mỗi 3 giây: không hỏi hệ thống lặp lại
    private boolean muonTen(SysInfo.Proc p) { return p.uid >= 10000 && p.name.indexOf('.') > 0 && daXet.computeIfAbsent(p.uid + p.name, k -> xetTen(p)); }
    private boolean xetTen(SysInfo.Proc p) {
        android.content.pm.PackageManager pm = a.getPackageManager();
        String[] ps = pm.getPackagesForUid(p.uid);
        if (ps == null || ps.length == 0) return false;
        boolean sys = true;
        try { sys = (pm.getApplicationInfo(ps[0], 0).flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0; } catch (Exception ignored) { }
        return SysInfo.muonTen(p.name, ps, sys, n -> { try { pm.getApplicationInfo(n, 0); return true; } catch (Exception e) { return false; } });
    }

    private void proc(SysInfo.Proc p) {
        String pkg = Apps2.pkg(a, p.uid);
        LinearLayout c = Ui.col(a);
        c.setPadding(Ui.px(a, 22), Ui.px(a, 6), Ui.px(a, 22), Ui.px(a, 6));
        TextView dau = dong(c, null, null);
        StringBuilder b = new StringBuilder(pkg == null ? p.name : pkg);
        if (pkg != null) try {
            android.content.pm.PackageManager pm = a.getPackageManager();
            android.content.pm.PackageInfo pi = pm.getPackageInfo(pkg, 0);
            if (pi.versionName != null) b.append(" · ").append(pi.versionName);
            boolean sys = (pi.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0;
            String tu = pm.getInstallerPackageName(pkg);
            java.text.DateFormat df = java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT);
            if (muonTen(p)) { TextView w = dong(c, null, S(R.string.s_muon_ten, p.name, Apps2.uid(a, p.uid))); w.setTextColor(Ui.WARN); }
            dong(c, S(R.string.s_tu), sys ? S(R.string.s_tu_may) : "com.android.vending".equals(tu) ? S(R.string.s_tu_play) : tu == null ? S(R.string.s_tu_khong_ro) : S(R.string.s_tu_khac, Apps2.label(pm, tu)));
            if (!sys) dong(c, S(R.string.s_ngay), S(R.string.s_ngay_2, df.format(new java.util.Date(pi.firstInstallTime)), df.format(new java.util.Date(pi.lastUpdateTime))));
        } catch (Exception ignored) { }
        dau.setText(b);
        if (p.pid == 0) dong(c, S(R.string.s_dang_dung), S(R.string.s_khong_chay));
        else dong(c, S(R.string.s_dang_dung), (p.cpu > 0 ? "CPU " + String.format(Locale.ROOT, "%.1f%%", p.cpu) + (p.cpu * NHAN >= 80 ? ", " + S(R.string.s_tron_nhan) : "") + "\n" : "") + S(R.string.s_ram) + " " + mb(p.rss)
                + "\n" + p.name + " · PID " + p.pid + " · uid " + p.uid);
        AlertDialog.Builder q = new AlertDialog.Builder(a).setTitle(Apps2.uid(a, p.uid)).setNegativeButton(R.string.btn_close, null);
        ScrollView sv = new ScrollView(a);
        sv.addView(c);
        if (pkg != null && pkg.matches("[A-Za-z0-9._]{1,200}")) {
            TextView da = dong(c, S(R.string.s_da_dung), S(R.string.m_dang_doc)), noi = dong(c, S(R.string.s_dang_noi), S(R.string.m_dang_doc));
            new Thread(() -> {
                String o = Su.run(Su.CLEAN + " /system/bin/sh -c " + Fs.sq("/system/bin/cmd appops get " + pkg + " 2>/dev/null; echo @@; " + SysInfo.NET), 4 * 1024 * 1024);
                h.post(() -> { int k = o == null ? -1 : o.indexOf("@@"); da.setText(k < 0 ? S(R.string.s_can_root) : daDung(o.substring(0, k))); noi.setText(k < 0 ? S(R.string.s_can_root) : dangNoi(o.substring(k + 3), p.uid)); });
            }, "rg-chitiet").start();
            Button lg = Ui.secondary(a, S(R.string.s_see_log));
            LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 44));
            lp.topMargin = Ui.px(a, 12);
            c.addView(lg, lp);
            q.setPositiveButton(R.string.s_quan_ly, (d, w) -> new AppManager(a, () -> { }).open(pkg));
            if (!pkg.equals(a.getPackageName())) q.setNeutralButton(R.string.s_stop, (d, w) -> Ui.show(a, new AlertDialog.Builder(a)
                    .setMessage(S(R.string.s_stop_ask, Apps2.uid(a, p.uid))).setNegativeButton(R.string.btn_cancel, null)
                    .setPositiveButton(R.string.s_stop, (d2, w2) -> new Thread(() -> {
                        boolean ok = Su.run(Su.CLEAN + " /system/bin/am force-stop " + pkg, 1024) != null;
                        h.post(() -> Tip.makeText(a, S(ok ? R.string.s_stopped : R.string.s_need_root), Tip.LENGTH_SHORT).show());
                    }).start())));
            AlertDialog d = Ui.show(a, q.setView(sv));
            lg.setOnClickListener(v -> { d.dismiss(); a.logOf(pkg); });
            return;
        }
        Ui.show(a, q.setView(sv));
    }
    /** nhãn mờ + nội dung */
    private TextView dong(LinearLayout c, String nhan, String s) {
        if (nhan != null) { TextView n = Ui.text(a, 12, Ui.DIM); n.setText(nhan); n.setPadding(0, Ui.px(a, 10), 0, 0); c.addView(n); }
        TextView t = Ui.text(a, 14, Ui.TEXT);
        t.setText(s);
        t.setTextIsSelectable(true);
        if (nhan == null) t.setPadding(0, Ui.px(a, 6), 0, 0);
        c.addView(t);
        return t;
    }
    String daDung(String out) {
        java.util.TreeMap<Integer, Long> m = SysInfo.daDung(out);
        if (m.isEmpty()) return S(R.string.s_da_dung_khong);
        String[] ten = a.getResources().getStringArray(R.array.s_ops);
        StringBuilder b = new StringBuilder();
        m.forEach((k, t) -> b.append(b.length() == 0 ? "" : "\n").append("• ").append(ten[k]).append(" · ")
                .append(t < 60000 ? S(R.string.s_vua_xong) : t < 3600000 ? S(R.string.s_phut_truoc, t / 60000) : t < 86400000 ? S(R.string.s_gio_truoc, t / 3600000) : S(R.string.s_ngay_truoc, t / 86400000)));
        return b.toString();
    }
    private String dangNoi(String net, int uid) {
        java.util.TreeSet<String> r = new java.util.TreeSet<>();
        for (SysInfo.Conn x : SysInfo.conns(net)) if (x.uid == uid && "ESTABLISHED".equals(x.state) && !SysInfo.lan(x.remote.replaceFirst("^::ffff:", ""))) r.add(x.remote + ":" + x.rport);
        if (r.isEmpty()) return S(R.string.s_noi_khong);
        StringBuilder b = new StringBuilder(S(R.string.s_noi_so, r.size()));
        int k = 0;
        for (String x : r) if (k++ < 5) b.append("\n").append(x);
        return b.append(r.size() > 5 ? "\n…" : "").toString();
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
