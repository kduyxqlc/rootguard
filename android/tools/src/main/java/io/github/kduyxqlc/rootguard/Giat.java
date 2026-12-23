package io.github.kduyxqlc.rootguard;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** "Vì sao app này giật?": bạn dùng app như thường trong 30 giây, Tools đếm khung hình trễ và ai ăn CPU trong đúng lúc đó, tính cả phần chạy nền của Root Guard. */
final class Giat {
    private Giat() {}
    static final int GIAY = 30;
    static boolean dang;                 // đang đo: KeepService giữ app sống
    private static Kq xong;              // đo xong mà người dùng chưa quay lại
    private static String ten;

    /** kết quả một lần đo */
    static final class Kq {
        int khung, tre, p95 = -1;        // tổng khung hình, số khung trễ, 95% khung vẽ trong bao nhiêu ms
        double may, rg;                  // % CPU cả máy; Root Guard dùng bao nhiêu % của MỘT nhân
        double nong = -1; String cho = "";
        long ram, trong;
        int xung = 100;                  // trần xung nhịp hiện tại so với mức cao nhất của chip (%)
        final List<SysInfo.Proc> top = new ArrayList<>();   // cpu = % của một nhân
        double tre() { return khung == 0 ? 0 : 100.0 * tre / khung; }
    }

    static String script(String pkg, int giay) {
        return "sleep 3; /system/bin/dumpsys gfxinfo " + pkg + " reset >/dev/null 2>&1\n(\n" + SysInfo.SCRIPT + "\n)\nsleep " + giay + "\necho @@\n(\n" + SysInfo.SCRIPT + "\n)\n"
                + "echo @rg; /system/bin/ps -A -o PID,PPID,ARGS 2>/dev/null | /system/bin/cut -c1-200\n"
                + "echo @gfx; /system/bin/dumpsys gfxinfo " + pkg + " 2>/dev/null | /system/bin/grep -E '^(Total frames|Janky frames|95th percentile)'\n"
                + "echo @xung; for c in /sys/devices/system/cpu/cpufreq/policy*; do read -r a < $c/scaling_max_freq; read -r b < $c/cpuinfo_max_freq; echo \"$a $b\"; done 2>/dev/null; true";
    }

    static Kq doc(String o, int nhan) {
        int cut = o.indexOf("\n@@\n");
        if (cut < 0) return null;
        String b = o.substring(cut + 4);
        SysInfo.Sample s = SysInfo.parse(khuc(b, null), SysInfo.parse(o.substring(0, cut), null));
        Kq k = new Kq();
        k.may = Math.max(0, s.cpu);
        k.nong = s.hot; k.cho = s.hotName; k.ram = s.memTotal; k.trong = s.memFree;
        // Root Guard = mọi tiến trình rguard và con cháu của nó
        Map<Integer, Integer> cha = new HashMap<>();
        Set<Integer> rg = new HashSet<>();
        for (String l : khuc(b, "@rg").split("\n")) {
            String[] f = l.trim().split("\\s+", 3);
            if (f.length < 3 || !f[0].matches("[0-9]{1,9}") || !f[1].matches("[0-9]{1,9}")) continue;
            cha.put(Integer.parseInt(f[0]), Integer.parseInt(f[1]));
            if (f[2].contains("root_guard/bin/rg ")) rg.add(Integer.parseInt(f[0]));
        }
        for (SysInfo.Proc p : s.procs.values()) {
            p.cpu *= nhan;
            Integer x = p.pid;
            for (int i = 0; x != null && i < 6; i++, x = cha.get(x)) if (rg.contains(x)) { k.rg += p.cpu; p.cpu = 0; break; }
        }
        for (SysInfo.Proc p : SysInfo.top(s, false, "", 6)) if (p.cpu >= 3) k.top.add(p);
        int kh = 0, tr = 0, p95 = -1;   // app nhiều tiến trình: lấy tiến trình vẽ nhiều nhất
        for (String l : (khuc(b, "@gfx") + "\nTotal frames rendered: 0").split("\n")) {
            Matcher m = Pattern.compile("^(Total|Janky|95th)[^:]*: ([0-9]+)").matcher(l.trim());
            if (!m.find()) continue;
            int v = m.group(2).length() > 8 ? 0 : Integer.parseInt(m.group(2));
            if (m.group(1).equals("Total")) { if (kh > k.khung) { k.khung = kh; k.tre = tr; k.p95 = p95; } kh = v; tr = 0; p95 = -1; }
            else if (m.group(1).equals("Janky")) { if (tr == 0) tr = v; } else p95 = v;
        }
        for (String l : khuc(b, "@xung").split("\n")) if (l.matches("[0-9]{4,9} [0-9]{4,9}")) { String[] f = l.split(" "); k.xung = (int) Math.min(k.xung, 100 * Long.parseLong(f[0]) / Long.parseLong(f[1])); }
        return k;
    }
    /** đoạn sau dòng ten (null = phần đầu, tới @rg) */
    private static String khuc(String o, String ten) {
        int a = ten == null ? 0 : o.indexOf("\n" + ten + "\n");
        if (a < 0) return "";
        if (ten != null) a += ten.length() + 2;
        int e = o.length();
        for (String t : new String[]{"\n@rg\n", "\n@gfx\n", "\n@xung\n"}) { int i = o.indexOf(t, Math.max(0, a - 1)); if (i >= 0) e = Math.min(e, i); }
        return a >= e ? "" : o.substring(a, e);
    }

