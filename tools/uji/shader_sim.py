import numpy as np
from PIL import Image

def lum(c): return c[...,0]*0.299+c[...,1]*0.587+c[...,2]*0.114
def sh(a,dx,dy):  # sample with clamp, offset in pixels (dx right, dy down)
    h,w=a.shape[:2]
    ys=np.clip(np.arange(h)+dy,0,h-1); xs=np.clip(np.arange(w)+dx,0,w-1)
    return a[ys][:,xs]
def smooth(e0,e1,x):
    t=np.clip((x-e0)/(e1-e0),0,1); return t*t*(3-2*t)
def coring(d,t): return np.where(d>t,d-t,np.where(d<-t,d+t,0.0))

def baru(c, sharp, denoise, contrast, sat, detail):
    n=sh(c,0,-1); s=sh(c,0,1); e=sh(c,1,0); w=sh(c,-1,0)
    nw=sh(c,-1,-1); ne=sh(c,1,-1); sw=sh(c,-1,1); se=sh(c,1,1)
    blur=(c*4+(n+s+e+w)*2+(nw+ne+sw+se))/16
    yc=lum(c); yb=lum(blur); edge=np.abs(yc-yb)
    k=denoise*(1-smooth(0.015,0.09,edge))
    base=c+(blur-c)*k[...,None]
    ybase=lum(base)
    kroma=(base-ybase[...,None]) + ((blur-yb[...,None])-(base-ybase[...,None]))*(denoise*0.7)
    base=np.clip(ybase[...,None]+kroma,0,1)
    mn=np.minimum(np.minimum(n,s),np.minimum(np.minimum(e,w),c))
    mx=np.maximum(np.maximum(n,s),np.maximum(np.maximum(e,w),c))
    amp=np.sqrt(np.clip(np.minimum(mn,1-mx)/np.maximum(mx,1e-4),0,1))
    rng=lum(mx)-lum(mn)
    gate=smooth(0.012+0.05*denoise,0.07+0.10*denoise,rng)
    wgt=amp*(-0.17*sharp*gate)[...,None]
    out=(base+(n+s+e+w)*wgt)/(1+4*wgt)
    ring=(sh(c,3,0)+sh(c,-3,0)+sh(c,0,3)+sh(c,0,-3))*0.25   # 2.5px ~ approximated
    d2=coring(ybase-lum(ring),0.010+0.02*denoise); d2=np.clip(d2,-0.10,0.10)
    d2=d2*(1-0.5*smooth(0.05,0.10,np.abs(d2)))
    out=out+(0.55*detail*d2)[...,None]
    out=np.clip(out,mn-0.03,mx+0.03); out=np.clip(out,0,1)
    out=(out-0.5)*(1+contrast)+0.5
    l=lum(out)[...,None]; out=l+(out-l)*(1+sat)
    return np.clip(out,0,1)

def lama(c, sharp, denoise, contrast, sat, detail):
    # port FRAG lama (sharp 0..2, detail 0..1.3)
    n=sh(c,0,-1); s=sh(c,0,1); e=sh(c,1,0); w=sh(c,-1,0)
    nw=sh(c,-1,-1); ne=sh(c,1,-1); sw=sh(c,-1,1); se=sh(c,1,1)
    blur=(c*4+(n+s+e+w)*2+(nw+ne+sw+se))/16
    yBlur=lum(blur); edge=np.abs(lum(c)-yBlur)
    k=denoise*(1-smooth(0.015,0.09,edge))
    base=c+(blur-c)*k[...,None]
    yBase=lum(base)
    kroma=(base-yBase[...,None])+((blur-yBlur[...,None])-(base-yBase[...,None]))*(denoise*0.7)
    base=np.clip(yBase[...,None]+kroma,0,1)
    mn=np.minimum(np.minimum(n,s),np.minimum(np.minimum(e,w),c)); mx=np.maximum(np.maximum(n,s),np.maximum(np.maximum(e,w),c))
    big=(c+sh(c,4,0)+sh(c,-4,0)+sh(c,0,4)+sh(c,0,-4)+sh(c,3,3)+sh(c,-3,3)+sh(c,3,-3)+sh(c,-3,-3))/9
    core=0.012+0.03*denoise
    d1=coring(yBase-yBlur,core); d1=np.clip(d1,-0.19,0.19)
    gain=1-0.5*smooth(0.08,0.19,np.abs(d1))
    d2=coring(yBase-lum(big),0.012); d2=np.clip(d2,-0.23,0.23)
    dl=sharp*gain*d1+detail*d2
    out=base+dl[...,None]
    lebar=0.04+0.12*detail
    out=np.clip(out,mn-lebar,mx+lebar); out=np.clip(out,0,1)
    out=(out-0.5)*(1+contrast)+0.5
    l=lum(out)[...,None]; out=l+(out-l)*(1+sat)
    return np.clip(out,0,1)
