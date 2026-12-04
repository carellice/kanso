"""Ritaglia le tavole 4x3 di branding/classic in 60 maschere alpha (bianco + trasparenza) per res/drawable-nodpi.

Il nono riquadro delle tavole (la cartella File) non si usa più: l'icona Note viene da branding/classic/notes,
la torta dei compleanni da branding/classic/birthday.

Uso: python scripts/classic_icons.py   (dalla radice del progetto)
"""
from pathlib import Path
from PIL import Image, ImageOps

ROOT = Path(__file__).resolve().parent.parent
SHEETS = {"kanso": "kanso-sheet-v2", "skeuo": "skeuo-sheet-v2", "metro": "metro-sheet", "nothing": "nothing-sheet", "dueffe": "dueffe-sheet"}
SLOTS = ["phone", "messages", "camera", "gallery", "maps", "music", "browser", "mail", None, "calculator", "calendar", "alarm"]
SIZE, FILL = 192, 0.9
OUT = ROOT / "app/src/main/res/drawable-nodpi"


def runs(profile, n):
    """Gli n tratti più lunghi di valori non nulli: le colonne (o righe) di icone separate da spazi vuoti."""
    spans, start = [], None
    for i, v in enumerate(list(profile) + [0]):
        if v and start is None:
            start = i
        elif not v and start is not None:
            spans.append((start, i)); start = None
    spans = sorted(sorted(spans, key=lambda s: s[1] - s[0])[-n:])
    assert len(spans) == n, f"attesi {n} gruppi, trovati {len(spans)}"
    return spans


def ink_of(path):
    return ImageOps.invert(Image.open(path).convert("L")).point(lambda v: 0 if v < 40 else v)


def to_icon(cell):
    cell = cell.crop(cell.getbbox())
    k = SIZE * FILL / max(cell.size)
    cell = cell.resize((max(1, round(cell.width * k)), max(1, round(cell.height * k))), Image.LANCZOS)
    mask = Image.new("L", (SIZE, SIZE)); mask.paste(cell, ((SIZE - cell.width) // 2, (SIZE - cell.height) // 2))
    icon = Image.new("RGBA", (SIZE, SIZE), (255, 255, 255, 0)); icon.putalpha(mask)
    return icon


def slice_sheet(path):
    ink = ink_of(path)
    w, h = ink.size
    px = ink.load()
    cols = runs([sum(px[x, y] > 0 for y in range(0, h, 2)) > 1 for x in range(w)], 4)
    rows = runs([sum(px[x, y] > 0 for x in range(0, w, 2)) > 1 for y in range(h)], 3)
    for r, (y0, y1) in enumerate(rows):
        for c, (x0, x1) in enumerate(cols):
            yield r * 4 + c, to_icon(ink.crop((x0, y0, x1, y1)))


OUT.mkdir(parents=True, exist_ok=True)
for style, sheet in SHEETS.items():
    icons = dict(slice_sheet(ROOT / f"branding/classic/classic-{sheet}.png"))
    assert len(icons) == 12
    for i, icon in icons.items():
        if SLOTS[i]:
            icon.save(OUT / f"classic_{style}_{SLOTS[i]}.png", optimize=True)
    to_icon(ink_of(ROOT / f"branding/classic/notes/classic-{style}-notes.png")).save(OUT / f"classic_{style}_notes.png", optimize=True)
    # La torta dei compleanni in Home.
    to_icon(ink_of(ROOT / f"branding/classic/birthday/classic-{style}-birthday.png")).save(OUT / f"classic_{style}_birthday.png", optimize=True)
print("ok", len(list(OUT.glob("classic_*.png"))))
