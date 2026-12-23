package io.github.kduyxqlc.rootguard;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import java.io.File;
import java.io.FileNotFoundException;
import java.util.Locale;

/**
 * Cho app khác đọc (chỉ đọc) một tệp ở bộ nhớ trong khi người dùng bấm Mở bằng / Chia sẻ ở tab Tệp.
 * Không export: app khác chỉ đọc được đúng URI được cấp quyền tạm (FLAG_GRANT_READ_URI_PERMISSION).
 * Chỉ phục vụ tệp thường dưới /storage (đường thật sau khi giải liên kết) và log tự kiểm app vừa soạn (cache/share);
 * không bao giờ thư mục riêng khác của app hay tệp của root.
 */
public final class ShareProvider extends ContentProvider {
    static String authority(Context c) { return c.getPackageName() + ".share"; }

    static Uri uriFor(Context c, String path) {
        return new Uri.Builder().scheme("content").authority(authority(c)).appendPath("f").appendEncodedPath(Uri.encode(path, "/").replaceFirst("^/", "")).build();
    }

    /** tệp log vừa soạn (cache/share/<tên>): chỉ đúng thư mục này, chỉ tên dạng RootGuard_test_*.txt */
    static final String LOG_NAME = "RootGuard_test_[0-9_]{1,20}\\.txt";
    static File logDir(Context c) { return new File(c.getCacheDir(), "share"); }
    static Uri logUri(Context c, String name) {
        return new Uri.Builder().scheme("content").authority(authority(c)).appendPath("log").appendPath(name).build();
    }
    private File resolve(Uri u) throws FileNotFoundException {
        java.util.List<String> seg = u.getPathSegments();
        if (seg.size() == 2 && "log".equals(seg.get(0)) && getContext() != null) {
            File f = new File(logDir(getContext()), seg.get(1));
            if (!seg.get(1).matches(LOG_NAME) || !f.isFile()) throw new FileNotFoundException();
            return f;
        }
        return allowed(u);
    }
    static String mime(String path) {
        String n = path.toLowerCase(Locale.ROOT);
        int dot = n.lastIndexOf('.');
        String t = dot >= 0 ? MimeTypeMap.getSingleton().getMimeTypeFromExtension(n.substring(dot + 1)) : null;
        if (t == null && (n.endsWith(".sh") || n.endsWith(".prop") || n.endsWith(".log") || n.endsWith(".conf"))) t = "text/plain";
        return t != null ? t : "application/octet-stream";
    }

    /** đường được phép: tệp thường thật dưới /storage/ */
    static File allowed(Uri u) throws FileNotFoundException {
        java.util.List<String> seg = u.getPathSegments();
        if (seg.size() < 2 || !"f".equals(seg.get(0))) throw new FileNotFoundException();
        String p = "/" + android.text.TextUtils.join("/", seg.subList(1, seg.size()));
        if (!Fs.absOk(p)) throw new FileNotFoundException();
        File f = new File(p);
        String real;
        try { real = f.getCanonicalPath(); } catch (Exception e) { throw new FileNotFoundException(); }
        if (!real.startsWith("/storage/") || real.contains("/Android/data/") || real.contains("/Android/obb/") || !new File(real).isFile())
            throw new FileNotFoundException();
        return new File(real);
    }

    // ---- chữ vừa soạn để gửi: chỉ nằm trong bộ nhớ, không ghi ra đĩa; soạn cái mới thì cái cũ mất ----
    private static volatile byte[] mem;
    private static volatile String memName;
    static Uri memUri(Context c, String name, byte[] data) {
        mem = data; memName = name;
        return new Uri.Builder().scheme("content").authority(authority(c)).appendPath("mem").appendPath(name).build();
    }
    private static byte[] memOf(Uri u) {
        java.util.List<String> seg = u.getPathSegments();
        return seg.size() == 2 && "mem".equals(seg.get(0)) && seg.get(1).equals(memName) ? mem : null;
    }

    @Override public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode == null || !mode.equals("r")) throw new FileNotFoundException("read only");
        final byte[] m = memOf(uri);
        if (m != null) return openPipeHelper(uri, "text/plain", null, m, (out, u, t, o, d) -> {
            try (java.io.OutputStream w = new ParcelFileDescriptor.AutoCloseOutputStream(out)) { w.write(d); } catch (java.io.IOException ignored) { }   // app nhận đóng sớm
        });
        return ParcelFileDescriptor.open(resolve(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] proj, String sel, String[] args, String order) {
        byte[] m = memOf(uri);
        String name = memName;
        long size = m == null ? 0 : m.length;
        if (m == null) try { File f = resolve(uri); name = f.getName(); size = f.length(); } catch (FileNotFoundException e) { return null; }
        String[] cols = proj != null ? proj : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(cols);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = name;
            else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = size;
        }
        c.addRow(row);
        return c;
    }

    @Override public String getType(Uri uri) { return mime(uri.getPath() == null ? "" : uri.getPath()); }
    @Override public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}
