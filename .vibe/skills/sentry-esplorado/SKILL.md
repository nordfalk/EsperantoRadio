---
name: sentry-esplorado
description: Ŝargu ĉi tiun skill-on kiam vi devas legi aŭ analizi Sentry-datumojn per la mcp_sentry-konekto — serĉi erarojn/problemojn/protokolojn, mezuri uzantojn po versio aŭ build, kontroli kvotojn, aŭ diagnozi raportitajn problemojn de la produktada apo.
---

# Sentry-esplorado (esperantoradio / projekto KMP)

Organizo `esperantoradio`, regiono `de.sentry.io`, projekto `KMP`
(**API-slugo `kmp`, minuskla** — `projectSlug: "KMP"` redonas 404; kontrolu per
`find_projects`).
Agordo en la apo: `SentryAgordo.kt` — medio "produktado" por eldon-konstruoj,
`release = "esperantoradio@<apoversio>"`, `dist` = versionCode (aŭtomate de la
Android-SDK). **Nur eldon-konstruoj sur realaj aparatoj KAJ nur kiam la erar-raportado
estas ŝaltita** raportas — debug-konstruoj, Desktop kaj emuliloj ne
inicialigas Sentry-n. La defaŭlto estas laŭ la INSTAL-FONTO de la pako, ne la
subskribo (2026-11-24 — F-Droid ja distribuas nian subskribitan APK): instalaĵo
el F-Droid aŭ alia nekonata fonto = opt-in (defaŭlte malŝaltita, konsento-demando);
konata komerca kanalo (Play, packageinstaller) = defaŭlte ŝaltita, malŝaltebla
(agordo `erar_raportado`; malŝalto/reŝalto sendas po unu logGrava-eventon). Kunteksto por ĉiuj datum-kvantaj analizoj: la
malpliiĝo el F-Droid-uzantoj post la opt-in-ŝanĝo estas atendata, ne
incidento.

## Konekto (MCP) kaj ĝiaj malsanoj

La oficiala servilo `https://mcp.sentry.dev/mcp` estas konektita kiel `mcp_sentry`
(OAuth; agordo en `~/.vibe/config.toml`). Se la konekto mankas aŭ fiaskas:

