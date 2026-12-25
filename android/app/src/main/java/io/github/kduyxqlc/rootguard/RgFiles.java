package io.github.kduyxqlc.rootguard;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** Tệp do Root Guard (chạy bằng root) đặt vào thư mục riêng của app: files/rg/. App không cần root để đọc. */
final class RgFiles {
    private RgFiles() {}

    /** thư mục rg.<giờ>.<ngẫu nhiên> mới nhất do rguard đưa vào (chống symlink, xem app_sync trong rg) */
    static File dir(Context c) {
        File best = null;
        File[] fs = c.getFilesDir().listFiles();
        if (fs != null) for (File f : fs) {
            String n = f.getName();
            if (!n.startsWith("rg.") || !f.isDirectory()) continue;
            if (best == null || n.compareTo(best.getName()) > 0) best = f;
        }
        return best != null ? best : new File(c.getFilesDir(), "rg");
    }

    static String read(Context c, String name) {
        File f = new File(dir(c), name);
        if (!f.isFile()) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0 && out.size() < 512 * 1024) out.write(b, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return null;
        }
    }

    /** tệp dạng khoá=giá trị (gate.txt) */
    static java.util.Map<String, String> kv(Context c, String name) {
        java.util.HashMap<String, String> m = new java.util.HashMap<>();
        String t = read(c, name);
        if (t == null) return m;
        for (String l : t.split("\n")) {
            int i = l.indexOf('=');
            if (i > 0) m.put(l.substring(0, i).trim(), l.substring(i + 1).trim());
        }
        return m;
    }

    /** module Root Guard (theo gate.txt do rguard gửi) có phiên bản >= maj.min không */
    static boolean atLeast(Context c, int maj, int min) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("v?(\\d{1,4})\\.(\\d{1,4})").matcher(kv(c, "gate.txt").getOrDefault("rg", ""));
        if (!m.find()) return false;
        int a = Integer.parseInt(m.group(1)), b = Integer.parseInt(m.group(2));
        return a > maj || a == maj && b >= min;
    }

    /** id module hợp lệ: chỉ chữ, số, . _ - (để ghép vào lệnh an toàn) */
    static boolean safeId(String s) { return s != null && s.matches("[A-Za-z0-9._-]{1,64}"); }
}
