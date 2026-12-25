package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;
import java.io.File;
import java.util.Map;

/**
 * Tự kiểm phía app (bổ sung cho "rguard selftest" vốn chỉ kiểm module): chạy trong app, ra phần "### app" nối vào log
 * sao chép và báo lỗi GitHub. Nhãn [ĐẠT]/[PASS], [TRƯỢT]/[FAIL], [BỎ QUA]/[SKIP] (Report.parse đếm).
 * KHÔNG ghi bí mật: chỉ có/không (PIN vân tay, khoá mã 6 số), không bao giờ nội dung.
 * Chạy ở luồng nền (Keystore, su, Fs có thể chậm vài trăm ms).
 */
final class AppCheck {
    private AppCheck() {}

    static final String FILE = "appcheck.txt";
    private static final String[] TOOLS = {"bash", "nano", "curl", "jq", "less", "htop", "vim", "git", "busybox"};

    /** trạng thái lấy từ giao diện (luồng chính) trước khi chạy nền */
    static final class State {
        boolean secure, updAvail, updChecked, storage;
    }

    private static final class Out {
        final boolean en;
        final StringBuilder b = new StringBuilder();
        Out(boolean en) { this.en = en; }
        String m(String vi, String e) { return en ? e : vi; }
        void pass(String vi, String e) { b.append(en ? "[PASS] " + e : "[ĐẠT] " + vi).append('\n'); }
        void fail(String vi, String e) { b.append(en ? "[FAIL] " + e : "[TRƯỢT] " + vi).append('\n'); }
        void skip(String vi, String e) { b.append(en ? "[SKIP] " + e : "[BỎ QUA] " + vi).append('\n'); }
        void info(String s) { b.append(s).append('\n'); }
    }

    /** {đạt, trượt} */
    static int[] tally(String t) {
        int ok = 0, bad = 0;
        if (t != null) for (String l : t.split("\n")) { if (l.startsWith("[ĐẠT]") || l.startsWith("[PASS]")) ok++; else if (l.startsWith("[TRƯỢT]") || l.startsWith("[FAIL]")) bad++; }
        return new int[]{ok, bad};
    }

    /** cho người đọc: trượt lên đầu, rồi đạt, rồi bỏ qua; thông tin kỹ thuật ở cuối */
    static String pretty(String t) {
        StringBuilder f = new StringBuilder(), p = new StringBuilder(), k = new StringBuilder(), i = new StringBuilder();
        for (String l : t.split("\n")) {
            String x = l.substring(l.indexOf(']') + 1).trim();
            if (l.trim().isEmpty() || l.startsWith("###")) continue;
            if (l.startsWith("[TRƯỢT]") || l.startsWith("[FAIL]")) f.append("✗  ").append(x).append('\n');
            else if (l.startsWith("[ĐẠT]") || l.startsWith("[PASS]")) p.append("✓  ").append(x).append('\n');
            else if (l.startsWith("[BỎ QUA]") || l.startsWith("[SKIP]")) k.append("–  ").append(x).append('\n');
            else i.append(l).append('\n');
        }
        return (f.toString() + p + k + "\n" + i).trim();
    }

