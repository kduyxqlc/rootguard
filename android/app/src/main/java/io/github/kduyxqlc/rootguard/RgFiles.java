package io.github.kduyxqlc.rootguard;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** Tệp do Root Guard (chạy bằng root) đặt vào thư mục riêng của app: files/rg/. App không cần root để đọc. */
final class RgFiles {
    private RgFiles() {}

    static File dir(Context c) { return new File(c.getFilesDir(), "rg"); }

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

    /** id module hợp lệ: chỉ chữ, số, . _ - (để ghép vào lệnh an toàn) */
    static boolean safeId(String s) { return s != null && s.matches("[A-Za-z0-9._-]{1,64}"); }
}
