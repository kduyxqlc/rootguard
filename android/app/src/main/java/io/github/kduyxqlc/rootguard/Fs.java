package io.github.kduyxqlc.rootguard;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Lớp thao tác tệp cho tab Tệp: một tập lệnh shell CỐ ĐỊNH (SCRIPT) chạy bằng uid của app (chế độ thường) hoặc
 * bằng root qua su (chế độ root, khi cổng mở).
 *
 * Cách truyền đường dẫn (an toàn với mọi tên tệp):
 *  - Chuỗi lệnh đưa cho su / sh -c là hằng số, KHÔNG BAO GIỜ ghép tên tệp hay dữ liệu người dùng vào.
 *  - Đối số (thao tác + đường dẫn) đi qua stdin: dòng 1 là số đối số N, rồi N dòng, mỗi dòng một đối số. Tập lệnh đọc
 *    bằng `IFS= read -r` và dựng lại "$@" bằng `set -- "$@" "$a"`, nên đối số chỉ là dữ liệu, không bao giờ bị shell
 *    phân tích thành mã. Vì vậy tên có NUL hoặc xuống dòng bị từ chối (check()). Phần còn lại của stdin là nội dung
 *    (khi lưu tệp).
 *  - Mọi đường dẫn đều tuyệt đối (bắt đầu bằng /), nên không bao giờ bị hiểu là tuỳ chọn của lệnh; vẫn thêm `--`.
 *  - su được gọi bằng env -i và đường tuyệt đối, bên trong lại env -i: không mang PATH/HOME… của app vào root.
 */
final class Fs {
    private Fs() {}

    /** shell cho chế độ thường; test JVM đổi thành /bin/sh */
    static String SH = "/system/bin/sh";
    static final int MAX_ENTRIES = 5000;

    static final class Entry {
        String name;
        char type;          // d thư mục, f tệp, l liên kết, o khác (thiết bị, ống, socket)
        boolean linkDir;    // liên kết trỏ tới thư mục
        long size, mtime;   // mtime: giây
        String perm = "", owner = "", group = "";
        String target;      // đích của liên kết (ls -l), null nếu không biết
        boolean isDir() { return type == 'd' || (type == 'l' && linkDir); }
    }

    static final class Listing {
        final List<Entry> entries = new ArrayList<>();
        boolean more;       // quá MAX_ENTRIES
        int skipped;        // tên có xuống dòng: không hiện
    }

    static final class Result {
        int code;
        String out = "", err = "";
        boolean ok() { return code == 0; }
    }

