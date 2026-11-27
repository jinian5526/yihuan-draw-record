import numpy as np, cv2
from PIL import Image

SRC = os.environ.get("ART_EXE", "./art/EXE.webp")
OUT = 128

def gold_bg(size):
    t = np.linspace(0, 1, size)[:, None]
    r = (110 + 119 * t).astype(np.uint8)
    g = (80 + 115 * t).astype(np.uint8)
    b = (30 + 75 * t).astype(np.uint8)
    return Image.fromarray(np.dstack([np.repeat(r, size, 1), np.repeat(g, size, 1), np.repeat(b, size, 1)]), "RGB")

def cutout(im):
    """grabCut：白底立绘，把边缘一圈当作确定的背景，人物内部保持前景"""
    small = im.copy()
    scale = 900 / max(small.size)
    small = small.resize((int(small.width * scale), int(small.height * scale)), Image.LANCZOS)
    rgb = cv2.cvtColor(np.array(small), cv2.COLOR_RGB2BGR)
    h, w = rgb.shape[:2]

    mask = np.full((h, w), cv2.GC_PR_FGD, np.uint8)
    b = max(6, int(min(h, w) * 0.02))
    mask[:b, :] = cv2.GC_BGD; mask[-b:, :] = cv2.GC_BGD
    mask[:, :b] = cv2.GC_BGD; mask[:, -b:] = cv2.GC_BGD

    bgd, fgd = np.zeros((1, 65), np.float64), np.zeros((1, 65), np.float64)
    cv2.grabCut(rgb, mask, None, bgd, fgd, 6, cv2.GC_INIT_WITH_MASK)

    fg = ((mask == cv2.GC_FGD) | (mask == cv2.GC_PR_FGD)).astype(np.uint8) * 255
    # 去掉游离的小碎块（比如飘带、爪钩）
    n, lab, stats, _ = cv2.connectedComponentsWithStats(fg, connectivity=8)
    if n > 1:
        areas = sorted([(stats[i, cv2.CC_STAT_AREA], i) for i in range(1, n)], reverse=True)
        keep = np.zeros_like(fg)
        keep[lab == areas[0][1]] = 255
        fg = keep
    # 边缘一圈轻微收内，去掉白描边
    fg = cv2.erode(fg, np.ones((3, 3), np.uint8), 1)
    fg = cv2.GaussianBlur(fg, (5, 5), 0)
    # 把 alpha 放大回原图尺寸
    alpha = cv2.resize(fg, im.size, interpolation=cv2.INTER_LINEAR)
    arr = np.dstack([np.array(im), alpha])
    return Image.fromarray(arr, "RGBA")

if __name__ == "__main__":
    im = Image.open(SRC).convert("RGB")
    cut = cutout(im)
    cut.save("_av/EXE_cut.png")
    # 试几种取景，拼一张对比图
    trials = [(1050, 330, 700, 0.40), (1050, 330, 620, 0.40), (1060, 340, 560, 0.42)]
    tiles = []
    for cx, cy, s, fy in trials:
        left = max(0, min(im.width - s, int(cx - s / 2)))
        top = max(0, min(im.height - s, int(cy - fy * s)))
        crop = cut.crop((left, top, left + s, top + s)).resize((OUT, OUT), Image.LANCZOS)
        canvas = gold_bg(OUT).convert("RGBA")
        canvas.alpha_composite(crop)
        tiles.append(canvas.convert("RGB"))
    sheet = Image.new("RGB", (OUT * 3 + 20, OUT), (35, 33, 30))
    for i, t in enumerate(tiles):
        sheet.paste(t, (i * (OUT + 10), 0))
    sheet.resize((sheet.width * 3, OUT * 3), Image.LANCZOS).save("_av/exe_sheet.png")
    print("ok")
