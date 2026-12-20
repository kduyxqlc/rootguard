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
 * Chỉ phục vụ tệp thường dưới /storage (đường thật sau khi giải liên kết), không bao giờ thư mục riêng của app
 * hay tệp của root.
 */
public final class ShareProvider extends ContentProvider {
    static String authority(Context c) { return c.getPackageName() + ".share"; }

    static Uri uriFor(Context c, String path) {
        return new Uri.Builder().scheme("content").authority(authority(c)).appendPath("f").appendEncodedPath(Uri.encode(path, "/").replaceFirst("^/", "")).build();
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

    @Override public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode == null || !mode.equals("r")) throw new FileNotFoundException("read only");
        return ParcelFileDescriptor.open(allowed(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] proj, String sel, String[] args, String order) {
        File f;
        try { f = allowed(uri); } catch (FileNotFoundException e) { return null; }
        String[] cols = proj != null ? proj : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(cols);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = f.getName();
            else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = f.length();
        }
        c.addRow(row);
        return c;
    }

    @Override public String getType(Uri uri) { return mime(uri.getPath() == null ? "" : uri.getPath()); }
    @Override public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}
