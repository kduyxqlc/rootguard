package io.github.kduyxqlc.rootguard;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Mã dùng một lần TOTP (RFC 6238) giống RootGuardK: HMAC-SHA1, 6 chữ số, chu kỳ 30 giây.
 * Thuần Java (không phụ thuộc Android) để kiểm thử trên JVM. Không ghi log, người gọi xoá mảng khoá.
 */
final class Totp {
    private Totp() {}

    static final int PERIOD = 30;
    /** RootGuardK nhận khoá 10..32 byte */
    static final int MIN_KEY = 10, MAX_KEY = 32;

    /** mã 6 số của bước step (= giây unix / 30) */
    static int code(byte[] key, long step) {
        byte[] msg = new byte[8];
        for (int i = 7; i >= 0; i--) { msg[i] = (byte) step; step >>>= 8; }
        byte[] h = null;
        try {
            Mac m = Mac.getInstance("HmacSHA1");
            m.init(new SecretKeySpec(key, "HmacSHA1"));
            h = m.doFinal(msg);
            int o = h[h.length - 1] & 0xf;
            int bin = ((h[o] & 0x7f) << 24) | ((h[o + 1] & 0xff) << 16) | ((h[o + 2] & 0xff) << 8) | (h[o + 3] & 0xff);
            return bin % 1000000;
        } catch (Exception e) {
            throw new IllegalStateException("HmacSHA1");
        } finally {
            if (h != null) java.util.Arrays.fill(h, (byte) 0);
        }
    }

    static String fmt(int code) {
        String s = Integer.toString(code);
        while (s.length() < 6) s = "0" + s;
        return s;
    }

    static long stepAt(long unixMillis) { return Math.floorDiv(unixMillis, PERIOD * 1000L); }

    /**
     * Chọn bước để tạo mã. RootGuardK nhận bước hiện tại ±1 nhưng không nhận lại bước đã dùng, nên lần mở thứ hai
     * trong cùng 30 giây phải dùng bước kế tiếp; quá +1 thì phải chờ. Trả bước dùng được, hoặc -(số giây phải chờ)
     * (luôn &lt; 0) nếu chưa có bước hợp lệ. lastUsed: bước app đã dùng thành công gần nhất (-1 nếu chưa có).
     */
    static long pickStep(long nowMillis, long lastUsed) {
        long now = stepAt(nowMillis);
        if (lastUsed < now) return now;
        if (lastUsed == now) return now + 1;
        // lastUsed >= now+1: chờ tới khi bước hiện tại là lastUsed (khi đó lastUsed+1 = now+1 hợp lệ)
        long waitMs = lastUsed * PERIOD * 1000L - nowMillis;
        return -Math.max(1, (waitMs + 999) / 1000);
    }

    /** số giây còn lại của bước hiện tại */
    static int secondsLeft(long nowMillis) {
        return (int) (PERIOD - Math.floorMod(nowMillis / 1000, (long) PERIOD));
    }

    /** "a1b2…" -&gt; byte; null nếu sai định dạng hoặc độ dài khoá không hợp lệ */
    static byte[] fromHex(CharSequence s) {
        if (s == null || s.length() % 2 != 0) return null;
        byte[] b = new byte[s.length() / 2];
        for (int i = 0; i < b.length; i++) {
            int hi = Character.digit(s.charAt(2 * i), 16), lo = Character.digit(s.charAt(2 * i + 1), 16);
            if (hi < 0 || lo < 0) { java.util.Arrays.fill(b, (byte) 0); return null; }
            b[i] = (byte) (hi << 4 | lo);
        }
        if (b.length < MIN_KEY || b.length > MAX_KEY) { java.util.Arrays.fill(b, (byte) 0); return null; }
        return b;
    }

    static char[] toHex(byte[] b) {
        char[] c = new char[b.length * 2];
        for (int i = 0; i < b.length; i++) {
            c[2 * i] = Character.forDigit((b[i] >> 4) & 15, 16);
            c[2 * i + 1] = Character.forDigit(b[i] & 15, 16);
        }
        return c;
    }

    /** Base32 (RFC 4648, bỏ qua dấu cách/gạch/=, không phân biệt hoa thường) -&gt; byte; null nếu sai */
    static byte[] fromBase32(CharSequence s) {
        if (s == null) return null;
        byte[] out = new byte[s.length() * 5 / 8 + 1];
        int n = 0, buf = 0, bits = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            int v;
            if (ch >= 'A' && ch <= 'Z') v = ch - 'A';
            else if (ch >= 'a' && ch <= 'z') v = ch - 'a';
            else if (ch >= '2' && ch <= '7') v = ch - '2' + 26;
            else if (ch == ' ' || ch == '-' || ch == '=') continue;
            else { java.util.Arrays.fill(out, (byte) 0); return null; }
            buf = (buf << 5) | v;
            bits += 5;
            if (bits >= 8) { bits -= 8; out[n++] = (byte) (buf >> bits); }
        }
        buf = 0;
        byte[] k = java.util.Arrays.copyOf(out, n);
        java.util.Arrays.fill(out, (byte) 0);
        if (k.length < MIN_KEY || k.length > MAX_KEY) { java.util.Arrays.fill(k, (byte) 0); return null; }
        return k;
    }
}
