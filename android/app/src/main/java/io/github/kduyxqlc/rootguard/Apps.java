package io.github.kduyxqlc.rootguard;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Quản lý app (buộc dừng, gỡ, cách ly, xoá dữ liệu, quyền, theo dõi) và chọn app để bảo vệ bộ nhớ.
 *
 * An toàn khi gọi root: như Fs - chuỗi lệnh cho su là hằng số (SCRIPT), đối số đi qua stdin (Fs.request), không bao
 * giờ ghép tên gói/quyền vào chuỗi lệnh. Đối số còn được kiểm hai lần (pkgOk/permOk ở Java, `case` trong SCRIPT).
 * Có module Root Guard (rg có cmd_appmgr): SCRIPT chuyển việc cho `rguard app …` (ghi guard.log, cách ly đầy đủ,
 * danh sách theo dõi). Không có module: làm thẳng bằng pm/am (không nhật ký, cách ly rút gọn) - app vẫn dùng được.
 */
final class Apps {
    private Apps() {}

    static final String SELF = "io.github.kduyxqlc.rootguard";
    static final String APATCH = "me.bmax.apatch", SUKISU = "com.sukisu.nova";

    /** gói lõi: thao tác phá huỷ cần xác nhận lần hai (màu đỏ) */
    static final Set<String> CORE = new HashSet<>(java.util.Arrays.asList(
            "android", "com.android.systemui", "com.android.settings", "com.android.phone", "com.android.shell",
            "com.android.launcher3", "com.android.packageinstaller", "com.google.android.packageinstaller",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller", "com.android.providers.settings",
            "com.android.providers.telephony", "com.android.providers.media", "com.android.providers.media.module",
            "com.android.providers.contacts", "com.android.providers.downloads", "com.android.server.telecom",
            "com.android.bluetooth", "com.android.nfc", "com.android.networkstack", "com.android.inputdevices",
            "com.android.keychain", "com.android.location.fused", "com.android.externalstorage", "com.android.se",
            "com.google.android.gms", "com.google.android.gsf", "com.android.vending", "com.android.webview",
            "com.google.android.webview", "com.android.documentsui", "com.google.android.documentsui"));

    static final class Info {
        String pkg, label = "", version = "";
        int uid;
        long versionCode;
        boolean system, enabled = true, suspended, installed = true;
        // trạng thái từ Root Guard (info / tệp đồng bộ)
        boolean root, prot, watched, quarantined, auto;
        ApplicationInfo ai;
    }

    /** trạng thái chung lấy bằng root (op info) hoặc từ tệp app_sync gửi */
    static final class State {
        boolean rg, fw, fromRoot;
        final Set<String> su = new HashSet<>(), watch = new HashSet<>(), quar = new HashSet<>(), auto = new HashSet<>();
        final Set<Integer> prot = new HashSet<>();
        final Map<String, Integer> uids = new LinkedHashMap<>();   // packages.list (cả app bị ẩn)
    }

