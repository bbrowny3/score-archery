#!/usr/bin/env python3
"""Run trained V2 target-crop model on new, unlabeled target photographs.
This creates predictions for visual inspection, not an accuracy measurement.
Requires train_impacts_v2.py and impact_dataset/experiment_v2/model.pth.
"""
import argparse
import csv
from pathlib import Path
import numpy as np
import cv2
from PIL import Image,ImageDraw,ImageOps
import torch
from torch.nn import functional as F
from train_impacts_v2 import TinyUNet, find_centers, crop_centered

EXTS={'.jpg','.jpeg','.png','.webp','.bmp','.tif','.tiff'}

def main():
    pa=argparse.ArgumentParser(description='Predict impact coordinates for previously unseen photos')
    pa.add_argument('--input',type=Path,required=True,help='Folder containing test photos')
    pa.add_argument('--model',type=Path,default=Path('impact_dataset/experiment_v2/model.pth'))
    pa.add_argument('--output',type=Path,default=Path('test_predictions_v2'))
    pa.add_argument('--max-side',type=int,default=1024,help='Prepare dataset image max edge, default 1024')
    args=pa.parse_args()
    if not args.input.is_dir():pa.error(f'画像フォルダが見つかりません: {args.input}')
    if not args.model.is_file():pa.error(f'学習済みモデルが見つかりません: {args.model}')
    if not 128<=args.max_side<=8192:pa.error('--max-side must be 128..8192')
    device='cuda' if torch.cuda.is_available() else 'cpu'
    ckpt=torch.load(args.model,map_location=device,weights_only=True)
    size=int(ckpt['crop_size']);side=int(ckpt['crop_pixel_width'])
    model=TinyUNet().to(device)
    model.load_state_dict(ckpt['model_state'])
    model.eval()
    args.output.mkdir(parents=True,exist_ok=True)
    files=sorted(f for f in args.input.iterdir() if f.is_file() and f.suffix.lower() in EXTS)
    if not files:pa.error('指定フォルダに画像がありません')
    records=[]
    total=0
    for i,path in enumerate(files,1):
        try:
            with Image.open(path) as src:
                ori=ImageOps.exif_transpose(src).convert('RGB')
            orig_w,orig_h=ori.size
            scale=min(1.,args.max_side/max(ori.size))
            w=max(1,round(orig_w*scale));h=max(1,round(orig_h*scale))
            small=np.asarray(ori.resize((w,h),Image.Resampling.LANCZOS))
            centers=find_centers(small)
            if not centers:
                print(f'SKIP: {path.name}: 的の中心が見つからない');continue
            # Print model's inferred position, not a verified impact.
            vis=ori.copy()
            draw=ImageDraw.Draw(vis)
            for j,(cx,cy,area) in enumerate(centers,1):
                patch,(left,top)=crop_centered(small,cx,cy,side)
                resized=cv2.resize(patch,(size,size),interpolation=cv2.INTER_AREA)
                inp=torch.from_numpy(resized.astype('float32').transpose(2,0,1).copy()/255.).unsqueeze(0).to(device)
                with torch.no_grad():
                    hm=F.softmax(model(inp).flatten(1),dim=1).reshape(size,size).cpu().numpy()
                if hm.ndim != 2:
                    raise ValueError(f'予測ヒートマップの次元が異常です: {hm.shape}')
                py,px=np.unravel_index(int(np.argmax(hm)),hm.shape)
                sx=left+float(px)*side/size;sy=top+float(py)*side/size
                x=sx/(w/orig_w);y=sy/(h/orig_h)
                # The model predicts one point per detected yellow region, even if no arrow exists.
                draw.ellipse((x-8,y-8,x+8,y+8),outline='#ff4040',width=3)
                draw.text((x+10,y-13),f'P{j}',fill='#ff4040',stroke_width=2,stroke_fill='black')
                records.append([path.name,j,round(x,2),round(y,2),round(cx,2),round(cy,2),w,h])
                total+=1
            outname=f'{i:04d}_{path.stem}_predicted.jpg'
            vis.save(args.output/outname,quality=92)
            print(f'OK: {path.name}: 的候補{len(centers)}件 => {outname}')
        except (OSError,ValueError,RuntimeError) as exc:
            print(f'ERROR: {path.name}: {exc}')
    with (args.output/'predictions.csv').open('w',encoding='utf-8-sig',newline='') as f:
        wr=csv.writer(f)
        wr.writerow(['photo','target_index','pred_x_original','pred_y_original','center_x_resized','center_y_resized','resized_width','resized_height'])
        wr.writerows(records)
    print('Done.',len(files),'input photos,',total,'unverified predicted points.')
    print('Predictions are NOT validated; one point is forced for every detected target.')

if __name__=='__main__':main()
