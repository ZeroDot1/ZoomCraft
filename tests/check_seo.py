"""Validate static search metadata and heading structure for GitHub Pages."""
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import urlsplit
import json
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1] / 'docs'
base = 'https://zerodot1.github.io/ZoomCraft/'
class Head(HTMLParser):
    def __init__(self):
        super().__init__()
        self.h1 = 0
        self.links = []
        self.meta = {}
        self.schema = []
        self.in_json = False
    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        if tag == 'h1':
            self.h1 += 1
        if tag == 'link':
            self.links.append(a)
        if tag == 'meta':
            self.meta[a.get('name', a.get('property', ''))] = a.get('content', '')
        if tag == 'script' and a.get('type') == 'application/ld+json':
            self.in_json = True
    def handle_endtag(self, tag):
        if tag == 'script':
            self.in_json = False
    def handle_data(self, data):
        if self.in_json:
            self.schema.append(json.loads(data))

sitemap = ET.parse(root / 'sitemap.xml')
urls = {e.text for e in sitemap.findall('.//{*}loc')}
expected = set()
for page in root.glob('*.html'):
    parser = Head()
    parser.feed(page.read_text())
    url = base + ('' if page.name == 'index.html' else page.name)
    expected.add(url)
    assert parser.h1 == 1, (page, parser.h1)
    assert any(a.get('rel') == 'canonical' and a.get('href') == url for a in parser.links), page
    assert {a.get('hreflang') for a in parser.links if a.get('rel') == 'alternate'} == {'en','de','x-default'}, page
    for key in ('description','theme-color','og:title','og:description','og:image','twitter:card','twitter:image'):
        assert parser.meta.get(key), (page, key)
    assert len(parser.schema) == 1 and parser.schema[0].get('url') == url, page
assert urls == expected, (urls ^ expected)
print(f'OK: SEO metadata, headings and sitemap for {len(expected)} pages')
