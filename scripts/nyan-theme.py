#!/usr/bin/env python3
import os, math, random, shutil, zipfile, json
from PIL import Image, ImageDraw, ImageOps, ImageFilter

# 用法: SRC_THEME=<解包的 Pixel Perfect 目录> CAT_SIT=<猫图1> CAT_MAT=<猫图2> CAT_FACE=<猫图3> #       OUT_DIR=<输出目录> python3 nyan-theme.py
# 只读取你的猫照片（不会修改/移动原图）；生成的 hwt 可推送到 /sdcard/Huawei/Themes/
import sys as _sys
SRC_THEME = os.environ.get('SRC_THEME', '/tmp/theme_work')
OUT_DIR = os.environ.get('OUT_DIR', '/tmp/nyan_theme_work')
CAT_SIT = os.environ.get('CAT_SIT', '')
CAT_MAT = os.environ.get('CAT_MAT', CAT_SIT)
CAT_FACE = os.environ.get('CAT_FACE', '')
if not (SRC_THEME and CAT_SIT and CAT_FACE):
    print('需要环境变量: SRC_THEME, CAT_SIT, CAT_FACE (CAT_MAT 可选)', file=_sys.stderr); _sys.exit(2)

RAINBOW = [(255,0,0),(255,153,0),(255,255,0),(0,204,0),(0,153,255),(153,51,255)]

def cover(im, w, h):
    im = ImageOps.exif_transpose(im).convert('RGB')
    s = max(w/im.width, h/im.height)
    im = im.resize((max(1,int(im.width*s+0.5)), max(1,int(im.height*s+0.5))), Image.LANCZOS)
    x=(im.width-w)//2; y=(im.height-h)//2
    return im.crop((x,y,x+w,y+h))

def starfield(w, h, seed=7):
    random.seed(seed)
    bg = Image.new('RGB', (w,h), (10,8,32))
    d = ImageDraw.Draw(bg)
    # subtle vertical gradient
    px = bg.load()
    for y in range(h):
        t = y/h
        r = int(8 + 22*(1-abs(t-0.5)*2))
        g = int(6 + 18*(1-abs(t-0.5)*2))
        b = int(28 + 58*(1-abs(t-0.5)*2))
        d.line([(0,y),(w,y)], fill=(r,g,b))
    for _ in range(int(w*h/3500)):
        x=random.randrange(w); y=random.randrange(h)
        c=random.choice([(255,255,255),(255,255,200),(200,220,255),(255,200,255)])
        sz=random.choice([1,1,1,2,2,3])
        d.rectangle([x,y,x+sz,y+sz], fill=c)
    # a few big twinkles
    for _ in range(40):
        x=random.randrange(w); y=random.randrange(h)
        d.line([(x-8,y),(x+8,y)], fill=(255,255,255), width=2)
        d.line([(x,y-8),(x,y+8)], fill=(255,255,255), width=2)
    return bg

PINK = (255, 105, 180); BODY = (244, 178, 102); BORD = (190, 120, 60)
GRAY = (150, 150, 156); DGRAY = (95, 95, 100); EYE = (25, 25, 25)

