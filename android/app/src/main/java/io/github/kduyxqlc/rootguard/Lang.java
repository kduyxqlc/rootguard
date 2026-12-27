package io.github.kduyxqlc.rootguard;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import java.util.Locale;
import java.util.Map;

/**
 * Ngôn ngữ của app (giống rguard): "vi" / "en" / "auto". auto: máy đặt tiếng Việt -> vi, còn lại -> en.
 * Tiếng Việt là chuỗi gốc (res/values), tiếng Anh ở res/values-en; locale luôn đặt tường minh khi bọc context,
 * nên máy tiếng Pháp... (auto) vẫn ra English chứ không rơi về res/values.
 * Đồng bộ với module: app đổi -> chạy "rguard lang X" bằng root (nếu cổng đang mở); đổi trong terminal ->
 * gate.txt có langset=X khác lần cuối thấy -> app theo.
 */
final class Lang {
    private Lang() {}

    static final String PREFS = "rg", KEY = "lang", KEY_SEEN = "lang_module_seen", KEY_AT = "lang_at";

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** lựa chọn: vi | en | auto */
    static String choice(Context c) {
        String v = prefs(c).getString(KEY, "auto");
        return "vi".equals(v) || "en".equals(v) ? v : "auto";
    }

    static String deviceLang() {
        Configuration sc = Resources.getSystem().getConfiguration();
        Locale l = sc.getLocales().isEmpty() ? Locale.getDefault() : sc.getLocales().get(0);
        return pick(l != null ? l.getLanguage() : null);
    }

    /** quy tắc chung với rguard: "vi*" -> vi, còn lại -> en */
    static String pick(String locale) {
        return locale != null && locale.toLowerCase(Locale.ROOT).startsWith("vi") ? "vi" : "en";
    }

    /** ngôn ngữ đang dùng: vi | en */
    static String current(Context c) {
        String ch = choice(c);
        return "auto".equals(ch) ? deviceLang() : ch;
    }

    static Context wrap(Context base) {
        String l = current(base);
        Configuration conf = new Configuration(base.getResources().getConfiguration());
        conf.setLocale(new Locale(l));
        return base.createConfigurationContext(conf);
    }

    static void save(Context c, String v) {
        prefs(c).edit().putString(KEY, v).putLong(KEY_AT, System.currentTimeMillis() / 1000).apply();
    }

    private static long num(String s) {
        try { return Long.parseLong(s == null ? "0" : s.trim()); } catch (Exception e) { return 0; }
    }

    /**
     * Bên nào đổi sau thì thắng: module (rguard lang trong terminal, giờ sửa tệp = langat) mới hơn lần app chọn thì app theo.
     * Trả true nếu ngôn ngữ đang dùng đổi.
     */
    static boolean followModule(Context c, Map<String, String> gate) {
        String m = gate.get("langset");
        if (!"vi".equals(m) && !"en".equals(m) && !"auto".equals(m)) return false;
        if (m.equals(choice(c))) return false;
        long mAt = num(gate.get("langat")), aAt = prefs(c).getLong(KEY_AT, 0);
        if (mAt == 0 || mAt <= aAt) return false;      // module cũ hơn: app sẽ đẩy sang khi có root
        String before = current(c);
        prefs(c).edit().putString(KEY, m).putLong(KEY_AT, mAt).apply();
        return !before.equals(current(c));
    }

    /** app chọn sau module (đổi lúc không có root): đẩy sang khi có root. Luồng nền. */
    static void pushIfPending(Context c, Map<String, String> gate) {
        String m = gate.get("langset"), mine = choice(c);
        if (m == null || m.equals(mine)) return;
        if (num(gate.get("langat")) > prefs(c).getLong(KEY_AT, 0)) return;
        pushToModule(c, mine);
    }

    /** đẩy lựa chọn vào module (luồng nền; cần root = cổng đang mở). true nếu rguard nhận. */
    static boolean pushToModule(Context c, String v) {
        if (!"vi".equals(v) && !"en".equals(v) && !"auto".equals(v)) return false;
        try {
            // môi trường sạch + đường tuyệt đối: không dùng gì trong thư mục app (xem CLAUDE.md)
            String clean = "/system/bin/env -i PATH=/data/adb/ap/bin:/data/adb/ksu/bin:/system/bin:/system/xbin:/vendor/bin";
            Process pr = new ProcessBuilder("/system/bin/env", "-i", "PATH=/system/bin", "/system/bin/su", "-c",
                    "exec " + clean + " /system/bin/sh /data/adb/modules/root_guard/bin/rg lang " + v + " >/dev/null 2>&1")
                    .redirectErrorStream(true).start();
            java.io.InputStream in = pr.getInputStream();
            byte[] b = new byte[512];
            while (in.read(b) > 0) { }
            if (pr.waitFor() != 0) return false;
            prefs(c).edit().putString(KEY_SEEN, v).apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
