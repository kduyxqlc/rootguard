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

    /** mở url trong trình duyệt của app (an toàn khi gọi từ tiến trình chính: không đụng android.webkit) */
    static void openUrl(Context c, String url) {
        Intent it = new Intent(ACTION_WEB).setClassName(c.getPackageName(), c.getPackageName() + ".WebActivity");
        if (url != null) it.putExtra(EXTRA_URL, url);
        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        c.startActivity(it);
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
        return p != null && p.equals(c.getPackageName() + PROC_SUFFIX);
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
            android.widget.Toast.makeText(a, a.getString(R.string.web_cmd_rejected), android.widget.Toast.LENGTH_LONG).show();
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
