package com.termux.view;

/**
 * Chỉnh cuộn quán tính của TerminalView (lớp final của Termux, trường mScroller chỉ thấy trong gói này).
 * Termux fling theo đơn vị DÒNG nhưng Scroller tính như điểm ảnh, nên vuốt nhẹ là trôi hàng nghìn dòng.
 */
public final class RgTermTune {
    private RgTermTune() {}

    /** ma sát lớn hơn = vuốt đi ngắn hơn (mặc định Android ~0.015) */
    public static void friction(TerminalView v, float f) {
        try { v.mScroller.setFriction(f); } catch (Throwable ignored) { }
    }

    /** chặn quãng trôi tối đa maxRows dòng (gọi mỗi khung hình khi đang trôi) */
    public static void clamp(TerminalView v, int maxRows) {
        try {
            android.widget.Scroller s = v.mScroller;
            if (s.isFinished()) return;
            int d = s.getFinalY() - s.getStartY();
            if (Math.abs(d) > maxRows) s.setFinalY(s.getStartY() + (d > 0 ? maxRows : -maxRows));
        } catch (Throwable ignored) { }
    }

    /** dừng trôi (bấm "xuống cuối") */
    public static void stop(TerminalView v) {
        try { v.mScroller.forceFinished(true); } catch (Throwable ignored) { }
    }
}
