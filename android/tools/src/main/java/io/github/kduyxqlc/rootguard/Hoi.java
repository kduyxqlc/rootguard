package io.github.kduyxqlc.rootguard;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Bộ nhận câu hỏi: chữ người dùng gõ -> mã trong kho lỗi. Mô hình tuyến tính nhỏ, chạy trong app, không mạng. Không tự viết câu trả lời.
 *  Cách tách chữ và băm phải giống hệt huan-luyen.py của kho rootguard-loi (ToolsTest so điểm từng câu). Thuần Java. */
final class Hoi {
    static final String KHONG_BIET = "KH-00";
    static final class Goi { final String ma; final float diem; Goi(String m, float d) { ma = m; diem = d; } }

    final float nguong;
    private final int o, n;
    private final float thang;
    private final String[] lop;
    private final float[] b;
    private final byte[] q;

    Hoi(byte[] f) {
        ByteBuffer x = ByteBuffer.wrap(f).order(ByteOrder.LITTLE_ENDIAN);
        byte[] m = new byte[4];
        x.get(m);
        if (!Arrays.equals(m, "RGH1".getBytes(StandardCharsets.US_ASCII))) throw new IllegalArgumentException("RGH1");
        o = x.getShort() & 0xffff;
        n = x.getShort() & 0xffff;
        thang = x.getFloat();
        nguong = x.getFloat();
        lop = new String[n];
        byte[] t = new byte[8];
        for (int i = 0; i < n; i++) { x.get(t); lop[i] = new String(t, StandardCharsets.US_ASCII).replace("\0", ""); }
        b = new float[n];
        for (int i = 0; i < n; i++) b[i] = x.getFloat();
        q = new byte[o * n];
        x.get(q);
    }

    static String gon(String s) {
        s = Normalizer.normalize(s.toLowerCase(Locale.ROOT).replace('đ', 'd'), Normalizer.Form.NFD);
        StringBuilder r = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x300 && c <= 0x36f) continue;
            if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') r.append(c);
            else if (r.length() > 0 && r.charAt(r.length() - 1) != ' ') r.append(' ');
        }
        return r.toString().trim();
    }
    private void add(Map<Integer, Float> d, String k, float v) {
        int h = 0x811C9DC5;
        for (int i = 0; i < k.length(); i++) h = (h ^ k.charAt(i)) * 16777619;   // chỉ còn a-z, 0-9, dấu cách, _
        d.merge(Integer.remainderUnsigned(h ^ h >>> 15, o), v, Float::sum);
    }

    /** nhiều nhất trước */
    List<Goi> hoi(String s) {
        Map<Integer, Float> d = new HashMap<>();
        String g = gon(s.length() > 2000 ? s.substring(0, 2000) : s);
        String[] w = g.isEmpty() ? new String[0] : g.split(" ");
        int m = Math.min(60, w.length);
        for (int i = 0; i < m; i++) {
            add(d, "w" + w[i], 1);
            if (i + 1 < m) add(d, "b" + w[i] + " " + w[i + 1], 1);
            String t = "_" + (w[i].length() > 24 ? w[i].substring(0, 24) : w[i]) + "_";
            for (int k = 3; k <= 4; k++) for (int j = 0; j + k <= t.length(); j++) add(d, "c" + t.substring(j, j + k), 0.35f);
        }
        double sum = 0;
        for (float v : d.values()) sum += v;          // căn bậc hai rồi chuẩn hoá: tổng bình phương = tổng giá trị
        double norm = sum > 0 ? Math.sqrt(sum) : 1;
        double[] z = new double[n];
        for (int i = 0; i < n; i++) z[i] = b[i];
        for (Map.Entry<Integer, Float> e : d.entrySet()) {
            double v = Math.sqrt(e.getValue()) / norm * thang;
            int at = e.getKey() * n;
            for (int i = 0; i < n; i++) z[i] += q[at + i] * v;
        }
        double top = Double.NEGATIVE_INFINITY, all = 0;
        for (double v : z) top = Math.max(top, v);
        for (int i = 0; i < n; i++) all += z[i] = Math.exp(z[i] - top);
        List<Goi> r = new ArrayList<>();
        for (int i = 0; i < n; i++) r.add(new Goi(lop[i], (float) (z[i] / all)));
        r.sort((x, y) -> Float.compare(y.diem, x.diem));
        return r;
    }
}
