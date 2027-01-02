package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Màn Quản lý app (Cài đặt › Công cụ) và hộp chọn app để bảo vệ bộ nhớ.
 * Mọi thao tác root đi qua Apps.SCRIPT (đối số qua stdin). Cổng root đóng: nút xám + dòng gợi ý, vẫn xem được danh sách.
 */
final class AppManager {
    interface Done { void changed(); }

    private final Activity a;
    private final Done done;
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    final AppIcons icons;

    Dialog dialog;
    boolean root, maintOpen = true;
    Apps.State state = new Apps.State();
    final List<Apps.Info> all = new ArrayList<>();
    final List<Apps.Info> shown = new ArrayList<>();
    int filter = Apps.F_USER;
    String query = "";
    private String launcher;
    private boolean closed;
    private TextView hint, count;
    private LinearLayout chips;
    private final Adapter adapter = new Adapter();

    AppManager(Activity a, Done done) {
        this.a = a;
        this.done = done;
        icons = new AppIcons(a);
        String m = RgFiles.kv(a, "gate.txt").getOrDefault("maint", "");
        maintOpen = !m.startsWith("KHOA");
        try {
            android.content.pm.ResolveInfo ri = a.getPackageManager().resolveActivity(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0);
            if (ri != null && ri.activityInfo != null) launcher = ri.activityInfo.packageName;
        } catch (Exception ignored) { }
    }

    private String S(int id, Object... x) { return x.length == 0 ? a.getString(id) : a.getString(id, x); }
    private int px(float dp) { return Ui.px(a, dp); }
    private void toast(String s) { Tip.makeText(a, s, Tip.LENGTH_LONG).show(); }
    private AlertDialog show(AlertDialog d) { Ui.secure(a, d.getWindow()); d.show(); return d; }

    // ======================= màn danh sách =======================
    Dialog open() { return open(true); }

    /** mở và lọc sẵn đúng một app */
    Dialog open(String pkg) { filter = Apps.F_ALL; query = pkg; return open(true); }

    /** load=false: không nạp (test đặt dữ liệu bằng setData) */
    Dialog open(boolean load) {
        dialog = new Dialog(a, android.R.style.Theme_DeviceDefault_NoActionBar);
        dialog.setContentView(buildList());
        Ui.secure(a, dialog.getWindow());
        if (dialog.getWindow() != null) {
            dialog.getWindow().setStatusBarColor(Ui.BG);
            dialog.getWindow().setNavigationBarColor(Ui.CARD);
        }
        dialog.setOnDismissListener(d -> { closed = true; icons.stop(); bg.shutdownNow(); });
        dialog.show();
        if (load) reload();
        return dialog;
    }

