#!/usr/bin/env python3
"""v5 prototype: locate multi-spot archery targets and estimate arrow impact coordinates.

This is a geometric baseline, NOT a competition-grade scoring system.
Install: py -m pip install opencv-python numpy
Run:     py detect_arrows5.py --image Test.jpg --output output5.jpg
"""
import argparse
import csv
import math
from pathlib import Path

import cv2
import numpy as np


def find_targets(image):
    """Detect blue target rings and estimate their centers and outer radii."""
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
        # Verify expected colors near the center, rejecting blue background objects.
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
    # Deduplicate candidates in case fragmented colored rings form multiple contours.
    results.sort(key=lambda p: p[2], reverse=True)
    unique = []
    for c in results:
        if all(math.hypot(c[0]-x, c[1]-y) > min(c[2], r)*0.7 for x, y, r in unique):
            unique.append(c)
    # Top-to-bottom, left-to-right labels.
    if unique:
        row_size = float(np.median([2*r for _, _, r in unique]))*.62
        unique.sort(key=lambda p: (round(p[1]/max(row_size,1)), p[0]))
    return unique


def refine_targets_three_colors(image, targets):
    """Align each target's center and radius to concentric yellow/red/blue bands.

    The initial blue ellipse only proposes a search area. Final geometry maximizes
    how consistently all three expected colors appear at their radial positions.
    """
    hsv = cv2.cvtColor(image, cv2.COLOR_BGR2HSV)
    yellow = cv2.inRange(hsv, (15, 65, 55), (43, 255, 255)) > 0
    red = ((cv2.inRange(hsv, (165, 65, 55), (179, 255, 255)) > 0) |
           (cv2.inRange(hsv, (0, 80, 65), (9, 255, 255)) > 0))
    blue = cv2.inRange(hsv, (85, 65, 45), (125, 255, 255)) > 0
    masks = np.stack([yellow, red, blue])
    h, w = yellow.shape
    # Fractional radii of sampling bands, as a proportion of blue outer radius.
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
        # Small penalty against moving far without color evidence.
        return color_agreement - .000005*(dx*dx+dy*dy)

    refined = []
    for x, y, radius in targets:
        # Coarse-to-fine search speeds up the optimization.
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
    """Fit the outer edge of the blue band, KEEPING the v4 center unchanged.

    Find the last blue pixels along radial rays, then fit ellipse shape only
    (semiaxes and rotation). If data are unreliable, use the original circle.
    Returns ((cx,cy),(diameter1,diameter2), angle_degrees), measurement status.
    """
    cx, cy, radius = target
    fallback = ((cx, cy), (2 * radius, 2 * radius), 0.0)
    hsv = cv2.cvtColor(image, cv2.COLOR_BGR2HSV)
    blue = cv2.inRange(hsv, (85, 65, 45), (125, 255, 255))
    # Discard a few isolated blue pixels; tolerate small breaks in the blue rim.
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
    # Require a sequence of blue samples (not a single remote blue pixel).
    n = sampled.shape[1]
    outer_radii = []
    valid_angles = []
    for k in range(n_angles):
        line = sampled[k]
        indexes = np.flatnonzero(line[:-2] & line[1:-1] & line[2:])
        if len(indexes) == 0:
            continue
        # Outer extent of the last confirmed run of >=3 consecutive blue pixels.
        pos = max(indexes) + 2
        # Reject implausible outer borders, e.g. blue object outside the target.
        radial = float(rr[pos])
        if radius * .84 <= radial <= radius * 1.145:
            valid_angles.append(angles[k])
            outer_radii.append(radial)
    if len(valid_angles) < n_angles * .52:
        return fallback, 'fallback: incomplete blue outer edge'
    a = np.asarray(valid_angles)
    r = np.asarray(outer_radii)
    # Fixed center ellipse: 1/r(theta)^2 = A cos^2 + B sin^2 + C sin*cos.
    X = np.column_stack([np.cos(a)**2, np.sin(a)**2,
                         2 * np.cos(a) * np.sin(a)])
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
    """Find radial, shaft-like line segments around a target using HoughLinesP."""
    cx, cy, radius = target
    h, w = image.shape[:2]
    margin = int(max(65, radius * 1.9))
    x0, x1 = max(0, int(cx)-margin), min(w, int(cx)+margin)
    y0, y1 = max(0, int(cy)-margin), min(h, int(cy)+margin)
    roi = image[y0:y1, x0:x1]
    gray = cv2.cvtColor(roi, cv2.COLOR_BGR2GRAY)
    gray = cv2.GaussianBlur(gray, (5, 5), 0)
    edges = cv2.Canny(gray, 65, 155)
    lines = cv2.HoughLinesP(edges, 1, np.pi/360, threshold=30,
                            minLineLength=max(24, int(radius*.37)),
                            maxLineGap=max(8, int(radius*.09)))
    if lines is None:
        return []
    result = []
    # OpenCV versions may return (N, 1, 4) or (N, 4). Normalize both.
    for coords in np.asarray(lines).reshape(-1, 4):
        x_a,y_a,x_b,y_b = [float(v) for v in coords]
        ax, ay, bx, by = x_a+x0,y_a+y0,x_b+x0,y_b+y0
        vx, vy = bx-ax, by-ay
        length = math.hypot(vx,vy)
        if length < radius*.35:
            continue
        ux, uy = vx/length, vy/length
        perp = abs((cx-ax)*uy - (cy-ay)*ux)
        d_a, d_b = math.hypot(ax-cx,ay-cy), math.hypot(bx-cx,by-cy)
        # A radial line must plausibly lead toward the center, not follow a ring tangent.
        if perp > radius*.23 or max(d_a,d_b) < radius*.55:
            continue
        if min(d_a,d_b) > radius*1.15:
            continue
        # Penalize candidates that only graze a rim or lie far from the center.
        quality = (min(length, radius*1.7)/radius) - 3*perp/radius
        if quality > 0:
            result.append((quality,(ax,ay,bx,by),perp,length))
    result.sort(key=lambda v:v[0], reverse=True)
    return result


