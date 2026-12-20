package io.github.kduyxqlc.rootguard;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Biểu tượng app nạp ở nền (một luồng, nhớ tối đa MAX), để cuộn danh sách dài không giật trên máy yếu. */
final class AppIcons {
    static final int MAX = 160;
    private final Context c;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final HashSet<String> loading = new HashSet<>();
    private final LinkedHashMap<String, Drawable> cache = new LinkedHashMap<String, Drawable>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Drawable> e) { return size() > MAX; }
    };
    private boolean stopped;

    AppIcons(Context c) { this.c = c; }

    /** đặt biểu tượng (có sẵn thì ngay, chưa có thì ảnh mặc định rồi thay khi nạp xong) */
    void bind(ImageView v, String pkg, ApplicationInfo ai) {
        v.setTag(pkg);
        Drawable d = cache.get(pkg);
        if (d != null) { v.setImageDrawable(d); return; }
        v.setImageResource(android.R.drawable.sym_def_app_icon);
        if (ai == null || stopped || loading.contains(pkg)) return;
        loading.add(pkg);
        io.execute(() -> {
            Drawable x;
            try { x = ai.loadIcon(c.getPackageManager()); } catch (Exception e) { x = null; }
            final Drawable got = x;
            ui.post(() -> {
                loading.remove(pkg);
                if (stopped || got == null) return;
                cache.put(pkg, got);
                if (pkg.equals(v.getTag())) v.setImageDrawable(got);
            });
        });
    }

    void stop() { stopped = true; io.shutdownNow(); }
}
