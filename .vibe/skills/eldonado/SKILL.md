---
name: eldonado
description: Ŝargu ĉi tiun skill-on kiam la uzanto petas eldoni novan version al Google Play, promocii eldonon, ĝisdatigi eldon-notojn, baskuli versionCode, aŭ kiam ajn temas pri la eldona procezo (signado, GPP-taskoj, Play Console, F-Droid, Aptoide).
---

# Eldonado de EsperantoRadio

> La plena gvidilo ankaŭ vivas en `docs/nova/07_eldonado.md`; la oficiala GPP-dokumentaro:
> https://github.com/Triple-T/gradle-play-publisher

## Resuma laborfluo (nova versio X.Y.Z)

> **La kanona listo de uzitaj versionCode staras en paŝo 2 sube** (kaj tiel sur
> GitHub: `.vibe/skills/eldonado/SKILL.md` en la deponejo). Ĉiu eldono — ankaŭ
> internaj testoj — aldonas sian linion tie; Play rifuzas reuzon de versionCode.
> (Montru al homoj: `docs/nova/07_eldonado.md` § «Uzataj versionCode».)

> **Konvencio de la posedanto (2026-11-19)**: kiam li skribas «faru beta-eldonon»,
> li **ĉiam celas internan test-eldonon** (trako `internal`) — li mem testas kaj
> poste promocias al produktado. Uzu la trakton `beta` nur se li eksplicite diras
> «al la beta-trakto» / «por beta-testantoj».

0. **Eldonoj ĉiam tra PR** (2026-10-25, decido de la posedanto): kreu branĉon
   `MMdd-eldono-XY` de master, montru la ŝanĝojn al la posedanto ANTAŬ ol
   komiti, kaj kunfandu nur post aparta eksplicita aprobo („kunfandu“ — regulo
   L6). Neniam komitu eldonon rekte sur master. `gh pr create` bezonas
   `--head <branĉo>` (la loka fetch-refspec estas limigita al master). La
   paŝoj 4 (etikedo) kaj 6 (publish) okazas nur POST la squash-kunfando: la
   etikedo devas stari sur la SQUASH-komito sur master, ne sur la branĉa komito.
   **Internaj eldonoj NENIAM restu en la PR** (2026-10-29, decido de la
   posedanto): se vi faras internan teston-eldonon el PR-branĉo, NE komitu la
   eldonan libraron (apoversio-beta-nomo, versionCode-baskulo, internal.txt)
   al la PR — faru ilin en la laborarbo SEN commito (aŭ forigu/revertu la
   komiton tuj post la publikigo). Nur la versionCode restas konsumita ĉe
   Play (ne re-uzebla); la venonta vera eldono prenas la sekvan liberan
   versionCode. La interna testo estas esplorilo por la PR, ne parto de ĝia
   historio.
1. **`apoversio`** en `gradle/libs.versions.toml` ricevas la novan nombron (unu fonto de
   vero por la en-apa versio kaj Sentry — `ApoVersio.kt` generiĝas el ĝi; `versionName`
   en `androidApp/build.gradle.kts` estas la versio de la Android-pakaĵo mem; F-Droid
   parsas ĝin per regex, tial ĝi devas esti laŭvorta citita signoĉeno).
2. **Baskulu `versionCode` KAJ `versionName`** en `androidApp/build.gradle.kts`
   (`defaultConfig.versionCode` + `versionName` — la versionName devas esti
   LAŬVORTA citita ĉeno, ekz. `versionName = "3.1.1"`, kaj kongrui kun
   `apoversio` en `gradle/libs.versions.toml`: la F-Droid-ĝisdatigilo parsas
   versionName per regex, kiu bezonas cititan signoĉenon —
   `libs.versions.apoversio.get()` estas por ĝi nelegebla (2026-10-31, C50)).
   GPP ne pliigas versionCode aŭtomate kaj la Play-API rifuzas re-uzi jam
   eldonitan versionCode ("Version code is too low or has already been used").
   Historio: 246=3.0.2, 247=3.0.3, 248=3.0.3-rekonstruo, 249=kvoto-protekto,
   250=3.0.4-19okt, 251=3.0.4-beta24okt (2026-10-24), 252=3.1.0 (2026-10-25),
   253=3.1.1-beta29okt (INTERNA TESTO, 2026-10-29, el la nekunfandita PR #144 —
   bruligis la versionumon; NE ĝisdatigu versionCode de ekzistanta etikedo!),
   254=3.1.1 (2026-10-31, la vera eldono; F-Droid konstruas la etikedon v3.1.1
   kiel 253 — ilia versionumejo estas sendependa de Play),
   255=3.2.0-beta06nov (interna testo de la posedanto, ~2026-11-06 — poste
   identigita en Sentry: release esperantoradio@3.2.0-beta06nov, 7 uzantoj;
   tio klarigas la "Version code is too low" ĉe la elprovo de 2026-11-19),
   256=3.1.2-beta19nov (2026-11-19, el PR #175, trako `beta` — antaŭ ol la
   konvencio «beta-eldono = interna testo» estis klarigita; 255/256 eldonitaj
   el la PR-branĉo SEN komiti la eldon-libraron, nur la versionCode restas konsumita),
   257=3.1.2-alfa19nov (INTERNA TESTO, 2026-11-19, el PR #175, trako `internal` —
   la kutima «faru beta-eldonon» de la posedanto),
   258=3.2.0 (2026-11-23),
   259=3.3.0 (2026-12-05),
   260=3.3.1 (2026-12-20),
   261=3.3.2 (2026-12-31).