def estimate_impact(target, candidates):
    """Geometric guess: closest point to the center on a probable arrow shaft.

    WARNING: This is NOT direct detection of the shaft/target intersection.
    Accurate scoring needs separately labeled arrow entry points.
    """
    if not candidates:
        return None
    cx,cy,r = target
    best = candidates[0]
    _, (ax,ay,bx,by), perp, length = best
    vx,vy = bx-ax,by-ay
    norm2 = vx*vx+vy*vy
    if norm2 <= 0:
        return None
    t = ((cx-ax)*vx + (cy-ay)*vy)/norm2
    px,py = ax+t*vx,ay+t*vy
    # The shaft line excludes its width, so its closest point is only a rough guess.
    return (px,py, min(1.0,max(0.,best[0]/2.0)),(ax,ay,bx,by))


def process(image_path, out_path, csv_path):
    image = cv2.imread(str(image_path))
    if image is None:
        raise FileNotFoundError(f'Cannot read image: {image_path}')
    height, width = image.shape[:2]
    scale = min(1.0, 1200/max(height,width))
    if scale != 1.0:
        working = cv2.resize(image,None,fx=scale,fy=scale,interpolation=cv2.INTER_AREA)
    else:
        working = image.copy()
    targets = refine_targets_three_colors(working, find_targets(working))
    annotated = working.copy()
    records=[]
    for i, target in enumerate(targets,1):
        cx,cy,r=target
        center=(round(cx),round(cy))
        ellipse, ellipse_status = fit_outer_blue_ellipse(working, target)
        cv2.ellipse(annotated,ellipse,(255,180,0),2)
        cv2.drawMarker(annotated,center,(0,255,0),cv2.MARKER_CROSS,16,2)
        candidates=arrow_candidates(working,target)
        estimate=estimate_impact(target,candidates)
        row={'target':i,'center_x':round(cx/scale,1),'center_y':round(cy/scale,1),
             'radius_px':round(r/scale,1),
             'outer_major_diameter_px':round(max(ellipse[1])/scale,1),
             'outer_minor_diameter_px':round(min(ellipse[1])/scale,1),
             'outer_ellipse_angle_deg':round(ellipse[2],1),
             'ellipse_status':ellipse_status,'impact_x':'','impact_y':'',
             'shaft_line_confidence':'','estimated_score':'','status':'no shaft line candidate'}
        if estimate:
            px,py,conf,(ax,ay,bx,by)=estimate
            cv2.line(annotated,(round(ax),round(ay)),(round(bx),round(by)),(0,255,255),2)
            cv2.circle(annotated,(round(px),round(py)),5,(0,0,255),-1)
            row.update(impact_x=round(px/scale,1),impact_y=round(py/scale,1),
                       shaft_line_confidence=round(conf,2),
                       status='rough shaft-line estimate; verify manually')
        cv2.putText(annotated,f'T{i}',(round(cx-r),round(cy-r-8)),
                    cv2.FONT_HERSHEY_SIMPLEX,.7,(0,0,0),4,cv2.LINE_AA)
        cv2.putText(annotated,f'T{i}',(round(cx-r),round(cy-r-8)),
                    cv2.FONT_HERSHEY_SIMPLEX,.7,(255,255,255),2,cv2.LINE_AA)
        records.append(row)
    # A score is intentionally not fabricated: target type, ring boundaries,
    # exact arrow impact and shaft diameter are all needed.
    out_path.parent.mkdir(parents=True,exist_ok=True)
    csv_path.parent.mkdir(parents=True,exist_ok=True)
    if not cv2.imwrite(str(out_path),annotated):
        raise RuntimeError(f'Could not write {out_path}')
    with csv_path.open('w',newline='',encoding='utf-8-sig') as f:
        writer=csv.DictWriter(f,fieldnames=list(records[0]) if records else
                         ['target','center_x','center_y','radius_px','outer_major_diameter_px',
                          'outer_minor_diameter_px','outer_ellipse_angle_deg','ellipse_status','impact_x','impact_y',
                          'shaft_line_confidence','estimated_score','status'])
        writer.writeheader();writer.writerows(records)
    print(f'Detected targets: {len(records)}')
    for row in records:
        print(f"T{row['target']}: center=({row['center_x']},{row['center_y']}) "
              f"impact=({row['impact_x']},{row['impact_y']}) status={row['status']}")
    print('Result:',out_path,'\nCSV:',csv_path)
    print('Note: red dots are estimates; no automatic scores until impact points are validated.')


def main():
    parser=argparse.ArgumentParser(description='Archery target and arrow-shaft prototype')
    parser.add_argument('--image',default='Test.jpg',type=Path)
    parser.add_argument('--output',default=None,type=Path)
    parser.add_argument('--csv',default=None,type=Path)
    args=parser.parse_args()
    img=args.image.expanduser().resolve()
    out=args.output or img.with_name('detected_preview.jpg')
    csv_path=args.csv or img.with_name('detected_points.csv')
    process(img,out,csv_path)

if __name__=='__main__':
    main()
