package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.SslErrorHandler;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebViewDatabase;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Trình duyệt trong app, chạy ở tiến trình riêng ":web" (khai báo trong manifest; kiểm lại lúc mở). Tiến trình chính
 * giữ PIN/khoá TOTP và đã tắt WebView hẳn (WebBridge.lockWebViewOut).
 * An toàn: chỉ https (http tự nâng, không được thì cảnh báo), không cầu nối JavaScript, không đọc file:/content:,
 * không trộn nội dung http, Safe Browsing, cookie bên thứ ba tắt, chứng chỉ lỗi = chặn (không có nút "vẫn vào"),
 * mở app khác phải hỏi, không cấp camera/micro/vị trí, chặn chụp màn hình, không tự điền.
 * Tương thích trang mới: dùng WebView của hệ thống (Chromium, cập nhật qua Play "Android System WebView").
 */
public class WebActivity extends Activity {
    /** chỉ cho test JVM (Robolectric chạy mọi thứ trong một tiến trình) */
    static boolean allowAnyProcessForTest;
    static final int MAX_TABS = 8;
    private static final String PREFS = "rg_web";
    private static final int REQ_FILE = 7;
    private static final int ID_TERM = 0x7247;

    static final class Tab {
        WebView wv;
        String title = "", url = "";
        /** url http gốc khi đang thử bản https */
        String upgradedFrom;
    }

