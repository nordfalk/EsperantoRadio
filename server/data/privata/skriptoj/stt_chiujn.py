"""STT-paŝo de la arkiv-servilo (provizore Python — la modelo kaj chunking venas el PR #157).

Elŝutas la N plej novajn epizodojn (po kanalo) kies <description> mankas kaj
transskribas ilin per la NVIDIA Esperanto-Conformer (INT8 ONNX) en
server/data/privata/transkriptoj/<slug>/<nomo>.txt — sama dosiernomo-regulo kiel en
ArkivKonstruilo.transkriptoDosieroNomo (Kotlin).
"""
import json, re, os, sys, hashlib, html, subprocess, concurrent.futures as cf, time, multiprocessing as mp

ROOT = '/home/j/Code/EsperantoRadio'
os.chdir(ROOT)
sys.path.insert(0, os.path.join(ROOT, 'server/data/privata/esr'))
os.environ['EO_SRT_MODEL_DIR'] = os.path.join(ROOT, 'server/data/privata/modelo')

N_POR_KANALO = int(os.environ.get('N_POR_KANALO', '5'))
MAKS_DAURO_MIN = int(os.environ.get('MAKS_DAURO_MIN', '300'))
WORKERS = int(os.environ.get('WORKERS', '4'))

# jam elŝutitaj (radiovatikana) — per enclosure-url
PREEXISTING = {
    'https://media.vaticannews.va/media2/audio/program/36154/esperanto_mer_041126.mp3': 'server/data/privata/audio/esperanto_mer_041126.mp3',
    'https://media.vaticannews.va/media2/audio/program/1930/esperanto_dom_011126.mp3': 'server/data/privata/audio/esperanto_dom_011126.mp3',
    'https://media.vaticannews.va/media2/audio/program/36154/esperanto_mer_281026.mp3': 'server/data/privata/audio/esperanto_mer_281026.mp3',
    'https://media.vaticannews.va/media2/audio/program/1930/esperanto_dom_251026.mp3': 'server/data/privata/audio/esperanto_dom_251026.mp3',
    'https://media.vaticannews.va/media2/audio/program/36154/esperanto_mer_211026.mp3': 'server/data/privata/audio/esperanto_mer_211026.mp3',
}

def legu_cfg():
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
    return json.loads(purigita, strict=False)

def dosiero_nomo(id_):
    san = re.sub(r'[^A-Za-z0-9._-]', '_', id_)[:60]
    h = hashlib.md5(id_.encode()).hexdigest()[:8]
    return f"{san}_{h}"

def dur_min(d):
    if not d or d == '?':
        return 0
    parts = d.split(':')
    try:
        if len(parts) == 3:
            return int(parts[0]) * 60 + int(parts[1]) + int(parts[2]) / 60
        if len(parts) == 2:
            return int(parts[0]) + int(parts[1]) / 60
        return int(parts[0]) / 60  # nuraj sekundoj
    except ValueError:
        return 0

def laborlisto():
    data = legu_cfg()
    kanaloj = [k for k in data['kanaloj'] if k.get('elsendojRssUrl')]
    laboro = []
    for k in kanaloj:
        # 2026-12-27 (PR #272): kanaloj kun "stt": false en la konfiguro (ekz.
        # satamikaro — 2-horaj elsendoj sen itunes:duration, ĝis 178 MB) ne eniru
        # la STT-vicon; alie ĉiu rulo elŝutus ĝis 10 × 170 MB.
        if k.get('stt') is False:
            continue
        slug = k['kodo']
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
                continue
            guid_m = re.search(r'<guid[^>]*>(.*?)</guid>', it, re.S)
            guid = html.unescape(guid_m.group(1)).strip() if guid_m else ''
            enc = re.search(r'<enclosure[^>]*url="([^"]+)"', it)
            if not enc:
                continue
            dur = re.search(r'<itunes:duration>([^<]+)</itunes:duration>', it)
            dm = dur_min(dur.group(1) if dur else '?')
            if dm > MAKS_DAURO_MIN:
                continue
            id_ = f"{slug}:{guid}"
            nomo = dosiero_nomo(id_)
            if os.path.exists(f'server/data/privata/transkriptoj/{slug}/{nomo}.txt'):
                continue
            elektitaj.append((slug, id_, enc.group(1), nomo, round(dm, 1)))
        laboro.extend(elektitaj[:N_POR_KANALO])
    return laboro

