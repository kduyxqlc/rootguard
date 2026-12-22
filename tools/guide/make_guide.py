#!/usr/bin/env python3
"""Vẽ ảnh hướng dẫn "Gửi nhân của máy" cho README. Ảnh gốc do bài thử UiShotTest.guideShots chụp (dữ liệu mẫu, không phải máy ai).
Dùng: python3 tools/guide/make_guide.py <thư mục ui-shots> docs/screenshots"""
import math, sys, glob
from PIL import Image, ImageDraw, ImageFont
src, out = sys.argv[1], sys.argv[2]
RED, INK, BG = (229, 57, 53), (240, 242, 245), (11, 12, 15)
FP = glob.glob("/usr/share/fonts/truetype/google-fonts/ofl/roboto/Roboto?wdth,wght?.ttf")[0]
def font(sz, w=500):
    f = ImageFont.truetype(FP, sz); f.set_variation_by_axes([100, w]) if len(f.get_variation_axes()) == 2 and f.get_variation_axes()[0]["name"] in (b"Width", "Width") else f.set_variation_by_axes([w, 100]); return f
def wrap(d, t, f, w):
    r, l = [], ""
    for x in t.split():
        if d.textlength((l + " " + x).strip(), font=f) > w and l: r.append(l); l = x
        else: l = (l + " " + x).strip()
    return r + [l]
def badge(d, x, y, n, r=44):
    d.ellipse((x - r, y - r, x + r, y + r), fill=RED, outline="white", width=6); d.text((x, y - 2), str(n), font=font(56, 800), fill="white", anchor="mm")
def ring(d, box, r=40): d.rounded_rectangle([box[0] - 12, box[1] - 12, box[2] + 12, box[3] + 12], r, outline=RED, width=10)
def arrow(d, a, b, w=16):
    """mũi tên cong từ a tới b"""
    mx, my = (a[0] + b[0]) / 2, (a[1] + b[1]) / 2; dx, dy = b[0] - a[0], b[1] - a[1]; c = (mx - dy * .22, my + dx * .22)
    pt = lambda t: ((1 - t) ** 2 * a[0] + 2 * (1 - t) * t * c[0] + t * t * b[0], (1 - t) ** 2 * a[1] + 2 * (1 - t) * t * c[1] + t * t * b[1])
    ps = [pt(i / 40) for i in range(38)]
    for col, ww in (("white", w + 10), (RED, w)):
        d.line(ps, fill=col, width=ww, joint="curve"); d.ellipse((a[0] - ww / 2, a[1] - ww / 2, a[0] + ww / 2, a[1] + ww / 2), fill=col)
    an = math.atan2(b[1] - ps[-4][1], b[0] - ps[-4][0]); L = 56
    tri = [b, (b[0] - L * math.cos(an - .5), b[1] - L * math.sin(an - .5)), (b[0] - L * math.cos(an + .5), b[1] - L * math.sin(an + .5))]
    d.polygon(tri, fill=RED); d.line(tri + [b], fill="white", width=6, joint="curve")
def page(im, caps):
    """ảnh + phần chữ các bước ở trên"""
    f = font(46, 600); t = ImageDraw.Draw(im); rows = [(n, wrap(t, c, f, im.width - 170)) for n, c in caps]
    h = 30 + sum(len(r) * 58 + 34 for _, r in rows); o = Image.new("RGB", (im.width, im.height + h), (24, 26, 32)); o.paste(im, (0, h)); d = ImageDraw.Draw(o); y = 34
    for n, r in rows:
        badge(d, 66, y + 29, n, 34)
        for l in r: d.text((130, y), l, font=f, fill=INK); y += 58
        y += 34
    return o
def save(im, name):
    im = im.resize((720, round(im.height * 720 / im.width)), Image.LANCZOS).quantize(128, method=Image.MEDIANCUT, dither=Image.NONE); im.save("%s/%s.png" % (out, name)); print(name, im.size)
pos = {int(l.split()[0]): list(map(int, l.split()[1:])) for l in open(src + "/guide.txt")}
def crop(i, top, bot):
    im = Image.open("%s/guide-%d.png" % (src, i)).convert("RGB"); x, y, w, h = pos[i]; o = Image.new("RGB", (1080, bot - top + 190), BG)
    o.paste(im.crop((0, top, 1080, bot)), (0, 0)); o.paste(im.crop((0, 2150, 1080, 2340)), (0, bot - top)); return o, (x, y - top, x + w, y - top + h)
