package io.github.kduyxqlc.rootguard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Đọc thông tin phần cứng thô thành chữ dễ hiểu. Thuần Java để thử được bằng test. */
final class Chip {
    private Chip() {}

    private static final Map<String, String> TEN = new HashMap<>(), LOI = new HashMap<>();
    private static void t(String s) { for (String x : s.split(";")) { String[] f = x.split("=", 2); TEN.put(f[0], f[1]); } }
    static {
        t("SM8150=Snapdragon 855 · 7 nm;SM8250=Snapdragon 865 / 870 · 7 nm;SM8350=Snapdragon 888 · 5 nm;SM8450=Snapdragon 8 Gen 1 · 4 nm;SM8475=Snapdragon 8+ Gen 1 · 4 nm;"
                + "SM8550=Snapdragon 8 Gen 2 · 4 nm;SM8650=Snapdragon 8 Gen 3 · 4 nm;SM8750=Snapdragon 8 Elite · 3 nm;SM8850=Snapdragon 8 Elite Gen 5 · 3 nm;SM8635=Snapdragon 8s Gen 3 · 4 nm;"
                + "SM8735=Snapdragon 8s Gen 4 · 4 nm;SM7475=Snapdragon 7+ Gen 2 · 4 nm;SM7675=Snapdragon 7+ Gen 3 · 4 nm;SM7325=Snapdragon 778G · 6 nm;SM7250=Snapdragon 765G · 7 nm;SM6225=Snapdragon 680 · 6 nm;SM6375=Snapdragon 695 · 6 nm");
        t("MT6893=Dimensity 1200 · 6 nm;MT6895=Dimensity 8100 · 5 nm;MT6897=Dimensity 8300 · 4 nm;MT6899=Dimensity 8400 · 4 nm;MT6983=Dimensity 9000 · 4 nm;MT6985=Dimensity 9200 · 4 nm;"
                + "MT6989=Dimensity 9300 · 4 nm;MT6991=Dimensity 9400 · 3 nm;MT6993=Dimensity 9500 · 3 nm;MT6785=Helio G90 / G95 · 12 nm;MT6789=Helio G99 · 6 nm");
        // tên mã nền tảng, khi máy không nói số hiệu chip
        t("msmnile=Snapdragon 855 · 7 nm;kona=Snapdragon 865 / 870 · 7 nm;lahaina=Snapdragon 888 · 5 nm;taro=Snapdragon 8 Gen 1 / 8+ Gen 1 · 4 nm;kalama=Snapdragon 8 Gen 2 · 4 nm;"
                + "pineapple=Snapdragon 8 Gen 3 · 4 nm;sun=Snapdragon 8 Elite · 3 nm;canoe=Snapdragon 8 Elite Gen 5 · 3 nm");
        for (String x : ("41d03=Cortex-A53;41d04=Cortex-A35;41d05=Cortex-A55;41d07=Cortex-A57;41d08=Cortex-A72;41d09=Cortex-A73;41d0a=Cortex-A75;41d0b=Cortex-A76;41d0d=Cortex-A77;41d41=Cortex-A78;41d44=Cortex-X1;"
                + "41d46=Cortex-A510;41d47=Cortex-A710;41d48=Cortex-X2;41d4d=Cortex-A715;41d4e=Cortex-X3;41d80=Cortex-A520;41d81=Cortex-A720;41d82=Cortex-X4;41d85=Cortex-X925;41d87=Cortex-A725;"
                + "51802=Kryo 3xx Gold;51803=Kryo 3xx Silver;51804=Kryo 4xx Gold;51805=Kryo 4xx Silver;51001=Oryon").split(";")) { String[] f = x.split("="); LOI.put(f[0], f[1]); }
    }

    /** tên thương mại của chip, thử lần lượt các mã máy đưa ra; null = chưa có trong bảng */
    static String ten(String... ma) {
        for (String m : ma) {
            if (m == null) continue;
            String k = m.trim();
            if (TEN.containsKey(k)) return TEN.get(k);
            k = k.toUpperCase(java.util.Locale.ROOT).replaceFirst("^([A-Z]{2}[0-9]{4}).*", "$1");   // MT6893Z/CZA, SM8550-AC
            if (TEN.containsKey(k)) return TEN.get(k);
        }
        return null;
    }

    /** một cụm nhân giống nhau: bao nhiêu nhân, tên, xung cao nhất (kHz), nhân đầu tiên của cụm */
    static final class Cum { int n, dau; String ten; long max; }

