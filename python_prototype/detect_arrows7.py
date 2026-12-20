#!/usr/bin/env python3
"""V7 shaft-centerline prototype. Standalone, preserves V5 target fitting algorithms."""
import argparse
import csv
import math
from pathlib import Path
import cv2
import numpy as np

def find_targets(image):
    h, w = image.shape[:2]
    hsv = cv2.cvtColor(image, cv2.COLOR_BGR2HSV)
    mask = cv2.inRange(hsv, (85, 65, 45), (125, 255, 255))
    kernel = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (9, 9))
    mask = cv2.morphologyEx(mask, cv2.MORPH_CLOSE, kernel)
    contours, _ = cv2.findContours(mask, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
    results = []
    for contour in contours:
        area = cv2.contourArea(contour)
        if not 0.001 * w * h < area < 0.13 * w * h: continue
        if len(contour) < 5: continue
        (cx, cy), (d1, d2), _ = cv2.fitEllipse(contour)
        radius = (d1 + d2) / 4
        aspect = min(d1, d2) / max(d1, d2)
        expected = math.pi * radius * radius
        if aspect < 0.68 or not (0.42 < area / expected < 1.25): continue
        yellow = cv2.inRange(hsv, (15, 65, 55), (43, 255, 255))
        yy, xx = np.ogrid[max(0, int(cy-radius*.34)):min(h, int(cy+radius*.34)+1),
                          max(0, int(cx-radius*.34)):min(w, int(cx+radius*.34)+1)]
        if yy.size == 0 or xx.size == 0: continue
        disk = (xx-cx)**2 + (yy-cy)**2 <= (radius*.34)**2
        crop = yellow[yy.min():yy.max()+1, xx.min():xx.max()+1]
        if crop.shape != disk.shape or np.count_nonzero(crop[disk]) < 0.13 * np.count_nonzero(disk): continue
        results.append((float(cx), float(cy), float(radius)))
    results.sort(key=lambda p: p[2], reverse=True)
    unique = []
    for c in results:
        if all(math.hypot(c[0]-x, c[1]-y) > min(c[2], r)*0.7 for x, y, r in unique): unique.append(c)
    if unique:
        row_size = float(np.median([2*r for _, _, r in unique]))*.62
        unique.sort(key=lambda p: (round(p[1]/max(row_size,1)), p[0]))
    return unique

def refine_targets_three_colors(image, targets):
    hsv = cv2.cvtColor(image, cv2.COLOR_BGR2HSV)
    yellow = cv2.inRange(hsv, (15, 65, 55), (43, 255, 255)) > 0
    red = ((cv2.inRange(hsv, (165, 65, 55), (179, 255, 255)) > 0) |
           (cv2.inRange(hsv, (0, 80, 65), (9, 255, 255)) > 0))
    blue = cv2.inRange(hsv, (85, 65, 45), (125, 255, 255)) > 0
    masks = np.stack([yellow, red, blue])
    h, w = yellow.shape
    fractions = np.array([.15, .25, .32, .43, .52, .61, .68, .78, .85, .91])
    colors = np.array([0, 0, 0, 1, 1, 1, 1, 2, 2, 2])
    theta = np.linspace(0, 2*np.pi, 180, endpoint=False)
    cosine = np.cos(theta)[None, :]
    sine = np.sin(theta)[None, :]
    def score(x0, y0, radius, dx, dy, dr):
        radius2 = radius + dr
        sample_r = radius2 * fractions[:, None]
        xx = np.rint(x0+dx + sample_r*cosine).astype(np.int32)
        yy = np.rint(y0+dy + sample_r*sine).astype(np.int32)
        if xx.min() < 0 or yy.min() < 0 or xx.max() >= w or yy.max() >= h: return -1
        color_agreement = masks[colors[:, None], yy, xx].mean()
        return color_agreement - .000005*(dx*dx+dy*dy)
    refined = []
    for x, y, radius in targets:
        best = (-1, (0, 0, 0))
        for dy in range(-15, 16, 2):
            for dx in range(-15, 16, 2):
                for dr in range(-6, 7, 2):
                    value = score(x, y, radius, dx, dy, dr)
                    if value > best[0]: best = (value, (dx, dy, dr))
        dx0, dy0, dr0 = best[1]
        for dy in range(dy0-2, dy0+3):
            for dx in range(dx0-2, dx0+3):
                for dr in range(dr0-2, dr0+3):
                    if abs(dx)>16 or abs(dy)>16 or abs(dr)>8: continue
                    value = score(x, y, radius, dx, dy, dr)
                    if value > best[0]: best = (value, (dx, dy, dr))
        dx, dy, dr = best[1]
        refined.append((x+dx, y+dy, radius+dr))
    return refined

def fit_outer_blue_ellipse(image, target):
    cx, cy, radius = target
    fallback = ((cx, cy), (2 * radius, 2 * radius), 0.0)
    hsv = cv2.cvtColor(image, cv2.COLOR_BGR2HSV)
    blue = cv2.inRange(hsv, (85, 65, 45), (125, 255, 255))
    blue = cv2.morphologyEx(blue, cv2.MORPH_OPEN,
                            cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (3, 3)))
    n_angles = 360
    angles = np.linspace(0.0, 2.0 * np.pi, n_angles, endpoint=False)
    rr = np.arange(radius * 0.77, radius * 1.17, 1.0, dtype=np.float32)
    if len(rr) < 10: return fallback, 'fallback: target too small'
    cos_a, sin_a = np.cos(angles), np.sin(angles)
    map_x = (cx + cos_a[:, None] * rr[None, :]).astype(np.float32)
    map_y = (cy + sin_a[:, None] * rr[None, :]).astype(np.float32)
    sampled = cv2.remap(blue, map_x, map_y, interpolation=cv2.INTER_NEAREST,
                        borderMode=cv2.BORDER_CONSTANT) > 0
    n = sampled.shape[1]
    outer_radii = []
    valid_angles = []
    for k in range(n_angles):
        line = sampled[k]
        indexes = np.flatnonzero(line[:-2] & line[1:-1] & line[2:])
        if len(indexes) == 0: continue
        radial = float(rr[max(indexes) + 2])
        if radius * .84 <= radial <= radius * 1.145:
            valid_angles.append(angles[k])
            outer_radii.append(radial)
    if len(valid_angles) < n_angles * .52: return fallback, 'fallback: incomplete blue outer edge'
    a = np.asarray(valid_angles)
    r = np.asarray(outer_radii)
    X = np.column_stack([np.cos(a)**2, np.sin(a)**2, 2 * np.cos(a) * np.sin(a)])
    y = 1.0 / (r*r)
    keep = np.ones(len(y), dtype=bool)
    try:
        for _ in range(5):
            coeff = np.linalg.lstsq(X[keep], y[keep], rcond=None)[0]
            residual = y - X @ coeff
            median = np.median(residual[keep])
            mad = np.median(np.abs(residual[keep] - median))
            threshold = max(3.5 * 1.4826 * mad, 2.0 / radius**3)
            new_keep = np.abs(residual - median) <= threshold
            if np.count_nonzero(new_keep) < n_angles * .45: break
            keep = new_keep
        coeff = np.linalg.lstsq(X[keep], y[keep], rcond=None)[0]
        matrix = np.array([[coeff[0], coeff[2]], [coeff[2], coeff[1]]])
        eigvals, eigvecs = np.linalg.eigh(matrix)
        if np.any(eigvals <= 0): return fallback, 'fallback: invalid ellipse'
        axes = 1.0 / np.sqrt(eigvals)
        if min(axes) < radius*.83 or max(axes) > radius*1.16: return fallback, 'fallback: ellipse outside expected size'
        theta = np.degrees(np.arctan2(eigvecs[1, 0], eigvecs[0, 0]))
        ellipse = ((float(cx), float(cy)),
                   (float(2 * axes[0]), float(2 * axes[1])), float(theta))
        return ellipse, 'blue outer edge fit'
    except np.linalg.LinAlgError:
        return fallback, 'fallback: fit failed'

