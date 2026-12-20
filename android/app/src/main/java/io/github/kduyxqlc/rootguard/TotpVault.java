package io.github.kduyxqlc.rootguard;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.CancellationSignal;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyPermanentlyInvalidatedException;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Khoá TOTP của cổng root lưu trong app để tự tạo mã 6 số sau khi xác thực vân tay (không cần app xác thực ngoài).
 * Khoá mã hoá bằng khoá AES-GCM riêng trong AndroidKeyStore (bí danh khác khoá PIN), tự huỷ khi thêm vân tay mới.
 *
 * Khoá này có thời hạn 5 giây sau một lần xác thực vân tay mạnh (không gắn từng thao tác như khoá PIN): nhờ vậy MỘT
 * lần chạm mở được cả PIN (khoá dùng-một-lần của Bio) lẫn khoá TOTP. Đánh đổi: trong 5 giây sau mọi lần xác thực vân
 * tay (cả mở màn hình), mã chạy TRONG tiến trình app này dùng được khoá - app khác thì không.
 * Hai yếu tố khi bật: PIN (người dùng biết) + vân tay trên đúng máy này (khoá nằm trong phần cứng). Không ghi log.
 */
final class TotpVault {
    private TotpVault() {}

    private static final String ALIAS = "rg_gate_totp", PREFS = "rg_totp";
    private static final String K_ON = "on", K_CT = "ct", K_IV = "iv", K_LAST = "last", K_BAD = "bad", K_MODE = "mode", K_AT = "at";
    static final int AUTH_SECONDS = 5;

    interface Got {
        /** pin: PIN đã giải mã hoặc null; key: khoá TOTP hoặc null; người gọi xoá cả hai. err null = người dùng huỷ. */
        void result(char[] pin, byte[] key, String err);
    }

    interface Done { void result(String err); }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    static boolean stored(Context c) { return prefs(c).contains(K_CT) && prefs(c).contains(K_IV); }

    /** người dùng bật "tạo mã tự động" (mặc định bật sau khi nạp khoá) */
    static boolean wanted(Context c) { return prefs(c).getBoolean(K_ON, true); }

    static void setWanted(Context c, boolean on) { prefs(c).edit().putBoolean(K_ON, on).apply(); }

    /** sẵn sàng tạo mã tự động */
    static boolean ready(Context c) { return stored(c) && wanted(c) && Bio.available(c); }

    /** lần tự tạo mã trước bị nhân từ chối: không tự hỏi vân tay nữa (tránh tốn lượt sai) tới khi mở được */
    static boolean bad(Context c) { return prefs(c).getBoolean(K_BAD, false); }

    static void setBad(Context c, boolean b) { prefs(c).edit().putBoolean(K_BAD, b).apply(); }

    /** chế độ cổng lúc nạp khoá (chỉ để hiện), thời điểm nạp */
    static String mode(Context c) { return prefs(c).getString(K_MODE, null); }

    static long savedAt(Context c) { return prefs(c).getLong(K_AT, 0); }

    static long lastStep(Context c) { return prefs(c).getLong(K_LAST, -1); }

    static void markUsed(Context c, long step) {
        if (step > lastStep(c)) prefs(c).edit().putLong(K_LAST, step).apply();
        setBad(c, false);
    }

    /** bước vừa hiện cho người dùng (có thể được gõ ở nơi khác): lần tự tạo mã sau tránh bước này */
    static void noteStep(Context c, long step) {
        if (step > lastStep(c)) prefs(c).edit().putLong(K_LAST, step).apply();
    }

    static void setMode(Context c, String m) { prefs(c).edit().putString(K_MODE, m).apply(); }

    static void forget(Context c) {
        prefs(c).edit().remove(K_CT).remove(K_IV).remove(K_BAD).remove(K_MODE).remove(K_AT).apply();
        try {
            KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            ks.deleteEntry(ALIAS);
        } catch (Exception ignored) {
        }
    }

