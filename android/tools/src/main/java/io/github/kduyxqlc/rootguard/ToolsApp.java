package io.github.kduyxqlc.rootguard;

import android.app.Application;
import android.content.Context;

/** Root Guard Tools: terminal, tệp, log, theo dõi máy. Không giữ PIN hay bí mật nào (những thứ đó chỉ ở app Root Guard). */
public class ToolsApp extends Application {
    @Override protected void attachBaseContext(Context base) { super.attachBaseContext(Lang.wrap(base)); }
    @Override public void onCreate() {
        super.onCreate();
        CrashLog.install(this);
        if (android.os.Build.VERSION.SDK_INT >= 28) try { android.webkit.WebView.disableWebView(); } catch (Throwable ignored) { }
        Ui.SECURE = false;   // người dùng cần chụp màn hình terminal, log để gửi
        Ui.apply(ThemeSpec.TOOLS);
        Tools.fmTarget = getPackageName() + "/" + ToolsActivity.class.getName();
        Sessions.I.init(Lang.wrap(this));
    }
}
