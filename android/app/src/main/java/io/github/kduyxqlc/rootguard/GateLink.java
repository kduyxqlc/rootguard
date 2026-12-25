package io.github.kduyxqlc.rootguard;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;
import java.util.Map;

/**
 * Bỏ ở bản sau: chỉ còn để app Root Guard Tools 0.5.0 (đã gộp vào đây) chưa gỡ vẫn chạy được.
 * Root Guard Tools hỏi cổng root đang mở không, còn bao lâu. Chỉ trả lời app ký cùng chìa khoá; chỉ đọc, không có PIN hay bí mật nào ở đây.
 */
public final class GateLink extends ContentProvider {
    private static final String PREFS = "rg_gate";

    /** app vừa tự mở / đóng cổng: mới hơn gate.txt */
    static void save(Context c, String state, long until) {
        c.getSharedPreferences(PREFS, 0).edit().putString("s", state).putLong("until", until).putLong("at", System.currentTimeMillis()).apply();
    }

    static boolean sameKey(Context c, int uid) {
        return uid == Process.myUid() || c.getPackageManager().checkSignatures(uid, Process.myUid()) == PackageManager.SIGNATURE_MATCH;
    }

    /** {trạng thái: open|closed|off|"" , mở tới (ms, 0 = không rõ)}: lấy bên nào mới hơn giữa gate.txt và lần app tự đổi */
    static Object[] pick(Map<String, String> g, String st, long until, long at, long now) {
        long t = num(g.get("time")) * 1000, left = num(g.get("left")) * 1000;
        String s = g.getOrDefault("state", "");
        long u = "open".equals(s) && left > 0 ? t + left : 0;
        if (st != null && at > t) { s = "off".equals(s) ? s : st; u = "open".equals(st) ? until : 0; }
        if ("open".equals(s) && u > 0 && now >= u) { s = "closed"; u = 0; }
        return new Object[]{s, u};
    }
    /** trạng thái cổng lúc này theo gate.txt và lần app tự mở / đóng gần nhất */
    static Object[] now(Context c, Map<String, String> g) {
        android.content.SharedPreferences p = c.getSharedPreferences(PREFS, 0);
        String st = p.getString("s", null);
        long at = p.getLong("at", 0), now = System.currentTimeMillis();
        if ("open".equals(st) && at < now - android.os.SystemClock.elapsedRealtime()) st = "closed";   // mở từ trước khi khởi động lại máy: cổng đã đóng
        return pick(g, st, p.getLong("until", 0), at, now);
    }
    private static long num(String s) { try { return Long.parseLong(s == null ? "0" : s.trim()); } catch (Exception e) { return 0; } }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        Context c = getContext();
        if (c == null || !"gate".equals(method)) return null;
        if (!sameKey(c, Binder.getCallingUid())) throw new SecurityException("khác chữ ký");
        long id = Binder.clearCallingIdentity();
        try {
            Map<String, String> g = RgFiles.kv(c, "gate.txt");
            Object[] r = now(c, g);
            Bundle b = new Bundle();
            b.putString("state", (String) r[0]);
            b.putLong("until", (Long) r[1]);
            b.putString("rg", g.get("rg"));
            return b;
        } finally { Binder.restoreCallingIdentity(id); }
    }

    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
