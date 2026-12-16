import os, shutil
from PIL import Image, ImageDraw, ImageFont
import sys
# Dùng: python3 mksd.py <thư mục đã giải nén animation GỐC của máy bạn> <thư mục ra>
SRC=sys.argv[1]; OUT=sys.argv[2]
shutil.rmtree(OUT, ignore_errors=True); os.makedirs(OUT)
W,H,FPS=820,2900,30
# chế độ tắt máy của Nubia căn giữa khung theo y=585 (đo bằng screencap) -> màn hình y = canvas y - 865
OY=865
pulse=[Image.open(f'{SRC}/folder1/{i:04d}-fs8.png').convert('RGB') for i in range(0,122,2)]
mono=ImageFont.truetype('/usr/share/fonts/truetype/liberation/LiberationMono-Regular.ttf',25)
monob=ImageFont.truetype('/usr/share/fonts/truetype/liberation/LiberationMono-Bold.ttf',25)
sans=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',26)
GRN=(56,210,107); AMB=(232,179,57); RED=(226,48,38); GRY=(150,150,150); WHT=(225,225,225)
STEPS=["Nhận lệnh tắt máy","Báo ứng dụng sắp tắt máy","Dừng trình quản lý ứng dụng","Dừng trình quản lý gói",
       "Tắt sóng di động","Tắt modem 5G (SDX55M)","Dừng dịch vụ hệ thống","Tháo bộ nhớ, ngắt nguồn"]
# thời lượng đo được trên máy (logcat lần khởi động lại 16/12): giây
DUR=[0.3,10.0,0.9,0.3,2.1,0.4,3.3]
TOTAL=sum(DUR)+1.0
LABEL={}
def q(im): return im.quantize(colors=128, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE)
X0,Y0,LH=60,OY+1040,52
g=[0]
def frame(k, spin=0, bye=False, label=None, elapsed=0.0):
    im=Image.new('RGB',(W,H)); im.paste(pulse[g[0]%len(pulse)],((W-600)//2,OY+245)); g[0]+=1
    d=ImageDraw.Draw(im)
    d.rectangle([40,OY+1000,W-40,Y0+LH*len(STEPS)+20],outline=(40,40,40),width=2)
    for i,s in enumerate(STEPS):
        y=Y0+i*LH
        if i<k: d.text((X0,y),"[ OK ]",font=monob,fill=GRN); d.text((X0+110,y),s,font=mono,fill=WHT)
        elif i==k:
            sp="|/-\\"[spin%4]; d.text((X0,y),f"[ {sp}{sp} ]",font=monob,fill=AMB); d.text((X0+110,y),label or s,font=mono,fill=WHT)
    n=len(STEPS); left=max(0.0,1-elapsed/TOTAL)
    bx0,bx1,by=210,W-210,OY+930
    d.rounded_rectangle([bx0,by,bx1,by+6],radius=3,fill=(30,30,30))
    if left>0: d.rounded_rectangle([bx0,by,bx0+int((bx1-bx0)*left),by+6],radius=3,fill=RED)
    if bye: d.text((W//2,Y0+LH*len(STEPS)+60),"Tạm biệt",font=sans,fill=GRY,anchor="mm")
    return q(im)
desc=[f"{W} {H} {FPS}"]
pi=0; t=0.0
def part(k,count,label=None):
    global pi
    p=f'part{pi}'; os.makedirs(f'{OUT}/{p}')
    for f in range(9): frame(k,spin=f//2,label=label,elapsed=t+f/30).save(f'{OUT}/{p}/{f:04d}.png')
    desc.append(f"p {count} 0 {p}"); pi+=1
for k,dur in enumerate(DUR):
    if k==1:
        for sec in range(10,0,-1):
            part(k,3,f"Báo ứng dụng sắp tắt máy ({sec}s)"); t+=1.0
    else:
        part(k,max(1,round(dur*30/9))); t+=dur
# bước cuối: chạy cho tới khi màn hình tắt
k=len(STEPS)-1; p=f'part{pi}'; os.makedirs(f'{OUT}/{p}')
for f in range(36): frame(k,spin=f//2,bye=True,elapsed=t+f/30).save(f'{OUT}/{p}/{f:04d}.png')
desc.append(f"p 0 0 {p}")
open(f'{OUT}/desc.txt','w').write("\n".join(desc)+"\n"); print("\n".join(desc))
