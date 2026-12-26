package com.termux.terminal;

/**
 * Root Guard: đọc chữ trong terminal theo "dòng thật" (nối các dòng bị ngắt vì hẹp màn hình), để tìm chữ và nhận ra liên kết.
 * Dòng số âm là phần đã cuộn qua, 0 là dòng đầu màn hình, giống TerminalView.
 */
public final class RgText {
    public final String text;
    /** mỗi char trong text nằm ở dòng nào, cột nào */
    private final int[] rows, cols;
    public final int first, last;

    private RgText(String t, int[] r, int[] c, int first, int last) { text = t; rows = r; cols = c; this.first = first; this.last = last; }

    /** dòng thật chứa dòng màn hình row; null nếu row nằm ngoài */
    public static RgText at(TerminalEmulator e, int row) {
        TerminalBuffer b = e.getScreen();
        int top = -b.getActiveTranscriptRows(), bottom = e.mRows - 1;
        if (row < top || row > bottom) return null;
        int f = row, l = row;
        while (f > top && row - f < 200 && b.getLineWrap(f - 1)) f--;
        while (l < bottom && l - row < 200 && b.getLineWrap(l)) l++;
        StringBuilder s = new StringBuilder();
        int cap = 0;
        for (int r = f; r <= l; r++) cap += b.allocateFullLineIfNecessary(b.externalToInternalRow(r)).getSpaceUsed();
        int[] rs = new int[cap], cs = new int[cap];
        for (int r = f; r <= l; r++) {
            TerminalRow line = b.allocateFullLineIfNecessary(b.externalToInternalRow(r));
            int used = line.getSpaceUsed(), col = 0, prev = 0;
            for (int i = 0; i < used; ) {
                char c = line.mText[i];
                boolean pair = Character.isHighSurrogate(c) && i + 1 < used;
                int cp = pair ? Character.toCodePoint(c, line.mText[i + 1]) : c;
                int w = WcWidth.width(cp), at = w <= 0 ? prev : col;
                for (int k = 0; k < (pair ? 2 : 1); k++, i++) {
                    rs[s.length()] = r;
                    cs[s.length()] = at;
                    s.append(line.mText[i]);
                }
                if (w > 0) { prev = col; col += w; }
            }
        }
        return new RgText(s.toString(), rs, cs, f, l);
    }

    /** vùng tô {y1, y2, x1, x2} của text[from, to) */
    public int[] mark(int from, int to) { return new int[]{rows[from], rows[to - 1], cols[from], cols[to - 1]}; }

    private static final java.util.regex.Pattern URL = java.util.regex.Pattern.compile("https?://[!-~]+");

    /** liên kết http(s) nằm đúng chỗ chạm, bỏ dấu câu dính ở cuối; null = không có. Chỉ nhận ký tự ASCII nên không có chữ giống chữ. */
    public String urlAt(int row, int col) {
        java.util.regex.Matcher m = URL.matcher(text);
        while (m.find()) {
            int end = trim(text, m.start(), m.end());
            for (int i = m.start(); i < end; i++) if (rows[i] == row && cols[i] == col) return end - m.start() > 8 ? text.substring(m.start(), end) : null;
        }
        return null;
    }

    static int trim(String s, int from, int to) {
        while (to > from) {
            char c = s.charAt(to - 1);
            if (".,;:!?'\"`>".indexOf(c) >= 0) { to--; continue; }
            char open = c == ')' ? '(' : c == ']' ? '[' : c == '}' ? '{' : 0;
            if (open == 0) break;
            int n = 0;
            for (int i = from; i < to; i++) { if (s.charAt(i) == open) n++; else if (s.charAt(i) == c) n--; }
            if (n >= 0) break;
            to--;
        }
        return to;
    }

    /** Tìm không phân biệt hoa thường, từ vị trí đang tô (null = từ cuối), đi lên hoặc đi xuống; trả vùng tô hoặc null. */
    public static int[] find(TerminalEmulator e, String q, int[] from, boolean up) {
        if (q == null || q.isEmpty()) return null;
        int top = -e.getScreen().getActiveTranscriptRows(), bottom = e.mRows - 1;
        int row = from == null ? (up ? bottom : top) : Math.max(top, Math.min(bottom, from[0]));
        boolean same = from != null;
        while (row >= top && row <= bottom) {
            RgText t = at(e, row);
            if (t == null) return null;
            int n = t.text.length() - q.length(), start = up ? n : 0;
            if (same) {   // tiếp từ chỗ đang tô trong cùng dòng
                int i = 0;
                while (i < t.rows.length && i < t.text.length() && !(t.rows[i] == from[0] && t.cols[i] == from[2])) i++;
                start = up ? i - 1 : i + 1;
                same = false;
            }
            for (int i = Math.min(start, up ? n : Integer.MAX_VALUE); up ? i >= 0 : i <= n; i += up ? -1 : 1)
                if (t.text.regionMatches(true, i, q, 0, q.length())) return t.mark(i, i + q.length());
            row = up ? t.first - 1 : t.last + 1;
        }
        return null;
    }
}
