package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateFormat;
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
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Tab Tệp: trình quản lý tệp kiểu ZArchiver / MT Manager.
 * Chế độ thường: quyền của app (bộ nhớ trong cần quyền "Quản lý mọi tệp" / quyền bộ nhớ cũ).
 * Chế độ root: qua su khi cổng root mở. Mọi thao tác đi qua Fs (tập lệnh cố định, đường dẫn là dữ liệu).
 */
final class Files {
    interface Host {
        /** gõ lệnh vào terminal (kèm Enter) và chuyển sang tab Terminal */
        void runInTerm(String cmd);
        /** dán chữ vào chỗ con trỏ terminal (không Enter) và chuyển sang tab Terminal */
        void typeInTerm(String text);
        /** đối chiếu một tệp APK với máy; null = không có chức năng này */
        default Runnable checkApk(String path) { return null; }
    }

    static final String SDCARD = "/storage/emulated/0";
    private static final String PREFS = "rg_files";
    private static final int TEXT_MAX = 1024 * 1024;

    private final Activity a;
    private final Host host;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final SharedPreferences prefs;

    final LinearLayout view;
    private LinearLayout crumbs;
    private HorizontalScrollView crumbScroll;
    private Button modeChip, hiddenChip, sortChip;
    private EditText filterBox;
    private LinearLayout permCard, actionBar;
    private ListView list;
    private TextView empty, status;
    private final Adapter adapter = new Adapter();

    String path = SDCARD;
    boolean root;
    private boolean hidden;
    boolean longView;            // dạng ls -l: quyền, chủ, dung lượng, giờ, tên -> đích
    boolean dirSizes;            // tính dung lượng thư mục ở nền (DirSizes)
    final DirSizes sizes = new DirSizes(() -> { if (!this.destroyed) this.adapter.notifyDataSetChanged(); });
    private Button longChip;
    private int sort;            // 0 tên A-Z, 1 tên Z-A, 2 lớn trước, 3 mới trước
    private String filter = "";
    private final List<Fs.Entry> all = new ArrayList<>();
    private final List<Fs.Entry> shown = new ArrayList<>();
    private final LinkedHashSet<String> sel = new LinkedHashSet<>();
    private final ArrayList<String> clip = new ArrayList<>();
    private boolean clipCut, clipRoot;
    private int gen;
    private String openAfter;    // fm <tệp>: mở bảng thao tác của tệp này sau khi liệt kê
    private boolean destroyed;

    Files(Activity a, Host host) {
        this.a = a;
        this.host = host;
        prefs = a.getSharedPreferences(PREFS, 0);
        hidden = prefs.getBoolean("hidden", false);
        sort = prefs.getInt("sort", 0);
        longView = prefs.getBoolean("long", false);
        dirSizes = prefs.getBoolean("dirsz", true);
        view = build();
    }

    private String S(int id, Object... x) { return x.length == 0 ? a.getString(id) : a.getString(id, x); }
    private int px(float dp) { return Ui.px(a, dp); }
    private void toast(String s) { Tip.makeText(a, s, Tip.LENGTH_LONG).show(); }
    private AlertDialog show(AlertDialog d) { Ui.secure(a, d.getWindow()); d.show(); return d; }
    /** phần dưới danh sách (dòng trạng thái, thanh thao tác): nút nổi đứng trên phần này */
    int barHeight() { return Math.max(0, view.getHeight() - ((View) list.getParent()).getBottom()); }
    private AlertDialog.Builder dlg() { return new AlertDialog.Builder(a); }

    void destroy() { destroyed = true; sizes.stop(); io.shutdownNow(); ui.removeCallbacksAndMessages(null); }

    // =================== GIAO DIỆN ===================
    private LinearLayout build() {
        LinearLayout col = Ui.col(a);
        // hàng 1: chế độ + đường dẫn (bấm từng đoạn để lên) + menu
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(Ui.CARD);
        top.setPadding(px(6), px(6), px(6), px(6));
        modeChip = chip("");
        modeChip.setOnClickListener(v -> toggleRoot());
        top.addView(modeChip, chipLp());
        crumbScroll = new HorizontalScrollView(a);
        crumbScroll.setHorizontalScrollBarEnabled(false);
        crumbs = new LinearLayout(a);
        crumbs.setGravity(Gravity.CENTER_VERTICAL);
        crumbScroll.addView(crumbs);
        top.addView(crumbScroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button menu = chip("⋮");
        menu.setTextSize(18);
        menu.setOnClickListener(v -> folderMenu());
        top.addView(menu, chipLp());
        col.addView(top);

        // hàng 2: lọc + sắp xếp + ẩn + dấu trang
        LinearLayout tools = new LinearLayout(a);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.setPadding(px(6), px(4), px(6), px(4));
        filterBox = new EditText(a);
        filterBox.setHint(S(R.string.fm_filter));
        filterBox.setSingleLine(true);
        filterBox.setTextSize(14);
        filterBox.setTextColor(Ui.TEXT);
        filterBox.setHintTextColor(Ui.DIM);
        filterBox.setMinHeight(px(44));
        filterBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void afterTextChanged(Editable e) { filter = e.toString().trim().toLowerCase(Locale.ROOT); apply(); }
        });
        tools.addView(filterBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        sortChip = chip("");
        sortChip.setOnClickListener(v -> sortDialog());
        tools.addView(sortChip, chipLp());
        hiddenChip = chip(".*");
        hiddenChip.setOnClickListener(v -> { hidden = !hidden; prefs.edit().putBoolean("hidden", hidden).apply(); load(); });
        tools.addView(hiddenChip, chipLp());
        longChip = chip("-l");
        longChip.setTypeface(Typeface.MONOSPACE);
        longChip.setOnClickListener(v -> { longView = !longView; prefs.edit().putBoolean("long", longView).apply(); paintChips(); adapter.notifyDataSetChanged(); });
        tools.addView(longChip, chipLp());
        Button bm = chip("★");
        bm.setOnClickListener(v -> bookmarks());
        tools.addView(bm, chipLp());
        col.addView(tools);

        // thẻ xin quyền bộ nhớ (chế độ thường)
        permCard = Ui.card(a);
        TextView pt = Ui.text(a, 14, Ui.TEXT);
        pt.setText(S(R.string.fm_perm_text));
        permCard.addView(pt);
        Button pb = Ui.primary(a, S(R.string.fm_perm_btn));
        pb.setOnClickListener(v -> askPermission());
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(44));
        pl.setMargins(0, px(10), 0, 0);
        permCard.addView(pb, pl);
        LinearLayout.LayoutParams pcl = Ui.cardLp(a);
        pcl.setMargins(px(12), px(4), px(12), px(6));
        col.addView(permCard, pcl);

