#!/usr/bin/env python3
"""Train TinyUNet on all labeled target crops; compatible with infer_impacts_multi.py."""
import argparse, csv, json
from pathlib import Path
import numpy as np
import torch
from torch.nn import functional as F
from train_impacts_v2 import TinyUNet
from cross_validate_impacts import get_examples

def main():
    a=argparse.ArgumentParser()
    a.add_argument('--dataset',type=Path,default=Path('impact_dataset'))
    a.add_argument('--epochs',type=int,default=60)
    a.add_argument('--size',type=int,default=160)
    a.add_argument('--lr',type=float,default=.001)
    args=a.parse_args()
    if not 1<=args.epochs<=1000:a.error('epochs must be 1..1000')
    if args.size not in (128,160,192,224):a.error('size must be 128 / 160 / 192 / 224')
    examples=get_examples(args.dataset,args.size)
    if not examples:raise SystemExit('学習可能な正解データがありません（1的1矢のみ対応）。')
    print('Training on',len(examples),'labeled target crops from',len(set(e['photo'] for e in examples)),'photos')
    device='cuda' if torch.cuda.is_available() else 'cpu'
    torch.manual_seed(42)
    net=TinyUNet().to(device)
    optimizer=torch.optim.Adam(net.parameters(),lr=args.lr)
    X=torch.from_numpy(np.stack([e['img'] for e in examples]).astype('float32').transpose(0,3,1,2).copy()/255.)
    Y=torch.from_numpy(np.stack([e['label'] for e in examples]).reshape(len(examples),-1).copy())
    curves=[]
    for epoch in range(1,args.epochs+1):
        net.train();value=0.0
        index=torch.randperm(len(examples))
        for start in range(0,len(examples),8):
            idx=index[start:start+8]
            xb=X[idx].to(device);yb=Y[idx].to(device)
            optimizer.zero_grad()
            loss=-(yb*F.log_softmax(net(xb).flatten(1),dim=1)).sum(dim=1).mean()
            loss.backward();optimizer.step()
            value+=float(loss.item())*len(idx)
        value/=len(examples)
        curves.append((epoch,value))
        if epoch==1 or epoch%10==0 or epoch==args.epochs:
            print(f'epoch {epoch}/{args.epochs} loss {value:.5f}',flush=True)
    out=args.dataset/'experiment_v2'
    out.mkdir(parents=True,exist_ok=True)
    # byte-compatible with V2 checkpoint format; dynamic crop side is handled by infer_impacts_multi.py
    torch.save({'model_state':net.cpu().state_dict(),'crop_size':args.size,'crop_pixel_width':int(np.median([e['scale']*args.size for e in examples]))},out/'model.pth')
    with (out/'learning_curve.csv').open('w',newline='',encoding='utf-8-sig') as f:
        w=csv.writer(f);w.writerow(['epoch','training_loss']);w.writerows(curves)
    (out/'train_summary.json').write_text(json.dumps({'labeled_photos':len(set(e['photo'] for e in examples)),'labeled_targets':len(examples),'training_loss_final':curves[-1][1], 'note':'Training loss is not a validation metric.'},ensure_ascii=False,indent=2),encoding='utf-8')
    print('Wrote',out/'model.pth')
if __name__=='__main__':main()
