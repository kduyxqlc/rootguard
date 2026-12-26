package io.github.kduyxqlc.rootguard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Đọc /proc: tiến trình, CPU, bộ nhớ, nhiệt độ, kết nối mạng. Thuần Java để thử được bằng test. */
final class SysInfo {
    private SysInfo() {}

    /** một lần đọc; dùng lệnh dựng sẵn của shell để không sinh hàng trăm tiến trình con */
    static final String SCRIPT = "/system/bin/head -n 1 /proc/stat; /system/bin/grep -E '^(MemTotal|MemAvailable|SwapTotal|SwapFree):' /proc/meminfo\n"
            + "echo @ps; /system/bin/ps -A -o PID,UID,NAME 2>/dev/null\n"
            + "echo @st; /system/bin/cat /proc/[0-9]*/stat 2>/dev/null\n"
            + "echo @th; for z in /sys/class/thermal/thermal_zone*; do t=; v=; read -r t < $z/type; read -r v < $z/temp; echo \"$t $v\"; done 2>/dev/null; true";
    static final String WAKE = "/system/bin/dumpsys power 2>/dev/null | /system/bin/sed -n '/^Wake Locks:/,/^$/p'; true";
    static final String NET = "for f in tcp tcp6 udp udp6; do echo \"@$f\"; /system/bin/cat /proc/net/$f; done 2>/dev/null; true";

    /** cỡ trang bộ nhớ (KB): máy đời mới có thể là 16 */
    static int pageKb = 4;

    static final class Proc { int pid, uid; String name = "?"; long ticks, rss; double cpu; }
    static final class Sample {
        long total, idle, memTotal, memFree, swapTotal, swapFree;
        double cpu = -1;                      // % cả máy, -1 = chưa có lần đo trước
        double hot = -1; String hotName = ""; // điểm nóng nhất (°C)
        final Map<Integer, Proc> procs = new HashMap<>();
    }

    static Sample parse(String out, Sample before) {
        Sample s = new Sample();
        String sec = "";
        for (String l : out.split("\n")) {
            if (l.startsWith("@")) { sec = l; continue; }
            try {
                if (sec.isEmpty()) {
                    String[] f = l.trim().split("\\s+");
                    if ("cpu".equals(f[0])) { for (int i = 1; i < f.length && i <= 8; i++) s.total += Long.parseLong(f[i]); s.idle = Long.parseLong(f[4]) + Long.parseLong(f[5]); }
                    else if (f[0].equals("MemTotal:")) s.memTotal = Long.parseLong(f[1]);
                    else if (f[0].equals("MemAvailable:")) s.memFree = Long.parseLong(f[1]);
                    else if (f[0].equals("SwapTotal:")) s.swapTotal = Long.parseLong(f[1]);
                    else if (f[0].equals("SwapFree:")) s.swapFree = Long.parseLong(f[1]);
                } else if (sec.equals("@ps")) {
                    String[] f = l.trim().split("\\s+", 3);
                    if (f.length < 3 || !f[0].matches("[0-9]+")) continue;
                    Proc p = new Proc();
                    p.pid = Integer.parseInt(f[0]); p.uid = Integer.parseInt(f[1]); p.name = f[2];
                    s.procs.put(p.pid, p);
                } else if (sec.equals("@st")) {
                    int a = l.indexOf(' '), b = l.lastIndexOf(')');   // tên tiến trình có thể chứa dấu cách, dấu ngoặc
                    Proc p = s.procs.get(Integer.parseInt(l.substring(0, a)));
                    if (p == null || b < 0) continue;
                    String[] f = l.substring(b + 2).split(" ");       // f[0] = cột 3 (trạng thái)
                    p.ticks = Long.parseLong(f[11]) + Long.parseLong(f[12]);
                    p.rss = Long.parseLong(f[21]) * pageKb;
                } else {
                    int k = l.lastIndexOf(' ');
                    double v = Double.parseDouble(l.substring(k + 1));
                    if (v > 1000) v /= 1000;
                    String n = l.substring(0, k);
                    // nhiều cảm biến trả số giả (dòng, điện áp, ngưỡng): chỉ lấy khoảng có thật
                    if (v >= 15 && v <= 115 && v > s.hot && !n.matches(".*(vbat|ibat|bcl|soc|step|lvl|cdev|trip).*")) { s.hot = v; s.hotName = n; }
                }
            } catch (RuntimeException ignored) { }
        }
        if (before != null && s.total > before.total) {
            double d = s.total - before.total;
            s.cpu = Math.max(0, Math.min(100, 100 * (1 - (s.idle - before.idle) / d)));
            for (Proc p : s.procs.values()) {
                Proc o = before.procs.get(p.pid);
                if (o != null && o.name.equals(p.name) && p.ticks >= o.ticks) p.cpu = 100 * (p.ticks - o.ticks) / d;
            }
        }
        return s;
    }

