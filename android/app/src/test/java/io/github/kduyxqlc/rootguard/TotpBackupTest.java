package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import org.junit.Test;

/** TOTP (RFC 6238) và tệp sao lưu .rgbak - JVM thuần, không cần Android. */
public class TotpBackupTest {
    private static final byte[] RFC = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    @Test
    public void rfc6238Sha1() {
        long[] t = {59L, 1111111109L, 1111111111L, 1234567890L, 2000000000L, 20000000000L};
        String[] c = {"287082", "081804", "050471", "005924", "279037", "353130"};
        for (int i = 0; i < t.length; i++) assertEquals(c[i], Totp.fmt(Totp.code(RFC, Totp.stepAt(t[i] * 1000))));
    }

    @Test
    public void base32AndHex() {
        // "12345678901234567890" = GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ
        assertArrayEquals(RFC, Totp.fromBase32("GEZD GNBV GY3T QOJQ gezd-gnbv-gy3t-qojq"));
        assertArrayEquals(RFC, Totp.fromHex(new String(Totp.toHex(RFC))));
        assertNull(Totp.fromBase32("GEZD1"));
        assertNull(Totp.fromBase32("GEZDGNBV"));          // 5 byte: quá ngắn cho RootGuardK
        assertNull(Totp.fromHex("zz" + "00".repeat(10)));
        assertNull(Totp.fromHex("00".repeat(33)));         // quá dài
    }

    @Test
    public void pickStep() {
        long now = 1_000_000_020_000L, st = Totp.stepAt(now);
        assertEquals(st, Totp.pickStep(now, -1));
        assertEquals(st, Totp.pickStep(now, st - 1));
        assertEquals(st + 1, Totp.pickStep(now, st));      // mở lần 2 trong cùng 30 giây: bước kế
        long w = Totp.pickStep(now, st + 1);               // đã dùng cả bước kế: phải chờ
        assertTrue(w < 0 && -w >= 1 && -w <= 30);
        assertEquals(st + 1, Totp.pickStep((st + 1) * 30_000L, st + 1) - 1);
    }

    @Test
    public void pbkdf2Vectors() {
        byte[] p = "password".getBytes(StandardCharsets.US_ASCII), s = "salt".getBytes(StandardCharsets.US_ASCII);
        assertEquals("120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b", new String(Totp.toHex(Backup.pbkdf2(p, s, 1, 32))));
        assertEquals("c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a", new String(Totp.toHex(Backup.pbkdf2(p, s, 4096, 32))));
    }

    private static Backup.Data data(boolean pin) {
        Backup.Data d = new Backup.Data();
        d.key = RFC.clone();
        d.mode = "pin+totp";
        d.created = 1766200000L;
        if (pin) d.pin = "Ab12cd34".toCharArray();
        return d;
    }

    @Test
    public void roundTrip() throws Exception {
        byte[] f = Backup.encrypt(data(false), "mật khẩu dài 1".toCharArray(), Backup.MIN_ITERS, new SecureRandom());
        assertEquals('R', f[0]);
        // NFC: chữ "ậ" gõ kiểu tổ hợp (a + dấu mũ + dấu nặng) vẫn mở được
        String decomposed = java.text.Normalizer.normalize("mật khẩu dài 1", java.text.Normalizer.Form.NFD);
        Backup.Data d = Backup.decrypt(f, decomposed.toCharArray());
        assertArrayEquals(RFC, d.key);
        assertEquals("pin+totp", d.mode);
        assertEquals(1766200000L, d.created);
        assertNull(d.pin);

        f = Backup.encrypt(data(true), "passphrase!".toCharArray(), Backup.MIN_ITERS, new SecureRandom());
        d = Backup.decrypt(f, "passphrase!".toCharArray());
        assertArrayEquals("Ab12cd34".toCharArray(), d.pin);
        d.wipe();
        assertNull(d.key);
    }

    @Test
    public void wrongPassAndTamper() throws Exception {
        byte[] f = Backup.encrypt(data(true), "correct horse".toCharArray(), Backup.MIN_ITERS, new SecureRandom());
        try { Backup.decrypt(f, "correct hors3".toCharArray()); fail(); } catch (Backup.BadPass expected) { }
        for (int i : new int[]{12, 30, Backup.HEAD + 1, f.length - 1}) {   // salt, iv, bản mã, thẻ GCM
            byte[] t = f.clone();
            t[i] ^= 1;
            try { Backup.decrypt(t, "correct horse".toCharArray()); fail("tamper " + i); } catch (Backup.BadPass expected) { }
        }
        byte[] t = f.clone();
        t[9] ^= 1;   // số vòng (AAD): hoặc bị chặn vì ngoài khoảng, hoặc GCM bắt
        try { Backup.decrypt(t, "correct horse".toCharArray()); fail(); } catch (Backup.BadPass | Backup.BadFile expected) { }
        t = f.clone();
        t[0] = 'X';
        try { Backup.decrypt(t, "correct horse".toCharArray()); fail(); } catch (Backup.BadFile expected) { }
        t = f.clone();
        t[6] = 0x7f;  // 2 tỉ vòng: từ chối ngay, không treo
        try { Backup.decrypt(t, "correct horse".toCharArray()); fail(); } catch (Backup.BadFile expected) { }
        try { Backup.decrypt(java.util.Arrays.copyOf(f, 20), "x".toCharArray()); fail(); } catch (Backup.BadFile expected) { }
        try { Backup.encrypt(data(false), "short".toCharArray()); fail(); } catch (Backup.BadFile expected) { }
    }

    @Test
    public void defaultItersAndStrength() throws Exception {
        assertTrue(Backup.ITERS >= 200_000);
        byte[] f = Backup.encrypt(data(false), "abcdefgh".toCharArray());
        assertEquals(Backup.ITERS, (f[6] & 0xff) << 24 | (f[7] & 0xff) << 16 | (f[8] & 0xff) << 8 | (f[9] & 0xff));
        assertEquals(0, Backup.strength("abc"));
        assertEquals(1, Backup.strength("abcdefgh"));
        assertEquals(2, Backup.strength("abcdef1234"));
        assertEquals(3, Backup.strength("Abcdef12!xyz"));
        assertTrue(Backup.fileName(0).matches("RootGuard_backup_\\d{4}-\\d{2}-\\d{2}\\.rgbak"));
    }
}
