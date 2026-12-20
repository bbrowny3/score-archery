#!/usr/bin/env python3
"""Inference with per-photo dynamically chosen crop size, matching training."""
import argparse,csv
from pathlib import Path
from PIL import Image, ImageDraw, ImageOps
import cv2,numpy as np,torch
from train_impacts_v2 import TinyUNet,find_centers,crop_centered
EXTS={'.jpg','.jpeg','.png','.webp','.bmp','.tif','.tiff'}
def main():
    p=argparse.ArgumentParser()
    p.add_argument('--input',type=Path,required=True)
    p.add_argument('--model',type=Path,required=True)
    p.add_argument('--output',type=Path,required=True)
    p.add_argument('--max-side',type=int,default=1024)
    a=p.parse_args()
    if not a.input.is_dir():p.error('input folder not found')
    if not a.model.is_file():p.error('model.pth not found')
    device='cuda' if torch.cuda.is_available() else 'cpu'
    stored=torch.load(a.model,map_location=device,weights_only=True)
    size=int(stored['crop_size']);network=TinyUNet().to(device)
    network.load_state_dict(stored['model_state']);network.eval()
    a.output.mkdir(parents=True,exist_ok=True)
    rows=[]
    photos=sorted(q for q in a.input.iterdir() if q.is_file() and q.suffix.lower() in EXTS)
    for i,path in enumerate(photos,1):
        try:
            im=ImageOps.exif_transpose(Image.open(path)).convert('RGB')
            w,h=im.size;scale=min(1.,a.max_side/max(w,h))
            small=np.array(im.resize((max(1,round(w*scale)),max(1,round(h*scale))),Image.Resampling.LANCZOS))
            centers=find_centers(small)
            if not centers:
                print('SKIP (no targets):',path.name);continue
            xy=np.array([[x,y] for x,y,_ in centers])
            if len(centers)>1:
                d=np.linalg.norm(xy[:,None,:]-xy[None,:,:],axis=2)
                d+=np.eye(len(centers))*1e8
                side=max(80,int(round(d.min()*1.05)))
            else:side=max(80,int(min(small.shape[:2])*.35))
            output=im.copy();paint=ImageDraw.Draw(output)
            for ti,(cx,cy,_) in enumerate(centers,1):
                crop,(left,top)=crop_centered(small,cx,cy,side)
                crop=cv2.resize(crop,(size,size),interpolation=cv2.INTER_AREA)
                inp=torch.from_numpy(crop.astype('float32').transpose(2,0,1).copy()/255.).unsqueeze(0).to(device)
                with torch.no_grad(): scores=network(inp)[0,0].cpu().numpy()
                py,px=np.unravel_index(np.argmax(scores),scores.shape)
                predx=(left+(px+.5)*side/size)/scale
                predy=(top+(py+.5)*side/size)/scale
                r=max(4,round(min(w,h)*.006))
                paint.ellipse((predx-r,predy-r,predx+r,predy+r),outline='red',width=max(2,r//3))
                paint.text((predx+r+2,predy-r-2),f'T{ti}',fill='red',stroke_width=2,stroke_fill='white')
                rows.append((path.name,ti,round(predx,2),round(predy,2),'UNVERIFIED'))
            output.save(a.output/f'{i:04d}_{path.stem}_predicted.jpg',quality=93)
            print('OK:',path.name, 'targets:',len(centers),flush=True)
        except Exception as exc:
            print('ERROR:',path.name,repr(exc),flush=True)
    with (a.output/'predictions.csv').open('w',newline='',encoding='utf-8-sig') as f:
        wr=csv.writer(f);wr.writerow(['photo','target','x_original','y_original','status']);wr.writerows(rows)
    print('Completed:',len(photos),'photos;',len(rows),'unverified predicted points')
if __name__=='__main__':main()
