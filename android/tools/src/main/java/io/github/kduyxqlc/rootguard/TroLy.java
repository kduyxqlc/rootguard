package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.os.Build;
import android.text.InputType;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

/** Trợ lý: nhận câu hỏi hoặc dòng lỗi, trả lời bằng mục có sẵn trong kho. Không tự chạy lệnh, không gửi và không lưu câu hỏi. */
final class TroLy {
    private TroLy() {}

    static void mo(Activity a) {
        // trang toàn màn hình: hộp thoại thường bị bàn phím và câu trả lời dài đẩy mất nút Đóng trên màn hình nhỏ
        Dialog d = new Dialog(a, android.R.style.Theme_DeviceDefault_NoActionBar);
        LinearLayout col = Ui.col(a);
        int p = Ui.px(a, 18);
        col.setBackgroundColor(Ui.BG);
        col.setPadding(p, Ui.px(a, 8), p, 0);
        LinearLayout head = new LinearLayout(a);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        head.addView(Ui.title(a, a.getString(R.string.h_btn), 20), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button x = Ui.chip(a, a.getString(R.string.btn_close));
        x.setOnClickListener(v -> d.dismiss());
        head.addView(x, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(a, 44)));
        col.addView(head);
        EditText e = new EditText(a);
        e.setHint(R.string.h_hint);
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(Ui.DIM);
        e.setTextSize(16);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setMaxLines(5);
        e.setSelectAllOnFocus(true);   // chạm lại để hỏi câu mới: gõ là thay câu cũ
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(20000)});
        if (Build.VERSION.SDK_INT >= 26) e.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        col.setFocusableInTouchMode(true);   // clearFocus không nhảy ngược lại ô chữ
        col.addView(e);
        Button go = Ui.primary(a, a.getString(R.string.h_ask));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 48));
        gl.setMargins(0, Ui.px(a, 8), 0, Ui.px(a, 4));
        col.addView(go, gl);
        LinearLayout out = Ui.col(a);
        out.setPadding(0, 0, 0, Ui.px(a, 24));
        ghi(out, a.getString(R.string.h_note), 12);
        ScrollView sv = new ScrollView(a);
        sv.addView(out);
        col.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        android.widget.FrameLayout all = new android.widget.FrameLayout(a);
        all.setBackgroundColor(Ui.BG);
        all.setFitsSystemWindows(true);
        all.addView(col);
        d.setContentView(all);
        d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        go.setOnClickListener(v -> {
            String q = e.getText().toString().trim();
            if (q.isEmpty()) return;
            a.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(e.getWindowToken(), 0);
            e.clearFocus();
            sv.scrollTo(0, 0);
            dap(a, d, out, q);
        });
        d.show();
    }

    private static void dap(Activity a, Dialog d, LinearLayout out, String q) {
        out.removeAllViews();
        KhoLoi k;
        try { k = KhoLoi.get(a); } catch (Exception x) { ghi(out, a.getString(R.string.c_err, x.getMessage()), 14); return; }
        // dán dòng lỗi: khớp thẳng với dấu hiệu, không cần đoán
        List<KhoLoi.Loi> l = k.tim(q, 3);
        if (!l.isEmpty()) { ghi(out, a.getString(R.string.h_exact), 13); for (KhoLoi.Loi x : l) the(a, d, out, x); return; }
        List<Hoi.Goi> g = k.hoi.hoi(q);
        KhoLoi.Loi biet = k.loi.get(Hoi.KHONG_BIET);
        if (Hoi.gon(q).isEmpty() || Hoi.KHONG_BIET.equals(g.get(0).ma) || g.get(0).diem < 0.08f) { the(a, d, out, biet); return; }
        if (g.get(0).diem >= k.hoi.nguong) { the(a, d, out, k.loi.get(g.get(0).ma)); return; }
        ghi(out, a.getString(R.string.h_maybe), 14);
        int n = 0;
        for (Hoi.Goi x : g) {
            if (Hoi.KHONG_BIET.equals(x.ma)) continue;
            KhoLoi.Loi y = k.loi.get(x.ma);
            Button b = Ui.secondary(a, y.ten);
            b.setOnClickListener(v -> { out.removeAllViews(); the(a, d, out, y); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, Ui.px(a, 8), 0, 0);
            out.addView(b, lp);
            if (++n == 3) break;
        }
        Button none = Ui.secondary(a, a.getString(R.string.h_none));
        none.setOnClickListener(v -> { out.removeAllViews(); the(a, d, out, biet); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.px(a, 8), 0, 0);
        out.addView(none, lp);
    }

    private static TextView ghi(LinearLayout to, String s, float sp) {
        TextView t = Ui.text(to.getContext(), sp, Ui.DIM);
        t.setText(s);
        t.setPadding(0, Ui.px(to.getContext(), 8), 0, 0);
        to.addView(t);
        return t;
    }

    /** một mục trong kho: tên, mức chắc chắn, nguyên nhân, cách sửa, nút đi tới chỗ làm */
    static void the(Activity a, Dialog d, LinearLayout to, KhoLoi.Loi l) {
        TextView t = Ui.text(a, 16, Ui.TEXT);
        t.setTypeface(Ui.MEDIUM);
        t.setText(l.ten);
        t.setPadding(0, Ui.px(a, 14), 0, 0);
        to.addView(t);
        if (l.rx != null) {
            TextView c = Ui.text(a, 12, l.hang() == 0 ? Ui.OK : l.hang() == 1 ? Ui.DIM : Ui.WARN);
            c.setText(a.getString(l.hang() == 0 ? R.string.h_sure : l.hang() == 1 ? R.string.h_usual : R.string.h_guess) + ("mọi máy".equals(l.gap) ? "" : " · " + l.gap) + " · " + l.ma);
            to.addView(c);
        }
        TextView v = Ui.text(a, 15, Ui.TEXT);
        v.setText(l.vi);
        v.setTextIsSelectable(true);
        v.setPadding(0, Ui.px(a, 6), 0, 0);
        to.addView(v);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < l.sua.size(); i++) b.append(i > 0 ? "\n" : "").append(l.sua.size() > 1 ? (i + 1) + ". " : "→ ").append(l.sua.get(i));
        TextView s = ghi(to, b.toString(), 15);
        s.setTextIsSelectable(true);
        if (l.nut.isEmpty() || !(a instanceof ToolsActivity)) return;
        ToolsActivity ta = (ToolsActivity) a;
        Button n = Ui.primary(a, a.getString("may".equals(l.nut) ? R.string.h_sys : "log".equals(l.nut) ? R.string.h_log : R.string.h_app));
        n.setOnClickListener(x -> {
            if ("may".equals(l.nut)) { if (d != null) d.dismiss(); return; }   // trợ lý mở từ chính trang Máy
            Apps2.pick(a, p -> { if (d != null) d.dismiss(); if ("log".equals(l.nut)) ta.logOf(p); else AppCheck2.app(a, p); });
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 48));
        lp.setMargins(0, Ui.px(a, 12), 0, 0);
        to.addView(n, lp);
    }

    /** trang Log: tìm lỗi đã biết trong các dòng đang hiện */
    static void docLog(Activity a, String log) {
        Tip.makeText(a, a.getString(R.string.h_reading), Tip.LENGTH_SHORT).show();
        new Thread(() -> {
            List<KhoLoi.Loi> r = null;
            try { r = KhoLoi.get(a).tim(log, 6); } catch (Exception ignored) { }
            final List<KhoLoi.Loi> l = r;
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                LinearLayout col = Ui.col(a);
                col.setPadding(Ui.px(a, 18), 0, Ui.px(a, 18), 0);
                ghi(col, a.getString(l == null || l.isEmpty() ? R.string.h_log_none : R.string.h_log_some), 13);
                if (l != null) for (KhoLoi.Loi x : l) the(a, null, col, x);
                ScrollView sv = new ScrollView(a);
                sv.addView(col);
                new AlertDialog.Builder(a).setTitle(R.string.h_explain).setView(sv).setNegativeButton(R.string.btn_close, null).show();
            });
        }, "rg-kholoi").start();
    }
}
