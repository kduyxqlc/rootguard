package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Màn hình của Root Guard Tools. Không nhập PIN ở đây: cần mở cổng thì gọi app Root Guard (cùng chữ ký) rồi quay lại. */
public class ToolsActivity extends Activity implements Sessions.Ui {
    static final String CORE = "io.github.kduyxqlc.rootguard";
    private static final int TERM = 0, FILES = 1, LOG = 2, SYS = 3, SET = 4;
    private static final int RQ_UNLOCK = 7;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Sessions ss = Sessions.I;
    private View[] pages;
    private LinearLayout[] nav;
    private int page = -1;
    private TermPane term;
    private Files files;
    private LogPane log;
    private SysPane sys;
    private LinearLayout set, tabRow, gateBar, lock;
    private TextView gateText;
    private Button gateBtn;
    private boolean dead;
    private final Runnable reopen = () -> { if (!dead && page == TERM && ss.all.isEmpty() && ss.fails < 3) ss.open(this); };
    private final Runnable clock = this::paintGate, recheck = this::checkGate;

    @Override protected void attachBaseContext(Context b) { super.attachBaseContext(Lang.wrap(b)); }
    private String S(int id, Object... a) { return a.length == 0 ? getString(id) : getString(id, a); }
    private SharedPreferences prefs() { return getSharedPreferences("rg_tools", 0); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.apply(ThemeSpec.TOOLS);
        ss.init(this);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.CARD);
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.BG);

        gateBar = new LinearLayout(this);
        gateBar.setGravity(Gravity.CENTER_VERTICAL);
        gateBar.setPadding(Ui.px(this, 14), Ui.px(this, 4), Ui.px(this, 8), Ui.px(this, 4));
        gateText = Ui.text(this, 13, Ui.DIM);
        gateBar.addView(gateText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        gateBtn = Ui.chip(this, "");
        gateBtn.setOnClickListener(v -> unlock());
        gateBar.addView(gateBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(this, 40)));
        root.addView(gateBar);

        files = new Files(this, new Files.Host() {
            @Override public void runInTerm(String cmd) { run(cmd, true); }
            @Override public void typeInTerm(String text) { run(text, false); }
            @Override public Runnable checkApk(String path) { return () -> AppCheck2.file(ToolsActivity.this, new java.io.File(path)); }
        });
        log = new LogPane(this);
        sys = new SysPane(this);
        pages = new View[]{buildTerm(), files.view, log, sys, buildSet()};
        FrameLayout content = new FrameLayout(this);
        for (View p : pages) content.addView(p);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        View navBar = buildNav();
        root.addView(navBar);
        setContentView(root);
        // bàn phím đang hiện: ẩn thanh dưới và dải cổng, nhường chỗ cho terminal
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            android.graphics.Rect r = new android.graphics.Rect();
            root.getWindowVisibleDisplayFrame(r);
            int full = root.getRootView().getHeight();
            boolean kb = page == TERM && full > 0 && full - r.bottom > full / 5;
            int v = kb ? View.GONE : View.VISIBLE;
            // cổng sắp đóng thì vẫn hiện dải cổng để kịp gia hạn
            long left = ss.until - System.currentTimeMillis();
            int g = left > 0 && left < Sessions.WARN_MS ? View.VISIBLE : v;
            if (navBar.getVisibility() != v) navBar.setVisibility(v);
            if (gateBar.getVisibility() != g) gateBar.setVisibility(g);
        });
        ss.ui = this;
        show(b != null ? b.getInt("page", TERM) : TERM);
        take(getIntent());
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("page", page); }

    private View buildNav() {
        LinearLayout n = new LinearLayout(this);
        n.setBackgroundColor(Ui.CARD);
        int[] name = {R.string.nav_term, R.string.nav_files, R.string.t_log, R.string.t_sys, R.string.set_title};
        int[] ic = {R.drawable.ic_nav_term, R.drawable.ic_nav_files, R.drawable.ic_nav_log, R.drawable.ic_t_sys, R.drawable.ic_settings};
        nav = new LinearLayout[name.length];
        for (int i = 0; i < name.length; i++) {
            final int k = i;
            LinearLayout it = Ui.col(this);
            it.setGravity(Gravity.CENTER);
            it.setPadding(0, Ui.px(this, 6), 0, Ui.px(this, 6));
            ImageView v = new ImageView(this);
            v.setImageResource(ic[i]);
            v.setPadding(Ui.px(this, 16), Ui.px(this, 3), Ui.px(this, 16), Ui.px(this, 3));
            it.addView(v, new LinearLayout.LayoutParams(Ui.px(this, 56), Ui.px(this, 28)));
            TextView t = Ui.text(this, 12, Ui.DIM);
            t.setTypeface(Ui.MEDIUM);
            t.setText(name[i]);
            t.setGravity(Gravity.CENTER);
            it.addView(t);
            it.setOnClickListener(x -> show(k));
            n.addView(it, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            nav[i] = it;
        }
        return n;
    }

    void show(int k) {
        page = k;
        for (int i = 0; i < pages.length; i++) {
            pages[i].setVisibility(i == k ? View.VISIBLE : View.GONE);
            int c = i == k ? Ui.RED : Ui.DIM;
            ImageView ic = (ImageView) nav[i].getChildAt(0);
            ic.setImageTintList(ColorStateList.valueOf(c));
            ic.setBackground(i == k ? Ui.round(this, Ui.alpha(Ui.RED, 0x2E), 14) : null);
            ((TextView) nav[i].getChildAt(1)).setTextColor(i == k ? Ui.TEXT : Ui.DIM);
        }
        if (k != LOG) log.stop(); else if (ss.visible) log.start();
        if (k != SYS) sys.stop(); else if (ss.visible) sys.start();
        if (k == FILES) files.onShow();
        if (k == SET) fillSet();
        if (k == TERM) { if (ss.all.isEmpty() && ss.fails < 3) ss.open(this); changed(); term.termView.requestFocus(); }
        else {
            android.view.inputmethod.InputMethodManager im = getSystemService(android.view.inputmethod.InputMethodManager.class);
            if (im != null) im.hideSoftInputFromWindow(term.getWindowToken(), 0);
        }
    }

    // =================== TERMINAL ===================
    private int sp() { return prefs().getInt("sp", 12); }

    private View buildTerm() {
        LinearLayout col = Ui.col(this);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        tabRow = new LinearLayout(this);
        tabRow.setPadding(Ui.px(this, 6), Ui.px(this, 2), Ui.px(this, 6), Ui.px(this, 6));
        hs.addView(tabRow);
        col.addView(hs);
        term = new TermPane(this, ss, sp());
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

    void run(String cmd, boolean enter) { ss.run(this, cmd, enter); show(TERM); }

    @Override public void output(Sess s) { }

    @Override public void changed() {
        if (dead || tabRow == null || page < 0) return;
        if (page == TERM && ss.all.isEmpty() && ss.fails < 3) { h.removeCallbacks(reopen); h.postDelayed(reopen, 300); }   // vừa đóng phiên cuối: luôn có một phiên sẵn
        tabRow.removeAllViews();
        for (Sess s : ss.all) {
            boolean lk = ss.locked(s);
            Button b = Ui.chip(this, (lk ? "🔒 " : s.busy ? "● " : s.code > 0 ? "✕ " : "") + (s.root ? "# " : "$ ") + s.name);
            b.setTextColor(s == ss.cur ? Ui.RED : s.busy ? Ui.OK : Ui.TEXT);
            b.setOnClickListener(v -> { if (ss.cur == s) menu(s); else { ss.cur = s; changed(); } });
            b.setOnLongClickListener(v -> { menu(s); return true; });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(this, 42));
            lp.setMargins(Ui.px(this, 3), 0, Ui.px(this, 3), 0);
            tabRow.addView(b, lp);
        }
        Button add = Ui.chip(this, "＋");
        add.setContentDescription(S(R.string.t_new));
        add.setOnClickListener(v -> { if (ss.fails >= 3) ss.fails = 1; if (ss.open(this) == null) Tip.makeText(this, S(R.string.t_max, Sessions.MAX), Tip.LENGTH_LONG).show(); });
        tabRow.addView(add, new LinearLayout.LayoutParams(Ui.px(this, 48), Ui.px(this, 42)));
        term.show(ss.cur == null ? null : ss.cur.term);
        paintLock();
        paintGate();
    }

    private void menu(Sess s) {
        String[] it = {S(R.string.t_rename), S(R.string.t_close_sess)};
        new AlertDialog.Builder(this).setTitle(S(R.string.t_sess, s.name)).setItems(it, (d, i) -> { if (i == 0) rename(s); else close(s); }).show();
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
        new AlertDialog.Builder(this).setTitle(R.string.t_rename).setView(f).setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.fm_save, (d, w) -> { String n = e.getText().toString().trim(); if (!n.isEmpty()) { s.name = n; changed(); } }).show();
    }
    private void close(Sess s) {
        if (!s.busy) { ss.close(s); return; }
        new AlertDialog.Builder(this).setMessage(S(R.string.t_close_busy)).setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.t_close_sess, (d, w) -> ss.close(s)).show();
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
        if (page == TERM && lock.getVisibility() == View.VISIBLE && e.getKeyCode() != android.view.KeyEvent.KEYCODE_BACK && !e.isSystem() && term.termView.hasFocus()) return true;
        return super.dispatchKeyEvent(e);
    }

    // =================== CỔNG ROOT ===================
    private boolean coreOk() {
        try { return getPackageManager().checkSignatures(getPackageName(), CORE) == PackageManager.SIGNATURE_MATCH; } catch (Exception e) { return false; }
    }

    /** nhờ Root Guard hiện màn nhập PIN; xong thì onResume hỏi lại */
    void unlock() {
        if (coreOk()) try { startActivityForResult(new Intent().setClassName(CORE, CORE + ".UnlockActivity"), RQ_UNLOCK); return; } catch (Exception ignored) { }
        new AlertDialog.Builder(this).setTitle(R.string.t_open_gate).setMessage(R.string.t_no_core).setPositiveButton(R.string.btn_close, null).show();
    }

    /** hỏi Root Guard (còn bao lâu) và thử su thật */
    private void checkGate() {
        h.removeCallbacks(recheck);
        if (dead || !ss.visible) return;
        final boolean ok = coreOk();
        new Thread(() -> {
            String st = "", rg = null;
            long until = 0;
            if (ok) try {
                Bundle b = getContentResolver().call(Uri.parse("content://" + CORE + ".gate"), "gate", null, null);
                if (b != null) { st = b.getString("state", ""); until = b.getLong("until"); rg = b.getString("rg"); }
            } catch (Exception ignored) { }
            final boolean r = Su.hasRoot();
            final String s = st, v = rg;
            final long u = until;
            h.post(() -> {
                if (dead) return;
                ss.setGate(s, r ? u : 0, v, r);
                h.removeCallbacks(recheck);
                if (ss.visible) h.postDelayed(recheck, 30000);
            });
        }, "rg-gate").start();
    }

    private void paintGate() {
        h.removeCallbacks(clock);
        if (dead || gateBar == null) return;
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

    // =================== CÀI ĐẶT ===================
    private View buildSet() {
        ScrollView sv = new ScrollView(this);
        set = Ui.col(this);
        set.setPadding(0, 0, 0, Ui.px(this, 28));
        sv.addView(set);
        return sv;
    }
    private void btn(LinearLayout c, String s, View.OnClickListener l) {
        Button b = Ui.secondary(this, s);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.px(this, 46));
        lp.topMargin = Ui.px(this, 10);
        c.addView(b, lp);
    }
    private TextView dim(String s) { TextView t = Ui.text(this, 13, Ui.DIM); t.setText(s); t.setPadding(0, Ui.px(this, 4), 0, 0); return t; }

    private void fillSet() {
        set.removeAllViews();
        LinearLayout c = Ui.card(this);
        c.addView(Ui.title(this, S(R.string.nav_term), 17));
        c.addView(Ui.toggle(this, S(R.string.t_keep), KeepService.always(this), null, null, (v, on) -> prefs().edit().putBoolean("keep", on).apply()));
        c.addView(dim(S(R.string.t_keep_sub)));
        c.addView(Ui.toggle(this, S(R.string.t_screen), prefs().getBoolean("screen", false), null, null, (v, on) -> { prefs().edit().putBoolean("screen", on).apply(); screen(); }));
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView fs = Ui.text(this, 15, Ui.TEXT);
        fs.setText(S(R.string.t_font, sp()));
        r.addView(fs, new LinearLayout.LayoutParams(0, -2, 1));
        for (int d : new int[]{-1, 1}) {
            Button b = Ui.chip(this, d < 0 ? "A−" : "A＋");
            b.setOnClickListener(v -> { int n = Math.max(8, Math.min(28, sp() + d)); prefs().edit().putInt("sp", n).apply(); term.setTextSp(n); fs.setText(S(R.string.t_font, n)); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(this, 60), Ui.px(this, 44));
            lp.leftMargin = Ui.px(this, 8);
            r.addView(b, lp);
        }
        c.addView(r);
        btn(c, S(R.string.t_pkgs), v -> run("rguard pkg list", true));
        c.addView(dim(S(R.string.t_pkgs_sub)));
        set.addView(c, Ui.cardLp(this));

        LinearLayout g = Ui.card(this);
        g.addView(Ui.title(this, S(R.string.t_gate), 17));
        g.addView(dim(S(R.string.t_gate_sub)));
        Intent core = coreOk() ? getPackageManager().getLaunchIntentForPackage(CORE) : null;
        if (core != null) btn(g, S(R.string.t_open_core), v -> startActivity(core));
        else btn(g, S(R.string.t_get_core), v -> web("https://github.com/kduyxqlc/rootguard/releases/latest"));
        set.addView(g, Ui.cardLp(this));

        LinearLayout o = Ui.card(this);
        o.addView(Ui.title(this, S(R.string.t_about), 17));
        o.addView(dim("Root Guard Tools " + BuildConfigInfo.version(this) + (ss.rg == null ? "" : " · module " + ss.rg) + "\n" + S(R.string.t_about_sub)));
        btn(o, S(R.string.lang_title), v -> lang());
        btn(o, S(R.string.t_source), v -> web("https://github.com/kduyxqlc/rootguard"));
        set.addView(o, Ui.cardLp(this));
    }
    private void web(String u) { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); } catch (Exception e) { Tip.makeText(this, u, Tip.LENGTH_LONG).show(); } }
    private void screen() {
        int f = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        if (prefs().getBoolean("screen", false)) getWindow().addFlags(f); else getWindow().clearFlags(f);
    }
    private void lang() {
        String[] v = {"vi", "en", "auto"}, n = {S(R.string.lang_vi), S(R.string.lang_en), S(R.string.lang_auto)};
        new AlertDialog.Builder(this).setTitle(R.string.lang_title).setSingleChoiceItems(n, java.util.Arrays.asList(v).indexOf(Lang.choice(this)), (d, i) -> { d.dismiss(); Lang.save(this, v[i]); recreate(); }).show();
    }

    void logOf(String pkg) { show(LOG); log.onlyApp(pkg); }

    // =================== VÒNG ĐỜI ===================
    private void take(Intent i) {
        if (i == null) return;
        if ("io.github.kduyxqlc.rootguard.FILES".equals(i.getAction())) { String p = i.getStringExtra("rg_fm_path"); show(FILES); if (p != null) files.openPath(p); }
        int id = i.getIntExtra("sess", 0);
        if (id > 0) for (Sess s : ss.all) if (s.id == id) { ss.cur = s; show(TERM); }
        if (i.getBooleanExtra("extend", false)) h.post(this::unlock);
        setIntent(new Intent(this, ToolsActivity.class));
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); take(i); }
    @Override protected void onResume() {
        super.onResume();
        ss.ui = this;
        ss.visible = true;
        ss.away = false;
        ss.lockIfExpired();
        KeepService.leave(this);
        screen();
        checkGate();
        if (page == LOG) log.start();
        if (page == SYS) sys.start();
        if (page == FILES) files.onResume();
        if (page == SET) fillSet();
        changed();
        Giat.hien(this);
    }
    @Override protected void onPause() {
        ss.away = true;
        KeepService.enter(this);   // gọi khi màn hình còn hiện: Android 12+ không cho mở dịch vụ từ nền
        super.onPause();
    }
    @Override protected void onStop() {
        super.onStop();
        ss.visible = false;
        log.stop();
        sys.stop();
        h.removeCallbacks(recheck);
        h.removeCallbacks(clock);
        KeepService.sync(this);
    }
    @Override protected void onDestroy() {
        dead = true;
        ss.detach(this);
        log.stop();
        sys.stop();
        files.destroy();
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
    @Override public void onBackPressed() {
        if (page == FILES && files.back()) return;
        if (page != TERM) { show(TERM); return; }
        moveTaskToBack(true);
    }
}
