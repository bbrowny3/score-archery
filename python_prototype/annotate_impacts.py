#!/usr/bin/env python3
"""Manual impact-point labeling for archery photos.

Inputs: local folder of JPEG/PNG/WebP photos.
Outputs (in the same folder): impact_annotations.json and impact_annotations.csv.
Coordinates refer to the EXIF-corrected, upright, original-resolution image.
Only Pillow is required beyond Python's standard library.
"""
import argparse
import copy
import csv
import json
import math
import os
from pathlib import Path
import tempfile
import tkinter as tk
from tkinter import filedialog, messagebox, ttk

try:
    from PIL import Image, ImageOps, ImageTk
except ImportError:
    raise SystemExit("Pillow が必要です: python -m pip install Pillow")

IMAGE_EXTS = {".jpg", ".jpeg", ".png", ".webp", ".bmp", ".tif", ".tiff"}
JSON_NAME = "impact_annotations.json"
CSV_NAME = "impact_annotations.csv"


def discover_images(folder):
    return sorted(
        (p for p in folder.iterdir() if p.is_file() and p.suffix.lower() in IMAGE_EXTS),
        key=lambda p: p.name.casefold(),
    )


def to_image_xy(cx, cy, ox, oy, scale):
    return ((cx - ox) / scale, (cy - oy) / scale)


def to_canvas_xy(x, y, ox, oy, scale):
    return (ox + x * scale, oy + y * scale)


def load_records(folder):
    path = folder / JSON_NAME
    if not path.exists():
        return {}
    jd = json.loads(path.read_text(encoding="utf-8"))
    if jd.get("schema_version") != 1 or not isinstance(jd.get("images"), dict):
        raise ValueError("未対応の注釈ファイル形式です。元ファイルを確認してください。")
    return jd["images"]


def save_records(folder, records):
    payload = {
        "schema_version": 1,
        "coordinate_system": "exif_corrected_upright_original_pixels",
        "description": "Each point marks the visible arrow shaft's entry into the target face, not the nock or far end.",
        "images": records,
    }
    dest = folder / JSON_NAME
    # Atomic replace, so a failed write does not corrupt the previous annotations.
    with tempfile.NamedTemporaryFile("w", encoding="utf-8", dir=folder, suffix=".tmp", delete=False) as f:
        temp = Path(f.name)
        json.dump(payload, f, ensure_ascii=False, indent=2)
        f.write("\n")
    try:
        os.replace(temp, dest)
    finally:
        temp.unlink(missing_ok=True)
    csv_dest = folder / CSV_NAME
    with tempfile.NamedTemporaryFile("w", encoding="utf-8-sig", newline="", dir=folder, suffix=".tmp", delete=False) as f:
        temp = Path(f.name)
        writer = csv.writer(f)
        writer.writerow(["image", "width", "height", "point_id", "target", "x_px", "y_px", "x_normalized", "y_normalized", "uncertain"])
        for name in sorted(records, key=str.casefold):
            info = records[name]
            w, h = int(info["width"]), int(info["height"])
            for p in info["points"]:
                writer.writerow([name, w, h, p["id"], p["target"], f'{p["x"]:.2f}', f'{p["y"]:.2f}',
                                 f'{p["x"] / w:.8f}', f'{p["y"] / h:.8f}', int(bool(p.get("uncertain", False)))])
    try:
        os.replace(temp, csv_dest)
    finally:
        temp.unlink(missing_ok=True)


