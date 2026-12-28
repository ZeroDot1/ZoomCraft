"""Generate a draft for fdroiddata from a committed source tree."""
from pathlib import Path
import subprocess

root = Path(__file__).resolve().parents[1]
def git(*args):
    return subprocess.check_output(['git', *args], cwd=root, text=True).strip()

if git('status', '--porcelain'):
    raise SystemExit('Commit all release changes first.')
version = git('show', 'HEAD:VERSION')
parts = [int(x) for x in version.split('.')]
if len(parts) != 4 or any(x < 0 or x > 99 for x in parts):
    raise SystemExit('Invalid VERSION')
code = sum(x * 100**i for i, x in enumerate(reversed(parts)))
if code < 1:
    raise SystemExit('Invalid version code')
repo = 'https://github.com/ZeroDot1/ZoomCraft'
print(f'''Categories:
  - Accessibility
  - Reading
License: AGPL-3.0-or-later
AuthorName: ZeroDot1
AuthorWebSite: https://github.com/ZeroDot1
WebSite: https://zerodot1.github.io/ZoomCraft/
SourceCode: {repo}
IssueTracker: {repo}/issues

AutoName: ZoomCraft

RepoType: git
Repo: {repo}.git
Binaries: {repo}/releases/download/v%v/ZoomCraft-%v.apk

AllowedAPKSigningKeys: 3ef2515babadc6c650e303e415d1760f906c67b0a4041b811b6153349fb3d4c1

Builds:
  - versionName: {version}
    versionCode: {code}
    commit: {git("rev-parse", "HEAD")}
    subdir: app
    gradle:
      - yes

AutoUpdateMode: None
UpdateCheckMode: None
CurrentVersion: {version}
CurrentVersionCode: {code}''')
