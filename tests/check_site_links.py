"""Check local page links and language alternates without network access."""
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import urlsplit, unquote

root = Path(__file__).resolve().parents[1] / 'docs'
base = 'https://zerodot1.github.io/ZoomCraft/'
class Page(HTMLParser):
    def __init__(self):
        super().__init__()
        self.ids = set()
        self.links = []
    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        if 'id' in a:
            self.ids.add(a['id'])
        for key in ('href', 'src'):
            if key in a:
                self.links.append(a[key])
        if 'srcset' in a:
            assert a.get('sizes'), 'Responsive images need a sizes hint'
            for candidate in a['srcset'].split(','):
                path, width = candidate.strip().split()
                assert width.endswith('w') and width[:-1].isdigit(), candidate
                self.links.append(path)
pages = {}
for path in root.glob('*.html'):
    page = Page()
    page.feed(path.read_text())
    pages[path.name] = page
for name, page in pages.items():
    for link in page.links:
        if link.startswith(base):
            link = link[len(base):] or 'index.html'
        url = urlsplit(link)
        if url.scheme or url.netloc:
            continue
        target = unquote(url.path) or name
        assert (root / target).is_file(), (name, link)
        if url.fragment and target in pages:
            assert unquote(url.fragment) in pages[target].ids, (name, link)
print(f'OK: {len(pages)} pages and local links')
