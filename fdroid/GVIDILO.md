# Gvidilo: Aldoni EsperantoRadio al F-Droid (por la posedanto)

> Skribita 2026-10-29 (C50). Ĝisdatigita stato (2026-12-31): MR !55129 submetita kaj
> la pipo tute verda — atendas nur kunfandon fare de la F-Droid-prizorgantoj. La mallonga versio staras en
> [`docs/nova/07_eldonado.md`](../docs/nova/07_eldonado.md), sekcio 2; ĉi tie
> estas la detala trairado.

## 0. Kiel F-Droid funkcias (por orientiĝi)

F-Droid estas VENDUMILA ŜANĜO rilate al Google Play:

- Vi **ne alŝutas APK-on**. Vi aldonas nur malgrandan "recepto-dosieron"
  (metadateno) al ilia deponejo `fdroiddata`.
- F-Droid mem elŝutas nian fontkodon ĉe la git-**etikedo** (`v3.1.1`),
  konstruas la APK-on en ilia konstruo-servilo kaj **subskribas ĝin per sia
  propra ŝlosilo**.
- Konsekvenco: la F-Droid-APK havas alian subskribon ol la Play-APK. Uzanto ne
  povas "transiri" inter la du vendejoj sen malinstalo/reinstalo. Nia apo
  tamen ne ligas datumojn al la subskribo, do tio ne damaĝas ion.
- Nia flanko jam preparis ĉion: la konstruo funkcias ankaŭ **sen** niaj
  subskribaj sekretoj (tial F-Droid povas konstrui), kaj la metadatenca
  "recepto" estas preta en `fdroid/metadata/dk.nordfalk.esperanto.radio.yml`.

## 1. Antaŭkontrola listo — kio jam pretas

