"""Fondo de prueba 240x240. Arriba a la izquierda queda libre: ahi el reloj dibuja la hora."""
from PIL import Image, ImageDraw, ImageFont

S, K = 240, 4  # se dibuja 4x y se reduce para suavizar bordes
img = Image.new("RGB", (S * K, S * K))
d = ImageDraw.Draw(img)
for y in range(S * K):
    t = y / (S * K - 1)
    d.line([(0, y), (S * K, y)], fill=(int(8 + 8 * t), int(12 + 30 * t), int(30 + 90 * t)))
for r, color in ((190, (37, 99, 235)), (150, (59, 130, 246)), (112, (147, 197, 253))):
    d.arc([(S - r) * K, (S - r) * K, (S + r) * K, (S + r) * K], 180, 270, fill=color, width=7 * K)
font = ImageFont.truetype("DejaVuSans-Bold.ttf", 30 * K)
d.text((28 * K, 192 * K), "T22", font=font, fill=(226, 232, 240))
img.resize((S, S), Image.LANCZOS).save("face_test.png")