3. **Alinomu `## [Neeldonita]` al `## [X.Y.Z] - JJJJ-MM-TT`** en CHANGELOG.md kaj malfermu
   novan malplenan `## [Neeldonita]`-sekcion **ĉe la plej supro de la dosiero**
   (antaŭ la ĵus alinomita eldona sekcio — NE post ĝi; 2026-12-30: alie la
   neldonitaj eniroj amasiĝas en mislokita dua sekcio kaj aspektas kiel parto
   de la eldona historio); kontrolu per
   `grep -c '^## \[Neeldonita\]' CHANGELOG.md` (devas redoni `1`) kaj
   `python3 iloj/kontrolu_changelog_strukturon.py`; aldonu kompar-ligon malsupre
   (`[X.Y.Z]: https://github.com/nordfalk/EsperantoRadio/compare/vANTAŬA...vX.Y.Z`).
   **Malplenlinia stilo (2026-12-31, decido de la posedanto)**: en novaj kaj
   ŝanĝataj sekcioj lasu **du malplenajn liniojn antaŭ ĉiu `## [versio]`-titolo**
   (ankaŭ `[Neeldonita]`) kaj **neniun malplenan linion inter `### kategorio`
   kaj ĝia unua listo-ero**. Konservu la ekzistantan ordon de la eroj; ne
   reformatu malnovajn sekciojn nur pro ĉi tiu regulo.
   **Interna-testaj versioj ne atingas produktadon** (2026-10-25, 3.1.0): se
   versio iris nur al la trako `internal` (ekz. 3.0.4-beta24okt), ĝia
   CHANGELOG-sekcio kunfandiĝas en la sekvan veran version — produktaciaj
   uzantoj neniam vidis ĝin, do la vera versio portas la tutan delton.
   Forigu tiam ankaŭ la orfajn kompar-ligojn kaj uzu en la nova ligo la lastan
   VERAN git-etikedon (interna-testaj komitoj ne ricevas etikedon).
