#!/usr/bin/env python3
"""Extract the version section and append the full commit list for a release."""
import re
from datetime import date
import subprocess
import sys
from pathlib import Path

version = Path("VERSION").read_text().strip()
if not re.fullmatch(r"\d{1,2}(?:\.\d{1,2}){3}", version):
    raise SystemExit("Invalid VERSION")
text = Path("CHANGELOG.md").read_text()
match = re.search(r"^## \[" + re.escape(version) + r"\] - (\d{4}-\d{2}-\d{2})\n(.*?)(?=^## |\Z)", text, re.M | re.S)
if not match or not match.group(2).strip():
    raise SystemExit(f"Missing dated CHANGELOG.md section for {version}")
date.fromisoformat(match.group(1))
print(f"# ZoomCraft {version}\n\n{match.group(2).strip()}")
if "--check" not in sys.argv:
    ref = sys.argv[1] if len(sys.argv) > 1 else "HEAD"
    def git(*args):
        return subprocess.check_output(["git", *args], text=True).strip()
    try:
        previous = git("describe", "--tags", "--match", "v[0-9]*", "--abbrev=0", f"{ref}^")
    except subprocess.CalledProcessError:
        previous = None
    range_spec = f"{previous}..{ref}" if previous else ref
    print("\n## Complete commit list / Vollständige Commit-Liste\n")
    print(git("log", "--no-merges", "--format=- %s (%h)", range_spec))
    if previous:
        print(f"\n[Compare / Vergleich](https://github.com/ZeroDot1/ZoomCraft/compare/{previous}...v{version})")
