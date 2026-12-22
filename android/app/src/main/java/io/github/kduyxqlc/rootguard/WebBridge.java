package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

/**
 * Cầu nối giữa tiến trình chính (PIN, khoá TOTP, terminal) và trình duyệt (tiến trình riêng ":web").
 * Tiến trình chính KHÔNG BAO GIỜ nạp WebView: App.onCreate gọi {@link #lockWebViewOut} (WebView.disableWebView).
 * Trình duyệt gửi lại việc cho app chính bằng intent tường minh có mã bí mật (tệp riêng của app, app khác không đọc
 * được): quét / cài module / dán chữ vào terminal. Dán thì KHÔNG Enter (chữ đã gộp một dòng, xem WebPolicy.forTerminal).
 */
final class WebBridge {
    private WebBridge() {}

    /** intent nội bộ mở trình duyệt (WebActivity không export; chỉ app này gọi được) */
    static final String ACTION_WEB = "io.github.kduyxqlc.rootguard.WEB";
    static final String EXTRA_URL = "url";
    /** trình duyệt -> app chính */
    static final String ACTION_CMD = "io.github.kduyxqlc.rootguard.WEBCMD";
    static final String PROC_SUFFIX = ":web";

    static final String PRIV_SUFFIX = ":webp";
    /** hậu tố thư mục dữ liệu WebView của chế độ riêng tư (Android 9+), xoá cả thư mục khi đóng */
    static final String PRIV_DIR = "priv";
    static final String PRIV_PREFS = "rg_web_priv";
    private static final String DEL = ".xoa-";

    /** công tắc "Chế độ riêng tư" (tệp, vì ba tiến trình cùng đọc) */
    static boolean privateOn(Context c) { return Build.VERSION.SDK_INT >= 28 && new File(c.getFilesDir(), "web_private").exists(); }
    static void setPrivate(Context c, boolean on) {
        File f = new File(c.getFilesDir(), "web_private");
        if (on) App.write(f, "1\n"); else f.delete();
    }

    /** mở url trong trình duyệt của app (an toàn khi gọi từ tiến trình chính: không đụng android.webkit) */
    static void openUrl(Context c, String url) {
        Intent it = new Intent(ACTION_WEB).setClassName(c.getPackageName(), c.getPackageName() + (privateOn(c) ? ".PrivateWebActivity" : ".WebActivity"));
        if (url != null) it.putExtra(EXTRA_URL, url);
        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        c.startActivity(it);
    }

    /** tiến trình riêng tư còn sống không */
    static boolean privateAlive(Context c) {
        android.app.ActivityManager am = c.getSystemService(android.app.ActivityManager.class);
        java.util.List<android.app.ActivityManager.RunningAppProcessInfo> l = am == null ? null : am.getRunningAppProcesses();
        if (l != null) for (android.app.ActivityManager.RunningAppProcessInfo p : l) if ((c.getPackageName() + PRIV_SUFFIX).equals(p.processName)) return true;
        return false;
    }

    /** xoá dữ liệu còn sót của chế độ riêng tư (hệ thống dừng app giữa chừng thì lần mở sau dọn) */
    static boolean wipePrivate(Context c) {
        boolean clean = true;
        for (File root : new File[]{c.getDataDir(), c.getCacheDir()}) clean &= wipeDirs(root);
        c.deleteSharedPreferences(PRIV_PREFS);
        return clean;
    }