    // ---------------- tập lệnh cố định ----------------
    // Không chứa dấu nháy đơn (được bọc trong '…' khi chạy qua su). Chỉ dùng lệnh hệ thống (toybox) theo PATH cố định.
    static final String SCRIPT = String.join("\n",
            "PATH=/system/bin:/system/xbin:/vendor/bin:/usr/bin:/bin; export PATH; LC_ALL=C; export LC_ALL",
            "IFS= read -r n || exit 90",
            "case $n in \"\"|*[!0-9]*) exit 90;; esac",
            "set --",
            "while [ \"$n\" -gt 0 ]; do IFS= read -r a || exit 90; set -- \"$@\" \"$a\"; n=$((n-1)); done",
            "op=$1; shift",
            "NL=\"",
            "\"",
            "F=\"%f/%s/%Y/%a/%U/%G/%n\"",
            "ex() { [ -e \"$1\" ] || [ -L \"$1\" ]; }",
            "case $op in",
            // ls <thư mục> <ẩn 0|1> <tối đa>: một dòng stat mỗi mục (tên ở cuối, không chứa /), LD/<tên> cho liên kết tới thư mục
            "ls) d=$1; h=$2; max=$3; cd -- \"$d\" || exit 2; set --; c=0; sk=0",
            "  for f in * .[!.]* ..?*; do",
            "    ex \"$f\" || continue",
            "    case $f in .*) [ \"$h\" = 1 ] || continue;; esac",
            "    case $f in *\"$NL\"*) sk=$((sk+1)); continue;; esac",
            "    c=$((c+1)); if [ $c -gt \"$max\" ]; then echo MORE/; break; fi",
            "    set -- \"$@\" \"./$f\"; [ -L \"$f\" ] && [ -d \"$f\" ] && echo \"LD/$f\"",
            // đích liên kết (dạng ls -l): LT/<tên>/<đích>; tên không chứa /, đích có xuống dòng thì bỏ
            "    if [ -L \"$f\" ]; then t=$(readlink -- \"$f\" 2>/dev/null); case $t in *\"$NL\"*) ;; *) echo \"LT/$f/$t\";; esac; fi",
            "    if [ $# -ge 400 ]; then stat -c \"$F\" -- \"$@\"; set --; fi",
            "  done",
            "  [ $# -gt 0 ] && stat -c \"$F\" -- \"$@\"; echo \"SKIP/$sk\";;",
            "stat) stat -c \"%f/%s/%Y/%a/%U/%G/%u/%g/%h\" -- \"$1\" || exit 2",
            "  echo \"CTX/$(ls -dZ -- \"$1\" 2>/dev/null | cut -d\" \" -f1)\"",
            "  [ -L \"$1\" ] && echo \"LNK/$(readlink -- \"$1\")\"",
            "  [ -d \"$1\" ] && echo DIR/; true;;",
            "du) du -sk -- \"$1\" 2>/dev/null | cut -f1;;",
            // dung lượng thư mục cho danh sách (nền): giới hạn giây, không đi sang phân vùng khác; hết giờ -> TO
            "dus) T=; [ -x /system/bin/timeout ] && T=\"timeout $2\"; o=$($T du -skx -- \"$1\" 2>/dev/null); [ $? = 124 ] && { echo TO; exit 0; }; echo \"${o%%[!0-9]*}\";;",
            "sha) sha256sum -- \"$1\" | cut -d\" \" -f1;;",
            "mkdir) ex \"$1\" && { echo EXISTS >&2; exit 17; }; mkdir -- \"$1\";;",
            "touch) ex \"$1\" && { echo EXISTS >&2; exit 17; }; set -C; : > \"$1\";;",
            "rename) ex \"$2\" && { echo EXISTS >&2; exit 17; }; mv -- \"$1\" \"$2\";;",
            // mv|cp <đích> <nguồn…>: không ghi đè mục đã có
            "mv|cp) d=$1; shift; r=0; for s; do b=${s##*/}; if ex \"$d/$b\"; then echo \"EXISTS $b\" >&2; r=17; continue; fi",
            "  if [ $op = mv ]; then mv -- \"$s\" \"$d/$b\" || r=1; elif [ \"$(id -u)\" = 0 ]; then cp -a -- \"$s\" \"$d/$b\" || r=1; else cp -RP -- \"$s\" \"$d/$b\" || r=1; fi; done; exit $r;;",
            // xoá chính liên kết, không đi theo (không có / ở cuối: check() đã chuẩn hoá)
            "rm) r=0; for f; do rm -rf -- \"$f\" || r=1; ex \"$f\" && r=1; done; exit $r;;",
            "chmod) chmod -- \"$1\" \"$2\";;",
            "read) head -c \"$2\" -- \"$1\";;",
            // ghi tệp: nhận đủ vào tệp tạm trước rồi mới chép đè (đầy bộ nhớ thì tệp cũ còn nguyên; giữ chủ/quyền/liên kết).
            // Thư mục không tạo được tệp (/sys, /proc…): ghi thẳng.
            "write) t=\"$1.rgtmp.$$\"; if ( set -C; : > \"$t\" ) 2>/dev/null; then cat > \"$t\" && cat \"$t\" > \"$1\"; r=$?; rm -f -- \"$t\"; exit $r; else cat > \"$1\"; fi;;",
            "cat) cat -- \"$1\";;",
            "newout) ex \"$1\" && { echo EXISTS >&2; exit 17; }; set -C; cat > \"$1\";;",
            "zlist) unzip -l \"$1\";;",
            "tlist) case $1 in *.gz|*.tgz) tar -tzvf \"$1\";; *) tar -tvf \"$1\";; esac;;",
            "tnames) case $1 in *.gz|*.tgz) tar -tzf \"$1\";; *) tar -tf \"$1\";; esac;;",
            "unzip) mkdir -p -- \"$2\" && unzip -o -q \"$1\" -d \"$2\";;",
            "untar) mkdir -p -- \"$2\" || exit 1; case $1 in *.gz|*.tgz) tar -xzf \"$1\" -C \"$2\";; *) tar -xf \"$1\" -C \"$2\";; esac;;",
            // tar <thư mục> <tệp ra> <tên…>
            "tar) d=$1; o=$2; shift 2; ex \"$o\" && { echo EXISTS >&2; exit 17; }; cd -- \"$d\" || exit 2",
            "  case $o in *.gz|*.tgz) tar -czf \"$o\" -- \"$@\";; *) tar -cf \"$o\" -- \"$@\";; esac;;",
            // files <thư mục> <tên…>: mọi tệp thường bên dưới (cho nén zip), F/<đường tương đối> hoặc D/<thư mục>
            "files) cd -- \"$1\" || exit 2; shift; find \"$@\" \\( -type f -o -type d \\) 2>/dev/null | while IFS= read -r p; do",
            "  if [ -d \"$p\" ]; then echo \"D/$p\"; else echo \"F/$p\"; fi; done;;",
            "find) find \"$1\" -iname \"*$2*\" 2>/dev/null | head -n \"$3\";;",
            "*) echo \"bad op\" >&2; exit 91;;",
            "esac");

