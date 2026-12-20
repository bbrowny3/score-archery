#!/usr/bin/env python3
"""detect_arrows3.py - Archery Target & Arrow Shaft Detection Pipeline

Strategy-Driven Refinement (Approach 1):
① Extract blue target regions (HSV color extraction)
② Detect target outer perimeter (Contour detection & Ellipse fitting)
③ Calculate target center coordinates (Ellipse center marked with green '+')
④ Detect lines around targets (Canny + HoughLinesP with expanded ROI margin)
⑤ Select lines corresponding to arrow shafts (Yellow lines via strict origin & length filtering)
⑥ Estimate arrow impact coordinates (Red dots via geometric projection)
⑦ Output results to preview image and CSV file
"""

import argparse
import csv
import math
from pathlib import Path

import cv2
import numpy as np


def find_targets(image):
    """Step ①-③: Detect blue target rings and estimate centers and radii."""
    h, w = image.shape[:2]
    hsv = cv2.cvtColor(image, cv2.COLOR_BGR2HSV)
    mask = cv2.inRange(hsv, (85, 65, 45), (125, 255, 255))
    kernel = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (9, 9))
    mask = cv2.morphologyEx(mask, cv2.MORPH_CLOSE, kernel)
    contours, _ = cv2.findContours(mask, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
    results = []
    for contour in contours:
        area = cv2.contourArea(contour)
        if not 0.001 * w * h < area < 0.13 * w * h:
            continue
        if len(contour) < 5:
            continue
        (cx, cy), (d1, d2), _ = cv2.fitEllipse(contour)
        radius = (d1 + d2) / 4
        aspect = min(d1, d2) / max(d1, d2)
        expected = math.pi * radius * radius
        if aspect < 0.68 or not (0.42 < area / expected < 1.25):
            continue
        yellow = cv2.inRange(hsv, (15, 65, 55), (43, 255, 255))
        yy, xx = np.ogrid[max(0, int(cy-radius*.34)):min(h, int(cy+radius*.34)+1),
                          max(0, int(cx-radius*.34)):min(w, int(cx+radius*.34)+1)]
        if yy.size == 0 or xx.size == 0:
            continue
        disk = (xx-cx)**2 + (yy-cy)**2 <= (radius*.34)**2
        crop = yellow[yy.min():yy.max()+1, xx.min():xx.max()+1]
        if crop.shape != disk.shape or np.count_nonzero(crop[disk]) < 0.13 * np.count_nonzero(disk):
            continue
        results.append((float(cx), float(cy), float(radius)))

    results.sort(key=lambda p: p[2], reverse=True)
    unique = []
    for c in results:
        if all(math.hypot(c[0]-x, c[1]-y) > min(c[2], r)*0.7 for x, y, r in unique):
            unique.append(c)

    if unique:
        row_size = float(np.median([2*r for _, _, r in unique]))*.62
        unique.sort(key=lambda p: (round(p[1]/max(row_size,1)), p[0]))
    return unique


def refine_targets_three_colors(image, targets):
    """Refine target centers using concentric yellow/red/blue bands."""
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
        if xx.min() < 0 or yy.min() < 0 or xx.max() >= w or yy.max() >= h:
            return -1
        color_agreement = masks[colors[:, None], yy, xx].mean()
        return color_agreement - .000005*(dx*dx+dy*dy)

    refined = []
    for x, y, radius in targets:
        best = (-1, (0, 0, 0))
        for dy in range(-15, 16, 2):
            for dx in range(-15, 16, 2):
                for dr in range(-6, 7, 2):
                    value = score(x, y, radius, dx, dy, dr)
                    if value > best[0]:
                        best = (value, (dx, dy, dr))
        dx0, dy0, dr0 = best[1]
        for dy in range(dy0-2, dy0+3):
            for dx in range(dx0-2, dx0+3):
                for dr in range(dr0-2, dr0+3):
                    if abs(dx)>16 or abs(dy)>16 or abs(dr)>8:
                        continue
                    value = score(x, y, radius, dx, dy, dr)
                    if value > best[0]:
                        best = (value, (dx, dy, dr))
        dx, dy, dr = best[1]
        refined.append((x+dx, y+dy, radius+dr))
    return refined


def fit_outer_blue_ellipse(image, target):
    """Fit blue outer ellipse."""
    cx, cy, radius = target
    fallback = ((cx, cy), (2 * radius, 2 * radius), 0.0)
    hsv = cv2.cvtColor(image, cv2.COLOR_BGR2HSV)
    blue = cv2.inRange(hsv, (85, 65, 45), (125, 255, 255))
    blue = cv2.morphologyEx(blue, cv2.MORPH_OPEN,
                            cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (3, 3)))
    n_angles = 360
    angles = np.linspace(0.0, 2.0 * np.pi, n_angles, endpoint=False)
    rr = np.arange(radius * 0.77, radius * 1.17, 1.0, dtype=np.float32)
    if len(rr) < 10:
        return fallback, 'fallback: target too small'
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
        if len(indexes) == 0:
            continue
        radial = float(rr[max(indexes) + 2])
        if radius * .84 <= radial <= radius * 1.145:
            valid_angles.append(angles[k])
            outer_radii.append(radial)
    if len(valid_angles) < n_angles * .52:
        return fallback, 'fallback: incomplete blue outer edge'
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
            if np.count_nonzero(new_keep) < n_angles * .45:
                break
            keep = new_keep
        coeff = np.linalg.lstsq(X[keep], y[keep], rcond=None)[0]
        matrix = np.array([[coeff[0], coeff[2]], [coeff[2], coeff[1]]])
        eigvals, eigvecs = np.linalg.eigh(matrix)
        if np.any(eigvals <= 0):
            return fallback, 'fallback: invalid ellipse'
        axes = 1.0 / np.sqrt(eigvals)
        if min(axes) < radius*.83 or max(axes) > radius*1.16:
            return fallback, 'fallback: ellipse outside expected size'
        theta = np.degrees(np.arctan2(eigvecs[1, 0], eigvecs[0, 0]))
        ellipse = ((float(cx), float(cy)),
                   (float(2 * axes[0]), float(2 * axes[1])), float(theta))
        return ellipse, 'blue outer edge fit'
    except np.linalg.LinAlgError:
        return fallback, 'fallback: fit failed'


