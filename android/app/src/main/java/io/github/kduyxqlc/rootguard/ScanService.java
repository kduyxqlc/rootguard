package io.github.kduyxqlc.rootguard;

import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;

import java.util.ArrayDeque;
import java.util.Map;

/**
 * Ở tiến trình chính: trình duyệt nhờ quét tệp vừa tải (trình duyệt không bao giờ tự gọi root). Không export: chỉ app này nối được.
 * Chỉ nhận đường tệp nằm dưới Download của bộ nhớ trong, chỉ chạy hai lệnh quét, mỗi lúc một tệp, chỉ khi cổng root đang mở.
 * Sống theo kết nối của trình duyệt: đóng trình duyệt là dịch vụ tắt, không chạy nền.
 */
public class ScanService extends Service {
    static final int SCAN = 1, STATE = 2;
    /** trạng thái gửi về: đang chờ, đang quét, xong, cổng đóng, lỗi */
    static final int WAIT = 0, RUN = 1, DONE = 2, CLOSED = 3, ERROR = 4;

    private static final class Req { long id; String path; Messenger to; int level = -1; String why = ""; final ArrayDeque<String> cmds = new ArrayDeque<>(); long t0; }

    private final Handler h = new Handler(Looper.getMainLooper(), this::onMsg);
    private final Messenger me = new Messenger(h);
    private final ArrayDeque<Req> queue = new ArrayDeque<>();
    private Req now;
    private Job job;
    private boolean dead;

    @Override public IBinder onBind(Intent i) { return me.getBinder(); }
    @Override public void onDestroy() { dead = true; h.removeCallbacksAndMessages(null); super.onDestroy(); }

    private boolean onMsg(Message m) {
        if (m.what != SCAN || m.replyTo == null) return true;
        Bundle b = m.getData();
        Req r = new Req();
        r.id = b.getLong("id");
        r.path = WebPolicy.downloadPath(b.getString("path"));
        r.to = m.replyTo;
        r.t0 = System.currentTimeMillis();
        if (r.path == null || queue.size() >= 20) { reply(r, ERROR, -1); return true; }
        queue.add(r);
        reply(r, WAIT, -1);
        if (now == null) next();
        return true;
    }

    /** lệnh quét hợp với loại tệp; av = máy đã có bộ quét virus (chưa có thì không tự tải) */
    static ArrayDeque<String> commands(String path, boolean av) {
        ArrayDeque<String> l = new ArrayDeque<>();
        String p = path.toLowerCase(java.util.Locale.ROOT);
        if (p.endsWith(".zip") || p.endsWith(".sh")) l.add("rguard scan " + Fs.sq(path));
        if (av) l.add("rguard av scan " + Fs.sq(path));
        return l;
    }

    private void next() {
        now = queue.poll();
        job = null;
        if (now == null) return;
        final Req r = now;
        final Map<String, String> g = RgFiles.kv(this, "gate.txt");
        String avs = RgFiles.read(this, "av.txt");
        r.cmds.addAll(commands(r.path, avs != null && avs.startsWith("av-v")));
        final boolean ready = MainActivity.jobReady(g.get("rg"));
        // hỏi quyền root ở luồng riêng: không làm đứng giao diện
        new Thread(() -> {
            String st = g.getOrDefault("state", "");
            final boolean root = ready && !"closed".equals(st) && Gate.hasRoot();
            h.post(() -> {
                if (dead || now != r) return;
                if (!root) finish(r, CLOSED);
                else if (r.cmds.isEmpty()) finish(r, ERROR);
                else tick();
            });
        }, "rg-scan-gate").start();
    }

    private void tick() {
        final Req r = now;
        if (dead || r == null) return;
        if (job == null) {
            // việc người dùng đang chạy được ưu tiên: chờ tối đa 10 phút
            if (JobRunner.busy()) {
                if (System.currentTimeMillis() - r.t0 > 600_000) { finish(r, ERROR); return; }
                h.postDelayed(this::tick, 1000);
                return;
            }
            JobRunner.start(r.cmds.poll());
            job = JobRunner.job;
        }
        if (job.running()) { reply(r, RUN, job.percent()); h.postDelayed(this::tick, 500); return; }
        if (job.state == Job.State.NOROOT) { finish(r, CLOSED); return; }
        int lv = job.state == Job.State.OK ? job.scanLevel() : -1;
        if (lv < 0) { finish(r, ERROR); return; }   // một bước hỏng thì không được báo "sạch"
        if (lv > 0 && lv >= r.level) r.why = job.scanWhy();
        r.level = Math.max(r.level, lv);
        job = null;
        if (r.cmds.isEmpty()) finish(r, DONE); else tick();
    }

    private void finish(Req r, int st) { reply(r, st, -1); next(); }

    private void reply(Req r, int st, int pct) {
        Bundle b = new Bundle();
        b.putLong("id", r.id);
        b.putInt("st", st);
        b.putInt("pct", pct);
        b.putInt("level", r.level);
        b.putString("why", r.why);
        Message m = Message.obtain(null, STATE);
        m.setData(b);
        try { r.to.send(m); } catch (RemoteException ignored) { }
    }
}