    static {
        if (SCRIPT.indexOf('\'') >= 0) throw new IllegalStateException("SCRIPT must not contain single quotes");
    }

    /** lệnh chạy SCRIPT (đối số đi qua stdin) */
    static String[] command(boolean root) {
        if (!root) return new String[]{SH, "-c", SCRIPT, "rgfs"};
        String inner = "exec /system/bin/env -i PATH=/system/bin:/system/xbin:/vendor/bin LANG=C.UTF-8 /system/bin/sh -c '"
                + SCRIPT + "' rgfs";
        return new String[]{"/system/bin/env", "-i", "PATH=/system/bin", "/system/bin/su", "-c", Su.R0 + inner};
    }

    // ---------------- đường dẫn ----------------
    /** null nếu dùng được làm đối số; ngược lại là lý do (đường tương đối, NUL, xuống dòng, quá dài) */
    static String check(String p) {
        if (p == null || p.isEmpty()) return "empty";
        if (p.indexOf('\0') >= 0) return "nul";
        if (p.indexOf('\n') >= 0 || p.indexOf('\r') >= 0) return "newline";
        if (p.length() > 4000) return "long";
        return null;
    }

    static boolean absOk(String p) { return check(p) == null && p.startsWith("/"); }

    /** chuẩn hoá: tuyệt đối, bỏ //, ., .., không có / ở cuối (trừ "/") */
    static String norm(String p) {
        if (p == null || !p.startsWith("/")) return null;
        ArrayList<String> parts = new ArrayList<>();
        for (String s : p.split("/")) {
            if (s.isEmpty() || s.equals(".")) continue;
            if (s.equals("..")) { if (!parts.isEmpty()) parts.remove(parts.size() - 1); continue; }
            parts.add(s);
        }
        return "/" + String.join("/", parts);
    }

    static String join(String dir, String name) { return dir.equals("/") ? "/" + name : dir + "/" + name; }

