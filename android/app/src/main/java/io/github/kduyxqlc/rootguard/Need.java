package io.github.kduyxqlc.rootguard;

import android.content.Context;
import android.widget.TextView;

/** Dòng "Cần: …" dưới mỗi chức năng: cần gì mới chạy được, và lúc này đã đủ chưa. */
final class Need {
    static final int ROOT = 1, NET = 2, NO_KPM = 4, KPM = 8, MAINT = 16;

    private Need() {}

    /** @param tap chạm vào dòng này mở được cổng luôn (trong hộp thoại thì không)
     *  @param gate "open" | "closed" | "off" (không dùng cổng) | null (app chưa nối được với module) */
    static String text(Context c, int what, String gate, boolean tap) {
        StringBuilder b = new StringBuilder();
        if ((what & ROOT) != 0) b.append(c.getString(R.string.need_root));
        if ((what & KPM) != 0) b.append(b.length() > 0 ? " · " : "").append("RootGuardK");
        if ((what & NET) != 0) b.append(b.length() > 0 ? " · " : "").append(c.getString(R.string.need_net));
        if ((what & MAINT) != 0) b.append(b.length() > 0 ? " · " : "").append(c.getString(R.string.need_maint));
        String s = c.getString(R.string.need_line, b);
        if ((what & NO_KPM) != 0) s += " " + c.getString(R.string.need_no_kpm);
        if ((what & ROOT) != 0) {
            if (gate == null) s += "\n" + c.getString(R.string.need_grant);
            else if (gate.equals("closed")) s += "\n" + c.getString(tap ? R.string.need_closed : R.string.need_closed_dlg);
        }
        return s;
    }

    static boolean missing(int what, String gate) { return (what & ROOT) != 0 && (gate == null || gate.equals("closed")); }

    static TextView line(Context c, int what, String gate, int topDp, boolean tap) {
        TextView t = Ui.text(c, 13, missing(what, gate) ? Ui.WARN : Ui.DIM);
        t.setText(text(c, what, gate, tap));
        t.setPadding(0, Ui.px(c, topDp), 0, Ui.px(c, 2));
        return t;
    }

    /** trạng thái cổng cho các hộp thoại ngoài MainActivity */
    static String gate(Context c) {
        java.util.Map<String, String> g = RgFiles.kv(c, "gate.txt");
        return g.get("rg") == null ? null : "off".equals(g.getOrDefault("state", "off")) ? "off" : Fw.gateOpen(c) ? "open" : "closed";
    }
}
