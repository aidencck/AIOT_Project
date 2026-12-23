#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
gen_short_ad.py — 由分镜确定性合成 15s / 9:16 短视频（成品层）
输入: marketing/20-video/storyboard.md 的四段结构 + 锚定卡数值
输出: marketing/20-video/short-ad-9x16-v1.mp4  (1080x1920, 30fps, H.264 yuv420p)
依赖: PIL + numpy + ffmpeg（本机实测可用）
说明: 逐帧渲染经 stdin 直灌 ffmpeg rawvideo，不落中间帧，保证可复现与速度。
"""
import subprocess, sys, os, math
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter

W, H, FPS, DUR = 1080, 1920, 30, 15
TOTAL = FPS * DUR
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "20-video", "short-ad-9x16-v1.mp4")
OUT = os.path.abspath(OUT)

FONT = "/System/Library/Fonts/Supplemental/Arial Unicode.ttf"
PRIMARY = (15, 23, 42)      # #0f172a
ACCENT = (56, 189, 248)     # #38bdf8
SUCCESS = (34, 197, 94)     # #22c55e
BG = (2, 6, 23)             # #020617
INK = (226, 232, 240)

def font(sz, bold=False):
    try:
        return ImageFont.truetype(FONT, sz)
    except Exception:
        return ImageFont.load_default()

def vgrad(w, h, top, bot):
    t = np.linspace(0, 1, h, dtype=np.float32)[:, None]
    arr = (np.array(top, np.float32) * (1 - t) + np.array(bot, np.float32) * t)
    img = np.repeat(arr[:, None, :], w, axis=1).astype(np.uint8)
    return Image.fromarray(img, "RGB")

def radial_glow(size, center, radius, color, strength=1.0):
    w, h = size
    yy, xx = np.mgrid[0:h, 0:w]
    d = np.sqrt((xx - center[0]) ** 2 + (yy - center[1]) ** 2)
    a = np.clip(1 - d / radius, 0, 1) ** 2 * strength
    layer = np.zeros((h, w, 4), np.uint8)
    layer[..., 0], layer[..., 1], layer[..., 2] = color
    layer[..., 3] = (a * 255).astype(np.uint8)
    return Image.fromarray(layer, "RGBA")

def draw_hub(S=1400):
    """确定性绘制家庭网关：圆柱机身 + 顶部青色光环 + 状态点。"""
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    cx, cy = S // 2, S // 2
    # 投影光晕
    g = radial_glow((S, S), (cx, cy), S * 0.5, ACCENT, 0.55)
    im = Image.alpha_composite(im, g)
    d = ImageDraw.Draw(im)
    # 底部阴影
    sh = radial_glow((S, S), (cx, int(cy + S * 0.30)), S * 0.30, (0, 0, 0), 0.8)
    im = Image.alpha_composite(im, sh)
    d = ImageDraw.Draw(im)
    bw, bh = int(S * 0.46), int(S * 0.60)
    x0, y0 = cx - bw // 2, cy - bh // 2
    x1, y1 = cx + bw // 2, cy + bh // 2
    body = vgrad(bw, bh, (24, 34, 56), (8, 12, 26)).convert("RGBA")
    mask = Image.new("L", (bw, bh), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, bw - 1, bh - 1], radius=int(bw * 0.16), fill=255)
    im.paste(body, (x0, y0), mask)
    d = ImageDraw.Draw(im)
    # 机身右侧高光
    d.rounded_rectangle([x1 - int(bw * 0.10), y0 + int(bh * 0.06), x1 - int(bw * 0.03), y1 - int(bh * 0.06)],
                        radius=int(bw * 0.05), fill=(60, 80, 120, 90))
    # 顶部光环（同心圆，避免宽线异常）
    rcy = y0 + int(bh * 0.10)
    for rr, wd, alpha in ((int(bw * 0.30), 10, 70), (int(bw * 0.30), 6, 180), (int(bw * 0.30), 3, 255)):
        d.ellipse([cx - rr, rcy - rr // 4, cx + rr, rcy + rr // 4], outline=ACCENT + (alpha,), width=wd)
    # 状态点
    d.ellipse([x0 + int(bw * 0.14), y1 - int(bh * 0.20), x0 + int(bw * 0.14) + 26, y1 - int(bh * 0.20) + 26],
              fill=SUCCESS)
    d.ellipse([x0 + int(bw * 0.14), y1 - int(bh * 0.20) + 44, x0 + int(bw * 0.14) + 26, y1 - int(bh * 0.20) + 70],
              fill=(120, 140, 170))
    # 底部格栅
    for i in range(5):
        gy = y1 - int(bh * 0.13) + i * 14
        d.rounded_rectangle([x0 + int(bw * 0.55), gy, x1 - int(bw * 0.12), gy + 6], radius=3, fill=(70, 90, 125))
    return im

def text_layer(lines, alpha):
    """lines: [(text, font, color, y, spacing_after)] 居中绘制到全屏 RGBA。"""
    lay = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(lay)
    y = lines[0][3]
    for txt, f, col, yy, gap in lines:
        w = d.textlength(txt, font=f)
        d.text(((W - w) / 2, yy), txt, font=f, fill=col + (255,))
        y = yy + gap
    if alpha < 1.0:
        a = lay.getchannel("A").point(lambda v: int(v * alpha))
        lay.putalpha(a)
    return lay

def envelope(t, start, end, fin=0.28, fout=0.22):
    if t < start or t > end:
        return 0.0
    if t < start + fin:
        return (t - start) / fin
    if t > end - fout:
        return max(0.0, (end - t) / fout)
    return 1.0

BASE = vgrad(W, H, BG, (14, 22, 44))
BASE = Image.alpha_composite(BASE.convert("RGBA"),
                             radial_glow((W, H), (W // 2, int(H * 0.40)), W * 0.95, ACCENT, 0.16))
HUB = draw_hub(1400)

SECTIONS = [
    (0.0, 2.0, "hook"),
    (2.0, 8.0, "value"),
    (8.0, 12.5, "proof"),
    (12.5, 15.0, "cta"),
]

def section_text(name):
    if name == "hook":
        return text_layer([
            ("你家的灯，点了「开」", font(96), INK, int(H * 0.62), 0),
            ("真的开了吗？", font(120, True), ACCENT, int(H * 0.62) + 130, 0),
            ("Did it actually turn on?", font(46), (150, 170, 195), int(H * 0.62) + 290, 0),
        ], 1.0)
    if name == "value":
        return text_layer([
            ("指令闭环 Command Loop", font(84, True), INK, int(H * 0.56), 0),
            ("期望 → 下发 → 回执 → 收敛", font(62), ACCENT, int(H * 0.56) + 120, 0),
            ("desired → dispatched → acked → converged", font(40), (150, 170, 195), int(H * 0.56) + 215, 0),
            ("多租户 SQL 层隔离 · 签名接入 HMAC_SHA256 · Redis Stream 不丢消息", font(38), INK, int(H * 0.56) + 300, 0),
        ], 1.0)
    if name == "proof":
        return text_layer([
            ("千级设备并发实测", font(76), INK, int(H * 0.54), 0),
            ("1.0000", font(170, True), SUCCESS, int(H * 0.54) + 120, 0),
            ("影子收敛率 shadow_converged_rate", font(44), (150, 170, 195), int(H * 0.54) + 330, 0),
            ("342.847 ms", font(120, True), ACCENT, int(H * 0.54) + 420, 0),
            ("p95 延迟 · 1,000 devices", font(44), (150, 170, 195), int(H * 0.54) + 580, 0),
        ], 1.0)
    if name == "cta":
        lay = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        d = ImageDraw.Draw(lay)
        t1, f1 = "一网关，全屋智联", font(104, True)
        t2, f2 = "One Hub. Whole-Home Intelligence.", font(48)
        w1 = d.textlength(t1, font=f1)
        d.text(((W - w1) / 2, int(H * 0.55)), t1, font=f1, fill=INK + (255,))
        w2 = d.textlength(t2, font=f2)
        d.text(((W - w2) / 2, int(H * 0.55) + 140), t2, font=f2, fill=ACCENT + (255,))
        btn, fb = "评论区回复「网关」领首发权益", font(44)
        wb = d.textlength(btn, font=fb)
        bx0, by0 = (W - wb) / 2 - 40, int(H * 0.55) + 250
        d.rounded_rectangle([bx0, by0, bx0 + wb + 80, by0 + 96], radius=48, fill=ACCENT + (255,))
        d.text(((W - wb) / 2, by0 + 22), btn, font=fb, fill=(4, 10, 22, 255))
        return lay
    return Image.new("RGBA", (W, H), (0, 0, 0, 0))

TEXTS = {n: section_text(n) for _, _, n in SECTIONS}

def render(t):
    frame = BASE.copy()
    # Ken Burns: 全局缓慢放大（按 crop）
    s = 1.0 + 0.10 * (t / DUR)
    cw, ch = int(1400 / s), int(1400 / s)
    x0, y0 = (1400 - cw) // 2, (1400 - ch) // 2
    hub = HUB.crop((x0, y0, x0 + cw, y0 + ch)).resize((880, 880), Image.LANCZOS)
    # 分段落位
    cur = next(n for a, b, n in SECTIONS if a <= t < b) if t < DUR else "cta"
    hub_y = int(H * 0.10) if cur in ("hook", "proof") else int(H * 0.06)
    frame.alpha_composite(hub, ((W - 880) // 2, hub_y))
    # 段落文字淡入淡出
    for a, b, n in SECTIONS:
        al = envelope(t, a, b)
        if al > 0:
            layer = TEXTS[n].copy()
            if al < 1.0:
                layer.putalpha(layer.getchannel("A").point(lambda v: int(v * al)))
            frame.alpha_composite(layer)
    d = ImageDraw.Draw(frame)
    # 顶部品牌
    d.text((56, 56), "AIOT Cloud", font=font(52, True), fill=ACCENT + (235,))
    d.text((56, 122), "一网关，全屋智联", font=font(36), fill=(150, 170, 195, 220))
    # 底部进度条
    d.rounded_rectangle([56, H - 72, W - 56, H - 60], radius=6, fill=(40, 55, 85, 200))
    pw = int((W - 112) * (t / DUR))
    d.rounded_rectangle([56, H - 72, 56 + pw, H - 60], radius=6, fill=ACCENT + (255,))
    return frame.convert("RGB")

def main():
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    cmd = [
        "ffmpeg", "-y", "-hide_banner", "-loglevel", "error",
        "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{W}x{H}", "-r", str(FPS), "-i", "-",
        "-f", "lavfi", "-i", "anullsrc=r=48000:cl=stereo",
        "-c:v", "libx264", "-preset", "medium", "-crf", "20", "-pix_fmt", "yuv420p",
        "-c:a", "aac", "-b:a", "128k", "-shortest", "-movflags", "+faststart", OUT,
    ]
    p = subprocess.Popen(cmd, stdin=subprocess.PIPE)
    for i in range(TOTAL):
        p.stdin.write(render(i / FPS).tobytes())
        if i % 60 == 0:
            sys.stderr.write(f"\rframe {i}/{TOTAL}")
    p.stdin.close()
    rc = p.wait()
    sys.stderr.write("\n")
    print(f"rc={rc} -> {OUT}")
    return rc

if __name__ == "__main__":
    sys.exit(main())
