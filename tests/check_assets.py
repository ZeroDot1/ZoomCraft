"""Check offline assets and EN/DE consistency without additional packages."""
from pathlib import Path
from html.parser import HTMLParser
import json
import re
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
src = root / 'app/src/main'
site = root / 'docs'
assets = src / 'assets'
assert (root/'LICENSE').read_bytes() == (assets/'LICENSE').read_bytes() == (site/'LICENSE.txt').read_bytes()
assert (assets/'icon.svg').read_bytes() == (site/'icon.svg').read_bytes()
web = (assets/'web.js').read_text()
filters = json.loads(re.search(r'const filters=(\[.*?\]);', web, re.S)[1])
java = next(src.rglob('MagnifierEngine.java')).read_text()
assert [x.strip() for x in re.search(r'enum Filter\s*\{([^}]+)', java)[1].split(',')] == [f[0] for f in filters]

class Links(HTMLParser):
    def handle_starttag(self, tag, attrs):
        values = dict(attrs)
        if tag == 'img':
            assert 'alt' in values
        for key in ['src', 'href']:
            link = values.get(key, '').split('#')[0]
            if link.startswith('https://'):
                assert tag == 'a' or (tag == 'link' and values.get('rel') in ('canonical', 'alternate')), link
            elif link:
                assert (site/link).is_file(), link

keys = []
for i, (folder, locale, page) in enumerate([('values','en-US','index'),('values-de','de-DE','de')]):
    strings = {item.attrib['name']: item.text for item in ET.parse(src/'res'/folder/'strings.xml').getroot()}
    keys.append(strings.keys())
    for n, f in enumerate(filters):
        assert strings['filter_'+str(n)] == f[i+1]
    Links().feed((site/(page+'.html')).read_text())
    store = root/'fastlane/metadata/android'/locale
    assert len((store/'short_description.txt').read_text().strip()) <= 80
    for name in ['menu','filters','server']:
        image = (site/'screens'/(locale[:2]+'-'+name+'.png')).read_bytes()
        assert image.startswith(b'\x89PNG') and image == (store/'images/phoneScreenshots'/(name+'.png')).read_bytes()
assert keys[0] == keys[1]
print('OK: EN/DE resources, filters, site links, icons, licenses and store images')

demo = (site/'demo-filters.js').read_text()
demo_filters = json.loads(demo.removeprefix('export const demoFilters = ').strip().removesuffix(';'))
assert [(f['id'], f['en'], f['de']) for f in demo_filters] == [tuple(f) for f in filters]
assert all(f['description'][lang] for f in demo_filters for lang in ('en', 'de'))