def draw_nyan(scale=12, trail_cells=24):
    """像素风 Nyan Cat：左侧 rainbow 拖尾 + 右側 pop-tart 身体 + 猫头 + 四条腿"""
    T = max(1, int(trail_cells))
    W = T + 28
    H = 24
    im = Image.new('RGBA', (W*scale, H*scale), (0,0,0,0))
    d = ImageDraw.Draw(im)
    def rect(x,y,w,h,c):
        if x+w <= 0: return
        d.rectangle([x*scale,y*scale,(x+w)*scale-1,(y+h)*scale-1], fill=c)
    # rainbow trail
    for i,c in enumerate(RAINBOW):
        y0 = 8 + i
        for x in range(0, T):
            yy = y0 + (1 if ((x//4 + i) % 3 == 0) else 0)
            rect(x, yy, 1, 1, c)
    # tail
    rect(T-3, 11, 3, 2, GRAY)
    rect(T-4, 10, 2, 2, GRAY)
    # pop-tart body
    rect(T, 6, 15, 12, BORD)
    rect(T+1, 7, 13, 10, BODY)
    # pink frosting
    rect(T+1, 7, 13, 3, PINK)
    rect(T+1, 7, 2, 10, PINK)
    rect(T+12, 7, 2, 10, PINK)
    rect(T+1, 15, 13, 2, PINK)
    # sprinkles
    for (sx,sy,c) in [(3,8,(255,255,255)),(6,9,(0,200,255)),(9,8,(255,255,0)),
                      (4,12,(0,200,0)),(7,13,(255,0,0)),(10,12,(0,0,255)),
                      (3,14,(255,255,0)),(8,10,(255,255,255)),(11,10,(255,140,0))]:
        rect(T+sx, sy, 1, 1, c)
    # cat head
    HX = T + 14
    rect(HX, 8, 12, 9, GRAY)
    rect(HX+1, 5, 3, 4, GRAY)
    rect(HX+8, 5, 3, 4, GRAY)
    rect(HX+2, 5, 1, 1, (255,140,170)); rect(HX+9, 5, 1, 1, (255,140,170))
    rect(HX+2, 12, 8, 4, (225,225,230))
    # eyes
    rect(HX+2, 10, 2, 2, EYE); rect(HX+7, 10, 2, 2, EYE)
    rect(HX+2, 10, 1, 1, (255,255,255)); rect(HX+7, 10, 1, 1, (255,255,255))
    # cheeks
    rect(HX+1, 13, 1, 1, (255,140,170)); rect(HX+10, 13, 1, 1, (255,140,170))
    # nose/mouth
    rect(HX+5, 13, 2, 1, (255,105,140))
    rect(HX+5, 14, 1, 1, EYE); rect(HX+6, 15, 1, 1, EYE)
    # whiskers
    for yy in (12,14):
        rect(HX+11, yy, 1, 1, (80,80,80))
    # legs
    for lx in (T+3, T+7, T+10):
        rect(lx, 18, 2, 3, GRAY)
        rect(lx, 20, 2, 1, DGRAY)
    return im

def paste_nyan(bg, right_x, cy, scale=12, flip=False, trail_cells=None):
    # 让猫头右边对齐 right_x，拖尾往左延伸到画面外（自动裁掉）
    if trail_cells is None:
        trail_cells = int((right_x + 200) / max(1, scale)) - 26
    cat = draw_nyan(scale, max(8, trail_cells))
    if flip:
        cat = ImageOps.mirror(cat)
    x = int(right_x - cat.width)
    y = int(cy - cat.height/2)
    bg.paste(cat, (x, y), cat)
    return bg

def make_theme():
    if os.path.exists(OUT_DIR): shutil.rmtree(OUT_DIR)
    shutil.copytree(SRC_THEME, OUT_DIR)
    # 1) home wallpaper 3013x2020: their cat photo as background + space/rainbow + nyan cat
    w,h = 3013, 2020
    home = cover(Image.open(CAT_SIT), w, h)
    home = Image.blend(home, Image.new('RGB',(w,h),(8,8,32)), 0.38)
    stars = starfield(w,h,seed=11)
    # overlay stars with 35% opacity only where dark
    home = Image.blend(home, Image.composite(stars, home, Image.new('L',(w,h),90)), 0.22)
    paste_nyan(home, w*0.95, h*0.46, scale=34)
    # small rainbow bar bottom
    d=ImageDraw.Draw(home)
    for i,c in enumerate(RAINBOW):
        d.rectangle([0, h-60+i*10, w, h-60+(i+1)*10-1], fill=c)
    home.save(os.path.join(OUT_DIR,'wallpaper/home_wallpaper_0.jpg'), quality=92)
    # 2) lock wallpaper 1441x3040 PNG: cat face photo + rainbow border + small nyan
    lw,lh = 1441,3040
    lock = cover(Image.open(CAT_FACE), lw, lh)
    lock = Image.blend(lock, Image.new('RGB',(lw,lh),(10,8,30)), 0.15)
    d=ImageDraw.Draw(lock)
    for i,c in enumerate(RAINBOW):
        d.rectangle([0, 90+i*18, lw, 90+(i+1)*18-1], fill=c)
        d.rectangle([0, lh-260+i*18, lw, lh-260+(i+1)*18-1], fill=c)
    paste_nyan(lock, lw-80, int(lh*0.16), scale=14)
    lock.save(os.path.join(OUT_DIR,'wallpaper/unlock_wallpaper_0.png'))
    os.remove(os.path.join(OUT_DIR,'wallpaper/unlock_wallpaper_0.jpg'))
    # also replace unlock/lockscreen/bg.jpg 1500x3000 with cat mat photo + rainbow frame
    bg = cover(Image.open(CAT_MAT), 1500, 3000)
    bg = Image.blend(bg, Image.new('RGB',(1500,3000),(8,8,30)), 0.25)
    d=ImageDraw.Draw(bg)
    for i,c in enumerate(RAINBOW):
        d.rectangle([0, 60+i*16, 1500, 60+(i+1)*16-1], fill=c)
    paste_nyan(bg, 1420, 440, scale=16)
    bg.save(os.path.join(OUT_DIR,'unlock/lockscreen/bg.jpg'), quality=92)
    # 3) previews 1080x2376
    pv = cover(Image.open(CAT_SIT), 1080, 2376)
    pv = Image.blend(pv, Image.new('RGB',(1080,2376),(8,8,32)), 0.25)
    stars=starfield(1080,2376,seed=3)
    pv = Image.blend(pv, stars, 0.25)
    paste_nyan(pv, 1040, 900, scale=18)
    pv.save(os.path.join(OUT_DIR,'preview/cover.jpg'), quality=90)
    pv2 = cover(Image.open(CAT_FACE), 1080, 2376)
    d=ImageDraw.Draw(pv2)
    for i,c in enumerate(RAINBOW):
        d.rectangle([0,60+i*14,1080,60+(i+1)*14-1], fill=c)
    paste_nyan(pv2, 1040, 360, scale=15)
    pv2.save(os.path.join(OUT_DIR,'preview/preview_unlock_0.jpg'), quality=90)
    pv3 = cover(Image.open(CAT_MAT),1080,2376)
    pv3 = Image.blend(pv3, Image.new('RGB',(1080,2376),(8,8,32)), 0.25)
    paste_nyan(pv3, 1040, 1050, scale=18)
    pv3.save(os.path.join(OUT_DIR,'preview/preview_icons_0.jpg'), quality=90)
    # 4) description
    desc = '''<?xml version="1.0" encoding="UTF-8"?>
  <HwTheme>
        <title>Nyan Cat Cat</title>
        <title-cn>Nyan Cat 猫咪</title-cn>
        <author>user cat + nyan</author>
        <designer>cat</designer>
        <screen>FHD</screen>
        <version>11.0.0</version>
        <font>Default</font>
        <font-cn>默认</font>
        <briefinfo>Nyan Cat rainbow + your cat photos (only cat-containing pics)</briefinfo>
  </HwTheme>'''
    open(os.path.join(OUT_DIR,'description.xml'),'w').write(desc)
    # info.json（主题管理器本地主题识别需要）
    open(os.path.join(OUT_DIR,'info.json'),'w').write(json.dumps({
        'common_bg': '1A1033', 'card_bg': 'FFE0F4', 'highlight': 'FF4081',
        'main': 'FF4081', 'secondary': '7C4DFF', 'tertiary': '00C853'
    }))
    # 5) zip
    out='Nyan_Cat.hwt'
    if os.path.exists('/tmp/'+out): os.remove('/tmp/'+out)
    with zipfile.ZipFile('/tmp/'+out,'w',zipfile.ZIP_DEFLATED) as z:
        for root,dirs,files in os.walk(OUT_DIR):
            for f in files:
                p=os.path.join(root,f)
                rel=os.path.relpath(p,OUT_DIR)
                z.write(p, rel)
    print('built /tmp/'+out, os.path.getsize('/tmp/'+out))

if __name__ == '__main__':
    make_theme()
