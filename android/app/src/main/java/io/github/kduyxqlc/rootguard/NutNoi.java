package io.github.kduyxqlc.rootguard;

import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeProvider;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.util.Collections;
import java.util.List;

/**
 * Nút nổi trong app. Giữ rồi vuốt vòng quanh nút: bánh xe chức năng xoay theo tay, mục nằm ở ô chọn (chếch trên trái) là mục đang chọn, thả ra để mở.
 * Chạm nhanh: bánh xe đứng yên để bấm thẳng vào từng mục, hoặc kéo/hất cho xoay. Kéo về nút rồi thả = huỷ. Đóng thì chỉ nhận chạm đúng trên nút, không vẽ lại, không chạy gì.
 * Phủ kín màn hình của app (MATCH_PARENT, nằm trên cùng). Vị trí tính ở {@link VongNut}, trợ năng ở {@link NutNoiTro}.
 * App chủ: gọi {@link #back} trong nút Quay lại, {@link #phim} trong dispatchKeyEvent, {@link #an} khi bàn phím hiện.
 */
final class NutNoi extends View {
    static final class Muc {
        final String ten; final Drawable hinh; final Runnable lam;
        String ngan = "";                                       // tên rút gọn khi màn hình quá hẹp
        float rong, rongDam, rongNgan, rongNganDam;              // bề rộng ở cỡ chữ 1px
        Bitmap nho, to;                                          // hình vẽ sẵn: hình vector đổi cỡ từng khung hình thì phải dựng lại mỗi lần
        Muc(Context c, int ten, int hinh, Runnable lam) { this.ten = c.getString(ten); this.hinh = c.getDrawable(hinh).mutate(); this.lam = lam; }
    }

    private static final float NHANH = 1.6f;                     // một mạch: bánh xe xoay nhanh hơn tay
    private static final float NUT = 34, HUY = 38, RA = 46;      // dp: vùng nhận chạm của nút; về trong HUY là huỷ, ra khỏi RA là chọn (chênh nhau để không nhấp nháy)
    private static final long VUNG = 60, HAT = 180;              // ms cuối trước khi nhấc tay không tính; hất nhanh hơn mức này là chưa kịp nhìn
    private static final int NHO = 22, TO = 30;                  // dp: cỡ hình

    boolean trai;            // nút ở góc trái (thuận tay trái)
    boolean voTan = true;    // xoay vòng không điểm dừng; false = có đầu, có cuối, đánh số thứ tự
    int cachDay;             // khoảng chừa dưới đáy (thanh điều hướng)
    Runnable khiDoi;         // báo cho app chủ mỗi khi bánh xe mở hoặc đóng

