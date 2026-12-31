# 4. Parsado kaj arkivo (la kerno)

> Ĉi tiu dokumento specifas kiel la nova apo reproduktas la sep parsregulojn de
> la malnova apo. La parsado estas la plej malfacila kaj plej valora parto.
> Por la plena fono legu `../malnova/03_parsado_kaj_fontoj.md`.

## Kerno-principo: dateno-movita, ne malmola

La malnova apo malmole kodas per-kanalajn branĉojn (`if slug == "varsoviavento"`).
La nova apo **ankaŭ** uzas malmolan `when (kanalo.slug)` por la parsbranĉo —
tio estis simpligita el la originala plano kiu havis `parsStrategio`-kampon.
La kampo ne estis aldonita al la `Kanalo`-modelo; la enkursigo restas slug-bazita.

Tamen, iuj aferoj restas dateno-movitaj:
- La **kernpunkto-https-korekto** estas endosita en la ĝenerala parsilo (nur por `kernpunkto`).
- La **salto-listo** de neeltireblaj gastigantoj (youtube/soundcloud/vimeo/...) estas konstanto en la parsilo.
- Kelkaj aferoj restas kodigitaj (saltoj de konataj malplenaj datoj en Peranto,
  `orkestro_sklavidojj`-korekto) ĉar ili estas tro specifaj. Documentu ilin.

## La parsilo (`shared/data/parser/RssParsilo.kt`)

```kotlin
class RssParsilo {
    suspend fun parsuRss(
        fluoTeksto: String,
        kanalo: Kanalo,
        deArkivo: Boolean? = null,  // se difinita: anstataŭas la podkasta_arkivo-detekton
        httpKliento: suspend (String) -> String = { "" },  // por archive.org-metadatumoj (P6.3)
    ): List<Elsendo> {
        val doc = Ksoup.parseXml(fluoTeksto, "")
        val elArkivo = deArkivo ?: (kanalo.podkastaRssUrl?.contains("podkasta_arkivo") == true)
        return if (elArkivo) {
            parsuĜenerala(doc, kanalo, deArkivo = true)   // jam normigita
        } else when (kanalo.slug) {
            "varsoviavento" -> parsuVarsoviaVento(doc, kanalo)
            "peranto" -> parsuPeranto(doc, kanalo, httpKliento)
            "vinilkosmo" -> parsuVinilkosmo(doc, kanalo)
            else -> parsuĜenerala(doc, kanalo, deArkivo = false)
        }
    }
}
```

La enkursigo estas slug-bazita (`when (kanalo.slug)`), ne dateno-movita.
La `httpKliento`-parametro (defaŭlta `{ "" }` = no-op) estas necesa nur por la
Peranto-regulo (archive.org-metadatumoj, P6.3). La ĝenerala parsilo ne bezonas ĝin.

## HTML-fontoj sen RSS (ekz. radiofrei, ekde 2026-11-22)

Kelkaj retejoj (radio-frei.de) liveras RSS nur por la tuta stacio — la serĉa filtrilo
(`ssuchtext`) estas ignorata en RSS-reĝimo. Por tiaj kanaloj la konfiguro havas
`elsendojHtmlUrl` (model-kampo `htmlFontoUrl`); la **arkiv-servilo** tiras la filtritan
HTML-liston per `HtmlFontoParsilo` (list-paĝo: ligiloj `kartikel_id=`, `p.subject`,
`p.datecomments`; artikol-paĝo: unua `…​.mp3`-URL) kaj generas `kanaloj/<slug>.xml`.
La apo mem legas nur la arkivan fluon — same kiel por ĉiu alia kanalo.

## La sep reguloj — kiel reprodukti

### Regulo P6.1 — Ĝenerala (`parsuĜenerala`)

