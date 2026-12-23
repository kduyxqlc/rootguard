package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Vẽ một Job: thẻ tiến độ / kết quả ngay tại trang, và thanh nhỏ trên thanh điều hướng khi đang ở trang khác. */
final class JobUi {
    interface Host {
        void run(String cmd);
        void openGateThen(String cmd);
        void openTerminal();
        void closeJob();
        void sendLog();
        void sendKpm();
        int kpmHow();
        void manageApp(String pkg);
        void secureShow(AlertDialog d);
    }

    private final Activity a;
    private final Host host;
    // phần đổi liên tục khi đang chạy
    private TextView pct, count, left, log;
    private ProgressBar bar;
    private LinearLayout steps;
    private ScrollView logBox;
    // thanh nhỏ
    final LinearLayout strip;
    private final TextView sText, sPct;
    private final ProgressBar sBar;

    JobUi(Activity a, Host host, Runnable onStrip) {
        this.a = a;
        this.host = host;
        strip = new LinearLayout(a);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setBackgroundColor(Ui.CARD2);
        strip.setPadding(px(16), px(8), px(8), px(8));
        LinearLayout c = Ui.col(a);
        LinearLayout r = new LinearLayout(a);
        sText = Ui.text(a, 14, Ui.TEXT);
        sText.setSingleLine(true);
        sText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sPct = Ui.title(a, "", 14);
        r.addView(sText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        r.addView(sPct);
        c.addView(r);
        sBar = bar(4);
        c.addView(sBar, lp(4, 6));
        strip.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button see = Ui.secondary(a, S(R.string.job_see));
        see.setOnClickListener(v -> onStrip.run());
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(px(72), px(44));
        l.setMargins(px(12), 0, 0, 0);
        strip.addView(see, l);
        strip.setOnClickListener(v -> onStrip.run());
        strip.setVisibility(android.view.View.GONE);
    }

    private int px(float d) { return Ui.px(a, d); }
    private String S(int id, Object... x) { return x.length == 0 ? a.getString(id) : a.getString(id, x); }

    private LinearLayout.LayoutParams lp(int hDp, int topDp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, hDp > 0 ? px(hDp) : ViewGroup.LayoutParams.WRAP_CONTENT);
        l.setMargins(0, px(topDp), 0, 0);
        return l;
    }