    private static SecretKey ksKey(boolean create) throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) return (SecretKey) ks.getKey(ALIAS, null);
        if (!create) return null;
        KeyGenParameterSpec.Builder b = new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(true)
                .setInvalidatedByBiometricEnrollment(true);
        if (Build.VERSION.SDK_INT >= 30) b.setUserAuthenticationParameters(AUTH_SECONDS, KeyProperties.AUTH_BIOMETRIC_STRONG);
        else validity(b);
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        kg.init(b.build());
        return kg.generateKey();
    }

    @SuppressWarnings("deprecation")
    private static void validity(KeyGenParameterSpec.Builder b) { b.setUserAuthenticationValidityDurationSeconds(AUTH_SECONDS); }

    /** mã hoá và lưu (phải gọi ngay sau một lần xác thực vân tay). Trả lỗi hoặc null. */
    private static String encryptNow(Context c, byte[] key, String mode) {
        try {
            SecretKey k = ksKey(true);
            Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.ENCRYPT_MODE, k);
            byte[] ct = ci.doFinal(key);
            SharedPreferences.Editor e = prefs(c).edit().putString(K_CT, Base64.encodeToString(ct, Base64.NO_WRAP))
                    .putString(K_IV, Base64.encodeToString(ci.getIV(), Base64.NO_WRAP))
                    .putLong(K_AT, System.currentTimeMillis()).putBoolean(K_ON, true).remove(K_BAD).remove(K_LAST);
            if (mode != null) e.putString(K_MODE, mode); else e.remove(K_MODE);
            e.apply();
            return null;
        } catch (KeyPermanentlyInvalidatedException e) {
            forget(c);
            return c.getString(R.string.totp_changed);
        } catch (Exception e) {
            return c.getString(R.string.bio_err_any, e.getClass().getSimpleName());
        }
    }

    private static byte[] decryptNow(Context c) throws Exception {
        String s = prefs(c).getString(K_CT, null), iv = prefs(c).getString(K_IV, null);
        SecretKey k = ksKey(false);
        if (s == null || iv == null || k == null) throw new KeyPermanentlyInvalidatedException();
        Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
        ci.init(Cipher.DECRYPT_MODE, k, new GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)));
        return ci.doFinal(Base64.decode(s, Base64.NO_WRAP));
    }

    private static String decryptErr(Context c, Exception e) {
        if (e instanceof KeyPermanentlyInvalidatedException || e instanceof javax.crypto.AEADBadTagException) {
            forget(c);
            return c.getString(R.string.totp_changed);
        }
        return c.getString(R.string.bio_err_any, e.getClass().getSimpleName());
    }

    /** Lưu khoá: hỏi vân tay rồi mã hoá. key do người gọi xoá (được sao chép). */
    static CancellationSignal store(android.app.Activity a, byte[] key, String mode, Done done) {
        final byte[] k = key.clone();
        final Context app = a.getApplicationContext();
        return Bio.prompt(a, null, a.getString(R.string.totp_bio_store), a.getString(R.string.btn_cancel),
                (p, err) -> { Arrays.fill(k, (byte) 0); done.result(err == null ? app.getString(R.string.totp_cancelled) : err); },
                ci -> { String err = encryptNow(app, k, mode); Arrays.fill(k, (byte) 0); done.result(err); });
    }

    /** lưu ngay (vừa xác thực xong trong lần chạm trước, vd sau Bio.enrol) */
    static String storeAfterAuth(Context c, byte[] key, String mode) { return encryptNow(c, key, mode); }

    /**
     * Một lần chạm vân tay: lấy PIN (nếu withPin và đã lưu PIN) và khoá TOTP.
     * negative: chữ nút phụ (Nhập tay).
     */
    static CancellationSignal unlock(android.app.Activity a, boolean withPin, String title, Got got) {
        final Context app = a.getApplicationContext();
        if (withPin && Bio.enrolled(a)) {
            return Bio.unlock(a, (pin, err) -> {
                if (pin == null) { got.result(null, null, err); return; }
                try {
                    got.result(pin, decryptNow(app), null);
                } catch (Exception e) {
                    // vẫn trả PIN để người dùng gõ mã tay
                    got.result(pin, null, decryptErr(app, e));
                }
            });
        }
        return Bio.prompt(a, null, title, a.getString(R.string.totp_manual), (p, err) -> got.result(null, null, err), ci -> {
            try {
                got.result(null, decryptNow(app), null);
            } catch (Exception e) {
                got.result(null, null, decryptErr(app, e));
            }
        });
    }
}
