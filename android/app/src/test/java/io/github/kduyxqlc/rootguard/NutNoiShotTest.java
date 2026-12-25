package io.github.kduyxqlc.rootguard;

import android.graphics.*;
import android.view.*;
import java.io.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowLooper;

/** Ảnh nút nổi (ui-shots/nut): dọc phải/trái, ngang, chữ 1.3, tiếng Anh, ít mục, và phim một mạch f000… */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w393dp-h851dp-port-night-440dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class NutNoiShotTest {
    static final int[] TEN = {R.string.n_term, R.string.n_files, R.string.n_log, R.string.n_apps, R.string.n_fw, R.string.n_sys, R.string.n_jank, R.string.n_app, R.string.n_apk, R.string.n_fix, R.string.n_pkg, R.string.n_scan};
    static final int[] HINH = {R.drawable.ic_n_term, R.drawable.ic_n_tep, R.drawable.ic_n_log, R.drawable.ic_n_app, R.drawable.ic_n_lua, R.drawable.ic_n_may, R.drawable.ic_n_giat, R.drawable.ic_n_kiem, R.drawable.ic_n_apk, R.drawable.ic_n_sua, R.drawable.ic_n_goi, R.drawable.ic_n_quet};

    private View root;
    private NutNoi n;
    private File dir;
    private int W, H;

    private void dung(int soMuc, String tieng) throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences(Lang.PREFS, 0).edit().putString(Lang.KEY, tieng).putString(Lang.KEY_SEEN, "auto").commit();
        File rg = new File(RuntimeEnvironment.getApplication().getFilesDir(), "rg.0001.test");
        rg.mkdirs();
        try (FileWriter w = new FileWriter(new File(rg, "gate.txt"))) {
            w.write("state=open\nleft=1500\nmode=pin\nlinked=1\nkpm=0.22.0\nrg=v2.47.0\nmaint=KHOA 0\ntime=" + System.currentTimeMillis() / 1000 + "\n");
        }
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper();
        n = new NutNoi(a, muc(a, soMuc));
        n.cachDay = Ui.px(a, 72);
        ((ViewGroup) a.findViewById(android.R.id.content)).addView(n, new ViewGroup.LayoutParams(-1, -1));
        root = a.getWindow().getDecorView();
        W = a.getResources().getDisplayMetrics().widthPixels; H = a.getResources().getDisplayMetrics().heightPixels;
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        dir = new File(System.getProperty("rg.shots", "build/ui-shots"), "nut");
        dir.mkdirs();
    }
    static NutNoi.Muc[] muc(android.content.Context a, int k) {
        NutNoi.Muc[] m = new NutNoi.Muc[k];
        for (int i = 0; i < k; i++) m[i] = new NutNoi.Muc(a, TEN[i], HINH[i], () -> { });
        return m;
    }

    @Test public void doc() throws Exception {
        dung(11, "vi");
        n.dat(0, 0); luu("1", -1, 1);
        n.dat(1, 0); luu("2", -1, 1);
        n.dat(1, 27 * 4); luu("3", 150, 1);
        n.dat(1, 27 * 4.4f); luu("3b", -1, 1);
        n.trai = true; n.dat(1, 27 * 7); luu("4", -1, 1); n.trai = false;
        // phim: ấn, vuốt vòng tới mục thứ 5 rồi thả
        int f = 0;
        for (int i = 0; i < 6; i++) { n.dat(0, 0); luu(String.format("f%03d", f++), -1, 2); }
        for (int i = 1; i <= 4; i++) { n.dat(i / 4f, 0); luu(String.format("f%03d", f++), 0, 2); }
        for (int i = 0; i < 5; i++) { n.dat(1, 0); luu(String.format("f%03d", f++), 95, 2); }
        for (int i = 0; i <= 34; i++) { float e = i / 34f; e = e * e * (3 - 2 * e); n.dat(1, 27 * 4 * e); luu(String.format("f%03d", f++), 95 + 27 * 4 / 1.6f * e, 2); }
        for (int i = 0; i < 12; i++) { n.dat(1, 27 * 4); luu(String.format("f%03d", f++), 95 + 27 * 4 / 1.6f, 2); }
        for (int i = 3; i >= 0; i--) { n.dat(i / 4f, 27 * 4); luu(String.format("f%03d", f++), -1, 2); }
        for (int i = 0; i < 8; i++) { n.dat(0, 0); luu(String.format("f%03d", f++), -1, 2); }
    }
    @Test public void dai() throws Exception {
        dung(12, "vi"); n.voTan = false; n.datMuc(muc(root.getContext(), 12));
        n.dat(1, 27 * 2); luu("dai-mo", -1, 1); n.dat(1, 0); luu("dai-dau", -1, 1); n.dat(1, 27 * 11); luu("dai-cuoi", -1, 1);
    }
    @Test public void itMuc() throws Exception {
        for (int k : new int[]{1, 2, 5}) { dung(k, "vi"); n.dat(1, n.hinh.dau() * n.hinh.buoc); luu("it" + k, -1, 1); }
    }
    @Test @Config(qualifiers = "w393dp-h851dp-port-night-440dpi", fontScale = 1.3f) public void chuTo() throws Exception {
        dung(11, "en"); n.dat(1, 27 * 8); luu("to-en", -1, 1);
        dung(11, "vi"); n.dat(1, 27 * 6); luu("to-vi", -1, 1);
    }
    @Test @Config(qualifiers = "w320dp-h568dp-port-night-320dpi", fontScale = 1.3f) public void nhoChuTo() throws Exception {
        dung(11, "en"); n.dat(1, 8 * n.hinh.buoc); luu("nho-to-en", -1, 1);
        dung(11, "vi"); n.trai = true; n.dat(1, 0); n.dat(1, 8 * n.hinh.buoc); luu("nho-to-vi", -1, 1);
    }
    @Test @Config(qualifiers = "w851dp-h393dp-land-night-440dpi") public void ngang() throws Exception {
        dung(11, "en"); n.dat(1, 27 * 5); luu("ngang", -1, 1);
        n.trai = true; n.dat(1, 27 * 5); luu("ngang-trai", -1, 1);
    }
    @Test @Config(qualifiers = "w640dp-h320dp-land-night-320dpi") public void ngangThap() throws Exception {
        dung(11, "vi"); n.cx(); n.dat(1, 6 * n.hinh.buoc); luu("ngang-thap", -1, 1);
    }

    /** ngon >= 0: vẽ chấm giả ngón tay ở góc đó (0 = trên nút) */
    private void luu(String ten, float ngon, int chia) throws Exception {
        Bitmap b = Bitmap.createBitmap(W / chia, H / chia, Bitmap.Config.ARGB_8888);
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
