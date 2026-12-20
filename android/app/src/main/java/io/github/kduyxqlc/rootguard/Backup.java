package io.github.kduyxqlc.rootguard;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Tệp sao lưu khoá (.rgbak): khoá TOTP (+ chế độ cổng, + PIN nếu người dùng chọn) mã hoá bằng mật khẩu sao lưu.
 * PBKDF2-HMAC-SHA256 (salt ngẫu nhiên 16 byte, số vòng ghi trong tệp) -&gt; AES-256-GCM, phần đầu tệp là AAD
 * (sửa bất kỳ byte nào cũng bị phát hiện). Thuần Java để kiểm thử trên JVM.
 *
 * <pre>
 * "RGBK" | ver=1 | kdf=1 (PBKDF2-HMAC-SHA256) | vòng (u32 BE) | salt[16] | iv[12] | bản mã + thẻ GCM 16 byte
 * bản rõ: các dòng ASCII "khoá=giá trị\n": v=1, totp=&lt;hex&gt;, mode=pin|totp|pin+totp, t=&lt;giây unix&gt;, [pin=&lt;hex&gt;]
 * </pre>
 * PBKDF2 tự viết trên Mac HmacSHA256 với mật khẩu UTF-8 (đã chuẩn hoá NFC) để kết quả giống nhau trên mọi máy.
 */
final class Backup {
    private Backup() {}

    static final byte[] MAGIC = {'R', 'G', 'B', 'K'};
    static final int VERSION = 1, KDF_PBKDF2_SHA256 = 1, ITERS = 310_000, MIN_ITERS = 100_000, MAX_ITERS = 5_000_000;
    static final int HEAD = 4 + 1 + 1 + 4 + 16 + 12, MAX_FILE = 16 * 1024, MIN_PASS = 8;
    static final String EXT = ".rgbak", MIME = "application/octet-stream";

    /** nội dung sao lưu; wipe() xoá khoá và PIN */
    static final class Data {
        byte[] key;
        char[] pin;      // null = không kèm PIN
        String mode;     // pin | totp | pin+totp | null
        long created;

        void wipe() {
            if (key != null) Arrays.fill(key, (byte) 0);
            if (pin != null) Arrays.fill(pin, '\0');
            key = null;
            pin = null;
        }
    }

    static final class BadFile extends Exception { BadFile(String m) { super(m); } }
    /** sai mật khẩu hoặc tệp bị sửa (GCM không phân biệt được hai trường hợp) */
    static final class BadPass extends Exception { BadPass() { super("pass"); } }

    /** độ mạnh mật khẩu: 0 = quá ngắn, 1 = yếu, 2 = khá, 3 = mạnh */
    static int strength(CharSequence p) {
        if (p == null || p.length() < MIN_PASS) return 0;
        int cls = 0;
        boolean lo = false, up = false, dg = false, ot = false;
        for (int i = 0; i < p.length(); i++) {
            char c = p.charAt(i);
            if (Character.isLowerCase(c)) lo = true;
            else if (Character.isUpperCase(c)) up = true;
            else if (Character.isDigit(c)) dg = true;
            else ot = true;
        }
        cls = (lo ? 1 : 0) + (up ? 1 : 0) + (dg ? 1 : 0) + (ot ? 1 : 0);
        int n = p.length();
        if (n >= 16 && cls >= 2 || n >= 12 && cls >= 3) return 3;
        if (n >= 10 && cls >= 2 || n >= 14) return 2;
        return 1;
    }

    static byte[] encrypt(Data d, char[] pass) throws Exception { return encrypt(d, pass, ITERS, new SecureRandom()); }

