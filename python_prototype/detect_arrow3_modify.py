#!/usr/bin/env python3
"""detect_arrow3_modify.py - Refined Arrow Shaft Detection using Parallel Edge Pairs and RANSAC Line Fitting.

Improvements over detect_arrows3.py:
1. Parallel Shaft Pair Filtering: Arrow shafts consist of two parallel edge lines separated by arrow diameter.
2. Radial & Angle Filtering: Rejects horizontal tape/pin edges and forces radial alignment towards target center.
3. RANSAC Line Fitting (cv2.fitLine): Computes sub-pixel exact shaft direction and impact point (Red dot).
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


def arrow_candidates_modify(image, target):
    """Step ④ & ⑤ Refinement: Detect parallel shaft edge pairs, filter horizontal noise, and apply RANSAC line fitting."""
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
    if lines is None:
        return []

    raw_candidates = []
    for coords in np.asarray(lines).reshape(-1, 4):
        x_a, y_a, x_b, y_b = [float(v) for v in coords]
        ax, ay, bx, by = x_a+x0, y_a+y0, x_b+x0, y_b+y0
        vx, vy = bx-ax, by-ay
        length = math.hypot(vx, vy)

        if length < radius * 0.35:
            continue
        ux, uy = vx / length, vy / length

        # Filter out horizontal tape/pin edges (angle within ~12 degrees of horizontal)
        angle_rad = abs(math.atan2(vy, vx))
        if angle_rad < 0.20 or abs(angle_rad - math.pi) < 0.20:
            continue

        # Perpendicular distance from target center to candidate line
        perp = abs((cx - ax) * uy - (cy - ay) * ux)
        d_a = math.hypot(ax - cx, ay - cy)
        d_b = math.hypot(bx - cx, by - cy)

        # 1. Line must point radially towards target center
        if perp > radius * 0.18:
            continue

        # 2. Vector from line midpoint to target center must align with line direction vector
        mid_x = (ax + bx) / 2.0
        mid_y = (ay + by) / 2.0
        dir_to_center = (cx - mid_x, cy - mid_y)
        dir_len = math.hypot(dir_to_center[0], dir_to_center[1])
        if dir_len > 0:
            dir_u = (dir_to_center[0] / dir_len, dir_to_center[1] / dir_len)
            dot_center = abs(ux * dir_u[0] + uy * dir_u[1])
            if dot_center < 0.82:
                continue

        # 3. Must originate outside or near outer ring (d > 0.75 * radius)
        if max(d_a, d_b) < radius * 0.75:
            continue

        # 4. Must reach inside target face
        if min(d_a, d_b) > radius * 1.10:
            continue

        raw_candidates.append(((ax, ay, bx, by), ux, uy, perp, length, max(d_a, d_b)))

    if not raw_candidates:
        return []

    # Cluster parallel lines representing the two edges of the arrow shaft
    shaft_clusters = []
    for line_info in raw_candidates:
        coords, ux, uy, perp, length, reach = line_info
        matched = False
        for cluster in shaft_clusters:
            ref_ux, ref_uy = cluster['ux'], cluster['uy']
            dot = abs(ux * ref_ux + uy * ref_uy)
            if dot > 0.92: # Parallel within ~22 degrees
                mid_x = (coords[0] + coords[2]) / 2.0
                mid_y = (coords[1] + coords[3]) / 2.0
                ref_mid_x = cluster['mid_x']
                ref_mid_y = cluster['mid_y']
                dist_between = math.hypot(mid_x - ref_mid_x, mid_y - ref_mid_y)
                if dist_between < radius * 0.35:
                    cluster['lines'].append(coords)
                    matched = True
                    break
        if not matched:
            mid_x = (coords[0] + coords[2]) / 2.0
            mid_y = (coords[1] + coords[3]) / 2.0
            shaft_clusters.append({
                'ux': ux, 'uy': uy, 'mid_x': mid_x, 'mid_y': mid_y,
                'lines': [coords], 'perp': perp, 'max_reach': reach
            })

    # Sort clusters by support (number of parallel lines & reach)
    shaft_clusters.sort(key=lambda c: (len(c['lines']), c['max_reach'] - 3.0 * c['perp']), reverse=True)
    best_cluster = shaft_clusters[0]

    # Collect all pixel points on lines in best cluster and fit a single sub-pixel line via cv2.fitLine
    points = []
    for coords in best_cluster['lines']:
        ax, ay, bx, by = coords
        num_pts = max(10, int(math.hypot(bx - ax, by - ay)))
        for t in np.linspace(0, 1, num_pts):
            points.append([ax + t * (bx - ax), ay + t * (by - ay)])

    points = np.array(points, dtype=np.float32)
    [vx, vy, x0, y0] = cv2.fitLine(points, cv2.DIST_L2, 0, 0.01, 0.01)

    # Construct long fitted line segment for visualization
    vx_f, vy_f, x0_f, y0_f = float(vx[0]), float(vy[0]), float(x0[0]), float(y0[0])
    line_len = radius * 2.2
    ax = x0_f - vx_f * line_len
    ay = y0_f - vy_f * line_len
    bx = x0_f + vx_f * line_len
    by = y0_f + vy_f * line_len

    perp_fitted = abs((cx - x0_f) * vy_f - (cy - y0_f) * vx_f)
    quality = 1.0

    return [(quality, (ax, ay, bx, by), perp_fitted, line_len)]


def estimate_impact(target, candidates):
    """Step ⑥: Estimate arrow impact point (Red dot) via sub-pixel fitted shaft line."""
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


def process(image_path, out_path, csv_path):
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
    records = []

    for i, target in enumerate(targets, 1):
        cx, cy, r = target
        center = (round(cx), round(cy))

        ellipse, ellipse_status = fit_outer_blue_ellipse(working, target)
        cv2.ellipse(annotated, ellipse, (255, 180, 0), 2)
        cv2.drawMarker(annotated, center, (0, 255, 0), cv2.MARKER_CROSS, 16, 2)

        candidates = arrow_candidates_modify(working, target)
        estimate = estimate_impact(target, candidates)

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
                status='shaft line fitted; impact estimated'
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

    print(f'Detected targets: {len(records)}')
    for row in records:
        print(f"T{row['target']}: center=({row['center_x']},{row['center_y']}) "
              f"impact=({row['impact_x']},{row['impact_y']}) status={row['status']}")
    print('Result image:', out_path)
    print('CSV output:', csv_path)


def main():
    parser = argparse.ArgumentParser(description='Archery target and arrow-shaft modified prototype')
    parser.add_argument('--image', default='Test.jpg', type=Path)
    parser.add_argument('--output', default=None, type=Path)
    parser.add_argument('--csv', default=None, type=Path)
    args = parser.parse_args()

    img = args.image.expanduser().resolve()
    out = args.output or img.with_name('output_modify.jpg')
    csv_path = args.csv or img.with_name('detected_points_modify.csv')
    process(img, out, csv_path)

if __name__ == '__main__':
    main()
