package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Map;

/**
 * Màn công cụ: Terminal, Tệp, Nhật ký máy, Tiến trình nền, Thông tin máy, Phân vùng. Mở từ nút nổi (CongCu); không nhập PIN ở đây, cần mở cổng thì sang MainActivity rồi quay lại.
 * Không chặn chụp màn hình: người dùng cần chụp terminal, log để gửi.
 */
public class ToolsActivity extends Activity implements Sessions.Ui {
    static final int TERM = 0, FILES = 1, LOG = 2, SYS = 3, MAY = 4, PV = 5;
    private static final int[] TEN = {R.string.nav_term, R.string.nav_files, R.string.n_log, R.string.n_sys, R.string.n_may, R.string.n_pv};

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Sessions ss = Sessions.I;
    private FrameLayout all;
    private View[] pages;
    int page = -1;
    private TermPane term;
    private Files files;
    private LogPane log;
    private SysPane sys;
    private MayPane may;
    private PvPane pv;
    private boolean coRoot;
    private LinearLayout tabRow, top, lock;
    private TextView title, gateText, starting;
    private Button gateBtn, menu;
    private CongCu.Nut nut;
    private String lang;
    private boolean dead, kb;
    private int spNow;
    private final Runnable reopen = () -> { if (!dead && page == TERM && ss.all.isEmpty() && ss.fails < 3) ss.open(this); };
    private final Runnable clock = this::paintGate, recheck = this::checkGate;

    @Override protected void attachBaseContext(Context b) { super.attachBaseContext(Lang.wrap(b)); }
    private String S(int id, Object... a) { return a.length == 0 ? getString(id) : getString(id, a); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        App.installCrashHandler(this);
        Ui.apply(ThemeSpec.saved(this));
        lang = Lang.current(this);
        ss.init(this);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.CARD);
        LinearLayout root = Ui.col(this);