def arrow_candidates(image, target):
    cx, cy, radius = target
    h, w = image.shape[:2]
    margin = int(max(90, radius * 2.5))
    x0, x1 = max(0, int(cx)-margin), min(w, int(cx)+margin)
    y0, y1 = max(0, int(cy)-margin), min(h, int(cy)+margin)
    roi = image[y0:y1, x0:x1]
    gray = cv2.cvtColor(roi, cv2.COLOR_BGR2GRAY)
    blurred = cv2.GaussianBlur(gray, (5, 5), 0)
    edges = cv2.Canny(blurred, 40, 120)
    lines = cv2.HoughLinesP(edges, 1, np.pi/360, threshold=20,
                            minLineLength=max(25, int(radius * 0.40)),
                            maxLineGap=max(12, int(radius * 0.15)))
    if lines is None: return []
    result = []
    for coords in np.asarray(lines).reshape(-1, 4):
        x_a, y_a, x_b, y_b = [float(v) for v in coords]
        ax, ay, bx, by = x_a+x0, y_a+y0, x_b+x0, y_b+y0
        vx, vy = bx-ax, by-ay
        length = math.hypot(vx, vy)
        if length < radius * 0.35: continue
        ux, uy = vx / length, vy / length
        perp = abs((cx - ax) * uy - (cy - ay) * ux)
        d_a = math.hypot(ax - cx, ay - cy)
        d_b = math.hypot(bx - cx, by - cy)
        if perp > radius * 0.22: continue
        if max(d_a, d_b) < radius * 0.75: continue
        if min(d_a, d_b) > radius * 1.10: continue
        ext_reach = max(d_a, d_b) / radius
        quality = (length / radius) * 2.0 + ext_reach - 3.5 * (perp / radius)
        if quality > 0: result.append((quality, (ax, ay, bx, by), perp, length))
    result.sort(key=lambda v:v[0],reverse=True)
    return result

