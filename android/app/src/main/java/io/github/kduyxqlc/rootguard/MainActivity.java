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
import android.text.InputFilter;
import android.text.InputType;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.KeyEvent;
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
import com.termux.terminal.TerminalSession;
import com.termux.view.TerminalView;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Root Guard: Trang chủ (trạng thái + cổng root), Terminal (thay Termux), Module, Nhật ký.
 * App KHÔNG tự có root: terminal xin root qua su như mọi app, nên khi cổng root đóng thì chỉ có shell thường.
 */
public class MainActivity extends Activity implements TermClient.Host {
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private FrameLayout content;
    private View[] pages;
    private LinearLayout[] navItems;
    private int current = -1;

    // trang chủ
    private LinearLayout homeCol;
    // terminal
    private TerminalView termView;
    private TermClient termClient;
    private TerminalSession session;
    private Button ctrlKey;
    // module, nhật ký
    private LinearLayout moduleCol;
    private TextView logText;
    // tab Tệp (Files.java); trang số 4, hiện giữa Terminal và Module trên thanh dưới
    private Files files;
    static final int PAGE_FILES = 4;
    // Cài đặt: trang số 5, mở bằng nút bánh răng ở Trang chủ (không nằm trên thanh dưới)
    static final int PAGE_SETTINGS = 5;
    // thẻ thông tin dựng chung cho Trang chủ (khi chưa có dữ liệu) và Cài đặt
    private LinearLayout cardTarget;
    private LinearLayout cardInto() { return cardTarget != null ? cardTarget : homeCol; }
    private LinearLayout settingsCol;
    // terminal: thanh cuộn + nút xuống cuối (đè lên TerminalView)
    private View termThumb;
    private Button termBottom;
    private ScrollView logScroll;
    private boolean logShowKpm;
    private Button[] logTabs;
    private boolean destroyed;
    // phiên terminal có root không (kiểm sau khi mở phiên); có thì theo dõi để đóng khi cổng đóng
    private boolean sessionRoot;
    private long sessionStart;
    private java.util.ArrayList<String> pendingCmds = new java.util.ArrayList<>();
    // shell đã in dấu nhắc (rguard term dựng môi trường xong): lệnh xếp hàng chỉ gửi khi sẵn sàng
    private boolean termReady;
    private static final long READY_TIMEOUT_MS = 15000;
    private final Runnable readyCheck = this::checkReady;
    private final Runnable readyTimeout = () -> { if (!destroyed && !termReady) markReady(); };
    private LinearLayout termBar;
    private TextView termBarText;
    private Button termBarBtn;
    // kiểm tra cập nhật: dò dòng UPDATE_AVAILABLE trong terminal sau "rguard update"
    private boolean updWatch, updAvail, updAsked;
    private long updWatchUntil;
    // tự kiểm phía app (AppCheck): đang chạy, đã chạy cho lần selftest nào
    private boolean appChecking;
    private final Runnable updScan = this::scanUpdate;
    // đổi ngôn ngữ (recreate): giữ phiên terminal đang chạy cho activity mới
    private boolean keepSession;
    private android.os.CancellationSignal bioCancel;
    // mã 6 số tự động (TotpUi/TotpVault): chế độ của màn nhập đang mở, đã tự hỏi vân tay chưa, bước TOTP vừa dùng
    private TotpUi totpUi;
    private String padMode = "pin";
    private boolean autoTried;
    private long autoStep = -1;
    // trạng thái cổng do chính app vừa đổi (mới hơn gate.txt): "open"/"closed", lúc nào, mở tới khi nào
    private String localGate;
    private long localGateAt, localOpenUntil;
    private static final long ROOT_WATCH_MS = 20000;
    private final Runnable rootWatch = new Runnable() {
        @Override public void run() {
            if (destroyed || !sessionRoot) return;
            final TerminalSession watched = session;
            bg.execute(() -> {
                boolean r = Gate.hasRoot();
                ui.post(() -> {
                    if (destroyed || session != watched || !sessionRoot) return;
                    if (!r) {
                        // cổng đã đóng (hết giờ / đóng ở nơi khác): bỏ shell root, mở lại shell thường
                        localGate = "closed";
                        GateLink.save(MainActivity.this, "closed", 0);
                        localGateAt = System.currentTimeMillis();
                        newSession();
                        refreshAll();
                    } else ui.postDelayed(rootWatch, ROOT_WATCH_MS);
                });
            });
        }
    };

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Lang.wrap(base));
    }

    private String S(int id, Object... a) { return a.length == 0 ? getString(id) : getString(id, a); }

    /** trạng thái chuyển sang activity mới khi recreate (đổi ngôn ngữ) để lệnh đang chạy không bị ngắt */
    private static final class Keep {
        TerminalSession session;
        boolean sessionRoot, termReady, updWatch, updAvail;
        long sessionStart, localGateAt, localOpenUntil, updWatchUntil;
        String localGate;
        java.util.ArrayList<String> pending;
        int page;
    }

    @Override
    public Object onRetainNonConfigurationInstance() {
        if (session == null || !session.isRunning()) return null;
        Keep k = new Keep();
        k.session = session; k.sessionRoot = sessionRoot; k.termReady = termReady; k.sessionStart = sessionStart;
        k.localGate = localGate; k.localGateAt = localGateAt; k.localOpenUntil = localOpenUntil;
        k.pending = pendingCmds; k.page = current;
        k.updWatch = updWatch; k.updAvail = updAvail; k.updWatchUntil = updWatchUntil;
        keepSession = true;
        return k;
    }

    static void secure(android.view.Window w) { Ui.secure(w); }

    private AlertDialog secure(AlertDialog d) {
        secure(d.getWindow());
        return d;
    }

    @Override
    protected void onCreate(Bundle b) {
        final long createAt = android.os.SystemClock.uptimeMillis();
        super.onCreate(b);
        App.installCrashHandler(this);
        Ui.apply(ThemeSpec.saved(this));
        secure(getWindow());
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.CARD);
        NoteReceiver.ensureChannel(this);
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);

        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.BG);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        files = new Files(this, new Files.Host() {
            @Override public void runInTerm(String cmd) { MainActivity.this.runInTerm(cmd); }
            @Override public void typeInTerm(String text) { MainActivity.this.typeInTerm(text); }
        });
        pages = new View[]{buildHome(), buildTerm(), buildModules(), buildLog(), files.view, buildSettings()};
        for (View p : pages) content.addView(p);

        // thanh điều hướng dưới
        View navLine = new View(this);
        navLine.setBackgroundColor(Ui.LINE);
        root.addView(navLine, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.px(this, 1) / 2)));
        LinearLayout nav = new LinearLayout(this);
        nav.setBackgroundColor(Ui.CARD);
        nav.setPadding(Ui.px(this, 4), Ui.px(this, 2), Ui.px(this, 4), Ui.px(this, 2));
        // kiểu APatch (0.10): Cài đặt ở thanh dưới; Nhật ký mở từ thẻ trên Trang chủ hoặc Cài đặt
        String[] names = {S(R.string.nav_home), S(R.string.nav_term), S(R.string.nav_module), S(R.string.nav_log), S(R.string.nav_files), S(R.string.set_title)};
        int[] icons = {R.drawable.ic_nav_home, R.drawable.ic_nav_term, R.drawable.ic_nav_scan, R.drawable.ic_nav_log, R.drawable.ic_nav_files, R.drawable.ic_settings};
        navItems = new LinearLayout[names.length];
        // navItems[i] ứng với trang i; thứ tự hiện: Trang chủ, Terminal, Kiểm tra, Tệp, Cài đặt
        for (int i : new int[]{0, 1, 2, PAGE_FILES, PAGE_SETTINGS}) {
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
        setContentView(root);
        JobRunner.attach(jobListener);
        Object last = getLastNonConfigurationInstance();
        if (last instanceof Keep && ((Keep) last).session != null && ((Keep) last).session.isRunning()) {
            Keep k = (Keep) last;
            session = k.session;
            session.updateTerminalSessionClient(termClient);
            termView.attachSession(session);
            sessionRoot = k.sessionRoot; termReady = k.termReady; sessionStart = k.sessionStart;
            localGate = k.localGate; localGateAt = k.localGateAt; localOpenUntil = k.localOpenUntil;
            if (k.pending != null) pendingCmds = k.pending;
            updWatch = k.updWatch; updAvail = k.updAvail; updWatchUntil = k.updWatchUntil;
            if (sessionRoot) ui.postDelayed(rootWatch, ROOT_WATCH_MS);
            if (!termReady) ui.postDelayed(readyTimeout, READY_TIMEOUT_MS);
            if (updWatch) ui.postDelayed(updScan, 400);
            show(k.page >= 0 ? k.page : 0);
            paintTermBar();
        } else show(0);
        handleIntent(getIntent());
        // thời gian khởi động cho báo lỗi: tới khi khung hình đầu được dựng
        root.post(() -> App.recordStartup(this, createAt));
        saidUpdated();
    }

    @Override
    protected void onResume() {
        super.onResume();
        navSync();
        refreshAll();
        askUpdate();
        fresh(null);   // vừa quay lại từ APatch (gõ maint, cấp root…): trạng thái trong tệp đã cũ
        if (askedUnlock) {
            askedUnlock = false;
            show(0);
            unlockBack = true;
            pinDialog(RgFiles.kv(this, "gate.txt").getOrDefault("mode", "pin"));
            if (pad == null) unlockBack = false;   // còn hỏi về trợ năng: mở xong ở lại Root Guard
        }
        if (current == PAGE_FILES) files.onResume();   // vừa cấp quyền bộ nhớ trong Cài đặt
    }

    @Override
    protected void onNewIntent(android.content.Intent it) {
        super.onNewIntent(it);
        setIntent(it);
        handleIntent(it);
    }

    /** lệnh fm (mở tab Tệp tại đường dẫn) và tệp app khác gửi tới (Chia sẻ / Mở bằng) */
    /** files/rg…/rules.txt: tag<TAB>luật gốc<TAB>luật thêm (do rguard app_sync ghi) */
    private String rulesState(String t) {
        String[] f = t == null ? new String[0] : t.trim().split("\t", -1);
        String base = f.length > 1 && f[1].matches("[0-9]{1,5}") ? f[1] : "?";
        if (f.length < 3 || f[0].isEmpty() || !f[0].matches("rules-v[0-9A-Za-z._-]{1,30}") || !f[2].matches("[0-9]{1,5}"))
            return "?".equals(base) ? getString(R.string.rules_state_nodata) : getString(R.string.rules_state_base, base);
        return getString(R.string.rules_state, f[0], base, f[2]);
    }

    private void handleIntent(android.content.Intent it) {
        if (it == null || files == null) return;
        String act = it.getAction();
        if ("io.github.kduyxqlc.rootguard.FILES".equals(act)) {
            String p = it.getStringExtra("rg_fm_path");
            show(PAGE_FILES);
            if (p != null) files.openPath(p);
        } else if (android.content.Intent.ACTION_SEND.equals(act)) {
            android.net.Uri u = it.getParcelableExtra(android.content.Intent.EXTRA_STREAM);
            if (u != null) { show(PAGE_FILES); files.importUri(u); }
        } else if (android.content.Intent.ACTION_VIEW.equals(act) && it.getData() != null) {
            show(PAGE_FILES);
            files.importUri(it.getData());
        } else return;
        setIntent(new android.content.Intent(this, MainActivity.class));   // xoay màn hình / quay lại: không nhận lại
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        JobRunner.detach(jobListener);
        if (jobSheet != null) jobSheet.dismiss();
        ui.removeCallbacksAndMessages(null);
        if (bioCancel != null) bioCancel.cancel();
        if (totpUi != null) totpUi.cancel();
        TerminalSession s = session;
        session = null;
        sessionRoot = false;
        if (!keepSession) endSession(s);   // recreate: activity mới nhận phiên (lệnh đang chạy tiếp tục)
        if (files != null) files.destroy();
        bg.shutdownNow();
        super.onDestroy();
    }

    /** đã có Root Guard Tools: Terminal và Tệp nằm ở đó, thanh dưới của app này chỉ còn phần phòng thủ. Gỡ Tools thì hai mục tự hiện lại. */
    private void navSync() {
        int v = verOf(TOOLS_PKG) != null ? View.GONE : View.VISIBLE;
        navItems[1].setVisibility(v);
        navItems[PAGE_FILES].setVisibility(v);
    }

    private void show(int idx) {
        if (pad != null) closePad();   // bấm thanh dưới khi đang nhập PIN: huỷ màn PIN, không để nó che trang mới
        current = idx;
        for (int i = 0; i < pages.length; i++) pages[i].setVisibility(i == idx ? View.VISIBLE : View.GONE);
        for (int i = 0; i < navItems.length; i++) {
            if (navItems[i] == null) continue;
            // trang Nhật ký (mở từ Trang chủ/Cài đặt): thanh dưới sáng mục Cài đặt
            boolean on = i == idx || (idx == 3 || idx == 1 && navItems[1].getVisibility() == View.GONE) && i == PAGE_SETTINGS;
            int c = on ? Ui.RED : Ui.DIM;
            ImageView ic = (ImageView) navItems[i].getChildAt(0);
            ic.setImageTintList(ColorStateList.valueOf(c));
            ic.setBackground(on ? Ui.round(this, Ui.alpha(Ui.RED, 0x2E), 15) : null);
            ((TextView) navItems[i].getChildAt(1)).setTextColor(on ? Ui.TEXT : Ui.DIM);
        }
        if (idx == 1) { ensureSession(); termView.requestFocus(); rootAgain(); ui.postDelayed(this::mirrorJob, 300); }
        if (idx == 2) fillModules();
        if (idx == 3) fillLog();
        if (idx == PAGE_FILES) files.onShow();
        if (idx == PAGE_SETTINGS) fillSettings();
        if (idx == 0 && JobRunner.job != null) fillHome();
        paintStrip();
    }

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
        homeCol.setPadding(0, 0, 0, Ui.px(this, 16));
        sv.addView(homeCol);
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

    /** mở app: hỏi GitHub một lần, tối đa mỗi giờ (tắt được trong Nâng cao). Không chạy nền, không cần root. */
    private void askUpdate() {
        final android.content.SharedPreferences sp = getSharedPreferences("rg_ui", MODE_PRIVATE);
        long now = System.currentTimeMillis(), next = sp.getLong("upd_next", 0);
        // số phiên bản lưu bởi app đời trước thiếu cột Tools: hỏi lại ngay
        boolean old = sp.getString("upd_rel", "").split(" ").length != 5;
        if (!sp.getBoolean("upd_ask", true) || now < next && next - now <= (old ? UpdCheck.FAIL_GAP : UpdCheck.OK_GAP)) return;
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

    /** cách tự nạp bản mới tuỳ bản đang chạy: 0.20.1+ biết "nghi" (nhường chỗ) nên Load thử được; bản cũ hơn thì maint + Install. Không bao giờ Dỡ bỏ. */
    int kpmHow(String running) {
        if (running == null || running.trim().isEmpty()) return R.string.kpm_got_first;
        String d = RgFiles.read(this, "kpm.txt");
        return d != null && d.contains(" nghi=1") ? R.string.kpm_got_d : R.string.kpm_got_old;
    }

    static final String TOOLS_PKG = "io.github.kduyxqlc.rgtools";
    private String verOf(String pkg) { try { return getPackageManager().getPackageInfo(pkg, 0).versionName; } catch (Exception e) { return null; } }

    /** app thứ hai (terminal, tệp, log): cài, cập nhật, cấp root, đưa vào cổng - mỗi lúc chỉ hiện đúng một việc cần làm */
    private void addToolsCard(LinearLayout into, Map<String, String> g) {
        String cur = verOf(TOOLS_PKG), st = g.getOrDefault("tools", ""), neu = UpdCheck.tools(getSharedPreferences("rg_ui", MODE_PRIVATE).getString("upd_rel", null));
        if (cur == null && neu == null || !moduleAtLeast(2, 44)) return;
        if (jobHere(into, "tools")) return;
        LinearLayout c = Ui.card(this);
        c.addView(Ui.title(this, "Root Guard Tools" + (cur == null ? "" : " " + cur), 16));
        boolean out = "out".equals(st), upd = cur != null && UpdCheck.newer(neu, cur);
        c.addView(note(S(out ? R.string.tl_out : cur == null ? R.string.tl_about : upd ? R.string.tl_upd : "noroot".equals(st) ? R.string.tl_noroot : R.string.tl_ok, neu), out ? Ui.WARN : Ui.DIM, 4));
        if (out || cur == null || upd) {
            Button b = Ui.primary(this, S(out ? R.string.tl_gate : cur == null ? R.string.tl_install : R.string.btn_update_install));
            b.setOnClickListener(v -> runInTerm(out ? "rguard sugate add tools" : "rguard update install tools"));
            c.addView(b, fullLp(10));
            c.addView(need(out ? Need.ROOT | Need.MAINT : Need.ROOT | Need.NET, 6));
        } else {
            Button b = Ui.secondary(this, S(R.string.tl_open));
            b.setOnClickListener(v -> { android.content.Intent i = getPackageManager().getLaunchIntentForPackage(TOOLS_PKG); if (i != null) startActivity(i); });
            c.addView(b, fullLp(10));
        }
        into.addView(c, Ui.cardLp(this));
    }

    /** thẻ báo RootGuardK mới: chỉ tải về, người dùng tự Load trong APatch */
    private void addKpmNews(String running, String own) {
        String[] k = kpmNews(RgFiles.read(this, "update.txt"), own, running);
        if (k == null || JobRunner.job != null && "upd".equals(JobRunner.job.slot)) return;
        LinearLayout c = Ui.card(this);
        c.addView(Ui.title(this, S("try".equals(k[1]) ? R.string.kpm_try : R.string.kpm_new, k[0]), 16));
        c.addView(note("new".equals(k[1]) ? S(R.string.kpm_new_d, k[2]) : needReboot() && !"try".equals(k[1]) ? S(R.string.kpm_reboot_first) : S("got".equals(k[1]) ? kpmHow(running) : R.string.kpm_try_d), Ui.DIM, 4));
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
        if (!updWatch && !needReboot() && updatePending(own, rg, BuildConfigInfo.version(this))) updAvail = true;
        if (!updWatch && updatePending(RgFiles.read(this, "update.txt"), rg, BuildConfigInfo.version(this))) updAvail = true;
        ver.setText((rg != null && !rg.isEmpty() ? S(R.string.ver_module, rg) : S(R.string.ver_module_none))
                + (kpm != null && !kpm.isEmpty() ? S(R.string.ver_kpm, kpm) : S(R.string.ver_kpm_none))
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
        bug.setOnClickListener(v -> show(3));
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
        if (st == null) sc.setOnClickListener(v -> show(2));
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
        String state = g.getOrDefault("state", "off");
        String left = g.getOrDefault("left", "0");
        long gTime = parseLong(g.get("time")) * 1000, now = System.currentTimeMillis();
        if ("open".equals(state) && gTime > 0 && now > gTime + parseLong(left) * 1000) state = "closed";
        else if ("open".equals(state) && gTime > 0) left = String.valueOf((gTime + parseLong(left) * 1000 - now) / 1000);
        if (localGate != null && localGateAt > gTime && !"off".equals(state)) {
            state = localGate;
            if ("open".equals(state)) {
                if (now > localOpenUntil) state = "closed";
                else left = String.valueOf((localOpenUntil - now) / 1000);
            }
        }
        TextView gt = Ui.title(this, S("open".equals(state) ? R.string.gate_open : "closed".equals(state) ? R.string.gate_closed : R.string.gate_off), 18);
        gt.setTextColor("open".equals(state) ? Ui.WARN : Ui.TEXT);
        gc.addView(gt);
        TextView gd = Ui.text(this, 13, Ui.DIM);
        String mode = g.getOrDefault("mode", "pin");
        String maint = g.getOrDefault("maint", "");
        gd.setText("off".equals(state) ? S(R.string.gate_setup_hint)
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
            close.setOnClickListener(v -> bg.execute(() -> {
                Gate.close();
                ui.post(() -> {
                    if (destroyed) return;
                    localGate = "closed";
                    GateLink.save(MainActivity.this, "closed", 0);
                    localGateAt = System.currentTimeMillis();
                    if (session != null) newSession();
                    refreshAll();
                });
            }));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1);
            cl.setMargins(Ui.px(this, 8), 0, 0, 0);
            if (isOpen) gb.addView(close, cl);   // cổng đang đóng: chỉ cần nút mở
        }
        gc.addView(gb);
        if (!"off".equals(state) && !"1".equals(g.get("linked"))) {
            Button in = Ui.secondary(this, S(R.string.gate_put));
            in.setOnClickListener(v -> runInTerm("rguard app link"));
            gc.addView(in, fullLp(10));
        }
        homeCol.addView(gc, Ui.cardLp(this));
        // Tools có root bất cứ lúc nào, hoặc có bản mới: nói ngay ở Trang chủ
        if ("out".equals(g.get("tools")) || UpdCheck.newer(UpdCheck.tools(getSharedPreferences("rg_ui", MODE_PRIVATE).getString("upd_rel", null)), verOf(TOOLS_PKG))) addToolsCard(homeCol, g);
        addPartsCard(g);
        addLogCard();

    }

    // ---------- RootGuardK + bảo vệ bộ nhớ app (từ kpm.txt, protect.txt do rguard gửi) ----------
    private void addKpmCard(Map<String, String> g, boolean gateOpen) {
        String kv = g.get("kpm");
        String kt = RgFiles.read(this, "kpm.txt");
        LinearLayout c = Ui.card(this);
        if (kv == null || kv.isEmpty()) {
            c.addView(Ui.title(this, "RootGuardK", 16));
            TextView t = Ui.text(this, 13, Ui.DIM);
            t.setText(S(R.string.kpm_none) + "\n" + S(R.string.set_maint_nokpm));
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
        c.addView(note(S(R.string.set_maint_how), Ui.DIM, 4));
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

    private long freshAt;

    /** cổng đang mở: xin module gửi lại trạng thái (bảo trì, danh sách bảo vệ…) rồi chạy then; cổng đóng thì chạy luôn với dữ liệu đang có */
    private void fresh(Runnable then) {
        Map<String, String> g = RgFiles.kv(this, "gate.txt");
        long now = System.currentTimeMillis();
        boolean can = g.get("rg") != null && !g.getOrDefault("kpm", "").isEmpty() && !"closed".equals(gateState(g)) && !JobRunner.busy();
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
        // module cũ: kết quả chỉ nằm trong terminal nên phải dò; module mới gửi update.txt
        updWatch = !jobReady(RgFiles.kv(this, "gate.txt").get("rg"));
        updWatchUntil = System.currentTimeMillis() + 180000;
        runInTerm("rguard update");
    }

    private void installUpdate() {
        updAvail = false;
        updWatch = false;
        paintTermBar();
        runInTerm("rguard update install");
    }

    /** dò kết quả "rguard update" trong terminal (chỉ khi vừa bấm Kiểm tra, tối đa 3 phút) */
    private void scanUpdate() {
        if (destroyed || !updWatch || session == null || session.getEmulator() == null) return;
        if (System.currentTimeMillis() > updWatchUntil) { updWatch = false; return; }
        if (TermClient.updateAvailable(session.getEmulator().getScreen().getTranscriptText())) {
            updWatch = false;
            updAvail = true;
            paintTermBar();
            fillHome();
        }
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
        st.updChecked = updAsked && !updWatch;
        st.storage = files != null && files.hasAccess();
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
        d.show();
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
        if (!jobHere(c, "kpm") && moduleAtLeast(2, 42)) {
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
     * recreate() giữ phiên terminal (onRetainNonConfigurationInstance): lệnh đang chạy (Test toàn bộ) không bị ngắt.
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

    /** UnlockActivity (Tools nhờ) đặt; onResume đọc một lần. unlockBack: xong thì quay về app kia */
    static boolean askedUnlock;
    private boolean unlockBack;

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
                new android.app.AlertDialog.Builder(this).setTitle(R.string.a11y_title)
                        .setMessage(getString(R.string.a11y_msg, names.toString()))
                        .setPositiveButton(R.string.a11y_continue, (x, y) -> { a11yOk = true; pinDialog(mode); a11yOk = false; })
                        .setNeutralButton(R.string.a11y_trust, (x, y) -> { sp.edit().putString("a11y_ok", key).apply(); pinDialog(mode); })
                        .setNegativeButton(android.R.string.cancel, (x, y) -> afterGate = null).show();
                return;
            }
        }
        padMode = mode == null ? "pin" : mode;
        autoTried = false;
        pad = new PinPad(this, mode, unlockBack ? new int[]{15, 60, 120, 240} : new int[]{5, 15, 30, 60}, unlockBack ? 60 : 15, new PinPad.Listener() {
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
                            localGate = "open";
                            localGateAt = System.currentTimeMillis();
                            localOpenUntil = localGateAt + minutes * 60000L;
                            GateLink.save(MainActivity.this, "open", localOpenUntil);
                            final boolean back = unlockBack;
                            final String next = afterGate;
                            closePad(); newSession(); refreshAll();
                            if (next != null) runInTerm(next);
                            if (back) moveTaskToBack(true);   // Tools nhờ mở: trả người dùng về chỗ đang làm
                            if (keep != null) {
                                bioCancel = Bio.enrol(MainActivity.this, keep, (x, err) -> {
                                    bioCancel = null;
                                    if (destroyed) return;
                                    Tip.makeText(MainActivity.this, err == null ? S(R.string.bio_saved) : err,
                                            Tip.LENGTH_LONG).show();
                                    refreshAll();
                                });
                                java.util.Arrays.fill(keep, '\0');
                            }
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
            @Override public void onCancel() { boolean back = unlockBack; closePad(); if (back) moveTaskToBack(true); }
        });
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
        unlockBack = false;
        if (bioCancel != null) { bioCancel.cancel(); bioCancel = null; }
        if (pad == null) return;
        pad.wipe();
        content.removeView(pad);
        pad = null;
    }

    @Override
    public void onBackPressed() {
        if (pad != null) { boolean back = unlockBack; closePad(); if (back) moveTaskToBack(true); return; }
        if (current == PAGE_FILES && files.back()) return;
        if (current == PAGE_SETTINGS) { show(0); return; }
        if (current != 0) { show(0); return; }
        // không đóng app chính (phiên terminal): đưa cả thẻ về sau như nút Home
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
            t.setOnClickListener(v -> pinDialog(g.getOrDefault("mode", "pin")));
        }
        return t;
    }

    /** trạng thái cổng hiện tại (gate.txt + thay đổi app vừa làm): "open" / "closed" / "off" */
    private String gateState(Map<String, String> g) {
        String state = g.getOrDefault("state", "off");
        long gTime = parseLong(g.get("time")) * 1000, now = System.currentTimeMillis();
        if ("open".equals(state) && gTime > 0 && now > gTime + parseLong(g.getOrDefault("left", "0")) * 1000) state = "closed";
        if (localGate != null && localGateAt > gTime && !"off".equals(state)) {
            state = localGate;
            if ("open".equals(state) && now > localOpenUntil) state = "closed";
        }
        return state;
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
        back.setOnClickListener(v -> show(0));
        bar.addView(back, new LinearLayout.LayoutParams(Ui.px(this, 44), Ui.px(this, 44)));
        TextView t = Ui.title(this, S(R.string.set_title), 22);
        t.setPadding(Ui.px(this, 12), 0, 0, 0);
        bar.addView(t);
        page.addView(bar);
        ScrollView sv = new ScrollView(this);
        settingsCol = Ui.col(this);
        settingsCol.setPadding(0, 0, 0, Ui.px(this, 20));
        sv.addView(settingsCol);
        page.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        return page;
    }

    private void fillSettings() {
        if (settingsCol == null) return;
        settingsCol.removeAllViews();
        final Map<String, String> g = RgFiles.kv(this, "gate.txt");
        final String state = gateState(g), mode = g.getOrDefault("mode", "pin");
        final boolean mod = g.get("rg") != null;

        // chức năng: lưới công cụ ở đầu Cài đặt (Trang chủ chỉ để thông tin)
        cardTarget = settingsCol;
        try { addQuickGrid(); } finally { cardTarget = null; }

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

        addToolsCard(settingsCol, g);

        // --- Mức giám sát: một lựa chọn thay cho nhiều công tắc (rguard alerts level …) ---
        settingsCol.addView(Ui.section(this, S(R.string.al_title)));
        LinearLayout alc = Ui.card(this);
        alc.addView(Ui.title(this, S(R.string.al_level), 16));
        alc.addView(note(S(R.string.al_hint), Ui.DIM, 4));
        String lvl = RgFiles.kv(this, "alerts.txt").getOrDefault("level", "balanced");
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
        LinearLayout fr = new LinearLayout(this);
        fr.setGravity(Gravity.CENTER_VERTICAL);
        TextView fl = Ui.text(this, 15, Ui.TEXT);
        fl.setText(S(R.string.set_term_font));
        fr.addView(fl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button minus = Ui.chip(this, "−");
        TextView fv = Ui.text(this, 15, Ui.TEXT);
        fv.setText(String.valueOf(termSp()));
        fv.setGravity(Gravity.CENTER);
        fv.setTypeface(Ui.MEDIUM);
        Button plus = Ui.chip(this, "+");
        minus.setOnClickListener(v -> { setTermSp(termSp() - 1); fv.setText(String.valueOf(termSp())); });
        plus.setOnClickListener(v -> { setTermSp(termSp() + 1); fv.setText(String.valueOf(termSp())); });
        fr.addView(minus, new LinearLayout.LayoutParams(Ui.px(this, 48), Ui.px(this, 44)));
        fr.addView(fv, new LinearLayout.LayoutParams(Ui.px(this, 44), ViewGroup.LayoutParams.WRAP_CONTENT));
        fr.addView(plus, new LinearLayout.LayoutParams(Ui.px(this, 48), Ui.px(this, 44)));
        LinearLayout.LayoutParams frl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        frl.setMargins(0, Ui.px(this, 10), 0, 0);
        lc.addView(fr, frl);
        settingsCol.addView(lc, Ui.cardLp(this));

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

    // cỡ chữ terminal (sp), lưu trong prefs giao diện
    int termSp() { return getSharedPreferences(ThemeSpec.PREFS, MODE_PRIVATE).getInt("term_sp", 12); }

    private void setTermSp(int sp) {
        sp = Math.max(8, Math.min(24, sp));
        getSharedPreferences(ThemeSpec.PREFS, MODE_PRIVATE).edit().putInt("term_sp", sp).apply();
        int px = (int) (sp * getResources().getDisplayMetrics().scaledDensity);
        if (termClient != null) termClient.setTextSize(px);
        if (termView != null) termView.setTextSize(px);
    }

    // =================== TERMINAL ===================
    private View buildTerm() {
        LinearLayout col = Ui.col(this);
        int ts = (int) (termSp() * getResources().getDisplayMetrics().scaledDensity);
        termClient = new TermClient(this, this, ts);
        termView = new TerminalView(this, null);
        termView.setTerminalViewClient(termClient);
        termView.setTextSize(ts);
        termView.setTypeface(Ui.MONO);
        termView.setFocusable(true);
        termView.setFocusableInTouchMode(true);
        termView.setBackgroundColor(Ui.TERM_BG);
        // vuốt không trôi mất: ma sát lớn (Termux tính quán tính theo dòng như điểm ảnh) + tối đa ~3 màn mỗi lần vuốt
        com.termux.view.RgTermTune.friction(termView, android.view.ViewConfiguration.getScrollFriction() * 6);
        termClient.view = termView;
        termClient.onModifiersChanged = this::paintModifiers;
        termClient.onEmulatorReady = () -> termView.post(this::checkReady);
        termClient.onCopied = () -> Tip.makeText(this, S(R.string.term_copied), Tip.LENGTH_SHORT).show();
        // dải trạng thái trên terminal: "đang khởi động…" khi lệnh còn chờ, nút Cài cập nhật khi có bản mới
        termBar = new LinearLayout(this);
        termBar.setGravity(Gravity.CENTER_VERTICAL);
        termBar.setBackgroundColor(Ui.CARD);
        termBar.setPadding(Ui.px(this, 12), Ui.px(this, 4), Ui.px(this, 8), Ui.px(this, 4));
        termBarText = Ui.text(this, 13, Ui.DIM);
        termBar.addView(termBarText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        termBarBtn = Ui.primary(this, S(R.string.btn_update_install));
        termBarBtn.setOnClickListener(v -> installUpdate());
        LinearLayout.LayoutParams tb = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(this, 44));
        tb.setMargins(Ui.px(this, 8), 0, 0, 0);
        termBar.addView(termBarBtn, tb);
        termBar.setVisibility(View.GONE);
        col.addView(termBar);

        // terminal + thanh cuộn (kéo được) + nút "xuống cuối" khi đang xem phần cũ
        FrameLayout tf = new FrameLayout(this);
        tf.addView(termView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        termThumb = new View(this);
        termThumb.setBackground(Ui.round(this, Ui.alpha(Ui.TEXT, 0x70), 3));
        FrameLayout.LayoutParams thl = new FrameLayout.LayoutParams(Ui.px(this, 5), Ui.px(this, 40), Gravity.END | Gravity.TOP);
        thl.setMargins(0, 0, Ui.px(this, 3), 0);
        termThumb.setVisibility(View.GONE);
        tf.addView(termThumb, thl);
        View track = new View(this);   // vùng kéo thanh cuộn (chỉ bắt chạm gần thanh, còn lại để terminal nhận)
        track.setOnTouchListener(this::onTrackTouch);
        tf.addView(track, new FrameLayout.LayoutParams(Ui.px(this, 28), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END));
        termBottom = Ui.primary(this, "↓");
        termBottom.setTextSize(20);
        termBottom.setContentDescription(S(R.string.term_to_bottom));
        termBottom.setBackground(Ui.pressable(this, Ui.round(this, Ui.alpha(Ui.RED, 0xE6), 24)));
        termBottom.setElevation(Ui.px(this, 4));
        termBottom.setOnClickListener(v -> toBottom());
        termBottom.setVisibility(View.GONE);
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(Ui.px(this, 48), Ui.px(this, 48), Gravity.END | Gravity.BOTTOM);
        bl.setMargins(0, 0, Ui.px(this, 18), Ui.px(this, 12));
        tf.addView(termBottom, bl);
        termView.getViewTreeObserver().addOnPreDrawListener(() -> { paintScroll(); return true; });
        col.addView(tf, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        // lệnh nhanh (ngay trên hàng phím); "Chọn chữ" và "Xoá màn" là thao tác của terminal, không gõ lệnh
        HorizontalScrollView qs = new HorizontalScrollView(this);
        qs.setHorizontalScrollBarEnabled(false);
        qs.setBackgroundColor(Ui.BG);
        LinearLayout q = new LinearLayout(this);
        q.setPadding(Ui.px(this, 6), Ui.px(this, 6), Ui.px(this, 6), Ui.px(this, 6));
        qs.addView(q);
        Button sel = Ui.chip(this, S(R.string.term_select));
        sel.setOnClickListener(v -> startSelect());
        Button cpy = Ui.chip(this, S(R.string.term_copy));
        cpy.setOnClickListener(v -> copyTerm());
        Button clr = Ui.chip(this, S(R.string.key_clear));
        clr.setOnClickListener(v -> clearScreen());
        for (Button b : new Button[]{sel, cpy, clr}) {
            b.setTextColor(Ui.RED);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(this, 44));
            lp.setMargins(Ui.px(this, 3), 0, Ui.px(this, 3), 0);
            q.addView(b, lp);
        }
        // chỉ lệnh KHÔNG có nút ở nơi khác (check, diễn tập, nhật ký… đã có nút)
        Button pre = Ui.chip(this, "rguard …");
        pre.setTypeface(Ui.MONO);
        pre.setOnClickListener(v -> { typeInTerm("rguard "); });
        LinearLayout.LayoutParams prl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(this, 44));
        prl.setMargins(Ui.px(this, 3), 0, Ui.px(this, 3), 0);
        q.addView(pre, prl);
        String[][] quick = {{"help", "rguard help"}, {"status", "rguard status"}, {"kpm log", "rguard kpm log"},
                {"suwatch", "rguard suwatch"}, {"fw", "rguard fw"}, {"app sync", "rguard app sync"}};
        for (String[] k : quick) {
            Button b = Ui.chip(this, k[0]);
            b.setTypeface(Ui.MONO);
            b.setOnClickListener(v -> typeAndRun(k[1]));
            // 44dp: vùng chạm tối thiểu
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(this, 44));
            lp.setMargins(Ui.px(this, 3), 0, Ui.px(this, 3), 0);
            q.addView(b, lp);
        }
        col.addView(qs);

        // hàng phím 2 dòng, mũi tên xếp như bàn phím (↑ trên ↓), mỗi phím một ô có viền để dễ nhìn ranh giới:
        //   Dừng | TAB  |  ↑  | Dán | Esc
        //   CTRL |  ←   |  ↓  |  →  | Enter
        LinearLayout keys = Ui.col(this);
        keys.setBackgroundColor(Ui.CARD);
        keys.setPadding(Ui.px(this, 3), Ui.px(this, 3), Ui.px(this, 3), Ui.px(this, 3));
        LinearLayout r1 = new LinearLayout(this), r2 = new LinearLayout(this);
        r1.setBaselineAligned(false);   // phím mũi tên chữ to không bị lệch hàng
        r2.setBaselineAligned(false);
        keys.addView(r1);
        keys.addView(r2);
        key(r1, S(R.string.key_stop), v -> writeBytes(new byte[]{3})).setTextColor(Ui.RED);
        key(r1, "TAB", v -> termView.handleKeyCode(KeyEvent.KEYCODE_TAB, 0));
        key(r1, "↑", v -> { if (!selMove(0, -1)) termView.handleKeyCode(KeyEvent.KEYCODE_DPAD_UP, 0); });
        key(r1, S(R.string.key_paste), v -> termClient.onPasteTextFromClipboard(session));
        key(r1, "Esc", v -> writeBytes(new byte[]{27}));
        ctrlKey = key(r2, "CTRL", v -> { termClient.ctrl = !termClient.ctrl; paintModifiers(); });
        key(r2, "←", v -> { if (!selMove(-1, 0)) termView.handleKeyCode(KeyEvent.KEYCODE_DPAD_LEFT, 0); });
        key(r2, "↓", v -> { if (!selMove(0, 1)) termView.handleKeyCode(KeyEvent.KEYCODE_DPAD_DOWN, 0); });
        key(r2, "→", v -> { if (!selMove(1, 0)) termView.handleKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT, 0); });
        key(r2, "Enter", v -> writeBytes(new byte[]{13})).setTextColor(Ui.RED);
        col.addView(keys);
        return col;
    }

    private Button key(LinearLayout row, String label, View.OnClickListener l) {
        Button k = new Button(this);
        k.setText(label);
        k.setAllCaps(false);
        k.setTextColor(Ui.TEXT);
        k.setTextSize(14);
        k.setTypeface(Ui.MEDIUM);
        k.setStateListAnimator(null);
        k.setBackground(Ui.pressable(this, Ui.outlined(this, Ui.CARD2, Ui.LINE, 9)));
        k.setMinWidth(0);
        k.setMinimumWidth(0);
        k.setMinHeight(0);
        k.setMinimumHeight(0);
        if (label.length() == 1) k.setTextSize(22);   // mũi tên to, dễ bấm
        k.setPadding(0, 0, 0, 0);
        k.setOnClickListener(v -> {
            if (session == null || session.getEmulator() == null) return;
            l.onClick(v);
            if (v != ctrlKey && termClient.ctrl) { termClient.ctrl = false; paintModifiers(); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.px(this, 46), 1);
        int m = Ui.px(this, 3);
        lp.setMargins(m, m, m, m);
        row.addView(k, lp);
        return k;
    }

    /** vị trí thanh cuộn + nút xuống cuối (gọi trước mỗi khung hình; chỉ đổi khi cần) */
    private void paintScroll() {
        if (termView == null || termThumb == null) return;
        com.termux.terminal.TerminalEmulator e = termView.mEmulator;
        com.termux.view.RgTermTune.clamp(termView, e == null ? 200 : Math.max(60, e.mRows * 3));
        int tr = e == null ? 0 : e.getScreen().getActiveTranscriptRows();
        int top = termView.getTopRow();
        boolean show = tr > 0 && termView.getHeight() > 0;
        int vis = show ? View.VISIBLE : View.GONE;
        if (termThumb.getVisibility() != vis) termThumb.setVisibility(vis);
        int bv = show && top < 0 ? View.VISIBLE : View.GONE;
        if (termBottom.getVisibility() != bv) termBottom.setVisibility(bv);
        if (!show) return;
        int h = termView.getHeight(), rows = e.mRows;
        int th = Math.max(Ui.px(this, 36), h * rows / (rows + tr));
        if (termThumb.getLayoutParams().height != th) {
            termThumb.getLayoutParams().height = th;
            termThumb.requestLayout();
        }
        float f = (float) (top + tr) / tr;   // 0 = đầu, 1 = cuối
        float y = (h - th) * f;
        if (termThumb.getTranslationY() != y) termThumb.setTranslationY(y);
        float a = top < 0 ? 1f : 0.45f;
        if (termThumb.getAlpha() != a) termThumb.setAlpha(a);
    }

    private boolean trackDrag;

    /** kéo thanh cuộn: chỉ nhận khi chạm gần thanh (còn lại trả false để terminal nhận chạm) */
    private boolean onTrackTouch(View v, android.view.MotionEvent ev) {
        com.termux.terminal.TerminalEmulator e = termView.mEmulator;
        if (e == null || termThumb.getVisibility() != View.VISIBLE) return false;
        int tr = e.getScreen().getActiveTranscriptRows();
        int h = termView.getHeight(), th = termThumb.getLayoutParams().height;
        if (ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
            float ty = termThumb.getTranslationY(), slop = Ui.px(this, 24);
            trackDrag = ev.getY() >= ty - slop && ev.getY() <= ty + th + slop;
            if (!trackDrag) return false;
            com.termux.view.RgTermTune.stop(termView);
        }
        if (!trackDrag) return false;
        float f = Math.max(0f, Math.min(1f, (ev.getY() - th / 2f) / Math.max(1, h - th)));
        termView.setTopRow(Math.round(-tr * (1 - f)));
        termView.invalidate();
        if (ev.getActionMasked() == android.view.MotionEvent.ACTION_UP || ev.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL) trackDrag = false;
        return true;
    }

    private void toBottom() {
        com.termux.view.RgTermTune.stop(termView);
        termView.setTopRow(0);
        termView.invalidate();
    }

    /** xoá màn và phần đã cuộn (chỉ phía hiển thị, không gõ lệnh: chạy được cả khi đang có lệnh chạy), rồi vẽ lại dấu nhắc */
    private void clearScreen() {
        if (session == null || session.getEmulator() == null) return;
        com.termux.terminal.TerminalEmulator e = session.getEmulator();
        byte[] b = "\u001b[H\u001b[2J".getBytes(StandardCharsets.UTF_8);
        e.append(b, b.length);
        e.getScreen().clearTranscript();
        toBottom();
        termView.onScreenUpdated();
        if (termReady) writeBytes(new byte[]{12});   // Ctrl+L: shell in lại dấu nhắc
    }

    /** bắt đầu bôi đen ở dòng con trỏ (cũng có thể chạm giữ lên chữ); kéo hai đầu rồi bấm Sao chép */
    private long selTapAt;
    /** Chọn chữ: chạm 1 lần = bắt đầu chọn; chạm 2 lần nhanh = chọn tất cả; đang chọn mà chạm lại = bỏ chọn */
    private void startSelect() {
        if (termView.mEmulator == null) return;
        long now = android.os.SystemClock.uptimeMillis();
        boolean dbl = now - selTapAt < 400;
        selTapAt = now;
        if (dbl && termView.isSelectingText()) { selectAll(); return; }
        if (termView.isSelectingText()) { termView.stopTextSelectionMode(); return; }
        // dòng ngay trên dấu nhắc (thường là dòng kết quả cuối); getPointY nhận số dòng tuyệt đối
        int row = Math.max(0, termView.mEmulator.getCursorRow() - 1);
        float y = Math.max(1, Math.min(termView.getHeight() - 2, termView.getPointY(row) + Ui.px(this, 6)));
        long t = android.os.SystemClock.uptimeMillis();
        android.view.MotionEvent ev = android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, Ui.px(this, 16), y, 0);
        try { termView.startTextSelectionMode(ev); } catch (Exception ignored) { } finally { ev.recycle(); }
        Tip.makeText(this, S(R.string.term_select_hint), Tip.LENGTH_LONG).show();
    }

    // vùng chọn của TerminalView (thư viện để private): đọc/ghi qua phản chiếu
    private Object selCtl() {
        try {
            java.lang.reflect.Method m = termView.getClass().getDeclaredMethod("getTextSelectionCursorController");
            m.setAccessible(true);
            return m.invoke(termView);
        } catch (Throwable t) { return null; }
    }
    private void selSet(String f, int v) throws Exception {
        Object c = selCtl();
        java.lang.reflect.Field x = c.getClass().getDeclaredField(f);
        x.setAccessible(true);
        x.setInt(c, v);
    }
    private int selGet(String f) throws Exception {
        Object c = selCtl();
        java.lang.reflect.Field x = c.getClass().getDeclaredField(f);
        x.setAccessible(true);
        return x.getInt(c);
    }
    private void selRender() {
        try { Object c = selCtl(); c.getClass().getMethod("render").invoke(c); } catch (Throwable ignored) { }
        termView.invalidate();
    }
    /** Sao chép: đang chọn thì chép vùng chọn, không thì chép cả màn hình + lịch sử cuộn */
    private void copyTerm() {
        if (termView == null || termView.mEmulator == null) return;
        String t = null;
        try {
            if (termView.isSelectingText()) {
                t = termView.mEmulator.getSelectedText(selGet("mSelX1"), selGet("mSelY1"), selGet("mSelX2"), selGet("mSelY2"));
                termView.stopTextSelectionMode();
            } else t = termView.mEmulator.getScreen().getTranscriptText();
        } catch (Throwable ignored) { }
        if (t == null || t.trim().isEmpty()) return;
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Root Guard", t.trim()));
        Tip.makeText(this, S(R.string.term_copied), Tip.LENGTH_SHORT).show();
    }

    private void selectAll() {
        try {
            int top = -termView.mEmulator.getScreen().getActiveTranscriptRows();
            selSet("mSelX1", 0); selSet("mSelY1", top);
            selSet("mSelX2", termView.mEmulator.mColumns - 1); selSet("mSelY2", termView.mEmulator.mRows - 1);
            selRender();
        } catch (Throwable ignored) { }
    }
    /** phím mũi tên khi đang chọn: kéo đầu cuối vùng chọn (←→ một ký tự, ↑↓ một dòng) */
    private boolean selMove(int dx, int dy) {
        if (termView == null || !termView.isSelectingText() || termView.mEmulator == null) return false;
        try {
            int cols = termView.mEmulator.mColumns, rows = termView.mEmulator.mRows;
            int top = -termView.mEmulator.getScreen().getActiveTranscriptRows();
            int x = selGet("mSelX2") + dx, y = selGet("mSelY2") + dy;
            if (x < 0) { if (y > top) { y--; x = cols - 1; } else x = 0; }
            if (x >= cols) { if (y < rows - 1) { y++; x = 0; } else x = cols - 1; }
            y = Math.max(top, Math.min(rows - 1, y));
            int y1 = selGet("mSelY1"), x1 = selGet("mSelX1");
            if (y < y1 || (y == y1 && x < x1)) return true;   // không kéo qua đầu vùng chọn
            selSet("mSelX2", x); selSet("mSelY2", y);
            selRender();
        } catch (Throwable ignored) { }
        return true;
    }

    private void writeBytes(byte[] b) { if (session != null && session.isRunning()) session.write(b, 0, b.length); }

    private void paintModifiers() {
        ctrlKey.setTextColor(termClient.ctrl ? Ui.RED : Ui.TEXT);
    }

    private void ensureSession() {
        if (session == null || !session.isRunning()) newSession();
    }

    /**
     * Shell root chạy bằng uid 0 nên app không giết được bằng tín hiệu: gửi Ctrl+C và exit qua terminal để chính shell
     * thoát, rồi mới đóng phiên (đóng pty cũng gửi SIGHUP cho shell).
     */
    private void endSession(TerminalSession s) {
        // Phiên chưa từng hiện ra màn hình (chưa ghé tab Terminal) thì chưa có tiến trình: PID = 0 nhưng isRunning() của Termux vẫn trả true.
        // finishIfRunning() khi đó gọi kill(0, SIGKILL) = giết cả nhóm tiến trình, tức chính app (văng khi mở cổng lần hai).
        if (s == null || !TermClient.killable(s.getPid())) return;
        if (s.isRunning()) {
            byte[] b = "\u0003\u0003\r exit\r exit\r".getBytes(StandardCharsets.UTF_8);
            try { s.write(b, 0, b.length); } catch (Exception ignored) { }
        }
        ui.postDelayed(() -> { if (TermClient.killable(s.getPid())) s.finishIfRunning(); }, 400);
    }

    private void newSession() {
        if (destroyed) return;
        ui.removeCallbacks(rootWatch);
        sessionRoot = false;
        termClient.ctrl = false;
        if (ctrlKey != null) paintModifiers();
        if (session != null) endSession(session);
        String home = getFilesDir().getAbsolutePath();
        // Bộ công cụ đi kèm (bash, nano, curl…): symlink files/bin -> nativeLibraryDir, giải nén terminfo… lần đầu.
        Tools.setup(this);
        Tools.dotfiles(this);
        java.util.List<String> envl = new java.util.ArrayList<>(java.util.Arrays.asList(
                "TERM=xterm-256color", "TMPDIR=" + getCacheDir().getAbsolutePath(), "LANG=C.UTF-8",
                "ANDROID_DATA=/data", "ANDROID_ROOT=/system"));
        envl.addAll(Tools.env(this));   // PATH=files/bin:/data/adb/ap/bin:/system/bin…, HOME, TERMINFO, GIT_*…
        String bash = Tools.hasBash(this) ? new File(Tools.bin(this), "bash").getAbsolutePath() : null;
        // Shell thường (không root, dùng thư mục app được): tệp rc do app viết lại mỗi phiên, nạp ~/.bashrc của người
        // dùng rồi thêm hàm rguard báo cần mở cổng (rguard thật nằm trong /data/adb, app không chạy được khi không root).
        File rgrc = new File(getFilesDir(), ".rg_norootrc");
        Tools.writeNoRootRc(rgrc, S(R.string.term_rguard_hint),
                Tools.motd("en".equals(Lang.current(this)), BuildConfigInfo.version(this), RgFiles.kv(this, "gate.txt").get("rg")));
        String shell = bash != null ? sq(bash) + " --rcfile " + sq(rgrc.getAbsolutePath()) + " -i"
                : "/system/bin/sh -i";
        // Shell root: KHÔNG dùng gì trong thư mục app (PATH files/bin, HOME, .bashrc… app ghi được, mã độc cùng uid
        // có thể cài sẵn). rguard (tệp của root trong module) dựng môi trường sạch từ nativeLibraryDir + base.apk.
        // Xoá môi trường của app ngay khi vào su, gọi bằng đường tuyệt đối.
        String clean = "/system/bin/env -i PATH=/data/adb/ap/bin:/system/bin:/system/xbin:/vendor/bin TERM=xterm-256color LANG=C.UTF-8";
        // su cũng được gọi với môi trường sạch: chính su/sh của su không thấy PATH/HOME của app
        String rootCmd = clean + " /system/bin/su -c " + (moduleAtLeast(2, 20)
                ? sq("exec " + clean + " /system/bin/sh /data/adb/modules/root_guard/bin/rg term "
                        + sq(getApplicationInfo().nativeLibraryDir))
                : sq("exec " + clean + " HOME=/ /system/bin/sh -i"));
        // Nội dung bắt đầu ở ĐẦU màn hình như Termux (hàng phím vẫn ở dưới). Có root (cổng mở) thì vào shell root.
        // Lời chào (đã nói rõ "không root") thay hai dòng báo; ẩn lời chào thì vẫn in hai dòng đó.
        // --no-pty: su của APatch mặc định đẻ thêm một "apd" đứng giữa để bơm chữ, RootGuardK coi mọi thứ dưới apd là script module nên
        // không cho đổi gì lúc bảo trì. Bản su không có lựa chọn này thì dùng như cũ.
        String script =
                "if " + clean + " /system/bin/su --no-pty -c true </dev/null >/dev/null 2>&1; then exec " + rootCmd.replace("/system/bin/su -c ", "/system/bin/su --no-pty -c ") + "; fi\n" +
                "if " + clean + " /system/bin/su -c true </dev/null >/dev/null 2>&1; then exec " + rootCmd + "; fi\n" +
                "if [ -n \"$RG_NOMOTD\" ] || [ -e \"$HOME/.hushlogin\" ] || [ ! -f \"$HOME/.rg_motd\" ]; then\n" +
                "echo " + sq(S(R.string.term_noroot1)) + "\n" +
                "echo " + sq(S(R.string.term_noroot2)) + "\nfi\n" +
                "export ENV=" + sq(rgrc.getAbsolutePath()) + "\n" +   // mksh đọc ENV; bash dùng --rcfile
                "exec " + shell;
        String[] env = envl.toArray(new String[0]);
        sessionStart = System.currentTimeMillis();
        termReady = false;
        ui.removeCallbacks(readyCheck);
        ui.removeCallbacks(readyTimeout);
        if (!pendingCmds.isEmpty()) ui.postDelayed(readyTimeout, READY_TIMEOUT_MS);
        final TerminalSession ns = new TerminalSession("/system/bin/sh", home, new String[]{"sh", "-c", script}, env, 3000, termClient);
        session = ns;
        termView.attachSession(ns);
        termView.requestFocus();
        paintTermBar();
        bg.execute(() -> {
            boolean r = Gate.hasRoot();
            ui.post(() -> {
                if (destroyed || session != ns) return;
                sessionRoot = r;
                if (r) { ui.postDelayed(rootWatch, ROOT_WATCH_MS); mirrorJob(); }
            });
        });
    }

    /** module Root Guard (theo gate.txt do rguard gửi) có phiên bản >= maj.min không */
    private boolean moduleAtLeast(int maj, int min) {
        String v = RgFiles.kv(this, "gate.txt").get("rg");
        if (v == null) return false;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("v?(\\d+)\\.(\\d+)").matcher(v);
        if (!m.find()) return false;
        int a = Integer.parseInt(m.group(1)), b = Integer.parseInt(m.group(2));
        return a > maj || (a == maj && b >= min);
    }

    @Override
    public void onOutput(TerminalSession s) {
        if (s != session) return;
        // chờ đầu ra lắng xuống rồi mới xem dòng con trỏ (tránh bắt nhầm giữa chừng)
        if (!termReady) { ui.removeCallbacks(readyCheck); ui.postDelayed(readyCheck, 200); }
        if (updWatch) { ui.removeCallbacks(updScan); ui.postDelayed(updScan, 400); }
    }

    /** shell đã in dấu nhắc chưa (root:~# hay $ ): rồi thì gửi lệnh đang chờ */
    private void checkReady() {
        if (destroyed || termReady || session == null || session.getEmulator() == null) return;
        com.termux.terminal.TerminalEmulator e = session.getEmulator();
        int row = e.getCursorRow();
        String line;
        try { line = e.getScreen().getSelectedText(0, row, e.mColumns, row); } catch (Exception x) { line = null; }
        if (TermClient.looksLikePrompt(line)) markReady();
    }

    @Override
    public void onJobTitle(TerminalSession s, String cmd) {
        if (destroyed || s != session || !sessionRoot || JobRunner.busy() || !Job.fits(cmd)) return;
        ui.removeCallbacks(hideStrip);
        JobRunner.reattach(cmd, true);
    }

    /**
     * Việc bấm từ trang cũng hiện trong Terminal: gõ "rguard job xem" (chỉ đọc tệp đầu ra của việc đang chạy). Chỉ khi terminal đang ở dấu nhắc
     * root trống, mỗi việc một lần (kể cả khi bạn đang ở trang khác), để không chen vào lệnh bạn đang gõ.
     */
    private void mirrorJob() {
        ui.removeCallbacks(mirrorTry);
        Job j = JobRunner.job;
        if (destroyed || j == null || !j.started || j.inTerm || session == null || !moduleAtLeast(2, 42)) return;
        if (j.running()) ui.postDelayed(mirrorTry, 1000);   // lúc này chưa chen vào được (đang có lệnh, chưa có root…): thử lại tới khi việc xong
        // việc vừa xong mà Terminal chưa kịp hiện: mở Terminal ra vẫn thấy đầu ra của nó
        else if (current != 1 || !moduleAtLeast(2, 43) || System.currentTimeMillis() - j.t1 > 600000L) return;
        if (!sessionRoot || !termReady || !pendingCmds.isEmpty() || session.getEmulator() == null) return;
        com.termux.terminal.TerminalEmulator e = session.getEmulator();
        if (e.isAlternateBufferActive()) return;
        String line;
        try { line = e.getScreen().getSelectedText(0, e.getCursorRow(), e.mColumns, e.getCursorRow()); } catch (Exception x) { return; }
        if (!TermClient.looksLikePrompt(line)) return;
        j.inTerm = true;
        ui.removeCallbacks(mirrorTry);
        writeBytes(" rguard job xem\r".getBytes(StandardCharsets.UTF_8));
    }

    private final Runnable mirrorTry = this::mirrorJob;

    /** Terminal mở lúc cổng còn đóng rồi cổng được mở ở nơi khác (nút APatch, Termux, dòng lệnh): shell vẫn không có root. Đang rảnh thì mở lại. */
    private void rootAgain() {
        if (session == null || sessionRoot || !termReady || System.currentTimeMillis() - sessionStart < 3000) return;
        final TerminalSession old = session;
        bg.execute(() -> {
            boolean r = Gate.hasRoot();
            ui.post(() -> {
                if (!r || destroyed || session != old || sessionRoot || session.getEmulator() == null || !pendingCmds.isEmpty()) return;
                com.termux.terminal.TerminalEmulator e = session.getEmulator();
                try {
                    if (!e.isAlternateBufferActive() && TermClient.looksLikePrompt(e.getScreen().getSelectedText(0, e.getCursorRow(), e.mColumns, e.getCursorRow()))) newSession();
                } catch (Exception ignored) { }
            });
        });
    }

    private void markReady() {
        termReady = true;
        ui.postDelayed(this::mirrorJob, 300);
        ui.removeCallbacks(readyTimeout);
        flushCmds();
        paintTermBar();
    }

    private void paintTermBar() {
        if (termBar == null) return;
        boolean starting = !termReady && !pendingCmds.isEmpty();
        termBarText.setText(S(starting ? R.string.term_starting : R.string.upd_found));
        termBarBtn.setVisibility(updAvail && !starting ? View.VISIBLE : View.GONE);
        termBar.setVisibility(starting || updAvail ? View.VISIBLE : View.GONE);
    }

    private void flushCmds() {
        if (!termReady || session == null || session.getEmulator() == null) return;
        for (String c : pendingCmds) {
            byte[] b = ("\u0015" + c + "\r").getBytes(StandardCharsets.UTF_8);   // Ctrl+U: bỏ chữ đang gõ dở trước lệnh
            session.write(b, 0, b.length);
        }
        pendingCmds.clear();
        paintTermBar();
    }

    /** đặt chuỗi trong nháy đơn cho sh */
    private static String sq(String s) { return "'" + s.replace("'", "'\\''") + "'"; }

    /** Gõ lệnh vào terminal (như người dùng tự gõ) rồi chuyển sang tab Terminal. */
    /** module có rguard job (v2.38+): việc không cần gõ phím chạy ngay tại trang */
    static boolean jobReady(String rg) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("v?(\\d{1,4})\\.(\\d{1,4}).*").matcher(rg == null ? "" : rg);
        if (!m.matches()) return false;
        int x = Integer.parseInt(m.group(1));
        return x > 2 || x == 2 && Integer.parseInt(m.group(2)) >= 38;
    }

    /** nhiều việc nối nhau "a ; b" (đều chạy được tại trang): chạy lần lượt */
    private final java.util.ArrayDeque<String> nextJobs = new java.util.ArrayDeque<>();

    private void runInTerm(String cmd) {
        if (cmd.contains(" ; ")) {
            List<String> l = new ArrayList<>();
            boolean all = jobReady(RgFiles.kv(this, "gate.txt").get("rg")) && !JobRunner.busy();
            for (String c : cmd.split(" ; ")) if (!c.equals("true")) { l.add(c); all &= Job.fits(c); }
            if (all && !l.isEmpty()) { nextJobs.clear(); nextJobs.addAll(l.subList(1, l.size())); startJob(l.get(0)); return; }
        }
        if (!Fs.hasControl(cmd) && Job.fits(cmd) && jobReady(RgFiles.kv(this, "gate.txt").get("rg"))) startJob(cmd); else typeAndRun(cmd);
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
            case "dev": case "av": case "mod": return 2;
            case "upd": return 0;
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
            mirrorJob();
        } else { shownJob = j; refreshAll(); }   // việc mới, hoặc vừa đóng thẻ kết quả
        paintStrip();
    }

    private AlertDialog swapDlg;

    /** Android luôn đóng app khi thay APK của chính nó: nói trước, để không ai tưởng app văng */
    private void swapNote() {
        try {
            swapDlg = new AlertDialog.Builder(this).setTitle(R.string.swap_t).setMessage(R.string.swap_d).setPositiveButton(android.R.string.ok, null).show();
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
            @Override public void openTerminal() { if (jobSheet != null) jobSheet.dismiss(); show(1); }
            @Override public void closeJob() { if (jobSheet != null) jobSheet.dismiss(); JobRunner.clear(); }
            @Override public void sendLog() { sendLogDialog(); }
            @Override public void sendKpm() { kernelDialog(); }
            @Override public int kpmHow() { return MainActivity.this.kpmHow(RgFiles.kv(MainActivity.this, "gate.txt").get("kpm")); }
            @Override public void manageApp(String pkg) { new AppManager(MainActivity.this, MainActivity.this::refreshAll).open(pkg); }
            @Override public void secureShow(AlertDialog d) { secure(d).show(); }
        }, this::goJob);
    }

    private void typeAndRun(String cmd) {
        // tên tệp có ký tự điều khiển (Ctrl+C, Enter giấu trong tên) sẽ thành phím bấm trong terminal root: không gõ
        if (Fs.hasControl(cmd)) {
            Tip.makeText(this, S(R.string.term_bad_name), Tip.LENGTH_LONG).show();
            return;
        }
        show(1);
        ensureSession();
        if (termReady && termBusy()) {
            // lệnh khác đang chạy (có thể đang chờ gõ PIN, y/n): gõ chồng vào là hỏng cả hai
            secure(new AlertDialog.Builder(this).setTitle(S(R.string.term_busy_title)).setMessage(S(R.string.term_busy_msg, cmd))
                    .setPositiveButton(S(R.string.term_busy_stop), (x, y) -> { writeBytes(new byte[]{3}); queueCmd(cmd); })
                    .setNeutralButton(S(R.string.term_busy_wait), (x, y) -> queueCmd(cmd))
                    .setNegativeButton(S(R.string.btn_cancel), null).create()).show();
            return;
        }
        pendingCmds.add(cmd);
        // phiên mới: shell (rguard term dựng môi trường) chưa in dấu nhắc thì xếp hàng, gửi khi sẵn sàng (hoặc sau 15 giây)
        if (termReady) flushCmds();
        else {
            ui.removeCallbacks(readyTimeout);
            ui.postDelayed(readyTimeout, READY_TIMEOUT_MS);
            paintTermBar();
            termView.postDelayed(this::checkReady, 300);
        }
    }

    /** chờ dấu nhắc rồi mới gửi (không đặt giờ hết hạn: lệnh trước có thể chạy lâu) */
    private void queueCmd(String cmd) {
        pendingCmds.add(cmd);
        termReady = false;
        ui.removeCallbacks(readyTimeout);
        paintTermBar();
        ui.postDelayed(this::checkReady, 500);
    }

    /** có lệnh đang chạy (dòng con trỏ không phải dấu nhắc, kể cả dấu nhắc đang gõ dở chữ) */
    private boolean termBusy() {
        if (session == null || session.getEmulator() == null) return false;
        com.termux.terminal.TerminalEmulator e = session.getEmulator();
        if (e.isAlternateBufferActive()) return true;   // vim, nano, htop…
        try {
            int row = e.getCursorRow();
            return !TermClient.hasPrompt(e.getScreen().getSelectedText(0, row, e.mColumns, row));
        } catch (Exception x) { return false; }
    }

    /** dán chữ (đường dẫn từ tab Tệp) vào chỗ con trỏ terminal, không Enter */
    private void typeInTerm(String text) {
        show(1);
        ensureSession();
        pasteWhenReady(session, text, 0);
    }

    /** phiên đang khởi động (rguard term dựng môi trường): chờ dấu nhắc rồi mới dán, tối đa ~15 giây */
    private void pasteWhenReady(TerminalSession s, String text, int tries) {
        if (destroyed || s != session || s == null) return;
        if (s.getEmulator() != null && (termReady || tries >= 50)) { s.getEmulator().paste(text); return; }
        ui.postDelayed(() -> pasteWhenReady(s, text, tries + 1), 300);
    }

    @Override
    public void onSessionEnded(TerminalSession s) {
        if (destroyed || s != session) return;
        sessionRoot = false;
        ui.removeCallbacks(rootWatch);
        // phiên chết ngay sau khi mở (lỗi khởi động): không tự mở lại, tránh vòng lặp
        if (System.currentTimeMillis() - sessionStart < 3000) return;
        ui.post(() -> { if (!destroyed && s == session && current == 1) newSession(); });
    }

    // =================== MODULE ===================
    private View buildModules() {
        ScrollView sv = new ScrollView(this);
        moduleCol = Ui.col(this);
        moduleCol.setPadding(0, Ui.px(this, 6), 0, Ui.px(this, 16));
        sv.addView(moduleCol);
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

        moduleCol.addView(Ui.section(this, S(R.string.mod_title)));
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
        nt.setText(S(n == 0 ? R.string.mod_none : R.string.mod_hint));
        moduleCol.addView(nt);
    }

    /** trình quản lý app (nếu bản app có): quét/theo dõi app */
    static final String APPS_ACTION = "io.github.kduyxqlc.rootguard.APPS";

    // =================== NHẬT KÝ ===================
    private View buildLog() {
        LinearLayout col = Ui.col(this);
        logScroll = new ScrollView(this);
        logText = Ui.text(this, 12, Ui.TEXT);
        logText.setTypeface(Typeface.MONOSPACE);
        logText.setTextIsSelectable(true);
        int p = Ui.px(this, 12);
        logText.setPadding(p, p, p, p);
        logScroll.addView(logText);
        col.addView(logScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout row = new LinearLayout(this);
        row.setPadding(p, Ui.px(this, 8), p, Ui.px(this, 8));
        Button a = Ui.secondary(this, "Root Guard");
        Button b = Ui.secondary(this, "RootGuardK");
        logTabs = new Button[]{a, b};
        Button v = Ui.primary(this, S(R.string.btn_verify_log));
        a.setOnClickListener(x -> { logShowKpm = false; fillLog(); });
        b.setOnClickListener(x -> { logShowKpm = true; fillLog(); });
        v.setOnClickListener(x -> runInTerm("rguard log verify"));
        for (Button btn : new Button[]{a, b, v}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1);
            lp.setMargins(Ui.px(this, 3), 0, Ui.px(this, 3), 0);
            row.addView(btn, lp);
        }
        col.addView(row);
        return col;
    }

    /** sang tab Tệp kèm lời nhắc phải làm gì ở đó */
    private void toFiles(int hint) {
        show(PAGE_FILES);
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
            if (!ask) askUpdate();
            refreshAll();
            Tip.makeText(this, S(ask ? R.string.adv_ask_off : R.string.adv_ask_on), Tip.LENGTH_LONG).show();
        });
        avItem(labels, acts, R.string.adv_tests, this::testMenu);
        if (verOf(TOOLS_PKG) != null) avItem(labels, acts, R.string.adv_term, () -> show(1));   // chưa có Tools thì Terminal nằm ở thanh dưới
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

    // Cài đặt › Công cụ (quét virus, soát tệp nằm ở tab Kiểm tra)
    private void addQuickGrid() {
        String[] labels = {S(R.string.q_apps), S(R.string.net_btn_firewall), S(R.string.q_cm), S(R.string.q_pkg)};
        Runnable[] acts = {
                () -> new AppManager(this, this::refreshAll).open(),
                () -> NetUi.firewall(this),
                () -> CamMicUi.show(this, this::runInTerm),
                () -> PkgUi.show(this, this::runInTerm)};
        LinearLayout c = Ui.card(this);
        c.addView(Ui.title(this, S(R.string.quick_title), 16));
        for (int i = 0; i < labels.length; i += 2) {
            Button a = Ui.secondary(this, labels[i]);
            final Runnable ra = acts[i];
            a.setOnClickListener(v -> ra.run());
            Button b = Ui.secondary(this, labels[i + 1]);
            final Runnable rb = acts[i + 1];
            b.setOnClickListener(v -> rb.run());
            c.addView(row2(a, b, i == 0 ? 10 : 8));
        }
        cardInto().addView(c, Ui.cardLp(this));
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
        c.setOnClickListener(v -> show(3));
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
