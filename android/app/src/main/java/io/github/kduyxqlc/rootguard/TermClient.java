package io.github.kduyxqlc.rootguard;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.inputmethod.InputMethodManager;
import com.termux.terminal.TerminalSession;
import com.termux.terminal.TerminalSessionClient;
import com.termux.view.TerminalView;
import com.termux.view.TerminalViewClient;

/** Nối TerminalView/TerminalSession của Termux với màn hình của app. */
final class TermClient implements TerminalSessionClient, TerminalViewClient {
    interface Host { void onSessionEnded(TerminalSession s); void onOutput(TerminalSession s); default void onJobTitle(TerminalSession s, String cmd) { }
        /** shell vừa in dấu nhắc, lệnh trước thoát với mã code */
        default void onPrompt(TerminalSession s, int code) { }
        /** phiên này vào shell root */
        default void onRootShell(TerminalSession s) { } }

    private final Context ctx;
    private final Host host;
    TerminalView view;
    boolean ctrl, alt;
    private int textSize;
    Runnable onModifiersChanged;

    TermClient(Context ctx, Host host, int textSize) { this.ctx = ctx; this.host = host; this.textSize = textSize; }

    /** PID thật của shell: 0 = chưa chạy, -1 = đã thoát. kill() với 0 hay số âm là giết cả nhóm tiến trình */
    static boolean killable(int pid) { return pid > 1; }

