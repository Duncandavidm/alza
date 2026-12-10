#!/usr/bin/env python3
"""Arma los gráficos de la ficha de Google Play en android/play/graficos/.

- icono-512.png: el ícono real de la app (AppIcon-1024 de iOS, el mismo PNG que usa el ícono
  adaptativo de Android en mipmap-*/ic_launcher_foreground.png), a 512×512, cuadrado y sin sombra.
- grafico-funciones-{es,en}.png: 1024×500, sin alfa.
- capturas-{es,en}/NN-*.png: 1440×2560 (9:16), titular arriba y la captura en un teléfono.

Las capturas crudas salen de las pruebas de Robolectric + Roborazzi:
    cd android && ./gradlew :app:recordRoborazziDebug --tests 'app.monavi.play.*'
(quedan en android/screenshots-play/{es,en}/). Después: python3 android/play/componer_graficos.py
"""
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parents[2]
ANDROID = ROOT / "android"
RAW = ANDROID / "screenshots-play"
OUT = ANDROID / "play" / "graficos"
FONTS = ANDROID / "app/src/main/res/font"
APP_ICON = ROOT / "MonAvi/Resources/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png"
MARK_WHITE = ANDROID / "app/src/main/res/drawable-nodpi/monavi_mark_white.png"

# MonAviBrand (ui/theme/Color.kt)
PRIMARY = (0x00, 0xA5, 0x85)
PRIMARY_DARK = (0x02, 0x7A, 0x64)
DARK_SURFACE = (0x0E, 0x16, 0x14)
ACCENT_ON_DARK = (0x5F, 0xE3, 0xC4)
ICON_BG = (0x0B, 0x5F, 0x4C)  # ic_launcher_background

CANVAS = (1440, 2560)

SHOTS = [
    ("01_hoy", "01-hoy",
     ("Mira a dónde va tu dinero", "Lo que entra, lo que sale y lo que te queda hoy."),
     ("Know where your money goes", "What came in, what went out and what's left today.")),
    ("02_voz", "02-voz",
     ("Dilo en voz alta. MonAvi lo anota.", "«Doce dólares en el almuerzo» y listo."),
     ("Just say it. MonAvi logs it.", "“Twelve dollars on lunch” and you're done.")),
    ("03_escanear_factura", "03-escanear-factura",
     ("Escanea tu factura y gana cashback", "1% de cashback en cada factura verificada."),
     ("Scan your receipt, earn cashback", "1% cashback on every verified receipt.")),
    ("04_descuentos", "04-descuentos",
     ("Descuentos en comercios aliados", "Desbloquea premios con buenos hábitos."),
     ("Discounts from partner stores", "Unlock rewards with good money habits.")),
    ("05_presupuestos", "05-presupuestos",
     ("Presupuestos que te avisan a tiempo", "Semanales o mensuales, por categoría."),
     ("Budgets that warn you in time", "Weekly or monthly, by category.")),
    ("06_metas", "06-metas",
     ("Ahorra para lo que quieres", "Metas con progreso y ahorro automático."),
     ("Save for what matters to you", "Goals you can see grow, with automatic saving.")),
    ("07_pregunta_ia", "07-pregunta-ia",
     ("Pregúntale a MonAvi por tu dinero", "Respuestas claras y consejos para ti."),
     ("Ask about your money, get advice", "Clear answers and tips made for you.")),
    ("widgets", "08-widgets",
     ("Tu día en la pantalla de inicio", "Widgets para ver tu día y anotar al instante."),
     ("Your day on your home screen", "Widgets to check your day and log in a tap.")),
]

FEATURE_TEXT = {
    "es": ("Tu dinero, claro y con cashback", "Anota por voz · Escanea facturas · Presupuestos"),
    "en": ("Your money, clear, with cashback", "Log by voice · Scan receipts · Budgets"),
}


def font(name, size):
    return ImageFont.truetype(str(FONTS / f"nunito_{name}.ttf"), size)


def vertical_gradient(size, top, bottom):
    w, h = size
    col = Image.new("RGB", (1, h))
    for y in range(h):
        t = y / max(1, h - 1)
        col.putpixel((0, y), tuple(round(a + (b - a) * t) for a, b in zip(top, bottom)))
    return col.resize((w, h))


