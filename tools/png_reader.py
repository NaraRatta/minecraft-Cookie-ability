import zlib, struct
def read_png(path):
    """PNG 읽기 (RGBA · RGB · 회색 · 팔레트 지원. 팔레트는 1·2·4·8 비트). 반환 : (w, h, px(x, y) → (r, g, b, a))"""
    d=open(path,'rb').read(); assert d[:8]==b'\x89PNG\r\n\x1a\n'
    i=8; idat=b''; plte=None; trns=b''
    while i<len(d):
        n=struct.unpack('>I',d[i:i+4])[0]; t=d[i+4:i+8]; c=d[i+8:i+8+n]; i+=12+n
        if t==b'IHDR': w,h,bd,ct,_,_,il=struct.unpack('>IIBBBBB',c)
        elif t==b'IDAT': idat+=c
        elif t==b'PLTE': plte=c
        elif t==b'tRNS': trns=c
    assert il==0 and (bd==8 or ct==3), (bd,ct,il)
    if ct==3:
        bpp=1; stride=(w*bd+7)//8
    else:
        bpp={6:4,2:3,0:1,4:2}[ct]; stride=w*bpp
    raw=zlib.decompress(idat); rows=[]; prev=bytearray(stride); p=0
    for y in range(h):
        f=raw[p]; line=bytearray(raw[p+1:p+1+stride]); p+=1+stride
        for x in range(stride):
            a=line[x-bpp] if x>=bpp else 0; b=prev[x]; c=prev[x-bpp] if x>=bpp else 0
            if f==1: line[x]=(line[x]+a)&255
            elif f==2: line[x]=(line[x]+b)&255
            elif f==3: line[x]=(line[x]+((a+b)>>1))&255
            elif f==4:
                pa=abs(b-c); pb=abs(a-c); pc=abs(a+b-2*c)
                pr=a if pa<=pb and pa<=pc else (b if pb<=pc else c); line[x]=(line[x]+pr)&255
        rows.append(bytes(line)); prev=line
    def px(x,y):
        if ct==3:
            per=8//bd; byte=rows[y][x//per]; sh=8-bd*(x%per+1); k=(byte>>sh)&((1<<bd)-1)
            return tuple(plte[k*3:k*3+3])+((trns[k] if k<len(trns) else 255),)
        o=x*bpp; r=rows[y][o:o+bpp]
        if bpp==4: return tuple(r)
        if bpp==3: return tuple(r)+((0 if len(trns)==6 and tuple(r)==(trns[1],trns[3],trns[5]) else 255),)
        if bpp==2: return (r[0],)*3+(r[1],)
        return (r[0],)*3+((0 if len(trns)==2 and r[0]==trns[1] else 255),)   # 회색 + tRNS (투명 색 하나)
    return w,h,px
