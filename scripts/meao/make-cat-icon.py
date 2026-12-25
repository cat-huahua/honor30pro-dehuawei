#!/usr/bin/env python3
"""生成 Meao 自家猫脸图标（不含任何私人照片，可安全放公开仓库/构建时生成）。"""
import sys, math
from PIL import Image, ImageDraw, ImageFilter

def main(out):
    S = 512
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    # iOS 风格圆角底 + 渐变
    bg = Image.new("RGB", (S, S), (255, 190, 140))
    px = bg.load()
    for y in range(S):
        for x in range(S):
            t = (x / S + y / S) / 2
            px[x, y] = (int(255 - 25 * t), int(184 - 40 * t), int(150 + 55 * t))
    mask = Image.new("L", (S, S), 0)
    ImageDraw.Draw(mask).rounded_rectangle([24, 24, S - 24, S - 24], radius=116, fill=255)
    im.paste(bg, (0, 0), mask)
    d = ImageDraw.Draw(im)
    # 猫耳朵 + 猫头
    cream = (255, 248, 235, 255)
    pink = (255, 168, 176, 255)
    d.polygon([(118, 196), (160, 82), (244, 168)], fill=cream)
    d.polygon([(394, 196), (352, 82), (268, 168)], fill=cream)
    d.polygon([(146, 180), (168, 118), (216, 166)], fill=pink)
    d.polygon([(366, 180), (344, 118), (296, 166)], fill=pink)
    d.ellipse([104, 160, 408, 420], fill=cream)
    # 眼睛
    dark = (68, 50, 46, 255)
    d.arc([164, 238, 236, 310], 15, 165, fill=dark, width=15)
    d.arc([276, 238, 348, 310], 15, 165, fill=dark, width=15)
    # 鼻子和嘴
    d.polygon([(240, 326), (272, 326), (256, 344)], fill=pink)
    d.arc([222, 336, 256, 366], 0, 120, fill=dark, width=9)
    d.arc([256, 336, 290, 366], 60, 180, fill=dark, width=9)
    # 胡须
    for dy in (-8, 12, 32):
        d.line([(74, 330 + dy), (150, 346 + dy)], fill=dark, width=8)
        d.line([(438, 330 + dy), (362, 346 + dy)], fill=dark, width=8)
    # 高光
    d.ellipse([176, 352, 206, 382], fill=(255, 220, 200, 160))
    im.resize((192, 192), Image.LANCZOS).save(out)
    print("icon:", out)

if __name__ == "__main__":
    main(sys.argv[1])