1. **Iloj tute malaperis el la nomspaco** → rulu `vibe mcp add sentry --url
   https://mcp.sentry.dev/mcp` (lanĉas retumilan ensaluton; atendu "OAuth login
   completed") kaj **restartigu Vibe** (`vibe -c`) — la iloj ŝargiĝas nur je
   seanco-starto.
2. **Iloj restas videblaj sed ĉiu voko fiaskas** per `effect_recovery_failed:
   RustInvalidStateRejection(command_type='reconfigure', state='running')`
   (harness-replay-tavolo, nekaptrebla per try/catch) → same nur restarto de Vibe.
   (Ambaŭ variantoj: 2026-10-10/13.)
3. **Iloj mankas en la seanco, sed la agordo ekzistas** (2026-10-17) → laborema
   pretervojo sen restarto: parolu rekte al la servilo per JSON-RPC super
   `POST https://mcp.sentry.dev/mcp` (streamable HTTP; kapo `Mcp-Session-Id` de la
   respondo de `initialize`, poste `notifications/initialized`, poste `tools/call`).
   La OAuth-ĵetonoj estas en la OS-kringo: servo `ai.mistral.vibe`, uzanto
   `mcp-oauth:sentry:tokens` (atributoj), klient-id en `mcp-oauth:sentry:client_info`.
   Se la ĵetono eksvalidiĝis, refreŝigu ĝin per `grant_type=refresh_token` kontraŭ
   **`https://mcp.sentry.dev/oauth/token`** (laŭ `/.well-known/oauth-authorization-server`
   de `mcp.sentry.dev`) — NE kontraŭ `sentry.io/oauth/token` (tie `invalid_client`)
   nek `de.sentry.io` (404) — kaj konservu la novan ĵetonon reen en la keringo.
4. **Neniam amase paralelaj MCP-vokoj** (2026-12-25): ~50 paralelaj `search_logs`-vokoj
   rompis la sesion («Opening the MCP session failed» / «Listing the server's tools
   failed» ĉe ĈIUJ sekvaj vokoj). Faru vokojn sinsekve aŭ po malgrandaj aroj (≤5);
   unuopa malpeze voko post paŭzo kutime konfirmas ĉu la sesio rekuperiĝis.

## La plej uzataj iloj

- `find_organizations` / `find_projects` — trovu la slug-ojn.
- `search_issues` — grupigitaj problemoj (query: `is:unresolved`, `level:error`,
  `lastSeen:-7d`; sort: `date`/`freq`/`user`/`recommended`).
- `get_sentry_resource` — detaloj pri unu problemo (stacktrace, eventoj);
  `resourceType='issue'`, `resourceId='KMP-X'`.
- `search_logs` — protokol-agregaĵoj. Ekzemple:
  - Plej oftaj mesaĝoj: `fields: ['count()', 'message']`, `sort: '-count()'`.
  - Protokoloj de unu uzanto (laŭ pseŭdonimo, ekde 2026-12-20):
    `query: 'uzanto:"blua suno"'` — vidu la averton pri etikedoj/atribuoj sube.
  - Uzantoj po eldono: `fields: ['release', 'count_unique(user.id)']` — proksimumo
    de aktivaj uzantoj.
  - Tempo-serio: petu naturlingve «... as a time series» kun
    `fields: ['timestamp', 'count_unique(user.id)']` — sed ATENTU: **tagaj
    siteloj tiel paneas ĉe la MCP** (`toDate(timestamp)` estas nekonata funkcio
    en la logs-datumaro; la rezulto estas nulaj siteloj). Por tago-statistikoj
    faru po unu agregaĵon per tago:
    `timestamp:>=YYYY-MM-DD timestamp:<sekva-tago`.
- `search_errors` — erar-eventoj, nombroj, tendencoj (po tago/horo per time series).
- `find_dropped_events` — ĉu protokoloj/eraroj estis forĵetitaj pro kvoto
  (rezulto `droppedEvents: []` = neniuj perdoj).
- `update_issue` — solvigi/atribui problemon.

## Datumaro-kapabloj (grava por demandoj)

- **logs** (protokoloj): `user.id`, `device.model`, `release`, `message`,
  `uzanto` (la pseŭdonimo — nur ĉe protokoloj emisitaj ekde 2026-12-20) — sed
  **neniu geo-kampon** kaj **nenian `dist`-kampon** (build-numero — grupigo per
  `dist` ĵetas API-eraron; protokoloj ne distingeblas per build, nur per release).
- **Etikedoj NE atingas la protokolojn** (2026-12-20): `setTag` iras nur al
  erar-eventoj; Sentry Logs kopias de la scope nur **atribuojn**
  (`setAttribute`). Antaŭ 2026-12-20 la pseŭdonimo estis agordita nur kiel
  etikedo `uzanto` — serĉo kaj grupigo laŭ ĝi en `search_logs` fiaskis per
  "Unknown attribute" (konfirmite per MCP). Ekde 2026-12-20 la apo agordas ĝin
  kiel etikedo KAJ atribuo (`aplikuPseŭdonimonAlSentry` en
  `PersonigoDeponejojImpl.kt`, `agorduSentryAtributon` en `SentryAgordo.kt`;
  Android/JVM per la nativa `io.sentry.Sentry.setAttribute` gardita per
  `isEnabled()` — la KMP-SDK 0.28.0 ne ekspozicias scope-atribuojn en
  commonMain; wasmJs per `window.ert.atributo` en `index.html`). Serĉo per
  `uzanto:"…"` funkcias nur por protokoloj de versioj kun la ŝanĝo.
- **errors** (erar-eventoj): havas `geo.country_code` kaj **`dist` (= versionCode)** —
  sed `device.model` estas malplena (la KMP-SendSDK ne sendas aparat-kuntekston).
  Aparato × lando NE estas rekombebla per la API.
- Negaciaj filtriloj (`!device.model:...`) ne funkcias en logs — prenu ĉiujn grupojn
  (`limit: 100`) kaj filtru loke.
- `find_projects` bezonas `organizationSlug` (sen ĝi: skemo-validiga eraro).
- **La medioj nomiĝas `produktado`/`evoluo`, ne `production`** (2026-10-27):
  `search_errors` kun `environment:production` redonas malplenan rezulton SEN
  averto. Eldon-konstruoj raportas ĉion — protokoloj KAJ erar-eventoj — kun la
  medio `produktado` (`initialiguSentry("produktado")`,
  `options.environment` en `SentryAgordo.kt`; kontrolite kontraŭ la kodo
  2026-11-24). Ĉe eraroj esploru do SEN medi-filtrilo, aŭ per
  `environment:produktado`; dubaj filtriloj nur kaŝas datumojn. Eventoj kun
  medio `evoluo` venas de evoluaj konstruoj — ne forgesu ilin ĉe tuta videbligo.
- **`issue.id:KMP-X` ne funkcias en `search_errors`** (2026-10-27): ĝi postulas
  NUMERAN idon (400 "Invalid number"). Por krei dist-bildon de specifa problemo,
  filtu laŭ `error.type:` aŭ `message:"…"` kaj grupigu per `dist` anstataŭe.
- **`search_issues period:7d` malpleniĝis eĉ kiam erar-eventoj ekzistis**
  (2026-11-20) — fidu pli la agregaĵojn de `search_errors`.
- En `search_logs` la sever-atributo ne estas `level:` (nekonata) — uzu
  **`severity:warn`** (`severity:warning` trovas nenion).
- Mesaĝ-serĉo per frazo (`message:"Apo malfermita"`) povas trovi nenion; ĵokero
  `message:*ludad*` funkcias — uzu `message:*…*`.

## Interpreto-avertoj pri uzant-nombroj

- `user.id` estas **anonima po instalaĵo** — reinstalo = nova uzanto-id.
- Emulilaj testreinstaloj rekoneblas: `device.model:sdk_gphone*` (Google-emulilaj
  bildoj); ekde la versio 249 ili tute ne raportas.
- `count_unique(device.model)` nombras unikajn **modelajn ĉenojn**, ne aparatojn.
- Landoj haveblas nur el erar-eventoj (do nur por uzantoj kun almenaŭ unu eraro) —
  la nombro subtaksas.
- **`dist` distingas versio-identajn rekonstruojn** (247/248/249 = ĉiuj "3.0.3"):
  eraroj jes (per `dist:`), protokoloj ne. Indirekte 249-uzantoj rekoneblas per la
  "detala protokolado"-defaŭlto (ekde 249 ŝaltita): detalaj mesaĝoj
  ("parsado kompleta", "[Nav] …") povas veni nur de 249 aŭ de manaj ŝaltintoj.

## Kvotoj kaj specimenoj (kiel ilin legi)

- La **erar-kvoto** (5 000/monato) konsumiĝas nur de `captureException`
  (`loge(tag, msg, e)`) — `Sentry.logger.*` (protokoloj) estas aparta kvoto.
- Eraroj NE estas specimenataj ekde 2026-11-25 (`options.sampleRate = 1.0`, decido
  de la posedanto — la kvoto restis trankvila, ~200 eventoj/monato ≈ 4 % de 5 000).
  Versioj de PR #109 (ekde 2026-10-13) ĝis tiam havis 50 %-specimenadon —
  iliaj krudaj nombroj estas duone intence reduktitaj; atendataj fiaskoj
  (reto/ludado/elŝuto/serĉo) estas `logw` kaj tute ne aperas kiel erar-eventoj.
- Malnovaj versioj (≤ 248) ankoraŭ generas la malnovajn erarojn — komparu laŭ `dist`.

## Limo: grandaj rezultoj

Grandegaj rezultoj estas konservitaj ekster la laborareo (`~/.vibe/logs/...`) kaj
`bash` ne rajtas legi ilin (`outside_workdir=deny`) — resumu la datumojn ENE de
`run_typescript` kaj redonu kompaktajn rezultojn.
