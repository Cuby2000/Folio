"""Check that Android translations cover the same UI and format arguments."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET

base = Path(__file__).resolve().parents[1] / 'app/src/main/res'
tags = [node.get('{http://schemas.android.com/apk/res/android}name')
        for node in ET.parse(base / 'xml/languages.xml').getroot()]
assert tags[0] == 'en'
for tag in tags:
    folder = 'values' if tag == 'en' else 'values-' + tag
    strings = {node.get('name'): node.text for node in ET.parse(base / folder / 'strings.xml').getroot()}
    if tag == 'en':
        english = strings
    assert strings.keys() == english.keys(), tag
    for key, value in strings.items():
        assert value.strip('" '), (tag, key)
        fmt = r'%\d+\$[ds]'
        assert sorted(re.findall(fmt, value)) == sorted(re.findall(fmt, english[key])), (tag, key)
    print(tag, len(strings), 'strings checked')