    static List<Proc> top(Sample s, boolean byRam, String q, int n) {
        List<Proc> l = new ArrayList<>();
        for (Proc p : s.procs.values()) if (q.isEmpty() || p.name.toLowerCase(java.util.Locale.ROOT).contains(q) || String.valueOf(p.pid).equals(q)) l.add(p);
        l.sort((x, y) -> { int c = byRam ? 0 : Double.compare(y.cpu, x.cpu); return c != 0 ? c : Long.compare(y.rss, x.rss); });
        return l.size() > n ? l.subList(0, n) : l;
    }

    // ---------- app nào làm nặng máy ----------
    /** CPU mỗi uid từ lúc bật máy: nhân Android tự cộng sẵn (cả tiến trình đã chết), đọc một lần là có, không cần chạy nền */
    static final String TICH = "/system/bin/cat /proc/uptime /proc/uid_cputime/show_uid_stat 2>/dev/null; true";

    /** Trung bình trong một phút gần nhất, tính theo app: bảng từng tiến trình nhảy liên tục, còn số này đứng yên để người dùng kịp đọc. */
    static final class TrungBinh {
        static final long CUA_SO = 60000, DU = 9000;
        private final java.util.ArrayDeque<Object[]> q = new java.util.ArrayDeque<>();   // {dt ms, Map uid -> % cả máy}
        private long truoc = -1, tong;
        void xoa() { q.clear(); truoc = -1; tong = 0; }
        void them(Sample s, long now) {
            long dt = now - truoc;
            boolean lien = truoc >= 0 && dt > 0 && dt <= 15000 && s.cpu >= 0;
            if (truoc >= 0 && dt > 15000) xoa();
            truoc = now;
            if (!lien) return;
            Map<Integer, Double> m = new HashMap<>();
            for (Proc p : s.procs.values()) if (p.cpu > 0) m.merge(p.uid, p.cpu, Double::sum);
            q.add(new Object[]{dt, m});
            tong += dt;
            while (q.size() > 1 && tong - (Long) q.peek()[0] >= CUA_SO) tong -= (Long) q.poll()[0];
        }
        boolean du() { return tong >= DU; }
        int giay() { return (int) Math.min(60, tong / 1000); }
        /** app (uid từ 10000, trừ `minh`) dùng từ nửa nhân trở lên: {uid, số nhân}, nặng nhất trước, nhiều nhất 3 */
        @SuppressWarnings("unchecked") List<double[]> nang(int nhan, int minh) {
            Map<Integer, Double> t = new HashMap<>();
            for (Object[] x : q) for (Map.Entry<Integer, Double> e : ((Map<Integer, Double>) x[1]).entrySet()) t.merge(e.getKey(), e.getValue() * (Long) x[0], Double::sum);
            List<double[]> r = new ArrayList<>();
            for (Map.Entry<Integer, Double> e : t.entrySet()) {
                double c = tong == 0 ? 0 : e.getValue() / tong * nhan / 100;
                if (e.getKey() >= 10000 && e.getKey() != minh && c >= 0.5) r.add(new double[]{e.getKey(), c});
            }
            r.sort((x, y) -> Double.compare(y[1], x[1]));
            return r.size() > 3 ? r.subList(0, 3) : r;
        }
    }

