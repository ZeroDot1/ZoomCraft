"""Generate bilingual, tracker-free sharing controls for every website page."""
from pathlib import Path
from urllib.parse import quote, urlencode
import html
import re
import sys

root = Path(__file__).resolve().parents[2] / "docs"
base = "https://zerodot1.github.io/ZoomCraft/"
# Keep the message, including hashtags, within 100 characters. URLs are separate.
titles = {
    "index.html": "Free magnifier for low vision",
    "guide.html": "Using your phone as a magnifier",
    "install.html": "Install ZoomCraft",
    "filters.html": "Contrast and colour filters",
    "lan.html": "Read on a larger screen",
    "supermarket.html": "Reading supermarket price labels",
    "technical.html": "ZoomCraft technical details",
    "build.html": "Build ZoomCraft from source",
    "compare.html": "Compare reading magnifiers",
    "project.html": "The ZoomCraft project",
    "de.html": "Kostenlose Lupe für Sehbehinderte",
    "anleitung.html": "Smartphone als Lupe nutzen",
    "installation.html": "ZoomCraft installieren",
    "filter.html": "Kontrast- und Farbfilter",
    "grossbild.html": "Am großen Bildschirm lesen",
    "supermarkt.html": "Preisschilder im Supermarkt lesen",
    "technik.html": "Technische Details zu ZoomCraft",
    "bauen.html": "ZoomCraft selbst bauen",
    "vergleich.html": "Leselupen im Vergleich",
    "projekt.html": "Das ZoomCraft-Projekt",
}
check = "--check" in sys.argv
escape = lambda value: html.escape(value, quote=True)
for filename, title in titles.items():
    path = root / filename
    source = path.read_text()
    de = '<html lang="de">' in source
    message = f"ZoomCraft · {title} " + ("#Barrierefreiheit #Android" if de else "#Accessibility #Android")
    assert len(message) <= 100, message
    url = base if filename == "index.html" else base + filename
    full = message + " " + url
    bluesky = "https://bsky.app/intent/compose?" + urlencode({"text": full})
    x = "https://twitter.com/intent/tweet?" + urlencode({"text": message, "url": url})
    whatsapp = "https://wa.me/?" + urlencode({"text": full})
    linkedin = "https://www.linkedin.com/sharing/share-offsite/?" + urlencode({"url": url})
    def icon(name):
        return f'<img src="social-icons/{name}.svg" width="20" height="20" alt="">'
    def link(name, label, href, copy=False):
        extra = ' data-share-copy' if copy else ''
        return f'<a class="share-button" href="{escape(href)}" target="_blank" rel="noopener noreferrer" referrerpolicy="no-referrer"{extra}>{icon(name)}{label}</a>'
    heading = "Seite teilen" if de else "Share this page"
    copy_label = "Text und Link kopieren" if de else "Copy text and link"
    hint = ("Bei LinkedIn und Spoutible wird der Text zum Einfügen kopiert. Signal öffnet die Teilen-Auswahl, sofern verfügbar."
            if de else "LinkedIn and Spoutible copy the text for pasting. Signal opens the system share picker when available.")
    instance = "Mastodon-Server (z. B. mastodon.social)" if de else "Mastodon server (e.g. mastodon.social)"
    open_label = "In Mastodon öffnen" if de else "Open in Mastodon"
    manual = "Text zum Kopieren" if de else "Text to copy"
    block = f'''<section class="share-bar" id="share" aria-label="{heading}" data-share-text="{escape(message)}" data-share-url="{escape(url)}">
<div class="share-inner"><h2>{heading}</h2><div class="share-actions">
{link("bluesky", "Bluesky", bluesky)}
{link("x", "X", x)}
{link("whatsapp", "WhatsApp", whatsapp)}
<button class="share-button" type="button" data-share-signal>{icon("signal")}Signal</button>
<details class="share-mastodon"><summary class="share-button">{icon("mastodon")}Mastodon</summary>
<label>{instance}<input type="text" inputmode="url" autocomplete="off" placeholder="mastodon.social" data-mastodon-host></label>
<a class="share-button" data-mastodon-link target="_blank" rel="noopener noreferrer" referrerpolicy="no-referrer" hidden>{open_label}</a></details>
{link("linkedin", "LinkedIn", linkedin, True)}
{link("spoutible", "Spoutible", "https://spoutible.com/", True)}
<button class="share-button" type="button" data-share-copy>{icon("copy")}{copy_label}</button>
</div><p class="share-hint">{hint}</p><p class="share-status" role="status" aria-live="polite"></p>
<details class="share-fallback" hidden><summary>{manual}</summary><textarea readonly aria-label="{manual}">{escape(full)}</textarea></details>
<noscript><label>{manual}<textarea readonly>{escape(full)}</textarea></label></noscript>
</div></section>'''
    updated = re.sub(r'\n?<section class="share-bar".*?</section>\n?', '', source, flags=re.S)
    updated = updated.replace('</header>', '</header>\n' + block, 1)
    updated = re.sub(r'<script type="module" src="sharing.js"[^>]*>\s*</script>\n?', '', updated)
    navigation = '<script type="module" src="navigation.js" fetchpriority="low"></script>'
    assert navigation in updated
    updated = updated.replace(navigation, navigation + '\n<script type="module" src="sharing.js" fetchpriority="low"></script>', 1)
    if updated != source:
        if check:
            raise SystemExit(f"Outdated sharing controls: {filename}")
        path.write_text(updated)
