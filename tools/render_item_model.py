# 진짜 모델 JSON 을 여러 각도로 그림 (z-buffer) : render_model.py <assets/cookie_warp 폴더> <out.png>
import json,sys,os,math
import numpy as np
from PIL import Image
root,out=sys.argv[1:3]
N=46; P=9; W,H=300,46*P+40
def rot(ax,a):
    c,s=math.cos(a),math.sin(a)
    return np.array({'x':[[1,0,0],[0,c,-s],[0,s,c]],'y':[[c,0,s],[0,1,0],[-s,0,c]],'z':[[c,-s,0],[s,c,0],[0,0,1]]}[ax])
def quads(name):
    m=json.load(open(f'{root}/models/item/{name}.json'))
    T={}
    def tex(r):
        while r.startswith('#'): r=m['textures'][r[1:]]
        if r not in T: T[r]=np.array(Image.open(f"{root}/textures/{r.split(':')[1]}.png").convert('RGBA'))
        return T[r]
    lo,hi=np.full(3,9e9),np.full(3,-9e9); q=[]
    for e in m['elements']:
        f,t=np.array(e['from'],float),np.array(e['to'],float)
        r=e.get('rotation'); R=np.eye(3); o=np.zeros(3)
        if r: R=rot(r['axis'],math.radians(r['angle'])); o=np.array(r['origin'],float)
        x0,y0,z0=f; x1,y1,z1=t
        F={'north':[(x1,y1,z0),(x0,y1,z0),(x0,y0,z0)],'south':[(x0,y1,z1),(x1,y1,z1),(x1,y0,z1)],'west':[(x0,y1,z0),(x0,y1,z1),(x0,y0,z1)],
           'east':[(x1,y1,z1),(x1,y1,z0),(x1,y0,z0)],'up':[(x0,y1,z0),(x1,y1,z0),(x1,y1,z1)],'down':[(x0,y0,z1),(x1,y0,z1),(x1,y0,z0)]}
        for k,fc in e['faces'].items():
            p=np.array([(R@(np.array(v)-o))+o for v in F[k]])
            pts=np.vstack([p,p[0]+p[2]-p[1]]); lo=np.minimum(lo,pts.min(0)); hi=np.maximum(hi,pts.max(0))
            q.append((p,fc.get('uv',[0,0,16,16]),tex(fc['texture'])))
    return m,q,lo,hi
rows=[]
for name in ('warp_star','warp_star_dim'):
    m,q,lo,hi=quads(name); print(name,'elements',len(m['elements']),'bbox',lo.round(2),hi.round(2))
    row=[]
    for yaw,pit in ((0,0),(30,0),(60,0),(45,25)):
        V=rot('x',math.radians(pit))@rot('y',math.radians(yaw))
        img=np.full((H,W,3),(70,84,66),np.uint8); Z=np.full((H,W),-9e9)
        for p,uv,tx in q:
            a,b,c=[(V@(v-8)) for v in p]
            du,dv=b-a,c-b
            n=np.cross(dv,du)
            nu=int(max(2,np.linalg.norm(du)*P*1.5)); nv=int(max(2,np.linalg.norm(dv)*P*1.5))
            u,v=np.meshgrid((np.arange(nu)+.5)/nu,(np.arange(nv)+.5)/nv)
            pt=a+u[...,None]*du+v[...,None]*dv
            sx=(W/2+pt[...,0]*P).astype(int).ravel(); sy=(24*P+20-pt[...,1]*P).astype(int).ravel(); z=pt[...,2].ravel()
            h,w=tx.shape[:2]
            tu=np.clip(((uv[0]+(uv[2]-uv[0])*u)/16*w).astype(int),0,w-1); tv=np.clip(((uv[1]+(uv[3]-uv[1])*v)/16*h).astype(int),0,h-1)
            col=tx[tv,tu].reshape(-1,4)
            ok=(sx>=0)&(sx<W)&(sy>=0)&(sy<H)&(col[:,3]>25)
            sx,sy,z,col=sx[ok],sy[ok],z[ok],col[ok]
            o=np.argsort(z); sx,sy,z,col=sx[o],sy[o],z[o],col[o]
            k=z>Z[sy,sx]; Z[sy[k],sx[k]]=z[k]; img[sy[k],sx[k]]=col[k,:3]
        gy=int(24*P+20+23.6*P)
        if gy<H and pit==0: img[gy:]=(96,70,48)
        row.append(img)
    rows.append(np.hstack(row))
Image.fromarray(np.vstack(rows)).save(out)
