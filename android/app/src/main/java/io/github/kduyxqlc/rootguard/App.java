package io.github.kduyxqlc.rootguard;

import android.app.Application;
import android.content.Context;
import android.os.Process;
import android.os.SystemClock;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;

/**
 * Ghi lại cho báo lỗi: thời gian app khởi động (files/startup.txt) và lần văng gần nhất (files/crash.txt).
 * Chỉ ghi trong thư mục riêng của app; không gửi đi đâu (chỉ trình duyệt ở tiến trình :web dùng mạng).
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
        // tiến trình chính giữ PIN/khoá TOTP: cấm WebView ở đây (trình duyệt chỉ chạy ở tiến trình :web)
        if (!WebBridge.inWebProcess(this)) {
            WebBridge.lockWebViewOut();
            new Thread(() -> { if (!WebBridge.privateAlive(this)) WebBridge.wipePrivate(this); }, "rg-wipe").start();
        }
    }

    static void installCrashHandler(Context ctx) {
        final Context c = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        if (prev instanceof Handler) return;
        Thread.setDefaultUncaughtExceptionHandler(new Handler(c, prev));
    }

    private static final class Handler implements Thread.UncaughtExceptionHandler {
        final Context c; final Thread.UncaughtExceptionHandler prev;
        Handler(Context c, Thread.UncaughtExceptionHandler prev) { this.c = c; this.prev = prev; }
        @Override public void uncaughtException(Thread t, Throwable e) {
            try {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                String[] ls = sw.toString().split("\n");
                StringBuilder b = new StringBuilder();
                b.append("time=").append(System.currentTimeMillis() / 1000).append(" app=").append(BuildConfigInfo.version(c))
                        .append(" thread=").append(t.getName().replaceAll("[^A-Za-z0-9_-]", "")).append('\n');
                for (int i = 0; i < ls.length && i < 14; i++) b.append(ls[i].length() > 200 ? ls[i].substring(0, 200) : ls[i]).append('\n');
                write(new File(c.getFilesDir(), "crash.txt"), b.toString());
            } catch (Throwable ignored) { }
            if (prev != null) prev.uncaughtException(t, e);
            else { Process.killProcess(Process.myPid()); System.exit(10); }
        }
    }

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

    static String crash(Context c) { return read(new File(c.getFilesDir(), "crash.txt")); }

    static String read(File f) {
        if (!f.isFile() || f.length() > 64 * 1024) return null;
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int n = 0, r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
            return new String(b, 0, n, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    static void write(File f, String s) {
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) {
            o.write(s.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            return;
        }
        if (!tmp.renameTo(f)) tmp.delete();
    }
}
