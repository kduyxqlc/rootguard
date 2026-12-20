package io.github.kduyxqlc.rootguard;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyPermanentlyInvalidatedException;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Mở cổng bằng vân tay (tuỳ chọn, mặc định tắt). PIN được mã hoá bằng khoá AES-GCM trong AndroidKeyStore, khoá chỉ
 * dùng được sau khi xác thực vân tay (sinh trắc học mạnh) cho TỪNG lần, và tự huỷ khi có vân tay mới được thêm.
 * Bản mã + IV nằm trong prefs riêng của app (allowBackup=false). PIN không bao giờ ghi log.
 * Cần Android 9+ (BiometricPrompt của hệ thống, không thêm thư viện).
 */
final class Bio {
    private Bio() {}

    private static final String ALIAS = "rg_gate_pin", PREFS = "rg_bio", K_ON = "on", K_CT = "ct", K_IV = "iv";

    interface Done {
        /** pin: PIN đã giải mã (người gọi phải xoá mảng) hoặc null; err: lý do (null = người dùng huỷ) */
        void result(char[] pin, String err);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** máy có vân tay (sinh trắc học mạnh) đã đăng ký và Android 9+ */
    static boolean available(Context c) { return status(c) == OK; }

    /** lý do chưa dùng được vân tay (để hiện công tắc mờ + gợi ý đúng chỗ thiếu) */
    static final int OK = 0, OLD_ANDROID = 1, NO_HARDWARE = 2, NONE_ENROLLED = 3, UNAVAILABLE = 4;

    /** chỉ cho test giao diện (Robolectric không giả được "chưa đăng ký vân tay") */
    static Integer statusForTest;