    /** đọc TICH: phần tử đầu {-1, giây máy đã bật}, rồi {uid, giây CPU} nhiều trước, chỉ app. Số vô lý (đơn vị lạ của nhân hãng)
     *  hay thiếu quá nhiều so với tổng CPU máy đã dùng (nhân Android 10 ảo trả gần như 0) thì cộng từ các tiến trình đang sống trong `s`. */
    static List<long[]> tich(String out, Sample s, int nhan, int minh, int n) {
        long[] up = {0};
        Map<Integer, Long> m = theoUid(out, nhan, up);
        long co = 0, ban = (s.total - s.idle) / 100;
        for (long v : m.values()) co += v;
        if (co == 0 || co * 4 < ban) {
            m = new HashMap<>();
            for (Proc p : s.procs.values()) m.merge(p.uid, p.ticks, Long::sum);
            for (Map.Entry<Integer, Long> e : m.entrySet()) e.setValue(e.getValue() / 100);
        }
        List<long[]> r = new ArrayList<>();
        for (Map.Entry<Integer, Long> e : m.entrySet()) if (e.getKey() >= 10000 && e.getKey() % 100000 < 90000 && e.getKey() != minh && e.getValue() >= 1) r.add(new long[]{e.getKey(), e.getValue()});
        if (r.isEmpty() || up[0] == 0) return new ArrayList<>();
        r.sort((x, y) -> Long.compare(y[1], x[1]));
        if (r.size() > n) r = new ArrayList<>(r.subList(0, n));
        r.add(0, new long[]{-1, up[0]});
        return r;
    }
    private static Map<Integer, Long> theoUid(String out, int nhan, long[] up) {
        Map<Integer, Long> r = new HashMap<>();
        for (String l : out.split("\n")) try {
            if (up[0] == 0) { up[0] = (long) Double.parseDouble(l.trim().split("\\s+")[0]); continue; }
            int k = l.indexOf(':');
            if (k < 0) continue;
            String[] f = l.substring(k + 1).trim().split("\\s+");
            int uid = Integer.parseInt(l.substring(0, k).trim());
            long s = (Long.parseLong(f[0]) + Long.parseLong(f[1])) / 1000000;
            if (s > up[0] * nhan) return new HashMap<>();
            r.put(uid, s);
        } catch (RuntimeException ignored) { }
        return r;
    }

