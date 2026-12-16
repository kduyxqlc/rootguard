from PIL import Image, ImageDraw, ImageFont
import numpy as np, unicodedata
F='/usr/share/fonts/truetype/liberation/LiberationMono-Regular.ttf'; FB='/usr/share/fonts/truetype/liberation/LiberationMono-Bold.ttf'
reg=ImageFont.truetype(F,26); bold=ImageFont.truetype(FB,26)
chars=[chr(c) for c in range(32,127)]
vn="ÀÁÂÃÈÉÊÌÍÒÓÔÕÙÚÝàáâãèéêìíòóôõùúýĂăĐđĨĩŨũƠơƯư"+"".join(chr(c) for c in range(0x1EA0,0x1EFA))
chars+= [c for c in vn]
PAD,CH=20,56
adv=reg.getlength("M"); CW=int(adv)+6
def cell(font,ch):
    im=Image.new('L',(CW,CH)); d=ImageDraw.Draw(im); d.text((0,PAD),ch,font=font,fill=255); return np.array(im)
out=[]
out.append(f"#define FCW {CW}\n#define FCH {CH}\n#define FPAD {PAD}\n#define FADV64 {int(round(adv*64))}\n")
def emit(name,font,cs):
    out.append(f"static const unsigned int {name}_cp[{len(cs)}]={{"+",".join(str(ord(c)) for c in cs)+"};\n")
    out.append(f"static const unsigned char {name}_px[{len(cs)}][{CW*CH}]={{\n")
    for c in cs:
        a=cell(font,c).flatten(); out.append("{"+",".join(map(str,a))+"},\n")
    out.append("};\n")
    out.append(f"#define {name.upper()}_N {len(cs)}\n")
emit('freg',reg,chars); emit('fbold',bold,[chr(c) for c in range(32,127)])
open('font.h','w').write("".join(out))
print(CW,CH,adv,len(chars))
