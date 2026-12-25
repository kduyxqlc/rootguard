package io.github.kduyxqlc.rootguard;

import android.content.Context;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Màn mở cổng root giống WebUI của Root Guard: bàn phím số riêng (ABC để gõ chữ), nhập theo bước
 * (PIN → mã 6 số nếu chế độ PIN + mã), chọn số phút. Cửa sổ app đặt FLAG_SECURE: không chụp/quay được màn này.
 * Tuỳ chọn: điền PIN bằng vân tay (Bio), mã 6 số vẫn gõ tay.
 */
final class PinPad extends FrameLayout {
    interface Listener {
        /** pin có thể null (chế độ chỉ mã), code có thể null (chế độ chỉ PIN) */
        void onSubmit(char[] pin, String code, int minutes, PinPad pad);
        void onCancel();
        /** vừa chuyển sang bước mã 6 số (có thể tự tạo mã bằng vân tay) */
        default void onCodeStep(PinPad pad) {}
    }

    private final Listener l;
    private final boolean needPin, needCode;
    private final StringBuilder val = new StringBuilder();
    private char[] pin;
    private boolean codeStep, textMode, busy, fromBio, autoCode;
    private final LinearLayout top;
    private int minutes;
    private final int[] opts;   // các lựa chọn số phút (mở từ màn công cụ thì dài hơn: làm việc lâu)
    private final TextView step, disp, msg;
    private final EditText txt;
    private final GridLayout keys;
    private Button go, abc;
    private final Button[] minBtn = new Button[4];

    PinPad(Context c, String mode, Listener l) { this(c, mode, new int[]{5, 15, 30, 60}, 15, l); }

    PinPad(Context c, String mode, int[] opts, int def, Listener l) {
        super(c);
        this.opts = opts;
        minutes = def;
        setFilterTouchesWhenObscured(true);
        this.l = l;
        needPin = !"totp".equals(mode);
        needCode = mode != null && mode.contains("totp");
        codeStep = !needPin;
        setBackgroundColor(Ui.BG);
        setClickable(true);

        ScrollView sv = new ScrollView(c);
        sv.setFillViewport(true);
        LinearLayout col = Ui.col(c);
        int p = Ui.px(c, 18);
        col.setPadding(p, p, p, p);
        sv.addView(col);
        addView(sv);

        top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Button back = Ui.chip(c, c.getString(R.string.pp_cancel));
        back.setOnClickListener(v -> { wipe(); l.onCancel(); });
        top.addView(back, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(c, 44)));
        TextView t = Ui.title(c, c.getString(R.string.pp_title), 20);
        t.setPadding(Ui.px(c, 14), 0, 0, 0);
        top.addView(t);
        col.addView(top);

        step = Ui.text(c, 14, Ui.DIM);
        step.setGravity(Gravity.CENTER);
        step.setPadding(0, Ui.px(c, 26), 0, Ui.px(c, 8));
        col.addView(step);

