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
    private Button ctrlKey, altKey;
    // module, nhật ký
    private LinearLayout moduleCol;
    private TextView logText;
    private ScrollView logScroll;
    private boolean logShowKpm;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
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
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAll();
    }

    @Override
    protected void onDestroy() {
        if (session != null) session.finishIfRunning();
        bg.shutdownNow();
        super.onDestroy();
    }

    private void show(int idx) {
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
        int p = Ui.px(this, 12);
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
        String st = RgFiles.read(this, "status.txt");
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
            return;
        }

        // thẻ trạng thái lớn
        int high = 0, warn = 0;
        if (st != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+) nguy hiểm, (\\d+) chú ý").matcher(st);
            if (m.find()) { high = Integer.parseInt(m.group(1)); warn = Integer.parseInt(m.group(2)); }
        }
        int color = high > 0 ? Ui.RED : warn > 0 ? Ui.WARN : Ui.OK;
        LinearLayout sc = Ui.card(this);
        sc.setBackground(Ui.round(this, Ui.CARD, 16));
        TextView big = Ui.title(this, high > 0 ? "✖  NGUY HIỂM" : warn > 0 ? "⚠  CẦN XEM" : "✔  AN TOÀN", 24);
        big.setTextColor(color);
        sc.addView(big);
        TextView sum = Ui.text(this, 15, Ui.TEXT);
        sum.setText(high + " nguy hiểm · " + warn + " chú ý"
                + (stf.isFile() ? "\nKiểm tra lúc " + DateFormat.format("HH:mm dd/MM", stf.lastModified()) : ""));
        sum.setPadding(0, Ui.px(this, 6), 0, 0);
        sc.addView(sum);
        homeCol.addView(sc, Ui.cardLp(this));

        // thẻ cổng root
        LinearLayout gc = Ui.card(this);
        String state = g.getOrDefault("state", "off");
        String left = g.getOrDefault("left", "0");
        TextView gt = Ui.title(this, "open".equals(state) ? "🔓  Cổng root: MỞ" : "closed".equals(state) ? "🔒  Cổng root: ĐÓNG" : "Cổng root: chưa bật", 18);
        gt.setTextColor("open".equals(state) ? Ui.WARN : Ui.TEXT);
        gc.addView(gt);
        TextView gd = Ui.text(this, 13, Ui.DIM);
        String mode = g.getOrDefault("mode", "pin");
        String maint = g.getOrDefault("maint", "");
        gd.setText(("open".equals(state) ? "Còn khoảng " + secs(left) + " (lúc gửi trạng thái). " : "")
                + "Chế độ: " + modeName(mode)
                + (maint.startsWith("MO") ? "\nBảo trì: ĐANG MỞ" : maint.startsWith("KHOA") ? "\nBảo trì: đóng" : "")
                + ("1".equals(g.get("linked")) ? "" : "\nApp chưa link vào cổng: mở cổng ở WebUI, rồi gõ rguard app link"));
        gd.setPadding(0, Ui.px(this, 4), 0, Ui.px(this, 10));
        gc.addView(gd);
        LinearLayout gb = new LinearLayout(this);
        if (!"off".equals(state)) {
            Button open = Ui.primary(this, "Mở bằng PIN");
            open.setOnClickListener(v -> pinDialog(mode));
            gb.addView(open, new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1));
            Button close = Ui.secondary(this, "Đóng cổng");
            close.setOnClickListener(v -> bg.execute(() -> {
                Gate.close();
                if (session != null) ui.post(this::newSession);
                Gate.syncAsRoot();
                ui.post(this::refreshAll);
            }));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, Ui.px(this, 44), 1);
            cl.setMargins(Ui.px(this, 8), 0, 0, 0);
            gb.addView(close, cl);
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

    // ---------- màn nhập PIN (chưa chặn chụp màn hình: để review) ----------
    private void pinDialog(String mode) {
        LinearLayout c = Ui.col(this);
        int p = Ui.px(this, 20);
        c.setPadding(p, Ui.px(this, 8), p, 0);
        final boolean needPin = !"totp".equals(mode), needCode = mode.contains("totp");
        final EditText pin = new EditText(this);
        if (needPin) {
            pin.setHint("PIN");
            pin.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            pin.setFilters(new InputFilter[]{new InputFilter.LengthFilter(64)});
            c.addView(pin);
        }
        final EditText code = new EditText(this);
        if (needCode) {
            code.setHint("Mã 6 số");
            code.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
            code.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
            c.addView(code);
        }
        final int[] mins = {15};
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, Ui.px(this, 12), 0, 0);
        TextView tl = Ui.text(this, 14, Ui.DIM);
        tl.setText("Mở trong: ");
        row.addView(tl);
        final Button[] mb = new Button[3];
        int[] opts = {15, 30, 60};
        for (int i = 0; i < 3; i++) {
            final int m = opts[i];
            Button b = Ui.chip(this, m + " phút");
            mb[i] = b;
            b.setOnClickListener(v -> {
                mins[0] = m;
                for (Button x : mb) x.setTextColor(x == v ? Ui.RED : Ui.TEXT);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(Ui.px(this, 6), 0, 0, 0);
            row.addView(b, lp);
        }
        mb[0].setTextColor(Ui.RED);
        c.addView(row);
        final TextView res = Ui.text(this, 14, Ui.WARN);
        res.setPadding(0, Ui.px(this, 10), 0, 0);
        c.addView(res);

        AlertDialog d = new AlertDialog.Builder(this).setTitle("Mở cổng root").setView(c)
                .setPositiveButton("Mở", null).setNegativeButton("Huỷ", null).create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int pl = pin.length();
            char[] pc = new char[pl];
            pin.getText().getChars(0, pl, pc, 0);
            String cd = code.getText().toString();
            if ((needPin && (pl == 0 || containsSpace(pc))) || (needCode && cd.length() != 6)) {
                res.setText(needCode && cd.length() != 6 ? "Mã phải đủ 6 số." : "PIN không hợp lệ.");
                return;
            }
            v.setEnabled(false);
            res.setText("Đang kiểm…");
            bg.execute(() -> {
                Gate.Result r = Gate.unlock(needPin ? pc : null, needCode ? cd : null, mins[0]);
                java.util.Arrays.fill(pc, '\0');
                if (r == Gate.Result.OPENED) Gate.syncAsRoot();
                ui.post(() -> {
                    v.setEnabled(true);
                    switch (r) {
                        case OPENED:
                            pin.setText("");
                            code.setText("");
                            d.dismiss();
                            newSession();
                            refreshAll();
                            break;
                        case WRONG: res.setText("Sai mã. Sai 5 lần khoá 5 phút, sai 10 lần khoá tới khi khởi động lại."); break;
                        case LOCKED_TEMP: res.setText("Đang tạm khoá do nhập sai nhiều lần. Thử lại sau ít phút."); break;
                        case LOCKED_BOOT: res.setText("Cổng đã khoá tới lần khởi động sau (sai 10 lần)."); break;
                        case NOT_SET: res.setText("Cổng root chưa cài: rguard sugate setup."); break;
                        default: res.setText("Không gửi được: cần RootGuardK 0.15+ đang nạp và đã chạy rguard app link.");
                    }
                });
            });
        }));
        d.show();
    }

    private static boolean containsSpace(char[] a) {
        for (char ch : a) if (ch == ' ') return true;
        return false;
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

        // hàng phím phụ 2 dòng (kiểu Termux)
        LinearLayout keys = Ui.col(this);
        keys.setBackgroundColor(Ui.CARD);
        LinearLayout r1 = new LinearLayout(this), r2 = new LinearLayout(this);
        key(r1, "ESC", v -> termView.handleKeyCode(KeyEvent.KEYCODE_ESCAPE, 0));
        key(r1, "/", v -> cp('/'));
        key(r1, "-", v -> cp('-'));
        key(r1, "HOME", v -> termView.handleKeyCode(KeyEvent.KEYCODE_MOVE_HOME, 0));
        key(r1, "↑", v -> termView.handleKeyCode(KeyEvent.KEYCODE_DPAD_UP, 0));
        key(r1, "END", v -> termView.handleKeyCode(KeyEvent.KEYCODE_MOVE_END, 0));
        key(r1, "PGUP", v -> termView.handleKeyCode(KeyEvent.KEYCODE_PAGE_UP, 0));
        key(r2, "TAB", v -> termView.handleKeyCode(KeyEvent.KEYCODE_TAB, 0));
        ctrlKey = key(r2, "CTRL", v -> { termClient.ctrl = !termClient.ctrl; paintModifiers(); });
        altKey = key(r2, "ALT", v -> { termClient.alt = !termClient.alt; paintModifiers(); });
        key(r2, "←", v -> termView.handleKeyCode(KeyEvent.KEYCODE_DPAD_LEFT, 0));
        key(r2, "↓", v -> termView.handleKeyCode(KeyEvent.KEYCODE_DPAD_DOWN, 0));
        key(r2, "→", v -> termView.handleKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT, 0));
        key(r2, "PGDN", v -> termView.handleKeyCode(KeyEvent.KEYCODE_PAGE_DOWN, 0));
        keys.addView(r1);
        keys.addView(r2);
        col.addView(keys);
        return col;
    }

    private Button key(LinearLayout row, String label, View.OnClickListener l) {
        Button k = new Button(this);
        k.setText(label);
        k.setAllCaps(false);
        k.setTextColor(Ui.TEXT);
        k.setTextSize(14);
        k.setBackgroundColor(Color.TRANSPARENT);
        k.setMinWidth(0);
        k.setMinimumWidth(0);
        k.setMinHeight(0);
        k.setMinimumHeight(0);
        k.setPadding(0, Ui.px(this, 10), 0, Ui.px(this, 10));
        k.setOnClickListener(l);
        row.addView(k, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return k;
    }

    private void cp(int c) { if (session != null) session.writeCodePoint(false, c); }

    private void paintModifiers() {
        ctrlKey.setTextColor(termClient.ctrl ? Ui.RED : Ui.TEXT);
        altKey.setTextColor(termClient.alt ? Ui.RED : Ui.TEXT);
    }

    private void ensureSession() {
        if (session == null || !session.isRunning()) newSession();
    }

    private void newSession() {
        if (session != null) session.finishIfRunning();
        String home = getFilesDir().getAbsolutePath();
        // Dòng trống đầu phiên đẩy dấu nhắc xuống sát hàng phím. Có root (cổng mở) thì vào shell root.
        String script =
                "i=0; while [ $i -lt 120 ]; do echo; i=$((i+1)); done\n" +
                "if /system/bin/su -c true </dev/null >/dev/null 2>&1; then exec /system/bin/su; fi\n" +
                "echo 'Chưa có root: cổng root đang đóng (mở ở Trang chủ › Mở bằng PIN),'\n" +
                "echo 'hoặc Root Guard chưa được cấp root trong APatch.'\n" +
                "exec /system/bin/sh";
        String[] env = {
                "TERM=xterm-256color", "HOME=" + home, "TMPDIR=" + getCacheDir().getAbsolutePath(),
                "PATH=/data/adb/ap/bin:/system/bin:/system/xbin:/vendor/bin", "LANG=C.UTF-8",
                "ANDROID_DATA=/data", "ANDROID_ROOT=/system",
        };
        session = new TerminalSession("/system/bin/sh", home, new String[]{"sh", "-c", script}, env, 3000, termClient);
        termView.attachSession(session);
        termView.requestFocus();
    }

    /** Gõ lệnh vào terminal (như người dùng tự gõ) rồi chuyển sang tab Terminal. */
    private void runInTerm(String cmd) {
        show(1);
        ensureSession();
        termView.postDelayed(() -> {
            byte[] b = (cmd + "\r").getBytes(StandardCharsets.UTF_8);
            session.write(b, 0, b.length);
        }, 150);
    }

    @Override
    public void onSessionEnded(TerminalSession s) {
        if (s != session) return;
        ui.post(() -> { if (current == 1) newSession(); });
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
        logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
    }
}
