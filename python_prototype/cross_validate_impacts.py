#!/usr/bin/env python3
"""Cross-validate V2 arrow impact heatmap model with existing human-labeled images.
- >=2 labeled PHOTOS: grouped K-fold by photo (no same-photo leakage).
- 1 labeled PHOTO: leave-one-TARGET-out diagnostic (NOT venue generalization CV).
Requires: torch, OpenCV, numpy, Pillow, train_impacts_v2.py, impact_dataset.
"""
import argparse
import csv
import json
import random
from collections import defaultdict
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw
import torch
from torch.nn import functional as F
from train_impacts_v2 import TinyUNet, find_centers, crop_centered


def get_examples(dataset, crop_size):
    manifest=dataset/'manifest.csv'
    if not manifest.exists(): raise SystemExit('impact_dataset/manifest.csv がありません')
    with manifest.open(encoding='utf-8-sig', newline='') as f:
        anno=list(csv.DictReader(f))
    byphoto=defaultdict(list)
    for r in anno:
        if r.get('uncertain','0').lower() in ('true','1'):continue
        byphoto[r['image']].append(r)
    examples=[]
    for i,imgpath in enumerate(sorted((dataset/'images').glob('*.png'))):
        matching=[p for p in byphoto if imgpath.name.endswith(Path(p).stem+'.png')]
        if len(matching)!=1:continue
        name=matching[0]
        photo=np.asarray(Image.open(imgpath).convert('RGB'))
        centers=find_centers(photo)
        if not centers:
            print('SKIP: center detection failed:',name);continue
        coords=np.asarray([[x,y] for x,y,_ in centers])
        if len(coords)>1:
            d=np.linalg.norm(coords[:,None,:]-coords[None,:,:],axis=2)
            d+=np.eye(len(coords))*1e8
            side=max(80,int(round(d.min()*1.05)))
        else:side=max(80,int(min(photo.shape[:2])*.35))
        near=defaultdict(list)
        for row in byphoto[name]:
            try:x=float(row['x_scaled']);y=float(row['y_scaled'])
            except (KeyError,ValueError):continue
            j=int(np.argmin(np.linalg.norm(coords-[x,y],axis=1)))
            near[j].append((x,y))
        for j,(cx,cy) in enumerate(coords):
            if len(near[j])!=1:
                print(f'SKIP {name} target {j+1}: expected exactly one labeled impact, found {len(near[j])}')
                continue
            xx,yy=near[j][0]
            patch,(left,top)=crop_centered(photo,cx,cy,side)
            tx=(xx-left)*crop_size/side;ty=(yy-top)*crop_size/side
            if not (0<=tx<crop_size and 0<=ty<crop_size):continue
            patch=cv2.resize(patch,(crop_size,crop_size),interpolation=cv2.INTER_AREA)
            yg,xg=np.mgrid[:crop_size,:crop_size]
            target=np.exp(-((xg-tx)**2+(yg-ty)**2)/(2*3.**2)).astype('float32')
            target/=target.sum()
            examples.append({'photo':name,'target_index':j+1,'img':patch,
                             'label':target,'truth':(tx,ty),'scale':side/crop_size})
    return examples


def train_and_test(train,test,epochs,lr,device,crop_size):
    torch.manual_seed(42)
    model=TinyUNet().to(device)
    opt=torch.optim.Adam(model.parameters(),lr=lr)
    x=torch.from_numpy(np.stack([s['img'] for s in train]).astype('float32').transpose(0,3,1,2).copy()/255.)
    y=torch.from_numpy(np.stack([s['label'] for s in train]).reshape(len(train),-1).copy())
    for epoch in range(epochs):
        model.train()
        order=torch.randperm(len(train))
        for start in range(0,len(train),8):
            idx=order[start:start+8]
            xb=x[idx].to(device);yb=y[idx].to(device)
            opt.zero_grad()
            logits=model(xb).flatten(1)
            loss=-(yb*F.log_softmax(logits,dim=1)).sum(dim=1).mean()
            loss.backward();opt.step()
    model.eval()
    results=[]
    with torch.no_grad():
        for sample in test:
            patch=sample['img']
            x=torch.from_numpy(patch.astype('float32').transpose(2,0,1).copy()/255.).unsqueeze(0).to(device)
            logit=model(x)[0,0].cpu().numpy()
            py,px=np.unravel_index(int(np.argmax(logit)),logit.shape)
            tx,ty=sample['truth']
            error=float(np.hypot(px-tx,py-ty)*sample['scale'])
            results.append((sample,px,py,error))
    return results