    final ArrayList<Tab> tabs = new ArrayList<>();
    Tab cur;
    private FrameLayout holder;
    EditText addr;
    private ProgressBar prog;
    private Button tabsBtn;
    private ImageButton back, fwd;
    private SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private ValueCallback<Uri[]> fileCb;
    private AlertDialog asking;
    private boolean destroyed;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Lang.wrap(base));
    }

    private String S(int id, Object... a) { return a.length == 0 ? getString(id) : getString(id, a); }
    private int px(float dp) { return Ui.px(this, dp); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    private AlertDialog show(AlertDialog d) { MainActivity.secure(d.getWindow()); d.show(); return d; }
    private AlertDialog.Builder dlg() { return new AlertDialog.Builder(this); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        App.installCrashHandler(this);
        // chung thẻ đa nhiệm với app (tiến trình riêng :web), chống chụp/ghi màn hình như app chính
        MainActivity.secure(getWindow());
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false);
        // WebView không bao giờ được chạy chung tiến trình với PIN/khoá: sai tiến trình thì đóng ngay
        if (!allowAnyProcessForTest && !WebBridge.inWebProcess(this)) { finish(); return; }
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.CARD);
        prefs = getSharedPreferences(PREFS, 0);
        WebView.setWebContentsDebuggingEnabled(false);
        new Thread(() -> {
            WebBridge.recordWebView(getApplicationContext());
            int m = WebBridge.webViewMajor(WebBridge.webViewVersion(getApplicationContext()));
            if (m > 0 && m < WebBridge.WEBVIEW_MIN) ui.post(() -> { if (!destroyed) toast(S(R.string.web_old, m)); });
        }, "rg-wv").start();
        setContentView(build());
        newTab(urlFrom(getIntent()));
    }

    private String urlFrom(Intent it) {
        String u = it != null ? it.getStringExtra(WebBridge.EXTRA_URL) : null;
        return u != null ? u : home();
    }

    /** chỉ số công cụ (0 Google, 1 DuckDuckGo, 2 Bing); bản cũ lưu "ddg" */
    private int engine() {
        int e = prefs.getInt("engine", prefs.getBoolean("ddg", false) ? 1 : 0);
        return e >= 0 && e < WebPolicy.ENGINES.length ? e : 0;
    }
    private String home() { return WebPolicy.ENGINES[engine()][1]; }

    /** trang chào cục bộ (không tải từ mạng): trình duyệt dùng để làm gì, vì sao lược bớt, lối tắt */
    static final String START = "rg:start";
    private boolean en() { return "en".equals(getResources().getConfiguration().getLocales().get(0).getLanguage()); }
    private static String esc(String x) { return x.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }
    private void loadStart(Tab t) {
        boolean e = en();
        String wv = WebBridge.webViewVersion(this);
        StringBuilder links = new StringBuilder();
        for (String[] b : WebPolicy.BOOKMARKS)
            links.append("<a class=b href=\"").append(esc(b[2])).append("\">").append(esc(e ? b[1] : b[0])).append("</a>");
        String h = "<!DOCTYPE html><html><head><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'>"
            + "<style>body{margin:0;background:#0d1117;color:#e6edf3;font-family:system-ui,sans-serif}main{max-width:560px;margin:0 auto;padding:22px 16px}"
            + "h1{font-size:22px;margin:0 0 4px}h1 b{color:#ff4a3d}.s{color:#8b949e;font-size:13.5px;margin-bottom:16px}"
            + ".c{background:#161b22;border:1px solid #30363d;border-radius:16px;padding:12px 14px;margin:10px 0}.c h2{font-size:15px;margin:0 0 6px}"
            + "li{margin:5px 0;color:#c9d1d9;font-size:13.5px;line-height:1.45}.g{display:grid;grid-template-columns:1fr 1fr;gap:8px;margin:12px 0}"
            + ".b{display:block;text-align:center;padding:13px 6px;border-radius:12px;background:#1f2630;border:1px solid #30363d;color:#e6edf3;text-decoration:none;font-size:14px}"
            + ".f{color:#8b949e;font-size:12px;margin-top:14px}</style></head><body><main>"
            + "<h1>\ud83d\udee1\ufe0f <b>Root Guard</b> " + (e ? "Browser" : "Trình duyệt") + "</h1>"
            + "<div class=s>" + (e ? "A safer browser for finding, downloading and checking modules." : "Trình duyệt an toàn hơn để tìm, tải và kiểm tra module.") + "</div>"
            + "<div class=c>\u2b06\ufe0f " + (e ? "Type an address or search words in the bar at the <b>top</b> to open another site."
                                         : "Gõ địa chỉ hoặc từ khoá tìm kiếm vào thanh <b>trên cùng</b> để mở trang khác.") + "</div>"
            + "<div class=g>" + links + "</div>"
            + "<div class=c><h2>" + (e ? "What it is for" : "Dùng để làm gì") + "</h2><ul>"
            + (e ? "<li>Browse any website and search (Google by default, DuckDuckGo in the menu).</li><li>Download modules from anywhere: tap <b>Scan</b> before installing - Root Guard checks them for you.</li><li>Copy commands into the root terminal safely (hidden characters removed, never auto-run).</li>"
                 : "<li>Vào mọi trang web, tìm kiếm (mặc định Google, đổi DuckDuckGo trong menu).</li><li>Tải module từ bất kỳ đâu: bấm <b>Quét</b> trước khi cài - Root Guard kiểm giúp bạn.</li><li>Chép lệnh vào terminal root an toàn (bỏ ký tự ẩn, không tự chạy).</li>")
            + "</ul></div><div class=c><h2>" + (e ? "Why it is safer" : "Vì sao an toàn hơn") + "</h2><ul>"
            + (e ? "<li>Runs in its own process: web pages cannot reach your PIN, codes or the root terminal.</li><li>HTTPS only, no third-party cookies, no file access, no saved passwords, no extensions.</li><li>Fewer features = fewer places for malicious pages to hook in.</li><li>Logging in to important accounts (bank, email): better in your main browser.</li>"
                 : "<li>Chạy ở tiến trình riêng: trang web không chạm được PIN, mã hay terminal root.</li><li>Chỉ HTTPS, chặn cookie bên thứ ba, không đọc tệp, không lưu mật khẩu, không tiện ích mở rộng.</li><li>Ít tính năng = ít chỗ cho trang độc bám vào.</li><li>Đăng nhập tài khoản quan trọng (ngân hàng, email): nên dùng trình duyệt chính.</li>")
            + "</ul></div><div class=f>WebView: " + esc(wv != null ? wv : "?") + (e ? " · updated by Google Play (Android System WebView)" : " · cập nhật qua Google Play (Android System WebView)") + "</div>"
            + "</main></body></html>";
        t.url = START;
        t.title = e ? "Start" : "Trang chào";
        t.wv.loadDataWithBaseURL(null, h, "text/html", "utf-8", null);
        if (t == cur) paintAddr();
    }

    @Override
    protected void onNewIntent(Intent it) {
        super.onNewIntent(it);
        if (it != null && it.getStringExtra(WebBridge.EXTRA_URL) != null) newTab(urlFrom(it));
    }

    // =================== giao diện ===================
    private View build() {
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.BG);
        // không cho dịch vụ tự điền đọc / điền vào trang (trang lạ có thể giả ô nhập PIN, mật khẩu)
        if (Build.VERSION.SDK_INT >= 26) root.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(Ui.CARD);
        top.setPadding(px(8), px(6), px(8), px(6));
        addr = new EditText(this);
        addr.setSingleLine(true);
        addr.setTextSize(15);
        addr.setTextColor(Ui.TEXT);
        addr.setHintTextColor(Ui.DIM);
        addr.setHint(S(R.string.web_addr_hint));
        addr.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        addr.setImeOptions(EditorInfo.IME_ACTION_GO);
        addr.setSelectAllOnFocus(true);
        addr.setBackground(Ui.round(this, Ui.CARD2, 22));
        addr.setPadding(px(16), 0, px(12), 0);
        addr.setCompoundDrawablePadding(px(8));
        addr.setOnEditorActionListener((v, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_GO || ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER) {
                go(addr.getText().toString());
                return true;
            }
            return false;
        });
        // chạm thanh địa chỉ: hiện đủ địa chỉ và chọn hết (gõ là thay luôn, như trình duyệt thường), không để con trỏ ở đầu dòng
        addr.setOnFocusChangeListener((v, f) -> {
            if (!f) { paintAddr(); return; }
            if (cur != null) addr.setText(START.equals(cur.url) ? "" : cur.url);
            addr.post(addr::selectAll);
        });
        top.addView(addr, new LinearLayout.LayoutParams(0, px(44), 1));
        root.addView(top);

        prog = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        prog.setMax(100);
        prog.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.RED));
        root.addView(prog, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(3)));

        holder = new FrameLayout(this);
        holder.setBackgroundColor(0xFFFFFFFF);
        root.addView(holder, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        // thanh dưới: gần ngón tay, nút to, có vạch ngăn
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(Ui.CARD);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        back = icon(R.drawable.ic_web_back, S(R.string.web_back), v -> { if (cur != null && cur.wv.canGoBack()) cur.wv.goBack(); });
        fwd = icon(R.drawable.ic_web_fwd, S(R.string.web_fwd), v -> { if (cur != null && cur.wv.canGoForward()) cur.wv.goForward(); });
        ImageButton reload = icon(R.drawable.ic_web_reload, S(R.string.web_reload), v -> { if (cur != null) cur.wv.reload(); });
        ImageButton dl = icon(R.drawable.ic_web_download, S(R.string.web_downloads), v -> downloads());
        tabsBtn = Ui.secondary(this, "1");
        tabsBtn.setContentDescription(S(R.string.web_tabs));
        tabsBtn.setTextSize(15);
        tabsBtn.setTypeface(Typeface.DEFAULT_BOLD);
        tabsBtn.setOnClickListener(v -> tabsDialog());
        ImageButton menu = icon(R.drawable.ic_web_menu, S(R.string.web_menu), v -> menu());
        View[] items = {back, fwd, reload, dl, tabsBtn, menu};
        for (int i = 0; i < items.length; i++) {
            if (i > 0) {
                View sep = new View(this);
                sep.setBackgroundColor(Ui.LINE);
                bar.addView(sep, new LinearLayout.LayoutParams(1, px(28)));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(52), 1);
            if (items[i] == tabsBtn) { lp = new LinearLayout.LayoutParams(0, px(44), 1); lp.setMargins(px(10), 0, px(10), 0); }
            bar.addView(items[i], lp);
        }
        root.addView(bar);
        // thanh dưới của app: chuyển sang Terminal/Trang chủ... rồi quay lại trang đang xem
        View navLine = new View(this);
        navLine.setBackgroundColor(Ui.LINE);
        root.addView(navLine, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, px(1) / 2)));
        root.addView(AppNav.bar(this));
        return root;
    }

    private ImageButton icon(int res, String desc, View.OnClickListener l) {
        ImageButton b = new ImageButton(this);
        b.setImageResource(res);
        b.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.TEXT));
        b.setBackground(null);
        b.setContentDescription(desc);
        b.setMinimumWidth(px(48));
        b.setMinimumHeight(px(48));
        b.setOnClickListener(l);
        b.setOnLongClickListener(v -> { Toast.makeText(this, desc, Toast.LENGTH_SHORT).show(); return true; });
        return b;
    }

    private void paintAddr() {
        if (cur == null || addr.hasFocus()) return;
        String h = WebPolicy.hostOf(cur.url);
        addr.setText(START.equals(cur.url) ? cur.title : h != null ? h : cur.url);
        boolean https = cur.url.startsWith("https://");
        addr.setCompoundDrawablesRelativeWithIntrinsicBounds(https ? R.drawable.ic_web_lock : 0, 0, 0, 0);
        if (https) addr.getCompoundDrawablesRelative()[0].setTint(Ui.OK);
        back.setAlpha(cur.wv.canGoBack() ? 1f : 0.35f);
        fwd.setAlpha(cur.wv.canGoForward() ? 1f : 0.35f);
        tabsBtn.setText(String.valueOf(tabs.size()));
    }

    // =================== thẻ (tab) ===================
    void newTab(String url) {
        if (tabs.size() >= MAX_TABS) { toast(S(R.string.web_tabs_max, MAX_TABS)); if (cur != null) go(url); return; }
        Tab t = new Tab();
        t.wv = makeWebView(t);
        tabs.add(t);
        switchTo(t);
        go(url);
    }

    private void switchTo(Tab t) {
        if (cur != null && cur != t) cur.wv.onPause();
        cur = t;
        holder.removeAllViews();
        holder.addView(t.wv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        t.wv.onResume();
        paintAddr();
    }

    private void closeTab(Tab t) {
        int i = tabs.indexOf(t);
        if (i < 0) return;
        tabs.remove(i);
        holder.removeView(t.wv);
        t.wv.destroy();
        if (tabs.isEmpty()) { finish(); return; }
        if (cur == t) { cur = null; switchTo(tabs.get(Math.min(i, tabs.size() - 1))); }
        paintAddr();
    }

    AlertDialog tabsDialog() {
        LinearLayout col = Ui.col(this);
        col.setPadding(px(16), px(8), px(16), 0);
        final AlertDialog[] d = new AlertDialog[1];
        for (final Tab t : tabs) {
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setBackground(Ui.round(this, t == cur ? Ui.CARD2 : Ui.CARD, 12));
            TextView tv = Ui.text(this, 14, Ui.TEXT);
            String host = WebPolicy.hostOf(t.url);
            tv.setText(t.title.isEmpty() || t.title.equals(host) ? (host != null ? host : t.url) : t.title + (host != null ? "\n" + host : ""));
            tv.setMaxLines(2);
            tv.setPadding(px(12), px(8), px(8), px(8));
            tv.setOnClickListener(v -> { switchTo(t); d[0].dismiss(); });
            r.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            Button x = Ui.secondary(this, "✕");
            x.setContentDescription(S(R.string.web_tab_close));
            x.setOnClickListener(v -> { closeTab(t); d[0].dismiss(); if (!tabs.isEmpty()) tabsDialog(); });
            r.addView(x, new LinearLayout.LayoutParams(px(48), px(48)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, px(4), 0, px(4));
            r.setMinimumHeight(px(56));
            col.addView(r, lp);
        }
        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        d[0] = dlg().setTitle(S(R.string.web_tabs)).setView(sv)
                .setPositiveButton(S(R.string.web_tab_new), (x, y) -> newTab(home()))
                .setNegativeButton(S(R.string.btn_close), null).create();
        return show(d[0]);
    }

    // =================== WebView ===================
    private WebView makeWebView(final Tab t) {
        WebView wv = new WebView(this);
        if (Build.VERSION.SDK_INT >= 26) wv.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(prefs.getBoolean("js", true));   // trang hiện đại cần JS; tắt được trong menu
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setGeolocationEnabled(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setSaveFormData(false);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        if (Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, prefs.getBoolean("tpc", false));
        wv.setWebViewClient(new Client(t));
        wv.setWebChromeClient(new Chrome(t));
        wv.setDownloadListener((url, ua, cd, mime, len) -> askDownload(url, ua, cd, mime, len));
        wv.setOnLongClickListener(v -> longPress(t));
        return wv;
    }

    /** mở chữ trong thanh địa chỉ / url */
    void go(String input) {
        WebPolicy.search = WebPolicy.ENGINES[engine()][2];
        if (START.equals(input)) { hideKeyboard(); loadStart(cur); return; }
        String u = WebPolicy.fromInput(input);
        if (u == null) return;
        hideKeyboard();
        route(cur, u, true);
    }

    /** true = đã xử lý (không cho WebView tự mở) */
    boolean route(Tab t, String u, boolean typed) {
        if (t == null) return true;
        switch (WebPolicy.classify(u)) {
            case LOAD:
                if (typed) { t.upgradedFrom = null; t.url = u; t.wv.loadUrl(u); if (t == cur) paintAddr(); return true; }
                return false;
            case UPGRADE:
                t.upgradedFrom = u;
                t.url = WebPolicy.upgrade(u);
                t.wv.loadUrl(t.url);
                return true;
            case EXTERNAL:
                askExternal(t, u);
                return true;
            default:
                toast(S(R.string.web_blocked_scheme, String.valueOf(WebPolicy.scheme(u))));
                return true;
        }
    }

    private final class Client extends WebViewClient {
        final Tab t;
        Client(Tab t) { this.t = t; }

        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            String u = r.getUrl().toString();
            if (!r.isForMainFrame()) return WebPolicy.classify(u) != WebPolicy.Kind.LOAD;   // khung con: chỉ https
            return route(t, u, false);
        }

        @Override public void onPageStarted(WebView v, String url, Bitmap fav) {
            t.url = url;
            if (t.upgradedFrom != null && !String.valueOf(WebPolicy.hostOf(t.upgradedFrom)).equals(WebPolicy.hostOf(url))) t.upgradedFrom = null;
            if (t == cur) { prog.setVisibility(View.VISIBLE); paintAddr(); }
        }

        @Override public void onPageFinished(WebView v, String url) {
            t.url = url;
            if (t == cur) { prog.setVisibility(View.INVISIBLE); paintAddr(); }
        }

        @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (!r.isForMainFrame() || t.upgradedFrom == null) return;
            // bản https của trang http không mở được: báo rõ, không tự quay về http
            String from = t.upgradedFrom;
            t.upgradedFrom = null;
            httpWarning(from);
        }

        @Override public void onReceivedSslError(WebView v, SslErrorHandler h, android.net.http.SslError e) {
            h.cancel();   // không bao giờ "vẫn vào"
            if (t == cur) show(dlg().setTitle(S(R.string.web_ssl_title)).setMessage(S(R.string.web_ssl_msg, String.valueOf(WebPolicy.hostOf(e.getUrl()))))
                    .setPositiveButton(S(R.string.btn_close), null).create());
        }

        @Override public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail d) {
            // trình hiển thị trang bị dừng/văng: thay WebView mới thay vì văng cả app
            if (destroyed) return true;
            String u = t.url;
            holder.removeView(t.wv);
            t.wv.destroy();
            t.wv = makeWebView(t);
            if (t == cur) { cur = null; switchTo(t); }
            toast(S(R.string.web_crashed));
            if (u != null && WebPolicy.classify(u) == WebPolicy.Kind.LOAD) t.wv.loadUrl(u);
            return true;
        }
    }

    private final class Chrome extends WebChromeClient {
        final Tab t;
        Chrome(Tab t) { this.t = t; }
        @Override public void onProgressChanged(WebView v, int p) { if (t == cur) prog.setProgress(p); }
        @Override public void onReceivedTitle(WebView v, String title) { t.title = title != null ? title : ""; }
        @Override public void onPermissionRequest(PermissionRequest r) { r.deny(); }   // camera, micro…
        @Override public void onGeolocationPermissionsShowPrompt(String o, GeolocationPermissions.Callback cb) { cb.invoke(o, false, false); }
        @Override public boolean onCreateWindow(WebView v, boolean dialog, boolean gesture, android.os.Message m) { return false; }
        @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
            if (fileCb != null) fileCb.onReceiveValue(null);
            fileCb = cb;
            try {
                startActivityForResult(p.createIntent(), REQ_FILE);
            } catch (ActivityNotFoundException e) {
                fileCb = null;
                return false;
            }
            return true;
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == REQ_FILE && fileCb != null) {
            fileCb.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            fileCb = null;
            return;
        }
        super.onActivityResult(req, res, data);
    }

    // =================== http, app khác ===================
    AlertDialog httpWarning(final String httpUrl) {
        return show(dlg().setTitle(S(R.string.web_http_title))
                .setMessage(S(R.string.web_http_msg, String.valueOf(WebPolicy.hostOf(httpUrl))))
                .setNegativeButton(S(R.string.btn_close), null)
                .setNeutralButton(S(R.string.web_open_external), (x, y) -> openExternalBrowser(httpUrl))
                .create());
    }

    private void openExternalBrowser(String url) {
        Intent it = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE);
        launchOutside(it);
    }

    /** mở intent ra app khác: không bao giờ trỏ về chính app này (MainActivity nhận intent từ ngoài) */
    private boolean launchOutside(Intent it) {
        it.setComponent(null);
        it.setSelector(null);
        it.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            List<ResolveInfo> l = getPackageManager().queryIntentActivities(it, 0);
            for (ResolveInfo ri : l) if (getPackageName().equals(ri.activityInfo.packageName)) { toast(S(R.string.web_ext_self)); return false; }
            startActivity(Intent.createChooser(it, S(R.string.web_open_with)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Exception e) {
            toast(S(R.string.web_ext_none));
            return false;
        }
    }

    AlertDialog askExternal(final Tab t, String url) {
        final WebPolicy.Ext e = WebPolicy.parseExternal(url, getPackageName());
        if (e.blocked) { toast(S(R.string.web_blocked_scheme, String.valueOf(e.scheme))); return null; }
        if (e.data == null && e.fallback != null && e.pkg == null) { t.wv.loadUrl(e.fallback); return null; }
        if (asking != null && asking.isShowing()) return asking;   // trang liên tục đòi mở app: không chồng hộp thoại
        AlertDialog.Builder b = dlg().setTitle(S(R.string.web_ext_title))
                .setMessage(S(R.string.web_ext_msg, e.describe(), String.valueOf(WebPolicy.hostOf(t.url))))
                .setNegativeButton(S(R.string.btn_cancel), null)
                .setPositiveButton(S(R.string.web_ext_open), (x, y) -> {
                    Intent it;
                    if (e.data != null) it = new Intent(Intent.ACTION_VIEW, Uri.parse(e.data));
                    else it = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + e.pkg));
                    it.addCategory(Intent.CATEGORY_BROWSABLE);
                    if (e.pkg != null && e.data != null) it.setPackage(e.pkg);
                    if (!launchOutside(it) && e.fallback != null) t.wv.loadUrl(e.fallback);
                });
        if (e.fallback != null) b.setNeutralButton(S(R.string.web_ext_stay), (x, y) -> t.wv.loadUrl(e.fallback));
        asking = show(b.create());
        return asking;
    }

    // =================== nhấn giữ, chữ chọn -> terminal ===================
    private boolean longPress(Tab t) {
        WebView.HitTestResult h = t.wv.getHitTestResult();
        int ty = h.getType();
        String link = h.getExtra();
        if (ty == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) {
            android.os.Message m = ui.obtainMessage();
            t.wv.requestFocusNodeHref(m);
            String href = m.getData().getString("url");
            if (href != null && !href.isEmpty()) link = href;
        } else if (ty != WebView.HitTestResult.SRC_ANCHOR_TYPE && ty != WebView.HitTestResult.IMAGE_TYPE) return false;
        if (link == null || link.isEmpty()) return false;
        linkMenu(link);
        return true;
    }

    AlertDialog linkMenu(final String link) {
        String[] items = {S(R.string.web_copy_link), S(R.string.web_open_tab), S(R.string.web_download_link)};
        return show(dlg().setTitle(link.length() > 120 ? link.substring(0, 120) + "…" : link)
                .setItems(items, (x, w) -> {
                    if (w == 0) copy(link);
                    else if (w == 1) newTab(link);
                    else askDownload(link, null, null, null, -1);
                }).create());
    }

    void copy(String s) {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        cm.setPrimaryClip(ClipData.newPlainText("Root Guard", s));
        Toast.makeText(this, S(R.string.web_copied), Toast.LENGTH_SHORT).show();
    }

    /** thêm "Gửi vào Terminal" vào thanh chọn chữ của trang */
    @Override
    public void onActionModeStarted(ActionMode mode) {
        super.onActionModeStarted(mode);
        Menu m = mode.getMenu();
        if (m.findItem(ID_TERM) != null || cur == null) return;
        m.add(Menu.NONE, ID_TERM, 0, S(R.string.web_to_term)).setOnMenuItemClickListener(item -> {
            final WebView wv = cur.wv;
            wv.evaluateJavascript("(function(){return String(window.getSelection())})()", v -> {
                String s = null;
                try { s = new org.json.JSONArray("[" + v + "]").getString(0); } catch (Exception ignored) { }
                if (s == null || s.trim().isEmpty()) toast(S(R.string.web_to_term_nosel));
                else sendToTerm(s);
            });
            mode.finish();
            return true;
        });
    }

    /** xem trước đúng chữ sẽ dán (đã gộp một dòng, bỏ ký tự ẩn); không bao giờ tự chạy */
    AlertDialog sendToTerm(String raw) {
        final String t = WebPolicy.forTerminal(raw);
        if (t.isEmpty()) { toast(S(R.string.web_to_term_nosel)); return null; }
        LinearLayout col = Ui.col(this);
        col.setPadding(px(20), px(8), px(20), 0);
        TextView w = Ui.text(this, 14, Ui.WARN);
        w.setText(S(R.string.web_to_term_warn));
        col.addView(w);
        TextView pre = Ui.text(this, 13, Ui.TEXT);
        pre.setTypeface(Typeface.MONOSPACE);
        pre.setTextIsSelectable(true);
        pre.setText(t);
        pre.setPadding(px(10), px(10), px(10), px(10));
        pre.setBackground(Ui.round(this, Ui.CARD2, 8));
        ScrollView sv = new ScrollView(this);
        sv.addView(pre);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.setMargins(0, px(12), 0, 0);
        col.addView(sv, sl);
        if (!raw.trim().equals(t) && raw.indexOf('\n') >= 0) {
            TextView n = Ui.text(this, 12, Ui.DIM);
            n.setText(S(R.string.web_to_term_joined));
            n.setPadding(0, px(8), 0, 0);
            col.addView(n);
        }
        Button cp = Ui.secondary(this, S(R.string.web_copy));
        cp.setOnClickListener(v -> copy(t));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(44));
        cl.setMargins(0, px(10), 0, 0);
        col.addView(cp, cl);
        return show(dlg().setTitle(S(R.string.web_to_term)).setView(col)
                .setNegativeButton(S(R.string.btn_cancel), null)
                .setPositiveButton(S(R.string.web_paste_term), (x, y) -> WebBridge.send(this, "type", t)).create());
    }

    private void pasteClipToTerm() {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        ClipData c = cm.getPrimaryClip();
        CharSequence s = c != null && c.getItemCount() > 0 ? c.getItemAt(0).coerceToText(this) : null;
        if (s == null || s.toString().trim().isEmpty()) toast(S(R.string.web_clip_empty));
        else sendToTerm(s.toString());
    }

    // =================== tải về ===================
    static File dlDir() { return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), WebPolicy.DL_SUBDIR); }

    AlertDialog askDownload(final String url, final String ua, String cd, final String mime, long len) {
        WebPolicy.Kind k = WebPolicy.classify(url);
        if (k == WebPolicy.Kind.UPGRADE) { toast(S(R.string.web_dl_http)); return null; }
        if (k != WebPolicy.Kind.LOAD || !url.startsWith("https://")) { toast(S(R.string.web_dl_unsupported)); return null; }
        String guess = WebPolicy.safeFileName(URLUtil.guessFileName(url, cd, mime));
        LinearLayout col = Ui.col(this);
        col.setPadding(px(20), px(8), px(20), 0);
        TextView info = Ui.text(this, 13, Ui.DIM);
        info.setText(S(R.string.web_dl_info, String.valueOf(WebPolicy.hostOf(url)),
                len > 0 ? Fs.human(len) : "?", "Download/" + WebPolicy.DL_SUBDIR + "/"));
        col.addView(info);
        final EditText name = new EditText(this);
        name.setText(guess);
        name.setSingleLine(true);
        name.setTextColor(Ui.TEXT);
        name.setMinHeight(px(48));
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nl.setMargins(0, px(8), 0, 0);
        col.addView(name, nl);
        String low = guess.toLowerCase(Locale.ROOT);
        if (low.endsWith(".apk") || low.endsWith(".sh") || low.endsWith(".zip") || low.endsWith(".so") || low.endsWith(".kpm")) {
            TextView w = Ui.text(this, 13, Ui.WARN);
            w.setText(S(R.string.web_dl_risky));
            w.setPadding(0, px(8), 0, 0);
            col.addView(w);
        }
        // cookie đăng nhập: trình tải của Android gửi lại nó cho mọi máy chủ được chuyển hướng tới, nên chỉ gửi khi người dùng cần
        final android.widget.CheckBox ck = new android.widget.CheckBox(this);
        ck.setText(S(R.string.web_dl_cookie));
        ck.setTextColor(Ui.DIM);
        ck.setMinHeight(px(48));
        if (CookieManager.getInstance().getCookie(url) != null) col.addView(ck);
        return show(dlg().setTitle(S(R.string.web_dl_title)).setView(col)
                .setNegativeButton(S(R.string.btn_cancel), null)
                .setPositiveButton(S(R.string.web_dl_start), (x, y) -> startDownload(url, ua, mime, WebPolicy.safeFileName(name.getText().toString()), ck.isChecked()))
                .create());
    }

    private void startDownload(String url, String ua, String mime, String name, boolean cookie) {
        DownloadManager dm = getSystemService(DownloadManager.class);
        DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
        String ck = cookie ? CookieManager.getInstance().getCookie(url) : null;
        if (ck != null) r.addRequestHeader("Cookie", ck);
        if (ua != null) r.addRequestHeader("User-Agent", ua);
        if (mime != null) r.setMimeType(mime);
        r.setTitle(name);
        r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        long id;
        try {
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, WebPolicy.DL_SUBDIR + "/" + name);
            id = dm.enqueue(r);
        } catch (Exception e) {
            toast(S(R.string.web_dl_fail, String.valueOf(e.getMessage())));
            return;
        }
        String ids = prefs.getString("dl", "");
        StringBuilder b = new StringBuilder().append(id);
        String[] old = ids.split(",");
        for (int i = 0; i < old.length && i < 29; i++) if (old[i].matches("[0-9]{1,19}")) b.append(',').append(old[i]);
        prefs.edit().putString("dl", b.toString()).apply();
        downloads();
    }

    /** một mục tải: tên, tiến độ, trạng thái, đường tệp khi xong */
    static final class Dl {
        long id, done, total;
        int status;
        String name, path;
    }

    List<Dl> queryDownloads() {
        ArrayList<Dl> l = new ArrayList<>();
        String ids = prefs.getString("dl", "");
        if (ids.isEmpty()) return l;
        ArrayList<Long> want = new ArrayList<>();
        for (String s : ids.split(",")) if (s.matches("[0-9]{1,19}")) want.add(Long.parseLong(s));
        if (want.isEmpty()) return l;
        long[] arr = new long[want.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = want.get(i);
        DownloadManager dm = getSystemService(DownloadManager.class);
        try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(arr))) {
            while (c != null && c.moveToNext()) {
                Dl d = new Dl();
                d.id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
                d.name = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
                d.status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                d.done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                d.total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                String lu = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI));
                if (lu != null && lu.startsWith("file://")) d.path = Uri.parse(lu).getPath();
                l.add(d);
            }
        } catch (Exception ignored) { }
        java.util.Collections.sort(l, (a, b) -> Long.compare(b.id, a.id));
        return l;
    }

    Dialog downloads() { return downloadsDialog(null); }

    /** bảng tải về: tiến độ cập nhật mỗi giây khi đang mở; xong thì Mở trong Tệp / Quét / Cài module */
    Dialog downloadsDialog(List<Dl> fixed) {
        final LinearLayout col = Ui.col(this);
        col.setPadding(px(16), px(8), px(16), px(8));
        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        final AlertDialog d = dlg().setTitle(S(R.string.web_downloads)).setView(sv)
                .setNeutralButton(S(R.string.web_dl_folder), (x, y) -> openInFiles(dlDir().getPath()))
                .setNegativeButton(S(R.string.btn_close), null).create();
        final Runnable[] tick = new Runnable[1];
        tick[0] = () -> {
            if (destroyed || !d.isShowing() && fixed == null) return;
            fillDownloads(col, fixed != null ? fixed : queryDownloads());
            if (fixed == null) ui.postDelayed(tick[0], 1000);
        };
        show(d);
        tick[0].run();
        return d;
    }

    private void fillDownloads(LinearLayout col, List<Dl> l) {
        col.removeAllViews();
        if (l.isEmpty()) {
            TextView t = Ui.text(this, 14, Ui.DIM);
            t.setText(S(R.string.web_dl_none));
            col.addView(t);
            return;
        }
        for (final Dl x : l) {
            LinearLayout card = Ui.col(this);
            card.setBackground(Ui.round(this, Ui.CARD2, 12));
            card.setPadding(px(12), px(10), px(12), px(10));
            TextView n = Ui.text(this, 14, Ui.TEXT);
            n.setText(x.name);
            card.addView(n);
            TextView st = Ui.text(this, 12, Ui.DIM);
            boolean ok = x.status == DownloadManager.STATUS_SUCCESSFUL, bad = x.status == DownloadManager.STATUS_FAILED;
            String size = (x.done > 0 ? Fs.human(x.done) : "0") + (x.total > 0 ? " / " + Fs.human(x.total) : "");
            st.setText(ok ? S(R.string.web_dl_ok, size) : bad ? S(R.string.web_dl_failed) : S(R.string.web_dl_running, size));
            if (bad) st.setTextColor(Ui.RED);
            card.addView(st);
            if (!ok && !bad) {
                ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                pb.setMax(1000);
                pb.setIndeterminate(x.total <= 0);
                if (x.total > 0) pb.setProgress((int) (x.done * 1000 / x.total));
                pb.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.RED));
                card.addView(pb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(8)));
            }
            final String p = ok ? WebPolicy.downloadPath(x.path) : null;
            if (p != null) {
                LinearLayout r = new LinearLayout(this);
                r.setPadding(0, px(8), 0, 0);
                String low = p.toLowerCase(Locale.ROOT);
                addAct(r, S(R.string.web_dl_open_files), v -> openInFiles(p));
                addAct(r, S(R.string.fm_av), v -> WebBridge.send(this, "av", p));
                card.addView(r);
                if (low.endsWith(".zip") || low.endsWith(".sh")) {
                    LinearLayout r2 = new LinearLayout(this);
                    r2.setPadding(0, px(6), 0, 0);
                    addAct(r2, S(R.string.web_dl_scan), v -> WebBridge.send(this, "scan", p));
                    if (low.endsWith(".zip")) addAct(r2, S(R.string.web_dl_install), v -> WebBridge.send(this, "install", p));
                    card.addView(r2);
                }
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, px(6), 0, px(6));
            col.addView(card, lp);
        }
    }

    private void addAct(LinearLayout r, String label, View.OnClickListener l) {
        Button b = Ui.chip(this, label);
        b.setBackground(Ui.round(this, Ui.LINE, 14));
        b.setMinHeight(px(44));
        b.setMinimumHeight(px(44));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(44), 1);
        if (r.getChildCount() > 0) lp.setMargins(px(6), 0, 0, 0);
        r.addView(b, lp);
    }

    /** mở tab Tệp của app chính tại đường dẫn (tệp thì chọn sẵn tệp đó) */
    private void openInFiles(String path) {
        Intent it = new Intent("io.github.kduyxqlc.rootguard.FILES").setClassName(getPackageName(), getPackageName() + ".MainActivity")
                .putExtra("rg_fm_path", path).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        startActivity(it);
    }

    // =================== menu ===================
    AlertDialog menu() {
        final boolean tpc = prefs.getBoolean("tpc", false), js = prefs.getBoolean("js", true);

        String[] items = {
                S(R.string.web_tab_new), S(R.string.web_bookmarks), S(R.string.web_bm_add),
                S(R.string.web_clip_to_term), S(R.string.web_open_external),
                S(tpc ? R.string.web_tpc_on : R.string.web_tpc_off), S(js ? R.string.web_js_on : R.string.web_js_off),
                S(R.string.web_clear), S(R.string.web_about), S(R.string.web_home) + ": " + WebPolicy.ENGINES[engine()][0], S(R.string.web_guide), S(R.string.web_quit)};
        return show(dlg().setTitle(S(R.string.web_menu)).setItems(items, (x, w) -> {
            switch (w) {
                case 0: newTab(home()); break;
                case 1: bookmarks(); break;
                case 2: addBookmark(); break;
                case 3: pasteClipToTerm(); break;
                case 4: if (cur != null && WebPolicy.classify(cur.url) == WebPolicy.Kind.LOAD) openExternalBrowser(cur.url); break;
                case 5: prefs.edit().putBoolean("tpc", !tpc).apply();
                    for (Tab t : tabs) CookieManager.getInstance().setAcceptThirdPartyCookies(t.wv, !tpc);
                    toast(S(!tpc ? R.string.web_tpc_on : R.string.web_tpc_off)); break;
                case 6: prefs.edit().putBoolean("js", !js).apply();
                    for (Tab t : tabs) { t.wv.getSettings().setJavaScriptEnabled(!js); t.wv.reload(); }
                    toast(S(!js ? R.string.web_js_on : R.string.web_js_off)); break;
                case 7: clearData(); break;
                case 8: about(); break;
                case 9: {
                    String[] names = new String[WebPolicy.ENGINES.length];
                    for (int i = 0; i < names.length; i++) names[i] = WebPolicy.ENGINES[i][0];
                    show(dlg().setTitle(S(R.string.web_home)).setSingleChoiceItems(names, engine(), (dd, i) -> {
                        prefs.edit().putInt("engine", i).apply();
                        WebPolicy.search = WebPolicy.ENGINES[i][2];
                        dd.dismiss();
                        toast(S(R.string.web_home) + ": " + names[i]);
                    }).create());
                    break;
                }
                case 10: newTab(START); break;
                default: finish();
            }
        }).create());
    }

    /** dấu trang: có sẵn (GitHub Root Guard…) + của người dùng (chỉ https) */
    List<String[]> bookmarkList() {
        ArrayList<String[]> l = new ArrayList<>();
        boolean en = getResources().getConfiguration().getLocales().get(0).getLanguage().equals("en");
        for (String[] b : WebPolicy.BOOKMARKS) l.add(new String[]{en ? b[1] : b[0], b[2], ""});
        for (String s : prefs.getString("bm", "").split("\n")) {
            int i = s.indexOf('\t');
            if (i > 0 && WebPolicy.classify(s.substring(i + 1)) == WebPolicy.Kind.LOAD) l.add(new String[]{s.substring(0, i), s.substring(i + 1), "u"});
        }
        return l;
    }

    AlertDialog bookmarks() {
        final List<String[]> l = bookmarkList();
        String[] names = new String[l.size()];
        for (int i = 0; i < names.length; i++) names[i] = l.get(i)[0] + "\n" + WebPolicy.hostOf(l.get(i)[1]);
        final AlertDialog d = dlg().setTitle(S(R.string.web_bookmarks)).setItems(names, (x, w) -> route(cur, l.get(w)[1], true))
                .setNegativeButton(S(R.string.btn_close), null).create();
        show(d);
        d.getListView().setOnItemLongClickListener((p, v, pos, id) -> {
            if (!"u".equals(l.get(pos)[2])) return false;
            removeBookmark(l.get(pos)[1]);
            d.dismiss();
            toast(S(R.string.web_bm_removed));
            return true;
        });
        return d;
    }

    private void addBookmark() {
        if (cur == null || WebPolicy.classify(cur.url) != WebPolicy.Kind.LOAD || !cur.url.startsWith("https://")) return;
        String title = (cur.title.isEmpty() ? String.valueOf(WebPolicy.hostOf(cur.url)) : cur.title).replace('\t', ' ').replace('\n', ' ');
        if (title.length() > 80) title = title.substring(0, 80);
        removeBookmark(cur.url);
        String old = prefs.getString("bm", "");
        prefs.edit().putString("bm", (old.isEmpty() ? "" : old + "\n") + title + "\t" + cur.url).apply();
        toast(S(R.string.web_bm_added));
    }

    private void removeBookmark(String url) {
        StringBuilder b = new StringBuilder();
        for (String s : prefs.getString("bm", "").split("\n")) if (!s.isEmpty() && !s.endsWith("\t" + url)) b.append(b.length() > 0 ? "\n" : "").append(s);
        prefs.edit().putString("bm", b.toString()).apply();
    }

    private void clearData() {
        show(dlg().setTitle(S(R.string.web_clear)).setMessage(S(R.string.web_clear_msg))
                .setNegativeButton(S(R.string.btn_cancel), null)
                .setPositiveButton(S(R.string.web_clear_do), (x, y) -> {
                    CookieManager.getInstance().removeAllCookies(null);
                    CookieManager.getInstance().flush();
                    WebStorage.getInstance().deleteAllData();
                    GeolocationPermissions.getInstance().clearAll();
                    WebViewDatabase.getInstance(this).clearHttpAuthUsernamePassword();
                    for (Tab t : tabs) { t.wv.clearCache(true); t.wv.clearHistory(); t.wv.clearFormData(); }
                    prefs.edit().remove("dl").apply();
                    toast(S(R.string.web_cleared));
                }).create());
    }

    private void about() {
        String v = WebBridge.webViewVersion(this);
        show(dlg().setTitle(S(R.string.web_about)).setMessage(S(R.string.web_about_msg, v != null ? v : "?",
                String.valueOf(WebBridge.processName(this))))
                .setPositiveButton(S(R.string.btn_close), null).create());
    }

    private void hideKeyboard() {
        InputMethodManager im = getSystemService(InputMethodManager.class);
        if (im != null) im.hideSoftInputFromWindow(addr.getWindowToken(), 0);
        addr.clearFocus();
    }

    @Override
    public void onBackPressed() {
        if (cur != null && cur.wv.canGoBack()) { cur.wv.goBack(); return; }
        if (tabs.size() > 1) { closeTab(cur); return; }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (cur != null) cur.wv.onPause();
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (cur != null) cur.wv.onResume();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        ui.removeCallbacksAndMessages(null);
        for (Tab t : tabs) { holder.removeView(t.wv); t.wv.destroy(); }
        tabs.clear();
        super.onDestroy();
    }
}
