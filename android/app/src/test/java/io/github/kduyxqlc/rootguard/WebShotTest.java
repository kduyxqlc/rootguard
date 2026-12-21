package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.assertTrue;

import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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

/** Ảnh chụp: trình duyệt, bảng tải về, gửi vào terminal, tường lửa, thẻ Mạng ở Trang chủ (vi + en). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w393dp-h851dp-port-night-440dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WebShotTest {
    private File rg;
    private final StringBuilder problems = new StringBuilder();

    @Before
    public void setUp() {
        rg = new File(RuntimeEnvironment.getApplication().getFilesDir(), "rg.0001.test");
        rg.mkdirs();
        for (File f : rg.listFiles()) f.delete();
        WebActivity.allowAnyProcessForTest = true;
    }

    private static void lang(String v) {
        RuntimeEnvironment.getApplication().getSharedPreferences(Lang.PREFS, 0).edit()
                .putString(Lang.KEY, v).putString(Lang.KEY_SEEN, "auto").commit();
    }

    private void put(String name, String body) throws Exception {
        try (FileOutputStream o = new FileOutputStream(new File(rg, name))) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
    }

    private void save(View root, int w, int h, boolean exact, String name) throws Exception {
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, exact ? View.MeasureSpec.EXACTLY : View.MeasureSpec.AT_MOST));
        root.layout(0, 0, w, root.getMeasuredHeight());
        ShadowLooper.idleMainLooper();
        Bitmap bmp = Bitmap.createBitmap(w, Math.max(1, root.getMeasuredHeight()), Bitmap.Config.ARGB_8888);
        bmp.eraseColor(0xFF000000);
        root.draw(new Canvas(bmp));
        File dir = new File(System.getProperty("rg.shots", "build/ui-shots"));
        dir.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) { bmp.compress(Bitmap.CompressFormat.PNG, 100, o); }
        lint(root, name, root.getResources().getDisplayMetrics().density);
    }

    private void full(View root, String name) throws Exception { save(root, 1080, 2340, true, name); }
    private void dialog(Dialog d, String name) throws Exception { ShadowLooper.idleMainLooper(); save(d.getWindow().getDecorView(), 960, 1940, false, name); }

    private void lint(View v, String shot, float d) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView && v.getWidth() > 0) {
            TextView t = (TextView) v;
            android.text.Layout l = t.getLayout();
            String s = String.valueOf(t.getText()).replace('\n', ' ');
            if (l != null) {
                for (int i = 0; i < l.getLineCount(); i++)
                    if (l.getEllipsisCount(i) > 0 && t.getMaxLines() > 2) problems.append(shot).append(": ellipsized '").append(s).append("'\n");
                if (v instanceof android.widget.Button && !(v instanceof android.widget.CompoundButton) && l.getLineCount() > 1)
                    problems.append(shot).append(": button text wraps '").append(s).append("'\n");
            }
        }
        if ((v instanceof android.widget.Button || v instanceof android.widget.ImageButton || v instanceof android.widget.Switch)
                && v.isClickable() && v.isEnabled() && v.getWidth() > 0 && (v.getHeight() < 44 * d - 1 || v.getWidth() < 44 * d - 1))
            problems.append(shot).append(": small target ").append(Math.round(v.getWidth() / d)).append("x")
                    .append(Math.round(v.getHeight() / d)).append("dp ").append(v.getClass().getSimpleName()).append('\n');
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) lint(((ViewGroup) v).getChildAt(i), shot, d);
    }

    @Test
    public void browser() throws Exception {
        for (String l : new String[]{"vi", "en"}) {
            lang(l);
            WebActivity a = Robolectric.buildActivity(WebActivity.class).setup().get();
            ShadowLooper.idleMainLooper();
            // trình duyệt cho xem trước trong đa nhiệm (theo yêu cầu người dùng); PIN/khoá vẫn ở MainActivity (FLAG_SECURE)
            assertTrue((a.getWindow().getAttributes().flags & android.view.WindowManager.LayoutParams.FLAG_SECURE) == 0);
            a.newTab("https://github.com/kduyxqlc/rootguard/releases");
            full(a.getWindow().getDecorView(), l + "-web-a-browser");
            AlertDialog dl = a.askDownload("https://github.com/kduyxqlc/rootguard/releases/download/v2.26.0/root_guard-v2.26.0.zip",
                    null, "attachment; filename=root_guard-v2.26.0.zip", "application/zip", 1_234_567);
            dialog(dl, l + "-web-b-download-sheet");
            dl.dismiss();
            List<WebActivity.Dl> fx = new ArrayList<>();
            WebActivity.Dl x = new WebActivity.Dl();
            x.id = 2; x.name = "root_guard-v2.26.0.zip"; x.status = android.app.DownloadManager.STATUS_SUCCESSFUL;
            x.done = x.total = 1_234_567; x.path = "/storage/emulated/0/Download/RootGuard/root_guard-v2.26.0.zip";
            fx.add(x);
            WebActivity.Dl y = new WebActivity.Dl();
            y.id = 1; y.name = "RootGuard-0.9.0.apk"; y.status = android.app.DownloadManager.STATUS_RUNNING; y.done = 4_000_000; y.total = 9_000_000;
            fx.add(y);
            dialog(a.downloadsDialog(fx), l + "-web-c-downloads");
            dialog(a.sendToTerm("$ pkg install git\ngit clone https://github.com/kduyxqlc/rootguard\ncd rootguard\u202e\n"), l + "-web-d-to-term");
            dialog(a.askExternal(a.cur, "intent://scan/#Intent;scheme=zxing;package=com.google.zxing.client.android;end"), l + "-web-e-external");
            dialog(a.httpWarning("http://example.com/x"), l + "-web-f-http");
            dialog(a.menu(), l + "-web-g-menu");
            dialog(a.tabsDialog(), l + "-web-h-tabs");
        }
        System.out.println("UI-LINT web:\n" + problems);
        assertTrue(problems.toString(), problems.length() == 0);
    }

    @Test
    public void firewallAndCard() throws Exception {
        long now = System.currentTimeMillis() / 1000;
        for (String l : new String[]{"vi", "en"}) {
            lang(l);
            put("gate.txt", "state=open\nleft=1500\nmode=pin\nlinked=1\nkpm=0.16.0\nrg=v2.26.0\ntime=" + now + "\n");
            put("status.txt", "== 20/12 05:19 Root Guard: 0 nguy hiểm, 0 chú ý ==\n[OK] RootGuardK 0.16.0\n");
            put("fw.txt", "10123\tcom.example.tracker\tq\n10321\tcom.example.game\t\n");
            put("fw_state.txt", "on\n");
            new File(RuntimeEnvironment.getApplication().getFilesDir(), "webview.txt").delete();
            org.robolectric.shadows.ShadowPackageManager spm = org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication().getPackageManager());
            for (String[] p : new String[][]{{"com.example.game", "Game"}, {"com.example.chat", "Chat"}, {"com.google.android.webview", "WebView"}}) {
                android.content.pm.PackageInfo pi = new android.content.pm.PackageInfo();
                pi.packageName = p[0]; pi.versionName = "131.0.6778.135";
                pi.applicationInfo = new android.content.pm.ApplicationInfo();
                pi.applicationInfo.packageName = p[0]; pi.applicationInfo.uid = 10321 + p[0].length();
                pi.applicationInfo.nonLocalizedLabel = p[1]; pi.applicationInfo.enabled = true;
                pi.requestedPermissions = new String[]{"android.permission.INTERNET"};
                pi.requestedPermissionsFlags = new int[]{android.content.pm.PackageInfo.REQUESTED_PERMISSION_GRANTED};
                spm.installPackage(pi);
            }
            MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
            ShadowLooper.idleMainLooper();
            java.lang.reflect.Method sm = MainActivity.class.getDeclaredMethod("show", int.class);
            sm.setAccessible(true);
            sm.invoke(a, MainActivity.PAGE_SETTINGS);   // thẻ Mạng nay ở Cài đặt › Thông tin
            ShadowLooper.idleMainLooper();
            ViewGroup home = (ViewGroup) getField(a, "settingsCol");
            android.widget.ScrollView sv = (android.widget.ScrollView) home.getParent();
            View card = null;
            for (int i = 0; i < home.getChildCount(); i++) {
                View c = home.getChildAt(i);
                if (c instanceof ViewGroup && ((ViewGroup) c).getChildCount() > 0 && ((ViewGroup) c).getChildAt(0) instanceof TextView
                        && a.getString(R.string.net_title).contentEquals(((TextView) ((ViewGroup) c).getChildAt(0)).getText())) card = c;
            }
            assertTrue("thẻ Mạng", card != null);
            full(a.getWindow().getDecorView(), l + "-net-a-home");
            sv.scrollTo(0, card.getTop() - 40);
            full(a.getWindow().getDecorView(), l + "-net-b-card");
            Dialog d = NetUi.firewall(a);
            for (int i = 0; i < 50; i++) { Thread.sleep(40); ShadowLooper.idleMainLooper(); }
            ShadowLooper.idleMainLooper();
            save(d.getWindow().getDecorView(), 1080, 2340, true, l + "-net-c-firewall");
            d.dismiss();
            // cổng đóng: chỉ xem
            put("gate.txt", "state=closed\nleft=0\nmode=pin\ntime=" + now + "\n");
            d = NetUi.firewall(a);
            for (int i = 0; i < 50; i++) { Thread.sleep(40); ShadowLooper.idleMainLooper(); }
            save(d.getWindow().getDecorView(), 1080, 2340, true, l + "-net-d-firewall-closed");
            d.dismiss();
        }
        System.out.println("UI-LINT net:\n" + problems);
        assertTrue(problems.toString(), problems.length() == 0);
    }

    private static Object getField(Object o, String n) throws Exception {
        java.lang.reflect.Field f = o.getClass().getDeclaredField(n);
        f.setAccessible(true);
        return f.get(o);
    }
}
