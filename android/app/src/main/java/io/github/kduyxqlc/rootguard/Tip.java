package io.github.kduyxqlc.rootguard;

import android.content.Context;
import android.os.SystemClock;
import android.widget.Toast;

/**
 * Thông báo nhỏ dưới màn hình, dùng thay Toast ở mọi nơi. Android xếp Toast thành hàng: bấm lỗi mười lần là chúng hiện nối đuôi cả nửa phút.
 * Ở đây mỗi lúc chỉ có MỘT cái: cái mới thay ngay cái cũ; cùng nội dung đang hiện thì thôi. Câu ngắn hiện ngắn. Chỉ gọi ở luồng giao diện.
 */
final class Tip {
    static final int LENGTH_SHORT = Toast.LENGTH_SHORT, LENGTH_LONG = Toast.LENGTH_LONG;
    private static final int SHORT_TEXT = 45, SHORT_MS = 2000, LONG_MS = 3500;
    private static Toast last;   // giữ ngữ cảnh của cả app, không giữ màn hình nào
    private static String lastText = "";
    private static long until;

    private final Context c;
    private final String text;

    private Tip(Context c, String text) { this.c = c.getApplicationContext(); this.text = text; }

    static Tip makeText(Context c, CharSequence t, int ignored) { return new Tip(c, String.valueOf(t)); }

    static Tip makeText(Context c, int res, int ignored) { return new Tip(c, c.getString(res)); }

    void show() {
        long now = SystemClock.elapsedRealtime();
        if (now < until && text.equals(lastText)) return;
        if (last != null) last.cancel();
        boolean brief = text.length() <= SHORT_TEXT;
        Toast t = Toast.makeText(c, text, brief ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG);
        t.show();
        last = t;
        lastText = text;
        until = now + (brief ? SHORT_MS : LONG_MS);
    }
}
