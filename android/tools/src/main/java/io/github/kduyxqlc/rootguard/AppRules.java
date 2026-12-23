package io.github.kduyxqlc.rootguard;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Đối chiếu app cần gì với máy có gì. Chỉ nêu điều đọc được chắc chắn; thuần Java, không đoán. */
final class AppRules {
    private AppRules() {}

    static final class Phone {
        int sdk, gl;
        String release = "";
        List<String> abis = new ArrayList<>();
        Set<String> features = new HashSet<>(), libs = new HashSet<>();
        boolean gms, gmsOn, unlocked;
        long free = -1;
    }
    /** tình trạng app trên máy (null nếu chưa cài) */
    static final class State {
        long code;
        Boolean sameSign;             // null = không so được
        boolean enabled = true, netBlocked, suspended, apk;   // apk = đang xét một tệp APK, không phải app đã cài
        List<String> denied = new ArrayList<>();
        String exits = "", crash = "";
    }
    static final class Hit {
        final int level, title, fix; final Object[] args;   // level: 2 = không chạy / không cài được, 1 = có thể là lý do, 0 = nên biết
        Hit(int l, int t, int f, Object... a) { level = l; title = t; fix = f; args = a; }
    }

    static List<Hit> check(ApkInfo a, Phone p, State s, long apkSize) {
        List<Hit> r = new ArrayList<>();
        if (a.bundle) { r.add(new Hit(2, R.string.c_bundle, R.string.c_bundle_f)); return r; }
        if (a.min > p.sdk) r.add(new Hit(2, R.string.c_min, R.string.c_min_f, a.min >= 10000 ? "?" : ver(a.min), p.release));
        if (a.max > 0 && a.max < p.sdk && s != null && s.apk) r.add(new Hit(1, R.string.c_max, R.string.c_old_f, ver(a.max), p.release));
        int low = p.sdk >= 35 ? 24 : p.sdk >= 34 ? 23 : 0;
        if (s != null && s.apk && a.target < low) r.add(new Hit(2, R.string.c_low, R.string.c_low_f, ver(a.target), p.release));
        if (!a.abis.isEmpty()) {
            boolean ok = false;
            for (String x : a.abis) ok |= p.abis.contains(x);
            if (!ok) r.add(new Hit(2, R.string.c_abi, R.string.c_abi_f, String.join(", ", a.abis), String.join(", ", p.abis)));
        } else if (a.splitNeeded && s != null && s.apk) r.add(new Hit(2, R.string.c_split, R.string.c_bundle_f));
        if (a.isSplit) r.add(new Hit(2, R.string.c_part, R.string.c_bundle_f));
        for (String l : a.libs) if (!p.libs.contains(l) && !l.equals("org.apache.http.legacy")) r.add(new Hit(2, R.string.c_lib, R.string.c_lib_f, l));
        List<String> miss = new ArrayList<>();
        for (Map.Entry<String, Boolean> f : a.features.entrySet()) if (f.getValue() && !p.features.contains(f.getKey())) miss.add(f.getKey());
        for (String f : miss) r.add(new Hit(1, R.string.c_feat, R.string.c_feat_f, f.replaceFirst("^android\\.(hardware|software)\\.", "")));
        if (a.gl > p.gl && p.gl > 0) r.add(new Hit(1, R.string.c_gl, R.string.c_feat_f, gl(a.gl), gl(p.gl)));
        if (a.gms && !p.gms) r.add(new Hit(1, R.string.c_gms, R.string.c_gms_f));
        else if (a.gms && !p.gmsOn) r.add(new Hit(1, R.string.c_gms_off, R.string.c_gms_off_f));
        if (s != null) {
            if (s.apk && s.code > 0 && Boolean.FALSE.equals(s.sameSign)) r.add(new Hit(2, R.string.c_sign, R.string.c_sign_f));
            if (s.apk && s.code > a.code && a.code > 0) r.add(new Hit(2, R.string.c_down, R.string.c_down_f, a.code, s.code));
            if (s.apk && p.free >= 0 && apkSize > 0 && p.free < apkSize * 3) r.add(new Hit(1, R.string.c_space, R.string.c_space_f, p.free >> 20));
            if (!s.apk && !s.enabled) r.add(new Hit(2, R.string.c_disabled, R.string.c_disabled_f));
            if (s.suspended) r.add(new Hit(2, R.string.c_susp, R.string.c_susp_f));
            if (s.netBlocked) r.add(new Hit(1, R.string.c_net, R.string.c_net_f));
            if (!s.denied.isEmpty()) r.add(new Hit(1, R.string.c_perm, R.string.c_perm_f, String.join(", ", s.denied)));
            r.addAll(crash(s.crash));
        }
        if (a.integrity) r.add(new Hit(p.unlocked ? 1 : 0, R.string.c_integ, R.string.c_integ_f));
        r.sort((x, y) -> y.level - x.level);
        return r;
    }

    /** vài lỗi văng có nguyên nhân rõ ràng; lỗi khác chỉ đưa nguyên dòng, không suy diễn */
    static List<Hit> crash(String log) {
        List<Hit> r = new ArrayList<>();
        if (log == null || log.trim().isEmpty()) return r;
        String top = "";
        for (String l : log.split("\n")) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?:^|\\s)((?:Caused by: )?[a-zA-Z_][\\w$]*(?:\\.[\\w$]+)+(?:Exception|Error)(?:: .*)?)$").matcher(l);
            if (m.find()) top = m.group(1).replace("Caused by: ", "");   // dòng cuối cùng = nguyên nhân gốc
            else if (top.isEmpty() && l.matches(".*signal \\d+ \\(SIG[A-Z]+\\).*")) top = l.replaceAll("^.*(signal \\d+ \\(SIG[A-Z]+\\)).*$", "$1");
        }
        if (top.length() > 180) top = top.substring(0, 180) + "…";
        int f = top.startsWith("java.lang.UnsatisfiedLinkError") ? R.string.c_x_lib
                : top.startsWith("java.lang.OutOfMemoryError") ? R.string.c_x_mem
                : top.startsWith("java.lang.SecurityException") ? R.string.c_x_sec
                : top.startsWith("java.lang.NoSuchMethodError") || top.startsWith("java.lang.NoClassDefFoundError") || top.startsWith("java.lang.NoSuchFieldError") ? R.string.c_x_api
                : top.contains("MissingWebViewPackageException") ? R.string.c_x_web
                : top.startsWith("signal") ? R.string.c_x_native : R.string.c_x_other;
        if (!top.isEmpty()) r.add(new Hit(1, R.string.c_crash, f, top));
        return r;
    }

    static String gl(int v) { return (v >> 16) + "." + (v & 0xffff); }
    static String ver(int sdk) {
        String[] n = {"5.0", "5.1", "6", "7.0", "7.1", "8.0", "8.1", "9", "10", "11", "12", "12L", "13", "14", "15", "16", "17"};
        return sdk < 21 ? "4 (API " + sdk + ")" : sdk - 21 < n.length ? n[sdk - 21] : "API " + sdk;
    }
}
