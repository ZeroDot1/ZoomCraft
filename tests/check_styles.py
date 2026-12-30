#!/usr/bin/env python3
"""Check that the offline interfaces retain the shared dark green palette."""
from pathlib import Path
import re

root = Path(__file__).resolve().parents[1]
site = (root / "tools/site/input.css").read_text()
lan = (root / "tools/site/lan.css").read_text()
page = (root / "app/src/main/assets/web.html").read_text()
compiled = (root / "docs/site.css").read_text()
for css in (site, lan):
    for token in ("--bg: #000", "--text: #b6d66b", "--accent: #baff00", "--line: #526d20"):
        assert token in css, token
    assert "tailwindcss/utilities.css" in css
for css in (compiled, re.search(r"<style>(.*?)</style>", page, re.S)[1]):
    assert "#baff00" in css and "#b6d66b" in css
    css = re.sub(r"/\*.*?\*/", "", css, flags=re.S)
    assert not re.search(r"@import\s|url\(\s*[^)]*//", css), "External CSS dependency"
assert 'id="mic"' in page and 'id="filter"' in page and 'id="zoom"' in page
print("Offline green theme and LAN controls verified")
