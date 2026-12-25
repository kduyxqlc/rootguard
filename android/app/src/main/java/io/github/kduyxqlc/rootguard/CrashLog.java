package io.github.kduyxqlc.rootguard;

import android.content.Context;
import android.os.Process;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;

/** Ghi lần văng gần nhất vào files/crash.txt trong thư mục riêng của app (cả hai app). Không gửi đi đâu; Test toàn bộ đọc để ghi vào log. */
final class CrashLog {
    private CrashLog() {}

    static void install(Context ctx) {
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