    /** cpuinfo + xung cao nhất từng nhân -> các cụm, cụm nhanh trước */
    static List<Cum> cum(String cpuinfo, long[] max) {
        Map<Integer, String> loai = new HashMap<>();
        int c = -1; String im = "";
        for (String l : cpuinfo.split("\n")) {
            int i = l.indexOf(':');
            if (i < 0) continue;
            String k = l.substring(0, i).trim(), v = l.substring(i + 1).trim();
            if (k.equals("processor") && v.matches("[0-9]{1,3}")) c = Integer.parseInt(v);
            else if (k.equals("CPU implementer")) im = v.replaceFirst("^0x", "");
            else if (k.equals("CPU part") && c >= 0) { String p = v.replaceFirst("^0x", ""); loai.put(c, LOI.getOrDefault(im + p, im + ":" + p)); }
        }
        Map<String, Cum> m = new LinkedHashMap<>();
        for (int i = 0; i < max.length; i++) {
            String t = loai.getOrDefault(i, "");   // nhân đang tắt không có trong cpuinfo: vẫn đếm theo xung
            Cum x = m.computeIfAbsent(t + "@" + max[i], k -> new Cum());
            if (x.n++ == 0) { x.dau = i; x.ten = t; x.max = max[i]; }
        }
        List<Cum> r = new ArrayList<>(m.values());
        r.sort((a, b) -> Long.compare(b.max, a.max));
        return r;
    }

    /** loại RAM theo mã JEDEC mà bootloader Qualcomm để lại */
    static String ram(String hex) {
        switch (hex == null ? "" : hex.trim().replaceFirst("^0+", "")) {
            case "5": return "LPDDR3";
            case "7": return "LPDDR4 / 4X";
            case "8": return "LPDDR5";
            case "9": return "LPDDR5X";
            default: return null;
        }
    }

    /** độ mòn bộ nhớ theo chuẩn UFS / eMMC: 1 = 0–10% … 10 = 90–100%, 11 = quá tuổi thọ */
    static String mon(String v) {
        if (v == null) return null;
        try {
            int n = Integer.decode(v.trim().split("\\s+")[0]);
            return n < 1 || n > 11 ? null : n == 11 ? "> 100%" : (n - 1) * 10 + "–" + n * 10 + "%";
        } catch (RuntimeException e) { return null; }
    }

    /** các dòng khoá=giá trị */
    static Map<String, String> kv(String o) {
        Map<String, String> m = new HashMap<>();
        if (o != null) for (String l : o.split("\n")) { int i = l.indexOf('='); if (i > 0 && !l.substring(i + 1).trim().isEmpty()) m.put(l.substring(0, i), l.substring(i + 1).trim()); }
        return m;
    }

    // ---------- phân vùng (đầu ra "rguard part list may") ----------
    static final class Pv { String ten, co, ghi; long kb; int muc; boolean co(char c) { return co.indexOf(c) >= 0; } }
    static final class Bang { int ketLuan; String loi = ""; final List<String> trang = new ArrayList<>(); final List<Pv> l = new ArrayList<>(); }
    static final java.util.regex.Pattern TEN_PV = java.util.regex.Pattern.compile("[A-Za-z0-9_-][A-Za-z0-9._-]{0,47}");

    static Bang bang(String o) {
        Bang b = new Bang();
        for (String l : o.split("\n")) {
            String[] f = l.split("\t", -1);
            if (f[0].equals("S") && f.length == 2) b.trang.add(f[1]);
            else if (f[0].equals("V") && f.length == 3 && f[1].matches("[1-6]")) { b.ketLuan = Integer.parseInt(f[1]); b.loi = f[2]; }
            else if (f[0].equals("P") && f.length == 6 && TEN_PV.matcher(f[1]).matches() && f[2].matches("[0-9]{1,12}") && f[3].matches("[1-4]")) {
                Pv p = new Pv();
                p.ten = f[1]; p.kb = Long.parseLong(f[2]); p.muc = Integer.parseInt(f[3]); p.co = f[4]; p.ghi = f[5];
                b.l.add(p);
            }
        }
        return b;
    }
    static String co(long kb) {
        java.util.Locale r = java.util.Locale.ROOT;
        return kb >= 1048576 ? String.format(r, "%.1f GB", kb / 1048576.0) : kb >= 1024 ? kb % 1024 == 0 ? kb / 1024 + " MB" : String.format(r, "%.1f MB", kb / 1024.0) : kb + " KB";
    }
}
