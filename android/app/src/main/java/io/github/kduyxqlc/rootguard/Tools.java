package io.github.kduyxqlc.rootguard;

import android.content.Context;
import android.content.res.AssetManager;
import android.os.Build;
import android.system.Os;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Bộ công cụ dòng lệnh đi kèm APK (tools/android/build.sh).
 * Nhị phân nằm ở nativeLibraryDir/lib<tên>.so (Android cấm chạy tệp trong files/ - W^X), nên app chỉ tạo
 * symlink tên ngắn trong files/bin trỏ tới đó. Tệp dữ liệu (terminfo, nanorc, runtime vim) đi qua assets
 * và được giải nén vào files/usr một lần cho mỗi bản cài.
 */
final class Tools {
    private Tools() {}

    /** công cụ chính: lib<tên>.so -> files/bin/<tên> */
    private static final String[] MAIN = {"bash", "nano", "curl", "jq", "less", "htop", "vim", "git", "busybox"};
    /**
     * Applet busybox không bao giờ được tạo symlink (kể cả khi hệ thống không có): shell, su, đăng nhập,
     * khởi động/tắt máy, mount… Những applet khác chỉ được tạo khi KHÔNG có lệnh cùng tên trong hệ thống,
     * để không đè toybox/lệnh của APatch. Mọi applet vẫn gọi được bằng: busybox <applet>.
     */
    private static final Set<String> BB_DENY = new HashSet<>(Arrays.asList(
            "sh", "ash", "hush", "su", "sudo", "login", "init", "linuxrc", "reboot", "halt", "poweroff",
            "mount", "umount", "losetup", "swapon", "swapoff", "chroot", "switch_root", "pivot_root",
            "insmod", "rmmod", "modprobe", "mdev", "setenforce", "getenforce", "vi", "less", "busybox"));
    private static final String[] SYS_BIN = {"/system/bin", "/system/xbin", "/vendor/bin", "/product/bin",
            "/system_ext/bin", "/data/adb/ap/bin"};

    static File bin(Context c) { return new File(c.getFilesDir(), "bin"); }
    static File usr(Context c) { return new File(c.getFilesDir(), "usr"); }

    /** Có bash đi kèm không (APK dựng kèm công cụ, đúng ABI arm64). */
    static boolean hasBash(Context c) { return new File(nativeDir(c), "libbash.so").isFile(); }

    private static String nativeDir(Context c) { return c.getApplicationInfo().nativeLibraryDir; }

    /** Chuẩn bị files/bin + files/usr. Gọi mỗi lần mở phiên; nhẹ khi đã giải nén. Không ném lỗi. */
    static void setup(Context c) {
        try {
            extractAssets(c);
        } catch (Exception ignored) {
        }
        try {
            links(c);
        } catch (Exception ignored) {
        }
    }

    // ---------- symlink ----------
    private static void links(Context c) throws Exception {
        String nd = nativeDir(c);
        File bin = bin(c);
        bin.mkdirs();
        // chỉ dựng lại khi app được cài/cập nhật (nativeLibraryDir hoặc lúc cập nhật đổi): đỡ giật khi mở terminal
        long upd = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime;
        String want = nd + " " + upd;
        File st = new File(bin, ".rglinks");
        try {
            if (st.isFile() && want.equals(readLines(st).get(0)) && new File(bin, "bash").exists()) return;
        } catch (Exception ignored) {
        }
        // nativeLibraryDir đổi mỗi lần cập nhật app (/data/app/~~…/lib/arm64): xoá symlink cũ rồi tạo lại
        File[] old = bin.listFiles();
        if (old != null) for (File f : old) if (isLink(f)) f.delete();
        Set<String> made = new HashSet<>();
        for (String t : MAIN) {
            File so = new File(nd, "lib" + t + ".so");
            if (so.isFile()) { link(so, new File(bin, t)); made.add(t); }
        }
        // vim: thêm vi/view chỉ khi hệ thống không có vi
        if (made.contains("vim") && !inSystem("vi")) link(new File(nd, "libvim.so"), new File(bin, "vi"));

        // git: các lệnh con tìm trong GIT_EXEC_PATH theo tên git-<lệnh>
        File gx = gitExec(c);
        gx.mkdirs();
        File[] og = gx.listFiles();
        if (og != null) for (File f : og) if (isLink(f)) f.delete();
        File git = new File(nd, "libgit.so"), http = new File(nd, "libgit-remote-http.so");
        if (git.isFile()) {
            for (String n : new String[]{"git", "git-upload-pack", "git-receive-pack", "git-upload-archive"})
                link(git, new File(gx, n));
            new File(usr(c), "share/git-core/templates").mkdirs();
        }
        if (http.isFile())
            for (String n : new String[]{"git-remote-http", "git-remote-https", "git-remote-ftp", "git-remote-ftps"})
                link(http, new File(gx, n));

        // busybox: chỉ lấp chỗ trống, không đè lệnh hệ thống
        File bb = new File(nd, "libbusybox.so");
        File list = new File(usr(c), "share/busybox.applets");
        if (bb.isFile() && list.isFile()) {
            for (String a : readLines(list)) {
                a = a.trim();
                if (!a.matches("[A-Za-z0-9_.\\[-]{1,32}") || BB_DENY.contains(a) || made.contains(a) || inSystem(a))
                    continue;
                File l = new File(bin, a);
                if (!l.exists() && !isLink(l)) link(bb, l);
            }
        }
        write(st, want + "\n");
    }