def arrow_candidates(image, target):
    """Step ④ & ⑤: Strategy 1 Refinement - Filter for long external lines originating outside target face."""
    cx, cy, radius = target
    h, w = image.shape[:2]

    # Expanded margin (2.5x radius) to capture long shafts originating far outside the target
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
    if lines is None:
        return []

    result = []
    for coords in np.asarray(lines).reshape(-1, 4):
        x_a, y_a, x_b, y_b = [float(v) for v in coords]
        ax, ay, bx, by = x_a+x0, y_a+y0, x_b+x0, y_b+y0
        vx, vy = bx-ax, by-ay
        length = math.hypot(vx, vy)

        if length < radius * 0.35:
            continue
        ux, uy = vx / length, vy / length

        # Perpendicular distance from target center (cx, cy) to candidate line
        perp = abs((cx - ax) * uy - (cy - ay) * ux)
        d_a = math.hypot(ax - cx, ay - cy)
        d_b = math.hypot(bx - cx, by - cy)

        # 1. Line must point radially towards target center
        if perp > radius * 0.22:
            continue

        # 2. Strategy 1 Core Filter: Line MUST originate OUTSIDE or near the outer ring (d > 0.75 * radius)
        # This completely eliminates internal noise lines inside the target face (like T1's vertical edge!)
        if max(d_a, d_b) < radius * 0.75:
            continue

        # 3. Line MUST extend inside or reach near the target face area
        if min(d_a, d_b) > radius * 1.10:
            continue

        # Strategy 1 Quality Score: Give massive weight to long lines extending far outside
        ext_reach = max(d_a, d_b) / radius
        quality = (length / radius) * 2.0 + ext_reach - 3.5 * (perp / radius)

        if quality > 0:
            result.append((quality, (ax, ay, bx, by), perp, length))

    result.sort(key=lambda v: v[0], reverse=True)
    return result


def paired_edge_evidence(gradx, grady, line, target):
    """Heuristic score [0,1] for two approximately parallel edges around a shaft.

    Check only outside the face where target rings do not dominate.
    Returns 0 when there is too little measurable evidence.
    """
    ax, ay, bx, by = line
    cx, cy, r = target
    dx, dy = bx-ax, by-ay
    length = math.hypot(dx, dy)
    if length < 1:
        return 0.0
    ux, uy = dx/length, dy/length
    nx, ny = -uy, ux
    t = np.linspace(0.05, 0.95, max(24, int(length / 2)))
    x = ax + t*dx
    y = ay + t*dy
    outside = (x-cx)**2+(y-cy)**2 > (r*1.05)**2
    x, y = x[outside],y[outside]
    if len(x) < 12:
        return 0.0
    # Normal-gradient response. Sample both sides across several plausible widths.
    g = np.abs(gradx*nx + grady*ny)
    response = []
    for d in range(1, 9):
        left = cv2.remap(g, (x+nx*d).astype(np.float32).reshape(1,-1),
                         (y+ny*d).astype(np.float32).reshape(1,-1),cv2.INTER_LINEAR,
                         borderMode=cv2.BORDER_CONSTANT).ravel()
        right = cv2.remap(g, (x-nx*d).astype(np.float32).reshape(1,-1),
                          (y-ny*d).astype(np.float32).reshape(1,-1),cv2.INTER_LINEAR,
                          borderMode=cv2.BORDER_CONSTANT).ravel()
        response.append((left,right))
    # Both gradients must be visible simultaneously at approximately fixed offsets.
    strengths = []
    for left,right in response:
        strengths.append(float(np.mean(np.minimum(left,right))))
    strongest = max(strengths)
    # Sobel magnitude depends on contrast; this is advisory, not a probability.
    return float(np.clip(strongest/190., 0., 1.))