    /** chạy mọi bài kiểm, trả phần "### app" (đã có dòng đầu) */
    static String run(Activity a, State ui) {
        long t0 = System.currentTimeMillis();
        Out o = new Out("en".equals(Lang.current(a)));
        o.info("\n### app");
        Map<String, String> g = RgFiles.kv(a, "gate.txt");
        String st = App.lastStartup(a), cr = App.crash(a);
        o.info(o.m("phiên bản: ", "version: ") + BuildConfigInfo.version(a) + " · Android " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")");
        o.info(o.m("khởi động: ", "startup: ") + (st != null ? st : "?"));

        // phiên bản app/module/KPM
        String mod = g.get("rg"), kpm = g.get("kpm");
        String vers = "app " + BuildConfigInfo.version(a) + " · module " + (mod != null ? mod : "?") + " · KPM " + (kpm != null && !kpm.isEmpty() ? kpm : "?");
        if (mod == null) o.fail("Phiên bản: chưa thấy module Root Guard (chưa đồng bộ: cấp root cho app) - " + vers,
                "Versions: Root Guard module not seen (not synced: grant the app root) - " + vers);
        else o.pass(o.m("Phiên bản: ", "Versions: ") + vers, o.m("Phiên bản: ", "Versions: ") + vers);

        // thành phần (đuôi thằn lằn): thiếu phần nào thì app vẫn chạy, chỉ tắt chức năng của phần đó -> [BỎ QUA], không phải lỗi
        if (kpm != null && !kpm.isEmpty()) o.pass("Thành phần KPM: RootGuardK " + kpm + " đã nạp", "Component KPM: RootGuardK " + kpm + " loaded");
        else o.skip("Thành phần KPM: chưa nạp - tắt: khoá bảo trì, bảo vệ bộ nhớ app, mở cổng bằng PIN, nhật ký neo trong nhân",
                "Component KPM: not loaded - off: maintenance lock, app memory protection, PIN gate, kernel-anchored log");
        if (mod == null) o.skip("Thành phần cổng root: không rõ (chưa thấy module)", "Component root gate: unknown (module not seen)");
        else if ("off".equals(g.getOrDefault("state", "off"))) o.skip("Thành phần cổng root: chưa bật - app có root mọi lúc nếu được cấp (rguard sugate setup)",
                "Component root gate: not enabled - the app has root at all times if granted (rguard sugate setup)");
        else o.pass("Thành phần cổng root: đã bật", "Component root gate: enabled");

        // Keystore: tạo khoá thử (không cần vân tay), mã hoá rồi giải mã 16 byte, xoá khoá
        String ks = keystore();
        if (ks == null) o.pass("Keystore: dùng được (mã hoá/giải mã thử)", "Keystore: usable (test encrypt/decrypt)");
        else o.fail("Keystore: lỗi " + ks + " - vân tay và khoá mã 6 số sẽ không lưu được", "Keystore: error " + ks + " - fingerprint and code key cannot be stored");

        // vân tay
        int bs = Bio.status(a);
        boolean needBio = Bio.wanted(a) || TotpVault.stored(a);
        String[] why = {"", "cần Android 9+", "máy không có cảm biến", "chưa đăng ký vân tay nào", "cảm biến đang không dùng được"};
        String[] whyEn = {"", "needs Android 9+", "no sensor", "no fingerprint enrolled", "sensor unavailable"};
        int wi = bs >= 0 && bs < why.length ? bs : 4;
        if (bs == Bio.OK) o.pass("Vân tay: có cảm biến và đã đăng ký", "Fingerprint: sensor present and enrolled");
        else if (needBio) o.fail("Vân tay: " + why[wi] + " (đang bật tính năng dùng vân tay)", "Fingerprint: " + whyEn[wi] + " (a fingerprint feature is on)");
        else o.skip("Vân tay: " + why[wi], "Fingerprint: " + whyEn[wi]);

        // PIN vân tay: chỉ có/không
        if (Bio.enrolled(a)) o.pass("PIN cho vân tay: đã lưu (mã hoá)", "Fingerprint PIN: stored (encrypted)");
        else if (Bio.wanted(a)) o.skip("PIN cho vân tay: chưa lưu (lần mở cổng bằng PIN tới sẽ lưu)", "Fingerprint PIN: not stored yet (saved at the next PIN unlock)");
        else o.skip("PIN cho vân tay: tắt", "Fingerprint PIN: off");

        // khoá mã 6 số: chỉ có/không
        String mode = g.getOrDefault("mode", "pin");
        if (TotpVault.stored(a) && TotpVault.bad(a)) o.fail("Khoá mã 6 số: đã lưu nhưng lần trước mã bị từ chối (nạp lại khoá)", "Code key: stored but its code was rejected last time (load the key again)");
        else if (TotpVault.stored(a)) o.pass("Khoá mã 6 số: đã lưu (mã hoá)" + (TotpVault.wanted(a) ? "" : ", tự động đang tắt"), "Code key: stored (encrypted)" + (TotpVault.wanted(a) ? "" : ", auto is off"));
        else if (mode.contains("totp")) o.skip("Khoá mã 6 số: chưa có trong app (cổng cần mã: gõ tay, hoặc Quản lý khoá › Nạp khoá)", "Code key: not in the app (the gate needs a code: type it, or Manage key › Load key)");
        else o.skip("Khoá mã 6 số: chưa có (cổng chỉ dùng PIN)", "Code key: none (gate is PIN only)");

        // quyền bộ nhớ (tab Tệp, chế độ thường)
        if (ui.storage) o.pass("Quyền bộ nhớ (tab Tệp): đã cấp", "Storage permission (Files tab): granted");
        else o.skip("Quyền bộ nhớ (tab Tệp): chưa cấp - tab Tệp sẽ xin khi mở", "Storage permission (Files tab): not granted - the Files tab asks when opened");

        // tab Tệp ở chế độ root: liệt kê /data/adb qua Fs (chỉ khi cổng mở)
        String gs = g.getOrDefault("state", "");
        boolean open = ("open".equals(gs) || "off".equals(gs)) && Gate.hasRoot();
        if (!open) o.skip("Tệp (root): bỏ qua vì cổng root đang đóng", "Files (root): skipped, the root gate is closed");
        else {
            Fs.Result r = Fs.run(true, null, 256 * 1024, "ls", "/data/adb", "0", "50");
            int n = -1;
            try { if (r.code == 0) n = Fs.parseLs(r.out).entries.size(); } catch (Exception ignored) { }
            if (n > 0) o.pass("Tệp (root): liệt kê /data/adb được (" + n + " mục)", "Files (root): listed /data/adb (" + n + " entries)");
            else o.fail("Tệp (root): không liệt kê được /data/adb (mã " + r.code + ")", "Files (root): could not list /data/adb (code " + r.code + ")");
        }

        // app tự được RootGuardK bảo vệ bộ nhớ (PIN gõ trong app)
        if (kpm != null && !kpm.isEmpty()) {
            String pt = RgFiles.read(a, "protect.txt");
            if (pt != null && ("\n" + pt).contains("\n" + android.os.Process.myUid() + "\t")) o.pass("Bảo vệ bộ nhớ của chính app: bật", "Memory protection of this app: on");
            else o.skip("Bảo vệ bộ nhớ của chính app: chưa bật (tự bật ở lần mở bảo trì (maint) kế tiếp, module v2.38.1+)", "Memory protection of this app: not on yet (turns on by itself the next time maintenance (maint) is open, module v2.38.1+)");
        }

        // terminal và ô nhập PIN chung một app: lệnh gõ trong shell thường có đọc được bộ nhớ của app không
        int bn = (a.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0 ? -1 : boNho();   // bản thử (gỡ lỗi được) thì Android luôn cho đọc
        if (bn == 0) o.pass("Bộ nhớ của app: lệnh trong shell thường không đọc được", "App memory: commands in the normal shell cannot read it");
        else if (bn == 1) o.fail("Bộ nhớ của app: lệnh trong shell thường ĐỌC ĐƯỢC - đừng chạy lệnh lạ trong Terminal rồi nhập PIN", "App memory: commands in the normal shell CAN read it - do not run untrusted commands in Terminal and then enter the PIN");
        else o.skip("Bộ nhớ của app: không thử được", "App memory: could not test");

        // chặn chụp màn
        if (ui.secure) o.pass("Chặn chụp/quay màn hình (FLAG_SECURE): bật", "Screenshot/recording block (FLAG_SECURE): on");
        else o.fail("Chặn chụp/quay màn hình (FLAG_SECURE): KHÔNG bật", "Screenshot/recording block (FLAG_SECURE): NOT on");

        // thông báo
        String nt = notif(a);
        if (nt == null) o.pass("Thông báo: được phép, kênh cảnh báo bật", "Notifications: allowed, alert channel on");
        else o.fail(nt + " - cảnh báo của Root Guard sẽ không hiện (Cài đặt › Ứng dụng › Root Guard › Thông báo)",
                nt + " - Root Guard alerts will not show (Settings › Apps › Root Guard › Notifications)");

        // bộ công cụ terminal
        String nd = a.getApplicationInfo().nativeLibraryDir;
        StringBuilder miss = new StringBuilder();
        int have = 0;
        for (String t : TOOLS) {
            if (new File(nd, "lib" + t + ".so").isFile()) have++;
            else miss.append(miss.length() > 0 ? " " : "").append(t);
        }
        if (miss.length() == 0) o.pass("Công cụ terminal: đủ " + have + " (bash, nano, curl, git…)", "Terminal tools: all " + have + " present (bash, nano, curl, git…)");
        else if (have == 0) o.fail("Công cụ terminal: không có - bản app dựng không kèm công cụ (terminal dùng sh của hệ thống)", "Terminal tools: none - this app build has no tools (terminal uses the system sh)");
        else o.fail("Công cụ terminal: thiếu " + miss, "Terminal tools: missing " + miss);

        // cập nhật
        if (ui.updAvail) o.skip("Cập nhật: có bản mới - bấm Cài bản mới", "Update: a new version is available - tap Install update");
        else if (ui.updChecked) o.pass("Cập nhật: đang là bản mới nhất (lần kiểm gần nhất)", "Update: up to date (last check)");
        else o.skip("Cập nhật: chưa kiểm trong phiên này (bấm Kiểm tra cập nhật)", "Update: not checked this session (tap Check for updates)");

        o.info(o.m("văng gần nhất: ", "last crash: ") + (cr != null && !cr.trim().isEmpty() ? "\n" + cr.trim() : o.m("không có", "none")));
        String ex = App.exits(a);
        if (!ex.isEmpty()) o.info(ex.trim());
        o.info(o.m("thời gian kiểm app: ", "app check time: ") + (System.currentTimeMillis() - t0) + "ms");
        String s = o.b.toString();
        App.write(new File(a.getFilesDir(), FILE), s);
        return s;
    }

    /** kết quả lần kiểm gần nhất (null nếu chưa có) */
    static String last(android.content.Context c) {
        String s = App.read(new File(c.getFilesDir(), FILE));
        return s == null || s.isEmpty() ? null : s;
    }

    /** tiến trình con (cùng uid, không root) thử mở bộ nhớ của app, không đọc nội dung nào: 0 = bị chặn, 1 = mở được, -1 = không thử được */
    private static int boNho() {
        try {
            Process p = new ProcessBuilder("/system/bin/sh", "-c", "( exec 3</proc/" + android.os.Process.myPid() + "/mem ) 2>/dev/null && echo mo || echo chan").redirectErrorStream(true).start();
            p.getOutputStream().close();
            String s = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream())).readLine();
            p.waitFor();
            return "chan".equals(s) ? 0 : "mo".equals(s) ? 1 : -1;
        } catch (Exception e) { return -1; }
    }

    /** null = dùng được; còn lại: tên lỗi (không có dữ liệu riêng) */
    private static String keystore() {
        final String alias = "rg_selfcheck";
        java.security.KeyStore ks = null;
        try {
            ks = java.security.KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            javax.crypto.KeyGenerator kg = javax.crypto.KeyGenerator.getInstance(android.security.keystore.KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            kg.init(new android.security.keystore.KeyGenParameterSpec.Builder(alias,
                    android.security.keystore.KeyProperties.PURPOSE_ENCRYPT | android.security.keystore.KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build());
            javax.crypto.SecretKey k = kg.generateKey();
            byte[] plain = new byte[16];
            javax.crypto.Cipher c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
            c.init(javax.crypto.Cipher.ENCRYPT_MODE, k);
            byte[] ct = c.doFinal(plain);
            javax.crypto.Cipher d = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
            d.init(javax.crypto.Cipher.DECRYPT_MODE, k, new javax.crypto.spec.GCMParameterSpec(128, c.getIV()));
            byte[] back = d.doFinal(ct);
            return java.util.Arrays.equals(plain, back) ? null : "mismatch";
        } catch (Throwable e) {
            return e.getClass().getSimpleName();
        } finally {
            try { if (ks != null) ks.deleteEntry(alias); } catch (Exception ignored) { }
        }
    }

    /** null = thông báo hiện được */
    private static String notif(android.content.Context c) {
        try {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            boolean en = "en".equals(Lang.current(c));
            if (nm == null) return en ? "Notifications: no service" : "Thông báo: không có dịch vụ";
            if (!nm.areNotificationsEnabled()) return en ? "Notifications: turned off for the app" : "Thông báo: đang tắt cho app";
            NoteReceiver.ensureChannel(c);
            NotificationChannel ch = nm.getNotificationChannel(NoteReceiver.CH);
            if (ch != null && ch.getImportance() == NotificationManager.IMPORTANCE_NONE)
                return en ? "Notifications: alert channel turned off" : "Thông báo: kênh cảnh báo đang tắt";
            return null;
        } catch (Exception e) {
            return "Thông báo/Notifications: " + e.getClass().getSimpleName();
        }
    }
}