    static int status(Context c) {
        if (statusForTest != null) return statusForTest;
        if (Build.VERSION.SDK_INT < 28) return OLD_ANDROID;
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                BiometricManager bm = c.getSystemService(BiometricManager.class);
                if (bm == null) return NO_HARDWARE;
                @SuppressWarnings("deprecation")
                int r = Build.VERSION.SDK_INT >= 30 ? bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) : bm.canAuthenticate();
                switch (r) {
                    case BiometricManager.BIOMETRIC_SUCCESS: return OK;
                    case BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE: return NO_HARDWARE;
                    case BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED: return NONE_ENROLLED;
                    default: return UNAVAILABLE;
                }
            }
            @SuppressWarnings("deprecation")
            android.hardware.fingerprint.FingerprintManager fm = c.getSystemService(android.hardware.fingerprint.FingerprintManager.class);
            if (fm == null || !fm.isHardwareDetected()) return NO_HARDWARE;
            return fm.hasEnrolledFingerprints() ? OK : NONE_ENROLLED;
        } catch (Exception e) {
            return UNAVAILABLE;
        }
    }

    /** chữ một dòng nói rõ thiếu gì (null khi dùng được) */
    static String missing(Context c, int st) {
        switch (st) {
            case OK: return null;
            case OLD_ANDROID: return c.getString(R.string.bio_need_android9);
            case NO_HARDWARE: return c.getString(R.string.bio_need_hw);
            case NONE_ENROLLED: return c.getString(R.string.bio_need_enrol);
            default: return c.getString(R.string.bio_need_unavail);
        }
    }

    /** Intent tới chỗ sửa (cài đặt vân tay/bảo mật của hệ thống), null nếu không sửa được (máy không có cảm biến) */
    static android.content.Intent fixIntent(int st) {
        if (st == NONE_ENROLLED) {
            if (Build.VERSION.SDK_INT >= 30) {
                android.content.Intent i = new android.content.Intent(android.provider.Settings.ACTION_BIOMETRIC_ENROLL);
                i.putExtra(android.provider.Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, BiometricManager.Authenticators.BIOMETRIC_STRONG);
                return i;
            }
            @SuppressWarnings("deprecation")
            String a = android.provider.Settings.ACTION_FINGERPRINT_ENROLL;
            return new android.content.Intent(a);
        }
        if (st == UNAVAILABLE) return new android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS);
        return null;
    }

    /** mở cài đặt vân tay; ROM không có màn đó thì mở Bảo mật */
    static void openFix(android.app.Activity a, int st) {
        android.content.Intent i = fixIntent(st);
        if (i == null) return;
        try {
            a.startActivity(i);
        } catch (Exception e) {
            try {
                a.startActivity(new android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS));
            } catch (Exception ignored) {
            }
        }
    }

    /** người dùng bật tuỳ chọn */
    static boolean wanted(Context c) { return prefs(c).getBoolean(K_ON, false); }

    /** đã lưu PIN (đã bật và đã xác nhận vân tay một lần) */
    static boolean enrolled(Context c) { return wanted(c) && prefs(c).contains(K_CT) && prefs(c).contains(K_IV); }

    static void setWanted(Context c, boolean on) {
        if (!on) { forget(c); prefs(c).edit().putBoolean(K_ON, false).apply(); }
        else prefs(c).edit().putBoolean(K_ON, true).apply();
    }

    /** xoá PIN đã lưu và khoá (vân tay mới, PIN sai, tắt tuỳ chọn). Tuỳ chọn bật vẫn giữ: lần nhập PIN tới lưu lại. */
    static void forget(Context c) {
        prefs(c).edit().remove(K_CT).remove(K_IV).apply();
        try {
            KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            ks.deleteEntry(ALIAS);
        } catch (Exception ignored) {
        }
    }

    private static SecretKey key(boolean create) throws Exception {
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
        if (Build.VERSION.SDK_INT >= 30) b.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG);
        else setValidity(b);
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        kg.init(b.build());
        return kg.generateKey();
    }

    @SuppressWarnings("deprecation")
    private static void setValidity(KeyGenParameterSpec.Builder b) {
        b.setUserAuthenticationValidityDurationSeconds(-1);   // -1: mỗi lần dùng phải xác thực (chỉ vân tay mở được)
    }

    /** Lưu PIN: hỏi vân tay để mở khoá, mã hoá, ghi bản mã. pin do người gọi xoá. done.result(null, null|lỗi). */
    static CancellationSignal enrol(android.app.Activity a, char[] pin, Done done) {
        final char[] p = pin.clone();
        Cipher ci;
        try {
            SecretKey k = key(true);
            ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.ENCRYPT_MODE, k);
        } catch (KeyPermanentlyInvalidatedException e) {
            forget(a);
            java.util.Arrays.fill(p, '\0');
            done.result(null, a.getString(R.string.bio_changed));
            return null;
        } catch (Exception e) {
            forget(a);
            java.util.Arrays.fill(p, '\0');
            done.result(null, a.getString(R.string.bio_err, e.getClass().getSimpleName()));
            return null;
        }
        final Context app = a.getApplicationContext();
        return prompt(a, ci, a.getString(R.string.bio_enrol_title), new Done() {
            // huỷ cũng báo bằng chữ: err == null chỉ có nghĩa là đã lưu
            @Override public void result(char[] unused, String err) {
                java.util.Arrays.fill(p, '\0');
                done.result(null, err != null ? err : app.getString(R.string.bio_cancelled));
            }
        }, c -> {
            byte[] b = new byte[p.length];
            for (int i = 0; i < p.length; i++) b[i] = (byte) p[i];   // giống Gate.unlock: mỗi ký tự 1 byte
            java.util.Arrays.fill(p, '\0');
            try {
                byte[] ct = c.doFinal(b);
                prefs(app).edit().putString(K_CT, Base64.encodeToString(ct, Base64.NO_WRAP))
                        .putString(K_IV, Base64.encodeToString(c.getIV(), Base64.NO_WRAP)).apply();
                done.result(null, null);
            } catch (Exception e) {
                done.result(null, app.getString(R.string.bio_err, e.getClass().getSimpleName()));
            } finally {
                java.util.Arrays.fill(b, (byte) 0);
            }
        });
    }

    /** Lấy PIN bằng vân tay. Khoá hỏng (vân tay mới) -> xoá, báo lỗi để người dùng nhập PIN. */
    static CancellationSignal unlock(android.app.Activity a, Done done) {
        Cipher ci;
        final byte[] ct;
        try {
            String s = prefs(a).getString(K_CT, null), iv = prefs(a).getString(K_IV, null);
            SecretKey k = key(false);
            if (s == null || iv == null || k == null) { forget(a); done.result(null, a.getString(R.string.bio_changed)); return null; }
            ct = Base64.decode(s, Base64.NO_WRAP);
            ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.DECRYPT_MODE, k, new GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)));
        } catch (KeyPermanentlyInvalidatedException e) {
            forget(a);
            done.result(null, a.getString(R.string.bio_changed));
            return null;
        } catch (Exception e) {
            forget(a);
            done.result(null, a.getString(R.string.bio_err, e.getClass().getSimpleName()));
            return null;
        }
        final Context app = a.getApplicationContext();
        return prompt(a, ci, a.getString(R.string.bio_unlock_title), done, c -> {
            byte[] b = null;
            try {
                b = c.doFinal(ct);
                char[] pin = new char[b.length];
                for (int i = 0; i < b.length; i++) pin[i] = (char) (b[i] & 0xff);
                done.result(pin, null);
            } catch (Exception e) {
                forget(app);
                done.result(null, app.getString(R.string.bio_changed));
            } finally {
                if (b != null) java.util.Arrays.fill(b, (byte) 0);
            }
        });
    }

    interface OnCipher { void run(Cipher c); }

    private static CancellationSignal prompt(android.app.Activity a, Cipher ci, String title, Done fail0, OnCipher ok0) {
        return prompt(a, ci, title, a.getString(R.string.bio_use_pin), fail0, ok0);
    }

    /**
     * Hộp vân tay của hệ thống. ci != null: khoá dùng-một-lần gắn vào lần xác thực này (ok nhận Cipher đã mở).
     * ci == null: chỉ xác thực (sinh trắc học mạnh) - khoá có thời hạn (TotpVault) dùng được vài giây sau đó; ok nhận null.
     */
    static CancellationSignal prompt(android.app.Activity a, Cipher ci, String title, String negative, Done fail0, OnCipher ok0) {
        // hệ thống có thể gọi cả nút phụ lẫn onAuthenticationError: chỉ nhận kết quả đầu tiên
        final boolean[] once = {false};
        final Done fail = (p, e) -> { if (!once[0]) { once[0] = true; fail0.result(p, e); } };
        final OnCipher ok = c -> { if (!once[0]) { once[0] = true; ok0.run(c); } };
        if (Build.VERSION.SDK_INT < 28) { fail.result(null, null); return null; }
        java.util.concurrent.Executor main = a.getMainExecutor();
        BiometricPrompt.Builder b = new BiometricPrompt.Builder(a).setTitle(title)
                .setNegativeButton(negative, main, (d, w) -> fail.result(null, null));
        if (Build.VERSION.SDK_INT >= 29) b.setConfirmationRequired(false);
        if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG);
        CancellationSignal cs = new CancellationSignal();
        BiometricPrompt.AuthenticationCallback cb = new BiometricPrompt.AuthenticationCallback() {
            @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) {
                if (ci == null) { ok.run(null); return; }
                BiometricPrompt.CryptoObject co = r.getCryptoObject();
                if (co == null || co.getCipher() == null) { fail.result(null, null); return; }
                ok.run(co.getCipher());
            }
            @Override public void onAuthenticationError(int code, CharSequence msg) {
                boolean user = code == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED || code == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        || code == 13 /* BIOMETRIC_ERROR_NEGATIVE_BUTTON (ẩn trong SDK) */;
                fail.result(null, user ? null : String.valueOf(msg));
            }
            // onAuthenticationFailed: vân tay không khớp, hệ thống tự cho thử lại
        };
        if (ci != null) b.build().authenticate(new BiometricPrompt.CryptoObject(ci), cs, main, cb);
        else b.build().authenticate(cs, main, cb);
        return cs;
    }
}