    static String parent(String p) {
        int i = p.lastIndexOf('/');
        return i <= 0 ? "/" : p.substring(0, i);
    }

    static String base(String p) { return p.equals("/") ? "/" : p.substring(p.lastIndexOf('/') + 1); }

    /** tên tệp mới hợp lệ: không rỗng, không /, không . hay .., không ký tự điều khiển */
    static boolean nameOk(String n) {
        if (n == null || n.isEmpty() || n.length() > 255 || n.equals(".") || n.equals("..") || n.indexOf('/') >= 0) return false;
        for (int i = 0; i < n.length(); i++) if (n.charAt(i) < 0x20) return false;
        return true;
    }

    /** thư mục không bao giờ cho xoá/đổi tên (kể cả root) */
    static boolean critical(String p) {
        String n = norm(p);
        if (n == null) return true;
        String[] deny = {"/", "/system", "/vendor", "/product", "/system_ext", "/data", "/data/adb", "/data/data",
                "/data/app", "/data/media", "/data/media/0", "/data/user", "/data/user/0", "/sdcard", "/storage",
                "/storage/emulated", "/storage/emulated/0", "/storage/self", "/storage/self/primary", "/proc", "/sys",
                "/dev", "/apex", "/mnt", "/metadata", "/persist", "/odm", "/cache", "/data/adb/modules", "/data/adb/ap", "/data/adb/ksu", "/data/adb/kpm",
                "/data/adb/root_guard"};
        for (String d : deny) if (d.equals(n)) return true;
        return false;
    }

    /** stdin: số đối số, các đối số (mỗi dòng một), rồi nội dung */
    static byte[] request(byte[] payload, String... args) {
        StringBuilder sb = new StringBuilder();
        sb.append(args.length).append('\n');
        for (String a : args) {
            if (a == null || a.indexOf('\n') >= 0 || a.indexOf('\r') >= 0 || a.indexOf('\0') >= 0)
                throw new IllegalArgumentException("bad argument");
            sb.append(a).append('\n');
        }
        byte[] h = sb.toString().getBytes(StandardCharsets.UTF_8);
        if (payload == null || payload.length == 0) return h;
        byte[] all = new byte[h.length + payload.length];
        System.arraycopy(h, 0, all, 0, h.length);
        System.arraycopy(payload, 0, all, h.length, payload.length);
        return all;
    }

    // ---------------- chạy ----------------
    static Result run(boolean root, byte[] payload, int maxOut, String... args) {
        return runCmd(command(root), payload, maxOut, args);
    }

    /** chạy một lệnh cố định (tập lệnh khác, vd Apps.SCRIPT) với đối số qua stdin như trên */
    static Result runCmd(String[] cmd, byte[] payload, int maxOut, String... args) {
        Result r = new Result();
        Process p;
        try {
            byte[] in = request(payload, args);
            p = new ProcessBuilder(cmd).start();
            Thread errT = drain(p.getErrorStream(), 16 * 1024, r, true);
            try (OutputStream o = p.getOutputStream()) { o.write(in); } catch (Exception ignored) { }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            copyCapped(p.getInputStream(), out, maxOut);
            r.code = p.waitFor();
            errT.join(2000);
            r.out = out.toString("UTF-8");
        } catch (IllegalArgumentException e) {
            r.code = 92; r.err = "bad name";
        } catch (Exception e) {
            r.code = 93; r.err = String.valueOf(e.getMessage());
        }
        return r;
    }

    /** chạy và trả Process (đọc/ghi luồng: nén zip ở chế độ root). Đối số đã gửi sẵn nếu không cần stdin. */
    static Process start(boolean root, boolean keepStdin, String... args) throws Exception {
        byte[] in = request(null, args);
        Process p = new ProcessBuilder(command(root)).start();
        OutputStream o = p.getOutputStream();
        o.write(in);
        o.flush();
        if (!keepStdin) o.close();
        return p;
    }