        list = new ListView(a);
        list.setAdapter(adapter);
        list.setDivider(null);
        list.setPadding(0, 0, 0, px(96));   // dòng cuối không nằm khuất dưới nút nổi
        list.setClipToPadding(false);
        list.setOnItemClickListener((p, v, pos, id) -> tap(shown.get(pos)));
        list.setOnItemLongClickListener((p, v, pos, id) -> { toggleSel(shown.get(pos)); return true; });
        empty = Ui.text(a, 14, Ui.DIM);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(px(24), px(24), px(24), px(24));
        android.widget.FrameLayout fl = new android.widget.FrameLayout(a);
        fl.addView(list);
        fl.addView(empty);
        col.addView(fl, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        status = Ui.text(a, 12, Ui.DIM);
        status.setPadding(px(12), px(2), px(12), px(2));
        col.addView(status);
        actionBar = new LinearLayout(a);
        actionBar.setBackgroundColor(Ui.CARD);
        actionBar.setPadding(px(4), px(6), px(4), px(6));
        col.addView(actionBar);
        paintChips();
        return col;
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

    private void paintChips() {
        modeChip.setText(root ? "ROOT" : S(R.string.fm_mode_normal));
        modeChip.setTextColor(root ? 0xFFFFFFFF : Ui.TEXT);
        modeChip.setBackground(Ui.round(a, root ? Ui.RED : Ui.CARD2, 14));
        hiddenChip.setTextColor(hidden ? Ui.RED : Ui.TEXT);
        if (longChip != null) longChip.setTextColor(longView ? Ui.RED : Ui.TEXT);
        sortChip.setText(S(new int[]{R.string.fm_sort_az, R.string.fm_sort_za, R.string.fm_sort_size, R.string.fm_sort_new}[sort]));
    }

    private void paintCrumbs() {
        crumbs.removeAllViews();
        List<String> segs = new ArrayList<>();
        segs.add("/");
        String acc = "";
        if (!path.equals("/")) for (String s : path.substring(1).split("/")) { acc = acc + "/" + s; segs.add(acc); }
        boolean inSd = path.equals(SDCARD) || path.startsWith(SDCARD + "/");
        for (final String p : segs) {
            String label = p.equals("/") ? "/" : p.equals(SDCARD) ? S(R.string.fm_internal) : Fs.base(p);
            if (inSd && !p.equals(SDCARD) && SDCARD.startsWith(p.equals("/") ? "/" : p + "/")) continue;   // gộp /storage/emulated/0 thành "Bộ nhớ"
            if (crumbs.getChildCount() > 0) {
                TextView sep = Ui.text(a, 14, Ui.DIM);
                sep.setText("›");
                crumbs.addView(sep);
            }
            Button b = Ui.chip(a, label);
            b.setMinWidth(px(44));
            b.setMinimumWidth(px(44));
            b.setMinHeight(px(44));
            b.setMinimumHeight(px(44));
            b.setBackground(Ui.round(a, p.equals(path) ? Ui.LINE : Ui.CARD, 14));
            b.setOnClickListener(v -> go(p));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(44));
            lp.setMargins(px(1), 0, px(1), 0);
            crumbs.addView(b, lp);
        }
        crumbScroll.post(() -> crumbScroll.fullScroll(View.FOCUS_RIGHT));
    }