    static File gitExec(Context c) { return new File(usr(c), "libexec/git-core"); }

    private static boolean inSystem(String name) {
        for (String d : SYS_BIN) if (new File(d, name).exists()) return true;
        return false;
    }

    private static boolean isLink(File f) {
        try {
            return (Os.lstat(f.getPath()).st_mode & 0170000) == 0120000;   // S_IFLNK
        } catch (Exception e) {
            return false;
        }
    }

    private static void link(File target, File l) {
        try {
            if (isLink(l) || l.exists()) l.delete();
            Os.symlink(target.getPath(), l.getPath());
        } catch (Exception ignored) {
        }
    }

    // ---------- assets ----------
    private static void extractAssets(Context c) throws Exception {
        AssetManager am = c.getAssets();
        List<String> files;
        try (InputStream in = am.open("rgtools.list")) {
            files = readLines(in);
        } catch (Exception e) {
            return;   // APK dựng không kèm công cụ
        }
        long stamp = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime;
        File st = new File(usr(c), ".rgstamp");
        String want = Long.toString(stamp);
        if (st.isFile() && want.equals(readLines(st).isEmpty() ? "" : readLines(st).get(0))) return;
        String fdir = c.getFilesDir().getAbsolutePath();
        byte[] buf = new byte[16384];
        for (String rel : files) {
            rel = rel.trim();
            if (rel.isEmpty() || !rel.startsWith("usr/") || rel.contains("..")) continue;
            File out = new File(c.getFilesDir(), rel);
            out.getParentFile().mkdirs();
            try (InputStream in = am.open(rel); OutputStream o = new FileOutputStream(out)) {
                int n;
                while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            }
        }
        // đường dẫn dịch sẵn là /data/data/<gói>/files; người dùng phụ có thư mục khác -> sửa nanorc
        File nanorc = new File(usr(c), "etc/nanorc");
        if (nanorc.isFile()) {
            String t = String.join("\n", readLines(nanorc)).replace("/data/data/" + c.getPackageName() + "/files", fdir);
            write(nanorc, t + "\n");
        }
        write(st, want + "\n");
    }

    /** Biến môi trường cho shell THƯỜNG (không root). Shell root do `rguard term` dựng riêng, không dùng các biến này. */
    static List<String> env(Context c) {
        String home = c.getFilesDir().getAbsolutePath();
        String u = usr(c).getAbsolutePath();
        List<String> e = new ArrayList<>();
        e.add("PATH=" + bin(c).getAbsolutePath() + ":/data/adb/ap/bin:/system/bin:/system/xbin:/vendor/bin");
        e.add("HOME=" + home);
        e.add("TERMINFO=" + u + "/share/terminfo");
        e.add("VIMRUNTIME=" + u + "/share/vim");
        e.add("GIT_EXEC_PATH=" + gitExec(c).getAbsolutePath());
        e.add("GIT_TEMPLATE_DIR=" + u + "/share/git-core/templates");
        // Android 14+: kho CA cập nhật được nằm trong APEX conscrypt
        String ca = Build.VERSION.SDK_INT >= 34 && new File("/apex/com.android.conscrypt/cacerts").isDirectory()
                ? "/apex/com.android.conscrypt/cacerts" : "/system/etc/security/cacerts";
        e.add("GIT_SSL_CAPATH=" + ca);
        e.add("RG_CAPATH=" + ca);
        e.add("PAGER=less");
        e.add("EDITOR=nano");
        return e;
    }

