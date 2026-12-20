#!/usr/bin/env python3
"""Convert manual impact annotations into heatmap-supervision data.

Usage: python prepare_impact_dataset.py --folder "C:\\photos" --size 1024
Requires Pillow, numpy. Does not train a model or fabricate labels.
"""
import argparse
import csv
import json
import math
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageOps


def prepare(folder: Path, size: int = 1024, sigma: float = 4.0):
    labels_path = folder / 'impact_annotations.json'
    if not labels_path.exists():
        raise FileNotFoundError(f'注釈データがありません: {labels_path}')
    doc = json.loads(labels_path.read_text(encoding='utf-8'))
    if not isinstance(doc, dict) or not isinstance(doc.get('images'), dict):
        raise ValueError('JSONのimagesに画像別の注釈データが見つかりません。実ファイルを確認して形式の調整が必要です')
    dest = folder / 'impact_dataset'
    for sub in ('images', 'heatmaps', 'previews'):
        (dest / sub).mkdir(parents=True, exist_ok=True)
    rows = []
    n_imgs = 0
    for image_name, record in doc['images'].items():
        src = folder / image_name
        if not src.is_file():
            print(f'SKIP: 画像が見つかりません: {image_name}')
            continue
        points = record.get('points', [])
        if not points:
            print(f'SKIP: 着弾点が未登録です: {image_name}')
            continue
        with Image.open(src) as original:
            im = ImageOps.exif_transpose(original).convert('RGB')
        W, H = im.size
        if record.get('width') is not None and record.get('height') is not None and (W, H) != (record['width'], record['height']):
            raise ValueError(f'注釈と画像のサイズが一致しません: {image_name}')
        scale = min(1.0, size / max(W, H))
        w, h = max(1, round(W * scale)), max(1, round(H * scale))
        scaled = im.resize((w, h), Image.Resampling.LANCZOS)
        sx, sy = w / W, h / H
        heat = np.zeros((h, w), dtype=np.float32)
        overlay = scaled.copy()
        paint = ImageDraw.Draw(overlay)
        length = max(1, round(10 * max(w, h) / 1024))
        good = 0
        for p in points:
            if p.get('uncertain', False):
                print(f'SKIP: 要確認の着弾点: {image_name} id={p.get("id")}')
                continue
            x, y = float(p['x']), float(p['y'])
            tgt = int(str(p['target']).removeprefix('T'))
            if not (math.isfinite(x) and math.isfinite(y) and 0 <= x < W and 0 <= y < H and 1 <= tgt <= 6):
                print(f'SKIP: 無効な座標または的番号: {image_name} id={p.get("id")}')
                continue
            xx, yy = x * sx, y * sy
            xmin, xmax = max(0, int(xx-4*sigma)), min(w, int(xx+4*sigma)+1)
            ymin, ymax = max(0, int(yy-4*sigma)), min(h, int(yy+4*sigma)+1)
            gy, gx = np.ogrid[ymin:ymax, xmin:xmax]
            patch = np.exp(-((gx-xx)**2+(gy-yy)**2)/(2*sigma*sigma))
            heat[ymin:ymax, xmin:xmax] = np.maximum(heat[ymin:ymax, xmin:xmax], patch)
            ix, iy = round(xx), round(yy)
            paint.ellipse((ix-5,iy-5,ix+5,iy+5), outline='lime', width=2)
            paint.line((ix-length,iy,ix+length,iy), fill='lime', width=2)
            paint.line((ix,iy-length,ix,iy+length), fill='lime', width=2)
            paint.text((ix+8,iy-18), f'T{tgt}', fill='lime', stroke_width=2, stroke_fill='black')
            rows.append([image_name, p.get('id',good+1), tgt, round(x,2), round(y,2), round(xx,3), round(yy,3), w, h, 0])
            good += 1
        if not good:
            print(f'SKIP: 利用可能な着弾点がありません: {image_name}')
            continue
        # Unique names avoid collisions across jpg/png with the same stem.
        slug = f'{n_imgs:04d}_{src.stem}'
        fname = slug+'.png'
        scaled.save(dest/'images'/fname)
        Image.fromarray(np.uint8(np.clip(heat*255,0,255)), mode='L').save(dest/'heatmaps'/fname)
        overlay.save(dest/'previews'/fname)
        n_imgs += 1
        print(f'OK: {image_name}: {good} labels -> {w}x{h}')
    with (dest/'manifest.csv').open('w',newline='',encoding='utf-8-sig') as f:
        writer=csv.writer(f)
        writer.writerow(['image','point_id','target','x_original','y_original','x_scaled','y_scaled','image_width','image_height','uncertain'])
        writer.writerows(rows)
    print(f'Completed: {n_imgs} images, {len(rows)} points. Output: {dest}')
    return n_imgs, len(rows)


def main():
    p=argparse.ArgumentParser(description='Prepare heatmap labels from manual archery impact annotations')
    p.add_argument('--folder', type=Path, required=True, help='Folder containing photos and impact_annotations.json')
    p.add_argument('--size', type=int, default=1024, help='Maximum image edge in output pixels (default 1024)')
    p.add_argument('--sigma', type=float, default=4.0, help='Gaussian target width in output pixels (default 4)')
    args=p.parse_args()
    if not 128 <= args.size <= 4096: p.error('--size is valid between 128 and 4096')
    if not (0.5 <= args.sigma <= 50):p.error('--sigma is valid between 0.5 and 50')
    prepare(args.folder,args.size,args.sigma)

if __name__=='__main__':
    main()
