package io.github.kduyxqlc.rootguard;

import android.content.Context;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Tường lửa theo app (rguard fw, chạy bằng root qua cổng). Danh sách chặn đọc từ files/rg/fw.txt do rguard gửi
 * (uid<TAB>gói<TAB>nhãn) nên xem được cả khi cổng đóng; đổi thì cần cổng mở. Dùng chung cho màn Tường lửa và
 * Quản lý app (cách ly mạng). Mọi hàm gọi root chạy ở luồng nền.
 */
final class Fw {
    private Fw() {}

    static final class Entry {
        final int uid; final String pkg; final boolean quarantine;
        Entry(int u, String p, boolean q) { uid = u; pkg = p; quarantine = q; }
    }

    /** gói (hoặc "uid:<số>" nếu không có tên) -> mục bị chặn */
    static Map<String, Entry> blocked(Context c) { return parse(RgFiles.read(c, "fw.txt")); }

    static Map<String, Entry> parse(String t) {
        LinkedHashMap<String, Entry> m = new LinkedHashMap<>();
        if (t == null) return m;
        for (String l : t.split("\n")) {
            String[] f = l.split("\t");
            if (f.length < 2 || !f[0].matches("[0-9]{1,9}")) continue;
            String pkg = f[1].matches("[A-Za-z0-9._]{1,200}") && !"-".equals(f[1]) ? f[1] : null;
            Entry e = new Entry(Integer.parseInt(f[0]), pkg, f.length > 2 && "q".equals(f[2].trim()));
            m.put(pkg != null ? pkg : "uid:" + e.uid, e);
        }
        return m;
    }

    /** on | off | idle | broken | na | null (chưa có trạng thái: module cũ / chưa đồng bộ) */
    static String state(Context c) {
        String s = RgFiles.read(c, "fw_state.txt");
        if (s == null) return null;
        s = s.trim();
        return s.matches("on|off|idle|broken|na") ? s : null;
    }

    /** cổng root có đang mở theo gate.txt không (để bật/tắt được nút) */
    static boolean gateOpen(Context c) {
        Map<String, String> g = RgFiles.kv(c, "gate.txt");
        // không dùng cổng (vd máy Magisk, KernelSU): quyền root do trình quản lý root giữ, không có gì để mở
        if ("off".equals(g.get("state"))) return g.get("rg") != null;
        if (!"open".equals(g.get("state"))) return false;
        try {
            long t = Long.parseLong(g.get("time")), left = Long.parseLong(g.get("left"));
            return System.currentTimeMillis() / 1000 < t + left;
        } catch (Exception e) {
            return true;
        }
    }

    /**
     * rguard fw block|allow|quarantine-net <gói>. Trả "OK", "LOI <lý do>" hoặc null (không có root).
     * Gói được kiểm trước khi ghép vào lệnh.
     */
    static String set(String pkg, String action) {
        if (pkg == null || !pkg.matches("[A-Za-z0-9._]{1,200}") || !action.matches("block|allow|quarantine-net")) return "LOI";
        return last(Gate.runRoot(Gate.CLEAN + " " + Gate.RG + " fw " + action + " " + pkg + " 2>&1; true", 8192));
    }

    static String onOff(boolean on) {
        return last(Gate.runRoot(Gate.CLEAN + " " + Gate.RG + " fw " + (on ? "on" : "off") + " 2>&1; true", 8192));
    }

    private static String last(String out) {
        if (out == null) return null;
        String l = "";
        for (String s : out.split("\n")) if (!s.trim().isEmpty()) l = s.trim();
        // module cũ chưa có lệnh fw: rguard in trợ giúp
        if (!l.equals("OK") && !l.startsWith("LOI")) {
            for (String s : out.split("\n")) if (s.trim().startsWith("LOI")) return s.trim();
            return "LOI " + l;
        }
        return l;
    }
}