    /**
     * WebView còn sống thì vẫn ghi tệp giữa lúc đang xoá: liệt kê xong lại có tệp mới, thư mục không rỗng nên xoá trượt và dữ liệu riêng tư nằm lại.
     * Nên đổi tên cả thư mục trước (đường dẫn cũ biến mất ngay, không ghi thêm vào được), xoá, rồi làm lại vài lần tới khi sạch.
     */
    static boolean wipeDirs(File root) {
        for (int i = 0; i < 8; i++) {
            File[] l = root == null ? null : root.listFiles();
            boolean left = false;
            if (l != null) for (File f : l) {
                if (!isPrivateDir(f.getName())) continue;
                File g = f.getName().contains(DEL) ? f : new File(root, f.getName() + DEL + Long.toString(System.nanoTime(), 36));
                rm(g.equals(f) || !f.renameTo(g) ? f : g);
                left |= f.exists() || g.exists();
            }
            if (!left) return true;
            try { Thread.sleep(60); } catch (InterruptedException e) { return false; }
        }
        return false;
    }

    /** cửa sổ thường mở lên: đợi tiến trình riêng tư tắt hẳn rồi dọn nốt nếu còn sót */
    static void wipeLater(final Context c) {
        new Thread(() -> {
            for (int i = 0; i < 20 && privateAlive(c); i++) try { Thread.sleep(300); } catch (InterruptedException e) { return; }
            if (!privateAlive(c) && !privateOn(c)) wipePrivate(c);
        }, "rg-wipe").start();
    }

    static boolean isPrivateDir(String n) {
        String x = n.toLowerCase(java.util.Locale.ROOT);
        int d = x.indexOf(DEL);
        if (d > 0) x = x.substring(0, d);
        return x.equals("app_webview_" + PRIV_DIR) || x.equals("webview_" + PRIV_DIR);
    }

    /** xoá cây thư mục, không đi theo symlink */
    private static void rm(File f) {
        if (!java.nio.file.Files.isSymbolicLink(f.toPath())) {
            File[] l = f.listFiles();
            if (l != null) for (File x : l) rm(x);
        }
        f.delete();
    }

