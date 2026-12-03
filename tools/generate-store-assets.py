"""Export the existing shield/bolt identity and an editable feature graphic. No screenshots are fabricated."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "play-store" / "assets"
OUT.mkdir(parents=True, exist_ok=True)
TEAL, BG, INK = "#0A6C74", "#EDF5F2", "#153E3B"

def curve(start, control1, control2, end):
    points = []
    for i in range(1, 33):
        t = i / 32; s = 1 - t
        points.append(tuple(s**3 * start[j] + 3*s*s*t*control1[j] + 3*s*t*t*control2[j] + t**3*end[j] for j in (0, 1)))
    return points

def shield(draw, x, y, size):
    points = [(12,2),(4,5),(4,11)] + curve((4,11),(4,16.2),(7.35,20.75),(12,22)) + curve((12,22),(16.65,20.75),(20,16.2),(20,11)) + [(20,5)]
    def scaled(points): return [(x + a*size/24, y + b*size/24) for a,b in points]
    draw.polygon(scaled(points), fill=TEAL)
    draw.polygon(scaled([(13.1,6.3),(8.6,13),(11.65,13),(10.9,17.7),(15.4,11),(12.35,11)]), fill="white")

def font(size, bold=False): return ImageFont.truetype("C:/Windows/Fonts/segoeuib.ttf" if bold else "C:/Windows/Fonts/segoeui.ttf", size)

factor = 3
icon = Image.new("RGB", (512*factor,512*factor), BG)
shield(ImageDraw.Draw(icon), 48*factor, 48*factor, 416*factor)
icon.resize((512,512), Image.Resampling.LANCZOS).convert("RGBA").save(OUT / "store-icon-512.png")

graphic = Image.new("RGB", (1024*factor,500*factor), BG)
draw = ImageDraw.Draw(graphic)
shield(draw, 48*factor, 104*factor, 280*factor)
def text(x,y,value,size,bold=False,color=INK): draw.text((x*factor,y*factor),value,font=font(size*factor,bold),fill=color)
text(360,108,"SafeShake",60,True)
text(363,201,"Arm. Shake. Act.",32,True,TEAL)
text(363,264,"Flashlight gestures and opt-in safety tools",24)
text(363,320,"2 shakes: flashlight   |   5 shakes: SOS",23)
text(363,393,"Arm Safety Mode before relying on gestures.",18)
graphic.resize((1024,500), Image.Resampling.LANCZOS).save(OUT / "feature-graphic-1024x500.png")

shield_paths = '<path fill="#0A6C74" d="M12,2L4,5v6c0,5.2 3.35,9.75 8,11 4.65,-1.25 8,-5.8 8,-11V5z"/><path fill="white" d="M13.1,6.3L8.6,13h3.05l-.75,4.7 4.5,-6.7h-3.05z"/>'
(OUT / "store-icon.svg").write_text(f'<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 512 512"><rect width="512" height="512" fill="{BG}"/><g transform="translate(48 48) scale({416/24})">{shield_paths}</g></svg>',encoding="utf-8")
(OUT / "feature-graphic.svg").write_text(f'''<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="500" viewBox="0 0 1024 500"><rect width="1024" height="500" fill="{BG}"/><g transform="translate(48 104) scale({280/24})">{shield_paths}</g><g font-family="Segoe UI,Arial,sans-serif" fill="{INK}"><text x="360" y="172" font-size="60" font-weight="700">SafeShake</text><text x="363" y="235" font-size="32" font-weight="700" fill="{TEAL}">Arm. Shake. Act.</text><text x="363" y="292" font-size="24">Flashlight gestures and opt-in safety tools</text><text x="363" y="347" font-size="23">2 shakes: flashlight | 5 shakes: SOS</text><text x="363" y="416" font-size="18">Arm Safety Mode before relying on gestures.</text></g></svg>''',encoding="utf-8")
print("Generated 512px store icon and 1024x500 feature graphic, plus editable SVG sources.")
