package io.github.kduyxqlc.rootguard;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Đọc AndroidManifest.xml dạng nhị phân trong APK. Tự đọc vì Android từ chối phân tích đúng những APK không hợp máy (vd đòi Android mới hơn),
 * mà đó lại là lúc cần biết vì sao. Thuần Java, chỉ đọc, dữ liệu hỏng thì ném lỗi chứ không đọc quá giới hạn.
 */
final class Axml {
    static final class Tag {
        final String name;
        final int depth;
        final Map<String, String> at = new HashMap<>();   // khoá: tên thuộc tính ("name", "minSdkVersion"…)
        Tag(String n, int d) { name = n; depth = d; }
        String get(String k, String def) { return at.getOrDefault(k, def); }
        int num(String k, int def) { try { return (int) Long.parseLong(at.getOrDefault(k, "")); } catch (NumberFormatException e) { return def; } }
        boolean yes(String k, boolean def) { String v = at.get(k); return v == null ? def : v.equals("true") || v.equals("-1") || v.equals("1"); }
    }

    /** mã tài nguyên của Android -> tên: nhiều APK bỏ trống tên trong bảng chữ, chỉ còn mã */
    private static final Map<Integer, String> RES = new HashMap<>();
    static {
        Object[] r = {0x01010003, "name", 0x01010024, "value", 0x0101020c, "minSdkVersion", 0x01010270, "targetSdkVersion", 0x01010271, "maxSdkVersion", 0x0101021b, "versionCode",
                0x0101021c, "versionName", 0x01010281, "glEsVersion", 0x0101028e, "required", 0x01010591, "isSplitRequired", 0x0101064e, "requiredSplitTypes", 0x0101000f, "debuggable",
                0x01010010, "exported", 0x01010006, "permission", 0x01010026, "scheme", 0x01010028, "host", 0x01010001, "label"};
        for (int i = 0; i < r.length; i += 2) RES.put((Integer) r[i], (String) r[i + 1]);
    }

    static List<Tag> parse(byte[] d) {
        ByteBuffer b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        if (d.length < 8 || (b.getShort(0) & 0xffff) != 0x0003) throw new IllegalArgumentException("không phải manifest nhị phân");
        String[] str = new String[0];
        int[] res = new int[0];
        List<Tag> out = new ArrayList<>();
        int depth = 0, p = b.getShort(2) & 0xffff;
        while (p + 8 <= d.length) {
            int type = b.getShort(p) & 0xffff, head = b.getShort(p + 2) & 0xffff, size = b.getInt(p + 4);
            if (size < 8 || size > d.length - p) break;
            if (type == 0x0001) str = pool(b, p, size);
            else if (type == 0x0180) { res = new int[(size - head) / 4]; for (int i = 0; i < res.length; i++) res[i] = b.getInt(p + head + 4 * i); }
            else if (type == 0x0102) {
                int e = p + head;
                Tag t = new Tag(at(str, b.getInt(e + 4)), depth++);
                int start = b.getShort(e + 8) & 0xffff, each = b.getShort(e + 10) & 0xffff, n = b.getShort(e + 12) & 0xffff;
                for (int i = 0; i < n && each >= 20; i++) {
                    int a = e + start + i * each;
                    if (a + 20 > p + size) break;
                    int ni = b.getInt(a + 4), raw = b.getInt(a + 8), vt = b.get(a + 15) & 0xff, v = b.getInt(a + 16);
                    String k = ni >= 0 && ni < res.length && RES.containsKey(res[ni]) ? RES.get(res[ni]) : at(str, ni);
                    t.at.put(k, vt == 3 ? at(str, v) : vt == 0x12 ? String.valueOf(v != 0) : raw >= 0 ? at(str, raw) : vt == 1 ? "@" + Integer.toHexString(v) : String.valueOf(v));
                }
                out.add(t);
                if (out.size() > 50000) break;
            } else if (type == 0x0103) depth--;
            p += size;
        }
        if (out.isEmpty()) throw new IllegalArgumentException("manifest trống");
        return out;
    }
    private static String at(String[] s, int i) { return i >= 0 && i < s.length ? s[i] : ""; }

    private static String[] pool(ByteBuffer b, int p, int size) {
        int n = b.getInt(p + 8), flags = b.getInt(p + 16), data = p + b.getInt(p + 20), off = p + (b.getShort(p + 2) & 0xffff);
        if (n < 0 || n > size / 4) throw new IllegalArgumentException("bảng chữ hỏng");
        String[] s = new String[n];
        boolean u8 = (flags & 0x100) != 0;
        for (int i = 0; i < n; i++) {
            try {
                int q = data + b.getInt(off + 4 * i);
                if (u8) {
                    q += (b.get(q) & 0x80) != 0 ? 2 : 1;
                    int l = b.get(q++) & 0xff;
                    if ((l & 0x80) != 0) l = (l & 0x7f) << 8 | b.get(q++) & 0xff;
                    s[i] = new String(b.array(), q, l, StandardCharsets.UTF_8);
                } else {
                    int l = b.getShort(q) & 0xffff; q += 2;
                    if ((l & 0x8000) != 0) { l = (l & 0x7fff) << 16 | b.getShort(q) & 0xffff; q += 2; }
                    s[i] = new String(b.array(), q, Math.multiplyExact(l, 2), StandardCharsets.UTF_16LE);
                }
            } catch (RuntimeException e) { s[i] = ""; }
        }
        return s;
    }
}