    private Muc[] muc;
    final VongNut hinh = new VongNut();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), anh = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint chu = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF o = new RectF();
    private final Rect chep = new Rect();
    private final float d;
    private final int slop;
    private final AccessibilityManager am;
    private final NutNoiTro tro = new NutNoiTro(this);

    private float mo;        // 0 đóng … 1 mở
    private float xoay;      // độ, 0 = mục đầu ở ô chọn
    private int chon;
    private boolean dangMo;
    private Muc cho;         // mục đã chọn, chờ chạy
    private AlertDialog bang;

    // cử chỉ đang diễn ra
    private int ngon = -1;                                       // ngón đang theo; các ngón khác không tính
    private boolean boQua, motMach, roiNut, keo, huy, bat, chiBam, enter, cuoiDai;
    private float x0, y0, gx, gy, gocTruoc;
    private long t0, tRung;
    private final long[] sT = new long[64];                      // vết xoay gần đây: tính đà và bỏ cú rung lúc nhấc tay
    private final float[] sX = new float[64];
    private final int[] sC = new int[64];
    private int sN;

    private final ValueAnimator vaMo = ValueAnimator.ofFloat(0, 1), vaXoay = ValueAnimator.ofFloat(0, 1);
    private float m0, m1, q0, q1;
    private boolean theoChon;                                    // đang trôi theo đà: mục chọn đổi dần theo bánh xe

    private int leTrai, leTren, lePhai, leDuoi;
    private int kW = -1, kH, kDay, kL, kT, kR, kB, kN;
    private boolean kTrai;
    private float[] vachTo = new float[0], vachNho = new float[0];
    private List<Rect> vungDong = Collections.emptyList(), vungMo = Collections.emptyList();

    NutNoi(Context c, Muc[] m) {
        super(c);
        muc = m.clone();
        d = c.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        am = (AccessibilityManager) c.getSystemService(Context.ACCESSIBILITY_SERVICE);
        chon = muc.length > 0 ? 0 : -1;
        setContentDescription(c.getString(R.string.n_mo));
        setFocusable(true);
        setClickable(true);
        setDefaultFocusHighlightEnabled(false);                  // viền chọn của máy sẽ ôm cả màn hình; tự vẽ quanh nút
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        TimeInterpolator cham = t -> 1 - (1 - t) * (1 - t) * (1 - t);
        vaMo.setInterpolator(cham);
        vaXoay.setInterpolator(cham);
        vaMo.addUpdateListener(a -> { mo = m0 + (m1 - m0) * a.getAnimatedFraction(); invalidate(); });
        vaXoay.addUpdateListener(a -> {
            float t = a.getAnimatedFraction();
            xoay = t >= 1 ? q1 : q0 + (q1 - q0) * t;
            if (theoChon) capChon();
            if (t >= 1) baoDoi();
            invalidate();
        });
    }

    // ---- cho app chủ ----

    float cx() { chuanBi(); return hinh.cx; }
    float cy() { chuanBi(); return hinh.cy; }
    boolean dangMo() { return dangMo; }
    int chon() { return chon; }
    int soMuc() { return muc.length; }
    Muc muc(int i) { return muc[i]; }

    void datMuc(Muc[] m) {
        dongNgay();
        muc = m.clone();
        xoay = 0;
        chon = muc.length > 0 ? 0 : -1;
        kW = -1;
        chuanBi();
        invalidate();
    }

    /** đặt thẳng một trạng thái, không chạy hiệu ứng (ảnh chụp giao diện) */
    void dat(float mo, float xoay) {
        dungHet();
        chuanBi();
        this.mo = mo; this.xoay = xoay;
        if (muc.length > 0) chon = hinh.gan(xoay);
        doi(mo > 0);
        invalidate();
    }

    void moRa() {
        if (muc.length == 0 || getVisibility() != VISIBLE) return;
        chuanBi();
        if (danhSach()) { moBang(); return; }
        vaXoay.cancel();
        chon = hinh.dau();
        xoay = chon * hinh.buoc;
        doi(true);
        chay(1);
    }

    void dong() {
        vaXoay.cancel();
        thoiCuChi();
        doi(false);
        chay(0);
    }

    /** nút Quay lại: true = vừa đóng bánh xe, app chủ không làm gì thêm */
    boolean back() {
        if (!dangMo) return false;
        dong();
        return true;
    }

    /** ẩn cả nút khi bàn phím hiện */
    void an(boolean a) {
        if (a) dongNgay();
        setVisibility(a ? INVISIBLE : VISIBLE);
    }

    // ---- trạng thái ----

    private void doi(boolean m) {
        if (dangMo == m) return;
        dangMo = m;
        setContentDescription(getContext().getString(m ? R.string.n_ten : R.string.n_mo));
        if (Build.VERSION.SDK_INT >= 29) setSystemGestureExclusionRects(m ? vungMo : vungDong);
        baoDoi();
        if (khiDoi != null) khiDoi.run();
    }

    private void chay(float toi) {
        vaMo.cancel();
        if (!ValueAnimator.areAnimatorsEnabled() || !isAttachedToWindow()) { mo = toi; invalidate(); return; }
        m0 = mo; m1 = toi;
        vaMo.setDuration(toi > 0 ? 200 : 120);
        vaMo.start();
    }

    private void dungHet() {
        vaMo.cancel();
        vaXoay.cancel();
        thoiCuChi();
    }

    private void thoiCuChi() {
        if (ngon >= 0) boQua = true;                             // ngón còn đặt trên màn hình: phần còn lại của cử chỉ bỏ đi
        ngon = -1;
        keo = huy = roiNut = motMach = bat = chiBam = enter = cuoiDai = false;
    }

    private void dongNgay() {
        dungHet();
        mo = 0;
        doi(false);
        invalidate();
    }

    /** đưa bánh xe tới góc cho trước */
    private void quay(float toi, long ms, boolean theo) {
        vaXoay.cancel();
        theoChon = theo;
        if (toi == xoay || !ValueAnimator.areAnimatorsEnabled() || !isAttachedToWindow()) {
            xoay = toi;
            if (theo) capChon();
            baoDoi();
            invalidate();
            return;
        }
        q0 = xoay; q1 = toi;
        vaXoay.setDuration(ms);
        vaXoay.start();
    }

    private void khop() { quay(hinh.tron(xoay), 140, true); }

    /** đổi mục chọn đi k bước (bàn phím, con lăn, trợ năng) */
    boolean buoc(int k) {
        if (!dangMo || muc.length == 0) return false;
        int n = muc.length, i = hinh.vong ? ((chon + k) % n + n) % n : Math.max(0, Math.min(n - 1, chon + k));
        if (i == chon) return false;
        quayDen(i);
        return true;
    }

    void quayDen(int i) {
        if (!dangMo || ngon >= 0) return;
        float toi = xoay + hinh.lech(i, xoay);
        if (i != chon) { chon = i; rung(false); }
        quay(hinh.tron(toi), 140, false);
    }

    void lam(int i) {
        if (cho != null || !dangMo || i < 0 || i >= muc.length) return;   // bấm đúp: chỉ chạy một lần
        chon = i;
        cho = muc[i];
        dong();
        rung(true);
        post(chayCho);                                            // bánh xe bắt đầu đóng rồi mới mở trang, trang nặng không làm khựng cú chạm
    }
    private final Runnable chayCho = () -> {
        Muc m = cho;
        cho = null;
        if (m != null && isAttachedToWindow()) m.lam.run();
    };

    private void rung(boolean chot) {
        long t = SystemClock.uptimeMillis();
        if (!chot && t - tRung < 35) return;                      // xoay nhanh: không rung dồn thành một tiếng rè
        tRung = t;
        int k = chot ? (Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY)
                     : (Build.VERSION.SDK_INT >= 34 ? HapticFeedbackConstants.SEGMENT_TICK : HapticFeedbackConstants.CLOCK_TICK);
        performHapticFeedback(k);
    }

    private boolean ne;
    boolean dangNe() { return ne; }
    /** né xuống dưới màn hình khi trang cuộn, rồi hiện lại. Người dùng trình đọc màn hình hay phím rời thì không né: họ không thấy nút trở lại. true = vừa đổi */
    boolean ne(boolean n) {
        if (ne == n || n && (dangMo || isFocused() && !isInTouchMode() || am != null && am.isTouchExplorationEnabled())) return false;
        ne = n;
        float toi = n ? 96 * d + Math.max(cachDay, leDuoi) : 0;
        animate().cancel();
        if (ValueAnimator.areAnimatorsEnabled() && isAttachedToWindow()) animate().translationY(toi).setDuration(n ? 160 : 220).start(); else setTranslationY(toi);
        baoDoi();
        return true;
    }

    /** mục chọn theo bánh xe; phải lấn hẳn qua ranh giới mới đổi */
    private void capChon() {
        int k = hinh.gan(xoay);
        if (k == chon || Math.abs(hinh.lech(chon, xoay)) < hinh.buoc * 0.6f) return;
        chon = k;
        rung(false);
    }

    // ---- kích thước ----

    private void chuanBi() {
        int w = getWidth(), h = getHeight();
        if (w == kW && h == kH && cachDay == kDay && trai == kTrai && leTrai == kL && leTren == kT && lePhai == kR && leDuoi == kB && muc.length == kN) return;
        kW = w; kH = h; kDay = cachDay; kTrai = trai; kL = leTrai; kT = leTren; kR = lePhai; kB = leDuoi; kN = muc.length;
        // thanh hệ thống chỉ tính phần thật sự đè lên view này
        int[] v = new int[2];
        getLocationInWindow(v);
        v[1] -= Math.round(getTranslationY());                    // đang né: tính như lúc đứng đúng chỗ
        View g = getRootView();
        int l = Math.max(0, leTrai - v[0]), t = Math.max(0, leTren - v[1]);
        int r = Math.max(0, lePhai - (g.getWidth() - v[0] - w)), b = Math.max(0, leDuoi - (g.getHeight() - v[1] - h));
        float cu = hinh.buoc;
        float fs = getResources().getDisplayMetrics().scaledDensity / d;
        hinh.choVong = voTan;
        hinh.tinh(w, h, l, t, r, Math.max(b, cachDay), d, fs, trai, muc.length);
        if (mo > 0 && cu != hinh.buoc) xoay = hinh.tron(xoay / cu * hinh.buoc);

        // tên: đo ở cỡ lớn cho chính xác, tên không vừa chỗ hẹp nhất thì có thêm bản rút gọn
        float it = hinh.coIt(), cho = Math.max(it * 2, hinh.choHep());
        for (Muc m : muc) {
            chu.setTextSize(100);
            kieuChu(true); m.rongDam = Math.max(0.1f, chu.measureText(m.ten) / 100);
            kieuChu(false); m.rong = Math.max(0.1f, chu.measureText(m.ten) / 100);
            chu.setTextSize(it);
            m.ngan = m.rongDam * it <= cho ? m.ten : TextUtils.ellipsize(m.ten, chu, cho * 0.94f, TextUtils.TruncateAt.END).toString();
            chu.setTextSize(100);
            m.rongNgan = Math.max(0.1f, chu.measureText(m.ngan) / 100);
            kieuChu(true); m.rongNganDam = Math.max(0.1f, chu.measureText(m.ngan) / 100);
        }
        // vạch chia: một cung phủ hết phần nhìn thấy, khi xoay chỉ cần quay trong phạm vi một bước
        float b3 = hinh.buoc / 3, trong = hinh.R - 40 * d;
        int a = (int) Math.ceil(-178 / b3), z = (int) ((85 + hinh.buoc) / b3), nTo = 0;
        for (int i = a; i <= z; i++) if (i % 3 == 0) nTo++;
        vachTo = new float[nTo * 4];
        vachNho = new float[(z - a + 1 - nTo) * 4];
        for (int i = a, x = 0, y = 0; i <= z; i++) {
            double q = Math.toRadians(VongNut.TAM - i * b3);
            float ca = (float) Math.cos(q), sa = -(float) Math.sin(q), r2 = trong - (i % 3 == 0 ? 9 : 5) * d;
            float[] m = i % 3 == 0 ? vachTo : vachNho;
            int k = i % 3 == 0 ? x : y;
            m[k] = ca * trong; m[k + 1] = sa * trong; m[k + 2] = ca * r2; m[k + 3] = sa * r2;
            if (i % 3 == 0) x += 4; else y += 4;
        }
        if (Build.VERSION.SDK_INT >= 29) {   // vuốt từ mép để quay lại: chỉ xin đúng chỗ nút, lúc mở thêm phần bánh xe sát nút (máy cho tối đa 200dp mỗi cạnh)
            Rect nut = o(NUT), rong = o(NUT);
            rong.top = Math.max(0, (int) (rong.bottom - 200 * d));
            float xa = hinh.R + 36 * d;
            if (trai) rong.right = (int) Math.min(w, hinh.cx + xa); else rong.left = (int) Math.max(0, hinh.cx - xa);
            vungDong = Collections.singletonList(nut);
            vungMo = Collections.singletonList(rong);
            setSystemGestureExclusionRects(dangMo ? vungMo : vungDong);
        }
    }

    /** ô vuông quanh nút, nửa cạnh r dp */
    Rect o(float r) { return new Rect((int) (hinh.cx - r * d), (int) (hinh.cy - r * d), (int) (hinh.cx + r * d), (int) (hinh.cy + r * d)); }

    @Override public WindowInsets onApplyWindowInsets(WindowInsets w) {
        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets i = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            leTrai = i.left; leTren = i.top; lePhai = i.right; leDuoi = i.bottom;
        } else {
            leTrai = w.getStableInsetLeft(); leTren = w.getStableInsetTop(); lePhai = w.getStableInsetRight(); leDuoi = w.getStableInsetBottom();
            if (Build.VERSION.SDK_INT >= 28 && w.getDisplayCutout() != null) {
                android.view.DisplayCutout c = w.getDisplayCutout();
                leTrai = Math.max(leTrai, c.getSafeInsetLeft()); leTren = Math.max(leTren, c.getSafeInsetTop());
                lePhai = Math.max(lePhai, c.getSafeInsetRight()); leDuoi = Math.max(leDuoi, c.getSafeInsetBottom());
            }
        }
        invalidate();
        return super.onApplyWindowInsets(w);
    }

    @Override protected void onSizeChanged(int w, int h, int cw, int ch) {
        super.onSizeChanged(w, h, cw, ch);
        if (cw > 0 && ngon >= 0) dongNgay();                      // xoay máy giữa lúc đang vuốt: tâm đã dời, cử chỉ không còn nghĩa
        chuanBi();
        if (hinh.hep && mo > 0) dongNgay();
        else if (mo > 0) { vaXoay.cancel(); if (chon >= 0) xoay = chon * hinh.buoc; }
        if (cw == 0) Looper.myQueue().addIdleHandler(() -> { if (isAttachedToWindow()) veSan(); return false; });
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(chayCho);
        cho = null;
        dongNgay();
        boQua = false;
        if (bang != null) { bang.dismiss(); bang = null; }
    }

    @Override protected void onVisibilityChanged(View v, int k) {
        super.onVisibilityChanged(v, k);
        if (k != VISIBLE && vaMo != null && (mo > 0 || dangMo)) dongNgay();   // vaMo null: View gọi hàm này ngay trong hàm dựng của nó
    }

    @Override protected void onWindowVisibilityChanged(int k) {
        super.onWindowVisibilityChanged(k);
        if (k != VISIBLE && (mo > 0 || dangMo)) dongNgay();
    }

    // ---- vẽ ----

    private static final float QUANG = 52;   // bán kính quầng sáng (dp)
    private Bitmap quang;

    private void veSan() {
        for (Muc m : muc) if (m.to == null) { m.nho = veHinh(m.hinh, NHO); m.to = veHinh(m.hinh, TO); }
    }
    private Bitmap veHinh(Drawable g, float dp) {
        int k = Math.max(1, Math.round(dp * d));
        Bitmap b = Bitmap.createBitmap(k, k, Bitmap.Config.ARGB_8888);
        g.setBounds(0, 0, k, k);
        g.draw(new Canvas(b));
        return b;
    }

    /** cỡ bánh xe khi đang mở: từ 80 % lên, vượt nhẹ rồi về đúng chỗ (như lò xo); đóng thì co lại thẳng */
    private float phong() { return mo >= 1 || mo <= 0 ? mo : 0.8f + 0.2f * (dangMo ? mo + 0.6f * mo * (float) Math.sin(Math.PI * mo) : mo); }
    /** độ đậm hiện nhanh hơn cỡ, để không thấy hình mờ bay vào */
    private float dam() { return Math.min(1, mo * 1.5f); }

    /** quầng sáng quanh mục đang chọn: vẽ sẵn một lần */
    private Bitmap quang() {
        if (quang != null) return quang;
        int k = Math.max(2, Math.round(QUANG * 2 * d));
        quang = Bitmap.createBitmap(k, k, Bitmap.Config.ARGB_8888);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        q.setShader(new android.graphics.RadialGradient(k / 2f, k / 2f, k / 2f, new int[]{Ui.alpha(Ui.RED, 0x58), Ui.alpha(Ui.RED, 0x58), Ui.alpha(Ui.RED, 0)}, new float[]{0, 0.55f, 1}, android.graphics.Shader.TileMode.CLAMP));
        new Canvas(quang).drawCircle(k / 2f, k / 2f, k / 2f, q);
        return quang;
    }

    @Override protected void onDraw(Canvas c) {
        chuanBi();
        if (mo > 0 && muc.length > 0) {
            c.drawColor(Ui.alpha(0, (int) (0xDC * dam())));
            veVanh(c);
            veSan();
            boolean nghi = !vaXoay.isRunning() && !vaMo.isRunning() && ngon < 0;
            for (int i = 0; i < muc.length; i++) if (i != chon) veMuc(c, i, nghi);
            veMuc(c, chon, nghi);
        }
        veNut(c);
    }

    private void veVanh(Canvas c) {
        VongNut h = hinh;
        float dam = dam(), to = phong();
        int nen = Ui.alpha(Ui.CARD, (int) (0xFF * dam)), vien = Ui.alpha(Ui.LINE, (int) (0xFF * dam));   // vành đục hẳn: chữ của trang bên dưới không lẫn vào hình
        c.save();
        c.translate(h.cx, h.cy);
        c.scale(h.s * to, to);
        if (h.vong) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(nen);
            c.drawCircle(0, 0, h.R + 36 * d, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.BUTT);
            p.setStrokeWidth(d);
            p.setColor(vien);
            c.drawCircle(0, 0, h.R + 36 * d, p);
            c.drawCircle(0, 0, h.R - 40 * d, p);
            p.setColor(Ui.alpha(0xFFFFFF, (int) (0x12 * dam)));     // mép trong hắt sáng nhẹ: vành trông có bề dày
            c.drawCircle(0, 0, h.R + 35 * d, p);
            float le = xoay % h.buoc;
            c.rotate(-(le < 0 ? le + h.buoc : le));
            p.setColor(Ui.alpha(Ui.DIM, (int) (0x50 * dam)));
            c.drawLines(vachNho, p);
            p.setStrokeWidth(1.6f * d);
            p.setColor(Ui.alpha(Ui.DIM, (int) (0xB0 * dam)));
            c.drawLines(vachTo, p);
        } else {   // ít mục: một dải cong ôm đúng các mục, không phải cả vòng trống
            // chỉ vẽ phần nhìn thấy: dải nhiều mục dài hơn cả vòng tròn, vẽ hết thì hai đầu chồng lên nhau
            float tu = Math.max(h.lech(0, xoay), -115), den = Math.min(h.lech(h.n - 1, xoay), 115), a = tu - VongNut.TAM, g = Math.max(0.1f, den - tu);
            o.set(-h.R, -h.R, h.R, h.R);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(76 * d); p.setColor(vien); c.drawArc(o, a, g, false, p);
            p.setStrokeWidth(74 * d); p.setColor(nen); c.drawArc(o, a, g, false, p);
        }
        c.restore();
        if (h.dai() && chon >= 0) {                               // đang ở mục mấy trên tổng số, giữa nút và dải
            double q = Math.toRadians(VongNut.TAM);
            float r = 73 * d * to;
            kieuChu(true);
            chu.setTextSize(15 * d);
            chu.setTextAlign(Paint.Align.CENTER);
            chu.setColor(Ui.alpha(Ui.TEXT, (int) (0xE0 * dam)));
            c.drawText((chon + 1) + "/" + h.n, h.cx + (float) Math.cos(q) * h.s * r, h.cy - (float) Math.sin(q) * r + 5 * d, chu);
        }
    }

    private void veNut(Canvas c) {
        float x = hinh.cx, y = hinh.cy;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x55000000);
        c.drawCircle(x, y + 3 * d, 31 * d, p);
        p.setColor(dangMo && !huy ? Ui.CARD2 : Ui.RED);           // kéo về nút để huỷ: nút đỏ lên, mục thôi đỏ
        c.drawCircle(x, y, 29 * d, p);
        p.setColor(0xFFFFFFFF);
        c.save();
        c.rotate(90 * mo, x, y);                                  // bốn chấm xoay thành dấu đóng
        if (mo < 0.5f) {   // bốn chấm quanh tâm: "bánh xe chức năng"
            float k = 6.72f * d;
            c.drawCircle(x - k, y - k, 3.6f * d, p); c.drawCircle(x + k, y - k, 3.6f * d, p);
            c.drawCircle(x - k, y + k, 3.6f * d, p); c.drawCircle(x + k, y + k, 3.6f * d, p);
        } else {
            p.setStrokeWidth(2.4f * d);
            p.setStrokeCap(Paint.Cap.ROUND);
            float k = 7 * d;
            c.drawLine(x - k, y - k, x + k, y + k, p);
            c.drawLine(x - k, y + k, x + k, y - k, p);
        }
        c.restore();
        if (isFocused() && !isInTouchMode()) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2 * d);
            c.drawCircle(x, y, 33 * d, p);
        }
    }

    private void veMuc(Canvas c, int i, boolean nghi) {
        VongNut h = hinh;
        h.dat(i, xoay, phong());
        float dam = dam(), ro = h.ro * dam, cach = Math.abs(h.lech(i, xoay)) / h.buoc;   // cách ô chọn mấy mục: càng xa càng mờ
        if (ro <= 0) return;
        boolean chinh = i == chon && !huy;
        Muc m = muc[i];
        if (chinh) {
            float q = QUANG * d;
            Bitmap g = quang();
            o.set(h.ix - q, h.iy - q, h.ix + q, h.iy + q);
            chep.set(0, 0, g.getWidth(), g.getHeight());
            anh.setAlpha((int) (255 * ro * Math.max(0.35f, h.gan)));
            c.drawBitmap(g, chep, o, anh);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(Ui.alpha(chinh ? Ui.RED : Ui.CARD2, (int) (255 * ro)));
        c.drawCircle(h.ix, h.iy, (22 + 9 * h.gan) * d, p);
        Bitmap b = h.gan > 0 ? m.to : m.nho;
        float k = h.gan > 0 ? (NHO + (TO - NHO) * h.gan) * d / 2 : b.getWidth() / 2f, x = h.ix - k, y = h.iy - k;
        if (nghi) { x = Math.round(x); y = Math.round(y); }       // đứng yên thì đặt đúng điểm ảnh cho nét
        o.set(x, y, x + 2 * k, y + 2 * k);
        chep.set(0, 0, b.getWidth(), b.getHeight());
        anh.setAlpha((int) (255 * ro * (chinh ? 1 : Math.max(0.5f, 1.05f - 0.18f * cach))));
        c.drawBitmap(b, chep, o, anh);
        if (h.dai()) {                                            // số thứ tự ở góc hình, để quen chỗ
            float r2 = (22 + 9 * h.gan) * d, sx = h.ix - h.s * r2 * 0.74f, sy = h.iy - r2 * 0.74f;
            p.setColor(Ui.alpha(Ui.BG, (int) (255 * ro)));
            c.drawCircle(sx, sy, 9.5f * d, p);
            kieuChu(true);
            chu.setTextSize(11 * d);
            chu.setTextAlign(Paint.Align.CENTER);
            chu.setColor(Ui.alpha(chinh ? Ui.TEXT : Ui.DIM, (int) (255 * ro)));
            c.drawText(String.valueOf(i + 1), sx, sy + 4 * d, chu);
        }
        nhan(m, i == chon);
        if (h.roTen <= 0) return;
        kieuChu(i == chon);
        chu.setTextSize(h.co);
        chu.setColor(Ui.alpha(chinh ? Ui.TEXT : Ui.DIM, (int) (255 * h.roTen * dam)));
        chu.setTextAlign(h.s > 0 ? Paint.Align.RIGHT : Paint.Align.LEFT);
        c.drawText(h.ngan ? m.ngan : m.ten, h.tx, h.ty + h.co * 0.35f, chu);
    }

    private void nhan(Muc m, boolean dam) { hinh.nhan(dam ? m.rongDam : m.rong, dam ? m.rongNganDam : m.rongNgan); }
    private void kieuChu(boolean dam) { chu.setTypeface(dam ? Ui.MEDIUM : Ui.SANS); chu.setFakeBoldText(dam); }

    /** ô chữ của mục i khi mở hết (đo chồng lấn, bấm vào tên); false = tên không hiện */
    boolean oTen(int i, RectF r) {
        Muc m = muc[i];
        hinh.dat(i, xoay, 1);
        nhan(m, i == chon);
        if (hinh.roTen < 0.5f) return false;
        float w = hinh.co * (i == chon ? (hinh.ngan ? m.rongNganDam : m.rongDam) : (hinh.ngan ? m.rongNgan : m.rong));
        r.set(hinh.s > 0 ? hinh.tx - w : hinh.tx, hinh.ty - hinh.co * 0.5f, hinh.s > 0 ? hinh.tx : hinh.tx + w, hinh.ty + hinh.co * 0.5f);
        return true;
    }

    /** ô bấm được của mục i, theo toạ độ của view; false = mục đang nằm ngoài màn hình */
    boolean oMuc(int i, Rect r) {
        chuanBi();
        hinh.dat(i, xoay, 1);
        float k = 24 * d;
        r.set((int) (hinh.ix - k), (int) (hinh.iy - k), (int) (hinh.ix + k), (int) (hinh.iy + k));
        return hinh.bamDuoc(getWidth(), getHeight()) && r.intersect(0, 0, getWidth(), getHeight());
    }

    // ---- chạm ----

    @Override public boolean onTouchEvent(MotionEvent e) {
        int k = e.getActionMasked();
        if (k == MotionEvent.ACTION_DOWN) return xuong(e);
        if (boQua || ngon < 0) { if (k == MotionEvent.ACTION_UP || k == MotionEvent.ACTION_CANCEL) boQua = false; return true; }
        int i = e.findPointerIndex(ngon);
        if (i < 0 || k == MotionEvent.ACTION_CANCEL) { matCuChi(); boQua = k != MotionEvent.ACTION_CANCEL; return true; }
        if (k == MotionEvent.ACTION_MOVE) {
            for (int j = 0, n = e.getHistorySize(); j < n && ngon >= 0; j++) keoToi(e.getHistoricalX(i, j), e.getHistoricalY(i, j), e.getHistoricalEventTime(j));
            if (ngon >= 0) keoToi(e.getX(i), e.getY(i), e.getEventTime());
        } else if (k == MotionEvent.ACTION_UP || (k == MotionEvent.ACTION_POINTER_UP && e.getActionIndex() == i)) {
            if (Build.VERSION.SDK_INT >= 33 && (e.getFlags() & MotionEvent.FLAG_CANCELED) != 0) matCuChi();   // máy nhận ra là lòng bàn tay
            else tha(e.getX(i), e.getY(i), e.getEventTime());
            thoiCuChi();
            boQua = k != MotionEvent.ACTION_UP;
            invalidate();
        }
        return true;
    }

    private boolean xuong(MotionEvent e) {
        thoiCuChi();
        boQua = false;
        chuanBi();
        x0 = e.getX(); y0 = e.getY(); t0 = e.getEventTime();
        float r = hinh.xa(x0, y0);
        boolean nut = r <= NUT * d;
        if (!dangMo && !nut) {
            if (mo <= 0) return false;                            // đóng: chỉ đúng nút mới nhận chạm
            boQua = true;                                         // đang đóng dở: cú chạm thứ hai không được lọt xuống trang bên dưới
            return true;
        }
        if (muc.length == 0) { boQua = true; return true; }
        ngon = e.getPointerId(0);
        sN = 0;
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        if (!dangMo) {
            chiBam = danhSach();
            if (chiBam) return true;
            motMach = true;
            moRa();
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        } else {
            bat = vaXoay.isRunning() && Math.abs(q1 - xoay) > hinh.buoc / 2;   // chạm để chặn bánh xe đang trôi, không phải bấm mục
            vaXoay.cancel();
            if (hinh.vong) xoay %= hinh.n * hinh.buoc;
            ghi(t0);
        }
        return true;
    }

    private void keoToi(float x, float y, long t) {
        if (chiBam) return;
        float r = hinh.xa(x, y);
        if (motMach) {
            if (!roiNut) {                                        // tay còn rung trên nút: vẫn là chạm
                if (r >= RA * d) { roiNut = true; moc(x, y, t); }
                return;
            }
            boolean h = r < (huy ? RA : HUY) * d;
            if (h != huy) { huy = h; rung(false); moc(x, y, t); invalidate(); return; }
            if (h) return;
        } else {
            if (!keo) { if (Math.hypot(x - x0, y - y0) > slop) { keo = true; moc(x, y, t); } return; }
            if (r < HUY * d) { moc(x, y, t); return; }            // sát tâm góc nhảy loạn: không xoay
        }
        float g = hinh.goc(x, y), dg = g - gocTruoc;
        if (dg > 180) dg -= 360; else if (dg < -180) dg += 360;
        if (hinh.quaTam(gx, gy, x, y)) dg = 0;
        gx = x; gy = y; gocTruoc = g;
        if (motMach) dg *= NHANH;
        if (!hinh.vong) {                                         // hết dải: kéo nặng tay rồi dừng
            float het = (hinh.n - 1) * hinh.buoc, du = hinh.buoc * 0.45f;
            if ((xoay < 0 && dg < 0) || (xoay > het && dg > 0)) dg *= 0.35f;
            xoay = Math.max(-du, Math.min(het + du, xoay + dg));
            boolean c = xoay < -du * 0.5f || xoay > het + du * 0.5f;
            if (c && !cuoiDai) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);   // chạm đầu dải: rung mạnh một cái, biết là hết
            cuoiDai = c;
        } else xoay += dg;
        capChon();
        ghi(t);
        if (dg != 0) invalidate();
    }

    private void moc(float x, float y, long t) { gx = x; gy = y; gocTruoc = hinh.goc(x, y); ghi(t); }

    private void ghi(long t) {
        if (sN > 1 && t - sT[(sN - 2) & 63] < 4) sN--;             // màn cảm ứng báo dày: gộp cho đủ chỗ
        int k = sN++ & 63;
        sT[k] = t; sX[k] = xoay; sC[k] = chon;
    }

    /** vết gần nhất đã có từ trước mốc t (-1 = chưa có) */
    private int vet(long t) {
        for (int i = sN - 1; i >= 0 && i > sN - 64; i--) if (sT[i & 63] <= t) return i & 63;
        return -1;
    }

    private void tha(float x, float y, long t) {
        float r = hinh.xa(x, y);
        if (chiBam) { if (r <= NUT * d + slop) performClick(); return; }
        if (Math.hypot(x - gx, y - gy) > 24 * d && (roiNut || keo)) keoToi(x, y, t);   // nhấc tay ở xa điểm báo cuối: là vuốt thật; gần thì là rung, bỏ
        if (motMach) {
            if (!roiNut) return;                                  // chạm nhanh: để mở
            if (huy || r < HUY * d) { dong(); return; }
            if (t - t0 < HAT && chon == hinh.dau()) { khop(); return; }   // hất tay chưa kịp nhìn: để mở, không chạy bừa mục đầu
            int k = vet(t - VUNG);
            lam(k >= 0 && Math.abs(xoay - sX[k]) < hinh.buoc * 0.35f ? sC[k] : chon);
        } else if (keo && r <= NUT * d && hinh.xa(x0, y0) <= NUT * d) dong();   // ấn nút đóng mà tay hơi rung
        else if (keo) {
            int k = vet(t - 80), cuoi = (sN - 1) & 63;
            if (k < 0) k = sN > 64 ? sN & 63 : 0;
            float v = t - sT[cuoi] > 40 || t <= sT[k] ? 0 : (xoay - sX[k]) / (t - sT[k]);   // độ mỗi ms
            float toi = hinh.tron(xoay + v * 160), xa = Math.abs(toi - xoay);
            if (Math.abs(v) < 0.12f || (toi - xoay) * v <= 0) khop();
            else quay(toi, (long) Math.max(140, Math.min(600, 3 * xa / Math.abs(v))), true);   // tốc độ đầu bằng tốc độ tay, dừng đúng ngay một mục
        } else if (bat) khop();
        else bam(x0, y0);
    }

    private void bam(float x, float y) {
        float r = hinh.xa(x, y);
        if (r <= 36 * d) { dong(); return; }
        if (mo < 0.5f) return;
        int i = trung(x, y);
        if (i >= 0) lam(i);
        else if (r > hinh.R + 36 * d) dong();                      // chỗ trống ngoài vành: đóng. Trong vành là bấm hụt, để yên
        else khop();
    }

    private void matCuChi() {
        boolean m = motMach;
        if (m) dong();
        else { thoiCuChi(); khop(); }
    }

    /** mục nằm dưới điểm chạm: hình trước, rồi tới tên */
    int trung(float x, float y) {
        int k = -1;
        float b = 32 * d;
        for (int i = 0; i < muc.length; i++) {
            hinh.dat(i, xoay, 1);
            if (hinh.ro <= 0.3f) continue;
            float r = (float) Math.hypot(x - hinh.ix, y - hinh.iy);
            if (r < b) { b = r; k = i; }
        }
        if (k >= 0) return k;
        b = 24 * d;
        for (int i = 0; i < muc.length; i++) {
            if (!oTen(i, o) || x < o.left - 8 * d || x > o.right + 8 * d) continue;
            float r = Math.abs(y - o.centerY());
            if (r < b) { b = r; k = i; }
        }
        return k;
    }

    @Override public boolean onGenericMotionEvent(MotionEvent e) {
        if (!dangMo) return super.onGenericMotionEvent(e);
        if (e.isFromSource(InputDevice.SOURCE_CLASS_POINTER) && e.getActionMasked() == MotionEvent.ACTION_SCROLL) {
            float v = e.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if (v != 0) buoc(v > 0 ? 1 : -1);
        }
        return true;
    }

    // ---- bàn phím ----

    /** app chủ chuyển mọi phím vào đây khi bánh xe đang mở, để phím không lọt xuống trang bên dưới */
    boolean phim(KeyEvent e) {
        if (!dangMo) return false;
        boolean xuong = e.getAction() == KeyEvent.ACTION_DOWN;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_UP: if (xuong) buoc(1); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (xuong) buoc(-1); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (xuong) buoc(trai ? -1 : 1); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: if (xuong) buoc(trai ? 1 : -1); return true;
            case KeyEvent.KEYCODE_TAB: if (xuong) buoc(e.isShiftPressed() ? -1 : 1); return true;
            case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_SPACE:
                if (xuong) { if (e.getRepeatCount() == 0) enter = true; }
                else if (enter) { enter = false; if (!e.isCanceled()) lam(chon); }   // phím phải được ấn xuống lúc bánh xe đã mở
                return true;
            case KeyEvent.KEYCODE_ESCAPE: case KeyEvent.KEYCODE_BACK:
                if (!xuong && !e.isCanceled()) back();
                return true;
            default: return !e.isSystem();                       // âm lượng, nguồn… vẫn của máy
        }
    }
    @Override public boolean onKeyDown(int k, KeyEvent e) { return phim(e) || super.onKeyDown(k, e); }
    @Override public boolean onKeyUp(int k, KeyEvent e) { return phim(e) || super.onKeyUp(k, e); }
    @Override public boolean performClick() { super.performClick(); if (!dangMo) moRa(); return true; }
    @Override public void getFocusedRect(Rect r) { chuanBi(); r.set(o(NUT)); }
    @Override protected void onFocusChanged(boolean f, int h, Rect r) { super.onFocusChanged(f, h, r); if (f && !isInTouchMode()) ne(false); invalidate(); }

    // ---- trợ năng ----

    boolean troNang() { return am != null && am.isEnabled(); }
    boolean chamDoc() { return troNang() && am.isTouchExplorationEnabled(); }
    private boolean danhSach() { return hinh.hep || chamDoc(); }

    /** danh sách nút thường, cho trình đọc màn hình và cửa sổ quá nhỏ */
    private void moBang() {
        if (bang != null && bang.isShowing()) return;
        Context c = getContext();
        LinearLayout l = Ui.col(c);
        int k = Ui.px(c, 16);
        l.setPadding(k, k / 2, k, k);
        AlertDialog[] g = new AlertDialog[1];
        for (Muc m : muc) {
            Button b = Ui.secondary(c, m.ten);
            b.setOnClickListener(x -> { if (!g[0].isShowing()) return; g[0].dismiss(); if (isAttachedToWindow()) m.lam.run(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = k / 2;
            l.addView(b, lp);
        }
        ScrollView s = new ScrollView(c);
        s.addView(l);
        bang = g[0] = new AlertDialog.Builder(c).setTitle(R.string.n_ten).setView(s).setNegativeButton(R.string.btn_close, null).create();
        Ui.secure(c, bang.getWindow());
        bang.setOnDismissListener(x -> { if (bang == g[0]) bang = null; });
        bang.show();
    }
    AlertDialog bang() { return bang; }

    @Override public AccessibilityNodeProvider getAccessibilityNodeProvider() { return tro; }
    @Override public boolean dispatchHoverEvent(MotionEvent e) { return tro.re(e, chamDoc()); }

    private void baoDoi() {
        if (!troNang() || getParent() == null) return;
        AccessibilityEvent e = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
        e.setContentChangeTypes(AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE);
        sendAccessibilityEventUnchecked(e);
    }
}
