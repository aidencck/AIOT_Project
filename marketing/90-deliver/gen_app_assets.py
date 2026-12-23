#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Deterministic composer for AIOT marketing app-store assets (icon / feature graphic / screenshots).
No external logos, no AI watermark, exact platform pixel sizes, no alpha (JPEG)."""
import os
import numpy as np
from PIL import Image, ImageDraw, ImageFont

OUT = "/Users/aiden/Projects/AIOT-java/marketing/30-app-assets"
FONT = "/System/Library/Fonts/Supplemental/Arial Unicode.ttf"

PRIMARY = (15, 23, 42)
ACCENT = (56, 189, 248)
SUCCESS = (34, 197, 94)
BG = (2, 6, 23)
WHITE = (244, 248, 253)
MUTED = (148, 163, 184)
LINE = (51, 65, 85)


def F(sz):
    return ImageFont.truetype(FONT, sz)


def linear(size, c1, c2, diagonal=False):
    w, h = size
    xs = np.linspace(0.0, 1.0, w)
    ys = np.linspace(0.0, 1.0, h)
    t = (xs[None, :] + ys[:, None]) / 2.0 if diagonal else np.tile(xs, (h, 1))
    a = np.array(c1, float)
    b = np.array(c2, float)
    arr = a[None, None, :] + (b - a)[None, None, :] * t[:, :, None]
    return Image.fromarray(arr.astype("uint8"), "RGB")


def rrect(d, box, r, fill=None, outline=None, width=1):
    d.rounded_rectangle(box, radius=r, fill=fill, outline=outline, width=width)


def ctext(d, cx, y, s, f, fill, anchor="mm", sw=0, sf=None):
    d.text((cx, y), s, font=f, fill=fill, anchor=anchor,
           stroke_width=sw, stroke_fill=sf or fill)


def save_jpg(img, name):
    p = os.path.join(OUT, name)
    img.convert("RGB").save(p, "JPEG", quality=95, optimize=True)
    print("wrote", p, img.size)


# ---------------- App icon 1024x1024 ----------------
def build_icon(S=3):
    W = H = 1024 * S
    img = linear((W, H), PRIMARY, BG, diagonal=True)
    d = ImageDraw.Draw(img)
    # inner glow ring
    cx = W // 2
    cy = int(H * 0.50)
    for rr, br, wd in ((0.30, 1.0, 0.020), (0.345, 0.5, 0.010), (0.255, 0.5, 0.010)):
        r = int(W * rr)
        col = tuple(int(c * br) for c in ACCENT)
        d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=col, width=max(1, int(W * wd)))
    # house glyph inside ring
    hw = int(W * 0.20)
    hh = int(W * 0.16)
    bx = cx - hw
    by = cy + int(hh * 0.55)
    roof = [(cx, cy - hh), (cx + hw, cy + int(hh * 0.02)), (cx - hw, cy + int(hh * 0.02))]
    d.polygon(roof, fill=ACCENT)
    rrect(d, [bx + int(hw * 0.18), cy + int(hh * 0.02), bx + hw * 2 - int(hw * 0.18), by + hh],
          int(hw * 0.10), fill=WHITE)
    # wifi arcs above roof
    for i, rr in enumerate((int(W * 0.075), int(W * 0.11), int(W * 0.145))):
        d.arc([cx - rr, cy - hh - rr, cx + rr, cy - hh + rr], 210, 330,
              fill=SUCCESS, width=int(W * 0.012))
    # center dot for wifi
    dotr = int(W * 0.012)
    d.ellipse([cx - dotr, cy - hh - dotr * 2, cx + dotr, cy - hh + dotr], fill=SUCCESS)
    return img.resize((1024, 1024), Image.LANCZOS)


# ---------------- Feature graphic 1024x500 ----------------
def build_feature(S=3):
    W, H = 1024 * S, 500 * S
    img = linear((W, H), (10, 18, 36), (7, 42, 66), diagonal=True)
    d = ImageDraw.Draw(img)
    # accent chevrons (right)
    for i in range(4):
        x = int(W * (0.62 + i * 0.075))
        d.polygon([(x, int(H * 0.62)), (x + int(W * 0.05), int(H * 0.62)),
                   (x + int(W * 0.05) - int(W * 0.03), int(H * 0.75)),
                   (x - int(W * 0.03), int(H * 0.75))],
                  fill=(ACCENT[0], ACCENT[1], ACCENT[2]) if i == 0 else (30, 90, 130))
    m = int(min(W, H) * 0.06)
    ctext(d, m, int(H * 0.30), "AIOT Cloud", F(int(H * 0.073)), ACCENT, anchor="lm", sw=1)
    ctext(d, m, int(H * 0.49), "One Hub.", F(int(H * 0.145)), WHITE, anchor="lm", sw=2)
    ctext(d, m, int(H * 0.68), "Whole-Home Intelligence.", F(int(H * 0.093)), (200, 224, 243), anchor="lm", sw=1)
    return img.resize((1024, 500), Image.LANCZOS)


# ---------------- Screenshots ----------------
def draw_phone(d, box, scale, variant):
    x0, y0, x1, y1 = box
    W = x1 - x0
    r = int(W * 0.075)
    # shadow
    rrect(d, [x0 + 6 * scale, y0 + 10 * scale, x1 + 6 * scale, y1 + 10 * scale], r, fill=(3, 8, 18))
    # body
    rrect(d, [x0, y0, x1, y1], r, fill=(8, 13, 26), outline=(60, 76, 100), width=max(1, 2 * scale))
    pad = int(W * 0.045)
    sx0, sy0, sx1, sy1 = x0 + pad, y0 + pad, x1 - pad, y1 - pad
    rrect(d, [sx0, sy0, sx1, sy1], int(r * 0.8), fill=(11, 18, 34))
    sw = sx1 - sx0
    # status bar
    rrect(d, [sx0 + int(sw * 0.06), sy0 + int(sw * 0.05), sx0 + int(sw * 0.10), sy0 + int(sw * 0.072)], 99, fill=MUTED)
    rrect(d, [sx1 - int(sw * 0.22), sy0 + int(sw * 0.05), sx1 - int(sw * 0.06), sy0 + int(sw * 0.072)], 99, fill=MUTED)
    # header
    ctext(d, sx0 + int(sw * 0.07), sy0 + int(sw * 0.20), "AIoT Hub", F(int(sw * 0.085)), WHITE, anchor="lm", sw=1)
    ctext(d, sx0 + int(sw * 0.07), sy0 + int(sw * 0.30), "Connected · 1,000 devices", F(int(sw * 0.052)), SUCCESS, anchor="lm")
    # cards
    lab = {"dashboard": ["Living Room", "Climate", "Security", "Scenes"],
           "stats": ["Online 1000", "Converged 100%", "p95 342ms", "Stream OK"],
           "security": ["Signed Auth", "Token Provision", "Home RBAC", "ACK + DLQ"]}[variant]
    cy = sy0 + int(sw * 0.40)
    ch = int(sw * 0.145)
    gap = int(sw * 0.033)
    for i, t in enumerate(lab):
        rrect(d, [sx0 + int(sw * 0.06), cy, sx1 - int(sw * 0.06), cy + ch], int(ch * 0.28),
              fill=(17, 27, 48), outline=LINE, width=max(1, scale))
        rrect(d, [sx0 + int(sw * 0.085), cy + int(ch * 0.30), sx0 + int(sw * 0.085) + int(ch * 0.4),
                  cy + int(ch * 0.70)], int(ch * 0.2), fill=ACCENT if i % 2 == 0 else SUCCESS)
        ctext(d, sx0 + int(sw * 0.18), cy + ch // 2, t, F(int(sw * 0.058)), (215, 228, 244), anchor="lm")
        cy += ch + gap
    # pill button
    rrect(d, [sx0 + int(sw * 0.06), sy1 - int(sw * 0.16), sx1 - int(sw * 0.06), sy1 - int(sw * 0.055)],
          int(sw * 0.055), fill=ACCENT)
    ctext(d, (sx0 + sx1) // 2, sy1 - int(sw * 0.108), "Add Device", F(int(sw * 0.058)), (8, 14, 28), anchor="mm", sw=1)


def build_screenshot(W, H, name, cn, en, variant, S=2):
    w, h = W * S, H * S
    img = linear((w, h), PRIMARY, BG, diagonal=True)
    d = ImageDraw.Draw(img)
    # top headline block
    ctext(d, w // 2, int(h * 0.045), "AIOT Cloud", F(int(w * 0.035)), ACCENT, anchor="mm", sw=1)
    ctext(d, w // 2, int(h * 0.098), cn, F(int(w * 0.078)), WHITE, anchor="mm", sw=2)
    ctext(d, w // 2, int(h * 0.140), en, F(int(w * 0.040)), MUTED, anchor="mm")
    # device
    dw = int(w * 0.72) if W < H else int(w * 0.6)
    dh = int(dw / 0.465)
    dx = (w - dw) // 2
    dy = int(h * 0.185)
    if dy + dh > h - int(h * 0.02):
        dh = h - int(h * 0.02) - dy
        dw = int(dh * 0.465)
        dx = (w - dw) // 2
    draw_phone(d, (dx, dy, dx + dw, dy + dh), S, variant)
    return img.resize((W, H), Image.LANCZOS)


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    save_jpg(build_icon(), "app-icon.jpg")
    save_jpg(build_feature(), "feature-graphic.jpg")

    ios = [
        ("ios-01", "一网关，全屋智联", "One Hub. Whole-Home Intelligence.", "dashboard"),
        ("ios-02", "千级并发，闭环收敛 100%", "1,000 devices, 100% convergence.", "stats"),
        ("ios-03", "签名认证接入，事件流不丢消息", "Signed onboarding, no-loss stream.", "security"),
    ]
    for n, cn, en, v in ios:
        save_jpg(build_screenshot(1206, 2622, n, cn, en, v), f"{n}.jpg")

    android = [
        ("android-01", "一网关，全屋智联", "One Hub. Whole-Home Intelligence.", "dashboard"),
        ("android-02", "家庭角色细粒度权限", "Fine-grained home RBAC.", "security"),
        ("android-03", "端到端指令闭环", "End-to-end command loop.", "stats"),
    ]
    for n, cn, en, v in android:
        save_jpg(build_screenshot(1080, 1920, n, cn, en, v), f"{n}.jpg")