class Annotator:
    def __init__(self, root, folder):
        self.root = root
        self.folder = folder
        self.files = discover_images(folder)
        if not self.files:
            raise ValueError(f"写真がありません: {folder}")
        self.records = load_records(folder)
        self.index = 0
        self.image = None
        self.tk_image = None
        self.scale = 1.0
        self.ox = self.oy = 0.0
        self.target = tk.IntVar(value=1)
        self.info_var = tk.StringVar()
        self.status_var = tk.StringVar(value="左クリック: 着弾点を追加")
        self.undo_stack = []
        self.drag_start = None
        self.space_down = False

        root.title("アーチェリー 着弾点ラベル付け")
        root.geometry("1220x830")
        root.minsize(620, 420)
        top = ttk.Frame(root, padding=(8, 7))
        top.pack(side=tk.TOP, fill=tk.X)
        ttk.Button(top, text="◀ 前の写真 (P)", command=self.prev_image).pack(side=tk.LEFT)
        ttk.Button(top, text="次の写真 (N) ▶", command=self.next_image).pack(side=tk.LEFT, padx=5)
        ttk.Button(top, text="全体表示 (F)", command=self.fit_image).pack(side=tk.LEFT, padx=5)
        ttk.Button(top, text="元に戻す (Ctrl+Z)", command=self.undo).pack(side=tk.LEFT, padx=5)
        ttk.Button(top, text="保存 (Ctrl+S)", command=self.save).pack(side=tk.LEFT, padx=5)

        panel = ttk.Frame(root, padding=(8, 4))
        panel.pack(side=tk.TOP, fill=tk.X)
        ttk.Label(panel, text="対象の的：").pack(side=tk.LEFT)
        for i in range(1, 7):
            ttk.Radiobutton(panel, text=f"T{i}", variable=self.target, value=i).pack(side=tk.LEFT, padx=4)
        ttk.Button(panel, text="最後の点を要確認に切替 (U)", command=self.toggle_uncertain).pack(side=tk.LEFT, padx=18)

        self.canvas = tk.Canvas(root, bg="#303030", highlightthickness=0, cursor="crosshair")
        self.canvas.pack(side=tk.TOP, fill=tk.BOTH, expand=True, padx=8, pady=5)
        ttk.Label(root, textvariable=self.info_var, font=("Segoe UI", 10, "bold"), padding=(9, 4)).pack(side=tk.TOP, fill=tk.X)
        ttk.Label(root, textvariable=self.status_var, padding=(9, 0, 9, 8), wraplength=1100).pack(side=tk.TOP, fill=tk.X)

        self.canvas.bind("<Button-1>", self.on_left)
        self.canvas.bind("<B1-Motion>", self.on_left_motion)
        self.canvas.bind("<ButtonRelease-1>", self.on_left_up)
        self.canvas.bind("<Button-3>", self.on_right)
        self.canvas.bind("<Button-2>", self.on_middle_down)
        self.canvas.bind("<B2-Motion>", self.on_middle_move)
        self.canvas.bind("<MouseWheel>", self.wheel)
        self.canvas.bind("<Button-4>", lambda ev: self.zoom(ev.x, ev.y, 1.2))
        self.canvas.bind("<Button-5>", lambda ev: self.zoom(ev.x, ev.y, 1 / 1.2))
        self.canvas.bind("<Configure>", self.on_resize)
        root.bind_all("<KeyPress>", self.key_press)
        root.bind_all("<KeyRelease>", self.key_release)
        root.protocol("WM_DELETE_WINDOW", self.close)
        self.load_image(0)

    def current_key(self):
        return self.files[self.index].name

    def current_info(self):
        return self.records[self.current_key()]

    def load_image(self, idx):
        if self.image is not None:
            self.save()
        self.index = idx
        try:
            with Image.open(self.files[self.index]) as src:
                self.image = ImageOps.exif_transpose(src).convert("RGB")
        except Exception as e:
            self.image = None
            messagebox.showerror("画像読込エラー", f"{self.files[self.index].name}\n{e}")
            return
        iw, ih = self.image.size
        key = self.current_key()
        if key not in self.records:
            self.records[key] = {"width": iw, "height": ih, "points": []}
        elif (self.records[key].get("width"), self.records[key].get("height")) != (iw, ih):
            messagebox.showerror("画像サイズの変更を検出", "既存注釈と画像の縦横サイズが一致しません。誤った座標を防ぐため終了します。")
            self.root.destroy()
            return
        self.undo_stack.clear()
        self.root.update_idletasks()
        self.fit_image()
        self.update_info()

    def update_info(self):
        info = self.current_info()
        uncertain = sum(bool(p.get("uncertain")) for p in info["points"])
        self.info_var.set(f"{self.index + 1}/{len(self.files)}  {self.current_key()}  |  {self.image.width}×{self.image.height}px  |  着弾点 {len(info['points'])}個 (要確認 {uncertain}個)")

    def fit_image(self):
        if self.image is None:
            return
        cw = max(400, self.canvas.winfo_width())
        ch = max(250, self.canvas.winfo_height())
        self.scale = min((cw - 20) / self.image.width, (ch - 20) / self.image.height)
        self.ox = (cw - self.image.width * self.scale) / 2
        self.oy = (ch - self.image.height * self.scale) / 2
        self.render()

    def on_resize(self, _event):
        if self.image is not None:
            self.render()

    def render(self):
        if self.image is None:
            return
        cw, ch = self.canvas.winfo_width(), self.canvas.winfo_height()
        if cw < 2 or ch < 2:
            return
        self.canvas.delete("all")
        ix0 = max(0, int(math.floor(-self.ox / self.scale)))
        iy0 = max(0, int(math.floor(-self.oy / self.scale)))
        ix1 = min(self.image.width, int(math.ceil((cw - self.ox) / self.scale)))
        iy1 = min(self.image.height, int(math.ceil((ch - self.oy) / self.scale)))
        if ix1 > ix0 and iy1 > iy0:
            part = self.image.crop((ix0, iy0, ix1, iy1))
            rw = max(1, int(round((ix1 - ix0) * self.scale)))
            rh = max(1, int(round((iy1 - iy0) * self.scale)))
            part = part.resize((rw, rh), Image.Resampling.BILINEAR)
            self.tk_image = ImageTk.PhotoImage(part)
            self.canvas.create_image(self.ox + ix0 * self.scale, self.oy + iy0 * self.scale,
                                     image=self.tk_image, anchor=tk.NW)
        info = self.current_info()
        for n, p in enumerate(info["points"], 1):
            x, y = to_canvas_xy(p["x"], p["y"], self.ox, self.oy, self.scale)
            if x < -60 or x > cw + 60 or y < -60 or y > ch + 60:
                continue
            color = "#ff5555" if p.get("uncertain") else "#00e69d"
            self.canvas.create_oval(x - 6, y - 6, x + 6, y + 6, outline="#161616", width=4)
            self.canvas.create_oval(x - 6, y - 6, x + 6, y + 6, outline=color, width=2)
            self.canvas.create_line(x - 11, y, x + 11, y, fill=color, width=1)
            self.canvas.create_line(x, y - 11, x, y + 11, fill=color, width=1)
            self.canvas.create_text(x + 12, y - 10, anchor=tk.SW,
                                    text=f"T{p['target']} #{n}", fill="#060606", font=("Segoe UI", 11, "bold"))
            self.canvas.create_text(x + 11, y - 11, anchor=tk.SW,
                                    text=f"T{p['target']} #{n}", fill=color, font=("Segoe UI", 11, "bold"))

    def in_image(self, cx, cy):
        x, y = to_image_xy(cx, cy, self.ox, self.oy, self.scale)
        return (x, y) if (0 <= x < self.image.width and 0 <= y < self.image.height) else None

    def snapshot(self):
        self.undo_stack.append(copy.deepcopy(self.current_info()["points"]))
        if len(self.undo_stack) > 100:
            self.undo_stack.pop(0)

    def on_left(self, ev):
        self.drag_start = (ev.x, ev.y, self.ox, self.oy, False)
        if self.space_down:
            return

    def on_left_motion(self, ev):
        if self.space_down and self.drag_start:
            fx, fy, ox, oy, _ = self.drag_start
            self.ox, self.oy = ox + ev.x - fx, oy + ev.y - fy
            self.drag_start = (fx, fy, ox, oy, True)
            self.render()

    def on_left_up(self, ev):
        if not self.drag_start:
            return
        startx, starty, _ox, _oy, dragged = self.drag_start
        self.drag_start = None
        if dragged or self.space_down or math.hypot(ev.x - startx, ev.y - starty) > 7:
            return
        coords = self.in_image(ev.x, ev.y)
        if coords is None:
            return
        self.snapshot()
        pts = self.current_info()["points"]
        next_id = max((p["id"] for p in pts), default=0) + 1
        pts.append({"id": next_id, "target": self.target.get(),
                    "x": round(coords[0], 2), "y": round(coords[1], 2), "uncertain": False})
        self.changed(f"T{self.target.get()}の着弾点を追加しました。")

    def on_middle_down(self, ev):
        self.drag_start = (ev.x, ev.y, self.ox, self.oy, False)

    def on_middle_move(self, ev):
        if not self.drag_start:
            return
        fx, fy, ox, oy, _ = self.drag_start
        self.ox, self.oy = ox + ev.x - fx, oy + ev.y - fy
        self.render()

    def on_right(self, ev):
        pts = self.current_info()["points"]
        if not pts:
            return
        dists = [math.hypot(ev.x - (self.ox + p["x"] * self.scale),
                            ev.y - (self.oy + p["y"] * self.scale)) for p in pts]
        nearest = min(range(len(pts)), key=lambda n: dists[n])
        if dists[nearest] <= 24:
            self.snapshot()
            removed = pts.pop(nearest)
            self.changed(f"T{removed['target']}の着弾点を削除しました。")

    def toggle_uncertain(self):
        pts = self.current_info()["points"]
        if not pts:
            self.status_var.set("この写真にはまだ着弾点がありません。")
            return
        self.snapshot()
        pts[-1]["uncertain"] = not bool(pts[-1].get("uncertain"))
        self.changed("最後の着弾点の要確認フラグを切り替えました。")

    def zoom(self, cx, cy, factor):
        if self.image is None:
            return
        new_scale = max(0.015, min(3.0, self.scale * factor))
        ix, iy = to_image_xy(cx, cy, self.ox, self.oy, self.scale)
        self.scale = new_scale
        self.ox = cx - ix * new_scale
        self.oy = cy - iy * new_scale
        self.render()

    def wheel(self, ev):
        self.zoom(ev.x, ev.y, 1.2 if ev.delta > 0 else 1 / 1.2)

    def undo(self):
        if not self.undo_stack:
            self.status_var.set("この画像で元に戻せる操作はありません。")
            return
        self.current_info()["points"] = self.undo_stack.pop()
        self.changed("最後の操作を元に戻しました。")

    def changed(self, msg):
        self.update_info()
        self.render()
        self.save()
        self.status_var.set(msg + " 自動保存済み。")

    def save(self):
        try:
            save_records(self.folder, self.records)
            self.status_var.set(f"保存先: {self.folder / JSON_NAME} / {CSV_NAME}")
        except Exception as e:
            messagebox.showerror("保存エラー", str(e))

    def prev_image(self):
        if self.index > 0:
            self.load_image(self.index - 1)

    def next_image(self):
        if self.index < len(self.files) - 1:
            self.load_image(self.index + 1)

    def key_press(self, ev):
        # Avoid handling ordinary keys while tkinter dialog/text field is focused.
        if ev.keysym == "space":
            self.space_down = True
        if ev.state & 0x4:
            if ev.keysym.lower() == "z": self.undo()
            if ev.keysym.lower() == "s": self.save()
            return
        name = ev.keysym.lower()
        if name in tuple("123456"):
            self.target.set(int(name))
            self.status_var.set(f"T{name}を選択しました。")
        elif name == "n": self.next_image()
        elif name == "p": self.prev_image()
        elif name == "f": self.fit_image()
        elif name == "u": self.toggle_uncertain()

    def key_release(self, ev):
        if ev.keysym == "space":
            self.space_down = False

    def close(self):
        self.save()
        self.root.destroy()


def main():
    parser = argparse.ArgumentParser(description="Annotate archery shaft entry points across multiple photos")
    parser.add_argument("folder", nargs="?", help="Folder containing photos; if unspecified, a folder chooser opens")
    parser.add_argument("--check", action="store_true", help="Check available images without opening a GUI")
    args = parser.parse_args()
    if args.folder:
        folder = Path(args.folder).expanduser().resolve()
    elif args.check:
        parser.error("--check には写真フォルダを指定してください")
    else:
        dialog = tk.Tk()
        dialog.withdraw()
        result = filedialog.askdirectory(title="写真が入ったフォルダを選択")
        dialog.destroy()
        if not result:
            return
        folder = Path(result)
    if not folder.is_dir():
        parser.error(f"写真フォルダが見つかりません: {folder}")
    if args.check:
        files = discover_images(folder)
        print(f"Found {len(files)} image(s) in {folder}")
        for f in files:
            with Image.open(f) as im:
                print(f"{f.name}: {ImageOps.exif_transpose(im).size}")
        return
    root = tk.Tk()
    try:
        Annotator(root, folder)
        root.mainloop()
    except Exception as e:
        messagebox.showerror("起動エラー", str(e))
        root.destroy()
        raise


if __name__ == "__main__":
    main()
