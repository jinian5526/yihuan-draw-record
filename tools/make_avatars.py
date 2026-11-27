import base64, io, os, re
import numpy as np
import cv2
from PIL import Image

SRC = os.environ.get("ART_DIR", "./art")
OUT = 128

def gold_bg(size):
    t = np.linspace(0, 1, size)[:, None]
    r = (110 + 119 * t).astype(np.uint8)
    g = (80 + 115 * t).astype(np.uint8)
    b = (30 + 75 * t).astype(np.uint8)
    bg = np.dstack([np.repeat(r, size, 1), np.repeat(g, size, 1), np.repeat(b, size, 1)])
    return Image.fromarray(bg, "RGB")

def matte_white_bg(img, thresh=228, sat=16):
    """白底抠图：只保留与画布边缘连通的白色区域作为背景，内部白色（衣服、头发）不动。"""
    rgb = np.array(img.convert("RGB")).astype(np.int16)
    mn = rgb.min(2); mx = rgb.max(2)
    whitish = ((mn > thresh) & ((mx - mn) < sat)).astype(np.uint8)
    # 轮廓线作为屏障：强梯度处不算背景
    gray = cv2.cvtColor(rgb.astype(np.uint8), cv2.COLOR_RGB2GRAY)
    edge = cv2.Canny(gray, 24, 64)
    edge = cv2.dilate(edge, np.ones((3, 3), np.uint8), iterations=1)
    cand = whitish.copy()
    cand[edge > 0] = 0
    n, lab = cv2.connectedComponents(cand, connectivity=4)
    h, w = cand.shape
    border = set(lab[0, :].tolist()) | set(lab[-1, :].tolist()) | set(lab[:, 0].tolist()) | set(lab[:, -1].tolist())
    border.discard(0)
    bg = np.isin(lab, list(border)).astype(np.uint8)
    # 只保留较大的背景连通块，避免细小白点被误删
    if bg.any():
        n2, lab2, stats, _ = cv2.connectedComponentsWithStats(bg, connectivity=4)
        keep = np.zeros_like(bg)
        for i in range(1, n2):
            if stats[i, cv2.CC_STAT_AREA] > 400:
                keep[lab2 == i] = 1
        bg = keep
    alpha = (1 - bg) * 255
    alpha = alpha.astype(np.uint8)
    # 清理轮廓外那圈浅灰阴影/白边：亮度高且紧贴背景的像素逐步去掉
    lum = cv2.cvtColor(rgb.astype(np.uint8), cv2.COLOR_RGB2GRAY)
    bgd = np.dstack([mn, mx])
    for _ in range(4):
        near = cv2.dilate(bg, np.ones((3, 3), np.uint8), iterations=1)
        fringe = (alpha > 0) & (near > 0) & (lum > 205) & ((mx - mn) < 34)
        if not fringe.any():
            break
        alpha[fringe] = 0
        bg = near
    # 轻微腐蚀去掉残留白边，再羽化
    alpha = cv2.erode(alpha, np.ones((3, 3), np.uint8), iterations=1)
    alpha = cv2.GaussianBlur(alpha, (3, 3), 0)
    out = np.dstack([rgb.astype(np.uint8), alpha])
    return Image.fromarray(out, "RGBA")

def drop_small_components(img, min_ratio=0.02):
    """去掉与主体不连通的小物件（如头顶光环、漂浮道具）"""
    a = np.array(img)[:, :, 3]
    n, lab, stats, _ = cv2.connectedComponentsWithStats((a > 12).astype(np.uint8), connectivity=8)
    if n <= 1:
        return img
    areas = [(stats[i, cv2.CC_STAT_AREA], i) for i in range(1, n)]
    areas.sort(reverse=True)
    biggest = areas[0][0]
    keep = np.zeros_like(a)
    for area, i in areas:
        if area >= biggest * min_ratio:
            keep[lab == i] = 255
    arr = np.array(img)
    arr[:, :, 3] = np.minimum(arr[:, :, 3], keep)
    return Image.fromarray(arr, "RGBA")

def build(name, cx, cy, size, face_y=0.42, src=None, cutout=True, prune=False):
    path = os.path.join(SRC, src or (name + ".webp"))
    if not os.path.exists(path):
        path = os.path.join(SRC, name + ".png")
    im = Image.open(path).convert("RGBA")
    if prune:
        im = drop_small_components(im, 0.02)
    if cutout:
        # 有 alpha 的图直接用 alpha，没有的走白底抠图
        a = np.array(im)[:, :, 3]
        if a.min() == 255:
            im = matte_white_bg(im)
    left = int(round(cx - size / 2))
    top = int(round(cy - face_y * size))
    left = max(0, min(im.width - size, left))
    top = max(0, min(im.height - size, top))
    crop = im.crop((left, top, left + size, top + size)).resize((OUT, OUT), Image.LANCZOS)
    canvas = gold_bg(OUT).convert("RGBA")
    canvas.alpha_composite(crop)
    return canvas.convert("RGB")

if __name__ == "__main__":
    jobs = [
        # name, face cx, face cy, crop size, face 垂直位置
        ("残虹", 1020, 608, 780, 0.42),
        ("真红", 1048, 480, 780, 0.42),
        ("伊洛伊", 1080, 592, 940, 0.40),
    ]
    os.makedirs("_av/new", exist_ok=True)
    tiles = []
    for name, cx, cy, s, fy in jobs:
        img = build(name, cx, cy, s, fy, src=(name + ".webp"), cutout=True, prune=(name == "伊洛伊"))
        img.save("_av/new/%s.png" % name)
        tiles.append((name, img))
    sheet = Image.new("RGB", (OUT * len(tiles) + 10 * (len(tiles) - 1), OUT), (35, 33, 30))
    for i, (n, im) in enumerate(tiles):
        sheet.paste(im, (i * (OUT + 10), 0))
    sheet.resize((sheet.width * 3, OUT * 3), Image.LANCZOS).save("_av/new_sheet.png")
    print("done")
