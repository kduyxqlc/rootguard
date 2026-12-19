package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.termux.terminal.TerminalSession;
import com.termux.view.TerminalView;
import java.io.File;
import java.nio.charset.StandardCharsets;

/**
 * Root Guard: trạng thái, terminal (thay Termux) và duyệt module.
 * App KHÔNG tự có root: terminal xin root qua su như mọi app, nên khi cổng root đóng thì chỉ có shell thường.
 */
public class MainActivity extends Activity implements TermClient.Host {
    private static final int BG = 0xFF101820, PANEL = 0xFF1B2A3A, ACCENT = 0xFF2FB67C, TEXT = 0xFFE8EEF2, DIM = 0xFF8FA3B3;

    private FrameLayout content;
    private View pageStatus, pageTerm, pageModules;
    private Button[] tabs;
    private TextView infoText, statusText;
    private LinearLayout moduleList;
    private TerminalView termView;
    private TermClient termClient;
    private TerminalSession session;
    private Button ctrlKey, altKey;
    private float dp;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        NoteReceiver.ensureChannel(this);
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(PANEL);
        String[] names = {"Trạng thái", "Terminal", "Module"};
        tabs = new Button[names.length];
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            Button t = flatButton(names[i]);
            t.setOnClickListener(v -> show(idx));
            bar.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            tabs[i] = t;
        }
        root.addView(bar);

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        pageStatus = buildStatusPage();
        pageTerm = buildTermPage();
        pageModules = buildModulePage();
        content.addView(pageStatus);
        content.addView(pageTerm);
        content.addView(pageModules);
        setContentView(root);
        show(0);
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    @Override
    protected void onDestroy() {
        if (session != null) session.finishIfRunning();
        super.onDestroy();
    }

    // ---------------- trang Trạng thái ----------------
    private View buildStatusPage() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = column();
        sv.addView(col);

        infoText = text(15, TEXT);
        infoText.setPadding(px(14), px(12), px(14), px(4));
        col.addView(infoText);

        // nút nhanh: chạy lệnh trong terminal (cần cổng root đang mở)
        String[][] quick = {
                {"Kiểm tra", "rguard check"}, {"Nhật ký KPM", "rguard kpm log"},
                {"Kiểm nhật ký", "rguard log verify"}, {"Diễn tập", "rguard test redteam"},
                {"Báo app có root", "rguard suwatch"}, {"Đóng cổng root", "rguard sugate close"},
        };
        for (int i = 0; i < quick.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setPadding(px(8), 0, px(8), 0);
            for (int j = i; j < i + 2 && j < quick.length; j++) {
                final String cmd = quick[j][1];
                Button q = accentButton(quick[j][0]);
                q.setOnClickListener(v -> runInTerm(cmd));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                lp.setMargins(px(4), px(4), px(4), px(4));
                row.addView(q, lp);
            }
            col.addView(row);
        }
        Button refresh = flatButton("Làm mới");
        refresh.setOnClickListener(v -> reload());
        col.addView(refresh);

        statusText = text(12, TEXT);
        statusText.setTypeface(Typeface.MONOSPACE);
        statusText.setTextIsSelectable(true);
        statusText.setPadding(px(14), px(8), px(14), px(24));
        col.addView(statusText);
        return sv;
    }

    // ---------------- trang Terminal ----------------
    private View buildTermPage() {
        LinearLayout col = column();
        termClient = new TermClient(this, this, (int) (12 * getResources().getDisplayMetrics().scaledDensity));
        termView = new TerminalView(this, null);
        termView.setTerminalViewClient(termClient);
        termView.setTextSize((int) (12 * getResources().getDisplayMetrics().scaledDensity));
        termView.setTypeface(Typeface.MONOSPACE);
        termView.setFocusable(true);
        termView.setFocusableInTouchMode(true);
        termView.setBackgroundColor(Color.BLACK);
        termClient.view = termView;
        termClient.onModifiersChanged = this::paintModifiers;
        col.addView(termView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        // hàng phím phụ
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setBackgroundColor(PANEL);
        LinearLayout keys = new LinearLayout(this);
        hs.addView(keys);
        addKey(keys, "ESC", v -> termView.handleKeyCode(KeyEvent.KEYCODE_ESCAPE, 0));
        addKey(keys, "TAB", v -> termView.handleKeyCode(KeyEvent.KEYCODE_TAB, 0));
        ctrlKey = addKey(keys, "CTRL", v -> { termClient.ctrl = !termClient.ctrl; paintModifiers(); });
        altKey = addKey(keys, "ALT", v -> { termClient.alt = !termClient.alt; paintModifiers(); });
        addKey(keys, "←", v -> termView.handleKeyCode(KeyEvent.KEYCODE_DPAD_LEFT, 0));
        addKey(keys, "↓", v -> termView.handleKeyCode(KeyEvent.KEYCODE_DPAD_DOWN, 0));
        addKey(keys, "↑", v -> termView.handleKeyCode(KeyEvent.KEYCODE_DPAD_UP, 0));
        addKey(keys, "→", v -> termView.handleKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT, 0));
        for (String s : new String[]{"-", "/", "|", "~", "$"}) {
            final int cp = s.codePointAt(0);
            addKey(keys, s, v -> { if (session != null) session.writeCodePoint(false, cp); });
        }
        addKey(keys, "Phiên root mới", v -> newSession());
        col.addView(hs);
        return col;
    }

    private Button addKey(LinearLayout keys, String label, View.OnClickListener l) {
        Button k = flatButton(label);
        k.setMinWidth(px(48));
        k.setOnClickListener(l);
        keys.addView(k);
        return k;
    }

    private void paintModifiers() {
        ctrlKey.setTextColor(termClient.ctrl ? ACCENT : TEXT);
        altKey.setTextColor(termClient.alt ? ACCENT : TEXT);
    }

    private void ensureSession() {
        if (session == null || !session.isRunning()) newSession();
    }

    private void newSession() {
        if (session != null) session.finishIfRunning();
        String home = getFilesDir().getAbsolutePath();
        // Xin root qua su (APatch). Cổng root đóng hoặc chưa cấp root thì vào shell thường và nói rõ lý do.
        String script =
                "if /system/bin/su -c true </dev/null >/dev/null 2>&1; then exec /system/bin/su; fi\n" +
                "echo 'Chưa có root: cổng root đang đóng, hoặc Root Guard chưa được cấp root trong APatch.'\n" +
                "echo 'Mở cổng (WebUI Root Guard, hoặc APatch > KPModule > RootGuardK > Control: su <PIN>)'\n" +
                "echo 'rồi bấm \"Phiên root mới\" ở hàng phím dưới.'\n" +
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

    /** Gõ lệnh vào terminal (như người dùng tự gõ) rồi chuyển sang trang Terminal. */
    private void runInTerm(String cmd) {
        show(1);
        ensureSession();
        termView.post(() -> {
            byte[] b = (cmd + "\r").getBytes(StandardCharsets.UTF_8);
            session.write(b, 0, b.length);
        });
    }

    @Override
    public void onSessionEnded(TerminalSession s) {
        if (s != session) return;
        statusLine("Phiên terminal đã kết thúc - bấm \"Phiên root mới\".");
    }

    // ---------------- trang Module ----------------
    private View buildModulePage() {
        ScrollView sv = new ScrollView(this);
        moduleList = column();
        moduleList.setPadding(px(10), px(10), px(10), px(24));
        sv.addView(moduleList);
        return sv;
    }

    private void fillModules() {
        moduleList.removeAllViews();
        TextView h = text(15, TEXT);
        h.setText("Module bị cách ly / chờ duyệt");
        h.setTypeface(Typeface.DEFAULT_BOLD);
        moduleList.addView(h);
        String p = RgFiles.read(this, "pending.txt");
        int n = 0;
        if (p != null) {
            for (String line : p.split("\n")) {
                int tab = line.indexOf('\t');
                if (tab <= 0) continue;
                final String id = line.substring(0, tab);
                if (!RgFiles.safeId(id)) continue;
                n++;
                LinearLayout card = column();
                card.setBackgroundColor(PANEL);
                card.setPadding(px(12), px(10), px(12), px(10));
                TextView t = text(14, TEXT);
                t.setText(id + "\n" + line.substring(tab + 1));
                card.addView(t);
                LinearLayout row = new LinearLayout(this);
                Button see = flatButton("Xem báo cáo");
                see.setOnClickListener(v -> runInTerm("rguard status"));
                Button ok = accentButton("Duyệt");
                ok.setOnClickListener(v -> runInTerm("rguard approve " + id));
                row.addView(see);
                row.addView(ok);
                card.addView(row);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, px(8), 0, 0);
                moduleList.addView(card, lp);
            }
        }
        TextView note = text(13, DIM);
        note.setPadding(0, px(12), 0, 0);
        note.setText(n == 0 ? "Không có module nào bị cách ly." :
                "Duyệt cần mở bảo trì trước (APatch > KPModule > RootGuardK > Control: maint) và cổng root đang mở.");
        moduleList.addView(note);
    }

    // ---------------- dữ liệu ----------------
    private void reload() {
        String info = RgFiles.read(this, "info.txt");
        String st = RgFiles.read(this, "status.txt");
        File f = new File(RgFiles.dir(this), "status.txt");
        StringBuilder sb = new StringBuilder();
        if (info == null && st == null) {
            sb.append("Chưa nhận được dữ liệu từ Root Guard.\n\n")
              .append("1. Cài module Root Guard v2.17 trở lên.\n")
              .append("2. Mở cổng root, vào Terminal, gõ: rguard app link\n")
              .append("   (cần mở bảo trì nếu đang dùng cổng root).\n")
              .append("Sau đó app nhận trạng thái sau mỗi lần kiểm tra.");
        } else {
            if (info != null) sb.append(info.trim()).append('\n');
            if (f.isFile()) sb.append("Cập nhật: ").append(DateFormat.format("dd/MM HH:mm", f.lastModified()));
        }
        infoText.setText(sb.toString());
        statusText.setText(st == null ? "" : st);
        fillModules();
    }

    private void statusLine(String s) {
        infoText.setText(s + "\n" + infoText.getText());
    }

    private void show(int idx) {
        pageStatus.setVisibility(idx == 0 ? View.VISIBLE : View.GONE);
        pageTerm.setVisibility(idx == 1 ? View.VISIBLE : View.GONE);
        pageModules.setVisibility(idx == 2 ? View.VISIBLE : View.GONE);
        for (int i = 0; i < tabs.length; i++) tabs[i].setTextColor(i == idx ? ACCENT : TEXT);
        if (idx == 1) { ensureSession(); termView.requestFocus(); }
        if (idx == 2) fillModules();
    }

    // ---------------- tiện ích giao diện ----------------
    private int px(int v) { return (int) (v * dp + 0.5f); }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView text(int sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private Button flatButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(TEXT);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setGravity(Gravity.CENTER);
        return b;
    }

    private Button accentButton(String s) {
        Button b = flatButton(s);
        b.setBackgroundColor(PANEL);
        b.setTextColor(ACCENT);
        return b;
    }
}
