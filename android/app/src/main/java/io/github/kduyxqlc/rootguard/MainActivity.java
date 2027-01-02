package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Root Guard, phần phòng thủ: Trang chủ (trạng thái + cổng root), Kiểm tra, Nhật ký, Cài đặt và màn nhập PIN. Cửa sổ và mọi hộp thoại chặn chụp màn hình.
 * Terminal, tệp, log máy… nằm ở ToolsActivity, mở bằng nút nổi (CongCu).
 */
public class MainActivity extends Activity {
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private FrameLayout content, all;
    private View[] pages;
    private LinearLayout[] navItems;
    private int current = -1;

    // trang chủ
    private LinearLayout homeCol;
    // module, nhật ký
    private LinearLayout moduleCol;
    private TextView logText;
    static final int PAGE_HOME = 0, PAGE_CHECK = 1, PAGE_LOG = 2, PAGE_SETTINGS = 3;   // Nhật ký mở từ Trang chủ, không nằm trên thanh dưới
    private CongCu.Nut nut;
    private View nav;
    private boolean kb;
    // thẻ thông tin dựng chung cho Trang chủ (khi chưa có dữ liệu) và Cài đặt
    private LinearLayout cardTarget;
    private LinearLayout cardInto() { return cardTarget != null ? cardTarget : homeCol; }
    private LinearLayout settingsCol;
    private ScrollView logScroll;
    private boolean logShowKpm;
    private Button[] logTabs;
    private boolean destroyed;
    // kiểm tra cập nhật: có bản mới, đã bấm hỏi chưa
    private boolean updAvail, updAsked;
    // tự kiểm phía app (AppCheck): đang chạy, đã chạy cho lần selftest nào
    private boolean appChecking;
    private android.os.CancellationSignal bioCancel;
    // mã 6 số tự động (TotpUi/TotpVault): chế độ của màn nhập đang mở, đã tự hỏi vân tay chưa, bước TOTP vừa dùng
    private TotpUi totpUi;
    private String padMode = "pin";
    private boolean autoTried;
    private long autoStep = -1;

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Lang.wrap(base));
    }

    private String S(int id, Object... a) { return a.length == 0 ? getString(id) : getString(id, a); }

    private AlertDialog secure(AlertDialog d) {
        Ui.secure(this, d.getWindow());
        return d;
    }

    @Override
    protected void onCreate(Bundle b) {
        final long createAt = android.os.SystemClock.uptimeMillis();
        super.onCreate(b);
        App.installCrashHandler(this);
        Ui.apply(ThemeSpec.saved(this));
        Ui.secure(this, getWindow());
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.CARD);
        NoteReceiver.ensureChannel(this);
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);

        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.BG);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        pages = new View[]{buildHome(), buildModules(), buildLog(), buildSettings()};
        for (View p : pages) content.addView(p);

        // thanh điều hướng dưới
        View navLine = new View(this);
        navLine.setBackgroundColor(Ui.LINE);
        root.addView(navLine, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.px(this, 1) / 2)));
        LinearLayout nav = new LinearLayout(this);
        nav.setBackgroundColor(Ui.CARD);
        nav.setPadding(Ui.px(this, 4), Ui.px(this, 2), Ui.px(this, 4), Ui.px(this, 2));
        // thanh dưới chỉ có ba mục; Nhật ký mở từ thẻ trên Trang chủ, công cụ mở từ nút nổi
        String[] names = {S(R.string.nav_home), S(R.string.nav_module), null, S(R.string.set_title)};
        int[] icons = {R.drawable.ic_nav_home, R.drawable.ic_nav_scan, 0, R.drawable.ic_settings};
        navItems = new LinearLayout[names.length];
        for (int i : new int[]{PAGE_HOME, PAGE_CHECK, PAGE_SETTINGS}) {
            final int idx = i;
            LinearLayout it = Ui.col(this);
            it.setGravity(Gravity.CENTER);
            it.setPadding(0, Ui.px(this, 8), 0, Ui.px(this, 8));
            ImageView ic = new ImageView(this);
            ic.setImageResource(icons[i]);
            int ip = Ui.px(this, 4);
            ic.setPadding(Ui.px(this, 16), ip, Ui.px(this, 16), ip);
            it.addView(ic, new LinearLayout.LayoutParams(Ui.px(this, 56), Ui.px(this, 30)));
            TextView t = Ui.text(this, 12, Ui.DIM);
            t.setTypeface(Ui.MEDIUM);
            t.setPadding(0, Ui.px(this, 2), 0, 0);
            t.setText(names[i]);
            t.setGravity(Gravity.CENTER);
            it.addView(t);
            it.setOnClickListener(v -> show(idx));
            nav.addView(it, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            navItems[i] = it;
        }
        jobUi = newJobUi();
        root.addView(jobUi.strip, root.getChildCount() - 1);
        root.addView(nav);
        this.nav = nav;
        all = new FrameLayout(this);
        all.setBackgroundColor(Ui.BG);
        all.addView(root);
        setContentView(all);
        all.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            android.graphics.Rect r = new android.graphics.Rect();
            all.getWindowVisibleDisplayFrame(r);
            int full = all.getRootView().getHeight();
            kb = full > 0 && full - r.bottom > full / 5;
            paintNut();
        });
        JobRunner.attach(jobListener);
        show(b != null ? Math.max(0, Math.min(PAGE_SETTINGS, b.getInt("page"))) : PAGE_HOME);
        handleIntent(getIntent());
        // thời gian khởi động cho báo lỗi: tới khi khung hình đầu được dựng
        root.post(() -> App.recordStartup(this, createAt));
        saidUpdated();
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("page", current); }
    @Override protected void onStart() { super.onStart(); App.started(); }
    @Override protected void onPause() { App.paused(this); super.onPause(); }
    @Override protected void onStop() { super.onStop(); App.stopped(this); }

    @Override
    protected void onResume() {
        super.onResume();
        App.resumed(this);
        nutLai();
        rgVer(this);   // nhớ bản module để lúc trạng thái đang tráo vẫn biết
        refreshAll();
        askUpdate(false);
        fresh(null);   // vừa quay lại từ APatch (gõ maint, cấp root…): trạng thái trong tệp đã cũ
        if (asked != 0) {
            show(PAGE_HOME);
            unlockFrom = asked;
            asked = 0;
            pinDialog(GateLink.mode(this, RgFiles.kv(this, "gate.txt")));
        }
        if (want != null) {   // trang Tệp nhờ chạy một việc (quét virus, soát tệp)
            String c = want;
            want = null;
            runInTerm(c);
            Job j = JobRunner.job;
            if (j != null && jobPage(j.slot) >= 0) show(jobPage(j.slot));
        }
    }

    /** nút nổi: nằm trên thanh dưới (và thanh việc đang chạy); ẩn khi nhập PIN, khi gõ phím */
    private void paintNut() {
        if (nut == null || nav == null) return;
        nut.dat(pad == null && !kb, nav.getHeight() + (jobUi != null && jobUi.strip.getVisibility() == View.VISIBLE ? jobUi.strip.getHeight() : 0));
    }
    private void nutLai() { nut = CongCu.gan(this, all, nut); paintNut(); }

    @Override
    protected void onNewIntent(android.content.Intent it) {
        super.onNewIntent(it);
        setIntent(it);
        handleIntent(it);
    }

    /** files/rg…/rules.txt: tag<TAB>luật gốc<TAB>luật thêm (do rguard app_sync ghi) */
    private String rulesState(String t) {
        String[] f = t == null ? new String[0] : t.trim().split("\t", -1);
        String base = f.length > 1 && f[1].matches("[0-9]{1,5}") ? f[1] : "?";
        if (f.length < 3 || f[0].isEmpty() || !f[0].matches("rules-v[0-9A-Za-z._-]{1,30}") || !f[2].matches("[0-9]{1,5}"))
            return "?".equals(base) ? getString(R.string.rules_state_nodata) : getString(R.string.rules_state_base, base);
        return getString(R.string.rules_state, f[0], base, f[2]);
    }

    /** module cũ gọi thẳng vào đây (lệnh fm); tệp app khác gửi tới: chuyển sang trang Tệp, qua cùng bộ lọc với EntryActivity */
    private void handleIntent(android.content.Intent it) {
        android.content.Intent t = EntryActivity.forTools(this, it);
        if (t == null) return;
        setIntent(new android.content.Intent(this, MainActivity.class));   // xoay màn hình / quay lại: không nhận lại
        App.go(this, t);
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        JobRunner.detach(jobListener);
        if (jobSheet != null) jobSheet.dismiss();
        ui.removeCallbacksAndMessages(null);
        if (bioCancel != null) bioCancel.cancel();
        if (totpUi != null) totpUi.cancel();
        bg.shutdownNow();
        super.onDestroy();
    }

    private void show(int idx) {
        if (pad != null) closePad();   // bấm thanh dưới khi đang nhập PIN: huỷ màn PIN, không để nó che trang mới
        current = idx;
        if (nut != null) nut.neDi(false);
        for (int i = 0; i < pages.length; i++) pages[i].setVisibility(i == idx ? View.VISIBLE : View.GONE);
        for (int i = 0; i < navItems.length; i++) {
            if (navItems[i] == null) continue;
            boolean on = i == idx || idx == PAGE_LOG && i == PAGE_HOME;   // Nhật ký mở từ Trang chủ
            int c = on ? Ui.RED : Ui.DIM;
            ImageView ic = (ImageView) navItems[i].getChildAt(0);
            ic.setImageTintList(ColorStateList.valueOf(c));
            ic.setBackground(on ? Ui.round(this, Ui.alpha(Ui.RED, 0x2E), 15) : null);
            ((TextView) navItems[i].getChildAt(1)).setTextColor(on ? Ui.TEXT : Ui.DIM);
        }
        if (idx == PAGE_CHECK) fillModules();
        if (idx == PAGE_LOG) fillLog();
        if (idx == PAGE_SETTINGS) fillSettings();
        if (idx == PAGE_HOME && JobRunner.job != null) fillHome();
        paintStrip();
        paintNut();
    }

    private final Runnable atClose = this::closedByTime;
    private void closedByTime() { if (!destroyed && pad == null) refreshAll(); }

    private void refreshAll() {
        fillHome();
        fillModules();
        fillLog();
        if (current == PAGE_SETTINGS) fillSettings();
    }

    // =================== TRANG CHỦ ===================
    private View buildHome() {
        // chỉ thông tin + cổng root; mọi chức năng nằm ở Kiểm tra / Cài đặt (không để nút trùng)
        ScrollView sv = new ScrollView(this);
        homeCol = Ui.col(this);
        homeCol.setPadding(0, 0, 0, Ui.px(this, 96));
        sv.addView(homeCol);
        sv.setDefaultFocusHighlightEnabled(false);   // dùng phím rời: máy phủ xám cả trang
        sv.setOnScrollChangeListener((v, x, y, ox, oy) -> { if (nut != null) nut.cuon(y, y - oy); });
        return sv;
    }

    /** kết quả "rguard update" gần nhất do rguard gửi (update.txt): còn bản mới hơn bản đang cài không */
    /** module hoặc app có bản mới (nút cài ở góc). RootGuardK không cài bằng nút nên có thẻ riêng, xem {@link #kpmNews}. */
    static boolean updatePending(String t, String mod, String app) {
        if (t == null || !t.startsWith("UPDATE_AVAILABLE")) return false;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(module|app)=(\\S+)").matcher(t.split("\n")[0]);
        while (m.find()) {
            String v = m.group(2), cur = "module".equals(m.group(1)) ? mod : app;
            if (!"-".equals(v) && !v.equals(cur)) return true;
        }
        return false;
    }

    /** RootGuardK mới: null = không có; {phiên bản, "new" chưa tải | "got" đã tải, chờ Load | "try" đang chạy thử, chưa lưu, bản đang chạy} */
    static String[] kpmNews(String t, String running) {
        if (t == null || !t.startsWith("UPDATE_AVAILABLE")) return null;
        String v = null, saved = "";
        boolean got = false;
        for (String l : t.split("\n")) {
            if (l.startsWith("UPDATE_AVAILABLE")) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile(" kpm=([0-9][0-9.]{0,20})( |$)").matcher(l);
                if (m.find()) v = m.group(1);
            } else if (l.startsWith("kf=")) saved = l.substring(3).trim();
            else if (l.equals("kd=1")) got = true;
        }
        if (v == null || v.equals(saved)) return null;
        String run = running == null ? "" : running.trim();
        return new String[]{v, v.equals(run) ? "try" : got ? "got" : "new", run.isEmpty() ? saved : run};
    }

    /** chọn tin mới hơn giữa rguard (biết bản đã lưu, đã tải) và app tự hỏi (biết cả khi cổng đóng) */
    static String[] kpmNews(String file, String own, String running) {
        String[] a = kpmNews(file, running);
        String kf = "";
        for (String l : (file == null ? "" : file).split("\n")) if (l.startsWith("kf=")) kf = l;
        String[] b = own == null ? null : kpmNews(own + "\n" + kf, running);
        return b != null && "new".equals(b[1]) && (a == null || UpdCheck.newer(b[0], a[0])) ? b : a;
    }

    /** kết quả app tự hỏi GitHub, so với bản đang cài; null = không có gì mới */
    private String ownNews(String mod, String kpm) {
        return UpdCheck.line(getSharedPreferences("rg_ui", MODE_PRIVATE).getString("upd_rel", null), mod, kpm, BuildConfigInfo.version(this));
    }

    /** mở app: hỏi GitHub một lần, tối đa mỗi giờ (tắt được trong Nâng cao). Không chạy nền, không cần root. force = người dùng vừa bấm nút hỏi */
    private void askUpdate(boolean force) {
        final android.content.SharedPreferences sp = getSharedPreferences("rg_ui", MODE_PRIVATE);
        long now = System.currentTimeMillis(), next = sp.getLong("upd_next", 0);
        if (!force && (!sp.getBoolean("upd_ask", true) || now < next && next - now <= UpdCheck.OK_GAP)) return;
        sp.edit().putLong("upd_next", now + UpdCheck.FAIL_GAP).apply();
        new Thread(() -> {
            final String rel = UpdCheck.fetch();
            if (rel == null) return;
            sp.edit().putString("upd_rel", rel).putLong("upd_next", System.currentTimeMillis() + UpdCheck.OK_GAP).apply();
            ui.post(() -> { if (!destroyed) fillHome(); });
        }, "upd").start();
    }

    /** thẻ báo có bản mới của module / app, ghi rõ từ bản nào lên bản nào */
    private void addUpdNews(String mod, String own) {
        if (!updAvail || needReboot() || JobRunner.job != null && "upd".equals(JobRunner.job.slot)) return;
        String app = BuildConfigInfo.version(this), t = RgFiles.read(this, "update.txt");
        if (own == null && !updatePending(t, mod, app)) return;
        StringBuilder b = new StringBuilder();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(module|app)=([v0-9.]+)( |$)").matcher((own != null ? own : t).split("\n")[0]);
        while (m.find()) {
            boolean md = "module".equals(m.group(1));
            b.append(b.length() > 0 ? "\n" : "").append(md ? "Module " : "App ").append(md ? mod : app).append(" → ").append(m.group(2));
        }
        if (b.length() == 0) return;
        LinearLayout c = Ui.card(this);
        c.addView(Ui.title(this, S(R.string.upd_found), 16));
        c.addView(note(b.toString(), Ui.DIM, 4));
        Button go = Ui.primary(this, S(R.string.btn_update_install));
        go.setOnClickListener(v -> installUpdate());
        c.addView(go, fullLp(10));
        homeCol.addView(c, Ui.cardLp(this));
    }

    /** root do SukiSU quản lý (module ghi vào gate.txt) */
    private boolean ksu() { return "ksu".equals(RgFiles.kv(this, "gate.txt").get("root")); }

    /** cách giữ lâu dài bản đang chạy thử */
    int kpmKeep() { return ksu() ? R.string.kpm_try_ksu : R.string.kpm_try_d; }

    /** cách tự nạp bản mới tuỳ bản đang chạy: 0.20.1+ biết "nghi" (nhường chỗ) nên Load thử được; bản cũ hơn thì maint + Install. Không bao giờ Dỡ bỏ. */
    int kpmHow(String running) {
        boolean first = running == null || running.trim().isEmpty();
        if (ksu()) return first ? R.string.kpm_got_ksu_first : R.string.kpm_got_ksu;
        if (first) return R.string.kpm_got_first;
        String d = RgFiles.read(this, "kpm.txt");
        return d != null && d.contains(" nghi=1") ? R.string.kpm_got_d : R.string.kpm_got_old;
    }

    /** app Root Guard Tools đời cũ (đã gộp vào đây) */
    static final String OLD_TOOLS = "io.github.kduyxqlc.rgtools";

    /** còn app Tools cũ: nhắc gỡ. Không tự gỡ, vì tệp trong thư mục riêng của nó mất theo */
    private void addOldTools() {
        boolean con = true;
        try { getPackageManager().getPackageInfo(OLD_TOOLS, 0); } catch (Exception e) { con = false; }
        if (!con && !"left".equals(RgFiles.kv(this, "gate.txt").get("tools"))) return;
        LinearLayout c = Ui.card(this);
        if (!con) {   // đã gỡ nhưng cổng còn giữ chỗ của nó (chỉ bỏ được lúc mở bảo trì)
            c.addView(Ui.title(this, S(R.string.old_left), 16));
            c.addView(note(S(R.string.old_left_d), Ui.DIM, 4));
            Button b = Ui.secondary(this, S(R.string.old_left_go));
            b.setOnClickListener(v -> runInTerm("rguard sugate clean"));
            c.addView(b, fullLp(10));
            homeCol.addView(c, Ui.cardLp(this));
            return;
        }
        c.addView(Ui.title(this, S(R.string.old_tools), 16));
        c.addView(note(S(R.string.old_tools_d), Ui.DIM, 4));
        Button see = Ui.secondary(this, S(R.string.old_tools_files));
        see.setOnClickListener(v -> {
            App.go(this, new Intent(this, ToolsActivity.class).setAction(EntryActivity.FM).putExtra(EntryActivity.FM_PATH, "/data/data/" + OLD_TOOLS + "/files"));
        });
        Button del = Ui.primary(this, S(R.string.old_tools_del));
        del.setOnClickListener(v -> {
            android.net.Uri u = android.net.Uri.parse("package:" + OLD_TOOLS);
            try { startActivity(new Intent(Intent.ACTION_DELETE, u)); }
            catch (Exception e) { try { startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, u)); } catch (Exception ignored) { } }
        });
        c.addView(row2(see, del, 10));
        homeCol.addView(c, Ui.cardLp(this));
    }

    /** thẻ báo RootGuardK mới: chỉ tải về, người dùng tự Load trong APatch */
    private void addKpmNews(String running, String own) {
        String[] k = kpmNews(RgFiles.read(this, "update.txt"), own, running);
        if (k == null || JobRunner.job != null && "upd".equals(JobRunner.job.slot)) return;
        LinearLayout c = Ui.card(this);
        c.addView(Ui.title(this, S("try".equals(k[1]) ? R.string.kpm_try : R.string.kpm_new, k[0]), 16));
        c.addView(note("new".equals(k[1]) ? S(R.string.kpm_new_d, k[2]) : needReboot() && !"try".equals(k[1]) ? S(R.string.kpm_reboot_first) : S("got".equals(k[1]) ? kpmHow(running) : kpmKeep()), Ui.DIM, 4));
        if ("new".equals(k[1])) {
            Button b = Ui.primary(this, S(R.string.kpm_get));
            b.setOnClickListener(v -> runInTerm("rguard update install kpm"));
            c.addView(b, fullLp(10));
        } else if ("got".equals(k[1])) {
            Button b = Ui.secondary(this, S(R.string.kpm_why));
            b.setOnClickListener(v -> runInTerm("rguard kpm why"));
            c.addView(b, fullLp(10));
        } else if ("try".equals(k[1])) {
            Button b = Ui.secondary(this, S(R.string.kpm_test));
            b.setOnClickListener(v -> runInTerm("rguard test kpm"));
            c.addView(b, fullLp(10));
        }
        homeCol.addView(c, Ui.cardLp(this));
    }

    private void fillHome() {
        homeCol.removeAllViews();
        Map<String, String> g = RgFiles.kv(this, "gate.txt");
        // đổi ngôn ngữ bằng "rguard lang" trong terminal: app theo (dựng lại màn hình)
        if (Lang.followModule(this, g)) { recreate(); return; }
        String st0 = RgFiles.read(this, "status.txt");
        final int[] cnt = Report.counts(st0);
        final String st = cnt != null ? st0 : null; // tệp rỗng/hỏng: coi như chưa kiểm
        File stf = new File(RgFiles.dir(this), "status.txt");

        // đầu trang: logo + tên + phiên bản
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.px(this, 16);
        head.setPadding(p, p, p, Ui.px(this, 4));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_logo);
        head.addView(logo, new LinearLayout.LayoutParams(Ui.px(this, 44), Ui.px(this, 44)));
        LinearLayout ht = Ui.col(this);
        ht.setPadding(Ui.px(this, 12), 0, 0, 0);
        ht.addView(Ui.title(this, "Root Guard", 22));
        // dòng phiên bản đặt dưới cả hàng (không chung hàng với nút 🌐, kẻo bị bẻ dòng)
        TextView ver = Ui.text(this, 13, Ui.DIM);
        String rg = g.get("rg"), kpm = g.get("kpm");
        final String own = ownNews(rg, kpm);
        if (!needReboot() && updatePending(own, rg, BuildConfigInfo.version(this))) updAvail = true;
        if (updatePending(RgFiles.read(this, "update.txt"), rg, BuildConfigInfo.version(this))) updAvail = true;
        ver.setText((rg != null && !rg.isEmpty() ? S(R.string.ver_module, rg) : S(R.string.ver_module_none))
                + (kpm != null && !kpm.isEmpty() ? S(R.string.ver_kpm, kpm) : S(g.get("kpmrest") != null ? R.string.ver_kpm_rest : R.string.ver_kpm_none))
                + S(R.string.ver_app, BuildConfigInfo.version(this)));
        head.addView(ht, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ImageView bug = new ImageView(this);
        bug.setImageResource(R.drawable.ic_bug);
        bug.setImageTintList(ColorStateList.valueOf(Ui.TEXT));
        int bp = Ui.px(this, 11);
        bug.setPadding(bp, bp, bp, bp);
        bug.setBackground(Ui.pressable(this, Ui.outlined(this, Ui.CARD2, Ui.LINE, Ui.R_CHIP)));
        bug.setContentDescription(S(R.string.nav_log));
        bug.setClickable(true);
        bug.setOnClickListener(v -> show(PAGE_LOG));
        head.addView(bug, new LinearLayout.LayoutParams(Ui.px(this, 44), Ui.px(this, 44)));
        ImageView gear = new ImageView(this);
        gear.setImageResource(R.drawable.ic_update);
        gear.setImageTintList(ColorStateList.valueOf(updAvail ? Ui.RED : Ui.TEXT));
        int gp = Ui.px(this, 11);
        gear.setPadding(gp, gp, gp, gp);
        gear.setBackground(Ui.pressable(this, Ui.outlined(this, updAvail ? Ui.alpha(Ui.RED, 0x2E) : Ui.CARD2, updAvail ? Ui.RED : Ui.LINE, Ui.R_CHIP)));
        gear.setContentDescription(S(updAvail ? R.string.btn_update_install : R.string.btn_update_check));
        gear.setClickable(true);
        gear.setOnClickListener(v -> { if (updAvail) installUpdate(); else checkUpdate(); });
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(Ui.px(this, 44), Ui.px(this, 44));
        gl.setMargins(Ui.px(this, 8), 0, 0, 0);
        head.addView(gear, gl);
        homeCol.addView(head);
        ver.setPadding(p, 0, p, 0);
        homeCol.addView(ver);
        if (!jobHere(homeCol, "upd") && needReboot()) {
            LinearLayout rc = Ui.card(this);
            rc.addView(Ui.title(this, S(R.string.job_in_ok), 16));
            rc.addView(note(S(R.string.job_in_ok_d), Ui.DIM, 4));
            Button rb = Ui.primary(this, S(R.string.job_reboot));
            rb.setOnClickListener(v -> runInTerm("rguard update reboot"));
            rc.addView(rb, fullLp(10));
            homeCol.addView(rc, Ui.cardLp(this));
        }
        addUpdNews(rg, own);
        addKpmNews(kpm, own);
        addOldTools();

        if (st == null && g.isEmpty()) {
            // Chưa có tệp trạng thái (mới cài, hoặc cài lại / xoá dữ liệu app). RootGuardK có thể vẫn nhớ uid của app
            // (app=), nên vẫn cho mở bằng PIN: nhân trả lời bằng mã lỗi, mở được thì app tự xin rguard gửi trạng thái.
            LinearLayout c = Ui.card(this);
            c.addView(Ui.title(this, S(R.string.nc_title), 17));
            TextView t = Ui.text(this, 14, Ui.DIM);
            t.setText(S(R.string.nc_relink));
            t.setPadding(0, Ui.px(this, 8), 0, Ui.px(this, 10));
            c.addView(t);
            LinearLayout r = new LinearLayout(this);
            Button o1 = Ui.primary(this, S(R.string.btn_open));
            o1.setOnClickListener(v -> pinDialog("pin"));
            r.addView(o1, new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1));
            Button o2 = Ui.secondary(this, S(R.string.btn_open_pintotp));
            o2.setOnClickListener(v -> pinDialog("pin+totp"));
            LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1);
            l2.setMargins(Ui.px(this, 8), 0, 0, 0);
            r.addView(o2, l2);
            c.addView(r);
            TextView n = Ui.text(this, 13, Ui.DIM);
            n.setText(S(R.string.nc_root_note));
            n.setPadding(0, Ui.px(this, 12), 0, 0);
            c.addView(n);
            homeCol.addView(c, Ui.cardLp(this));
            LinearLayout c2 = Ui.card(this);
            c2.addView(Ui.title(this, S(R.string.nc_first), 16));
            TextView t2 = Ui.text(this, 14, Ui.DIM);
            t2.setText(S(R.string.nc_steps));
            t2.setPadding(0, Ui.px(this, 8), 0, 0);
            c2.addView(t2);
            homeCol.addView(c2, Ui.cardLp(this));
            addPartsCard(g);
            addDiagCard();
            return;
        }

        // thẻ trạng thái lớn
        int high = cnt != null ? cnt[0] : 0, warn = cnt != null ? cnt[1] : 0;
        int color = st == null ? Ui.DIM : high > 0 ? Ui.RED : warn > 0 ? Ui.WARN : Ui.OK;
        LinearLayout sc = Ui.card(this);
        // thẻ trạng thái: nền ánh màu trạng thái, viền cùng màu
        sc.setBackground(Ui.outlined(this, blend(Ui.CARD, color, 0.13f), Ui.alpha(color, 0x66), Ui.R_CARD));
        // gọn: một hàng tiêu đề + nút Báo cáo, một dòng số liệu, tối đa 2 cảnh báo (vừa một màn hình cùng cổng root và công cụ)
        LinearLayout tr = new LinearLayout(this);
        tr.setGravity(Gravity.CENTER_VERTICAL);
        TextView big = Ui.title(this, S(st == null ? R.string.st_unchecked : high > 0 ? R.string.st_danger : warn > 0 ? R.string.st_warn : R.string.st_safe), 21);
        big.setTextColor(color);
        tr.addView(big, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (st != null) {
            Button full = Ui.chip(this, S(R.string.btn_report_short));
            full.setOnClickListener(v -> secure(new AlertDialog.Builder(this).setTitle(S(R.string.report_title)).setMessage(st)
                    .setPositiveButton(S(R.string.btn_close), null).create()).show());
            tr.addView(full, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(this, 48)));
        }
        sc.addView(tr);
        TextView sum = Ui.text(this, 14, Ui.TEXT);
        sum.setText(st == null ? S(R.string.st_hint) : S(R.string.st_counts, high, warn)
                + (stf.isFile() ? " · " + DateFormat.format("HH:mm dd/MM", stf.lastModified()) : ""));
        sum.setPadding(0, Ui.px(this, 2), 0, 0);
        sc.addView(sum);
        if (st == null) sc.setOnClickListener(v -> show(PAGE_CHECK));
        else {
            // NGUY HIỂM trước rồi mới tới CHÚ Ý (báo cáo xếp nguy hiểm ở cuối: lấy hai dòng đầu thì có thể giấu mất nó)
            List<String> top = Report.alerts(st);
            for (int k = 0; k < Math.min(3, top.size()); k++) {
                String line = top.get(k);
                int lv = Report.level(line);
                TextView t = Ui.text(this, 13, lv == 2 ? Ui.RED : Ui.TEXT);
                t.setText((lv == 2 ? "✖ " : "⚠ ") + line.substring(line.indexOf(']') + 1).trim());
                t.setPadding(0, Ui.px(this, 6), 0, 0);
                sc.addView(t);
            }
            if (top.size() > 3) sc.addView(note(S(R.string.st_more, top.size() - 3), Ui.DIM, 6));
        }
        homeCol.addView(sc, Ui.cardLp(this));

        // thẻ cổng root
        LinearLayout gc = Ui.card(this);
        final Object[] now = GateLink.now(this, g);
        String state = gateState(g);
        String left = (Long) now[1] > 0 ? String.valueOf(((Long) now[1] - System.currentTimeMillis()) / 1000) : g.getOrDefault("left", "0");
        // cổng tự đóng khi hết giờ: vẽ lại đúng lúc đó
        ui.removeCallbacks(atClose);
        if ("open".equals(state) && (Long) now[1] > 0) ui.postDelayed(atClose, (Long) now[1] - System.currentTimeMillis() + 1000);
        TextView gt = Ui.title(this, S("open".equals(state) ? R.string.gate_open : "closed".equals(state) ? R.string.gate_closed : R.string.gate_off), 18);
        gt.setTextColor("open".equals(state) ? Ui.WARN : Ui.TEXT);
        gc.addView(gt);
        TextView gd = Ui.text(this, 13, Ui.DIM);
        String mode = GateLink.mode(this, g);
        final boolean lost = "closed".equals(state) && GateLink.isLost(this, g);
        String maint = g.getOrDefault("maint", "");
        gd.setText("off".equals(state) ? S(R.string.gate_setup_hint) : lost ? S(R.string.gate_lost)
                : ("open".equals(state) ? S(R.string.gate_left, secs(left)) : "")
                + S(R.string.gate_mode, modeName(mode))
                + (maint.startsWith("MO") ? "\n" + S(R.string.gate_maint_open) : maint.startsWith("KHOA") ? "\n" + S(R.string.gate_maint_closed) : "")
                + ("1".equals(g.get("linked")) ? "" : "\n" + S(R.string.gate_unlinked)));
        gd.setPadding(0, Ui.px(this, 4), 0, Ui.px(this, 10));
        gc.addView(gd);
        LinearLayout gb = new LinearLayout(this);
        if (!"off".equals(state)) {
            boolean isOpen = "open".equals(state);
            // cổng đang mở: nút nổi bật là Đóng cổng
            Button open = isOpen ? Ui.secondary(this, S(R.string.btn_reopen)) : Ui.primary(this, S(R.string.btn_open));
            open.setOnClickListener(v -> pinDialog(mode));
            gb.addView(open, new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1));
            Button close = isOpen ? Ui.primary(this, S(R.string.btn_close_gate)) : Ui.secondary(this, S(R.string.btn_close_gate));
            close.setOnClickListener(v -> {
                Sessions.I.setGate("closed", 0, g.get("rg"), false);   // khoá phiên root trong Terminal ngay, không chờ nhân trả lời
                bg.execute(() -> {
                    Gate.close();
                    GateLink.save(this, "closed", 0);
                    ui.post(() -> { if (!destroyed) refreshAll(); });
                });
            });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1);
            cl.setMargins(Ui.px(this, 8), 0, 0, 0);
            if (isOpen) gb.addView(close, cl);   // cổng đang đóng: chỉ cần nút mở
        }
        gc.addView(gb);
        if (!"off".equals(state) && !lost && !"1".equals(g.get("linked"))) {
            Button in = Ui.secondary(this, S(R.string.gate_put));
            in.setOnClickListener(v -> runInTerm("rguard app link"));
            gc.addView(in, fullLp(10));
        }
        homeCol.addView(gc, Ui.cardLp(this));
        addPartsCard(g);
        addLogCard();
    }

    /** rguard maint on|het|off bằng root; dòng áp chót là câu trả lời cho người dùng */
    private void maintCmd(String what) {
        new Thread(() -> {
            String o = Gate.runRoot(Gate.CLEAN + " " + Gate.RG + " maint " + what + " 2>&1; true", 4096);
            String[] l = o == null ? new String[0] : o.trim().split("\n");
            runOnUiThread(() -> {
                Tip.makeText(this, l.length > 1 ? l[l.length - 2].trim() : S(R.string.mu_noroot), Tip.LENGTH_LONG).show();
                refreshAll();
            });
        }).start();
    }

    // ---------- RootGuardK + bảo vệ bộ nhớ app (từ kpm.txt, protect.txt do rguard gửi) ----------
    private void addKpmCard(Map<String, String> g, boolean gateOpen) {
        String kv = g.get("kpm");
        String kt = RgFiles.read(this, "kpm.txt");
        LinearLayout c = Ui.card(this);
        if (kv == null || kv.isEmpty()) {
            c.addView(Ui.title(this, "RootGuardK", 16));
            TextView t = Ui.text(this, 13, Ui.DIM);
            t.setText(GateLink.isLost(this, g) ? S(R.string.kpm_lost) : g.get("kpmrest") != null ? S(R.string.kpm_rest) : S(R.string.kpm_none) + "\n" + S(R.string.set_maint_nokpm));
            t.setPadding(0, Ui.px(this, 4), 0, 0);
            c.addView(t);
            addKernelNote(c);
            cardInto().addView(c, Ui.cardLp(this));
            return;
        }
        c.addView(Ui.title(this, "RootGuardK " + kv, 16));
        String mode = null, lock = null, apps = null;
        if (kt != null) for (String l : kt.split("\n")) {
            if (l.startsWith("mode ")) mode = l.split(" ")[1];
            else if (l.startsWith("lock ")) lock = l.split(" ")[1];
            else if (l.startsWith("protect ")) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("apps=([0-9,]+)").matcher(l);
                if (m.find()) apps = m.group(1);
            }
        }
        String maint = g.getOrDefault("maint", "");
        long ml = parseLong(maint.replaceAll("[^0-9]", ""));
        TextView t = Ui.text(this, 13, Ui.DIM);
        t.setText(S(R.string.kpm_line, S("CHAN".equals(mode) ? R.string.kpm_mode_block : R.string.kpm_mode_watch),
                S("KHONG".equals(lock) ? R.string.kpm_lock_none : "KHOA".equals(lock) ? R.string.kpm_lock_on : R.string.kpm_lock_off))
                + "\n" + (maint.startsWith("MO") && ml > 0 ? S("2".equals(g.get("maintlv")) ? R.string.kpm_maint_all : "1".equals(g.get("maintlv")) ? R.string.kpm_maint_some : R.string.kpm_maint_left, secs(String.valueOf(ml)))
                        : S(maint.startsWith("MO") ? R.string.gate_maint_open : R.string.gate_maint_closed)));
        t.setPadding(0, Ui.px(this, 4), 0, 0);
        c.addView(t);
        if ("ksu".equals(g.get("root")) && RgFiles.atLeast(this, 2, 54)) {
            // SukiSU: ra lệnh cho RootGuardK ngay tại đây, có câu trả lời bằng chữ (ô Thực thi của SukiSU chỉ ghi "Thành công")
            boolean mo = maint.startsWith("MO") && ml > 0;
            Button mb = mo ? Ui.primary(this, S(R.string.mt_close)) : Ui.secondary(this, S(R.string.mt_open));
            mb.setOnClickListener(v -> maintCmd(mo ? "off" : "on"));
            Button mh = Ui.secondary(this, S(R.string.mt_all));
            mh.setOnClickListener(v -> secure(new AlertDialog.Builder(this).setTitle(R.string.mt_all).setMessage(R.string.mt_all_ask).setNegativeButton(R.string.btn_cancel, null)
                    .setPositiveButton(R.string.mt_all, (d, i) -> maintCmd("het")).create()).show());
            c.addView(row2(mb, mh, 10));
            c.addView(note(S(R.string.set_maint_how_ksu), Ui.DIM, 6));
        } else c.addView(note(S(R.string.set_maint_how), Ui.DIM, 4));
        addKernelNote(c);

        // app được bảo vệ: protect.txt (uid<TAB>gói, gói trống = đã gỡ); bản module cũ chỉ có uid trong kpm.txt
        java.util.LinkedHashMap<String, String> prot = new java.util.LinkedHashMap<>();
        String pt = RgFiles.read(this, "protect.txt");
        if (pt != null) for (String l : pt.split("\n")) {
            String[] a = l.split("\t", -1);
            if (a.length >= 1 && a[0].matches("[0-9]{1,9}")) prot.put(a[0], a.length > 1 ? a[1].trim() : "");
        } else if (apps != null) for (String u : apps.split(",")) if (!u.isEmpty()) prot.put(u, null);
        TextView pt2 = Ui.title(this, S(R.string.apm_title, prot.size()), 15);
        pt2.setPadding(0, Ui.px(this, 14), 0, 0);
        c.addView(pt2);
        StringBuilder names = new StringBuilder();
        for (Map.Entry<String, String> e : prot.entrySet()) {
            final String uid = e.getKey(), pkg = e.getValue();
            if (pkg == null || !pkg.isEmpty()) {
                names.append(names.length() > 0 ? ", " : "").append(pkg == null ? "uid " + uid : appLabel(pkg));
                continue;
            }
            // app đã gỡ: không còn trong danh sách chọn nên phải bỏ được ngay ở đây
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView gone = note(S(R.string.apm_orphan, uid) + " - " + S(R.string.apm_orphan_note), Ui.WARN, 6);
            row.addView(gone, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            if (gateOpen) {
                Button off = Ui.secondary(this, S(R.string.btn_apm_off));
                off.setOnClickListener(v -> apmSet(false, uid, S(R.string.apm_orphan, uid)));
                LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(this, 44));
                ol.setMargins(Ui.px(this, 8), 0, 0, 0);
                off.setMinWidth(Ui.px(this, 72));
                row.addView(off, ol);
            }
            c.addView(row);
        }
        c.addView(note(names.length() > 0 ? names.toString() : S(R.string.apm_none), Ui.DIM, 4));
        // app tự được bảo vệ (module v2.38.1+): chưa có thì nói rõ khi nào có
        String kd = RgFiles.read(this, "kpm.txt");   // RootGuardK 0.21: luôn bảo vệ app đã liên kết, kể cả ngoài danh sách
        if (!(kd != null && kd.contains(" self=1")) && (prot.isEmpty() || !prot.containsKey(String.valueOf(android.os.Process.myUid()))))
            c.addView(note(S(R.string.apm_self), Ui.WARN, 4));
        {
            Button add = Ui.secondary(this, S(R.string.btn_apm_add));
            // cổng đóng / ngoài bảo trì: vẫn mở được danh sách, dòng mờ + gợi ý
            add.setOnClickListener(v -> {
                add.setEnabled(false);
                fresh(() -> { add.setEnabled(true); protectDialog(); });
            });
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(this, 44));
            al.setMargins(0, Ui.px(this, 10), 0, 0);
            c.addView(add, al);
        }
        cardInto().addView(c, Ui.cardLp(this));
    }

    private long freshAt, probeAt;

    /** gate.txt nói chưa có KPM / chưa có cổng: hỏi su thật. Còn root thì xin trạng thái mới (KPM có thể vừa nạp), mất root thì hiện nút mở cổng. */
    private void probe(Map<String, String> g) {
        long now = System.currentTimeMillis();
        if (now - probeAt < 5000) return;
        final boolean ask = now - freshAt > 60000;
        probeAt = now;
        bg.execute(() -> {
            boolean root = Gate.hasRoot();
            if (root) { if (!ask) return; freshAt = now; Gate.syncAsRoot(); }
            else if (!GateLink.everSet(this, g) || GateLink.isLost(this, g)) return;
            else GateLink.lost(this);
            ui.post(() -> { if (!destroyed && pad == null) refreshAll(); });
        });
    }

    /** cổng đang mở: xin module gửi lại trạng thái (bảo trì, danh sách bảo vệ…) rồi chạy then; cổng đóng thì chạy luôn với dữ liệu đang có */
    private void fresh(Runnable then) {
        Map<String, String> g = RgFiles.kv(this, "gate.txt");
        long now = System.currentTimeMillis();
        boolean can = g.get("rg") != null && !g.getOrDefault("kpm", "").isEmpty() && !"closed".equals(gateState(g)) && !JobRunner.busy();
        if (g.get("rg") != null && g.getOrDefault("kpm", "").isEmpty() && !JobRunner.busy()) probe(g);
        if (!can || then == null && now - freshAt < 5000) { if (then != null) then.run(); return; }
        freshAt = now;
        bg.execute(() -> {
            Gate.syncAsRoot();
            ui.post(() -> { if (destroyed) return; if (pad == null) refreshAll(); if (then != null) then.run(); });
        });
    }

    /** danh sách app được bảo vệ bộ nhớ, luôn theo trạng thái vừa hỏi lại */
    private void protectDialog() {
        Map<String, String> g = RgFiles.kv(this, "gate.txt");
        boolean open = !"closed".equals(gateState(g)), canEdit = open && !g.getOrDefault("maint", "").startsWith("KHOA");
        java.util.HashSet<Integer> pu = new java.util.HashSet<>();
        String pt = RgFiles.read(this, "protect.txt");
        if (pt != null) for (String l : pt.split("\n")) try { pu.add(Integer.parseInt(l.split("\t")[0])); } catch (Exception ignored) { }
        AppManager.protectPicker(this, pu, canEdit, S(open ? R.string.apm_need_maint : R.string.apm_need_gate), (pkg, label, on) -> apmSet(on, pkg, label));
    }

    /** tên hiển thị của app (Android 11+ có thể ẩn app khác: khi đó dùng tên gói) */
    private String appLabel(String pkg) {
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            return pkg;
        }
    }

    /** rguard protect add|del qua su; KHOA = ngoài bảo trì */
    private void apmSet(boolean add, String target, String shown) {
        Tip.makeText(this, S(R.string.apm_busy), Tip.LENGTH_SHORT).show();
        bg.execute(() -> {
            String r = Gate.protect(add, target);
            if (r != null && "OK".equals(r)) Gate.syncAsRoot();
            ui.post(() -> {
                if (destroyed) return;
                String msg = r == null ? S(R.string.apm_noroot) : "OK".equals(r) ? S(add ? R.string.apm_done_on : R.string.apm_done_off, shown)
                        : "KHOA".equals(r) ? S(R.string.apm_need_maint) : S(R.string.apm_err, r.replaceFirst("^LOI ", ""));
                Tip.makeText(this, msg, Tip.LENGTH_LONG).show();
                refreshAll();
            });
        });
    }

    // ---------- báo lỗi / chẩn đoán (cuối Trang chủ, ít nổi bật) ----------
    private void addDiagCard() {
        if (jobHere(cardInto(), "diag")) return;
        LinearLayout c = Ui.card(this);
        c.addView(Ui.title(this, S(R.string.diag_title), 16));
        TextView t = Ui.text(this, 13, Ui.DIM);
        String st0 = RgFiles.read(this, "selftest.txt");
        maybeAutoAppCheck(st0);
        Report.Parsed p = Report.parse(fullLog(st0));
        t.setText(p.sums.isEmpty()
                ? S(R.string.diag_hint)
                : S(R.string.diag_last, p.when != null ? " " + p.when : "", p.ok(), p.bad())
                        + (p.total != null ? " · " + p.total : ""));
        t.setPadding(0, Ui.px(this, 4), 0, Ui.px(this, 10));
        c.addView(t);
        if (!p.fails.isEmpty()) {   // chỗ hỏng hiện ngay, không cần đọc log
            TextView f = Ui.text(this, 13, Ui.WARN);
            f.setText(android.text.TextUtils.join("\n", p.fails));
            f.setPadding(0, 0, 0, Ui.px(this, 10));
            c.addView(f);
        }
        LinearLayout r1 = new LinearLayout(this);
        Button all = Ui.secondary(this, S(R.string.btn_test_all));
        all.setOnClickListener(v -> runInTerm("rguard selftest"));
        Button send = Ui.secondary(this, S(R.string.btn_send_log));
        send.setOnClickListener(v -> sendLogDialog());
        r1.addView(all, new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1));
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1);
        l2.setMargins(Ui.px(this, 8), 0, 0, 0);
        r1.addView(send, l2);
        c.addView(r1);
        LinearLayout r2 = new LinearLayout(this);
        Button copy = Ui.secondary(this, S(R.string.btn_copy_log));
        copy.setOnClickListener(v -> copyLog());
        r2.addView(copy, new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1));
        Button gh = Ui.secondary(this, S(R.string.btn_github));
        gh.setOnClickListener(v -> issueDialog());
        LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1);
        l3.setMargins(Ui.px(this, 8), 0, 0, 0);
        r2.addView(gh, l3);
        c.addView(r2, fullLp(8));
        // kiểm phía app (gộp từ Cài đặt; cập nhật: nút góc trên Trang chủ, gói: lối tắt Trang chủ)
        Button ac = Ui.secondary(this, S(appChecking ? R.string.btn_app_checking : R.string.btn_app_check));
        ac.setEnabled(!appChecking);
        ac.setOnClickListener(v -> { runAppCheck(() -> { fillSettings(); showAppCheck(); }); fillSettings(); });
        c.addView(ac, fullLp(8));
        c.addView(note(S(R.string.diag_need), Ui.DIM, 6));
        cardInto().addView(c, Ui.cardLp(this));
    }

    private void checkUpdate() {
        updAvail = false;
        updAsked = true;
        // module trước 2.38 chỉ in kết quả trong terminal: app tự hỏi GitHub để Trang chủ cũng biết
        if (!jobReady(rgVer(this))) askUpdate(true);
        runInTerm("rguard update");
    }

    private void installUpdate() {
        updAvail = false;
        runInTerm("rguard update install");
    }

    // ---------- mở cổng bằng vân tay (tuỳ chọn, mặc định tắt) ----------
    /** Luôn hiện công tắc; thiếu điều kiện thì mờ + một dòng nói rõ thiếu gì, chạm để tới đúng chỗ sửa. */
    private void addBioToggle(LinearLayout card, String state, String mode) {
        final int bs = Bio.status(this);
        String miss = null;
        Runnable fix = null;
        if (bs == Bio.OLD_ANDROID || bs == Bio.NO_HARDWARE) miss = Bio.missing(this, bs);
        else if ("off".equals(state)) { miss = S(R.string.need_gate); fix = () -> runInTerm("rguard sugate setup"); }
        else if ("totp".equals(mode)) miss = S(R.string.bio_need_pinmode);
        else if (bs != Bio.OK) {
            miss = Bio.missing(this, bs);
            if (Bio.fixIntent(bs) != null) fix = () -> Bio.openFix(this, bs);
        }
        LinearLayout box = Ui.toggle(this, S(R.string.bio_toggle), Bio.wanted(this), miss, fix, (v, on) -> {
            Bio.setWanted(this, on);
            if (on) Tip.makeText(this, S(R.string.bio_state_wait), Tip.LENGTH_LONG).show();
            fillHome();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.px(this, 10), 0, 0);
        card.addView(box, lp);
        if (miss == null && Bio.wanted(this)) {
            TextView t = Ui.text(this, 13, Ui.DIM);
            t.setText(S(Bio.enrolled(this) ? R.string.bio_state_saved : R.string.bio_state_wait));
            card.addView(t);
        }
    }

    /** hỏi vân tay, điền PIN vào màn nhập */
    private void bioFill() { bioFill(true); }

    /**
     * Vân tay ở màn nhập: chế độ có mã + đã lưu khoá TOTP -> một lần chạm lấy PIN (nếu đã lưu) và tạo mã 6 số, gửi luôn.
     * Không thì chỉ điền PIN như trước. tap = người dùng bấm nút Vân tay (tự hỏi thì bỏ qua khi lần trước mã bị từ chối).
     */
    private void bioFill(boolean tap) {
        if (pad == null || bioCancel != null || pad.isBusy()) return;
        final PinPad target = pad;
        boolean codeAuto = padMode.contains("totp") && TotpVault.ready(this) && (tap || !TotpVault.bad(this));
        if (codeAuto && (target.hasPin() || Bio.enrolled(this))) { autoCode(target); return; }
        if (target.isCodeStep() || "totp".equals(padMode) || !Bio.enrolled(this)) return;
        bioCancel = Bio.unlock(this, (pin, err) -> {
            bioCancel = null;
            if (destroyed || pad != target) { if (pin != null) java.util.Arrays.fill(pin, '\0'); return; }
            if (pin != null) target.usePin(pin);
            else if (err != null) target.setMessage(err);
        });
    }

    private void autoCode(final PinPad target) {
        autoTried = true;
        final boolean withPin = !target.hasPin();
        long st0 = Totp.pickStep(System.currentTimeMillis(), TotpVault.lastStep(this));
        if (st0 < 0) { target.setMessage(S(R.string.totp_wait, -st0)); return; }
        bioCancel = TotpVault.unlock(this, withPin, S(R.string.totp_bio_title), (pin, key, err) -> {
            bioCancel = null;
            if (destroyed || pad != target) {
                if (pin != null) java.util.Arrays.fill(pin, '\0');
                if (key != null) java.util.Arrays.fill(key, (byte) 0);
                return;
            }
            // tính lại sau khi chạm (người dùng có thể chờ lâu ở hộp vân tay)
            long st = key == null ? -1 : Totp.pickStep(System.currentTimeMillis(), TotpVault.lastStep(this));
            if (key == null || st < 0) {
                if (key != null) java.util.Arrays.fill(key, (byte) 0);
                if (pin != null) target.usePin(pin);   // PIN có rồi: gõ mã tay
                if (st < -1 || key != null) target.setMessage(S(R.string.totp_wait, -st));
                else if (err != null) target.setMessage(err);
                return;
            }
            String code = Totp.fmt(Totp.code(key, st));
            java.util.Arrays.fill(key, (byte) 0);
            autoStep = st;
            target.useAuto(pin, code);
        });
    }

    @Override
    protected void onActivityResult(int req, int res, android.content.Intent data) {
        if (totpUi != null && totpUi.onResult(req, res, data)) return;
        if (TermFont.onResult(this, req, res, data, this::fillSettings)) return;
        super.onActivityResult(req, res, data);
    }

    /** phần thêm của app vào log (chỉ ở máy, khi sao chép) */
    /** selftest của module + phần "### app" của lần tự kiểm app gần nhất */
    private String fullLog(String selftest) {
        String a = AppCheck.last(this);
        // phần tự kiểm đã có phiên bản, lần khởi động, lần văng: chỉ thêm dòng tường lửa
        String x = a == null ? appSection() : a.trim() + "\n" + appSection().replaceFirst("(?s)^.*\n(tường lửa: [^\n]*\n).*$", "$1");
        if (a != null) x = "\n" + x;
        if (selftest == null || selftest.isEmpty()) return x;
        return selftest + x;
    }

    private AppCheck.State appState() {
        AppCheck.State st = new AppCheck.State();
        st.secure = (getWindow().getAttributes().flags & android.view.WindowManager.LayoutParams.FLAG_SECURE) != 0;
        st.updAvail = updAvail;
        st.updChecked = updAsked;
        st.storage = Files.hasAccess(this);
        return st;
    }

    /** chạy tự kiểm app ở luồng nền rồi vẽ lại Trang chủ; then (có thể null) chạy sau đó trên luồng chính */
    private void runAppCheck(Runnable then) {
        if (appChecking) { if (then != null) then.run(); return; }
        appChecking = true;
        final AppCheck.State st = appState();
        fillHome();
        bg.execute(() -> {
            try { AppCheck.run(this, st); } catch (Exception ignored) { }
            ui.post(() -> {
                appChecking = false;
                if (destroyed) return;
                fillHome();
                if (then != null) then.run();
            });
        });
    }

    /** kết quả tự kiểm app hiện ngay tại chỗ bấm (trước đây chỉ ghi vào Trang chủ nên bấm xong không thấy gì) */
    AlertDialog showAppCheck() {
        String t = AppCheck.last(this);
        int[] n = AppCheck.tally(t);
        TextView v = Ui.text(this, 14, Ui.TEXT);
        v.setText(t == null ? S(R.string.appchk_fail) : AppCheck.pretty(t));
        v.setTextIsSelectable(true);
        int p = Ui.px(this, 20);
        v.setPadding(p, p / 2, p, p / 2);
        ScrollView sv = new ScrollView(this);
        sv.addView(v);
        AlertDialog d = secure(new AlertDialog.Builder(this)
                .setTitle(t == null ? S(R.string.btn_app_check) : n[1] > 0 ? S(R.string.appchk_bad, n[1]) : S(R.string.appchk_ok, n[0]))
                .setView(sv).setPositiveButton(android.R.string.ok, null).create());
        d.show();
        return d;
    }

    /** Test toàn bộ vừa xong (selftest.txt mới): tự chạy phần kiểm của app một lần cho log đó */
    private void maybeAutoAppCheck(String selftest) {
        if (selftest == null || selftest.isEmpty() || appChecking) return;
        String stamp = Report.parse(selftest).when;
        if (stamp == null) return;
        android.content.SharedPreferences sp = getSharedPreferences("rg", MODE_PRIVATE);
        if (stamp.equals(sp.getString("appcheck_for", null)) && AppCheck.last(this) != null) return;
        sp.edit().putString("appcheck_for", stamp).apply();
        ui.post(() -> runAppCheck(null));
    }

    private String appSection() {
        String st = App.lastStartup(this), cr = App.crash(this);
        return "\n### app\nphiên bản: " + BuildConfigInfo.version(this) + "\nkhởi động: " + (st != null ? st : "?")
                + "\ntường lửa: " + Fw.state(this)
                + "\nvăng gần nhất: " + (cr != null && !cr.trim().isEmpty() ? "\n" + cr.trim() : "không có") + "\n" + App.exits(this);
    }

    /** kênh liên hệ của tác giả, cho người chưa dùng GitHub */
    static final String AUTHOR_FB = "https://www.facebook.com/share/1ARMXWuDwJ/";

    private boolean oldLogOk;

    /** Gửi log cho tác giả bằng tệp: nhắc gửi riêng (log có tên app trên máy), rồi mở bảng chia sẻ của Android. */
    AlertDialog sendLogDialog() {
        if (RgFiles.read(this, "selftest.txt") == null) {
            Tip.makeText(this, S(R.string.toast_no_log), Tip.LENGTH_LONG).show();
            return null;
        }
        String log = RgFiles.read(this, "selftest.txt"), was = Report.logModule(log), cur = RgFiles.kv(this, "gate.txt").get("rg");
        if (!oldLogOk && was != null && cur != null && !was.equals(cur)) {
            // log của bản trước: gửi đi thì người nhận soi nhầm bản
            AlertDialog o = new AlertDialog.Builder(this).setTitle(S(R.string.log_old)).setMessage(S(R.string.log_old_d, was, String.valueOf(Report.parse(log).when), cur))
                    .setPositiveButton(S(R.string.btn_test_all), (x, y) -> runInTerm("rguard selftest"))
                    .setNeutralButton(S(R.string.log_old_send), (x, y) -> { oldLogOk = true; sendLogDialog(); oldLogOk = false; })
                    .setNegativeButton(S(R.string.btn_cancel), null).create();
            secure(o).show();
            return o;
        }
        AlertDialog d = new AlertDialog.Builder(this).setTitle(S(R.string.btn_send_log)).setMessage(S(R.string.send_log_msg))
                .setPositiveButton(S(R.string.send_log_go), (x, y) -> shareLog())
                .setNeutralButton(S(R.string.send_log_fb), (x, y) -> openUrl(AUTHOR_FB))
                .setNegativeButton(S(R.string.btn_cancel), null).create();
        secure(d).show();
        return d;
    }

    private void shareLog() {
        String t0 = RgFiles.read(this, "selftest.txt");
        runAppCheck(() -> {
            String t = fullLog(t0), n = reportInfo().logName;
            if (n == null || !n.matches(ShareProvider.LOG_NAME)) n = "RootGuard_test_0.txt";
            java.io.File dir = ShareProvider.logDir(this), f = new java.io.File(dir, n);
            dir.mkdirs();
            java.io.File[] old = dir.listFiles();
            if (old != null) for (java.io.File o : old) o.delete();
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(f)) {
                out.write((t == null ? "" : t).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            } catch (Exception e) {
                Tip.makeText(this, S(R.string.send_log_fail), Tip.LENGTH_LONG).show();
                return;
            }
            android.net.Uri u = ShareProvider.logUri(this, n);
            Intent it = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, u)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            it.setClipData(android.content.ClipData.newRawUri(n, u));
            startActivity(Intent.createChooser(it, S(R.string.btn_send_log)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        });
    }

    private void copyLog() {
        String t0 = RgFiles.read(this, "selftest.txt");
        // chạy lại phần kiểm app cho số liệu mới nhất, rồi sao chép
        runAppCheck(() -> {
            String t = fullLog(t0);
            if (t == null || t.isEmpty()) {
                Tip.makeText(this, S(R.string.toast_no_log), Tip.LENGTH_LONG).show();
                return;
            }
            android.content.ClipboardManager cm = getSystemService(android.content.ClipboardManager.class);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("Root Guard selftest", t));
            Tip.makeText(this, S(R.string.toast_copied, t.length()), Tip.LENGTH_LONG).show();
        });
    }

    Report.Info reportInfo() {
        Report.Info i = new Report.Info();
        Map<String, String> g = RgFiles.kv(this, "gate.txt");
        i.model = Build.MODEL;
        i.android = Build.VERSION.RELEASE;
        i.sdk = Build.VERSION.SDK_INT;
        i.module = g.get("rg");
        i.kpm = g.get("kpm");
        i.app = BuildConfigInfo.version(this);
        String st = App.lastStartup(this);
        i.startup = st;
        i.crash = App.crash(this);
        String log = RgFiles.read(this, "selftest.txt");
        i.logName = Report.logName(log);
        return i;
    }

    /** Xem trước đúng nội dung sẽ đăng CÔNG KHAI, rồi mới mở trình duyệt. */
    AlertDialog issueDialog() {
        Report.Info info = reportInfo();
        Report.Parsed p = Report.parse(fullLog(RgFiles.read(this, "selftest.txt")));
        return postDialog(S(R.string.btn_github), Report.title(info, p), Report.fitBody(info, p), false);
    }

    /** nhờ hỗ trợ cho đời nhân này: chỉ có tên máy và phiên bản, người dùng xem trước rồi mới gửi */
    AlertDialog kernelDialog() {
        Report.Info i = reportInfo();
        String k = System.getProperty("os.version");
        String t = KernelInfo.title(i, k), hw = KernelInfo.hardware(Build.DEVICE, Build.VERSION.SDK_INT >= 31 ? Build.BOARD + " " + Build.SOC_MODEL : Build.BOARD + " " + Build.HARDWARE, Build.DISPLAY, Build.VERSION.SECURITY_PATCH);
        return postDialog(S(R.string.kn_send), t, KernelInfo.fit(t, KernelInfo.body(i, k, Build.MANUFACTURER, RgFiles.read(this, "kpmtest.txt"), RgFiles.read(this, "kpmcrash.txt"), hw + KernelInfo.attach(RgFiles.read(this, "kernelfile.txt")), RgFiles.read(this, "kernel.txt"))), true);
    }

    /** hướng dẫn có hình trong README: Lấy nhân gốc, tạo bài, đính kèm tệp */
    static final String GUIDE_URL = "https://github.com/kduyxqlc/rootguard#gui-nhan";

    /** lời nhắc nhân chưa thử + nút gửi thông tin máy; nhân đã thử thì không hiện gì */
    private void addKernelNote(LinearLayout c) {
        String k = System.getProperty("os.version");
        int lv = KernelInfo.level(k);
        if (!jobHere(c, "kpm") && RgFiles.atLeast(this, 2, 42)) {
            Button x = Ui.secondary(this, S(R.string.kn_check));
            x.setOnClickListener(v -> runInTerm("rguard kernel"));
            c.addView(x, fullLp(8));
            c.addView(note(S(R.string.kn_check_d), Ui.DIM, 4));
            c.addView(need(Need.ROOT | Need.NO_KPM, 2));
            Button y = Ui.secondary(this, S(R.string.kn_boot));
            y.setOnClickListener(v -> runInTerm("rguard kernel xuat"));
            c.addView(y, fullLp(8));
            c.addView(note(S(R.string.kn_boot_d), Ui.DIM, 4));
            c.addView(need(Need.ROOT | Need.NO_KPM, 2));
            Button z = Ui.secondary(this, S(R.string.kn_guide));
            z.setOnClickListener(v -> openUrl(GUIDE_URL));
            c.addView(z, fullLp(8));
        }
        if (lv == KernelInfo.TESTED) return;
        c.addView(note(getString(lv == KernelInfo.NO_LOCK ? R.string.kn_nolock : lv == KernelInfo.EMULATED ? R.string.kn_emu : R.string.kn_untested, KernelInfo.shortVer(k)), Ui.WARN, 8));
        Button b = Ui.secondary(this, S(R.string.kn_send));
        b.setOnClickListener(v -> kernelDialog());
        c.addView(b, fullLp(8));
    }

    private AlertDialog postDialog(String head, final String title, final String body, boolean fb) {
        LinearLayout col = Ui.col(this);
        int pad = Ui.px(this, 20);
        col.setPadding(pad, Ui.px(this, 8), pad, 0);
        TextView warn = Ui.text(this, 14, Ui.WARN);
        warn.setText(S(R.string.issue_warn));
        col.addView(warn);
        TextView pre = Ui.text(this, 12, Ui.TEXT);
        pre.setTypeface(Typeface.MONOSPACE);
        pre.setTextIsSelectable(true);
        pre.setText(S(R.string.issue_title_label) + title + "\n\n" + body);
        pre.setPadding(Ui.px(this, 10), Ui.px(this, 10), Ui.px(this, 10), Ui.px(this, 10));
        pre.setBackground(Ui.round(this, Ui.CARD2, 8));
        ScrollView sv = new ScrollView(this);
        sv.addView(pre);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(this, 340));
        sl.setMargins(0, Ui.px(this, 12), 0, 0);
        col.addView(sv, sl);
        AlertDialog.Builder db = new AlertDialog.Builder(this).setTitle(head).setView(col)
                .setNegativeButton(S(R.string.btn_cancel), null)
                // mở bằng app GitHub (nếu có) hoặc trình duyệt của máy
                .setPositiveButton(S(R.string.btn_open_github), (x, y) -> openUrl(Report.url(title, body)));
        // không có tài khoản GitHub: chép nội dung rồi nhắn cho tác giả
        if (fb) db.setNeutralButton(S(R.string.kn_fb), (x, y) -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Root Guard", title + "\n\n" + body));
            Tip.makeText(this, S(R.string.kn_copied), Tip.LENGTH_LONG).show();
            openUrl(AUTHOR_FB);
        });
        AlertDialog d = db.create();
        secure(d).show();
        return d;
    }

    private static long parseLong(String s) {
        try { return Long.parseLong(s.trim()); } catch (Exception e) { return 0; }
    }

    private String secs(String s) {
        try {
            int v = Integer.parseInt(s);
            return v >= 60 ? S(R.string.unit_min, v / 60) : S(R.string.unit_sec, v);
        } catch (Exception e) {
            return "?";
        }
    }

    private String modeName(String m) {
        return S("pin+totp".equals(m) ? R.string.mode_pintotp : "totp".equals(m) ? R.string.mode_totp : R.string.mode_pin);
    }

    /**
     * Tiếng Việt / English / Theo máy: lưu, đẩy sang rguard nếu có root (cổng mở), dựng lại màn hình.
     * Phiên terminal và việc đang chạy sống theo tiến trình nên không bị ngắt.
     */
    AlertDialog langDialog() {
        final String[] vals = {"vi", "en", "auto"};
        String[] names = {S(R.string.lang_vi), S(R.string.lang_en), S(R.string.lang_auto)};
        int sel = java.util.Arrays.asList(vals).indexOf(Lang.choice(this));
        AlertDialog d = new AlertDialog.Builder(this).setTitle(S(R.string.lang_title))
                .setSingleChoiceItems(names, sel, (dlg, which) -> {
                    dlg.dismiss();
                    String v = vals[which];
                    if (v.equals(Lang.choice(this))) return;
                    Lang.save(this, v);
                    final android.content.Context app = getApplicationContext();
                    // luồng riêng + Handler riêng: recreate() ngay sau đây huỷ bg/ui của activity cũ (shutdownNow ngắt su
                    // giữa chừng nên rguard không đổi ngôn ngữ, và thông báo bị bỏ)
                    final Handler main = new Handler(Looper.getMainLooper());
                    new Thread(() -> {
                        boolean ok = Gate.hasRoot() && Lang.pushToModule(app, v);
                        android.content.Context lc = Lang.wrap(app);
                        String msg = ok ? lc.getString(R.string.lang_pushed) : lc.getString(R.string.lang_not_pushed, v);
                        main.post(() -> Tip.makeText(app, msg, Tip.LENGTH_LONG).show());
                    }, "rg-lang").start();
                    recreate();
                })
                .setNegativeButton(S(R.string.btn_cancel), null).create();
        secure(d).show();
        return d;
    }

    // ---------- màn nhập PIN (giống WebUI; cửa sổ FLAG_SECURE: không chụp/quay được) ----------
    private PinPad pad;

    /** ai nhờ mở cổng: ToolsActivity, hoặc app Tools cũ (UnlockActivity). onResume đọc một lần; xong hay huỷ thì trả người dùng về chỗ đang làm */
    static final int FROM_OUT = 1, FROM_TOOLS = 2;
    static int asked;
    private int unlockFrom;
    /** trang Tệp nhờ chạy tại trang; onResume đọc một lần */
    static String want;

    private void goBack(int from) {
        if (from == FROM_OUT) moveTaskToBack(true);
        else if (from == FROM_TOOLS) App.go(this, ToolsActivity.class, null);
    }

    /** Trợ năng đang bật (app đọc/bấm thay người dùng được) -> hỏi trước khi cho nhập PIN */
    private boolean a11yOk;
    private void pinDialog(String mode) {
        if (pad != null) return;
        String svc = android.provider.Settings.Secure.getString(getContentResolver(),
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (!a11yOk && svc != null && !svc.trim().isEmpty()) {
            String key = Integer.toHexString(svc.hashCode());
            android.content.SharedPreferences sp = getSharedPreferences("rg_ui", MODE_PRIVATE);
            if (!key.equals(sp.getString("a11y_ok", ""))) {
                StringBuilder names = new StringBuilder();
                for (String x : svc.split(":")) if (!x.isEmpty()) names.append("• ").append(x.split("/")[0]).append('\n');
                final Runnable no = () -> { afterGate = null; int f = unlockFrom; unlockFrom = 0; goBack(f); };
                Ui.show(this, new AlertDialog.Builder(this).setTitle(R.string.a11y_title)
                        .setMessage(getString(R.string.a11y_msg, names.toString()))
                        .setPositiveButton(R.string.a11y_continue, (x, y) -> { a11yOk = true; pinDialog(mode); a11yOk = false; })
                        .setNeutralButton(R.string.a11y_trust, (x, y) -> { sp.edit().putString("a11y_ok", key).apply(); pinDialog(mode); })
                        .setNegativeButton(android.R.string.cancel, (x, y) -> no.run()).setOnCancelListener(x -> no.run()));
                return;
            }
        }
        padMode = mode == null ? "pin" : mode;
        autoTried = false;
        pad = new PinPad(this, mode, unlockFrom != 0 ? new int[]{15, 60, 120, 240} : new int[]{5, 15, 30, 60}, unlockFrom != 0 ? 60 : 15, new PinPad.Listener() {
            @Override public void onCodeStep(PinPad p) { if (!autoTried) ui.post(() -> bioFill(false)); }
            @Override public void onSubmit(char[] pin, String code, int minutes, PinPad p) {
                final char[] pc = pin == null ? null : pin.clone();
                final boolean fromBio = p.pinFromBio();
                final boolean auto = p.codeFromAuto();
                final long step = autoStep;
                // bật vân tay mà chưa lưu PIN: giữ bản sao PIN gõ tay, chỉ lưu nếu nhân xác nhận PIN đúng (cổng mở)
                final char[] keep = pin != null && !fromBio && Bio.wanted(MainActivity.this) && !Bio.enrolled(MainActivity.this)
                        && Bio.available(MainActivity.this) ? pin.clone() : null;
                bg.execute(() -> {
                    Gate.Result r = Gate.unlock(pc, code, minutes);
                    if (pc != null) java.util.Arrays.fill(pc, '\0');
                    final boolean synced = r == Gate.Result.OPENED && Gate.syncAsRoot();
                    // báo app nào dùng root trong lúc cổng mở (tự dừng khi cổng đóng)
                    if (synced) Gate.runRoot(Gate.CLEAN + " /system/bin/nohup " + Gate.RG + " gatewatch </dev/null >/dev/null 2>&1 &", 256);
                    // đổi ngôn ngữ trong app lúc chưa có root: giờ có root thì đẩy sang module (rguard viết lại báo cáo)
                    if (synced) Lang.pushIfPending(getApplicationContext(), RgFiles.kv(MainActivity.this, "gate.txt"));
                    ui.post(() -> {
                        if (destroyed) return;
                        if (r == Gate.Result.OPENED) {
                            if (auto) TotpVault.markUsed(MainActivity.this, step);
                            if (!synced) Tip.makeText(MainActivity.this, S(R.string.toast_opened_noroot), Tip.LENGTH_LONG).show();
                            long until = System.currentTimeMillis() + minutes * 60000L;
                            GateLink.save(MainActivity.this, "open", until);
                            Sessions.I.setGate("open", until, RgFiles.kv(MainActivity.this, "gate.txt").get("rg"), synced);
                            final int from = unlockFrom;
                            final String next = afterGate;
                            closePad(); refreshAll();
                            if (next != null) runInTerm(next);
                            if (keep != null) {
                                bioCancel = Bio.enrol(MainActivity.this, keep, (x, err) -> {
                                    bioCancel = null;
                                    if (destroyed) return;
                                    Tip.makeText(MainActivity.this, err == null ? S(R.string.bio_saved) : err,
                                            Tip.LENGTH_LONG).show();
                                    refreshAll();
                                });
                                java.util.Arrays.fill(keep, '\0');
                            } else goBack(from);   // đang hỏi vân tay để lưu PIN thì ở lại
                            return;
                        }
                        if (keep != null) java.util.Arrays.fill(keep, '\0');
                        if (pad == null) return;
                        // mã do app tạo bị từ chối: khoá trong app có thể đã cũ (đổi khoá ở nơi khác) - thôi tự gửi để không tốn lượt sai
                        // (PIN gõ tay mà sai thì nhiều khả năng do gõ nhầm PIN: báo sai như thường)
                        if (r == Gate.Result.WRONG && auto && (fromBio || "totp".equals(mode))) {
                            TotpVault.setBad(MainActivity.this, true);
                            p.showError(S(R.string.err_auto_wrong));
                            return;
                        }
                        // PIN lấy từ vân tay mà nhân báo sai (đã đổi PIN): xoá PIN đã lưu. Chế độ PIN + mã: có thể sai mã, giữ.
                        if (r == Gate.Result.WRONG && fromBio && "pin".equals(mode)) {
                            Bio.forget(MainActivity.this);
                            p.showError(S(R.string.err_bio_wrong));
                            return;
                        }
                        switch (r) {
                            case NOT_READY: p.showError(S(R.string.err_not_ready)); break;
                            case WRONG: p.showError(S(R.string.err_wrong)); break;
                            case LOCKED_TEMP: p.showError(S(R.string.err_locked_temp)); break;
                            case LOCKED_BOOT: p.showError(S(R.string.err_locked_boot)); break;
                            case NOT_SET: p.showError(S(R.string.err_not_set)); break;
                            default: p.showError(S(R.string.err_default));
                        }
                    });
                });
            }
            @Override public void onCancel() { int f = unlockFrom; closePad(); goBack(f); }
        });
        paintNut();
        content.addView(pad, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        boolean pinBio = !"totp".equals(mode) && Bio.enrolled(this) && Bio.available(this);
        boolean codeBio = padMode.contains("totp") && TotpVault.ready(this);
        if (pinBio || codeBio) {
            pad.enableBio(() -> bioFill(true));
            ui.post(() -> bioFill(false));   // hỏi vân tay ngay; huỷ thì gõ PIN/mã như thường
        }
    }

    private void closePad() {
        afterGate = null;
        unlockFrom = 0;
        if (bioCancel != null) { bioCancel.cancel(); bioCancel = null; }
        if (pad == null) return;
        pad.wipe();
        content.removeView(pad);
        pad = null;
        paintNut();
    }

    @Override public boolean dispatchKeyEvent(android.view.KeyEvent e) { return nut != null && nut.phim(e) || super.dispatchKeyEvent(e); }

    @Override
    public void onBackPressed() {
        if (nut != null && nut.dong()) return;
        if (pad != null) { int f = unlockFrom; closePad(); goBack(f); return; }
        if (current != PAGE_HOME) { show(PAGE_HOME); return; }
        // không đóng app chính (phiên terminal, việc đang chạy): đưa cả thẻ về sau như nút Home
        moveTaskToBack(true);
    }

    // ---------- tiện ích giao diện ----------
    /** trộn màu a với b theo tỉ lệ t (0 = a, 1 = b), bỏ qua alpha */
    static int blend(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private LinearLayout.LayoutParams fullLp(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(this, 44));
        lp.setMargins(0, Ui.px(this, topDp), 0, 0);
        return lp;
    }

    /** hai nút chia đôi một hàng */
    private LinearLayout row2(Button a, Button b, int topDp) {
        LinearLayout r = new LinearLayout(this);
        r.addView(a, new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1));
        if (b != null) {
            LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1);
            l2.setMargins(Ui.px(this, 8), 0, 0, 0);
            r.addView(b, l2);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.px(this, topDp), 0, 0);
        r.setLayoutParams(lp);
        return r;
    }

    private TextView note(String s, int color, int topDp) {
        TextView t = Ui.text(this, 13, color);
        t.setText(s);
        t.setPadding(0, Ui.px(this, topDp), 0, 0);
        return t;
    }

    /** dòng "Cần: quyền root …"; cổng đang đóng thì chạm vào là mở được luôn */
    private TextView need(int what, int topDp) {
        final Map<String, String> g = RgFiles.kv(this, "gate.txt");
        String st = g.get("rg") == null ? null : gateState(g);
        TextView t = Need.line(this, what, st, topDp, true);
        if ("closed".equals(st) && (what & Need.ROOT) != 0) {
            t.setMinHeight(Ui.px(this, 44));
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setOnClickListener(v -> pinDialog(GateLink.mode(this, g)));
        }
        return t;
    }

    /** trạng thái cổng hiện tại (gate.txt + thay đổi app vừa làm): "open" / "closed" / "off" */
    private String gateState(Map<String, String> g) {
        String s = (String) GateLink.now(this, g)[0];
        return s.isEmpty() ? "off" : s;
    }

    // ---------- thành phần (kiểu đuôi thằn lằn: thiếu phần nào, phần còn lại vẫn chạy; nói rõ tắt gì) ----------
    /** {tên, có?, chi tiết khi có, chức năng tắt khi thiếu} */
    String[][] parts(Map<String, String> g) {
        String rg = g.get("rg"), kpm = g.get("kpm"), state = g.getOrDefault("state", "off");
        boolean mod = rg != null && !rg.isEmpty(), k = kpm != null && !kpm.isEmpty();
        String[][] r = {
                {S(R.string.part_app), "1", BuildConfigInfo.version(this), ""},
                {S(R.string.part_module), mod ? "1" : "0", mod ? rg : S(R.string.part_module_none), S(R.string.part_module_off)},
                {S(R.string.part_kpm), k ? "1" : "0", k ? kpm : S(R.string.part_kpm_none), S(R.string.part_kpm_off)},
                {S(R.string.part_gate), !"off".equals(state) ? "1" : "0", S(!"off".equals(state) ? R.string.part_gate_on : R.string.part_gate_none), S(mod ? R.string.part_gate_off : R.string.part_gate_off_nomod)},
                {S(R.string.part_tools), Tools.hasBash(this) ? "1" : "0", S(R.string.part_tools_on), S(R.string.part_tools_off)}};
        if (!Tools.hasBash(this)) r[4][2] = S(R.string.part_none);
        return r;
    }

    private void addPartsCard(Map<String, String> g) {
        String[][] ps = parts(g);
        int have = 0;
        for (String[] p : ps) if ("1".equals(p[1])) have++;
        LinearLayout c = Ui.card(this);
        LinearLayout hr = new LinearLayout(this);
        hr.setGravity(Gravity.CENTER_VERTICAL);
        hr.addView(Ui.title(this, S(R.string.part_title), 16), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView cnt = Ui.text(this, 13, have == ps.length ? Ui.OK : Ui.WARN);
        cnt.setText(S(R.string.part_count, have, ps.length));
        cnt.setTypeface(Ui.MEDIUM);
        hr.addView(cnt);
        c.addView(hr);
        for (String[] p : ps) {
            boolean on = "1".equals(p[1]);
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, Ui.px(this, 8), 0, 0);
            View dot = new View(this);
            dot.setBackground(Ui.round(this, on ? Ui.OK : Ui.WARN, 5));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.px(this, 9), Ui.px(this, 9));
            dl.setMargins(0, 0, Ui.px(this, 10), 0);
            r.addView(dot, dl);
            TextView n = Ui.text(this, 14, Ui.TEXT);
            n.setText(p[0]);
            r.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView v = Ui.text(this, 13, on ? Ui.DIM : Ui.WARN);
            v.setText(p[2]);
            v.setGravity(Gravity.END);
            r.addView(v);
            c.addView(r);
            if (!on) {
                TextView off = Ui.text(this, 12, Ui.DIM);
                off.setText(S(R.string.part_off, p[3]));
                off.setPadding(Ui.px(this, 19), Ui.px(this, 2), 0, 0);
                c.addView(off);
            }
        }
        cardInto().addView(c, Ui.cardLp(this));
    }

    // ---------- mở liên kết: app GitHub / trình duyệt của máy ----------
    static final String GH_PKG = "com.github.android";

    /** các cách mở url có trên máy: {tên, Intent} */
    java.util.List<Object[]> openers(String url) {
        java.util.List<Object[]> l = new java.util.ArrayList<>();
        android.net.Uri u = android.net.Uri.parse(url);
        android.content.pm.PackageManager pm = getPackageManager();
        android.content.Intent gh = new android.content.Intent(android.content.Intent.ACTION_VIEW, u).setPackage(GH_PKG);
        if (url.contains("github.com") && gh.resolveActivity(pm) != null) l.add(new Object[]{S(R.string.open_gh_app), gh});
        android.content.Intent ext = new android.content.Intent(android.content.Intent.ACTION_VIEW, u)
                .addCategory(android.content.Intent.CATEGORY_BROWSABLE);
        l.add(new Object[]{S(R.string.open_browser), android.content.Intent.createChooser(ext, S(R.string.open_browser))});
        return l;
    }

    AlertDialog openUrl(String url) {
        final java.util.List<Object[]> l = openers(url);
        if (l.size() == 1) { launch((android.content.Intent) l.get(0)[1]); return null; }
        String[] names = new String[l.size()];
        for (int i = 0; i < names.length; i++) names[i] = (String) l.get(i)[0];
        AlertDialog d = new AlertDialog.Builder(this).setTitle(S(R.string.open_with))
                .setItems(names, (x, w) -> launch((android.content.Intent) l.get(w)[1]))
                .setNegativeButton(S(R.string.btn_cancel), null).create();
        secure(d).show();
        return d;
    }

    private void launch(android.content.Intent it) {
        try {
            startActivity(it);
        } catch (Exception e) {
            Tip.makeText(this, S(R.string.toast_no_browser), Tip.LENGTH_LONG).show();
        }
    }

    // =================== CÀI ĐẶT ===================
    private View buildSettings() {
        LinearLayout page = Ui.col(this);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.px(this, 10), Ui.px(this, 10), Ui.px(this, 16), Ui.px(this, 6));
        Button back = Ui.chip(this, "‹");
        back.setTextSize(22);
        back.setPadding(0, 0, 0, Ui.px(this, 3));
        back.setContentDescription(S(R.string.btn_back));
        back.setOnClickListener(v -> show(PAGE_HOME));
        bar.addView(back, new LinearLayout.LayoutParams(Ui.px(this, 44), Ui.px(this, 44)));
        TextView t = Ui.title(this, S(R.string.set_title), 22);
        t.setPadding(Ui.px(this, 12), 0, 0, 0);
        bar.addView(t);
        page.addView(bar);
        ScrollView sv = new ScrollView(this);
        settingsCol = Ui.col(this);
        settingsCol.setPadding(0, 0, 0, Ui.px(this, 96));
        sv.addView(settingsCol);
        sv.setDefaultFocusHighlightEnabled(false);   // dùng phím rời: máy phủ xám cả trang
        sv.setOnScrollChangeListener((v, x, y, ox, oy) -> { if (nut != null) nut.cuon(y, y - oy); });
        page.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        return page;
    }

    private void fillSettings() {
        if (settingsCol == null) return;
        settingsCol.removeAllViews();
        final Map<String, String> g = RgFiles.kv(this, "gate.txt");
        final String state = gateState(g), mode = GateLink.mode(this, g);
        final boolean mod = g.get("rg") != null;

        // tắt nút nổi: các công cụ hiện thành nút ở đây
        if (!CongCu.bat(this)) settingsCol.addView(CongCu.luoi(this), Ui.cardLp(this));

        // --- Cổng root + RootGuardK (mở cổng, mã 6 số, bảo trì, bảo vệ bộ nhớ: cùng một chỗ) ---
        settingsCol.addView(Ui.section(this, S(R.string.set_sec_protect)));
        LinearLayout pc = Ui.card(this);
        // trạng thái và nút Mở/Đóng cổng chỉ ở Trang chủ; đây chỉ là cách mở
        boolean off = "off".equals(state);
        pc.addView(Ui.title(this, S(off ? R.string.gate_off : R.string.set_gate_how), 16));
        if (off) {
            Button setup = Ui.primary(this, S(R.string.set_gate_setup));
            setup.setOnClickListener(v -> runInTerm("rguard sugate setup"));
            setup.setEnabled(mod);
            setup.setAlpha(mod ? 1f : 0.5f);
            pc.addView(setup, fullLp(12));
            if (!mod) pc.addView(note(S(R.string.set_need_module), Ui.WARN, 6));
        }
        addBioToggle(pc, state, mode);
        settingsCol.addView(pc, Ui.cardLp(this));
        if (totpUi == null) totpUi = new TotpUi(this, this::refreshAll);
        totpUi.setupGate = () -> runInTerm("rguard sugate setup");
        totpUi.addCard(settingsCol, g, state, mode);
        final String kpm = g.get("kpm");
        cardTarget = settingsCol;
        try { addKpmCard(g, !"closed".equals(state)); } finally { cardTarget = null; }

        // --- Mức giám sát: một lựa chọn thay cho nhiều công tắc (rguard alerts level …) ---
        settingsCol.addView(Ui.section(this, S(R.string.al_title)));
        LinearLayout alc = Ui.card(this);
        alc.addView(Ui.title(this, S(R.string.al_level), 16));
        alc.addView(note(S(R.string.al_hint), Ui.DIM, 4));
        String lvl = RgFiles.kv(this, "alerts.txt").getOrDefault("level", "relaxed");
        String[][] alv = {{"relaxed", S(R.string.al_relaxed), S(R.string.al_relaxed_d)}, {"balanced", S(R.string.al_balanced), S(R.string.al_balanced_d)},
                {"strict", S(R.string.al_strict), S(R.string.al_strict_d)}};
        for (String[] l : alv) {
            boolean sel = l[0].equals(lvl);
            Button b = sel ? Ui.primary(this, "● " + l[1]) : Ui.secondary(this, l[1]);
            b.setOnClickListener(v -> runInTerm("rguard alerts level " + l[0]));
            if (!mod) { b.setEnabled(false); b.setAlpha(0.55f); }
            alc.addView(b, fullLp(8));
            alc.addView(note(l[2], Ui.DIM, 2));
        }
        Button ign = Ui.secondary(this, S(R.string.ign_btn));
        ign.setOnClickListener(v -> IgnoreUi.show(this, this::runInTerm));
        if (!mod) { ign.setEnabled(false); ign.setAlpha(0.55f); }
        alc.addView(ign, fullLp(10));
        Button cam = Ui.secondary(this, S(R.string.cm_title));
        cam.setOnClickListener(v -> CamMicUi.show(this, this::runInTerm));
        alc.addView(cam, fullLp(8));
        if (mod) alc.addView(need(Need.ROOT, 6));
        settingsCol.addView(alc, Ui.cardLp(this));

        // --- từng mục rà quét thụ động: cùng phần Giám sát ---
        LinearLayout sc = Ui.card(this);
        sc.addView(Ui.title(this, S(R.string.set_sec_scan), 16));
        sc.addView(note(S(R.string.set_passive_hint), Ui.DIM, 4));
        Map<String, String> pv = RgFiles.kv(this, "passive.txt");
        String miss = null;
        Runnable fix = null;
        if (!mod) miss = S(R.string.set_need_module);
        else if (pv.isEmpty()) { miss = S(R.string.set_need_newer); fix = this::checkUpdate; }
        else if ("closed".equals(state)) { miss = S(R.string.need_gate_open); fix = () -> pinDialog(mode); }
        // một lý do chung cho cả nhóm: hiện MỘT dòng (chạm để sửa), công tắc mờ nhưng vẫn cho thấy đang bật/tắt
        if (miss != null) {
            TextView mh = note(fix != null ? miss + " ›" : miss, fix != null ? Ui.WARN : Ui.DIM, 8);
            mh.setMinHeight(Ui.px(this, 44));
            mh.setGravity(Gravity.CENTER_VERTICAL);
            if (fix != null) { final Runnable f = fix; mh.setOnClickListener(v -> f.run()); }
            sc.addView(mh);
        }
        String[][] items = {{"boot", S(R.string.pv_boot)}, {"notify", S(R.string.pv_notify)}, {"suwatch", S(R.string.pv_suwatch)},
                {"screen", S(R.string.pv_screen)}, {"net", S(R.string.pv_net)}};
        for (String[] it : items) {
            final String key = it[0];
            boolean on = "1".equals(pv.getOrDefault(key, "screen".equals(key) ? "0" : "1"));
            LinearLayout box = Ui.toggle(this, it[1], on, null, null, (v, c) -> runInTerm("rguard passive " + (c ? "on " : "off ") + key));
            if (miss != null) {
                View sw = box.getChildAt(0);
                sw.setEnabled(false);
                sw.setAlpha(0.55f);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, Ui.px(this, 4), 0, 0);
            sc.addView(box, lp);
        }
        settingsCol.addView(sc, Ui.cardLp(this));

        // --- Giao diện ---
        settingsCol.addView(Ui.section(this, S(R.string.set_sec_look)));
        LinearLayout lc = Ui.card(this);
        String[] lv = {"vi", "en", "auto"};
        String[] ln = {S(R.string.lang_vi), S(R.string.lang_en), S(R.string.lang_auto)};
        int li = java.util.Arrays.asList(lv).indexOf(Lang.choice(this));
        Button lang = Ui.secondary(this, S(R.string.set_lang, li >= 0 ? ln[li] : "?"));
        lang.setOnClickListener(v -> langDialog());
        lc.addView(lang, fullLp(0));
        lc.addView(note(S(R.string.set_lang_note), Ui.DIM, 6));
        settingsCol.addView(lc, Ui.cardLp(this));
        settingsCol.addView(CongCu.the(this, () -> { nutLai(); settingsCol.post(this::fillSettings); }), Ui.cardLp(this));

        // --- Terminal ---
        LinearLayout tc = Ui.card(this);
        final android.content.SharedPreferences tp = CongCu.prefs(this);
        tc.addView(Ui.title(this, S(R.string.nav_term), 16));
        Button th = Ui.secondary(this, S(R.string.tt_btn, TermTheme.saved(this).name));
        th.setOnClickListener(v -> TermTheme.pick(this, this::fillSettings));
        tc.addView(th, fullLp(8));
        Button fo = Ui.secondary(this, S(R.string.tt_font_btn, TermFont.name(this, TermFont.id(this)), ToolsActivity.sp(this)));
        fo.setOnClickListener(v -> TermFont.pick(this, this::fillSettings));
        tc.addView(fo, fullLp(8));
        tc.addView(Ui.toggle(this, S(R.string.tt_vi), tp.getBoolean(TermTheme.VI, false), null, null, (v, on) -> tp.edit().putBoolean(TermTheme.VI, on).apply()));
        tc.addView(note(S(R.string.tt_vi_sub), Ui.DIM, 0));
        tc.addView(Ui.toggle(this, S(R.string.tt_rung), tp.getBoolean(TermTheme.RUNG, true), null, null, (v, on) -> tp.edit().putBoolean(TermTheme.RUNG, on).apply()));
        tc.addView(Ui.toggle(this, S(R.string.tt_bip), tp.getBoolean(TermTheme.BIP, false), null, null, (v, on) -> tp.edit().putBoolean(TermTheme.BIP, on).apply()));
        tc.addView(note(S(R.string.tt_bell_sub), Ui.DIM, 0));
        tc.addView(Ui.toggle(this, S(R.string.tt_copy), tp.getBoolean(TermTheme.COPY, false), null, null, (v, on) -> tp.edit().putBoolean(TermTheme.COPY, on).apply()));
        tc.addView(note(S(R.string.tt_copy_sub), Ui.DIM, 0));
        tc.addView(Ui.toggle(this, S(R.string.t_keep), KeepService.always(this), null, null, (v, on) -> tp.edit().putBoolean("term_keep", on).apply()));
        tc.addView(note(S(R.string.t_keep_sub), Ui.DIM, 0));
        tc.addView(Ui.toggle(this, S(R.string.t_screen), tp.getBoolean("term_screen", false), null, null, (v, on) -> tp.edit().putBoolean("term_screen", on).apply()));
        settingsCol.addView(tc, Ui.cardLp(this));

        // --- Báo lỗi ---
        settingsCol.addView(Ui.section(this, S(R.string.set_sec_report)));
        cardTarget = settingsCol;
        try {
            addDiagCard();
        } finally { cardTarget = null; }

        // --- Nâng cao: những lệnh ít dùng, có giải thích và hỏi lại ---
        settingsCol.addView(Ui.section(this, S(R.string.adv_title)));
        LinearLayout adv = Ui.card(this);
        adv.addView(note(S(R.string.adv_hint), Ui.DIM, 0));
        Button ab1 = Ui.secondary(this, S(R.string.adv_btn));
        ab1.setOnClickListener(v -> advMenu());
        if (!mod) { ab1.setEnabled(false); ab1.setAlpha(0.55f); }
        adv.addView(ab1, fullLp(10));
        if (mod) adv.addView(need(Need.ROOT, 6));
        settingsCol.addView(adv, Ui.cardLp(this));

        // --- Giới thiệu ---
        settingsCol.addView(Ui.section(this, S(R.string.set_sec_about)));
        LinearLayout ab = Ui.card(this);
        ab.addView(Ui.title(this, "Root Guard", 16));
        String rgv = g.get("rg");
        ab.addView(note(S(R.string.set_versions, BuildConfigInfo.version(this), rgv != null ? rgv : "—",
                kpm != null && !kpm.isEmpty() ? kpm : "—"), Ui.TEXT, 4));
        ab.addView(note(S(R.string.set_about), Ui.DIM, 6));
        Button site = Ui.secondary(this, S(R.string.set_open_site));
        site.setOnClickListener(v -> openUrl("https://github.com/kduyxqlc/rootguard"));
        ab.addView(site, fullLp(12));
        ab.addView(note(S(R.string.set_fb_note), Ui.DIM, 12));
        Button fb = Ui.secondary(this, S(R.string.set_fb));
        fb.setOnClickListener(v -> openUrl(AUTHOR_FB));
        ab.addView(fb, fullLp(8));
        settingsCol.addView(ab, Ui.cardLp(this));
    }

    // =================== CHẠY LỆNH ===================
    /** module có rguard job (v2.38+): việc không cần gõ phím chạy ngay tại trang */
    static boolean jobReady(String rg) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("v?(\\d{1,4})\\.(\\d{1,4}).*").matcher(rg == null ? "" : rg);
        if (!m.matches()) return false;
        int x = Integer.parseInt(m.group(1));
        return x > 2 || x == 2 && Integer.parseInt(m.group(2)) >= 38;
    }

    /** bản module đang chạy; trạng thái vắng mặt (đang tráo tệp) thì lấy bản nhớ lần trước, không đoán là "module cũ" */
    static String rgVer(android.content.Context c) {
        String v = RgFiles.kv(c, "gate.txt").get("rg");
        android.content.SharedPreferences sp = c.getSharedPreferences("rg_ui", MODE_PRIVATE);
        String o = sp.getString("rg_ver", null);
        if (v == null) return o;
        if (!v.equals(o)) sp.edit().putString("rg_ver", v).apply();
        return v;
    }

    /** nhiều việc nối nhau "a ; b" (đều chạy được tại trang): chạy lần lượt */
    private final java.util.ArrayDeque<String> nextJobs = new java.util.ArrayDeque<>();

    /** chạy một lệnh rguard: tại trang nếu nó không hỏi phím và module đủ mới, còn lại thì trong Terminal */
    private void runInTerm(String cmd) {
        if (cmd.contains(" ; ")) {
            List<String> l = new ArrayList<>();
            boolean all = jobReady(rgVer(this)) && !JobRunner.busy();
            for (String c : cmd.split(" ; ")) if (!c.equals("true")) { l.add(c); all &= Job.fits(c); }
            if (all && !l.isEmpty()) { nextJobs.clear(); nextJobs.addAll(l.subList(1, l.size())); startJob(l.get(0)); return; }
        }
        if (!Fs.hasControl(cmd) && Job.fits(cmd) && jobReady(rgVer(this))) startJob(cmd); else inTerm(cmd);
    }

    // =================== VIỆC CHẠY TẠI TRANG ===================
    private JobUi jobUi;
    private LinearLayout jobCard;          // thẻ việc đang nằm trên một trang
    private Job shownJob;
    private AlertDialog jobSheet;
    private String afterGate;              // việc chạy tiếp sau khi mở cổng bằng PIN
    private final JobRunner.Ui jobListener = this::jobChanged;
    private final Runnable hideStrip = () -> { Job j = JobRunner.job; if (j != null && !j.running() && "misc".equals(j.slot)) JobRunner.clear(); };

    private void startJob(String cmd) {
        if (JobRunner.busy()) {
            Job j = JobRunner.job;
            secure(new AlertDialog.Builder(this).setTitle(S(R.string.job_busy)).setMessage(S(JobUi.title(j.cmd)) + "\n\n" + S(R.string.job_busy_d))
                    .setPositiveButton(S(R.string.job_busy_see), (x, y) -> goJob()).setNegativeButton(S(R.string.btn_cancel), null).create()).show();
            return;
        }
        ui.removeCallbacks(hideStrip);
        JobRunner.start(cmd);
    }

    static int jobPage(String slot) {
        switch (slot) {
            case "dev": case "av": case "mod": return PAGE_CHECK;
            case "upd": return PAGE_HOME;
            case "diag": case "kpm": return PAGE_SETTINGS;
            default: return -1;
        }
    }

    /** thẻ của khu vực này: đang có việc thì thay bằng thẻ tiến độ / kết quả */
    private boolean jobHere(LinearLayout col, String slot) {
        Job j = JobRunner.job;
        if (j == null || jobUi == null || !slot.equals(j.slot)) return false;
        jobCard = jobUi.card(j);
        col.addView(jobCard, Ui.cardLp(this));
        return true;
    }

    private void jobChanged(boolean ended) {
        if (destroyed || jobUi == null) return;
        Job j = JobRunner.job;
        if (ended && j != null) {
            String nx = j.state == Job.State.OK ? nextJobs.poll() : null;
            if (nx != null) { JobRunner.start(nx); return; }
            nextJobs.clear();
            if (swapDlg != null) { try { swapDlg.dismiss(); } catch (Exception ignored) { } swapDlg = null; }   // cài không được nên app còn sống
            String ud = j.find("UPDATE_DONE");
            if (j.cmd.startsWith("rguard update install") && ud != null && ud.contains("=ok")) markReboot();
            refreshAll();
            if (jobSheet != null && jobSheet.isShowing()) showSheet();
            if ("misc".equals(j.slot) && j.state == Job.State.OK && jobSheet == null) { ui.removeCallbacks(hideStrip); ui.postDelayed(hideStrip, 6000); }
        } else if (j != null && j.running() && j == shownJob) {
            // app sắp bị cài đè: ghi nhớ cần khởi động lại ngay khi thấy kết quả, không đợi kết thúc
            String ud = j.find("UPDATE_DONE");
            if (ud != null && ud.contains("=ok")) markReboot();
            if (ud != null && ud.contains("app=started") && swapDlg == null) swapNote();
            jobUi.update(j);
        } else { ui.removeCallbacks(hideStrip); shownJob = j; refreshAll(); }   // việc mới, hoặc vừa đóng thẻ kết quả
        paintStrip();
    }

    private AlertDialog swapDlg;

    /** Android luôn đóng app khi thay APK của chính nó: nói trước, để không ai tưởng app văng */
    private void swapNote() {
        try {
            swapDlg = Ui.show(this, new AlertDialog.Builder(this).setTitle(R.string.swap_t).setMessage(R.string.swap_d).setPositiveButton(android.R.string.ok, null));
        } catch (Exception ignored) { }
    }

    /** lần mở đầu tiên sau khi đổi bản */
    private void saidUpdated() {
        android.content.SharedPreferences sp = getSharedPreferences("rg_ui", MODE_PRIVATE);
        String v = BuildConfigInfo.version(this), o = sp.getString("last_ver", "");
        if (v.equals(o)) return;
        sp.edit().putString("last_ver", v).apply();
        if (!o.isEmpty()) Tip.makeText(this, getString(R.string.swap_done, v), Tip.LENGTH_LONG).show();
    }

    private void paintStrip() {
        if (jobUi == null) return;
        Job j = JobRunner.job;
        boolean on = j != null && jobPage(j.slot) != current;
        jobUi.strip.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on) jobUi.paintStrip(j);
        paintNut();
    }

    /** từ thanh nhỏ: về trang có thẻ, việc không có thẻ riêng thì mở hộp */
    private void goJob() {
        Job j = JobRunner.job;
        if (j == null) return;
        int p = jobPage(j.slot);
        if (p >= 0) { show(p); if (p == PAGE_SETTINGS && jobCard != null) jobCard.post(() -> jobCard.requestRectangleOnScreen(new android.graphics.Rect(0, 0, jobCard.getWidth(), jobCard.getHeight()))); }
        else showSheet();
    }

    private void showSheet() {
        Job j = JobRunner.job;
        if (j == null) return;
        ui.removeCallbacks(hideStrip);
        if (jobSheet != null) jobSheet.dismiss();
        j.detail = true;
        ScrollView sv = new ScrollView(this);
        jobCard = jobUi.card(j);
        sv.addView(jobCard);
        jobSheet = secure(new AlertDialog.Builder(this).setView(sv).create());
        jobSheet.setOnDismissListener(d -> { if (d == jobSheet) jobSheet = null; });
        jobSheet.show();
    }

    private void markReboot() {
        getSharedPreferences("rg_ui", MODE_PRIVATE).edit().putInt("reboot_after",
                android.provider.Settings.Global.getInt(getContentResolver(), android.provider.Settings.Global.BOOT_COUNT, 0)).commit();
    }

    /** module / RootGuardK mới đã cài mà máy chưa khởi động lại */
    private boolean needReboot() {
        int n = getSharedPreferences("rg_ui", MODE_PRIVATE).getInt("reboot_after", -1);
        return n >= 0 && n == android.provider.Settings.Global.getInt(getContentResolver(), android.provider.Settings.Global.BOOT_COUNT, 0);
    }

    private JobUi newJobUi() {
        return new JobUi(this, new JobUi.Host() {
            @Override public void run(String cmd) { runInTerm(cmd); }
            @Override public void openGateThen(String cmd) {
                Map<String, String> g = RgFiles.kv(MainActivity.this, "gate.txt");
                String m = g.get("mode");
                JobRunner.clear();
                if (jobSheet != null) jobSheet.dismiss();
                afterGate = cmd;
                pinDialog(m == null || m.isEmpty() ? "pin" : m);
            }
            @Override public void openTerminal() { if (jobSheet != null) jobSheet.dismiss(); App.go(MainActivity.this, ToolsActivity.class, CongCu.TERM); }
            @Override public void closeJob() { if (jobSheet != null) jobSheet.dismiss(); JobRunner.clear(); }
            @Override public void sendLog() { sendLogDialog(); }
            @Override public void sendKpm() { kernelDialog(); }
            @Override public int kpmKeep() { return MainActivity.this.kpmKeep(); }
            @Override public int kpmHow() { return MainActivity.this.kpmHow(RgFiles.kv(MainActivity.this, "gate.txt").get("kpm")); }
            @Override public void manageApp(String pkg) { new AppManager(MainActivity.this, MainActivity.this::refreshAll).open(pkg); }
            @Override public void secureShow(AlertDialog d) { secure(d).show(); }
        }, this::goJob);
    }

    /** gõ lệnh vào Terminal của ToolsActivity (phiên đang rảnh, hoặc phiên mới) rồi sang đó xem */
    private void inTerm(String cmd) {
        String err = Sessions.I.run(this, cmd, true);
        if (err != null) { Tip.makeText(this, err, Tip.LENGTH_LONG).show(); return; }
        App.go(this, ToolsActivity.class, CongCu.TERM);
    }

    /** mục của nút nổi mở ngay tại đây (hộp thoại chặn chụp, việc chạy tại trang); false = mục nằm ở ToolsActivity */
    boolean mo(String id) {
        switch (id) {
            case CongCu.APPS: new AppManager(this, this::refreshAll).open(); return true;
            case CongCu.FW: NetUi.firewall(this); return true;
            case CongCu.PKG: PkgUi.show(this); return true;
            default: return false;
        }
    }

    // =================== MODULE ===================
    private void openMods(String id) { ModUi.show(this, id, () -> runInTerm("rguard update reboot"), this::refreshAll); }

    private View buildModules() {
        ScrollView sv = new ScrollView(this);
        moduleCol = Ui.col(this);
        moduleCol.setPadding(0, Ui.px(this, 6), 0, Ui.px(this, 96));
        sv.addView(moduleCol);
        sv.setDefaultFocusHighlightEnabled(false);   // dùng phím rời: máy phủ xám cả trang
        sv.setOnScrollChangeListener((v, x, y, ox, oy) -> { if (nut != null) nut.cuon(y, y - oy); });
        return sv;
    }

    private void fillModules() {
        if (moduleCol == null) return;
        moduleCol.removeAllViews();
        Map<String, String> g = RgFiles.kv(this, "gate.txt");
        TextView h = Ui.title(this, S(R.string.scan_title), 22);
        h.setPadding(Ui.px(this, 18), Ui.px(this, 14), Ui.px(this, 18), 0);
        moduleCol.addView(h);
        TextView sub = Ui.text(this, 13, Ui.DIM);
        sub.setText(S(R.string.scan_sub));
        sub.setPadding(Ui.px(this, 18), Ui.px(this, 4), Ui.px(this, 18), 0);
        moduleCol.addView(sub);

        boolean rgOk = g.get("rg") != null;
        // 1. máy: soát cấu hình, ghi mốc, diễn tập
        LinearLayout qc = Ui.card(this);
        qc.addView(Ui.title(this, S(R.string.chk_dev_title), 16));
        qc.addView(note(S(rgOk ? R.string.chk_dev_text : R.string.scan_need_module), rgOk ? Ui.DIM : Ui.WARN, 4));
        Button chk = Ui.primary(this, S(R.string.scan_device));
        chk.setOnClickListener(v -> runInTerm("rguard check"));
        qc.addView(chk, fullLp(10));
        Button base = Ui.secondary(this, S(R.string.chk_baseline));
        base.setOnClickListener(v -> baselineDialog());
        Button drill = Ui.secondary(this, S(R.string.btn_drill));
        drill.setOnClickListener(v -> runInTerm("rguard test redteam"));
        qc.addView(row2(base, drill, 8));
        if (rgOk) qc.addView(need(Need.ROOT, 6));
        if (!jobHere(moduleCol, "dev")) moduleCol.addView(qc, Ui.cardLp(this));

        // 2. virus: trạng thái bộ quét, chọn gì để quét
        LinearLayout vc = Ui.card(this);
        vc.addView(Ui.title(this, S(R.string.av_title), 16));
        String avs = RgFiles.read(this, "av.txt");
        String[] avf = avs == null ? new String[0] : avs.trim().split("\t", -1);
        boolean avOk = avf.length >= 4 && avf[0].matches("av-v[0-9A-Za-z._-]{1,30}") && avf[1].matches("[0-9]{1,7}") && avf[2].matches("[0-9]{1,9}");
        final boolean clam = avf.length >= 5 && "clamav".equals(avf[4]);
        final int watch = avf.length < 6 ? -1 : "off".equals(avf[5]) ? 0 : 1;
        vc.addView(note(avOk ? getString(R.string.av_have, avf[0], avf[1], avf[2], avf[3].replaceAll("[^0-9-]", "")) + (clam ? "\n" + (avf.length >= 7 && avf[6].matches("[1-9][0-9]{0,8}") ? S(R.string.av_cv_size, Fs.human(Long.parseLong(avf[6]) * 1024)) : "ClamAV") : "")
                + (avf.length >= 8 && "lock".equals(avf[7]) ? "\n" + S(R.string.av_locked) : "") : S(R.string.av_none), Ui.DIM, 4));
        if (avOk) {
            Button pa = Ui.primary(this, S(R.string.av_pick_apps));
            pa.setOnClickListener(v -> AppManager.scanPicker(this, this::avScan, null));
            Button pf = Ui.primary(this, S(R.string.av_pick_files));
            pf.setOnClickListener(v -> toFiles(R.string.av_pick_files_hint));
            vc.addView(row2(pa, pf, 10));
            Button all = Ui.secondary(this, S(R.string.av_user));
            all.setOnClickListener(v -> runInTerm("rguard av scan"));
            Button more = Ui.secondary(this, S(R.string.av_more));
            more.setOnClickListener(v -> avMenu(clam, watch));
            vc.addView(row2(all, more, 8));
        } else {
            Button avg = Ui.primary(this, S(R.string.av_get));
            avg.setOnClickListener(v -> runInTerm("rguard av update"));
            vc.addView(avg, fullLp(10));
        }
        if (rgOk) vc.addView(need(avOk ? Need.ROOT : Need.ROOT | Need.NET, 6));
        if (!jobHere(moduleCol, "av")) moduleCol.addView(vc, Ui.cardLp(this));

        // 3. module và script lạ: soát trước khi cài + luật soát
        LinearLayout mdc = Ui.card(this);
        mdc.addView(Ui.title(this, S(R.string.chk_mod_title), 16));
        mdc.addView(note(rulesState(RgFiles.read(this, "rules.txt")), Ui.DIM, 4));
        Button file = Ui.secondary(this, S(R.string.scan_file));
        file.setOnClickListener(v -> toFiles(R.string.scan_file_hint));
        Button rules = Ui.secondary(this, S(R.string.rules_btn));
        rules.setOnClickListener(v -> runInTerm("rguard rules update"));
        mdc.addView(row2(file, rules, 10));
        if (rgOk) mdc.addView(need(Need.ROOT | Need.NET, 6));
        if (!jobHere(moduleCol, "mod")) moduleCol.addView(mdc, Ui.cardLp(this));

        final boolean mu = RgFiles.atLeast(this, 2, 54);   // module cũ chưa có "rguard module": giữ cách duyệt cũ
        moduleCol.addView(Ui.section(this, S(mu ? R.string.mu_title : R.string.mod_title)));
        if (mu) {
            LinearLayout mc = Ui.card(this);
            mc.addView(note(ModUi.summary(this, ModUi.parse(RgFiles.read(this, "modules.txt"))), Ui.TEXT, 0));
            Button mb = Ui.secondary(this, S(R.string.mu_open));
            mb.setOnClickListener(v -> openMods(null));
            mc.addView(row2(mb, null, 10));
            moduleCol.addView(mc, Ui.cardLp(this));
        }
        String p = RgFiles.read(this, "pending.txt");
        int n = 0;
        if (p != null) {
            for (String line : p.split("\n")) {
                int tab = line.indexOf('\t');
                if (tab <= 0) continue;
                final String id = line.substring(0, tab);
                if (!RgFiles.safeId(id)) continue;
                n++;
                LinearLayout card = Ui.card(this);
                card.addView(Ui.title(this, id, 16));
                TextView t = Ui.text(this, 14, Ui.DIM);
                t.setText(line.substring(tab + 1));
                t.setPadding(0, Ui.px(this, 4), 0, Ui.px(this, 10));
                card.addView(t);
                if (mu) {
                    Button look = Ui.primary(this, S(R.string.mu_look));
                    look.setOnClickListener(v -> openMods(id));
                    card.addView(row2(look, null, 0));
                    moduleCol.addView(card, Ui.cardLp(this));
                    continue;
                }
                LinearLayout row = new LinearLayout(this);
                Button see = Ui.secondary(this, S(R.string.btn_see_report));
                see.setOnClickListener(v -> runInTerm("rguard status"));
                row.addView(see, new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1));
                Button ok = Ui.primary(this, S(R.string.btn_approve));
                ok.setOnClickListener(v -> runInTerm("rguard approve " + id));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1);
                lp.setMargins(Ui.px(this, 8), 0, 0, 0);
                row.addView(ok, lp);
                card.addView(row);
                moduleCol.addView(card, Ui.cardLp(this));
            }
        }
        TextView nt = Ui.text(this, 13, Ui.DIM);
        nt.setPadding(Ui.px(this, 18), Ui.px(this, 10), Ui.px(this, 18), 0);
        nt.setText(S(n == 0 ? R.string.mod_none : mu ? R.string.mu_pend_hint : R.string.mod_hint));
        moduleCol.addView(nt);
    }

    // =================== NHẬT KÝ ===================
    private View buildLog() {
        LinearLayout col = Ui.col(this);
        logScroll = new ScrollView(this);
        logText = Ui.text(this, 12, Ui.TEXT);
        logText.setTypeface(Typeface.MONOSPACE);
        logText.setTextIsSelectable(true);
        int p = Ui.px(this, 12);
        logText.setPadding(p, p, p, Ui.px(this, 96));   // dòng cuối không nằm khuất dưới nút nổi
        logScroll.addView(logText);
        LinearLayout row = new LinearLayout(this);
        row.setPadding(p, Ui.px(this, 8), p, Ui.px(this, 8));
        Button a = Ui.secondary(this, "Root Guard");
        Button b = Ui.secondary(this, "RootGuardK");
        logTabs = new Button[]{a, b};
        Button v = Ui.primary(this, S(R.string.btn_verify_log));
        a.setOnClickListener(x -> { logShowKpm = false; fillLog(); });
        b.setOnClickListener(x -> { logShowKpm = true; fillLog(); });
        v.setOnClickListener(x -> runInTerm("rguard log verify"));
        Button cp = Ui.secondary(this, S(R.string.btn_copy_this));
        cp.setOnClickListener(x -> {   // chép đúng tệp đang xem, đủ từ đầu tới cuối
            String t = RgFiles.read(this, logShowKpm ? "kpm.txt" : "log.txt");
            if (t == null || t.isEmpty()) { Tip.makeText(this, S(R.string.log_empty), Tip.LENGTH_LONG).show(); return; }
            getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("Root Guard log", t));
            Tip.makeText(this, S(R.string.toast_copied, t.length()), Tip.LENGTH_LONG).show();
        });
        LinearLayout row2 = new LinearLayout(this);
        row2.setPadding(p, 0, p, Ui.px(this, 8));
        for (Button btn : new Button[]{a, b, cp, v}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1);
            lp.setMargins(Ui.px(this, 3), 0, Ui.px(this, 3), 0);
            (btn == a || btn == b ? row : row2).addView(btn, lp);
        }
        col.addView(row);   // hàng nút ở trên cùng: dưới đáy là chỗ của nút nổi
        col.addView(row2);
        col.addView(logScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        return col;
    }

    /** sang trang Tệp kèm lời nhắc phải làm gì ở đó */
    private void toFiles(int hint) {
        App.go(this, ToolsActivity.class, CongCu.FILES);
        Tip.makeText(this, S(hint), Tip.LENGTH_LONG).show();
    }

    /** ghi mốc mới: nói rõ hậu quả trước, rguard hỏi lại lần nữa nếu đang có cảnh báo */
    AlertDialog baselineDialog() {
        AlertDialog d = secure(new AlertDialog.Builder(this).setTitle(S(R.string.chk_baseline)).setMessage(S(R.string.chk_baseline_msg))
                .setPositiveButton(S(R.string.chk_baseline_go), (x, y) -> runInTerm("rguard baseline"))
                .setNegativeButton(S(R.string.btn_cancel), null).create());
        d.show();
        return d;
    }

    /** phần còn lại của Quét virus: nơi quét khác, kết quả, bảo trì bộ quét. clam/watch theo av.txt: chỉ hiện việc làm được */
    AlertDialog avMenu(boolean clam, int watch) {
        final List<String> labels = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        avCmd(labels, acts, R.string.av_files, "rguard av scan files");
        avCmd(labels, acts, R.string.av_all, "rguard av scan all");
        avCmd(labels, acts, R.string.av_last, "rguard av last");
        avCmd(labels, acts, R.string.av_stop, "rguard av stop");
        if (watch != 1) avCmd(labels, acts, R.string.av_watch_on, "rguard av watch on");
        if (watch != 0) avCmd(labels, acts, R.string.av_watch_off, "rguard av watch off");
        avCmd(labels, acts, R.string.av_update, "rguard av update");
        if (clam) {
            avCmd(labels, acts, R.string.av_cv_update, "rguard av clamav update");
            avCmd(labels, acts, R.string.av_cv_remove, "rguard av clamav remove");
        } else avItem(labels, acts, R.string.av_cv_install, () -> secure(new AlertDialog.Builder(this).setTitle(S(R.string.av_cv_install)).setMessage(S(R.string.job_clam_q))
                .setPositiveButton(S(R.string.job_clam_go), (x, y) -> runInTerm("rguard av clamav install")).setNegativeButton(S(R.string.btn_cancel), null).create()).show());
        avCmd(labels, acts, R.string.av_test, "rguard av test");
        return listDialog(S(R.string.av_title), labels, acts);
    }

    private AlertDialog listDialog(String title, List<String> labels, List<Runnable> acts) {
        AlertDialog d = secure(new AlertDialog.Builder(this).setTitle(title)
                .setItems(labels.toArray(new String[0]), (x, i) -> acts.get(i).run())
                .setNegativeButton(S(R.string.btn_cancel), null).create());
        d.show();
        return d;
    }

    /** Cài đặt › Nâng cao: mỗi mục mở một hộp giải thích rồi mới chọn */
    AlertDialog advMenu() {
        final List<String> labels = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        advItem(labels, acts, R.string.adv_strict, R.string.adv_strict_d, R.string.adv_on, "rguard strict on", R.string.adv_off, "rguard strict off");
        advItem(labels, acts, R.string.adv_mode, R.string.adv_mode_d, R.string.adv_mode_pin, "rguard sugate mode pin", R.string.adv_mode_both, "rguard sugate mode pin+totp");
        advItem(labels, acts, R.string.adv_gate, R.string.adv_gate_d, R.string.adv_gate_pin, "rguard sugate setup", R.string.adv_gate_off, "rguard sugate off");
        advItem(labels, acts, R.string.adv_park, R.string.adv_park_d, R.string.adv_park_on, "rguard kpm park", R.string.adv_park_off, "rguard kpm restore");
        advItem(labels, acts, R.string.adv_logo, R.string.adv_logo_d, R.string.adv_logo_on, "rguard splash tao", R.string.adv_logo_off, "rguard splash restore");
        advItem(labels, acts, R.string.adv_bl, R.string.adv_bl_d, R.string.adv_on, "rguard bl on", R.string.adv_off, "rguard bl off");
        advItem(labels, acts, R.string.adv_upd, R.string.adv_upd_d, R.string.adv_on, "rguard update on", R.string.adv_off, "rguard update off");
        final android.content.SharedPreferences up = getSharedPreferences("rg_ui", MODE_PRIVATE);
        final boolean ask = up.getBoolean("upd_ask", true);
        avItem(labels, acts, ask ? R.string.adv_ask_on : R.string.adv_ask_off, () -> {
            up.edit().putBoolean("upd_ask", !ask).remove("upd_next").remove("upd_rel").apply();
            updAvail = false;
            if (!ask) askUpdate(false);
            refreshAll();
            Tip.makeText(this, S(ask ? R.string.adv_ask_off : R.string.adv_ask_on), Tip.LENGTH_LONG).show();
        });
        avItem(labels, acts, R.string.adv_tests, this::testMenu);
        return listDialog(S(R.string.adv_title), labels, acts);
    }

    private void advItem(List<String> l, List<Runnable> r, int title, int desc, int la, String ca, int lb, String cb) {
        avItem(l, r, title, () -> secure(new AlertDialog.Builder(this).setTitle(S(title)).setMessage(S(desc))
                .setPositiveButton(S(la), (x, y) -> runInTerm(ca)).setNegativeButton(S(lb), (x, y) -> runInTerm(cb))
                .setNeutralButton(S(R.string.btn_cancel), null).create()).show());
    }

    private void testMenu() {
        final List<String> labels = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        avCmd(labels, acts, R.string.test_basic, "rguard test chucnang -v");
        avCmd(labels, acts, R.string.test_kpm, "rguard test kpm");
        avCmd(labels, acts, R.string.test_protect, "rguard test protect");
        avCmd(labels, acts, R.string.test_su, "rguard test su");
        avCmd(labels, acts, R.string.test_sugate, "rguard test sugate");
        avCmd(labels, acts, R.string.test_warn, "rguard test canhbao");
        avCmd(labels, acts, R.string.test_fw, "rguard test fw");
        listDialog(S(R.string.adv_tests), labels, acts);
    }

    private void avItem(List<String> l, List<Runnable> r, int label, Runnable run) { l.add(S(label)); r.add(run); }

    private void avCmd(List<String> l, List<Runnable> r, int label, String cmd) { avItem(l, r, label, () -> runInTerm(cmd)); }

    /** quét các app / tệp đã chọn. Danh sách quá dài cho một dòng lệnh thì báo, không cắt bớt âm thầm. */
    private void avScan(List<String> items) {
        String cmd = Files.avScanCmd(items);
        if (cmd == null) {
            Tip.makeText(this, S(R.string.av_too_many), Tip.LENGTH_LONG).show();
            return;
        }
        runInTerm(cmd);
    }

    // Trang chủ: 3 dòng nhật ký mới nhất; chạm thẻ để xem đủ (cùng trang với nút con bọ)
    private void addLogCard() {
        String t = RgFiles.read(this, "log.txt");
        LinearLayout c = Ui.card(this);
        c.addView(Ui.title(this, S(R.string.nav_log), 16));
        String last = S(R.string.log_empty);
        if (t != null && !t.trim().isEmpty()) {
            String[] ls = t.trim().split("\n");
            StringBuilder sb = new StringBuilder();
            for (int i = Math.max(0, ls.length - 3); i < ls.length; i++) sb.append(sb.length() > 0 ? "\n" : "").append(ls[i]);
            last = sb.toString();
        }
        TextView tv = Ui.text(this, 12, Ui.DIM);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setMaxLines(6);
        tv.setText(last);
        tv.setPadding(0, Ui.px(this, 6), 0, 0);
        c.addView(tv);
        c.setOnClickListener(v -> show(PAGE_LOG));
        homeCol.addView(c, Ui.cardLp(this));
    }

    private void fillLog() {
        if (logText == null) return;
        String t = RgFiles.read(this, logShowKpm ? "kpm.txt" : "log.txt");
        logText.setText(t == null || t.isEmpty() ? S(R.string.log_empty) : t);
        // cho biết đang xem nhật ký nào
        if (logTabs != null) for (int i = 0; i < 2; i++) logTabs[i].setTextColor((i == 1) == logShowKpm ? Ui.RED : Ui.TEXT);
        logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
    }
}
