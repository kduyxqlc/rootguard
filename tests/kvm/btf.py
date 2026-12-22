import sys,struct
def load(p):
    d=open(p,'rb').read(); o=0; best=None
    while True:
        o=d.find(b'\x9f\xeb\x01\x00\x18\x00\x00\x00',o)
        if o<0: break
        h=struct.unpack_from('<HBBIIIII',d,o)
        if best is None or h[5]>best[1][5]: best=(o,h)
        o+=8
    if not best: return None
    o,h=best; base=o+h[3]; ty=d[base+h[4]:base+h[4]+h[5]]; st=d[base+h[6]:base+h[6]+h[7]]
    T=[None]; i=0
    s=lambda x: st[x:st.index(b'\0',x)].decode()
    while i<len(ty):
        n,info,sz=struct.unpack_from('<III',ty,i); i+=12; k=(info>>24)&31; v=info&0xffff; kf=info>>31; ex=None
        if k==1: ex=ty[i:i+4]; i+=4
        elif k==3: ex=struct.unpack_from('<III',ty,i); i+=12
        elif k in(4,5):
            ex=[]
            for _ in range(v):
                a,b,c=struct.unpack_from('<III',ty,i); i+=12; ex.append((s(a),b,(c&0xffffff if kf else c)))
        elif k==6: i+=8*v
        elif k==13: i+=8*v
        elif k==14: i+=4
        elif k==15: i+=12*v
        elif k==17: i+=4
        elif k==19: i+=12*v
        T.append((k,s(n),sz,ex))
    return T
def off(T,name,want,depth=0):
    r={}
    def walk(t,base):
        while T[t][0] in(8,9,10,11,18): t=T[t][2]
        for n,tt,bo in T[t][3] or []:
            if n in want and n not in r: r[n]=(base+bo)//8
            if not n: 
                walk(tt,base+bo)
    for i,x in enumerate(T):
        if x and x[0]==4 and x[1]==name: walk(i,0); return x[2],r
if __name__=='__main__':
    for p in sys.argv[1:]:
        T=load(p); print('==',p,None if T is None else len(T))
        if T:
            print(' file',off(T,'file',{'f_path','f_inode','f_mode','f_lock','f_flags','f_count','f_op'}))
            print(' path',off(T,'path',{'mnt','dentry'})); print(' inode',off(T,'inode',{'i_mode','i_rdev','i_uid'})); print(' iattr',off(T,'iattr',{'ia_valid'})); print(' open_flags',off(T,'open_flags',{'open_flag','mode'})); print(' filename',off(T,'filename',{'name'}))