    /** ~/.bashrc mặc định (chỉ tạo khi chưa có) + ~/.curlrc trỏ kho CA. */
    static void dotfiles(Context c) {
        File home = c.getFilesDir();
        File rc = new File(home, ".bashrc");
        if (!rc.exists()) {
            write(rc, "# Root Guard: tạo lần đầu, sửa thoải mái\n"
                    + "HISTSIZE=2000\n"
                    + "PS1='\\[\\e[1;31m\\]\\u\\[\\e[0m\\]:\\[\\e[1;34m\\]\\w\\[\\e[0m\\]\\$ '\n"
                    + "alias ls='ls --color=auto' ll='ls -l'\n");
        }
        File curlrc = new File(home, ".curlrc");
        if (!curlrc.exists() && Build.VERSION.SDK_INT >= 34 && new File("/apex/com.android.conscrypt/cacerts").isDirectory())
            write(curlrc, "capath = /apex/com.android.conscrypt/cacerts\n");
    }

    /**
     * rc của shell THƯỜNG (không root): nạp ~/.bashrc rồi thêm hàm rguard báo cần mở cổng. Viết lại mỗi phiên
     * (đổi ngôn ngữ thì theo). Shell root không dùng tệp này (xem newSession: rguard term dựng môi trường riêng).
     */
    static void writeNoRootRc(File f, String hint) { writeNoRootRc(f, hint, null); }

    /** app Tools đặt lại: hàm fm mở đúng app đang dùng, và báo mã thoát của lệnh qua tiêu đề cửa sổ */
    static String fmTarget;

    /** motd != null: ghi ~/.rg_motd và in một lần mỗi phiên (RG_NOMOTD=1 hoặc ~/.hushlogin để ẩn) */
    static void writeNoRootRc(File f, String hint, String motd) {
        String q = "'" + hint.replace("'", "'\\''") + "'";
        String m = "";
        if (motd != null) {
            write(new File(f.getParentFile(), ".rg_motd"), motd);
            m = "[ -z \"$RG_NOMOTD\" ] && [ -z \"$RG_MOTD_SHOWN\" ] && [ ! -e \"$HOME/.hushlogin\" ] && cat \"$HOME/.rg_motd\" 2>/dev/null\n"
                    + "export RG_MOTD_SHOWN=1\n";
        }
        write(f, "# Root Guard: tạo tự động mỗi phiên (shell không root). Sửa ~/.bashrc thay vì tệp này.\n"
                + "[ -n \"$BASH_VERSION\" ] && [ -f \"$HOME/.bashrc\" ] && . \"$HOME/.bashrc\"\n"
                + "rguard() { echo " + q + " >&2; return 1; }\n"
                + (fmTarget == null ? HELPERS : HELPERS.replaceAll("io\\.github\\.kduyxqlc\\.rootguard/\\.(EntryActivity|MainActivity)", fmTarget)
                + "[ -n \"$BASH_VERSION\" ] && PROMPT_COMMAND='printf \"\\033]0;rgrc %s %s\\007\" \"$?\" \"$RANDOM\"'\n") + m);
    }

    /**
     * Lời chào (MOTD) của shell THƯỜNG, giống kiểu Termux nhưng của Root Guard: tên + phiên bản, trạng thái shell,
     * lệnh nhanh, tài liệu, báo lỗi. Bản của shell root: term_motd trong modules/root_guard/bin/rg.
     */
    static String motd(boolean en, String app, String module) {
        String e = "\033", b = e + "[1m", r = e + "[1;31m", y = e + "[1;33m", d = e + "[2m", c = e + "[36m", z = e + "[0m";
        StringBuilder s = new StringBuilder();
        s.append(r).append("▌Root Guard").append(z).append(" app ").append(app)
                .append(module != null ? " · module " + module : "").append('\n');
        s.append(y).append(en ? "$ Normal shell" : "$ Shell thường").append(z)
                .append(en ? " - no root" : " - không root").append("\n\n");
        s.append(b).append(en ? "Quick commands" : "Lệnh nhanh").append(z).append(d)
                .append(en ? " (rguard needs the gate open):" : " (rguard cần mở cổng ở Trang chủ):").append(z).append('\n');
        String[][] k = {
                {"rguard check", "quét nhanh", "quick scan"},
                {"rguard test chucnang -v", "tự kiểm", "self-test"},
                {"rguard update", "cập nhật", "update"},
                {"rguard pkg list|install", "gói thêm", "extra packages"},
                {"x pack sha scan fm", "tiện ích tệp", "file helpers"},
                {"rguard help", "mọi lệnh", "all commands"}};
        for (String[] l : k) {
            s.append("  ").append(c).append(l[0]).append(z);
            for (int i = l[0].length(); i < 25; i++) s.append(' ');
            s.append(en ? l[2] : l[1]).append('\n');
        }
        s.append('\n').append(en ? "Docs" : "Tài liệu").append(": https://github.com/kduyxqlc/rootguard\n");
        s.append(en ? "Issues" : "Báo lỗi").append(": github.com/kduyxqlc/rootguard/issues\n");
        s.append(d).append(en ? "Hide this" : "Ẩn lời chào").append(": touch ~/.hushlogin").append(z).append("\n\n");
        return s.toString();
    }

