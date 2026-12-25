#!/usr/bin/env python3
"""Dựng ảnh giao diện cho README từ ảnh của bài thử (dữ liệu mẫu, không phải máy ai).
Trước đó: RG_README=<thư mục có pkgs.txt> RG_VER="v2.50.0 0.23.0" ./gradlew testReleaseUnitTest --tests '*UiShotTest'
Dùng: python3 tools/guide/make_preview.py ui-shots docs/screenshots"""
import glob, os, sys
from PIL import Image, ImageDraw, ImageFont
src, out = sys.argv[1], sys.argv[2]
FP = glob.glob("/usr/share/fonts/truetype/google-fonts/ofl/roboto/Roboto?wdth,wght?.ttf")[0]
def font(sz, w):
    f = ImageFont.truetype(FP, sz); f.set_variation_by_axes([w if a["maximum"] > 500 else 100 for a in f.get_variation_axes()]); return f
def anh(ten): return Image.open(os.path.join(src, ten + ".png")).convert("RGB")
for t in ("home", "wheel", "scan", "device", "parts", "pkgs"):
    anh("readme-" + t).resize((540, 1170), Image.LANCZOS).save(os.path.join(out, t + ".jpg"), quality=88)
if os.path.exists(os.path.join(src, "vi-term-banner-root.png")): anh("vi-term-banner-root").resize((540, 1170), Image.LANCZOS).save(os.path.join(out, "terminal.jpg"), quality=88)
W, H, w, h = 1800, 1130, 402, 871
o = Image.new("RGB", (W, H), (13, 17, 23)); d = ImageDraw.Draw(o)
for i, (t, chu) in enumerate((("home", "Trang chủ"), ("wheel", "Nút nổi"), ("parts", "Phân vùng"), ("pkgs", "Gói lệnh"))):
    x, y = 42 + i * (w + 36), 40
    m = Image.new("L", (w * 2, h * 2)); ImageDraw.Draw(m).rounded_rectangle((0, 0, w * 2 - 1, h * 2 - 1), 60, fill=255)
    o.paste(anh("readme-" + t).resize((w, h), Image.LANCZOS), (x, y), m.resize((w, h), Image.LANCZOS))
    d.rounded_rectangle((x - 1, y - 1, x + w, y + h), 31, outline=(70, 76, 86), width=2)
    d.text((x + w / 2, y + h + 62), chu, font=font(50, 600), fill=(240, 242, 245), anchor="mm")
d.text((W / 2, H - 52), "github.com/kduyxqlc/rootguard · mã nguồn mở GPL-3.0", font=font(32, 400), fill=(139, 146, 156), anchor="mm")
o.save(os.path.join(out, "preview.jpg"), quality=90)
