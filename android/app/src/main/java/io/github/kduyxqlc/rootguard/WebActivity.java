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
    private static final int REQ_FILE = 7, REQ_WRITE = 8;
    private static final int ID_TERM = 0x7247;

    static final class Tab {
        WebView wv;
        String title = "", url = "";
        /** url http gốc khi đang thử bản https */
        String upgradedFrom;
        /** máy chủ của trang chính + lá chắn (đọc ở luồng mạng của WebView) */
        volatile String pageHost;
        volatile boolean shield;
        boolean loading, desktop;
        /** thẻ mở lại sau khi trình duyệt bị đóng đột ngột: chỉ tải khi người dùng chuyển tới */
        String pending;
        /** trang đang thật sự hiện trong thẻ (liên kết tải tệp không bao giờ thành trang) */
        String shown;
        int blocked;
        final java.util.TreeMap<String, Integer> blockedHosts = new java.util.TreeMap<>();
        synchronized void resetBlocked() { blocked = 0; blockedHosts.clear(); }
        synchronized void hit(String h) {
            blocked++;
            String k = WebShield.site(h);
            if (blockedHosts.size() < 40 || blockedHosts.containsKey(k)) blockedHosts.merge(k, 1, Integer::sum);
        }
        synchronized int count() { return blocked; }
        synchronized List<String> names() { return new ArrayList<>(blockedHosts.keySet()); }
    }

    final ArrayList<Tab> tabs = new ArrayList<>();
    Tab cur;
    private FrameLayout holder;
    EditText addr;
    private ProgressBar prog;
    private Button tabsBtn;
    private ImageButton back, fwd, lock, reload;
    private TextView shieldN;
    private LinearLayout findBar;
    private EditText findIn;
    private TextView findN;
    private SharedPreferences prefs;
    /** lựa chọn riêng từng trang + danh sách tải: chế độ riêng tư dùng tệp riêng, bị xoá khi đóng */
    private SharedPreferences sp;
    /** trang giống trang giả mà người dùng đã chọn vẫn vào (chỉ trong lần mở này) */
    private final java.util.Set<String> okHosts = new java.util.HashSet<>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private ValueCallback<Uri[]> fileCb;
    private Dialog asking;
    private boolean destroyed, counted;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Lang.wrap(base));
    }

    private String S(int id, Object... a) { return a.length == 0 ? getString(id) : getString(id, a); }
    private int px(float dp) { return Ui.px(this, dp); }
    private void toast(String s) { Tip.makeText(this, s, Tip.LENGTH_LONG).show(); }
    private <D extends Dialog> D up(D d) { d.show(); return d; }
    /** true ở PrivateWebActivity */
    boolean isPrivate() { return false; }
    private static boolean privReady;
    private static int privLive;
    private int accent() { return isPrivate() ? WebUi.PRIVATE : Ui.RED; }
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
        if (isPrivate()) {
            if (Build.VERSION.SDK_INT < 28) { WebBridge.setPrivate(this, false); finish(); return; }
            privLive++;
            counted = true;
            if (!privReady) {
                // trước mọi lần chạm WebView trong tiến trình này: dọn phần còn sót, rồi dùng thư mục dữ liệu riêng
                WebBridge.wipePrivate(this);
                if (!allowAnyProcessForTest) WebView.setDataDirectorySuffix(WebBridge.PRIV_DIR);
                privReady = true;
            }
        } else if (!allowAnyProcessForTest && Build.VERSION.SDK_INT >= 28 && !WebBridge.privateOn(this)) WebBridge.wipeLater(getApplicationContext());
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.CARD);
        loadPrefs();
        WebView.setWebContentsDebuggingEnabled(false);
        new Thread(() -> {
            WebBridge.recordWebView(getApplicationContext());
            int m = WebBridge.webViewMajor(WebBridge.webViewVersion(getApplicationContext()));
            if (m > 0 && m < WebBridge.WEBVIEW_MIN) ui.post(() -> { if (!destroyed) toast(S(R.string.web_old, m)); });
        }, "rg-wv").start();
        serviceWorkers();
        setContentView(build());
        String first = getIntent() != null ? getIntent().getStringExtra(WebBridge.EXTRA_URL) : null;
        if (isPrivate() || !restoreTabs() || first != null) newTab(first == null && isPrivate() ? START : urlFrom(getIntent()));
        keepTabs = !isPrivate();
        saveTabs();
    }

    // =================== nhớ thẻ đang mở ===================
    // Android có thể giết tiến trình trình duyệt bất cứ lúc nào (thiếu RAM, Google Play Services khởi động lại). Cửa sổ thường ghi lại
    // địa chỉ các thẻ; người dùng tự đóng trình duyệt hoặc xoá dữ liệu thì xoá theo. Chế độ riêng tư KHÔNG BAO GIỜ ghi.
    static final String TABS = "rg_web_tabs";
    private boolean keepTabs;

    private void saveTabs() {
        if (!keepTabs || isPrivate() || destroyed) return;
        org.json.JSONArray a = new org.json.JSONArray();
        int at = 0;
        for (Tab t : tabs) {
            String u = t.pending != null ? t.pending : t.url;
            if (!savable(u)) continue;
            if (t == cur) at = a.length();
            a.put(new org.json.JSONArray().put(u).put(t.title.length() > 200 ? t.title.substring(0, 200) : t.title));
        }
        getSharedPreferences(TABS, 0).edit().putString("list", a.toString()).putInt("at", at).apply();
    }

    static boolean savable(String u) {
        return u != null && u.length() <= 4000 && (START.equals(u) || u.startsWith("https://") && WebPolicy.classify(u) == WebPolicy.Kind.LOAD);
    }

    /** đọc danh sách đã lưu: {url, tiêu đề}; dữ liệu hỏng thì coi như không có */
    static List<String[]> parseTabs(String json) {
        ArrayList<String[]> l = new ArrayList<>();
        try {
            org.json.JSONArray a = new org.json.JSONArray(json == null ? "[]" : json);
            for (int i = 0; i < a.length() && l.size() < MAX_TABS; i++) {
                org.json.JSONArray x = a.getJSONArray(i);
                if (savable(x.getString(0))) l.add(new String[]{x.getString(0), x.optString(1, "")});
            }
        } catch (org.json.JSONException e) { l.clear(); }
        return l;
    }

    /** true nếu đã dựng lại thẻ. Trang nào làm trình duyệt chết hai lần liền thì lần sau không tự mở nữa. */
    private boolean restoreTabs() {
        SharedPreferences p = getSharedPreferences(TABS, 0);
        List<String[]> l = parseTabs(p.getString("list", null));
        if (l.isEmpty() || l.size() == 1 && (START.equals(l.get(0)[0]) || home().equals(l.get(0)[0]))) return false;
        int tries = p.getInt("tries", 0), at = Math.max(0, Math.min(p.getInt("at", 0), l.size() - 1));
        p.edit().putInt("tries", tries + 1).commit();   // ghi xong mới mở: chết ngay lúc mở vẫn đếm được
        ui.postDelayed(() -> getSharedPreferences(TABS, 0).edit().remove("tries").apply(), 20_000);
        for (String[] x : l) {
            Tab t = new Tab();
            t.pending = x[0];
            t.title = x[1];
            t.wv = makeWebView(t);
            tabs.add(t);
        }
        if (tries >= 2) {   // thẻ vẫn còn trong danh sách, nhưng mở trang chào thay vì trang gây lỗi
            if (tabs.size() < MAX_TABS) { newTab(START); toast(S(R.string.web_restore_hold)); return true; }
            tabs.get(at).pending = START;
        }
        switchTo(tabs.get(at));
        toast(S(R.string.web_restored, l.size()));
        return true;
    }

    private void forgetTabs() { getSharedPreferences(TABS, 0).edit().clear().apply(); }

    /** hai tiến trình trình duyệt cùng dùng tệp này: đọc lại nếu tiến trình kia vừa ghi */
    @SuppressWarnings("deprecation")
    private void loadPrefs() {
        prefs = getSharedPreferences(PREFS, MODE_MULTI_PROCESS);
        sp = isPrivate() ? getSharedPreferences(WebBridge.PRIV_PREFS, 0) : prefs;
    }

    /** service worker tự tải ngoài trang: lọc bằng cùng danh sách */
    private void serviceWorkers() {
        if (allowAnyProcessForTest) return;
        try {
            android.webkit.ServiceWorkerController.getInstance().setServiceWorkerClient(new android.webkit.ServiceWorkerClient() {
                @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebResourceRequest r) {
                    return prefs.getBoolean("shield", true) && WebShield.listed(host(r)) ? blockedReply() : null;
                }
            });
        } catch (RuntimeException ignored) { }
    }

    private static String host(WebResourceRequest r) {
        String h = r.getUrl().getHost();
        return h == null ? null : h.toLowerCase(Locale.ROOT);
    }
    private static android.webkit.WebResourceResponse blockedReply() {
        return new android.webkit.WebResourceResponse("text/plain", "utf-8", 403, "Blocked", null, new java.io.ByteArrayInputStream(new byte[0]));
    }

    // =================== lựa chọn: chung và riêng từng trang ===================
    private boolean site(String kind, String url, boolean def) {
        int v = sp.getInt(kind + ":" + WebShield.site(WebPolicy.hostOf(url)), -1);
        return v < 0 ? def : v == 1;
    }
    private void setSite(String kind, String url, boolean on, boolean def) {
        String k = kind + ":" + WebShield.site(WebPolicy.hostOf(url));
        if (on == def) sp.edit().remove(k).apply(); else sp.edit().putInt(k, on ? 1 : 0).apply();
    }
    boolean jsFor(String u) { return site("js", u, prefs.getBoolean("js", true)); }
    boolean tpcFor(String u) { return site("tpc", u, prefs.getBoolean("tpc", false)); }
    boolean shieldFor(String u) { return site("ab", u, prefs.getBoolean("shield", true)); }

    /** đặt lựa chọn của trang sắp mở; true nếu JavaScript vừa bị tắt */
    private boolean applySite(Tab t, String url) {
        if (WebPolicy.hostOf(url) == null) return false;
        boolean js = jsFor(url), was = t.wv.getSettings().getJavaScriptEnabled();
        if (js != was) t.wv.getSettings().setJavaScriptEnabled(js);
        CookieManager.getInstance().setAcceptThirdPartyCookies(t.wv, tpcFor(url));
        t.shield = shieldFor(url);
        return was && !js;
    }

    /** áp lại cho các thẻ sau khi đổi lựa chọn; thẻ đang xem tải lại */
    private void reapply() {
        for (Tab t : tabs) applySite(t, t.url);
        if (cur != null && WebPolicy.hostOf(cur.url) != null) cur.wv.reload();
        paintAddr();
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
    String startHtml() {
        boolean e = en(), pv = isPrivate();
        String wv = WebBridge.webViewVersion(this), ac = pv ? "#a78bfa" : "#ff4a3d";
        StringBuilder links = new StringBuilder();
        for (String[] b : bookmarkList())
            links.append("<a class=b href=\"").append(esc(b[1])).append("\"><i>").append(esc(b[0].isEmpty() ? "?" : b[0].substring(0, 1).toUpperCase(Locale.ROOT)))
                    .append("</i><span>").append(esc(b[0])).append("</span></a>");
        long n = prefs.getLong("blk", 0);
        return "<!DOCTYPE html><html><head><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'>"
            + "<style>body{margin:0;background:#0d1117;color:#e6edf3;font-family:system-ui,sans-serif}main{max-width:560px;margin:0 auto;padding:26px 16px}"
            + "h1{font-size:23px;margin:0 0 4px}h1 b{color:" + ac + "}.s{color:#9aa4b0;font-size:14px;line-height:1.5}"
            + ".c{background:#161b22;border:1px solid #30363d;border-radius:18px;padding:14px 16px;margin:14px 0}.c h2{font-size:15px;margin:0 0 6px}"
            + "ul{margin:0;padding-left:18px}li{margin:6px 0;color:#c9d1d9;font-size:14px;line-height:1.45}"
            + ".g{display:grid;grid-template-columns:1fr 1fr;gap:10px;margin:18px 0}"
            + ".b{display:flex;align-items:center;padding:12px;border-radius:16px;background:#1b222c;border:1px solid #30363d;color:#e6edf3;text-decoration:none;font-size:14px;min-width:0}"
            + ".b i{flex:none;margin-right:10px;width:34px;height:34px;border-radius:11px;background:" + ac + "26;color:" + ac + ";font:600 16px/34px system-ui;text-align:center}"
            + ".b span{overflow:hidden;text-overflow:ellipsis;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical}"
            + ".n{font-size:28px;font-weight:700;color:#3fb950}.f{color:#8b949e;font-size:12px;margin-top:16px}</style></head><body><main>"
            + "<h1><b>" + (pv ? (e ? "Private mode" : "Chế độ riêng tư") : "Root Guard") + "</b>" + (pv ? "" : e ? " Browser" : " · Trình duyệt") + "</h1>"
            + "<div class=s>" + (pv ? (e ? "Cookies, sign-ins, history and cache of this window are erased when it closes." : "Cookie, đăng nhập, lịch sử và bộ nhớ đệm của cửa sổ này bị xoá khi đóng.")
                                    : (e ? "Type an address or search words in the bar at the top." : "Gõ địa chỉ hoặc từ khoá vào thanh trên cùng.")) + "</div>"
            + "<div class=g>" + links + "</div>"
            + (pv ? "<div class=c><h2>" + (e ? "Good to know" : "Nên biết") + "</h2><ul>"
                    + (e ? "<li>Downloaded files and saved bookmarks stay.</li><li>Your network provider and the sites you visit still see your connection.</li><li>To leave: Menu, turn off Private mode.</li>"
                         : "<li>Tệp đã tải và dấu trang đã lưu vẫn còn.</li><li>Nhà mạng và trang bạn vào vẫn thấy kết nối của bạn.</li><li>Muốn thoát: Menu, tắt Chế độ riêng tư.</li>") + "</ul></div>"
                  : (n == 0 ? "" : "<div class=c><div class=n>" + n + "</div><div class=s>" + (e ? "ads and trackers blocked so far" : "quảng cáo và trình theo dõi đã chặn") + "</div></div>")
                    + "<div class=c><h2>" + (e ? "What protects you here" : "Ở đây bạn được bảo vệ gì") + "</h2><ul>"
                    + (e ? "<li>Tap the lock to see and change what this site may do.</li><li>Modules, scripts and apps are scanned right after download (when the root gate is open).</li><li>You get a warning when an address imitates a well-known site.</li><li>Pages run in their own process, away from your PIN, codes and root terminal. HTTPS only.</li><li>For banking, use your main browser.</li>"
                         : "<li>Chạm ổ khoá để xem và chỉnh quyền của trang đang mở.</li><li>Module, script, app được quét ngay khi tải xong (lúc cổng root đang mở).</li><li>Có cảnh báo khi địa chỉ bắt chước trang quen thuộc.</li><li>Trang chạy ở tiến trình riêng, tách khỏi PIN, mã và terminal root. Chỉ HTTPS.</li><li>Việc ngân hàng nên dùng trình duyệt chính.</li>")
                    + "</ul></div>")
            + "<div class=f>WebView: " + esc(wv != null ? wv : "?") + (e ? " · updated by Google Play" : " · cập nhật qua Google Play") + "</div>"
            + "</main></body></html>";
    }

    private void loadStart(Tab t) {
        t.url = START;
        t.title = S(R.string.web_start);
        t.shown = START;
        t.pageHost = null;
        t.resetBlocked();
        t.wv.loadDataWithBaseURL(null, startHtml(), "text/html", "utf-8", null);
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
        // Android 8: ô nhập đầu tiên tự chiếm con trỏ khi mở, và clearFocus() lại trả con trỏ về đó -> thanh địa chỉ coi như đang gõ,
        // không hiện địa chỉ thật của trang. Để khung ngoài giữ con trỏ khi không ai gõ.
        root.setFocusableInTouchMode(true);
        root.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        if (Build.VERSION.SDK_INT >= 26) root.setDefaultFocusHighlightEnabled(false);
        // không cho dịch vụ tự điền đọc / điền vào trang (trang lạ có thể giả ô nhập PIN, mật khẩu)
        if (Build.VERSION.SDK_INT >= 26) root.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(Ui.CARD);
        top.setPadding(px(8), px(6), px(8), px(6));
        LinearLayout pill = new LinearLayout(this);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(isPrivate() ? Ui.outlined(this, Ui.alpha(WebUi.PRIVATE, 0x22), WebUi.PRIVATE, 23) : Ui.outlined(this, Ui.CARD2, Ui.LINE, 23));
        lock = icon(R.drawable.ic_web_lock, S(R.string.web_site), v -> sitePanel());
        lock.setPadding(px(12), px(12), px(8), px(12));
        lock.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        pill.addView(lock, new LinearLayout.LayoutParams(px(44), px(46)));
        addr = new EditText(this);
        addr.setSingleLine(true);
        addr.setTextSize(15);
        addr.setTextColor(Ui.TEXT);
        addr.setHintTextColor(Ui.DIM);
        addr.setHint(S(R.string.web_addr_hint));
        addr.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        addr.setImeOptions(EditorInfo.IME_ACTION_GO);
        addr.setSelectAllOnFocus(true);
        addr.setBackground(null);
        addr.setPadding(px(2), 0, px(4), 0);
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
        pill.addView(addr, new LinearLayout.LayoutParams(0, px(46), 1));
        // số quảng cáo / trình theo dõi đã chặn ở trang này
        shieldN = Ui.text(this, 13, Ui.OK);
        shieldN.setTypeface(Ui.MEDIUM);
        shieldN.setGravity(Gravity.CENTER);
        shieldN.setMinWidth(px(44));
        shieldN.setPadding(px(6), 0, px(6), 0);
        shieldN.setCompoundDrawablePadding(px(3));
        shieldN.setOnClickListener(v -> sitePanel());
        pill.addView(shieldN, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(46)));
        reload = icon(R.drawable.ic_web_reload, S(R.string.web_reload), v -> {
            if (cur == null) return;
            if (cur.loading) cur.wv.stopLoading(); else if (START.equals(cur.url)) loadStart(cur); else cur.wv.reload();
        });
        pill.addView(reload, new LinearLayout.LayoutParams(px(44), px(46)));
        top.addView(pill, new LinearLayout.LayoutParams(0, px(46), 1));
        root.addView(top);

        prog = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        prog.setMax(100);
        prog.setProgressTintList(android.content.res.ColorStateList.valueOf(accent()));
        root.addView(prog, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(3)));

        holder = new FrameLayout(this);
        holder.setBackgroundColor(Ui.BG);
        root.addView(holder, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        root.addView(findBar = buildFind());

        // thanh dưới: gần ngón tay, nút to, có vạch ngăn
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(Ui.CARD);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        back = icon(R.drawable.ic_web_back, S(R.string.web_back), v -> { if (cur != null && cur.wv.canGoBack()) cur.wv.goBack(); });
        fwd = icon(R.drawable.ic_web_fwd, S(R.string.web_fwd), v -> { if (cur != null && cur.wv.canGoForward()) cur.wv.goForward(); });
        ImageButton homeB = icon(R.drawable.ic_nav_home, S(R.string.web_go_home), v -> { if (cur != null) go(isPrivate() ? START : home()); });
        ImageButton dl = icon(R.drawable.ic_web_download, S(R.string.web_downloads), v -> downloads());
        tabsBtn = Ui.secondary(this, "1");
        tabsBtn.setContentDescription(S(R.string.web_tabs));
        tabsBtn.setTextSize(15);
        tabsBtn.setTypeface(Typeface.DEFAULT_BOLD);
        tabsBtn.setOnClickListener(v -> tabsDialog());
        ImageButton menu = icon(R.drawable.ic_web_menu, S(R.string.web_menu), v -> menu());
        View[] items = {back, fwd, homeB, dl, tabsBtn, menu};
        for (int i = 0; i < items.length; i++) {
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
        b.setOnLongClickListener(v -> { Tip.makeText(this, desc, Tip.LENGTH_SHORT).show(); return true; });
        return b;
    }

    private void paintAddr() {
        if (cur == null || addr.hasFocus()) return;
        String h = WebPolicy.hostOf(cur.url);
        addr.setText(START.equals(cur.url) ? cur.title : h != null ? h : cur.url);
        boolean https = cur.url.startsWith("https://"), start = START.equals(cur.url);
        lock.setImageResource(https ? R.drawable.ic_web_lock : start ? isPrivate() ? R.drawable.ic_web_private : R.drawable.ic_web_find : R.drawable.ic_web_info);
        lock.setImageTintList(android.content.res.ColorStateList.valueOf(isPrivate() ? WebUi.PRIVATE : https ? Ui.OK : Ui.DIM));
        lock.setEnabled(https);
        reload.setImageResource(cur.loading ? R.drawable.ic_web_close : R.drawable.ic_web_reload);
        reload.setContentDescription(S(cur.loading ? R.string.web_stop : R.string.web_reload));
        paintShield();
        back.setAlpha(cur.wv.canGoBack() ? 1f : 0.35f);
        fwd.setAlpha(cur.wv.canGoForward() ? 1f : 0.35f);
        tabsBtn.setText(String.valueOf(tabs.size()));
    }

    private void paintShield() {
        if (cur == null) return;
        boolean site = WebPolicy.hostOf(cur.url) != null;
        shieldN.setVisibility(site ? View.VISIBLE : View.GONE);
        if (!site) return;
        int n = cur.count(), c = cur.shield ? Ui.OK : Ui.DIM;
        shieldN.setText(n > 999 ? "999+" : n > 0 ? String.valueOf(n) : "");
        shieldN.setTextColor(c);
        android.graphics.drawable.Drawable d = getDrawable(R.drawable.ic_web_shield).mutate();
        d.setTint(c);
        d.setBounds(0, 0, px(18), px(18));
        shieldN.setCompoundDrawablesRelative(d, null, null, null);
        shieldN.setContentDescription(S(cur.shield ? R.string.web_shield_n : R.string.web_shield_off, n));
    }

    private boolean shieldPosted;
    /** gọi từ luồng mạng của WebView: gom lại, vẽ tối đa ~3 lần/giây */
    private void blockedOne(final Tab t) {
        ui.post(() -> {
            newBlocked++;
            if (shieldPosted || destroyed) return;
            shieldPosted = true;
            ui.postDelayed(() -> { shieldPosted = false; if (!destroyed && t == cur) paintShield(); }, 300);
        });
    }
    private long newBlocked;

    // =================== tìm trong trang ===================
    private LinearLayout buildFind() {
        LinearLayout f = new LinearLayout(this);
        f.setGravity(Gravity.CENTER_VERTICAL);
        f.setBackgroundColor(Ui.CARD);
        f.setPadding(px(12), px(4), px(4), px(4));
        f.setVisibility(View.GONE);
        findIn = new EditText(this);
        findIn.setSingleLine(true);
        findIn.setTextSize(15);
        findIn.setTextColor(Ui.TEXT);
        findIn.setHintTextColor(Ui.DIM);
        findIn.setHint(S(R.string.web_find));
        findIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        findIn.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        findIn.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence x, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable e) {
                if (cur == null) return;
                if (e.length() == 0) { cur.wv.clearMatches(); findN.setText(""); } else cur.wv.findAllAsync(e.toString());
            }
        });
        findIn.setOnEditorActionListener((v, id, ev) -> { if (cur != null) cur.wv.findNext(true); return true; });
        f.addView(findIn, new LinearLayout.LayoutParams(0, px(48), 1));
        findN = Ui.text(this, 13, Ui.DIM);
        findN.setPadding(px(8), 0, px(4), 0);
        f.addView(findN);
        f.addView(icon(R.drawable.ic_web_up, S(R.string.web_find_prev), v -> { if (cur != null) cur.wv.findNext(false); }), new LinearLayout.LayoutParams(px(48), px(48)));
        f.addView(icon(R.drawable.ic_web_down, S(R.string.web_find_next), v -> { if (cur != null) cur.wv.findNext(true); }), new LinearLayout.LayoutParams(px(48), px(48)));
        f.addView(icon(R.drawable.ic_web_close, S(R.string.btn_close), v -> closeFind()), new LinearLayout.LayoutParams(px(48), px(48)));
        return f;
    }

    void openFind() {
        if (cur == null) return;
        findBar.setVisibility(View.VISIBLE);
        findIn.setText("");
        findIn.requestFocus();
        InputMethodManager im = getSystemService(InputMethodManager.class);
        if (im != null) findIn.post(() -> im.showSoftInput(findIn, 0));
    }

    private void closeFind() {
        if (findBar.getVisibility() != View.VISIBLE) return;
        findBar.setVisibility(View.GONE);
        if (cur != null) cur.wv.clearMatches();
        InputMethodManager im = getSystemService(InputMethodManager.class);
        if (im != null) im.hideSoftInputFromWindow(findIn.getWindowToken(), 0);
        findIn.clearFocus();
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
        closeFind();
        if (cur != null && cur != t) cur.wv.onPause();
        cur = t;
        prog.setVisibility(t.loading ? View.VISIBLE : View.INVISIBLE);
        holder.removeAllViews();
        holder.addView(t.wv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        t.wv.onResume();
        if (t.pending != null) {
            String u = t.pending;
            t.pending = null;
            go(u);
        }
        paintAddr();
        saveTabs();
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
        saveTabs();
    }

    Dialog tabsDialog() {
        LinearLayout col = WebUi.body(this);
        col.addView(Ui.title(this, S(R.string.web_tabs) + " · " + tabs.size(), 18));
        final Dialog d = WebUi.sheet(this, col);
        for (final Tab t : tabs) {
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(px(12), px(8), px(4), px(8));
            r.setMinimumHeight(px(64));
            r.setBackground(Ui.pressable(this, Ui.outlined(this, Ui.CARD2, t == cur ? accent() : Ui.LINE, 16)));
            String host = WebPolicy.hostOf(t.pending != null ? t.pending : t.url);
            r.addView(WebUi.badge(this, host), new LinearLayout.LayoutParams(px(40), px(40)));
            LinearLayout c = Ui.col(this);
            c.setPadding(px(12), 0, px(8), 0);
            TextView n = WebUi.oneLine(Ui.text(this, 15, Ui.TEXT));
            n.setText(!t.title.isEmpty() ? t.title : host != null ? host : t.url);
            c.addView(n);
            if (host != null) {
                TextView h = WebUi.oneLine(Ui.text(this, 12, Ui.DIM));
                h.setText(host);
                c.addView(h);
            }
            r.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            r.addView(icon(R.drawable.ic_web_close, S(R.string.web_tab_close), v -> { d.dismiss(); closeTab(t); if (!tabs.isEmpty()) tabsDialog(); }),
                    new LinearLayout.LayoutParams(px(48), px(48)));
            r.setOnClickListener(v -> { d.dismiss(); switchTo(t); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, px(10), 0, 0);
            col.addView(r, lp);
        }
        LinearLayout b = buttons(col);
        if (tabs.size() > 1) addBtn(b, Ui.secondary(this, S(R.string.web_tabs_others)), v -> {
            d.dismiss();
            for (Tab t : new ArrayList<>(tabs)) if (t != cur) closeTab(t);
        });
        addBtn(b, Ui.primary(this, S(R.string.web_tab_new)), v -> { d.dismiss(); newTab(isPrivate() ? START : home()); });
        return up(d);
    }

    /** hàng nút ở cuối bảng */
    private LinearLayout buttons(LinearLayout col) {
        LinearLayout b = new LinearLayout(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, px(16), 0, 0);
        col.addView(b, lp);
        return b;
    }
    private void addBtn(LinearLayout row, Button b, View.OnClickListener l) {
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(48), 1);
        if (row.getChildCount() > 0) lp.setMargins(px(10), 0, 0, 0);
        row.addView(b, lp);
    }

    // =================== WebView ===================
    private WebView makeWebView(final Tab t) {
        WebView wv = new WebView(this);
        if (Build.VERSION.SDK_INT >= 26) wv.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(prefs.getBoolean("js", true));   // trang hiện đại cần JS; tắt được, chung hoặc từng trang
        s.setTextZoom(zoom());
        if (t.desktop) s.setUserAgentString(WebShield.desktopUa(WebSettings.getDefaultUserAgent(this)));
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
        wv.setDownloadListener((url, ua, cd, mime, len) -> { notAPage(t); askDownload(url, ua, cd, mime, len); });
        wv.setOnLongClickListener(v -> longPress(t));
        t.shield = prefs.getBoolean("shield", true);
        wv.setFindListener((i, n, done) -> { if (t == cur) findN.setText(n == 0 ? "0" : (i + 1) + "/" + n); });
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
        saveTabs();
    }

    /** liên kết vừa bấm hoá ra là tệp tải: WebView cũ đã báo "bắt đầu trang" với địa chỉ của tệp -> trả thẻ về trang đang hiện */
    private void notAPage(Tab t) {
        t.loading = false;
        if (t == cur) prog.setVisibility(View.INVISIBLE);
        if (t.shown == null) loadStart(t);
        else { t.url = t.shown; t.pageHost = WebPolicy.hostOf(t.shown); if (t == cur) paintAddr(); }
        saveTabs();
    }

    private int zoom() { return Math.max(70, Math.min(200, prefs.getInt("zoom", 100))); }

    /** địa chỉ bắt chước trang quen thuộc: dừng lại và hỏi, trước khi tải bất cứ thứ gì */
    Dialog fakeWarning(final Tab t, final String url, final String host, final String real) {
        if (asking != null && asking.isShowing()) asking.dismiss();   // cảnh báo này quan trọng hơn hộp đang hỏi
        LinearLayout col = WebUi.body(this);
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(WebUi.icon(this, R.drawable.ic_web_warn, Ui.WARN), new LinearLayout.LayoutParams(px(28), px(28)));
        TextView ti = Ui.title(this, S(R.string.web_fake_title), 18);
        ti.setPadding(px(12), 0, 0, 0);
        h.addView(ti);
        col.addView(h);
        TextView a = Ui.text(this, 16, Ui.TEXT);
        a.setTypeface(Typeface.MONOSPACE);
        a.setText(host);
        a.setPadding(px(12), px(10), px(12), px(10));
        a.setBackground(Ui.outlined(this, Ui.CARD2, Ui.WARN, 12));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        al.setMargins(0, px(14), 0, 0);
        col.addView(a, al);
        WebUi.note(this, col, real.isEmpty() ? S(R.string.web_fake_mix) : S(R.string.web_fake_msg, real), Ui.TEXT);
        final Dialog d = WebUi.sheet(this, col);
        LinearLayout b = buttons(col);
        addBtn(b, Ui.secondary(this, S(R.string.web_fake_go)), v -> { d.dismiss(); okHosts.add(host); route(t, url, true); });
        addBtn(b, Ui.primary(this, S(R.string.web_fake_stay)), v -> d.dismiss());
        if (!real.isEmpty()) addBtn(buttons(col), Ui.secondary(this, S(R.string.web_fake_real, real)), v -> { d.dismiss(); route(t, "https://" + real + "/", true); });
        asking = d;
        return up(d);
    }

    /** true = đã xử lý (không cho WebView tự mở) */
    boolean route(Tab t, String u, boolean typed) {
        if (t == null) return true;
        String h = WebPolicy.hostOf(u);
        if (h != null && !okHosts.contains(h)) {
            String real = WebShield.lookalike(h);
            if (real != null) { fakeWarning(t, u, h, real); return true; }
        }
        switch (WebPolicy.classify(u)) {
            case LOAD:
                applySite(t, u);
                if (typed) { t.upgradedFrom = null; t.url = u; t.wv.loadUrl(u); if (t == cur) paintAddr(); return true; }
                return false;
            case UPGRADE:
                t.upgradedFrom = u;
                t.url = WebPolicy.upgrade(u);
                applySite(t, t.url);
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

        @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            String h = host(r);
            if (r.isForMainFrame()) { t.pageHost = h; t.resetBlocked(); return null; }
            if (!t.shield || !WebShield.blocks(t.pageHost, h)) return null;
            t.hit(h);
            blockedOne(t);
            return blockedReply();
        }

        @Override public void onPageStarted(WebView v, String url, Bitmap fav) {
            if (url == null) return;
            if (url.equals("about:blank")) { t.url = t.shown = START; t.title = S(R.string.web_start); t.pageHost = null; if (t == cur) paintAddr(); return; }   // trang chào cục bộ (kể cả khi bấm Lùi)
            t.url = url;
            t.loading = true;
            // biểu mẫu POST không đi qua shouldOverrideUrlLoading: soát tên miền giả lần nữa
            String fh = WebPolicy.hostOf(url), fake = fh == null || okHosts.contains(fh) ? null : WebShield.lookalike(fh);
            if (fake != null) { t.loading = false; v.stopLoading(); fakeWarning(t, url, fh, fake); return; }
            // lùi/tiến, chuyển hướng từ máy chủ không qua route(): đặt lại ở đây; vừa tắt JavaScript thì tải lại cho chắc
            if (applySite(t, url)) { v.reload(); return; }
            if (t.upgradedFrom != null && !String.valueOf(WebPolicy.hostOf(t.upgradedFrom)).equals(WebPolicy.hostOf(url))) t.upgradedFrom = null;
            if (t == cur) { prog.setVisibility(View.VISIBLE); paintAddr(); }
        }

        @Override public void onPageCommitVisible(WebView v, String url) {
            if (url == null || url.equals("about:blank")) return;
            t.shown = url;
            saveTabs();
        }

        @Override public void onPageFinished(WebView v, String url) {
            t.loading = false;
            if (url != null && !url.equals("about:blank")) t.url = url;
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
        @Override public void onReceivedTitle(WebView v, String title) { if (!START.equals(t.url)) { t.title = title != null ? title : ""; saveTabs(); } }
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

    Dialog askExternal(final Tab t, String url) {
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
        Tip.makeText(this, S(R.string.web_copied), Tip.LENGTH_SHORT).show();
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

    Dialog askDownload(final String url, final String ua, String cd, final String mime, long len) {
        WebPolicy.Kind k = WebPolicy.classify(url);
        if (k == WebPolicy.Kind.UPGRADE) { toast(S(R.string.web_dl_http)); return null; }
        if (k != WebPolicy.Kind.LOAD || !url.startsWith("https://")) { toast(S(R.string.web_dl_unsupported)); return null; }
        String guess = WebPolicy.safeFileName(URLUtil.guessFileName(url, cd, mime));
        LinearLayout col = WebUi.body(this);
        col.addView(Ui.title(this, S(R.string.web_dl_title), 18));
        TextView info = Ui.text(this, 13, Ui.DIM);
        info.setPadding(0, px(8), 0, 0);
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
        if (risky(guess)) WebUi.note(this, col, S(prefs.getBoolean("autoscan", true) ? R.string.web_dl_auto : R.string.web_dl_risky), Ui.WARN);
        // cookie đăng nhập: trình tải của Android gửi lại nó cho mọi máy chủ được chuyển hướng tới, nên chỉ gửi khi người dùng cần
        final android.widget.CheckBox ck = new android.widget.CheckBox(this);
        ck.setText(S(R.string.web_dl_cookie));
        ck.setTextColor(Ui.DIM);
        ck.setMinHeight(px(48));
        if (CookieManager.getInstance().getCookie(url) != null) col.addView(ck);
        final Dialog d = WebUi.sheet(this, col);
        LinearLayout b = buttons(col);
        addBtn(b, Ui.secondary(this, S(R.string.btn_cancel)), v -> d.dismiss());
        addBtn(b, Ui.primary(this, S(R.string.web_dl_start)), v -> {
            d.dismiss();
            startDownload(url, ua, mime, WebPolicy.safeFileName(name.getText().toString()), ck.isChecked());
        });
        return up(d);
    }

    /** tệp cài đặt / mã chạy được: đáng quét trước khi dùng */
    static boolean risky(String name) {
        return name != null && name.toLowerCase(Locale.ROOT).matches(".*\\.(apk|apks|xapk|zip|sh|so|dex|jar|kpm)");
    }

    private static final String WRITE = "android.permission.WRITE_EXTERNAL_STORAGE";
    private Runnable afterPerm;

    @Override
    public void onRequestPermissionsResult(int req, String[] p, int[] g) {
        super.onRequestPermissionsResult(req, p, g);
        Runnable r = afterPerm;
        if (req != REQ_WRITE) return;
        afterPerm = null;
        if (r != null && g.length > 0 && g[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) r.run();
        else toast(S(R.string.web_dl_perm));
    }

    private void startDownload(String url, String ua, String mime, String name, boolean cookie) {
        // Android 8-9: trình tải của hệ thống đòi app có quyền ghi bộ nhớ (từ Android 10 thì không cần)
        if (Build.VERSION.SDK_INT <= 28 && checkSelfPermission(WRITE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            afterPerm = () -> startDownload(url, ua, mime, name, cookie);
            requestPermissions(new String[]{WRITE}, REQ_WRITE);
            return;
        }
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
        String ids = sp.getString("dl", "");
        StringBuilder b = new StringBuilder().append(id);
        String[] old = ids.split(",");
        for (int i = 0; i < old.length && i < 29; i++) if (old[i].matches("[0-9]{1,19}")) b.append(',').append(old[i]);
        sp.edit().putString("dl", b.toString()).apply();
        watching.add(id);
        ui.removeCallbacks(watch);
        ui.postDelayed(watch, 1000);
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
        String ids = sp.getString("dl", "");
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

    // =================== tự quét tệp vừa tải (ScanService ở tiến trình chính) ===================
    static final class Scan { int st = ScanService.WAIT, pct = -1, level = -1; String why = ""; boolean live() { return st == ScanService.WAIT || st == ScanService.RUN; } }
    final java.util.HashMap<Long, Scan> scans = new java.util.HashMap<>();
    private final java.util.HashSet<Long> watching = new java.util.HashSet<>();
    private final ArrayList<Dl> toScan = new ArrayList<>();
    private android.os.Messenger scanner;
    private boolean bound;
    private Dialog dlSheet;
    private final android.os.Messenger back2 = new android.os.Messenger(new Handler(Looper.getMainLooper(), m -> {
        if (m.what == ScanService.STATE && !destroyed) onScan(m.getData());
        return true;
    }));
    private final android.content.ServiceConnection conn = new android.content.ServiceConnection() {
        @Override public void onServiceConnected(android.content.ComponentName n, android.os.IBinder b) {
            scanner = new android.os.Messenger(b);
            for (Dl d : new ArrayList<>(toScan)) sendScan(d);
            toScan.clear();
        }
        @Override public void onServiceDisconnected(android.content.ComponentName n) {
            scanner = null;   // tiến trình chính bị dừng: việc đang quét coi như chưa xong, không báo "sạch"
            for (Scan x : scans.values()) if (x.live()) x.st = ScanService.ERROR;
        }
    };

    /** theo dõi các tệp tải trong lần mở này: xong tệp nào thì quét tệp đó. Không còn tệp nào thì tự dừng. */
    private final Runnable watch = new Runnable() {
        @Override public void run() {
            if (destroyed || watching.isEmpty()) return;
            java.util.HashSet<Long> left = new java.util.HashSet<>();
            for (Dl d : queryDownloads()) {
                if (!watching.contains(d.id)) continue;
                if (d.status == DownloadManager.STATUS_SUCCESSFUL) {
                    if (prefs.getBoolean("autoscan", true) && risky(d.path)) scan(d);
                } else if (d.status != DownloadManager.STATUS_FAILED) left.add(d.id);
            }
            watching.clear();
            watching.addAll(left);
            if (!left.isEmpty()) ui.postDelayed(this, 1000);
        }
    };

    void scan(Dl d) {
        Scan o = scans.get(d.id);
        if (o != null && o.live()) return;
        scans.put(d.id, new Scan());
        if (scanner != null) { sendScan(d); return; }
        toScan.add(d);
        if (!bound) {
            bound = bindService(new Intent(this, ScanService.class), conn, BIND_AUTO_CREATE);
            if (!bound) { scans.get(d.id).st = ScanService.ERROR; toScan.remove(d); }
        }
    }

    private void sendScan(Dl d) {
        android.os.Message m = android.os.Message.obtain(null, ScanService.SCAN);
        android.os.Bundle b = new android.os.Bundle();
        b.putLong("id", d.id);
        b.putString("path", d.path);
        m.setData(b);
        m.replyTo = back2;
        try { scanner.send(m); } catch (android.os.RemoteException e) { Scan x = scans.get(d.id); if (x != null) x.st = ScanService.ERROR; }
    }

    private void onScan(android.os.Bundle b) {
        Scan x = scans.get(b.getLong("id"));
        if (x == null) return;
        x.st = b.getInt("st");
        x.pct = b.getInt("pct");
        x.level = b.getInt("level");
        x.why = String.valueOf(b.getString("why", ""));
        if (x.live() || dlSheet != null && dlSheet.isShowing()) return;
        if (x.st == ScanService.DONE && x.level == 0) toast(S(R.string.web_sc_clean));
        else if (hasWindowFocus() || x.level == 2) downloads();   // có vấn đề, hoặc chưa quét được: mở bảng để người dùng quyết
    }

    Dialog downloads() { return downloadsDialog(null); }

    /** bảng tải về: tiến độ cập nhật mỗi giây khi đang mở; kết quả quét nằm ngay dưới tên tệp */
    Dialog downloadsDialog(List<Dl> fixed) {
        if (dlSheet != null && dlSheet.isShowing()) dlSheet.dismiss();
        LinearLayout out = WebUi.body(this);
        out.addView(Ui.title(this, S(R.string.web_downloads), 18));
        final LinearLayout col = Ui.col(this);
        out.addView(col);
        final Dialog d = WebUi.sheet(this, out);
        LinearLayout b = buttons(out);
        addBtn(b, Ui.secondary(this, S(R.string.web_dl_folder)), v -> { d.dismiss(); openInFiles(dlDir().getPath()); });
        addBtn(b, Ui.secondary(this, S(R.string.btn_close)), v -> d.dismiss());
        final Runnable[] tick = new Runnable[1];
        final String[] sig = {null};
        tick[0] = () -> {
            if (destroyed || !d.isShowing() && fixed == null) return;
            List<Dl> l = fixed != null ? fixed : queryDownloads();
            StringBuilder k = new StringBuilder("n");
            for (Dl x : l) { Scan c = scans.get(x.id); k.append(x.id).append(',').append(x.status).append(',').append(x.done).append(c == null ? "" : ";" + c.st + ";" + c.pct + ";" + c.level).append('|'); }
            if (!k.toString().equals(sig[0])) { sig[0] = k.toString(); fillDownloads(col, l, d); }   // không đổi thì không vẽ lại (đang bấm dở)
            if (fixed == null) ui.postDelayed(tick[0], 1000);
        };
        dlSheet = d;
        up(d);
        tick[0].run();
        return d;
    }

    private void fillDownloads(LinearLayout col, List<Dl> l, final Dialog sheet) {
        col.removeAllViews();
        if (l.isEmpty()) { WebUi.note(this, col, S(R.string.web_dl_none), Ui.DIM); return; }
        for (final Dl x : l) {
            LinearLayout card = Ui.col(this);
            card.setPadding(px(14), px(12), px(14), px(12));
            boolean ok = x.status == DownloadManager.STATUS_SUCCESSFUL, bad = x.status == DownloadManager.STATUS_FAILED;
            final Scan sc = scans.get(x.id);
            boolean danger = sc != null && sc.st == ScanService.DONE && sc.level == 2;
            card.setBackground(Ui.outlined(this, Ui.CARD2, danger ? Ui.RED : Ui.LINE, 16));
            TextView n = Ui.text(this, 15, Ui.TEXT);
            n.setText(x.name);
            card.addView(n);
            TextView st = Ui.text(this, 12, Ui.DIM);
            String size = (x.done > 0 ? Fs.human(x.done) : "0") + (x.total > 0 ? " / " + Fs.human(x.total) : "");
            st.setText(ok ? S(R.string.web_dl_ok, Fs.human(Math.max(x.done, 0))) : bad ? S(R.string.web_dl_failed) : S(R.string.web_dl_running, size));
            if (bad) st.setTextColor(Ui.RED);
            card.addView(st);
            if (!ok && !bad) bar(card, x.total > 0 ? (int) (x.done * 100 / x.total) : -1);
            final String p = ok ? WebPolicy.downloadPath(x.path) : null;
            if (p != null) {
                boolean live = sc != null && sc.live(), closed = sc != null && sc.st == ScanService.CLOSED;
                if (sc != null) {
                    LinearLayout r = new LinearLayout(this);
                    r.setGravity(Gravity.CENTER_VERTICAL);
                    r.setPadding(0, px(8), 0, 0);
                    int c = live ? Ui.DIM : danger ? Ui.RED : sc.st == ScanService.DONE && sc.level == 0 ? Ui.OK : Ui.WARN;
                    r.addView(WebUi.icon(this, danger || c == Ui.WARN ? R.drawable.ic_web_warn : R.drawable.ic_web_shield, c), new LinearLayout.LayoutParams(px(18), px(18)));
                    TextView t = Ui.text(this, 13, c);
                    t.setPadding(px(8), 0, 0, 0);
                    t.setText(sc.st == ScanService.WAIT ? S(R.string.web_sc_wait) : live ? S(R.string.web_sc_run) + (sc.pct >= 0 ? " " + sc.pct + "%" : "…")
                            : closed ? S(R.string.web_sc_closed) : sc.st == ScanService.ERROR ? S(R.string.web_sc_error)
                            : S(danger ? R.string.web_sc_danger : sc.level == 1 ? R.string.web_sc_review : R.string.web_sc_clean) + (sc.level > 0 && !sc.why.isEmpty() ? "\n" + sc.why : ""));
                    r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                    card.addView(r);
                    if (live) bar(card, sc.pct);
                }
                final boolean zip = p.toLowerCase(Locale.ROOT).endsWith(".zip"), sh = p.toLowerCase(Locale.ROOT).endsWith(".sh");
                LinearLayout r = new LinearLayout(this);
                r.setPadding(0, px(10), 0, 0);
                addAct(r, S(R.string.web_dl_open_files), v -> { sheet.dismiss(); openInFiles(p); });
                if (!live) {
                    if (closed) addAct(r, S(R.string.web_sc_open), v -> { sheet.dismiss(); WebBridge.send(this, zip || sh ? "scan" : "av", p); });
                    else if (danger) addAct(r, S(R.string.web_dl_delete), v -> { getSystemService(DownloadManager.class).remove(x.id); scans.remove(x.id); });
                    else addAct(r, S(sc == null ? R.string.web_sc_now : R.string.web_sc_again), v -> scan(x));
                    if (zip && !danger) addAct(r, S(R.string.web_dl_install), v -> { sheet.dismiss(); WebBridge.send(this, "install", p); });
                }
                card.addView(r);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, px(10), 0, 0);
            col.addView(card, lp);
        }
    }

    private void bar(LinearLayout card, int pct) {
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setIndeterminate(pct < 0);
        if (pct >= 0) pb.setProgress(pct);
        pb.setProgressTintList(android.content.res.ColorStateList.valueOf(accent()));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(6));
        lp.setMargins(0, px(8), 0, 0);
        card.addView(pb, lp);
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
    Dialog menu() { return menu(false); }

    Dialog menu(final boolean more) {
        LinearLayout col = WebUi.body(this);
        final Dialog d = WebUi.sheet(this, col);
        final boolean page = cur != null && cur.url.startsWith("https://");
        LinearLayout r1 = new LinearLayout(this);
        r1.setPadding(0, px(8), 0, 0);
        WebUi.tile(this, r1, R.drawable.ic_web_add, S(R.string.web_tab_new), v -> { d.dismiss(); newTab(isPrivate() ? START : home()); });
        WebUi.tile(this, r1, R.drawable.ic_web_bookmark, S(R.string.web_bookmarks), v -> { d.dismiss(); bookmarks(); });
        WebUi.tile(this, r1, R.drawable.ic_web_star, S(R.string.web_bm_add), v -> { d.dismiss(); addBookmark(); });
        WebUi.tile(this, r1, R.drawable.ic_web_find, S(R.string.web_find_t), v -> { d.dismiss(); openFind(); });
        col.addView(r1);

        LinearLayout g = WebUi.group(this, col);
        WebUi.toggle(this, g, R.drawable.ic_web_shield, Ui.OK, S(R.string.web_shield), S(R.string.web_shield_d), prefs.getBoolean("shield", true), null,
                (b, on) -> { prefs.edit().putBoolean("shield", on).apply(); reapply(); });
        WebUi.toggle(this, g, R.drawable.ic_web_private, WebUi.PRIVATE, S(R.string.web_private), S(isPrivate() ? R.string.web_private_on : R.string.web_private_d), isPrivate(),
                Build.VERSION.SDK_INT < 28 ? S(R.string.web_private_old) : null, (b, on) -> { d.dismiss(); privateMode(on); });
        WebUi.toggle(this, g, R.drawable.ic_nav_scan, Ui.OK, S(R.string.web_autoscan), S(R.string.web_autoscan_d), prefs.getBoolean("autoscan", true), null,
                (b, on) -> prefs.edit().putBoolean("autoscan", on).apply());

        g = WebUi.group(this, col);
        LinearLayout z = new LinearLayout(this);
        z.setGravity(Gravity.CENTER_VERTICAL);
        final TextView zt = Ui.text(this, 14, Ui.TEXT);
        zt.setGravity(Gravity.CENTER);
        zt.setMinWidth(px(48));
        zt.setText(zoom() + "%");
        for (final int step : new int[]{-10, 10}) {
            Button b = Ui.chip(this, step < 0 ? "A−" : "A+");
            b.setMinHeight(px(44));
            b.setMinimumHeight(px(44));
            b.setMinWidth(px(48));
            b.setMinimumWidth(px(48));
            b.setOnClickListener(v -> {
                prefs.edit().putInt("zoom", Math.max(70, Math.min(200, zoom() + step))).apply();
                zt.setText(zoom() + "%");
                for (Tab t : tabs) t.wv.getSettings().setTextZoom(zoom());
            });
            if (step > 0) z.addView(zt);
            z.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(44)));
        }
        WebUi.row(this, g, R.drawable.ic_web_text, Ui.DIM, S(R.string.web_zoom), null, z, null);
        if (page) WebUi.toggle(this, g, R.drawable.ic_web_desktop, Ui.RED, S(R.string.web_desktop), null, cur.desktop, null, (b, on) -> {
            cur.desktop = on;
            cur.wv.getSettings().setUserAgentString(on ? WebShield.desktopUa(WebSettings.getDefaultUserAgent(this)) : null);
            cur.wv.reload();
        });
        WebUi.row(this, g, R.drawable.ic_nav_term, Ui.DIM, S(R.string.web_clip_to_term), null, null, v -> { d.dismiss(); pasteClipToTerm(); });
        if (page) WebUi.row(this, g, R.drawable.ic_web_open, Ui.DIM, S(R.string.web_open_external), null, null, v -> { d.dismiss(); openExternalBrowser(cur.url); });

        if (!more) {
            g = WebUi.group(this, col);
            WebUi.row(this, g, R.drawable.ic_settings, Ui.DIM, S(R.string.web_more), S(R.string.web_more_d), WebUi.icon(this, R.drawable.ic_web_down, Ui.DIM), v -> { d.dismiss(); menu(true); });
            return up(d);
        }
        g = WebUi.group(this, col);
        WebUi.row(this, g, R.drawable.ic_nav_home, Ui.DIM, S(R.string.web_home), WebPolicy.ENGINES[engine()][0], null, v -> { d.dismiss(); pickEngine(); });
        WebUi.toggle(this, g, R.drawable.ic_web_code, Ui.RED, S(R.string.web_js_all), S(R.string.web_js_all_d), prefs.getBoolean("js", true), null,
                (b, on) -> { prefs.edit().putBoolean("js", on).apply(); reapply(); });
        WebUi.toggle(this, g, R.drawable.ic_web_cookie, Ui.RED, S(R.string.web_tpc_all), S(R.string.web_tpc_all_d), prefs.getBoolean("tpc", false), null,
                (b, on) -> { prefs.edit().putBoolean("tpc", on).apply(); reapply(); });
        WebUi.row(this, g, R.drawable.ic_web_trash, Ui.DIM, S(R.string.web_clear), null, null, v -> { d.dismiss(); clearData(); });
        WebUi.row(this, g, R.drawable.ic_web_info, Ui.DIM, S(R.string.web_guide), null, null, v -> { d.dismiss(); newTab(START); });
        WebUi.row(this, g, R.drawable.ic_web_info, Ui.DIM, S(R.string.web_about), null, null, v -> { d.dismiss(); about(); });
        WebUi.row(this, g, R.drawable.ic_web_close, Ui.DIM, S(R.string.web_quit), isPrivate() ? S(R.string.web_quit_priv) : null, null, v -> { d.dismiss(); finish(); });
        return up(d);
    }

    private void pickEngine() {
        String[] names = new String[WebPolicy.ENGINES.length];
        for (int i = 0; i < names.length; i++) names[i] = WebPolicy.ENGINES[i][0];
        show(dlg().setTitle(S(R.string.web_home)).setSingleChoiceItems(names, engine(), (dd, i) -> {
            prefs.edit().putInt("engine", i).apply();
            WebPolicy.search = WebPolicy.ENGINES[i][2];
            dd.dismiss();
            toast(S(R.string.web_home) + ": " + names[i]);
        }).create());
    }

    /** công tắc: bật = mở cửa sổ riêng tư (cửa sổ thường nằm chờ phía sau); tắt = đóng, xoá sạch rồi về cửa sổ thường */
    private void privateMode(boolean on) {
        WebBridge.setPrivate(this, on);
        WebBridge.openUrl(this, null);
        if (!on && isPrivate()) finish();
    }

    // =================== bảng "Trang này" ===================
    Dialog sitePanel() {
        if (cur == null || !cur.url.startsWith("https://")) return null;
        final Tab t = cur;
        final String u = t.url, host = WebPolicy.hostOf(u);
        LinearLayout col = WebUi.body(this);
        final Dialog d = WebUi.sheet(this, col);
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(WebUi.badge(this, host), new LinearLayout.LayoutParams(px(44), px(44)));
        LinearLayout c = Ui.col(this);
        c.setPadding(px(12), 0, 0, 0);
        c.addView(Ui.title(this, String.valueOf(host), 17));
        android.net.http.SslCertificate ct = t.wv.getCertificate();
        String by = ct != null && ct.getIssuedBy() != null ? ct.getIssuedBy().getOName() : null;
        TextView s1 = Ui.text(this, 13, Ui.OK);
        s1.setText(by != null && !by.isEmpty() ? S(R.string.web_site_enc_by, by) : S(R.string.web_site_enc));
        c.addView(s1);
        h.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        col.addView(h);
        // mã hoá không có nghĩa là trang tử tế: nói rõ để người mới không hiểu nhầm ổ khoá
        WebUi.note(this, col, S(R.string.web_site_note), Ui.DIM);

        LinearLayout g = WebUi.group(this, col);
        int n = t.count();
        List<String> names = t.names();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < names.size() && i < 4; i++) b.append(i > 0 ? ", " : "").append(names.get(i));
        if (names.size() > 4) b.append(" +").append(names.size() - 4);
        boolean ab = prefs.getBoolean("shield", true), js = prefs.getBoolean("js", true), tpc = prefs.getBoolean("tpc", false);
        WebUi.toggle(this, g, R.drawable.ic_web_shield, Ui.OK, S(R.string.web_shield), n > 0 ? S(R.string.web_site_blocked, n, b.toString()) : S(R.string.web_site_blocked0), shieldFor(u), null,
                (x, on) -> { setSite("ab", u, on, ab); reapply(); });
        WebUi.toggle(this, g, R.drawable.ic_web_code, Ui.RED, "JavaScript", S(R.string.web_site_js), jsFor(u), null, (x, on) -> { setSite("js", u, on, js); reapply(); });
        WebUi.toggle(this, g, R.drawable.ic_web_cookie, Ui.RED, S(R.string.web_tpc_all), S(R.string.web_site_tpc), tpcFor(u), null, (x, on) -> { setSite("tpc", u, on, tpc); reapply(); });
        g = WebUi.group(this, col);
        WebUi.row(this, g, R.drawable.ic_web_trash, Ui.DIM, S(R.string.web_site_clear), S(R.string.web_site_clear_d), null, v -> { d.dismiss(); clearSite(t); });
        return up(d);
    }

    /** xoá cookie và dữ liệu của riêng trang đang mở (= đăng xuất khỏi trang) */
    private void clearSite(Tab t) {
        String host = WebPolicy.hostOf(t.url), ck = CookieManager.getInstance().getCookie(t.url);
        if (host == null) return;
        String site = WebShield.site(host);
        if (ck != null) for (String c : ck.split(";")) {
            String name = c.trim().split("=", 2)[0];
            if (name.isEmpty()) continue;
            String z = name + "=; Max-Age=0; Path=/; Secure";
            CookieManager.getInstance().setCookie(t.url, z);
            for (String dm = host; dm.endsWith(site); ) {
                CookieManager.getInstance().setCookie(t.url, z + "; Domain=" + dm);
                int i = dm.indexOf('.');
                if (i < 0 || dm.equals(site)) break;
                dm = dm.substring(i + 1);
            }
        }
        CookieManager.getInstance().flush();
        WebStorage.getInstance().deleteOrigin("https://" + host);
        t.wv.reload();
        toast(S(R.string.web_site_cleared));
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
                    android.content.SharedPreferences.Editor e = sp.edit().remove("dl");
                    for (String k : sp.getAll().keySet()) if (k.matches("(js|tpc|ab):.*")) e.remove(k);   // tên các trang đã vào
                    e.apply();
                    if (!isPrivate()) { forgetTabs(); saveTabs(); }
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
        if (findBar.getVisibility() == View.VISIBLE) { closeFind(); return; }
        if (cur != null && cur.wv.canGoBack()) { cur.wv.goBack(); return; }
        if (tabs.size() > 1) { closeTab(cur); return; }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (cur != null) cur.wv.onPause();
        CookieManager.getInstance().flush();
        if (newBlocked > 0 && !isPrivate()) { prefs.edit().putLong("blk", prefs.getLong("blk", 0) + newBlocked).apply(); newBlocked = 0; }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (prefs != null) loadPrefs();
        if (cur != null) cur.wv.onResume();
    }

    @Override
    protected void onDestroy() {
        if (keepTabs && isFinishing()) forgetTabs();   // người dùng tự đóng
        destroyed = true;
        ui.removeCallbacksAndMessages(null);
        for (Tab t : tabs) { holder.removeView(t.wv); t.wv.destroy(); }
        tabs.clear();
        if (bound) { try { unbindService(conn); } catch (RuntimeException ignored) { } bound = false; }
        super.onDestroy();
        if (counted) { privLive--; if (isFinishing()) endPrivate(getApplicationContext()); }
    }

    /** đóng cửa sổ riêng tư: xoá qua WebView, rồi xoá cả thư mục dữ liệu và kết thúc tiến trình */
    private static void endPrivate(final Context c) {
        if (allowAnyProcessForTest) { WebBridge.wipePrivate(c); return; }
        CookieManager.getInstance().removeAllCookies(null);
        WebStorage.getInstance().deleteAllData();
        c.getSharedPreferences(WebBridge.PRIV_PREFS, 0).edit().clear().commit();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (privLive > 0) return;   // vừa mở lại ngay: để cửa sổ mới dùng tiếp, dọn thư mục ở lần đóng sau
            WebBridge.wipePrivate(c);
            android.os.Process.killProcess(android.os.Process.myPid());
        }, 400);
    }
}
