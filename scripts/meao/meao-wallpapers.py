#!/usr/bin/env python3
"""Meao 猫猫壁纸/视频自动生成器。
从你确认含猫的照片（文件或目录）自动生成 1080x2340 的仿 iOS 猫壁纸，并用 ffmpeg
自动合成循环视频（/sdcard/Meao/videos/meao_cat_loop.mp4）。

用法:
  MEAO_CAT_SRC=~/图片/catmeawmeaw.jpg scripts/meao/meao-wallpapers.py --out /tmp/meao-out
  MEAO_CAT_SRC=~/cat-photos scripts/meao/meao-wallpapers.py --out /tmp/meao-out --video
注意: 只读取你的猫照片，不修改原图；生成物默认不进公开仓库。
"""
import argparse, os, subprocess, sys, tempfile
from pathlib import Path
from PIL import Image, ImageDraw, ImageOps, ImageFilter, ImageEnhance

W, H = 1080, 2340

def cover(im, w, h, center=(0.5, 0.5)):
    im = ImageOps.exif_transpose(im).convert("RGB")
    s = max(w / im.width, h / im.height)
    nw, nh = max(1, int(im.width * s + 0.5)), max(1, int(im.height * s + 0.5))
    im = im.resize((nw, nh), Image.LANCZOS)
    x = int((nw - w) * center[0]); y = int((nh - h) * center[1])
    return im.crop((x, y, x + w, y + h))

def fit(im, w, h):
    im = ImageOps.exif_transpose(im).convert("RGB")
    s = min(w / im.width, h / im.height)
    nw, nh = max(1, int(im.width * s + 0.5)), max(1, int(im.height * s + 0.5))
    return im.resize((nw, nh), Image.LANCZOS)

def vertical_gradient(w, h, top, bottom):
    g = Image.new("RGB", (1, h))
    px = g.load()
    for y in range(h):
        t = y / max(1, h - 1)
        px[0, y] = tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(3))
    return g.resize((w, h))

def style_full(im):
    bg = cover(im, W, H)
    bg = ImageEnhance.Color(bg).enhance(0.92)
    bg = ImageEnhance.Brightness(bg).enhance(0.88)
    grad = vertical_gradient(W, H, (10, 10, 18), (6, 6, 10))
    out = Image.blend(bg, grad, 0.22)
    # 上下暗角渐变（给状态栏/Dock 留可读性）
    shade = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(shade)
    for y in range(0, int(H * 0.22)):
        a = int(150 * (1 - y / (H * 0.22)))
        d.line([(0, y), (W, y)], fill=(0, 0, 0, a))
    for y in range(int(H * 0.68), H):
        a = int(175 * ((y - H * 0.68) / (H * 0.32)))
        d.line([(0, y), (W, y)], fill=(0, 0, 0, min(175, a)))
    return Image.alpha_composite(out.convert("RGBA"), shade).convert("RGB")

