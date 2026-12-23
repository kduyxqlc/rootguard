package io.github.kduyxqlc.rootguard;

import android.app.ActivityManager;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.FeatureInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.net.Uri;
import android.os.Build;
import android.os.StatFs;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** "Vì sao app này không chạy?": gom sự thật về app và máy, giao AppRules đối chiếu, hiện kết quả kèm cách sửa. */
final class AppCheck2 {
    private AppCheck2() {}

    static AppRules.Phone phone(Context c) {
        PackageManager pm = c.getPackageManager();
        AppRules.Phone p = new AppRules.Phone();
        p.sdk = Build.VERSION.SDK_INT;
        p.release = Build.VERSION.RELEASE;
        p.abis = Arrays.asList(Build.SUPPORTED_ABIS);
        p.gl = c.getSystemService(ActivityManager.class).getDeviceConfigurationInfo().reqGlEsVersion;
        for (FeatureInfo f : pm.getSystemAvailableFeatures()) if (f.name != null) p.features.add(f.name);
        String[] l = pm.getSystemSharedLibraryNames();
        if (l != null) p.libs.addAll(Arrays.asList(l));
        try { p.gmsOn = pm.getApplicationInfo("com.google.android.gms", 0).enabled; p.gms = true; } catch (Exception ignored) { }
        try { p.free = new StatFs(c.getDataDir().getPath()).getAvailableBytes(); } catch (Exception ignored) { }
        String v = prop("ro.boot.verifiedbootstate");
        p.unlocked = v.equals("orange") || v.equals("yellow") || prop("ro.boot.flash.locked").equals("0");
        return p;
    }
    private static String prop(String k) {
        try { return new java.util.Scanner(new ProcessBuilder("/system/bin/getprop", k).start().getInputStream()).nextLine().trim(); } catch (Exception e) { return ""; }
    }

    static void app(Activity a, String pkg) { run(a, Apps2.label(a.getPackageManager(), pkg), pkg, null); }
    static void file(Activity a, File apk) { run(a, apk.getName(), null, apk); }

    private static void run(Activity a, String name, String pkg, File apk) {
        Tip.makeText(a, a.getString(R.string.c_busy), Tip.LENGTH_SHORT).show();
        new Thread(() -> {
            String err = null;
            List<AppRules.Hit> hits = null;
            AppRules.State st = new AppRules.State();
            List<KhoLoi.Loi> biet = new ArrayList<>();
            boolean root = Su.hasRoot();
            try { hits = work(a, pkg, apk, root, st); biet = KhoLoi.get(a).tim(st.crash, 2); } catch (Exception e) { err = e.getClass().getSimpleName() + ": " + e.getMessage(); }
            final List<AppRules.Hit> h = hits;
            final String x = err;
            final List<KhoLoi.Loi> bk = biet;
            a.runOnUiThread(() -> { if (!a.isFinishing() && !a.isDestroyed()) show(a, name, pkg, h, x, root, bk); });
        }, "rg-doichieu").start();
    }

    private static List<AppRules.Hit> work(Context c, String pkg, File apk, boolean root, AppRules.State s) throws Exception {
        PackageManager pm = c.getPackageManager();
        ApkInfo i;
        List<File> more = new ArrayList<>();
        if (apk != null) {
            s.apk = true;
            i = ApkInfo.read(apk, more);
            try {
                PackageInfo cur = pm.getPackageInfo(i.pkg, PackageManager.GET_SIGNATURES), neu = pm.getPackageArchiveInfo(apk.getPath(), PackageManager.GET_SIGNATURES);
                s.code = cur.versionCode & 0xffffffffL;
                if (neu != null && neu.signatures != null && neu.signatures.length > 0 && cur.signatures != null && cur.signatures.length > 0) s.sameSign = Arrays.equals(neu.signatures, cur.signatures);
            } catch (PackageManager.NameNotFoundException ignored) { }
        } else {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            if (ai.splitSourceDirs != null) for (String f : ai.splitSourceDirs) more.add(new File(f));
            i = ApkInfo.read(new File(ai.sourceDir), more);
            s.enabled = ai.enabled;
            s.suspended = (ai.flags & ApplicationInfo.FLAG_SUSPENDED) != 0;
            PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS);
            if (pi.requestedPermissions != null) for (int k = 0; k < pi.requestedPermissions.length; k++) {
                if ((pi.requestedPermissionsFlags[k] & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0) continue;
                try {
                    PermissionInfo q = pm.getPermissionInfo(pi.requestedPermissions[k], 0);
                    if ((q.protectionLevel & PermissionInfo.PROTECTION_MASK_BASE) != PermissionInfo.PROTECTION_DANGEROUS) continue;
                    String n = String.valueOf(q.loadLabel(pm));
                    if (!s.denied.contains(n)) s.denied.add(n);
                } catch (Exception ignored) { }
            }
            if (root && pkg.matches("[A-Za-z0-9._]{1,200}")) {
                String fw = Su.run("/system/bin/cat /data/adb/root_guard/fw 2>/dev/null; true", 65536);
                if (fw != null) for (String l : fw.split("\n")) if (l.startsWith(ai.uid + " ")) s.netBlocked = true;
                String cr = Su.run(Su.CLEAN + " /system/bin/logcat -b crash -d -v brief 2>/dev/null; true", 1 << 20);
                s.crash = lastCrash(cr, pkg);
            }
        }
        return AppRules.check(i, phone(c), s, apk == null ? 0 : apk.length());
    }