        disp = Ui.text(c, 30, Ui.TEXT);
        disp.setGravity(Gravity.CENTER);
        disp.setMinHeight(Ui.px(c, 64));
        disp.setBackground(Ui.round(c, Ui.CARD, 14));
        col.addView(disp, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(c, 64)));

        txt = new EditText(c);
        txt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        txt.setFilters(new InputFilter[]{new InputFilter.LengthFilter(64)});
        txt.setTextColor(Ui.TEXT);
        txt.setHintTextColor(Ui.DIM);
        txt.setBackground(Ui.round(c, Ui.CARD, 14));
        txt.setPadding(p, 0, p, 0);
        txt.setVisibility(GONE);
        txt.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        txt.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        txt.setOnEditorActionListener((v, id, ev) -> { submit(); return true; });
        col.addView(txt, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(c, 64)));

        LinearLayout mins = new LinearLayout(c);
        mins.setGravity(Gravity.CENTER);
        mins.setPadding(0, Ui.px(c, 14), 0, Ui.px(c, 4));
        for (int i = 0; i < 4; i++) {
            final int m = opts[i];
            Button b = Ui.chip(c, m < 120 ? c.getString(R.string.unit_min, m) : c.getString(R.string.unit_hour, m / 60));
            minBtn[i] = b;
            b.setOnClickListener(v -> { minutes = m; paintMins(); });
            // 44dp: vùng chạm đủ lớn (chip 30dp trước đây khó bấm)
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.px(c, 44), 1);
            lp.setMargins(Ui.px(c, 3), 0, Ui.px(c, 3), 0);
            mins.addView(b, lp);
        }
        col.addView(mins);

        msg = Ui.text(c, 14, Ui.WARN);
        msg.setGravity(Gravity.CENTER);
        msg.setPadding(0, Ui.px(c, 6), 0, Ui.px(c, 6));
        msg.setMinHeight(Ui.px(c, 40));
        col.addView(msg);

        View spacer = new View(c);
        col.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1));

        keys = new GridLayout(c);
        keys.setColumnCount(3);
        col.addView(keys, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        buildKeys();
        paintMins();
        paint();
    }

    private void buildKeys() {
        keys.removeAllViews();
        Context c = getContext();
        String[] ks = {"1", "2", "3", "4", "5", "6", "7", "8", "9", codeStep ? "" : "ABC", "0", "⌫"};
        int h = Ui.px(c, 58), m = Ui.px(c, 4);
        for (String k : ks) {
            Button b = new Button(c);
            b.setText(k);
            b.setAllCaps(false);
            b.setStateListAnimator(null);
            b.setTextColor(k.length() > 1 || "⌫".equals(k) ? Ui.DIM : Ui.TEXT);
            b.setTextSize(k.length() > 1 ? 15 : 24);
            b.setBackground(Ui.round(c, Ui.CARD2, 14));
            if (k.isEmpty()) { b.setEnabled(false); b.setVisibility(INVISIBLE); }
            if ("ABC".equals(k)) abc = b;
            b.setOnClickListener(v -> key(k));
            // hàng: FILL (mặc định GridLayout canh theo baseline, phím ABC/ô trống bị lệch so với 0 và ⌫)
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, GridLayout.FILL),
                    GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = 0;
            lp.height = h;
            lp.setMargins(m, m, m, m);
            keys.addView(b, lp);
        }
        go = new Button(c);
        go.setAllCaps(false);
        go.setStateListAnimator(null);
        go.setTextSize(17);
        go.setTextColor(0xFFFFFFFF);
        go.setBackground(Ui.round(c, Ui.RED, 14));
        go.setOnClickListener(v -> key("go"));
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, GridLayout.FILL),
                GridLayout.spec(GridLayout.UNDEFINED, 3, 1f));
        lp.width = 0;
        lp.height = h;
        lp.setMargins(m, m, m, m);
        keys.addView(go, lp);
    }

    private void key(String k) {
        if (busy) return;   // đang chờ kết quả: không gửi lần nữa
        if (textMode) { val.setLength(0); val.append(txt.getText()); }
        switch (k) {
            case "": return;
            case "⌫": if (val.length() > 0) val.setLength(val.length() - 1); break;
            case "ABC": setText(!textMode); return;
            case "go": submit(); return;
            default:
                if (val.length() < (codeStep ? 6 : 64)) val.append(k);
                if (codeStep && val.length() == 6) { paint(); submit(); return; }
        }
        if (textMode) txt.setText(val);
        paint();
    }

    private void setText(boolean on) {
        textMode = on;
        InputMethodManager imm = getContext().getSystemService(InputMethodManager.class);
        if (on) {
            disp.setVisibility(GONE);
            txt.setVisibility(VISIBLE);
            txt.setText(val);
            txt.setSelection(txt.length());
            txt.requestFocus();
            if (imm != null) imm.showSoftInput(txt, 0);
        } else {
            val.setLength(0);
            val.append(txt.getText());
            if (imm != null) imm.hideSoftInputFromWindow(txt.getWindowToken(), 0);
            txt.setVisibility(GONE);
            disp.setVisibility(VISIBLE);
        }
        if (abc != null) abc.setText(on ? "123" : "ABC");
        paint();
    }

    private void paint() {
        Context c = getContext();
        step.setText(c.getString(codeStep ? (needPin ? R.string.pp_step2 : R.string.pp_code)
                : (needCode ? R.string.pp_step1 : R.string.pp_pin)));
        txt.setHint(c.getString(R.string.pp_hint));
        if (val.length() == 0) { disp.setTextColor(Ui.DIM); disp.setText(codeStep ? "······" : "PIN"); }
        else if (codeStep) { disp.setTextColor(Ui.TEXT); StringBuilder s = new StringBuilder(val); while (s.length() < 6) s.append('·'); disp.setText(s); }
        else { disp.setTextColor(Ui.TEXT); StringBuilder s = new StringBuilder(); for (int i = 0; i < Math.min(val.length(), 14); i++) s.append("● "); disp.setText(s.toString().trim()); }
        go.setText(c.getString(!codeStep && needCode ? R.string.pp_next : R.string.pp_open));
        go.setEnabled(codeStep ? val.length() == 6 : val.length() > 0);
        go.setAlpha(go.isEnabled() ? 1f : 0.4f);
    }

    private void paintMins() {
        for (int i = 0; i < 4; i++) minBtn[i].setTextColor(opts[i] == minutes ? Ui.RED : Ui.TEXT);
    }

    private void submit() {
        if (busy) return;
        if (textMode) { val.setLength(0); val.append(txt.getText()); setText(false); }
        // phím Xong của bàn phím hệ thống gọi thẳng vào đây: không gửi PIN rỗng / mã thiếu số
        if (codeStep ? val.length() != 6 : val.length() == 0) { paint(); return; }
        if (!codeStep) {
            for (int i = 0; i < val.length(); i++) if (val.charAt(i) == ' ') { msg.setText(getContext().getString(R.string.pp_nospace)); return; }
                else if (val.charAt(i) > 0x7e) { msg.setTextColor(Ui.WARN); msg.setText(getContext().getString(R.string.pp_ascii)); return; }
            pin = new char[val.length()];
            val.getChars(0, val.length(), pin, 0);
            clearVal();
            if (needCode) { codeStep = true; msg.setText(""); buildKeys(); paint(); l.onCodeStep(this); return; }
            send(null);
        } else {
            String code = val.toString();
            clearVal();
            send(code);
        }
    }

    private void send(String code) {
        msg.setTextColor(Ui.DIM);
        msg.setText(getContext().getString(R.string.pp_checking));
        busy = true;
        go.setEnabled(false);
        go.setAlpha(0.4f);
        l.onSubmit(pin, code, minutes, this);
    }

    /** gọi từ luồng giao diện sau khi có kết quả sai: quay lại bước đầu */
    void showError(String s) {
        busy = false;
        wipe();
        codeStep = !needPin;
        msg.setTextColor(Ui.WARN);
        msg.setText(s);
        buildKeys();
        paint();
    }

    /** thêm nút Vân tay ở hàng trên (chỉ khi đã lưu PIN) */
    void enableBio(Runnable onTap) {
        Context c = getContext();
        View sp = new View(c);
        top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1));
        Button f = Ui.chip(c, c.getString(R.string.pp_finger));
        f.setOnClickListener(v -> { if (!busy) onTap.run(); });
        top.addView(f, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(c, 44)));
    }

    /** PIN lấy từ vân tay: chế độ PIN gửi luôn, PIN + mã chuyển sang bước mã. Mảng p do PinPad giữ và xoá. */
    void usePin(char[] p) {
        if (busy || codeStep || p == null || p.length == 0) { if (p != null) java.util.Arrays.fill(p, '\0'); return; }
        clearVal();
        if (pin != null) java.util.Arrays.fill(pin, '\0');
        pin = p;
        fromBio = true;
        if (needCode) { codeStep = true; msg.setTextColor(Ui.DIM); msg.setText(getContext().getString(R.string.pp_bio_ok)); buildKeys(); paint(); l.onCodeStep(this); return; }
        send(null);
    }

    /** đã có PIN (bước mã) hoặc chế độ không cần PIN */
    boolean hasPin() { return !needPin || pin != null; }

    boolean isCodeStep() { return codeStep; }

    boolean isBusy() { return busy; }

    /** mã 6 số do app tạo (vân tay): gửi luôn. p: PIN từ vân tay (PinPad giữ và xoá) hoặc null nếu đã có / không cần. */
    void useAuto(char[] p, String code) {
        boolean okPin = p != null || hasPin();
        if (busy || code == null || !okPin) { if (p != null) java.util.Arrays.fill(p, '\0'); return; }
        clearVal();
        if (p != null) {
            if (pin != null) java.util.Arrays.fill(pin, '\0');
            pin = p;
            fromBio = true;
        }
        if (!codeStep) { codeStep = true; buildKeys(); }
        autoCode = true;
        val.append(code);
        paint();
        clearVal();
        send(code);
    }

    /** mã vừa gửi do app tự tạo */
    boolean codeFromAuto() { return autoCode; }

    /** PIN vừa gửi lấy từ vân tay (không phải gõ tay) */
    boolean pinFromBio() { return fromBio; }

    void setMessage(String s) { msg.setTextColor(Ui.WARN); msg.setText(s); }

    private void clearVal() {
        for (int i = 0; i < val.length(); i++) val.setCharAt(i, '\0');
        val.setLength(0);
        txt.setText("");
    }

    void wipe() {
        clearVal();
        if (pin != null) java.util.Arrays.fill(pin, '\0');
        pin = null;
        fromBio = false;
        autoCode = false;
    }

    /** chống tapjacking: app khác phủ lớp trong suốt lên bàn phím PIN -> bỏ chạm, báo một lần */
    private boolean warnedObscured;
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        int f = e.getFlags();
        boolean obscured = (f & android.view.MotionEvent.FLAG_WINDOW_IS_OBSCURED) != 0
                || (android.os.Build.VERSION.SDK_INT >= 29 && (f & android.view.MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED) != 0);
        if (obscured) {
            if (!warnedObscured) {
                warnedObscured = true;
                Tip.makeText(getContext(), R.string.pin_obscured, Tip.LENGTH_LONG).show();
            }
            return true;
        }
        return super.dispatchTouchEvent(e);
    }
}