    // ---------------- kiểm đối số ----------------
    private static final Pattern PKG = Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)*");
    private static final Pattern PERM = Pattern.compile("[A-Za-z][A-Za-z0-9_.]*");
    private static final Pattern OP = Pattern.compile("[A-Z][A-Z0-9_]*");

    static boolean pkgOk(String p) { return p != null && p.length() <= 200 && PKG.matcher(p).matches(); }
    static boolean permOk(String p) { return p != null && p.length() <= 200 && PERM.matcher(p).matches(); }
    static boolean opOk(String p) { return p != null && p.length() <= 64 && OP.matcher(p).matches(); }
    static boolean modeOk(String m) { return "allow".equals(m) || "ignore".equals(m) || "deny".equals(m) || "default".equals(m); }

    /** app không bao giờ được động tới (kể cả buộc dừng): chính Root Guard */
    /** app quản lý root: rguard tự bảo vệ bộ nhớ (pr_mgrs trong bin/rg, sửa thì sửa cả hai) */
    private static final Set<String> MGRS = new HashSet<>(java.util.Arrays.asList(APATCH, "me.garfieldhan.apatch.next", "me.yuki.folk",
            "me.weishu.kernelsu", "com.rifsxd.ksunext", "com.sukisu.ultra", "com.sukisu.nova", "com.resukisu.resukisu", "org.resukisu.resukisu",
            "com.topjohnwu.magisk", "io.github.vvb2060.magisk", "io.github.huskydg.magisk"));
    static boolean alwaysProtected(String pkg) { return SELF.equals(pkg) || MGRS.contains(pkg); }

    static boolean untouchable(String pkg) { return SELF.equals(pkg); }

    /** gỡ / tắt / xoá dữ liệu / cách ly bị cấm hẳn: Root Guard, APatch, SukiSU */
    static boolean noDestroy(String pkg) { return SELF.equals(pkg) || APATCH.equals(pkg) || SUKISU.equals(pkg); }

    static boolean core(String pkg, String launcher) {
        return CORE.contains(pkg) || (launcher != null && launcher.equals(pkg)) || pkg.startsWith("com.android.providers.");
    }

    static final Set<String> ACTIONS = new HashSet<>(java.util.Arrays.asList(
            "stop", "disable", "enable", "uninstall", "uninstall-user", "restore", "clear", "quarantine", "unquarantine",
            "grant", "revoke", "appop", "watch-add", "watch-del", "watch-accept", "auto-add", "auto-del"));

    static final Set<String> DESTROY = new HashSet<>(java.util.Arrays.asList(
            "disable", "uninstall", "uninstall-user", "clear", "quarantine"));

    /**
     * đối số cho SCRIPT, đã kiểm. null = bị từ chối (gói/quyền sai dạng, gói cấm). force: đã qua xác nhận lần hai cho
     * gói lõi (thêm "-f").
     */
    static String[] args(String action, String pkg, boolean force, String... extra) {
        if (!ACTIONS.contains(action) || !pkgOk(pkg)) return null;
        if (untouchable(pkg)) return null;
        if (noDestroy(pkg) && DESTROY.contains(action)) return null;
        ArrayList<String> a = new ArrayList<>();
        a.add(action);
        a.add(pkg);
        switch (action) {
            case "grant": case "revoke":
                if (extra.length != 1 || !permOk(extra[0])) return null;
                a.add(extra[0]);
                break;
            case "appop":
                if (extra.length != 2 || !opOk(extra[0]) || !modeOk(extra[1])) return null;
                a.add(extra[0]);
                a.add(extra[1]);
                break;
            default:
                if (extra.length != 0) return null;
        }
        if (force) a.add("-f");
        return a.toArray(new String[0]);
    }

    // ---------------- tập lệnh cố định ----------------
    // Không chứa dấu nháy đơn (bọc trong '…' khi chạy qua su). Dòng cuối của đầu ra: OK | CAM | KHOA | NORG | LOI <lý do>.
    static final String SCRIPT = String.join("\n",
            "PATH=/system/bin:/system/xbin:/vendor/bin; export PATH; LC_ALL=C; export LC_ALL",
            "IFS= read -r n || exit 90",
            "case $n in \"\"|*[!0-9]*) exit 90;; esac",
            "set --",
            "while [ \"$n\" -gt 0 ]; do IFS= read -r a || exit 90; set -- \"$@\" \"$a\"; n=$((n-1)); done",
            "op=$1; shift",
            "RG=/data/adb/modules/root_guard/bin/rg",
            // root do ai cấp: hỏi chính shell này (đổi từ APatch sang SukiSU thì thư mục ap/ cũ vẫn còn)
            "KS=; read -r cx 2>/dev/null < /proc/self/attr/current; case $cx in u:r:ksu:*) KS=1;; esac",
            "SGF=/data/adb/ap/kpm/RootGuardK/sugate; [ -z \"$KS\" ] || SGF=/data/adb/kpm/RootGuardK/sugate",
            "hasrg() { [ -f \"$RG\" ] && grep -q \"^cmd_appmgr()\" \"$RG\"; }",
            "for a; do case $a in -f) ;; -*|*\" \"*) echo \"LOI bad argument\"; exit 92;; esac; done",
            "pk() { case $1 in \"\"|[!A-Za-z]*|*[!A-Za-z0-9._]*) echo \"LOI bad package\"; exit 92;; esac; }",
            "res() { o=$(\"$@\" 2>&1); c=$?; case $o in *Failure*|*Error*|*Exception*|*rror:*) c=1;; esac",
            "  if [ $c = 0 ]; then echo OK; else echo \"LOI $(echo \"$o\" | tr \"\\n\" \" \" | head -c 300)\"; fi; }",
            "case $op in",
            "info) if hasrg; then echo RG/1; fi; grep -q \"^cmd_fw()\" \"$RG\" 2>/dev/null && echo FW/1",
            "  if [ -n \"$KS\" ]; then hasrg && /system/bin/sh \"$RG\" su-list 2>/dev/null | sed \"s#^#SU/#\"; else grep -v \"^pkg,\" /data/adb/ap/package_config 2>/dev/null | while IFS=, read -r p e al rest; do [ \"$al\" = 1 ] && echo \"SU/$p\"; done; fi",
            "  sed -n \"s/^protect=//p\" \"$SGF\" 2>/dev/null | tr \",\" \"\\n\" | grep -E \"^[0-9]+$\" | sed \"s#^#PR/#\"",
            "  sed \"s#^#WA/#\" /data/adb/root_guard/baseline/appwatch 2>/dev/null",
            "  f=/data/adb/root_guard/baseline/auto_app; o=$(head -n 1 /data/adb/root_guard/auto_off 2>/dev/null)",
            "  [ -f $f ] && while IFS== read -r k v; do [ \"$k\" = app ] && [ \"$v\" != \"$o\" ] && echo \"AU/$v\"; done < $f",
            "  ls /data/adb/root_guard/quarantine 2>/dev/null | sed \"s#^#QU/#\"",
            "  cut -d\" \" -f1,2 /data/system/packages.list 2>/dev/null | sed \"s#^#PK/#\"; true;;",
            // chi tiết cho màn quyền: dumpsys package (quyền, chữ ký), appops, quyền đặc biệt (chỉ đọc)
            "dump) pk \"$1\"; dumpsys package \"$1\" 2>/dev/null | head -c 600000; echo; echo \"==APPOPS\"; cmd appops get \"$1\" 2>/dev/null | head -c 60000",
            "  echo \"==SPECIAL\"; echo \"A11Y/$(settings get secure enabled_accessibility_services 2>/dev/null)\"",
            "  echo \"NL/$(settings get secure enabled_notification_listeners 2>/dev/null)\"",
            "  dumpsys device_policy 2>/dev/null | grep -F \"$1/\" | head -n 3 | sed \"s#^#ADM/#\"; true;;",
            "*) pk \"$1\"",
            "  if hasrg; then exec /system/bin/env -i PATH=/data/adb/ap/bin:/data/adb/ksu/bin:/system/bin:/system/xbin:/vendor/bin LANG=C.UTF-8 /system/bin/sh \"$RG\" app \"$op\" \"$@\"; fi",
            // không có module: làm thẳng (vẫn chặn Root Guard / APatch / gói lõi chưa xác nhận)
            "  case $1 in io.github.kduyxqlc.rootguard) echo CAM; exit 0;; me.bmax.apatch|com.sukisu.nova) case $op in disable|uninstall*|clear|quarantine) echo CAM; exit 0;; esac;; esac",
            "  f=0; for a; do [ \"$a\" = -f ] && f=1; done",
            "  case $op in disable|uninstall*|clear|quarantine) case $1 in android|com.android.systemui|com.android.settings|com.android.phone|com.android.shell|com.android.providers.*|com.android.permissioncontroller|com.google.android.permissioncontroller|com.android.packageinstaller|com.google.android.packageinstaller|com.google.android.gms|com.android.vending) [ $f = 1 ] || { echo CAM; exit 0; };; esac;; esac",
            "  case $op in",
            "  stop) res am force-stop \"$1\";;",
            "  disable) res pm disable-user --user 0 \"$1\";;",
            "  enable) res pm enable --user 0 \"$1\";;",
            "  uninstall) res pm uninstall \"$1\";;",
            "  uninstall-user) res pm uninstall -k --user 0 \"$1\";;",
            "  restore) res cmd package install-existing --user 0 \"$1\";;",
            "  clear) res pm clear --user 0 \"$1\";;",
            "  grant) case $2 in \"\"|[!A-Za-z]*|*[!A-Za-z0-9._]*) echo \"LOI bad permission\"; exit 92;; esac; res pm grant \"$1\" \"$2\";;",
            "  revoke) case $2 in \"\"|[!A-Za-z]*|*[!A-Za-z0-9._]*) echo \"LOI bad permission\"; exit 92;; esac; res pm revoke \"$1\" \"$2\";;",
            "  appop) case $2 in \"\"|*[!A-Z0-9_]*) echo \"LOI bad op\"; exit 92;; esac; case $3 in allow|ignore|deny|default) ;; *) echo \"LOI bad mode\"; exit 92;; esac",
            "    res cmd appops set \"$1\" \"$2\" \"$3\";;",
            "  quarantine) am force-stop \"$1\"; res pm suspend --user 0 \"$1\";;",
            "  unquarantine) res pm unsuspend --user 0 \"$1\";;",
            "  watch-*|auto-*) echo NORG;;",
            "  *) echo \"LOI bad op\"; exit 91;;",
            "  esac;;",
            "esac");

    static {
        if (SCRIPT.indexOf('\'') >= 0) throw new IllegalStateException("SCRIPT must not contain single quotes");
    }

    /** shell cho test JVM: chạy SCRIPT không qua su */
    static String TEST_SH;

    static String[] command() {
        if (TEST_SH != null) return new String[]{TEST_SH, "-c", SCRIPT, "rgapps"};
        String inner = "exec /system/bin/env -i PATH=/system/bin:/system/xbin:/vendor/bin LANG=C.UTF-8 /system/bin/sh -c '"
                + SCRIPT + "' rgapps";
        return new String[]{"/system/bin/env", "-i", "PATH=/system/bin", "/system/bin/su", "-c", Su.R0 + inner};
    }

    static Fs.Result run(int maxOut, String... args) { return Fs.runCmd(command(), null, maxOut, args); }

    /** dòng cuối khác rỗng: OK / CAM / KHOA / NORG / LOI … */
    static String last(String out) {
        String l = "";
        if (out != null) for (String s : out.split("\n")) if (!s.trim().isEmpty()) l = s.trim();
        return l;
    }

    // ---------------- đọc trạng thái ----------------
    static State parseInfo(String out) {
        State st = new State();
        st.fromRoot = true;
        for (String s : out.split("\n")) {
            if (s.equals("RG/1")) st.rg = true;
            else if (s.equals("FW/1")) st.fw = true;
            else if (s.startsWith("SU/") && pkgOk(s.substring(3))) st.su.add(s.substring(3));
            else if (s.startsWith("WA/") && pkgOk(s.substring(3).trim())) st.watch.add(s.substring(3).trim());
            else if (s.startsWith("AU/") && pkgOk(s.substring(3))) st.auto.add(s.substring(3));
            else if (s.startsWith("QU/") && pkgOk(s.substring(3))) st.quar.add(s.substring(3));
            else if (s.startsWith("PR/")) { try { st.prot.add(Integer.parseInt(s.substring(3).trim())); } catch (Exception ignored) { } }
            else if (s.startsWith("PK/")) {
                String[] a = s.substring(3).split(" ");
                if (a.length == 2 && pkgOk(a[0])) try { st.uids.put(a[0], Integer.parseInt(a[1])); } catch (Exception ignored) { }
            }
        }
        return st;
    }

    /** không có root: protect.txt (uid<TAB>gói), su.txt, watch.txt, quarantine.txt do rguard app_sync gửi */
    static State fromSync(Context c) {
        State st = new State();
        String pt = RgFiles.read(c, "protect.txt");
        if (pt != null) for (String l : pt.split("\n")) {
            String[] a = l.split("\t", -1);
            if (a.length >= 1 && a[0].matches("[0-9]{1,9}")) st.prot.add(Integer.parseInt(a[0]));
        }
        lines(RgFiles.read(c, "su.txt"), st.su);
        lines(RgFiles.read(c, "watch.txt"), st.watch);
        lines(RgFiles.read(c, "quarantine.txt"), st.quar);
        autoApp(RgFiles.read(c, "auto.txt"), st.auto);
        st.rg = RgFiles.kv(c, "gate.txt").containsKey("rg");
        return st;
    }

    /** auto.txt: gói TAB trạng thái của app tự động hoá; đã thu hồi (off) thì coi như không có */
    static void autoApp(String s, Set<String> into) {
        if (s == null) return;
        String[] a = s.trim().split("\t");
        if (a.length == 2 && pkgOk(a[0]) && !a[1].equals("off")) into.add(a[0]);
    }

    private static void lines(String s, Set<String> into) {
        if (s != null) for (String l : s.split("\n")) if (pkgOk(l.trim())) into.add(l.trim());
    }

    /** danh sách app đã cài (cần QUERY_ALL_PACKAGES), gắn trạng thái; sắp theo tên. Chạy ở luồng nền. */
    static List<Info> installed(Context c, State st) {
        PackageManager pm = c.getPackageManager();
        List<PackageInfo> pis;
        int fl = PackageManager.MATCH_DISABLED_COMPONENTS | PackageManager.MATCH_UNINSTALLED_PACKAGES;
        try { pis = pm.getInstalledPackages(fl); } catch (Exception e) { pis = new ArrayList<>(); }
        ArrayList<Info> l = new ArrayList<>();
        HashSet<String> seen = new HashSet<>();
        for (PackageInfo pi : pis) {
            if (pi.applicationInfo == null) continue;
            Info i = new Info();
            i.pkg = pi.packageName;
            i.ai = pi.applicationInfo;
            i.uid = pi.applicationInfo.uid;
            i.version = pi.versionName == null ? "" : pi.versionName;
            i.versionCode = android.os.Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
            int f = pi.applicationInfo.flags;
            i.system = (f & ApplicationInfo.FLAG_SYSTEM) != 0;
            i.enabled = pi.applicationInfo.enabled;
            i.installed = (f & ApplicationInfo.FLAG_INSTALLED) != 0;
            i.suspended = (f & ApplicationInfo.FLAG_SUSPENDED) != 0;
            try { i.label = String.valueOf(pi.applicationInfo.loadLabel(pm)); } catch (Exception e) { i.label = i.pkg; }
            l.add(i);
            seen.add(i.pkg);
        }
        // app hệ thống ẩn với app thường nhưng có trong packages.list (root)
        for (Map.Entry<String, Integer> e : st.uids.entrySet()) {
            if (seen.contains(e.getKey())) continue;
            Info i = new Info();
            i.pkg = e.getKey();
            i.label = e.getKey();
            i.uid = e.getValue();
            l.add(i);
        }
        mark(l, st);
        sort(l);
        return l;
    }

    static void mark(List<Info> l, State st) {
        for (Info i : l) {
            i.root = st.su.contains(i.pkg);
            i.prot = st.prot.contains(i.uid);
            i.watched = st.watch.contains(i.pkg);
            i.auto = st.auto.contains(i.pkg);
            i.quarantined = st.quar.contains(i.pkg) || i.suspended;
        }
    }

    static void sort(List<Info> l) {
        Collections.sort(l, (x, y) -> {
            int c = x.label.compareToIgnoreCase(y.label);
            return c != 0 ? c : x.pkg.compareTo(y.pkg);
        });
    }

    // bộ lọc của màn Quản lý app
    static final int F_ALL = 0, F_USER = 1, F_SYSTEM = 2, F_ROOT = 3, F_PROT = 4, F_WATCH = 5, F_QUAR = 6;

    static List<Info> filter(List<Info> all, int f, String q) {
        String s = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        ArrayList<Info> r = new ArrayList<>();
        for (Info i : all) {
            boolean ok;
            switch (f) {
                case F_USER: ok = !i.system; break;
                case F_SYSTEM: ok = i.system; break;
                case F_ROOT: ok = i.root; break;
                case F_PROT: ok = i.prot; break;
                case F_WATCH: ok = i.watched; break;
                case F_QUAR: ok = i.quarantined; break;
                default: ok = true;
            }
            if (ok && !s.isEmpty()) ok = i.pkg.toLowerCase(Locale.ROOT).contains(s) || i.label.toLowerCase(Locale.ROOT).contains(s)
                    || String.valueOf(i.uid).equals(s);
            if (ok) r.add(i);
        }
        return r;
    }

    // ---------------- quyền (đọc dumpsys package / cmd appops get) ----------------
    static final class Perm {
        String name;
        boolean granted, fixed;   // fixed: hệ thống/chính sách khoá, không đổi được
        Perm(String n, boolean g, boolean f) { name = n; granted = g; fixed = f; }
    }

    static final class Detail {
        final List<Perm> runtime = new ArrayList<>();
        final List<String> install = new ArrayList<>();
        final Map<String, String> ops = new LinkedHashMap<>();   // OP -> allow/ignore/deny/default/…
        boolean a11y, listener, admin;
        String sig = "", installer = "";
    }

    private static final Pattern PERM_LINE = Pattern.compile("^\\s+([A-Za-z][A-Za-z0-9_.]*): granted=(true|false)(.*)$");
    private static final Pattern OP_LINE = Pattern.compile("^([A-Z][A-Z0-9_]*): ([a-z]+)\\b.*$");

    /** đầu ra op dump: chỉ lấy phần của người dùng 0 (mục runtime permissions đầu tiên) */
    static Detail parseDump(String out, String pkg) {
        Detail d = new Detail();
        int sec = 0;   // 1 install permissions, 2 runtime permissions, 3 appops, 4 special
        boolean runtimeDone = false;
        for (String s : out.split("\n")) {
            String t = s.trim();
            if (s.equals("==APPOPS")) { sec = 3; continue; }
            if (s.equals("==SPECIAL")) { sec = 4; continue; }
            if (sec == 3) {
                Matcher m = OP_LINE.matcher(t);
                if (m.matches() && !d.ops.containsKey(m.group(1))) d.ops.put(m.group(1), m.group(2));
                continue;
            }
            if (sec == 4) {
                if (t.startsWith("A11Y/")) d.a11y = hasComponent(t.substring(5), pkg);
                else if (t.startsWith("NL/")) d.listener = hasComponent(t.substring(3), pkg);
                else if (t.startsWith("ADM/")) d.admin = true;
                continue;
            }
            if (t.startsWith("install permissions:")) { sec = 1; continue; }
            if (t.startsWith("runtime permissions:")) { sec = runtimeDone ? 0 : 2; runtimeDone = true; continue; }
            if (t.startsWith("installerPackageName=")) d.installer = t.substring(21);
            if (d.sig.isEmpty()) {
                Matcher m = Pattern.compile("signatures:\\[([^\\]]*)\\]").matcher(t);
                if (m.find()) d.sig = m.group(1);
            }
            if (sec == 1 || sec == 2) {
                Matcher m = PERM_LINE.matcher(s);
                if (!m.matches()) { if (!t.isEmpty() && !t.contains("granted=")) sec = 0; continue; }
                if (sec == 1) { if ("true".equals(m.group(2))) d.install.add(m.group(1)); }
                else {
                    String fl = m.group(3);
                    boolean fixed = fl.contains("SYSTEM_FIXED") || fl.contains("POLICY_FIXED");
                    d.runtime.add(new Perm(m.group(1), "true".equals(m.group(2)), fixed));
                }
            }
        }
        return d;
    }

    /** "a/b.C:pkg/x.Y" chứa thành phần của pkg */
    static boolean hasComponent(String list, String pkg) {
        if (list == null) return false;
        for (String c : list.split(":")) if (c.startsWith(pkg + "/")) return true;
        return false;
    }

    /** quyền đặc biệt (appops) cho chỉnh: vẽ lên app khác, cài app khác, đọc thông báo sử dụng… */
    static final String[] SPECIAL_OPS = {"SYSTEM_ALERT_WINDOW", "REQUEST_INSTALL_PACKAGES", "GET_USAGE_STATS",
            "WRITE_SETTINGS", "MANAGE_EXTERNAL_STORAGE", "RUN_IN_BACKGROUND", "RUN_ANY_IN_BACKGROUND"};

    /** tên ngắn của quyền: android.permission.CAMERA -> CAMERA */
    static String shortPerm(String p) {
        int i = p.lastIndexOf('.');
        return i >= 0 && i < p.length() - 1 ? p.substring(i + 1) : p;
    }
}
