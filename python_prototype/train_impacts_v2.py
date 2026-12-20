#!/usr/bin/env python3
"""V2: Find target centers from yellow regions; train one impact per cropped target.
Requires: numpy pillow opencv-python torch. Uses impact_dataset/manifest.csv.
This is a 1-photo memorization test, NOT performance validation on new photos.
"""
import argparse
import csv
import json
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw

try:
    import torch
    from torch import nn
    from torch.nn import functional as F
except ImportError as exc:
    raise SystemExit('PyTorchがありません。python3 -m pip install torch') from exc


class TinyUNet(nn.Module):
    def __init__(self):
        super().__init__()
        def block(a,b):
            return nn.Sequential(nn.Conv2d(a,b,3,padding=1),nn.ReLU(),
                                 nn.Conv2d(b,b,3,padding=1),nn.ReLU())
        self.enc1=block(3,12)
        self.enc2=block(12,24)
        self.center=block(24,48)
        self.dec2=block(72,24)
        self.dec1=block(36,12)
        self.head=nn.Conv2d(12,1,1)
    def forward(self,x):
        a=self.enc1(x)
        b=self.enc2(F.avg_pool2d(a,2))
        c=self.center(F.avg_pool2d(b,2))
        d=self.dec2(torch.cat((F.interpolate(c,size=b.shape[-2:],mode='bilinear',align_corners=False),b),1))
        return self.head(self.dec1(torch.cat((F.interpolate(d,size=a.shape[-2:],mode='bilinear',align_corners=False),a),1)))


def find_centers(rgb, count=6):
    h,w=rgb.shape[:2]
    hsv=cv2.cvtColor(rgb,cv2.COLOR_RGB2HSV)
    mask=cv2.inRange(hsv,(18,80,80),(40,255,255))
    mask=cv2.morphologyEx(mask,cv2.MORPH_OPEN,np.ones((3,3),np.uint8))
    n,_,stats,centroids=cv2.connectedComponentsWithStats(mask)
    min_area=max(80,int(w*h*.0004))
    out=[]
    for i in range(1,n):
        x,y,cw,ch,area=[int(q) for q in stats[i]]
        if area<min_area or cw<8 or ch<8 or max(cw,ch)>min(w,h)*.45:continue
        bbox_ratio=max(cw,ch)/max(1,min(cw,ch))
        if bbox_ratio>2.6:continue
        cx,cy=[float(q) for q in centroids[i]]
        out.append((cx,cy,int(area)))
    out.sort(key=lambda e:e[2],reverse=True)
    chosen=[]
    for c in out:
        if all(np.hypot(c[0]-x,c[1]-y)>min(w,h)*.08 for x,y,_ in chosen):
            chosen.append(c)
            if len(chosen)>=count:break
    return sorted(chosen,key=lambda q:(q[1],q[0]))


def crop_centered(image,cx,cy,side):
    """Fixed center crop with reflection padding. Returns cropped array and top-left."""
    H,W=image.shape[:2]
    left=int(round(cx-side/2)); top=int(round(cy-side/2))
    right=left+side;bottom=top+side
    pad_left=max(0,-left);pad_top=max(0,-top);pad_right=max(0,right-W);pad_bottom=max(0,bottom-H)
    padded=cv2.copyMakeBorder(image,pad_top,pad_bottom,pad_left,pad_right,cv2.BORDER_REFLECT_101)
    patch=padded[top+pad_top:top+pad_top+side,left+pad_left:left+pad_left+side]
    return patch,(left,top)


