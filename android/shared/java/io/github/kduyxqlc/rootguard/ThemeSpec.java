package io.github.kduyxqlc.rootguard;

import android.content.Context;

/**
 * Bộ "token" giao diện (màu, bo góc, kiểu chữ). Ui đọc các giá trị đang dùng từ đây.
 * Móc ẩn cho tuỳ chọn chủ đề sau này: thêm ThemeSpec mới vào {@link #forId} và lưu id vào prefs "rg_ui" khoá "theme".
 * Hiện chỉ có "default" (tối, nhấn đỏ của logo); id lạ -> default.
 */
final class ThemeSpec {
    static final String PREFS = "rg_ui", KEY = "theme";

    final String id;
    int bg, surface, surface2, line, accent, accentDark, text, dim, ok, warn, termBg;
    float radiusCard, radiusButton, radiusChip;
    /** họ phông hệ thống (không nhúng phông: nhẹ, không lo giấy phép) */
    String sans = "sans-serif", sansMedium = "sans-serif-medium", mono = "monospace";

    private ThemeSpec(String id) { this.id = id; }

    /** mặc định: than chì sâu, thẻ có viền mảnh, đỏ logo làm điểm nhấn */
    static final ThemeSpec DEFAULT = new ThemeSpec("default");
    static {
        ThemeSpec t = DEFAULT;
        t.bg = 0xFF0A0C10;
        t.surface = 0xFF14171D;
        t.surface2 = 0xFF1E222A;
        t.line = 0xFF2B313B;
        t.accent = 0xFFE53935;
        t.accentDark = 0xFFB71C1C;
        t.text = 0xFFF1F3F6;
        t.dim = 0xFF9AA3AE;
        t.ok = 0xFF2FBF71;
        t.warn = 0xFFF5A524;
        t.termBg = 0xFF06070A;
        t.radiusCard = 20;
        t.radiusButton = 14;
        t.radiusChip = 12;
    }

    /** app Root Guard Tools: cùng nền, nhấn xanh để không lẫn với Root Guard */
    static final ThemeSpec TOOLS = new ThemeSpec("tools");
    static {
        ThemeSpec t = TOOLS, d = DEFAULT;
        t.bg = d.bg; t.surface = d.surface; t.surface2 = d.surface2; t.line = d.line; t.text = d.text; t.dim = d.dim; t.ok = d.ok; t.warn = d.warn; t.termBg = d.termBg;
        t.radiusCard = d.radiusCard; t.radiusButton = d.radiusButton; t.radiusChip = d.radiusChip;
        t.accent = 0xFF2F78EB;
        t.accentDark = 0xFF1F5FD6;
    }

    static ThemeSpec forId(String id) {
        return DEFAULT;   // chủ đề khác (trả phí) thêm ở đây
    }

    static ThemeSpec saved(Context c) {
        return forId(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "default"));
    }
}
