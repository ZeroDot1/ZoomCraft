"""Generate local, bilingual sharing controls on the two homepages."""
from pathlib import Path
from urllib.parse import urlencode
import html
import re
import sys

root = Path(__file__).resolve().parents[2] / "docs"
base = "https://zerodot1.github.io/ZoomCraft/"
check = "--check" in sys.argv
escape = lambda value: html.escape(value, quote=True)
titles = {
    "index.html": ("Free magnifier for low vision", "#Accessibility #Android"),
    "de.html": ("Kostenlose Lupe für Menschen mit Sehbehinderung", "#Barrierefreiheit #Android"),
}
for path in sorted(root.glob("*.html")):
    source = path.read_text()
    # Remove old controls and scripts, including from every subpage.
    updated = re.sub(r'<section class="share-bar".*?</section>\n?', '', source, flags=re.S)
    updated = re.sub(r'^<script type="module" src="sharing.js"[^>]*>\s*</script>\n?', '', updated, flags=re.M)
    if path.name in titles:
        de = path.name == "de.html"
        title, tags = titles[path.name]
        message = f"ZoomCraft · {title} {tags}"
        assert len(message) <= 100
        url = base + ("de.html" if de else "")
        full = message + " " + url
        bluesky = "https://bsky.app/intent/compose?" + urlencode({"text": full})
        x = "https://twitter.com/intent/tweet?" + urlencode({"text": message, "url": url})
        whatsapp = "https://wa.me/?" + urlencode({"text": full})
        linkedin = "https://www.linkedin.com/sharing/share-offsite/?" + urlencode({"url": url})
        facebook = "https://www.facebook.com/sharer/sharer.php?" + urlencode({"u": url})
        telegram = "https://t.me/share/url?" + urlencode({"url": url, "text": message})
        def icon(name):
            return f'<img src="social-icons/{name}.svg" width="20" height="20" alt="">'
        def link(name, label, href, copy=False):
            extra = f' data-share-copy="{name}"' if copy else ''
            return f'<a class="share-button" href="{escape(href)}" target="_blank" rel="noopener noreferrer" referrerpolicy="no-referrer"{extra}>{icon(name)}{label}</a>'
        heading = "Seite teilen" if de else "Share this page"
        copy_label = "Text und Link kopieren" if de else "Copy text and link"
        instance = "Mastodon-Server (z. B. mastodon.social)" if de else "Mastodon server (e.g. mastodon.social)"
        open_label = "In Mastodon öffnen" if de else "Open in Mastodon"
        manual = "Text zum Kopieren" if de else "Text to copy"
        block = f'''<section class="share-bar" id="share" aria-label="{heading}" data-share-text="{escape(message)}" data-share-url="{escape(url)}">
<div class="share-inner"><h2>{heading}</h2><div class="share-actions">
{link("bluesky", "Bluesky", bluesky)}
{link("x", "X", x)}
{link("whatsapp", "WhatsApp", whatsapp)}
{link("telegram", "Telegram", telegram)}
{link("facebook", "Facebook", facebook, True)}
{link("instagram", "Instagram", "https://www.instagram.com/", True)}
<button class="share-button" type="button" data-share-signal>{icon("signal")}Signal</button>
<details class="share-mastodon"><summary class="share-button">{icon("mastodon")}Mastodon</summary>
<label>{instance}<input type="text" inputmode="url" autocomplete="off" placeholder="mastodon.social" data-mastodon-host></label>
<a class="share-button" data-mastodon-link target="_blank" rel="noopener noreferrer" referrerpolicy="no-referrer" hidden>{open_label}</a></details>
{link("linkedin", "LinkedIn", linkedin, True)}
{link("spoutible", "Spoutible", "https://spoutible.com/", True)}
<button class="share-button" type="button" data-share-copy>{icon("copy")}{copy_label}</button>
</div><p class="share-status" role="status" aria-live="polite"></p>
<details class="share-fallback" hidden><summary>{manual}</summary><textarea readonly aria-label="{manual}">{escape(full)}</textarea></details>
<noscript><label>{manual}<textarea readonly>{escape(full)}</textarea></label></noscript>
</div></section>'''
        updated, count = re.subn(
            r'(<div class="actions[^"]*">.*?</div>)\n?',
            lambda m: m[1] + '\n' + block + '\n',
            updated, count=1, flags=re.S,
        )
        assert count == 1, f"Missing homepage actions in {path.name}"
        navigation = '<script type="module" src="navigation.js" fetchpriority="low"></script>'
        assert navigation in updated
        updated = updated.replace(navigation, navigation + '\n<script type="module" src="sharing.js" fetchpriority="low"></script>', 1)
    if updated != source:
        if check:
            raise SystemExit(f"Outdated sharing controls: {path.name}")
        path.write_text(updated)