def main():
    p=argparse.ArgumentParser(description='Image-grouped K-fold; target-held-out fallback for one annotated photo')
    p.add_argument('--dataset',type=Path,default=Path('impact_dataset'))
    p.add_argument('--folds',type=int,default=5)
    p.add_argument('--epochs',type=int,default=60)
    p.add_argument('--size',type=int,default=160)
    p.add_argument('--lr',type=float,default=.001)
    args=p.parse_args()
    if not 2<=args.folds<=20:p.error('folds must be 2..20')
    if not 1<=args.epochs<=1000:p.error('epochs must be 1..1000')
    if args.size not in (128,160,192,224):p.error('size must be 128,160,192,224')
    samples=get_examples(args.dataset,args.size)
    byphoto=defaultdict(list)
    for s in samples:byphoto[s['photo']].append(s)
    names=sorted(byphoto)
    if not names:raise SystemExit('正解着弾点つき写真が見つかりません。manifest.csv と画像を確認してください')
    if len(samples)<2:raise SystemExit('学習・検証の分割には正解つき着弾点が最低2つ必要です')
    mode='photo_grouped_kfold'
    splits=[]
    if len(names)>=2:
        rng=random.Random(42);rng.shuffle(names)
        k=min(args.folds,len(names))
        parts=[names[i::k] for i in range(k)]
        for f,valnames in enumerate(parts,1):
            test=[s for n in valnames for s in byphoto[n]]
            train=[s for n in names if n not in valnames for s in byphoto[n]]
            if train and test:splits.append((f,train,test))
        print(f'写真単位 {k}-fold: 写真 {len(names)} 枚、着弾点 {len(samples)} 個')
    else:
        mode='single_photo_leave_one_target_out'
        for f in range(len(samples)):
            train=[s for j,s in enumerate(samples) if j!=f]
            test=[samples[f]]
            splits.append((f+1,train,test))
        print('注意: 正解付き写真が1枚のため、「1的を除外」のCVです。別射場への汎化性能は評価できません。')
    out=args.dataset/'cross_validation'
    out.mkdir(parents=True,exist_ok=True)
    device='cuda' if torch.cuda.is_available() else 'cpu'
    rows=[]
    for n,train,test in splits:
        print(f'Fold {n}: train {len(train)} impacts / test {len(test)} impacts')
        results=train_and_test(train,test,args.epochs,args.lr,device,args.size)
        for sample,px,py,err in results:
            img=Image.fromarray(sample['img'])
            dr=ImageDraw.Draw(img)
            tx,ty=sample['truth']
            dr.line((tx-6,ty,tx+6,ty),fill='lime',width=2)
            dr.line((tx,ty-6,tx,ty+6),fill='lime',width=2)
            dr.ellipse((px-5,py-5,px+5,py+5),outline='red',width=2)
            fname=f'fold{n:02d}_{len(rows):03d}.jpg'
            img.save(out/fname,quality=93)
            rows.append([n,sample['photo'],sample['target_index'],round(err,2),round(tx,2),round(ty,2),px,py,fname])
            print(f'  {sample["photo"]} T{sample["target_index"]}: {err:.2f}px')
    with (out/'fold_metrics.csv').open('w',encoding='utf-8-sig',newline='') as f:
        w=csv.writer(f);w.writerow(['fold','photo','target_index','error_prepared_image_px','true_x_crop','true_y_crop','pred_x_crop','pred_y_crop','preview']);w.writerows(rows)
    errors=[float(r[3]) for r in rows]
    info={'mode':mode,'labeled_photos':len(names),'labeled_targets':len(samples),
          'folds':len(splits),'mean_error_prepared_image_px':round(float(np.mean(errors)),2),
          'median_error_prepared_image_px':round(float(np.median(errors)),2),
          'warning':'The one-photo mode cannot evaluate generalization across sites or lighting.' if len(names)==1 else 'Grouped by photo only; site-grouped evaluation requires site labels.'}
    (out/'summary.json').write_text(json.dumps(info,ensure_ascii=False,indent=2),encoding='utf-8')
    print('Summary:',info)
    print('Results:',out)
if __name__=='__main__':main()
