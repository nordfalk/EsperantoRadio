import json, re, urllib.request, os, concurrent.futures as cf

os.chdir('/home/j/Code/EsperantoRadio')
cfg = open('shared/src/commonMain/resources/esperantoradio_konfiguro.json', encoding='utf-8').read()
# JSONC: forigu //-komentojn, sed ne ene de ĉenoj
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
os.makedirs('server/data/privata/fluoj', exist_ok=True)
kanaloj = [k for k in data['kanaloj'] if k.get('elsendojRssUrl')]
print(f"{len(kanaloj)} podkastaj kanaloj", flush=True)

def fetch(k):
    slug, url = k['kodo'], k['elsendojRssUrl']
    fn = f'server/data/privata/fluoj/{slug}.xml'
    # Ĉiam elŝutu freŝe (atome: portempa dosiero + os.replace). Ĉe erero retrorigardu
    # al la ekzistanta kaŝo — unu mortinta fluo ne devas panei la tutan arkivon.
    err = ''
    try:
        req = urllib.request.Request(url, headers={'User-Agent': 'EsperantoRadio-arkivservilo/1.0'})
        with urllib.request.urlopen(req, timeout=40) as r:
            datumo = r.read()
        with open(fn + '.tmp', 'wb') as t:
            t.write(datumo)
            t.flush()
            os.fsync(t.fileno())
        os.replace(fn + '.tmp', fn)
    except Exception as e:
        if not os.path.exists(fn):
            return slug, -1, -1, f"{type(e).__name__}: {e}"[:80]
        err = f"kaŝo uzata ({type(e).__name__}: {e})"[:80]
    try:
        xml = open(fn, encoding='utf-8', errors='replace').read()
        items = re.findall(r'<item>.*?</item>', xml, re.S)
        sen = 0
        for it in items:
            m = re.search(r'<description>(.*?)</description>', it, re.S)
            txt = re.sub(r'<[^>]+>', '', m.group(1)).strip() if m else ''
            if len(txt) < 20:
                sen += 1
        return slug, len(items), sen, err
    except Exception as e:
        return slug, -1, -1, f"{type(e).__name__}: {e}"[:80]

with cf.ThreadPoolExecutor(8) as ex:
    rez = list(ex.map(fetch, kanaloj))
print(f"{'kanalo':28} {'eroj':>5} {'sen priskr.':>11}")
for slug, n, sen, err in sorted(rez):
    if n < 0:
        print(f"{slug:28} ERARO: {err}")
    elif sen > 0:
        print(f"{slug:28} {n:5} {sen:11}  <-- SEN PRISKRIBO {err}")
    else:
        print(f"{slug:28} {n:5} {sen:11} {err}")