    private static Thread drain(InputStream in, int max, Result r, boolean err) {
        Thread t = new Thread(() -> {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            try { copyCapped(in, o, max); } catch (Exception ignored) { }
            try { r.err = o.toString("UTF-8"); } catch (Exception ignored) { }
        });
        t.setDaemon(true);
        t.start();
        return t;
    }

    private static void copyCapped(InputStream in, ByteArrayOutputStream o, int max) throws Exception {
        byte[] b = new byte[16384];
        int n;
        while ((n = in.read(b)) > 0) if (o.size() < max) o.write(b, 0, Math.min(n, max - o.size()));
    }

    // ---------------- đọc kết quả ----------------
    static Listing parseLs(String out) {
        Listing l = new Listing();
        java.util.HashSet<String> linkDirs = new java.util.HashSet<>();
        java.util.HashMap<String, String> targets = new java.util.HashMap<>();
        ArrayList<String> lines = new ArrayList<>();
        for (String s : out.split("\n")) {
            if (s.startsWith("LD/")) linkDirs.add(s.substring(3));
            else if (s.startsWith("LT/")) { int i = s.indexOf('/', 3); if (i > 3) targets.put(s.substring(3, i), s.substring(i + 1)); }
            else if (s.equals("MORE/")) l.more = true;
            else if (s.startsWith("SKIP/")) { try { l.skipped = Integer.parseInt(s.substring(5).trim()); } catch (Exception ignored) { } }
            else lines.add(s);
        }
        for (String s : lines) {
            Entry e = parseStat(s);
            if (e == null) continue;
            e.linkDir = e.type == 'l' && linkDirs.contains(e.name);
            if (e.type == 'l') e.target = targets.get(e.name);
            l.entries.add(e);
        }
        return l;
    }

    /** một dòng "%f/%s/%Y/%a/%U/%G/./<tên>" */
    static Entry parseStat(String s) {
        String[] a = s.split("/", 7);
        if (a.length < 7 || !a[6].startsWith("./")) return null;
        try {
            Entry e = new Entry();
            int mode = Integer.parseInt(a[0], 16);
            int fmt = mode & 0170000;
            e.type = fmt == 0040000 ? 'd' : fmt == 0100000 ? 'f' : fmt == 0120000 ? 'l' : 'o';
            e.size = Long.parseLong(a[1]);
            e.mtime = Long.parseLong(a[2]);
            e.perm = a[3];
            e.owner = a[4];
            e.group = a[5];
            e.name = a[6].substring(2);
            if (e.name.isEmpty() || e.name.indexOf('/') >= 0) return null;
            return e;
        } catch (Exception x) {
            return null;
        }
    }

    /** tên mục trong `unzip -l` (Info-ZIP / ziptool): "  độ dài  ngày  giờ  tên" */
    static List<String> parseZipList(String out) {
        ArrayList<String> l = new ArrayList<>();
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("^\\s*(\\d+)\\s+(\\d[\\d/:.-]*)\\s+(\\d[\\d:]*)\\s+(.+)$");
        for (String s : out.split("\n")) {
            java.util.regex.Matcher m = p.matcher(s);
            if (m.matches()) l.add(m.group(4));
        }
        return l;
    }

    /** tar -tv: dòng bắt đầu bằng l (liên kết mềm) hoặc h (liên kết cứng) */
    static boolean tarHasLinks(String tv) {
        for (String s : tv.split("\n")) if (s.startsWith("l") || s.startsWith("h")) return true;
        return false;
    }

    /** mục nén thoát ra ngoài thư mục đích: đường tuyệt đối hoặc có thành phần .. */
    static boolean unsafeEntry(String name) {
        if (name.startsWith("/") || name.startsWith("\\")) return true;
        for (String s : name.split("[/\\\\]")) if (s.equals("..")) return true;
        return false;
    }