    /** đoạn văng gần nhất của app trong bộ nhớ log "crash" */
    static String lastCrash(String log, String pkg) {
        if (log == null) return "";
        String[] ls = log.split("\n");
        int at = -1;
        for (int i = 0; i < ls.length; i++) if (ls[i].matches(".*(Process: |>>> )" + java.util.regex.Pattern.quote(pkg) + "[,: ].*")) at = i;
        if (at < 0) return "";
        StringBuilder b = new StringBuilder();
        for (int i = Math.max(0, at - 1); i < Math.min(ls.length, at + 60); i++) {
            if (i > at && ls[i].contains("FATAL EXCEPTION")) break;   // sang lần văng của app khác
            b.append(ls[i]).append('\n');
        }
        return b.toString();
    }

    private static void show(Activity a, String name, String pkg, List<AppRules.Hit> hits, String err, boolean root, List<KhoLoi.Loi> biet) {
        LinearLayout col = Ui.col(a);
        int p = Ui.px(a, 20);
        col.setPadding(p, Ui.px(a, 8), p, 0);
        int bad = 0, may = 0;
        if (hits != null) for (AppRules.Hit h : hits) { if (h.level == 2) bad++; else if (h.level == 1) may++; }
        TextView top = Ui.text(a, 15, err != null ? Ui.WARN : bad > 0 ? 0xFFFF6B60 : may > 0 ? Ui.WARN : Ui.OK);
        top.setTypeface(Ui.MEDIUM);
        top.setText(err != null ? a.getString(R.string.c_err, err) : bad > 0 ? a.getString(R.string.c_sum_bad, bad) : may > 0 ? a.getString(R.string.c_sum_may, may) : a.getString(R.string.c_sum_ok));
        col.addView(top);
        if (hits != null) for (AppRules.Hit h : hits) {
            TextView t = Ui.text(a, 15, Ui.TEXT);
            t.setText((h.level == 2 ? "⛔ " : h.level == 1 ? "⚠️ " : "ℹ️ ") + a.getString(h.title, h.args));
            t.setTextIsSelectable(true);
            t.setPadding(0, Ui.px(a, 14), 0, Ui.px(a, 2));
            col.addView(t);
            TextView f = Ui.text(a, 14, Ui.DIM);
            f.setText(a.getString(h.fix));
            col.addView(f);
        }
        if (!biet.isEmpty()) {   // lần văng gần nhất có dấu hiệu trong kho lỗi
            TextView k = Ui.text(a, 13, Ui.DIM);
            k.setText(R.string.h_crash);
            k.setPadding(0, Ui.px(a, 18), 0, 0);
            col.addView(k);
            for (KhoLoi.Loi l : biet) TroLy.the(a, null, col, l);
        }
        TextView n = Ui.text(a, 12, Ui.DIM);
        n.setPadding(0, Ui.px(a, 16), 0, 0);
        n.setText(a.getString(pkg != null && !root ? R.string.c_note_noroot : R.string.c_note));
        col.addView(n);
        ScrollView sv = new ScrollView(a);
        sv.addView(col);
        AlertDialog.Builder b = new AlertDialog.Builder(a).setTitle(name).setView(sv).setNegativeButton(R.string.btn_close, null);
        if (pkg != null) {
            b.setPositiveButton(R.string.c_settings, (d, w) -> { try { a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))); } catch (Exception ignored) { } });
            if (a instanceof ToolsActivity) b.setNeutralButton(R.string.s_see_log, (d, w) -> ((ToolsActivity) a).logOf(pkg));
        }
        b.show();
    }
}