    /**
     * Hàm tiện ích cho CẢ HAI shell (giống tab Tệp): x, pack, sha, scan, fm. Shell root có bản y hệt trong
     * modules/root_guard/bin/rg (cmd_term, giữa hai dòng rg-helpers); ToolsHelpersTest kiểm hai bản khớp nhau.
     * POSIX sh (bash, mksh, dash). Không dùng gì trong thư mục app; đường dẫn luôn là đối số trong nháy kép.
     */
    static final String HELPERS = String.join("\n",
            "# rg-helpers-begin",
            "x() { [ -f \"$1\" ] || { echo 'Dùng/Usage: x <tệp nén/archive> [thư mục/dir]' >&2; return 1; }",
            "  d_=${2:-.}; mkdir -p -- \"$d_\" || return 1",
            "  case $1 in",
            "    *.zip|*.ZIP|*.apk|*.jar) unzip -o \"$1\" -d \"$d_\";;",
            "    *.tar.gz|*.tgz) tar -xzf \"$1\" -C \"$d_\";;",
            "    *.tar.xz|*.txz) tar -xJf \"$1\" -C \"$d_\";;",
            "    *.tar.bz2|*.tbz2) tar -xjf \"$1\" -C \"$d_\";;",
            "    *.tar) tar -xf \"$1\" -C \"$d_\";;",
            "    *.gz) gzip -dkc -- \"$1\" > \"$d_/$(basename -- \"${1%.gz}\")\";;",
            "    *) echo 'x: không hỗ trợ / unsupported (zip, tar, tar.gz, tar.xz, tar.bz2, gz)' >&2; return 1;;",
            "  esac; }",
            "pack() { [ $# -ge 2 ] || { echo 'Dùng/Usage: pack <ra/out.tar.gz|.tar|.zip> <tệp/files...>' >&2; return 1; }",
            "  o_=$1; shift; { [ -e \"$o_\" ] || [ -L \"$o_\" ]; } && { echo \"pack: đã có / exists: $o_\" >&2; return 1; }",
            "  case $o_ in",
            "    *.tar.gz|*.tgz) tar -czf \"$o_\" -- \"$@\";;",
            "    *.tar) tar -cf \"$o_\" -- \"$@\";;",
            "    *.zip) if command -v zip >/dev/null 2>&1; then zip -r \"$o_\" -- \"$@\"",
            "      else echo 'pack: máy không có lệnh zip - dùng .tar.gz, hoặc tab Tệp › Nén / no zip command - use .tar.gz or Files › Compress' >&2; return 1; fi;;",
            "    *) echo 'pack: chọn đuôi .tar.gz, .tar hoặc .zip / use .tar.gz, .tar or .zip' >&2; return 1;;",
            "  esac; }",
            "sha() { [ $# -ge 1 ] || { echo 'Dùng/Usage: sha <tệp/file...>' >&2; return 1; }; sha256sum -- \"$@\"; }",
            "scan() { [ $# -ge 1 ] || { echo 'Dùng/Usage: scan <tệp/file .sh|.zip>' >&2; return 1; }; rguard scan \"$1\"; }",
            "fm() { p_=${1:-.}; case $p_ in /*) ;; *) p_=$PWD/$p_;; esac",
            "  case $p_ in *\"",
            "\"*) echo 'fm: tên lạ / bad name' >&2; return 1;; esac",
            "  { [ -e \"$p_\" ] || [ -L \"$p_\" ]; } || { echo \"fm: không thấy / not found: $p_\" >&2; return 1; }",
            "  o_=$(/system/bin/am start -n io.github.kduyxqlc.rootguard/.EntryActivity -a io.github.kduyxqlc.rootguard.FILES --es rg_fm_path \"$p_\" 2>&1)",
            "  case $o_ in *Error*) /system/bin/am start -n io.github.kduyxqlc.rootguard/.MainActivity -a io.github.kduyxqlc.rootguard.FILES --es rg_fm_path \"$p_\" >/dev/null 2>&1 \\",
            "    || echo 'fm: không mở được app / could not open the app' >&2;; esac; }",
            "# rg-helpers-end",
            "");

    // ---------- tiện ích ----------
    private static List<String> readLines(File f) throws Exception {
        try (InputStream in = new java.io.FileInputStream(f)) {
            return readLines(in);
        }
    }

    private static List<String> readLines(InputStream in) throws Exception {
        List<String> l = new ArrayList<>();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String s;
        while ((s = r.readLine()) != null) l.add(s);
        return l;
    }

    private static void write(File f, String s) {
        try (OutputStream o = new FileOutputStream(f)) {
            o.write(s.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }
}
