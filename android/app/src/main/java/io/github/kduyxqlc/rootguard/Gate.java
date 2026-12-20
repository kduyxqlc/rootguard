package io.github.kduyxqlc.rootguard;

import java.io.FileInputStream;

/**
 * Mở cổng root bằng PIN/mã: gửi tới RootGuardK qua đường /dev/.rgk_su_<hex>. Nhân trả kết quả bằng mã lỗi của
 * lệnh open (app không đọc được dmesg). Cần RootGuardK 0.15+ và `rguard app link` (dòng app= trong cổng).
 */
final class Gate {
    enum Result { OPENED, WRONG, LOCKED_TEMP, LOCKED_BOOT, NOT_SET, NOT_READY, NO_KPM }

    private Gate() {}

    static Result unlock(char[] pin, String code, int minutes) {
        StringBuilder hex = new StringBuilder();
        StringBuilder plain = new StringBuilder();
        if (pin != null && pin.length > 0) plain.append(pin);
        if (code != null && !code.isEmpty()) { if (plain.length() > 0) plain.append(' '); plain.append(code); }
        plain.append(' ').append(minutes);
        for (int i = 0; i < plain.length(); i++) {
            int ch = plain.charAt(i) & 0xff;
            hex.append(Character.forDigit(ch >> 4, 16)).append(Character.forDigit(ch & 15, 16));
        }
        for (int i = 0; i < plain.length(); i++) plain.setCharAt(i, '\0');
        String msg = "";
        try (FileInputStream in = new FileInputStream("/dev/.rgk_su_" + hex)) {
            msg = "";
        } catch (Exception e) {
            // thông báo lỗi chứa đường dẫn (PIN dạng hex): không ghi log, không hiện ra. Chuỗi Java không xoá được
            // khỏi bộ nhớ, nên PIN dạng hex còn tới khi bị dọn rác - chỉ lộ nếu ai đó trích được bộ nhớ app.
            msg = String.valueOf(e.getMessage());
        }
        for (int i = 0; i < hex.length(); i++) hex.setCharAt(i, '0');
        Result r;
        if (msg.contains("EEXIST")) r = Result.OPENED;
        else if (msg.contains("EACCES")) r = Result.WRONG;
        else if (msg.contains("EBUSY")) r = Result.LOCKED_TEMP;
        else if (msg.contains("EPERM")) r = Result.LOCKED_BOOT;
        else if (msg.contains("ENODEV")) r = Result.NOT_SET;
        else if (msg.contains("EAGAIN")) r = Result.NOT_READY;
        else r = Result.NO_KPM; // ENOENT...: RootGuardK chưa nạp, bản cũ, hoặc app chưa link
        msg = null;
        return r;
    }

    static void close() {
        try (FileInputStream in = new FileInputStream("/dev/.rgk_sgclose")) {
        } catch (Exception ignored) {
        }
    }

    /** môi trường sạch cho su và lệnh bên trong: không mang PATH/HOME… của app vào tiến trình root */
    private static final String CLEAN = "/system/bin/env -i PATH=/data/adb/ap/bin:/system/bin:/system/xbin:/vendor/bin LANG=C.UTF-8";
    private static final String RG = "/system/bin/sh /data/adb/modules/root_guard/bin/rg";

    /** Có root lúc này không (cổng mở và app được cấp root). Chạy ở luồng nền. */
    static boolean hasRoot() {
        return runRoot("true", 0) != null;
    }

    /** Nhờ rguard gửi lại trạng thái cho app (cần root). Chạy ở luồng nền. Trả false nếu không có root. */
    static boolean syncAsRoot() {
        return runRoot(CLEAN + " " + RG + " app sync", 2048) != null;
    }

    /**
     * rguard protect add|del <gói|uid> bằng root. Trả dòng cuối (OK / KHOA / LOI …), null nếu không có root.
     * Đối số chỉ nhận tên gói hoặc số (kiểm trước khi ghép vào lệnh).
     */
    static String protect(boolean add, String target) {
        if (target == null || !target.matches("[A-Za-z0-9._]{1,200}")) return "LOI";
        // "; true": lỗi của rguard (KHOA/LOI, mã 1) vẫn trả đầu ra; null chỉ khi su không chạy (không có root)
        String out = runRoot(CLEAN + " " + RG + " protect " + (add ? "add " : "del ") + target + " 2>&1; true", 4096);
        if (out == null) return null;
        String last = "";
        for (String l : out.split("\n")) if (!l.trim().isEmpty()) last = l.trim();
        return last;
    }

    /** danh sách tên gói đã cài (packages.list, cần root: app thường không thấy app khác từ Android 11) */
    static java.util.List<String> packagesAsRoot() {
        String out = runRoot(CLEAN + " /system/bin/cut -d' ' -f1 /data/system/packages.list", 256 * 1024);
        java.util.ArrayList<String> l = new java.util.ArrayList<>();
        if (out != null) for (String s : out.split("\n")) if (s.matches("[A-Za-z0-9._]{1,200}")) l.add(s);
        java.util.Collections.sort(l);
        return l;
    }

    /** su -c <lệnh> với môi trường sạch, đường tuyệt đối. Trả đầu ra (tối đa max byte) hoặc null nếu su thất bại. */
    private static String runRoot(String cmd, int max) {
        try {
            Process p = new ProcessBuilder("/system/bin/env", "-i", "PATH=/system/bin", "/system/bin/su", "-c", cmd)
                    .redirectErrorStream(true).start();
            p.getOutputStream().close();
            java.io.InputStream in = p.getInputStream();
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) if (o.size() < max) o.write(b, 0, Math.min(n, max - o.size()));
            return p.waitFor() == 0 ? o.toString("UTF-8") : null;
        } catch (Exception e) {
            return null;
        }
    }
}
