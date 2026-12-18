import numpy as np, cv2, os, sys, subprocess, shutil
sys.path.insert(0,'/tmp/sim')
from shader_sim import baru, lama
from PIL import Image
N=60
hero=cv2.cvtColor(cv2.imread('/home/claude/pixora/app/src/main/res/drawable-nodpi/pixora_hero.webp'),cv2.COLOR_BGR2RGB)
big=cv2.resize(hero,(2000,1125),interpolation=cv2.INTER_LANCZOS4).astype(np.float32)/255
rng=np.random.default_rng(7)
def frame(i):
    x=int(i*60/N); y=int(20+6*np.sin(i/5.0))
    return big[y:y+1080, x:x+1920].copy()
def noisy(c):
    n=rng.normal(0,0.012,c.shape[:2])[...,None]+rng.normal(0,0.006,c.shape)
    return np.clip(c+n,0,1).astype(np.float32)
def bil(a,w,h): return cv2.resize(a,(w,h),interpolation=cv2.INTER_LINEAR)     # bilinear GPU biasa
def area(a,w,h):
    ih,iw=a.shape[:2]; rx=iw/w; ry=ih/h
    if rx<1.3 and ry<1.3: return bil(a,w,h)
    acc=np.zeros((h,w,3),np.float32); ws=0
    gx,gy=np.meshgrid((np.arange(w)+0.5)*rx-0.5,(np.arange(h)+0.5)*ry-0.5)
    for j in range(4):
        fy=j-1.5; wy=1 if j in(0,3) else 2
        for i in range(4):
            fx=i-1.5; wx=1 if i in(0,3) else 2
            m=cv2.remap(a,(gx+fx*rx*0.25).astype(np.float32),(gy+fy*ry*0.25).astype(np.float32),cv2.INTER_LINEAR,borderMode=cv2.BORDER_REPLICATE)
            acc+=m*(wx*wy); ws+=wx*wy
    return acc/ws
def save(a,d,i): cv2.imwrite(f'{d}/{i:04d}.png',cv2.cvtColor((np.clip(a,0,1)*255+0.5).astype(np.uint8),cv2.COLOR_RGB2BGR))
P={
 'OLD720':   dict(w=1280,h=720,scale=bil, enh=lambda c:lama(c,1.4,0.25,0.06,0.09,0.65),  keyint=30),
 'NEW720':   dict(w=1280,h=720,scale=area,enh=lambda c:baru(c,0.70*0.70,0.25,0.06,0.09,0.50*0.70),keyint=60),
 'NEW540':   dict(w=960, h=540,scale=area,enh=lambda c:baru(c,0.70,0.25,0.06,0.09,0.50),keyint=60),
 'PLAIN720': dict(w=1280,h=720,scale=area,enh=lambda c:c,keyint=60),
}
for k in list(P)+['CLEAN','CLEAN1080']:
    shutil.rmtree(k,ignore_errors=True); os.makedirs(k)
for i in range(N):
    clean=frame(i); nz=noisy(clean)
    save(clean,'CLEAN1080',i)
    for k,p in P.items():
        small=p['scale'](nz,p['w'],p['h'])
        save(p['enh'](small),k,i)
    if i%10==0: print('frame',i,flush=True)
print('done',flush=True)
