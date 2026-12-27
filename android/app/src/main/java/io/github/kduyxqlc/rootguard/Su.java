package io.github.kduyxqlc.rootguard;

/** Chạy lệnh bằng root qua su với môi trường sạch. Mọi hàm chạy ở luồng nền. */
final class Su {
    private Su() {}

    /** môi trường sạch cho su và lệnh bên trong: không mang PATH/HOME… của app vào tiến trình root */
    static final String CLEAN = "/system/bin/env -i PATH=/data/adb/ap/bin:/data/adb/ksu/bin:/system/bin:/system/xbin:/vendor/bin LANG=C.UTF-8";
    static final String RG = "/system/bin/sh /data/adb/modules/root_guard/bin/rg";

    /** SukiSU: bị từ chối root thì su KHÔNG báo lỗi mà chạy tiếp lệnh bằng uid của app. Nên mọi lệnh gửi qua su phải tự xem mình có là root không (mksh có sẵn KSHUID). */
    static final String R0 = "[ \"${KSHUID:-$(/system/bin/id -u)}\" = 0 ] || exit 126\n";

    /** có root lúc này không (cổng mở và app được cấp root) */
    static boolean hasRoot() { return run("true", 0) != null; }

    /** su -c <lệnh> với môi trường sạch, đường tuyệt đối. Trả đầu ra (tối đa max byte) hoặc null nếu su thất bại. */
    static String run(String cmd, int max) {
        byte[] b = raw(cmd, null, max);
        return b == null ? null : new String(b, java.nio.charset.StandardCharsets.UTF_8);
    }

    /** như run nhưng trả mảng byte (người gọi xoá được) và có thể gửi stdin (bí mật không qua tham số lệnh) */
    static byte[] raw(String cmd, byte[] stdin, int max) {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[4096];
        try {
            Process p = new ProcessBuilder("/system/bin/env", "-i", "PATH=/system/bin", "/system/bin/su", "-c", R0 + cmd)
                    .redirectErrorStream(true).start();
            try (java.io.OutputStream w = p.getOutputStream()) {
                if (stdin != null) w.write(stdin);
            }
            java.io.InputStream in = p.getInputStream();
            int n;
            while ((n = in.read(b)) > 0) if (o.size() < max) o.write(b, 0, Math.min(n, max - o.size()));
            byte[] r = o.toByteArray();
            if (p.waitFor() == 0) return r;
            java.util.Arrays.fill(r, (byte) 0);
            return null;
        } catch (Exception e) {
            return null;
        } finally {
            java.util.Arrays.fill(b, (byte) 0);
            int sz = o.size();
            o.reset();
            o.write(new byte[sz], 0, sz);   // ghi đè mảng nội bộ
            if (stdin != null) java.util.Arrays.fill(stdin, (byte) 0);
        }
    }
}
