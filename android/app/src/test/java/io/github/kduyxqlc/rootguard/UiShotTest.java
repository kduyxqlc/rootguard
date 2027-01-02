package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertEquals;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/**
 * Ảnh chụp giao diện trên JVM (Robolectric, đồ hoạ native) ở cấu hình giống máy thử: 1080x2340, 440dpi.
 * Chạy: ./gradlew testDebugUnitTest → ảnh ở ui-shots/.
 * Cũng kiểm vài lỗi dễ thấy: chữ bị cắt (ellipsis/tràn), nút nhỏ hơn 44dp.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w393dp-h851dp-port-night-440dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SuppressWarnings("unchecked")
public class UiShotTest {
    private File rg;
    private final StringBuilder problems = new StringBuilder();

    @Before
    public void setUp() throws Exception {
        File files = RuntimeEnvironment.getApplication().getFilesDir();
        rg = new File(files, "rg.0001.test");
        rg.mkdirs();
        for (File f : rg.listFiles()) f.delete();
        RuntimeEnvironment.getApplication().getApplicationInfo().nativeLibraryDir = "/data/app/~~aB==/io.github.kduyxqlc.rootguard-cD==/lib/arm64";   // đường thật có dấu =
        set(Sessions.I, "app", RuntimeEnvironment.getApplication());   // Sessions sống theo tiến trình, mỗi bài thử là một Application khác
        Sessions.I.all.clear();
        Sessions.I.cur = null;
        Sessions.I.ui = null;
        Sessions.I.term = false;
        Sessions.I.fails = 0;
        JobRunner.job = null;
        lang("vi");
    }

    /** ngôn ngữ app cho các ảnh sau (đọc lúc activity gắn context) */
    private static void lang(String v) {
        RuntimeEnvironment.getApplication().getSharedPreferences(Lang.PREFS, 0).edit()
                .putString(Lang.KEY, v).putString(Lang.KEY_SEEN, "auto").commit();
    }

    private void put(String name, String body) throws Exception {
        try (FileOutputStream o = new FileOutputStream(new File(rg, name))) {
            o.write(body.getBytes(StandardCharsets.UTF_8));
        }
    }

    private String gate(String state, String mode) {
        long now = System.currentTimeMillis() / 1000;
        return "state=" + state + "\nleft=1500\nmode=" + mode + "\nlinked=1\nkpm=0.16.0\nrg=v2.20.0\nmaint=KHOA 0\ntime=" + now + "\n";
    }

    private MainActivity start() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        ShadowLooper.idleMainLooper();
        return c.get();
    }

    private static Object call(Object o, String name, Class<?>[] types, Object... args) throws Exception {
        Method m = o.getClass().getDeclaredMethod(name, types);
        m.setAccessible(true);
        return m.invoke(o, args);
    }

    private static Object field(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    /** mở trang Cài đặt (thẻ mã 6 số, vân tay, thông tin nay nằm ở đây) */
    private static android.widget.ScrollView settings(MainActivity a) throws Exception {
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("show", int.class);
        m.setAccessible(true);
        m.invoke(a, MainActivity.PAGE_SETTINGS);
        ShadowLooper.idleMainLooper();
        return (android.widget.ScrollView) ((android.view.ViewGroup) field(a, "settingsCol")).getParent();
    }

    /** màn công cụ mở ở một mục (không phải Terminal: mở Terminal là chạy shell thật, cần thư viện của Termux) */
    private ToolsActivity tools(String muc) {
        android.content.Intent i = new android.content.Intent(RuntimeEnvironment.getApplication(), ToolsActivity.class).putExtra(App.MO, muc);
        ActivityController<ToolsActivity> c = Robolectric.buildActivity(ToolsActivity.class, i).setup();
        ShadowLooper.idleMainLooper();
        return c.get();
    }

    /** hiện trang Terminal mà không mở phiên */
    private ToolsActivity terminal() throws Exception {
        ToolsActivity a = tools(CongCu.SYS);
        View[] pages = (View[]) field(a, "pages");
        for (int i = 0; i < pages.length; i++) pages[i].setVisibility(i == ToolsActivity.TERM ? View.VISIBLE : View.GONE);
        ((TextView) field(a, "title")).setText(R.string.nav_term);
        a.page = ToolsActivity.TERM;
        Sessions.I.fails = 3;
        a.changed();
        ((View) field(a, "lock")).setVisibility(View.GONE);
        return a;
    }

    private void shot(android.app.Activity a, String name) throws Exception {
        View root = a.getWindow().getDecorView();
        int w = 1080, h = 2340;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        ShadowLooper.idleMainLooper();
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bmp));
        File dir = new File(System.getProperty("rg.shots", "build/ui-shots"));
        dir.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
        lint(root, name, a.getResources().getDisplayMetrics().density);
    }

    /** chữ bị cắt / tràn, nút quá nhỏ */
    private void lint(View v, String shot, float d) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView && v.getWidth() > 0) {
            TextView t = (TextView) v;
            android.text.Layout l = t.getLayout();
            String s = String.valueOf(t.getText()).replace('\n', ' ');
            if (l != null) {
                for (int i = 0; i < l.getLineCount(); i++)
                    if (l.getEllipsisCount(i) > 0) problems.append(shot).append(": ellipsized '").append(s).append("'\n");
                int need = l.getHeight() + t.getCompoundPaddingTop() + t.getCompoundPaddingBottom();
                if (need > t.getHeight() + 2) problems.append(shot).append(": text taller than view (").append(need)
                        .append(">").append(t.getHeight()).append(") '").append(s).append("'\n");
                // nút một dòng mà chữ bị bẻ dòng
                if (v instanceof android.widget.Button && !(v instanceof android.widget.CompoundButton) && l.getLineCount() > 1 && !(v.getParent() instanceof android.widget.GridLayout))
                    problems.append(shot).append(": button text wraps '").append(s).append("'\n");
            }
            if (v.isClickable() && v instanceof android.widget.Button && v.isEnabled()
                    && (v.getHeight() < 44 * d - 1 || v.getWidth() < 44 * d - 1))
                problems.append(shot).append(": small target ").append(Math.round(v.getWidth() / d)).append("x")
                        .append(Math.round(v.getHeight() / d)).append("dp '").append(s).append("'\n");
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) lint(g.getChildAt(i), shot, d);
        }
    }

    private void report() {
        System.out.println("UI-LINT:\n" + problems);
    }

    /** bấm "Kiểm app" phải thấy kết quả ngay tại chỗ */
    @Test
    public void appCheckShowsResult() throws Exception {
        put("gate.txt", gate("closed", "pin"));
        MainActivity a = start();
        AppCheck.run(a, new AppCheck.State());
        android.app.AlertDialog d = a.showAppCheck();
        assertTrue(d.isShowing());
        java.util.ArrayList<View> found = new java.util.ArrayList<>();
        d.getWindow().getDecorView().findViewsWithText(found, "Keystore", View.FIND_VIEWS_WITH_TEXT);
        assertTrue("không thấy nội dung kết quả", !found.isEmpty());
    }

    /** dòng "Cần: …": nói đủ thứ cần, đổi theo trạng thái cổng; máy không dùng cổng (Magisk, KernelSU) vẫn dùng được tường lửa */
    @Test
    public void needLine() throws Exception {
        android.content.Context c = start();
        int w = Need.ROOT | Need.NO_KPM;
        assertTrue(Need.text(c, w, "open", true).startsWith("Cần: quyền root"));
        assertTrue(!Need.text(c, w, "open", true).contains("\n") && !Need.missing(w, "off"));
        assertTrue(Need.text(c, w, "closed", true).contains("đang đóng") && Need.missing(w, "closed"));
        assertTrue(Need.text(c, Need.ROOT | Need.NET, null, false).contains("mạng"));
        put("gate.txt", gate("off", "pin"));
        assertTrue(Fw.gateOpen(c));
        org.junit.Assert.assertEquals("off", Need.gate(c));
        put("gate.txt", gate("closed", "pin"));
        assertTrue(!Fw.gateOpen(c));
        org.junit.Assert.assertEquals("closed", Need.gate(c));
    }

    /** bấm lỗi liên tục: không xếp hàng, cái mới thay cái cũ, trùng nội dung thì không hiện lại */
    @Test
    public void tipNeverQueues() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        org.robolectric.shadows.ShadowToast.reset();
        for (int i = 0; i < 10; i++) Tip.makeText(c, "Lỗi -5", Tip.LENGTH_LONG).show();
        org.junit.Assert.assertEquals(1, org.robolectric.shadows.ShadowToast.shownToastCount());
        android.widget.Toast first = org.robolectric.shadows.ShadowToast.getLatestToast();
        org.junit.Assert.assertEquals(android.widget.Toast.LENGTH_SHORT, first.getDuration());
        Tip.makeText(c, "Lỗi khác", Tip.LENGTH_LONG).show();
        assertTrue(org.robolectric.Shadows.shadowOf(first).isCancelled());
        org.junit.Assert.assertEquals("Lỗi khác", org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
    }

    @Test
    public void home() throws Exception {
        shot(start(), "home-a-nodata");

        put("gate.txt", gate("closed", "pin"));
        put("status.txt", "== 20/12 05:19 Root Guard: 0 nguy hiểm, 2 chú ý ==\n[OK] RootGuardK 0.16.0 đang nạp\n"
                + "[CHÚ Ý] SELinux đang ở chế độ cho phép với một số miền (permissive domain)\n"
                + "[CHÚ Ý] Có 2 module chưa được duyệt trong /data/adb/modules\n[OK] Nhật ký nguyên vẹn\n");
        shot(start(), "home-b-warn-closed");

        put("gate.txt", gate("open", "pin+totp"));
        put("status.txt", "== 20/12 05:19 Root Guard: 1 nguy hiểm, 1 chú ý ==\n"
                + "[NGUY HIỂM] Tệp hệ thống /system/bin/app_process64 khác với bản đã ghi nhận lúc seal\n"
                + "[CHÚ Ý] Cổng root đang mở quá 30 phút\n");
        shot(start(), "home-c-danger-open");
        report();
        assertTrue(true);
    }

    @Test
    public void pinPad() throws Exception {
        put("gate.txt", gate("closed", "pin"));
        MainActivity a = start();
        call(a, "pinDialog", new Class<?>[]{String.class}, "pin");
        shot(a, "pin-pin-empty");
        PinPad p = (PinPad) field(a, "pad");
        for (String k : new String[]{"1", "2", "3", "4"}) call(p, "key", new Class<?>[]{String.class}, k);
        call(p, "key", new Class<?>[]{String.class}, "ABC");
        ShadowLooper.idleMainLooper();
        shot(a, "pin-pin-abc");
        call(a, "closePad", new Class<?>[]{});

        call(a, "pinDialog", new Class<?>[]{String.class}, "pin+totp");
        p = (PinPad) field(a, "pad");
        shot(a, "pin-totp-step1");
        for (String k : new String[]{"5", "8", "2", "0"}) call(p, "key", new Class<?>[]{String.class}, k);
        call(p, "key", new Class<?>[]{String.class}, "go");
        for (String k : new String[]{"1", "2", "3"}) call(p, "key", new Class<?>[]{String.class}, k);
        shot(a, "pin-totp-step2");
        p.showError("Sai mã. Sai 5 lần khoá 5 phút, sai 10 lần khoá tới khi khởi động lại.");
        shot(a, "pin-totp-error");
        report();
    }

    @Test
    public void diag() throws Exception {
        put("gate.txt", gate("closed", "pin"));
        put("status.txt", "== 20/12 05:19 Root Guard: 0 nguy hiểm, 0 chú ý ==\n[OK] RootGuardK 0.16.0 đang nạp\n");
        put("selftest.txt", ReportTest.LOG);
        MainActivity a = start();
        android.widget.ScrollView sv = (android.widget.ScrollView) ((android.view.ViewGroup) field(a, "homeCol")).getParent();
        shot(a, "home-d-diag-top");
        sv.scrollTo(0, 100000);
        shot(a, "home-e-diag-card");
        android.app.AlertDialog d = (android.app.AlertDialog) call(a, "issueDialog", new Class<?>[]{});
        ShadowLooper.idleMainLooper();
        shotView(d.getWindow().getDecorView(), "issue-dialog");
        report();
    }

    /** chụp riêng một cửa sổ (hộp thoại không nằm trong cây view của activity) */
    private void shotView(View root, String name) throws Exception {
        int w = 1080 - 2 * 60, h = 2340 - 400;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
        root.layout(0, 0, w, root.getMeasuredHeight());
        ShadowLooper.idleMainLooper();
        Bitmap bmp = Bitmap.createBitmap(w, Math.max(1, root.getMeasuredHeight()), Bitmap.Config.ARGB_8888);
        bmp.eraseColor(0xFF000000);
        root.draw(new Canvas(bmp));
        File dir = new File(System.getProperty("rg.shots", "build/ui-shots"));
        dir.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
        lint(root, name, root.getResources().getDisplayMetrics().density);
    }

    /** bản tiếng Anh: trang chủ, PIN, module, nhật ký, hộp chọn ngôn ngữ */
    @Test
    public void english() throws Exception {
        lang("en");
        shot(start(), "en-home-a-nodata");
        put("gate.txt", gate("closed", "pin") + "langset=auto\n");
        put("status.txt", "== 20/12 05:19 Root Guard: 0 danger, 2 warning ==\n[OK] RootGuardK BLOCKING, nothing suspicious\n"
                + "[WARN] USB debugging is on - an unknown charger/computer could use ADB (only root is blocked). Turn it off when not in use\n"
                + "[WARN] Modules not yet checked (will be scanned next boot): zygisk_lsposed\n[OK] Root Guard log intact since boot\n");
        shot(start(), "en-home-b-warn-closed");
        put("gate.txt", gate("open", "pin+totp"));
        put("status.txt", "== 20/12 05:19 Root Guard: 1 danger, 1 warning ==\n"
                + "[DANGER] Partitions changed vs baseline:\n  + new/changed: boot 0000\n[WARN] App NEWLY granted root: com.x\n");
        MainActivity a = start();
        shot(a, "en-home-c-danger-open");
        android.widget.ScrollView sv = (android.widget.ScrollView) ((android.view.ViewGroup) field(a, "homeCol")).getParent();
        sv.scrollTo(0, 100000);
        shot(a, "en-home-e-diag-card");
        android.app.AlertDialog ld = (android.app.AlertDialog) call(a, "langDialog", new Class<?>[]{});
        ShadowLooper.idleMainLooper();
        shotView(ld.getWindow().getDecorView(), "en-lang-dialog");
        ld.dismiss();

        call(a, "pinDialog", new Class<?>[]{String.class}, "pin+totp");
        PinPad p = (PinPad) field(a, "pad");
        shot(a, "en-pin-totp-step1");
        for (String k : new String[]{"5", "8", "2", "0"}) call(p, "key", new Class<?>[]{String.class}, k);
        call(p, "key", new Class<?>[]{String.class}, "go");
        shot(a, "en-pin-totp-step2");
        p.showError(a.getString(R.string.err_wrong));
        shot(a, "en-pin-totp-error");
        call(a, "closePad", new Class<?>[]{});

        put("pending.txt", "zygisk_lsposed\t12-20 05:10 new module - REVIEW CAREFULLY\n");
        StringBuilder log = new StringBuilder();
        for (int i = 0; i < 40; i++) log.append("12-20 05:").append(10 + i).append(" chốt chặn khởi động chạy (nguồn: hook)\n");
        put("log.txt", log.toString());
        a = start();
        call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_CHECK);
        shot(a, "en-module");
        call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_LOG);
        shot(a, "en-log");
        shot(terminal(), "en-terminal");
        report();
        assertTrue(problems.toString(), !problems.toString().contains("en-"));
    }

    /** rguard lang en trong terminal -> gate.txt langset=en -> app theo */
    @Test
    public void followsModuleLang() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences(Lang.PREFS, 0).edit().clear().commit();
        java.util.Map<String, String> g = new java.util.HashMap<>();
        long now = System.currentTimeMillis() / 1000;
        g.put("langset", "en"); g.put("langat", String.valueOf(now + 100));   // terminal đổi sau app
        Lang.followModule(c, g);
        assertTrue("en".equals(Lang.choice(c)));
        Lang.save(c, "vi");                            // app đổi sau (lúc chưa có root): module cũ hơn, không đè
        g.put("langat", String.valueOf(now - 100));
        Lang.followModule(c, g);
        assertTrue("vi".equals(Lang.choice(c)));
        assertTrue("en".equals(Lang.pick("en-US")) && "vi".equals(Lang.pick("vi-VN")) && "en".equals(Lang.pick("fr")));
    }

    @Test
    public void otherPages() throws Exception {
        put("gate.txt", gate("open", "pin"));
        put("pending.txt", "zygisk_lsposed\tLSPosed (Zygisk) · thêm tệp vào /system/framework · chưa duyệt\n"
                + "playintegrityfix\tMột module có tập lệnh service.sh chạy lúc khởi động\nbad id;rm\tbỏ qua\n");
        StringBuilder log = new StringBuilder();
        for (int i = 0; i < 60; i++) log.append("2026-12-20 05:").append(10 + i % 50).append(" [rguard] check: 0 nguy hiểm, 2 chú ý · phiên #").append(i).append('\n');
        put("log.txt", log.toString());
        put("kpm.txt", "rgk: 0.16.0 loaded\n");
        MainActivity a = start();
        call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_CHECK);
        shot(a, "module");
        call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_LOG);
        shot(a, "log");
        shot(terminal(), "terminal");
        report();
    }

    /** vân tay (bật), có bản cập nhật, dải trạng thái terminal; vi + en */
    @Test
    public void bioAndUpdate() throws Exception {
        for (String l : new String[]{"vi", "en"}) {
            lang(l);
            android.content.Context c = RuntimeEnvironment.getApplication();
            android.hardware.biometrics.BiometricManager bm = c.getSystemService(android.hardware.biometrics.BiometricManager.class);
            org.robolectric.shadows.ShadowBiometricManager sb = org.robolectric.shadow.api.Shadow.extract(bm);
            sb.setCanAuthenticate(true);
            sb.setAuthenticatorType(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG);
            c.getSharedPreferences("rg_bio", 0).edit().putBoolean("on", true).commit();
            put("gate.txt", gate("open", "pin"));
            put("status.txt", "== 20/12 05:19 Root Guard: 0 nguy hiểm, 0 chú ý ==\n[OK] RootGuardK 0.16.0 đang nạp\n");
            put("selftest.txt", ReportTest.LOG);
            MainActivity a = start();
            assertTrue((a.getWindow().getAttributes().flags & android.view.WindowManager.LayoutParams.FLAG_SECURE) != 0);
            shot(a, l + "-bio-home");
            java.lang.reflect.Field f = MainActivity.class.getDeclaredField("updAvail");
            f.setAccessible(true);
            f.set(a, true);
            call(a, "fillHome", new Class<?>[]{});
            android.widget.ScrollView sv = (android.widget.ScrollView) ((android.view.ViewGroup) field(a, "homeCol")).getParent();
            sv.scrollTo(0, 100000);
            shot(a, l + "-update-diag");
            c.getSharedPreferences("rg_bio", 0).edit().clear().commit();
        }
        report();
        assertTrue(problems.toString(), problems.length() == 0);
    }

    /** tab Tệp: chế độ thường (xin quyền), đang chọn, chế độ root, bảng thao tác, thuộc tính, sửa văn bản; vi + en */
    @Test
    public void filesTab() throws Exception {
        Fs.SH = "/bin/sh";
        java.nio.file.Path tmp = java.nio.file.Files.createTempDirectory("rgshot");
        String d = tmp.toString();
        for (String n : new String[]{"rootguard-v2.24.0.zip", "install.sh", "notes.txt", "backup.tar.gz"})
            java.nio.file.Files.write(new File(d, n).toPath(), new byte[1500]);
        new File(d, "Photos").mkdirs();
        new File(d, "module_x").mkdirs();
        java.nio.file.Files.createSymbolicLink(new File(d, "link").toPath(), new File(d, "Photos").toPath());
        Fs.Listing l = Fs.parseLs(Fs.run(false, null, 1 << 20, "ls", d, "0", "5000").out);
        assertTrue(l.entries.size() == 7);
        for (String lg : new String[]{"vi", "en"}) {
            lang(lg);
            put("gate.txt", gate("open", "pin"));
            ToolsActivity a = tools(CongCu.FILES);
            Files f = (Files) field(a, "files");
            f.applyListing(Files.SDCARD + "/Download", l);
            shot(a, lg + "-files-a-normal");
            java.lang.reflect.Method ts = Files.class.getDeclaredMethod("toggleSel", Fs.Entry.class);
            ts.setAccessible(true);
            java.util.List<Fs.Entry> shown = (java.util.List<Fs.Entry>) field(f, "shown");
            ts.invoke(f, shown.get(3));
            ts.invoke(f, shown.get(4));
            shot(a, lg + "-files-b-select");
            ts.invoke(f, shown.get(3));
            ts.invoke(f, shown.get(4));
            f.root = true;
            f.applyListing("/data/adb/modules", l);
            shot(a, lg + "-files-c-root");
            Fs.Entry zip = null;
            for (Fs.Entry e : shown) if (e.name.endsWith(".zip")) zip = e;
            java.lang.reflect.Method fm = Files.class.getDeclaredMethod("fileMenu", Fs.Entry.class);
            fm.setAccessible(true);
            fm.invoke(f, zip);
            ShadowLooper.idleMainLooper();
            android.app.AlertDialog md = (android.app.AlertDialog) org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            shotView(md.getWindow().getDecorView(), lg + "-files-d-menu");
            md.dismiss();
            android.app.AlertDialog pd = f.propsDialog("/data/adb/modules/rootguard-v2.24.0.zip", true,
                    "81a4/1500/1700000000/644/root/root/0/0/1\nCTX/u:object_r:adb_data_file:s0\n");
            ShadowLooper.idleMainLooper();
            shotView(pd.getWindow().getDecorView(), lg + "-files-e-props");
            pd.dismiss();
            android.app.AlertDialog ed = f.editor("/data/adb/modules/x/service.sh", true, "#!/system/bin/sh\nMODDIR=${0%/*}\necho hi\n");
            ShadowLooper.idleMainLooper();
            shotView(ed.getWindow().getDecorView(), lg + "-files-f-editor");
            ed.dismiss();
        }
        new ProcessBuilder("/bin/rm", "-rf", d).start().waitFor();
        report();
        assertTrue(problems.toString(), !problems.toString().contains("files-"));
    }

    /** thẻ Mã 6 số tự động + các hộp thoại (vi + en) */
    @Test
    public void totpCard() throws Exception {
        for (String l : new String[]{"vi", "en"}) {
            lang(l);
            android.content.Context c = RuntimeEnvironment.getApplication();
            android.hardware.biometrics.BiometricManager bm = c.getSystemService(android.hardware.biometrics.BiometricManager.class);
            org.robolectric.shadows.ShadowBiometricManager sb = org.robolectric.shadow.api.Shadow.extract(bm);
            sb.setCanAuthenticate(true);
            sb.setAuthenticatorType(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG);
            c.getSharedPreferences("rg_totp", 0).edit().clear().commit();
            put("gate.txt", gate("closed", "pin"));
            put("status.txt", "== 20/12 05:19 Root Guard: 0 nguy hiểm, 0 chú ý ==\n[OK] RootGuardK 0.16.0 đang nạp\n");
            MainActivity a = start();
            android.widget.ScrollView sv = settings(a);
            sv.scrollTo(0, Ui.px(a, 330));
            shot(a, l + "-totp-offer");

            c.getSharedPreferences("rg_totp", 0).edit().putString("ct", "AAAA").putString("iv", "AAAA")
                    .putLong("at", 1766200000000L).putString("mode", "pin+totp").putBoolean("bad", true).commit();
            c.getSharedPreferences("rg_bio", 0).edit().putBoolean("on", true).putString("ct", "AAAA").putString("iv", "AAAA").commit();
            put("gate.txt", gate("closed", "pin+totp"));
            a = start();
            sv = settings(a);
            sv.scrollTo(0, Ui.px(a, 330));
            shot(a, l + "-totp-card");
            TotpUi tu = (TotpUi) field(a, "totpUi");
            java.util.Map<String, String> g = RgFiles.kv(a, "gate.txt");
            android.app.AlertDialog d = tu.manageDialog(g, "pin+totp");
            ShadowLooper.idleMainLooper();
            shotView(d.getWindow().getDecorView(), l + "-totp-manage");
            d.dismiss();
            d = tu.backupDialog();
            ShadowLooper.idleMainLooper();
            shotView(d.getWindow().getDecorView(), l + "-totp-backup");
            d.dismiss();
            d = tu.showCodeDialog("012345", Totp.stepAt(System.currentTimeMillis()));
            ShadowLooper.idleMainLooper();
            shotView(d.getWindow().getDecorView(), l + "-totp-show");
            d.dismiss();
            d = tu.restoreDialog(new byte[60]);
            ShadowLooper.idleMainLooper();
            shotView(d.getWindow().getDecorView(), l + "-totp-restore");
            d.dismiss();
            d = tu.newKeyDialog("pin+totp");
            ShadowLooper.idleMainLooper();
            shotView(d.getWindow().getDecorView(), l + "-totp-new");
            d.dismiss();
            c.getSharedPreferences("rg_totp", 0).edit().clear().commit();
            c.getSharedPreferences("rg_bio", 0).edit().clear().commit();
        }
        report();
        assertTrue(problems.toString(), problems.length() == 0);
    }

    /** công tắc vân tay / mã 6 số mờ + gợi ý thiếu gì (vi + en), chạm gợi ý mở đúng chỗ */
    @Test
    public void disabledSwitches() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        Object[][] cases = {
                {Bio.NONE_ENROLLED, "closed", "pin", "noenrol"},
                {Bio.OK, "off", "pin", "nogate"},
                {Bio.OK, "closed", "pin+totp", "nokey"},
                {Bio.NO_HARDWARE, "closed", "totp", "nohw"},
                {Bio.OLD_ANDROID, "closed", "pin", "old"}};
        try {
            for (String l : new String[]{"vi", "en"}) {
                lang(l);
                for (Object[] k : cases) {
                    Bio.statusForTest = (Integer) k[0];
                    c.getSharedPreferences("rg_totp", 0).edit().clear().commit();
                    c.getSharedPreferences("rg_bio", 0).edit().clear().commit();
                    put("gate.txt", gate((String) k[1], (String) k[2]));
                    put("status.txt", "== 20/12 05:19 Root Guard: 0 nguy hiểm, 0 chú ý ==\n[OK] RootGuardK 0.16.0 đang nạp\n");
                    MainActivity a = start();
                    android.widget.ScrollView sv = settings(a);
                    sv.scrollTo(0, Ui.px(a, 200));
                    shot(a, l + "-switch-" + k[3]);
                    // mọi công tắc đều mờ và có dòng gợi ý ngay dưới
                    java.util.List<android.widget.Switch> sws = new java.util.ArrayList<>();
                    collect(a.getWindow().getDecorView(), sws);
                    // chỉ công tắc vân tay / mã 6 số trên trang đang hiện (Cài đặt còn các công tắc khác)
                    sws.removeIf(w -> !w.isShown() || !(w.getText().toString().equals(a.getString(R.string.bio_toggle))
                            || w.getText().toString().equals(a.getString(R.string.totp_toggle))));
                    assertTrue(k[3] + ": " + sws.size(), sws.size() >= 2);
                    for (android.widget.Switch sw : sws) {
                        boolean bioOn = sw.getText().toString().equals(a.getString(R.string.bio_toggle));
                        boolean expectOn = k[3].equals("nokey") && bioOn;
                        assertTrue(k[3] + " " + sw.getText(), sw.isEnabled() == expectOn);
                        if (!sw.isEnabled()) {
                            android.view.ViewGroup box = (android.view.ViewGroup) sw.getParent();
                            assertTrue(box.getChildCount() == 2 && box.getChildAt(1) instanceof TextView);
                            assertTrue(k[3] + " h=" + box.getHeight() + " " + sw.getText(), box.getHeight() >= 44 * a.getResources().getDisplayMetrics().density - 1);
                        }
                    }
                    if (k[3].equals("noenrol")) {
                        android.view.View box = (android.view.View) sws.get(0).getParent();
                        assertTrue(box.isClickable());
                        box.performClick();
                        android.content.Intent it = org.robolectric.Shadows.shadowOf(a).getNextStartedActivity();
                        assertTrue(String.valueOf(it), it != null && android.provider.Settings.ACTION_BIOMETRIC_ENROLL.equals(it.getAction()));
                    }
                    if (k[3].equals("nohw")) assertTrue(!((android.view.View) sws.get(0).getParent()).isClickable());
                }
            }
        } finally {
            Bio.statusForTest = null;
        }
        report();
        assertTrue(problems.toString(), !problems.toString().contains("switch-"));
    }

    /** Trang chủ = thông tin, Kiểm tra / Cài đặt = chức năng: không nút nào có mặt ở hai nơi; mọi nút trong tầm mắt đều đủ chữ */
    @Test
    public void noDuplicateButtons() throws Exception {
        for (String l : new String[]{"vi", "en"}) {
            lang(l);
            put("gate.txt", gate("closed", "pin"));
            put("av.txt", "av-v1\t120\t900\t2026-12-20\tclamav\ton\t307200");
            put("rules.txt", "rules-v2\t37\t4\n");
            put("alerts.txt", "level=balanced\n");
            put("kpm.txt", "mode CHAN x\nlock KHOA maint_left=0\nprotect n=1 apps=10234\n");
            put("protect.txt", "10234\tcom.example.bank\n10299\t\n");
            put("passive.txt", "boot=1\nnotify=1\nsuwatch=1\nscreen=0\nnet=1\n");
            // nguy hiểm nằm cuối báo cáo vẫn phải lên đầu thẻ trạng thái
            put("status.txt", "== 20/12 05:19 Root Guard: 1 nguy hiểm, 4 chú ý ==\n[CHÚ Ý] a1\n[CHÚ Ý] a2\n[CHÚ Ý] a3\n[CHÚ Ý] a4\n[NGUY HIỂM] zz\n");
            MainActivity a = start();
            java.util.List<String> seen = new java.util.ArrayList<>(), dup = new java.util.ArrayList<>();
            for (String c : new String[]{"homeCol", "moduleCol", "settingsCol"}) {
                if (c.equals("moduleCol")) call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_CHECK);
                if (c.equals("settingsCol")) call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_SETTINGS);
                ShadowLooper.idleMainLooper();
                java.util.List<String> here = new java.util.ArrayList<>();
                buttons((View) field(a, c), here);
                for (String b : here) if (seen.contains(b)) dup.add(c + ":" + b);
                seen.addAll(here);
            }
            assertTrue(dup.toString(), dup.isEmpty());
            assertTrue(seen.toString(), seen.contains(a.getString(R.string.av_pick_apps)) && seen.contains(a.getString(R.string.scan_device)));
            StringBuilder home = new StringBuilder();
            texts((View) field(a, "homeCol"), home);
            assertTrue(home.toString(), home.indexOf("zz") >= 0 && home.indexOf("zz") < home.indexOf("a1") && home.indexOf("a3") < 0);
            call(a, "show", new Class<?>[]{int.class}, 0);
            shot(a, l + "-v14-home");
            call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_CHECK);
            shot(a, l + "-v14-check");
            // ảnh README: máy an toàn, cổng đang mở
            put("status.txt", l.equals("en") ? "== 22/12 07:30 Root Guard: 0 danger, 0 warning ==\n" : "== 22/12 07:30 Root Guard: 0 nguy hiểm, 0 chú ý ==\n");
            shot(start(), l + "-v14-home-ok");
            android.widget.ScrollView sv = settings(a);
            for (int k = 0; k < 5; k++) { sv.scrollTo(0, k * 1900); shot(a, l + "-v14-set-" + k); }
            for (android.app.AlertDialog d : new android.app.AlertDialog[]{a.advMenu(), a.avMenu(true, 1), a.baselineDialog()}) {
                ShadowLooper.idleMainLooper();
                shotView(d.getWindow().getDecorView(), l + "-v14-dlg-" + (d.getListView() == null ? "base" : d.getListView().getCount()));
                d.dismiss();
            }
        }
        report();
        assertTrue(problems.toString(), !problems.toString().contains("-v14-"));
    }

    /** nút nổi tắt / bật: mục nào cũng tới được bằng đúng một đường; sắp xếp được, có nhớ; đổi bên */
    @Test
    public void floatingButton() throws Exception {
        for (String l : new String[]{"vi", "en"}) {
            lang(l);
            android.content.SharedPreferences sp = CongCu.prefs(RuntimeEnvironment.getApplication());
            sp.edit().clear().commit();
            put("gate.txt", gate("open", "pin"));
            MainActivity a = start();
            assertTrue(field(a, "nut") != null);
            shot(a, l + "-nut-home");
            java.util.List<String> b = new java.util.ArrayList<>();
            settings(a);
            buttons((View) field(a, "settingsCol"), b);
            for (String id : CongCu.thuTu(a)) assertTrue(id, !b.contains(a.getString(CongCu.ten(id))));
            assertTrue(b.contains(a.getString(R.string.cm_title)) && b.contains(a.getString(R.string.nut_xep)));
            android.app.AlertDialog d = CongCu.xep(a, () -> { });
            ShadowLooper.idleMainLooper();
            java.util.ArrayList<View> f = new java.util.ArrayList<>();
            d.getWindow().getDecorView().findViewsWithText(f, a.getString(R.string.nut_len, a.getString(R.string.n_files)), View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            f.get(0).performClick();
            org.junit.Assert.assertEquals(CongCu.FILES, CongCu.thuTu(a).get(0));
            org.junit.Assert.assertEquals(CongCu.TERM, CongCu.thuTu(a).get(1));
            shotView(d.getWindow().getDecorView(), l + "-nut-xep");
            d.dismiss();
            sp.edit().putString("nut_thu_tu", "la,pkg,pkg,,term").commit();   // mục lạ, trùng, thiếu
            java.util.List<String> o = CongCu.thuTu(a);
            assertTrue(o.toString(), o.size() == 13 && o.get(0).equals(CongCu.PKG) && o.get(1).equals(CongCu.TERM) && new java.util.HashSet<>(o).size() == 13);
            sp.edit().putBoolean("nut_bat", false).commit();
            a = start();
            assertTrue(field(a, "nut") == null);
            android.widget.ScrollView sv = settings(a);
            b.clear();
            buttons((View) field(a, "settingsCol"), b);
            for (String id : CongCu.thuTu(a)) assertTrue(id, b.indexOf(a.getString(CongCu.ten(id))) >= 0 && b.indexOf(a.getString(CongCu.ten(id))) == b.lastIndexOf(a.getString(CongCu.ten(id))));
            sv.scrollTo(0, 0);
            shot(a, l + "-nut-tat");
            ToolsActivity t = tools(CongCu.SYS);
            assertTrue(((View) field(t, "menu")).getVisibility() == View.VISIBLE);
            android.app.AlertDialog m = CongCu.bang(t);
            org.junit.Assert.assertEquals(13, m.getListView().getCount());
            m.dismiss();
            sp.edit().clear().commit();
        }
        report();
        assertTrue(problems.toString(), !problems.toString().contains("-nut-"));
    }

    /** trang Thông tin máy và Phân vùng: có dữ liệu, chưa có root, từng hộp thoại */
    /** ảnh cho README (tools/guide/make_preview.py gọi): RG_README = thư mục có pkgs.txt, RG_VER = "v2.50.0 0.23.0" */
    @Test
    public void readmeShots() throws Exception {
        String d = System.getenv("RG_README"), ver = System.getenv("RG_VER");
        org.junit.Assume.assumeTrue(d != null && ver != null);
        String[] v = ver.split(" ");
        lang("vi");
        String gate = gate("open", "pin").replaceAll("rg=[^\\n]*", "rg=" + v[0]).replaceAll("kpm=[^\\n]*", "kpm=" + v[1]);
        put("gate.txt", gate);
        put("passive.txt", "boot=1\nnotify=1\nsuwatch=1\nscreen=0\nnet=1\n");
        put("status.txt", "== 26/12 05:19 Root Guard: 0 nguy hiểm, 0 chú ý ==\n[OK] RootGuardK " + v[1] + " đang nạp\n");
        Sessions.I.rootNow = true;
        MainActivity a = start();
        shot(a, "readme-home");
        call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_CHECK);
        shot(a, "readme-scan");
        call(a, "show", new Class<?>[]{int.class}, 0);
        NutNoi n = find(a.getWindow().getDecorView(), NutNoi.class);
        n.dat(1, 2 * n.hinh.buoc);
        shot(a, "readme-wheel");

        org.robolectric.shadows.ShadowBuild.setManufacturer("nubia");
        org.robolectric.shadows.ShadowBuild.setModel("NX659J");
        org.robolectric.shadows.ShadowBuild.setDevice("NX659J");
        org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build.class, "BOARD", "kona");
        org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build.class, "DISPLAY", "NX659J (dữ liệu mẫu)");
        org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build.class, "SUPPORTED_ABIS", new String[]{"arm64-v8a", "armeabi-v7a", "armeabi"});
        System.setProperty("os.version", "4.19.113");
        ToolsActivity t = tools(CongCu.PV);
        Runnable mo = () -> { Sessions.I.setGate("open", 1440, v[0], true); ShadowLooper.idleMainLooper(); };
        Thread.sleep(300);
        ShadowLooper.idleMainLooper();
        Object pv = field(t, "pv"), may = field(t, "may");
        call(pv, "stop", new Class<?>[]{});
        Field f = PvPane.class.getDeclaredField("b");
        f.setAccessible(true);
        Chip.Bang b = Chip.bang(ChipTest.MAU);
        f.set(pv, b);
        call(pv, "ve", new Class<?>[]{});
        mo.run();
        shot(t, "readme-parts");
        put("pkgs.txt", new String(java.nio.file.Files.readAllBytes(new File(d, "pkgs.txt").toPath()), StandardCharsets.UTF_8));
        org.robolectric.shadows.ShadowDialog.reset();
        PkgUi.show(t);
        View w = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        Thread.sleep(300);
        ShadowLooper.idleMainLooper();
        nut(w, t.getString(R.string.pkg_chon_tat)).performClick();
        w.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2200, View.MeasureSpec.EXACTLY));
        w.layout(0, 0, 1080, 2200);
        ShadowLooper.idleMainLooper();
        Bitmap m = Bitmap.createBitmap(1080, 2340, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(m);
        mo.run();
        t.getWindow().getDecorView().draw(c);
        c.drawColor(0xB0000000);
        c.translate(0, 60);
        w.draw(c);
        try (FileOutputStream o = new FileOutputStream(new File(System.getProperty("rg.shots", "build/ui-shots"), "readme-pkgs.png"))) { m.compress(Bitmap.CompressFormat.PNG, 100, o); }
        t.show(ToolsActivity.MAY);
        call(may, "stop", new Class<?>[]{});
        java.util.Map<String, String> r = Chip.kv("soc=SM8250\ngpu=Adreno650v3\ngpumax=670000000\nufsv=SAMSUNG\nufsm=KLUDG4UHDB-B2D1\nmon=0x03\nday=4012000\ntk=4500000\nvong=812\nddr=00000007\nman=dsi_nx659_boe_1080p");
        java.util.List<?> ph = (java.util.List<?>) call(may, "doc", new Class<?>[]{java.util.Map.class}, r);
        @SuppressWarnings("unchecked") java.util.List<String[]> cp = (java.util.List<String[]>) field(ph.get(1), "d");
        cp.removeIf(x -> x[0].endsWith("×") || x[0].equals("ABI"));   // máy dựng không có nhân ARM: điền số liệu công bố của Snapdragon 865
        cp.get(2)[1] = "8";
        cp.add(new String[]{"1 ×", "Cortex-A77 · 2.84 GHz"}); cp.add(new String[]{"3 ×", "Cortex-A77 · 2.42 GHz"}); cp.add(new String[]{"4 ×", "Cortex-A55 · 1.80 GHz"});
        call(may, "ve", new Class<?>[]{java.util.List.class, boolean.class, Chip.Bang.class}, ph, true, b);
        mo.run();
        shot(t, "readme-device");
        Sessions.I.rootNow = null;
    }

    @Test
    public void packages() throws Exception {
        put("gate.txt", gate("open", "pin"));
        for (String l : new String[]{"vi", "en"}) {
            lang(l);
            ToolsActivity a = tools(CongCu.PV);
            put("pkgs.txt", "tree\t2.2.1\t2.2.1\tCây thư mục\t42\ntmux\t3.5a\t3.4\tNhiều phiên trong một terminal\t900\nrsync\t3.4.1\t\tChép và đồng bộ tệp\t380\nnnn\t5.0\t\tDuyệt tệp bằng phím\t140\ncu\t-\t1.0\t-\t0\n");
            org.robolectric.shadows.ShadowDialog.reset();
            PkgUi.show(a);
            View v = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            Thread.sleep(300);
            org.robolectric.shadows.ShadowLooper.idleMainLooper();
            android.widget.Button all = nut(v, a.getString(R.string.pkg_chon_tat)), go = nut(v, a.getString(R.string.pkg_install));
            assertTrue(all.isEnabled() && !go.isEnabled());
            all.performClick();   // 1 gói có bản mới + 2 gói chưa cài
            String want = a.getString(R.string.pkg_nut_cai, 3, Chip.co(1420));
            assertEquals(want, go.getText().toString());
            assertTrue(go.isEnabled());
            shotView(v, l + "-goi-lenh");
            all.performClick();
            assertTrue(!go.isEnabled());
            org.robolectric.shadows.ShadowDialog.getLatestDialog().dismiss();
        }
    }
    /** trang Mô-đun: ai tắt và vì sao; mô-đun do Root Guard tắt lên đầu; dòng lạ bị bỏ; nút bảo trì chỉ có trên SukiSU */
    @Test
    public void modules() throws Exception {
        String gt = gate("open", "pin").replaceAll("rg=[^\\n]*", "rg=v2.54.0") + "\nroot=ksu\n";
        put("gate.txt", gt);
        put("pending.txt", "zygisksu\t12-27 16:42 bản cập nhật - NGUY HIỂM\n");
        put("modules.txt", "nomount\tNoMount\tv1.0\ton\t-\t0\t0\t\tGắn không để lại dấu\n"
                + "root_guard\tRoot Guard\tv2.54.0\ton\t-\t0\t0\t\tBảo vệ máy root\n"
                + "zygisksu\tZygisk Next\t1.3.4\toff\trg\t1798364520\t1\t12-27 16:42 bản cập nhật - NGUY HIỂM\tZygisk độc lập\n"
                + "viet_hoa_sukisu\tViệt hoá SukiSU\tv1.1\toff\tboot\t0\t0\t\t\nfont\tPhông chữ\t3\toff\tkhac\t1798364520\t0\t\t\n"
                + "cu\tMô-đun cũ\t1\trm\t-\t0\t0\t\t\nid;rm -rf\tlạ\t1\ton\t-\t0\t0\t\t\nthieu cot\n");
        java.util.List<ModUi.Mod> l = ModUi.parse(RgFiles.read(RuntimeEnvironment.getApplication(), "modules.txt"));
        assertEquals(6, l.size());
        assertEquals("zygisksu", l.get(0).id);
        for (String g : new String[]{"vi", "en"}) {
            lang(g);
            MainActivity a = start();
            call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_CHECK);
            assertEquals(a.getString(R.string.mu_sum, 2, 3) + " · " + a.getString(R.string.mu_sum_rg, 1), ModUi.summary(a, l));
            nut((View) field(a, "moduleCol"), a.getString(R.string.mu_look));
            shot(a, g + "-mo-dun-trang");
            org.robolectric.shadows.ShadowDialog.reset();
            nut((View) field(a, "moduleCol"), a.getString(R.string.mu_open)).performClick();
            View v = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            Thread.sleep(400);
            org.robolectric.shadows.ShadowLooper.idleMainLooper();
            StringBuilder b = new StringBuilder();
            texts(v, b);
            assertTrue(b.toString(), b.toString().contains(a.getString(R.string.mu_by_rg, "12-27 16:42 bản cập nhật - NGUY HIỂM")) && b.toString().contains(a.getString(R.string.mu_by_boot)) && !b.toString().contains("rm -rf"));
            shotView(v, g + "-mo-dun");
            org.robolectric.shadows.ShadowDialog.getLatestDialog().dismiss();
            call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_SETTINGS);
            nut((View) field(a, "settingsCol"), a.getString(R.string.mt_all));
        }
        put("gate.txt", gt.replace("root=ksu", "root=ap"));
        MainActivity a = start();
        call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_SETTINGS);
        java.util.ArrayList<View> n = new java.util.ArrayList<>();
        ((View) field(a, "settingsCol")).findViewsWithText(n, a.getString(R.string.mt_all), View.FIND_VIEWS_WITH_TEXT);
        assertTrue(n.isEmpty());
    }
    private static android.widget.Button nut(View v, String chu) {
        java.util.ArrayList<View> n = new java.util.ArrayList<>();
        v.findViewsWithText(n, chu, View.FIND_VIEWS_WITH_TEXT);
        for (View x : n) if (x instanceof android.widget.Button && ((android.widget.Button) x).getText().toString().equals(chu)) return (android.widget.Button) x;
        throw new AssertionError("không thấy nút " + chu);
    }

    /** Tiến trình nền: app ngốn CPU tự đặt tên giống hệ thống (trường hợp thật 26/12/2026), chạm vào ra chi tiết */
    @Test
    public void processDetail() throws Exception {
        android.content.pm.PackageInfo pi = new android.content.pm.PackageInfo();
        pi.packageName = "vi.du.app";
        pi.versionName = "1.2";
        pi.firstInstallTime = 1764000000000L;
        pi.lastUpdateTime = 1766600000000L;
        pi.applicationInfo = new android.content.pm.ApplicationInfo();
        pi.applicationInfo.packageName = pi.packageName;
        pi.applicationInfo.uid = 10282;
        pi.applicationInfo.nonLocalizedLabel = pi.applicationInfo.name = "App ví dụ";
        org.robolectric.shadows.ShadowPackageManager sp = org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication().getPackageManager());
        sp.installPackage(pi);
        sp.setPackagesForUid(10282, "vi.du.app");
        for (String l : new String[]{"vi", "en"}) {
            lang(l);
            Sessions.I.rootNow = true;
            ToolsActivity a = tools(CongCu.SYS);
            Object sys = field(a, "sys");
            call(sys, "stop", new Class<?>[]{});
            SysInfo.Sample s = new SysInfo.Sample();
            s.cpu = 19; s.memTotal = 7844904; s.memFree = 3300000; s.hot = 41; s.hotName = "cpu-1-7";
            int n = Runtime.getRuntime().availableProcessors();
            for (int k = 0; k < 2; k++) { SysInfo.Proc p = new SysInfo.Proc(); p.pid = 29195 + k; p.uid = k == 0 ? 10282 : 1000; p.name = k == 0 ? "com.android.launcher" : "system_server"; p.cpu = k == 0 ? 103.0 / n : 0.9; p.rss = 90000; s.procs.put(p.pid, p); }
            SysInfo.TrungBinh tb = (SysInfo.TrungBinh) field(sys, "tb");
            for (int k = 0; k < 9; k++) tb.them(s, 1000 + k * 3000L);
            Field ti = SysPane.class.getDeclaredField("tich");
            ti.setAccessible(true);
            ti.set(sys, new java.util.ArrayList<>(java.util.Arrays.asList(new long[]{-1, 12000}, new long[]{10282, 666}, new long[]{10299, 91})));
            call(sys, "procs", new Class<?>[]{SysInfo.Sample.class, boolean.class}, s, false);
            StringBuilder t = new StringBuilder();
            texts((View) sys, t);
            assertTrue(t.toString(), t.toString().contains(a.getString(R.string.s_ten_tu_dat)) && t.toString().contains(a.getString(R.string.s_tron_nhan))
                    && t.toString().contains(a.getString(R.string.s_nang_co, "App ví dụ", "1.0").replace("1.0", String.format(java.util.Locale.getDefault(), "%.1f", 1.03))) && t.toString().contains(l.equals("vi") ? "App ví dụ · 11 phút" : "App ví dụ · 11 min"));
            shot(a, l + "-tien-trinh");
            org.robolectric.shadows.ShadowDialog.reset();
            call(sys, "proc", new Class<?>[]{SysInfo.Proc.class}, s.procs.get(29195));
            View v = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            t.setLength(0);
            texts(v, t);
            assertTrue(t.toString(), t.toString().contains("vi.du.app · 1.2") && t.toString().contains(a.getString(R.string.s_tu_khong_ro)) && t.toString().contains(a.getString(R.string.s_muon_ten, "com.android.launcher", "App ví dụ")));
            assertTrue(((SysPane) sys).daDung("FINE_LOCATION: allow; time=+2h3m0s ago").contains(l.equals("vi") ? "Vị trí · 2 giờ trước" : "Location · 2 h ago"));
            java.util.ArrayList<TextView> cho = new java.util.ArrayList<>();
            for (View x : new View[]{v}) { java.util.ArrayList<View> r = new java.util.ArrayList<>(); x.findViewsWithText(r, a.getString(R.string.m_dang_doc), View.FIND_VIEWS_WITH_TEXT); for (View y : r) cho.add((TextView) y); }
            if (cho.size() == 2) { cho.get(0).setText(((SysPane) sys).daDung("FINE_LOCATION: allow; time=+2h3m0s ago\nREAD_CONTACTS: allow; time=+3d ago\nREAD_CLIPBOARD: allow; time=+5m ago")); cho.get(1).setText(a.getString(R.string.s_noi_so, 2) + "\n203.0.113.7:443\n203.0.113.9:443"); }
            shotView(v, l + "-chi-tiet-app");
        }
        Sessions.I.rootNow = null;
    }

    /** bấm Cập nhật đúng lúc rguard đang tráo thư mục trạng thái: vẫn chạy tại trang, không nhảy sang Terminal (gặp trên máy thật 26/12/2026) */
    @Test
    public void updateStaysOnPageWhileStatusIsSwapped() throws Exception {
        lang("vi");
        put("gate.txt", gate("open", "pin").replaceAll("rg=[^\\n]*", "rg=v2.51.0"));
        MainActivity a = start();
        org.robolectric.shadows.ShadowActivity sa = org.robolectric.Shadows.shadowOf(a);
        while (sa.getNextStartedActivity() != null) { }
        File d = RgFiles.dir(a);
        for (File f : d.listFiles()) assertTrue(f.delete());
        assertTrue(d.delete());
        call(a, "installUpdate", new Class<?>[]{});
        assertEquals("rguard update install", JobRunner.job.cmd);
        for (android.content.Intent i; (i = sa.getNextStartedActivity()) != null; ) assertFalse(String.valueOf(i.getComponent()), String.valueOf(i.getComponent()).contains("ToolsActivity"));
        JobRunner.job = null;
    }

    /** mở cổng xong quay lại: thẻ "cần quyền root" phải biến mất ngay, trang tự đọc lại (gặp trên máy thật 26/12/2026) */
    @Test
    public void partitionsReloadWhenGateOpens() throws Exception {
        lang("vi");
        put("gate.txt", gate("closed", "pin"));
        ToolsActivity a = tools(CongCu.PV);
        View pv = (View) field(a, "pv");
        Sessions.I.setGate("closed", 0, null, false);
        call(pv, "loi", new Class<?>[]{String.class, boolean.class}, a.getString(R.string.s_need_root), false);
        StringBuilder t = new StringBuilder();
        texts(pv, t);
        assertTrue(t.toString(), t.toString().contains(a.getString(R.string.s_need_root)));
        Sessions.I.setGate("open", System.currentTimeMillis() + 900000, null, true);
        t.setLength(0);
        texts(pv, t);
        assertTrue(t.toString(), t.toString().contains(a.getString(R.string.m_dang_doc)) && !t.toString().contains(a.getString(R.string.s_need_root)));
        Sessions.I.rootNow = null;
    }

    @Test
    public void deviceAndPartitions() throws Exception {
        put("gate.txt", gate("open", "pin"));
        for (String l : new String[]{"vi", "en"}) {
            lang(l);
            ToolsActivity a = tools(CongCu.PV);
            Object pv = field(a, "pv"), may = field(a, "may");
            call(pv, "stop", new Class<?>[]{});
            Field f = PvPane.class.getDeclaredField("b");
            f.setAccessible(true);
            Chip.Bang b = Chip.bang(ChipTest.MAU);
            f.set(pv, b);
            call(pv, "ve", new Class<?>[]{});
            shot(a, l + "-phan-vung");
            for (int i : new int[]{1, 0, 5}) {   // boot: nạp được; abl: chỉ bản sao; super: đang dùng
                org.robolectric.shadows.ShadowDialog.reset();
                call(pv, "mo", new Class<?>[]{Chip.Pv.class}, b.l.get(i));
                android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
                java.util.ArrayList<View> n = new java.util.ArrayList<>();
                d.getWindow().getDecorView().findViewsWithText(n, a.getString(R.string.pv_nap), View.FIND_VIEWS_WITH_TEXT);
                org.junit.Assert.assertEquals(b.l.get(i).ten, i == 5 ? 0 : 1, n.size());
                shotView(d.getWindow().getDecorView(), l + "-pv-" + b.l.get(i).ten);
                d.dismiss();
            }
            org.robolectric.shadows.ShadowDialog.reset();
            call(pv, "kiem", new Class<?>[]{Chip.Pv.class, String.class}, b.l.get(1), "@S\nPhân vùng: boot (96 MB) · mức nguy hiểm: Cao\nTệp: moi.img (43 MB)\n" + b.loi + "\n[CHÚ Ý] Không thấy phần vá APatch trong tệp: khởi động lại có thể mất root\nPART_READY boot "
                    + "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef 3\n@E 0\n");
            android.app.AlertDialog d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
            android.widget.Button g = d.getButton(android.app.AlertDialog.BUTTON_POSITIVE);
            assertTrue(!g.isEnabled());
            android.widget.EditText e = find(d.getWindow().getDecorView(), android.widget.EditText.class);
            e.setText("boo"); assertTrue(!g.isEnabled());
            shotView(d.getWindow().getDecorView(), l + "-pv-xac-nhan");
            e.setText("boot"); assertTrue(g.isEnabled());
            d.dismiss();
            a.show(ToolsActivity.MAY);
            call(may, "stop", new Class<?>[]{});
            java.util.Map<String, String> r = Chip.kv("soc=SM8250\ngpu=Adreno650v3\ngpumax=670000000\nufsv=SAMSUNG\nufsm=KLUDG4UHDB-B2D1\nmon=0x03\nday=4012000\ntk=4500000\nvong=812\nddr=00000007\nman=dsi_nx659_boe_1080p");
            Object p = call(may, "doc", new Class<?>[]{java.util.Map.class}, r);
            call(may, "ve", new Class<?>[]{java.util.List.class, boolean.class, Chip.Bang.class}, p, true, b);
            shot(a, l + "-thong-tin-may");
            call(may, "ve", new Class<?>[]{java.util.List.class, boolean.class, Chip.Bang.class}, p, false, null);
            shot(a, l + "-thong-tin-may-khong-root");
        }
        report();
        assertTrue(problems.toString(), !problems.toString().matches("(?s).*(phan-vung|-pv-|thong-tin-may).*"));
    }
    private static <T extends View> T find(View v, Class<T> c) {
        if (c.isInstance(v)) return c.cast(v);
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) { T r = find(((android.view.ViewGroup) v).getChildAt(i), c); if (r != null) return r; }
        return null;
    }

    /** từ nút nổi: mỗi mục mở đúng chỗ. Quản lý app, tường lửa, gói lệnh mở ngay tại Root Guard; còn lại sang màn công cụ */
    @Test
    public void toolItemsOpen() throws Exception {
        put("gate.txt", gate("open", "pin"));
        MainActivity a = start();
        for (String id : CongCu.thuTu(a)) {
            boolean here = id.equals(CongCu.APPS) || id.equals(CongCu.FW) || id.equals(CongCu.PKG);
            org.robolectric.shadows.ShadowDialog.reset();
            CongCu.mo(a, id);
            android.content.Intent i = org.robolectric.Shadows.shadowOf(a).getNextStartedActivity();
            if (here) {
                assertTrue(id, i == null && org.robolectric.shadows.ShadowDialog.getLatestDialog() != null);
                assertTrue(id, secure(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow()));
                org.robolectric.shadows.ShadowDialog.getLatestDialog().dismiss();
            } else assertTrue(id, i != null && ToolsActivity.class.getName().equals(i.getComponent().getClassName()) && id.equals(i.getStringExtra(App.MO)));
        }
        int[] want = {ToolsActivity.FILES, ToolsActivity.LOG, ToolsActivity.SYS, ToolsActivity.SYS, ToolsActivity.SYS, ToolsActivity.FILES, ToolsActivity.SYS, ToolsActivity.SYS, ToolsActivity.SYS, ToolsActivity.SYS, ToolsActivity.MAY, ToolsActivity.PV};
        String[] ids = {CongCu.FILES, CongCu.LOG, CongCu.SYS, CongCu.JANK, CongCu.APP, CongCu.APK, CongCu.FIX, CongCu.APPS, CongCu.FW, CongCu.PKG, CongCu.MAY, CongCu.PV};
        for (int k = 0; k < ids.length; k++) org.junit.Assert.assertEquals(ids[k], want[k], tools(ids[k]).page);
        org.robolectric.shadows.ShadowDialog.reset();
        ToolsActivity t = tools(CongCu.FIX);
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertTrue(d != null && d.isShowing() && !secure(d.getWindow()));
        // màn công cụ: chụp được (người dùng gửi ảnh terminal); Root Guard và hộp thoại của nó: chặn
        assertTrue(!secure(t.getWindow()) && secure(a.getWindow()));
        for (android.app.AlertDialog x : new android.app.AlertDialog[]{a.advMenu(), a.avMenu(true, 1), a.langDialog(), a.issueDialog(), CongCu.xep(a, () -> { })}) { assertTrue(secure(x.getWindow())); x.dismiss(); }
    }
    private static boolean secure(android.view.Window w) { return (w.getAttributes().flags & android.view.WindowManager.LayoutParams.FLAG_SECURE) != 0; }

    /** còn app Tools cũ: một thẻ nhắc gỡ, mở hộp gỡ của Android; không còn mời cài hay cập nhật Tools */
    @Test
    public void oldToolsCard() throws Exception {
        put("gate.txt", gate("open", "pin") + "tools=out\n");
        MainActivity a = start();
        StringBuilder b = new StringBuilder();
        texts((View) field(a, "homeCol"), b);
        assertTrue(b.indexOf("Tools") < 0);
        android.content.pm.PackageInfo p = new android.content.pm.PackageInfo();
        p.packageName = MainActivity.OLD_TOOLS;
        p.versionName = "0.5.0";
        org.robolectric.Shadows.shadowOf(a.getPackageManager()).installPackage(p);
        for (String l : new String[]{"vi", "en"}) {
            lang(l);
            a = start();
            shot(a, l + "-old-tools");
            java.util.ArrayList<View> f = new java.util.ArrayList<>();
            a.getWindow().getDecorView().findViewsWithText(f, a.getString(R.string.old_tools_del), View.FIND_VIEWS_WITH_TEXT);
            f.get(f.size() - 1).performClick();
            android.content.Intent i = org.robolectric.Shadows.shadowOf(a).getNextStartedActivity();
            assertTrue(String.valueOf(i), android.content.Intent.ACTION_DELETE.equals(i.getAction()) && ("package:" + MainActivity.OLD_TOOLS).equals(i.getDataString()));
        }
        assertTrue(problems.toString(), !problems.toString().contains("old-tools"));
    }

    /** app khác gửi tệp / đường dẫn: chỉ chuyển tiếp đúng phần của trang Tệp, không mang theo khoá lạ */
    @Test
    public void outsideIntentsAreFiltered() {
        MainActivity a = start();
        android.net.Uri u = android.net.Uri.parse("content://com.x/1");
        android.content.Intent in = new android.content.Intent(android.content.Intent.ACTION_SEND).putExtra(android.content.Intent.EXTRA_STREAM, u)
                .putExtra("extend", true).putExtra("sess", 1).putExtra(App.MO, "term").addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        android.content.Intent o = EntryActivity.forTools(a, in);
        assertTrue(u.equals(o.getData()) && !o.hasExtra("extend") && !o.hasExtra("sess") && !o.hasExtra(App.MO));
        assertTrue((o.getFlags() & android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0 && (o.getFlags() & android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) == 0);
        o = EntryActivity.forTools(a, new android.content.Intent(EntryActivity.FM).putExtra(EntryActivity.FM_PATH, "/sdcard").putExtra("extend", true));
        assertTrue("/sdcard".equals(o.getStringExtra(EntryActivity.FM_PATH)) && !o.hasExtra("extend"));
        assertTrue(EntryActivity.forTools(a, new android.content.Intent(android.content.Intent.ACTION_MAIN)) == null && EntryActivity.forTools(a, null) == null);
    }

    /** đóng cổng ở Trang chủ: phiên root trong Terminal bị khoá ngay */
    @Test
    public void closingGateLocksRootSessions() throws Exception {
        put("gate.txt", gate("open", "pin"));
        MainActivity a = start();
        Sess s = new Sess(null, 1, "1");
        s.root = true;
        Sessions.I.rootNow = true;
        assertTrue(!Sessions.I.locked(s));
        java.util.ArrayList<View> f = new java.util.ArrayList<>();
        a.getWindow().getDecorView().findViewsWithText(f, a.getString(R.string.btn_close_gate), View.FIND_VIEWS_WITH_TEXT);
        f.get(0).performClick();
        assertTrue(Sessions.I.locked(s));
        for (int i = 0; i < 50 && !"closed".equals(GateLink.now(a, RgFiles.kv(a, "gate.txt"))[0]); i++) Thread.sleep(50);
        org.junit.Assert.assertEquals("closed", GateLink.now(a, RgFiles.kv(a, "gate.txt"))[0]);
        Sessions.I.rootNow = null;
        // lệnh có phím ẩn không bao giờ được gõ vào terminal
        org.junit.Assert.assertEquals(a.getString(R.string.term_bad_name), Sessions.I.run(a, "rguard scan 'a\rreboot\r.zip'", true));
        assertTrue(Sessions.I.all.isEmpty());
    }

    private static void set(Object o, String f, Object v) throws Exception {
        Field x = o.getClass().getDeclaredField(f);
        x.setAccessible(true);
        x.set(o, v);
    }
    /** phiên giả có sẵn màn hình chữ, không chạy tiến trình nào; chữ app gõ vào nằm trong hàng đợi */
    private Sess fake(String screen) throws Exception {
        Sess s = Sessions.I.open(RuntimeEnvironment.getApplication());
        com.termux.terminal.TerminalEmulator em = new com.termux.terminal.TerminalEmulator(s.term, 80, 24, 10, 20, 200, new TermClient(RuntimeEnvironment.getApplication(), Sessions.I, 12));
        set(s.term, "mEmulator", em);
        set(s.term, "mShellPid", 1);
        byte[] b = screen.getBytes(StandardCharsets.UTF_8);
        em.append(b, b.length);
        return s;
    }
    private static String typed(Sess s) throws Exception {
        Object q = field(s.term, "mTerminalToProcessIOQueue");
        byte[] b = new byte[4096];
        java.lang.reflect.Method m = q.getClass().getDeclaredMethod("read", byte[].class, boolean.class);
        m.setAccessible(true);
        int n = (int) m.invoke(q, b, false);
        return n <= 0 ? "" : new String(b, 0, n, StandardCharsets.UTF_8);
    }

    /** shell root không dùng gì trong thư mục app; thử su --no-pty trước (su có tty của APatch làm hỏng dòng dõi lúc bảo trì) */
    @Test
    public void rootShellIsIsolated() throws Exception {
        put("gate.txt", gate("open", "pin"));
        MainActivity a = start();
        Sess s = Sessions.I.open(a);
        String sc = ((String[]) field(s.term, "mArgs"))[2], home = a.getFilesDir().getAbsolutePath();
        String[] ln = sc.split("\n");
        assertTrue(ln[0], ln[0].contains("/system/bin/su --no-pty -c true") && ln[1].contains("/system/bin/su -c true"));
        for (int i = 0; i < 2; i++) {
            assertTrue(ln[i], ln[i].startsWith("if /system/bin/env -i PATH=/data/adb/ap/bin:/data/adb/ksu/bin:/system/bin") && ln[i].contains(" /system/bin/sh /data/adb/modules/root_guard/bin/rg term ") && !ln[i].contains(home));
            assertTrue(ln[i], ln[i].contains(String.valueOf(a.getApplicationInfo().nativeLibraryDir)));
        }
        Process p = new ProcessBuilder("/bin/sh", "-n").redirectErrorStream(true).start();
        p.getOutputStream().write(sc.getBytes(StandardCharsets.UTF_8));
        p.getOutputStream().close();
        String o = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        org.junit.Assert.assertEquals(o, 0, p.waitFor());
    }

    /** lệnh chờ dấu nhắc rồi mới gõ; phiên bận thì mở phiên khác; cổng đóng giữa chừng thì lệnh đang chờ bị bỏ */
    @Test
    public void commandsWaitForThePrompt() throws Exception {
        put("gate.txt", gate("open", "pin"));
        MainActivity a = start();
        Sessions ss = Sessions.I;
        ss.rootNow = true;
        Sess s = fake("dang khoi dong\r\n");
        s.root = true;
        org.junit.Assert.assertNull(ss.run(a, "rguard sugate setup", true));
        ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
        org.junit.Assert.assertEquals("", typed(s));
        s.term.getEmulator().append("root:~# ".getBytes(), 8);
        ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
        org.junit.Assert.assertEquals("\u0015rguard sugate setup\r", typed(s));
        org.junit.Assert.assertEquals(0, s.cho);
        // đang chạy lệnh: không gõ chồng
        s.busy = true;
        org.junit.Assert.assertNull(ss.run(a, "nano x", true));
        assertTrue(ss.cur != s && ss.all.size() == 2);
        org.junit.Assert.assertEquals("", typed(s));
        // cổng đóng: lệnh đang chờ trong phiên root không được chạy
        Sess t = fake("...\r\n");
        t.root = true;
        ss.cur = t;
        ss.run(a, "rguard off", true);
        ss.setGate("closed", 0, null, false);
        t.term.getEmulator().append("root:~# ".getBytes(), 8);
        ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS);
        org.junit.Assert.assertEquals("", typed(t));
        ss.rootNow = null;
    }

    /** việc bấm ở trang hiện trong Terminal một lần; việc gõ trong Terminal thì trang nối vào */
    @Test
    public void jobsAreMirrored() throws Exception {
        put("gate.txt", gate("open", "pin").replaceAll("rg=[^\\n]*", "rg=v2.47.0"));
        MainActivity a = start();
        Sessions ss = Sessions.I;
        ss.rootNow = true;
        Sess s = fake("root:~# ");
        s.root = s.ready = true;
        Job j = new Job("rguard check", System.currentTimeMillis());
        j.feed("@S");
        JobRunner.job = j;
        ss.mirror();
        ss.mirror();
        org.junit.Assert.assertEquals(" rguard job xem\r", typed(s));
        assertTrue(j.inTerm);
        j.inTerm = false;
        ss.rootNow = false;      // phiên đang khoá: không gõ gì vào
        ss.mirror();
        org.junit.Assert.assertEquals("", typed(s));
        ss.rootNow = true;
        JobRunner.job = null;
        s.root = false;          // shell thường không giả được "có việc"
        ss.onJobTitle(s.term, "rguard check");
        assertTrue(JobRunner.job == null);
        s.root = true;
        ss.onJobTitle(s.term, "rguard check; reboot");
        assertTrue(JobRunner.job == null);
        ss.onJobTitle(s.term, "rguard check");
        assertTrue(JobRunner.job != null && JobRunner.job.inTerm);
        ss.rootNow = null;
    }

    private static void buttons(View v, java.util.List<String> out) {
        if (v instanceof android.widget.Button && !(v instanceof android.widget.CompoundButton)) out.add(((TextView) v).getText().toString());
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) buttons(((ViewGroup) v).getChildAt(i), out);
    }

    private static void texts(View v, StringBuilder out) {
        if (v instanceof TextView) out.append(((TextView) v).getText()).append('\n');
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) texts(((ViewGroup) v).getChildAt(i), out);
    }

    private static void collect(View v, java.util.List<android.widget.Switch> out) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof android.widget.Switch) out.add((android.widget.Switch) v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collect(((ViewGroup) v).getChildAt(i), out);
    }

    /** lời chào của rg (shell root), chạy thật bằng sh; null nếu máy dựng không có sh */
    static String rootMotd(String lang) throws Exception {
        File mod = new File("../../modules/root_guard").getCanonicalFile();
        if (!new File(mod, "bin/rg").isFile()) return null;
        java.nio.file.Path d = java.nio.file.Files.createTempDirectory("rgmotd");
        java.nio.file.Files.write(d.resolve("lang"), (lang + "\n").getBytes(StandardCharsets.UTF_8));
        ProcessBuilder pb = new ProcessBuilder("/bin/sh", new File(mod, "bin/rg").getPath(), "term", "motd", "show");
        pb.environment().put("RG_DATA", d.toString());
        pb.environment().put("RG_MOD", mod.getPath());
        pb.redirectErrorStream(true);
        Process p = pb.start();
        byte[] b = p.getInputStream().readAllBytes();
        p.waitFor();
        return new String(b, StandardCharsets.UTF_8);
    }

    /** terminal: chữ bắt đầu ở ĐẦU màn (như Termux), hàng phím ở dưới; lời chào shell thường + shell root (vi + en) */
    @Test
    public void terminalBanner() throws Exception {
        for (String l : new String[]{"vi", "en"}) {
            lang(l);
            put("gate.txt", gate("closed", "pin"));
            ToolsActivity a = terminal();
            TermPane tp = (TermPane) field(a, "term");
            com.termux.view.TerminalView tv = tp.termView;
            boolean en = l.equals("en");
            String normal = Tools.motd(en, "0.8.0", "v2.25.0");
            assertTrue(normal.contains("github.com/kduyxqlc/rootguard/issues") && normal.contains("rguard pkg list|install")
                    && normal.contains("rguard test chucnang -v") && normal.contains(en ? "Normal shell" : "Shell thường"));
            String root = rootMotd(l);
            for (String[] v : new String[][]{{"normal", normal + "bash-5.2$ "}, {"root", root == null ? "(no sh)\r\n" : root + "root:~# "}}) {
                com.termux.terminal.TerminalSession ts = new com.termux.terminal.TerminalSession("/system/bin/sh", "/", new String[]{"sh"},
                        new String[0], 2000, tp.termClient);
                com.termux.terminal.TerminalEmulator em = new com.termux.terminal.TerminalEmulator(ts, 50, 40, 10, 20, 2000, tp.termClient);
                Field ef = com.termux.terminal.TerminalSession.class.getDeclaredField("mEmulator");
                ef.setAccessible(true);
                ef.set(ts, em);
                byte[] bytes = v[1].replace("\n", "\r\n").getBytes(StandardCharsets.UTF_8);
                em.append(bytes, bytes.length);
                // không gắn phiên (updateSize gọi JNI của Termux): đưa thẳng bộ giả lập cho view để vẽ
                tv.mEmulator = em;
                tv.invalidate();
                shot(a, l + "-term-banner-" + v[0]);
                // dòng đầu của màn là tên Root Guard (không có dòng trống đẩy xuống)
                String first = em.getScreen().getSelectedText(0, 0, em.mColumns, 0).trim();
                assertTrue(first, root == null && v[0].equals("root") || first.startsWith("▌Root Guard"));
                int lines = v[1].split("\n").length;
                assertTrue(v[0] + " banner lines " + lines, lines <= 16);
                for (String ln : v[1].replaceAll("\u001b\\[[0-9;]*m", "").split("\n"))
                    assertTrue("too wide: " + ln, ln.length() <= 50);
            }
        }
        report();
    }

    /** tự kiểm phía app: phần ### app, Report.parse đếm, dòng trượt hiện ở thẻ chẩn đoán */
    @Test
    public void appCheck() throws Exception {
        for (String l : new String[]{"vi", "en"}) {
            lang(l);
            put("gate.txt", gate("closed", "pin+totp"));
            put("status.txt", "== 20/12 05:19 Root Guard: 0 nguy hiểm, 0 chú ý ==\n[OK] RootGuardK 0.16.0 đang nạp\n");
            put("selftest.txt", ReportTest.LOG);
            android.content.Context c = RuntimeEnvironment.getApplication();
            c.getSharedPreferences("rg_bio", 0).edit().putBoolean("on", true).commit();
            Bio.statusForTest = Bio.NONE_ENROLLED;
            try {
                MainActivity a = start();
                AppCheck.State st = new AppCheck.State();
                st.secure = true;
                String out = AppCheck.run(a, st);
                System.out.println("APPCHECK " + l + ":\n" + out);
                assertTrue(out.startsWith("\n### app\n"));
                assertTrue(!out.toLowerCase().contains("aaaa"));
                Report.Parsed p = Report.parse(ReportTest.LOG + out);
                Report.Sum app = null;
                for (Report.Sum s : p.sums) if (s.name.equals("app")) app = s;
                assertTrue(app != null && app.ok + app.bad + app.other == 15);   // +2: bảo vệ bộ nhớ của chính app, shell thường đọc bộ nhớ
                assertTrue(app.bad >= 1);   // vân tay đang bật mà chưa đăng ký
                boolean failShown = false;
                for (String f : p.fails) if (f.contains(l.equals("en") ? "Fingerprint" : "Vân tay")) failShown = true;
                assertTrue(String.valueOf(p.fails), failShown);
                assertTrue(Report.fitBody(ReportTest.info(), p).contains("app (tự kiểm trong app)"));
                call(a, "fillHome", new Class<?>[]{});
                android.widget.ScrollView sv = (android.widget.ScrollView) ((android.view.ViewGroup) field(a, "homeCol")).getParent();
                sv.scrollTo(0, 100000);
                shot(a, l + "-appcheck-diag");
            } finally {
                Bio.statusForTest = null;
                c.getSharedPreferences("rg_bio", 0).edit().clear().commit();
                new File(c.getFilesDir(), AppCheck.FILE).delete();
            }
        }
        report();
        assertTrue(problems.toString(), !problems.toString().contains("appcheck"));
    }

    /** giao diện mới: Cài đặt (cuộn từng đoạn), tab Quét, hàng phím terminal, thiếu module/KPM (đuôi thằn lằn); vi + en */
    @Test
    public void ui3() throws Exception {
        for (String l : new String[]{"vi", "en"}) {
            lang(l);
            put("gate.txt", gate("closed", "pin"));
            put("passive.txt", "boot=1\nnotify=1\nsuwatch=0\nscreen=0\nnet=1\n");
            put("status.txt", "== 20/12 05:19 Root Guard: 1 nguy hiểm, 1 chú ý ==\n[OK] a\n[CHÚ Ý] Gỡ lỗi USB đang bật\n[NGUY HIỂM] Chữ ký app được bảo vệ - MỚI so với mốc\n");
            MainActivity a = start();
            shot(a, l + "-ui3-home");
            call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_SETTINGS);
            android.widget.ScrollView sv = (android.widget.ScrollView) ((ViewGroup) field(a, "settingsCol")).getParent();
            for (int i = 0; i < 4; i++) {
                sv.scrollTo(0, Ui.px(a, 640 * i));
                shot(a, l + "-ui3-settings-" + i);
            }
            java.util.List<android.widget.Switch> sws = new java.util.ArrayList<>();
            collect(sv, sws);
            assertTrue("passive switches greyed when gate closed", sws.size() >= 5);
            call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_CHECK);
            shot(a, l + "-ui3-scan");
            shot(terminal(), l + "-ui3-terminal");
            // thiếu module + KPM: không văng, thẻ thành phần nói rõ tắt gì
            put("gate.txt", "state=off\n");
            new File(rg, "passive.txt").delete();
            new File(rg, "status.txt").delete();
            a = start();
            shot(a, l + "-ui3-nomodule-home");
            call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_SETTINGS);
            shot(a, l + "-ui3-nomodule-settings");
            call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_CHECK);
            shot(a, l + "-ui3-nomodule-scan");
            new File(rg, "gate.txt").delete();
        }
        report();
        assertTrue(problems.toString(), !problems.toString().contains("ui3"));
    }

    @Test
    public void termHelpers() {
        assertTrue(TermClient.looksLikePrompt("root:~# "));
        assertTrue(TermClient.looksLikePrompt("bash-5.2$"));
        assertTrue(!TermClient.looksLikePrompt(""));
        assertTrue(!TermClient.looksLikePrompt("hoặc Root Guard chưa được cấp root trong SukiSU/APatch."));
        assertTrue(!TermClient.looksLikePrompt("Chưa có root: cổng root đang đóng (mở ở Trang chủ › Mở bằng PIN),"));
    }

    /** log gửi qua ShareProvider: chỉ đúng tệp log, không thoát ra thư mục riêng khác của app */
    @Test
    public void shareLogOnly() throws Exception {
        lang("vi");
        MainActivity a = start();
        java.io.File d = ShareProvider.logDir(a);
        d.mkdirs();
        java.nio.file.Files.write(new java.io.File(d, "RootGuard_test_1.txt").toPath(), "ok".getBytes());
        java.nio.file.Files.write(new java.io.File(a.getCacheDir(), "x.txt").toPath(), "bi mat".getBytes());
        ShareProvider p = org.robolectric.Robolectric.setupContentProvider(ShareProvider.class);
        try (android.os.ParcelFileDescriptor f = p.openFile(ShareProvider.logUri(a, "RootGuard_test_1.txt"), "r")) { assertTrue(f.getStatSize() == 2); }
        for (String n : new String[]{"../x.txt", "x.txt", "..", "RootGuard_test_2.txt"}) {
            try { p.openFile(ShareProvider.logUri(a, n), "r"); org.junit.Assert.fail(n); } catch (java.io.FileNotFoundException expected) { }
        }
    }

    private MainActivity jobPage(String gateState, int page, String cmd, boolean end, String... lines) throws Exception {
        put("gate.txt", gate(gateState, "pin").replaceAll("rg=[^\\n]*", "rg=v2.38.0"));
        put("av.txt", "av-v1\t120\t900\t2026-12-20\tclamav\ton");
        put("status.txt", "== 22/12 07:30 Root Guard: 0 nguy hiểm, 0 chú ý ==\n");
        Job j = new Job(cmd, System.currentTimeMillis() - 60000);
        for (String l : lines) j.feed(l);
        if (end) j.end(System.currentTimeMillis());
        JobRunner.job = j;
        MainActivity a = start();
        call(a, "show", new Class<?>[]{int.class}, page);
        ShadowLooper.idleMainLooper();
        return a;
    }

    /** ảnh cho phần "Gửi nhân của máy" trong README (tools/guide/make_guide.py vẽ mũi tên lên). In vị trí nút ra guide.txt */
    @Test
    public void guideShots() throws Exception {
        String os = System.getProperty("os.version");
        StringBuilder pos = new StringBuilder();
        try {
            System.setProperty("os.version", "4.19.113-perf+");
            for (int i = 0; i < 2; i++) {
                put("kpm.txt", "mode CHAN x\nlock KHOA maint_left=0\nprotect n=1 apps=10234\n");
                MainActivity a = i == 0 ? null : jobPage("open", MainActivity.PAGE_SETTINGS, "rguard kernel xuat", true, "@S", "[ĐẠT] Đã gỡ sạch, không còn superkey hay mã APatch",
                        "KERNEL_OUT RootGuard_kernel_NX659J_4.19.113.gz 16 " + new String(new char[64]).replace('\0', 'a'), "@E 0");
                put("gate.txt", gate("open", "pin").replaceAll("rg=[^\\n]*", "rg=v2.42.0").replaceAll("kpm=[^\\n]*", "kpm=0.21.0"));
                if (i == 0) { JobRunner.job = null; a = start(); }
                android.widget.ScrollView sv = settings(a);
                shot(a, "guide-" + (i + 1));   // đo bố cục
                TextView b = null;
                java.util.ArrayList<View> f = new java.util.ArrayList<>();
                a.getWindow().getDecorView().findViewsWithText(f, a.getString(i == 0 ? R.string.kn_boot : R.string.kn_post), View.FIND_VIEWS_WITH_TEXT);
                for (View v : f) if (v instanceof android.widget.Button) b = (TextView) v;
                int[] xy = new int[2];
                int y = 0;
                for (View v = b; v != sv; v = (View) v.getParent()) y += v.getTop();
                sv.scrollTo(0, Math.max(0, y - 1100));
                shot(a, "guide-" + (i + 1));
                b.getLocationInWindow(xy);
                pos.append(i + 1).append(' ').append(xy[0]).append(' ').append(xy[1]).append(' ').append(b.getWidth()).append(' ').append(b.getHeight()).append('\n');
            }
        } finally {
            System.setProperty("os.version", os);
            JobRunner.job = null;
        }
        java.nio.file.Files.write(new File(System.getProperty("rg.shots", "build/ui-shots"), "guide.txt").toPath(), pos.toString().getBytes());
    }

    /** việc chạy tại trang: đang chạy, chi tiết, sang trang khác, kết quả, cập nhật, cổng đóng */
    @Test
    public void jobCards() throws Exception {
        String[] run = {"@S", "== Quét virus (av-v1) - thử nghiệm ==", "ClamAV: nạp kho mẫu (~10 giây) rồi quét 47 tệp", "@P 261 470 ClamAV 29/47 com.zing.zalo"};
        for (String l : new String[]{"vi", "en"}) {
            lang(l);
            MainActivity a = jobPage("open", MainActivity.PAGE_CHECK, "rguard av scan", false, run);
            StringBuilder b = new StringBuilder();
            texts((View) field(a, "moduleCol"), b);
            assertTrue(b.toString(), b.indexOf("55%") >= 0 && b.indexOf("29/47") >= 0);
            shot(a, l + "-job-1-run");
            JobRunner.job.detail = true;
            call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_CHECK);
            shot(a, l + "-job-2-detail");
            call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_LOG);
            assertTrue(((JobUi) field(a, "jobUi")).strip.getVisibility() == View.VISIBLE);
            shot(a, l + "-job-3-strip");
            shot(jobPage("open", MainActivity.PAGE_CHECK, "rguard av scan", true, "@S", "[NGUY HIỂM] com.example.bad: ClamAV:Andr.Trojan.Mau;", "[CHÚ Ý] com.example.odd (nghi vấn): RG_SUS_Mau;", "AV_SCAN 47 1 1", "@E 0"), l + "-job-4-result");
            shot(jobPage("open", MainActivity.PAGE_HOME, "rguard update install", false, "@S", "@L Tải tệp|Kiểm mã SHA256|RootGuardK 0.18.0|Module v2.38.0|App 0.15.0, app tự mở lại", "@P 3 5 Module v2.38.0", "  Cài module qua APatch (apd)..."), l + "-job-5-update");
            shot(jobPage("closed", MainActivity.PAGE_CHECK, "rguard av scan", true, "Permission denied"), l + "-job-6-closed");
            a = jobPage("open", MainActivity.PAGE_SETTINGS, "rguard kernel", true, "@S", "== Khám nhân cho RootGuardK ==", "[ĐẠT] Bảo vệ bộ nhớ app", "[CHÚ Ý] KALLSYMS_ALL tắt: vài lớp có thể không móc được. Nên bật",
                    "[THIẾU] Móc đã đặt nhưng KHÔNG chạy: rename setattr. Lớp này đang mất tác dụng trên máy bạn, hãy gửi kết quả", "== Kết luận: thiếu 1 chỗ, 1 điểm cần để ý, 9 đạt ==", "@E 0");
            b.setLength(0);
            texts((View) field(a, "settingsCol"), b);
            assertTrue(b.toString(), b.indexOf(a.getString(R.string.kn_miss, 1)) >= 0 && b.indexOf(a.getString(R.string.kn_result)) >= 0);
            // kết quả phải nằm trong thẻ RootGuardK (nơi bấm), trước phần báo lỗi ở cuối trang
            assertTrue(b.toString(), b.indexOf(a.getString(R.string.kn_miss, 1)) < b.indexOf(a.getString(R.string.diag_title)));
            shot(a, l + "-job-8-kernel");
            a = jobPage("open", MainActivity.PAGE_SETTINGS, "rguard kernel xuat", true, "@S", "[ĐẠT] Đã gỡ sạch, không còn superkey hay mã APatch", "KERNEL_OUT RootGuard_kernel_NX659J_4.19.113.gz 16 " + new String(new char[64]).replace('\0', 'a'), "@E 0");
            b.setLength(0);
            texts((View) field(a, "settingsCol"), b);
            assertTrue(b.toString(), b.indexOf(a.getString(R.string.kn_post)) >= 0 && b.indexOf("RootGuard_kernel_NX659J") >= 0);
            JobRunner.job = null;
            put("gate.txt", gate("open", "pin").replaceAll("rg=[^\\n]*", "rg=v2.42.0").replaceAll("maint=[^\\n]*", "maint=MO 800\nmaintlv=1"));
            a = start();
            call(a, "show", new Class<?>[]{int.class}, MainActivity.PAGE_SETTINGS);
            b.setLength(0);
            texts((View) field(a, "settingsCol"), b);
            assertTrue(b.toString(), b.indexOf(a.getString(R.string.kn_check)) >= 0 && b.indexOf(a.getString(R.string.kn_check)) == b.lastIndexOf(a.getString(R.string.kn_check)));
            shot(a, l + "-job-9-settings");
            shot(jobPage("open", MainActivity.PAGE_CHECK, "rguard check", true, "@S", "== Root Guard: 0 nguy hiểm, 2 chú ý ==", "[OK] x", "[CHÚ Ý] Gỡ lỗi USB đang bật", "[CHÚ Ý] App mới được cấp camera", "@E 0"), l + "-job-7-check");
        }
        JobRunner.job = null;
    }

    /** cuộn xuống thì nút nổi né đi, cuộn lên hay đổi trang thì hiện lại */
    @Test
    public void nutNe() throws Exception {
        put("gate.txt", gate("open", "pin"));
        MainActivity a = start();
        android.widget.ScrollView sv = settings(a);
        shot(a, "vi-nut-ne");
        View v = null;
        android.widget.FrameLayout all = (android.widget.FrameLayout) field(a, "all");
        for (int i = 0; i < all.getChildCount(); i++) if (all.getChildAt(i) instanceof NutNoi) v = all.getChildAt(i);
        assertTrue(v != null);
        for (int y = 20; y <= 400; y += 20) sv.scrollTo(0, y);
        ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
        assertTrue("phải né: " + v.getTranslationY(), v.getTranslationY() > 200);
        // đang né thì công cụ đọc màn hình không được chỉ vào chỗ trống
        assertTrue(!v.getAccessibilityNodeProvider().createAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeProvider.HOST_VIEW_ID).isVisibleToUser());
        for (int y = 400; y >= 280; y -= 20) sv.scrollTo(0, y);
        ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
        assertTrue(v.getTranslationY() == 0);
        // hiện lại rồi thì chạm phải mở được, và tâm nút không bị lệch vì lúc né
        NutNoi nn = (NutNoi) v;
        long t = android.os.SystemClock.uptimeMillis();
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, nn.cx(), nn.cy(), 0));
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 40, android.view.MotionEvent.ACTION_UP, nn.cx(), nn.cy(), 0));
        assertTrue(nn.dangMo());
    }
}