def elŝutu(url, dest):
    if os.path.exists(dest) and os.path.getsize(dest) > 0:
        return True  # (malplena dosiero de fiaskinta malnova elŝuto ne validu!)
    # Reprova elŝuto kun Range-daŭrigo (melburno.org.au ofte tranĉas la ligon
    # meze — IncompleteRead); la parta dosiero restas en tmp/ ĉe la radiko
    # (gitignorita, NENIAM en la kanona arbo) kaj ne poluas la kaŝon,
    # atoma os.replace nur post kompleta elŝuto.
    import urllib.request
    os.makedirs('tmp', exist_ok=True)
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    tmp = os.path.join('tmp', 'stt-' + os.path.basename(dest) + '.tmp')
    for provo in range(4):
        try:
            fer = os.path.getsize(tmp) if os.path.exists(tmp) else 0
            headers = {'User-Agent': 'EsperantoRadio-arkivservilo/1.0'}
            if fer:
                headers['Range'] = f'bytes={fer}-'
            req = urllib.request.Request(url, headers=headers)
            with urllib.request.urlopen(req, timeout=120) as r:
                status = getattr(r, 'status', 200)
                if status == 206:
                    # daŭrigo: akceptu nur se la respondo efektive komenciĝas ĉe fer
                    cr = r.headers.get('Content-Range', '')
                    try:
                        komenco = int(cr.split(' ', 1)[1].split('-', 1)[0])
                    except (IndexError, ValueError):
                        komenco = -1
                    if komenco != fer:
                        os.remove(tmp)  # neatendita daŭrigo — recommencu de la komenco
                        raise IOError(f'Content-Range komenciĝas ĉe {komenco}, atendita {fer}')
                    modo = 'ab'
                else:
                    # 200: la servilo resendis la TUTAN dosieron — reskribu de la komenco
                    fer = 0
                    modo = 'wb'
                atendita = r.headers.get('Content-Length')
                ricevita = 0
                with open(tmp, modo) as f:
                    while True:
                        bloko = r.read(1 << 20)
                        if not bloko:
                            break
                        f.write(bloko)
                        ricevita += len(bloko)
                if atendita is not None and ricevita != int(atendita):
                    # mallonga respondo (read() povas finiĝi sen escepto) — konservu la parton por reprovo
                    raise IOError(f'mallonga respondo: {ricevita} bajtoj, Content-Length={atendita}')
            os.replace(tmp, dest)
            return True
        except Exception as e:
            print(f"  elŝut-eraro (provo {provo+1}/4) {url[:60]}: {e}", flush=True)
    try:
        os.remove(tmp)
    except OSError:
        pass
    return False

def laboru_unu(spec):
    slug, id_, url, nomo, dm = spec
    audio = f'server/data/privata/audio/{nomo}.mp3'
    if url in PREEXISTING and os.path.exists(PREEXISTING[url]):
        import shutil
        shutil.copy(PREEXISTING[url], audio)
    elif not elŝutu(url, audio):
        return f"FIASKO {slug} {nomo}"
    # anchor.fm foje liveras MP4/M4A-ujojn kiel ".mp3" — mpg123 ne povas ilin malkodi;
    # konvertu per ffmpeg al 16-kHz-monoa WAV en tmp/ (2026-12-14)
    al_laboro = audio
    try:
        with open(audio, 'rb') as f:
            kapo = f.read(12)
        if kapo[4:8] == b'ftyp':
            import subprocess, shutil
            ffmpeg = os.environ.get('FFMPEG') or shutil.which('ffmpeg') or '/home/j/.local/bin/ffmpeg'
            os.makedirs('tmp', exist_ok=True)
            wav = os.path.join('tmp', 'stt-' + os.path.basename(audio) + '.wav')
            if not (os.path.exists(wav) and os.path.getsize(wav) > 0
                    and os.path.getmtime(wav) >= os.path.getmtime(audio)):
                # skribu al provizora vojo kaj nur kompleta WAV iĝu kaŝo (os.replace) —
                # parta eligo de fiaskinta ffmpeg neniam pasigu la kaŝkontrolon
                prov = wav + '.part'
                try:
                    subprocess.run([ffmpeg, '-y', '-loglevel', 'error', '-i', audio,
                                    '-ac', '1', '-ar', '16000', '-f', 'wav', prov],
                                   check=True, capture_output=True)
                    os.replace(prov, wav)
                except Exception:
                    try:
                        os.remove(prov)
                    except OSError:
                        pass
                    raise
            al_laboro = wav
    except Exception as e:
        return f"FIASKO {slug} {nomo} (konvert-eraro: {e.__class__.__name__})"
    try:
        from eo_srt.model import load_model
        model = load_model(os.environ['EO_SRT_MODEL_DIR'])
    except Exception:
        # modelŝarga problemo NE rilatas al la audiodosiero: ne forigu ĝin,
        # lasu la escepton eskali — tio haltigas la tutan runon (kiel antaŭe)
        raise
    try:
        from eo_srt.transcribe import transcribe_to_segments
        t0 = time.time()
        segs = transcribe_to_segments(model, al_laboro)
    except Exception as e:
        # unu ne-dekodigebla dosiero ne mortigu la tutan runon;
        # forigu la laboran kopion kaj (se M4A) ankaŭ la kaŝitan originalon
        for p in {al_laboro, audio}:
            try:
                os.remove(p)
            except OSError:
                pass
        return f"FIASKO {slug} {nomo} (dekod-eraro: {e.__class__.__name__})"
    teksto = "\n".join(s.text for s in segs)
    if not teksto.strip():
        # senparola audio: neniam skribu malplenan transskripton (ĝi kaŭzus
        # "transkripton sen rezumo" kaj senfinan re-provon); forigu la audion
        for p in {al_laboro, audio}:
            try:
                os.remove(p)
            except OSError:
                pass
        return f"FIASKO {slug} {nomo} (malplena transskribo)"
    dest_dir = f'server/data/privata/transkriptoj/{slug}'
    os.makedirs(dest_dir, exist_ok=True)
    open(f'{dest_dir}/{nomo}.txt', 'w', encoding='utf-8').write(teksto)
    return f"OK {slug} {nomo} ({dm} min, {time.time()-t0:.0f}s, {len(teksto)} signoj)"

def main():
    laboro = laborlisto()
    tuta = sum(x[4] for x in laboro)
    print(f"{len(laboro)} epizodoj por STT, entute ~{tuta:.0f} min da audio", flush=True)
    if not laboro:
        return
    ctx = mp.get_context('spawn')
    with ctx.Pool(WORKERS) as pool:
        for rez in pool.imap_unordered(laboru_unu, laboro):
            print(rez, flush=True)
    print("STT preta.", flush=True)

if __name__ == '__main__':
    main()