    // ---------- màn hình ----------
    static void mo(ToolsActivity a) {
        if (dang) { Tip.makeText(a, a.getString(R.string.g_dang), Tip.LENGTH_SHORT).show(); return; }
        Apps2.pick(a, p -> new AlertDialog.Builder(a).setTitle(Apps2.label(a.getPackageManager(), p)).setMessage(a.getString(R.string.g_cach, GIAY))
                .setNegativeButton(R.string.btn_cancel, null).setPositiveButton(R.string.g_chay, (d, w) -> chay(a, p, GIAY)).show());
    }

    private static void chay(ToolsActivity a, String pkg, int giay) {
        Intent i = a.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null || !pkg.matches("[A-Za-z0-9._]{1,200}")) { Tip.makeText(a, a.getString(R.string.g_khong_mo), Tip.LENGTH_LONG).show(); return; }
        dang = true;
        xong = null;
        ten = Apps2.label(a.getPackageManager(), pkg);
        final Context c = a.getApplicationContext();
        final Handler h = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            if (!Su.hasRoot()) { h.post(() -> { dang = false; Tip.makeText(a, a.getString(R.string.s_need_root), Tip.LENGTH_LONG).show(); }); return; }
            h.post(() -> { try { a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { } });
            String o = Su.run(Su.CLEAN + " /system/bin/sh -c " + Fs.sq(script(pkg, giay)), 6 * 1024 * 1024);
            Kq k = null;
            try { if (o != null) k = doc(o, Runtime.getRuntime().availableProcessors()); } catch (RuntimeException ignored) { }
            final Kq r = k == null ? new Kq() : k;
            h.post(() -> {
                dang = false;
                xong = r;
                Sessions.Ui u = Sessions.I.ui;
                if (Sessions.I.visible && !Sessions.I.away && u instanceof ToolsActivity) hien((ToolsActivity) u);
                else { KeepService.sync(c); KeepService.bao(c, c.getString(R.string.g_xong, ten), c.getString(R.string.g_xong_sub)); }
            });
        }, "rg-giat").start();
    }

    /** quay lại Tools: có kết quả chưa xem thì hiện */
    static void hien(ToolsActivity a) {
        Kq k = xong;
        if (k == null || a.isFinishing() || a.isDestroyed()) return;
        xong = null;
        LinearLayout col = Ui.col(a);
        int p = Ui.px(a, 20);
        col.setPadding(p, Ui.px(a, 6), p, 0);
        boolean it = k.khung < 60;
        dong(a, col, 17, k.ram == 0 || it ? Ui.DIM : k.tre() >= 15 ? 0xFFFF6B60 : k.tre() >= 5 ? Ui.WARN : Ui.OK,
                k.ram == 0 ? a.getString(R.string.g_loi) : it ? a.getString(R.string.g_it) : a.getString(k.tre() >= 15 ? R.string.g_giat : k.tre() >= 5 ? R.string.g_hoi : R.string.g_muot, k.tre, k.khung, Math.round(k.tre())));
        if (k.ram > 0) {
            for (String s : lyDo(a, k)) dong(a, col, 15, Ui.WARN, "• " + s);
            dong(a, col, 14, Ui.DIM, a.getString(R.string.g_top));
            for (SysInfo.Proc x : k.top) dong(a, col, 15, x.cpu >= 40 ? Ui.WARN : Ui.TEXT, so(x.cpu) + "  " + (x.uid >= 10000 ? Apps2.uid(a, x.uid) : x.name));
            dong(a, col, 15, k.rg >= 5 ? Ui.WARN : Ui.OK, so(k.rg) + "  " + a.getString(R.string.g_rg));
            dong(a, col, 12, Ui.DIM, a.getString(R.string.g_note));
        }
        ScrollView sv = new ScrollView(a);
        sv.addView(col);
        new AlertDialog.Builder(a).setTitle(ten).setView(sv).setNegativeButton(R.string.btn_close, null).show();
    }
    private static String so(double v) { return String.format(Locale.ROOT, v < 10 ? "%.1f%%" : "%.0f%%", v); }
    private static void dong(Context c, LinearLayout to, float sp, int mau, String s) {
        TextView t = Ui.text(c, sp, mau);
        t.setText(s);
        t.setTextIsSelectable(true);
        t.setPadding(0, Ui.px(c, 8), 0, 0);
        to.addView(t);
    }
    /** chỉ nêu điều đo được */
    private static List<String> lyDo(Context c, Kq k) {
        List<String> r = new ArrayList<>();
        if (k.may >= 75) r.add(c.getString(R.string.g_ban, Math.round(k.may)));
        if (k.xung < 90) r.add(c.getString(R.string.g_xung, k.xung));
        if (k.nong >= 80) r.add(c.getString(R.string.g_nong, Math.round(k.nong), k.cho));
        if (k.ram > 0 && k.trong * 100 / k.ram < 10) r.add(c.getString(R.string.g_ram, k.trong / 1024));
        return r;
    }
}
