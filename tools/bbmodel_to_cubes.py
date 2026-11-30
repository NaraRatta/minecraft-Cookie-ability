import json, math, sys, collections
# 사용법 : python bbmodel_to_cubes.py <bbmodel> <출력 txt> [칸=블록,칸=블록,... [발광 칸 번호,... [맨 위 그룹 이름]]]
#   칸 = 텍스처를 64px 네모로 나눈 번호 (왼쪽 위부터 가로로, 한 줄 4칸). 생략하면 66번 기둥 표
src, dst = sys.argv[1], sys.argv[2]
m = json.load(open(src, encoding='utf-8'))
E = {e['uuid']: e for e in m['elements']}
MATS = ['DARK_OAK_PLANKS','BROWN_CONCRETE','BROWN_CONCRETE_POWDER','BLACK_TERRACOTTA',
        'ORANGE_CONCRETE','YELLOW_CONCRETE_POWDER','ORANGE_TERRACOTTA','BROWN_TERRACOTTA']
GLOW = {4, 5}
if len(sys.argv) > 3:
    MATS = {}
    for kv in sys.argv[3].split(','):
        k, v = kv.split('='); MATS[int(k)] = v
    GLOW = set(int(x) for x in sys.argv[4].split(',')) if len(sys.argv) > 4 else set()
    MATS = [MATS.get(i, 'BROWN_CONCRETE') for i in range(max(MATS) + 1)]
def qmul(a, b):
    ax,ay,az,aw=a; bx,by,bz,bw=b
    return (aw*bx+ax*bw+ay*bz-az*by, aw*by-ax*bz+ay*bw+az*bx, aw*bz+ax*by-ay*bx+az*bw, aw*bw-ax*bx-ay*by-az*bz)
def qaxis(ax, deg):
    h = math.radians(deg)/2; s = math.sin(h); v=[0,0,0]; v[ax]=s
    return (v[0],v[1],v[2],math.cos(h))
def qrot(q, v):
    p = qmul(qmul(q,(v[0],v[1],v[2],0)),(-q[0],-q[1],-q[2],q[3]))
    return p[:3]
I=(0,0,0,1)
out=[]
def walk(children, gq, gorigin_list):
    for c in children:
        if isinstance(c, str):
            e = E[c]
            if not e.get('visibility', True): continue
            r = e.get('rotation',[0,0,0]); o = e.get('origin',[0,0,0])
            qe = qmul(qmul(qaxis(2,r[2]), qaxis(1,r[1])), qaxis(0,r[0]))
            fr = e['from']; to = e['to']
            corner = [a+b for a,b in zip(qrot(qe,[fr[i]-o[i] for i in range(3)]), o)]
            q = qe
            for (gqq, go) in reversed(gorigin_list):
                corner = [a+b for a,b in zip(qrot(gqq,[corner[i]-go[i] for i in range(3)]), go)]
                q = qmul(gqq, q)
            size = [to[i]-fr[i] for i in range(3)]
            face = e['faces']['north']
            if face.get('texture') is None and face.get('color') is not None:
                cell = int(face['color'])            # 텍스처 없이 면 색 번호만 있는 모델 → 칸 = 색 번호
            elif len(m.get('textures', [])) > 1 and face.get('texture') is not None:
                cell = int(face['texture'])          # 재질마다 텍스처가 따로인 모델 → 칸 = 텍스처 번호
            else:
                uv = face['uv']
                cell = int(uv[1]//64)*4 + int(uv[0]//64)
            mat = cell if cell < len(MATS) else 0
            if MATS[mat] == 'SKIP': continue      # 칸=SKIP 이면 그 칸 큐브는 빼기 (거의 투명한 막 등)
            out.append('%s %s %d' % (' '.join('%.4f'%v for v in [*corner,*q,*size]), MATS[mat], 1 if mat in GLOW else 0))
        else:
            gr = c.get('rotation',[0,0,0]); go = c.get('origin',[0,0,0])
            gq = qmul(qmul(qaxis(2,gr[2]), qaxis(1,gr[1])), qaxis(0,gr[0]))
            walk(c['children'], gq, gorigin_list+[(gq, go)])
# 6번째 인자 = 맨 위 그룹 이름 하나만 변환 (예: 'Chain / link 01')
ONLY = sys.argv[5] if len(sys.argv) > 5 else None
#   '!이름' 이면 그 그룹만 빼고 전부
if ONLY is None:
    top = m['outliner']
elif ONLY.startswith('!'):
    top = [c for c in m['outliner'] if not (isinstance(c, dict) and c['name'] == ONLY[1:])]
else:
    top = [c for c in m['outliner'] if isinstance(c, dict) and c['name'] == ONLY]
walk(top, I, [])
with open(dst,'w',encoding='utf-8',newline='\n') as f:
    f.write('# ' + src.replace(chr(92), '/').split('/')[-1] + ' 에서 변환 (Claude, tools/bbmodel_to_cubes.py). 한 줄 = 큐브 하나, 단위 px (16 = 1블록), Y 위, 모델 원점 그대로\n')
    f.write('# 모서리 위치(xyz) 회전 쿼터니언(xyzw) 크기(xyz) 블록 발광(0/1)\n')
    f.write('\n'.join(out)+'\n')
print(len(out), collections.Counter(l.split()[-2] for l in out))
