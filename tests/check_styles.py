#!/usr/bin/env python3
"""Check the offline interfaces retain white text and green links."""
from pathlib import Path
import re

root = Path(__file__).resolve().parents[1]
site = (root / "tools/site/input.css").read_text()
lan = (root / "tools/site/lan.css").read_text()
page = (root / "app/src/main/assets/web.html").read_text()
compiled = (root / "docs/site.css").read_text()
for css in (site, lan):
    for token in ("--bg: #000", "--text: #fff", "--accent: #baff00", "--line: #526d20"):
        assert token in css, token
    assert "tailwindcss/utilities.css" in css
    assert re.search(r"a\s*\{[^}]*color:\s*var\(--accent\)", css)
for css in (compiled, re.search(r"<style>(.*?)</style>", page, re.S)[1]):
    assert "#fff" in css and "#baff00" in css
    css = re.sub(r"/\*.*?\*/", "", css, flags=re.S)
    assert not re.search(r"@import\s|url\(\s*[^)]*//", css), "External CSS dependency"
assert 'id="mic"' in page and 'id="filter"' in page and 'id="zoom"' in page
activity = (root / "app/src/main/java/org/zerodot1/zoomcraft/MainActivity.java").read_text()
assert "TEXT_WHITE = Color.WHITE" in activity
assert "link.setTextColor(ACCENT_GREEN)" in activity
assert "UNDERLINE_TEXT_FLAG" in activity
print("Offline white-text and green-link theme verified")
