"""Build local responsive screenshot variants with ImageMagick 7.

Run from any directory with Python 3 and `magick` installed. Full-size
originals remain available through the gallery links.
"""
from pathlib import Path
import subprocess

root = Path(__file__).resolve().parents[2] / "docs" / "screens"
for language in ("en", "de"):
    for screen in ("menu", "filters", "server", "info"):
        stem = f"{language}-{screen}"
        for width in (360, 720):
            subprocess.run(
                ["magick", str(root / f"{stem}.png"), "-resize", f"{width}x",
                 "-strip", "-quality", "88", str(root / f"{stem}-{width}.webp")],
                check=True,
            )

# The field report uses a wider image than the gallery cards.
for width in (360, 512):
    subprocess.run(
        ["magick", str(root / "supermarket.jpg"), "-resize", f"{width}x",
         "-strip", "-quality", "88", str(root / f"supermarket-{width}.webp")],
        check=True,
    )
