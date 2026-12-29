---
name: kanalkonfiguro
description: Ŝargu ĉi tiun skill-on kiam vi redaktas la kanal-konfiguron (esperantoradio_konfiguro.json / JSONC), aldonas aŭ forigas kanalon, ŝanĝas puriguModeloj-regexojn, aŭ prilaboras RSS-parsadon kaj podkastajn fluojn. Ankaŭ por radioTxtKomparilo kaj serĉado de novaj fluoj.
---

# Kanalkonfiguro (JSONC) kaj parsado

> Antaŭ ĉio legu `docs/nova/04_parsado_kaj_arkivo.md` kaj
> `docs/malnova/03_parsado_kaj_fontoj.md` — la sep parsreguloj kaj la skip-listo
> devas esti konservitaj. La konfiguro estas daten-movita (regulo A5):
> per-kanalaj apartaĵoj en agordo, ne en logiko.

## La kopio (unu) kaj la du aroj

- La konfiguro ekzistas **nur unufoje**: `shared/src/commonMain/resources/esperantoradio_konfiguro.json`.
  Ĝi estas la fonto por ĉiuj kvar platformoj: desktop kaj testoj legas ĝin de la
  classpath, Android ricevas ĝin kiel asset (per `assets.srcDir` en
  `androidApp/build.gradle.kts` — ekde 2026-10-29 neniu duobla kopio en
  `androidMain/assets`), kaj sur wasmJs/iOS ĝi estas enigita kiel Kotlin-ĉeno
  dum la konstruo (`generuEnigitanKanalkonfiguron` en `shared/build.gradle.kts`).
- Atentu: ĉio en `shared/src/commonMain/resources/` aŭtomate iĝas ankaŭ Android-asset —
  metu tien nur la agordon.
- **Defora kopio (ekde 2026-11-22):** la arkiv-servilo publikigas purigitan strikta
  JSON-kopion ĉe `https://javabog.dk/esperanto-radio/esperantoradio_konfiguro.json`.
  La apo elŝutas ĝin unufoje po starto (`KanaloDeponejoImpl.refreŝiguDefore`),
  persistigas la krudan tekston kiel dosieron en la diska kaŝmemoro
  (`defora_kanalkonfiguro.json`, vidu `KanalkonfiguroDefora.kt` — NE en Settings:
  la java.util.prefs-realigo sur Desktop rifuzas valorojn super ~6 KB) kaj uzas
  la konservitan version antaŭ la paktitan (`leguAgordonKunRezervo`) — kiel
  «grunddata» en la malnova apo. Ŝanĝo de la konfiguro do efikas al uzantoj SEN
  ĝisdatigo de la apo (kanallisto, apaj novaĵoj, fluo-URL-oj). La servila ĝisdatigo
  bezonas `rsync` (vidu `servilo-arkivo`) — nur post eksplicita peto.
- La JSONC havas **du arojn**: `kanaloj` (aktivaj) kaj `FORPRENITAJ_KANALOJ`
  (referencataj, de la kodo NE legataj). Novaj kanaloj devas iri en `kanaloj`;
  la dosiero FINIĜAS per la forprenitaj — "aldonu ĉe la fino" surteriĝas en la
  malĝusta aro (2026-10-08: la 7 novaj podkastoj unue erare tie).

## La `android`-sekcio (ŝlosiloj ekster `kanaloj`)

La sekcio `android` supre de la dosiero portas apo-skalan agordon; la
ŝlosil-nomoj estas camelCase (`prizorgantaRetpoŝto`, `aktualaVersio`) —
`apaj_novaĵoj` kaj `apaj_novaĵoj_pasintaj` estas la snake_case-esceptoj:

- `apaj_novaĵoj` (+ `apaj_novaĵoj_pasintaj`, faldeblaj) — novaĵo-mesaĝo de la
  apo; dialogo unufoje po nova haketaĵo (`ApajNovaĵojDeponejo`). Kun la
  eldon-fluo ĝi ĝisdatiĝas en la `eldonado`-skill-o.