def edge_line_fit(image, target, line):
    """Propose parallel shift to midpoint of opposite shaft boundaries.

    Returns diagnostic values, uses original line when evidence is insufficient.
    This does not detect the impact point.
    """
    x1, y1, x2, y2 = map(float, line)
    cx, cy, radius = target
    vx, vy = x2-x1, y2-y1
    length = math.hypot(vx, vy)
    result = {'line': line, 'accepted': False, 'shift': 0.0, 'width_px': 0.0,
              'edge_strength': 0.0, 'support': 0.0, 'samples': 0}
    if length < 25:
        return result
    nx, ny = -vy/length, vx/length
    h, w = image.shape[:2]
    ts = np.linspace(.06, .94, max(30, int(length)))
    xs = x1 + vx*ts
    ys = y1 + vy*ts
    # Evaluate outside of printed rings to avoid scoring circle edges as shafts.
    keep = ((xs-cx)**2+(ys-cy)**2 > (radius*1.07)**2)
    keep &= (xs>14)&(xs<w-14)&(ys>14)&(ys<h-14)
    xs, ys = xs[keep], ys[keep]
    result['samples'] = len(xs)
    if len(xs) < 18:
        return result
    gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
    gray = cv2.GaussianBlur(gray, (3,3), 0)
    gx = cv2.Sobel(gray, cv2.CV_32F, 1, 0, ksize=3)
    gy = cv2.Sobel(gray, cv2.CV_32F, 0, 1, ksize=3)
    gn = nx*gx + ny*gy
    # Sample signed gradient across the shaft, in the local normal direction.
    offsets = np.arange(-9, 10, 0.5, dtype=np.float32)
    mx = (xs[None,:]+nx*offsets[:,None]).astype(np.float32)
    my = (ys[None,:]+ny*offsets[:,None]).astype(np.float32)
    profiles = cv2.remap(gn, mx, my, cv2.INTER_LINEAR,
                          borderMode=cv2.BORDER_CONSTANT)
    best = None
    # Centers are allowed to move only a few pixels; width is 2..10 px.
    for shift in np.arange(-4, 4.1, 0.5):
        for half_width in np.arange(1.5, 5.1, 0.5):
            i = int(round((shift-half_width+9)/.5))
            j = int(round((shift+half_width+9)/.5))
            a, b = profiles[i], profiles[j]
            # Opposite slopes: the two edges of a bright or dark shaft.
            positive = np.minimum(np.maximum(a,0), np.maximum(-b,0))
            negative = np.minimum(np.maximum(-a,0), np.maximum(b,0))
            paired = np.maximum(positive, negative)
            strength = float(np.mean(np.minimum(paired,250)))
            support = float(np.mean(paired>35))
            quality = strength * (0.5+0.5*support) - 2.5*abs(shift)
            if best is None or quality>best[0]:
                best = (quality, shift, half_width, strength, support)
    if best is None:
        return result
    _, shift, hw, strength, support = best
    result.update(shift=float(shift), width_px=float(2*hw),
                  edge_strength=float(strength),support=float(support))
    # Conservative gate: do not move the centre unless both borders are convincing.
    if strength >= 55 and support >= .45:
        result['accepted'] = True
        result['line'] = (x1+nx*shift,y1+ny*shift,x2+nx*shift,y2+ny*shift)
    return result