    static String processName(Context c) {
        if (Build.VERSION.SDK_INT >= 28) return android.app.Application.getProcessName();
        try (FileInputStream in = new FileInputStream("/proc/self/cmdline")) {
            byte[] b = new byte[256];
            int n = in.read(b), e = 0;
            while (e < n && b[e] != 0) e++;
            return new String(b, 0, Math.max(e, 0), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    static boolean inWebProcess(Context c) {
        String p = processName(c);
        return p != null && (p.equals(c.getPackageName() + PROC_SUFFIX) || p.equals(c.getPackageName() + PRIV_SUFFIX));
    }

    /** gọi ở tiến trình chính: mọi lần tạo WebView sau đó sẽ văng lỗi thay vì chạy mã web cạnh PIN/khoá */
    static boolean lockWebViewOut() {
        if (Build.VERSION.SDK_INT < 28) return false;
        try {
            android.webkit.WebView.disableWebView();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------- mã bí mật giữa hai tiến trình (cùng uid; app khác không đọc được thư mục riêng) ----------
    static String token(Context c) {
        File f = new File(c.getFilesDir(), "web_token");
        String t = App.read(f);
        if (t != null && t.trim().matches("[0-9a-f]{64}")) return t.trim();
        byte[] r = new byte[32];
        new SecureRandom().nextBytes(r);
        StringBuilder b = new StringBuilder();
        for (byte x : r) b.append(String.format("%02x", x & 0xff));
        File tmp = new File(c.getFilesDir(), "web_token." + android.os.Process.myPid());
        try (FileOutputStream o = new FileOutputStream(tmp)) {
            o.write(b.toString().getBytes(StandardCharsets.US_ASCII));
        } catch (Exception e) {
            return b.toString();
        }
        // tiến trình kia vừa tạo trước: giữ bản của nó
        try {
            java.nio.file.Files.createLink(f.toPath(), tmp.toPath());   // nguyên tử: thất bại nếu đã có
        } catch (Exception ignored) { }
        tmp.delete();
        t = App.read(f);
        return t != null && t.trim().matches("[0-9a-f]{64}") ? t.trim() : b.toString();
    }

    /** trình duyệt gửi việc cho app chính. kind: scan | av | install | type */
    static void send(Context c, String kind, String arg) {
        Intent it = new Intent(ACTION_CMD).setClassName(c.getPackageName(), c.getPackageName() + ".MainActivity");
        it.putExtra("kind", kind).putExtra("arg", arg).putExtra("tok", token(c));
        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        c.startActivity(it);
    }

    /** ở app chính (MainActivity.handleIntent). Trả true nếu là intent của trình duyệt (dù hợp lệ hay không). */
    static boolean handle(Activity a, Intent it, Files.Host host) {
        if (it == null || !ACTION_CMD.equals(it.getAction())) return false;
        String tok = it.getStringExtra("tok"), kind = it.getStringExtra("kind"), arg = it.getStringExtra("arg");
        if (tok == null || kind == null || arg == null
                || !MessageDigest.isEqual(tok.getBytes(StandardCharsets.US_ASCII), token(a).getBytes(StandardCharsets.US_ASCII))) {
            Tip.makeText(a, a.getString(R.string.web_cmd_rejected), Tip.LENGTH_LONG).show();
            return true;
        }
        switch (kind) {
            case "scan": {
                String p = WebPolicy.downloadPath(arg);
                if (p != null) host.runInTerm("rguard scan " + Fs.sq(p));
                break;
            }
            case "av": {
                String p = WebPolicy.downloadPath(arg);
                if (p != null) host.runInTerm("rguard av scan " + Fs.sq(p));
                break;
            }
            case "install": {
                String p = WebPolicy.downloadPath(arg);
                if (p != null && p.toLowerCase(java.util.Locale.ROOT).endsWith(".zip"))
                    host.runInTerm(Files.installCmd(p, a.getString(R.string.fm_install_ask), a.getString(R.string.fm_install_fail)));
                break;
            }
            case "type": {
                String t = WebPolicy.forTerminal(arg);   // làm sạch lần nữa ở phía nhận
                if (!t.isEmpty()) host.typeInTerm(t);
                break;
            }
            default: break;
        }
        return true;
    }

    // ---------- phiên bản WebView (hệ thống; cập nhật qua Play: "Android System WebView") ----------
    private static final String[] PROVIDERS = {"com.google.android.webview", "com.android.webview", "com.android.chrome",
            "com.google.android.webview.beta", "com.huawei.webview", "com.google.android.trichromelibrary"};

    /** trình duyệt ghi lại gói WebView đang dùng (chỉ tiến trình :web được gọi android.webkit) */
    static void recordWebView(Context c) {
        try {
            android.content.pm.PackageInfo p = android.webkit.WebView.getCurrentWebViewPackage();
            if (p != null) App.write(new File(c.getFilesDir(), "webview.txt"), p.packageName + " " + p.versionName + "\n");
        } catch (Throwable ignored) { }
    }

    /** "gói phiên_bản" của WebView, hoặc null. An toàn ở tiến trình chính (chỉ PackageManager / tệp) */
    static String webViewVersion(Context c) {
        String s = App.read(new File(c.getFilesDir(), "webview.txt"));
        if (s != null && s.trim().matches("[A-Za-z0-9._]{1,100} [A-Za-z0-9._ -]{1,60}")) return s.trim();
        for (String p : PROVIDERS) {
            try {
                android.content.pm.PackageInfo i = c.getPackageManager().getPackageInfo(p, 0);
                if (i != null && i.applicationInfo != null && i.applicationInfo.enabled) return p + " " + i.versionName;
            } catch (Exception ignored) { }
        }
        return null;
    }

    /** số phiên bản chính (vd 131) hoặc 0 */
    static int webViewMajor(String v) {
        if (v == null) return 0;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(" ([0-9]{1,4})\\.").matcher(v);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    /** dưới mức này: nhiều trang mới hiển thị sai, thiếu vá bảo mật -> nhắc cập nhật */
    static final int WEBVIEW_MIN = 120;
}
