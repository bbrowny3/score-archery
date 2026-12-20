#!/usr/bin/env python3
"""One-image sanity check for arrow-impact localization using PyTorch.
Inputs are output from prepare_impact_dataset.py: impact_dataset/images and heatmaps.
This is deliberately an OVERFIT experiment, not a generalization benchmark.
"""
import argparse
import csv
import json
import math
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

try:
    import torch
    from torch import nn
    from torch.nn import functional as F
except ImportError as e:
    raise SystemExit('PyTorch未導入: python3 -m pip install torch') from e


class SmallUNet(nn.Module):
    def __init__(self):
        super().__init__()
        def conv(a, b):
            return nn.Sequential(nn.Conv2d(a,b,3,padding=1), nn.ReLU(inplace=True),
                                 nn.Conv2d(b,b,3,padding=1), nn.ReLU(inplace=True))
        self.c1 = conv(3, 16)
        self.c2 = conv(16, 32)
        self.middle = conv(32, 64)
        self.d2 = conv(64+32,32)
        self.d1 = conv(32+16,16)
        self.out = nn.Conv2d(16, 1, 1)

    def forward(self,x):
        a = self.c1(x)
        b = self.c2(F.avg_pool2d(a, 2))
        m = self.middle(F.avg_pool2d(b, 2))
        x = self.d2(torch.cat([F.interpolate(m,size=b.shape[-2:],mode='bilinear',align_corners=False),b],1))
        x = self.d1(torch.cat([F.interpolate(x,size=a.shape[-2:],mode='bilinear',align_corners=False),a],1))
        return self.out(x)


def find_peaks(arr, max_peaks=30, min_separation=9):
    # Extract local maxima from a probability-like heatmap.
    import cv2
    moved = arr.astype(np.float32)
    max_f = cv2.dilate(moved,np.ones((7,7),np.uint8))
    candidates=np.argwhere((moved>=max_f-1e-6)&(moved>=max(0.20,float(moved.max())*0.45)))
    candidates=sorted(candidates,key=lambda p: float(moved[p[0],p[1]]),reverse=True)
    out=[]
    for yy,xx in candidates:
        if all((xx-ox)**2+(yy-oy)**2 >= min_separation**2 for ox,oy,_ in out):
            out.append((int(xx),int(yy),float(moved[yy,xx])))
            if len(out)>=max_peaks:break
    return out


def main():
    p=argparse.ArgumentParser(description='One-photo impact heatmap learning experiment')
    p.add_argument('--dataset',type=Path,default=Path('impact_dataset'))
    p.add_argument('--epochs',type=int,default=35)
    p.add_argument('--max-side',type=int,default=512)
    p.add_argument('--lr',type=float,default=0.001)
    args=p.parse_args()
    if not 1<=args.epochs<=2000:p.error('--epochs must be 1..2000')
    if not 128<=args.max_side<=2048:p.error('--max-side must be 128..2048')
    if not 0<args.lr<=1:p.error('--lr must be >0 and <=1')
    pairs=[]
    for image_path in sorted((args.dataset/'images').glob('*.png')):
        mask=args.dataset/'heatmaps'/image_path.name
        if mask.is_file():pairs.append((image_path,mask))
    if not pairs:raise SystemExit('学習画像が見つかりません。impact_dataset/images と heatmaps を確認してください')
    if len(pairs)>1:print('注意: 今回は1枚目のみを使用します。ほかの画像は学習に使いません。')
    image_path,label_path=pairs[0]
    rgb=Image.open(image_path).convert('RGB')
    orig_w,orig_h=rgb.size
    mask=Image.open(label_path).convert('L')
    if mask.size!=rgb.size:raise ValueError('画像とヒートマップのサイズが一致しません')
    ratio=min(1.,args.max_side/max(rgb.size))
    w=max(8,round(orig_w*ratio/4)*4)
    h=max(8,round(orig_h*ratio/4)*4)
    rgb=rgb.resize((w,h),Image.Resampling.LANCZOS)
    mask=mask.resize((w,h),Image.Resampling.BILINEAR)
    input_arr=np.asarray(rgb,dtype=np.float32)/255.
    label_arr=np.asarray(mask,dtype=np.float32)/255.
    if label_arr.max()<=0:raise SystemExit('正解ヒートマップに着弾点がありません')
    device='cuda' if torch.cuda.is_available() else 'cpu'
    print('device:',device,'input:',w,h,'source:',image_path.name)
    torch.manual_seed(42)
    net=SmallUNet().to(device)
    x=torch.from_numpy(input_arr.transpose(2,0,1).copy()).unsqueeze(0).to(device)
    y=torch.from_numpy(label_arr.copy()).unsqueeze(0).unsqueeze(0).to(device)
    opt=torch.optim.Adam(net.parameters(),lr=args.lr)
    output=args.dataset/'experiment_v1'
    output.mkdir(exist_ok=True)
    history=[]
    for epoch in range(1,args.epochs+1):
        net.train()
        opt.zero_grad()
        logits=net(x)
        # Strong positive weighting compensates for sparse impact locations.
        loss=F.binary_cross_entropy_with_logits(logits,y,weight=1.+80.*y)
        loss.backward()
        opt.step()
        history.append((epoch,float(loss.item())))
        if epoch==1 or epoch%5==0 or epoch==args.epochs:
            print(f'epoch {epoch:3d}/{args.epochs} loss {loss.item():.6f}')
    with (output/'learning_curve.csv').open('w',newline='',encoding='utf-8') as f:
        wr=csv.writer(f);wr.writerow(['epoch','training_loss']);wr.writerows(history)
    net.eval()
    with torch.no_grad():
        pred=torch.sigmoid(net(x))[0,0].cpu().numpy()
    Image.fromarray(np.uint8(np.clip(pred*255,0,255))).save(output/'predicted_heatmap.png')
    Image.fromarray(np.uint8(np.clip(label_arr*255,0,255))).save(output/'target_heatmap.png')
    preview=rgb.copy()
    draw=ImageDraw.Draw(preview)
    impacts=find_peaks(pred)
    for i,(px,py,confidence) in enumerate(impacts,1):
        draw.ellipse((px-5,py-5,px+5,py+5),outline=(255,50,50),width=2)
        draw.text((px+7,py-9),f'{i}',fill=(255,70,70),stroke_width=2,stroke_fill=(0,0,0))
    gt=find_peaks(label_arr)
    for tx,ty,_ in gt:
        draw.line((tx-6,ty,tx+6,ty),fill=(60,255,60),width=2)
        draw.line((tx,ty-6,tx,ty+6),fill=(60,255,60),width=2)
    preview.save(output/'prediction_overlay.jpg',quality=95)
    torch.save({'model_state':net.state_dict(),'width':w,'height':h},output/'model.pth')
    (output/'metrics.json').write_text(json.dumps({'training_image':image_path.name,'input_size':[w,h],
        'training_loss_final':history[-1][1],'ground_truth_peaks':len(gt),
        'prediction_peaks':len(impacts),'peak_threshold_is_heuristic':True,
        'note':'The same image was both trained and tested; generalization not evaluated.'},indent=2),encoding='utf-8')
    print('保存先:',output)
    print('正解候補数:',len(gt),'予測ピーク数:',len(impacts),'（しきい値依存）')
    print('赤: 予測、緑: 正解。学習に使用した同じ写真での動作検証です。')

if __name__=='__main__':
    main()
