package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Arrays;
import java.util.Map;

/**
 * Thẻ "Mã 6 số tự động" ở Trang chủ: nạp khoá TOTP từ Root Guard / tạo khoá mới, hiện mã, sao lưu và khôi phục tệp
 * .rgbak (mã hoá bằng mật khẩu), xoá. Tách khỏi MainActivity cho gọn; MainActivity chỉ gọi addCard() và onResult().
 */
final class TotpUi {
    static final int REQ_SAVE = 0x7031, REQ_OPEN = 0x7032;

    private final Activity a;
    private final Runnable refresh;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private android.os.CancellationSignal cancel;
    /** bản mã tệp sao lưu chờ người dùng chọn nơi lưu (chỉ bản mã, không có bí mật dạng rõ) */
    private byte[] pendingSave;

    TotpUi(Activity a, Runnable refresh) {
        this.a = a;
        this.refresh = refresh;
    }

    private String S(int id, Object... x) { return x.length == 0 ? a.getString(id) : a.getString(id, x); }

    private void toast(String s) { Toast.makeText(a, s, Toast.LENGTH_LONG).show(); }

    private AlertDialog secure(AlertDialog d) {
        MainActivity.secure(d.getWindow());
        return d;
    }

    private static void bg(Runnable r) { new Thread(r, "rg-totp").start(); }

    void cancel() {
        if (cancel != null) { cancel.cancel(); cancel = null; }
    }

    // ---------- thẻ ở Trang chủ ----------
    /** chạm gợi ý "chưa bật cổng root" (MainActivity gán: chạy rguard sugate setup trong terminal) */
    Runnable setupGate;

