"""Fondos 240x240 para el reloj. El reloj dibuja hora y fecha encima, desde (73, 84)."""
import math, random, pathlib
from PIL import Image, ImageDraw, ImageFont, ImageFilter

S, K = 240, 4  # se dibuja 4 veces mas grande y se achica (bordes suaves)
OUT = pathlib.Path(__file__).parent / "caratulas"

def canvas(color): return Image.new("RGB", (S * K, S * K), color)
def box(r): c = S * K / 2; return [c - r * K, c - r * K, c + r * K, c + r * K]
def polar(r, deg):
    a = math.radians(deg - 90); c = S * K / 2
    return (c + r * K * math.cos(a), c + r * K * math.sin(a))

def anillos():
    im = canvas("#000000"); d = ImageDraw.Draw(im)
    for i in range(60):
        big = i % 5 == 0
        d.line([polar(118, i * 6), polar(108 if big else 113, i * 6)], fill="#8ab4ff" if big else "#33415c", width=(3 if big else 1) * K)
    d.arc(box(100), -90, 160, fill="#2f6bff", width=7 * K)
    d.arc(box(89), 40, 250, fill="#00c2a8", width=4 * K)
    return im

def montanas():
    im = canvas("#0b1030"); d = ImageDraw.Draw(im)
    for y in range(S * K):
        t = y / (S * K)
        d.line([(0, y), (S * K, y)], fill=(int(11 + 90 * t), int(16 + 30 * t), int(48 + 50 * t)))
    rnd = random.Random(22)
    for _ in range(45):
        x, y = rnd.randrange(S * K), rnd.randrange(75 * K); r = rnd.choice([1, 1, 2]) * K
        d.ellipse([x, y, x + r, y + r], fill="#dfe6ff")
    for base, color in ((168, "#3b2a5a"), (188, "#251b42"), (210, "#110c24")):
        pts = [(0, S * K)] + [(x * K, (base + rnd.randint(-22, 14)) * K) for x in range(0, S + 1, 30)] + [(S * K, S * K)]
        d.polygon(pts, fill=color)
    return im

def neon():
    im = canvas("#05010a"); glow = canvas("#000000"); d = ImageDraw.Draw(glow)
    for r, a, b, color in ((112, -60, 110, "#ff2d92"), (112, 120, 290, "#32ade6"), (100, 20, 70, "#32ade6"), (100, 200, 250, "#ff2d92")):
        d.arc(box(r), a, b, fill=color, width=4 * K)
    from PIL import ImageChops
    im = ImageChops.add(im, glow.filter(ImageFilter.GaussianBlur(6 * K)))
    return ImageChops.add(im, glow)

faces = {"1-anillos": anillos(), "2-montanas": montanas(), "3-neon": neon()}
font = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf', 40); small = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf', 15)
sheet = Image.new("RGB", (780, 290), "#2b2b2b")
for n, (name, big) in enumerate(faces.items()):
    face = big.resize((S, S), Image.LANCZOS); face.save(OUT / f"{name}.png")
    view = face.copy(); d = ImageDraw.Draw(view)
    d.text((73, 84), "10:09", font=font, fill="white"); d.text((73, 134), "sáb 26/12", font=small, fill="white")
    mask = Image.new("L", (S, S), 0); ImageDraw.Draw(mask).ellipse([0, 0, S - 1, S - 1], fill=255)
    sheet.paste(view, (15 + n * 255, 10), mask)
    ImageDraw.Draw(sheet).text((15 + n * 255 + 80, 258), name.replace("-", ". ").replace("montanas", "montañas"), font=small, fill="white")
sheet.save(OUT / "muestra.png")