    static byte[] encrypt(Data d, char[] pass, int iters, SecureRandom rnd) throws Exception {
        if (d == null || d.key == null || d.key.length < Totp.MIN_KEY || d.key.length > Totp.MAX_KEY) throw new BadFile("key");
        if (pass == null || pass.length < MIN_PASS) throw new BadFile("pass");
        byte[] head = new byte[HEAD];
        System.arraycopy(MAGIC, 0, head, 0, 4);
        head[4] = VERSION;
        head[5] = KDF_PBKDF2_SHA256;
        head[6] = (byte) (iters >>> 24); head[7] = (byte) (iters >>> 16); head[8] = (byte) (iters >>> 8); head[9] = (byte) iters;
        byte[] salt = new byte[16], iv = new byte[12];
        rnd.nextBytes(salt);
        rnd.nextBytes(iv);
        System.arraycopy(salt, 0, head, 10, 16);
        System.arraycopy(iv, 0, head, 26, 12);
        byte[] plain = plain(d), k = derive(pass, salt, iters);
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(k, "AES"), new GCMParameterSpec(128, iv));
            c.updateAAD(head);
            byte[] ct = c.doFinal(plain);
            byte[] out = Arrays.copyOf(head, HEAD + ct.length);
            System.arraycopy(ct, 0, out, HEAD, ct.length);
            return out;
        } finally {
            Arrays.fill(plain, (byte) 0);
            Arrays.fill(k, (byte) 0);
        }
    }

    static Data decrypt(byte[] f, char[] pass) throws BadFile, BadPass {
        if (f == null || f.length < HEAD + 16 || f.length > MAX_FILE) throw new BadFile("size");
        for (int i = 0; i < 4; i++) if (f[i] != MAGIC[i]) throw new BadFile("magic");
        if (f[4] != VERSION) throw new BadFile("version");
        if (f[5] != KDF_PBKDF2_SHA256) throw new BadFile("kdf");
        int iters = (f[6] & 0xff) << 24 | (f[7] & 0xff) << 16 | (f[8] & 0xff) << 8 | (f[9] & 0xff);
        // phần đầu bị sửa thành số vòng quá lớn: không để treo máy (GCM vẫn bắt được sửa đổi sau đó)
        if (iters < MIN_ITERS || iters > MAX_ITERS) throw new BadFile("iters");
        byte[] salt = Arrays.copyOfRange(f, 10, 26), iv = Arrays.copyOfRange(f, 26, 38);
        byte[] k = derive(pass, salt, iters), plain = null;
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(k, "AES"), new GCMParameterSpec(128, iv));
            c.updateAAD(f, 0, HEAD);
            try {
                plain = c.doFinal(f, HEAD, f.length - HEAD);
            } catch (javax.crypto.AEADBadTagException e) {
                throw new BadPass();
            }
            return parse(plain);
        } catch (BadPass | BadFile e) {
            throw e;
        } catch (Exception e) {
            throw new BadFile(e.getClass().getSimpleName());
        } finally {
            Arrays.fill(k, (byte) 0);
            if (plain != null) Arrays.fill(plain, (byte) 0);
        }
    }

    private static byte[] plain(Data d) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        put(o, "v=1\ntotp=");
        char[] h = Totp.toHex(d.key);
        for (char c : h) o.write(c);
        Arrays.fill(h, '\0');
        o.write('\n');
        if (d.mode != null && d.mode.matches("pin|totp|pin\\+totp")) put(o, "mode=" + d.mode + "\n");
        put(o, "t=" + (d.created > 0 ? d.created : System.currentTimeMillis() / 1000) + "\n");
        if (d.pin != null && d.pin.length > 0) {
            put(o, "pin=");
            for (char c : d.pin) { int b = c & 0xff; o.write(Character.forDigit(b >> 4, 16)); o.write(Character.forDigit(b & 15, 16)); }
            o.write('\n');
        }
        byte[] r = o.toByteArray();
        // ByteArrayOutputStream giữ mảng nội bộ: ghi đè bằng số 0 cùng độ dài rồi bỏ
        o.reset();
        o.write(new byte[r.length], 0, r.length);
        return r;
    }

    private static void put(ByteArrayOutputStream o, String s) {
        byte[] b = s.getBytes(StandardCharsets.US_ASCII);
        o.write(b, 0, b.length);
    }

    private static Data parse(byte[] p) throws BadFile {
        Data d = new Data();
        int i = 0;
        boolean v1 = false;
        while (i < p.length) {
            int e = i;
            while (e < p.length && p[e] != '\n') e++;
            int eq = i;
            while (eq < e && p[eq] != '=') eq++;
            if (eq < e) {
                String k = new String(p, i, eq - i, StandardCharsets.US_ASCII);
                int vs = eq + 1, vl = e - vs;
                switch (k) {
                    case "v": v1 = vl == 1 && p[vs] == '1'; break;
                    case "totp": {
                        char[] h = new char[vl];
                        for (int j = 0; j < vl; j++) h[j] = (char) (p[vs + j] & 0xff);
                        d.key = Totp.fromHex(java.nio.CharBuffer.wrap(h));
                        Arrays.fill(h, '\0');
                        break;
                    }
                    case "mode": {
                        String m = new String(p, vs, vl, StandardCharsets.US_ASCII);
                        if (m.matches("pin|totp|pin\\+totp")) d.mode = m;
                        break;
                    }
                    case "t":
                        try { d.created = Long.parseLong(new String(p, vs, vl, StandardCharsets.US_ASCII)); } catch (Exception ignored) { }
                        break;
                    case "pin": {
                        if (vl % 2 != 0 || vl == 0 || vl > 128) break;
                        char[] pin = new char[vl / 2];
                        boolean ok = true;
                        for (int j = 0; j < pin.length; j++) {
                            int hi = Character.digit(p[vs + 2 * j], 16), lo = Character.digit(p[vs + 2 * j + 1], 16);
                            if (hi < 0 || lo < 0) { ok = false; break; }
                            pin[j] = (char) (hi << 4 | lo);
                        }
                        if (ok) d.pin = pin; else Arrays.fill(pin, '\0');
                        break;
                    }
                    default: break;   // khoá lạ của bản sau: bỏ qua
                }
            }
            i = e + 1;
        }
        if (!v1 || d.key == null) { d.wipe(); throw new BadFile("content"); }
        return d;
    }

    /** PBKDF2-HMAC-SHA256, 32 byte. Mật khẩu: chuẩn hoá NFC (bàn phím tiếng Việt gõ dấu kiểu tổ hợp hoặc dựng sẵn) rồi UTF-8. */
    static byte[] derive(char[] pass, byte[] salt, int iters) {
        String n = java.text.Normalizer.normalize(java.nio.CharBuffer.wrap(pass), java.text.Normalizer.Form.NFC);
        byte[] pw = n.getBytes(StandardCharsets.UTF_8);
        try {
            return pbkdf2(pw, salt, iters, 32);
        } finally {
            Arrays.fill(pw, (byte) 0);
        }
    }

    static byte[] pbkdf2(byte[] pw, byte[] salt, int iters, int len) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            // khoá HMAC rỗng không hợp lệ với SecretKeySpec: mật khẩu luôn ≥ 8 ký tự nên không xảy ra
            mac.init(new SecretKeySpec(pw, "HmacSHA256"));
            int hl = mac.getMacLength(), blocks = (len + hl - 1) / hl;
            byte[] out = new byte[len], u = new byte[hl], t = new byte[hl];
            for (int b = 1; b <= blocks; b++) {
                mac.update(salt);
                mac.update(new byte[]{(byte) (b >>> 24), (byte) (b >>> 16), (byte) (b >>> 8), (byte) b});
                mac.doFinal(u, 0);
                System.arraycopy(u, 0, t, 0, hl);
                for (int i = 1; i < iters; i++) {
                    mac.update(u);
                    mac.doFinal(u, 0);
                    for (int j = 0; j < hl; j++) t[j] ^= u[j];
                }
                System.arraycopy(t, 0, out, (b - 1) * hl, Math.min(hl, len - (b - 1) * hl));
            }
            Arrays.fill(u, (byte) 0);
            Arrays.fill(t, (byte) 0);
            return out;
        } catch (Exception e) {
            throw new IllegalStateException("pbkdf2");
        }
    }

    /** tên tệp gợi ý: RootGuard_backup_2026-12-20.rgbak */
    static String fileName(long millis) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT);
        return "RootGuard_backup_" + f.format(new java.util.Date(millis)) + EXT;
    }
}
