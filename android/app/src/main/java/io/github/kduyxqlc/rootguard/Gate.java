package io.github.kduyxqlc.rootguard;

import java.io.FileInputStream;

/**
 * Mở cổng root bằng PIN/mã: gửi tới RootGuardK qua đường /dev/.rgk_su_<hex>. Nhân trả kết quả bằng mã lỗi của
 * lệnh open (app không đọc được dmesg). Cần RootGuardK 0.15+ và `rguard app link` (dòng app= trong cổng).
 */
final class Gate {
    enum Result { OPENED, WRONG, LOCKED_TEMP, LOCKED_BOOT, NOT_SET, NO_KPM }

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
            msg = String.valueOf(e.getMessage()); // có chứa đường dẫn (PIN dạng hex): không ghi log, không hiện ra
        }
        for (int i = 0; i < hex.length(); i++) hex.setCharAt(i, '0');
        Result r;
        if (msg.contains("EEXIST")) r = Result.OPENED;
        else if (msg.contains("EACCES")) r = Result.WRONG;
        else if (msg.contains("EBUSY")) r = Result.LOCKED_TEMP;
        else if (msg.contains("EPERM")) r = Result.LOCKED_BOOT;
        else if (msg.contains("ENODEV")) r = Result.NOT_SET;
        else r = Result.NO_KPM; // ENOENT...: RootGuardK chưa nạp, bản cũ, hoặc app chưa link
        msg = null;
        return r;
    }

    static void close() {
        try (FileInputStream in = new FileInputStream("/dev/.rgk_sgclose")) {
        } catch (Exception ignored) {
        }
    }

    /** Có root lúc này không (cổng mở và app được cấp root). Chạy ở luồng nền. */
    static boolean hasRoot() {
        try {
            Process p = new ProcessBuilder("/system/bin/su", "-c", "true").redirectErrorStream(true).start();
            return p.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    /** Nhờ rguard gửi lại trạng thái cho app (cần root). Chạy ở luồng nền. */
    static void syncAsRoot() {
        try {
            Process p = new ProcessBuilder("/system/bin/su", "-c", "/data/adb/ap/bin/rguard app sync || sh /data/adb/modules/root_guard/bin/rg app sync")
                    .redirectErrorStream(true).start();
            p.getInputStream().close();
            p.waitFor();
        } catch (Exception ignored) {
        }
    }
}