    // ---------- chi tiết một app ----------
    /**
     * App đặt tên tiến trình giống thành phần hệ thống (hoặc trùng app khác đang cài) dù không phải nó. Android cho phép đặt tên tuỳ ý nên đây
     * chỉ là điều người dùng cần biết để khỏi nhầm, KHÔNG phải bằng chứng app xấu (đã gặp ở một app chính chủ trên CH Play, 26/12/2026).
     */
    static boolean muonTen(String name, String[] pkgs, boolean system, java.util.function.Predicate<String> daCai) {
        if (system || pkgs == null || pkgs.length == 0 || name == null) return false;
        String n = name.contains(":") ? name.substring(0, name.indexOf(':')) : name;
        if (!n.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")) return false;
        String nha = n.startsWith("com.google.") ? "com.google." : n.startsWith("com.android.") ? "com.android." : n.startsWith("android.") ? "android." : null;
        for (String p : pkgs) if (p.equals(n) || n.startsWith(p + ".") || p.startsWith(n + ".") || nha != null && p.startsWith(nha)) return false;
        return nha != null || daCai.test(n);
    }

    /** nhóm quyền riêng tư (tên op của Android) -> số thứ tự trong R.array.s_ops */
    private static final String[][] OPS = {{"FINE_LOCATION", "COARSE_LOCATION", "MONITOR_LOCATION", "GPS"}, {"CAMERA"}, {"RECORD_AUDIO"}, {"READ_CONTACTS"}, {"READ_SMS", "RECEIVE_SMS"},
            {"READ_CALL_LOG"}, {"READ_PHONE_STATE", "READ_PHONE_NUMBERS", "READ_DEVICE_IDENTIFIERS"}, {"READ_CLIPBOARD"}, {"GET_USAGE_STATS"},
            {"READ_EXTERNAL_STORAGE", "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "MANAGE_EXTERNAL_STORAGE"}, {"WIFI_SCAN", "BLUETOOTH_SCAN", "NEIGHBORING_CELLS"}, {"ACTIVITY_RECOGNITION", "BODY_SENSORS"}, {"SYSTEM_ALERT_WINDOW"}};
    private static final java.util.regex.Pattern OP = java.util.regex.Pattern.compile("^\\s*([A-Z_]+): .*?\\btime=\\+?([0-9a-z]+) ago"), DV = java.util.regex.Pattern.compile("([0-9]+)(ms|d|h|m|s)");

    /** "cmd appops get": nhóm -> đã dùng cách đây bao lâu (ms), chỉ trong 7 ngày. Lần bị từ chối (rejectTime) không tính. */
    static java.util.TreeMap<Integer, Long> daDung(String out) {
        java.util.TreeMap<Integer, Long> r = new java.util.TreeMap<>();
        for (String l : out.split("\n")) {
            java.util.regex.Matcher m = OP.matcher(l);
            if (!m.find()) continue;
            long t = 0;
            java.util.regex.Matcher d = DV.matcher(m.group(2));
            while (d.find()) { long v = Long.parseLong(d.group(1)); String u = d.group(2); t += u.equals("d") ? v * 86400000 : u.equals("h") ? v * 3600000 : u.equals("m") ? v * 60000 : u.equals("s") ? v * 1000 : v; }
            if (t > 7 * 86400000L) continue;
            for (int i = 0; i < OPS.length; i++) for (String o : OPS[i]) if (o.equals(m.group(1))) r.merge(i, t, Math::min);
        }
        return r;
    }

    // ---------- mạng ----------
    static final class Conn { String proto, local, remote, state; int lport, rport, uid; }
    private static final String[] ST = {"", "ESTABLISHED", "SYN_SENT", "SYN_RECV", "FIN_WAIT1", "FIN_WAIT2", "TIME_WAIT", "CLOSE", "CLOSE_WAIT", "LAST_ACK", "LISTEN", "CLOSING"};

    static List<Conn> conns(String out) {
        List<Conn> r = new ArrayList<>();
        String proto = "";
        for (String l : out.split("\n")) {
            if (l.startsWith("@")) { proto = l.substring(1); continue; }
            String[] f = l.trim().split("\\s+");
            if (f.length < 8 || !f[0].matches("[0-9]+:")) continue;
            try {
                Conn c = new Conn();
                c.proto = proto.startsWith("tcp") ? "TCP" : "UDP";
                int a = f[1].indexOf(':'), b = f[2].indexOf(':');
                c.local = ip(f[1].substring(0, a)); c.lport = Integer.parseInt(f[1].substring(a + 1), 16);
                c.remote = ip(f[2].substring(0, b)); c.rport = Integer.parseInt(f[2].substring(b + 1), 16);
                int st = Integer.parseInt(f[3], 16);
                c.state = c.proto.equals("UDP") ? c.rport == 0 ? "LISTEN" : "ESTABLISHED" : st < ST.length ? ST[st] : "?";
                c.uid = Integer.parseInt(f[7]);
                r.add(c);
            } catch (RuntimeException ignored) { }
        }
        return r;
    }

    /** địa chỉ trong /proc/net: từng từ 32 bit đảo byte (máy little-endian) */
    static String ip(String hex) {
        byte[] b = new byte[hex.length() / 2];
        for (int w = 0; w + 8 <= hex.length(); w += 8)
            for (int i = 0; i < 4; i++) b[w / 2 + 3 - i] = (byte) Integer.parseInt(hex.substring(w + i * 2, w + i * 2 + 2), 16);
        try { return java.net.InetAddress.getByAddress(b).getHostAddress().replaceFirst("(^|:)0(:0)+(:|$)", "::"); } catch (java.net.UnknownHostException e) { return hex; }
    }
    /** địa chỉ chỉ trong máy / trong nhà (không ra Internet) */
    static boolean lan(String ip) {
        return ip.matches("(127|10|0)\\..*|192\\.168\\..*|172\\.(1[6-9]|2[0-9]|3[01])\\..*|169\\.254\\..*|::1?|fe80:.*|f[cd][0-9a-f]{2}:.*|22[4-9]\\..*|23[0-9]\\..*|ff[0-9a-f]{2}:.*");
    }
}
