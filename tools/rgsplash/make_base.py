from PIL import Image, ImageDraw, ImageFont
import numpy as np
W,H=1080,2340
import sys
# Dùng: python3 make_base.py <khung_logo.png từ bootanimation.zip của máy bạn> <splash_backup.img của máy bạn>
fr=Image.open(sys.argv[1]).convert('RGB')
a=np.array(fr); a[a.max(axis=2)<48]=0; fr=Image.fromarray(a)
sans=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',30)
im=Image.new('RGB',(W,H)); im.paste(fr,(130,240)); d=ImageDraw.Draw(im)
ox,oy=130,240
d.rectangle([ox+40,oy+760,ox+780,oy+760+52*5+40],outline=(40,40,40),width=2)
d.text((W//2,2140),"ROOT GUARD",font=sans,fill=(110,110,110),anchor="mm")
d.rounded_rectangle([W//2-60,2175,W//2+60,2179],radius=2,fill=(226,48,38))
orig=open(sys.argv[2],'rb').read(); o=16384; size=int.from_bytes(orig[o+2:o+6],'little')
px=np.array(im)[::-1,:,::-1].tobytes()
nb=orig[o:o+54]+px+orig[o+54+len(px):o+size]; assert len(nb)==size
open('splash_base.bmp','wb').write(nb); print(size)