        // một hàng đầu trang: về Root Guard, đang ở đâu, cổng root còn bao lâu
        top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.px(this, 8), Ui.px(this, 6), Ui.px(this, 10), Ui.px(this, 6));
        Button back = Ui.chip(this, "‹");
        back.setTextSize(22);
        back.setPadding(0, 0, 0, Ui.px(this, 3));
        back.setContentDescription(S(R.string.btn_back));
        back.setOnClickListener(v -> home());
        top.addView(back, new LinearLayout.LayoutParams(Ui.px(this, 44), Ui.px(this, 44)));
        LinearLayout tc = Ui.col(this);
        tc.setPadding(Ui.px(this, 12), 0, Ui.px(this, 8), 0);
        title = Ui.title(this, "", 18);
        tc.addView(title);
        gateText = Ui.text(this, 12.5f, Ui.DIM);
        tc.addView(gateText);
        top.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        gateBtn = Ui.chip(this, "");
        gateBtn.setOnClickListener(v -> unlock());
        top.addView(gateBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(this, 44)));
        menu = Ui.chip(this, "☰");   // tắt nút nổi thì vẫn chuyển được giữa các công cụ
        menu.setContentDescription(S(R.string.quick_title));
        menu.setOnClickListener(v -> CongCu.bang(this));
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(Ui.px(this, 44), Ui.px(this, 44));
        ml.leftMargin = Ui.px(this, 6);
        top.addView(menu, ml);
        root.addView(top);

        files = new Files(this, new Files.Host() {
            @Override public void runInTerm(String cmd) {
                // quét virus, soát tệp: chạy ở trang Kiểm tra để có tiến độ, kết quả bấm được và nút mở cổng; lệnh khác thì gõ vào terminal
                if (!Fs.hasControl(cmd) && Job.fits(cmd) && MainActivity.jobReady(MainActivity.rgVer(ToolsActivity.this))) {
                    MainActivity.want = cmd;
                    home();
                } else run(cmd, true);
            }
            @Override public void typeInTerm(String text) { run(text, false); }
            @Override public Runnable checkApk(String path) { return () -> AppCheck2.file(ToolsActivity.this, new java.io.File(path)); }
        });
        log = new LogPane(this);
        sys = new SysPane(this);
        may = new MayPane(this);
        pv = new PvPane(this);
        pages = new View[]{buildTerm(), files.view, log, sys, may, pv};
        FrameLayout content = new FrameLayout(this);
        for (View p : pages) content.addView(p);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        all = new FrameLayout(this);
        all.setBackgroundColor(Ui.BG);
        all.addView(root);
        setContentView(all);
        // bàn phím đang hiện: ẩn nút nổi; ở Terminal ẩn cả hàng đầu, nhường chỗ cho chữ
        all.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            android.graphics.Rect r = new android.graphics.Rect();
            all.getWindowVisibleDisplayFrame(r);
            int full = all.getRootView().getHeight();
            kb = full > 0 && full - r.bottom > full / 5;
            // cổng sắp đóng thì vẫn hiện hàng đầu để kịp gia hạn
            long left = ss.until - System.currentTimeMillis();
            int g = page == TERM && kb && !(left > 0 && left < Sessions.WARN_MS) ? View.GONE : View.VISIBLE;
            if (top.getVisibility() != g) top.setVisibility(g);
            paintNut();
        });
        ss.ui = this;
        if (b != null) show(b.getInt("page", TERM));
        take(getIntent());
        if (page < 0) show(TERM);
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("page", page); }

    /** về Root Guard; màn này vẫn giữ nguyên trạng thái phía sau */
    private void home() { App.go(this, MainActivity.class, null); }

    /** nút nổi: nằm trên hàng phím của terminal, trên thanh thao tác của trang Tệp; ẩn khi gõ phím */
    private void paintNut() {
        if (nut == null) return;
        nut.dat(!kb, page == TERM ? term.keysHeight() : page == FILES ? files.barHeight() : 0);
    }

    void show(int k) {
        page = k;
        ss.term = k == TERM && ss.visible;
        for (int i = 0; i < pages.length; i++) pages[i].setVisibility(i == k ? View.VISIBLE : View.GONE);
        title.setText(TEN[k]);
        if (k != LOG) log.stop(); else if (ss.visible) log.start();
        if (k != SYS) sys.stop(); else if (ss.visible) sys.start();
        if (k != MAY) may.stop(); else if (ss.visible) may.start();
        if (k != PV) pv.stop(); else if (ss.visible) pv.start();
        if (k == FILES) files.onShow();
        if (k == TERM) { if (ss.all.isEmpty() && ss.fails < 3) ss.open(this); changed(); term.termView.requestFocus(); ss.mirror(); }
        else {
            android.view.inputmethod.InputMethodManager im = getSystemService(android.view.inputmethod.InputMethodManager.class);
            if (im != null) im.hideSoftInputFromWindow(term.getWindowToken(), 0);
        }
        paintNut();
    }

    /** mở một công cụ (tên trong CongCu) */
    void mo(String id) {
        // hộp thoại mở từ Root Guard: phía sau là trang Tiến trình nền, không mở phiên terminal không ai cần
        if (page < 0 && !CongCu.TERM.equals(id) && !CongCu.FILES.equals(id) && !CongCu.LOG.equals(id) && !CongCu.MAY.equals(id) && !CongCu.PV.equals(id)) show(SYS);
        switch (id) {
            case CongCu.TERM: show(TERM); break;
            case CongCu.FILES: show(FILES); break;
            case CongCu.LOG: show(LOG); break;
            case CongCu.SYS: show(SYS); break;
            case CongCu.MAY: show(MAY); break;
            case CongCu.PV: show(PV); break;
            case CongCu.APPS: new AppManager(this, this::checkGate).open(); break;
            case CongCu.FW: NetUi.firewall(this); break;
            case CongCu.PKG: PkgUi.show(this); break;
            case CongCu.JANK: Giat.mo(this); break;
            case CongCu.APP: Apps2.pick(this, p -> AppCheck2.app(this, p)); break;
            case CongCu.APK: show(FILES); Tip.makeText(this, S(R.string.apk_hint), Tip.LENGTH_LONG).show(); break;
            case CongCu.FIX: TroLy.mo(this); break;
            default:
        }
    }

    // =================== TERMINAL ===================
    static int sp(Context c) { return c.getSharedPreferences(ThemeSpec.PREFS, 0).getInt("term_sp", 12); }

    private View buildTerm() {
        LinearLayout col = Ui.col(this);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        tabRow = new LinearLayout(this);
        tabRow.setPadding(Ui.px(this, 6), Ui.px(this, 2), Ui.px(this, 6), Ui.px(this, 6));
        hs.addView(tabRow);
        col.addView(hs);
        starting = Ui.text(this, 13, Ui.DIM);
        starting.setText(S(R.string.term_starting));
        starting.setBackgroundColor(Ui.CARD);
        starting.setPadding(Ui.px(this, 14), Ui.px(this, 8), Ui.px(this, 14), Ui.px(this, 8));
        starting.setVisibility(View.GONE);
        col.addView(starting);
        term = new TermPane(this, ss, spNow = sp(this));
        term.onQuick = this::quick;
        FrameLayout f = new FrameLayout(this);
        f.addView(term);
        lock = Ui.col(this);
        lock.setGravity(Gravity.CENTER);
        lock.setBackgroundColor(Ui.BG);
        lock.setClickable(true);   // che kín: không xem, không gõ được vào phiên root khi cổng đóng
        lock.setPadding(Ui.px(this, 28), 0, Ui.px(this, 28), 0);
        f.addView(lock, new FrameLayout.LayoutParams(-1, -1));
        lock.setVisibility(View.GONE);
        col.addView(f, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        return col;
    }

    void run(String cmd, boolean enter) {
        String err = ss.run(this, cmd, enter);
        if (err != null) Tip.makeText(this, err, Tip.LENGTH_LONG).show(); else show(TERM);
    }

    /** lệnh rguard chưa có nút ở nơi khác; mục đầu chỉ gõ sẵn chữ rguard */
    private void quick() {
        String[] n = {"rguard …", "rguard help", "rguard status", "rguard kpm log", "rguard suwatch", "rguard fw", "rguard app sync"};
        Ui.show(this, new AlertDialog.Builder(this).setTitle("rguard").setItems(n, (d, i) -> run(i == 0 ? "rguard " : n[i], i > 0)).setNegativeButton(R.string.btn_cancel, null));
    }

    @Override public void output(Sess s) { }

    @Override public void changed() {
        if (dead || tabRow == null || page < 0) return;
        boolean r = Boolean.TRUE.equals(ss.rootNow);
        if (r && !coRoot && ss.visible) { if (page == PV) pv.start(); if (page == MAY) may.start(); }   // cổng vừa mở: trang cần root đọc lại ngay
        coRoot = r;
        if (page == TERM && ss.all.isEmpty() && ss.fails < 3) { h.removeCallbacks(reopen); h.postDelayed(reopen, 300); }   // vừa đóng phiên cuối: luôn có một phiên sẵn
        tabRow.removeAllViews();
        TermTheme tt = term.theme;
        if (tabRow.getParent() instanceof View) ((View) tabRow.getParent()).setBackgroundColor(tt.ios() ? tt.bg : 0);
        for (Sess s : ss.all) {
            boolean lk = ss.locked(s);
            Button b = Ui.chip(this, (lk ? "🔒 " : s.busy ? "● " : s.code > 0 ? "✕ " : "") + (s.root ? "# " : "$ ") + s.name);
            b.setTextColor(s == ss.cur ? Ui.RED : s.busy ? Ui.OK : Ui.TEXT);
            if (tt.ios()) {   // thẻ kiểu iOS: phẳng, thẻ đang mở có nền mờ
                b.setBackground(Ui.pressable(this, Ui.round(this, s == ss.cur ? Ui.alpha(tt.fg, 0x33) : 0, 9)));
                b.setTextColor(s == ss.cur || !s.busy ? tt.fg : TermTheme.readable(Ui.OK, tt.bg, 3));
            }
            b.setOnClickListener(v -> { if (ss.cur == s) menu(s); else { ss.cur = s; changed(); } });
            b.setOnLongClickListener(v -> { menu(s); return true; });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(this, 44));
            lp.setMargins(Ui.px(this, 3), 0, Ui.px(this, 3), 0);
            tabRow.addView(b, lp);
        }
        Button add = Ui.chip(this, "＋");
        add.setContentDescription(S(R.string.t_new));
        if (tt.ios()) { add.setBackground(Ui.pressable(this, Ui.round(this, 0, 9))); add.setTextColor(tt.fg); }
        add.setOnClickListener(v -> { if (ss.fails >= 3) ss.fails = 1; if (ss.open(this) == null) Tip.makeText(this, S(R.string.t_max, Sessions.MAX), Tip.LENGTH_LONG).show(); });
        tabRow.addView(add, new LinearLayout.LayoutParams(Ui.px(this, 48), Ui.px(this, 44)));
        term.show(ss.cur == null ? null : ss.cur.term);
        starting.setVisibility(ss.cur != null && ss.cur.cho > 0 && !ss.cur.ready ? View.VISIBLE : View.GONE);
        paintLock();
        paintGate();
    }

    private void menu(Sess s) {
        String[] it = {S(R.string.t_rename), S(R.string.t_close_sess)};
        Ui.show(this, new AlertDialog.Builder(this).setTitle(S(R.string.t_sess, s.name)).setItems(it, (d, i) -> { if (i == 0) rename(s); else close(s); }));
    }
    private void rename(Sess s) {
        EditText e = new EditText(this);
        e.setText(s.name);
        e.setSingleLine(true);
        e.setTextColor(Ui.TEXT);
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(24)});
        FrameLayout f = new FrameLayout(this);
        f.setPadding(Ui.px(this, 20), Ui.px(this, 8), Ui.px(this, 20), 0);
        f.addView(e);
        Ui.show(this, new AlertDialog.Builder(this).setTitle(R.string.t_rename).setView(f).setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.fm_save, (d, w) -> { String n = e.getText().toString().trim(); if (!n.isEmpty()) { s.name = n; changed(); } }));
    }
    private void close(Sess s) {
        if (!s.busy) { ss.close(s); return; }
        Ui.show(this, new AlertDialog.Builder(this).setMessage(S(R.string.t_close_busy)).setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.t_close_sess, (d, w) -> ss.close(s)));
    }

    private void paintLock() {
        Sess s = ss.cur;
        if (s == null && ss.fails >= 3) { dead(); return; }
        if (!ss.locked(s)) { lock.setVisibility(View.GONE); return; }
        lock.removeAllViews();
        TextView t = Ui.title(this, S(R.string.t_locked), 20);
        t.setGravity(Gravity.CENTER);
        lock.addView(t);
        TextView n = Ui.text(this, 15, Ui.DIM);
        n.setGravity(Gravity.CENTER);
        n.setPadding(0, Ui.px(this, 10), 0, Ui.px(this, 18));
        n.setText(S(s.busy ? R.string.t_locked_busy : R.string.t_locked_idle));
        lock.addView(n);
        Button o = Ui.primary(this, S(R.string.t_open_gate));
        o.setOnClickListener(v -> unlock());
        lock.addView(o, new LinearLayout.LayoutParams(-1, Ui.px(this, 50)));
        Button c = Ui.secondary(this, S(R.string.t_close_sess));
        c.setOnClickListener(v -> close(s));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.px(this, 46));
        lp.topMargin = Ui.px(this, 10);
        lock.addView(c, lp);
        lock.setVisibility(View.VISIBLE);
        android.view.inputmethod.InputMethodManager im = getSystemService(android.view.inputmethod.InputMethodManager.class);
        if (im != null) im.hideSoftInputFromWindow(term.getWindowToken(), 0);
    }

    /** shell nào mở ra cũng chết ngay: nói rõ, để người dùng bấm thử lại */
    private void dead() {
        lock.removeAllViews();
        TextView t = Ui.title(this, S(R.string.t_dead), 20);
        t.setGravity(Gravity.CENTER);
        lock.addView(t);
        TextView n = Ui.text(this, 15, Ui.DIM);
        n.setGravity(Gravity.CENTER);
        n.setPadding(0, Ui.px(this, 10), 0, Ui.px(this, 18));
        n.setText(S(R.string.t_dead_sub));
        lock.addView(n);
        Button o = Ui.primary(this, S(R.string.t_retry));
        o.setOnClickListener(v -> { ss.fails = 0; ss.open(this); });
        lock.addView(o, new LinearLayout.LayoutParams(-1, Ui.px(this, 50)));
        lock.setVisibility(View.VISIBLE);
    }

    /** bàn phím rời cũng không gõ được vào phiên đang khoá */
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        if (nut != null && nut.phim(e)) return true;
        if (page == TERM && lock.getVisibility() == View.VISIBLE && e.getKeyCode() != android.view.KeyEvent.KEYCODE_BACK && !e.isSystem() && term.termView.hasFocus()) return true;
        return super.dispatchKeyEvent(e);
    }

    // =================== CỔNG ROOT ===================
    /** sang màn nhập PIN của Root Guard; mở xong (hoặc huỷ) thì quay lại đây */
    void unlock() { MainActivity.asked = MainActivity.FROM_TOOLS; home(); }

    /** cổng còn mở bao lâu (gate.txt, lần app tự đổi) và thử su thật */
    private void checkGate() {
        h.removeCallbacks(recheck);
        if (dead || !ss.visible) return;
        new Thread(() -> {
            final Map<String, String> g = RgFiles.kv(this, "gate.txt");
            final Object[] r0 = GateLink.now(this, g);
            final boolean r = Su.hasRoot();
            h.post(() -> {
                if (dead) return;
                // cổng đã đóng ở nơi khác (dòng lệnh, nút APatch) trong lúc app tưởng còn mở: ghi lại cho Trang chủ
                boolean lost = !r && Boolean.TRUE.equals(ss.rootNow) && "open".equals(r0[0]);
                if (lost) GateLink.save(this, "closed", 0);
                ss.setGate(lost ? "closed" : (String) r0[0], r ? (Long) r0[1] : 0, g.get("rg"), r);
                h.removeCallbacks(recheck);
                if (ss.visible && ss.ui == this) h.postDelayed(recheck, 30000);
            });
        }, "rg-gate").start();
    }

    private void paintGate() {
        h.removeCallbacks(clock);
        if (dead || gateText == null) return;
        Boolean r = ss.rootNow;
        long left = ss.until - System.currentTimeMillis();
        int c = Ui.DIM;
        String t, b = null;
        if (r == null) t = S(R.string.t_g_wait);
        else if (!r) { t = S(R.string.t_g_closed); b = S(R.string.t_open_gate); }
        else if (ss.until > 0 && left > 0) {
            t = S(R.string.t_g_open, left >= 3600000 ? S(R.string.t_hm, left / 3600000, left % 3600000 / 60000) : S(R.string.t_m, Math.max(1, left / 60000)));
            c = left < Sessions.WARN_MS ? Ui.WARN : Ui.OK;
            b = S(R.string.t_extend);
            h.postDelayed(clock, 20000);
        } else if ("closed".equals(ss.gate)) { t = S(R.string.t_g_always); c = Ui.WARN; }   // có root dù cổng đóng: app này chưa nằm sau cổng
        else { t = S(R.string.t_g_root); c = Ui.OK; }
        gateText.setText(t);
        gateText.setTextColor(c);
        gateBtn.setVisibility(b == null ? View.GONE : View.VISIBLE);
        if (b != null) gateBtn.setText(b);
    }

    // =================== VÒNG ĐỜI ===================
    void logOf(String pkg) { show(LOG); log.onlyApp(pkg); }

    /** chỉ nhận từ trong app (activity không mở ra ngoài): EntryActivity đã lọc phần của app khác gửi tới */
    private void take(Intent i) {
        if (i == null) return;
        String act = i.getAction(), muc = i.getStringExtra(App.MO);
        if (EntryActivity.FM.equals(act)) { String p = i.getStringExtra(EntryActivity.FM_PATH); show(FILES); if (p != null) files.openPath(p); }
        else if (Intent.ACTION_VIEW.equals(act) && i.getData() != null) { show(FILES); files.importUri(i.getData()); }
        else if (muc != null) mo(muc);
        int id = i.getIntExtra("sess", 0);
        if (id > 0) for (Sess s : ss.all) if (s.id == id) { ss.cur = s; show(TERM); }
        if (i.getBooleanExtra("extend", false)) h.post(this::unlock);
        setIntent(new Intent(this, ToolsActivity.class));   // xoay màn hình / quay lại: không nhận lại
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); take(i); }
    @Override protected void onStart() { super.onStart(); App.started(); ss.term = page == TERM; }
    @Override protected void onResume() {
        super.onResume();
        ss.ui = this;
        App.resumed(this);
        if (!lang.equals(Lang.current(this))) { recreate(); return; }   // đổi ngôn ngữ ở Cài đặt
        KeepService.daXem(this);
        int f = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        if (getSharedPreferences(ThemeSpec.PREFS, 0).getBoolean("term_screen", false)) getWindow().addFlags(f); else getWindow().clearFlags(f);
        term.applyTheme();
        changed();
        if (spNow != sp(this)) term.setTextSp(spNow = sp(this));   // đổi ở Cài đặt; cỡ chữ vừa chụm hai ngón thì giữ
        nut = CongCu.gan(this, all, nut);
        menu.setVisibility(nut == null ? View.VISIBLE : View.GONE);
        paintNut();
        checkGate();
        if (page == LOG) log.start();
        if (page == SYS) sys.start();
        if (page == MAY) may.start();
        if (page == PV) pv.start();
        if (page == FILES) files.onResume();
        if (page == TERM) ss.mirror();
        changed();
        Giat.hien(this);
    }
    @Override protected void onPause() { App.paused(this); super.onPause(); }
    @Override protected void onStop() {
        super.onStop();
        ss.term = false;
        log.stop();
        sys.stop();
        may.stop();
        pv.stop();
        h.removeCallbacks(recheck);
        h.removeCallbacks(clock);
        App.stopped(this);
    }
    @Override protected void onDestroy() {
        if (term != null) term.termClient.release();
        dead = true;
        ss.detach(this);
        log.stop();
        sys.stop();
        may.stop();
        pv.stop();
        files.destroy();
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
    @Override public void onBackPressed() {
        if (nut != null && nut.dong()) return;
        if (page == TERM && term.finding()) { term.showFind(false); return; }
        if (page == FILES && files.back()) return;
        home();
    }
}