    // ---- TerminalSessionClient ----
    /** thẻ chạy nền không được cuộn hay vẽ lại thẻ đang xem */
    private boolean mine(TerminalSession s) { return view != null && view.getCurrentSession() == s; }
    @Override public void onTextChanged(TerminalSession s) { if (mine(s)) view.onScreenUpdated(); host.onOutput(s); }
    /** rguard gõ trong terminal báo "có việc vừa chạy" bằng tiêu đề cửa sổ (chuỗi thoát chuẩn): trang app nối vào xem cùng một đầu ra */
    static String jobTitle(String t) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("rgjob [0-9]{1,12} (rguard [ -~]{1,200})").matcher(t == null ? "" : t);
        return m.matches() ? m.group(1) : null;   // nơi nhận tự kiểm Job.fits
    }
    @Override public void onTitleChanged(TerminalSession s) {
        String t = s.getTitle(), c = jobTitle(t);
        if (c != null) host.onJobTitle(s, c);
        else if ("rgroot".equals(t)) host.onRootShell(s);
        else if (t != null && t.matches("rgrc [0-9]{1,3} [0-9]{1,6}")) host.onPrompt(s, Integer.parseInt(t.split(" ")[1]));   // số sau là ngẫu nhiên: Termux chỉ báo khi tiêu đề đổi
    }
    @Override public void onSessionFinished(TerminalSession s) { host.onSessionEnded(s); }
    @Override public void onCopyTextToClipboard(TerminalSession s, String text) {
        ClipboardManager cm = ctx.getSystemService(ClipboardManager.class);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("terminal", text));
        if (onCopied != null) onCopied.run();
    }
    /** sau khi sao chép chữ đã bôi đen (MainActivity hiện "Đã sao chép") */
    Runnable onCopied;
    void setTextSize(int px) { textSize = px; }
    @Override public void onPasteTextFromClipboard(TerminalSession s) {
        ClipboardManager cm = ctx.getSystemService(ClipboardManager.class);
        if (cm == null || !cm.hasPrimaryClip() || s == null) return;
        ClipData clip = cm.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) return;
        CharSequence t = clip.getItemAt(0).coerceToText(ctx);
        if (t == null || t.length() == 0 || s.getEmulator() == null) return;
        String x = t.toString();
        // shell kiểu cũ chạy ngay từng dòng vừa dán: cho xem trước. bash mới tự gom lại, chờ bấm Enter
        if (runsNow(x, s.getEmulator().isBracketedPaste()) && ctx instanceof android.app.Activity) {
            android.app.Activity a = (android.app.Activity) ctx;
            int n = x.trim().split("\\r\\n|\\r|\\n").length;
            Ui.show(a, new android.app.AlertDialog.Builder(a).setTitle(a.getString(R.string.tt_paste_title, n))
                    .setMessage(x.length() > 1500 ? x.substring(0, 1500) + "…" : x)
                    .setNegativeButton(R.string.btn_cancel, null)
                    .setPositiveButton(R.string.key_paste, (d, w) -> paste(s, x)));
        } else paste(s, x);
    }
    static boolean runsNow(String t, boolean bracketed) { return !bracketed && (t.indexOf('\n') >= 0 || t.indexOf('\r') >= 0); }
    private void paste(TerminalSession s, String x) {
        if (s.getEmulator() == null || !s.isRunning() || Sessions.I.locked(Sessions.I.find(s))) return;   // cổng có thể đóng lúc đang hỏi
        if (mine(s)) { view.imeReset(); view.toBottom(); }
        s.getEmulator().paste(x);
    }

    private long copyTold;
    /** chương trình trong terminal tự ghi bộ nhớ tạm (OSC 52): chỉ khi người dùng đã bật trong Cài đặt */
    @Override public void onProgramCopy(TerminalSession s, String text) {
        if (!mine(s) || text == null || text.isEmpty()) return;
        if (TermTheme.prefs(ctx).getBoolean(TermTheme.COPY, false)) { onCopyTextToClipboard(s, text); return; }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - copyTold < 60000 && copyTold != 0) return;   // chương trình gửi liên tục thì chỉ báo một lần mỗi phút
        copyTold = now;
        Tip.makeText(ctx, ctx.getString(R.string.tt_copy_blocked), Tip.LENGTH_LONG).show();
    }
    private long bell;
    private android.media.ToneGenerator tone;
    void release() { if (tone != null) { tone.release(); tone = null; } }
    /** chuông (vd bấm TAB mà không có gì để điền): rung nhẹ, bíp nếu bật; theo mức rung và âm lượng của máy */
    @Override public void onBell(TerminalSession s) {
        long now = android.os.SystemClock.uptimeMillis();
        if (!mine(s) || !view.isShown() || now - bell < 300) return;
        bell = now;
        android.content.SharedPreferences p = TermTheme.prefs(ctx);
        if (p.getBoolean(TermTheme.RUNG, true)) view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        if (p.getBoolean(TermTheme.BIP, false)) try {
            if (tone == null) tone = new android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 60);
            tone.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 80);
        } catch (RuntimeException ignored) { }   // máy hết kênh âm thanh
    }
    @Override public void onColorsChanged(TerminalSession s) { if (mine(s)) view.invalidate(); }
    @Override public void onTerminalCursorStateChange(boolean state) {}
    @Override public void setTerminalShellPid(TerminalSession s, int pid) {}
    @Override public boolean hasLogLevelDebug() { return false; }
    @Override public boolean hasLogLevelVerbose() { return false; }
    @Override public Integer getTerminalCursorStyle() { return 0; }

    // ---- TerminalViewClient ----
    @Override public float onScale(float scale) {
        if (scale < 0.9f || scale > 1.1f) {
            float d = ctx.getResources().getDisplayMetrics().scaledDensity;
            int sp = Math.max(8, Math.min(28, Math.round(textSize / d) + (scale > 1f ? 1 : -1)));
            textSize = (int) (sp * d);
            if (view != null) view.setTextSize(textSize);
            TermTheme.prefs(ctx).edit().putInt("term_sp", sp).apply();   // lần sau mở vẫn cỡ này
            return 1.0f;
        }
        return scale;
    }
    @Override public void onSingleTapUp(MotionEvent e) {
        if (view == null) return;
        if (tapLink(e)) return;
        view.requestFocus();
        InputMethodManager imm = ctx.getSystemService(InputMethodManager.class);
        if (imm != null) imm.showSoftInput(view, 0);
    }
    /** chạm vào liên kết http(s): hiện đủ địa chỉ rồi hỏi, không tự mở */
    private boolean tapLink(MotionEvent e) {
        if (!(ctx instanceof android.app.Activity) || view.mEmulator == null || view.mEmulator.isMouseTrackingActive()) return false;
        int[] at = view.getColumnAndRow(e, true);
        com.termux.terminal.RgText t = com.termux.terminal.RgText.at(view.mEmulator, at[1]);
        String u = t == null ? null : t.urlAt(at[1], at[0]);
        if (u == null) return false;
        android.app.Activity a = (android.app.Activity) ctx;
        Ui.show(a, new android.app.AlertDialog.Builder(a).setTitle(R.string.tt_link).setMessage(u)
                .setNegativeButton(R.string.btn_cancel, null)
                .setNeutralButton(R.string.copy_text, (d, w) -> onCopyTextToClipboard(view.getCurrentSession(), u))
                .setPositiveButton(R.string.tt_link_open, (d, w) -> {
                    try { a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u))); }
                    catch (RuntimeException x) { Tip.makeText(a, a.getString(R.string.tt_link_none), Tip.LENGTH_LONG).show(); }
                }));
        return true;
    }
    @Override public boolean shouldBackButtonBeMappedToEscape() { return false; }
    @Override public boolean shouldEnforceCharBasedInput() { return true; }
    @Override public boolean shouldUseCtrlSpaceWorkaround() { return false; }
    @Override public boolean isTerminalViewSelected() { return true; }
    @Override public void copyModeChanged(boolean copyMode) {}
    @Override public boolean onKeyDown(int keyCode, KeyEvent e, TerminalSession s) { return false; }
    @Override public boolean onKeyUp(int keyCode, KeyEvent e) { return false; }
    @Override public boolean onLongPress(MotionEvent e) { return false; }
    @Override public boolean readControlKey() { return ctrl; }
    @Override public boolean readAltKey() { return alt; }
    @Override public boolean readShiftKey() { return false; }
    @Override public boolean readFnKey() { return false; }
    @Override public boolean onCodePoint(int codePoint, boolean ctrlDown, TerminalSession s) {
        // CTRL/ALT trên hàng phím phụ chỉ áp dụng cho một phím
        if (ctrl || alt) { ctrl = false; alt = false; if (onModifiersChanged != null) onModifiersChanged.run(); }
        return false;
    }
    Runnable onEmulatorReady;
    @Override public void onEmulatorSet() { if (onEmulatorReady != null) onEmulatorReady.run(); }

    /** dòng con trỏ trông như dấu nhắc shell (root:~# , $ , % , >): shell đã sẵn sàng nhận lệnh */
    /** dòng này là dấu nhắc của shell, có thể kèm chữ đang gõ dở ("root:~# rgu") */
    static boolean hasPrompt(String line) {
        return line != null && (looksLikePrompt(line) || line.matches("^[^\\s]{0,40}[:@ ]?[^#$]{0,120}[#$] .*") && !line.startsWith("["));
    }
    static boolean looksLikePrompt(String line) {
        if (line == null) return false;
        String t = line.trim();
        if (t.isEmpty()) return false;
        char c = t.charAt(t.length() - 1);
        return c == '#' || c == '$' || c == '%' || c == '>';
    }

    // ---- nhật ký (bỏ qua) ----
    @Override public void logError(String tag, String m) {}
    @Override public void logWarn(String tag, String m) {}
    @Override public void logInfo(String tag, String m) {}
    @Override public void logDebug(String tag, String m) {}
    @Override public void logVerbose(String tag, String m) {}
    @Override public void logStackTraceWithMessage(String tag, String m, Exception e) {}
    @Override public void logStackTrace(String tag, Exception e) {}
}
