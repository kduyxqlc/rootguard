package io.github.kduyxqlc.rootguard;

import android.graphics.Rect;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction;
import android.view.accessibility.AccessibilityNodeProvider;
import java.util.ArrayList;
import java.util.List;

/** Trợ năng của {@link NutNoi}: đóng thì là một nút, mở thì mỗi mục là một nút có tên (trình đọc màn hình, bài thử uiautomator). */
final class NutNoiTro extends AccessibilityNodeProvider {
    static final int DONG = 10000;                 // nút đóng
    private static final int KHONG = Integer.MIN_VALUE;
    private final NutNoi v;
    private final Rect r = new Rect();
    private final int[] goc = new int[2];
    private int tieu = KHONG, re = KHONG;          // nút đang được đọc, nút đang nằm dưới ngón tay

    NutNoiTro(NutNoi v) { this.v = v; }

    private boolean co(int id) { return v.dangMo() && (id == DONG || (id >= 0 && id < v.soMuc())); }

    @Override public AccessibilityNodeInfo createAccessibilityNodeInfo(int id) {
        if (id == View.NO_ID) {
            AccessibilityNodeInfo i = AccessibilityNodeInfo.obtain(v);
            v.onInitializeAccessibilityNodeInfo(i);
            if (v.dangMo()) {
                i.setClickable(false);
                i.removeAction(AccessibilityAction.ACTION_CLICK);
                i.setScrollable(true);
                i.addAction(AccessibilityAction.ACTION_SCROLL_FORWARD);
                i.addAction(AccessibilityAction.ACTION_SCROLL_BACKWARD);
                for (int k = 0; k < v.soMuc(); k++) i.addChild(v, k);
                i.addChild(v, DONG);
            } else {
                i.setClassName("android.widget.Button");
                v.cx();
                dat(i, v.o(34));
                if (v.dangNe()) i.setVisibleToUser(false);      // đang né dưới màn hình: không có gì để chạm
            }
            return i;
        }
        if (!co(id)) return null;
        AccessibilityNodeInfo i = AccessibilityNodeInfo.obtain(v, id);
        i.setPackageName(v.getContext().getPackageName());
        i.setClassName("android.widget.Button");
        i.setParent(v);
        i.setEnabled(true);
        i.setClickable(true);
        i.setFocusable(true);
        i.addAction(AccessibilityAction.ACTION_CLICK);
        i.setAccessibilityFocused(tieu == id);
        i.addAction(tieu == id ? AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS : AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS);
        boolean hien = true;
        if (id == DONG) {
            i.setContentDescription(v.getContext().getString(R.string.n_dong));
            v.cx();
            r.set(v.o(30));
        } else {
            i.setText(v.muc(id).ten);
            i.setContentDescription(v.muc(id).ten);
            i.setSelected(id == v.chon());
            i.addAction(AccessibilityAction.ACTION_SHOW_ON_SCREEN);
            hien = v.oMuc(id, r);                 // mục nằm ngoài màn hình vẫn có mặt, bấm bằng ACTION_CLICK được
        }
        i.setVisibleToUser(hien && v.isShown() && !v.dangNe());
        dat(i, r);
        return i;
    }

    @SuppressWarnings("deprecation")
    private void dat(AccessibilityNodeInfo i, Rect o) {
        Rect b = new Rect(o);
        i.setBoundsInParent(b);
        v.getLocationOnScreen(goc);
        b.offset(goc[0], goc[1]);
        i.setBoundsInScreen(b);
    }

    @Override public boolean performAction(int id, int viec, Bundle a) {
        if (id == View.NO_ID) {
            if (v.dangMo() && viec == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) return v.buoc(1);
            if (v.dangMo() && viec == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) return v.buoc(-1);
            return v.performAccessibilityAction(viec, a);
        }
        if (!co(id)) return false;
        if (viec == AccessibilityNodeInfo.ACTION_CLICK) {
            if (id == DONG) v.dong(); else v.lam(id);
            return true;
        }
        if (viec == AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS) {
            if (tieu == id) return false;
            tieu = id;
            if (id != DONG) v.quayDen(id);
            bao(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED);
            return true;
        }
        if (viec == AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS) {
            if (tieu != id) return false;
            tieu = KHONG;
            bao(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED);
            return true;
        }
        if (viec == AccessibilityAction.ACTION_SHOW_ON_SCREEN.getId() && id != DONG) { v.quayDen(id); return true; }
        return false;
    }

    @Override public AccessibilityNodeInfo findFocus(int loai) {
        return loai == AccessibilityNodeInfo.FOCUS_ACCESSIBILITY && co(tieu) ? createAccessibilityNodeInfo(tieu) : null;
    }

    @Override public List<AccessibilityNodeInfo> findAccessibilityNodeInfosByText(String s, int id) {
        List<AccessibilityNodeInfo> l = new ArrayList<>();
        if (v.dangMo() && s != null) for (int k = 0; k < v.soMuc(); k++)
            if (v.muc(k).ten.toLowerCase().contains(s.toLowerCase()) && (id == View.NO_ID || id == k)) l.add(createAccessibilityNodeInfo(k));
        return l;
    }

    /** rê tay (trình đọc màn hình) hoặc chuột. View phủ cả màn hình nhưng lúc đóng chỉ có nút là của nó */
    boolean re(MotionEvent e, boolean docManHinh) {
        int moi = KHONG;
        if (e.getActionMasked() != MotionEvent.ACTION_HOVER_EXIT) {
            boolean nut = Math.hypot(e.getX() - v.cx(), e.getY() - v.cy()) <= 34 * v.hinh.d;
            if (!v.dangMo()) moi = nut ? View.NO_ID : KHONG;
            else moi = nut ? DONG : v.trung(e.getX(), e.getY());
            if (v.dangMo() && moi == -1) moi = KHONG;             // trung() trả -1 = không trúng mục nào
        }
        if (docManHinh && moi != re) {
            if (moi != KHONG) bao(moi, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER);
            if (re != KHONG) bao(re, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT);
        }
        boolean cu = re != KHONG;
        re = moi;
        return v.dangMo() || moi != KHONG || cu;
    }

    private void bao(int id, int loai) {
        if (!v.troNang() || v.getParent() == null) return;
        AccessibilityEvent e = AccessibilityEvent.obtain(loai);
        e.setPackageName(v.getContext().getPackageName());
        e.setClassName("android.widget.Button");
        if (id == View.NO_ID) { e.setSource(v); e.setContentDescription(v.getContentDescription()); }
        else { e.setSource(v, id); e.getText().add(id == DONG ? v.getContext().getString(R.string.n_dong) : v.muc(id).ten); }
        e.setEnabled(true);
        v.getParent().requestSendAccessibilityEvent(v, e);
    }
}
