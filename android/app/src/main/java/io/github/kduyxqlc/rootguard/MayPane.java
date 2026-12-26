package io.github.kduyxqlc.rootguard;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Trang Thông tin máy: chip, GPU, RAM, bộ nhớ, màn hình, pin, camera, cảm biến, bootloader. Chỉ đọc; không lấy IMEI, số máy, địa chỉ MAC. */
final class MayPane extends LinearLayout {
    /** phần cần root: tệp của nhân mà app thường không đọc được */
    static final String SCRIPT = "p() { for f_ in $2; do [ -r \"$f_\" ] || continue; v=; read -r v < \"$f_\"; [ -n \"$v\" ] && { echo \"$1=$v\"; return; }; done; }\n"
            + "p soc /sys/devices/soc0/machine; p gpu /sys/class/kgsl/kgsl-3d0/gpu_model; p gpumax '/sys/class/kgsl/kgsl-3d0/max_gpuclk /sys/class/kgsl/kgsl-3d0/devfreq/max_freq'; p gpucur /sys/class/kgsl/kgsl-3d0/gpuclk\n"
            + "p ufsv '/sys/block/sda/device/vendor'; p ufsm '/sys/block/sda/device/model /sys/block/mmcblk0/device/name'\n"
            + "p mon '/sys/devices/platform/soc/*ufshc/health_descriptor/life_time_estimation_a /sys/devices/platform/*/health_descriptor/life_time_estimation_a /sys/devices/platform/*/*/health_descriptor/life_time_estimation_a /sys/block/mmcblk0/device/life_time'\n"
            + "B=/sys/class/power_supply; p day \"$B/battery/charge_full $B/bms/charge_full\"; p tk \"$B/battery/charge_full_design $B/bms/charge_full_design\"; p vong \"$B/battery/cycle_count $B/bms/cycle_count\"\n"
            + "echo ddr=$(/system/bin/od -An -tx1 -v /proc/device-tree/memory/ddr_device_type 2>/dev/null | /system/bin/tr -d ' \\n')\n"
            + "echo man=$(/system/bin/tr ' ' '\\n' < /proc/cmdline 2>/dev/null | /system/bin/sed -n 's/^msm_drm.dsi_display0=//p' | /system/bin/head -n 1)\n"
            + "echo \"rg=x\"; " + Su.RG + " part state may 2>/dev/null; true";
    private final ToolsActivity a;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final LinearLayout body;
    private final StringBuilder chep = new StringBuilder();
    private boolean on;
    private int gen;
    private TextView xung;
    private long[] max = new long[0];
    private final Runnable tick = this::live;