    private View buildList() {
        LinearLayout col = Ui.col(a);
        col.setBackgroundColor(Ui.BG);
        col.addView(topBar(S(R.string.am_title), () -> dialog.dismiss(), this::reload));
        EditText q = search(S(R.string.am_search));
        q.setText(query);
        q.addTextChangedListener(new Watch(s -> { query = s; apply(); }));
        LinearLayout ql = new LinearLayout(a);
        ql.setPadding(px(12), px(4), px(12), 0);
        ql.addView(q, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(ql);
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        chips = new LinearLayout(a);
        chips.setPadding(px(8), px(6), px(8), px(6));
        hs.addView(chips);
        col.addView(hs);
        paintChips();
        hint = Ui.text(a, 13, Ui.WARN);
        hint.setPadding(px(16), px(2), px(16), px(6));
        col.addView(hint);
        ListView lv = new ListView(a);
        lv.setDivider(null);
        lv.setAdapter(adapter);
        lv.setOnItemClickListener((p, v, pos, id) -> detail(shown.get(pos)));
        col.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        count = Ui.text(a, 12, Ui.DIM);
        count.setPadding(px(16), px(4), px(16), px(6));
        col.addView(count);
        paintHint();
        return col;
    }

    private LinearLayout topBar(String title, Runnable back, Runnable refresh) {
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(Ui.CARD);
        top.setPadding(px(6), px(6), px(6), px(6));
        Button b = chip("‹");
        b.setTextSize(20);
        b.setContentDescription(S(R.string.btn_close));
        b.setOnClickListener(v -> back.run());
        top.addView(b, chipLp());
        TextView t = Ui.title(a, title, 18);
        t.setPadding(px(8), 0, px(8), 0);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (refresh != null) {
            Button r = chip("⟳");
            r.setTextSize(18);
            r.setContentDescription(S(R.string.fm_refresh));
            r.setOnClickListener(v -> refresh.run());
            top.addView(r, chipLp());
        }
        return top;
    }

    private Button chip(String s) {
        Button b = Ui.chip(a, s);
        b.setMinWidth(px(44));
        b.setMinimumWidth(px(44));
        b.setMinHeight(px(44));
        b.setMinimumHeight(px(44));
        return b;
    }

    private LinearLayout.LayoutParams chipLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(44));
        lp.setMargins(px(3), 0, px(3), 0);
        return lp;
    }

    private EditText search(String h) {
        EditText q = new EditText(a);
        q.setHint(h);
        q.setSingleLine(true);
        q.setTextSize(15);
        q.setTextColor(Ui.TEXT);
        q.setHintTextColor(Ui.DIM);
        q.setMinHeight(px(48));
        return q;
    }

    private static final int[] FILTERS = {Apps.F_USER, Apps.F_SYSTEM, Apps.F_ALL, Apps.F_ROOT, Apps.F_PROT, Apps.F_WATCH, Apps.F_QUAR};
    private static final int[] FILTER_NAMES = {R.string.am_f_user, R.string.am_f_system, R.string.am_f_all, R.string.am_f_root,
            R.string.am_f_prot, R.string.am_f_watch, R.string.am_f_quar};

    private void paintChips() {
        chips.removeAllViews();
        for (int i = 0; i < FILTERS.length; i++) {
            final int f = FILTERS[i];
            Button b = chip(S(FILTER_NAMES[i]));
            boolean on = f == filter;
            b.setBackground(Ui.round(a, on ? Ui.RED : Ui.CARD2, 14));
            b.setTextColor(on ? 0xFFFFFFFF : Ui.TEXT);
            b.setOnClickListener(v -> { filter = f; paintChips(); apply(); });
            chips.addView(b, chipLp());
        }
    }

    private void paintHint() {
        if (hint == null) return;
        String h = !root ? S(R.string.am_need_root) : !state.rg ? S(R.string.am_no_module) : "";
        hint.setText(h);
        hint.setVisibility(h.isEmpty() ? View.GONE : View.VISIBLE);
    }

    void reload() {
        if (count != null) count.setText(S(R.string.fm_loading));
        bg.execute(() -> {
            boolean r = false;
            Apps.State st = null;
            Fs.Result res = Apps.run(1 << 20, "info");
            if (res.ok() && res.out.length() > 0) { r = true; st = Apps.parseInfo(res.out); }
            if (st == null) st = Apps.fromSync(a);
            List<Apps.Info> l = Apps.installed(a, st);
            final boolean fr = r;
            final Apps.State fst = st;
            ui.post(() -> { if (!closed) setData(fr, fst, l); });
        });
    }

    /** dữ liệu cho màn (cũng dùng trong test) */
    void setData(boolean r, Apps.State st, List<Apps.Info> l) {
        root = r;
        state = st;
        all.clear();
        all.addAll(l);
        paintHint();
        apply();
    }

    private void apply() {
        shown.clear();
        shown.addAll(Apps.filter(all, filter, query));
        adapter.notifyDataSetChanged();
        if (count != null) count.setText(S(R.string.am_count, shown.size(), all.size()));
    }

    /** dòng phụ: gói, uid, nhãn trạng thái */
    String sub(Apps.Info i) {
        StringBuilder b = new StringBuilder(i.pkg).append("\nuid ").append(i.uid);
        if (i.system) b.append(" · ").append(S(R.string.am_b_system));
        if (!i.installed) b.append(" · ").append(S(R.string.am_b_removed));
        else if (!i.enabled) b.append(" · ").append(S(R.string.am_b_disabled));
        return b.toString();
    }

    /** nhãn màu bên phải: ROOT, khiên, mắt, cách ly */
    String badges(Apps.Info i) {
        StringBuilder b = new StringBuilder();
        if (i.root) b.append("ROOT ");
        if (i.prot) b.append("🛡 ");
        if (i.watched) b.append("👁 ");
        if (i.quarantined) b.append("⛔");
        return b.toString().trim();
    }

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int pos, View cv, ViewGroup parent) {
            AppRow r = cv instanceof LinearLayout && cv.getTag() instanceof AppRow ? (AppRow) cv.getTag() : new AppRow(a);
            Apps.Info i = shown.get(pos);
            r.bind(icons, i, sub(i), badges(i), i.root || i.quarantined ? Ui.RED : Ui.OK);
            return r.row;
        }
    }

    /** một dòng app: biểu tượng, tên, gói/uid, nhãn */
    static final class AppRow {
        final LinearLayout row;
        final ImageView ic;
        final TextView name, sub, badge;

        AppRow(Activity a) {
            row = new LinearLayout(a);
            row.setTag(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Ui.px(a, 64));
            row.setPadding(Ui.px(a, 14), Ui.px(a, 6), Ui.px(a, 14), Ui.px(a, 6));
            ic = new ImageView(a);
            row.addView(ic, new LinearLayout.LayoutParams(Ui.px(a, 40), Ui.px(a, 40)));
            LinearLayout tc = Ui.col(a);
            tc.setPadding(Ui.px(a, 12), 0, Ui.px(a, 8), 0);
            name = Ui.text(a, 15, Ui.TEXT);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tc.addView(name);
            sub = Ui.text(a, 12, Ui.DIM);
            tc.addView(sub);
            row.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            badge = Ui.text(a, 12, Ui.OK);
            badge.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(badge);
        }

        void bind(AppIcons icons, Apps.Info i, String subText, String badgeText, int badgeColor) {
            icons.bind(ic, i.pkg, i.ai);
            name.setText(i.label.isEmpty() ? i.pkg : i.label);
            sub.setText(subText);
            badge.setText(badgeText);
            badge.setTextColor(badgeColor);
            badge.setVisibility(badgeText.isEmpty() ? View.GONE : View.VISIBLE);
            row.setAlpha(i.installed ? 1f : 0.6f);
        }
    }

    // ======================= chi tiết một app =======================
    Dialog detail(Apps.Info i) {
        Dialog d = new Dialog(a, android.R.style.Theme_DeviceDefault_NoActionBar);
        LinearLayout col = Ui.col(a);
        col.setBackgroundColor(Ui.BG);
        col.addView(topBar(i.label.isEmpty() ? i.pkg : i.label, d::dismiss, null));
        ScrollView sv = new ScrollView(a);
        LinearLayout body = Ui.col(a);
        body.setPadding(0, 0, 0, px(16));
        sv.addView(body);
        col.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        fillDetail(body, i, d);
        d.setContentView(col);
        Ui.secure(a, d.getWindow());
        d.show();
        return d;
    }

    private void fillDetail(LinearLayout body, Apps.Info i, Dialog d) {
        body.removeAllViews();
        // đầu: biểu tượng + tên + gói + phiên bản
        LinearLayout head = Ui.card(a);
        LinearLayout hr = new LinearLayout(a);
        hr.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = new ImageView(a);
        icons.bind(ic, i.pkg, i.ai);
        hr.addView(ic, new LinearLayout.LayoutParams(px(52), px(52)));
        LinearLayout ht = Ui.col(a);
        ht.setPadding(px(12), 0, 0, 0);
        ht.addView(Ui.title(a, i.label.isEmpty() ? i.pkg : i.label, 18));
        TextView pk = Ui.text(a, 13, Ui.DIM);
        pk.setText(i.pkg + "\nuid " + i.uid + (i.version.isEmpty() ? "" : " · v" + i.version + " (" + i.versionCode + ")"));
        pk.setTextIsSelectable(true);
        ht.addView(pk);
        hr.addView(ht, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        head.addView(hr);
        TextView st = Ui.text(a, 13, Ui.TEXT);
        st.setText(statusText(i));
        st.setPadding(0, px(10), 0, 0);
        head.addView(st);
        if (Apps.core(i.pkg, launcher)) {
            TextView cw = Ui.text(a, 13, Ui.WARN);
            cw.setText("⚠ " + S(R.string.am_s_core));
            cw.setPadding(0, px(6), 0, 0);
            head.addView(cw);
        }
        body.addView(head, Ui.cardLp(a));

        boolean self = Apps.untouchable(i.pkg), keep = Apps.noDestroy(i.pkg);
        LinearLayout act = Ui.card(a);
        act.addView(Ui.title(a, S(R.string.am_actions), 16));
        String need = self ? S(R.string.am_self) : !root ? S(R.string.am_need_root) : keep ? S(R.string.am_apatch) : "";
        if (!need.isEmpty()) {
            TextView h = Ui.text(a, 13, Ui.WARN);
            h.setText(need);
            h.setPadding(0, px(4), 0, px(4));
            act.addView(h);
        }
        boolean can = root && !self;
        LinearLayout grid = Ui.col(a);
        act.addView(grid);
        List<Button> btns = new ArrayList<>();
        btns.add(btn(S(R.string.am_stop), can && i.installed, false, () -> doAction(i, d, body, "stop", false)));
        if (!i.installed) btns.add(btn(S(R.string.am_restore), can, false, () -> doAction(i, d, body, "restore", false)));
        else if (!i.enabled) btns.add(btn(S(R.string.am_enable), can, false, () -> doAction(i, d, body, "enable", false)));
        else btns.add(btn(S(R.string.am_disable), can && !keep, false, () -> confirm(i, d, body, "disable", S(R.string.am_disable_q))));
        if (i.installed) btns.add(btn(S(R.string.am_uninstall), can && !keep, true, () -> uninstallDialog(i, d, body)));
        btns.add(btn(S(R.string.am_clear), can && !keep && i.installed, true, () -> confirm(i, d, body, "clear", S(R.string.am_clear_q))));
        if (i.quarantined) btns.add(btn(S(R.string.am_unquar), can, false, () -> doAction(i, d, body, "unquarantine", false)));
        else btns.add(btn(S(R.string.am_quar), can && !keep && i.installed, true, () -> confirm(i, d, body, "quarantine",
                S(state.fw ? R.string.am_quar_q_fw : state.rg ? R.string.am_quar_q : R.string.am_quar_q_lite))));
        btns.add(btn(S(R.string.am_perms), root && i.installed, false, () -> perms(i)));
        btns.add(btn(S(R.string.am_sysinfo), true, false, () -> sysInfo(i.pkg)));
        grid2(grid, btns);
        body.addView(act, Ui.cardLp(a));

        // Root Guard: bảo vệ bộ nhớ + theo dõi (cần bảo trì của RootGuardK)
        LinearLayout rg = Ui.card(a);
        rg.addView(Ui.title(a, S(R.string.am_rg_title), 16));
        boolean mt = root && maintOpen && !self && i.installed;
        String h2 = !root ? S(R.string.am_need_root) : !state.rg ? S(R.string.am_no_module) : !maintOpen ? S(R.string.am_need_maint) : "";
        if (!h2.isEmpty()) {
            TextView h = Ui.text(a, 13, Ui.WARN);
            h.setText(h2);
            h.setPadding(0, px(4), 0, px(4));
            rg.addView(h);
        }
        TextView wt = Ui.text(a, 13, Ui.DIM);
        wt.setText(S(R.string.am_watch_text));
        wt.setPadding(0, px(4), 0, px(6));
        rg.addView(wt);
        List<Button> rb = new ArrayList<>();
        rb.add(btn(S(Apps.alwaysProtected(i.pkg) && i.prot ? R.string.am_prot_always : i.prot ? R.string.am_prot_off : R.string.am_prot_on), root && maintOpen && i.installed && !(Apps.alwaysProtected(i.pkg) && i.prot), false, () -> protect(i, !i.prot, d, body)));
        rb.add(btn(S(i.watched ? R.string.am_watch_off : R.string.am_watch_on), mt && state.rg, false,
                () -> doAction(i, d, body, i.watched ? "watch-del" : "watch-add", false)));
        if (i.watched) rb.add(btn(S(R.string.am_watch_accept), mt && state.rg, false, () -> doAction(i, d, body, "watch-accept", false)));
        // app tự động hoá: thu hồi được cả khi chưa mở bảo trì, đăng ký thì phải mở
        if (i.auto) rb.add(btn(S(R.string.am_auto_off), root && state.rg, true, () -> confirm(i, d, body, "auto-del", S(R.string.am_auto_off_q))));
        else if (i.root && !i.system && !keep) rb.add(btn(S(R.string.am_auto_on), mt && state.rg, false, () -> confirm(i, d, body, "auto-add", S(R.string.am_auto_on_q))));
        grid2(rg, rb);
        body.addView(rg, Ui.cardLp(a));
    }

    String statusText(Apps.Info i) {
        StringBuilder b = new StringBuilder();
        b.append(S(i.system ? R.string.am_s_system : R.string.am_s_user));
        if (!i.installed) b.append("\n").append(S(R.string.am_s_removed));
        else if (!i.enabled) b.append("\n").append(S(R.string.am_s_disabled));
        if (i.quarantined) b.append("\n").append(S(R.string.am_s_quar));
        b.append("\n").append(S(i.root ? R.string.am_s_root : R.string.am_s_noroot));
        if (i.prot) b.append("\n").append(S(R.string.am_s_prot));
        if (i.watched) b.append("\n").append(S(R.string.am_s_watch));
        if (i.auto) b.append("\n").append(S(R.string.am_s_auto));
        return b.toString();
    }

    private Button btn(String label, boolean enabled, boolean danger, Runnable r) {
        Button b = Ui.secondary(a, label);
        b.setTextSize(14);
        if (danger) b.setTextColor(Ui.RED);
        b.setEnabled(enabled);
        b.setAlpha(enabled ? 1f : 0.45f);
        b.setOnClickListener(v -> r.run());
        return b;
    }

    /** nút hai cột, cao 48dp */
    private void grid2(LinearLayout into, List<Button> bs) {
        for (int k = 0; k < bs.size(); k += 2) {
            LinearLayout r = new LinearLayout(a);
            for (int j = k; j < k + 2; j++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(48), 1);
                lp.setMargins(j == k ? 0 : px(8), px(8), 0, 0);
                if (j < bs.size()) r.addView(bs.get(j), lp);
                else r.addView(new View(a), lp);
            }
            into.addView(r);
        }
    }

    private void sysInfo(String pkg) {
        try {
            a.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)));
        } catch (Exception e) { toast(String.valueOf(e.getMessage())); }
    }

    /** gỡ: app người dùng gỡ hẳn; app hệ thống: mặc định Tắt (an toàn), hoặc gỡ cho người dùng 0 (cảnh báo mạnh) */
    AlertDialog uninstallDialog(Apps.Info i, Dialog d, LinearLayout body) {
        AlertDialog.Builder b = new AlertDialog.Builder(a).setTitle(S(R.string.am_uninstall_t, i.label));
        if (!i.system) {
            b.setMessage(S(R.string.am_uninstall_q)).setPositiveButton(S(R.string.am_uninstall), (x, y) -> guarded(i, d, body, "uninstall"))
                    .setNegativeButton(S(R.string.btn_cancel), null);
        } else {
            b.setMessage(S(R.string.am_uninstall_sys_q))
                    .setPositiveButton(S(R.string.am_disable), (x, y) -> guarded(i, d, body, "disable"))
                    .setNeutralButton(S(R.string.am_uninstall_user), (x, y) -> show(new AlertDialog.Builder(a)
                            .setTitle(S(R.string.am_warn_t)).setMessage(S(R.string.am_uninstall_user_q))
                            .setPositiveButton(S(R.string.am_uninstall_user), (p, q) -> guarded(i, d, body, "uninstall-user"))
                            .setNegativeButton(S(R.string.btn_cancel), null).create()))
                    .setNegativeButton(S(R.string.btn_cancel), null);
        }
        return show(b.create());
    }

    private void confirm(Apps.Info i, Dialog d, LinearLayout body, String action, String msg) {
        show(new AlertDialog.Builder(a).setTitle(i.label).setMessage(msg)
                .setPositiveButton(S(R.string.am_continue), (x, y) -> {
                    if (action.equals("clear")) {   // xoá dữ liệu: hỏi lần hai
                        show(new AlertDialog.Builder(a).setTitle(S(R.string.am_warn_t)).setMessage(S(R.string.am_clear_q2, i.label))
                                .setPositiveButton(S(R.string.am_clear), (p, q) -> guarded(i, d, body, action))
                                .setNegativeButton(S(R.string.btn_cancel), null).create());
                    } else guarded(i, d, body, action);
                })
                .setNegativeButton(S(R.string.btn_cancel), null).create());
    }

    /** gói lõi của hệ thống: thêm một lần xác nhận màu đỏ rồi mới gửi -f */
    private void guarded(Apps.Info i, Dialog d, LinearLayout body, String action) {
        if (!Apps.core(i.pkg, launcher)) { doAction(i, d, body, action, false); return; }
        AlertDialog x = show(new AlertDialog.Builder(a).setTitle(S(R.string.am_core_t)).setMessage(S(R.string.am_core_q, i.pkg))
                .setPositiveButton(S(R.string.am_core_yes), (p, q) -> doAction(i, d, body, action, true))
                .setNegativeButton(S(R.string.btn_cancel), null).create());
        Button y = x.getButton(AlertDialog.BUTTON_POSITIVE);
        if (y != null) y.setTextColor(Ui.RED);
    }

    void doAction(Apps.Info i, Dialog d, LinearLayout body, String action, boolean force) {
        String[] args = Apps.args(action, i.pkg, force);
        if (args == null) { toast(S(R.string.am_refused)); return; }
        toast(S(R.string.apm_busy));
        bg.execute(() -> {
            Fs.Result r = Apps.run(64 * 1024, args);
            String last = Apps.last(r.out);
            if ("OK".equals(last)) Gate.syncAsRoot();
            ui.post(() -> {
                if (closed) return;
                toast(message(last, r));
                if ("OK".equals(last)) afterOk(i, action, d, body);
            });
        });
    }

    String message(String last, Fs.Result r) {
        if (last.isEmpty()) return S(R.string.apm_noroot);
        if ("OK".equals(last)) return S(R.string.fm_done);
        if ("CAM".equals(last)) return S(R.string.am_refused);
        if ("KHOA".equals(last)) return S(R.string.apm_need_maint);
        if ("NORG".equals(last)) return S(R.string.am_no_module);
        return S(R.string.apm_err, last.replaceFirst("^LOI ", ""));
    }

    /** cập nhật ngay trạng thái hiện trên màn rồi nạp lại cả danh sách */
    private void afterOk(Apps.Info i, String action, Dialog d, LinearLayout body) {
        switch (action) {
            case "disable": i.enabled = false; break;
            case "enable": i.enabled = true; break;
            case "restore": i.installed = true; break;
            case "uninstall": case "uninstall-user": i.installed = false; break;
            case "quarantine": i.quarantined = true; state.quar.add(i.pkg); break;
            case "unquarantine": i.quarantined = false; i.suspended = false; state.quar.remove(i.pkg); break;
            case "watch-add": i.watched = true; state.watch.add(i.pkg); break;
            case "watch-del": i.watched = false; state.watch.remove(i.pkg); break;
            case "auto-add": i.auto = true; i.enabled = true; state.auto.add(i.pkg); break;
            case "auto-del": i.auto = false; i.enabled = false; state.auto.remove(i.pkg); break;
        }
        if (action.equals("uninstall") && d != null) d.dismiss();
        else if (body != null) fillDetail(body, i, d);
        reload();
        if (done != null) done.changed();
    }

    private void protect(Apps.Info i, boolean add, Dialog d, LinearLayout body) {
        toast(S(R.string.apm_busy));
        bg.execute(() -> {
            String r = Gate.protect(add, i.pkg);
            if ("OK".equals(r)) Gate.syncAsRoot();
            ui.post(() -> {
                if (closed) return;
                String msg = r == null ? S(R.string.apm_noroot) : "OK".equals(r) ? S(add ? R.string.apm_done_on : R.string.apm_done_off, i.label)
                        : "KHOA".equals(r) ? S(R.string.apm_need_maint) : S(R.string.apm_err, r.replaceFirst("^LOI ", ""));
                toast(msg);
                if ("OK".equals(r)) {
                    i.prot = add;
                    if (add) state.prot.add(i.uid); else state.prot.remove(i.uid);
                    fillDetail(body, i, d);
                    apply();
                    if (done != null) done.changed();
                }
            });
        });
    }

    // ======================= quyền =======================
    void perms(Apps.Info i) {
        toast(S(R.string.fm_loading));
        bg.execute(() -> {
            String[] args = {"dump", i.pkg};
            Fs.Result r = Apps.run(1 << 20, args);
            Apps.Detail det = r.out.isEmpty() ? null : Apps.parseDump(r.out, i.pkg);
            ui.post(() -> {
                if (closed) return;
                if (det == null) { toast(S(R.string.apm_noroot)); return; }
                permsDialog(i, det);
            });
        });
    }

    Dialog permsDialog(Apps.Info i, Apps.Detail det) {
        Dialog d = new Dialog(a, android.R.style.Theme_DeviceDefault_NoActionBar);
        LinearLayout col = Ui.col(a);
        col.setBackgroundColor(Ui.BG);
        col.addView(topBar(S(R.string.am_perms_t, i.label.isEmpty() ? i.pkg : i.label), d::dismiss, () -> { d.dismiss(); perms(i); }));
        ScrollView sv = new ScrollView(a);
        LinearLayout body = Ui.col(a);
        body.setPadding(0, 0, 0, px(16));
        sv.addView(body);
        col.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout rc = Ui.card(a);
        rc.addView(Ui.title(a, S(R.string.am_p_runtime, det.runtime.size()), 16));
        if (det.runtime.isEmpty()) rc.addView(dim(S(R.string.am_p_none)));
        for (Apps.Perm p : det.runtime) {
            rc.addView(switchRow(Apps.shortPerm(p.name), p.name + (p.fixed ? " · " + S(R.string.am_p_fixed) : ""), p.granted,
                    root && !p.fixed && !Apps.untouchable(i.pkg), (on, rv) -> permSet(i, on ? "grant" : "revoke", p.name, rv)));
        }
        body.addView(rc, Ui.cardLp(a));

        LinearLayout oc = Ui.card(a);
        oc.addView(Ui.title(a, S(R.string.am_p_special), 16));
        for (String op : Apps.SPECIAL_OPS) {
            String m = det.ops.get(op);
            if (m == null && !op.equals("SYSTEM_ALERT_WINDOW") && !op.equals("REQUEST_INSTALL_PACKAGES")) continue;
            boolean allowed = "allow".equals(m);
            oc.addView(switchRow(op, S(R.string.am_p_mode, m == null ? "default" : m), allowed, root && !Apps.untouchable(i.pkg),
                    (on, rv) -> opSet(i, op, on ? "allow" : "ignore", rv)));
        }
        body.addView(oc, Ui.cardLp(a));

        LinearLayout ro = Ui.card(a);
        ro.addView(Ui.title(a, S(R.string.am_p_readonly), 16));
        ro.addView(dim(S(R.string.am_p_readonly_text)));
        ro.addView(roRow(S(R.string.am_p_a11y), det.a11y, android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
        ro.addView(roRow(S(R.string.am_p_listener), det.listener, "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
        ro.addView(roRow(S(R.string.am_p_admin), det.admin, android.provider.Settings.ACTION_SECURITY_SETTINGS));
        if (!det.sig.isEmpty() || !det.installer.isEmpty()) {
            TextView s = dim((det.installer.isEmpty() ? "" : S(R.string.am_p_installer, det.installer) + "\n")
                    + (det.sig.isEmpty() ? "" : S(R.string.am_p_sig, det.sig)));
            s.setTextIsSelectable(true);
            ro.addView(s);
        }
        body.addView(ro, Ui.cardLp(a));
        d.setContentView(col);
        Ui.secure(a, d.getWindow());
        d.show();
        return d;
    }

    private TextView dim(String s) {
        TextView t = Ui.text(a, 13, Ui.DIM);
        t.setText(s);
        t.setPadding(0, px(4), 0, px(4));
        return t;
    }

    interface OnSet { void set(boolean on, Runnable revert); }

    private View switchRow(String title, String sub, boolean on, boolean enabled, OnSet cb) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(px(52));
        LinearLayout tc = Ui.col(a);
        TextView t = Ui.text(a, 14, Ui.TEXT);
        t.setText(title);
        tc.addView(t);
        TextView s = Ui.text(a, 11, Ui.DIM);
        s.setText(sub);
        tc.addView(s);
        r.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Switch sw = new Switch(a);
        sw.setChecked(on);
        sw.setEnabled(enabled);
        sw.setMinWidth(px(56));
        sw.setMinimumHeight(px(48));
        sw.setContentDescription(title);
        android.widget.CompoundButton.OnCheckedChangeListener[] l = new android.widget.CompoundButton.OnCheckedChangeListener[1];
        l[0] = (b, v) -> cb.set(v, () -> { sw.setOnCheckedChangeListener(null); sw.setChecked(!v); sw.setOnCheckedChangeListener(l[0]); });
        sw.setOnCheckedChangeListener(l[0]);
        r.addView(sw, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(48)));
        r.setAlpha(enabled ? 1f : 0.55f);
        return r;
    }

    private View roRow(String title, boolean on, String settingsAction) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(px(52));
        TextView t = Ui.text(a, 14, on ? Ui.WARN : Ui.TEXT);
        t.setText(title + ": " + S(on ? R.string.am_p_on : R.string.am_p_off));
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button b = Ui.secondary(a, S(R.string.am_p_settings));
        b.setTextSize(13);
        b.setMinWidth(px(88));
        b.setOnClickListener(v -> { try { a.startActivity(new Intent(settingsAction)); } catch (Exception e) { toast(String.valueOf(e.getMessage())); } });
        r.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(44)));
        return r;
    }

    private void permSet(Apps.Info i, String action, String perm, Runnable revert) { runSimple(Apps.args(action, i.pkg, false, perm), revert); }

    private void opSet(Apps.Info i, String op, String mode, Runnable revert) { runSimple(Apps.args("appop", i.pkg, false, op, mode), revert); }

    /** đổi một quyền; không được thì trả công tắc về như cũ (không để màn hình nói sai) */
    private void runSimple(String[] args, Runnable revert) {
        if (args == null) { toast(S(R.string.am_refused)); revert.run(); return; }
        bg.execute(() -> {
            Fs.Result r = Apps.run(16 * 1024, args);
            String last = Apps.last(r.out);
            ui.post(() -> {
                if (closed) return;
                toast(message(last, r));
                if (!"OK".equals(last)) revert.run();
            });
        });
    }

    // ======================= chọn app để bảo vệ bộ nhớ =======================
    interface Pick { void pick(String pkg, String label, boolean add); }

    /**
     * Hộp chọn app (tên, biểu tượng, gói, đã bảo vệ chưa). canEdit=false: dòng mờ + gợi ý (cổng đóng / cần bảo trì),
     * vẫn tìm và xem được.
     */
    static AlertDialog protectPicker(Activity a, Set<Integer> protUids, boolean canEdit, String hint, Pick cb) {
        return protectPicker(a, protUids, canEdit, hint, cb, null);
    }

    /** preload != null: danh sách có sẵn (test ảnh chụp), không nạp từ PackageManager */
    static AlertDialog protectPicker(Activity a, Set<Integer> protUids, boolean canEdit, String hint, Pick cb, List<Apps.Info> preload) {
        AppIcons icons = new AppIcons(a);
        final List<Apps.Info> all = new ArrayList<>(), shown = new ArrayList<>();
        LinearLayout col = Ui.col(a);
        int pd = Ui.px(a, 16);
        col.setPadding(pd, Ui.px(a, 8), pd, 0);
        EditText q = new EditText(a);
        q.setHint(a.getString(R.string.am_search));
        q.setSingleLine(true);
        q.setTextColor(Ui.TEXT);
        q.setHintTextColor(Ui.DIM);
        q.setMinHeight(Ui.px(a, 48));
        col.addView(q, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (!canEdit && hint != null && !hint.isEmpty()) {
            TextView h = Ui.text(a, 13, Ui.WARN);
            h.setText(hint);
            h.setPadding(0, Ui.px(a, 4), 0, Ui.px(a, 4));
            col.addView(h);
        }
        TextView loading = Ui.text(a, 13, Ui.DIM);
        loading.setText(a.getString(R.string.fm_loading));
        col.addView(loading);
        ListView lv = new ListView(a);
        lv.setDivider(null);
        BaseAdapter ad = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int i) { return shown.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int pos, View cv, ViewGroup parent) {
                AppRow r = cv instanceof LinearLayout && cv.getTag() instanceof AppRow ? (AppRow) cv.getTag() : new AppRow(a);
                Apps.Info i = shown.get(pos);
                r.bind(icons, i, i.pkg, i.prot ? a.getString(R.string.apm_on_badge) : "", Ui.OK);
                r.row.setAlpha(canEdit ? 1f : 0.5f);
                return r.row;
            }
        };
        lv.setAdapter(ad);
        col.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 420)));
        final AlertDialog d = new AlertDialog.Builder(a).setTitle(a.getString(R.string.apm_pick_title)).setView(col)
                .setNegativeButton(a.getString(R.string.btn_close), null).create();
        Ui.secure(a, d.getWindow());
        Runnable apply = () -> {
            shown.clear();
            shown.addAll(Apps.filter(all, Apps.F_ALL, q.getText().toString()));
            // đã bảo vệ lên đầu
            java.util.Collections.sort(shown, (x, y) -> x.prot == y.prot ? 0 : x.prot ? -1 : 1);
            ad.notifyDataSetChanged();
        };
        q.addTextChangedListener(new Watch(s -> apply.run()));
        lv.setOnItemClickListener((parent, v, pos, id) -> {
            Apps.Info i = shown.get(pos);
            if (i.prot && a.getPackageName().equals(i.pkg)) { Tip.makeText(a, a.getString(R.string.am_prot_always), Tip.LENGTH_LONG).show(); return; }
            if (!canEdit) { Tip.makeText(a, hint, Tip.LENGTH_LONG).show(); return; }
            d.dismiss();
            cb.pick(i.pkg, i.label, !i.prot);
        });
        d.setOnDismissListener(x -> icons.stop());
        Handler h = new Handler(Looper.getMainLooper());
        if (preload != null) {
            for (Apps.Info i : preload) i.prot = protUids.contains(i.uid);
            all.addAll(preload);
            loading.setVisibility(View.GONE);
            apply.run();
        } else new Thread(() -> {
            Apps.State st = new Apps.State();
            st.prot.addAll(protUids);
            List<Apps.Info> l = Apps.installed(a, st);
            h.post(() -> { all.clear(); all.addAll(l); loading.setVisibility(View.GONE); apply.run(); });
        }, "rg-apps").start();
        d.show();
        return d;
    }

    interface Picked { void on(List<String> pkgs); }

    /** Hộp chọn một hoặc nhiều app để quét virus. preload != null: danh sách có sẵn (test ảnh chụp). */
    static AlertDialog scanPicker(Activity a, Picked cb, List<Apps.Info> preload) {
        AppIcons icons = new AppIcons(a);
        final List<Apps.Info> all = new ArrayList<>(), shown = new ArrayList<>();
        final Set<String> picked = new java.util.LinkedHashSet<>();
        LinearLayout col = Ui.col(a);
        int pd = Ui.px(a, 16);
        col.setPadding(pd, Ui.px(a, 8), pd, 0);
        EditText q = new EditText(a);
        q.setHint(a.getString(R.string.am_search));
        q.setSingleLine(true);
        q.setTextColor(Ui.TEXT);
        q.setHintTextColor(Ui.DIM);
        q.setMinHeight(Ui.px(a, 48));
        col.addView(q, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        android.widget.CheckBox sys = new android.widget.CheckBox(a);
        sys.setText(a.getString(R.string.av_pick_system));
        sys.setTextColor(Ui.DIM);
        sys.setMinHeight(Ui.px(a, 48));
        col.addView(sys);
        TextView loading = Ui.text(a, 13, Ui.DIM);
        loading.setText(a.getString(R.string.fm_loading));
        col.addView(loading);
        ListView lv = new ListView(a);
        lv.setDivider(null);
        BaseAdapter ad = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int i) { return shown.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int pos, View cv, ViewGroup parent) {
                AppRow r = cv instanceof LinearLayout && cv.getTag() instanceof AppRow ? (AppRow) cv.getTag() : new AppRow(a);
                Apps.Info i = shown.get(pos);
                boolean on = picked.contains(i.pkg);
                r.bind(icons, i, i.pkg, on ? "✓" : "", Ui.OK);
                r.badge.setTextSize(20);
                r.row.setBackgroundColor(on ? Ui.alpha(Ui.OK, 0x22) : 0);
                r.row.setContentDescription(i.label + ", " + i.pkg + (on ? ", ✓" : ""));
                return r.row;
            }
        };
        lv.setAdapter(ad);
        col.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(a, 380)));
        final AlertDialog d = new AlertDialog.Builder(a).setTitle(a.getString(R.string.av_pick_apps)).setView(col)
                .setPositiveButton(a.getString(R.string.av_pick_go, 0), (x, w) -> cb.on(new ArrayList<>(picked)))
                .setNegativeButton(a.getString(R.string.btn_cancel), null).create();
        Ui.secure(a, d.getWindow());
        Runnable apply = () -> {
            shown.clear();
            for (Apps.Info i : Apps.filter(all, sys.isChecked() ? Apps.F_ALL : Apps.F_USER, q.getText().toString())) if (i.installed) shown.add(i);
            ad.notifyDataSetChanged();
        };
        Runnable btn = () -> {
            android.widget.Button b = d.getButton(AlertDialog.BUTTON_POSITIVE);
            if (b == null) return;
            b.setText(a.getString(R.string.av_pick_go, picked.size()));
            b.setEnabled(!picked.isEmpty());
        };
        q.addTextChangedListener(new Watch(s -> apply.run()));
        sys.setOnCheckedChangeListener((v, on) -> apply.run());
        lv.setOnItemClickListener((parent, v, pos, id) -> {
            String pkg = shown.get(pos).pkg;
            if (!picked.remove(pkg)) picked.add(pkg);
            ad.notifyDataSetChanged();
            btn.run();
        });
        d.setOnDismissListener(x -> icons.stop());
        Handler h = new Handler(Looper.getMainLooper());
        if (preload != null) {
            all.addAll(preload);
            loading.setVisibility(View.GONE);
            apply.run();
        } else new Thread(() -> {
            List<Apps.Info> l = Apps.installed(a, new Apps.State());
            h.post(() -> { all.clear(); all.addAll(l); loading.setVisibility(View.GONE); apply.run(); });
        }, "rg-apps").start();
        d.show();
        btn.run();
        return d;
    }

    /** chỉ cần afterTextChanged */
    static final class Watch implements TextWatcher {
        interface F { void on(String s); }
        private final F f;
        Watch(F f) { this.f = f; }
        @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
        @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
        @Override public void afterTextChanged(Editable e) { f.on(e.toString()); }
    }

}
