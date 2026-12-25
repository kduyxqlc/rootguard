package io.github.kduyxqlc.rootguard;

import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Chạy Job bằng root ở luồng riêng (su -c rguard job …). Một việc mỗi lúc; sống theo tiến trình app nên xoay màn hình, đổi ngôn ngữ
 * không mất tiến độ. Mọi thay đổi của Job diễn ra ở luồng giao diện.
 */
final class JobRunner {
    interface Ui { void jobChanged(boolean ended); }

    private static final Handler H = new Handler(Looper.getMainLooper());
    static Job job;
    private static Ui ui;
    private static boolean posted;

    private JobRunner() {}

    static void attach(Ui u) { ui = u; }
    static void detach(Ui u) { if (ui == u) ui = null; }
    static boolean busy() { return job != null && job.running(); }

    static void start(String cmd) {
        final Job j = new Job(cmd, System.currentTimeMillis());
        job = j;
        tell(false);
        new Thread(() -> pump(j, "job " + cmd.substring("rguard ".length())), "rg-job").start();
    }

    /** nối lại việc đang chạy (app bị đóng giữa chừng rồi mở lại) */
    static void reattach(String cmd) { reattach(cmd, false); }

    /** fromTerm: việc do rguard gõ trong terminal khởi chạy; trang chỉ đọc cùng tệp đầu ra, không chạy thêm bản nào */
    static void reattach(String cmd, boolean fromTerm) {
        final Job j = new Job(cmd, System.currentTimeMillis());
        j.inTerm = fromTerm;
        job = j;
        tell(false);
        new Thread(() -> pump(j, "job attach"), "rg-job").start();
    }

    private static void pump(Job j, String args) {
        try {
            Process p = new ProcessBuilder("/system/bin/env", "-i", "PATH=/system/bin", "/system/bin/su", "-c",
                    Gate.CLEAN + " " + Gate.RG + " " + args).redirectErrorStream(true).start();
            p.getOutputStream().close();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String l;
                while ((l = r.readLine()) != null) {
                    final String x = l.length() > 600 ? l.substring(0, 600) : l;
                    H.post(() -> { j.feed(x); later(); });
                    if (x.matches("@E [0-9]{1,3}")) break;
                }
            }
        } catch (Exception ignored) {   // không có su: xử như cổng đóng
        }
        H.post(() -> { j.end(System.currentTimeMillis()); if (job == j) tell(true); });
    }

    /** gom nhiều dòng thành một lần vẽ (tối đa ~5 lần/giây) */
    private static void later() {
        if (posted) return;
        posted = true;
        H.postDelayed(() -> { posted = false; if (busy()) tell(false); }, 200);
    }

    private static void tell(boolean ended) { if (ui != null) ui.jobChanged(ended); Sessions.I.mirror(); }

    static void stop() {
        final Job j = job;
        if (j == null || !j.running() || j.stopping) return;
        j.stopping = true;
        tell(false);
        new Thread(() -> Gate.runRoot(Gate.CLEAN + " " + Gate.RG + " job stop", 1024), "rg-job-stop").start();
    }

    static void clear() { if (!busy()) { job = null; tell(false); } }
}
