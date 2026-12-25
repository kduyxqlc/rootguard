package io.github.kduyxqlc.rootguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/**
 * Giữ app sống khi đang có lệnh chạy mà bạn rời app (Android hay tắt app ở nền). Hết việc thì tự tắt: lúc rảnh không có gì chạy nền.
 * Tuỳ chọn "luôn giữ phiên" thì giữ tới khi đóng hết phiên. Có việc chạy mới giữ CPU thức.
 */
public class KeepService extends Service {
    private static final String WORK = "work", ALERT = "alert";
    private static final int ID = 1;
    private static KeepService me;
    private PowerManager.WakeLock wl;

    static boolean always(Context c) { return c.getSharedPreferences(ThemeSpec.PREFS, 0).getBoolean("term_keep", false); }
    private static boolean want(Context c) { Sessions s = Sessions.I; return s.away && (Giat.dang || s.anyBusy() || always(c) && !s.all.isEmpty()); }

    /** gọi lúc màn hình sắp rời đi (còn được phép mở dịch vụ) */
    static void enter(Context c) {
        if (!want(c)) return;
        try {
            Intent i = new Intent(c, KeepService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception ignored) { }
    }
    /** quay lại app. Dịch vụ vừa được gọi mà chưa kịp chạy thì KHÔNG stopService (Android coi là lỗi và đóng app): onStartCommand tự thấy hết việc rồi nghỉ */
    static void leave(Context c) { if (me != null) me.stopSelf(); nm(c).cancel(3); }
    /** đã xem kết quả đo giật */
    static void daXem(Context c) { nm(c).cancel(4); }
    /** phiên đổi trạng thái lúc app ở nền */
    static void sync(Context c) {
        if (me == null) return;
        if (!want(c)) { me.stopSelf(); return; }
        me.hold(Sessions.I.anyBusy());
        nm(c).notify(ID, me.note());
    }

    private static NotificationManager nm(Context c) {
        NotificationManager n = c.getSystemService(NotificationManager.class);
        if (n.getNotificationChannel(WORK) == null) {
            NotificationChannel w = new NotificationChannel(WORK, c.getString(R.string.t_ch_work), NotificationManager.IMPORTANCE_LOW);
            w.setShowBadge(false);
            n.createNotificationChannel(w);
            n.createNotificationChannel(new NotificationChannel(ALERT, c.getString(R.string.t_ch_alert), NotificationManager.IMPORTANCE_DEFAULT));
        }
        return n;
    }

    private static PendingIntent tap(Context c, int sess, boolean extend) {
        Intent i = new Intent(c, ToolsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                .setAction("open." + sess + "." + extend).putExtra("sess", sess).putExtra("extend", extend);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification note() {
        StringBuilder b = new StringBuilder();
        for (Sess s : Sessions.I.all) if (s.busy) b.append(b.length() == 0 ? "" : ", ").append(getString(R.string.t_sess, s.name));
        boolean busy = b.length() > 0;
        return new Notification.Builder(this, WORK).setSmallIcon(R.drawable.ic_stat).setOngoing(true).setShowWhen(false)
                .setContentTitle(getString(!busy && Giat.dang ? R.string.g_dang : busy ? R.string.t_working : R.string.t_keeping))
                .setContentText(!busy && Giat.dang ? null : busy ? b : getString(R.string.t_keeping_n, Sessions.I.all.size()))
                .setContentIntent(tap(this, 0, false)).build();
    }

    static void done(Context c, Sess s, long ms) {
        String t = c.getString(s.code < 0 ? R.string.t_done : s.code == 0 ? R.string.t_done_ok : R.string.t_done_err, c.getString(R.string.t_sess, s.name), s.code);
        nm(c).notify(100 + s.id, new Notification.Builder(c, ALERT).setSmallIcon(R.drawable.ic_stat).setAutoCancel(true)
                .setContentTitle(t).setContentText(c.getString(R.string.t_took, span(ms))).setContentIntent(tap(c, s.id, false)).build());
    }
    static void bao(Context c, String t, String s) {
        nm(c).notify(4, new Notification.Builder(c, ALERT).setSmallIcon(R.drawable.ic_stat).setAutoCancel(true)
                .setContentTitle(t).setContentText(s).setContentIntent(tap(c, 0, false)).build());
    }
    static void closing(Context c) {
        nm(c).notify(3, new Notification.Builder(c, ALERT).setSmallIcon(R.drawable.ic_stat).setAutoCancel(true)
                .setContentTitle(c.getString(R.string.t_closing)).setContentText(c.getString(R.string.t_closing_sub))
                .setContentIntent(tap(c, 0, true)).build());
    }

    static String span(long ms) {
        long s = Math.max(0, ms / 1000);
        return s < 60 ? s + "s" : s < 3600 ? s / 60 + "m " + s % 60 + "s" : s / 3600 + "h " + s % 3600 / 60 + "m";
    }

    private void hold(boolean on) {
        if (on && wl == null) {
            wl = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rootguard:work");
            wl.setReferenceCounted(false);
            wl.acquire(6 * 3600 * 1000L);
        } else if (!on && wl != null) { if (wl.isHeld()) wl.release(); wl = null; }
    }

    @Override protected void attachBaseContext(Context b) { super.attachBaseContext(Lang.wrap(b)); }
    @Override public int onStartCommand(Intent i, int f, int id) {
        me = this;
        nm(this);
        startForeground(ID, note());
        if (!want(this)) stopSelf(); else hold(Sessions.I.anyBusy());
        return START_NOT_STICKY;
    }
    @Override public void onDestroy() { me = null; hold(false); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
