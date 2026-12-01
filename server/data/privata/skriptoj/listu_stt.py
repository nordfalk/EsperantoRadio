import json, re, os, hashlib, html

os.chdir('/home/j/Code/EsperantoRadio')
cfg = open('shared/src/commonMain/resources/esperantoradio_konfiguro.json', encoding='utf-8').read()
out, en_ceno, i = [], False, 0
while i < len(cfg):
    c = cfg[i]
    if en_ceno:
        out.append(c)
        if c == '\\':
            out.append(cfg[i+1]); i += 2; continue
        if c == '"':
            en_ceno = False
        i += 1
    elif c == '"':
        en_ceno = True; out.append(c); i += 1
    elif c == '/' and i + 1 < len(cfg) and cfg[i+1] == '/':
        while i < len(cfg) and cfg[i] != '\n':
            i += 1
    else:
        out.append(c); i += 1
purigita = re.sub(r'\\(?![/bfnrtu"\\])', r'\\\\', ''.join(out))
data = json.loads(purigita, strict=False)

KANALOJ = {k['kodo']: k for k in data['kanaloj'] if k.get('elsendojRssUrl')}
N_POR_KANALO = int(os.environ.get('N_POR_KANALO', '10'))

def dosiero_nomo(id_):
    san = re.sub(r'[^A-Za-z0-9._-]', '_', id_)[:60]
    h = hashlib.md5(id_.encode()).hexdigest()[:8]
    return f"{san}_{h}"

stt_broj = 0
for slug in sorted(KANALOJ):
    fn = f'server/data/privata/fluoj/{slug}.xml'
    if not os.path.exists(fn):
        continue
    xml = open(fn, encoding='utf-8', errors='replace').read()
    items = re.findall(r'<item>.*?</item>', xml, re.S)
    elektitaj = []
    for it in items:
        m = re.search(r'<description>(.*?)</description>', it, re.S)
        txt = re.sub(r'<[^>]+>', '', m.group(1)).strip() if m else ''
        if len(txt) >= 20:
            continue  # havas priskribon
        guid_m = re.search(r'<guid[^>]*>(.*?)</guid>', it, re.S)
        guid = html.unescape(guid_m.group(1)).strip() if guid_m else ''
        enc = re.search(r'<enclosure[^>]*url="([^"]+)"', it)
        if not enc:
            continue
        id_ = f"{slug}:{guid}"
        nomo = dosiero_nomo(id_)
        if os.path.exists(f'server/data/privata/transkriptoj/{slug}/{nomo}.txt'):
            continue  # jam transskribita
        dur = re.search(r'<itunes:duration>([^<]+)</itunes:duration>', it)
        elektitaj.append((id_, enc.group(1), dur.group(1) if dur else '?', nomo))
    elektitaj = elektitaj[:N_POR_KANALO]
    if elektitaj:
        stt_broj += len(elektitaj)
        print(f"== {slug}: {len(elektitaj)} por STT")
        for id_, url, dur, nomo in elektitaj:
            print(f"   {dur:>8}  {nomo[:50]}  {url[:90]}")
print(f"ENTUTE: {stt_broj} epizodoj por STT")