def rank_shafts(image, target, candidates, edge_weight=0.35):
    """Preserve original candidate generation, add bounded pair-edge evidence."""
    if not candidates:
        return []
    gray=cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
    gray=cv2.GaussianBlur(gray,(3,3),0)
    gx=cv2.Sobel(gray,cv2.CV_32F,1,0,ksize=3)
    gy=cv2.Sobel(gray,cv2.CV_32F,0,1,ksize=3)
    rows=[]
    for base_score, line, perp, length in candidates:
        edge=paired_edge_evidence(gx,gy,line,target)
        combined=float(base_score + edge_weight*edge)
        rows.append(dict(score=combined,base=float(base_score),edge=edge,
                         line=line,perp=float(perp),length=float(length)))
    rows.sort(key=lambda row:row['score'], reverse=True)
    return rows


def distinct_candidates(ranked, limit=3):
    """For display, suppress near-duplicates of the same physical line."""
    chosen=[]
    for c in ranked:
        ax,ay,bx,by=c['line']
        v=np.array([bx-ax,by-ay],dtype=float)
        v/=max(np.linalg.norm(v),1e-9)
        duplicate=False
        for prev in chosen:
            px,py,qx,qy=prev['line']
            u=np.array([qx-px,qy-py],dtype=float)
            u/=max(np.linalg.norm(u),1e-9)
            dist=abs(u[0]*(ay-py)-u[1]*(ax-px))
            if abs(u[0]*v[1]-u[1]*v[0])<0.055 and dist<5:
                duplicate=True
                break
        if not duplicate:
            chosen.append(c)
            if len(chosen)>=limit:
                break
    return chosen


def estimate_impact(target, candidates):
    """Step ⑥: Estimate arrow impact coordinates (Red dot) via closest point on shaft line."""
    if not candidates:
        return None
    cx, cy, r = target
    best = candidates[0]
    _, (ax, ay, bx, by), perp, length = best
    vx, vy = bx - ax, by - ay
    norm2 = vx * vx + vy * vy
    if norm2 <= 0:
        return None
    t = ((cx - ax) * vx + (cy - ay) * vy) / norm2
    px, py = ax + t * vx, ay + t * vy
    return (px, py, min(1.0, max(0.0, best[0] / 2.0)), (ax, ay, bx, by))


