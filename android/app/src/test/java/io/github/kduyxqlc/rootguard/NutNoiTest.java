package io.github.kduyxqlc.rootguard;

import static org.junit.Assert.*;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;

/** Cử chỉ của nút nổi, bằng chuỗi MotionEvent thật đi từ gốc cửa sổ xuống; bên dưới nút là một trang đếm số lần bị bấm lọt. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {30, 35}, qualifiers = "w393dp-h851dp-port-night-440dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class NutNoiTest {
    private Activity a;
    private FrameLayout goc;
    private NutNoi n;
    private float d;
    private long t;
    private int lot;                         // số lần cú chạm lọt xuống trang bên dưới
    private final List<String> chay = new ArrayList<>();
    private final List<Boolean> moLucChay = new ArrayList<>();

    private NutNoi.Muc[] muc(int k) {
        NutNoi.Muc[] m = NutNoiShotTest.muc(a, k);
        for (int i = 0; i < k; i++) {
            int j = i;
            m[i] = new NutNoi.Muc(a, NutNoiShotTest.TEN[i], NutNoiShotTest.HINH[i], () -> { chay.add("" + j); moLucChay.add(n.dangMo()); });
        }
        return m;
    }
    private void dung(int k) {
        ShadowChoreographer.setPaused(false);
        a = Robolectric.buildActivity(Activity.class).setup().get();
        d = a.getResources().getDisplayMetrics().density;
        chay.clear(); moLucChay.clear(); lot = 0;
        goc = new FrameLayout(a);
        View nen = new View(a);
        nen.setOnTouchListener((v, e) -> { if (e.getActionMasked() == MotionEvent.ACTION_DOWN) lot++; return true; });
        goc.addView(nen, -1, -1);
        n = new NutNoi(a, muc(k));
        n.cachDay = Ui.px(a, 72);
        goc.addView(n, -1, -1);
        a.setContentView(goc);
        co(a.getResources().getDisplayMetrics().widthPixels, a.getResources().getDisplayMetrics().heightPixels);
        cho(50);
        ShadowChoreographer.setPaused(true);                      // hiệu ứng chạy theo đồng hồ, không nhảy thẳng tới cuối
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(8));
    }
    private void co(int w, int h) {
        goc.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        goc.layout(0, 0, w, h);
        cho(20);
    }
    private void cho(long ms) {
        do { long k = Math.min(8, ms); ShadowLooper.shadowMainLooper().idleFor(Duration.ofMillis(k)); ms -= k; } while (ms > 0);   // từng khung một như máy thật
        t = android.os.SystemClock.uptimeMillis();
    }

    // ---- tay giả ----
    private long t0;
    private float lx, ly;
    private void gui(int k, float x, float y) {
        if (k == MotionEvent.ACTION_DOWN) t0 = t;
        MotionEvent e = MotionEvent.obtain(t0, t, k, x, y, 0);
        e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        goc.dispatchTouchEvent(e);
        e.recycle();
        lx = x; ly = y;
    }
    private void xuong(float x, float y) { gui(MotionEvent.ACTION_DOWN, x, y); cho(8); }
    private void toi(float x, float y) { gui(MotionEvent.ACTION_MOVE, x, y); cho(8); }
    private void len() { gui(MotionEvent.ACTION_UP, lx, ly); cho(0); }
    private void cham(float x, float y) { xuong(x, y); cho(40); len(); }
    /** điểm cách tâm r dp ở góc g (đã soi gương cho tay trái) */
    private float px(float g, float r) { return n.cx() + (n.trai ? -1 : 1) * (float) Math.cos(Math.toRadians(g)) * r * d; }
    private float py(float g, float r) { return n.cy() - (float) Math.sin(Math.toRadians(g)) * r * d; }
    private void vong(float tu, float den, float r) {
        int b = Math.max(1, (int) (Math.abs(den - tu) / 3));
        for (int i = 1; i <= b; i++) toi(px(tu + (den - tu) * i / b, r), py(tu + (den - tu) * i / b, r));
    }
    private void raVanh(float g) { xuong(n.cx(), n.cy()); cho(60); for (int r = 10; r <= 100; r += 10) toi(px(g, r), py(g, r)); cho(120); toi(px(g, 100), py(g, 100)); }
    private float buocTay() { return n.hinh.buoc / 1.6f; }
    private void moNhanh() { cham(n.cx(), n.cy()); cho(300); assertTrue(n.dangMo()); }
    private void bamMuc(int i) { Rect r = new Rect(); assertTrue("muc " + i + " phai hien", n.oMuc(i, r)); cham(r.centerX(), r.centerY()); }
    private void xong() { cho(400); assertFalse(n.dangMo()); }

    // ---- chạm nhanh ----
    @Test public void chamMoRoiBamMuc() {
        dung(12);
        moNhanh();
        assertTrue(chay.isEmpty());
        bamMuc(2);
        xong();
        assertEquals(Collections.singletonList("2"), chay);
        assertEquals("chạy khi bánh xe đã bắt đầu đóng", Collections.singletonList(false), moLucChay);
        assertEquals(0, lot);
    }
    @Test public void chamHoiRungVanMo() {     // tay lệch 22dp trong lúc chạm (slop của Robolectric là 16dp): vẫn là chạm, không phải mở rồi đóng ngay
        dung(12);
        xuong(n.cx(), n.cy()); toi(n.cx() + 22 * d, n.cy() - 3 * d); len(); cho(300);
        assertTrue(n.dangMo());
        assertTrue(chay.isEmpty());
    }
    @Test public void bamVaoTen() {
        dung(12);
        moNhanh();
        RectF r = new RectF();
        assertTrue(n.oTen(11, r));
        cham(r.left + 4 * d, r.centerY()); xong();
        assertEquals(Collections.singletonList("11"), chay);
    }
    @Test public void bamDupChiChayMotLanVaKhongLot() {
        dung(12);
        moNhanh();
        Rect r = new Rect();
        n.oMuc(0, r);
        xuong(r.centerX(), r.centerY()); len();
        xuong(r.centerX(), r.centerY()); len();
        xong();
        assertEquals(Collections.singletonList("0"), chay);
        assertEquals(0, lot);
    }
    @Test public void nenToiChiDong() {
        dung(12);
        moNhanh();
        cham(40 * d, 100 * d); xong();
        assertTrue(chay.isEmpty());
        assertEquals(0, lot);
        cham(40 * d, 100 * d);
        assertEquals("đóng rồi thì trang bên dưới nhận chạm", 1, lot);
    }
    @Test public void nutDongLai() {
        dung(12);
        moNhanh();
        cham(n.cx(), n.cy()); xong();
        moNhanh();
        xuong(n.cx() - 8 * d, n.cy()); toi(n.cx() + 8 * d, n.cy()); len(); xong();   // ấn nút X mà tay hơi trượt
        assertTrue(chay.isEmpty());
    }
    @Test public void bamHutTrongVanhKhongDong() {
        dung(12);
        moNhanh();
        cham(px(170, 70), py(170, 70)); cho(300);
        assertTrue(n.dangMo());
        assertTrue(chay.isEmpty());
    }

    // ---- một mạch ----
    @Test public void vuotVongChonDungMuc() {
        for (int k : new int[]{1, 2, 3, 4, 6, 9}) for (float dau : new float[]{95, 120, 170}) {
            dung(12);
            raVanh(dau);
            vong(dau, dau + buocTay() * k, 100);                  // có đi qua 180 độ
            cho(100); toi(lx, ly); len(); xong();
            assertEquals("k=" + k + " từ " + dau, Collections.singletonList("" + k), chay);
        }
    }
    @Test public void vuotChieuNguoc() {
        for (int k : new int[]{1, 2, 5}) {
            dung(12);
            raVanh(185);
            vong(185, 185 - buocTay() * k, 90);
            cho(100); len(); xong();
            assertEquals(Collections.singletonList("" + (12 - k)), chay);
        }
    }
    @Test public void tayTraiSoiGuong() {
        dung(12);
        n.trai = true; n.invalidate(); cho(20);
        assertTrue(n.cx() < 100 * d);
        raVanh(100);
        vong(100, 100 + buocTay() * 3, 100);
        cho(100); len(); xong();
        assertEquals(Collections.singletonList("3"), chay);
        moNhanh(); bamMuc(1); xong();
        assertEquals(Arrays.asList("3", "1"), chay);
    }
    @Test public void thaKhiChuaMoXong() {     // vuốt nhanh có xoay: chạy mục đã xoay tới; hất ra rồi thả ngay: để mở
        dung(12);
        gui(MotionEvent.ACTION_DOWN, n.cx(), n.cy()); cho(5);
        gui(MotionEvent.ACTION_MOVE, px(95, 100), py(95, 100)); cho(5);
        gui(MotionEvent.ACTION_MOVE, px(95 + buocTay() * 2, 100), py(95 + buocTay() * 2, 100)); cho(5);
        gui(MotionEvent.ACTION_UP, lx, ly); xong();
        assertEquals(Collections.singletonList("2"), chay);
        gui(MotionEvent.ACTION_DOWN, n.cx(), n.cy()); cho(10);
        gui(MotionEvent.ACTION_MOVE, px(120, 80), py(120, 80)); cho(10);
        gui(MotionEvent.ACTION_UP, lx, ly); cho(300);
        assertTrue(n.dangMo());
        assertEquals(1, chay.size());
    }
    @Test public void keoVeNutLaHuy() {
        dung(12);
        raVanh(120);
        vong(120, 160, 100);
        for (int r = 90; r >= 0; r -= 10) toi(px(160, r), py(160, r));
        len(); xong();
        assertTrue(chay.isEmpty());
        // về nút rồi lại ra: vẫn chọn tiếp được, góc không nhảy
        raVanh(100); vong(100, 100 + buocTay(), 100);
        for (int r = 90; r >= 0; r -= 10) toi(px(100 + buocTay(), r), py(100 + buocTay(), r));
        for (int r = 10; r <= 100; r += 10) toi(px(200, r), py(200, r));
        cho(100); len(); xong();
        assertEquals(Collections.singletonList("1"), chay);
    }
    @Test public void luotQuaTamKhongNhayGoc() {
        dung(12);
        raVanh(100);
        toi(px(280, 100), py(280, 100));                          // một nhịp báo chạm vọt qua tâm
        cho(100); len(); xong();
        assertEquals(Collections.singletonList("0"), chay);
    }
    @Test public void huyCuChiKhongChay() {
        dung(12);
        raVanh(100); vong(100, 160, 100);
        gui(MotionEvent.ACTION_CANCEL, lx, ly); xong();
        assertTrue(chay.isEmpty());
        moNhanh();
        xuong(px(170, 140), py(170, 140)); vong(170, 185, 140);
        gui(MotionEvent.ACTION_CANCEL, lx, ly); cho(300);
        assertTrue("đang mở sẵn thì cứ mở", n.dangMo());
        assertEquals("nằm đúng ô chọn", 0, n.hinh.lech(n.chon(), xoay()), 0.01f);
    }
    @Test public void rungLucNhacTay() {
        dung(12);
        raVanh(100);
        vong(100, 100 + buocTay() * 2.45f, 100);                  // sát ranh giới 2 | 3
        cho(300); toi(lx, ly);
        assertEquals(2, n.chon());
        cho(200);
        float g = 100 + buocTay() * 2.75f;
        toi(px(g, 102), py(g, 102)); cho(6);                      // nhấc tay: điểm chạm trượt 5 độ
        gui(MotionEvent.ACTION_UP, px(g + 3, 104), py(g + 3, 104)); xong();
        assertEquals(Collections.singletonList("2"), chay);
    }
    @Test public void dungOGiuaKhongNhapNhay() {
        dung(12);
        raVanh(100);
        vong(100, 100 + buocTay() * 0.5f, 100);
        int doi = 0, cu = n.chon();
        for (int i = 0; i < 40; i++) {
            float g = 100 + buocTay() * 0.5f + (i % 2 == 0 ? 0.8f : -0.8f);
            toi(px(g, 100), py(g, 100));
            if (n.chon() != cu) { doi++; cu = n.chon(); }
        }
        assertTrue("đổi qua lại " + doi + " lần", doi <= 1);
    }

    // ---- nhiều ngón ----
    private void hai(int k, float x1, float y1, float x2, float y2) {
        MotionEvent.PointerProperties[] pp = {new MotionEvent.PointerProperties(), new MotionEvent.PointerProperties()};
        pp[0].id = 0; pp[1].id = 1;
        MotionEvent.PointerCoords[] pc = {new MotionEvent.PointerCoords(), new MotionEvent.PointerCoords()};
        pc[0].x = x1; pc[0].y = y1; pc[1].x = x2; pc[1].y = y2;
        MotionEvent e = MotionEvent.obtain(t0, t, k, 2, pp, pc, 0, 0, 1, 1, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        goc.dispatchTouchEvent(e);
        e.recycle();
        cho(8);
    }
    private void mot(int k, int id, float x, float y) {
        MotionEvent.PointerProperties[] pp = {new MotionEvent.PointerProperties()};
        pp[0].id = id;
        MotionEvent.PointerCoords[] pc = {new MotionEvent.PointerCoords()};
        pc[0].x = x; pc[0].y = y;
        MotionEvent e = MotionEvent.obtain(t0, t, k, 1, pp, pc, 0, 0, 1, 1, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        goc.dispatchTouchEvent(e);
        e.recycle();
        cho(8);
    }
    @Test public void ngonThuHaiKhongTinh() {
        dung(12);
        raVanh(100);
        vong(100, 100 + buocTay() * 2, 100);
        cho(100);
        float x = lx, y = ly, x2 = 60 * d, y2 = 300 * d;
        hai(MotionEvent.ACTION_POINTER_DOWN | 1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT, x, y, x2, y2);
        for (int i = 0; i < 10; i++) hai(MotionEvent.ACTION_MOVE, x, y, x2 + i * 20 * d, y2 + i * 20 * d);
        assertEquals(2, n.chon());
        cho(100);
        hai(MotionEvent.ACTION_POINTER_UP, x, y, x2, y2);         // ngón đầu nhấc: đó là lúc chọn
        mot(MotionEvent.ACTION_MOVE, 1, x2, y2);
        mot(MotionEvent.ACTION_UP, 1, x2, y2);
        xong();
        assertEquals(Collections.singletonList("2"), chay);
        assertEquals(0, lot);
        moNhanh(); bamMuc(0); xong();                             // cử chỉ sau không bị ảnh hưởng
        assertEquals(Arrays.asList("2", "0"), chay);
    }

    // ---- đóng thì trong suốt với chạm ----
    @Test public void dongThiChiNutNhanCham() {
        dung(12);
        for (float[] q : new float[][]{{20, 20}, {200, 400}, {393 - 48 - 40, 851 - 120}, {393 - 48, 851 - 120 - 40}, {390, 845}}) {
            int c = lot;
            cham(q[0] * d, q[1] * d);
            assertEquals(c + 1, lot);
            assertFalse(n.dangMo());
        }
        n.an(true);
        int c = lot;
        cham(n.cx(), n.cy());
        assertEquals("ẩn thì nút không nhận chạm", c + 1, lot);
        n.an(false);
        moNhanh();
        n.an(true); n.an(false);
        assertFalse(n.dangMo());
        assertTrue(Looper.getMainLooper().getQueue().isIdle() || chay.isEmpty());
    }

    // ---- ít mục ----
    @Test public void moiSoMuc() {
        for (int k = 1; k <= 12; k++) {
            dung(k);
            VongNut h = n.hinh;
            moNhanh();
            assertEquals("mở ra là nằm đúng ô chọn", 0, h.lech(n.chon(), xoay()), 0.01f);
            // xoay hết một vòng: không mục nào biến mất hay hiện ra giữa chừng, không hai mục một chỗ
            float[] cu = new float[k];
            Arrays.fill(cu, -1);
            for (float q = h.vong ? -400 : 0; q <= (h.vong ? 400 : (k - 1) * h.buoc); q += 0.5f) for (int i = 0; i < k; i++) {
                h.dat(i, q, 1);
                if (cu[i] >= 0) assertTrue("mục " + i + "/" + k + " chớp ở " + q, Math.abs(h.ro - cu[i]) < 0.06f);
                cu[i] = h.ro;
                for (int j = 0; j < i; j++) assertTrue(k == 1 || Math.abs(h.lech(i, q) - h.lech(j, q)) > h.buoc - 0.1f);
            }
            for (int i = 0; i < k; i++) if (!h.vong) assertTrue("ít mục thì thấy hết: " + i + "/" + k, n.oMuc(i, new Rect()));
            bamMuc(h.dau()); xong();
            assertEquals(Collections.singletonList("" + h.dau()), chay);
        }
        dung(0);                                                  // chưa có mục nào: không làm gì, không lỗi
        cham(n.cx(), n.cy()); cho(100);
        assertFalse(n.dangMo());
    }
    /** mặc định của app: có đầu, có cuối, mở ra lần nào cũng thấy cùng một chỗ */
    @Test public void daiDaiCoHaiDau() {
        dung(12);
        n.voTan = false; n.datMuc(muc(12)); cho(50);
        VongNut h = n.hinh;
        moNhanh();
        assertTrue(h.dai() && !h.vong);
        assertEquals(2, n.chon());
        assertTrue("mục số 1 thấy trọn ngay lúc mở", n.oMuc(0, new Rect()) && n.oTen(0, new RectF()));
        assertFalse(n.oMuc(11, new Rect()));
        for (int i = 0; i < 5; i++) n.buoc(-1);
        assertEquals("tới mục đầu là dừng", 0, n.chon());
        assertFalse(n.buoc(-1));
        for (int i = 0; i < 20; i++) n.buoc(1);
        assertEquals("tới mục cuối là dừng", 11, n.chon());
        assertFalse(n.buoc(1));
        n.dong(); cho(300);
        moNhanh();
        assertEquals("mở lại: về đúng chỗ cũ", 2, n.chon());
        // từng mục đứng ở ô chọn thì thấy cả hình lẫn tên, bấm trúng
        for (int i = 0; i < 12; i++) { n.dat(1, i * h.buoc); assertTrue("" + i, n.oMuc(i, new Rect()) && n.oTen(i, new RectF())); }
        n.dat(0, 0);
        raVanh(100); vong(100, 100 + 700, 100); cho(100); len(); xong();
        assertEquals("vuốt quá tay: dừng ở mục cuối, không vòng lại", Collections.singletonList("11"), chay);
    }
    @Test public void daiItMucCoHaiDau() {
        dung(5);
        raVanh(100);
        vong(100, 100 + 200, 100);                                // kéo quá đầu dải
        cho(100); len(); xong();
        assertEquals(Collections.singletonList("4"), chay);
    }
    @Test public void datMucMoi() {
        dung(12);
        moNhanh();
        n.datMuc(muc(3));
        assertFalse(n.dangMo());
        cho(50); moNhanh(); bamMuc(2); xong();
        assertEquals(Collections.singletonList("2"), chay);
    }

    // ---- mở sẵn: kéo, hất ----
    private float xoay() { return org.robolectric.util.ReflectionHelpers.<Float>getField(n, "xoay"); }
    @Test public void keoRoiHat() {
        dung(12);
        moNhanh();
        xuong(px(150, 140), py(150, 140));
        vong(150, 150 + 27 * 2, 140);
        cho(200); toi(lx, ly); len(); cho(400);
        assertTrue(n.dangMo());
        assertTrue(chay.isEmpty());
        assertEquals("kéo theo tay một-một", 2, n.chon());
        assertEquals(0, n.hinh.lech(2, xoay()), 0.01f);
        // hất: trôi thêm rồi dừng đúng giữa một mục
        float q = xoay();
        xuong(px(150, 140), py(150, 140));
        for (int i = 1; i <= 8; i++) toi(px(150 + i * 5, 140), py(150 + i * 5, 140));
        len();
        cho(900);
        assertTrue("phải trôi xa hơn quãng tay kéo", xoay() - q > 40 + 27);
        assertEquals(0, n.hinh.lech(n.chon(), xoay()), 0.01f);
        assertTrue(n.dangMo());
    }
    @Test public void chamChanBanhXeDangTroi() {
        dung(12);
        moNhanh();
        xuong(px(150, 140), py(150, 140));
        for (int i = 1; i <= 8; i++) toi(px(150 + i * 5, 140), py(150 + i * 5, 140));
        len(); cho(30);
        cham(px(135, 148), py(135, 148)); cho(400);
        assertTrue("chạm để dừng, không phải bấm mục", chay.isEmpty());
        assertTrue(n.dangMo());
    }

    // ---- đổi cỡ, ngang, chữ to ----
    @Test public void doiCoGiuaChung() {
        dung(12);
        raVanh(100); vong(100, 140, 100);
        co((int) (851 * d), (int) (393 * d));
        assertFalse(n.dangMo());
        toi(300, 300); len(); cho(200);
        assertTrue(chay.isEmpty());
        moNhanh();
        co((int) (393 * d), (int) (851 * d));
        assertTrue("mở sẵn thì vẫn mở sau khi xoay máy", n.dangMo());
        bamMuc(0); xong();
        assertEquals(Collections.singletonList("0"), chay);
    }
    @Test public void cuaSoQuaNhoDungDanhSach() {
        dung(12);
        co((int) (393 * d), (int) (230 * d));
        cham(n.cx(), n.cy()); cho(100);
        assertFalse(n.dangMo());
        assertNotNull(n.bang());
        assertTrue(n.bang().isShowing());
        Button b = nut(n.bang().getWindow().getDecorView(), "Files", "Tệp");
        b.performClick(); b.performClick(); cho(50);
        assertEquals(Collections.singletonList("1"), chay);
        assertNull(n.bang());
    }
    private Button nut(View v, String... s) {
        if (v instanceof Button && Arrays.asList(s).contains(((Button) v).getText().toString())) return (Button) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { Button b = nut(((ViewGroup) v).getChildAt(i), s); if (b != null) return b; }
        return null;
    }
    @Test @Config(qualifiers = "w851dp-h393dp-land-440dpi") public void ngangVanDung() {
        dung(12);
        raVanh(100); vong(100, 100 + buocTay() * 2, 100);
        cho(100); len(); xong();
        assertEquals(Collections.singletonList("2"), chay);
    }

    private void boCuc(String ten, int it) {
        for (boolean trai : new boolean[]{false, true}) {
            dung(12);
            n.trai = trai; n.invalidate(); cho(20);
            assertFalse(ten, n.hinh.hep);
            moNhanh();
            List<RectF> o = new ArrayList<>();
            int w = n.getWidth(), h = n.getHeight();
            for (int b = 0; b < 12 * 9; b++) {
                n.dat(1, b * n.hinh.buoc / 9);
                o.clear();
                int thay = 0;
                boolean chon = false;
                for (int i = 0; i < 12; i++) {
                    if (n.oMuc(i, new Rect())) thay++;
                    RectF r = new RectF();
                    if (!n.oTen(i, r)) continue;
                    if (i == n.chon()) chon = true;
                    assertTrue(ten + " tên " + i + " ra ngoài " + r, r.left >= 13 * d && r.right <= w - 13 * d && r.top >= 0 && r.bottom <= h);
                    for (RectF x : o) assertFalse(ten + " trai=" + trai + " tên đè nhau ở " + b + ": " + r + " " + x, RectF.intersects(r, x));
                    o.add(r);
                }
                assertTrue(ten, chon);
                if (b % 9 == 0) assertTrue(ten + " chỉ thấy " + thay, thay >= it);
            }
        }
    }
    @Test @Config(qualifiers = "vi-w393dp-h851dp-port-440dpi") public void boCucDoc() { boCuc("dọc", 5); }
    @Test @Config(qualifiers = "en-w393dp-h851dp-port-440dpi", fontScale = 1.3f) public void boCucChuTo() { boCuc("chữ 1.3 en", 5); }
    @Test @Config(qualifiers = "vi-w393dp-h851dp-port-440dpi", fontScale = 1.3f) public void boCucChuToVi() { boCuc("chữ 1.3 vi", 5); }
    @Test @Config(qualifiers = "en-w320dp-h480dp-port-xhdpi", fontScale = 1.3f) public void boCucMayNho() { boCuc("320x480", 4); }
    @Test @Config(qualifiers = "vi-w851dp-h393dp-land-440dpi") public void boCucNgang() { boCuc("ngang", 5); }
    @Test @Config(qualifiers = "en-w640dp-h320dp-land-xhdpi", fontScale = 1.3f) public void boCucNgangThap() { boCuc("ngang 320", 4); }

    // ---- bàn phím, Quay lại ----
    private void phim(int k) {
        n.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, k, 0)); cho(5);
        n.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, k, 0)); cho(200);
    }
    @Test public void banPhim() {
        dung(12);
        a.getWindow().setLocalFocus(true, false);
        n.requestFocus();
        phim(KeyEvent.KEYCODE_ENTER);
        assertTrue(n.dangMo());
        assertTrue("phím mở không được chạy luôn mục", chay.isEmpty());
        phim(KeyEvent.KEYCODE_DPAD_UP); phim(KeyEvent.KEYCODE_DPAD_RIGHT); phim(KeyEvent.KEYCODE_TAB); phim(KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals(2, n.chon());
        phim(KeyEvent.KEYCODE_ENTER); xong();
        assertEquals(Collections.singletonList("2"), chay);
        n.moRa(); cho(200);
        phim(KeyEvent.KEYCODE_ESCAPE); xong();
        assertFalse(n.back());
        n.moRa(); cho(200);
        assertTrue(n.back()); xong();
        assertEquals(1, chay.size());
        n.moRa(); cho(200);
        for (int i = 0; i < 3; i++) phim(KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals("đi ngược qua đầu vòng", 9, n.chon());
        assertTrue("phím chữ không lọt xuống dưới", n.phim(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A)));
        assertFalse("âm lượng vẫn của máy", n.phim(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)));
    }

    // ---- trợ năng ----
    @Test public void nutTroNang() {
        dung(12);
        AccessibilityNodeProvider p = n.getAccessibilityNodeProvider();
        AccessibilityNodeInfo g = p.createAccessibilityNodeInfo(View.NO_ID);
        assertEquals(0, g.getChildCount());
        assertTrue(g.isClickable());
        assertTrue(g.getContentDescription().length() > 3);
        Rect r = new Rect();
        g.getBoundsInScreen(r);
        assertEquals(n.cx(), r.centerX(), 2);
        assertTrue("chỉ to bằng nút", r.width() < 80 * d);
        p.performAction(View.NO_ID, AccessibilityNodeInfo.ACTION_CLICK, null); cho(300);
        assertTrue(n.dangMo());

        g = p.createAccessibilityNodeInfo(View.NO_ID);
        assertEquals(13, g.getChildCount());
        int hien = 0;
        for (int i = 0; i < 12; i++) {
            AccessibilityNodeInfo x = p.createAccessibilityNodeInfo(i);
            assertEquals(a.getString(NutNoiShotTest.TEN[i]), x.getText().toString());
            assertTrue(x.isClickable());
            x.getBoundsInScreen(r);
            if (x.isVisibleToUser()) { hien++; assertEquals("bấm giữa ô là trúng", i, n.trung(r.centerX(), r.centerY())); }
        }
        assertTrue(hien >= 5);
        AccessibilityNodeInfo x = p.createAccessibilityNodeInfo(3);
        x.getBoundsInScreen(r);
        p.performAction(6, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null); cho(300);
        assertEquals("đọc tới mục khuất thì bánh xe xoay tới", 6, n.chon());
        assertTrue(p.createAccessibilityNodeInfo(6).isVisibleToUser());
        assertFalse(p.createAccessibilityNodeInfo(0).isVisibleToUser());
        p.performAction(0, AccessibilityNodeInfo.ACTION_CLICK, null); xong();   // mục khuất vẫn bấm được
        assertEquals(Collections.singletonList("0"), chay);
        assertNull(p.createAccessibilityNodeInfo(0));
        n.moRa(); cho(200);
        p.performAction(NutNoiTro.DONG, AccessibilityNodeInfo.ACTION_CLICK, null); xong();
        assertEquals(1, chay.size());
    }
    @Test public void trinhDocManHinhDungDanhSach() {
        dung(12);
        AccessibilityManager am = (AccessibilityManager) a.getSystemService(Context.ACCESSIBILITY_SERVICE);
        Shadows.shadowOf(am).setEnabled(true);
        Shadows.shadowOf(am).setTouchExplorationEnabled(true);
        cham(n.cx(), n.cy()); cho(100);
        assertFalse(n.dangMo());
        assertTrue(n.bang().isShowing());
        // rê tay ở chỗ khác lúc đóng: không nhận, trang bên dưới được đọc
        n.bang().dismiss(); cho(50);
        MotionEvent e = MotionEvent.obtain(t, t, MotionEvent.ACTION_HOVER_ENTER, 100, 100, 0);
        assertFalse(n.dispatchHoverEvent(e));
        e.setLocation(n.cx(), n.cy());
        assertTrue(n.dispatchHoverEvent(e));
    }

    // ---- vùng cử chỉ, chi phí vẽ ----
    @Test public void vungCuChi() {
        dung(12);
        Rect r = n.getSystemGestureExclusionRects().get(0);
        assertTrue(r.width() < 80 * d && r.height() < 80 * d);
        moNhanh();
        r = n.getSystemGestureExclusionRects().get(0);
        assertTrue(r.height() <= 200 * d + 1 && r.height() > 150 * d);
        n.dong(); xong();
        assertTrue(n.getSystemGestureExclusionRects().get(0).height() < 80 * d);
    }
    @Test public void thanhHeThong() {
        dung(12);
        n.cachDay = 0;
        float y = n.cy();
        WindowInsets w = new WindowInsets.Builder().setInsets(WindowInsets.Type.systemBars(), Insets.of(0, 70, 0, (int) (48 * d))).build();
        n.dispatchApplyWindowInsets(w);
        assertEquals("nút nằm trên thanh điều hướng", y - 48 * d, n.cy(), 2);
        n.cachDay = (int) (72 * d);                               // thanh tab đã cao hơn thanh điều hướng: không cộng dồn
        assertEquals(y - 72 * d, n.cy(), 2);
    }
    private void dangNghi() {
        for (String f : new String[]{"vaMo", "vaXoay"}) assertFalse(org.robolectric.util.ReflectionHelpers.<android.animation.ValueAnimator>getField(n, f).isStarted());
    }
    @Test public void khongConGiChayKhiDong() {
        dung(12);
        moNhanh();
        n.dong(); xong();
        dangNghi();
        moNhanh();
        goc.removeView(n);                                        // app chủ gỡ nút khi đang mở
        cho(300);
        assertFalse(n.dangMo());
        dangNghi();
    }
    @Test public void thoiGianVe() {
        dung(12);
        n.dat(1, 0);
        Picture p = new Picture();
        long tong = 0; int lan = 4000;
        for (int i = 0; i < lan + 1000; i++) {
            n.dat(1, i * 0.7f);
            Canvas c = p.beginRecording(n.getWidth(), n.getHeight());
            long b = System.nanoTime();
            n.onDraw(c);
            if (i >= 1000) tong += System.nanoTime() - b;
            p.endRecording();
        }
        System.out.println("NutNoi.onDraw: " + tong / lan / 1000 + " us/khung (JVM, chỉ ghi lệnh vẽ)");
        assertTrue(tong / lan < 3_000_000);
    }
}
