#!/usr/bin/env python3
"""Compile local Tailwind CSS and embed it in the offline LAN page."""
from pathlib import Path
import subprocess
import tempfile

site = Path(__file__).resolve().parent
page = site.parents[1] / "app/src/main/assets/web.html"
with tempfile.TemporaryDirectory() as temp:
    output = Path(temp) / "lan.css"
    subprocess.run([str(site / "node_modules/.bin/tailwindcss"), "-i", str(site / "lan.css"),
                    "-o", str(output), "--minify"], check=True, cwd=site)
    css = output.read_text().strip()
html = page.read_text()
start, end = "<!-- LAN_STYLE_START -->", "<!-- LAN_STYLE_END -->"
before, rest = html.split(start, 1)
_, after = rest.split(end, 1)
page.write_text(f"{before}{start}\n<style>{css}</style>\n{end}{after}")
