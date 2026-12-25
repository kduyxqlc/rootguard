package io.github.kduyxqlc.rootguard;

import android.os.Handler;
import android.os.Looper;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Dung lượng thư mục cho tab Tệp, tính dần ở nền (máy yếu không bị giật):
 *  - một luồng riêng, mỗi lần một thư mục (du -skx có giới hạn giây), nghỉ giữa hai việc;
 *  - chỉ xếp hàng thư mục đang hiện trên màn hình, đổi thư mục là huỷ hàng đợi (cancel);
 *  - nhớ kết quả theo đường dẫn + chế độ (root/thường) trong TTL, tối đa MAX_CACHE mục.
 * Giá trị: >= 0 byte; TIMEOUT = quá giờ; SKIP = không tính (/, /proc, /sys, /dev…).
 */
final class DirSizes {
    interface Cb { void changed(); }

    static final long TIMEOUT = -1, SKIP = -2;
    static final int MAX_CACHE = 2000, MAX_QUEUE = 64;
    static final long TTL_MS = 10 * 60 * 1000;
    static int SECS = 3;            // giới hạn mỗi thư mục
    static long PAUSE_MS = 60;      // nghỉ giữa hai thư mục

    private static final class Hit { long size, at; }

    private final LinkedHashMap<String, Hit> cache = new LinkedHashMap<String, Hit>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Hit> e) { return size() > MAX_CACHE; }
    };
    private final ArrayDeque<String> queue = new ArrayDeque<>();
    private final HashSet<String> queued = new HashSet<>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Cb cb;
    private Thread worker;
    private volatile boolean stopped;
    private boolean notifyPosted;

    DirSizes(Cb cb) { this.cb = cb; }

    static String key(String path, boolean root) { return (root ? "R" : "N") + path; }

    /** không tính: gốc và hệ thống tệp ảo (rất lớn hoặc vô nghĩa) */
    static boolean skip(String p) {
        return p.equals("/") || p.equals("/proc") || p.startsWith("/proc/") || p.equals("/sys") || p.startsWith("/sys/")
                || p.equals("/dev") || p.startsWith("/dev/") || p.equals("/apex") || p.equals("/storage") || p.equals("/mnt")
                || p.equals("/data") || p.equals("/system") || p.equals("/vendor");
    }

    /** kết quả đã có (null = chưa có, đã xếp hàng) */
    synchronized Long get(String path, boolean root) {
        if (skip(path)) return SKIP;
        String k = key(path, root);
        Hit h = cache.get(k);
        if (h != null && System.currentTimeMillis() - h.at < TTL_MS) return h.size;
        if (!queued.contains(k) && queue.size() < MAX_QUEUE) {
            queue.addLast(k);
            queued.add(k);
            ensureWorker();
        }
        return null;
    }

    /** đặt sẵn (test, hoặc sau khi xoá/chép xong muốn tính lại thì gọi forget) */
    synchronized void put(String path, boolean root, long size) {
        Hit h = new Hit();
        h.size = size;
        h.at = System.currentTimeMillis();
        cache.put(key(path, root), h);
    }

    synchronized void forget(String dir) {
        cache.keySet().removeIf(k -> k.substring(1).equals(dir) || k.substring(1).startsWith(dir + "/")
                || dir.startsWith(k.substring(1) + "/"));   // cả thư mục cha (dung lượng đổi theo)
    }

    /** đổi thư mục / tắt tính năng: bỏ việc đang chờ (việc đang chạy làm xong vẫn được nhớ) */
    synchronized void cancel() {
        queue.clear();
        queued.clear();
    }

    synchronized int pending() { return queue.size(); }

    void stop() {
        stopped = true;
        cancel();
        Thread w = worker;
        if (w != null) w.interrupt();
    }

    private synchronized void ensureWorker() {
        if (stopped || (worker != null && worker.isAlive())) return;
        worker = new Thread(this::loop, "rg-dirsize");
        worker.setDaemon(true);
        worker.setPriority(Thread.MIN_PRIORITY);
        worker.start();
    }

    private void loop() {
        while (!stopped) {
            String k;
            synchronized (this) {
                k = queue.pollFirst();
                if (k == null) { worker = null; return; }
            }
            boolean root = k.charAt(0) == 'R';
            String p = k.substring(1);
            long size = measure(p, root);
            synchronized (this) {
                queued.remove(k);
                Hit h = new Hit();
                h.size = size;
                h.at = System.currentTimeMillis();
                cache.put(k, h);
            }
            postChanged();
            try { Thread.sleep(PAUSE_MS); } catch (InterruptedException e) { return; }
        }
    }

    static long measure(String p, boolean root) {
        Fs.Result r = Fs.run(root, null, 4096, "dus", p, String.valueOf(SECS));
        return parse(r.out);
    }

    /** đầu ra op dus: số KB, hoặc TO (quá giờ), hoặc rỗng (không đọc được) */
    static long parse(String out) {
        String s = out == null ? "" : out.trim();
        if (s.equals("TO")) return TIMEOUT;
        try { return Long.parseLong(s) * 1024; } catch (Exception e) { return TIMEOUT; }
    }

    /** gom nhiều kết quả thành một lần vẽ lại (đỡ giật khi cuộn) */
    private void postChanged() {
        synchronized (this) {
            if (notifyPosted) return;
            notifyPosted = true;
        }
        ui.postDelayed(() -> {
            synchronized (DirSizes.this) { notifyPosted = false; }
            if (!stopped) cb.changed();
        }, 200);
    }
}
