package io.github.kduyxqlc.rootguard;

import android.graphics.*;
import android.view.*;
import java.io.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowLooper;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w393dp-h851dp-port-night-440dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class NutNoiShotTest {
    @Test public void anh() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences(Lang.PREFS, 0).edit().putString(Lang.KEY, "vi").putString(Lang.KEY_SEEN, "auto").commit();
        File rg = new File(RuntimeEnvironment.getApplication().getFilesDir(), "rg.0001.test");
        rg.mkdirs();
        try (FileWriter w = new FileWriter(new File(rg, "gate.txt"))) {
            w.write("state=open\nleft=1500\nmode=pin\nlinked=1\nkpm=0.22.0\nrg=v2.47.0\nmaint=KHOA 0\ntime=" + System.currentTimeMillis() / 1000 + "\n");
        }
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper();
        Runnable r = () -> { };
        int[] t = {R.string.n_term, R.string.n_files, R.string.n_log, R.string.n_apps, R.string.n_fw, R.string.n_scan, R.string.n_sys, R.string.n_jank, R.string.n_app, R.string.n_apk, R.string.n_fix, R.string.n_pkg};
        int[] h = {R.drawable.ic_nav_term, R.drawable.ic_nav_files, R.drawable.ic_nav_log, R.drawable.ic_n_app, R.drawable.ic_n_lua, R.drawable.ic_n_quet, R.drawable.ic_n_may, R.drawable.ic_n_giat, R.drawable.ic_n_kiem, R.drawable.ic_n_apk, R.drawable.ic_n_sua, R.drawable.ic_n_goi};
        NutNoi.Muc[] m = new NutNoi.Muc[t.length];
        for (int i = 0; i < m.length; i++) m[i] = new NutNoi.Muc(a, t[i], h[i], r);
        NutNoi n = new NutNoi(a, m);
        n.cachDay = Ui.px(a, 72);
        ((ViewGroup) a.findViewById(android.R.id.content)).addView(n, new ViewGroup.LayoutParams(-1, -1));
        View root = a.getWindow().getDecorView();
        root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 1080, 2340);
        File dir = new File(System.getProperty("rg.shots", "build/ui-shots"), "nut");
        dir.mkdirs();
        n.dat(0, 0); luu(root, n, dir, "1", -1, 1);
        n.dat(1, 0); luu(root, n, dir, "2", -1, 1);
        n.dat(1, 27 * 4); luu(root, n, dir, "3", 150, 1);
        n.trai = true; n.dat(1, 27 * 7); luu(root, n, dir, "4", -1, 1); n.trai = false;
        // phim: ấn, vuốt vòng tới mục thứ 5 rồi thả
        int f = 0;
        for (int i = 0; i < 6; i++) { n.dat(0, 0); luu(root, n, dir, String.format("f%03d", f++), -1, 2); }
        for (int i = 1; i <= 4; i++) { n.dat(i / 4f, 0); luu(root, n, dir, String.format("f%03d", f++), 0, 2); }
        for (int i = 0; i < 5; i++) { n.dat(1, 0); luu(root, n, dir, String.format("f%03d", f++), 95, 2); }
        for (int i = 0; i <= 34; i++) { float e = i / 34f; e = e * e * (3 - 2 * e); n.dat(1, 27 * 4 * e); luu(root, n, dir, String.format("f%03d", f++), 95 + 27 * 4 / 1.6f * e, 2); }
        for (int i = 0; i < 12; i++) { n.dat(1, 27 * 4); luu(root, n, dir, String.format("f%03d", f++), 95 + 27 * 4 / 1.6f, 2); }
        for (int i = 3; i >= 0; i--) { n.dat(i / 4f, 27 * 4); luu(root, n, dir, String.format("f%03d", f++), -1, 2); }
        for (int i = 0; i < 8; i++) { n.dat(0, 0); luu(root, n, dir, String.format("f%03d", f++), -1, 2); }
    }

    /** ngon >= 0: vẽ chấm giả ngón tay ở góc đó (0 = trên nút) */
    private void luu(View root, NutNoi n, File dir, String ten, float ngon, int chia) throws Exception {
        Bitmap b = Bitmap.createBitmap(1080 / chia, 2340 / chia, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(1f / chia, 1f / chia);
        root.draw(c);
        if (ngon >= 0) {
            float d = root.getResources().getDisplayMetrics().density, R = ngon == 0 ? 0 : 100 * d;
            int[] o = new int[2];
            n.getLocationInWindow(o);
            float x = o[0] + n.cx() + (float) Math.cos(Math.toRadians(ngon)) * R, y = o[1] + n.cy() - (float) Math.sin(Math.toRadians(ngon)) * R;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0x66FFFFFF); c.drawCircle(x, y, 24 * d, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2 * d); p.setColor(0xDDFFFFFF); c.drawCircle(x, y, 24 * d, p);
        }
        try (FileOutputStream s = new FileOutputStream(new File(dir, ten + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, s); }
    }
}
