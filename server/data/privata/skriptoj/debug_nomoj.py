import re, hashlib, html, os
os.chdir('/home/j/Code/EsperantoRadio')

def nomo(id_, unescape):
    g = html.unescape(id_) if unescape else id_
    id2 = g
    san = re.sub(r'[^A-Za-z0-9._-]', '_', id2)[:60]
    h = hashlib.md5(id2.encode()).hexdigest()[:8]
    return f"{san}_{h}"

for slug in ['bitmono', 'radiovatikana', 'sano']:
    xml = open(f'server/data/privata/fluoj/{slug}.xml', encoding='utf-8', errors='replace').read()
    items = re.findall(r'<item>.*?</item>', xml, re.S)
    Have = set(os.listdir(f'server/data/privata/transkriptoj/{slug}')) if os.path.isdir(f'server/data/privata/transkriptoj/{slug}') else set()
    print(f"== {slug}: {len(Have)} transkriptoj")
    for it in items[:8]:
        g = re.search(r'<guid[^>]*>(.*?)</guid>', it, re.S)
        g = g.group(1).strip() if g else ''
        for unesc in (False, True):
            n = nomo(f"{slug}:{g}", unesc) + '.txt'
            if n in Have:
                print(f"   MATCH unesc={unesc}: {n[:70]}  guid={g[:60]}")
                break
        else:
            m = re.search(r'<description>(.*?)</description>', it, re.S)
            txt = re.sub(r'<[^>]+>', '', m.group(1)).strip() if m else ''
            print(f"   neniu: guid={g[:50]} desc_len={len(txt)}")
