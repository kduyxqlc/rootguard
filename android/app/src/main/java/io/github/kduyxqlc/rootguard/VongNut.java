package io.github.kduyxqlc.rootguard;

/**
 * Hình học của bánh xe trong {@link NutNoi}: chỉ là phép tính (không Android, không cấp phát), để vẽ, bắt chạm và trợ năng dùng chung MỘT nguồn vị trí.
 * Góc tính bằng độ, kiểu toán học (0 = phải, 90 = lên); bản thuận tay trái soi gương qua {@link #s}. "Lệch" = mục cách ô chọn bao nhiêu độ, dương là về phía trên.
 */
final class VongNut {
    static final float TAM = 135, HET = 92;       // hướng của ô chọn; lệch từ đây trở đi là không hiện
    private static final float BUOC = 27, DEP = 148, BE = 92, LE = 14;

    float d, cx, cy, R, buoc = BUOC, s = 1;       // tâm, bán kính tới giữa mục, độ giữa hai mục, 1 = góc phải / -1 = góc trái
    float nho, to;                                // cỡ chữ (px) của mục thường và mục đang chọn
    int n;
    boolean choVong = true;                       // người dùng cho xoay vô tận; false = luôn là dải có hai đầu, mục nào ở nguyên chỗ nấy
    boolean vong;                                 // đủ mục để khép vòng; ít hơn thì là một dải có hai đầu
    boolean hep;                                  // chỗ quá chật cho bánh xe: dùng danh sách
    private float trai, phai, duoi, dong, mep;

    /** le*: phần bị thanh hệ thống / tai thỏ che ở từng cạnh; fs: hệ số cỡ chữ của máy */
    void tinh(int w, int h, int leTrai, int leTren, int lePhai, int leDuoi, float d, float fs, boolean tayTrai, int n) {
        this.d = d; this.n = n;
        s = tayTrai ? -1 : 1;
        trai = leTrai + LE * d; phai = w - lePhai - LE * d; duoi = h - leDuoi;
        cx = tayTrai ? leTrai + 48 * d : w - lePhai - 48 * d;
        cy = h - leDuoi - 48 * d;
        fs = Math.max(0.85f, Math.min(1.3f, fs));   // chữ quá to thì tên các mục đè nhau
        nho = 13.5f * d * fs; to = 23 * d * fs;
        dong = nho * 1.55f;
        float tran = cy - leTren - 50 * d - dong - nho * 0.75f;          // tên của mục trên cùng phải nằm trong màn hình
        float ngang = (phai - trai) + LE * d - 48 * d - 46 * d;          // còn chỗ cho tên ở phía bên
        float r = Math.min(DEP * d, Math.min(tran, Math.max(ngang - 90 * d, Math.min(ngang - 60 * d, 100 * d))));
        hep = w > 0 && h > 0 && r < BE * d;
        R = Math.max(r, BE * d);
        buoc = Math.max(BUOC, (float) Math.toDegrees(2 * Math.asin(29 * d / R)));   // bánh xe nhỏ lại thì giãn góc ra, hai mục không chạm nhau
        vong = choVong && n * buoc >= 2 * HET;
        mep = TAM - (float) Math.toDegrees(Math.acos(26 * d / R));       // lệch tới đây mục phía trên vẫn nằm trọn trong màn hình
    }

    /** mục nằm ở ô chọn lúc mới mở. Dải dài: mở sao cho mục số 1 là mục thấp nhất còn thấy trọn, lần nào cũng vậy */
    int dau() { return vong ? 0 : dai() ? 2 : n / 2; }
    /** nhiều mục, không hiện hết một lúc, nhưng xoay có điểm dừng: vẫn vẽ cả vành như bánh xe vô tận */
    boolean dai() { return !vong && n * buoc >= 2 * HET; }

    float lech(int i, float xoay) {
        float v = i * buoc - xoay;
        if (!vong) return v;
        float ca = n * buoc;
        v %= ca;
        if (v > ca / 2) v -= ca; else if (v <= -ca / 2) v += ca;
        return v;
    }

