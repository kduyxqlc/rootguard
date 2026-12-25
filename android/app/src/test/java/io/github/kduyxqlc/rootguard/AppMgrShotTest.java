package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.assertTrue;

import android.app.Dialog;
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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/**
 * Ảnh chụp: tab Tệp dạng ls -l, hộp chọn app bảo vệ, Quản lý app (danh sách, chi tiết, quyền); vi + en.
 * Ảnh ở ui-shots/ (như UiShotTest). Kiểm chữ bị cắt và nút < 44dp.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w393dp-h851dp-port-night-440dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AppMgrShotTest {
    private File rg;
    private final StringBuilder problems = new StringBuilder();

    @Before
    public void setUp() {
        File files = RuntimeEnvironment.getApplication().getFilesDir();
        rg = new File(files, "rg.0001.test");
        rg.mkdirs();
        for (File f : rg.listFiles()) f.delete();
    }

    private static void lang(String v) {
        RuntimeEnvironment.getApplication().getSharedPreferences(Lang.PREFS, 0).edit()
                .putString(Lang.KEY, v).putString(Lang.KEY_SEEN, "auto").commit();
    }

    private void put(String name, String body) throws Exception {
        try (FileOutputStream o = new FileOutputStream(new File(rg, name))) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
    }

    private String gate(String state) {
        long now = System.currentTimeMillis() / 1000;
        return "state=" + state + "\nleft=1500\nmode=pin\nlinked=1\nkpm=0.16.0\nrg=v2.25.0\nmaint=KHOA 0\ntime=" + now + "\n";
    }

    private MainActivity start() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper();
        return a;
    }

    private static Object field(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    private static void call(Object o, String name, Class<?>[] t, Object... a) throws Exception {
        Method m = o.getClass().getDeclaredMethod(name, t);
        m.setAccessible(true);
        m.invoke(o, a);
    }

    /** cả màn hình (activity hoặc hộp thoại toàn màn) */
    private void shotFull(View root, String name) throws Exception {
        int w = 1080, h = 2340;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        ShadowLooper.idleMainLooper();
        save(root, w, h, name);
    }

    /** hộp thoại thường (cao theo nội dung) */
    private void shotDialog(View root, String name) throws Exception {
        int w = 1080 - 2 * 60, h = 2340 - 400;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
        root.layout(0, 0, w, root.getMeasuredHeight());
        ShadowLooper.idleMainLooper();
        save(root, w, Math.max(1, root.getMeasuredHeight()), name);
    }

    private void save(View root, int w, int h, String name) throws Exception {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(0xFF000000);
        root.draw(new Canvas(bmp));
        File dir = new File(System.getProperty("rg.shots", "build/ui-shots"));
        dir.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) { bmp.compress(Bitmap.CompressFormat.PNG, 100, o); }
        lint(root, name, root.getResources().getDisplayMetrics().density);
    }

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
                if (need > t.getHeight() + 2) problems.append(shot).append(": text taller than view '").append(s).append("'\n");
                if (v instanceof android.widget.Button && !(v instanceof android.widget.CompoundButton) && l.getLineCount() > 1)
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

    private static android.widget.ListView findList(android.view.View v) {
        // danh sách app là ListView có nhiều dòng nhất (bỏ qua ListView nội bộ của hộp thoại)
        if (v instanceof android.widget.ListView && ((android.widget.ListView) v).getCount() > 1) return (android.widget.ListView) v;
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) {
            android.widget.ListView r = findList(((android.view.ViewGroup) v).getChildAt(i));
            if (r != null) return r;
        }
        return null;
    }

    private static List<Apps.Info> sample() {
        List<Apps.Info> l = new ArrayList<>();
        String[][] s = {
                {"com.example.bank", "Ngân hàng số", "10234", "0"}, {"com.example.authenticator", "Authenticator", "10201", "0"},
                {"com.termux", "Termux", "10180", "0"}, {"me.bmax.apatch", "APatch", "10150", "0"},
                {"com.suspicious.cleaner", "Super Cleaner Pro", "10299", "0"}, {"com.android.systemui", "System UI", "10085", "1"},
                {"com.nubia.launcher", "Launcher", "10090", "1"}, {"com.android.chrome", "Chrome", "10110", "1"}};
        for (String[] r : s) {
            Apps.Info i = AppsTest.info(r[0], r[1], Integer.parseInt(r[2]), r[3].equals("1"));
            i.version = "2.4." + (i.uid % 10);
            i.versionCode = i.uid;
            l.add(i);
        }
        Apps.State st = new Apps.State();
        st.rg = true;
        st.su.add("com.termux");
        st.su.add("me.bmax.apatch");
        st.su.add("com.suspicious.cleaner");
        st.prot.add(10234);
        st.prot.add(10201);
        st.watch.add("com.suspicious.cleaner");
        st.quar.add("com.suspicious.cleaner");
        Apps.mark(l, st);
        l.get(7).enabled = false;
        Apps.sort(l);
        return l;
    }

    @Test
    public void shots() throws Exception {
        Fs.SH = "/bin/sh";
        java.nio.file.Path tmp = java.nio.file.Files.createTempDirectory("rgshot2");
        String d = tmp.toString();
        for (String n : new String[]{"rootguard-v2.25.0.zip", "install.sh", "notes.txt"})
            java.nio.file.Files.write(new File(d, n).toPath(), new byte[1500]);
        new File(d, "Photos").mkdirs();
        new File(d, "module_x").mkdirs();
        java.nio.file.Files.createSymbolicLink(new File(d, "link").toPath(), new File("/storage/emulated/0/Photos").toPath());
        Fs.Listing listing = Fs.parseLs(Fs.run(false, null, 1 << 20, "ls", d, "0", "5000").out);
        for (String lg : new String[]{"vi", "en"}) {
            lang(lg);
            put("gate.txt", gate("open"));
            put("protect.txt", "10234\tcom.example.bank\n");
            MainActivity a = start();
            ToolsActivity ta = org.robolectric.Robolectric.buildActivity(ToolsActivity.class, new android.content.Intent().putExtra(App.MO, CongCu.FILES)).setup().get();
            ShadowLooper.idleMainLooper();
            Files f = (Files) field(ta, "files");
            f.longView = true;
            String base = Files.SDCARD + "/Download";
            f.sizes.put(base + "/Photos", false, 734003200L);
            f.sizes.put(base + "/module_x", false, DirSizes.TIMEOUT);
            f.applyListing(base, listing);
            shotFull(ta.getWindow().getDecorView(), lg + "-files-g-lslong");
            f.longView = false;
            f.applyListing(base, listing);
            shotFull(ta.getWindow().getDecorView(), lg + "-files-h-simple-sizes");

            // hộp chọn app bảo vệ: vi = cổng đóng (mờ + gợi ý), en = sửa được
            HashSet<Integer> pu = new HashSet<>();
            pu.add(10234);
            boolean can = lg.equals("en");
            android.app.AlertDialog pd = AppManager.protectPicker(a, pu, can, a.getString(R.string.apm_need_gate), (p, n, on) -> { }, sample());
            ShadowLooper.idleMainLooper();
            shotDialog(pd.getWindow().getDecorView(), lg + "-apm-picker");
            pd.dismiss();

            // chọn nhiều app để quét virus: nút Quét mờ khi chưa chọn, trả đúng gói đã chọn
            final List<String> got = new ArrayList<>();
            android.app.AlertDialog sd = AppManager.scanPicker(a, got::addAll, sample());
            ShadowLooper.idleMainLooper();
            android.widget.Button go = sd.getButton(android.app.AlertDialog.BUTTON_POSITIVE);
            assertTrue(!go.isEnabled());
            android.widget.ListView slv = findList(sd.getWindow().getDecorView());
            assertTrue("chỉ app người dùng: " + slv.getCount(), slv.getCount() == 5);
            for (int k : new int[]{0, 2, 3, 2}) slv.getOnItemClickListener().onItemClick(slv, null, k, k);   // chọn 0,2,3 rồi bỏ 2
            ShadowLooper.idleMainLooper();
            assertTrue(go.isEnabled() && go.getText().toString().contains("2"));
            shotDialog(sd.getWindow().getDecorView(), lg + "-av-picker");
            go.performClick();
            ShadowLooper.idleMainLooper();
            assertTrue(got.toString(), got.size() == 2 && !got.get(0).equals(got.get(1)));

            // Quản lý app: danh sách (lọc Tất cả), chi tiết, quyền
            AppManager am = new AppManager(a, null);
            am.filter = Apps.F_ALL;
            Dialog ld = am.open(false);
            Apps.State st = new Apps.State();
            st.rg = true;
            am.setData(lg.equals("en"), st, sample());
            shotFull(ld.getWindow().getDecorView(), lg + "-am-list");
            Apps.Info sus = null;
            for (Apps.Info i : am.all) if (i.pkg.equals("com.suspicious.cleaner")) sus = i;
            am.root = true;
            am.maintOpen = lg.equals("en");
            Dialog dd = am.detail(sus);
            ShadowLooper.idleMainLooper();
            shotFull(dd.getWindow().getDecorView(), lg + "-am-detail");
            dd.dismiss();
            Apps.Info sys = null;
            for (Apps.Info i : am.all) if (i.pkg.equals("com.android.systemui")) sys = i;
            dd = am.detail(sys);
            ShadowLooper.idleMainLooper();
            shotFull(dd.getWindow().getDecorView(), lg + "-am-detail-system");
            dd.dismiss();
            Dialog pdlg = am.permsDialog(sus, Apps.parseDump(AppsTest.DUMP, "com.foo"));
            ShadowLooper.idleMainLooper();
            shotFull(pdlg.getWindow().getDecorView(), lg + "-am-perms");
            pdlg.dismiss();
            android.app.AlertDialog ud = am.uninstallDialog(sys, null, null);
            ShadowLooper.idleMainLooper();
            shotDialog(ud.getWindow().getDecorView(), lg + "-am-uninstall-system");
            ud.dismiss();
            ld.dismiss();

            // thẻ trên Trang chủ
            call(a, "show", new Class<?>[]{int.class}, 0);
            android.widget.ScrollView sv = (android.widget.ScrollView) ((ViewGroup) field(a, "homeCol")).getParent();
            sv.scrollTo(0, 100000);
            shotFull(a.getWindow().getDecorView(), lg + "-home-appmgr-card");
        }
        new ProcessBuilder("/bin/rm", "-rf", d).start().waitFor();
        assertTrue(problems.toString(), problems.length() == 0);
    }
}