def diagonal_gradient(size, start, end):
    w, h = size
    small = Image.new("RGB", (64, 64))
    for y in range(64):
        for x in range(64):
            t = (x + y) / 126
            small.putpixel((x, y), tuple(round(a + (b - a) * t) for a, b in zip(start, end)))
    return small.resize((w, h), Image.BICUBIC)


def add_glow(img, center, radius, color, alpha):
    glow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(glow)
    cx, cy = center
    d.ellipse((cx - radius, cy - radius, cx + radius, cy + radius), fill=color + (alpha,))
    glow = glow.filter(ImageFilter.GaussianBlur(radius // 2))
    base = img.convert("RGBA")
    base.alpha_composite(glow)
    return base.convert("RGB")


def rounded_mask(size, radius):
    mask = Image.new("L", (size[0] * 2, size[1] * 2), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, size[0] * 2 - 1, size[1] * 2 - 1), radius * 2, fill=255)
    return mask.resize(size, Image.LANCZOS)


def wrap(draw, text, fnt, max_width):
    words, lines, line = text.split(), [], ""
    for word in words:
        probe = f"{line} {word}".strip()
        if draw.textlength(probe, font=fnt) <= max_width:
            line = probe
        else:
            lines.append(line)
            line = word
    lines.append(line)
    return lines


def balanced_wrap(draw, text, fnt, max_width):
    """Como wrap, pero si salen 2 líneas las equilibra (sin una palabra sola abajo)."""
    lines = wrap(draw, text, fnt, max_width)
    if len(lines) != 2:
        return lines
    words = text.split()
    best = None
    for i in range(1, len(words)):
        a, b = " ".join(words[:i]), " ".join(words[i:])
        wa, wb = draw.textlength(a, font=fnt), draw.textlength(b, font=fnt)
        if max(wa, wb) <= max_width and (best is None or max(wa, wb) < best[0]):
            best = (max(wa, wb), [a, b])
    return best[1] if best else lines


# ---------------------------------------------------------------- teléfono

STATUS_H = 110  # px de la captura cruda (xxhdpi): ~37 dp de barra de estado


def status_bar(width, color, transparent=False):
    bar = Image.new("RGBA", (width, STATUS_H), (0, 0, 0, 0) if transparent else color + (255,))
    lum = 0.299 * color[0] + 0.587 * color[1] + 0.114 * color[2]
    ink = (20, 20, 20) if lum > 150 else (255, 255, 255)
    d = ImageDraw.Draw(bar)
    d.text((70, STATUS_H // 2 + 6), "9:41", font=font("bold", 44), fill=ink, anchor="lm")
    # Batería
    x1 = width - 70
    d.rounded_rectangle((x1 - 62, 40, x1 - 6, 76), 8, outline=ink, width=4)
    d.rounded_rectangle((x1 - 55, 47, x1 - 18, 69), 4, fill=ink)
    d.rectangle((x1 - 4, 51, x1, 65), fill=ink)
    # Señal
    sx = x1 - 170
    for i in range(4):
        h = 12 + i * 8
        d.rounded_rectangle((sx + i * 14, 76 - h, sx + i * 14 + 9, 76), 2, fill=ink)
    # Wi-Fi
    wx, wy = x1 - 205, 76
    for r in (36, 25, 14):
        d.arc((wx - r, wy - r, wx + r, wy + r), 225, 315, fill=ink, width=6)
    d.ellipse((wx - 4, wy - 7, wx + 4, wy + 1), fill=ink)
    return bar


def with_status_bar(raw):
    raw = raw.convert("RGB")
    color = raw.getpixel((raw.width // 2, 2))
    screen = Image.new("RGB", (raw.width, raw.height + STATUS_H), color)
    screen.paste(status_bar(raw.width, color).convert("RGB"), (0, 0))
    screen.paste(raw, (0, STATUS_H))
    return screen


def phone(screen, width):
    """La pantalla (con barra de estado) dentro de un marco de teléfono genérico."""
    bezel = round(width * 0.022)
    sw = width - 2 * bezel
    sh = round(screen.height * sw / screen.width)
    screen = screen.resize((sw, sh), Image.LANCZOS)
    radius_out = round(width * 0.095)
    radius_in = radius_out - bezel
    fw, fh = width, sh + 2 * bezel
    frame = Image.new("RGBA", (fw, fh), (0, 0, 0, 0))
    body = Image.new("RGBA", (fw, fh), (16, 22, 20, 255))
    frame.paste(body, (0, 0), rounded_mask((fw, fh), radius_out))
    # Borde fino más claro (aluminio)
    ImageDraw.Draw(frame).rounded_rectangle((1, 1, fw - 2, fh - 2), radius_out, outline=(70, 82, 78, 255), width=3)
    frame.paste(screen, (bezel, bezel), rounded_mask((sw, sh), radius_in))
    # Cámara perforada
    d = ImageDraw.Draw(frame)
    cx, cy, r = fw // 2, bezel + round(STATUS_H * sw / 1179 / 2) + 2, round(width * 0.012)
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=(8, 10, 10, 255))
    return frame


def shadow_for(img, blur=40, offset=(0, 24), opacity=110):
    alpha = img.split()[-1]
    sh = Image.new("RGBA", img.size, (0, 0, 0, 0))
    sh.putalpha(alpha.point(lambda a: a * opacity // 255))
    pad = blur * 2
    big = Image.new("RGBA", (img.width + 2 * pad, img.height + 2 * pad), (0, 0, 0, 0))
    big.alpha_composite(sh, (pad + offset[0], pad + offset[1]))
    return big.filter(ImageFilter.GaussianBlur(blur)), pad


# ---------------------------------------------------------------- widgets

def widget_cutout(path, radius):
    """El widget con las esquinas redondeadas de verdad (Robolectric no recorta el contorno)."""
    w = Image.open(path).convert("RGBA")
    w = w.crop((3, 3, w.width - 3, w.height - 3))
    out = Image.new("RGBA", w.size, (0, 0, 0, 0))
    out.paste(w, (0, 0), ImageChops.multiply(w.split()[-1], rounded_mask(w.size, radius)))
    return out


def home_screen(lang):
    """Pantalla de inicio (1179 px de ancho, ya con barra de estado) con los widgets."""
    size = (1179, 2280 + STATUS_H)
    bg = vertical_gradient(size, (0x0F, 0x6E, 0x5A), (0x06, 0x2B, 0x24))
    bg = add_glow(bg, (300, 560), 520, ACCENT_ON_DARK, 70)
    bg = add_glow(bg, (950, 1800), 480, PRIMARY, 80).convert("RGBA")
    bg.alpha_composite(status_bar(size[0], (0x0F, 0x6E, 0x5A), transparent=True), (0, 0))
    d = RAW / lang
    gap, x0 = 44, 128
    large = widget_cutout(d / "widget_dia_grande.png", 66)
    medium = widget_cutout(d / "widget_presupuestos.png", 66)
    small_day = widget_cutout(d / "widget_dia_chico.png", 66)
    scan = widget_cutout(d / "widget_escanear.png", 66)
    scale = (size[0] - 2 * x0) / large.width

    def sc(img):
        return img.resize((round(img.width * scale), round(img.height * scale)), Image.LANCZOS)

    large, medium, small_day, scan = map(sc, (large, medium, small_day, scan))

    def put(img, x, y):
        s, pad = shadow_for(img, blur=24, offset=(0, 14), opacity=90)
        bg.alpha_composite(s, (x - pad, y - pad))
        bg.alpha_composite(img, (x, y))

    y = STATUS_H + 90
    put(large, x0, y)
    y += large.height + gap
    put(medium, x0, y)
    y += medium.height + gap
    put(small_day, x0, y)
    put(scan, size[0] - x0 - scan.width, y)
    y += small_day.height + 60
    # El ícono de la app con su nombre, como en la pantalla de inicio.
    icon_size = 132
    icon = Image.open(APP_ICON).convert("RGBA").resize((icon_size, icon_size), Image.LANCZOS)
    circle = Image.new("RGBA", icon.size, (0, 0, 0, 0))
    circle.paste(icon, (0, 0), rounded_mask(icon.size, icon_size // 2))
    put(circle, (size[0] - icon_size) // 2, y)
    ImageDraw.Draw(bg).text((size[0] // 2, y + icon_size + 30), "MonAvi", font=font("semibold", 36), fill="white", anchor="mm")
    assert y + icon_size + 60 <= size[1], "la pantalla de inicio no cabe"
    return bg.convert("RGB")


# ---------------------------------------------------------------- capturas

def compose_shot(raw, headline, sub, has_status_bar=False):
    canvas = vertical_gradient(CANVAS, PRIMARY, (0x03, 0x45, 0x38))
    canvas = add_glow(canvas, (CANVAS[0] // 2, 1500), 700, ACCENT_ON_DARK, 40).convert("RGBA")
    d = ImageDraw.Draw(canvas)
    head_font = font("black", 108)
    lines = balanced_wrap(d, headline, head_font, 1260)
    assert len(lines) <= 2, f"titular muy largo: {headline}"
    y = 150 if len(lines) == 2 else 200
    for line in lines:
        d.text((CANVAS[0] // 2, y), line, font=head_font, fill="white", anchor="mt")
        y += 124
    sub_font = font("semibold", 52)
    sub_lines = balanced_wrap(d, sub, sub_font, 1260)
    assert len(sub_lines) <= 1, f"subtítulo muy largo: {sub}"
    d.text((CANVAS[0] // 2, y + 22), sub_lines[0], font=sub_font, fill=(0xD2, 0xFA, 0xEE), anchor="mt")
    device = phone(raw if has_status_bar else with_status_bar(raw), 980)
    top = CANVAS[1] - device.height - 44
    assert top >= y + 22 + 70 + 30, "el teléfono tapa el texto"
    x = (CANVAS[0] - device.width) // 2
    s, pad = shadow_for(device, blur=50, offset=(0, 30), opacity=120)
    canvas.alpha_composite(s, (x - pad, top - pad))
    canvas.alpha_composite(device, (x, top))
    return canvas.convert("RGB")


def screenshots():
    for lang, idx in (("es", 2), ("en", 3)):
        out = OUT / f"capturas-{lang}"
        out.mkdir(parents=True, exist_ok=True)
        for spec in SHOTS:
            raw_name, out_name = spec[0], spec[1]
            headline, sub = spec[idx]
            if raw_name == "widgets":
                shot = compose_shot(home_screen(lang), headline, sub, has_status_bar=True)
            else:
                shot = compose_shot(Image.open(RAW / lang / f"{raw_name}.png"), headline, sub)
            shot.save(out / f"{out_name}.png", optimize=True)
            print("ok", out / f"{out_name}.png")


# ---------------------------------------------------------------- ícono y gráfico de funciones

def icon_512():
    icon = Image.open(APP_ICON).convert("RGBA").resize((512, 512), Image.LANCZOS)
    icon.save(OUT / "icono-512.png", optimize=True)
    print("ok", OUT / "icono-512.png")


def feature_graphic(lang):
    w, h = 1024, 500
    img = diagonal_gradient((w, h), PRIMARY_DARK, DARK_SURFACE)
    img = add_glow(img, (230, 150), 320, ACCENT_ON_DARK, 55)
    img = add_glow(img, (840, 420), 300, PRIMARY, 90).convert("RGBA")
    d = ImageDraw.Draw(img)
    # Marca: el mark blanco de la app + "MonAvi".
    mark = Image.open(MARK_WHITE).convert("RGBA")
    mh = 104
    mark = mark.resize((round(mark.width * mh / mark.height), mh), Image.LANCZOS)
    mx, my = 64, 92
    img.alpha_composite(mark, (mx, my))
    d.text((mx + mark.width + 22, my + mh // 2 + 4), "MonAvi", font=font("black", 96), fill="white", anchor="lm")
    title, sub = FEATURE_TEXT[lang]
    tf = font("extrabold", 46)
    lines = balanced_wrap(d, title, tf, 520)
    y = 250
    for line in lines:
        d.text((mx, y), line, font=tf, fill="white")
        y += 56
    d.text((mx, y + 18), sub, font=font("semibold", 25), fill=ACCENT_ON_DARK)
    # El teléfono con la pantalla Hoy, saliendo por abajo a la derecha.
    device = phone(with_status_bar(Image.open(RAW / lang / "01_hoy.png")), 300)
    s, pad = shadow_for(device, blur=26, offset=(0, 12), opacity=130)
    px, py = 664, 52
    img.alpha_composite(s, (px - pad, py - pad))
    img.alpha_composite(device, (px, py))
    assert d.textlength(sub, font=font("semibold", 25)) + mx < px - 16, "el subtítulo choca con el teléfono"
    img.convert("RGB").save(OUT / f"grafico-funciones-{lang}.png", optimize=True)
    print("ok", OUT / f"grafico-funciones-{lang}.png")


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    icon_512()
    for lang in ("es", "en"):
        feature_graphic(lang)
    screenshots()
