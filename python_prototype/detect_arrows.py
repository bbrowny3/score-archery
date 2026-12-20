import cv2
import numpy as np
import sys
import os

class ArcheryTargetDetector:
    def __init__(self, image_path):
        self.image_path = image_path
        self.img = cv2.imread(image_path)
        if self.img is None:
            raise ValueError(f"Could not load image from {image_path}")
        self.height, self.width = self.img.shape[:2]

    def extract_spots_hierarchically(self):
        """
        Two-Stage Hierarchical Detector using cv2.boundingRect for correct vertical strip orientation.
        Stage 1: Detect the two vertical white target paper strips.
        Stage 2: Within each paper strip ROI, deterministically find the 3 stacked target faces.
        """
        gray = cv2.cvtColor(self.img, cv2.COLOR_BGR2GRAY)

        # Stage 1: Find white paper strips using brightness thresholding
        _, thresh = cv2.threshold(gray, 170, 255, cv2.THRESH_BINARY)
        kernel = np.ones((15, 15), np.uint8)
        thresh = cv2.morphologyEx(thresh, cv2.MORPH_CLOSE, kernel)

        contours, _ = cv2.findContours(thresh, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)

        strip_boxes = []
        for c in contours:
            area = cv2.contourArea(c)
            if area > 10000:
                x, y, w, h = cv2.boundingRect(c)
                aspect_ratio = float(h) / float(w) if w > 0 else 0
                # Target strips are tall vertical rectangles (height > width, aspect ratio > 1.3)
                if aspect_ratio > 1.3 and h > 300:
                    strip_boxes.append((x, y, w, h))

        # Sort strips left to right by X coordinate and take top 2
        strip_boxes = sorted(strip_boxes, key=lambda b: b[0])[:2]
        print(f"Stage 1: Found {len(strip_boxes)} vertical target paper strips.")

        spots = []
        vis_img = self.img.copy()

        for s_idx, (bx, by, bw, bh) in enumerate(strip_boxes):
            # Draw blue box around vertical target paper strip
            cv2.rectangle(vis_img, (bx, by), (bx + bw, by + bh), (255, 0, 0), 3)
            cv2.putText(vis_img, f"Target Paper {s_idx+1}", (bx, by - 15),
                        cv2.FONT_HERSHEY_SIMPLEX, 0.8, (255, 0, 0), 2)

            # Stage 2: Within each vertical strip, project 3 stacked target faces (Top, Middle, Bottom)
            strip_cx = bx + bw / 2.0
            spot_radius = min(bw / 2.0, bh / 6.0) * 0.9

            y_ratios = [0.16, 0.50, 0.84]
            for r_idx, y_ratio in enumerate(y_ratios):
                cy = by + bh * y_ratio
                cx = strip_cx
                spots.append((int(cx), int(cy), int(spot_radius)))

        # Fallback if paper strips weren't detected
        if len(spots) < 6:
            print("Fallback: Using grid projection.")
            spots = []
            col_xs = [self.width * 0.35, self.width * 0.65]
            row_ys = [self.height * 0.30, self.height * 0.50, self.height * 0.70]
            for r_y in row_ys:
                for c_x in col_xs:
                    spots.append((int(c_x), int(r_y), int(self.width * 0.08)))

        # Order: Left-top(1), Left-mid(2), Left-bot(3), Right-top(4), Right-mid(5), Right-bot(6)
        # Or standard reading order: Left column (1,2,3), Right column (4,5,6)
        # Let's group by strip (X coordinate) then vertical position (Y coordinate)
        mid_x = (strip_boxes[0][0] + strip_boxes[1][0] + strip_boxes[1][2]) / 2.0 if len(strip_boxes) >= 2 else self.width / 2.0

        left_strip_spots = sorted([s for s in spots if s[0] < mid_x], key=lambda p: p[1])
        right_strip_spots = sorted([s for s in spots if s[0] >= mid_x], key=lambda p: p[1])

        # Assign Spot 1,2,3 to Left strip, and Spot 4,5,6 to Right strip
        ordered_spots = []
        for s in left_strip_spots[:3]:
            ordered_spots.append(s)
        for s in right_strip_spots[:3]:
            ordered_spots.append(s)

        spots = ordered_spots if len(ordered_spots) == 6 else spots[:6]

        for idx, (cx, cy, r) in enumerate(spots):
            cv2.circle(vis_img, (cx, cy), r, (0, 255, 0), 3)
            cv2.circle(vis_img, (cx, cy), 6, (0, 0, 255), -1)
            cv2.putText(vis_img, f"Spot {idx+1}", (cx - 40, cy - r - 10),
                        cv2.FONT_HERSHEY_SIMPLEX, 0.7, (0, 0, 255), 2)

        output_path = "output_result.jpg"
        cv2.imwrite(output_path, vis_img)
        print(f"Saved hierarchical vertical detection result to: {os.path.abspath(output_path)}")

        return spots

    def process(self):
        print(f"[Step 1] Processing image hierarchically (vertical): {self.image_path}")
        spots = self.extract_spots_hierarchically()
        return spots

if __name__ == "__main__":
    if len(sys.argv) < 2:
        print("Usage: python detect_arrows.py <image_path>")
        sys.exit(1)

    img_path = sys.argv[1]
    if os.path.exists(img_path):
        detector = ArcheryTargetDetector(img_path)
        detector.process()
    else:
        print(f"Error: Image not found at {img_path}")