    private ProgressBar bar(int hDp) {
        ProgressBar b = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        LayerDrawable d = new LayerDrawable(new android.graphics.drawable.Drawable[]{Ui.round(a, Ui.LINE, hDp / 2f),
                new ClipDrawable(Ui.round(a, Ui.RED, hDp / 2f), Gravity.START, ClipDrawable.HORIZONTAL)});
        d.setId(0, android.R.id.background);
        d.setId(1, android.R.id.progress);
        b.setProgressDrawable(d);
        b.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.RED));
        b.setMax(100);
        return b;
    }

    static int title(String c) {
        if (c.startsWith("rguard check")) return R.string.job_t_check;
        if (c.startsWith("rguard baseline")) return R.string.job_t_baseline;
        if (c.startsWith("rguard av scan")) return R.string.job_t_av;
        if (c.startsWith("rguard av update")) return R.string.job_t_avup;
        if (c.startsWith("rguard av clamav remove")) return R.string.job_t_any;
        if (c.startsWith("rguard av clamav")) return R.string.job_t_clam;
        if (c.startsWith("rguard rules")) return R.string.job_t_rules;
        if (c.equals("rguard update install tools")) return R.string.tl_install;
        if (c.equals("rguard sugate add tools")) return R.string.tl_gate;
        if (c.startsWith("rguard update install")) return R.string.job_t_install;
        if (c.startsWith("rguard update reboot")) return R.string.job_t_reboot;
        if (c.equals("rguard update")) return R.string.job_t_update;
        if (c.startsWith("rguard selftest")) return R.string.job_t_selftest;
        if (c.startsWith("rguard test redteam")) return R.string.job_t_drill;
        if (c.startsWith("rguard test") || c.startsWith("rguard av test") || c.startsWith("rguard log")) return R.string.job_t_test;
        if (c.equals("rguard kpm why")) return R.string.kpm_why;
        if (c.equals("rguard kernel")) return R.string.kn_check;
        if (c.equals("rguard kernel xuat")) return R.string.kn_boot;
        if (c.startsWith("rguard scan")) return R.string.job_t_scan;
        return R.string.job_t_any;
    }

    static boolean canStop(Job j) { return !j.cmd.matches("rguard (update( install( tools)?| reboot)?|baseline.*|splash .*|sugate .*|kpm .*|app .*)"); }

    // ---------- thẻ ----------
    LinearLayout card(Job j) {
        LinearLayout c = Ui.card(a);
        fill(c, j);
        return c;
    }

    void fill(LinearLayout c, Job j) {
        c.removeAllViews();
        pct = count = left = log = null; bar = null; steps = null; logBox = null;
        if (j.running()) running(c, j); else ended(c, j);
    }

    private void running(LinearLayout c, Job j) {
        LinearLayout h = new LinearLayout(a);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(Ui.title(a, S(title(j.cmd)), 16), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        pct = Ui.title(a, "", 24);
        h.addView(pct);
        c.addView(h);
        bar = bar(8);
        c.addView(bar, lp(8, 8));
        LinearLayout r = new LinearLayout(a);
        count = Ui.text(a, 14, Ui.TEXT);
        count.setMaxLines(2);
        left = Ui.text(a, 14, Ui.DIM);
        left.setPadding(px(12), 0, 0, 0);
        r.addView(count, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        r.addView(left);
        c.addView(r, lp(0, 10));
        steps = Ui.col(a);
        c.addView(steps, lp(0, 0));
        addLog(c, j);
        Button stop = null;
        if (canStop(j)) {
            stop = Ui.secondary(a, S(R.string.job_stop));
            stop.setEnabled(!j.stopping);
            stop.setOnClickListener(v -> JobRunner.stop());
        }
        addRow(c, stop, more(c, j));
        if (j.detail) addDetailTools(c, j);
        TextView n = Ui.text(a, 13, Ui.DIM);
        n.setText(S(j.cmd.equals("rguard update install") ? R.string.job_note_install : R.string.job_note));
        c.addView(n, lp(0, 10));
        update(j);
    }

    private Button more(LinearLayout c, Job j) {
        Button b = Ui.secondary(a, S(j.detail ? R.string.job_less : R.string.job_more));
        b.setOnClickListener(v -> { j.detail = !j.detail; fill(c, j); });
        return b;
    }

    private void addRow(LinearLayout c, Button x, Button y) {
        LinearLayout r = new LinearLayout(a);
        if (x != null) r.addView(x, new LinearLayout.LayoutParams(0, px(46), 1));
        if (y != null) {
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, px(46), 1);
            if (x != null) l.setMargins(px(8), 0, 0, 0);
            r.addView(y, l);
        }
        c.addView(r, lp(0, 10));
    }

    /** cho người rành: lệnh thật, log đầy đủ, sao chép, mở Terminal */
    private void addDetailTools(LinearLayout c, Job j) {
        Button cp = Ui.secondary(a, S(R.string.btn_copy_log));
        cp.setOnClickListener(v -> {
            a.getSystemService(android.content.ClipboardManager.class).setPrimaryClip(
                    android.content.ClipData.newPlainText("rguard", "$ " + j.cmd + "\n" + android.text.TextUtils.join("\n", j.lines)));
            Tip.makeText(a, S(R.string.job_copied), Tip.LENGTH_SHORT).show();
        });
        Button t = Ui.secondary(a, S(R.string.job_term));
        t.setOnClickListener(v -> host.openTerminal());
        addRow(c, cp, t);
    }

    private void addLog(LinearLayout c, Job j) {
        log = Ui.text(a, 12, Ui.DIM);
        log.setTypeface(Typeface.MONOSPACE);
        log.setPadding(px(12), px(10), px(12), px(10));
        if (!j.detail) {
            log.setBackground(Ui.round(a, Ui.TERM_BG, 12));
            log.setMaxLines(3);
            log.setHorizontallyScrolling(false);
            c.addView(log, lp(0, 10));
            return;
        }
        log.setTextIsSelectable(true);
        logBox = new ScrollView(a);
        logBox.setBackground(Ui.round(a, Ui.TERM_BG, 12));
        logBox.addView(log);
        // khung log cuộn riêng, không kéo theo cả trang
        logBox.setOnTouchListener((v, e) -> {
            v.getParent().requestDisallowInterceptTouchEvent(e.getActionMasked() != MotionEvent.ACTION_UP && e.getActionMasked() != MotionEvent.ACTION_CANCEL);
            return false;
        });
        c.addView(logBox, lp(300, 10));
    }

    /** đổi số, không dựng lại thẻ */
    void update(Job j) {
        String t = progress(j), p = j.percent() >= 0 ? j.percent() + "%" : "";
        if (pct != null) {
            pct.setText(p);
            bar.setIndeterminate(j.percent() < 0);
            if (j.percent() >= 0) bar.setProgress(j.percent());
            count.setText(j.stopping ? S(R.string.job_stopping) : t.isEmpty() ? S(R.string.job_working) : t);
            left.setText(leftText(j));
            steps.removeAllViews();
            for (int i = 0; i < j.plan.size(); i++) {
                boolean ok = i < j.done, now = i == j.done;
                TextView s = Ui.text(a, 15, ok || now ? Ui.TEXT : Ui.DIM);
                s.setText((ok ? "✓  " : now ? "●  " : "○  ") + j.plan.get(i));
                if (now) s.setTypeface(Ui.MEDIUM);
                s.setPadding(0, px(8), 0, 0);
                steps.addView(s);
            }
        }
        showLog(j);
    }

    private void showLog(Job j) {
        if (log == null) return;
        if (j.detail) {
            boolean bottom = logBox.getChildAt(0).getBottom() - logBox.getHeight() - logBox.getScrollY() < px(40);
            log.setText("$ " + j.cmd + "\n" + android.text.TextUtils.join("\n", j.lines));
            if (bottom) logBox.post(() -> { if (logBox != null) logBox.fullScroll(android.view.View.FOCUS_DOWN); });
        } else {
            List<String> l = j.tail(3);
            log.setVisibility(l.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
            List<String> cut = new ArrayList<>();
            for (String x : l) cut.add(x.length() > 46 ? x.substring(0, 45) + "…" : x);   // mỗi mục đúng một dòng
            log.setText(android.text.TextUtils.join("\n", cut));
        }
    }

    /** "ClamAV 29/47 com.zing.zalo" -> "ClamAV 29/47 · Zalo" */
    private String progress(Job j) {
        int i = j.label.lastIndexOf(' ');
        String p = i > 0 ? pkgOf(j.label.substring(i + 1)) : null;
        return p == null ? j.label : j.label.substring(0, i) + " · " + appName(p);
    }

    private final java.util.HashMap<String, String> names = new java.util.HashMap<>();
    private String appName(String pkg) {
        String n = names.get(pkg);
        if (n == null) {
            try {
                android.content.pm.PackageManager pm = a.getPackageManager();
                n = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString().trim();
            } catch (Exception e) { n = pkg; }
            if (n.isEmpty() || n.length() > 40) n = pkg;
            names.put(pkg, n);
        }
        return n;
    }

    private String leftText(Job j) {
        long s = j.secondsLeft(System.currentTimeMillis());
        if (s < 0 || j.stopping) return "";
        return s < 25 ? S(R.string.job_soon) : S(R.string.job_left, Math.max(1, Math.round(s / 60.0)));
    }

    void paintStrip(Job j) {
        if (j.running()) {
            sText.setText(S(title(j.cmd)) + (j.label.isEmpty() ? "" : " · " + progress(j)));
            sPct.setText(j.percent() >= 0 ? j.percent() + "%" : "");
            sBar.setVisibility(android.view.View.VISIBLE);
            sBar.setIndeterminate(j.percent() < 0);
            if (j.percent() >= 0) sBar.setProgress(j.percent());
        } else {
            Result r = result(j);
            sText.setText(r.title);
            sPct.setText("");
            sBar.setVisibility(android.view.View.GONE);
        }
    }

    // ---------- kết quả ----------
    static final class Result {
        String title = "", sub = "";
        int level;                       // 0 tốt, 1 cần xem, 2 nguy hiểm / lỗi
        List<String[]> hits = new ArrayList<>();   // {mức, tên, lý do}
        int act;                         // chữ nút chính, 0 = không có
        String actCmd;                   // lệnh của nút chính; "#log" = gửi log, "#gate" = mở cổng rồi chạy tiếp
    }

    Result result(Job j) {
        Result r = new Result();
        List<String> last = j.tail(1);
        String end = last.isEmpty() ? "" : last.get(0);
        String took = S(R.string.job_took, dur(Math.max(1, (j.t1 - j.t0) / 1000)));
        switch (j.state) {
            case NOROOT: r.level = 1; r.title = S(R.string.job_noroot); r.sub = S(R.string.job_noroot_d); r.act = R.string.job_gate_go; r.actCmd = "#gate"; return r;
            case BUSY: r.level = 1; r.title = S(R.string.job_busy); r.sub = j.busyWith; r.act = R.string.job_busy_see; r.actCmd = "#attach"; return r;
            case STOPPED: r.level = 1; r.title = S(R.string.job_stopped); r.sub = S(R.string.job_stopped_d); r.act = R.string.job_again; r.actCmd = j.cmd; return r;
            default:
        }
        int[] av = j.avResult();
        if (j.cmd.startsWith("rguard av scan") && av != null) {
            r.level = av[1] > 0 ? 2 : av[2] > 0 ? 1 : 0;
            r.title = av[1] > 0 ? S(R.string.job_av_bad, av[1]) : av[2] > 0 ? S(R.string.job_av_warn, av[2]) : S(R.string.job_av_ok);
            r.sub = S(R.string.job_av_sub, av[0]) + " " + took;
            r.hits = j.hits();
            return r;
        }
        if (j.cmd.equals("rguard check")) {
            int[] n = Report.counts(j.find("== Root Guard:"));
            if (n != null) {
                r.level = n[0] > 0 ? 2 : n[1] > 0 ? 1 : 0;
                r.title = n[0] > 0 ? S(R.string.job_chk_bad, n[0]) : n[1] > 0 ? S(R.string.job_chk_warn, n[1]) : S(R.string.job_chk_ok);
                r.sub = took;
                for (String l : Report.alerts(android.text.TextUtils.join("\n", j.lines)))
                    r.hits.add(new String[]{String.valueOf(Report.level(l)), "", l.substring(l.indexOf(']') + 1).trim()});
                return r;
            }
        }
        String vd = j.cmd.startsWith("rguard scan ") ? j.find("Kết luận: ") != null ? j.find("Kết luận: ") : j.find("Verdict: ") : null;
        if (vd != null) {
            r.level = vd.contains("NGUY HIỂM") || vd.contains("DANGER") ? 2 : vd.contains("CẦN XEM") || vd.contains("REVIEW") ? 1 : 0;
            r.title = vd.substring(vd.indexOf(':') + 2);
            for (String l : j.lines) if (Report.level(l.trim()) > 0) r.hits.add(new String[]{String.valueOf(Report.level(l.trim())), "", l.trim().substring(l.trim().indexOf(']') + 1).trim()});
            r.sub = j.lines.isEmpty() ? "" : j.lines.get(0).replace("==", "").trim();
            return r;
        }
        if (j.find("BASELINE_ASK") != null) {
            r.level = 1; r.title = S(R.string.job_base_ask); r.sub = S(R.string.job_base_ask_d);
            for (String l : j.lines) if (l.startsWith("[")) r.hits.add(new String[]{String.valueOf(Math.max(1, Report.level(l))), "", l.substring(l.indexOf(']') + 1).trim()});
            r.act = R.string.job_base_go; r.actCmd = "rguard baseline -y";
            return r;
        }
        if (j.cmd.equals("rguard update")) {
            boolean avail = j.find("UPDATE_AVAILABLE") != null, none = j.find("UPDATE_NONE") != null;
            if (avail || none) {
                r.title = S(avail ? R.string.job_up_new : R.string.job_up_none);
                StringBuilder b = new StringBuilder();
                for (String l : j.lines) if (l.contains("[CÓ BẢN MỚI]") || l.contains("[NEW]")) b.append(b.length() > 0 ? "\n" : "").append(l.trim().replaceAll(" *\\[[^]]*\\]$", ""));
                r.sub = b.toString();
                if (avail) {
                    // chỉ có RootGuardK mới: nút chỉ tải về, không cài
                    String al = j.find("UPDATE_AVAILABLE");
                    boolean onlyKpm = al.contains("module=- ") && al.contains("app=- ");
                    r.act = onlyKpm ? R.string.kpm_get : R.string.btn_update_install;
                    r.actCmd = onlyKpm ? "rguard update install kpm" : "rguard update install";
                }
                return r;
            }
        }
        String ud = j.find("UPDATE_DONE");
        if (ud != null) {
            boolean ok = ud.contains("=ok"), trial = ud.contains("kpm=trial"), keep = ud.contains("kpm=keep"), maint = ud.contains("=maint"), bad = ud.contains("=fail") || ud.contains("=manual");
            r.level = maint || bad ? 1 : 0;
            r.title = S(maint ? R.string.job_in_maint : trial ? R.string.job_in_trial : keep ? R.string.job_in_keep : bad ? R.string.job_in_part : ud.contains("none") ? R.string.job_up_none : R.string.job_in_ok);
            r.sub = S(maint ? R.string.job_in_maint_d : ud.contains("app=started") ? R.string.job_in_app_d : ok ? R.string.job_in_ok_d : R.string.job_in_other_d);
            if (trial || keep) r.sub = S(trial ? host.kpmHow() : R.string.kpm_try_d) + (ok || ud.contains("app=started") ? "\n\n" + r.sub : "");
            if (ok) { r.act = R.string.job_reboot; r.actCmd = "rguard update reboot"; } else if (maint) { r.act = R.string.job_again; r.actCmd = j.cmd; }
            return r;
        }
        if (j.cmd.equals("rguard kpm why") && j.rc == 0) {
            r.title = S(R.string.kpm_why);
            StringBuilder b = new StringBuilder();
            for (String l : j.lines) {
                String t = l.trim();
                if (t.isEmpty() || t.startsWith("==")) continue;
                if (Report.level(t) > 0) { r.level = 1; r.hits.add(new String[]{"1", "", t.substring(t.indexOf(']') + 1).trim()}); }
                else b.append(b.length() > 0 ? "\n" : "").append(t);
            }
            r.sub = b.toString();
            return r;
        }
        if (j.cmd.startsWith("rguard selftest") && j.rc == 0) {
            Report.Parsed p = Report.parse(RgFiles.read(a, "selftest.txt"));
            r.level = p.bad() > 0 ? 1 : 0;
            r.title = S(R.string.job_test, p.ok(), p.bad());
            r.sub = took;
            for (String f : p.fails) r.hits.add(new String[]{"1", "", f});
            r.act = R.string.btn_send_log; r.actCmd = "#log";
            return r;
        }
        if (j.cmd.startsWith("rguard test")) {
            int[] n = j.testResult();
            if (n[0] + n[1] > 0) {
                r.level = n[1] > 0 ? 1 : 0;
                r.title = S(R.string.job_test, n[0], n[1]);
                r.sub = took;
                for (String l : j.lines) if (l.matches("^ *\\[(TRƯỢT|FAIL|LỌT|LEAK|SAI|WRONG|SÓT|MISSED)\\].*")) r.hits.add(new String[]{"1", "", l.trim()});
                if (j.cmd.equals("rguard test kpm")) { r.act = R.string.kn_result; r.actCmd = "#kpm"; }
                return r;
            }
        }
        if (j.cmd.equals("rguard kernel xuat") && j.rc == 0) {
            String k = KernelInfo.fileName(j.find("KERNEL_OUT "));
            if (k != null) {
                r.title = S(R.string.kn_boot_ok);
                r.sub = S(R.string.kn_boot_how, k);
                r.act = R.string.kn_post; r.actCmd = "#kpm";
                return r;
            }
        }
        if (j.cmd.equals("rguard kernel") && j.rc == 0) {
            for (String l : j.lines) if (l.matches("^\\[(THIẾU|CHÚ Ý|MISSING|WARN)\\] .*")) r.hits.add(new String[]{l.startsWith("[THIẾU]") || l.startsWith("[MISSING]") ? "2" : "1", "", l.substring(l.indexOf(']') + 1).trim()});
            for (String l : j.lines) if (l.matches("^\\[(TRƯỢT|FAIL)\\] .*")) r.hits.add(new String[]{"2", "", l.substring(l.indexOf(']') + 1).trim()});
            r.hits.sort((x, y) -> y[0].compareTo(x[0]));
            int miss = 0;
            for (String[] h : r.hits) if (h[0].equals("2")) miss++;
            r.level = r.hits.isEmpty() ? 0 : 1;
            r.title = miss > 0 ? S(R.string.kn_miss, miss) : S(R.string.kn_full);
            r.sub = S(R.string.kn_help);
            r.act = R.string.kn_result; r.actCmd = "#kpm";
            return r;
        }
        r.level = j.rc == 0 ? 0 : 2;
        r.title = S(j.rc == 0 ? R.string.job_done : R.string.job_failed);
        r.sub = end;
        if (j.rc != 0 && j.cmd.matches("rguard (av (scan|update|clamav).*|rules update|update)")) { r.act = R.string.job_again; r.actCmd = j.cmd; }
        return r;
    }

    private String dur(long s) { return s < 60 ? S(R.string.job_sec, s) : S(R.string.job_min, s / 60, s % 60); }

    private void ended(LinearLayout c, Job j) {
        Result r = result(j);
        int col = r.level == 0 ? Ui.OK : r.level == 1 ? Ui.WARN : Ui.RED;
        c.setBackground(Ui.outlined(a, mix(Ui.CARD, col, 0.10f), Ui.alpha(col, 0x66), Ui.R_CARD));
        TextView t = Ui.title(a, (r.level == 0 ? "✓  " : "⚠\uFE0E  ") + r.title, 17);
        t.setTextColor(r.level == 2 ? 0xFFFF8A85 : col);
        c.addView(t);
        if (!r.sub.isEmpty()) {
            TextView s = Ui.text(a, 14, Ui.DIM);
            s.setText(r.sub);
            c.addView(s, lp(0, 6));
        }
        boolean av = j.cmd.startsWith("rguard av scan");
        int max = av ? 5 : 4;
        for (int i = 0; i < r.hits.size() && i < max; i++) {
            final String[] h = r.hits.get(i);
            LinearLayout b = Ui.col(a);
            b.setBackground(Ui.round(a, Ui.CARD2, 14));
            b.setPadding(px(12), px(10), px(12), px(10));
            final String pkg = av ? pkgOf(h[1]) : null;
            if (!h[1].isEmpty()) b.addView(Ui.title(a, pkg != null ? appName(pkg) : h[1], 15));
            TextView w = Ui.text(a, 13, h[1].isEmpty() ? Ui.TEXT : Ui.DIM);
            w.setText((pkg != null && !appName(pkg).equals(pkg) ? pkg + "\n" : "") + h[2].replaceAll(";$", ""));
            w.setMaxLines(4);
            w.setEllipsize(android.text.TextUtils.TruncateAt.END);
            b.addView(w);
            if (pkg != null) {
                Button see = Ui.secondary(a, S(R.string.job_app));
                see.setOnClickListener(v -> host.manageApp(pkg));
                Button q = Ui.secondary(a, S("2".equals(h[0]) ? R.string.job_uninstall : R.string.job_quar));
                q.setOnClickListener(v -> host.secureShow(new AlertDialog.Builder(a).setTitle(q.getText())
                        .setMessage(S("2".equals(h[0]) ? R.string.job_uninstall_q : R.string.job_quar_q, pkg))
                        .setPositiveButton(q.getText(), (x, y) -> host.run("rguard app " + ("2".equals(h[0]) ? "uninstall " : "quarantine ") + pkg))
                        .setNegativeButton(S(R.string.btn_cancel), null).create()));
                addRow(b, q, see);
            }
            c.addView(b, lp(0, 8));
        }
        if (r.hits.size() > max) {
            TextView m = Ui.text(a, 13, Ui.DIM);
            m.setText(S(R.string.job_rest, r.hits.size() - max));
            c.addView(m, lp(0, 8));
        }
        if (r.act != 0) {
            Button go = Ui.primary(a, S(r.act));
            go.setOnClickListener(v -> act(j, r.actCmd));
            c.addView(go, lp(46, 10));
        }
        if (j.detail) { addLog(c, j); showLog(j); }
        Button ok = Ui.secondary(a, S(j.state == Job.State.NOROOT ? R.string.job_later : R.string.job_close));
        ok.setOnClickListener(v -> host.closeJob());
        addRow(c, j.lines.isEmpty() ? null : more(c, j), ok);
        if (j.detail) addDetailTools(c, j);
    }

    private void act(Job j, String cmd) {
        if ("#gate".equals(cmd)) host.openGateThen(j.cmd);
        else if ("#log".equals(cmd)) host.sendLog();
        else if ("#kpm".equals(cmd)) host.sendKpm();
        else if ("#attach".equals(cmd)) JobRunner.reattach(j.busyWith);
        else host.run(cmd);
    }

    /** tên mục quét "com.app" hoặc "com.app/split…" -> tên gói; tệp (apk trong Download) -> null */
    static String pkgOf(String n) {
        String p = n.split("[/ ]")[0];
        return p.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+") && !p.matches("(?i).*\\.(apk|apks|xapk|zip|so|dex|jar|sh)") ? p : null;
    }

    private static int mix(int x, int y, float f) {
        int r = 0xFF;
        for (int s = 16; s >= 0; s -= 8) r = r << 8 | Math.round(((x >> s) & 255) * (1 - f) + ((y >> s) & 255) * f);
        return r;
    }
}