    MayPane(ToolsActivity a) {
        super(a);
        this.a = a;
        setOrientation(VERTICAL);
        body = Ui.col(a);
        body.setPadding(0, 0, 0, Ui.px(a, 96));
        ScrollView sv = new ScrollView(a);
        sv.addView(body);
        addView(sv, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
    }
    private String S(int id, Object... x) { return x.length == 0 ? a.getString(id) : a.getString(id, x); }

    void start() { on = true; load(); }
    void stop() { on = false; gen++; h.removeCallbacks(tick); }

    /** một phần: tên + các dòng (nhãn, giá trị) */
    private static final class Phan { final String ten; final List<String[]> d = new ArrayList<>(); Phan(String t) { ten = t; } void them(String k, String v) { if (v != null && !v.trim().isEmpty() && !v.trim().equals("unknown")) d.add(new String[]{k, v.trim()}); } }

    private boolean coRoot;   // bảng đang hiện có phần cần root chưa
    private void load() {
        final int g = ++gen;
        h.removeCallbacks(tick);
        if (body.getChildCount() == 0 || !coRoot && Boolean.TRUE.equals(Sessions.I.rootNow)) { body.removeAllViews(); TextView t = Ui.text(a, 14, Ui.DIM); t.setText(S(R.string.m_dang_doc)); t.setPadding(Ui.px(a, 18), Ui.px(a, 18), Ui.px(a, 18), 0); body.addView(t); }
        new Thread(() -> {
            String o = Su.run(Su.CLEAN + " /system/bin/sh -c " + Fs.sq(SCRIPT), 256 * 1024);
            Map<String, String> r = Chip.kv(o);
            Chip.Bang b = o == null ? null : Chip.bang(o);
            List<Phan> l = doc(r);
            h.post(() -> { if (g == gen && on) { coRoot = o != null; ve(l, coRoot, b); } });
        }, "rg-may").start();
    }

    /** mỗi phần đọc riêng: máy lạ làm hỏng một phần thì chỉ thiếu phần đó, không văng app */
    private List<Phan> doc(Map<String, String> r) {
        List<Phan> l = new ArrayList<>();
        for (int k = 0; k < 8; k++) {
            Phan p = new Phan(k == 6 ? "Camera" : S(new int[]{R.string.m_may, R.string.m_chip, R.string.m_gpu, R.string.m_nho, R.string.m_man, R.string.m_pin, 0, R.string.m_cambien}[k]));
            try {
                switch (k) {
                    case 0: may(p); break;
                    case 1: chip(p, r); break;
                    case 2: gpu(p, r); break;
                    case 3: nho(p, r); break;
                    case 4: man(p, r); break;
                    case 5: pin(p, r); break;
                    case 6: camera(p); break;
                    default: cambien(p);
                }
            } catch (RuntimeException | LinkageError ignored) { }
            l.add(p);
        }
        return l;
    }
    private void may(Phan p) {
        p.them(S(R.string.m_doi), Build.MANUFACTURER + " " + Build.MODEL);
        p.them(S(R.string.m_ma), Build.DEVICE + (Build.BOARD.equals(Build.DEVICE) ? "" : " · " + Build.BOARD));
        p.them("Android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        p.them(S(R.string.m_va), Build.VERSION.SECURITY_PATCH);
        p.them("ROM", Build.DISPLAY);
        p.them(S(R.string.m_nhan), System.getProperty("os.version"));
        p.them(S(R.string.m_song), dau(Build.getRadioVersion()));
        long up = android.os.SystemClock.elapsedRealtime() / 60000;
        p.them(S(R.string.m_chay), up / 1440 > 0 ? S(R.string.m_ngay, up / 1440, up % 1440 / 60) : S(R.string.m_gio, up / 60, up % 60));
    }
    private void chip(Phan p, Map<String, String> r) {
        String model = Build.VERSION.SDK_INT >= 31 ? Build.SOC_MODEL : prop("ro.soc.model"), plat = prop("ro.board.platform"), soc = r.get("soc");
        p.them(S(R.string.m_ten), Chip.ten(soc, model, plat, Build.HARDWARE));
        p.them(S(R.string.m_sohieu), noi(soc, model, plat));
        int n = Math.max(1, Math.min(64, soNhan()));
        long[] m = new long[n];
        for (int i = 0; i < n; i++) m[i] = so(tep("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq"));
        max = m;
        p.them(S(R.string.m_sonhan), String.valueOf(n));
        for (Chip.Cum c : Chip.cum(String.valueOf(doc("/proc/cpuinfo", 65536)), m)) p.them(c.n + " ×", (c.ten.isEmpty() ? "?" : c.ten) + (c.max > 0 ? String.format(Locale.ROOT, " · %.2f GHz", c.max / 1e6) : ""));
        p.them(S(R.string.m_xung), XUNG);
        p.them(S(R.string.m_dieu), tep("/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor"));
        p.them("ABI", String.join(", ", Build.SUPPORTED_ABIS));
    }
    private void gpu(Phan p, Map<String, String> r) {
        String[] gl = gl();
        p.them(S(R.string.m_ten), gl[0] != null ? gl[0] : r.get("gpu"));
        p.them("OpenGL ES", gl[1]);
        android.content.pm.FeatureInfo[] fi = a.getPackageManager().getSystemAvailableFeatures();
        if (fi != null) for (android.content.pm.FeatureInfo f : fi)
            if ("android.hardware.vulkan.version".equals(f.name)) p.them("Vulkan", (f.version >> 22) + "." + (f.version >> 12 & 0x3ff) + "." + (f.version & 0xfff));
        long gm = so(r.get("gpumax")), gc = so(r.get("gpucur"));
        if (gm > 0) p.them(S(R.string.m_xungmax), (gm / 1000000) + " MHz" + (gc > 0 ? " · " + S(R.string.m_dang, gc / 1000000) : ""));
    }
    private void nho(Phan p, Map<String, String> r) {
        android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
        a.getSystemService(android.app.ActivityManager.class).getMemoryInfo(mi);
        p.them("RAM", gb(mi.totalMem) + (Chip.ram(r.get("ddr")) == null ? "" : " · " + Chip.ram(r.get("ddr"))) + " · " + S(R.string.m_trong, gb(mi.availMem)));
        android.os.StatFs st = new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
        p.them(S(R.string.m_bonho), gb(st.getTotalBytes()) + " · " + S(R.string.m_trong, gb(st.getAvailableBytes())));
        p.them(S(R.string.m_chipnho), noi(r.get("ufsv"), r.get("ufsm")) + (new File("/sys/block/sda").exists() ? " · UFS" : new File("/sys/block/mmcblk0").exists() ? " · eMMC" : ""));
        p.them(S(R.string.m_mon), Chip.mon(r.get("mon")));
        p.them(S(R.string.m_trang), android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE) / 1024 + " KB");
    }
    private void man(Phan p, Map<String, String> r) {
        android.view.Display d = a.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(android.view.Display.DEFAULT_DISPLAY);
        android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
        if (d != null) {
            d.getRealMetrics(dm);
            p.them(S(R.string.m_phangiai), Math.min(dm.widthPixels, dm.heightPixels) + " × " + Math.max(dm.widthPixels, dm.heightPixels) + " · " + dm.densityDpi + " dpi");
            java.util.TreeSet<Integer> hz = new java.util.TreeSet<>();
            for (android.view.Display.Mode x : d.getSupportedModes()) hz.add(Math.round(x.getRefreshRate()));
            p.them(S(R.string.m_hz), hz.toString().replaceAll("[\\[\\]]", "") + " Hz · " + S(R.string.m_dang, Math.round(d.getRefreshRate())).replace("MHz", "Hz"));
            android.view.Display.HdrCapabilities hc = d.getHdrCapabilities();
            StringBuilder hd = new StringBuilder();
            if (hc != null) for (int t : hc.getSupportedHdrTypes()) hd.append(hd.length() == 0 ? "" : ", ").append(t == 1 ? "Dolby Vision" : t == 2 ? "HDR10" : t == 3 ? "HLG" : t == 4 ? "HDR10+" : "HDR");
            p.them("HDR", hd.toString());
        }
        p.them(S(R.string.m_tam), r.get("man") == null ? null : r.get("man").replaceAll("[^A-Za-z0-9_ .-].*", ""));
    }
    private void pin(Phan p, Map<String, String> r) {
        Intent i = a.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        long day = uah(r.get("day")), tk = uah(r.get("tk"));
        if (tk > 0) p.them(S(R.string.m_thietke), tk + " mAh");
        if (day > 0 && tk > 0 && day <= tk * 5 / 4) p.them(S(R.string.m_conlai), day + " mAh (" + Math.min(100, 100 * day / tk) + "%)");
        p.them(S(R.string.m_vong), so(r.get("vong")) > 0 ? r.get("vong") : null);
        if (i != null) {
            p.them(S(R.string.m_dang2), i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) + "% · " + i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0 + " °C · " + i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) + " mV");
            p.them(S(R.string.m_loaipin), i.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY));
        }
    }
    private void camera(Phan p) {
        try {
            android.hardware.camera2.CameraManager cm = a.getSystemService(android.hardware.camera2.CameraManager.class);
            for (String id : cm.getCameraIdList()) {
                android.hardware.camera2.CameraCharacteristics c = cm.getCameraCharacteristics(id);
                Integer f = c.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING);
                android.util.Size z = c.get(android.hardware.camera2.CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
                float[] fl = c.get(android.hardware.camera2.CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS), ap = c.get(android.hardware.camera2.CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES);
                p.them(S(f != null && f == 0 ? R.string.m_truoc : R.string.m_sau) + " " + id, (z == null ? "" : String.format(Locale.ROOT, "%.0f MP", z.getWidth() * (double) z.getHeight() / 1e6))
                        + (ap != null && ap.length > 0 ? " · f/" + ap[0] : "") + (fl != null && fl.length > 0 ? " · " + fl[0] + " mm" : ""));
            }
        } catch (Exception | LinkageError ignored) { }
    }
    private void cambien(Phan p) {
        android.hardware.SensorManager sm = a.getSystemService(android.hardware.SensorManager.class);
        int[][] can = {{1, R.string.m_giatoc}, {4, R.string.m_conquay}, {2, R.string.m_latban}, {5, R.string.m_anhsang}, {8, R.string.m_tiemcan}, {6, R.string.m_apsuat}, {21, R.string.m_nhiptim}, {19, R.string.m_buoc}};
        for (int[] x : can) { android.hardware.Sensor s = sm.getDefaultSensor(x[0]); if (s != null) p.them(S(x[1]), s.getName().equals(s.getVendor()) ? s.getName() : s.getName() + " · " + s.getVendor()); }
    }
    private static final String XUNG = "\u0001";

    private void ve(List<Phan> l, boolean root, Chip.Bang b) {
        body.removeAllViews();
        chep.setLength(0);
        xung = null;
        // bootloader đứng đầu: quyết định máy này nạp tệp tuỳ biến thì ra sao
        LinearLayout c = Ui.card(a);
        c.addView(Ui.title(a, S(R.string.m_khoa), 16));
        if (b != null && b.ketLuan > 0) {
            chep.append(S(R.string.m_khoa)).append('\n');
            for (String x : b.trang) { TextView t = Ui.text(a, 14, Ui.TEXT); t.setText(x); t.setPadding(0, Ui.px(a, 6), 0, 0); c.addView(t); chep.append("  ").append(x).append('\n'); }
            c.addView(PvPane.ketLuan(a, b), top(12));
            chep.append("  ").append(b.loi).append('\n');
        } else {
            TextView t = Ui.text(a, 14, Ui.DIM);
            t.setText(S(root ? R.string.pv_cu : R.string.m_can_root));
            t.setPadding(0, Ui.px(a, 6), 0, 0);
            c.addView(t);
            if (!root) { Button o = Ui.primary(a, S(R.string.t_open_gate)); o.setOnClickListener(v -> a.unlock()); LayoutParams lp = top(12); lp.height = Ui.px(a, 48); c.addView(o, lp); }
        }
        body.addView(c, Ui.cardLp(a));
        for (Phan p : l) {
            if (p.d.isEmpty()) continue;
            c = Ui.card(a);
            c.addView(Ui.title(a, p.ten, 16));
            chep.append(p.ten).append('\n');
            for (String[] d : p.d) {
                LinearLayout r = new LinearLayout(a);
                r.setPadding(0, Ui.px(a, 8), 0, 0);
                TextView k = Ui.text(a, 14, Ui.DIM), v = Ui.text(a, 14, Ui.TEXT);
                k.setText(d[0]);
                v.setTextIsSelectable(true);
                r.addView(k, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2));
                r.addView(v, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 3));
                if (d[1].equals(XUNG)) { xung = v; v.setTypeface(Ui.MONO, Typeface.NORMAL); v.setText("…"); }
                else { v.setText(d[1]); chep.append("  ").append(d[0]).append(": ").append(d[1]).append('\n'); }
                c.addView(r);
            }
            body.addView(c, Ui.cardLp(a));
        }
        Button cp = Ui.secondary(a, S(R.string.m_chep));
        cp.setOnClickListener(v -> {
            a.getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("may", chep.toString()));
            Tip.makeText(a, S(R.string.term_copied), Tip.LENGTH_SHORT).show();
        });
        LayoutParams lp = Ui.cardLp(a);
        lp.height = Ui.px(a, 48);
        body.addView(cp, lp);
        live();
    }
    private LayoutParams top(int dp) { LayoutParams l = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); l.topMargin = Ui.px(a, dp); return l; }

    /** xung đang chạy: 2 giây một lần, chỉ khi trang đang mở */
    private void live() {
        h.removeCallbacks(tick);
        if (!on || xung == null) return;
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < max.length; i++) {
            long v = so(tep("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq"));
            s.append(i == 0 ? "" : i % 4 == 0 ? "\n" : " ").append(v > 0 ? String.format(Locale.ROOT, "%.1f", v / 1e6) : "–");
        }
        xung.setText(s.append(" GHz"));
        h.postDelayed(tick, 2000);
    }

    // ---------- đọc ----------
    private static String doc(String f, int max) {
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[max];
            int n = 0, k;
            while (n < max && (k = in.read(b, n, max - n)) > 0) n += k;
            return new String(b, 0, n, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) { return null; }
    }
    private static String tep(String f) { String s = doc(f, 256); return s == null ? null : s.trim(); }
    private static long so(String s) { return s != null && s.matches("[0-9]{1,15}") ? Long.parseLong(s) : 0; }
    private static long uah(String s) { long v = so(s); return v > 100000 ? v / 1000 : v; }   // có máy trả µAh, có máy trả mAh
    private static int soNhan() { String s = tep("/sys/devices/system/cpu/possible"); return s != null && s.matches("0-[0-9]{1,2}") ? Integer.parseInt(s.substring(2)) + 1 : Runtime.getRuntime().availableProcessors(); }
    private static String gb(long b) { return String.format(Locale.ROOT, "%.1f GB", b / 1073741824.0); }
    private static String dau(String s) { return s == null ? null : s.split(",")[0]; }
    private static String noi(String... s) {
        java.util.LinkedHashSet<String> l = new java.util.LinkedHashSet<>();
        for (String x : s) if (x != null && !x.trim().isEmpty() && !x.equals("unknown")) l.add(x.trim());
        return String.join(" · ", l);
    }
    private static String prop(String k) {
        try {
            Process p = new ProcessBuilder("/system/bin/getprop", k).redirectErrorStream(true).start();
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()))) { String s = r.readLine(); return s == null ? "" : s.trim(); }
        } catch (Exception e) { return ""; }
    }

    /** tên GPU và bản OpenGL ES: phải có một ngữ cảnh đồ hoạ thì trình điều khiển mới trả lời */
    private static String[] gl() {
        String[] r = new String[2];
        try {
            android.opengl.EGLDisplay d = android.opengl.EGL14.eglGetDisplay(0);
            int[] v = new int[2], n = new int[1];
            if (!android.opengl.EGL14.eglInitialize(d, v, 0, v, 1)) return r;
            android.opengl.EGLConfig[] c = new android.opengl.EGLConfig[1];
            android.opengl.EGL14.eglChooseConfig(d, new int[]{0x3040, 4, 0x3033, 1, 0x3038}, 0, c, 0, 1, n, 0);   // ES2, pbuffer
            if (n[0] < 1) return r;
            android.opengl.EGLContext x = android.opengl.EGL14.eglCreateContext(d, c[0], android.opengl.EGL14.EGL_NO_CONTEXT, new int[]{0x3098, 2, 0x3038}, 0);
            android.opengl.EGLSurface s = android.opengl.EGL14.eglCreatePbufferSurface(d, c[0], new int[]{0x3057, 1, 0x3056, 1, 0x3038}, 0);
            if (android.opengl.EGL14.eglMakeCurrent(d, s, s, x)) {
                r[0] = android.opengl.GLES20.glGetString(0x1F01);
                String g = android.opengl.GLES20.glGetString(0x1F02);
                r[1] = g == null ? null : g.replaceFirst("^OpenGL ES ", "");
            }
            // chỉ gỡ ngữ cảnh của mình, KHÔNG eglTerminate: giao diện của app dùng chung màn hình EGL này
            android.opengl.EGL14.eglMakeCurrent(d, android.opengl.EGL14.EGL_NO_SURFACE, android.opengl.EGL14.EGL_NO_SURFACE, android.opengl.EGL14.EGL_NO_CONTEXT);
            android.opengl.EGL14.eglDestroySurface(d, s);
            android.opengl.EGL14.eglDestroyContext(d, x);
            android.opengl.EGL14.eglReleaseThread();
        } catch (RuntimeException | LinkageError ignored) { }
        return r;
    }
}
