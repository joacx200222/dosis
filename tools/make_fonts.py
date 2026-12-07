"""Genera las fuentes Inter estáticas que usan la app Android y la web.

Entrada: la Inter variable de Google Fonts (ofl/inter/Inter[opsz,wght].ttf), licencia SIL OFL 1.1.
Salida: fonts/res/font/inter_<peso>.ttf, recortadas a latín + puntuación + flechas y ✓.
Android las lee como recursos (res/font) y la web las sirve en font/<archivo>.

Uso (necesita fontTools, no es parte del build normal):
    python -I tools/make_fonts.py ruta/a/Inter[opsz,wght].ttf
"""
import sys
from pathlib import Path

from fontTools.subset import Options, Subsetter
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

WEIGHTS = {"regular": 400, "medium": 500, "semibold": 600, "bold": 700, "extrabold": 800, "black": 900}
UNICODES = [
    *range(0x20, 0x7F), *range(0xA0, 0x250),   # Latin, Latin-1, Latin Extended-A/B
    *range(0x2010, 0x2027), 0x2030, 0x2039, 0x203A, 0x20AC,  # dashes, comillas, …, ‰, €
    *range(0x2190, 0x2194), 0x2212, 0x2713, 0x2715, 0x25CF,  # ← ↑ → ↓, −, ✓, ✕, ●
]

def main(src: str) -> None:
    out = Path(__file__).resolve().parent.parent / "fonts" / "res" / "font"
    out.mkdir(parents=True, exist_ok=True)
    for name, wght in WEIGHTS.items():
        f = instantiateVariableFont(TTFont(src), {"wght": wght, "opsz": 14})
        opts = Options()
        opts.layout_features = ["kern", "liga", "calt", "ccmp", "locl", "mark", "mkmk", "tnum", "case"]
        opts.name_IDs = ["*"]
        opts.notdef_outline = True
        sub = Subsetter(opts)
        sub.populate(unicodes=UNICODES)
        sub.subset(f)
        path = out / f"inter_{name}.ttf"
        f.save(path)
        print(f"{path.name}: {path.stat().st_size // 1024} KB")

if __name__ == "__main__":
    main(sys.argv[1])