Pura RSS/Atom-parsado. Po `<item>`/`<entry>`:
1. `id = entry.uri` aŭ `<kanalo.slug>:<dato>`.
2. Legu iTunes-modulon: `summary`, `duration`, `image`.
3. `priskribo` = `<description>` aŭ iTunes-`summary`; se `<content:encoded>` ĉeestas, uzu ĝin.
4. `fluo` = `<enclosure type="audio/*" url>`. Se neniu: parsu priskribo-HTML, prenu `<audio><source src>`. Se ankoraŭ neniu → **forĵetu**.
   Relativaj URL-oj (`/wp-content/...`, `//gastiganto/...`) unue solviĝas kontraŭ la
   originon de `kanalo.podkastaRssUrl` (`solvuRelativan`) — poste validas nur
   `http://`/`https://` (`saniguRetUrlon`, PR #89). Ekz. malnovaj afiŝoj de
   pola-retradio.org uzas relativajn `enclosure`-URL-ojn (2026-12-01). Ankaŭ
   `link` (retpaĝo) kaj iTunes-bildo ricevas la saman traktadon.
5. `daŭro` el iTunes; `bildoUrl` el iTunes-bildo. Se mankas: la unua taŭga
   `<img>` el la priskribo-HTML (preterpasante emoji/smileyojn kaj bildetojn
   < 100 px; `elektuBildeton`). La HTML mem restas netuŝita — la detala
   ekrano deduobligas per montrado de la kanal-emblemo (`supraBildoUrl` en
   `ui/ElsendoEkrano.kt`).
6. Se `fluo` komenciĝas per `http://` → `https://` (**nur por `kernpunkto`** — historia korekto,
   ĉar la malnova Rome-biblioteko reskribis https→http; aliaj kanaloj ricevas la URL-on el la fluo
   sen ŝanĝo; klaraj (http-) ligiloj estas blokitaj per `network_security_config.xml`
   (base-config cleartextTrafficPermitted="false", neniuj esceptoj).
7. Se `kanalo.ignoruTitolon` → derivu titolon el priskribo (regulo P6.5).

### Regulo P6.2 — Varsovia Vento (`parsuVarsoviaVento`)

1. Purigu enhavo-HTML per `kanal.puriguModeloj` (regulo P6.6).
2. Por **ĉiu** `<audio>`-elemento: prenu `<source src>`, faru po unu elsendo.
3. `titolo = entry.titolo + " " + partnum + "a parto"`, `id = <slug>:<dato>:<partnum>`.
4. `bildoUrl` = la unua bildo supre de la enhavo (la fluo ne havas `<itunes:image>`-ajn
   erojn) — por ĉiuj partoj de la sama ero (`elektuBildeton`). La bildo restas en
   la priskribo-HTML; la detala ekrano deduobligas (`supraBildoUrl`).

### Regulo P6.3 — Peranto (`parsuPeranto`)

1. Saltu konatajn malplenajn datojn (konstanta aro: `2019-11-08`, `2019-09-29`).
2. Eltiru `bildUrl` el unua taŭga `<img>` (`elektuBildeton`); forigu `<img>`,
   `<iframe>`, `<div class="separator">` el la plata priskribo-teksto
   (la HTML de `priskriboHtml` restas kun la bildo).
3. Unua `<iframe src>`:
   - `drive.google.com/file/d/<ID>/...` → `https://drive.google.com/u/1/uc?id=<ID>&export=download`
   - `archive.org/embed/<nomo>` → unue divenu `archive.org/download/<nomo>/<nomo>.mp3`, poste korektu per la metadatum-API `archive.org/metadata/<nomo>` (kun la kaŝo `ArchiveOrgDosiernomoKaŝo`); apliku la konatan korekton `orkestro_sklavidojj` → `orkestro_sklavidoj`.
   - Gastiganto en la komuna salto-listo (`SALTAJ_GASTIGANTOJ`) → saltu.
   - Neniu iframe → saltu.
4. `id = peranto:<dato>` (aŭ `entry.uri` se ĉeestas).

### Regulo P6.4 — Vinilkosmo (`parsuVinilkosmo`)

Pura Atom-parsado. `<link rel="enclosure" type="audio/mpeg">` → stream;
`<link type="image/jpeg">` → bildo (aŭ la unua `<img>` de la enhavo,
`elektuBildeton`); `<link type="text/html">` → ligo;
`<published>` → dato (teksto antaŭ `T`); `id = vk:<publikigita-sen-tempzono>`.
Purigu priskribon per `kanal.puriguModeloj` (forigu `<p class="who">…</p>`).

### Regulo P6.5 — Titol-derivado

Por `kanal.ignoruTitolon == true`: deriva titolo el priskribo — stripi HTML-etikedojn,
malkodi entitojn, anstataŭigi linisaltigojn per spacoj, fortondi, **tranĉi al 200 signoj**.

### Regulo P6.6 — HTML-purigado

Purig-modeloj estas en `kanal.puriguModeloj` (regex-listo). Aplikataj al
`priskribo` antaŭ montro/stokado. La malnovaj malmolaj modeloj (por Varsovia Vento,
Vinilkosmo) iĝas agordaj datumoj.

### Regulo P6.7 — Paĝigo

Sekvu `<atom:link rel="next" href=...>` ĝis ne plu paĝoj. Konservu la sekva-paĝan
URL (`rss_nextLink`). Uzata de la arkiva servilo por marŝi malantaŭen.
Kelkaj fluoj (WordPress-kategorioj, ekz. `pola-retradio.org/category/elsendoj/feed/`)
havas multajn paĝojn sed NENIAN `rel="next"` — ili akceptas `?paged=N`. Por tiaj
kanaloj la konfiguro portas la nestitan objekton `"arkivo"` kun `paginacio`
(ŝablono kun `%d`) kaj laŭvole `maksPaĝoj` (ekde 2026-12-26 — ilin uzas nur la
arkiv-konstruilo, ne la apo); la arkiva konstruilo tiam sekvas `paginacio`
anstataŭ `rel="next"` kaj ĉesas post 3
sinsekvaj tute arkivitaj paĝoj aŭ 2 sinsekvaj paĝoj sen ajna kruda `<item>` (2026-12-04;
se la arkivo venis el alia fluo, forigu `kanaloj/<slug>*.xml` por devigi plenan re-kolekton;
vidu ankaŭ la skill `servilo-arkivo`).

## radio.txt-parsilo

> **Ne implementita kiel aparta klaso.** La `RadioTxtParsilo` priskribita en la
> originala plano ne ekzistas en la kodo. La radio.txt-datumoj estas difinitaj en
> la kanalkonfiguro (`esperantoradio_konfiguro.json`), ne parsataj dise.
>
> Ekzistas tamen `RadioTxtKomparilo` (en `desktopApp/`) kiu komparas la kanalkonfiguron
> kun la reala `esperanto-radio.com/radio.txt` por identigi mankantajn kanalojn
> kaj elsendojn. Rulu per `./gradlew :desktopApp:radioTxtKomparilo`.

La radio.txt-formato (por referenco):
```kotlin
// Eroj apartigitaj per malplena linio. Unua ero = kapo (ignorita).
// Ĉiu sekva ero = 4 linioj: kanalnomo / dato / mp3-url / priskribo.
// nomo→slug: forigu spacojn, minuskligu, ĉ→cx. Speciala: movadavidpunkto→movada-vidpunkto.
// "Esperanta Retradio" kongruas kun slug "peranto".
// Nekonata nomo → kreu novan kanalon dinamike (datumFonto="radio.txt").
// Antaŭeco: se kanal jam havas datumFonto="rss", ignoru radio.txt-elsendojn por ĝi.
```

## ID-konvencioj (devas esti precize reproduktitaj)

| Fonto | id-formato |
|---|---|
| Ĝenerala | `<guid>` senŝanĝa se ĝi jam komencas per `<kanalSlug>:`, alie `<kanalSlug>:<guid>`; sen guid: `<kanalSlug>:<yyyy-MM-dd>` |
| deArkivo (`podkasta_arkivo`) | `<guid>` ĉiam senŝanĝa — la servilo skribas la jam finan id-on kiel guid; re-prefiksigo kreskus la id-on ĉiun rondiron |
| radio.txt | `<kanalSlug>:<yyyy-MM-dd>` |
| Varsovia Vento | `<kanalSlug>:<yyyy-MM-dd>:<partnum>` |
| Vinilkosmo | `vk:<publikigita-sen-tempzono>` |
| Rekta (Muzaiko) | `<kanalSlug>_rekta` kun `dato=REKTA` |

La kodo vicigita kun tio estas `RssParsilo.konstruuId`. La id ŝlosas uzantdatumojn
(elŝutoj, ludpozicioj, plejŝatataj) kaj devas esti **stabila**: dufoja parsado de
la sama fluo (inkluzive servila rondiro) redonas la saman id-on.

## Dat-normigo

- RFC-822 (`Thu, 01 Aug 2013 12:01:01 +02:00`): uzu fortikan dat-parsilon (ekz.
  `kotlinx-datetime` traktas `+02:00`). La malnova kodo normigas `:00$`→`00`
  pro malforta parsilo — ne necesa se la nova parsilo estas fortika.
- Atom ISO-8601 (`2018-03-21T17:00:56+00:00`): dato = teksto antaŭ `T`.
- Kanona elirejo: `yyyy-MM-dd`.
- La monata mallongigo estas usklec-sensiva (`normigiDaton` akceptas kaj `Nov` kaj
  `NOV`) — kelkaj fluoj (ankaŭ pli malnovaj arkivaj fluoj de nia servilo) skribas
  la monaton per grandaj literoj.

## Arkivo-unue: la apo legas niajn riĉigitajn fluojn unue (2026-11)

La servilo publikigas riĉigitajn RSS-fluojn ĉe
`https://javabog.dk/esperanto-radio/kanaloj/<slug>.xml` (AI-rezultoj en la priskribo,
normigitaj kampoj). La apo agordas tion per `arkivoBazoUrl` en
`esperantoradio_konfiguro.json`:

- `ElsendoDeponejoImpl.ŝargiElsendojn` elŝutas nun **ambaŭ** fontojn paralele:
  `<arkivoBazoUrl><slug>.xml` kaj la originalan `elsendojRssUrl`, kaj kunfandas la
  rezultojn per `kunfanduElsendojn` (laŭ ID: la arkivo venkas ĉe konflikto — riĉa
  priskribo/titolo; la originalo aldonas la novajn elsendojn, kiuj ankoraŭ ne estas en
  la arkivo, do ili aperas tuj). Se ambaŭ fiaskas, liveras la kaŝon — unue enmemora,
  poste diska (regulo A4).
- `parsuRss(…, deArkivo = true)` por arkivaj fluoj: la `guid` jam estas la fina ID
  (`<slug>:…`), do `konstruuId` redonas ĝin senŝanĝa — la ID-oj restas stabilaj
  inter la arkiva kaj la originala fonto (elsendoj jam luditaj/ŝatataj ne duobliĝas).
- Diska kaŝo: `leguKaŝitajnElsendojn` rekonas arkivan kaŝon per la guid-prefikso
  `<guid>(<![CDATA[)?<slug>:`.
- La servilo skribas `pubDate` laŭ RFC-822 (`Wed, 18 Nov 2026 …`).
- La publika arkiva fluo `kanaloj/<slug>.xml` limiĝas al la konstanto
  `MAKS_ELSENDOJ_EN_ARKIVO = 100` plej novaj elsendoj (ĉiuj kanaloj, 2026-12-03); se la
  kolektita listo estas pli longa, la plena listo skribiĝas al `kanaloj/<slug>_plena.xml`.
  Kiam la listo estas parta, la kanalo de `<slug>.xml` portas XML-komenton kaj
  `atom:link rel="alternate" title="Plena arkivo"` al la plena arkivo (2026-12-04).
  La apo (ekde 2026-12-26) legas tiun markilon (`elĉerpuPlenanArkivanUrl`): la
  kanal-superrigardo montras «N+ elsendoj» anstataŭ la precizan nombron, kaj la kanala
  ekrano montras je la fundo la butonon «Ŝarĝu ĉiujn elsendojn», kiu elŝutas
  `_plena.xml` (propra limo 64 MB kaj tempolimo 120 s — `peranto_plena.xml` ≈ 19 MB,
  2026-12-26) kaj kunfandas ĝin (la plena venkas). Post sukceso la kanalo estas
  «plena aktiva» por la resta sesio: la sekvaj refreŝigoj elŝutas `_plena.xml`
  anstataŭ `<slug>.xml`. La aktivigo estas nur en-memora — post apstarto la diska
  kaŝo ankoraŭ montras la plenan liston, sed refreŝigo denove uzas `<slug>.xml`.
  La URL de la markilo ankaŭ estas konservata en la JSON-kaŝo (`KaŝitaKanaloJson`,
  kongrua ankaŭ kun la malnova nura-ara formato), por ke «N+» kaj la butono
  funkciu ankaŭ ĉe starto el kaŝo sen reta peto.
  **Plena arkiva ankro (2026-12-26; nestita formo 2026-12-27):** la konstruilo enmetas en la publikigatan konfiguron,
  po limigita kanalo, objekton `plenaArkivaAnkro` kun `antaŭDato` (D = ruldato − 3
  monatoj) kaj `elsendoNombro` (N = elsendoj de la plena listo kun dato strikte < D) —
  vidu `server/ArkivKontoj.kt`. Ĝi staras tuj antaŭ `arkivo`, se tiu objekto
  ekzistas, alie tuj post `elsendojRssUrl` resp. `elsendojHtmlUrl`. La apo kalkulas
  el tio la REALAN totalon: N + (ŝargitaj elsendoj kun dato ≥ D)
  (`kalkuluArkivanTotalon` en `KanalaroEkrano.kt`), kaj montras ĝin anstataŭ
  «N+ elsendoj». Valida nur se la fluo de 100 plej novaj atingas reen ĝis D
  (alie denove «N+»). Ĉar D ĉiu-rule avančas kaj N rekalkuliĝas, la ankro
  aŭtomate restas freŝa. La apo legas ankaŭ la malnovajn platajn kampojn dum
  transiro; la konstruilo migras ilin kaj ripeta rulo ne duobligas la objekton.
- Tempolimoj: la arkivo ricevas 10 s (`ARKIVA_PETO_TEMPOLIMITO_MS`), la originalo kiel
  aldona fonto 15 s (sola originalo: la defaŭlta 30 s de la kliento); grandec-limoj:
  arkivo 8 MB, originalo 1 MB — la arkivo neniam rajtas bloki horloĝon/alarman ŝargon
  (profundaj arkivaj fluoj, ekz. peranto.xml ≈ 4,5 MB). Ĉar la fontoj estas elŝutataj
  paralele, la mur-tempo estas la maksimumo, ne la sumo.
- La AI-rezultoj en la arkivaj fluoj estas HTML (konvertitaj el la plataj rezumo-dosieroj
  per `analizuRezumon`/`rezumoAlHtml` en `RezumoHtml.kt`): la unua linio (la temo) iĝas
  `<p><strong>…</strong></p>`, la sekvaj punktoj `<ul><li>`, la averto `<em>` — legebla
  en la detala ekrano same kiel la priskriboj de aliaj elsendoj. Se la
  originala titolo enhavas daton (ripetiĝanta titolo kiel „Esperanto Programo
  18.11.2026“), la servilo aldonas pli informan titolon derivitan el la rezumo
  (aŭ el `Titolo:`-unua linio de la rezumo-dosiero).

## Golden-testoj (la plej grava kvalito-averto)

La fiksaĵoj estas **versiigitaj en la deponejo** en
`shared/src/commonTest/resources/feeds/` (kernpunkto, peranto, varsoviavento,
vinilkosmo, lamalfamuloj) — la testoj devas ruli sen `RssArkivServer-filcache/`.
Kiam vi aldonas novan fiksaĵon (el la loka `RssArkivServer-filcache/` aŭ rekte
el la fonto), metu kopion en `feeds/` kune kun la testoj. Skribu testojn kiuj,
por ĉiu fiksaĵo, asertas:

| Testo | Atendo |
|---|---|
| Parsi `kern.punkto.info/feed_mp3_` | ≥10 elsendoj; `KP204 Pigmentoj` kun stream finanta `.mp3` kaj komencanta `https://`; daŭro > 0 |
| Parsi `www.podkasto.net/feed_` (Varsovia Vento) | 1 ero → 3 elsendoj kun id-sufiksoj `:1/:2/:3`, fluoj `…VVE185P1/P2/P3.mp3`, titoloj finantaj "1a/2a/3a parto" |
| Metadatumoj de `archive.org/metadata/natria_bikarbonato1` | stream = `https://archive.org/download/natria_bikarbonato1/natria_bikarbonato1.mp3` |
| Rekonstrui Google Drive | iframe `…/file/d/<ID>/…` → `https://drive.google.com/u/1/uc?id=<ID>&export=download` |
| Parsi `api.ipernity.com/...vinilkosmo...` | 5 elsendoj; unua: id `vk:2018-03-21T17:00:56`, stream `https://cdn.ipernity.com/200/59/46/46405946.42a4e885.mp3` |
| Parsi `anchor.fm/s_1e1d5f38_podcast_rss` (La Malfamuloj) | ≥114 elsendoj; ero kun `pubDate Thu, 26 Dec 2024…`, daŭro `00:51:17`, enclosure enhavanta `392138630…mp3` |
| Salt-reguloj | Eroj kies sola son-gastiganto estas youtube/soundcloud/vimeo/audioboom/yourlisten/ipernity(en Peranto)/vocaroo → neniu elsendo |
| Titol-derivado | Por `ignoruTitolon`-kanal: titolo = priskribo sen HTML, ≤ 200 signoj |
| radio.txt | "Pola Retradio" → kanal `polaretradio`, id `polaretradio:<dato>`; nekonata nomo → nova kanal |
| Dat-normigo | `pubDate "… +02:00"` → `yyyy-MM-dd` ĝuste |
| Parsi `radiovatikana-arkivo.xml` (fluo de nia servilo, `deArkivo=true`) | 3 elsendoj; id komenciĝas per `radiovatikana:`; daŭro `00:07:59` → 479; titolo estas la derivita temo (ne la dat-titolo); priskribo estas HTML (`<p>`, `<em>`-averto) |

La datentavolo devas ruli en **pura `commonTest`** — neniom Android, neniom reto.

La fiksaĵo `radiovatikana-arkivo.xml` estas elprenita el la VERA publika fluo
(`server/data/publika/kanaloj/radiovatikana.xml`, unuaj 3 eroj) — post ĉiu ŝanĝo de la
fluo-formato (ekz. HTML-rezultoj, novaj titoloj) regeneru ĝin el la aktuala publika dosiero.

## Parser-kontrakto

Nova parsilo estas "ĝusta" kiam por ĉiu fiksaĵo ĝi produktas:
1. saman nombron da elsendoj (± konataj saltoj),
2. samajn id-ojn,
3. validan rektan MP3-stream por ĉiu elsendo (forĵetas tiujn sen),
4. ĝustan daton (`yyyy-MM-dd`),
5. purigitan priskribon,
6. ĝustan titolon (inkluzive derivadon kaj "Na parto"),
7. la ĝustajn saltojn por nesubtenataj gastigantoj.

## Kion NE fari

- Ne malmole kodu `if slug == "kernpunkto"` en nova kodo ekster la parsilo —
  la https-korekto estas jam endosita en la ĝenerala parsilo.
- Ne dependu de reto en testoj.
- Ne lasu unu kanal-eraro haltigi la parsadon de aliaj.
- Ne forĵetu la konatajn saltojn (malplenaj datoj, neeltireblaj gastigantoj) — ili estas intencitaj.