- `aktualaVersio` (C61a, PR #204) — versio-ĉeno „X.Y.Z“: se pli nova ol la
  instalita apo (nur Android — `Platformo` en PlatformLigilo), la ĉefekrano
  montras ĝisdatigo-karton → la novaĵ-dialogo kun butono „Ĝisdatigu al
  versio X“ → Google Play (`PLAY_STORE_LIGILO`). La apo komparas nur la
  numeran kernon („3.2.0-beta.1“ = „3.2.0“); fuŝita valoro ne kaŭzas averton.
  Ĝisdatigu ĝin nur kiam la versio efektive haveblas en Play (vidu
  `eldonado`, paŝo 5).

## JSONC-sintakso-minacoj

- `//`-komentoj kaj plurliniaj ĉenoj kun `\` ĉe lini-fino — traktataj de
  `KanalAgordoLeganto.striptiguKomentojn`. **Longajn HTML-ĉenojn (precipe
  `apaj_novaĵoj`) skribu plurlinie** — po unu linio unu `<br>`-ero, ĉiu linio
  krom la lasta finiĝas per `\`:
  ```json
  "apaj_novaĵoj": "\
      <b>Versio 3.3.0</b> eldoniĝis …<br>\
      📻 Unua novaĵo<br>\
      🤖 Dua novaĵo",
  ```
  (`\` + linisalto + krommarĝeno de la sekva linio estas forigitaj — la valoro
  restas pura, do la purigita publikigita konfiguro estas strikte valida JSON;
  testite per `KanalAgordoLegantoTest.legasPlurlinianApajnNovaĵojnPerLinidaŭrigo`
  kaj `KanalAgordoFumTesto`). **Atentu**: la Python-skriptoj en
  `server/data/privata/skriptoj/` (fetch_fluoj.py k.a.) ne komprenas la
  lin-daŭrigon — ili tamen nur legas `kanaloj`, kaj `json.loads(strict=False)`
  akceptas la dosieron tia, kia ĝi estas.
- **Regex-`"`-signoj devas esti refutitaj** (`\"`): regex kiel
  `<p class="who">.+?</p>` rekte en `puriguModeloj` rompas la tutan konfiguron
  (`JsonDecodingException`). Uzu `<p class=\"who\">(?:(?!</p>).)*?</p>`.
- **Forigo de ŝlosilo per skripto lasas vostan komon**, se ĝi estis la lasta ero —
  `KanalAgordoFumTesto` kaptas per `JsonDecodingException: Trailing comma`.

## Purigaj regex-modeloj

`<p>.+?FRazo.+?</p>` + DOTALL estas **danĝeraj**: la `.+?` komenciĝas ĉe la unua
`<p>` en la tuta teksto kaj manĝas ĉiun alineon ĝis la celita frazo (forviŝis la
enkondukon de Varsovia Vento). Uzu la temperitan formon `(?:(?!</p>).)` anstataŭ
`.+?` por ke la modelo ne povu transiri alineon.

## Kontrolu post ĉiu programa redakto

```bash
./gradlew :shared:desktopTest        # inkl. KanalAgordoFumTesto kaj KanalAgordoLegantoTest
./gradlew :desktopApp:radioTxtKomparilo   # komparas kontraŭ esperanto-radio.com/radio.txt
```

## Serĉi novajn podkastajn fluojn

- **iTunes Search-API** eldonas la kanonikan RSS-URL-on:
  `https://itunes.apple.com/lookup?id=<appleId>` → JSON kun `feedUrl`,
  `artworkUrl600`, `releaseDate`, `trackCount`;
  `https://itunes.apple.com/search?term=Esperanto&entity=podcast&limit=25`
  listigas ĉiujn ĉe Apple indeksitajn Esperanto-podkastojn (tiel kolektiĝis la
  fluoj de la 7 novaj kanaloj, 2026-10-08).
- **anchor.fm-fluoj povas redoni `403 geofence:blocked`** (2026-12-25, konfirmite en la
  app-protokoloj): Spotify geoblokadas po lando — uzantoj en certaj landoj (ekz. afrikaj
  horzonoj) ricevas 403 por fremdulo, bitmono, lamalfamuloj, babibejo, rakontatempo,
  esperantostories k.a., dum el Danio la samaj fluoj redonas 200. Tio NE estas paneo
  nek solvebla flanke de ni; la arkivo (javabog.dk) mitigas ĝin — sed nur tiom, kiom
  la arkivo estas freŝa (vidu la diagnozan noton en `servilo-arkivo`).

## Specialaj parsaj kazoj (el la sep reguloj)

- **Varsovia Vento**: la `<audio>`-elementoj estas ene de CDATA en
  `<content:encoded>` — uzu `getElementsByTag("content:encoded").firstOrNull()?.text()`
  (ne `html()`), poste `Ksoup.parse(htmlEnhavo)` por trovi `<audio>`.
- **Kanaloj sen RSS-filtrilo (2026-11-22, radiofrei):** kelkaj retejoj (ekz.
  radio-frei.de) liveras RSS nur por la tuta stacio kaj ignoras la serĉan
  filtrilon en RSS-reĝimo — la filtrita listo estas akirebla nur kiel HTML.
  Por tiaj kanaloj la konfiguro havas `elsendojHtmlUrl` (model-kampo
  `htmlFontoUrl`; `havasPodkastojn` = vera ankaŭ tiam) KAJ MALPLENAN
  RSS-URL-on: la arkiv-konstruilo elektas la HTML-kolektilon nur kiam
  `podkastaRssUrl.isNullOrBlank()` (`ArkivKonstruilo.kt:65`) — ĉe plena
  RSS-URL ĝi restas ĉe la RSS-kolektilo kaj NE kolektas la HTML-liston.
  LA APOn mem ne tuŝas ĝin — la arkiv-servilo tiras la list-paĝojn
  (`HtmlFontoParsilo` en shared, testita per fiksaĵoj), po artikolo la
  mp3-URL-on, kaj generas `kanaloj/<slug>.xml`, kiun la apo legas kiel
  kutiman arkivan fluon.
  **Limo**: `HtmlFontoParsilo` estas verkita por la strukturo de radio-frei.de —
  ĝi legas nur artikolajn ligilojn kun `kartikel_id=<n>`; alispecaj ligiloj
  (ekz. `/episode/123`) estas ignorataj, kaj sen kongruaj ligiloj la listo
  revenas malplena (la konstruilo tiam povas generi malplenan
  `kanaloj/<slug>.xml`). Por alia retejo unue adaptu la parsilon (kun testo
  per fiksaĵo, A3), antaŭ ol agordi `elsendojHtmlUrl`.
- **Paĝigitaj fluoj sen `rel="next"` (2026-12-01, polaretradio):** WordPress-kategorioj
  (ekz. `pola-retradio.org/category/elsendoj/feed/`) paĝigeblas per `?paged=N`, sed la
  fluo mem ne enhavas `rel="next"`. Por tiaj kanaloj la konfiguro havas la nestitan
  objekton `"arkivo"` kun `paginacio` (kun `%d` = paĝnumero) kaj laŭvole `maksPaĝoj`
  (anstataŭ la tutmonda `MAKS_PAĜOJ` de la arkiv-konstruilo) — ekde 2026-12-26 tiuj
  kampoj staras EN „arkivo“, ĉar ilin uzas NUR la arkiv-konstruilo (la apo ignoras
  la objekton; vidu `ArkivoDto` en `KanalAgordoLeganto.kt`). Atentu: la ĝenerala `/feed/` de
  WordPress montras nur ~10 afiŝojn, ofte nur kelkajn kun `<enclosure>` — por la plena
  arkivo uzu la kategorio-fluon. Vidu ankaŭ la sekcion „Paĝigo de fluoj“ en la
  skill `servilo-arkivo`.
- **„plenaArkivaAnkro“ (2026-12-26; nestita formo 2026-12-27) — NE redaktu mane:**
  ĝin kalkulas kaj enmetas la arkiv-konstruilo en la PUBLIKIGATAN konfiguron ĉe
  ĉiu rulo, por limigitaj kanaloj (pli ol 100 elsendoj). La objekto havas
  `antaŭDato` (D) kaj `elsendoNombro` (N = elsendoj strikte antaŭ D), el kiuj la
  apo kalkulas la realan totalon (vidu `ArkivKontoj.kt` en `server/` kaj
  `kalkuluArkivanTotalon` en `KanalaroEkrano.kt`). Ĝi staras tuj antaŭ `arkivo`,
  se tiu ekzistas, alie tuj post `elsendojRssUrl` resp. `elsendojHtmlUrl`.
  La apo legas ankaŭ la malnovajn platajn kampojn `arkivoAntaŭDato` /
  `arkivoAntaŭNombro` dum transiro. En la paktita fonto
  (`shared/src/commonMain/resources/`) la objekto ne staras — manko tie estas normala.
- **`"stt": false` (2026-12-27, satamikaro):** kanaloj, kies elsendoj ne taŭgas por
  la STT/AI-rezuma pipelineo (ekz. 2-horaj elsendoj sen `itunes:duration`, kies
  dosieroj pezas ĝis 178 MB), markiĝas per `"stt": false` en la kanal-eniro.
  `stt_chiujn.py` preterlasas tiajn kanalojn en `laborlisto()`; la Kotlin-leganto
  (`KanalAgordoLeganto`) ignoras la nekonatan ŝlosilon (`ignoreUnknownKeys`), do
  la apo ne bezonas ŝanĝon. Sen tio ĉiu STT-rulo elŝutus ĝis 10 × 170 MB.
- **Nova kanalo ĈIAM en `kanaloj`, neniam «ĉe la fino de la dosiero»** — la dosiero
  finiĝas per `FORPRENITAJ_KANALOJ`, kaj aldono tie lasas la kanalon nevidebla en la
  apo (2026-10-08; ripetiĝis 2026-12-27 kun `blindulojrakontas` el PR #263, riparita
  en PR #272). Post ĉiu aldono kontrolu per `grep -n '"kanaloj"\|FORPRENITAJ'`,
  ke la nova `kodo` staras ANTAŬ la linio de `FORPRENITAJ_KANALOJ`.
- Aliajn regulojn (P6.1–P6.7, Peranto/archive.org) vidu en `docs/nova/04`.
