package io.github.kduyxqlc.rootguard;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** Kho lỗi đã biết (assets/kho-loi.json, dữ liệu riêng của kduyxqlc, xem assets/KHO-LOI.txt). Tra theo dấu hiệu trong log, hoặc theo câu hỏi. */
final class KhoLoi {
    static final class Loi {
        String ma, ten, vi, chac, gap, nut;
        final List<String> sua = new ArrayList<>(), chung = new ArrayList<>();
        Pattern rx;
        int hang() { return "chac".equals(chac) ? 0 : "thuong".equals(chac) ? 1 : 2; }
    }
    private static KhoLoi one;
    final Map<String, Loi> loi = new LinkedHashMap<>();
    final Hoi hoi;

    KhoLoi(String json, byte[] model) throws Exception {
        JSONArray a = new JSONObject(json).getJSONArray("loi");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Loi l = new Loi();
            l.ma = o.getString("ma");
            l.ten = o.getString("ten");
            l.vi = o.getString("nguyen_nhan");
            l.chac = o.getString("chac_chan");
            l.gap = o.getString("gap_o");
            l.nut = o.optString("nut");
            JSONArray s = o.getJSONArray("cach_sua");
            for (int k = 0; k < s.length(); k++) l.sua.add(s.getString(k));
            s = o.optJSONArray("chung_voi");
            for (int k = 0; s != null && k < s.length(); k++) l.chung.add(s.getString(k));
            if (o.has("dau_hieu")) l.rx = Pattern.compile(o.getString("dau_hieu"));
            loi.put(l.ma, l);
        }
        hoi = new Hoi(model);
    }

    static synchronized KhoLoi get(Context c) throws Exception {
        if (one == null) one = new KhoLoi(new String(read(c, "kho-loi.json"), StandardCharsets.UTF_8), read(c, "nhan-cau-hoi.bin"));
        return one;
    }
    private static byte[] read(Context c, String n) throws Exception {
        try (InputStream i = c.getAssets().open(n)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[65536];
            for (int k; (k = i.read(b)) > 0; ) o.write(b, 0, k);
            return o.toByteArray();
        }
    }

    /** lỗi có dấu hiệu trong chữ này: chắc trước, rồi tới gần cuối log nhất. Lỗi chung bị bỏ khi đã có lỗi cụ thể hơn. */
    List<Loi> tim(String text, int max) {
        Map<Loi, Integer> hit = new LinkedHashMap<>();
        if (text == null) return new ArrayList<>();
        String[] ls = text.split("\n");
        for (int i = Math.max(0, ls.length - 8000); i < ls.length; i++) {
            String x = ls[i].length() > 2000 ? ls[i].substring(0, 2000) : ls[i];
            if (x.trim().length() < 6) continue;
            for (Loi l : loi.values()) if (l.rx != null && l.rx.matcher(x).find()) hit.put(l, i);
        }
        List<Loi> r = new ArrayList<>(hit.keySet());
        for (Loi l : hit.keySet()) for (String c : l.chung) r.remove(loi.get(c));
        r.sort((x, y) -> x.hang() != y.hang() ? x.hang() - y.hang() : hit.get(y) - hit.get(x));
        return r.size() > max ? new ArrayList<>(r.subList(0, max)) : r;
    }
}
