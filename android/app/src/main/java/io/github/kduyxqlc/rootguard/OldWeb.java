package io.github.kduyxqlc.rootguard;

import android.content.Context;
import android.os.Environment;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** Từ app 0.21 không còn trình duyệt. Lần mở đầu sau khi cập nhật: cất dấu trang của người dùng ra Download, rồi xoá sạch dữ liệu web cũ. */
final class OldWeb {
    private OldWeb() {}

    static final String[] PREFS = {"rg_web", "rg_web_tabs", "rg_web_priv"};

    static void clean(Context c) {
        try {
            File data = c.getDataDir();
            File prefs = new File(data, "shared_prefs/rg_web.xml");
            if (prefs.isFile()) {
                String h = html(c.getSharedPreferences(PREFS[0], 0).getString("bm", ""));
                // chưa ghi được ra Download (chưa có quyền bộ nhớ) thì giữ nguyên, lần mở sau thử lại
                if (h != null && !save(h)) return;
            }
            for (String p : PREFS) c.deleteSharedPreferences(p);
            File[] l = data.listFiles();
            if (l != null) for (File f : l) if (f.getName().startsWith("app_webview")) rm(f);
            for (String n : new String[]{"web_private", "webview.txt"}) new File(c.getFilesDir(), n).delete();
        } catch (Throwable ignored) { }
    }

    /** dấu trang "tên<TAB>https://…" thành tệp HTML mà trình duyệt nào cũng nhập được; không có dấu trang nào thì null */
    static String html(String bm) {
        StringBuilder b = new StringBuilder();
        for (String s : bm.split("\n")) {
            int i = s.indexOf('\t');
            if (i > 0 && s.startsWith("https://", i + 1)) b.append("<DT><A HREF=\"").append(esc(s.substring(i + 1))).append("\">").append(esc(s.substring(0, i))).append("</A>\n");
        }
        return b.length() == 0 ? null : "<!DOCTYPE NETSCAPE-Bookmark-file-1>\n<META CHARSET=\"UTF-8\">\n<TITLE>Bookmarks</TITLE>\n<DL><p>\n" + b + "</DL><p>\n";
    }

    private static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }

    private static boolean save(String h) {
        File d = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "RootGuard");
        d.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(d, "dau-trang.html"))) {
            o.write(h.getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void rm(File f) {
        if (!java.nio.file.Files.isSymbolicLink(f.toPath())) {
            File[] l = f.listFiles();
            if (l != null) for (File x : l) rm(x);
        }
        f.delete();
    }
}
