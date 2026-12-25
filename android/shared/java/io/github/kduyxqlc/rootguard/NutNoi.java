package io.github.kduyxqlc.rootguard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * Nút nổi trong app. Giữ rồi vuốt vòng quanh nút: bánh xe chức năng xoay theo tay, mục nằm ở ô chọn (chếch trên trái) là mục đang chọn, thả ra để mở.
 * Chạm nhanh: bánh xe đứng yên để bấm thẳng vào từng mục. Kéo về nút rồi thả = huỷ. Đóng thì chỉ nhận chạm đúng trên nút, không vẽ lại, không chạy gì.
 */
final class NutNoi extends View {
    static final class Muc {
        final String ten; final Drawable hinh; final Runnable lam;
        Muc(Context c, int ten, int hinh, Runnable lam) { this.ten = c.getString(ten); this.hinh = c.getDrawable(hinh).mutate(); this.lam = lam; }
    }

    private static final float BUOC = 27, TAM = 135, NHANH = 1.6f;   // độ giữa hai mục, hướng của ô chọn, bánh xe xoay nhanh hơn tay
    private final Muc[] muc;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), chu = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d, sp;
    private final int slop;
    boolean trai;            // nút ở góc trái (thuận tay trái)
    int cachDay;             // khoảng chừa dưới đáy (thanh điều hướng)
    private float mo;        // 0 đóng … 1 mở
    private float xoay;      // độ, 0 = mục đầu ở ô chọn
    private boolean dangMo, keo, roiNut, giuTu;
    private float gocTruoc, x0, y0;
    private int chon;
    private ValueAnimator va;

    NutNoi(Context c, Muc[] m) {
        super(c);
        muc = m;
        d = c.getResources().getDisplayMetrics().density;
        sp = c.getResources().getDisplayMetrics().scaledDensity;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setContentDescription("menu");
    }

    float cx() { return trai ? 48 * d : getWidth() - 48 * d; }
    float cy() { return getHeight() - cachDay - 48 * d; }
    private float r() { return 148 * d; }
    boolean dangMo() { return dangMo; }

    /** góc hiện của mục i so với ô chọn, trong (-n/2, n/2] bước */
    private float lech(int i) {
        float v = i * BUOC - xoay, vong = muc.length * BUOC;
        v %= vong;
        if (v > vong / 2) v -= vong;
        if (v <= -vong / 2) v += vong;
        return v;
    }

    void dat(float mo, float xoay) { this.mo = mo; dangMo = mo > 0; this.xoay = xoay; chon = gan(); invalidate(); }

    private int gan() {
        int k = 0;
        float b = 1e9f;
        for (int i = 0; i < muc.length; i++) { float v = Math.abs(lech(i)); if (v < b) { b = v; k = i; } }
        return k;
    }

    private void chay(float toi, float xoayToi) {
        if (va != null) va.cancel();
        if (!ValueAnimator.areAnimatorsEnabled()) { mo = toi; xoay = xoayToi; invalidate(); return; }
        final float m0 = mo, q0 = xoay;
        va = ValueAnimator.ofFloat(0, 1);
        va.setDuration(130);
        va.addUpdateListener(a -> { float t = (float) a.getAnimatedValue(); mo = m0 + (toi - m0) * t; xoay = q0 + (xoayToi - q0) * t; invalidate(); });
        va.start();
    }
    /** đưa mục gần nhất vào đúng giữa ô chọn */
    private float khop() { return xoay + lech(chon); }

    void moRa() { dangMo = true; xoay = 0; chon = 0; chay(1, 0); }
    void dong() { dangMo = false; keo = false; chay(0, xoay); }

    @Override protected void onDraw(Canvas c) {
        float x = cx(), y = cy(), R = r();
        if (mo > 0) {
            c.drawColor(Ui.alpha(0, (int) (0xC4 * mo)));
            // vành bánh xe
            p.setStyle(Paint.Style.FILL);
            p.setColor(Ui.alpha(Ui.CARD, (int) (0xF2 * mo)));
            c.drawCircle(x, y, (R + 36 * d) * mo, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(d);
            p.setColor(Ui.alpha(Ui.LINE, (int) (0xFF * mo)));
            c.drawCircle(x, y, (R + 36 * d) * mo, p);
            c.drawCircle(x, y, (R - 40 * d) * mo, p);
            float s = trai ? -1 : 1;
            // vạch trong: thấy bánh xe đang xoay
            for (int i = 0; i < muc.length * 3; i++) {
                double a = Math.toRadians(TAM - (i * BUOC / 3 - xoay));
                float r1 = (R - 40 * d) * mo, r2 = r1 - (i % 3 == 0 ? 9 : 5) * d;
                float ca = (float) Math.cos(a) * s, sa = (float) Math.sin(a);
                c.drawLine(x + ca * r1, y - sa * r1, x + ca * r2, y - sa * r2, p);
            }
            for (int i = 0; i < muc.length; i++) if (i != chon) veMuc(c, i, x, y, R, s);
            veMuc(c, chon, x, y, R, s);
        }
        // nút chính
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x55000000);
        c.drawCircle(x, y + 3 * d, 31 * d, p);
        p.setColor(dangMo ? Ui.CARD2 : Ui.RED);
        c.drawCircle(x, y, 29 * d, p);
        p.setColor(0xFFFFFFFF);
        if (mo < 0.5f) {   // bốn chấm quanh tâm: "bánh xe chức năng"
            for (int i = 0; i < 4; i++) { double a = Math.PI / 2 * i + Math.PI / 4; c.drawCircle(x + (float) Math.cos(a) * 9.5f * d, y + (float) Math.sin(a) * 9.5f * d, 3.6f * d, p); }
        } else {
            p.setStrokeWidth(2.4f * d);
            p.setStrokeCap(Paint.Cap.ROUND);
            float k = 7 * d;
            c.drawLine(x - k, y - k, x + k, y + k, p);
            c.drawLine(x - k, y + k, x + k, y - k, p);
        }
    }

    private void veMuc(Canvas c, int i, float x, float y, float R, float s) {
        float v = lech(i), xa = Math.abs(v);
        if (xa > 100) return;
        double a = Math.toRadians(TAM - v);
        float ca = (float) Math.cos(a) * s, sa = (float) Math.sin(a);
        float ro = mo * Math.max(0, Math.min(1, (92 - xa) / 20));
        float gan = Math.max(0, 1 - xa / BUOC);              // 1 = đúng ô chọn
        float ix = x + ca * R * mo, iy = y - sa * R * mo, b = (22 + 9 * gan) * d;
        boolean o = i == chon;
        p.setStyle(Paint.Style.FILL);
        p.setColor(Ui.alpha(o ? Ui.RED : Ui.CARD2, (int) (255 * ro)));
        c.drawCircle(ix, iy, b, p);
        int h = (int) ((11 + 4 * gan) * d);
        Drawable g = muc[i].hinh;
        g.setBounds((int) ix - h, (int) iy - h, (int) ix + h, (int) iy + h);
        g.setAlpha((int) (255 * ro * (o ? 1 : 0.8f)));
        g.draw(c);
        if (xa > 72) return;   // mục sắp trôi khỏi màn hình: chỉ còn hình mờ, không ghi tên đè lên mục khác
        ro *= Math.min(1, (72 - xa) / 12);
        // tên: phía ngoài vành, ngón tay không che
        chu.setTypeface(o ? Ui.MEDIUM : Ui.SANS);
        chu.setFakeBoldText(o);
        chu.setTextSize((13.5f + 9.5f * gan) * sp);
        chu.setColor(Ui.alpha(o ? Ui.TEXT : Ui.DIM, (int) (255 * ro)));
        chu.setTextAlign(s > 0 ? Paint.Align.RIGHT : Paint.Align.LEFT);
        float L = R + (46 + 2 * gan) * d;
        float tx = x + ca * L * mo, ty = y - sa * L * mo + chu.getTextSize() * 0.35f;
        c.drawText(muc[i].ten, s > 0 ? Math.min(tx, getWidth() - 14 * d) : Math.max(tx, 14 * d), ty, chu);
    }

    private float goc(MotionEvent e) {
        float dx = e.getX() - cx(), dy = cy() - e.getY();
        return (float) Math.toDegrees(Math.atan2(dy, trai ? -dx : dx));
    }
    private float xa(MotionEvent e) { return (float) Math.hypot(e.getX() - cx(), e.getY() - cy()); }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (!dangMo && xa(e) > 34 * d) return false;   // đóng: chỉ đúng nút mới nhận chạm
                x0 = e.getX(); y0 = e.getY();
                keo = false;
                giuTu = xa(e) <= 40 * d && !dangMo;            // một mạch: ấn từ nút
                roiNut = false;
                gocTruoc = goc(e);
                if (!dangMo) { moRa(); performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!keo && Math.hypot(e.getX() - x0, e.getY() - y0) > slop) { keo = true; gocTruoc = goc(e); }
                if (!keo) return true;
                if (xa(e) < 40 * d) { gocTruoc = goc(e); return true; }   // sát tâm góc nhảy loạn: không xoay
                float g = goc(e), dg = g - gocTruoc;
                if (!roiNut) { roiNut = true; dg = 0; }
                if (dg > 180) dg -= 360; else if (dg < -180) dg += 360;
                gocTruoc = g;
                if (va != null && va.isRunning() && mo < 1) { va.cancel(); mo = 1; }
                xoay += dg * NHANH;
                int k = gan();
                if (k != chon) { chon = k; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); }
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                if (giuTu) {
                    if (!keo) return true;                       // chạm nhanh: để mở
                    if (xa(e) < 40 * d) { dong(); return true; }  // kéo về nút: huỷ
                    lam(chon);
                } else if (keo) chay(1, khop());
                else {
                    int t = trung(e);
                    if (t >= 0) lam(t); else dong();
                }
                return true;
            case MotionEvent.ACTION_CANCEL: dong(); return true;
        }
        return true;
    }

    private int trung(MotionEvent e) {
        float s = trai ? -1 : 1;
        for (int i = 0; i < muc.length; i++) {
            float v = lech(i);
            if (Math.abs(v) > 90) continue;
            double a = Math.toRadians(TAM - v);
            if (Math.hypot(e.getX() - cx() - Math.cos(a) * r() * s, e.getY() - cy() + Math.sin(a) * r()) < 32 * d) return i;
        }
        return -1;
    }

    private void lam(int i) { dong(); muc[i].lam.run(); }
}
