"""Reel Vale «Mi lista de Navidad» — voz en off, sin subtítulos."""
import subprocess, math
from PIL import Image, ImageDraw, ImageFont, ImageFilter
W, H, FPS = 1080, 1920, 30
SRC = "/home/user/alza/marketing/reel-vale-navidad/fuentes/"
F = "/usr/share/fonts/opentype/inter/"
ICON = "/home/user/alza/MonAvi/Resources/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png"
GREEN = (52, 211, 153)
ease = lambda x: 1 - (1 - min(max(x, 0), 1)) ** 3
clamp = lambda v, a=0, b=1: max(a, min(b, v))
font = lambda n, s: ImageFont.truetype(F + n, s)

def frames(src, ss, dur):
    vf = f"fps={FPS},scale={W}:{H}:force_original_aspect_ratio=increase,crop={W}:{H}"
    p = subprocess.Popen(["ffmpeg", "-v", "error", "-ss", str(ss), "-t", str(dur + 0.1), "-i", src, "-vf", vf,
                          "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], stdout=subprocess.PIPE)
    out, n = [], int(round(dur * FPS))
    while len(out) < n:
        b = p.stdout.read(W * H * 3)
        if len(b) < W * H * 3: break
        out.append(Image.frombytes("RGB", (W, H), b))
    p.kill(); p.wait()
    while len(out) < n: out.append(out[-1])
    return out

# Línea de tiempo (voz: «presupuesto?» 3.92 · «MonAvi,» 6.16 · «Así veo» 9.28 ·
# «¡Y cuando» 12.06 · «Pruébala» 15.34 · fin 20.69)
T1, T2, T3, T4, T5, T6, TOTAL = 0.0, 4.20, 9.24, 11.95, 13.55, 17.55, 21.60
META_IN = 6.25
CTA_IN = 15.30
XF = 6  # cuadros de fundido entre escenas

mock = {k: Image.open(f"scr_{k}.png").convert("RGBA") for k in ("meta", "hoy")}
cel = [Image.open(f"cel/{i:03d}.png").convert("RGBA") for i in range(60)]

def paste_scaled(base, im, cx, top, scale, alpha=1.0):
    w, h = int(im.width * scale), int(im.height * scale)
    im2 = im.resize((w, h), Image.LANCZOS)
    if alpha < 1:
        im2.putalpha(im2.split()[3].point(lambda v: int(v * alpha)))
    base.paste(im2, (int(cx - w / 2), int(top)), im2)

def badge(d, cx, cy, s=1.0):
    bw, bh = int(430 * s), int(128 * s); x0, y0 = cx - bw // 2, cy - bh // 2
    d.rounded_rectangle((x0, y0, x0 + bw, y0 + bh), radius=int(28 * s), fill=(0, 0, 0, 240), outline=(255, 255, 255, 110), width=3)
    ax, ay = x0 + int(70 * s), cy
    d.line((ax, ay - 30 * s, ax, ay + 16 * s), fill=GREEN, width=int(9 * s))
    d.polygon([(ax - 22 * s, ay + 2 * s), (ax + 22 * s, ay + 2 * s), (ax, ay + 28 * s)], fill=GREEN)
    d.line((ax - 26 * s, ay + 38 * s, ax + 26 * s, ay + 38 * s), fill=GREEN, width=int(7 * s))
    d.text((x0 + int(125 * s), y0 + int(22 * s)), "Descárgala en la", font=font("Inter-Medium.otf", int(30 * s)), fill="white")
    d.text((x0 + int(122 * s), y0 + int(52 * s)), "App Store", font=font("Inter-Bold.otf", int(58 * s)), fill="white")

PRICE = "14 días gratis, luego $4.99 al mes"
cta = Image.new("RGBA", (W, H), (0, 0, 0, 0)); d = ImageDraw.Draw(cta)
for yy in range(1380, H):  # sombra suave abajo para que se lea
    d.line((0, yy, W, yy), fill=(0, 0, 0, int(150 * (yy - 1380) / (H - 1380))))
badge(d, W // 2, 1600)
f = font("Inter-Bold.otf", 40)
d.text(((W - d.textlength(PRICE, font=f)) / 2, 1690), PRICE, font=f, fill="white", stroke_width=4, stroke_fill=(0, 0, 0, 200))
f2 = font("Inter-SemiBold.otf", 32); t2 = "Cancela cuando quieras"
d.text(((W - d.textlength(t2, font=f2)) / 2, 1750), t2, font=f2, fill="white", stroke_width=4, stroke_fill=(0, 0, 0, 200))

def end_card(last):
    bg = last.resize((W, H)).filter(ImageFilter.GaussianBlur(28))
    shade = Image.new("RGBA", (W, H)); sd = ImageDraw.Draw(shade)
    for yy in range(H):
        sd.line((0, yy, W, yy), fill=(8, 48, 38, min(int(110 + 130 * yy / H), 238)))
    img = Image.alpha_composite(bg.convert("RGBA"), shade)
    icon = Image.open(ICON).convert("RGBA").resize((240, 240))
    m = Image.new("L", (240, 240), 0); ImageDraw.Draw(m).rounded_rectangle((0, 0, 239, 239), radius=54, fill=255)
    img.paste(icon, (W // 2 - 120, 560), m)
    d = ImageDraw.Draw(img)
    y = 860
    for text, fnt, col in [("Esta Navidad, regala", font("Inter-ExtraBold.otf", 80), "white"),
                           ("sin quedarte en cero", font("Inter-ExtraBold.otf", 80), (95, 227, 196))]:
        d.text(((W - d.textlength(text, font=fnt)) / 2, y), text, font=fnt, fill=col); y += 98
    f3 = font("Inter-Bold.otf", 42); t3 = "Arma tu meta de regalos con MonAvi"
    d.text(((W - d.textlength(t3, font=f3)) / 2, y + 24), t3, font=f3, fill=(209, 250, 229))
    badge(d, W // 2, 1300)
    f = font("Inter-SemiBold.otf", 36)
    d.text(((W - d.textlength(PRICE, font=f)) / 2, 1415), PRICE, font=f, fill=(209, 250, 229))
    f2 = font("Inter-Medium.otf", 32); t2 = "Cancela cuando quieras"
    d.text(((W - d.textlength(t2, font=f2)) / 2, 1470), t2, font=f2, fill=(209, 250, 229))
    return img.convert("RGB")

enc = subprocess.Popen(["ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{W}x{H}", "-r", str(FPS),
                        "-i", "-", "-c:v", "libx264", "-crf", "17", "-preset", "medium", "-pix_fmt", "yuv420p", "video_only.mp4"],
                       stdin=subprocess.PIPE)
state = {"prev": None, "count": 0}
def emit(im, xfade=False, i=0):
    im = im.convert("RGB")
    if xfade and state["prev"] is not None and i < XF:
        im = Image.blend(state["prev"], im, (i + 1) / (XF + 1))
    enc.stdin.write(im.tobytes()); state["count"] += 1
def mark_end(im): state["prev"] = im.convert("RGB")

# 1) La lista larguísima
fr = frames(SRC + "clip1-lista.mp4", 0.60, T2 - T1)
for im in fr: emit(im)
mark_end(fr[-1])

# 2) Toma el iPhone; la meta flota a la derecha
fr = frames(SRC + "clip2-iphone.mp4", 0.0, T3 - T2)
for i, im in enumerate(fr):
    t = T2 + i / FPS; im = im.convert("RGBA")
    if t >= META_IN:
        k = ease((t - META_IN) / 0.45); a = clamp((T3 - t) / 0.2) * clamp((t - META_IN) / 0.2)
        paste_scaled(im, mock["meta"], 815, 1980 - (1980 - 980) * k, 0.56, a)
    emit(im, True, i)
last2 = fr[-1]; mark_end(last2)

# 3) Hoy: cuánto me queda
bg = Image.alpha_composite(last2.filter(ImageFilter.GaussianBlur(26)).convert("RGBA"), Image.new("RGBA", (W, H), (0, 28, 22, 150)))
for i in range(int(round((T4 - T3) * FPS))):
    t = T3 + i / FPS; im = bg.copy(); a = ease((t - T3) / 0.3)
    paste_scaled(im, mock["hoy"], 540, 300 + 70 * (1 - a), 0.92 * (0.92 + 0.08 * a), a)
    emit(im, True, i)
mark_end(im)

# 4) La celebración real de la app
for i in range(int(round((T5 - T4) * FPS))):
    im = bg.copy(); a = ease(i / FPS / 0.2)
    paste_scaled(im, cel[min(i, 59)], 540, 300, 0.92, a)
    emit(im, True, i)
mark_end(im)

# 5) Vale celebra + botón de la App Store
fr = frames(SRC + "clip3-celebra.mp4", 1.0, T6 - T5)
for i, im in enumerate(fr):
    t = T5 + i / FPS; im = im.convert("RGBA")
    if t >= CTA_IN:
        k = ease((t - CTA_IN) / 0.3); c = cta.copy(); c.putalpha(c.split()[3].point(lambda v: int(v * k)))
        im = Image.alpha_composite(im, c)
    emit(im, True, i)
lastc = fr[-1]

# 6) Tarjeta final
endc = end_card(lastc)
for i in range(int(round((TOTAL - T6) * FPS))):
    k = clamp(i / FPS / 0.4)
    emit(Image.blend(lastc.convert("RGB"), endc, k) if k < 1 else endc)
enc.stdin.close(); enc.wait()
print("frames", state["count"], "dur", state["count"] / FPS)
