---
name: servilo-arkivo
description: Ŝargu ĉi tiun skill-on kiam temas pri la arkiv-servilo de EsperantoRadio — la Kotlin-modulo server/ (arkiv-konstruilo), la publika elŝutejo ĉe javabog.dk, la dispozicio publika/privata, STT-transskriboj kaj AI-rezultoj, aŭ la fluon ruli kaj publikigi (rsync).
---

# Servilo-arkivo (server/)

Nia servilo estas **simplaj elŝuteblaj dosieroj** (ne HTTP-API ankoraŭ): la enhavo de
`server/data/publika/` estas servata de Apache kiel statikaj dosieroj.

## Kanona datum-loko (2026-11-24)

**`/home/j/Code/EsperantoRadio/server/data/`** estas la ĉefloko de la servilaj datumoj
(la 2,7 GB kun: `privata/audio/`, `modelo/`, `transkriboj/`, `rezumoj/` …).
### Fina decido pri la ligiloj (2026-11-24) — reproduktenda en ĈIU kontrolilo

Laborkopioj (ekz. `mobile-app4/`) dividas la kanonan arbon per **SUB-LIGILOJ, ne
per tuta-direktoria ligilo** (konsideritaj alternativoj: tuta ligilo — poluigebla
de akcidentaj skriboj kaj neuzebliga por git; nur subligiloj en data/* —
sen versiado de la prezentpaĝo). La fina strukturo:

```
server/data/                      ← REALA
├── privata → <kanona>/privata    ← LIGILO (la hereda fluoj/ NE ligiĝas)
└── publika/                      ← REALA
    ├── index.html, icon.png, uzado.html, historio.html  ← REALAJ, GIT-VERSIAJ
    ├── bildoj/ (supraj emblemoj), esperantoradio_konfiguro.json ← REALAJ, GIT-VERSIAJ (vidu .gitignore)
    ├── kanaloj/        → <kanona>/publika/kanaloj   ┐
    ├── apo/            → <kanona>/publika/apo       ├ LIGILOJ
    └── apo-beta/       → <kanona>/publika/apo-beta  ┘
```

`publika/bildoj/` enhavas `kanalajn emblemojn` (`<slug>.<ekst>`) kaj
`elsendoj/<kanalo-slug>/<kanalo-slug>_<dato>_<md5(id)[:8]>.<ekst>` (ekde PR #214
sha1-nomoj en `elsendoj/`-radiko, ekde 2026-12 po-kanalaj subdosierujoj kun
laŭdataj legeblaj nomoj; la malnovaj sha1-nomoj
restas en la radiko ĝis la transito finiĝas) — la elsendaj bildetoj, kiujn
`ArkivKonstruilo.speguluElsendajnBildetojn` spegulas samdevene (C56: CORS);
`FluSkribilo` skribas ilin kiel ero-nivelan `<itunes:image>` en la fluojn.

**Kial**: `publika/` devas esti REALA, por ke git povu versii la prezentpaĝon;
`privata` povas esti unu ligilo (nenio versienda); akcidenta skribo en
`server/data/` restas LOKALA; la prezentpaĝo restas PR-reviziinda. LA PUBLIKIGA
RSYNC DEVAS UZI `-L`.

**Recepto por nova kontrolilo** (post `git clone` la realaj git-dosieroj jam
ekzistas: `publika/index.html`, `publika/icon.png`, la supraj emblemoj en
`publika/bildoj/` kaj la purigita `publika/esperantoradio_konfiguro.json` — nur la
ligiloj kaj la per-elsendaj bildetoj mankas):

```bash
cd <repo>
ln -s /home/j/Code/EsperantoRadio/server/data/privata  server/data/privata
ln -s /home/j/Code/EsperantoRadio/server/data/publika/kanaloj  server/data/publika/kanaloj
ln -s /home/j/Code/EsperantoRadio/server/data/publika/apo      server/data/publika/apo
ln -s /home/j/Code/EsperantoRadio/server/data/publika/apo-beta server/data/publika/apo-beta
mkdir -p server/data/publika/bildoj/elsendoj   # gitignorita, plenigata de la konstruilo
```
**Portempaj dosieroj** (protokoloj, provaj skriptoj, mezuradoj) apartenas al
`tmp/` ĉe la radiko de la propra laborkopio (gitignorita) — NENIAM al la
kanona arbo, kiu estas dividebla kun aliaj taskoj kaj agentoj.
La prezentpaĝo (`publika/index.html`, `icon.png`) estas GIT-VERSIAJ realaj dosieroj —
ŝanĝu per PR; post mergo SKRIBU ankaŭ la kanonan kopion (aŭ rulu la publikigan rsync -L,
kiu publikigas la laborkopian version).

## Publika baz-URL

```
https://javabog.dk/esperanto-radio/        (= server/data/publika/ lokale)
├── index.html + icon.png                (prezentpaĝo — en laborkopio GIT-VERSIAJ realaj dosieroj)
├── esperantoradio_konfiguro.json        (purigita, strikta JSON; kopiiĝas je ĉiu rulo;
│                                          la emblemoUrl-oj jam resskribitaj al bildoj/)
├── kanaloj/<slug>.xml                   (riĉigitaj RSS-fluoj, RSS 2.0 + iTunes)
├── bildoj/<slug>.<png|jpg|gif|webp>     (emblemo-spegulo — C56, por samdevena Coil-ŝargo)
└── apo/                                 (produkta wasmJs-fasko de la retversio — C56:
                                           .js/.wasm/index.html, ~17 MB; NENIAM privatajn
                                           dosierojn ĉi tien)
```

**La retversio (C56, 2026-11-24) gastigas samdevene**: la PRODUKTA retejo estas
`https://javabog.dk/esperanto-radio/apo/`; novaj konstruoj tamen iras UNUE al
`apo-beta/` (REGULO 2026-11-25, vidu «Publikigi»). Sur la retumilo
`uzuOriginajnFluojn=false` (AppStato laŭ `platformo`) — nur la arkivaj fluoj kaj la
spegulitaj bildoj estas ŝargataj (la originaloj estas CORS-blokitaj); la sono ludas
rekte el la fonto per HTML-`<audio>` (ne CORS-bezona). Konstruo:
`./gradlew :webApp:kopiuAlApoBetaElsutejo` (kopias el
`webApp/build/dist/wasmJs/productionExecutable/` al `publika/apo-beta/`), poste la
kutima rsync. La produktan `apo/` oni ĝisdatigas NUR per `:webApp:kopiuAlApoElsutejo` +
la aparta apo-rsync — laŭ eksplicita peto de la posedanto.

**REGULO (posedanto, 2026-11-25): `publika/apo/` ne ŝanĝiĝas sen eksplicita peto.**
Ŝanĝoj al la reta apo inter eldonoj iras al `publika/apo-beta/`
(https://javabog.dk/esperanto-radio/apo-beta/) — kreu tiun dosierujon per
`mkdir -p server/data/publika/apo-beta` kaj kopiu la konstruaĵon tien; la kutima
rsync publikigas ĝin AŬTOMATE (ĝi estas ja parto de `publika/`). Ekzistas tie
loka `index.html`. `publika/apo/` tuŝiĝas NUR kiam la posedanto diras
ekz. «publikigu la novan version de la reta apo al apo/».

La **apo konsumas tiujn fluojn kunfandante kun la originalaj**: `arkivoBazoUrl` en
`esperantoradio_konfiguro.json` → `ElsendoDeponejoImpl` elŝutas paralele
`<arkivoBazoUrl><slug>.xml` kaj la originalan `elsendojRssUrl` kaj kunfandas la rezultojn
per `kunfanduElsendojn` (laŭ ID: la arkivo venkas; la originalo aldonas la novajn
elsendojn, do ili aperas tuj eĉ se la arkivo estas malfreŝa). Se ambaŭ fiaskas, la apo
uzas la kaŝon (enmemora, poste diska). La arkivaj fluoj portas la finan ID-on kiel
`guid` (`<slug>:…`) — tial `deArkivo=true` ĉe la parsado konservas ĝin (stabilaj ID-oj
inter fontoj). Vidu `docs/nova/04_parsado_kaj_arkivo.md` → „Arkivo-unue“.

**Diagnozo ĉe amasaj fiaskoj de javabog.dk en la app-protokoloj** (2026-12-25):
- Unue kontrolu HTTP `Last-Modified` de `kanaloj/<slug>.xml` (ekz. per `curl -sI`) —
  ĉu la taga publikigo entute rulis? 2026-12-20→25 la arkivo estis malfreŝa (Varsovia Vento
  mankis «La 201a elsendo» de 22/12); **kialo: la komputilo estis suspendita** (konfirmis
  la posedanto 2026-12-25). Ekde 2026-12-25 la taga publikigo ruliĝas per
  `cron_daily_publikigo.sh` (systemd-temporegistrilo kun `Persistent=true` aŭ
  `/etc/cron.daily`) — maltrafita mateno estas re-provata post la sekva starto, do
  suspendiĝo ne plu haltigas ĝin silente. Se tamen io mankas: rulu `cron_publikigu.sh`
  mane (aŭ kontrolu Last-Modified).
- La tempolimoj mem koncentriĝis je 06–09 UTC (matena uz-pinto; 285 el 294 fiaskoj de
  20/12 en tiu fenestro), dum la servilo respondis en 0,07–0,16 s je kontrola momento.
  La XML-oj estas 26–353 kB × 30+ kanaloj ≈ 2–4 Mb po plena refreŝigo — sur malrapidaj/
  ŝtopitaj retoj (multaj uzantoj sur ĉela reto) la 10-s arkiv-tempolimo sufiĉas. La
  fallback (originaloj/kaŝo) maskas tion (A4). Eblaj mildigoj (decido de la posedanto):
  kondiĉaj petoj (ETag/If-Modified-Since), pli malgranda arkivo, pli longaj tempolimoj.

## Dispozicio

```
server/data/
├── publika/     ← PUBLIKU: kanaloj/*.xml + esperantoradio_konfiguro.json
└── privata/     ← NE publikigu: transkriptoj/, rezumoj/, audio/, modelo/, esr/,
                   kaŝo/, fluoj/, skriptoj/, stato.json, logoj
```

- **Transskriboj kaj rezumoj estas PRIVATAJ** (ne pretaj / krudaj). La publikaj fluoj
  enhavas nur la pretan AI-rezulton en `<description>` (4–9 linioj + fina frazo
  „Rezumo farita de la sondosiero per AI. Eraroj povas okazi“), neniam
  `podcast:transcript`-ligilon.
- `server/data/` estas gitignorata KROM la GIT-VERSIAJ partoj (2026-12-01):
  `publika/index.html` + `icon.png` kaj `privata/skriptoj/` (la servilaj
  skriptoj estas parto de la programaro); ĉio cetera (modeloj, transskriptoj,
  rezumoj, audio, fluoj, kaŝoj, stato) restas datumoj kaj ne versioniĝas.

## Ruli la konstruilon (Kotlin, parsado per la sama RssParsilo kiel la apo)

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
./gradlew :server:arkivKonstruilo                      # ĉiuj kanaloj (rete)
./gradlew :server:arkivKonstruilo --args="radiovatikana"   # nur unu kanalo
./gradlew :server:arkivKonstruilo --args="--kaŝo"     # el kaŝo, sen reto
```

### Paĝigo de fluoj (2026-12-01)

Kelkaj fluoj (ekz. WordPress-kategorioj kiel `pola-retradio.org/category/elsendoj/feed/`)
havas multajn paĝojn sed NENIAN `rel="next"` en la fluo mem — ili akceptas `?paged=N`.
Por tiaj kanaloj la agordo portas:

```jsonc
"elsendojRssUrl": "https://pola-retradio.org/category/elsendoj/feed/",
// Nur por la arkiv-konstruilo — la apo ignoras tiun objekton (ekde 2026-12-26):
"arkivo": {
  "paginacio": "https://pola-retradio.org/category/elsendoj/feed/?paged=%d",  // %d = paĝnumero
  "maksPaĝoj": 200                                                            // anstataŭ la tutmonda MAKS_PAĜOJ=10
}
```

La konstruilo sekvas `arkivo.paginacio` se difinita, alie `rel="next"`. Ĉe `rel="next"` ĝi ĉesas
frue ĉe la unua jam-arkivita ero. Ĉe `paginacio`-fluoj (plena arkivo) ĝi ĉesas post
3 sinsekvaj tute arkivitaj paĝoj (regula rulo: ~30 s anstataŭ ~15 min) aŭ post 2
sinsekvaj paĝoj sen ajna kruda `<item>` (fino de la fluo; 2026-12-01 polaretradio:
paĝo kun nur-tekstaj afiŝoj sen `<enclosure>` donas 0 novajn elsendojn sed NE haltigas).
Se vi ŝanĝas la fluon de tia kanalo (aŭ la arkivo venis el alia fluo), FORIGU
`kanaloj/<slug>*.xml` por devigi plenan re-kolekton (2026-12-04).
**Verifikado de paĝigaj ŝanĝoj (2026-12-26, PR #255):** rulu ĉiam en izola worktree kun
KOPIO de la kanona arkivo (ne kun malplena arkivo) — la frua halto okazas nur kiam la
arkivo jam kovras la unuajn paĝojn, do malplena arkivo ĉiam ŝajne sukcesas. Se la arkivo
enhavas ≥1 plenan paĝon (rel=next) resp. ≥3 paĝojn (paginacio), la config-ŝanĝo sole ne
sufiĉas: necesas unufoja forigo + plena rekolekto en la kanona kontrolilo, poste komparo
de ID-oj kaj metadatumoj (titolo/dato/enclosure) kontraŭ la rezerv-kopio — nombro +
datintervalo ne sufiĉas.
Atentu: la ĝenerala `/feed/` de WordPress montras nur ~10 afiŝojn
(kaj ofte nur kelkajn kun `<enclosure>`) — por la plena arkivo uzu la kategorio-fluon.
Paĝigitaj fluoj: unua plena kolekto kostas ~15 min (polaretradio: ~154 paĝoj), sed regulaj
ruloj haltas post 3 tute arkivitaj paĝoj (~30–70 s) — vidu la tekston sube.

**Atentu pri `HttpTimeout` (2026-12-04):** la per-request-a `timeout { … }`-agordo funkcias
nur se la kromprogramo estas instalita en la kliento: `HttpClient(CIO) { install(HttpTimeout) }`.
Sen `install`, pendanta paĝo (konekto akceptita, neniam respondo — tipa rate-limit) blokas
la konstruilon POR ĈIAM; la tempolimoj en `kolektuElsendojn` estas senefikaj sen ĝi.

### Limigo de la arkiva fluo (2026-12-03)

La publika fluo `kanaloj/<slug>.xml` limiĝas al la konstanto `MAKS_ELSENDOJ_EN_ARKIVO = 100`
plej novaj elsendoj (ĉiuj kanaloj — pli malpeza por la apo). Se la kolektita listo estas
pli longa, la plena listo skribiĝas al `kanaloj/<slug>_plena.xml` (ekz. polaretradio:
100 en la publika, ~1400 en la plena). La sekva konstruil-rulo kunfandas kun la PLENA
dosiero (ne kun la limigita), do neniuj ID-oj perdiĝas.

**Plena arkiva ankro por la reala elsendo-nombro (2026-12-26; nestita formo
2026-12-27):** ĉe limigitaj kanaloj la konstruilo kalkulas objekton
`plenaArkivaAnkro` kun `antaŭDato` (D = ruldato − 3 monatoj) kaj `elsendoNombro`
(N = elsendoj de la plena listo kun dato strikte < D) NUR el fidinda kolekto (ne
`--kaŝo`, sen paĝa fiasko aŭ atingita paĝlimo) kaj post sukcesaj flu-skriboj. Ĉe
nefidinda kolekto aŭ fiasko de flu-skribo ĝi konservas la antaŭan ankron, se
ekzistas; alie ankro mankas. La konstruilo ENMETAS ĝin en la publikigatan
`esperantoradio_konfiguro.json`. Ĝi staras tuj antaŭ `arkivo`, se tiu objekto
ekzistas, alie tuj post `elsendojRssUrl` resp. `elsendojHtmlUrl` (vidu
`ArkivKontoj.kt`). El tio la apo kalkulas la realan totalon N + (videblaj elsendoj
ekde D) kaj montras ĝin anstataŭ «N+ elsendoj» nur kiam
`kalkuluArkivanTotalon` redonas valoron. Se la ankro mankas, la fluo estas
nelimigita aŭ malplena, aŭ la plej malnova ŝargita dato estas ĉe aŭ post D, la
totalo ne kalkuliĝas. Tiam la UI montras «N+ elsendoj» se plena-arkiva markilo
ekzistas, alie nur la nombron de ŝargitaj elsendoj. Ĉe partaj ruloj (`--args=slug`)
la ankroj de la ne-prilaboritaj kanaloj transpreniĝas el la antaŭa publikigita
konfiguro; malnovaj plataj kampoj migriĝas kaj ripeta rulo ne duobligas la
objekton. La objekto aperas NUR en la publikigita kopio, neniam en la paktita
fonto — ne redaktu ĝin mane (ĝi malaperus ĉe la sekva rulo).

**Publikiga leciono (2026-12-29, PR #271):** post kunfando de ankro-kodo rulu la
konstruilon RETE el la ĵus kunfandita arbo; malnova cron-rulo povas forviŝi ĉiujn
ankrojn. Ne kopiu la publikan konfiguron el la git-historio kiel anstataŭaĵon de
freŝa generado. Komparu la ID-ojn kaj kalkulu la UI-nombron kontraŭ ĉiu
`_plena.xml`; malantaŭe aldonitaj malnovaj elsendoj kaj malfreŝa konfiguro en jam
malfermita apo povas kaŭzi drivon ĝis la sekva fidinda rulo kaj nova sesio de la apo.

**wasmJs-parsado de plenaj arkivoj (2026-12-30):** grandaj `_plena.xml`-dosieroj uzas
fluan parsadon super 1 miliono da signoj, `yield()` po elsendo kaj dum korpo-legado,
literalan regex-antaŭfiltrilon kaj `contains(ignoreCase = true)` anstataŭ `lowercase()`
por la tuta dokumento. Tio malaperigis la observitajn frostojn ĉe
`varsoviavento_plena.xml` kaj `peranto_plena.xml`. Restas limo: cedo okazas po ero,
do unuopa tre granda ero aŭ patologa regex povas ankoraŭ bloki la UI-fadenon.
Antaŭ publikigo rulu retan teston sur la fina fasko.

## Flu-kaŝo (fetch_fluoj.py)

```bash
python3 server/data/privata/skriptoj/fetch_fluoj.py   # → privata/fluoj/<slug>.xml
```

Elŝutas la podkastajn fluojn el `elsendojRssUrl` (8 fadenoj, po 40 s).
**Ĉiam refreŝigas ĉiun kaŝon** (ekde 2026-12-01; antaŭe `if not os.path.exists`
kaŭzis ŝtopiĝon — la kaŝoj neniam ĝisdatigiĝis kaj STT vidis nur malnovajn
elsendojn). Skribo estas atoma (`.tmp` + `os.replace`); se la elŝuto fiaskas sed
kaŝo ekzistas, la malnova kaŝo restas uzebla (averto en la tabelo). Eraro raportiĝas
nur se ambaŭ mankas. Rimarko: iuj fluoj (ekz. polaretradio) entenas ankaŭ
blogerojn SEN `<enclosure>` — la parsilo ĝuste forĵetas ilin (nur aŭdeblaj
epizodoj iĝas elsendoj), do la era-nombro en la tabelo povas superi la nombron
videblan en la apo/arkivo.

## STT (provizore Python — modelo de PR #157)

```bash
N_POR_KANALO=10 MAKS_DAURO_MIN=300 WORKERS=4 \
  python3 server/data/privata/skriptoj/stt_chiujn.py   # → privata/transkriptoj/
```

Modelo: `server/data/privata/modelo/` (NVIDIA Esperanto-Conformer INT8 ONNX,
`OpenVoiceOS/nvidia-eo-conformer-transducer-large-onnx`, CC-BY-4.0), ilo:
`server/data/privata/esr/` (BitsAndDopamine/Esperanto-SRT, CC0).
Dosiernom-regulo (sama en Kotlin kaj Python): sanitarigita id (maks 60 signoj) + `_` + md5(id)[:8].

## Rezultoj (LLM-prilaboro)

Pretaj rezultoj iras en `server/data/privata/rezumoj/<slug>/<dosiernomo>.txt`;
la konstruilo preferas ilin antaŭ la ekstrakta fallback. Se mankas ambaŭ, la ero
restas sen priskribo (kaj tio notiĝas en la konzolo kaj `privata/stato.json`).

**Formato de la rezumo-dosiero** (plata teksto):
- nedeviga unua linio `Titolo: …` — anstataŭas la titolon de la elsendo en la publika fluo;
- poste **unua linio = la temo** (resumo de la sekvaj punktoj), poste **unu punkto po linio**;
- la konstruilo aldonas la AI-averton kaj konvertas ĉion al HTML: la tem-linio iĝas
  `<p><strong>…</strong></p>` (titolo-stila), la punktoj `<ul><li>`, la averto `<em>` —
  tiel la rezulto estas legebla en la detala ekrano same kiel la priskriboj de aliaj
  elsendoj. Se mankas `Titolo:` kaj la originala titolo enhavas daton (ripetiĝanta
  titolo, ekz. „Esperanto Programo 18.11.2026“), la titolo estas derivita el la unua
  linio de la rezumo — vidu `analizuRezumon`/`derivuTitolon`/`rezumoAlHtml` en
  `shared/.../data/parser/RezumoHtml.kt` (kun testoj en `RezumoHtmlTest`).

## Publikigi (rsync)

**REGULO (2026-11-20): neniam lanĉu la rsync al la servilo sen eksplicita peto de la uzanto** („kopiu al la servilo“ k.s.). Loka konstruado kaj kontrolo de `server/data/publika/` estas en ordo; la publikigo ĉiam atendas aprobon.

**(REGULO (posedanto, 2026-11-25): `publika/apo/` (la produkta reta apo) ne ŝanĝiĝas sen eksplicita peto.**
Ŝanĝoj al la reta apo inter eldonoj iras al **`publika/apo-beta/`**
(https://javabog.dk/esperanto-radio/apo-beta/) — la defaŭlta Gradle-tasko estas
`:webApp:kopiuAlApoBetaElsutejo` (ĝi kreas la dosierujon mem kaj enmetas la Sentry-version);
la kutima rsync de `publika/` publikigas ankaŭ tiun dosierujon AŬTOMATE (ĝi estas ja parto de `publika/`).
`publika/apo/` tuŝiĝas NUR per `:webApp:kopiuAlApoElsutejo` kiam la posedanto diras
ekz. «publikigu la novan version de la reta apo al apo/». Sur la servilo `apo-beta/`
ekzistas ekde 2026-11-25 (loko-tenila index.html).

```bash
# unu rsync — publika/ estas la tuta radiko de la retejo (index.html, icon.png, kanaloj/, konfiguro, apo-beta/)
# nur post eksplicita peto de la uzanto!
# --exclude='/apo/': la PRODUKTA reta apo neniam kromveturu (REGULO 2026-11-25) —
#   ĝi publikiĝas nur per la aparta apo-komando malsupre;
# --exclude='historio.html'/'uzado.html': la generitaj paĝoj publikiĝas nur per
#   eksplicita rsync (2026-12-14, PR #243) — same kiel en cron_publikigu.sh
rsync -avLz --chmod=D755,F644 --exclude='/apo/' --exclude='historio.html' --exclude='uzado.html' server/data/publika/ javabog.dk:javabog.dk/esperanto-radio/
# ATENTU: --chmod=644 (sen D755) detruas la plenumilon de dosierujoj — tiam Apache redonas 403 por ĉio
# kontrolo:
curl -s https://javabog.dk/esperanto-radio/kanaloj/ | head -3
```

```bash
# Produkta apo/ — NUR kiam la posedanto eksplicite petas
# («publikigu la novan version de la reta apo al apo/»; REGULO 2026-11-25):
rsync -avLz --chmod=D755,F644 server/data/publika/apo/ javabog.dk:javabog.dk/esperanto-radio/apo/
# antaŭe: ./gradlew :webApp:kopiuAlApoElsutejo (aŭ certigu, ke publika/apo/ spegulas la produktan stanon)
```

**Prezentpaĝo**: `server/data/publika/index.html` (+ `icon.png`) estas servata kiel
`https://javabog.dk/esperanto-radio/` (la prezentpaĝo `index.html` estas git-versia reala
dosiero en la laborkopio — vidu malsupre);
ne forgesu `--chmod=D755,F644` (alie Apache redonas 403).

## Regula rulado

Taga publikigo (2026-12-04; ekde 2026-12-25 per `cron_daily_publikigo.sh`: systemd-temporegistrilo
`Persistent=true` aŭ `/etc/cron.daily`, anstataŭas la crontab-linion `0 5 * * *`) =
arkiv-konstruilo + reta apo beta + rsync-publikigo (unu sola flock). La STT/LLM-rezumoj estas parto de la taga tasko pri rezumoj
de la agento (memorilo 09:00), ne plu aparta cron. Unu kanalo fiaskanta ne haltigas la
aliajn (regulo A4); eraroj en `privata/stato.json`.

## Superrigardo de la servilaj taskoj (2026-12-04)

| Tasko | Komando | Kiam | Kostas | Rezulto |
|---|---|---|---|---|
| Arkiv-konstruilo (ĉiuj kanaloj) | `./gradlew :server:arkivKonstruilo` (aŭ `skriptoj/cron_arkivkonstruilo.sh` kun seruro) | ene de la publikiga cron (sube) | kutime < 2 min (paginacio haltas frue); unua plena kolekto ~15 min | `publika/kanaloj/<slug>.xml` (≤100 eroj) + `<slug>_plena.xml` + konfiguro + bildoj; `privata/stato.json` |
| Unu kanalo | `--args="slug"`; el kaŝo sen reto: `--args="--kaŝo slug"` | laŭbezone / testo | sekundoj–minutoj | sama, nur tiu kanalo |
| Flu-kaŝo | `python3 server/data/privata/skriptoj/fetch_fluoj.py` | antaŭ STT (ĝi legas la kaŝon) | ~2 min | `privata/fluoj/<slug>.xml` |
| STT-transskribo | `N_POR_KANALO=10 MAKS_DAURO_MIN=300 WORKERS=4 python3 …/stt_chiujn.py` (aŭ `cron_stt.sh` mane) | parto de la tasko pri rezumoj de la agento (memorilo tage 09:00) — **NE plu en cron** (2026-12-04) | longa (10 epizodoj × 30 kanaloj) | `privata/transkriptoj/` |
| LLM-rezultoj | NE aŭtomata — la agento faras ĝin en sesioj el la transkriptoj | parto de la tasko pri rezumoj, laŭ peto de la posedanto | — | `privata/rezumoj/<slug>/…txt` (poste la konstruilo enmetas ilin en la publikajn fluojn) |
| Publikigo (konstruilo + reta apo beta + rsync) | `skriptoj/cron_publikigu.sh` — taga pakaĵo per `cron_daily_publikigo.sh` (ekde 2026-12-25) | ĉiu tago (maltrafita mateno re-provata post starto) | ~15–20 min (inkluzive webapp-konstruo) | `publika/` tute (NE `apo/`), do ankaŭ `apo-beta/` kaj la freŝaj arkivoj |
| Reta apo (beta) sola | `./gradlew :webApp:kopiuAlApoBetaElsutejo` | ene de cron_publikigu.sh | ~12 min | `publika/apo-beta/` (la produktan `apo/` nur laŭ eksplicita peto) |

Sekureco: samtempaj ruloj — uzu la `cron_*.sh`-skriptojn (seruro); la skriboj mem estas
atomaj (unika `.part`-nomo po rulo + renomo). Se la konstruilo pendas, mortigu la
procezon — la `HttpTimeout`-tempolimoj (60 s) igas tion malverŝajna.

**Prioritato de fonaj taskoj (2026-12-11, decido de la posedanto):** pezaj taskoj
(arkiv-konstruilo, STT, webapp-konstruo, grandaj elŝutoj) ruliĝas per **`nice -n 10`**
(malpli da prioritato ol interagaj laboroj) — la `cron_*.sh`-skriptoj faras tion
mem; por apartaj lanĉoj faru `nice -n 10 ./gradlew …` / `nice -n 10 python3 …`.
Samtempe lanĉu **maks. unu pezan taskon** (la flock-seruroj de la cron-skriptoj
certigas tion por cron; mane kontrolu per `ps`/`pgrep`). Se jam io peza aktivas,
prefere atendu aŭ reduktu `WORKERS`. La STT-laboristoj mem jam malaltigas sian
prioritaton al 19; `renice -n 10 -p $(pgrep -f stt_chiujn)` malaltigas ankaŭ la ĉefan procezon.

**Elektro-gvardio (2026-12-12, decido de la posedanto):** la `cron_*.sh`-skriptoj
mem kontrolas per `baterio_ok()` ĉu la komputilo havas elektron kaj nur tiam rulas:
ŝargilo konektita (`/sys/class/power_supply/AC/online` = 1) **aŭ** baterio
super 50 % (`BAT0/capacity`). Se mankas baterio (ekz. labortablo), ĉiam rulas.
Saltita rulo protokolas la kialon al sia log-dosiero kaj eliras per 0 (ne alarmu).

**Bild-grandiga gvardio (2026-12-14):** la konstruilo povas elŝuti emblemojn je plena grandeco (ĝis 3000×3000) super la ŝrumpitajn; tial la `cron_*.sh` post la konstruilo
ŝrumpas tro grandajn top-nivelajn bildojn per `mogrify -resize '600x600>' -quality 85`
(regulo: maks. 900 px / 800 kb), kaj la konstruilo mem ne re-elŝutas jam sufiĉe
malgrandajn emblemojn (`Emblemoj.troGranda`).

## Kaptilo: Apache kaj .wasm (C56, 2026-11-24)

- Apache 2.4.29 je javabog.dk NE konas la MIME-tipon `application/wasm` (`/etc/mime.types`
  mankas la linion; **sen ĝi la retumilo rifuzas lanĉi la faskon** en `apo/`:
  "Incorrect response MIME type. Expected 'application/wasm'"), kaj
  `AllowOverride None` en la `DocumentRoot` (`/etc/apache2/sites-enabled/10_javabog*.conf`
  → `<Directory /diverse/javabog/html>`) mortigas ĉiun `.htaccess` (provita: `AddType`
  ne efikas). Sudo necesas por la permana sistem-fikso:
  `echo "application/wasm wasm" | sudo tee -a /etc/mime.types && sudo systemctl reload apache2`
  (elektita de la posedanto 2026-11-24). Kontrolu per
  `curl -sI https://javabog.dk/esperanto-radio/apo/<hash>.wasm | grep -i content-type`.
  Rezerva eblo se mime.types ne korekteblas: mod_php 7.2 ruliĝas en tiu dosierujo —
  `<hash>.wasm.php`-ĉirkaŭskribo kun `header('Content-Type: application/wasm')` + ŝarg-intercepto.
- La fasko-konstruo kopias per `:webApp:kopiuAlApoBetaElsutejo` (ne permane) —
  la elirejo estas `build/dist/wasmJs/productionExecutable/` (NE `browserProduction`;
  2026-11-24: erara pado igis la Copy-taskon trankvile krei malplenan publikan dosierujon).

## Pliaj detaloj

- Plano/fazo 2 (Ktor HTTP-API, JSON): `docs/nova/06_servilo_arkivo.md`
- STT-esploro kun rezultoj: PR #157, `docs/nova/08_subtekstado.md`
- Malnova Java-servilo (referenco): `docs/malnova/05_arkiva_servilo.md`
