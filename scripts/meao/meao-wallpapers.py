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

def style_card(im):
    blurred = cover(im, W, H).filter(ImageFilter.GaussianBlur(46))
    blurred = ImageEnhance.Brightness(blurred).enhance(0.55)
    base = Image.blend(blurred, vertical_gradient(W, H, (32, 24, 54), (12, 10, 24)), 0.35).convert("RGBA")
    # 中间猫猫圆角卡片
    cw, ch = int(W * 0.80), int(H * 0.54)
    photo = cover(im, cw, ch)
    mask = Image.new("L", (cw, ch), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, cw - 1, ch - 1], radius=64, fill=255)
    cx, cy = (W - cw) // 2, int(H * 0.20)
    shadow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle([cx + 6, cy + 18, cx + cw + 6, cy + ch + 18], radius=64, fill=(0, 0, 0, 150))
    shadow = shadow.filter(ImageFilter.GaussianBlur(28))
    base = Image.alpha_composite(base, shadow)
    base.paste(photo, (cx, cy), mask)
    d = ImageDraw.Draw(base)
    d.rounded_rectangle([cx, cy, cx + cw, cy + ch], radius=64, outline=(255, 255, 255, 110), width=4)
    # 卡片下方小爪印
    paw = (255, 235, 215, 200)
    px, py = W // 2, cy + ch + 150
    d.ellipse([px - 36, py - 18, px + 36, py + 30], fill=paw)
    for ox, oy in [(-48, -48), (-16, -70), (18, -70), (50, -48)]:
        d.ellipse([px + ox - 16, py + oy - 16, px + ox + 16, py + oy + 16], fill=paw)
    return base.convert("RGB")

def style_cathead(im):
    bg = vertical_gradient(W, H, (255, 214, 196), (192, 214, 255))
    # 细网格/云朵点缀
    d = ImageDraw.Draw(bg)
    for y in range(0, H, 6):
        d.line([(0, y), (W, y)], fill=(255, 255, 255,), width=1)
    base = bg.convert("RGBA")
    # 猫头轮廓蒙版
    mw, mh = int(W * 0.84), int(H * 0.55)
    mask = Image.new("L", (mw, mh), 0)
    md = ImageDraw.Draw(mask)
    s = mw / 192.0
    md.rounded_rectangle([22 * s, 44 * s, 170 * s, 178 * s], radius=36 * s, fill=255)
    md.polygon([(24 * s, 66 * s), (40 * s, 10 * s), (88 * s, 44 * s)], fill=255)
    md.polygon([(168 * s, 66 * s), (152 * s, 10 * s), (104 * s, 44 * s)], fill=255)
    mh_fit = int(mh)
    # 让猫头蒙版高度对得上；取 min 缩放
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
    ImageDraw.Draw(shadow).rounded_rectangle([cx + 8, cy + 20, cx + mask.width + 8, cy + mask.height + 20], radius=48, fill=(0, 0, 0, 110))
    shadow = shadow.filter(ImageFilter.GaussianBlur(26))
    base = Image.alpha_composite(base, shadow)
    base.paste(photo, (cx, cy), mask)
    d = ImageDraw.Draw(base)
    d.rounded_rectangle([cx, cy, cx + mask.width, cy + mask.height], radius=48, outline=(255, 255, 255, 180), width=5)
    # 下方猫爪文字
    try:
        d.text((W // 2, cy + mask.height + 130), "Meao", fill=(70, 48, 46, 230), anchor="mm", font_size=90)
    except Exception:
        pass
    return base.convert("RGB")

STYLES = [("card", style_card), ("cathead", style_cathead), ("full", style_full)]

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
        # 用前 3 张（最好每个样式各一张/多猫照时混排）
        step = max(1, len(made) // 3)
        picks = made[::step][:3]
        vout = vdir / "meao_cat_loop.mp4"
        ok = make_video([str(p) for p in picks], str(vout))
        print("video:", vout if ok else "FAILED")
    print("done:", len(made), "wallpapers ->", wpdir)

if __name__ == "__main__":
    main()