4. **Kreu git-etikedon** `vX.Y.Z` sur la eldona komito kaj puŝu ĝin
   (`git tag vX.Y.Z && git push origin vX.Y.Z`). F-Droid konstruas el la etikedo —
   do la eldonita APK devus kongrui kun etikedita komito (ne eldonu el nekompromita
   laborarbo kiam eviteble; se tamen necesis, komitu la ĝustan fonton tuj poste —
   kiel farite por 249 per PR #109).
   **Kreu ankaŭ la GitHub-eldonon `vX.Y.Z`** (https://github.com/nordfalk/EsperantoRadio/releases/new,
   tago `vX.Y.Z`, titolon lasu kiel la etikedon) kaj **alŝutu la subskribitan APK-on
   kiel averto** `EsperantoRadio-vX.Y.Z.apk` (el `androidApp/build/outputs/apk/release/`
   aŭ `server/data/privata/`). De 2026-11-23 la F-Droid-metadateno havas
   `Binaries: https://…/releases/download/v%v/EsperantoRadio-v%v.apk` — la averto
   DEVAS ekzisti kun ĝuste tiu nomo, alie la fdroiddata CI/kontrolbotoj fiaskas.
   **Invarianto (2026-11-24, pruvita per la fiasko de la MR !55129)**: la averto
   devas esti konstruita el ĜUSTE la sama komito kiel la `commit`-kampo de la yml —
   la APK entenas `META-INF/version-control-info.textproto` kun la git-revizio, kaj
   `fdroid build` komparas ĉiun bitokon. `gh release upload` prenas la LOKAN
   dosiernomon kiel averto-nomon — alŝutu dosieron, kiu jam nomiĝas
   `EsperantoRadio-vX.Y.Z.apk` (anstataŭigo: `--clobber`, aŭ `gh release
   delete-asset` kaj ree alŝuti; atentu ke la CDN servas la malnovan version
   kelkajn minutojn post anstataŭigo).
   **Post la squash-kunfando rekonstruu la APK-on el la fina tag-komito** — ne
   reuzu la APK-on de la PR-branĉo (2026-12-31, 3.3.2). Kontrolu, ke la
   `revision:` en `META-INF/version-control-info.textproto` egalas
   `git rev-parse HEAD` kaj la yml-`commit`; poste elŝutu la GitHub-averton
   kaj komparu SHA-256/`cmp` kun la loka APK. Tiel oni kaptas malĝustan aŭ
   malnovan CDN-dosieron antaŭ ol F-Droid konstruas el ĝi.
   En la eldon-priskribon algluu la eldonajn notojn (kopion de `internal.txt`) —
   ne deviga, sed utila.
   Poste ĝisdatigu la yml-on `fdroid/metadata/…yml` (novan konstruaĵon +
   `CurrentVersion`, kanonigita per `fdroid rewritemeta` — vidu `fdroid/GVIDILO.md`)
   kaj la fork-branĉon en GitLab — detaloj en `fdroid/GVIDILO.md`.
   **Metadata ofte bezonas apartan PR-on kaj GitLab-puŝon kun propraj aproboj**
   (2026-12-31, PR #280 / MR !55129). Loka `fdroid rewritemeta` povas ŝanĝi
   `AllowedAPKSigningKeys` al plurlinia formo, kiun la CI malaprobas — konservu
   la unulinian formon kaj kontrolu la diff-on. Se vi ne povas puŝi al GitLab,
   haltu post la konataj HTTPS/SSH-kontroloj; donu al la posedanto la lokan
   dosierujon, commit-SHA-on, push-komandon kaj ligilojn al la reta redaktilo,
   MR kaj pipeline. Ne legu sekretajn dosierojn nek provu senfine novajn vojojn.
   **Antaŭ ĉiu eldono certigu, ke la konstruo estas reproduktebla**: la
   `rootProject.name` en `settings.gradle.kts` devas resti fiksa (PR #203) —
   sen ĝi ĉiu dosieruja nomo fluas en `r8-map-id` en la dekso kaj la
   Binaries-kontrolo de F-Droid fiaskas (detaloj: GVIDILO § 8).
5. **Eldon-notoj** (intence en Esperanto, maks. 500 signoj):
   `androidApp/src/main/play/release-notes/en-US/internal.txt`.
   **GPP elektas la dosieron laŭ la TRAKO-nomo** — `internal.txt` (aŭ `default.txt`
   kiel retroiro) — NENIAM laŭ versionName. Versio-nomitaj dosieroj (`3.0.3.txt` ktp.)
   estas ignoritaj de GPP (tiel ĉiuj eldonoj 3.0.2…249 eldoniĝis kun la malnovaj
   3.0.1-notoj; la 249-notoj korektiĝis permane). La historiaj `X.Y.Z.txt`-dosieroj
   estas arkivigitaj en `androidApp/eldon-notoj-arkivo/`. NENIAM interne de
   `src/main/play/`: GPP 4.x validigas ĈIUJN dosierojn tie kaj rifuzas la taskon
   per „Unknown Play resource file“ (2026-10-24, la unua GPP-4-eldono).
   **La notoj resumu la delton ekde la lasta PRODUKTADA versio** — ne ekde la
   lasta interna testo, kiun nur testantoj vidis (2026-10-25, 3.1.0).
   **Ankaŭ `default.txt` ĝisdatigu ĉe ĉiu eldono** (2026-12-26, MR !55129):
   la F-Droid-flanketo de fdroidserver (`copy_triple_t_store_metadata`)
   legas laŬVORTE nur `release-notes/en-US/default.txt` kiel la en-US
   «What's New» — `internal.txt` estas por ĝi nevidebla, kaj ne ekzistas
   `<versionCode>.txt`-variaĵo en tiu skano. Antaŭe `default.txt` enhavis
   malnovajn 3.1.1-notojn, kion la revizanto de MR !55129 rimarkis.
   Atentu pri la duobla rolo: GPP uzas `default.txt` kiel retroiron por
   trakoj sen propra dosiero (la `internal`-trako uzas `internal.txt` kaj
   do ne ŝanĝiĝas); la lingvo de `default.txt` decidas la posedanto
   (2026-12-26: anglalingva, laŭ peto de la F-Droid-revizanto).
   **Ordo-gravo (2026-12-30, CodeRabbit)**: ĈIUJ dosierŝanĝoj de eldono —
   versionCode, CHANGELOG kaj AMBAŬ not-dosieroj (`internal.txt` +
   `default.txt`) — estu jam en la eldona PR **antaŭ** la squash-kunfando;
   la etikedo (paŝo 4) kaj `publishReleaseApk` (paŝo 6) okazas nur POST ĝi
   (paŝo 0). Se la notoj komitiĝas post la etikedo, la F-Droid-konstruo el
   la etikedo ne vidos ilin — ĝuste tiel `default.txt` restis je 3.1.1-notoj
   ĉe la etikedo `v3.3.1` (la paŝ-numbroj 4/5 en tiu ĉi listo ne estu
   legita kiel strikta sinsekvo).
   **La signolimo 500 validas laŭ UTF-16-unuoj**, ne laŭ karpunktoj:
   `len(s.encode('utf-16-le'))//2` en Python (emooj kiel 🗣️ kalkuliĝas po 2).
   **Ĝisdatigu ankaŭ `apaj_novaĵoj`** en la `android`-sekcio de la
   kanalkonfiguro — la versio-anonco, kiu montriĝas kiel dialogo al ĉiuj
   uzantoj kiam ĝia haketaĵo ŝanĝiĝas (nova enhavo = nova dialogo). La kanalkonfiguro
   vivas nur en `shared/src/commonMain/resources/esperantoradio_konfiguro.json`
   (unu kopio por ĉiuj platformoj; JSONC-detalon vidu en la
   `kanalkonfiguro`-skill-o).
   **Ĝisdatigu ankaŭ `aktualaVersio`** en la sama sekcio — sed nur kiam la nova
   versio efektive haveblas en Play **production**; publikigo al `internal` NE
   sufiĉas (PR #204, C61a; 2026-12-31, 3.3.2). Post la production-promocio faru
   tion en aparta aprobita ŝanĝo, ne aŭtomate kiel parton de la eldono al `internal`.
   Ĝi pelas la ĝisdatigo-indikilon sur la ĉefekrano de ĉiuj instalaĵoj kun pli
   malnova versio (butono al Google Play). Pli frua ŝanĝo montrus butonon por
   versio, kiu ankoraŭ ne ekzistas. La apo komparas nur la numeran kernon
   („3.2.0-beta.1“ = „3.2.0“) — la beta-nomoj de `apoversio` do ne konfliktas
   kun la indikilo.
6. **Eldonu al Google Play de la LOKA maŝino** (2026-10-13: nur la loka maŝino rajtas —
   la CI-`eldonado.yml` per GitHub-sekretoj ne uzeblas nuntempe):
   ```bash
   export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
   ./gradlew :androidApp:publishReleaseApk   # APK, ne AAB — la apo NE estas en Play App Signing
   ```
   Tio eldonas al la trako `internal` (la `play`-bloko en `androidApp/build.gradle.kts`).
   La signado legas `secrets.properties` en la radiko — NENIAM tuŝu/legu/komitu ĝin.
7. **Promocio al produktado**: permane en Play Console (aŭ per `promoteReleaseArtifact`,
   vidu suben). Play disvastigas la ĝisdatigon laŭgrade dum horoj–tagoj.
   La konzolo-URL de la apo (releases-superrigardo, 2026-10-31):
   https://play.google.com/console/u/0/developers/8294421063218887510/app/4973090730523647228/releases/overview
   **Ĉiam donu ĉi tiun ligilon**, kiam vi raportas internan publikigon aŭ petas
   la posedanton promocii: Internal testing → `X.Y.Z (versionCode N)` →
   Promote release → Production. Aldonu ankaŭ ligilon al la GitHub-eldono kaj,
   por F-Droid, ligilojn al la MR kaj la koncerna pipeline.

## GPP-taskoj (el `./gradlew :androidApp:tasks`)

| Tasko | Kion ĝi faras |
|---|---|
| `publishReleaseApk` | APK + eldon-notoj (`internal.txt`) — **kion ni uzas** |
| `publishReleaseListing` | **aparte** alŝutas metadatumojn (priskribo, ekranfotoj el `play/listings/`) — `publishReleaseApk` NE inkluzivas ilin! |
| `publishReleaseApps` | APK + metadatumoj kune |
| `promoteReleaseArtifact` | promocias eldonon inter trakoj (`play { fromTrack/promoteTrack }`) |
| `bootstrapReleaseListing` | elŝutas la NUNAN konzolan staton loken — diagnozilo |

- **FOOTGUN**: `defaultToAppBundles.set(true)` en la `play`-bloko + la agrega tasko
  `publish`/`publishApps` → GPP provus AAB → 403 (ne enskribita en Play App Signing).
  Ĉiam uzu la eksplicitan `publishReleaseApk` aŭ ŝanĝu `defaultToAppBundles` al `false`.

## Jam konataj limoj kaj problemoj

- **fdroidserver forigas la signingConfigs-blokon antaŭ konstrui**
  (`common.remove_signing_keys`, 2026-10-31): la keystore-kontrolo en
  `androidApp/build.gradle.kts` devas uzi `findByName` (nenul-sekura) —
  `getByName` ĵetus per „SigningConfig with name 'release' not found" sur la
  F-Droid-buildservilo.
- **Release subskribas nur kiam la keystore-dosiero ekzistas** (2026-10-29, C50):
  `assembleRelease` sen keystore produktas `androidApp-release-unsigned.apk` —
  necesa por F-Droid (ĝi konstruas kaj subskribas mem); la loka subskribita
  konstruo ne ŝanĝiĝas. F-Droid-faktoj: `gradlew-fdroid` legas la radikan
  `gradle/wrapper/gradle-wrapper.properties` ankaŭ el `subdir: androidApp`;
  la `gradle:`-kampo en la metadateno signifas GUSTUMOJN (`yes` = `assembleRelease`),
  ne taskojn. Detaloj: `docs/nova/07_eldonado.md`, sekcio 2.
- **Subskriba eraro „Keystore was tampered with, or password was incorrect“**
  (2026-10-25, 3.1.0): la subskribo legas `KEYSTORE_*` el `secrets.properties`
  (la build-defaŭltoj estas malplena pasvorto + la vojo `/home/j/android/A_signaturer/`
  — agentaj sesioj ne havas la mediovariablojn). Se la eraro aperas, la pasvorto
  en `secrets.properties` estas malĝusta aŭ malaktuala — la POSEDANTO devas
  korekti ĝin; agentoj ne rajtas legi la dosieron (regulo A12).
- **Eldonitan versionCode oni NE povas re-alŝuti**: reprovo de `publishReleaseApk`
  por jam alŝutita versionCode fiaskas per „Version code is too low or has
  already been used“ — sed tio mem estas KONFIRMO ke la unua alŝuto sukcesis
  (2026-10-25, 252). Ne uzu `--rerun` por kontroli eldonon; kaptu la eligilon de
  la unua rulo (`Updating [completed] release (...:[N]) in track 'internal'`)
  — reprovo montras nur `UP-TO-DATE` sen la konfirman linion.
- **Notoj de jam eldonita versionCode NE korekteblas per GPP** (la API rifuzas
  versionCode-reuzon) — korektu ilin permane en Play Console (kiel farite por 249).
- **AAB ne eblas** ĝis la apo enskribiĝos en Play App Signing (403 "must be enrolled").
- **Keystore**: `jacobnordfalk.keystore` (2010) estas la kronjuvelo — sen Play App
  Signing, ĝia perdo signifas ke la apo neniam plu ĝisdateblas. Kontrolu rezervkopiojn.
- **F-Droid** konstruas mem el la git-etikedo (duon-aŭtomata; vidu `docs/nova/07`).
- **Aptoide** bezonas konton + API-ŝlosilon (vidu `docs/nova/07`).

## GPP-versio kaj kongrueco

- La GPP-versio estas fiksita en `androidApp/build.gradle.kts` — restu je la
  4.x-linio: GPP 4 subtenas nur AGP 9 (3.x estus por malnova AGP).
- GPP 4.1.0: ap-titolo en listing-metadatumoj maks. **30 signoj** (estis 50);
  nova agordo `retainInProgressRollout` (evitas haltigon de rulata
  disvastigo dum promocio).

## Kontrolu post la eldono

- Ĉiu eldona raporto al la posedanto inkludu rektan ligilon al la koncerna
  paĝo en Play Console, GitHub aŭ GitLab kaj eksplicite nomu la trakon
  (`internal` aŭ `production`).
- La tasko-eligilo devas montri `Updating [completed] release (...:[N]) in track 'internal'`.
- Post la promocio: observu Sentry (per la `sentry-esplorado`-skill) — uzantoj laŭ
  `dist`, eraro-kvanto malkreskos pro la specimenado/agordo de la nova versio.
