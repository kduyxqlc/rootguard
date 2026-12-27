package io.github.kduyxqlc.rootguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Nhận thông báo từ rguard (am broadcast bằng root) và hiện dưới tên app Root Guard. */
public class NoteReceiver extends BroadcastReceiver {
    static final String CH = "rg_alert";

    static void ensureChannel(Context c0) {
        if (Build.VERSION.SDK_INT >= 26) {
            Context c = Lang.wrap(c0);
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm.getNotificationChannel(CH) == null) {
                NotificationChannel ch = new NotificationChannel(CH, c.getString(R.string.ch_name), NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription(c.getString(R.string.ch_desc));
                nm.createNotificationChannel(ch);
            } else {
                // đổi ngôn ngữ: chỉ đổi tên/mô tả kênh (giữ mức quan trọng người dùng đã chọn)
                NotificationChannel ch = nm.getNotificationChannel(CH);
                if (!c.getString(R.string.ch_name).contentEquals(ch.getName())) {
                    ch.setName(c.getString(R.string.ch_name));
                    ch.setDescription(c.getString(R.string.ch_desc));
                    nm.createNotificationChannel(ch);
                }
            }
        }
    }

    @Override
    public void onReceive(Context c, Intent i) {
        String t = i.getStringExtra("t");
        String m = i.getStringExtra("m");
        if (t == null || t.isEmpty()) t = "Root Guard";
        if (m == null) m = "";
        if (t.length() > 120) t = t.substring(0, 120);
        if (m.length() > 2000) m = m.substring(0, 2000);
        ensureChannel(c);
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        PendingIntent pi = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat).setContentTitle(t).setContentText(m)
                .setStyle(new Notification.BigTextStyle().bigText(m)).setContentIntent(pi).setAutoCancel(true);
        // n = câu trả lời ngắn (vd vừa gõ lệnh cho RootGuardK trong SukiSU): đè lên câu trước và tự biến mất, không chất đống
        int n = i.getIntExtra("n", 0);
        if (n > 0 && Build.VERSION.SDK_INT >= 26) b.setTimeoutAfter(20000);
        c.getSystemService(NotificationManager.class).notify(n > 0 ? n : (int) (System.currentTimeMillis() & 0x7fffffff), b.build());
    }
}
