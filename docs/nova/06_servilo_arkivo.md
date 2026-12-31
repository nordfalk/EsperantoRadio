# 6. La podkasta arkiv-servilo

> **Fazo 1 (statikaj elŝuteblaj dosieroj) estas implementita kaj aktiva:** la modulo
> `server/` (aktiva en `settings.gradle.kts`) konstruas la riĉigitajn fluojn per
> `./gradlew :server:arkivKonstruilo` kaj publikigas ilin per rsync al
> `https://javabog.dk/esperanto-radio/kanaloj/`. Ankoraŭ mankas nur la HTTP-API
> (fazo 2, planita sube).
>
> La malnova `RssArkivServer` (Java-jar en `malnova/parse/`) estas historia
> (regulo A1) kaj priskribita en `docs/malnova/05_arkiva_servilo.md`.

## Kial servilo

La fontoj estas rompiĝemaj. La apo povas funkcii sen la servilo (rekte el la
font-fluoj), sed la servilo estas la **sekureca valvo**: ĝi normigas la
rompiĝemajn fontojn servilflanke kaj liveras purajn, stabilajn RSS-fluojn kiujn
la apo povas trakti per la simpla "ĝenerala" parsado.

## Du roloj

1. **Arkivo-konstruilo** (batch) — ruliĝas tage per `cron_daily_publikigo.sh`,
   marŝas tra la fontoj, sekvas `rel="next"` paĝigon malantaŭen, kreas/kunfandas
   la kompletan historion. (Aktiva — vidu sube.)
2. **HTTP-servilo** (daemon) — *planita*: servus la arkivajn fluojn kaj JSON-API
   per HTTP; hodiaŭ Apache servas la statikajn dosierojn rekte el `publika/`.

## Modulo (`server/`)

```
server/
├── src/serverMain/kotlin/dk/nordfalk/esperanto/server/
│   ├── ArkivKonstruilo.kt   # batch-konstruado (main de :server:arkivKonstruilo)
│   ├── ArkivKontoj.kt      # kontrolas/riĉigas la publikigitan konfiguraĵon (plenaArkivaAnkro)
│   ├── FluSkribilo.kt       # skribas RSS 2.0 + iTunes
│   ├── Emblemoj.kt         # elŝutas/malgrandigas la kanal-emblemojn
│   ├── RezumMotoro.kt      # enmetas AI-rezumojn en la fluojn
│   └── Stato.kt            # stato.json (kiu kanalo sukcesis, eraroj)
├── build.gradle.kts
└── data/                   # publika/ (elŝutebla) + privata/ (kanona, ligita) — vidu .gitignore
```

## Teknologio

- **Ktor Server** (pura Kotlin, KMP/JVM) — HTTP-servado, malpeza.
- **Kotlinx Serialization** — JSON-API-respondoj.
- Reuzu la komunajn parsregulojn el `shared/data/parser` (la **sama** parsilo
  kiel la apo — tio estas la avantaĝo de KMP).
- Stokado: unue JSON-dosieroj (simile al `RssArkivServer.ser`), poste SQLite
  se la datumo kreskas.

## Arkivo-konstruado (inkrementa)

```kotlin
suspend fun konstruuArkivon() {
    val kanaloj = leguKanalAgordon()
    for (kanal in kanaloj.filter { it.havasPodkastojn }) {
        try {
            val konataj = stokado.getElsendojn(kanal.slug)
            val plejMalnova = konataj.minByOrNull { it.dato }
            var paĝoUrl = kanal.podkastaRssUrl
            val novaj = mutableListOf<Elsendo>()
            while (paĝoUrl != null) {
                val fluo = httpKliento.get(paĝoUrl).bodyAsText()
                val elsendoj = parsilo.parsRss(fluo, kanal)
                // Haltu ĉe jamkonata id (inkrementa)
                val neKonataj = elsendoj.takeWhile { e -> e.id !in konataj.map { it.id } }
                if (neKonataj.isEmpty()) break
                novaj.addAll(neKonataj)
                paĝoUrl = leguNextLink(fluo)   // rel="next" (regulo P6.7)
            }
            val ĉiuj = (konataj + novaj).distinctBy { it.id }.sortedByDescending { it.dato }
            stokado.skribu(ĉiuj, kanal.slug)
            skribuFluDosierojn(ĉiuj, kanal)   // monato/jaro/kunfandita
        } catch (e: Exception) {
            protokolo("Kanalo ${kanal.slug} fiaskis: ${e.message}")
            // daŭrigu — unu eraro ne haltigas la aliajn
        }
    }
}
```

## Eliraj flu-dosieroj

Po kanalo, en `server/data/publika/kanaloj/`:
- `<slug>.xml` — la ≤100 plej novaj elsendoj (kun `atom:link` al la plena arkivo, se ĝi ekzistas)
- `<slug>_plena.xml` — la plena arkivo (nur se la kanalo havas >100 elsendojn)

Formato: RSS 2.0 kun iTunes-modulo (duration, image). Ĉiu elsendo havas
`<enclosure url="…mp3" type="audio/mpeg">`.

## HTTP-API

### Statikaj fluoj (aktiva — servata de Apache rekte el `publika/`)

```
GET /esperanto-radio/kanaloj/<slug>.xml        # la ≤100 plej novaj elsendoj
GET /esperanto-radio/kanaloj/<slug>_plena.xml  # la plena arkivo
```