    /** rwx từ quyền bát phân ("755" -> rwxr-xr-x) */
    static String rwx(String oct) {
        try {
            int m = Integer.parseInt(oct, 8) & 0777;
            StringBuilder sb = new StringBuilder();
            for (int sh = 6; sh >= 0; sh -= 3) {
                sb.append((m >> sh & 4) != 0 ? 'r' : '-').append((m >> sh & 2) != 0 ? 'w' : '-').append((m >> sh & 1) != 0 ? 'x' : '-');
            }
            return sb.toString();
        } catch (Exception e) {
            return "?";
        }
    }

    /** chuỗi quyền kiểu ls -l: loại + rwx, kể cả setuid/setgid/sticky ("drwxrwx--x", "-rwsr-xr-x") */
    static String lsMode(Entry e) {
        char t = e.type == 'd' ? 'd' : e.type == 'l' ? 'l' : e.type == 'f' ? '-' : '?';
        String r = rwx(e.perm);
        if (r.length() != 9) return t + "?????????";
        char[] c = r.toCharArray();
        try {
            int m = Integer.parseInt(e.perm, 8);
            if ((m & 04000) != 0) c[2] = c[2] == 'x' ? 's' : 'S';
            if ((m & 02000) != 0) c[5] = c[5] == 'x' ? 's' : 'S';
            if ((m & 01000) != 0) c[8] = c[8] == 'x' ? 't' : 'T';
        } catch (Exception ignored) { }
        return t + new String(c);
    }

    /** kết quả op stat: là thư mục (kể cả liên kết tới thư mục) */
    static boolean statIsDir(String out) {
        for (String l : out.split("\n")) if (l.equals("DIR/")) return true;
        return false;
    }

    static boolean modeOk(String m) { return m != null && m.matches("[0-7]{3,4}"); }

    /** có ký tự điều khiển (gõ vào terminal sẽ thành phím bấm: Ctrl+C, Enter, Esc...) */
    static boolean hasControl(String s) {
        for (int i = 0; i < s.length(); i++) if (Character.isISOControl(s.charAt(i))) return true;
        return false;
    }

    /** đặt chuỗi trong nháy đơn cho sh (dán đường dẫn vào terminal) */
    static String sq(String s) { return "'" + s.replace("'", "'\\''") + "'"; }

    static String human(long b) {
        if (b < 1024) return b + " B";
        String[] u = {"KB", "MB", "GB", "TB"};
        double v = b;
        int i = -1;
        while (v >= 1024 && i < u.length - 1) { v /= 1024; i++; }
        return String.format(java.util.Locale.US, v < 10 ? "%.1f %s" : "%.0f %s", v, u[i]);
    }

    /** loại nén theo đuôi: zip, tgz, tar hoặc null */
    static String archiveKind(String name) {
        String n = name.toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".zip") || n.endsWith(".apk") || n.endsWith(".jar")) return "zip";
        if (n.endsWith(".tar.gz") || n.endsWith(".tgz")) return "tgz";
        if (n.endsWith(".tar")) return "tar";
        return null;
    }

    /** tên thư mục giải nén: bỏ đuôi nén */
    static String stripArchiveExt(String name) {
        String n = name.toLowerCase(java.util.Locale.ROOT);
        for (String e : new String[]{".tar.gz", ".tgz", ".tar", ".zip", ".apk", ".jar"})
            if (n.endsWith(e) && name.length() > e.length()) return name.substring(0, name.length() - e.length());
        return name + ".d";
    }

    /** lỗi root dễ hiểu: vùng /data/adb bị RootGuardK khoá ngoài bảo trì */
    static boolean lockedHint(String path, String err) {
        if (path == null || err == null) return false;
        String e = err.toLowerCase(java.util.Locale.ROOT);
        return path.startsWith("/data/adb") && (e.contains("permission denied") || e.contains("operation not permitted")
                || e.contains("eacces") || e.contains("eperm"));
    }
}