    int gan(float xoay) {
        int k = 0;
        float b = Float.MAX_VALUE;
        for (int i = 0; i < n; i++) { float v = Math.abs(lech(i, xoay)); if (v < b) { b = v; k = i; } }
        return k;
    }

    /** góc xoay để một mục nằm đúng ô chọn, gần chỗ đang đứng nhất */
    float tron(float xoay) {
        float q = Math.round(xoay / buoc) * buoc;
        return vong ? q : Math.max(0, Math.min((n - 1) * buoc, q));
    }

    float goc(float x, float y) { return (float) Math.toDegrees(Math.atan2(cy - y, (x - cx) * s)); }
    float xa(float x, float y) { return (float) Math.hypot(x - cx, y - cy); }

    /** đoạn thẳng giữa hai lần báo chạm có đi sát tâm không: góc lúc đó lật 180 độ, không phải tay đang xoay */
    boolean quaTam(float x1, float y1, float x2, float y2) {
        float dx = x2 - x1, dy = y2 - y1, l = dx * dx + dy * dy;
        float t = l == 0 ? 0 : Math.max(0, Math.min(1, ((cx - x1) * dx + (cy - y1) * dy) / l));
        return xa(x1 + t * dx, y1 + t * dy) < 30 * d;
    }

    // kết quả của dat(): vị trí hình
    float v, ix, iy, gan, ro;
    private float ca, sa, mo;

    void dat(int i, float xoay, float mo) {
        this.mo = mo;
        v = lech(i, xoay);
        float xa = Math.abs(v);
        double a = Math.toRadians(TAM - v);
        ca = (float) Math.cos(a) * s; sa = (float) Math.sin(a);
        ix = cx + ca * R * mo; iy = cy - sa * R * mo;
        gan = Math.max(0, 1 - xa / buoc);
        ro = Math.max(0, Math.min(1, (HET - xa) / 20));
    }

    // kết quả của nhan(): đầu chữ phía bánh xe, giữa dòng, cỡ chữ, độ rõ, có phải dùng tên rút gọn không
    float tx, ty, co, roTen;
    boolean ngan;

    /** tên của mục vừa dat(): nằm ngoài vành để tay không che. rong/rongNgan = bề rộng của tên đủ / rút gọn ở cỡ chữ 1px */
    void nhan(float rong, float rongNgan) {
        float xa = Math.abs(v), L = R + (46 + 2 * gan) * d, tre = 0;
        if (v > buoc) { tre = Math.min(1, (v - buoc) / buoc); tre = tre * tre * (3 - 2 * tre) * dong; }   // mục trên cùng: tên lên thêm một dòng, không đè tên bên cạnh
        tx = cx + ca * L * mo;
        ty = cy - (sa * L + tre) * mo;
        tx = s > 0 ? Math.min(tx, phai) : Math.max(tx, trai);
        roTen = Math.min(1, (Math.min(2 * buoc + 18, HET) - xa) / 12);
        if (v > mep) roTen = Math.min(roTen, 1 - (v - mep) / 10);
        roTen = Math.min(roTen, (duoi - ty - nho * 0.5f) / (8 * d));
        roTen = Math.max(0, roTen) * ro;
        float cho = Math.max(1, s > 0 ? tx - trai : phai - tx), muon = nho + (to - nho) * gan, it = nho * 0.85f;
        ngan = rong * it > cho;
        co = (int) Math.min(muon, Math.max(1, cho / (ngan ? rongNgan : rong)));
    }

    /** chỗ hẹp nhất mà tên có thể gặp (mục nằm ngang với nút) */
    float choHep() { float L = R + 48 * d; return s > 0 ? cx - L - trai : phai - cx - L; }
    float coIt() { return nho * 0.85f; }

    /** mục thứ i đang hiện đủ để bấm trúng (dùng sau dat()) */
    boolean bamDuoc(int w, int h) { return ro > 0.3f && ix > 0 && iy > 0 && ix < w && iy < h; }
}
