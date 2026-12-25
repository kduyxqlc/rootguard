package io.github.kduyxqlc.rootguard;

import android.app.Application;
import android.content.Context;
import android.os.Process;
import android.os.SystemClock;
import java.io.File;

/**
 * Ghi lại cho báo lỗi: thời gian app khởi động (files/startup.txt) và lần văng gần nhất (files/crash.txt).
 * Chỉ ghi trong thư mục riêng của app; không gửi đi đâu (chỉ UpdCheck dùng mạng, để hỏi số phiên bản).
 */
public class App extends Application {
    static long appCreateAt;   // uptime ms lúc Application.onCreate
    private static boolean startupDone;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Lang.wrap(base));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        appCreateAt = SystemClock.uptimeMillis();
        installCrashHandler(this);
        Sessions.I.init(this);
        // app giữ PIN/khoá TOTP: không bao giờ được chạy trang web trong app (kể cả thư viện nào đó lỡ gọi)
        if (android.os.Build.VERSION.SDK_INT >= 28) try { android.webkit.WebView.disableWebView(); } catch (Throwable ignored) { }
        new Thread(() -> OldWeb.clean(this), "rg-wipe").start();
    }

    static void installCrashHandler(Context ctx) { CrashLog.install(ctx); }

    // ---------- hai màn hình của app: MainActivity (phòng thủ, chặn chụp màn hình) và ToolsActivity (công cụ) ----------
    private static boolean inner;      // đang chuyển giữa hai màn hình: lượt onPause này không phải là rời app
    private static int live;           // số màn hình đang hiện
    static Class<?> last;              // màn hình dùng gần nhất: bấm biểu tượng app thì về đúng chỗ đang làm
    static final String MO = "mo";     // mục cần mở (tên trong CongCu)

    /** sang màn hình kia, giữ nguyên trạng thái cả hai (không tạo bản mới, không đóng bản cũ) */
    static void go(android.app.Activity a, Class<?> to, String muc) {
        android.content.Intent i = new android.content.Intent(a, to);
        go(a, muc == null ? i : i.putExtra(MO, muc));
    }
    static void go(android.app.Activity a, android.content.Intent i) {
        inner = true;
        try { a.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)); } catch (RuntimeException e) { inner = false; }   // URI lạ của app khác
    }
    static void started() { live++; Sessions.I.visible = true; }
    static void stopped(Context c) { live = Math.max(0, live - 1); Sessions.I.visible = live > 0; if (live == 0) KeepService.sync(c); }
    static void resumed(android.app.Activity a) {
        inner = false;
        last = a.getClass();
        Sessions.I.away = false;
        Sessions.I.lockIfExpired();
        KeepService.leave(a);
    }
    /** gọi khi màn hình còn hiện: Android 12+ không cho mở dịch vụ từ nền */
    static void paused(Context c) { if (inner) return; Sessions.I.away = true; KeepService.enter(c); }

    /** Gọi khi khung hình đầu của MainActivity sắp vẽ. Giữ 5 lần gần nhất. */
    static void recordStartup(Context c, long activityCreateAt) {
        if (startupDone) return;
        startupDone = true;
        long now = SystemClock.uptimeMillis();
        long proc = now - Process.getStartUptimeMillis();
        String line = "proc_ms=" + proc + " create_ms=" + (now - activityCreateAt)
                + (appCreateAt > 0 ? " app_ms=" + (now - appCreateAt) : "");
        File f = new File(c.getFilesDir(), "startup.txt");
        String old = read(f);
        StringBuilder b = new StringBuilder();
        if (old != null) {
            String[] ls = old.split("\n");
            for (int i = Math.max(0, ls.length - 4); i < ls.length; i++) if (!ls[i].isEmpty()) b.append(ls[i]).append('\n');
        }
        b.append(line).append('\n');
        write(f, b.toString());
    }

    /** dòng khởi động gần nhất (chỉ số) */
    static String lastStartup(Context c) {
        String s = read(new File(c.getFilesDir(), "startup.txt"));
        if (s == null) return null;
        String[] ls = s.trim().split("\n");
        return ls.length == 0 ? null : ls[ls.length - 1].trim();
    }

    /**
     * Vì sao tiến trình app từng bị dừng (Android 11+ tự ghi). Bị giết thẳng (SIGKILL, thiếu bộ nhớ, ANR) không qua bộ bắt lỗi ở trên nên
     * crash.txt trống: chỗ này nói được. Bỏ các lần thoát bình thường.
     */
    static String exits(Context c) {
        if (android.os.Build.VERSION.SDK_INT < 30) return "";
        try {
            StringBuilder b = new StringBuilder();
            int n = 0;
            for (android.app.ApplicationExitInfo x : c.getSystemService(android.app.ActivityManager.class).getHistoricalProcessExitReasons(null, 0, 20)) {
                String w = exitWhy(x.getReason());
                if (w == null || x.getImportance() > android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_PERCEPTIBLE) continue;   // chạy nền bị dọn: bình thường
                String d = x.getDescription(), p = x.getProcessName();
                b.append("  ").append(new java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.US).format(new java.util.Date(x.getTimestamp())))
                        .append(' ').append(p == null ? "?" : p.substring(p.lastIndexOf('.') + 1)).append(' ').append(w).append(" status=").append(x.getStatus())
                        .append(d == null ? "" : " " + d.replaceAll("[\\p{Cntrl}]", " ").substring(0, Math.min(80, d.length()))).append('\n');
                if (++n >= 5) break;
            }
            return n == 0 ? "" : "bị dừng khi đang mở:\n" + b;
        } catch (Throwable e) {
            return "";
        }
    }

    static String exitWhy(int r) {
        switch (r) {
            case 2: return "SIGNAL";
            case 3: return "LOW_MEMORY";
            case 4: return "CRASH";
            case 5: return "CRASH_NATIVE";
            case 6: return "ANR";
            case 7: return "INIT_FAIL";
            case 9: return "EXCESSIVE";
            default: return null;
        }
    }

    static String crash(Context c) { return read(new File(c.getFilesDir(), "crash.txt")); }

    static String read(File f) { return CrashLog.read(f); }
    static void write(File f, String s) { CrashLog.write(f, s); }
}