def process(image_path, out_path, csv_path, debug_path=None, candidates_csv=None, edge_weight=0.35):
    """Step ⑦: Output preview image and CSV results."""
    image = cv2.imread(str(image_path))
    if image is None:
        raise FileNotFoundError(f'Cannot read image: {image_path}')
    height, width = image.shape[:2]
    scale = min(1.0, 1200 / max(height, width))
    if scale != 1.0:
        working = cv2.resize(image, None, fx=scale, fy=scale, interpolation=cv2.INTER_AREA)
    else:
        working = image.copy()

    targets = refine_targets_three_colors(working, find_targets(working))
    annotated = working.copy()
    debug_image = working.copy()
    candidate_rows = []
    records = []

    for i, target in enumerate(targets, 1):
        cx, cy, r = target
        center = (round(cx), round(cy))

        ellipse, ellipse_status = fit_outer_blue_ellipse(working, target)
        cv2.ellipse(annotated, ellipse, (255, 180, 0), 2)
        cv2.drawMarker(annotated, center, (0, 255, 0), cv2.MARKER_CROSS, 16, 2)

        candidates = arrow_candidates(working, target)
        ranked = rank_shafts(working, target, candidates, edge_weight)
        unique = distinct_candidates(ranked,3)
        # Draw the top three physically distinguishable candidates on the debug image.
        # Rank-1 yellow, rank-2 orange, rank-3 purple.
        debug_colors = [(0,255,255),(0,160,255),(220,70,220)]
        for rank, item in enumerate(unique,1):
            ax,ay,bx,by=item['line']
            cv2.line(debug_image,(round(ax),round(ay)),(round(bx),round(by)),
                     debug_colors[rank-1],2)
            mx,my=round((ax+bx)/2),round((ay+by)/2)
            cv2.putText(debug_image,f'T{i} R{rank}',(mx+3,my-3),
                        cv2.FONT_HERSHEY_SIMPLEX,.4,debug_colors[rank-1],1,cv2.LINE_AA)
            candidate_rows.append({'target':i,'rank':rank,
                'base_score':round(item['base'],3),'edge_2side':round(item['edge'],3),
                'combined_score':round(item['score'],3),
                'x1':round(ax/scale,1),'y1':round(ay/scale,1),
                'x2':round(bx/scale,1),'y2':round(by/scale,1)})
        reranked = [(item['score'],item['line'],item['perp'],item['length']) for item in ranked]
        estimate = estimate_impact(target, reranked)

        row = {
            'target': i,
            'center_x': round(cx / scale, 1),
            'center_y': round(cy / scale, 1),
            'radius_px': round(r / scale, 1),
            'outer_major_diameter_px': round(max(ellipse[1]) / scale, 1),
            'outer_minor_diameter_px': round(min(ellipse[1]) / scale, 1),
            'outer_ellipse_angle_deg': round(ellipse[2], 1),
            'ellipse_status': ellipse_status,
            'impact_x': '',
            'impact_y': '',
            'shaft_line_confidence': '',
            'estimated_score': '',
            'status': 'no shaft line candidate'
        }

        if estimate:
            px, py, conf, (ax, ay, bx, by) = estimate
            cv2.line(annotated, (round(ax), round(ay)), (round(bx), round(by)), (0, 255, 255), 2)
            cv2.circle(annotated, (round(px), round(py)), 5, (0, 0, 255), -1)
            row.update(
                impact_x=round(px / scale, 1),
                impact_y=round(py / scale, 1),
                shaft_line_confidence=round(conf, 2),
                status='shaft line detected; impact estimated'
            )

        cv2.putText(annotated, f'T{i}', (round(cx - r), round(cy - r - 8)),
                    cv2.FONT_HERSHEY_SIMPLEX, .7, (0, 0, 0), 4, cv2.LINE_AA)
        cv2.putText(annotated, f'T{i}', (round(cx - r), round(cy - r - 8)),
                    cv2.FONT_HERSHEY_SIMPLEX, .7, (255, 255, 255), 2, cv2.LINE_AA)
        records.append(row)

    out_path.parent.mkdir(parents=True, exist_ok=True)
    csv_path.parent.mkdir(parents=True, exist_ok=True)

    if not cv2.imwrite(str(out_path), annotated):
        raise RuntimeError(f'Could not write {out_path}')

    with csv_path.open('w', newline='', encoding='utf-8-sig') as f:
        writer = csv.DictWriter(f, fieldnames=list(records[0]) if records else [
            'target', 'center_x', 'center_y', 'radius_px', 'outer_major_diameter_px',
            'outer_minor_diameter_px', 'outer_ellipse_angle_deg', 'ellipse_status',
            'impact_x', 'impact_y', 'shaft_line_confidence', 'estimated_score', 'status'
        ])
        writer.writeheader()
        writer.writerows(records)

    if debug_path is not None:
        debug_path.parent.mkdir(parents=True,exist_ok=True)
        if not cv2.imwrite(str(debug_path),debug_image):
            raise RuntimeError(f'Could not write {debug_path}')
    if candidates_csv is not None:
        candidates_csv.parent.mkdir(parents=True,exist_ok=True)
        with candidates_csv.open('w',newline='',encoding='utf-8-sig') as f:
            fields=['target','rank','base_score','edge_2side','combined_score','x1','y1','x2','y2']
            writer=csv.DictWriter(f,fieldnames=fields)
            writer.writeheader()
            writer.writerows(candidate_rows)
    print(f'Detected targets: {len(records)}')
    for row in records:
        print(f"T{row['target']}: center=({row['center_x']},{row['center_y']}) "
              f"impact=({row['impact_x']},{row['impact_y']}) status={row['status']}")
    print('Result image:', out_path)
    print('CSV output:', csv_path)


def main():
    parser = argparse.ArgumentParser(description='Archery target and arrow-shaft prototype')
    parser.add_argument('--image', default='Test.jpg', type=Path)
    parser.add_argument('--output', default=None, type=Path)
    parser.add_argument('--csv', default=None, type=Path)
    parser.add_argument('--debug', default=None, type=Path,
                        help='Preview with top 3 distinct shaft candidates')
    parser.add_argument('--candidates-csv', default=None, type=Path)
    parser.add_argument('--edge-weight',type=float,default=0.35,
                        help='Weight of two-edge bonus; 0 means baseline ranking')
    args = parser.parse_args()

    img = args.image.expanduser().resolve()
    out = args.output or img.with_name('output_result6.jpg')
    csv_path = args.csv or img.with_name('detected_points.csv')
    debug_path=args.debug or out.with_name(out.stem+'_debug'+out.suffix)
    candidates_csv=args.candidates_csv or out.with_name(out.stem+'_candidates.csv')
    process(img,out,csv_path,debug_path,candidates_csv,max(0.,min(1.,args.edge_weight)))

if __name__ == '__main__':
    main()