def estimate_impact(target, line):
    cx, cy, _ = target
    ax, ay, bx, by=line
    vx, vy=bx-ax,by-ay
    norm2=vx*vx+vy*vy
    if norm2<1e-10:return None
    t=((cx-ax)*vx+(cy-ay)*vy)/norm2
    return ax+t*vx,ay+t*vy

def process(image_path,output_path,csv_path,debug_path,candidates_path,centerline_path):
    original=cv2.imread(str(image_path))
    if original is None:raise FileNotFoundError(str(image_path))
    h,w=original.shape[:2]
    scale=min(1.,1200/max(h,w))
    image=cv2.resize(original,None,fx=scale,fy=scale,interpolation=cv2.INTER_AREA) if scale!=1 else original.copy()
    targets=refine_targets_three_colors(image,find_targets(image))
    result=image.copy()
    debug=image.copy()
    rows=[];candidate_rows=[];center_rows=[]
    for idx,target in enumerate(targets,1):
        cx,cy,r=target
        ellipse,status=fit_outer_blue_ellipse(image,target)
        for vis in (result,debug):
            cv2.ellipse(vis,ellipse,(255,180,0),2)
            cv2.drawMarker(vis,(round(cx),round(cy)),(0,255,0),cv2.MARKER_CROSS,16,2)
            pt=(round(cx-r),round(cy-r-8))
            cv2.putText(vis,f'T{idx}',pt,cv2.FONT_HERSHEY_SIMPLEX,.7,(0,0,0),4,cv2.LINE_AA)
            cv2.putText(vis,f'T{idx}',pt,cv2.FONT_HERSHEY_SIMPLEX,.7,(255,255,255),2,cv2.LINE_AA)
        candidates=arrow_candidates(image,target)
        # Use V3/V5 ranking. Do not silently replace good candidates.
        distinct=[]
        for cand in candidates:
            a=cand[1]; vx=a[2]-a[0];vy=a[3]-a[1]
            angle=math.atan2(vy,vx)
            is_duplicate=False
            for prev in distinct:
                b=prev[1];wx=b[2]-b[0];wy=b[3]-b[1]
                # Same physical line: axes near parallel and small separation.
                dtheta=abs(math.atan2(math.sin(angle-math.atan2(wy,wx)),
                                      math.cos(angle-math.atan2(wy,wx))))
                dtheta=min(dtheta,math.pi-dtheta)
                vlen=math.hypot(wx,wy)
                offset=abs(wx*(a[1]-b[1])-wy*(a[0]-b[0]))/max(1.,vlen)
                if dtheta<.05 and offset<6:
                    is_duplicate=True;break
            if not is_duplicate:distinct.append(cand)
            if len(distinct)>=3:break
        for rank,cand in enumerate(distinct,1):
            color=[(0,255,255),(0,160,255),(210,90,210)][rank-1]
            a=cand[1];cv2.line(debug,(round(a[0]),round(a[1])),(round(a[2]),round(a[3])),color,2)
            candidate_rows.append({'target':idx,'rank':rank,'base_score':round(cand[0],4),
                'length_px':round(cand[3],2),'distance_to_center_px':round(cand[2],2),
                'x1':round(a[0]/scale,2),'y1':round(a[1]/scale,2),
                'x2':round(a[2]/scale,2),'y2':round(a[3]/scale,2)})
        row={'target':idx,'center_x':round(cx/scale,1),'center_y':round(cy/scale,1),
             'radius_px':round(r/scale,1),'outer_major_diameter_px':round(max(ellipse[1])/scale,1),
             'outer_minor_diameter_px':round(min(ellipse[1])/scale,1),
             'outer_ellipse_angle_deg':round(ellipse[2],1),'ellipse_status':status,
             'impact_x':'','impact_y':'','estimated_score':'',
             'status':'no shaft line candidate'}
        if candidates:
            base_line=candidates[0][1]
            refined=edge_line_fit(image,target,base_line)
            line=refined['line']
            cv2.line(result,(round(line[0]),round(line[1])),(round(line[2]),round(line[3])),(0,255,255),2)
            impact=estimate_impact(target,line)
            if impact:
                cv2.circle(result,(round(impact[0]),round(impact[1])),5,(0,0,255),-1)
                row.update(impact_x=round(impact[0]/scale,1),impact_y=round(impact[1]/scale,1),
                           status='shaft line detected; legacy impact estimate')
            center_rows.append({'target':idx,'accepted':int(refined['accepted']),
                                'shift_px':round(refined['shift'],2),
                                'estimated_width_px':round(refined['width_px'],2),
                                'edge_strength':round(refined['edge_strength'],2),
                                'pair_support':round(refined['support'],3),
                                'samples':refined['samples']})
        rows.append(row)
    for path,canvas in [(output_path,result),(debug_path,debug)]:
        path.parent.mkdir(parents=True,exist_ok=True)
        if not cv2.imwrite(str(path),canvas):raise RuntimeError(f'Cannot write {path}')
    def save_csv(path,records,headers):
        path.parent.mkdir(parents=True,exist_ok=True)
        with path.open('w',newline='',encoding='utf-8-sig') as f:
            writer=csv.DictWriter(f,fieldnames=headers)
            writer.writeheader();writer.writerows(records)
    save_csv(csv_path,rows,list(rows[0]) if rows else ['target','center_x','center_y','status'])
    save_csv(candidates_path,candidate_rows,list(candidate_rows[0]) if candidate_rows else ['target','rank'])
    save_csv(centerline_path,center_rows,list(center_rows[0]) if center_rows else ['target','accepted'])
    print('Targets:',len(targets))
    print('Shaft candidates:',len(center_rows))
    print('Accepted centerline refinements:',sum(row['accepted'] for row in center_rows))
    print('Result:',output_path)
    print('Debug:',debug_path)
    print('CSV:',csv_path)
    print('Candidates CSV:',candidates_path)
    print('Centerline CSV:',centerline_path)

def main():
    parser=argparse.ArgumentParser(description='Archery shaft centerline V7 standalone')
    parser.add_argument('--image',type=Path,default=Path('Test.jpg'))
    parser.add_argument('--output',type=Path,default=Path('output7.jpg'))
    parser.add_argument('--csv',type=Path,default=None)
    args=parser.parse_args()
    out=args.output
    process(args.image,out,args.csv or out.with_name('detected_points7.csv'),
            out.with_name(out.stem+'_debug'+out.suffix),
            out.with_name(out.stem+'_candidates.csv'),
            out.with_name(out.stem+'_centerline.csv'))

if __name__=='__main__':main()
