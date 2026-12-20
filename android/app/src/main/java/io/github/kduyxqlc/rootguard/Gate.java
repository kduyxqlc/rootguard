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

    // ---------- mã 6 số tự động (TOTP trong app) ----------
    /** kết quả nạp khoá: key != null là được; err: "noroot" | "maint" | "nokey" | dòng lỗi của rguard */
    static final class TotpKey {
        byte[] key;
        String mode, err;
    }

    /** rguard sugate totp-app: khoá TOTP đọc thẳng từ đầu ra của su (mảng byte, xoá sau khi dùng). Luồng nền. */
    static TotpKey totpExport() {
        TotpKey r = new TotpKey();
        byte[] out = runRootRaw(CLEAN + " " + RG + " sugate totp-app 2>&1; true", null, 8192);
        if (out == null) { r.err = "noroot"; return r; }
        try {
            String last = "";
            int i = 0;
            while (i < out.length) {
                int e = i;
                while (e < out.length && out[e] != '\n') e++;
                if (startsWith(out, i, e, "TOTP_HEX ")) {
                    char[] h = new char[e - i - 9];
                    for (int j = 0; j < h.length; j++) h[j] = (char) (out[i + 9 + j] & 0xff);
                    r.key = Totp.fromHex(java.nio.CharBuffer.wrap(h));
                    java.util.Arrays.fill(h, '\0');
                } else if (startsWith(out, i, e, "TOTP_MODE ")) {
                    String m = new String(out, i + 10, e - i - 10, java.nio.charset.StandardCharsets.US_ASCII).trim();
                    if (m.matches("pin|totp|pin\\+totp")) r.mode = m;
                } else if (e > i) {
                    last = new String(out, i, e - i, java.nio.charset.StandardCharsets.UTF_8).trim();
                }
                i = e + 1;
            }
            if (r.key == null) r.err = "KHOA".equals(last) ? "maint" : last.isEmpty() || "NOKEY".equals(last) ? "nokey" : last.replaceFirst("^LOI ", "");
        } finally {
            java.util.Arrays.fill(out, (byte) 0);
        }
        return r;
    }

    /** rguard sugate totp-new: tạo khoá mới (cổng tạm ở chế độ PIN tới khi xác nhận). Trả TotpKey như trên. */
    static TotpKey totpNew() {
        TotpKey r = new TotpKey();
        byte[] out = runRootRaw(CLEAN + " " + RG + " sugate totp-new 2>&1; true", null, 8192);
        if (out == null) { r.err = "noroot"; return r; }
        try {
            String last = "";
            int i = 0;
            while (i < out.length) {
                int e = i;
                while (e < out.length && out[e] != '\n') e++;
                if (startsWith(out, i, e, "B32 ")) {
                    char[] h = new char[e - i - 4];
                    for (int j = 0; j < h.length; j++) h[j] = (char) (out[i + 4 + j] & 0xff);
                    r.key = Totp.fromBase32(java.nio.CharBuffer.wrap(h));
                    java.util.Arrays.fill(h, '\0');
                } else if (e > i) last = new String(out, i, e - i, java.nio.charset.StandardCharsets.UTF_8).trim();
                i = e + 1;
            }
            if (r.key == null) r.err = "KHOA".equals(last) ? "maint" : last.replaceFirst("^LOI ", "");
        } finally {
            java.util.Arrays.fill(out, (byte) 0);
        }
        return r;
    }

    /** rguard sugate totp-confirm (mã qua stdin): bật chế độ có mã. Trả "OK <mode>" | "SAI" | "KHOA" | lỗi | null (không root). */
    static String totpConfirm(String code) {
        if (code == null || !code.matches("[0-9]{6}")) return "SAI";
        byte[] out = runRootRaw(CLEAN + " " + RG + " sugate totp-confirm 2>&1; true",
                (code + "\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII), 4096);
        if (out == null) return null;
        String last = "";
        for (String l : new String(out, java.nio.charset.StandardCharsets.UTF_8).split("\n")) if (!l.trim().isEmpty()) last = l.trim();
        return last;
    }

    private static boolean startsWith(byte[] b, int from, int end, String p) {
        if (end - from < p.length()) return false;
        for (int i = 0; i < p.length(); i++) if (b[from + i] != p.charAt(i)) return false;
        return true;
    }

    /** su -c <lệnh> với môi trường sạch, đường tuyệt đối. Trả đầu ra (tối đa max byte) hoặc null nếu su thất bại. */
    private static String runRoot(String cmd, int max) {
        byte[] b = runRootRaw(cmd, null, max);
        return b == null ? null : new String(b, java.nio.charset.StandardCharsets.UTF_8);
    }

    /** như runRoot nhưng trả mảng byte (người gọi xoá được) và có thể gửi stdin (bí mật không qua tham số lệnh) */
    private static byte[] runRootRaw(String cmd, byte[] stdin, int max) {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[4096];
        try {
            Process p = new ProcessBuilder("/system/bin/env", "-i", "PATH=/system/bin", "/system/bin/su", "-c", cmd)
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