    void addCard(LinearLayout parent, Map<String, String> g, String state, String mode) {
        boolean stored = TotpVault.stored(a);
        LinearLayout c = Ui.card(a);
        c.addView(Ui.title(a, S(R.string.totp_title), 16));
        TextView t = Ui.text(a, 13, Ui.DIM);
        StringBuilder s = new StringBuilder();
        final int bs = Bio.status(a);
        boolean bio = bs == Bio.OK;
        if (stored) {
            long at = TotpVault.savedAt(a);
            s.append(S(R.string.totp_state_saved));
            if (at > 0) s.append(' ').append(S(R.string.totp_saved_at, DateFormat.format("HH:mm dd/MM/yyyy", at)));
            if (!mode.contains("totp")) s.append('\n').append(S(R.string.totp_state_pinmode));
        } else if ("off".equals(state)) s.append(S(R.string.totp_state_off));
        else if (mode.contains("totp")) s.append(S(R.string.totp_state_none));
        else s.append(S(R.string.totp_state_offer));
        t.setText(s);
        t.setPadding(0, Ui.px(a, 4), 0, 0);
        c.addView(t);
        if (stored && TotpVault.bad(a)) {
            TextView w = Ui.text(a, 13, Ui.WARN);
            w.setText(S(R.string.totp_state_bad));
            w.setPadding(0, Ui.px(a, 6), 0, 0);
            c.addView(w);
        }
        // công tắc luôn hiện; thiếu điều kiện thì mờ + một dòng nói thiếu gì, chạm để tới chỗ sửa
        String miss = null;
        Runnable fix = null;
        if (bs == Bio.OLD_ANDROID || bs == Bio.NO_HARDWARE) miss = Bio.missing(a, bs);
        else if ("off".equals(state) && !stored) { miss = S(R.string.need_gate); fix = setupGate; }
        else if (!bio) { miss = Bio.missing(a, bs); if (Bio.fixIntent(bs) != null) fix = () -> Bio.openFix(a, bs); }
        else if (!stored) {
            miss = S(mode.contains("totp") ? R.string.totp_need_key_mode : R.string.totp_need_key);
            fix = () -> manageDialog(g, mode);
        }
        LinearLayout box = Ui.toggle(a, S(R.string.totp_toggle), TotpVault.wanted(a), miss, fix, (v, on) -> TotpVault.setWanted(a, on));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.px(a, 6), 0, 0);
        c.addView(box, lp);
        LinearLayout row = new LinearLayout(a);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 44));
        rl.setMargins(0, Ui.px(a, 10), 0, 0);
        if (stored && bio) {
            Button show = Ui.secondary(a, S(R.string.totp_btn_show));
            show.setOnClickListener(v -> showCode());
            row.addView(show, new LinearLayout.LayoutParams(0, Ui.px(a, 44), 1));
        }
        Button manage = !stored && bio && mode.contains("totp") ? Ui.primary(a, S(R.string.totp_btn_manage)) : Ui.secondary(a, S(R.string.totp_btn_manage));
        manage.setOnClickListener(v -> manageDialog(g, mode));
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(0, Ui.px(a, 44), 1);
        if (row.getChildCount() > 0) ml.setMargins(Ui.px(a, 8), 0, 0, 0);
        row.addView(manage, ml);
        c.addView(row, rl);
        parent.addView(c, Ui.cardLp(a));
    }

    // ---------- danh sách việc ----------
    AlertDialog manageDialog(Map<String, String> g, String mode) {
        final boolean stored = TotpVault.stored(a), bio = Bio.available(a);
        java.util.ArrayList<String> names = new java.util.ArrayList<>();
        java.util.ArrayList<Runnable> acts = new java.util.ArrayList<>();
        if (bio) {
            names.add(S(R.string.totp_act_import)); acts.add(this::importKey);
            names.add(S(R.string.totp_act_new)); acts.add(() -> newKeyDialog(mode));
        }
        if (stored && bio) { names.add(S(R.string.totp_act_backup)); acts.add(this::backupDialog); }
        if (bio) { names.add(S(R.string.totp_act_restore)); acts.add(this::pickRestore); }
        if (stored) { names.add(S(R.string.totp_act_delete)); acts.add(this::deleteDialog); }
        LinearLayout col = Ui.col(a);
        int p = Ui.px(a, 20);
        col.setPadding(p, Ui.px(a, 4), p, 0);
        TextView info = Ui.text(a, 13, Ui.DIM);
        String maint = g == null ? "" : g.getOrDefault("maint", "");
        info.setText(S(R.string.totp_manage_info) + (maint.startsWith("MO") ? "" : "\n" + S(R.string.totp_need_maint_hint)));
        col.addView(info);
        AlertDialog[] dd = new AlertDialog[1];
        for (int i = 0; i < names.size(); i++) {
            final Runnable r = acts.get(i);
            Button b = Ui.secondary(a, names.get(i));
            b.setOnClickListener(v -> { dd[0].dismiss(); r.run(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 48));
            lp.setMargins(0, Ui.px(a, 8), 0, 0);
            col.addView(b, lp);
        }
        dd[0] = new AlertDialog.Builder(a).setTitle(S(R.string.totp_title)).setView(col)
                .setNegativeButton(S(R.string.btn_close), null).create();
        secure(dd[0]).show();
        return dd[0];
    }

    // ---------- nạp khoá đang dùng từ Root Guard (cần root + bảo trì) ----------
    void importKey() {
        toast(S(R.string.totp_loading));
        bg(() -> {
            Gate.TotpKey k = Gate.totpExport();
            ui.post(() -> {
                if (a.isFinishing() || a.isDestroyed()) { if (k.key != null) Arrays.fill(k.key, (byte) 0); return; }
                if (k.key == null) { toast(errText(k.err)); return; }
                storeKey(k.key, k.mode, R.string.totp_imported);
            });
        });
    }

    private String errText(String err) {
        if ("noroot".equals(err)) return S(R.string.totp_err_noroot);
        if ("maint".equals(err)) return S(R.string.totp_err_maint);
        if ("nokey".equals(err)) return S(R.string.totp_err_nokey);
        return S(R.string.totp_err_other, err == null ? "?" : err);
    }

    /** lưu vào Keystore (một lần vân tay), xoá key, rồi gợi ý sao lưu */
    private void storeKey(byte[] key, String mode, int okMsg) {
        cancel();
        cancel = TotpVault.store(a, key, mode, err -> {
            cancel = null;
            if (a.isFinishing() || a.isDestroyed()) return;
            if (err != null) { toast(err); refresh.run(); return; }
            refresh.run();
            secure(new AlertDialog.Builder(a).setTitle(S(okMsg)).setMessage(S(R.string.totp_suggest_backup))
                    .setPositiveButton(S(R.string.totp_act_backup), (d, w) -> backupDialog())
                    .setNegativeButton(S(R.string.totp_later), null).create()).show();
        });
        Arrays.fill(key, (byte) 0);
    }

    // ---------- tạo khoá mới: rguard sugate totp-new -> lưu -> totp-confirm bằng mã app tạo ----------
    AlertDialog newKeyDialog(String mode) {
        AlertDialog d = new AlertDialog.Builder(a).setTitle(S(R.string.totp_act_new))
                .setMessage(S(mode.contains("totp") ? R.string.totp_new_warn_replace : R.string.totp_new_warn))
                .setNegativeButton(S(R.string.btn_cancel), null)
                .setPositiveButton(S(R.string.totp_new_go), (x, y) -> newKey()).create();
        secure(d).show();
        return d;
    }

    private void newKey() {
        toast(S(R.string.totp_loading));
        bg(() -> {
            Gate.TotpKey k = Gate.totpNew();
            ui.post(() -> {
                if (a.isFinishing() || a.isDestroyed()) { if (k.key != null) Arrays.fill(k.key, (byte) 0); return; }
                if (k.key == null) { toast(errText(k.err)); return; }
                // khoá mới đã ghi vào cổng (chế độ PIN tạm thời): lưu vào app, rồi xác nhận bằng mã do app tạo
                final byte[] mine = k.key.clone();
                Arrays.fill(k.key, (byte) 0);
                cancel();
                cancel = TotpVault.store(a, mine, null, err -> {
                    cancel = null;
                    if (err != null) {
                        Arrays.fill(mine, (byte) 0);
                        toast(S(R.string.totp_new_store_fail, err));
                        return;
                    }
                    final long step = Totp.stepAt(System.currentTimeMillis());
                    final String code = Totp.fmt(Totp.code(mine, step));
                    Arrays.fill(mine, (byte) 0);
                    bg(() -> {
                        String r = Gate.totpConfirm(code);
                        boolean ok = r != null && r.startsWith("OK");
                        if (ok) Gate.syncAsRoot();
                        ui.post(() -> {
                            if (a.isFinishing() || a.isDestroyed()) return;
                            if (ok) {
                                String m = r.substring(2).trim();
                                TotpVault.setMode(a, m);
                                refresh.run();
                                secure(new AlertDialog.Builder(a).setTitle(S(R.string.totp_new_done, m))
                                        .setMessage(S(R.string.totp_suggest_backup))
                                        .setPositiveButton(S(R.string.totp_act_backup), (d, w) -> backupDialog())
                                        .setNegativeButton(S(R.string.totp_later), null).create()).show();
                            } else toast(S(R.string.totp_new_confirm_fail, r == null ? "noroot" : r));
                        });
                    });
                });
            });
        });
    }

    // ---------- hiện mã 6 số (để gõ ở nơi khác, vd APatch > RootGuardK > Điều khiển) ----------
    void showCode() {
        cancel();
        cancel = TotpVault.unlock(a, false, S(R.string.totp_bio_show), (pin, key, err) -> {
            cancel = null;
            if (pin != null) Arrays.fill(pin, '\0');
            if (key == null) { if (err != null) toast(err); refresh.run(); return; }
            long now = System.currentTimeMillis(), step = Totp.stepAt(now);
            String code = Totp.fmt(Totp.code(key, step));
            Arrays.fill(key, (byte) 0);
            // mã có thể được dùng ở nơi khác: lần tự mở cổng sau tránh bước này (nhân không nhận lại bước đã dùng)
            TotpVault.noteStep(a, step);
            if (a.isFinishing() || a.isDestroyed()) return;
            showCodeDialog(code, step);
        });
    }

    AlertDialog showCodeDialog(String code, long step) {
        LinearLayout col = Ui.col(a);
        int p = Ui.px(a, 20);
        col.setPadding(p, Ui.px(a, 8), p, 0);
        TextView big = Ui.title(a, code.substring(0, 3) + " " + code.substring(3), 40);
        big.setGravity(android.view.Gravity.CENTER);
        big.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        col.addView(big);
        TextView left = Ui.text(a, 14, Ui.DIM);
        left.setGravity(android.view.Gravity.CENTER);
        col.addView(left);
        TextView note = Ui.text(a, 13, Ui.DIM);
        note.setText(S(R.string.totp_show_note));
        note.setPadding(0, Ui.px(a, 12), 0, 0);
        col.addView(note);
        AlertDialog d = new AlertDialog.Builder(a).setTitle(S(R.string.totp_btn_show)).setView(col)
                .setPositiveButton(S(R.string.btn_close), null).create();
        Runnable tick = new Runnable() {
            @Override public void run() {
                long now = System.currentTimeMillis();
                if (Totp.stepAt(now) != step) {
                    big.setTextColor(Ui.DIM);
                    left.setText(S(R.string.totp_show_expired));
                    return;
                }
                left.setText(S(R.string.totp_show_left, Totp.secondsLeft(now)));
                if (d.isShowing()) ui.postDelayed(this, 1000);
            }
        };
        d.setOnShowListener(x -> tick.run());
        d.setOnDismissListener(x -> { ui.removeCallbacks(tick); big.setText(""); });
        secure(d).show();
        return d;
    }

    // ---------- xoá ----------
    AlertDialog deleteDialog() {
        AlertDialog d = new AlertDialog.Builder(a).setTitle(S(R.string.totp_act_delete)).setMessage(S(R.string.totp_delete_warn))
                .setNegativeButton(S(R.string.btn_cancel), null)
                .setPositiveButton(S(R.string.totp_delete_go), (x, y) -> { TotpVault.forget(a); refresh.run(); }).create();
        secure(d).show();
        return d;
    }

    // ---------- sao lưu ----------
    /** ô mật khẩu (ẩn ký tự, không tự điền, không gợi ý) */
    private EditText passField(int hint) {
        EditText e = new EditText(a);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setTypeface(android.graphics.Typeface.DEFAULT);   // ô mật khẩu mặc định dùng phông đơn cách
        e.setHint(S(hint));
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(Ui.DIM);
        e.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        e.setMinHeight(Ui.px(a, 48));
        return e;
    }

    private static char[] take(EditText e) {
        Editable t = e.getText();
        char[] c = new char[t.length()];
        t.getChars(0, t.length(), c, 0);
        return c;
    }

    /** xoá chữ trong ô (Editable ghi đè được) */
    private static void wipe(EditText e) {
        Editable t = e.getText();
        for (int i = 0; i < t.length(); i++) t.replace(i, i + 1, "\0");
        t.clear();
    }

    AlertDialog backupDialog() {
        if (!TotpVault.stored(a)) { toast(S(R.string.totp_err_nostored)); return null; }
        LinearLayout col = Ui.col(a);
        int p = Ui.px(a, 20);
        col.setPadding(p, Ui.px(a, 4), p, 0);
        TextView info = Ui.text(a, 13, Ui.DIM);
        info.setText(S(R.string.totp_backup_info));
        col.addView(info);
        EditText p1 = passField(R.string.totp_pass), p2 = passField(R.string.totp_pass2);
        col.addView(p1);
        col.addView(p2);
        TextView hint = Ui.text(a, 13, Ui.DIM);
        hint.setText(S(R.string.totp_pass_min, Backup.MIN_PASS));
        col.addView(hint);
        CheckBox withPin = new CheckBox(a);
        withPin.setText(S(R.string.totp_backup_pin));
        withPin.setTextColor(Ui.TEXT);
        withPin.setMinHeight(Ui.px(a, 48));
        withPin.setChecked(false);
        if (Bio.enrolled(a)) col.addView(withPin);
        TextWatcher tw = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                int n = Backup.strength(p1.getText());
                int[] names = {R.string.totp_pass_min, R.string.totp_pass_weak, R.string.totp_pass_ok, R.string.totp_pass_strong};
                hint.setText(n == 0 ? S(R.string.totp_pass_min, Backup.MIN_PASS) : S(names[n]));
                hint.setTextColor(n <= 1 ? Ui.WARN : n == 2 ? Ui.TEXT : Ui.OK);
                if (p2.length() > 0 && !p2.getText().toString().equals(p1.getText().toString())) {
                    hint.setText(S(R.string.totp_pass_mismatch));
                    hint.setTextColor(Ui.WARN);
                }
            }
        };
        p1.addTextChangedListener(tw);
        p2.addTextChangedListener(tw);
        AlertDialog d = new AlertDialog.Builder(a).setTitle(S(R.string.totp_act_backup)).setView(col)
                .setNegativeButton(S(R.string.btn_cancel), null)
                .setPositiveButton(S(R.string.totp_backup_go), null).create();
        d.setOnDismissListener(x -> { wipe(p1); wipe(p2); });
        secure(d).show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            char[] a1 = take(p1), a2 = take(p2);
            boolean same = Arrays.equals(a1, a2);
            Arrays.fill(a2, '\0');
            if (a1.length < Backup.MIN_PASS || !same) {
                Arrays.fill(a1, '\0');
                hint.setText(!same ? S(R.string.totp_pass_mismatch) : S(R.string.totp_pass_min, Backup.MIN_PASS));
                hint.setTextColor(Ui.WARN);
                return;
            }
            boolean pin = withPin.isChecked() && Bio.enrolled(a);
            d.dismiss();
            backupWithPass(a1, pin);
        });
        return d;
    }

    /** vân tay -> mã hoá (luồng nền) -> chọn nơi lưu. pass bị xoá ở đây. */
    private void backupWithPass(char[] pass, boolean withPin) {
        cancel();
        cancel = TotpVault.unlock(a, withPin, S(R.string.totp_bio_backup), (pin, key, err) -> {
            cancel = null;
            if (key == null || (withPin && pin == null)) {
                Arrays.fill(pass, '\0');
                if (pin != null) Arrays.fill(pin, '\0');
                if (key != null) Arrays.fill(key, (byte) 0);
                if (err != null) toast(err);
                return;
            }
            Backup.Data dt = new Backup.Data();
            dt.key = key;
            dt.pin = pin;
            dt.mode = TotpVault.mode(a);
            toast(S(R.string.totp_working));
            bg(() -> {
                byte[] out = null;
                String e = null;
                try {
                    out = Backup.encrypt(dt, pass);
                } catch (Exception ex) {
                    e = ex.getClass().getSimpleName();
                } finally {
                    dt.wipe();
                    Arrays.fill(pass, '\0');
                }
                final byte[] f = out;
                final String fe = e;
                ui.post(() -> {
                    if (f == null) { toast(S(R.string.totp_err_other, fe)); return; }
                    pendingSave = f;
                    Intent it = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType(Backup.MIME).putExtra(Intent.EXTRA_TITLE, Backup.fileName(System.currentTimeMillis()));
                    downloads(it);
                    try {
                        a.startActivityForResult(it, REQ_SAVE);
                    } catch (Exception ex) {
                        pendingSave = null;
                        toast(S(R.string.totp_err_picker));
                    }
                });
            });
        });
    }

    private static void downloads(Intent it) {
        try {
            it.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                    android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download"));
        } catch (Exception ignored) {
        }
    }

    // ---------- khôi phục ----------
    void pickRestore() {
        Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        downloads(it);
        try {
            a.startActivityForResult(it, REQ_OPEN);
        } catch (Exception e) {
            toast(S(R.string.totp_err_picker));
        }
    }

    /** MainActivity.onActivityResult chuyển vào đây; trả true nếu là của thẻ này */
    boolean onResult(int req, int res, Intent data) {
        if (req != REQ_SAVE && req != REQ_OPEN) return false;
        Uri u = res == Activity.RESULT_OK && data != null ? data.getData() : null;
        if (req == REQ_SAVE) {
            final byte[] f = pendingSave;
            pendingSave = null;
            if (f == null) return true;
            if (u == null) { toast(S(R.string.totp_backup_cancel)); return true; }
            bg(() -> {
                boolean ok;
                try (java.io.OutputStream o = a.getContentResolver().openOutputStream(u, "wt")) {
                    o.write(f);
                    ok = true;
                } catch (Exception e) {
                    ok = false;
                }
                final boolean fok = ok;
                ui.post(() -> {
                    if (!fok) { toast(S(R.string.totp_err_write)); return; }
                    secure(new AlertDialog.Builder(a).setTitle(S(R.string.totp_backup_done)).setMessage(S(R.string.totp_backup_after))
                            .setPositiveButton(S(R.string.btn_close), null).create()).show();
                });
            });
            return true;
        }
        if (u == null) return true;
        bg(() -> {
            byte[] f = null;
            try (java.io.InputStream in = a.getContentResolver().openInputStream(u)) {
                java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
                byte[] b = new byte[4096];
                int n;
                while ((n = in.read(b)) > 0 && o.size() <= Backup.MAX_FILE) o.write(b, 0, n);
                f = o.toByteArray();
            } catch (Exception ignored) {
            }
            final byte[] ff = f;
            ui.post(() -> {
                if (ff == null) toast(S(R.string.totp_err_read));
                else restoreDialog(ff);
            });
        });
        return true;
    }

    AlertDialog restoreDialog(byte[] file) {
        LinearLayout col = Ui.col(a);
        int p = Ui.px(a, 20);
        col.setPadding(p, Ui.px(a, 4), p, 0);
        TextView info = Ui.text(a, 13, Ui.DIM);
        info.setText(S(R.string.totp_restore_info));
        col.addView(info);
        EditText p1 = passField(R.string.totp_pass);
        col.addView(p1);
        TextView msg = Ui.text(a, 13, Ui.WARN);
        col.addView(msg);
        AlertDialog d = new AlertDialog.Builder(a).setTitle(S(R.string.totp_act_restore)).setView(col)
                .setNegativeButton(S(R.string.btn_cancel), null)
                .setPositiveButton(S(R.string.totp_restore_go), null).create();
        d.setOnDismissListener(x -> wipe(p1));
        secure(d).show();
        Button go = d.getButton(AlertDialog.BUTTON_POSITIVE);
        go.setOnClickListener(v -> {
            char[] pass = take(p1);
            if (pass.length == 0) return;
            go.setEnabled(false);
            msg.setTextColor(Ui.DIM);
            msg.setText(S(R.string.totp_working));
            bg(() -> {
                Backup.Data dt = null;
                int err = 0;
                try {
                    dt = Backup.decrypt(file, pass);
                } catch (Backup.BadPass e) {
                    err = R.string.totp_restore_badpass;
                } catch (Backup.BadFile e) {
                    err = R.string.totp_restore_badfile;
                } finally {
                    Arrays.fill(pass, '\0');
                }
                final Backup.Data fd = dt;
                final int fe = err;
                ui.post(() -> {
                    if (fd == null) {
                        go.setEnabled(true);
                        msg.setTextColor(Ui.WARN);
                        msg.setText(S(fe));
                        return;
                    }
                    Arrays.fill(file, (byte) 0);
                    d.dismiss();
                    restoreStore(fd);
                });
            });
        });
        return d;
    }

    /** lưu khoá (và PIN nếu tệp có) vào Keystore bằng MỘT lần vân tay */
    private void restoreStore(Backup.Data d) {
        cancel();
        final String when = d.created > 0 ? DateFormat.format("dd/MM/yyyy", d.created * 1000).toString() : "?";
        final String mode = d.mode;
        if (d.pin != null && d.pin.length > 0 && Bio.available(a)) {
            Bio.setWanted(a, true);
            final byte[] key = d.key.clone();
            cancel = Bio.enrol(a, d.pin, (x, err) -> {
                cancel = null;
                // khoá PIN vừa được mở bằng vân tay: khoá TOTP (có thời hạn) dùng được ngay sau đó
                String e2 = err == null ? TotpVault.storeAfterAuth(a, key, mode) : err;
                Arrays.fill(key, (byte) 0);
                restoreDone(e2, when, true);
            });
            d.wipe();
            return;
        }
        final byte[] key = d.key.clone();
        d.wipe();
        cancel = TotpVault.store(a, key, mode, err -> { cancel = null; restoreDone(err, when, false); });
        Arrays.fill(key, (byte) 0);
    }

    private void restoreDone(String err, String when, boolean pin) {
        if (a.isFinishing() || a.isDestroyed()) return;
        refresh.run();
        if (err != null) { toast(err); return; }
        secure(new AlertDialog.Builder(a).setTitle(S(R.string.totp_restored))
                .setMessage(S(pin ? R.string.totp_restored_msg_pin : R.string.totp_restored_msg, when))
                .setPositiveButton(S(R.string.btn_close), null).create()).show();
    }
}
