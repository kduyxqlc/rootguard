package io.github.kduyxqlc.rootguard;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Những gì một APK đòi hỏi ở máy. Thuần Java: đọc được cả APK mà Android không chịu phân tích. */
final class ApkInfo {
    String pkg = "", version = "";
    long code;
    int min = 1, target, max;                 // 0 = không ghi
    boolean splitNeeded, isSplit, gms, integrity, bundle;
    int gl;                                   // 0x00030001 = OpenGL ES 3.1
    final Set<String> abis = new TreeSet<>(), libs = new LinkedHashSet<>(), perms = new TreeSet<>();
    final Map<String, Boolean> features = new LinkedHashMap<>();   // tên -> bắt buộc?

    /** @param more các APK con cùng app (đã cài thì Android tách riêng phần mã máy) */
    static ApkInfo read(File apk, List<File> more) throws IOException {
        ApkInfo i = new ApkInfo();
        try (ZipFile z = new ZipFile(apk)) {
            ZipEntry m = z.getEntry("AndroidManifest.xml");
            if (m == null) {
                // .xapk / .apks / .apkm: nhiều APK gói chung
                for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) if (e.nextElement().getName().endsWith(".apk")) { i.bundle = true; return i; }
                throw new IOException("không phải APK");
            }
            i.manifest(Axml.parse(bytes(z, m, 8 << 20)));
            i.scan(z, true);
        }
        for (File f : more) try (ZipFile z = new ZipFile(f)) { i.scan(z, false); }
        return i;
    }

    void manifest(List<Axml.Tag> tags) {
        for (Axml.Tag t : tags) switch (t.name) {
            case "manifest":
                pkg = t.get("package", ""); version = t.get("versionName", ""); code = t.num("versionCode", 0) & 0xffffffffL;
                isSplit = !t.get("split", "").isEmpty();
                splitNeeded |= t.yes("isSplitRequired", false) || !t.get("requiredSplitTypes", "").isEmpty();
                break;
            case "uses-sdk": min = sdk(t, "minSdkVersion", 1); target = sdk(t, "targetSdkVersion", min); max = t.num("maxSdkVersion", 0); break;
            case "application": splitNeeded |= t.yes("isSplitRequired", false); break;
            case "uses-feature":
                if (t.at.containsKey("glEsVersion")) { if (t.yes("required", true)) gl = Math.max(gl, t.num("glEsVersion", 0)); }
                else if (!t.get("name", "").isEmpty()) features.merge(t.get("name", ""), t.yes("required", true), (a, b) -> a || b);
                break;
            case "uses-library": case "uses-native-library": if (t.yes("required", true) && !t.get("name", "").isEmpty()) libs.add(t.get("name", "")); break;
            case "uses-permission": case "uses-permission-sdk-23": perms.add(t.get("name", "")); break;
            case "meta-data": gms |= "com.google.android.gms.version".equals(t.get("name", "")); splitNeeded |= "com.android.vending.splits.required".equals(t.get("name", "")) && t.yes("value", false); break;
            default:
        }
    }
    /** bản Android thử nghiệm ghi chữ (vd "Baklava") thay cho số: coi như đòi bản mới hơn mọi bản */
    private static int sdk(Axml.Tag t, String k, int def) { String v = t.get(k, ""); return v.isEmpty() ? def : v.matches("-?[0-9]{1,9}") ? Integer.parseInt(v) : 10000; }

    /** ghép lúc chạy: để nguyên chuỗi thì chính app này cũng chứa nó và tự nhận nhầm mình */
    private static final String INTEG = "L" + "com.google.android.play.core.integrity.".replace('.', '/');

    private void scan(ZipFile z, boolean dex) throws IOException {
        for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
            ZipEntry x = e.nextElement();
            String n = x.getName();
            if (n.startsWith("lib/") && n.endsWith(".so")) { String[] f = n.split("/"); if (f.length == 3) abis.add(f[1]); }
            else if (dex && !integrity && n.matches("classes[0-9]*\\.dex")) integrity = has(z, x, INTEG);
        }
    }

    private static boolean has(ZipFile z, ZipEntry e, String what) throws IOException {
        byte[] w = what.getBytes(java.nio.charset.StandardCharsets.US_ASCII), b = new byte[1 << 16];
        int k = 0;
        try (InputStream in = z.getInputStream(e)) {
            for (int n; (n = in.read(b)) > 0; ) for (int i = 0; i < n; i++) {
                if (b[i] == w[k]) { if (++k == w.length) return true; } else k = b[i] == w[0] ? 1 : 0;   // chuỗi bắt đầu bằng 'L', không lặp lại đầu của chính nó
            }
        }
        return false;
    }
    private static byte[] bytes(ZipFile z, ZipEntry e, int max) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[1 << 14];
        try (InputStream in = z.getInputStream(e)) { for (int n; (n = in.read(b)) > 0; ) { o.write(b, 0, n); if (o.size() > max) throw new IOException("manifest quá lớn"); } }
        return o.toByteArray();
    }
}