def _rounded_photo(base, im, cx, cy, cw, ch, radius, shadow_alpha=150, border=(255, 255, 255, 110)):
    photo = cover(im, cw, ch)
    mask = Image.new("L", (cw, ch), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, cw - 1, ch - 1], radius=radius, fill=255)
    shadow = Image.new("RGBA", base.size, (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle([cx + 6, cy + 20, cx + cw + 6, cy + ch + 20], radius=radius, fill=(0, 0, 0, shadow_alpha))
    shadow = shadow.filter(ImageFilter.GaussianBlur(30))
    base = Image.alpha_composite(base, shadow)
    base.paste(photo, (cx, cy), mask)
    d = ImageDraw.Draw(base)
    d.rounded_rectangle([cx, cy, cx + cw, cy + ch], radius=radius, outline=border, width=4)
    return base

def _vignette(base, top_h=0.22, bottom_h=0.30, top_a=150, bottom_a=180):
    shade = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(shade)
    for y in range(0, int(H * top_h)):
        a = int(top_a * (1 - y / (H * top_h)))
        d.line([(0, y), (W, y)], fill=(0, 0, 0, a))
    for y in range(int(H * (1 - bottom_h)), H):
        a = int(bottom_a * ((y - H * (1 - bottom_h)) / (H * bottom_h)))
        d.line([(0, y), (W, y)], fill=(0, 0, 0, min(bottom_a, a)))
    return Image.alpha_composite(base.convert("RGBA"), shade).convert("RGB")

def style_card(im):
    """毛玻璃背景 + 居中圆角照片卡片（干净版，无爪印）"""
    blurred = cover(im, W, H).filter(ImageFilter.GaussianBlur(48))
    blurred = ImageEnhance.Brightness(blurred).enhance(0.50)
    base = Image.blend(blurred, vertical_gradient(W, H, (20, 24, 28), (7, 9, 11)), 0.45).convert("RGBA")
    cw, ch = int(W * 0.80), int(H * 0.54)
    cx, cy = (W - cw) // 2, int(H * 0.17)
    base = _rounded_photo(base, im, cx, cy, cw, ch, 66)
    d = ImageDraw.Draw(base)
    # 卡片下方一条简洁细线（不放猫爪/文字，避免和 Dock/页码点重叠）
    d.rounded_rectangle([W // 2 - 42, cy + ch + 86, W // 2 + 42, cy + ch + 92], radius=3, fill=(255, 255, 255, 150))
    return _vignette(base, 0.12, 0.22, 90, 150)

def style_cathead(im):
    """柔和渐变背景 + 猫头轮廓照片（无爪印）"""
    bg = vertical_gradient(W, H, (255, 222, 206), (196, 216, 255)).convert("RGBA")
    # 柔光圆点装饰
    glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse([-160, 120, 420, 700], fill=(255, 255, 255, 46))
    gd.ellipse([W - 360, H - 720, W + 180, H - 180], fill=(255, 255, 255, 40))
    glow = glow.filter(ImageFilter.GaussianBlur(90))
    base = Image.alpha_composite(bg, glow)
    mw, mh = int(W * 0.84), int(H * 0.55)
    sc = min(mw / 192.0, mh / 192.0) * 0.94
    mask = Image.new("L", (int(192 * sc), int(192 * sc)), 0)
    md = ImageDraw.Draw(mask)
    md.rounded_rectangle([22 * sc, 44 * sc, 170 * sc, 178 * sc], radius=36 * sc, fill=255)
    md.polygon([(24 * sc, 66 * sc), (40 * sc, 10 * sc), (88 * sc, 44 * sc)], fill=255)
    md.polygon([(168 * sc, 66 * sc), (152 * sc, 10 * sc), (104 * sc, 44 * sc)], fill=255)
    photo = cover(im, mask.width, mask.height)
    cx = (W - mask.width) // 2
    cy = int((H - mask.height) * 0.42)
    shadow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle([cx + 8, cy + 22, cx + mask.width + 8, cy + mask.height + 22], radius=48, fill=(0, 0, 0, 90))
    shadow = shadow.filter(ImageFilter.GaussianBlur(28))
    base = Image.alpha_composite(base, shadow)
    base.paste(photo, (cx, cy), mask)
    d = ImageDraw.Draw(base)
    d.rounded_rectangle([cx, cy, cx + mask.width, cy + mask.height], radius=48, outline=(255, 255, 255, 200), width=5)
    try:
        d.text((W // 2, cy + mask.height + 130), "Meao", fill=(70, 48, 46, 230), anchor="mm", font_size=92)
    except Exception:
        pass
    return base.convert("RGB")

def style_glass(im):
    """上方大字 + 下方毛玻璃大卡片（iOS 锁屏/小组件感）"""
    blurred = cover(im, W, H).filter(ImageFilter.GaussianBlur(52))
    blurred = ImageEnhance.Brightness(blurred).enhance(0.52)
    base = Image.blend(blurred, vertical_gradient(W, H, (10, 14, 16), (4, 6, 7)), 0.50).convert("RGBA")
    d = ImageDraw.Draw(base)
    try:
        d.text((W // 2, int(H * 0.115)), "Meao", fill=(255, 255, 255, 235), anchor="mm", font_size=104)
        d.text((W // 2, int(H * 0.185)), "CAT WALLPAPER", fill=(255, 255, 255, 130), anchor="mm", font_size=24)
    except Exception:
        pass
    cw, ch = int(W * 0.86), int(H * 0.56)
    cx, cy = (W - cw) // 2, int(H * 0.30)
    base = _rounded_photo(base, im, cx, cy, cw, ch, 72, 160, (255, 255, 255, 95))
    return _vignette(base, 0.15, 0.22, 100, 140)

def style_full(im):
    """全屏铺满猫照 + 暗角渐变，最简洁"""
    bg = cover(im, W, H)
    bg = ImageEnhance.Color(bg).enhance(0.94)
    bg = ImageEnhance.Brightness(bg).enhance(0.90)
    grad = vertical_gradient(W, H, (10, 12, 18), (6, 7, 10))
    out = Image.blend(bg, grad, 0.18)
    return _vignette(out, 0.22, 0.32, 150, 180)

STYLES = [("card", style_card), ("glass", style_glass), ("cathead", style_cathead), ("full", style_full)]


def make_video(files, out_path):
    if not files:
        return False
    ffmpeg = subprocess.run(["which", "ffmpeg"], capture_output=True, text=True).stdout.strip()
    if not ffmpeg:
        print("!! 未安装 ffmpeg，跳过视频生成", file=sys.stderr)
        return False
    files = files[:3]
    dur = 3.5
    fps = 12
    vw, vh = 720, 1560  # 视频 720x1560，手机播放时放大 1.5 倍，生成快且清晰
    cmd = [ffmpeg, "-y", "-loglevel", "error"]
    for f in files:
        cmd += ["-loop", "1", "-t", str(dur), "-i", f]
    fc = []
    for i in range(len(files)):
        fc.append(f"[{i}:v]scale={vw}:{vh}:force_original_aspect_ratio=increase,crop={vw}:{vh},fps={fps},format=yuv420p,fade=t=in:st=0:d=0.6,fade=t=out:st={dur-0.6}:d=0.6[v{i}]")
    fc.append("".join(f"[v{i}]" for i in range(len(files))) + f"concat=n={len(files)}:v=1:a=0[out]")
    cmd += ["-filter_complex", ";".join(fc), "-map", "[out]", "-c:v", "libx264", "-preset", "ultrafast",
            "-crf", "26", "-pix_fmt", "yuv420p", "-r", str(fps), "-movflags", "+faststart", out_path]
    r = subprocess.run(cmd, capture_output=True, text=True)
    if r.returncode != 0:
        print("ffmpeg fail:", r.stderr[-400:], file=sys.stderr)
        return False
    return os.path.exists(out_path) and os.path.getsize(out_path) > 1000

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--src", default=os.environ.get("MEAO_CAT_SRC", ""), help="含猫照片的文件或目录")
    ap.add_argument("--out", default="/tmp/meao-out")
    ap.add_argument("--video", action="store_true", help="同时用 ffmpeg 自动生成循环视频")
    args = ap.parse_args()
    if not args.src:
        print("需要 --src 或环境变量 MEAO_CAT_SRC（只放已确认有猫的照片）", file=sys.stderr); sys.exit(2)
    src = Path(os.path.expanduser(args.src))
    files = []
    if src.is_file():
        files = [src]
    elif src.is_dir():
        for ext in ("*.jpg", "*.jpeg", "*.png", "*.JPG", "*.JPEG", "*.PNG"):
            files += sorted(src.glob(ext))
    files = [f for f in files if f.is_file()]
    if not files:
        print("没有找到图片:", src, file=sys.stderr); sys.exit(1)
    outdir = Path(args.out)
    wpdir = outdir / "wallpapers"; vdir = outdir / "videos"
    wpdir.mkdir(parents=True, exist_ok=True); vdir.mkdir(parents=True, exist_ok=True)
    for old in list(wpdir.glob("meao_*.jpg")): old.unlink()
    made = []
    idx = 0
    for f in files:
        try:
            im = Image.open(f)
        except Exception as e:
            print("skip", f, e); continue
        for name, fn in STYLES:
            idx += 1
            img = fn(im)
            dest = wpdir / f"meao_{idx:02d}_{name}.jpg"
            img.save(dest, "JPEG", quality=90, subsampling=1)
            made.append(dest)
            print("wallpaper:", dest)
    if args.video and made:
        # 从生成的壁纸里均匀挑 4 张合成循环视频
        picks = [made[i] for i in sorted({int(round(k * (len(made) - 1) / 3.0)) for k in range(4)})]
        vout = vdir / "meao_cat_loop.mp4"
        ok = make_video([str(p) for p in picks], str(vout))
        print("video:", vout if ok else "FAILED")
    print("done:", len(made), "wallpapers ->", wpdir)

if __name__ == "__main__":
    main()