La apo elŝutas ilin per `arkivoBazoUrl` (`<bazo><slug>.xml`) kaj samtempe la
originalan `elsendojRssUrl`, kaj kunfandas ambaŭ per `kunfanduElsendojn`
(la arkivo venkas laŭ ID; la originalo aldonas la novajn). Kiam la fluo venas
el la arkivo (`deArkivo=true`), la ĝenerala parsado konservas la finan ID-on el la guid.
Sur la retumilo (`Platformo.RETUMILO`) la originala fluo ne estas elŝutata — CORS blokus
ĝin ĉiukaze (C56, vidu `AppStato`/`ElsendoDeponejoImpl`) — do tie novaj elsendoj alvenas
nur per la arkivo, post ĝia sekva ĝisdatigo.

### JSON-API (planita — fazo 2)

```
GET /api/kanaloj                       → List<KanalDto>
GET /api/kanaloj/<slug>                 → KanalDto
GET /api/kanaloj/<slug>/elsendojn       → List<ElsendoDto> (?paĝo=, ?ekde=)
GET /api/kanaloj/<slug>/elsendojn/<id>  → ElsendoDto
GET /api/serĉi?q=<teksto>              → List<ElsendoDto>
GET /api/radio.txt                      → la kunfandita radio.txt
GET /api/stato                          → servil-stato, kanal-sano, lasta konstru-tempo
```

### JSON-API-respondo (ekzemplo)

```json
{
  "slug": "kernpunkto",
  "nomo": "Kernpunkto",
  "elsendojn": [
    {
      "id": "kernpunkto:2022-11-09",
      "titolo": "KP204 Pigmentoj",
      "dato": "2022-11-09",
      "daŭro": 6916,
      "stream": "https://kern.punkto.info/podlove/file/2460/s/feed/c/mp3/kp204-pigmentoj.mp3",
      "bildUrl": "https://kern.punkto.info/bildoj/kp204-pigmentoj.jpg",
      "priskribo": "Ekde nia infaneco ... la pigmentoj"
    }
  ],
  "paĝo": {
    "sekva": "/api/kanaloj/kernpunkto/elsendojn?paĝo=2"
  }
}
```

## Servil-sano kaj toleremo

Hodiaŭ la stato estas legebla en `privata/stato.json`. La estonta `/api/stato`-punkto raportos:
- kiuj kanaloj sukcese konstruiĝis, kiuj malsukcesis,
- lasta konstru-tempo,
- nombro da elsendoj po kanal.

La apo povas uzi tion por decidi ĉu fidi la arkiv-fluon aŭ fali reen al la
rekta font-fluo.

## Ruli la konstruilon

```bash
# Konstrui la arkivon (ĉiuj kanaloj; unu kanalo: --args="slug")
./gradlew :server:arkivKonstruilo

# Publikigo al javabog.dk okazas per rsync — nur post eksplicita peto de la posedanto
# (vidu la skill-on `servilo-arkivo`)
```

La HTTP-servilo (fazo 2) ankoraŭ ne estas implementita.

## Celscenaroj

| Celo | Kiel |
|---|---|
| Apcjelo elŝutas kanalojn | `GET /api/kanaloj` |
| Apo bezonas la plej novajn elsendojn de Kernpunkto | `GET /feed-kernpunkto-aktuala.xml` aŭ `GET /api/kanaloj/kernpunkto/elsendojn` |
| Font-fluo de Varsovia Vento mortis | servilo jam havas la arkivitan fluon en `kanaloj/`; la apo ricevas ĝin kune kun la originalo kaj kunfandas |
| Uzanto serĉas "pigmentoj" | `GET /api/serĉi?q=pigmentoj` |
| Prizorganto volas scii kiuj kanaloj fiaskis | `GET /api/stato` |

## Rilato al la malnova `RssArkivServer`

| Malnova | Nova |
|---|---|
| Java-jar (`rssarkivserver.jar`) | KMP-servilo (Ktor) |
| Nur konstruas dosierojn | Konstruas + servas per HTTP |
| Java-seriigo (`RssArkivServer.ser`) | JSON/SQLite-stokado |
| Rome-biblioteko por skribi fluojn | `FluSkribilo.kt` (pura Kotlin) |
| `FilCache` por kaŝeni fontfluojn | reuzo de Ktor-`HttpCache` + `RssArkivServer-filcache/` |
| Malmolaj parsbranĉoj | komunaj parsreguloj el `shared/data/parser` (unu kodo, du uzoj) |

Semantiko memorenda por la nova servilo (el la malnova `RssArkivServer`):

- `FilCache` kun `ændrerSigIkke=true` signifas „kaŝita → neniam refreŝi“ — tial
  `RssArkivServer-filcache/` estas la determinismaj golden-fixture-oj de la
  parsado (A3), ne nura kaŝo.
- La malnova `RomeFeedWriter` skribis `enclosure length` el la loka kaŝo.
- La servilo devas transdoni `httpKliento` kaj persistentan
  `ArchiveOrgDosiernomoKaŝo` al `parsRss`, alie Peranto ricevas divenitajn,
  ofte malĝustajn archive.org-URL-ojn en la arkivo.

La plej grava avantaĝo: **la servilo kaj la apo dividas la saman parsilon**.
Kiam la fonto-kono estas ĝisdatigita (ekz. nova iframe-regulo), ĝi estas
ĝisdatigita unuloke en `shared/` kaj kaj la apo kaj la servilo profitas.