def main():
    ap=argparse.ArgumentParser(description='Target-cropped one-image learning experiment')
    ap.add_argument('--dataset',type=Path,default=Path('impact_dataset'))
    ap.add_argument('--epochs',type=int,default=100)
    ap.add_argument('--size',type=int,default=192)
    ap.add_argument('--lr',type=float,default=.001)
    args=ap.parse_args()
    if not 1<=args.epochs<=2000:ap.error('epochs must be 1..2000')
    if args.size not in (128,160,192,224,256):ap.error('size: 128, 160, 192, 224 or 256')
    if not 0<args.lr<=.1:ap.error('lr must be >0 and <=0.1')
    pairlist=[(p,args.dataset/'heatmaps'/p.name) for p in sorted((args.dataset/'images').glob('*.png'))]
    pairlist=[(a,b) for a,b in pairlist if b.exists()]
    if not pairlist:raise SystemExit('学習画像または正解ヒートマップがありません')
    image_path,_=pairlist[0]
    if len(pairlist)>1:print('注意: 1枚目の画像だけを使用します:',image_path.name)
    raw=np.array(Image.open(image_path).convert('RGB'))
    H,W=raw.shape[:2]
    manifest=args.dataset/'manifest.csv'
    if not manifest.is_file():raise SystemExit('manifest.csv が見つかりません。prepare_impact_dataset.py を実行してください')
    with manifest.open(encoding='utf-8-sig',newline='') as fp:
        rows=list(csv.DictReader(fp))
    # Original photo name stored in manifest; processed name is prefixed with counter.
    photo_names={r['image'] for r in rows}
    matching=[name for name in photo_names if image_path.name.endswith(Path(name).stem+'.png')]
    if len(matching)!=1:raise SystemExit('画像とmanifest.csvの写真名が対応しません。データセットを確認してください')
    points=[(float(r['x_scaled']),float(r['y_scaled']),r.get('target','?')) for r in rows if r['image']==matching[0] and r.get('uncertain','0') in ('0','False','false','')]
    if not points:raise SystemExit('manifest.csv から正解着弾点を取得できませんでした')
    centers=find_centers(raw)
    if len(centers)<len(points):
        print(f'注意: 黄色の中心を {len(centers)} 個のみ検出。正解着弾点は {len(points)} 個です。')
    if not centers:raise SystemExit('的の黄色い中心が見つかりません。色抽出条件が写真に合っていません')
    center_xy=np.array([(x,y) for x,y,_ in centers])
    dist=np.linalg.norm(center_xy[:,None,:]-center_xy[None,:,:],axis=2)
    dist+=np.eye(len(centers))*1e10
    nearest=float(dist.min()) if len(centers)>1 else min(W,H)*.35
    side=max(80,int(round(nearest*1.05)))
    dataset=[]
    doc=[]
    for k,(cx,cy,area) in enumerate(centers,1):
        in_this=[]
        for px,py,target in points:
            ix=int(np.argmin(np.hypot(center_xy[:,0]-px,center_xy[:,1]-py)))
            if ix==k-1:in_this.append((px,py,target))
        if not in_this:
            print(f'SKIP center #{k}: 正解着弾点なし');continue
        if len(in_this)>1:
            print(f'SKIP center #{k}: 正解着弾点が {len(in_this)} 件。V2は1的1点のみ対応');continue
        px,py,target=in_this[0]
        patch,(left,top)=crop_centered(raw,cx,cy,side)
        lx=(px-left)*args.size/side
        ly=(py-top)*args.size/side
        if not (0<=lx<args.size and 0<=ly<args.size):
            print(f'SKIP center #{k}: 正解着弾点が切り出し範囲外');continue
        resized=cv2.resize(patch,(args.size,args.size),interpolation=cv2.INTER_AREA)
        yy,xx=np.mgrid[:args.size,:args.size]
        gaussian=np.exp(-((xx-lx)**2+(yy-ly)**2)/(2*3.0**2)).astype('float32')
        gaussian/=gaussian.sum()
        dataset.append((resized,gaussian,(lx,ly)))
        doc.append({'center_index':k,'target_from_manifest':target,'center':[cx,cy],
                    'true_point':[px,py],'crop_top_left':[left,top],'crop_side':side})
    if not dataset:raise SystemExit('学習可能な的がありません。中心検出のプレビューを確認してください')
    out=args.dataset/'experiment_v2'
    out.mkdir(exist_ok=True)
    # Save geometry preview before training to make failure analysis possible.
    crop_preview=Image.new('RGB',(args.size*len(dataset),args.size))
    for i,(patch,_,(px,py)) in enumerate(dataset):
        img=Image.fromarray(patch)
        d=ImageDraw.Draw(img)
        d.line((px-8,py,px+8,py),fill='lime',width=2)
        d.line((px,py-8,px,py+8),fill='lime',width=2)
        crop_preview.paste(img,(args.size*i,0))
    crop_preview.save(out/'crops_and_truth.jpg',quality=93)
    (out/'crop_metadata.json').write_text(json.dumps(doc,ensure_ascii=False,indent=2),encoding='utf-8')
    device='cuda' if torch.cuda.is_available() else 'cpu'
    torch.manual_seed(42)
    net=TinyUNet().to(device)
    imgs=np.stack([d[0] for d in dataset]).astype('float32')/255
    targets=np.stack([d[1] for d in dataset]).astype('float32')
    x=torch.from_numpy(imgs.transpose(0,3,1,2).copy()).to(device)
    y=torch.from_numpy(targets.reshape(len(dataset),-1)).to(device)
    opt=torch.optim.Adam(net.parameters(),lr=args.lr)
    metrics=[]
    print('device=',device,'training crops=',len(dataset),'size=',args.size,'crop side=',side)
    for e in range(1,args.epochs+1):
        net.train();opt.zero_grad()
        logits=net(x).flatten(1)
        # A normalized spatial probability over every pixel prevents trivial all-black output.
        loss=-(y*F.log_softmax(logits,dim=1)).sum(dim=1).mean()
        loss.backward();opt.step()
        metrics.append((e,float(loss.item())))
        if e==1 or e%10==0 or e==args.epochs:print(f'epoch {e}/{args.epochs} loss={loss.item():.5f}')
    net.eval()
    with torch.no_grad():
        maps=F.softmax(net(x).flatten(1),dim=1).reshape(len(dataset),args.size,args.size).cpu().numpy()
    overlay=Image.new('RGB',(args.size*len(dataset),args.size))
    records=[]
    original_overlay=Image.fromarray(raw.copy())
    main_draw=ImageDraw.Draw(original_overlay)
    for i,(img,_,(tx,ty)) in enumerate(dataset):
        prob=maps[i]
        yy,xx=np.unravel_index(np.argmax(prob),prob.shape)
        scene=Image.fromarray(img)
        painter=ImageDraw.Draw(scene)
        painter.line((tx-7,ty,tx+7,ty),fill='lime',width=2)
        painter.line((tx,ty-7,tx,ty+7),fill='lime',width=2)
        painter.ellipse((xx-5,yy-5,xx+5,yy+5),outline='red',width=2)
        overlay.paste(scene,(i*args.size,0))
        meta=doc[i]
        orig_x=meta['crop_top_left'][0]+xx*side/args.size
        orig_y=meta['crop_top_left'][1]+yy*side/args.size
        err=float(np.hypot(xx-tx,yy-ty)*side/args.size)
        records.append({'center_index':meta['center_index'],'target':meta['target_from_manifest'],
                        'error_input_pixels':round(err,2),'prediction_xy':[round(orig_x,2),round(orig_y,2)],
                        'truth_xy':meta['true_point']})
        a,b=meta['true_point']
        main_draw.line((a-7,b,a+7,b),fill='lime',width=2)
        main_draw.line((a,b-7,a,b+7),fill='lime',width=2)
        main_draw.ellipse((orig_x-5,orig_y-5,orig_x+5,orig_y+5),outline='red',width=2)
    overlay.save(out/'prediction_crops.jpg',quality=95)
    original_overlay.save(out/'prediction_full.jpg',quality=94)
    with (out/'learning_curve.csv').open('w',newline='') as f:
        writer=csv.writer(f);writer.writerow(['epoch','training_loss']);writer.writerows(metrics)
    result={'training_photo':matching[0],'n_targets':len(dataset),
            'mean_error_input_pixels':round(sum(a['error_input_pixels'] for a in records)/len(records),2),
            'per_target':records,
            'warning':'Errors are measured ON THE TRAINING PHOTO, not an unseen photo.'}
    (out/'metrics.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
    torch.save({'model_state':net.state_dict(),'crop_size':args.size,'crop_pixel_width':side},out/'model.pth')
    print('結果:',out/'prediction_full.jpg')
    print('学習画像上の平均誤差:',result['mean_error_input_pixels'],'px (汎化性能ではありません)')

if __name__=='__main__':main()