| Kio | Stato |
|---|---|
| Metadateno (recepto) por 3.3.1/260, etikedo `v3.3.1` | ✅ en ĉi tiu deponejo (`fdroid/metadata/…`); spegulas 1:1 la CI-pasan formon de la MR !55129 |
| Git-etikedo `v3.3.1` sur GitHub + **APK-averto en la GitHub-eldono** | ✅ (necesa por `Binaries`, vidu sube) |
| Nesubskribita konstruo ebla (F-Droid kondiĉo) | ✅ pruvita 2026-10-29 |
| Permesilo GPL-3.0-or-later | ✅ `LICENSE` en la radiko |
| Neniuj malliberaj dependejoj / binaroj en la deponejo | ✅ |
| Sentry-erar-raportado **opt-in** ĉe F-Droid-kaj-nekonataj instalaĵoj | ✅ (laŭ la instal-fonto, ne la subskribo — per RB F-Droid distribuas nian subskribitan APK-on; PR #148 + la instal-fonta riparo 2026-11-24) |
| **GitLab-konto** | ✅ jam ekzistas (`nordfalk`, 2026-11-23) — vidu la noton «Jam farita» en 3.1 |

**Antaŭ ol daŭrigi**: la metadateno devas esti sur `master`. La paŝoj 1–2 kaj
la fork/MR (!55129) estas jam faritaj (2026-10-31/2026-11-23); por ĉiu nova
versio restas nur la paŝo 3.2 (anstataŭigu la yml-on en la fork-branĉo) +
la GitHub-eldono kun la APK-averto (vidu sekcion 6).

## 2. Kreu GitLab-konton (5 min)

1. Iru al https://gitlab.com/users/sign_up
2. Registriĝu (GitHub-ensaluto ankaŭ funkcias — butono "GitHub").
3. Nenio plu necesas pri agordado; la konton vi bezonos nur por la fork + MR.

## 3. Vojo A — tute per la retumilo (rekomendita; sen komandlinio)

### 3.1 Forku fdroiddata

1. Salutinte, iru al https://gitlab.com/fdroid/fdroiddata
2. Dekstre supre klaku **Fork**.
3. Lasu la agordon kiel estas (lasi la kampojn kiel ili estas: "Project name" = fdroiddata, videbleco = Private) → klaku **Fork project**.
4. Vi nun havas `https://gitlab.com/VIA_UZANTNOMO/fdroiddata`.

> **Jam farita (2026-11-23)**: la fork de ĉi tiu projekto estas
> **https://gitlab.com/nordfalk/fdroiddata** (uzanto: `nordfalk`).
> La MR-branĉo de la enmet-peto !55129 nomiĝas `dk.nordfalk.esperanto.radio`.
> Rekta redakto-URL por ĝisdatigi la metadatenon en la retumilo (por estontaj
> versioj — kopiu la ĝisdatan yml el nia master unue):
> https://gitlab.com/nordfalk/fdroiddata/-/edit/dk.nordfalk.esperanto.radio/metadata/dk.nordfalk.esperanto.radio.yml
> (formo `…/-/edit/<branĉo>/metadata/<aplid>.yml` — nur-lega varianto: `…/-/blob/…`).
> Komito sur tiu branĉo aŭtomate aperas en la malferman MR-on.

### 3.2 Aldonu la metadatenon en via fork — UNU dosiero

**Antaŭ ĉio**: via fork devas esti **PUBLIKA** (la oficiala ŝablono postulas
ĝin; la MR-reviziantoj devas vidi la branĉon): via fork → Settings → General →
Visibility → Project visibility: **Public**.

**Grave**: la CI de fdroiddata validigas ĉiun taskon kontraŭ la kanona formo
(`fdroid rewritemeta` devas esti no-op) — tial la yml enhavas NENIAJN
komentojn, kaj NENIU teksto (summary/priskribo/ŝanĝoprotokolo/bildoj) rajtas
en fdroiddata — la oficiala MR-ŝablono diras „Don't add summary/description/
changelog/images or anything that should be provided in upstream repo":
ĉiuj tekstoj venas aŭtomate el nia Play-listing (Triple-T-strukturo en
`androidApp/src/main/play/`). La MR do ŝanĝu **nur unu dosieron**:

1. **`metadata/dk.nordfalk.esperanto.radio.yml`** —
   https://github.com/nordfalk/EsperantoRadio/raw/master/fdroid/metadata/dk.nordfalk.esperanto.radio.yml
   (kopiu SEN ŝanĝoj — de 2026-11-23 la yml sur nia master spegulas 1:1 la
   CI-pasan formon, inkluzive `Binaries`/`AllowedAPKSigningKeys` kaj nur la
   lastan konstruon; `commit` estas la plena haketaĵo, ĉar la ŝablono
   malpermesas etikedon/branon en la commit-kampo)

En via fork (https://gitlab.com/nordfalk/fdroiddata): branĉo
`dk.nordfalk.esperanto.radio` (NE `master`) → anstataŭigu la dosierenhavon;
Commit message ekz. `New app: EsperantoRadio`.

**Fina lini-salo devas resti**: la retredaktilo de GitLab **forigas la lastan
`\n` eĉ ĉe pura algluo** (2026-11-23: kvar sinsekvaj pipoj fiaskis je
`fdroid rewritemeta` pro `\ No newline at end of file`). Post ĉiu komito
kontrolu la lastan komiton: se la dismeto montras „\ No newline at end of
file" ĉe la fino, redaktu denove → iru al la fino de la dosiero → premu
**Enter** → Commit (aŭ uzu **Open in Web IDE**, kiu konservas la lini-salon).

#### Kial la yml aspektas kiel ĝi aspektas (sen komentoj en la dosiero)

- ~~`scanignore: build.gradle.kts`~~ — **FORIGITA (2026-11-24)**: la iam
  necesa flank-ignoro (la malnova apo deklaris `https://jcenter.bintray.com`,
  kiun la F-Droid-skanilo rifuzas) perdis validecon post la jcenter-forigo
  el la konstrudosieroj; la skanilo tiam raportas
  **„Unused scanignore path: build.gradle.kts“ — eraro, kiu fiaskigas
  `fdroid build`**. Regulo: kiam `scanignore` ne plu respondas al reala
  trovo, forigu ĝin el la yml.
- `UpdateCheckName: Ignore` — la aŭtomata nom-serĉanto ne trovas nian
  manifeston (KMP-aranĝo: `src/androidMain/`) kaj prenus la nomon de la
  malnova apo („Esperanto-radio Muzaiko"); sen „Ignore" la ĝisdatig-boto
  ŝanĝus `AutoName` kaj la CI-diferkontrolo ruĝiĝus.
- `gradle: - yes` — gustuma indiko (`yes` = sen gustumoj → `assembleRelease`);
  la valoro devas esti la ĉeno „yes" (en YAML-1.1 la necitita formo estas
  legata kiel buleo de iuj iloj — la kanona formo de `rewritemeta` tamen
  precize tiel skribas ĝin kaj la CI-skemilo legas ĝin kiel ĉenon).
- Neniu `Summary` en la yml kaj neniu `summary.txt` en fdroiddata —
  `tools/make-summary-translatable.py` mem migurus la Summary el la yml kaj
  fiaskigus la CI; resumo, priskribo, ŝanĝoprotokolo (`default.txt`) kaj
  bildoj venas el nia deponejo (Triple-T: `androidApp/src/main/play/
  listings/en-US/`). Ankaŭ `Name:` kaj `Description:` estas malpermesataj
  en fdroiddata (peto de la reviziantoj, 2026-11-23) — la ap-nomo venas de
  `AutoName`, la priskribo el la Triple-T-strukturo.
- **La lingvo de la tekstoj**: ni tenas ilin konscie en Esperanto —
  recenzo-temo 2026-11-24 („en-US description isn't in english"): la apo
  mem estas tute en Esperanto kaj celas esperantistojn; fdroiddata legas
  la TEKSTON el nia `en-US`-listing (F-Droid ne postulas ke la enhavo estu
  la angla), kaj `full-description.txt` jam entenas la plenan anglan
  tradukon sube (post `--- ENGLISH ---`). Respondo en la MR-fadeno: intenca
  elekto, neniuj aliaj lingvoj planataj.
- `Binaries:` — URL-ŝablono al niaj GitHub-eldonaj APK-oj
  (`v%v` anstataŭiĝas per `v3.3.1` ktp.; postulita de la reviziantoj,
  2026-11-23). Konsekvenco por la eldona procezo: **ĉiu eldono devas alŝuti
  la APK-on kiel averto al la GitHub-eldono `vX.Y.Z`** (vidu sekcion 6).
- `Binaries:` kaj `AllowedAPKSigningKeys:` — atentu la formon en la yml
  (2026-11-24, la fina verdigita pipo !55129): la CI akceptas `Binaries`
  NUR flankigitan («Binaries: \n  <url>» — valoro en aparta daŭrig-linio,
  indentigita per 2 spacoj; unulinia formo fiaskigas `rewritemeta`), dum
  `AllowedAPKSigningKeys` restas UNU-LINIA. **Atentu**: la MALNOVA loka
  fdroidserver 2.4.2 flankigus ankaŭ la identigilan kampon kaj do
  ne kongruas kun la CI-master — ne fidu ĝin blinde ĉe tiuj
  kampoj (konfirmita denove 2026-12-20: eĉ pli nova loka fdroidserver envolvas
  `AllowedAPKSigningKeys` — reskribu ĝin unulinie antaŭ kopii al fdroiddata); la enmeta dosieroj sur nia master spegulas la CI-pasan formon,
  do «kopiu sen ŝanĝoj» + eventualaj plibonigoj post la pipo estas la
  sekura vojo.
- `AllowedAPKSigningKeys:` — SHA-256 de la subskriba atestilo de nia APK,
  minuskle skribita heksa kodo, sen dupunktoj. Ĝi kredindigas la `Binaries`-URL-ojn: la
  reviziantoj tiel scias, ke la binaroj venas de ni. Kalkulo (el la APK, ne
  el la keystore — A12): `keytool -printcert -jarfile EsperantoRadio-vX.Y.Z.apk`
  → SHA-256-valoro. Nia valoro: `aab92d2b…34eb16` (3.3.1).
- **Nur la lasta konstruo restas en `Builds`** (peto de la reviziantoj,
  2026-11-23): malnovaj versioj foriĝas el la yml — fdroiddata gardas la
  version-historion en la git-historio de la yml mem.

### 3.3 Kontrolu la CI-on de via fork

1. En via fork iru al **Build → Pipelines**
   (aŭ "CI/CD → Pipelines" en la malnova fasado).
2. Atendu la pipeline (typical 10–40 minutoj — ĝi vere provas konstrui la apon).
3. **Verda (passed)** → daŭrigu ĉe 3.4. La naŭ taskoj (fdroid build +
   check apk, check source code, checkupdates, fdroid lint, fdroid
   rewritemeta, git redirect, schema validation, tools check scripts;
   tute verda pipo: 2026-11-24, !55129) — se tamen io ruĝiĝas, aldonu la
   taskan eligilon al la sekva laborsesio kun mi.
   **Ruĝa (failed)** → malfermu la malsukcesan taskon, legu la eraron kaj
   aldonu la eligilon al la sekva laborsesio kun mi — la plej oftaj kaŭzoj
   estas YAML-tajperaro aŭ retaj eraretoj; ni riparos la metadatenon kaj vi
   refaros la paŝon 3.2.

### 3.4 Kreu la merge request-on

1. Via fork devas esti **publika** kaj la branĉo ne protektita.
2. Flava rubando en via fork → **Create merge request** (aŭ
   https://gitlab.com/fdroid/fdroiddata/-/merge_requests → New merge request
   → via fork + `dk.nordfalk.esperanto.radio`).
3. **Titolo (la ŝablona formo)**: `New app: EsperantoRadio`
4. Priskribo: **la PLENA 28-peca ŝablono** (uzita por !55129, 2026-10-31 —
   GitLab tiam montras „27 of 28"; ne kondensu la liston — la plej bonaj
   alsendoj gardas ĉiun punkton aparte). Ŝovmetu 2–4 ekranfotojn en la
   unuan sekcion (el `androidApp/src/main/play/listings/en-US/graphics/
   phoneScreenshots/`). Forigu la `Closes rfp#…`-linion se la ŝablono
   enhavas ĝin.

   ```markdown
## Abstract for new app inclusion

### Please introduce the functions and usage of your app in summary, and also attach some screenshots.

EsperantoRadio unifies all scattered Esperanto radio stations and podcasts (27 sources: 24-hour web radio Muzaiko, Vatican Radio in Esperanto since 1977, Varsovia Vento, Polish Radio, Kernpunkto and many more) into a single app: channel overview, live streams, podcasts, downloads, favourites, search and an alarm clock. Written in Kotlin with Compose Multiplatform (Android, Desktop, Web targets), GPL-3.0-or-later; a maintained fork of the Danish "DR Radio" app, rewritten from scratch for the Esperanto audience.

### Please elaborate why you wrote this app. Please highlight the unique functions it provides over other similar apps in F-Droid.

Esperanto radio content is spread over many small, half-abandoned feeds; this is the only app that aggregates them all in one place, with per-source knowledge of stream quirks built in. There is no other Esperanto-focused radio/podcast app in F-Droid, so it provides unique value; it is actively developed with an established user base on Google Play (Quality point 6 exception: proven users).

## Checklist

### Policy

* [x] The app complies with the [inclusion policy](https://f-droid.org/docs/Inclusion_Policy). _Pay special attention to Quality point 6._
* [x] The original app author has been notified (and does not oppose the inclusion). If you are not the author, please paste the link of the reply from the author. — I am the author.
* [x] The upstream app source code repo contains the app metadata in a [Fastlane](https://gitlab.com/snippets/1895688) or [Triple-T](https://gitlab.com/snippets/1901490) folder structure. The summary and description must be included and images, icon, and changelog should also be provided for better user experience. The `en-US` locale must be included. — Triple-T at `androidApp/src/main/play/`: en-US title, summary, description, screenshots, icon and changelog (`release-notes/en-US/default.txt`).

### Docs

* [x] Please read [the guide](https://gitlab.com/fdroid/fdroiddata/-/blob/master/CONTRIBUTING.md) first if this is your first contribution.
* [x] Please make sure your metadata follows the best practice in [our templates](https://gitlab.com/fdroid/fdroiddata/tree/master/templates).
* [x] Please read the [Build Metadata Reference](https://f-droid.org/docs/Build_Metadata_Reference/) and make sure your metadata is valid.
* [x] Please read the [Quick Start Guide](https://f-droid.org/en/docs/Submitting_to_F-Droid_Quick_Start_Guide/).

### Merge Request Setup

* [x] The title of this merge request should follow "New app: app name" format.
* [x] Please make sure your fdroiddata fork is public and your branch is not protected. See <https://docs.gitlab.com/user/project/repository/branches/protected/>.
* [x] Please read [our Git guide](https://gitlab.com/fdroid/wiki/-/wikis/Tips-for-fdroiddata-contributors/Git-Usage) if you don't know how to rebase your branch. Don't rebase your branch if there is no conflict.
* [x] All related [fdroiddata](https://gitlab.com/fdroid/fdroiddata/issues) and [RFP issues](https://gitlab.com/fdroid/rfp/issues) have been referenced in this merge request — none exist for this app.
* [x] Please only submit one app in one MR.

### Metadata

* [x] Metadata must be put in `metadata/<applicationId>.yml`.
* [x] Metadata must be a valid YAML file.
* [x] Metadata must use LF as line ending.
* [x] Don't add summary/description/changelog/images or anything that should be provided in upstream repo. Please check the Changes tab to make sure there is no other unrelated files added in the MR. — the Changes tab shows only the yml.
* [x] Releases are tagged and auto update is enabled unless there is a special reason. — `v3.1.1`; `AutoUpdateMode: Version` + `UpdateCheckMode: Tags`.
* [x] There is an issue tracker and contact info of the author so that we can report bugs and contact the author.
* [x] An AuthorName must be added. It doesn't need to be the real name.
* [x] External repos are added as git submodules instead of srclibs. You can update git submodules without opening an MR in this repo and the submodule is covered by our scanner. — none used.
* [ ] Enable [Reproducible Builds](https://f-droid.org/docs/Reproducible_Builds/). We'll use your signature for improved security/reliability, also allowing users to switch between different channels. Do note that if you don't enable reproducible build then the apk will be signed with our key so you can't enable it later. If you can't enable this, please add the reasons here. — Not currently bit-identical; we accept the F-Droid signing key for this app and understand it cannot be switched later without a reinstall.
* [x] Setup abi split if the APK is large and the splitted ones can be much smaller. — APK ≈ 23 MB; not large, no split needed.
* [x] Only the latest versions should be kept in the metadata before it's merged. If you update the metadata, please replace the old versions with the new ones.
* [x] Don't add any disabled versions in the metadata.
* [x] The `commit` field should be the full hash. Please don't use tag or branch in commit.

### Pipeline

* [x] All pipelines should pass.
* [x] All warnings and errors in the Reports tab should be fixed or explained.
* [x] F-Droid CI runners are under GitLab's FOSS program, so there's no need for you to pay for any CI time. If Gitlab starts asking for phone numbers or credit cards don't submit anything, just leave a note in the MR so we know we need to trigger the CI.

/label ~"New App"
   ```

5. **Create merge request** → atendas la revizion (tigoj–semajnoj); respondu
   rapide al komentoj.

## 4. Vojo B — per komandlinio (se vi preferas)

```bash
git clone https://gitlab.com/VIA_UZANTNOMO/fdroiddata.git
cd fdroiddata
git checkout -b dk.nordfalk.esperanto.radio
curl -o metadata/dk.nordfalk.esperanto.radio.yml \
  https://github.com/nordfalk/EsperantoRadio/raw/master/fdroid/metadata/dk.nordfalk.esperanto.radio.yml
git add metadata/dk.nordfalk.esperanto.radio.yml
git commit -m "New App: dk.nordfalk.esperanto.radio"
git push -u origin dk.nordfalk.esperanto.radio
# poste: kontrolu la pipeline en GitLab, tiam malfermu la MR per la sama
# ŝablono kiel en 3.4
```

(Opcia plia kontrolo hejme: `pip install git+https://gitlab.com/fdroid/fdroidserver.git`,
tiam `fdroid readmeta` kaj `fdroid lint dk.nordfalk.esperanto.radio` en la
fdroiddata-klono. La vera konstruo tamen okazas en ilia CI — tio sufiĉas.)

## 5. Kio okazas post la MR — kaj kion respondi

- La revizio daŭras **kelkajn tagojn ĝis semajnojn**. Ekzemple la MR !24907 (julio 2025) estis reviziita kaj mergita ene de semajno; ne paniku se estas silenta.
- GitLab sendos retmesaĝon pri ĉiu komento — **respondu rapide**; MR-oj kun
  respondeda aŭtoro estas traktataj unue.
- Probablaj demandoj kaj pretaj respondoj:

| Demando | Respondo |
|---|---|
| "Why is `subdir` not the repo root?" | The Gradle build needs the root (KMP: `settings.gradle.kts`, `gradle/wrapper`); running from `androidApp/` resolves `assembleRelease` to `:androidApp:assembleRelease` and gradlew-fdroid finds the root wrapper properties one level up. Verified locally and in fdroidserver's `common.py`. |
| "Sentry = Tracking anti-feature?" | Reporting is opt-in in F-Droid installs: default off, one-time consent dialog on first launch, toggle in Settings → Privacy. Decided at runtime by the install source (`leguInstalanto()`/`erarRaportadaDefaŭltoLaŭInstalanto()`, 2026-11-24): only known non-F-Droid channels (Google Play, the system package installer) are on by default; any other install source — F-Droid clients AND unknown ones — is opt-in. |
| "Why no RB?" (2026-11-22) | Reproducible builds are being enabled: build-time bake-outs removed (`BuildConfig.SEN_NIA_SUBSKRIBO` → runtime signing-cert check; `dependenciesInfo` disabled per fdroiddata#3330). Two clean builds of the same source produce a bit-identical APK (SHA-256 `9e6acc63…`, 2026-11-22). Next release (`v3.1.2+`, matching versionCode) ships a signed APK on GitHub releases + updated yml with `AllowedAPKSigningKeys` — see docs/nova/07_eldonado.md → "Reprodukteblaj konstruoj (RB)". |
| "Description is not English" | Esperanto is the default text (the app's audience language); the en-US texts come from the Play listing in the repo (androidApp/src/main/play/listings/en-US). |
| "Gradle 9/AGP 9 on the buildserver?" | gradlew-fdroid downloads Gradle 9.8.1 from our `gradle/wrapper` (SHA-256-verified via the gradle-transparency-log), independent of the buildserver's Gradle. |
| "Why unsigned APK?" | The release signing config only applies when our keystore exists; F-Droid builds have no access to it — intended, F-Droid signs with its key. |

- Se ili petas ŝanĝojn en la metadateno: bonvolu **ne korekti nur en via
  fork** — diru al mi kaj mi ĝisdatigos la dosieron en nia deponejo (unu
  fonto de vero) kaj vi refaros la fork-branĉon el la nova versio.

## 6. Post la akcepto

1. **Kiam ĝi aperas**: post la mergo, la konstruado okazas en la venonta
   konstruo-ciklo; praktike 1–3 tagojn. Kontrol-ligilo:
   https://f-droid.org/en/packages/dk.nordfalk.esperanto.radio/
   (paĝo "not found" = ankoraŭ ne).
2. **Estontaj versioj**: la eldona procezo kreas la etikedon `vX.Y.Z` kaj
   puŝas ĝin; **aldonu ankaŭ la subskribitan APK-on kiel averto al la
   GitHub-eldono `vX.Y.Z`** (depost `Binaries`, 2026-11-23 — sen ĝi la
   `Binaries`-URL-oj de la metadateno ne funkcias) kaj aldonu la novan
   konstruaĵon al la yml (anstataŭigu la malnovan — nur la lasta versio
   restas). Poste `AutoUpdateMode: Version` + `UpdateCheckMode: Tags` igas
   la fdroiddata-robotojn malfermi ĝisdatigo-MR-on mem; vi devas nur
   anstataŭigi la yml-on en via fork-branĉo (paŝo 3.2).
   Se post ~1 semajno la nova versio ne aperas en F-Droid, kontrolu ilian
   issue-trackero aŭ demandu min kontroli. (Historia noto pri 3.1.1:
   F-Droid versionCode 253 vs. Play 254 — unufoja okazaĵo, PR #144.)
3. **Emblemo**: kiam la paĝo ekzistas, ni aldonu al la README la oficialan
   "Get it on F-Droid"-emblemon (https://f-droid.org/docs/Badges/) kun la
   ligilo https://f-droid.org/packages/dk.nordfalk.esperanto.radio/.
4. **Ekranfotoj/plurlingva priskribo en F-Droid**: eblas aldoni poste per
   aparta MR (fdroiddata havas `metadata/<id>/<lingvo>/…`-strukturon);
   ni jam havas ekranfotojn en `androidApp/src/main/play/listings/`. Malalta
   prioritato — la apo funkcias ankaŭ sen ili.

## 7. Se io fiaskas

Konataj jam solvitaj fiaskoj (2026-10-31, la tuta.taga maratono — ĉiuj
kaŭzoj kaj kialoj staras ĉe la koncernaj kampoj supre):
- „Categories 'Audio' is not valid" → nur nomoj el `schemas/metadata.json`
- „AutoUpdateMode … does not match" → nuda `Version`
- lokalizitaj kampoj en la yml → malpermesataj; tekstoj el la Triple-T
- rewritemeta-dosiero → forigi ĉiujn `#`-komentojn; fina lini-salo ĉe EOF
- rewritemeta-dosiero kun `Binaries` en unu linio → la kanona formo
  flankigas ĝin al daŭrig-linio («Binaries: \n  <url>»);
  `AllowedAPKSigningKeys` restas unulinie. La loka fdroidserver 2.4.2
  flankigus ambaŭ — ne fidu ĝin detalnivele; la CI-pasa formo staras
  sur nia master (2026-11-24)
- „Unused file at …/.gitkeep" → forigu la `.gitkeep`-ojn (neniam kreu
  malplenajn dosierujojn per ili)
- „Found unknown maven repo 'https://jcenter.bintray.com'“ → forigu la
  deponejo-deklaron MEM el la konkernata konstrudosiero (flank-igo
  (`scanignore`) ne forigas la deklaron kaj ne forigas la eraron; uzu
  `scanignore` nur se la deklaro estas neevitebla). Historio: 2026-10-31 la
  malnova apo ne povis sen jcenter kaj ni solvis per
  `scanignore: build.gradle.kts` — ĝis la jcenter-forigo forigis la bezonon.
- „Unused scanignore path: …“ → la flank-igita dosiero ne plu enhavas ion
  riproĉindan laŭ la skanilo; forigu la neuzatan `scanignore`-eron el la
  yml — neuzata `scanignore` estas mem eraro, kiu fiaskigas `fdroid build`
  (2026-11-24: `build.gradle.kts`, post la jcenter-forigo)
- `AutoName` ŝanĝiĝas per si mem („Esperanto-radio Muzaiko") → `UpdateCheckName:
  Ignore` (la KMP-manifesto ne troveblas de la nom-serĉanto)
- „SigningConfig with name 'release' not found" → `findByName` (fdroidserver
  forigas la signingConfigs-blokon antaŭ konstrui — `remove_signing_keys`)

Pri etikedoj: ekstera kontribuinto NE povas aldoni etikedojn (la
`/label ~"New App"`-komando el la ŝablono funkcias nur por projekt-membroj);
la prizorgantoj aldonas `New App` kaj `review-requested` dum la triaĝo —
neniu ago bezonata (konfirmita ĉe la najbaraj MR-oj, 2026-10-31).

- **CI ruĝa en via fork**: kuru al la paŝo 3.3 — la eraroj estas preskaŭ ĉiam
  metadatenaj; korekto venas de ni (unu fonto de vero: nia deponejo).
- **La revizio haltas sen respondo**: skribu ĝentilan rimarkon en la MR-fadeno
  post 2 semajnoj; la fdroiddata-teamo estas malgranda sed respondema.
- **F-Droid-uzantoj raportas konstruo-malsukceson ĉe ĝisdatigo**: tiam plej
  verŝajne io en nia deponejo ŝanĝiĝis (ekz. nova dependaĵo el privata
  deponejo, kromprogramo neatingebla por ili) — tion mi kontrolu antaŭ ĉiu
  eldono (novaj kromprogramoj devas veni el Maven Central / Google Maven).

## 8. Reproduktebleco de la konstruo (RB, Binaries-kontrolo)

Kun `Binaries:` en la yml, `fdroid build` ne nur konstruas — ĝi ankaŭ
**kontrolas** (per apksigcopier): ĝi kopias nian subskribo-blokon sur sian
 propran konstruaĵon kaj postulas, ke ĉiuj bitokoj kongruas. Fiasko aspektas
kiel „compared built binary to supplied reference binary but failed“ + difo
(`diff -r`) de apartaj dosieroj. Ĉiuj kaŭzoj trovitaj ĝis nun:

- **`rootProject.name` nefiksita** (2026-11-24, pruvita per puraj
  rekonstruoj): Gradle implicite nomas la projekton laŭ la dosieruja nomo;
  la nomo fluas en la sintezajn nomojn de Kotlin-inline-aliriloj
  (`…$<vojo>_shared_release()`), el tie en `pg_map_hash`/`pg_map_id` —
  kiun R8 enigas en la dekson kiel `r8-map-id-<64 hekso>` — do ĉiu
  dosierujo produktas malsaman `classes.dex` (kaj `assets/dexopt/
  baseline.prof`, kiu entenas la dekso-kontrolsumon). Riparo:
  `rootProject.name = "EsperantoRadio"` en `settings.gradle.kts`
  (PR #203) — NE FORIGU tiun linion kaj NE alinomu la kontrolan dosierujon.
  La konstruo de F-Droid okazas en `/home/vagrant/build/
  dk.nordfalk.esperanto.radio` — do sen la fiksa nomo ĝi neniam kongruus.
- **`META-INF/version-control-info.textproto`**: la APK registras la
  git-revizion de la konstrua komito. Konsekvenco: avero (GitHub-release
  `EsperantoRadio-vX.Y.Z.apk`) kaj la `commit`-kampo de la yml devas
  deveni el **la sama komito** — la averto konstruiĝu ĜUSTE el la komito,
  pri kiu la yml parolas (paŝo en la `eldonado`-skill-o).

## Utilaj ligiloj

- Inclusion Policy: https://f-droid.org/docs/Inclusion_Policy/
- Quick Start Guide: https://f-droid.org/en/docs/Submitting_to_F-Droid_Quick_Start_Guide/
- Build Metadata Reference: https://f-droid.org/docs/Build_Metadata_Reference/
- Anti-Features: https://f-droid.org/en/docs/Anti-Features/
- CONTRIBUTING de fdroiddata: https://gitlab.com/fdroid/fdroiddata/-/blob/master/CONTRIBUTING.md
- RFP-trackero (nedeviga alternativo): https://gitlab.com/fdroid/rfp
- FAQ "kiam aperas mia apo?": https://gitlab.com/fdroid/wiki/-/wikis/FAQ
