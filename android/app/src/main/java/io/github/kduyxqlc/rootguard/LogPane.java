package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Xem log máy trực tiếp: log Android (logcat) hoặc log nhân (dmesg). Chỉ đọc khi trang đang mở; rời trang là dừng. */
final class LogPane extends LinearLayout {
    private static final int KEEP = 8000;   // số dòng giữ trong bộ nhớ
    private final Activity a;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final List<LogLine> all = new ArrayList<>(), shown = new ArrayList<>();
    private final ListView list;
    private final TextView info;
    private final Button src, lvl, app, pause;
    private final Ad ad = new Ad();
    private boolean kernel, paused, on, follow = true;
    private int min = 2;                    // I trở lên
    private String q = "", appPkg;
    private Reader reader;

    LogPane(Activity a) {
        super(a);
        this.a = a;
        setOrientation(VERTICAL);
        EditText f = new EditText(a);
        f.setHint(R.string.l_filter);
        f.setSingleLine(true);
        f.setTextColor(Ui.TEXT);
        f.setHintTextColor(Ui.DIM);
        f.setTextSize(15);
        f.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) { }
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) { }
            @Override public void afterTextChanged(Editable e) { q = e.toString().trim().toLowerCase(Locale.ROOT); refilter(); }
        });
        LayoutParams fl = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 48));
        fl.setMargins(Ui.px(a, 10), Ui.px(a, 4), Ui.px(a, 10), 0);
        addView(f, fl);
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout r = new LinearLayout(a);
        r.setPadding(Ui.px(a, 8), 0, Ui.px(a, 8), Ui.px(a, 6));
        hs.addView(r);
        src = chip(r, "", v -> { kernel = !kernel; appPkg = null; restart(); });
        chip(r, S(R.string.h_explain), v -> {
            StringBuilder b = new StringBuilder();
            for (LogLine l : shown) b.append(l.raw).append('\n');
            TroLy.docLog(a, b.toString());
        });
        lvl = chip(r, "", v -> pickLevel());
        app = chip(r, "", v -> pickApp());
        pause = chip(r, "", v -> { paused = !paused; if (!paused && on && reader == null) restart(); else if (!paused) refilter(); paint(); });
        chip(r, S(R.string.l_prev_err), v -> jump(-1));
        chip(r, S(R.string.l_next_err), v -> jump(1));
        chip(r, S(R.string.l_clear), v -> { all.clear(); refilter(); });
        chip(r, S(R.string.fm_share), v -> share());
        addView(hs);
        info = Ui.text(a, 12, Ui.DIM);
        info.setPadding(Ui.px(a, 14), 0, Ui.px(a, 14), Ui.px(a, 4));
        addView(info);
        list = new ListView(a);
        list.setDivider(null);
        list.setBackgroundColor(Ui.TERM_BG);
        list.setFastScrollEnabled(true);
        list.setPadding(0, 0, 0, Ui.px(a, 96));   // dòng mới nhất không nằm khuất dưới nút nổi
        list.setClipToPadding(false);
        list.setAdapter(ad);
        list.setOnItemClickListener((p, v, i, id) -> detail(i));
        list.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(android.widget.AbsListView v, int s) { if (s == SCROLL_STATE_TOUCH_SCROLL) follow = false; }
            @Override public void onScroll(android.widget.AbsListView v, int f, int n, int t) { if (!follow && t > 0 && f + n >= t) follow = true; }
        });
        addView(list, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        paint();
    }

    private String S(int id, Object... x) { return a.getString(id, x); }
    private Button chip(LinearLayout r, String s, OnClickListener l) {
        Button b = Ui.chip(a, s);
        b.setOnClickListener(l);
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.px(a, 44));
        lp.setMargins(Ui.px(a, 3), 0, Ui.px(a, 3), 0);
        r.addView(b, lp);
        return b;
    }

    /** đang tạm dừng để xem thì quay lại vẫn còn nguyên các dòng đó; bấm Chạy tiếp mới đọc lại */
    void start() { on = true; if (reader == null && !(paused && !all.isEmpty())) restart(); }
    void stop() { on = false; if (reader != null) { reader.quit(); reader = null; } }

    /** xem log của một app (từ trang Máy) */
    void onlyApp(String pkg) { kernel = false; appPkg = pkg; min = 0; restart(); }

    private void restart() {
        if (reader != null) reader.quit();
        all.clear();
        paused = false;
        follow = true;
        refilter();
        reader = null;
        if (on) { reader = new Reader(kernel, appPkg); reader.start(); }
        paint();
    }

    private void paint() {
        src.setText(S(kernel ? R.string.l_kernel : R.string.l_android));
        lvl.setText(S(new int[]{R.string.l_all, R.string.l_all, R.string.l_info, R.string.l_warn, R.string.l_err}[Math.min(min, 4)]));
        app.setText(appPkg == null ? S(R.string.l_app) : appPkg.substring(appPkg.lastIndexOf('.') + 1));
        app.setTextColor(appPkg == null ? Ui.TEXT : Ui.RED);
        app.setVisibility(kernel ? GONE : VISIBLE);
        pause.setText(S(paused ? R.string.l_resume : R.string.l_pause));
        pause.setTextColor(paused ? Ui.WARN : Ui.TEXT);
        int e = 0;
        for (LogLine l : shown) if (LogLine.rank(l.level) >= 4) e++;
        info.setText(all.isEmpty() ? S(appPkg == null ? R.string.l_wait : R.string.l_app_wait) : S(R.string.l_count, shown.size(), e));
    }

    private boolean fits(LogLine l) {
        return LogLine.rank(l.level) >= min && (q.isEmpty() || l.raw.toLowerCase(Locale.ROOT).contains(q));
    }
    private void refilter() {
        shown.clear();
        for (LogLine l : all) if (fits(l)) shown.add(l);
        ad.notifyDataSetChanged();
        if (follow && !shown.isEmpty()) list.setSelection(shown.size() - 1);
        paint();
    }

    private void add(List<LogLine> in) {
        all.addAll(in);
        boolean cut = all.size() > KEEP + 1000;
        if (cut) all.subList(0, all.size() - KEEP).clear();
        if (paused) return;
        if (cut) { refilter(); return; }
        for (LogLine l : in) if (fits(l)) shown.add(l);
        ad.notifyDataSetChanged();
        if (follow && !shown.isEmpty()) list.setSelection(shown.size() - 1);
        paint();
    }

    private void jump(int d) {
        int i = d < 0 ? list.getFirstVisiblePosition() - 1 : list.getFirstVisiblePosition() + 1;
        for (; i >= 0 && i < shown.size(); i += d) if (LogLine.rank(shown.get(i).level) >= 4) { follow = false; list.setSelection(i); return; }
        Tip.makeText(a, S(R.string.l_no_err), Tip.LENGTH_SHORT).show();
    }

    private void pickLevel() {
        String[] n = {S(R.string.l_all), S(R.string.l_info), S(R.string.l_warn), S(R.string.l_err)};
        int[] v = {0, 2, 3, 4};
        int sel = 0;
        for (int i = 0; i < v.length; i++) if (v[i] == min) sel = i;
        Ui.show(a, new AlertDialog.Builder(a).setTitle(R.string.l_level).setSingleChoiceItems(n, sel, (d, i) -> { min = v[i]; d.dismiss(); refilter(); }));
    }

    private void pickApp() {
        if (appPkg != null) { appPkg = null; restart(); return; }
        Apps2.pick(a, p -> { appPkg = p; restart(); });
    }

    /** chạm một dòng: xem đủ chữ, chép */
    private void detail(int i) {
        if (i < 0 || i >= shown.size()) return;
        StringBuilder b = new StringBuilder();
        for (int k = Math.max(0, i - 3); k < Math.min(shown.size(), i + 12); k++) b.append(k == i ? "▶ " : "").append(shown.get(k).raw).append("\n\n");
        TextView t = Ui.text(a, 13, Ui.TEXT);
        t.setTypeface(Ui.MONO);
        t.setTextIsSelectable(true);
        t.setPadding(Ui.px(a, 18), Ui.px(a, 12), Ui.px(a, 18), 0);
        t.setText(b.toString().trim());
        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.addView(t);
        String s = LogLine.clean(b.toString().trim());
        Ui.show(a, new AlertDialog.Builder(a).setView(sv).setPositiveButton(R.string.term_copy, (d, w) -> {
            a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("log", s));
            Tip.makeText(a, S(R.string.term_copied), Tip.LENGTH_SHORT).show();
        }).setNegativeButton(R.string.btn_close, null));
    }

    /** gửi các dòng đang lọc: che mật khẩu, mã, thư điện tử, số dài */
    private void share() {
        if (shown.isEmpty()) return;
        String name = "RootGuard_test_" + new java.text.SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new java.util.Date()) + ".txt";
        StringBuilder b = new StringBuilder(android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL + " · Android " + android.os.Build.VERSION.RELEASE + " · " + System.getProperty("os.version") + "\n\n");
        for (LogLine l : shown) b.append(LogLine.clean(l.raw)).append('\n');
        android.net.Uri u = ShareProvider.memUri(a, name, b.toString().getBytes(StandardCharsets.UTF_8));
        android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                .putExtra(android.content.Intent.EXTRA_STREAM, u).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri("", u));
        Tip.makeText(a, S(R.string.l_share_note), Tip.LENGTH_LONG).show();
        a.startActivity(android.content.Intent.createChooser(i, S(R.string.fm_share)));
    }

    /** đọc luồng log, gom từng mẻ 250 ms cho màn hình đỡ giật */
    private final class Reader extends Thread {
        private final boolean k;
        private final String pkg;
        private volatile Process p;
        private volatile boolean quit;
        private final List<LogLine> buf = new ArrayList<>();
        private boolean posted;
        Reader(boolean k, String pkg) { super("rg-log"); this.k = k; this.pkg = pkg; setDaemon(true); }
        void quit() { quit = true; Process x = p; if (x != null) x.destroy(); }
        @Override public void run() {
            int uid = -1;
            Set<Integer> pids = Collections.emptySet();
            if (pkg != null) try { uid = a.getPackageManager().getApplicationInfo(pkg, 0).uid; } catch (Exception ignored) { }
            if (pkg != null && uid < 10000) {   // app hệ thống dùng chung uid với cả hệ thống: lọc theo tiến trình đang chạy
                pids = new HashSet<>();
                String o = Su.run(Su.CLEAN + " /system/bin/pidof " + Fs.sq(pkg) + "; true", 2048);
                if (o != null) for (String x : o.trim().split("\\s+")) if (x.matches("[0-9]{1,9}")) pids.add(Integer.parseInt(x));
            }
            boolean root = Su.hasRoot();
            if (quit) return;
            if (k && !root) { push(new LogLine(S(R.string.l_need_root), 'W', -1)); return; }
            // xem một app: đọc lùi xa hơn (1500 dòng của cả máy chỉ là vài giây), chỉ giữ dòng của app đó
            String n = pkg == null ? "1500" : "20000";
            String cmd = k ? "/system/bin/dmesg -r -w 2>/dev/null || /system/bin/dmesg -w 2>/dev/null || /system/bin/dmesg" : "exec /system/bin/logcat -v threadtime -v uid -T " + n;
            try {
                ProcessBuilder pb = root ? new ProcessBuilder("/system/bin/env", "-i", "PATH=/system/bin", "/system/bin/su", "-c", Su.R0 + cmd)
                        : new ProcessBuilder("/system/bin/logcat", "-v", "threadtime", "-v", "uid", "-T", n);
                p = pb.redirectErrorStream(true).start();
                if (!root) push(new LogLine(S(R.string.l_own_only), 'W', -1));
                BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8), 32768);
                String l;
                while (!quit && (l = r.readLine()) != null) {
                    if (LogLine.mustHide(l)) continue;
                    LogLine x = k ? LogLine.kernel(l) : LogLine.cat(l);
                    if (pkg == null || x.of(pkg, uid, pids)) push(x);
                }
            } catch (Exception ignored) {
            } finally { if (p != null) p.destroy(); }
        }
        private void push(LogLine l) {
            synchronized (buf) {
                buf.add(l);
                if (posted) return;
                posted = true;
            }
            h.postDelayed(() -> {
                List<LogLine> x;
                synchronized (buf) { x = new ArrayList<>(buf); buf.clear(); posted = false; }
                if (!quit) add(x);
            }, 250);
        }
    }

    private final class Ad extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View v, ViewGroup g) {
            TextView t = v instanceof TextView ? (TextView) v : Ui.text(a, 11.5f, Ui.TEXT);
            if (v == null) { t.setTypeface(Ui.MONO); t.setMaxLines(4); t.setGravity(Gravity.TOP); t.setPadding(Ui.px(a, 10), Ui.px(a, 3), Ui.px(a, 10), Ui.px(a, 3)); }
            LogLine l = shown.get(i);
            int k = LogLine.rank(l.level);
            t.setTextColor(k >= 4 ? 0xFFFF6B60 : k == 3 ? Ui.WARN : k <= 1 ? Ui.DIM : Ui.TEXT);
            // bỏ ngày cho gọn; bấm vào dòng vẫn xem đủ
            t.setText(l.raw.length() > 6 && l.raw.charAt(2) == '-' && l.raw.charAt(5) == ' ' ? l.raw.substring(6) : l.raw);
            return t;
        }
    }
}
