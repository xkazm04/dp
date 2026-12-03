"""The night city seen through the studio's windows: a panorama strip drawn in code, so it can be rebuilt.

    python tools/art/skyline.py [out dir]     (Pillow and numpy; no Blender)

Writes skyline_night.jpg, 4096 x 1024, for an inward-facing arc the app wraps behind the studio's back wall (the left
edge of the image is the arc's left end). From the top: a deep navy sky with faint stars, lightening to a dusky violet
haze at the horizon; three bands of towers, the farthest pale and hazy, the nearest dark, their windows lit warm or cool
at random; a few red aviation lights on the tallest roofs. Seeded, so every run draws the same city.
"""
import sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

W, H = 4096, 1024
HORIZON = int(H * 0.78)  # the street line, hidden under the window sills
rng = np.random.default_rng(20261203)


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


# The sky: navy at the top to a violet haze just above the horizon.
top, mid, haze = (5, 9, 24), (12, 20, 48), (52, 40, 78)
sky = np.zeros((H, W, 3), dtype=np.float32)
for y in range(H):
    t = y / HORIZON
    c = lerp(top, mid, min(t / 0.6, 1)) if t < 0.6 else lerp(mid, haze, min((t - 0.6) / 0.4, 1))
    sky[y, :] = c
img = Image.fromarray(sky.astype(np.uint8))
d = ImageDraw.Draw(img)

# Stars: sparse, faint, only high in the sky.
for _ in range(420):
    x, y = rng.integers(0, W), rng.integers(0, int(HORIZON * 0.55))
    v = int(rng.integers(70, 170))
    d.point((x, y), fill=(v, v, min(255, v + 30)))


def band(base, height_range, width_range, body, lit_share, window_alpha, seed_shift):
    """One band of towers along the strip, each with a grid of windows, some lit."""
    x = -int(rng.integers(0, 60))
    roofs = []
    while x < W:
        w = int(rng.integers(*width_range))
        h = int(rng.integers(*height_range))
        top_y = base - h
        d.rectangle((x, top_y, x + w, H), fill=body)
        # A setback or a crown on some towers.
        if rng.random() < 0.3:
            cw = max(8, w // 3)
            ch = int(rng.integers(10, 40))
            d.rectangle((x + (w - cw) // 2, top_y - ch, x + (w + cw) // 2, top_y), fill=body)
            roofs.append((x + w // 2, top_y - ch))
        else:
            roofs.append((x + w // 2, top_y))
        # Windows: a grid, each lit with the band's share, warm or cool.
        step_x, step_y = 7 + seed_shift, 9 + seed_shift
        for wy in range(top_y + 6, base - 4, step_y):
            for wx in range(x + 4, x + w - 4, step_x):
                if rng.random() < lit_share:
                    warm = rng.random() < 0.7
                    c = (255, 196, 120) if warm else (170, 210, 255)
                    k = window_alpha * (0.55 + 0.45 * rng.random())
                    col = lerp(body, c, k)
                    d.rectangle((wx, wy, wx + 2 + seed_shift // 2, wy + 3 + seed_shift // 2), fill=col)
        x += w + int(rng.integers(0, 14))
    return roofs


band(HORIZON - 10, (120, 330), (40, 110), (34, 32, 62), 0.10, 0.45, 0)       # far: pale with haze
far = img.filter(ImageFilter.GaussianBlur(1.6))
img.paste(far)
d = ImageDraw.Draw(img)
band(HORIZON, (90, 260), (60, 150), (18, 20, 40), 0.16, 0.75, 1)            # middle
roofs = band(HORIZON + 40, (40, 200), (90, 220), (8, 10, 22), 0.20, 0.9, 2)  # near and dark

# Aviation lights on the tallest near roofs.
for rx, ry in sorted(roofs, key=lambda r: r[1])[:9]:
    d.ellipse((rx - 3, ry - 6, rx + 3, ry), fill=(255, 70, 60))

# A soft glow of the streets above the horizon line, behind everything: added light, so it lifts the haze.
glow = np.zeros((H, W, 3), dtype=np.float32)
for y in range(H):
    t = max(0.0, 1 - abs(y - HORIZON) / 140)
    glow[y, :] = (60 * t * t, 34 * t * t, 22 * t * t)
out = np.clip(np.asarray(img, dtype=np.float32) + glow, 0, 255).astype(np.uint8)

path = (sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets/art") + "/skyline_night.jpg"
Image.fromarray(out).save(path, quality=86, optimize=True)
print(f"wrote {path}")