# 1: tab Cài đặt -> Lấy nhân gốc
im, b = crop(1, 440, 1560); d = ImageDraw.Draw(im); H = im.height
ring(d, b); tab = (872, H - 180, 1056, H - 14); ring(d, tab, 30); arrow(d, (640, H - 250), (858, H - 120)); badge(d, 610, H - 260, 1); arrow(d, (880, b[1] - 150), (760, b[1] - 6)); badge(d, 900, b[1] - 170, 2)
save(page(im, [(1, "Mở app Root Guard, vào Cài đặt"), (2, "Ở thẻ RootGuardK, bấm Lấy nhân gốc (cần mở cổng root)")]), "gui-nhan-1")
# 2: Tạo bài hỗ trợ
im, b = crop(2, 600, 1640); d = ImageDraw.Draw(im)
ring(d, b); arrow(d, (170, b[3] + 150), (330, b[3] + 8)); badge(d, 140, b[3] + 180, 3)
save(page(im, [(3, "Thấy dòng xanh “không còn superkey” rồi mới bấm Tạo bài hỗ trợ")]), "gui-nhan-2")
# 3: trang tạo bài (vẽ minh hoạ, không phải ảnh chụp)
im = Image.new("RGB", (1080, 1330), (255, 255, 255)); d = ImageDraw.Draw(im); G, L, T = (208, 215, 222), (246, 248, 250), (31, 35, 40)
d.text((50, 34), "Trang tạo bài trên GitHub (hình minh hoạ)", font=font(38, 500), fill=(101, 109, 118))
d.text((50, 110), "Tiêu đề", font=font(40, 700), fill=T); d.rounded_rectangle((50, 166, 1030, 256), 14, fill=L, outline=G, width=3); d.text((76, 186), "[Hỗ trợ máy] NX659J · nhân 4.19.113", font=font(40), fill=T)
d.text((50, 290), "Nội dung (app đã soạn sẵn)", font=font(40, 700), fill=T); d.rounded_rectangle((50, 346, 1030, 1080), 14, fill="white", outline=G, width=3)
y = 372
for l, w in (("Máy: nubia NX659J · Android 11", 500), ("Nhân: 4.19.113", 500), ("Mã máy: NX659J · chip kona", 500), ("Bản ROM: …", 500), ("Nhân gốc của máy: (16 MB, đã gỡ APatch)", 700), ("Đính kèm tệp vào ngay dưới dòng này:", 700)):
    d.text((76, y), l, font=font(38, w), fill=T); y += 62
drop = (76, y + 14, 1004, y + 134)
d.rounded_rectangle(drop, 14, fill=(255, 245, 244), outline=RED, width=4); d.text(((drop[0] + drop[2]) / 2, (drop[1] + drop[3]) / 2), "RootGuard_kernel_NX659J_4.19.113.gz", font=font(38, 600), fill=RED, anchor="mm")
d.line((50, 990, 1030, 990), fill=G, width=3)
clip = (76, 1006, 560, 1068); d.rounded_rectangle(clip, 12, fill=L, outline=G, width=3); d.arc((96, 1020, 120, 1052), 180, 360, fill=T, width=5); d.line((96, 1036, 96, 1050), fill=T, width=5); d.line((120, 1036, 120, 1050), fill=T, width=5); d.arc((96, 1036, 120, 1062), 0, 180, fill=T, width=5)
d.text((142, 1014), "Đính kèm tệp (Attach files)", font=font(32, 500), fill=T)
sub = (690, 1190, 1030, 1284); d.rounded_rectangle(sub, 16, fill=(31, 136, 61)); d.text(((sub[0] + sub[2]) / 2, (sub[1] + sub[3]) / 2), "Gửi (Create)", font=font(42, 700), fill="white", anchor="mm")
ring(d, clip, 24); arrow(d, (300, 1206), (300, 1088)); badge(d, 300, 1240, 4); ring(d, sub, 26); arrow(d, (520, 1240), (672, 1240)); badge(d, 490, 1240, 5)
save(page(im, [(4, "Bấm đính kèm, chọn tệp trong Download › RootGuard_kernel"), (5, "Đọc lại nội dung rồi bấm gửi. Mỗi máy một bài")]), "gui-nhan-3")