    private void paintBar() {
        actionBar.removeAllViews();
        if (!sel.isEmpty()) {
            bar(S(R.string.fm_copy), v -> toClip(false));
            bar(S(R.string.fm_cut), v -> toClip(true));
            bar(S(R.string.fm_delete), v -> confirmDelete(selPaths())).setTextColor(Ui.RED);
            bar(S(R.string.fm_zip), v -> compressDialog(selPaths()));
            bar(S(R.string.fm_more), v -> selMenu());
        } else if (!clip.isEmpty()) {
            bar(S(R.string.fm_paste_n, clip.size()), v -> paste()).setTextColor(Ui.RED);
            bar(S(R.string.btn_cancel), v -> { clip.clear(); paintBar(); paintStatus(); });
        }
        actionBar.setVisibility(actionBar.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    private Button bar(String label, View.OnClickListener l) {
        Button b = Ui.secondary(a, label);
        b.setTextSize(13);
        b.setMinWidth(px(44));
        b.setMinimumWidth(px(44));
        b.setPadding(px(4), 0, px(4), 0);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(44), 1);
        lp.setMargins(px(3), 0, px(3), 0);
        actionBar.addView(b, lp);
        return b;
    }

    private void paintStatus() {
        String s = S(R.string.fm_count, shown.size());
        if (!sel.isEmpty()) s += " · " + S(R.string.fm_selected, sel.size());
        if (!clip.isEmpty()) s += " · " + S(clipCut ? R.string.fm_clip_cut : R.string.fm_clip_copy, clip.size());
        status.setText(s);
    }

    // =================== DỮ LIỆU ===================
    /** quyền bộ nhớ trong của app (chế độ thường) */
    boolean hasAccess() { return hasAccess(a); }
    static boolean hasAccess(android.content.Context a) {
        if (Build.VERSION.SDK_INT >= 30) {
            try { return Environment.isExternalStorageManager(); } catch (Exception e) { return false; }
        }
        return a.checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") == PackageManager.PERMISSION_GRANTED;
    }

    private static boolean onStorage(String p) { return p.startsWith("/storage/") || p.startsWith("/sdcard"); }

    void askPermission() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                a.startActivity(new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION", Uri.parse("package:" + a.getPackageName())));
            } catch (Exception e) {
                try { a.startActivity(new Intent("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION")); } catch (Exception ignored) { }
            }
        } else {
            a.requestPermissions(new String[]{"android.permission.READ_EXTERNAL_STORAGE", "android.permission.WRITE_EXTERNAL_STORAGE"}, 7);
        }
    }

    void onShow() { if (all.isEmpty() && gen == 0) load(); }
    void onResume() { if (gen > 0) load(); }

    void go(String p) {
        String n = Fs.norm(p);
        if (n == null || !Fs.absOk(n)) { toast(S(R.string.fm_bad_name)); return; }
        if (!n.equals(path)) { sel.clear(); filterBox.setText(""); }
        path = n;
        load();
    }

    /** liệt kê ở luồng nền; kết quả cũ (bấm nhanh nhiều thư mục) bị bỏ qua nhờ gen */
    void load() {
        sizes.cancel();   // việc tính dung lượng của thư mục cũ: bỏ
        final int g = ++gen;
        final String p = path;
        final boolean r = root;
        paintCrumbs();
        paintChips();
        permCard.setVisibility(!r && onStorage(p) && !hasAccess() ? View.VISIBLE : View.GONE);
        empty.setText(S(R.string.fm_loading));
        empty.setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
        io.execute(() -> {
            Fs.Result res = Fs.run(r, null, 8 * 1024 * 1024, "ls", p, hidden ? "1" : "0", String.valueOf(Fs.MAX_ENTRIES));
            Fs.Listing l = res.ok() ? Fs.parseLs(res.out) : null;
            ui.post(() -> {
                if (destroyed || g != gen) return;
                if (l != null) applyListing(p, l);
                else failed(p, r, res);
            });
        });
    }

    /** hiện danh sách (cũng dùng trong test để có ảnh chụp cố định) */
    void applyListing(String p, Fs.Listing l) {
        gen++;
        path = p;
        all.clear();
        all.addAll(l.entries);
        sel.retainAll(names(all));
        permCard.setVisibility(!root && onStorage(p) && !hasAccess() ? View.VISIBLE : View.GONE);
        paintCrumbs();
        paintChips();
        apply();
        String extra = (l.more ? S(R.string.fm_more_entries, Fs.MAX_ENTRIES) : "") + (l.skipped > 0 ? S(R.string.fm_skipped, l.skipped) : "");
        if (!extra.isEmpty()) status.setText(status.getText() + extra);
        if (openAfter != null) {
            String n = openAfter;
            openAfter = null;
            for (Fs.Entry e : all) if (e.name.equals(n)) { if (e.isDir()) go(Fs.join(p, n)); else fileMenu(e); break; }
        }
    }

    private void failed(String p, boolean r, Fs.Result res) {
        all.clear();
        apply();
        String err = res.err.trim();
        if (r && res.code != 2) {   // su không chạy: cổng đã đóng
            root = false;
            paintChips();
            empty.setText(S(R.string.fm_root_lost));
        } else if (Fs.lockedHint(p, err)) empty.setText(S(R.string.fm_locked));
        else empty.setText(S(R.string.fm_cant_open, err.isEmpty() ? "?" : err));
        empty.setVisibility(View.VISIBLE);
    }

    private static List<String> names(List<Fs.Entry> l) {
        List<String> n = new ArrayList<>();
        for (Fs.Entry e : l) n.add(e.name);
        return n;
    }

    /** lọc + sắp xếp (thư mục trước) */
    private void apply() {
        shown.clear();
        for (Fs.Entry e : all) if (filter.isEmpty() || e.name.toLowerCase(Locale.ROOT).contains(filter)) shown.add(e);
        sortEntries(shown, sort);
        adapter.notifyDataSetChanged();
        empty.setText(S(all.isEmpty() ? R.string.fm_empty : R.string.fm_no_match));
        empty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        paintBar();
        paintStatus();
    }

    static void sortEntries(List<Fs.Entry> l, int sort) {
        Collections.sort(l, (x, y) -> {
            if (x.isDir() != y.isDir()) return x.isDir() ? -1 : 1;
            int c;
            switch (sort) {
                case 2: c = Long.compare(y.size, x.size); break;
                case 3: c = Long.compare(y.mtime, x.mtime); break;
                default: c = 0;
            }
            if (c != 0) return c;
            c = x.name.compareToIgnoreCase(y.name);
            return sort == 1 ? -c : c;
        });
    }

    private String full(Fs.Entry e) { return Fs.join(path, e.name); }

    private List<String> selPaths() {
        List<String> l = new ArrayList<>();
        for (String n : sel) l.add(Fs.join(path, n));
        return l;
    }

    private Fs.Entry entry(String name) {
        for (Fs.Entry e : all) if (e.name.equals(name)) return e;
        return null;
    }

    // =================== THAO TÁC ===================
    private void tap(Fs.Entry e) {
        if (!sel.isEmpty()) { toggleSel(e); return; }
        if (e.isDir()) go(full(e));
        else fileMenu(e);
    }

    private void toggleSel(Fs.Entry e) {
        if (!sel.remove(e.name)) sel.add(e.name);
        adapter.notifyDataSetChanged();
        paintBar();
        paintStatus();
    }

    /** nút Back: bỏ chọn, rồi lên thư mục cha. false = không làm gì (để activity xử lý) */
    boolean back() {
        if (!sel.isEmpty()) { sel.clear(); adapter.notifyDataSetChanged(); paintBar(); paintStatus(); return true; }
        if (!path.equals("/") && !path.equals(SDCARD)) { go(Fs.parent(path)); return true; }
        return false;
    }

    private void toggleRoot() {
        if (root) {
            root = false;
            if (!onStorage(path)) path = SDCARD;
            sel.clear();
            load();
            return;
        }
        io.execute(() -> {
            boolean ok = Su.hasRoot();
            ui.post(() -> {
                if (destroyed) return;
                if (!ok) { show(dlg().setTitle("ROOT").setMessage(S(R.string.fm_need_gate)).setPositiveButton(S(R.string.btn_close), null).create()); return; }
                root = true;
                sel.clear();
                load();
            });
        });
    }

    /** mở thư mục/tệp do lệnh fm hoặc app khác yêu cầu. Đường dẫn ngoài bộ nhớ trong thì dùng root nếu có. */
    void openPath(String p) {
        String n = Fs.norm(p);
        if (n == null || !Fs.absOk(n)) { toast(S(R.string.fm_bad_name)); return; }
        io.execute(() -> {
            boolean useRoot = root || (!onStorage(n) && Su.hasRoot());
            Fs.Result st = Fs.run(useRoot, null, 4096, "stat", n);
            boolean dir = st.ok() && Fs.statIsDir(st.out);
            ui.post(() -> {
                if (destroyed) return;
                root = useRoot;
                if (!st.ok() || dir) { openAfter = null; go(n); return; }
                openAfter = Fs.base(n);
                go(Fs.parent(n));
            });
        });
    }

    private void bookmarks() {
        final List<String[]> b = new ArrayList<>();   // nhãn, đường, cần root
        b.add(new String[]{S(R.string.fm_internal), SDCARD, ""});
        b.add(new String[]{"Download", SDCARD + "/Download", ""});
        b.add(new String[]{"/data/adb (root)", "/data/adb", "1"});
        b.add(new String[]{"Module (root)", "/data/adb/modules", "1"});
        b.add(new String[]{"/ (root)", "/", "1"});
        for (String s : prefs.getString("marks", "").split("\n")) if (Fs.absOk(s)) b.add(new String[]{s, s, ""});
        b.add(new String[]{S(R.string.fm_mark_add), null, ""});
        if (prefs.getString("marks", "").length() > 0) b.add(new String[]{S(R.string.fm_mark_clear), null, ""});
        String[] labels = new String[b.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = b.get(i)[0];
        show(dlg().setTitle(S(R.string.fm_bookmarks)).setItems(labels, (d, w) -> {
            String[] it = b.get(w);
            if (it[1] == null) {
                if (labels[w].equals(S(R.string.fm_mark_add))) {
                    String m = prefs.getString("marks", "");
                    if (!("\n" + m + "\n").contains("\n" + path + "\n")) prefs.edit().putString("marks", (m.isEmpty() ? "" : m + "\n") + path).apply();
                    toast(S(R.string.fm_mark_added, path));
                } else prefs.edit().remove("marks").apply();
                return;
            }
            if (!it[2].isEmpty() && !root) {
                final String target = it[1];
                io.execute(() -> {
                    boolean ok = Su.hasRoot();
                    ui.post(() -> {
                        if (destroyed) return;
                        if (!ok) { toast(S(R.string.fm_need_gate)); return; }
                        root = true;
                        go(target);
                    });
                });
            } else go(it[1]);
        }).setNegativeButton(S(R.string.btn_cancel), null).create());
    }

    private void sortDialog() {
        String[] n = {S(R.string.fm_sort_az), S(R.string.fm_sort_za), S(R.string.fm_sort_size), S(R.string.fm_sort_new)};
        show(dlg().setTitle(S(R.string.fm_sort)).setSingleChoiceItems(n, sort, (d, w) -> {
            d.dismiss();
            sort = w;
            prefs.edit().putInt("sort", w).apply();
            paintChips();
            apply();
        }).create());
    }

    /** menu ⋮ của thư mục hiện tại */
    private void folderMenu() {
        final List<Runnable> acts = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        item(labels, acts, S(R.string.fm_new_folder), () -> nameDialog(S(R.string.fm_new_folder), "", n -> op(S(R.string.fm_new_folder), root, "mkdir", Fs.join(path, n))));
        item(labels, acts, S(R.string.fm_new_file), () -> nameDialog(S(R.string.fm_new_file), "", n -> op(S(R.string.fm_new_file), root, "touch", Fs.join(path, n))));
        if (!clip.isEmpty()) item(labels, acts, S(R.string.fm_paste_n, clip.size()), this::paste);
        item(labels, acts, S(R.string.fm_select_all), () -> { for (Fs.Entry e : shown) sel.add(e.name); adapter.notifyDataSetChanged(); paintBar(); paintStatus(); });
        item(labels, acts, S(R.string.fm_term_cd), () -> host.runInTerm("cd " + Fs.sq(path)));
        item(labels, acts, S(R.string.fm_term_paste), () -> host.typeInTerm(Fs.sq(path) + " "));
        item(labels, acts, S(R.string.fm_props), () -> props(path));
        item(labels, acts, S(longView ? R.string.fm_view_simple : R.string.fm_view_long), () -> longChip.performClick());
        item(labels, acts, S(dirSizes ? R.string.fm_dirsz_off : R.string.fm_dirsz_on), () -> {
            dirSizes = !dirSizes;
            prefs.edit().putBoolean("dirsz", dirSizes).apply();
            if (!dirSizes) sizes.cancel();
            adapter.notifyDataSetChanged();
        });
        item(labels, acts, S(R.string.fm_refresh), () -> { sizes.forget(path); load(); });
        show(dlg().setTitle(path).setItems(labels.toArray(new String[0]), (d, w) -> acts.get(w).run())
                .setNegativeButton(S(R.string.btn_cancel), null).create());
    }

    private static void item(List<String> l, List<Runnable> r, String label, Runnable run) { l.add(label); r.add(run); }

    /** bảng thao tác của một tệp */
    private void fileMenu(Fs.Entry e) {
        final String p = full(e);
        final String low = e.name.toLowerCase(Locale.ROOT);
        final String kind = Fs.archiveKind(e.name);
        final boolean sh = low.endsWith(".sh"), zip = low.endsWith(".zip");
        final List<Runnable> acts = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        if (kind == null && (e.type == 'f' || e.type == 'l')) item(labels, acts, S(R.string.fm_open_text), () -> openText(p, e.size));
        if (kind != null) {
            item(labels, acts, S(R.string.fm_arc_list), () -> archiveList(p, kind));
            item(labels, acts, S(R.string.fm_extract), () -> extract(p, kind));
        }
        final Runnable ck = !root && p.toLowerCase(Locale.ROOT).matches(".*\\.(apk|apks|xapk|apkm)") ? host.checkApk(p) : null;
        if (ck != null) item(labels, acts, S(R.string.fm_check_apk), ck);
        if (sh || zip) item(labels, acts, S(R.string.fm_scan), () -> host.runInTerm("rguard scan " + Fs.sq(p)));
        if (e.type != 'o') item(labels, acts, S(R.string.fm_av), () -> avScan(Collections.singletonList(p)));
        if (zip) item(labels, acts, S(R.string.fm_install_mod), () -> installModule(p));
        if (sh) item(labels, acts, S(R.string.fm_run_safe), () -> host.runInTerm("rguard run " + Fs.sq(p)));
        if (kind == null) item(labels, acts, S(R.string.fm_nano), () -> host.runInTerm("nano " + Fs.sq(p)));
        if (!root && onStorage(p)) {
            item(labels, acts, S(R.string.fm_open_with), () -> external(p, false));
            item(labels, acts, S(R.string.fm_share), () -> external(p, true));
        }
        item(labels, acts, S(R.string.fm_term_paste), () -> pasteNames(Fs.sq(p) + " "));
        item(labels, acts, S(R.string.fm_rename), () -> rename(p));
        item(labels, acts, S(R.string.fm_copy), () -> { sel.clear(); sel.add(e.name); toClip(false); });
        item(labels, acts, S(R.string.fm_cut), () -> { sel.clear(); sel.add(e.name); toClip(true); });
        item(labels, acts, S(R.string.fm_zip), () -> compressDialog(Collections.singletonList(p)));
        if (root) item(labels, acts, "chmod", () -> chmodDialog(Collections.singletonList(p)));
        item(labels, acts, S(R.string.fm_props), () -> props(p));
        item(labels, acts, S(R.string.fm_delete), () -> confirmDelete(Collections.singletonList(p)));
        show(dlg().setTitle(e.name).setItems(labels.toArray(new String[0]), (d, w) -> acts.get(w).run())
                .setNegativeButton(S(R.string.btn_cancel), null).create());
    }

    /** "Thêm" khi đang chọn nhiều mục */
    private void selMenu() {
        final List<String> ps = selPaths();
        final List<Runnable> acts = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        item(labels, acts, S(R.string.fm_av_n, ps.size()), () -> avScan(ps));
        item(labels, acts, S(R.string.fm_select_all), () -> { for (Fs.Entry e : shown) sel.add(e.name); adapter.notifyDataSetChanged(); paintBar(); paintStatus(); });
        item(labels, acts, S(R.string.fm_unselect), () -> { sel.clear(); adapter.notifyDataSetChanged(); paintBar(); paintStatus(); });
        if (ps.size() == 1) {
            item(labels, acts, S(R.string.fm_rename), () -> rename(ps.get(0)));
            item(labels, acts, S(R.string.fm_props), () -> props(ps.get(0)));
            Fs.Entry e = entry(Fs.base(ps.get(0)));
            if (e != null && e.isDir()) item(labels, acts, S(R.string.fm_term_cd), () -> host.runInTerm("cd " + Fs.sq(ps.get(0))));
        }
        item(labels, acts, S(R.string.fm_term_paste), () -> {
            StringBuilder sb = new StringBuilder();
            for (String p : ps) sb.append(Fs.sq(p)).append(' ');
            pasteNames(sb.toString());
        });
        if (root) item(labels, acts, "chmod", () -> chmodDialog(ps));
        show(dlg().setItems(labels.toArray(new String[0]), (d, w) -> acts.get(w).run())
                .setNegativeButton(S(R.string.btn_cancel), null).create());
    }

    private void toClip(boolean cut) {
        clip.clear();
        clip.addAll(selPaths());
        clipCut = cut;
        clipRoot = root;
        sel.clear();
        adapter.notifyDataSetChanged();
        paintBar();
        paintStatus();
        toast(S(R.string.fm_clip_hint));
    }

    private void paste() {
        if (clip.isEmpty()) return;
        for (String s : clip) {
            if (path.equals(s) || path.startsWith(s + "/")) { toast(S(R.string.fm_into_self)); return; }
            if (clipCut && Fs.critical(s)) { toast(S(R.string.fm_critical, s)); return; }
        }
        List<String> args = new ArrayList<>();
        args.add(clipCut ? "mv" : "cp");
        args.add(path);
        args.addAll(clip);
        final boolean cut = clipCut;
        op(S(cut ? R.string.fm_moving : R.string.fm_copying), root || clipRoot, args.toArray(new String[0]));
        if (cut) clip.clear();
        paintBar();
    }

    private void rename(String p) {
        if (Fs.critical(p)) { toast(S(R.string.fm_critical, p)); return; }
        nameDialog(S(R.string.fm_rename), Fs.base(p), n -> op(S(R.string.fm_rename), root, "rename", p, Fs.join(Fs.parent(p), n)));
    }

    interface NameCb { void ok(String name); }

    private void nameDialog(String title, String init, NameCb cb) {
        EditText t = new EditText(a);
        t.setSingleLine(true);
        t.setText(init);
        t.setTextColor(Ui.TEXT);
        t.setMinHeight(px(48));
        int dot = init.lastIndexOf('.');
        t.setSelection(0, dot > 0 ? dot : init.length());
        LinearLayout box = Ui.col(a);
        box.setPadding(px(20), px(8), px(20), 0);
        box.addView(t);
        show(dlg().setTitle(title).setView(box).setNegativeButton(S(R.string.btn_cancel), null)
                .setPositiveButton("OK", (d, w) -> {
                    String n = t.getText().toString().trim();
                    if (!Fs.nameOk(n)) { toast(S(R.string.fm_bad_name)); return; }
                    cb.ok(n);
                }).create());
    }

    private void confirmDelete(List<String> ps) {
        if (ps.isEmpty()) return;
        for (String p : ps) if (Fs.critical(p)) { toast(S(R.string.fm_critical, p)); return; }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ps.size() && i < 8; i++) sb.append("• ").append(Fs.base(ps.get(i))).append('\n');
        if (ps.size() > 8) sb.append("… +").append(ps.size() - 8).append('\n');
        sb.append('\n').append(S(R.string.fm_del_note));
        final boolean r = root;
        show(dlg().setTitle(S(R.string.fm_del_title, ps.size())).setMessage(sb.toString())
                .setNegativeButton(S(R.string.btn_cancel), null)
                .setPositiveButton(S(R.string.fm_delete), (d, w) -> {
                    if (!r) { doDelete(ps, false); return; }
                    // root: hỏi lần hai (xoá bằng root không có gì chặn lại)
                    show(dlg().setTitle(S(R.string.fm_del_root_title)).setMessage(S(R.string.fm_del_root_text, ps.size()))
                            .setNegativeButton(S(R.string.btn_cancel), null)
                            .setPositiveButton(S(R.string.fm_del_root_ok), (d2, w2) -> doDelete(ps, true)).create());
                }).create());
    }

    private void doDelete(List<String> ps, boolean r) {
        List<String> args = new ArrayList<>();
        args.add("rm");
        args.addAll(ps);
        sel.clear();
        op(S(R.string.fm_deleting), r, args.toArray(new String[0]));
    }

    private void chmodDialog(List<String> ps) {
        EditText t = new EditText(a);
        t.setSingleLine(true);
        t.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        t.setHint("644 / 755");
        t.setTextColor(Ui.TEXT);
        t.setMinHeight(px(48));
        LinearLayout box = Ui.col(a);
        box.setPadding(px(20), px(8), px(20), 0);
        box.addView(t);
        show(dlg().setTitle("chmod").setView(box).setNegativeButton(S(R.string.btn_cancel), null)
                .setPositiveButton("OK", (d, w) -> {
                    String m = t.getText().toString().trim();
                    if (!Fs.modeOk(m)) { toast(S(R.string.fm_bad_mode)); return; }
                    runSeq(S(R.string.fm_working), root, ps, p -> new String[]{"chmod", m, p});
                }).create());
    }

    interface ArgFn { String[] args(String p); }

    /** chạy lần lượt một thao tác cho nhiều đường dẫn */
    private void runSeq(String what, boolean r, List<String> ps, ArgFn fn) {
        status.setText(what);
        io.execute(() -> {
            StringBuilder err = new StringBuilder();
            for (String p : ps) {
                Fs.Result res = Fs.run(r, null, 64 * 1024, fn.args(p));
                if (!res.ok()) err.append(explain(p, res)).append('\n');
            }
            ui.post(() -> done(err.toString().trim()));
        });
    }

    /** chạy một thao tác Fs ở nền rồi làm mới */
    private void op(String what, boolean r, String... args) {
        status.setText(what + "…");
        io.execute(() -> {
            Fs.Result res = Fs.run(r, null, 64 * 1024, args);
            String e = res.ok() ? "" : explain(args.length > 1 ? args[1] : path, res);
            ui.post(() -> done(e));
        });
    }

    private void done(String err) {
        if (destroyed) return;
        sizes.forget(path);
        if (!err.isEmpty()) show(dlg().setTitle(S(R.string.fm_failed)).setMessage(err).setPositiveButton(S(R.string.btn_close), null).create());
        else toast(S(R.string.fm_done));
        load();
    }

    /** lỗi dễ hiểu: đã có, bị khoá (cần bảo trì), su mất */
    String explain(String p, Fs.Result r) {
        String e = r.err.trim();
        if (r.code == 17 || e.startsWith("EXISTS")) return S(R.string.fm_exists, e.replaceFirst("^EXISTS ?", "").replace("\nEXISTS ", ", "));
        if (Fs.lockedHint(p, e)) return S(R.string.fm_locked);
        if (r.code == 92) return S(R.string.fm_bad_name);
        if (e.isEmpty()) e = "exit " + r.code;
        return e.length() > 600 ? e.substring(0, 600) + "…" : e;
    }

    // ---------- thuộc tính ----------
    private void props(String p) {
        final boolean r = root;
        io.execute(() -> {
            Fs.Result res = Fs.run(r, null, 16 * 1024, "stat", p);
            ui.post(() -> {
                if (destroyed) return;
                if (!res.ok()) { show(dlg().setTitle(Fs.base(p)).setMessage(explain(p, res)).setPositiveButton(S(R.string.btn_close), null).create()); return; }
                propsDialog(p, r, res.out);
            });
        });
    }

    AlertDialog propsDialog(String p, boolean r, String statOut) {
        String[] f = null;
        String ctx = "", lnk = null;
        boolean dir = Fs.statIsDir(statOut);
        for (String l : statOut.split("\n")) {
            if (l.startsWith("CTX/")) ctx = l.substring(4).trim();
            else if (l.startsWith("LNK/")) lnk = l.substring(4);
            else if (f == null && l.split("/").length >= 9) f = l.split("/");
        }
        StringBuilder sb = new StringBuilder();
        sb.append(S(R.string.fm_p_path)).append(p).append('\n');
        boolean isFile = false;
        if (f != null) {
            int mode = 0;
            try { mode = Integer.parseInt(f[0], 16) & 0170000; } catch (Exception ignored) { }
            isFile = mode == 0100000;
            sb.append(S(R.string.fm_p_type)).append(S(mode == 0040000 ? R.string.fm_t_dir : mode == 0120000 ? R.string.fm_t_link : isFile ? R.string.fm_t_file : R.string.fm_t_other)).append('\n');
            long size = parseL(f[1]);
            if (!dir) sb.append(S(R.string.fm_p_size)).append(Fs.human(size)).append(isFile ? " (" + size + " B)" : "").append('\n');
            sb.append(S(R.string.fm_p_time)).append(DateFormat.format("dd/MM/yyyy HH:mm:ss", parseL(f[2]) * 1000)).append('\n');
            sb.append(S(R.string.fm_p_perm)).append(f[3]).append(" (").append(Fs.rwx(f[3])).append(")\n");
            sb.append(S(R.string.fm_p_owner)).append(f[4]).append(" (").append(f[6]).append(") : ").append(f[5]).append(" (").append(f[7]).append(")\n");
        }
        if (lnk != null) sb.append(S(R.string.fm_p_link)).append(lnk).append('\n');
        if (!ctx.isEmpty() && !ctx.equals("?")) sb.append("SELinux: ").append(ctx).append('\n');
        final TextView t = Ui.text(a, 13, Ui.TEXT);
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextIsSelectable(true);
        t.setText(sb.toString().trim());
        t.setPadding(px(20), px(8), px(20), px(8));
        ScrollView sv = new ScrollView(a);
        sv.addView(t);
        AlertDialog.Builder b = dlg().setTitle(Fs.base(p)).setView(sv).setPositiveButton(S(R.string.btn_close), null);
        if (isFile || dir) b.setNeutralButton(isFile ? "SHA-256" : S(R.string.fm_p_du), null);
        AlertDialog d = b.create();
        show(d);
        if (isFile || dir) {
            final boolean file = isFile;
            Button sha = d.getButton(AlertDialog.BUTTON_NEUTRAL);
            sha.setOnClickListener(v -> {
                sha.setEnabled(false);
                t.append(file ? "\nSHA-256: …" : "\n" + S(R.string.fm_p_size) + "…");
                io.execute(() -> {
                    Fs.Result res = Fs.run(r, null, 4096, file ? "sha" : "du", p);
                    String h = !res.ok() ? explain(p, res) : file ? res.out.trim() : Fs.human(parseL(res.out) * 1024);
                    ui.post(() -> {
                        String cur = t.getText().toString();
                        t.setText(cur.substring(0, cur.length() - 1) + h);
                    });
                });
            });
        }
        return d;
    }

    private static long parseL(String s) { try { return Long.parseLong(s.trim()); } catch (Exception e) { return 0; } }

    // ---------- văn bản ----------
    private void openText(String p, long size) {
        if (size > TEXT_MAX) { askNano(p, S(R.string.fm_too_big)); return; }
        final boolean r = root;
        io.execute(() -> {
            Fs.Result res = Fs.run(r, null, TEXT_MAX + 16, "read", p, String.valueOf(TEXT_MAX + 1));
            ui.post(() -> {
                if (destroyed) return;
                if (!res.ok()) { show(dlg().setTitle(Fs.base(p)).setMessage(explain(p, res)).setPositiveButton(S(R.string.btn_close), null).create()); return; }
                // U+FFFD = có byte không phải UTF-8: Lưu sẽ ghi hỏng những byte đó
                if (res.out.indexOf('\0') >= 0 || res.out.indexOf('\uFFFD') >= 0) { askNano(p, S(R.string.fm_binary)); return; }
                // đếm BYTE (liên kết tới tệp lớn, chữ nhiều byte): tệp bị cắt mà cho Lưu là mất phần sau
                if (res.out.getBytes(StandardCharsets.UTF_8).length > TEXT_MAX) { askNano(p, S(R.string.fm_too_big)); return; }
                editor(p, r, res.out);
            });
        });
    }

    private void askNano(String p, String why) {
        show(dlg().setTitle(Fs.base(p)).setMessage(why).setNegativeButton(S(R.string.btn_cancel), null)
                .setPositiveButton(S(R.string.fm_nano), (d, w) -> host.runInTerm("nano " + Fs.sq(p))).create());
    }

    AlertDialog editor(String p, boolean r, String text) {
        final EditText t = new EditText(a);
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextSize(13);
        t.setTextColor(Ui.TEXT);
        t.setGravity(Gravity.TOP | Gravity.START);
        t.setHorizontallyScrolling(true);
        t.setText(text);
        t.setBackground(Ui.round(a, Ui.CARD2, 8));
        t.setPadding(px(8), px(8), px(8), px(8));
        LinearLayout box = Ui.col(a);
        box.setPadding(px(12), px(4), px(12), 0);
        box.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (a.getResources().getDisplayMetrics().heightPixels * 0.55)));
        AlertDialog d = dlg().setTitle(Fs.base(p)).setView(box)
                .setNegativeButton(S(R.string.btn_close), null)
                .setNeutralButton("nano", (x, w) -> host.runInTerm("nano " + Fs.sq(p)))
                .setPositiveButton(S(R.string.fm_save), null).create();
        show(d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            byte[] data = t.getText().toString().getBytes(StandardCharsets.UTF_8);
            io.execute(() -> {
                Fs.Result res = Fs.run(r, data, 4096, "write", p);
                ui.post(() -> {
                    if (destroyed) return;
                    if (res.ok()) { toast(S(R.string.fm_saved)); d.dismiss(); load(); }
                    else show(dlg().setTitle(S(R.string.fm_failed)).setMessage(explain(p, res)).setPositiveButton(S(R.string.btn_close), null).create());
                });
            });
        });
        return d;
    }

    // ---------- nén ----------
    private void archiveList(String p, String kind) {
        final boolean r = root;
        io.execute(() -> {
            Fs.Result res = Fs.run(r, null, 256 * 1024, "zip".equals(kind) ? "zlist" : "tlist", p);
            ui.post(() -> {
                if (destroyed) return;
                String body = res.ok() ? res.out : explain(p, res);
                TextView t = Ui.text(a, 12, Ui.TEXT);
                t.setTypeface(Typeface.MONOSPACE);
                t.setTextIsSelectable(true);
                t.setText(body);
                t.setPadding(px(16), px(8), px(16), px(8));
                HorizontalScrollView hs = new HorizontalScrollView(a);
                hs.addView(t);
                ScrollView sv = new ScrollView(a);
                sv.addView(hs);
                show(dlg().setTitle(Fs.base(p)).setView(sv).setPositiveButton(S(R.string.btn_close), null)
                        .setNeutralButton(S(R.string.fm_extract), (d, w) -> extract(p, kind)).create());
            });
        });
    }

    /** giải nén vào thư mục mới cạnh tệp; từ chối mục thoát ra ngoài (../, đường tuyệt đối) và liên kết trong tar */
    private void extract(String p, String kind) {
        final boolean r = root;
        final String dir = path;
        status.setText(S(R.string.fm_extracting));
        io.execute(() -> {
            String err = null;
            boolean zip = "zip".equals(kind);
            Fs.Result l = Fs.run(r, null, 4 * 1024 * 1024, zip ? "zlist" : "tnames", p);
            if (!l.ok()) err = explain(p, l);
            else {
                List<String> names = zip ? Fs.parseZipList(l.out) : java.util.Arrays.asList(l.out.split("\n"));
                for (String n : names) if (Fs.unsafeEntry(n)) { err = S(R.string.fm_unsafe_entry, n); break; }
                if (err == null && !zip) {
                    Fs.Result tv = Fs.run(r, null, 4 * 1024 * 1024, "tlist", p);
                    if (tv.ok() && Fs.tarHasLinks(tv.out)) err = S(R.string.fm_tar_links);
                }
            }
            String out = null;
            if (err == null) {
                String base = Fs.stripArchiveExt(Fs.base(p));
                out = Fs.join(dir, base);
                for (int i = 2; i < 100 && Fs.run(r, null, 64, "stat", out).ok(); i++) out = Fs.join(dir, base + "-" + i);
                Fs.Result x = Fs.run(r, null, 64 * 1024, zip ? "unzip" : "untar", p, out);
                if (!x.ok()) err = explain(out, x);
            }
            final String e = err == null ? "" : err;
            ui.post(() -> done(e));
        });
    }

    private void compressDialog(List<String> ps) {
        if (ps.isEmpty()) return;
        LinearLayout box = Ui.col(a);
        box.setPadding(px(20), px(8), px(20), 0);
        final EditText t = new EditText(a);
        t.setSingleLine(true);
        t.setTextColor(Ui.TEXT);
        t.setMinHeight(px(48));
        String base = ps.size() == 1 ? Fs.stripArchiveExt(Fs.base(ps.get(0))).replaceFirst("\\.d$", "") : "archive";
        t.setText(base + ".zip");
        box.addView(t);
        final String[] ext = {".zip", ".tar.gz", ".tar"};
        RadioGroup rg = new RadioGroup(a);
        rg.setOrientation(RadioGroup.HORIZONTAL);
        for (int i = 0; i < ext.length; i++) {
            RadioButton rb = new RadioButton(a);
            rb.setText(ext[i].substring(1));
            rb.setTextColor(Ui.TEXT);
            rb.setId(1000 + i);
            rb.setMinHeight(px(48));
            rg.addView(rb);
        }
        rg.check(rg.getChildAt(0).getId());
        rg.setOnCheckedChangeListener((g, id) -> {
            String n = t.getText().toString();
            for (String e : ext) if (n.endsWith(e)) { n = n.substring(0, n.length() - e.length()); break; }
            t.setText(n + ext[id - 1000]);
        });
        box.addView(rg);
        show(dlg().setTitle(S(R.string.fm_zip_title, ps.size())).setView(box).setNegativeButton(S(R.string.btn_cancel), null)
                .setPositiveButton(S(R.string.fm_zip), (d, w) -> {
                    String n = t.getText().toString().trim();
                    if (!Fs.nameOk(n)) { toast(S(R.string.fm_bad_name)); return; }
                    compress(ps, Fs.join(path, n));
                }).create());
    }

    private void compress(List<String> ps, String out) {
        final boolean r = root;
        final String dir = path;
        sel.clear();
        status.setText(S(R.string.fm_compressing));
        io.execute(() -> {
            List<String> rel = new ArrayList<>();
            for (String p : ps) rel.add("./" + Fs.base(p));
            String err;
            String low = out.toLowerCase(Locale.ROOT);
            if (low.endsWith(".zip")) err = zipTo(r, dir, rel, out);
            else {
                List<String> args = new ArrayList<>();
                args.add("tar"); args.add(dir); args.add(out); args.addAll(rel);
                Fs.Result res = Fs.run(r, null, 64 * 1024, args.toArray(new String[0]));
                err = res.ok() ? null : explain(out, res);
            }
            final String e = err == null ? "" : err;
            ui.post(() -> done(e));
        });
    }

    /** zip bằng java.util.zip: đọc từng tệp qua Fs (cat), ghi ra qua Fs (newout) - chạy được cả bằng root */
    private String zipTo(boolean r, String dir, List<String> rel, String out) {
        List<String> args = new ArrayList<>();
        args.add("files"); args.add(dir); args.addAll(rel);
        Fs.Result fl = Fs.run(r, null, 16 * 1024 * 1024, args.toArray(new String[0]));
        if (!fl.ok() && fl.out.isEmpty()) return explain(dir, fl);
        // đã có tệp cùng tên: dừng NGAY (trước đây ống ghi vỡ giữa chừng rồi bước dọn dẹp xoá luôn tệp cũ)
        if (Fs.run(r, null, 4096, "stat", out).ok()) return S(R.string.fm_exists, Fs.base(out));
        Process w = null;
        try {
            w = Fs.start(r, true, "newout", out);
            int n = 0;
            try (ZipOutputStream z = new ZipOutputStream(w.getOutputStream())) {
                for (String line : fl.out.split("\n")) {
                    if (line.length() < 3) continue;
                    String p = line.substring(2);
                    if (p.startsWith("./")) p = p.substring(2);
                    if (p.isEmpty() || p.equals(".") || Fs.unsafeEntry(p)) continue;
                    if (line.startsWith("D/")) { z.putNextEntry(new ZipEntry(p + "/")); z.closeEntry(); continue; }
                    if (!line.startsWith("F/")) continue;
                    if (++n > 50000) throw new Exception("> 50000");
                    z.putNextEntry(new ZipEntry(p));
                    Process c = Fs.start(r, false, "cat", Fs.join(dir, p));
                    try (InputStream in = c.getInputStream()) {
                        byte[] b = new byte[65536];
                        int k;
                        while ((k = in.read(b)) > 0) z.write(b, 0, k);
                    }
                    if (c.waitFor() != 0) throw new Exception(S(R.string.fm_cant_read, p));
                    z.closeEntry();
                }
            }
            int code = w.waitFor();
            if (code == 17) return S(R.string.fm_exists, Fs.base(out));
            if (code != 0) throw new Exception("exit " + code);
            return null;
        } catch (Exception e) {
            int code = -1;
            if (w != null) try { w.getOutputStream().close(); } catch (Exception ignored) { }
            if (w != null) try { code = w.waitFor(); } catch (Exception ignored) { w.destroy(); }
            if (code == 17) return S(R.string.fm_exists, Fs.base(out));   // tệp của người khác tạo xen vào: không đụng
            Fs.run(r, null, 1024, "rm", out);   // không để lại tệp zip dở
            return Fs.lockedHint(out, String.valueOf(e.getMessage())) ? S(R.string.fm_locked) : String.valueOf(e.getMessage());
        }
    }

    // ---------- Root Guard ----------
    /** quét rồi mới cài: người dùng xem kết luận và gõ "cai" để cài bằng apd */
    private void installModule(String p) {
        io.execute(() -> {
            boolean ok = Su.hasRoot();
            ui.post(() -> {
                if (destroyed) return;
                if (!ok) { show(dlg().setMessage(S(R.string.fm_need_gate)).setPositiveButton(S(R.string.btn_close), null).create()); return; }
                host.runInTerm(installCmd(p, S(R.string.fm_install_ask), S(R.string.fm_install_fail)));
            });
        });
    }

    private void pasteNames(String t) {
        if (Fs.hasControl(t)) toast(S(R.string.term_bad_name)); else host.typeInTerm(t);
    }

    /** quét virus các tệp / thư mục đã chọn */
    private void avScan(List<String> ps) {
        String cmd = avScanCmd(ps);
        if (cmd == null) { toast(S(R.string.av_too_many)); return; }
        sel.clear();
        adapter.notifyDataSetChanged();
        paintBar();
        paintStatus();
        host.runInTerm(cmd);
    }

    /** lệnh quét virus cho nhiều app/tệp; null = quá dài cho một dòng lệnh (chế độ dòng của tty: 4096 byte) */
    static String avScanCmd(List<String> items) {
        StringBuilder sb = new StringBuilder("rguard av scan");
        for (String s : items) sb.append(' ').append(Fs.sq(s));
        return items.isEmpty() || sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 3800 ? null : sb.toString();
    }

    static String installCmd(String p, String ask, String fail) {
        // rguard modinstall chép tệp vào thư mục chỉ root đọc, quét và cài ĐÚNG bản chép (chống tráo tệp lúc chờ hỏi)
        return "rguard modinstall " + Fs.sq(p);
    }

    // ---------- mở bằng app khác / chia sẻ ----------
    private void external(String p, boolean send) {
        Uri u = ShareProvider.uriFor(a, p);
        String type = ShareProvider.mime(p);
        Intent it;
        if (send) {
            it = new Intent(Intent.ACTION_SEND);
            it.setType(type);
            it.putExtra(Intent.EXTRA_STREAM, u);
            it.setClipData(android.content.ClipData.newRawUri(Fs.base(p), u));
        } else {
            it = new Intent(Intent.ACTION_VIEW);
            it.setDataAndType(u, type);
        }
        it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            a.startActivity(Intent.createChooser(it, Fs.base(p)));
        } catch (Exception e) {
            toast(S(R.string.fm_no_app));
        }
    }

    /** nhận tệp từ app khác (Chia sẻ / Mở bằng): chép vào Download/RootGuard rồi mở bảng thao tác */
    void importUri(Uri u) {
        // chỉ content:// của app khác: file:// (hay URI của chính app) có thể trỏ vào tệp riêng của app -> lộ ra bộ nhớ chung
        if (u == null || !"content".equals(u.getScheme()) || ShareProvider.authority(a).equals(u.getAuthority())) {
            toast(S(R.string.fm_import_fail, String.valueOf(u)));
            return;
        }
        io.execute(() -> {
            String name = null;
            try (android.database.Cursor c = a.getContentResolver().query(u, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (c != null && c.moveToFirst()) name = c.getString(0);
            } catch (Exception ignored) { }
            if (name == null) name = u.getLastPathSegment();
            if (name != null) name = name.substring(name.lastIndexOf('/') + 1);
            if (!Fs.nameOk(name)) name = "import.bin";
            File dir = hasAccess() ? new File(SDCARD + "/Download/RootGuard") : a.getExternalFilesDir("import");
            String err = null;
            File out = null;
            try {
                if (dir == null) throw new Exception("no storage");
                dir.mkdirs();
                out = new File(dir, name);
                String stem = name, ext = "";
                int dot = name.lastIndexOf('.');
                if (dot > 0) { stem = name.substring(0, dot); ext = name.substring(dot); }
                for (int i = 2; out.exists() && i < 1000; i++) out = new File(dir, stem + "-" + i + ext);
                try (InputStream in = a.getContentResolver().openInputStream(u); OutputStream o = new java.io.FileOutputStream(out)) {
                    if (in == null) throw new Exception("no data");
                    byte[] b = new byte[65536];
                    int k;
                    while ((k = in.read(b)) > 0) o.write(b, 0, k);
                }
            } catch (Exception e) {
                err = String.valueOf(e.getMessage());
            }
            final String e = err;
            final File f = out;
            ui.post(() -> {
                if (destroyed) return;
                if (e != null) { toast(S(R.string.fm_import_fail, e)); return; }
                toast(S(R.string.fm_imported, f.getAbsolutePath()));
                root = false;
                openAfter = f.getName();
                go(f.getParent());
            });
        });
    }

    // =================== DANH SÁCH ===================
    /** dòng phụ của một mục: dạng đơn giản, hoặc dạng ls -l (Linux) */
    String meta(Fs.Entry e, Long dsz) {
        String size = e.isDir() ? dirSizeText(dsz) : Fs.human(e.size);
        if (longView) {
            String when = DateFormat.format("yy-MM-dd HH:mm", e.mtime * 1000).toString();
            return Fs.lsMode(e) + " " + pad(e.owner, 7) + " " + pad(e.group, 7) + " " + padL(size, 7) + " " + when;
        }
        String when = DateFormat.format("dd/MM/yy HH:mm", e.mtime * 1000).toString();
        return (size.isEmpty() ? "" : size + " · ") + when + " · " + Fs.rwx(e.perm) + (root ? " · " + e.owner : "");
    }

    /** "…" đang tính, "?" quá giờ, rỗng = không tính */
    String dirSizeText(Long v) {
        if (!dirSizes || v == null) return dirSizes ? "…" : "";
        if (v == DirSizes.SKIP) return "";
        if (v == DirSizes.TIMEOUT) return "?";
        return Fs.human(v);
    }

    private static String pad(String s, int n) {
        s = s == null || s.isEmpty() ? "?" : s;
        if (s.length() > n) return s.substring(0, n - 1) + "…";
        StringBuilder b = new StringBuilder(s);
        while (b.length() < n) b.append(' ');
        return b.toString();
    }

    private static String padL(String s, int n) {
        StringBuilder b = new StringBuilder();
        for (int i = s.length(); i < n; i++) b.append(' ');
        return b.append(s).toString();
    }

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int pos, View cv, ViewGroup parent) {
            LinearLayout row;
            if (cv instanceof LinearLayout) row = (LinearLayout) cv;
            else {
                row = new LinearLayout(a);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(px(56));
                row.setPadding(px(12), px(6), px(12), px(6));
                ImageView ic = new ImageView(a);
                row.addView(ic, new LinearLayout.LayoutParams(px(32), px(32)));
                LinearLayout tc = Ui.col(a);
                tc.setPadding(px(12), 0, 0, 0);
                TextView n = Ui.text(a, 15, Ui.TEXT);
                n.setSingleLine(true);
                n.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
                tc.addView(n);
                TextView s = Ui.text(a, 12, Ui.DIM);
                s.setSingleLine(true);
                tc.addView(s);
                row.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            }
            Fs.Entry e = shown.get(pos);
            ImageView ic = (ImageView) row.getChildAt(0);
            LinearLayout tc = (LinearLayout) row.getChildAt(1);
            TextView n = (TextView) tc.getChildAt(0), s = (TextView) tc.getChildAt(1);
            String low = e.name.toLowerCase(Locale.ROOT);
            int icon, tint;
            if (e.isDir()) { icon = R.drawable.ic_fm_folder; tint = Ui.WARN; }
            else if (Fs.archiveKind(e.name) != null) { icon = R.drawable.ic_fm_archive; tint = Ui.RED; }
            else { icon = R.drawable.ic_fm_file; tint = low.endsWith(".sh") ? Ui.OK : Ui.DIM; }
            if (e.type == 'l') tint = 0xFF64B5F6;
            ic.setImageResource(icon);
            ic.setImageTintList(android.content.res.ColorStateList.valueOf(tint));
            if (e.type == 'l' && longView && e.target != null) {
                android.text.SpannableString ss = new android.text.SpannableString(e.name + " -> " + e.target);
                ss.setSpan(new android.text.style.ForegroundColorSpan(0xFF64B5F6), e.name.length(), ss.length(), 0);
                n.setText(ss);
            } else n.setText(e.type == 'l' ? e.name + "  →" : e.name);
            n.setTypeface(longView ? Typeface.MONOSPACE : Typeface.DEFAULT);
            s.setTypeface(longView ? Typeface.MONOSPACE : Typeface.DEFAULT);
            s.setTextSize(longView ? 11 : 12);
            s.setSingleLine(!longView);   // ls -l trên máy hẹp: xuống dòng thay vì bị cắt
            // liên kết tới thư mục: không tính (du -x không đi theo liên kết, dễ hiểu nhầm)
            Long dsz = e.isDir() && e.type == 'd' && dirSizes ? sizes.get(full(e), root) : e.isDir() ? DirSizes.SKIP : null;
            s.setText(meta(e, dsz));
            boolean on = sel.contains(e.name);
            row.setBackgroundColor(on ? 0x40E53935 : 0);
            return row;
        }
    }
}
