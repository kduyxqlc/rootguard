import os, shutil
from PIL import Image, ImageDraw, ImageFont
import sys
# Dùng: python3 mk.py <thư mục đã giải nén animation GỐC của máy bạn> <thư mục ra>
SRC=sys.argv[1]; OUT=sys.argv[2]
shutil.rmtree(OUT, ignore_errors=True); os.makedirs(OUT)
W,H,FPS=820,1860,30
base=Image.open(f'{SRC}/folder1/0179-fs8.png').convert('RGB')
mono=ImageFont.truetype('/usr/share/fonts/truetype/liberation/LiberationMono-Regular.ttf',25)
monob=ImageFont.truetype('/usr/share/fonts/truetype/liberation/LiberationMono-Bold.ttf',25)
sans=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',26)
RED=(226,48,38); GRN=(56,210,107); AMB=(232,179,57); GRY=(150,150,150); WHT=(225,225,225); DIM=(70,70,70)
STEPS=[
 "Nhân Linux 4.19.113 đã khởi động",
 "KernelPatch 0.14.0 sẵn sàng",
 "Gắn phân vùng hệ thống",
 "Giải mã và gắn phân vùng dữ liệu",
 "APatch: chạy post-fs-data",
 "Root Guard: kiểm tra module",
 "NoMount: áp dụng luật ẩn",
 "Nạp các module",
 "Khởi động Zygote",
 "Khởi động System Server",
 "Nạp dịch vụ hệ thống",
 "Chuẩn bị giao diện",
]
X0,Y0,LH=60,800,52
def q(im): return im.quantize(colors=128, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE)
def frame(k, spin=None, done_all=False):
    im=base.copy(); d=ImageDraw.Draw(im)
    # khung terminal
    d.rectangle([40,760,W-40,Y0+LH*len(STEPS)+30], outline=(40,40,40), width=2)
    d.text((56,735), " nhật ký khởi động ", font=sans, fill=GRY, anchor="lm") if False else None
    n=len(STEPS)
    for i,s in enumerate(STEPS):
        y=Y0+i*LH
        if i<k or done_all:
            d.text((X0,y),"[ OK ]",font=monob,fill=GRN); d.text((X0+110,y),s,font=mono,fill=WHT)
        elif i==k:
            sp=["|","/","-","\\"][spin%4] if spin is not None else "*"
            d.text((X0,y),f"[ {sp}{sp} ]",font=monob,fill=AMB); d.text((X0+110,y),s,font=mono,fill=WHT)
    # thanh tiến trình dưới logo
    prog=(n if done_all else k)/n
    bx0,bx1,by=210,W-210,690
    d.rounded_rectangle([bx0,by,bx1,by+6],radius=3,fill=(30,30,30))
    if prog>0: d.rounded_rectangle([bx0,by,bx0+int((bx1-bx0)*prog),by+6],radius=3,fill=RED)
    pct=f"{int(prog*100)}%"
    d.text((W//2,by+34),pct,font=sans,fill=GRY,anchor="mm")
    return im
desc=[f"{W} {H} {FPS}"]
# phần 0: intro gốc (giữ nguyên file, lấy 1/2 khung vì 60->30 fps)
os.makedirs(f'{OUT}/part0')
for j,i in enumerate(range(0,180,2)):
    shutil.copy(f'{SRC}/folder1/{i:04d}-fs8.png', f'{OUT}/part0/{j:04d}.png')
desc.append("c 1 0 part0")
# phần mỗi bước: 4 khung quay + giữ
SEC=[0.8,0.8,0.9,1.4,1.0,1.2,0.9,1.3,1.3,1.6,1.5,0.9]
for k in range(len(STEPS)):
    p=f'part{k+1}'; os.makedirs(f'{OUT}/{p}')
    for f in range(12): q(frame(k,spin=f//3)).save(f'{OUT}/{p}/{f:04d}.png')
    desc.append(f"c {max(1,round(SEC[k]/0.4))} 0 {p}")
# hoàn tất: 100%, giữ ~0.7s rồi thoát nếu máy đã sẵn sàng
p=f'part{len(STEPS)+1}'; os.makedirs(f'{OUT}/{p}')
im=frame(len(STEPS),done_all=True); d=ImageDraw.Draw(im); d.text((W//2,1560),"Hoàn tất",font=sans,fill=GRN,anchor="mm")
q(im).save(f'{OUT}/{p}/0000.png'); desc.append(f"c 1 20 {p}")
# vòng lặp cuối: tất cả OK, chữ "Sắp xong" nhấp nháy
p=f'part{len(STEPS)+2}'; os.makedirs(f'{OUT}/{p}')
for f in range(24):
    im=frame(len(STEPS),done_all=True); d=ImageDraw.Draw(im)
    dots="."*((f//6)%4)
    d.text((W//2,1560),"Sắp xong"+dots,font=sans,fill=WHT,anchor="mm")
    q(im).save(f'{OUT}/{p}/{f:04d}.png')
desc.append(f"p 0 0 {p}")
open(f'{OUT}/desc.txt','w').write("\n".join(desc)+"\n")
print("\n".join(desc))
