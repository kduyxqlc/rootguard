package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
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
    private ScrollView logScroll;
    private boolean logShowKpm;
    private Button[] logTabs;
    private boolean destroyed;
    // phiên terminal có root không (kiểm sau khi mở phiên); có thì theo dõi để đóng khi cổng đóng
    private boolean sessionRoot;
    private long sessionStart;
    private final java.util.ArrayList<String> pendingCmds = new java.util.ArrayList<>();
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
                        localGateAt = System.currentTimeMillis();
                        newSession();
                        refreshAll();
                    } else ui.postDelayed(rootWatch, ROOT_WATCH_MS);
                });
            });
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        final long createAt = android.os.SystemClock.uptimeMillis();
        super.onCreate(b);
        App.installCrashHandler(this);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.CARD);
        NoteReceiver.ensureChannel(this);
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);

        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.BG);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        pages = new View[]{buildHome(), buildTerm(), buildModules(), buildLog()};
        for (View p : pages) content.addView(p);

        // thanh điều hướng dưới
        LinearLayout nav = new LinearLayout(this);
        nav.setBackgroundColor(Ui.CARD);
        String[] names = {"Trang chủ", "Terminal", "Module", "Nhật ký"};
        int[] icons = {R.drawable.ic_nav_home, R.drawable.ic_nav_term, R.drawable.ic_nav_module, R.drawable.ic_nav_log};
        navItems = new LinearLayout[names.length];
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            LinearLayout it = Ui.col(this);
            it.setGravity(Gravity.CENTER);
            it.setPadding(0, Ui.px(this, 8), 0, Ui.px(this, 8));
            ImageView ic = new ImageView(this);
            ic.setImageResource(icons[i]);
            it.addView(ic, new LinearLayout.LayoutParams(Ui.px(this, 24), Ui.px(this, 24)));
            TextView t = Ui.text(this, 12, Ui.DIM);
            t.setText(names[i]);
            t.setGravity(Gravity.CENTER);
            it.addView(t);
            it.setOnClickListener(v -> show(idx));
            nav.addView(it, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            navItems[i] = it;
        }
        root.addView(nav);
        setContentView(root);
        show(0);
        // thời gian khởi động cho báo lỗi: tới khi khung hình đầu được dựng
        root.post(() -> App.recordStartup(this, createAt));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAll();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        ui.removeCallbacksAndMessages(null);
        TerminalSession s = session;
        session = null;
        sessionRoot = false;
        endSession(s);
        bg.shutdownNow();
        super.onDestroy();
    }

    private void show(int idx) {
        if (pad != null) closePad();   // bấm thanh dưới khi đang nhập PIN: huỷ màn PIN, không để nó che trang mới
        current = idx;
        for (int i = 0; i < pages.length; i++) pages[i].setVisibility(i == idx ? View.VISIBLE : View.GONE);
        for (int i = 0; i < navItems.length; i++) {
            int c = i == idx ? Ui.RED : Ui.DIM;
            ((ImageView) navItems[i].getChildAt(0)).setImageTintList(ColorStateList.valueOf(c));
            ((TextView) navItems[i].getChildAt(1)).setTextColor(c);
        }
        if (idx == 1) { ensureSession(); termView.requestFocus(); }
        if (idx == 2) fillModules();
        if (idx == 3) fillLog();
    }

    private void refreshAll() {
        fillHome();
        fillModules();
        fillLog();
    }

    // =================== TRANG CHỦ ===================
    private View buildHome() {
        LinearLayout page = Ui.col(this);
        ScrollView sv = new ScrollView(this);
        homeCol = Ui.col(this);
        homeCol.setPadding(0, 0, 0, Ui.px(this, 16));
        sv.addView(homeCol);
        page.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        // hàng nút chức năng: ở dưới, gần ngón tay
        LinearLayout actions = new LinearLayout(this);
        int p = Ui.px(this, 8);   // + lề nút 4dp = 12dp, thẳng mép với các thẻ
        actions.setPadding(p, Ui.px(this, 8), p, Ui.px(this, 8));
        Button check = Ui.primary(this, "Kiểm tra ngay");
        check.setOnClickListener(v -> runInTerm("rguard check"));
        Button drill = Ui.secondary(this, "Diễn tập");
        drill.setOnClickListener(v -> runInTerm("rguard test redteam"));
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, Ui.px(this, 48), 1);
        a.setMargins(Ui.px(this, 4), 0, Ui.px(this, 4), 0);
        actions.addView(check, a);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, Ui.px(this, 48), 1);
        b2.setMargins(Ui.px(this, 4), 0, Ui.px(this, 4), 0);
        actions.addView(drill, b2);
        page.addView(actions);
        return page;
    }

    private void fillHome() {
        homeCol.removeAllViews();
        Map<String, String> g = RgFiles.kv(this, "gate.txt");
        String st0 = RgFiles.read(this, "status.txt");
        final String st = st0 != null && st0.contains(" nguy hiểm, ") ? st0 : null; // tệp rỗng/hỏng: coi như chưa kiểm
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
        TextView ver = Ui.text(this, 13, Ui.DIM);
        String rg = g.get("rg"), kpm = g.get("kpm");
        ver.setText((rg != null && !rg.isEmpty() ? "Module " + rg : "Module: chưa kết nối")
                + (kpm != null && !kpm.isEmpty() ? " · KPM " + kpm : " · KPM chưa nạp")
                + " · App " + BuildConfigInfo.version(this));
        ht.addView(ver);
        head.addView(ht);
        homeCol.addView(head);

        if (st == null && g.isEmpty()) {
            LinearLayout c = Ui.card(this);
            c.addView(Ui.title(this, "Chưa kết nối với Root Guard", 17));
            TextView t = Ui.text(this, 14, Ui.DIM);
            t.setText("1. Cài module Root Guard v2.18 trở lên và nạp RootGuardK 0.15+.\n"
                    + "2. APatch › Siêu người dùng › bật Root Guard.\n"
                    + "3. Gõ maint trong Control, mở cổng root, vào tab Terminal gõ: rguard app link\n"
                    + "4. Gõ seal + dong. Từ giờ mở cổng ngay trong app bằng PIN.");
            t.setPadding(0, Ui.px(this, 8), 0, 0);
            c.addView(t);
            homeCol.addView(c, Ui.cardLp(this));
            addDiagCard();
            return;
        }

        // thẻ trạng thái lớn
        int high = 0, warn = 0;
        if (st != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+) nguy hiểm, (\\d+) chú ý").matcher(st);
            if (m.find()) { high = Integer.parseInt(m.group(1)); warn = Integer.parseInt(m.group(2)); }
        }
        int color = st == null ? Ui.DIM : high > 0 ? Ui.RED : warn > 0 ? Ui.WARN : Ui.OK;
        LinearLayout sc = Ui.card(this);
        sc.setBackground(Ui.round(this, Ui.CARD, 16));
        TextView big = Ui.title(this, st == null ? "Chưa kiểm tra" : high > 0 ? "✖  NGUY HIỂM" : warn > 0 ? "⚠  CẦN XEM" : "✔  AN TOÀN", 24);
        big.setTextColor(color);
        sc.addView(big);
        TextView sum = Ui.text(this, 15, Ui.TEXT);
        sum.setText(st == null ? "Bấm Kiểm tra ngay (cần cổng root đang mở)." : high + " nguy hiểm · " + warn + " chú ý"
                + (stf.isFile() ? "\nKiểm tra lúc " + DateFormat.format("HH:mm dd/MM", stf.lastModified()) : ""));
        sum.setPadding(0, Ui.px(this, 6), 0, 0);
        sc.addView(sum);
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
        TextView gt = Ui.title(this, "open".equals(state) ? "🔓  Cổng root: MỞ" : "closed".equals(state) ? "🔒  Cổng root: ĐÓNG" : "Cổng root: chưa bật", 18);
        gt.setTextColor("open".equals(state) ? Ui.WARN : Ui.TEXT);
        gc.addView(gt);
        TextView gd = Ui.text(this, 13, Ui.DIM);
        String mode = g.getOrDefault("mode", "pin");
        String maint = g.getOrDefault("maint", "");
        gd.setText(("open".equals(state) ? "Còn khoảng " + secs(left) + ". " : "")
                + "Chế độ: " + modeName(mode)
                + (maint.startsWith("MO") ? "\nBảo trì: ĐANG MỞ" : maint.startsWith("KHOA") ? "\nBảo trì: đóng" : "")
                + ("1".equals(g.get("linked")) ? "" : "\nApp chưa link vào cổng: mở cổng ở WebUI, rồi gõ rguard app link"));
        gd.setPadding(0, Ui.px(this, 4), 0, Ui.px(this, 10));
        gc.addView(gd);
        LinearLayout gb = new LinearLayout(this);
        if (!"off".equals(state)) {
            boolean isOpen = "open".equals(state);
            // cổng đang mở: nút nổi bật là Đóng cổng
            Button open = isOpen ? Ui.secondary(this, "Mở lại bằng PIN") : Ui.primary(this, "Mở bằng PIN");
            open.setOnClickListener(v -> pinDialog(mode));
            gb.addView(open, new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1));
            Button close = isOpen ? Ui.primary(this, "Đóng cổng") : Ui.secondary(this, "Đóng cổng");
            close.setOnClickListener(v -> bg.execute(() -> {
                Gate.close();
                ui.post(() -> {
                    if (destroyed) return;
                    localGate = "closed";
                    localGateAt = System.currentTimeMillis();
                    if (session != null) newSession();
                    refreshAll();
                });
            }));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1);
            cl.setMargins(Ui.px(this, 8), 0, 0, 0);
            if (isOpen) gb.addView(close, cl);   // cổng đang đóng: chỉ cần nút mở
        } else {
            TextView off = Ui.text(this, 13, Ui.DIM);
            off.setText("Bật cổng root để Termux/adb/app chỉ có root khi bạn nhập PIN: rguard sugate setup");
            gb.addView(off);
        }
        gc.addView(gb);
        homeCol.addView(gc, Ui.cardLp(this));

        // cảnh báo
        if (st != null) {
            LinearLayout wc = Ui.card(this);
            wc.addView(Ui.title(this, "Cần chú ý", 16));
            int n = 0;
            for (String line : st.split("\n")) {
                boolean h = line.startsWith("[NGUY HIỂM]"), w = line.startsWith("[CHÚ Ý]");
                if (!h && !w) continue;
                n++;
                TextView t = Ui.text(this, 14, Ui.TEXT);
                t.setText((h ? "✖ " : "⚠ ") + line.substring(line.indexOf(']') + 1).trim());
                t.setTextColor(h ? Ui.RED : Ui.TEXT);
                t.setPadding(0, Ui.px(this, 8), 0, 0);
                wc.addView(t);
            }
            if (n == 0) {
                TextView t = Ui.text(this, 14, Ui.DIM);
                t.setText("Không có gì cần xử lý.");
                t.setPadding(0, Ui.px(this, 8), 0, 0);
                wc.addView(t);
            }
            Button full = Ui.secondary(this, "Xem báo cáo đầy đủ");
            full.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Báo cáo rguard check").setMessage(st)
                    .setPositiveButton("Đóng", null).show());
            LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(this, 44));
            fl.setMargins(0, Ui.px(this, 12), 0, 0);
            wc.addView(full, fl);
            homeCol.addView(wc, Ui.cardLp(this));
        }
        addDiagCard();
    }

    // ---------- báo lỗi / chẩn đoán (cuối Trang chủ, ít nổi bật) ----------
    private void addDiagCard() {
        LinearLayout c = Ui.card(this);
        c.addView(Ui.title(this, "Báo lỗi / chẩn đoán", 16));
        TextView t = Ui.text(this, 13, Ui.DIM);
        Report.Parsed p = Report.parse(RgFiles.read(this, "selftest.txt"));
        t.setText(p.sums.isEmpty()
                ? "Test toàn bộ chạy mọi bài diễn tập và đo hiệu năng (vài phút, cần cổng root đang mở), rồi gửi log cho nhà phát triển."
                : "Lần test gần nhất" + (p.when != null ? " " + p.when : "") + ": " + p.ok() + " đạt, " + p.bad() + " trượt"
                        + (p.total != null ? " · " + p.total : ""));
        t.setPadding(0, Ui.px(this, 4), 0, Ui.px(this, 10));
        c.addView(t);
        LinearLayout r1 = new LinearLayout(this);
        Button all = Ui.secondary(this, "Test toàn bộ");
        all.setOnClickListener(v -> runInTerm("rguard selftest"));
        Button copy = Ui.secondary(this, "Sao chép log");
        copy.setOnClickListener(v -> copyLog());
        r1.addView(all, new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1));
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1);
        l2.setMargins(Ui.px(this, 8), 0, 0, 0);
        r1.addView(copy, l2);
        c.addView(r1);
        Button gh = Ui.secondary(this, "Báo lỗi trên GitHub");
        gh.setOnClickListener(v -> issueDialog());
        LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(this, 44));
        l3.setMargins(0, Ui.px(this, 8), 0, 0);
        c.addView(gh, l3);
        homeCol.addView(c, Ui.cardLp(this));
    }

    /** phần thêm của app vào log (chỉ ở máy, khi sao chép) */
    private String appSection() {
        String st = App.lastStartup(this), cr = App.crash(this);
        return "\n### app\nphiên bản: " + BuildConfigInfo.version(this) + "\nkhởi động: " + (st != null ? st : "?")
                + "\nvăng gần nhất: " + (cr != null && !cr.trim().isEmpty() ? "\n" + cr.trim() : "không có") + "\n";
    }

    private void copyLog() {
        String t = RgFiles.read(this, "selftest.txt");
        if (t == null || t.isEmpty()) {
            android.widget.Toast.makeText(this, "Chưa có log: bấm Test toàn bộ (cần cổng root đang mở)", android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        t = t + appSection();
        android.content.ClipboardManager cm = getSystemService(android.content.ClipboardManager.class);
        cm.setPrimaryClip(android.content.ClipData.newPlainText("Root Guard selftest", t));
        android.widget.Toast.makeText(this, "Đã sao chép log (" + t.length() + " ký tự).", android.widget.Toast.LENGTH_LONG).show();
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
        if (log != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("RootGuard_test_[0-9_]+\\.txt").matcher(log);
            if (m.find()) i.logName = m.group();
        }
        return i;
    }

    /** Xem trước đúng nội dung sẽ đăng CÔNG KHAI, rồi mới mở trình duyệt. */
    AlertDialog issueDialog() {
        Report.Info info = reportInfo();
        Report.Parsed p = Report.parse(RgFiles.read(this, "selftest.txt"));
        final String title = Report.title(info, p), body = Report.fitBody(info, p);
        LinearLayout col = Ui.col(this);
        int pad = Ui.px(this, 20);
        col.setPadding(pad, Ui.px(this, 8), pad, 0);
        TextView warn = Ui.text(this, 14, Ui.WARN);
        warn.setText("Issue trên GitHub là CÔNG KHAI: ai cũng đọc được. Nội dung dưới đây đã lọc tên app, đường dẫn, "
                + "IP/MAC, số máy và mã; xem lại trước khi gửi. Cần tài khoản GitHub. Không bao giờ dán PIN, superkey hay mã 6 số.");
        col.addView(warn);
        TextView pre = Ui.text(this, 12, Ui.TEXT);
        pre.setTypeface(Typeface.MONOSPACE);
        pre.setTextIsSelectable(true);
        pre.setText("Tiêu đề: " + title + "\n\n" + body);
        pre.setPadding(Ui.px(this, 10), Ui.px(this, 10), Ui.px(this, 10), Ui.px(this, 10));
        pre.setBackground(Ui.round(this, Ui.CARD2, 8));
        ScrollView sv = new ScrollView(this);
        sv.addView(pre);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(this, 340));
        sl.setMargins(0, Ui.px(this, 12), 0, 0);
        col.addView(sv, sl);
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Báo lỗi trên GitHub").setView(col)
                .setNegativeButton("Huỷ", null)
                .setPositiveButton("Mở GitHub", (x, y) -> {
                    android.content.Intent it = new android.content.Intent(android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(Report.url(title, body)));
                    try {
                        startActivity(it);
                    } catch (android.content.ActivityNotFoundException e) {
                        android.widget.Toast.makeText(this, "Không có trình duyệt để mở GitHub.", android.widget.Toast.LENGTH_LONG).show();
                    }
                }).create();
        d.show();
        return d;
    }

    private static long parseLong(String s) {
        try { return Long.parseLong(s.trim()); } catch (Exception e) { return 0; }
    }

    private static String secs(String s) {
        try {
            int v = Integer.parseInt(s);
            return v >= 60 ? (v / 60) + " phút" : v + " giây";
        } catch (Exception e) {
            return "?";
        }
    }

    private static String modeName(String m) {
        return "pin+totp".equals(m) ? "PIN + mã 6 số" : "totp".equals(m) ? "mã 6 số (Aegis)" : "PIN";
    }

    // ---------- màn nhập PIN (giống WebUI; chưa chặn chụp màn hình: để review) ----------
    private PinPad pad;

    private void pinDialog(String mode) {
        if (pad != null) return;
        pad = new PinPad(this, mode, new PinPad.Listener() {
            @Override public void onSubmit(char[] pin, String code, int minutes, PinPad p) {
                final char[] pc = pin == null ? null : pin.clone();
                bg.execute(() -> {
                    Gate.Result r = Gate.unlock(pc, code, minutes);
                    if (pc != null) java.util.Arrays.fill(pc, '\0');
                    if (r == Gate.Result.OPENED) Gate.syncAsRoot();
                    ui.post(() -> {
                        if (destroyed) return;
                        if (r == Gate.Result.OPENED) {
                            localGate = "open";
                            localGateAt = System.currentTimeMillis();
                            localOpenUntil = localGateAt + minutes * 60000L;
                            closePad(); newSession(); refreshAll();
                            return;
                        }
                        if (pad == null) return;
                        switch (r) {
                            case NOT_READY: p.showError("RootGuardK chưa nạp cấu hình cổng. Thử lại sau ít giây."); break;
                            case WRONG: p.showError("Sai mã. Sai 5 lần khoá 5 phút, sai 10 lần khoá tới khi khởi động lại."); break;
                            case LOCKED_TEMP: p.showError("Đang tạm khoá do nhập sai nhiều lần. Thử lại sau ít phút."); break;
                            case LOCKED_BOOT: p.showError("Cổng đã khoá tới lần khởi động sau (sai 10 lần)."); break;
                            case NOT_SET: p.showError("Cổng root chưa cài: rguard sugate setup."); break;
                            default: p.showError("Không gửi được: cần RootGuardK 0.15+ đang nạp và đã chạy rguard app link.");
                        }
                    });
                });
            }
            @Override public void onCancel() { closePad(); }
        });
        content.addView(pad, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void closePad() {
        if (pad == null) return;
        pad.wipe();
        content.removeView(pad);
        pad = null;
    }

    @Override
    public void onBackPressed() {
        if (pad != null) { closePad(); return; }
        if (current != 0) { show(0); return; }
        super.onBackPressed();
    }

    // =================== TERMINAL ===================
    private View buildTerm() {
        LinearLayout col = Ui.col(this);
        int ts = (int) (12 * getResources().getDisplayMetrics().scaledDensity);
        termClient = new TermClient(this, this, ts);
        termView = new TerminalView(this, null);
        termView.setTerminalViewClient(termClient);
        termView.setTextSize(ts);
        termView.setTypeface(Typeface.MONOSPACE);
        termView.setFocusable(true);
        termView.setFocusableInTouchMode(true);
        termView.setBackgroundColor(Color.BLACK);
        termClient.view = termView;
        termClient.onModifiersChanged = this::paintModifiers;
        termClient.onEmulatorReady = () -> termView.post(this::flushCmds);
        col.addView(termView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        // lệnh nhanh (ngay trên hàng phím)
        HorizontalScrollView qs = new HorizontalScrollView(this);
        qs.setHorizontalScrollBarEnabled(false);
        qs.setBackgroundColor(Ui.BG);
        LinearLayout q = new LinearLayout(this);
        q.setPadding(Ui.px(this, 6), Ui.px(this, 6), Ui.px(this, 6), Ui.px(this, 6));
        qs.addView(q);
        String[][] quick = {{"check", "rguard check"}, {"kpm log", "rguard kpm log"}, {"log verify", "rguard log verify"},
                {"redteam", "rguard test redteam"}, {"suwatch", "rguard suwatch"}, {"app sync", "rguard app sync"},
                {"help", "rguard help"}, {"clear", "clear"}};
        for (String[] k : quick) {
            Button b = Ui.chip(this, k[0]);
            b.setOnClickListener(v -> runInTerm(k[1]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(Ui.px(this, 3), 0, Ui.px(this, 3), 0);
            q.addView(b, lp);
        }
        col.addView(qs);

        // hàng phím: chỉ những phím người dùng cần (Dừng = Ctrl+C, Dán, Enter cho người không quen gõ lệnh)
        LinearLayout keys = new LinearLayout(this);
        keys.setBackgroundColor(Ui.CARD);
        key(keys, "Dừng", v -> writeBytes(new byte[]{3})).setTextColor(Ui.RED);
        ctrlKey = key(keys, "CTRL", v -> { termClient.ctrl = !termClient.ctrl; paintModifiers(); });
        key(keys, "TAB", v -> termView.handleKeyCode(KeyEvent.KEYCODE_TAB, 0));
        key(keys, "←", v -> termView.handleKeyCode(KeyEvent.KEYCODE_DPAD_LEFT, 0));
        key(keys, "↑", v -> termView.handleKeyCode(KeyEvent.KEYCODE_DPAD_UP, 0));
        key(keys, "↓", v -> termView.handleKeyCode(KeyEvent.KEYCODE_DPAD_DOWN, 0));
        key(keys, "→", v -> termView.handleKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT, 0));
        key(keys, "Dán", v -> termClient.onPasteTextFromClipboard(session));
        key(keys, "Enter", v -> writeBytes(new byte[]{13})).setTextColor(Ui.RED);
        col.addView(keys);
        return col;
    }

    private Button key(LinearLayout row, String label, View.OnClickListener l) {
        Button k = new Button(this);
        k.setText(label);
        k.setAllCaps(false);
        k.setTextColor(Ui.TEXT);
        k.setTextSize(13);
        k.setBackgroundColor(Color.TRANSPARENT);
        k.setMinWidth(0);
        k.setMinimumWidth(0);
        k.setMinHeight(0);
        k.setMinimumHeight(0);
        if (label.length() == 1) k.setTextSize(18);   // mũi tên ở 13sp quá nhỏ
        k.setPadding(0, 0, 0, 0);
        k.setOnClickListener(v -> {
            if (session == null || session.getEmulator() == null) return;
            l.onClick(v);
            if (v != ctrlKey && termClient.ctrl) { termClient.ctrl = false; paintModifiers(); }
        });
        row.addView(k, new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1));
        return k;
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
        if (s == null) return;
        if (s.isRunning()) {
            byte[] b = "\u0003\u0003\r exit\r exit\r".getBytes(StandardCharsets.UTF_8);
            try { s.write(b, 0, b.length); } catch (Exception ignored) { }
        }
        ui.postDelayed(s::finishIfRunning, 400);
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
        String shell = bash != null ? sq(bash) + " -i" : "/system/bin/sh";
        // Shell root: KHÔNG dùng gì trong thư mục app (PATH files/bin, HOME, .bashrc… app ghi được, mã độc cùng uid
        // có thể cài sẵn). rguard (tệp của root trong module) dựng môi trường sạch từ nativeLibraryDir + base.apk.
        // Xoá môi trường của app ngay khi vào su, gọi bằng đường tuyệt đối.
        String clean = "/system/bin/env -i PATH=/data/adb/ap/bin:/system/bin:/system/xbin:/vendor/bin TERM=xterm-256color LANG=C.UTF-8";
        // su cũng được gọi với môi trường sạch: chính su/sh của su không thấy PATH/HOME của app
        String rootCmd = clean + " /system/bin/su -c " + (moduleAtLeast(2, 20)
                ? sq("exec " + clean + " /system/bin/sh /data/adb/modules/root_guard/bin/rg term "
                        + sq(getApplicationInfo().nativeLibraryDir))
                : sq("exec " + clean + " HOME=/ /system/bin/sh -i"));
        // Dòng trống đầu phiên đẩy dấu nhắc xuống sát hàng phím. Có root (cổng mở) thì vào shell root.
        String script =
                "i=0; while [ $i -lt 120 ]; do echo; i=$((i+1)); done\n" +
                "if " + clean + " /system/bin/su -c true </dev/null >/dev/null 2>&1; then exec " + rootCmd + "; fi\n" +
                "echo 'Chưa có root: cổng root đang đóng (mở ở Trang chủ › Mở bằng PIN),'\n" +
                "echo 'hoặc Root Guard chưa được cấp root trong APatch.'\n" +
                "exec " + shell;
        String[] env = envl.toArray(new String[0]);
        sessionStart = System.currentTimeMillis();
        final TerminalSession ns = new TerminalSession("/system/bin/sh", home, new String[]{"sh", "-c", script}, env, 3000, termClient);
        session = ns;
        termView.attachSession(ns);
        termView.requestFocus();
        bg.execute(() -> {
            boolean r = Gate.hasRoot();
            ui.post(() -> {
                if (destroyed || session != ns) return;
                sessionRoot = r;
                if (r) ui.postDelayed(rootWatch, ROOT_WATCH_MS);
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

    private void flushCmds() {
        if (session == null || session.getEmulator() == null) return;
        for (String c : pendingCmds) {
            byte[] b = (c + "\r").getBytes(StandardCharsets.UTF_8);
            session.write(b, 0, b.length);
        }
        pendingCmds.clear();
    }

    /** đặt chuỗi trong nháy đơn cho sh */
    private static String sq(String s) { return "'" + s.replace("'", "'\\''") + "'"; }

    /** Gõ lệnh vào terminal (như người dùng tự gõ) rồi chuyển sang tab Terminal. */
    private void runInTerm(String cmd) {
        show(1);
        ensureSession();
        pendingCmds.add(cmd);
        // terminal chỉ chạy shell sau khi có kích thước; chưa sẵn sàng thì chờ onEmulatorSet
        termView.postDelayed(this::flushCmds, 300);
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
        TextView h = Ui.title(this, "Module bị cách ly / chờ duyệt", 18);
        h.setPadding(Ui.px(this, 16), Ui.px(this, 12), Ui.px(this, 16), 0);
        moduleCol.addView(h);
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
                Button see = Ui.secondary(this, "Xem báo cáo");
                see.setOnClickListener(v -> runInTerm("rguard status"));
                row.addView(see, new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1));
                Button ok = Ui.primary(this, "Duyệt");
                ok.setOnClickListener(v -> runInTerm("rguard approve " + id));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1);
                lp.setMargins(Ui.px(this, 8), 0, 0, 0);
                row.addView(ok, lp);
                card.addView(row);
                moduleCol.addView(card, Ui.cardLp(this));
            }
        }
        TextView note = Ui.text(this, 13, Ui.DIM);
        note.setPadding(Ui.px(this, 16), Ui.px(this, 14), Ui.px(this, 16), 0);
        note.setText(n == 0 ? "Không có module nào bị cách ly." :
                "Duyệt cần cổng root đang mở và mở bảo trì (APatch › KPModule › RootGuardK › Control: maint).");
        moduleCol.addView(note);
    }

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
        Button v = Ui.primary(this, "Kiểm nhật ký");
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

    private void fillLog() {
        if (logText == null) return;
        String t = RgFiles.read(this, logShowKpm ? "kpm.txt" : "log.txt");
        logText.setText(t == null || t.isEmpty() ? "(chưa có - mở cổng rồi bấm app sync trong Terminal)" : t);
        // cho biết đang xem nhật ký nào
        if (logTabs != null) for (int i = 0; i < 2; i++) logTabs[i].setTextColor((i == 1) == logShowKpm ? Ui.RED : Ui.TEXT);
        logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
    }
}
