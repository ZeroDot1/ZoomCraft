"""Synchronise shared navigation and structured data across the static pages."""
from pathlib import Path
import json
import html
import re
import sys

root = Path(__file__).resolve().parents[2] / 'docs'
pages = {
    'en': [('index.html','Home'),('guide.html','Guide'),('install.html','Installation'),('filters.html','Filters'),('lan.html','Large screen'),('supermarket.html','Field report'),('technical.html','Technical details'),('build.html','Build'),('compare.html','Compare'),('project.html','Project')],
    'de': [('de.html','Start'),('anleitung.html','Anleitung'),('installation.html','Installation'),('filter.html','Filter'),('grossbild.html','Großbild'),('supermarkt.html','Praxisbericht'),('technik.html','Technik'),('bauen.html','Bauen'),('vergleich.html','Vergleich'),('projekt.html','Projekt')],
}
base = 'https://zerodot1.github.io/ZoomCraft/'
check = '--check' in sys.argv
for lang, entries in pages.items():
    for index, (filename, label) in enumerate(entries):
        path = root / filename
        source = path.read_text()
        menu = 'Menü' if lang == 'de' else 'Menu'
        def links():
            return ''.join(f'<a href="{name}"' + (' aria-current="page"' if n == index else '') + f'>{title}</a>' for n, (name,title) in enumerate(entries))
        other = 'en' if lang == 'de' else 'de'
        home = entries[0][0]
        language = 'English' if lang == 'de' else 'Deutsch'
        share = 'Seite teilen' if lang == 'de' else 'Share this page'
        share_link = f'<a href="#share">{share}</a>' if index == 0 else ''
        header = f'''<header class="site-header"><div class="header-inner">
<a class="brand" href="{home}"><img src="icon.svg" width="40" height="40" alt="">ZoomCraft</a>
<nav class="desktop-nav" aria-label="{menu}">{links()}</nav>
<a class="language" href="{pages[other][index][0]}" lang="{other}" hreflang="{other}">{language}</a>
<a class="donate-link" href="https://www.amazon.de/hz/wishlist/ls/WRMQJT0MKFEL/">{'Spenden' if lang == 'de' else 'Donate'}</a>
<details class="mobile-nav"><summary>{menu}</summary><nav aria-label="{menu}">{links()}{share_link}</nav></details>
</div></header>'''
        updated = re.sub(r'<header class="site-header">.*?</header>', lambda _: header, source, flags=re.S)
        data = {'@context':'https://schema.org','@type':'SoftwareApplication' if index == 0 else 'WebPage',
                'name':'ZoomCraft' if index == 0 else label, 'url':base + ('' if filename == 'index.html' else filename),
                'inLanguage':lang}
        if index == 0:
            data.update({'operatingSystem':'Android 17 or newer','applicationCategory':'UtilitiesApplication',
                         'isAccessibleForFree':True,'offers':{'@type':'Offer','price':'0','priceCurrency':'EUR'},'softwareRequirements':'Android 17 or newer','author':{'@type':'Person','name':'ZeroDot1','url':'https://github.com/ZeroDot1'},
                         'downloadUrl':'https://github.com/ZeroDot1/ZoomCraft/releases/latest/download/ZoomCraft.apk'})
        # Share the same page-specific title and description with social crawlers.
        title = html.escape(html.unescape(re.search(r'<title>(.*?)</title>', updated, re.S)[1]), quote=True)
        description = html.escape(html.unescape(re.search(r'<meta name="description" content="([^"]*)"', updated)[1]), quote=True)
        image = re.search(r'<meta property="og:image" content="([^"]*)"', updated)[1]
        for prop, value in [('og:title', title), ('og:description', description)]:
            updated = re.sub(r'<meta property="' + prop + r'" content="[^"]*">\n?', '', updated)
            updated = updated.replace('</head>', f'<meta property="{prop}" content="{value}">\n</head>')
        for prop, value in [('twitter:title', title), ('twitter:description', description), ('twitter:image', image)]:
            updated = re.sub(r'<meta name="' + prop + r'" content="[^"]*">\n?', '', updated)
            updated = updated.replace('</head>', f'<meta name="{prop}" content="{value}">\n</head>')
        default = base + ('' if pages['en'][index][0] == 'index.html' else pages['en'][index][0])
        updated = re.sub(r'<link rel="alternate" hreflang="x-default"[^>]*>\n?', '', updated)
        updated = updated.replace('</head>', f'<link rel="alternate" hreflang="x-default" href="{default}">\n</head>')
        updated = re.sub(r'<script type="application/ld\+json">.*?</script>\n?', '', updated, flags=re.S)
        updated = updated.replace('</head>', '<script type="application/ld+json">' + json.dumps(data, ensure_ascii=False) + '</script>\n</head>')
        if updated != source:
            if check:
                raise SystemExit(f'Outdated shared navigation or metadata in {filename}')
            path.write_text(updated)

sitemap = '<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n'
for entries in pages.values():
    for filename, _ in entries:
        url = base + ('' if filename == 'index.html' else filename)
        sitemap += f'<url><loc>{url}</loc></url>\n'
sitemap += '</urlset>\n'
sitemap_path = root / 'sitemap.xml'
if sitemap_path.read_text() != sitemap:
    if check:
        raise SystemExit('Outdated sitemap')
    sitemap_path.write_text(sitemap)
