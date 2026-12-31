# Ŝanĝoprotokolo (CHANGELOG)

Ĉiuj rimarkindaj, uzantvideblaj ŝanĝoj de EsperantoRadio.

Unu linio po ŝanĝo: konciza priskribo + ligilo al la PR. Sen teknikaj detaloj —
tiuj staras en [`ŜANĜOJ.md`](ŜANĜOJ.md) kaj en la PR-priskriboj.
La versioj sekvas `apoversio` en [`gradle/libs.versions.toml`](gradle/libs.versions.toml);
la formato estas [Keep a Changelog](https://keepachangelog.com/1.1.0/) kun
kategorioj **Aldonita**, **Ŝanĝita**, **Riparita**, **Forigita**, **Sekureco**.

La protokolo komenciĝas ĉe 3.0.0. La historio de la malnova apo (2.x, ĝis
2.0.12f) estas en la git-historio; ĝian finan eldonaĵon markas la etikedo
[`fresxa_versio`](https://github.com/nordfalk/EsperantoRadio/releases/tag/fresxa_versio).


## [Neeldonita]


## [3.3.2] - 2026-12-31

### Aldonita
- Kanala vido: nova langet-strio ebligas rapide ŝanĝi inter kanaloj per klako aŭ svipo; la supra breto restas fiksa, montras la kanal-nomon, kaj klako sur ĝi malfermas faldmenuon por elekti kanalon (https://github.com/nordfalk/EsperantoRadio/pull/274)
- Nova paĝo „Kio novas“ — listigas ĉiujn elsendojn de ĉiuj kanaloj, ankaŭ malnovajn kaj jam aŭskultitajn (https://github.com/nordfalk/EsperantoRadio/pull/265)
- Dum elŝuto la hejma ekrano montras ĝian progreson (titolo, procento, progresoŝovilo) anstataŭ la avertokarto pri detektitaj problemoj; klako malfermas la Elŝutoj-ekranon (https://github.com/nordfalk/EsperantoRadio/pull/257)
- La kanal-superrigardo montras la realan nombron da elsendoj (aŭ „N+“ kiam la preciza nombro ne konatas), kaj la kanala ekrano havas je la fundo la butonon „Ŝarĝu ĉiujn elsendojn“ por elŝuti la plenan arkivon (https://github.com/nordfalk/EsperantoRadio/pull/271)
- 3ZZZ en Esperanto: la arkivo nun enhavas la plenan historion — ĉiuj elsendoj ekde aprilo 2004 (https://github.com/nordfalk/EsperantoRadio/pull/253)
- Nova kanalo: Blinduloj rakontas — blindaj esperantistoj diskutas vivon, sanon, kulturon k.a., ĉefe en Esperanto (https://github.com/nordfalk/EsperantoRadio/pull/263)
- Nova kanalo: Radio Libertaire (Sat Amikaro) — dulingvaj (esperanto/francaj) ĉiusemajnaj elsendoj el Parizo (https://github.com/nordfalk/EsperantoRadio/pull/272)
- Nova kanalo: Videoj de Scivolemo — sciencaj temoj en Esperanto, la sono de la sciencaj videoj de la jutuba kanalo Scivolemo (https://github.com/nordfalk/EsperantoRadio/pull/261)
- La kanalo Scivolemo nun transsaltas la 6-sekundan komencan ĵinglon de siaj elsendoj (https://github.com/nordfalk/EsperantoRadio/pull/273)

### Ŝanĝita
- Vekhorloĝo: nova semajna skemo de la alarm-sugestoj — matena alarmo por ĉiu tago (06:45 labortage, 10:00 semajnfine) kaj peranto ĉiutage je 17:00 (https://github.com/nordfalk/EsperantoRadio/pull/262)
- La supra breto de ĉiu ekrano nun etendiĝas malantaŭ la statusbreton — la malhela strio plej supre malaperas (https://github.com/nordfalk/EsperantoRadio/pull/270)

### Riparita
- La ekrano «Elŝutoj» nun montras la realan progreson dum elŝuto — ne plu frostitan «0 %», kiu poste saltetis rekte al «Preta» (https://github.com/nordfalk/EsperantoRadio/pull/251)
- La arkivoj de «Esp. Magazino Tuluzo», «Varsovia Vento» kaj «Kernpunkto» ne plu estas tranĉitaj — la arkiv-konstruilo nun kolektas ilian plenan historion (https://github.com/nordfalk/EsperantoRadio/pull/255)
- Vekhorloĝo: kiam oni ŝaltas alarmon, la apo petas permeson pri ekzaktaj alarmoj (Android 12+), do la alarmo ekaktivu ĝustatempe kaj la ludado daŭru kiel malfona servo (https://github.com/nordfalk/EsperantoRadio/pull/256)
- La arkivo de «Esperanta Retradio» (peranto) ne plu estas tranĉita — nun haveblas la sonartikoloj ekde februaro 2017 (https://github.com/nordfalk/EsperantoRadio/pull/260)
- La kanalo „Blinduloj rakontas“ denove aperas en la kanal-listo — ĝi erare staris inter la forprenitaj kanaloj kaj estis nevidebla (https://github.com/nordfalk/EsperantoRadio/pull/272)
- Ludi el la kanala ekrano, el «Elŝutoj» kaj el la mini-ludilbreto nun uzas la ludvicon kiel ĉie alie — reprovo kaj pozicia daŭrigo denove funkcias tie (https://github.com/nordfalk/EsperantoRadio/pull/277)
- Sukcesa sed malplena RSS-fluo ne plu anstataŭigas la kaŝitan ne-malplenan elsendo-liston per malplena listo (https://github.com/nordfalk/EsperantoRadio/pull/277)
- La arkiv-servilo nun toleras erarojn de unuopaj kanaloj (ne plu ĉesas la tuta rulo) kaj forigas kadukajn `_plena.xml`-dosierojn (https://github.com/nordfalk/EsperantoRadio/pull/277)
- Grandaj plenaj arkivoj ŝargiĝas pli fluide en la reta apo, kaj tajperaro en la aktualaj novaĵoj estas korektita (https://github.com/nordfalk/EsperantoRadio/pull/276)

### Forigita
- Radio Scienca: la kanalo estas forigita, ĉar ĝia fonto radioscienca.com mortis kaj nun servas ne-Esperantan enhavon sen sono; anstataŭas ĝin la nova kanalo Videoj de Scivolemo (https://github.com/nordfalk/EsperantoRadio/pull/261)


## [3.3.1] - 2026-12-20

### Aldonita
- Eblas aldoni sian propran RSS-fonton per la „+“-butono en „Kanaloj“ aŭ la menuero „Aldoni kanalon“: post elŝuto de la fluo la apo montras redakteblan ekranon kun proponoj pri nomo, priskribo, emblemo kaj fluoj — kaj propraj kanaloj poste havas „redakto“-butonon por korektoj (https://github.com/nordfalk/EsperantoRadio/pull/239)
- Nova kanalo: Bonapineo — Minuto en Esperanto, mallongaj Esperanto-podkastoj de bonapineo.com (https://github.com/nordfalk/EsperantoRadio/pull/237)

### Ŝanĝita
- La sciigoj pri novaj elsendoj grupiĝas laŭ kanalo: la kanala nomo kaj la nombro de novaj elsendoj montriĝas unufoje en faldita grupo anstataŭ ripetiĝi en ĉiu aparta sciigo (https://github.com/nordfalk/EsperantoRadio/pull/234)
- "Kunhavigi kanalon" (nun ĉiam en la supra breto de la kanalo) sendas invitan mesaĝon kun priskribo, hjempaĝo kaj RSS-adreso aŭ tuja elsendo de la kanalo anstataŭ nura RSS-ligilo (https://github.com/nordfalk/EsperantoRadio/pull/240)

### Riparita
- La serĉa kampo ne plu akceptas linisaltojn: post Enter aŭ pastado de pluraj linioj la serĉteksto ne plu malaperas (https://github.com/nordfalk/EsperantoRadio/pull/244)
- Pli da elsendoj ricevas AI-rezumon en la arkiv-servilo — ankaŭ tiuj kun longa priskribo aŭ M4A-aŭdio (ekz. de anchor.fm) (https://github.com/nordfalk/EsperantoRadio/pull/241)
- La arkiv-servilo ne plu re-elŝutas kaj re-pligrandigas la kanal-emblemojn ĉe ĉiu rulo; novaj tro grandaj emblemoj estas aŭtomate malgrandigitaj (maks. 600 px) antaŭ publikigo (https://github.com/nordfalk/EsperantoRadio/pull/245)
- Sciigoj pri novaj elsendoj ne plu aperas dufoje: se la du fonaj kontroloj (7:00/16:00) rulas samtempe, nur unu el ili sciigas (https://github.com/nordfalk/EsperantoRadio/pull/247)


## [3.3.0] - 2026-12-05

### Riparita
- La retversio montras la kanal-emblemojn jam ĉe la unua ŝargo — ili ne plu mankas kelkajn minutojn post malfermo (https://github.com/nordfalk/EsperantoRadio/pull/230)
- La fona ludado ne plu riskas kraŝon ĉe malrapidaj aparatoj: la defenda startForeground de la ludado-servo pleniĝas pli frue kaj ne plu forviŝas la sciigon de aktiva ludado (https://github.com/nordfalk/EsperantoRadio/pull/228)
- La retversio denove uzas la servilan kanal-konfiguron — la kanal-emblemoj ree ŝargeblas sen CORS-eraroj, kaj la apaj novaĵoj montriĝas ankaŭ rete (https://github.com/nordfalk/EsperantoRadio/pull/222)
- Pola Retradio denove montras la plenan historion de la retejo — la arkivo nun enhavas pli ol 1400 elsendojn ekde 2011 (https://github.com/nordfalk/EsperantoRadio/pull/231)
- La kanalo „Universeala Lindo" ricevis emblemon (ĝis nun ĝi aperis senbilda) (https://github.com/nordfalk/EsperantoRadio/pull/217)
- Reta versio: la agordoj (pseŭdonimo, plej ŝatataj, ludpozicioj k.a.) nun konserviĝas en la retumilo kaj transvivas reŝargon de la paĝo (https://github.com/nordfalk/EsperantoRadio/pull/215)
- Remalfermo de elsendo aŭ kanalo montras ĝin mem anstataŭ la postlasitan svipan pozicion de la antaŭa vizito; rotacio kaj restartigo konservas la legitan pozicion; eltirita elsendo aŭ forigita kanalo montras klarigon anstataŭ senfina ŝargado; elŝutita elsendo malfermeblas ankaŭ kiam ĝi malaperis el la fluo (https://github.com/nordfalk/EsperantoRadio/pull/206)

### Aldonita
- Reta versio montras ankaŭ la bildetojn de unuopaj elsendoj — la arkiva servilo nun spegulas ilin samdevene (https://github.com/nordfalk/EsperantoRadio/pull/214)
- Nova kanalo: Panama Radio en Esperanto — novaĵelsendoj pri Panamo de Roberto Peres-Franko (https://github.com/nordfalk/EsperantoRadio/pull/220)
- Signife pli multaj elsendoj havas priskribojn faritajn de AI el la sondosiero — ankaŭ elsendoj kun tre mallonga originala priskribo (https://github.com/nordfalk/EsperantoRadio/pull/218)
- Reta versio funkcias en la retumilo: https://javabog.dk/esperanto-radio/apo/ — kanaloj kaj elsendoj el nia arkiva servilo, sono rekte el la fonto (https://github.com/nordfalk/EsperantoRadio/pull/210)
- Reta versio (beta): musa navigado de la kartaj vicoj kaj listoj — per la radeto kaj per muso-treno (https://github.com/nordfalk/EsperantoRadio/pull/210)
- Reta versio (beta): la reen-butono de la retumilo navigas reen en la apo (kiel sur Android — unue fermante la elfalditan ludilbreton) anstataŭ forlasi ĝin; la langeta titolo kaj ŝarĝekrano sekvas la ekranon; priskriboj elekteblas (https://github.com/nordfalk/EsperantoRadio/pull/216)
- Se haveblas nova versio en Google Play, la ĉefekrano montras indikilon; klako montras la novaĵojn kun butono „Ĝisdatigu“ (https://github.com/nordfalk/EsperantoRadio/pull/204)
- La arkiva fluo de ĉiu kanalo sur la servilo nun limiĝas al la 100 plej novaj elsendoj; la plena listo restas havebla kiel `<slug>_plena.xml` (ekz. `polaretradio_plena.xml`) (https://github.com/nordfalk/EsperantoRadio/pull/231)

### Ŝanĝita
- Reta versio: eraroj kaj protokoloj de la retumilo nun atingas Sentry-n (respektante la privatecan agordon en Agordoj → Privateco) (https://github.com/nordfalk/EsperantoRadio/pull/219)
- Emblemoj de kanaloj venas de nia arkiva servilo (pli rapide kaj ankaŭ uzeblaj en la retumilo) (https://github.com/nordfalk/EsperantoRadio/pull/210)
- „Kio novas“ aŭtomate rulumas al la unua (plej nova) karto kiam venas nova elsendo (https://github.com/nordfalk/EsperantoRadio/pull/205)
- Nehaveblaj ebloj ne plu montriĝas: la vekhorloĝo nur sur Android, elŝutoj nur sur Android kaj Desktop (https://github.com/nordfalk/EsperantoRadio/pull/212)


## [3.2.0] - 2026-11-23

### Aldonita

- Kanalkonfiguro elŝutiĝas de la servilo je ĉiu starto kaj konserviĝas — ŝanĝoj de kanaloj kaj novaĵoj efikas sen ĝisdatigo de la apo (https://github.com/nordfalk/EsperantoRadio/pull/195)
- Radio Frei: elsendoj (TURINGIO INTERNACIA) denove aperas en la apo — nia arkiv-servilo generas la fluon el la HTML-mediatheko de radio-frei.de (https://github.com/nordfalk/EsperantoRadio/pull/194)
- Novaĵ-dialogo de la apo: faldebla sekcio «Pasintaj novaĵoj» plej sube (https://github.com/nordfalk/EsperantoRadio/pull/184)
- Riĉigitaj fluoj de arkiv-servilo (javabog.dk/esperanto-radio/kanaloj) kun priskriboj faritaj de AI; la apo kunfandas ilin kun la originalaj fluoj (novaj elsendoj aperas tuj), kaj se ambaŭ malsukcesas, uzas la kaŝon (https://github.com/nordfalk/EsperantoRadio/pull/180)
- Arkiv-servilo: publika elŝutejo ĉe javabog.dk/esperanto-radio kun riĉigitaj RSS-fluoj (AI-rezultoj por elsendoj sen priskribo) kaj prezentpaĝo de la projekto (https://github.com/nordfalk/EsperantoRadio/pull/177)
- Elsendoj sen propra bildeto (ekz. Varsovia Vento, Pola Retradio, Magazino Tuluzo) ricevas bildeton el la unua bildo de sia priskribo; en la elsendopaĝo tiu bildo ne aperas duoble (https://github.com/nordfalk/EsperantoRadio/pull/171)
- Naviga turkesto: nova ero „Apaj novaĵoj“ — remontras la novaĵ-dialogon de la apo iam ajn (https://github.com/nordfalk/EsperantoRadio/pull/173)
- Vivaj kanaloj montras la nun-ludatan programon (ICY-titolo, ekz. „22 - Programo 24-3-24 RadioStacio FM Esperanto“) en la mini-ludilbreto (https://github.com/nordfalk/EsperantoRadio/pull/166)
- Nova kanalo: Radio FM Esperanto (Kubo) — 24-hora livemitado kaj podkasto el Camagüey (https://github.com/nordfalk/EsperantoRadio/pull/165)
- Nova kanalo: HUMILOPINIE (ManchaPod) — pensaĵoj kaj enaj debatoj; 33 novaj elsendoj (https://github.com/nordfalk/EsperantoRadio/pull/144)
- Naviga tirkesto: nova ero „Proponi kanalon“ — malfermas retpoŝton al la prizorganto kun pretigita plano (https://github.com/nordfalk/EsperantoRadio/pull/144)
- Ok kanaloj (babibejo, iro, fremdulo, Le Monde diplomatique, Pola Retradio, Universala Lindo, 3ZZZ en Esperanto) transsaltas sian ripetan enkondukon; ĉe 3ZZZ la valoro sekvas la historian ŝanĝiĝon de la enkonduko laŭ la elsendo-dato por aŭskultantoj, kiuj jam aŭskultis la kanalon dum la pasinta semajno — novaj aŭkultantoj aŭas la plenan enkondukon (https://github.com/nordfalk/EsperantoRadio/pull/144)
- Kiam la ludilo transsaltas la enkondukon de kanalo, aperas mallonga sciigo; klako klarigas ĝin kaj „Bone“ kaŝas ĝin estonte. Nova agordo „Transsalti enkondukon“ (https://github.com/nordfalk/EsperantoRadio/pull/144)
- Ĉiu uzanto ricevas unikan pseŭdonimon (ekz. „blua suno“) en la protokoloj de la apo, ŝanĝeblan en Agordoj (https://github.com/nordfalk/EsperantoRadio/pull/181)
### Ŝanĝita

- Transsalto de ripetaj enkondukoj: reviziitaj valoroj por 3ZZZ, BabiBEJO, Fremdulo kaj Internacia Afrika Retradio laŭ nova mezurado (30 plej novaj elsendoj po kanalo) — 3ZZZ ne plu transsaltas tro multe ĉe iuj elsendoj, kaj BabiBEJO/Fremdulo nun ĝuste traktas siajn historiajn epokojn (https://github.com/nordfalk/EsperantoRadio/pull/202)
- La arkiv-servilo nun publikiĝas rekte en la radiko https://javabog.dk/esperanto-radio/ (konfiguro kaj kanaloj/ sen „publika/“; prezentpaĝo index.html) (https://github.com/nordfalk/EsperantoRadio/pull/179)
- La publikigita kanalkonfiguro ĉe javabog.dk/esperanto-radio estas nun strikta JSON (sen komentoj); la alarm-sugestoj estas en la sama JSON-formato kiel la alarmoj de la uzanto — po objekto kun id/horo/minuto/ripeto/kanaloSlug (https://github.com/nordfalk/EsperantoRadio/pull/178)
- La eldona APK estas nun kod-minigita (R8) — signife pli malgranda elŝuto: ĉ. 7,5 MB anstataŭ ĉ. 21 MB (https://github.com/nordfalk/EsperantoRadio/pull/175)
- Kanala ekrano: la cip-butonoj montras la verajn retejon kaj retpoŝtadreson anstataŭ la fiksajn tekstojn „Retejo“ kaj „Retpoŝto“ (https://github.com/nordfalk/EsperantoRadio/pull/173)
- Debug-konstruo (alfaversio) montras «EsperαntoRαdio alfa» kiel titolo en la hejmoekrano, por ke oni tuj vidas ke ne temas pri la eldona versio (https://github.com/nordfalk/EsperantoRadio/pull/169)
- En Agordoj aperas la nomo de la git-branĉo post la versio, se la apo estas konstruita el branĉo (ne el master) (https://github.com/nordfalk/EsperantoRadio/pull/172)
- La butono «Venonta» en la ludada sciigo markas la nunan elsendon kiel plene aŭskultita — la apo ne plu revenas al ĝi per resumigo aŭ aŭtomata sekva ludado (https://github.com/nordfalk/EsperantoRadio/pull/193)
- Mini-ludilo: enfoldigite ĝi montras nur la informojn kaj la paŭzan butonon, kaj klako sur la titolo elfaldas ĝin; en la elfaldita stato aperas la enfoldiga sago, kaj la paŭzo- kaj halt-butonoj translokiĝis inter la reen-/antaŭen-butonojn (kaj nur tien), kaj klako sur la titolo navigas al la detaloj; la ludvico-butono translokiĝis al la supra menua linio, kie ĝi videblas nur se la ludvico enhavas elementojn (https://github.com/nordfalk/EsperantoRadio/pull/168)

### Riparita

- La Hejmo-ekrano montras la kaŝitan enhavon signife pli rapide (progresive, kaj la kaŝo estas nun legata kiel jam-parsita JSON anstataŭ re-parsi la krudan RSS) (https://github.com/nordfalk/EsperantoRadio/pull/183)
- Ludado komencita el sciigo aŭ vekhorloĝo ne plu riskas kraŝi la aplikon pro tro granda priskribo trans la sistemo (la ludata fonto en la media-sciigo nun portas nur la necesajn kampojn) (https://github.com/nordfalk/EsperantoRadio/pull/175)
- Kanaloj BabiBEJO kaj Magazino Tuluzo denove montras sian emblemon en la kanala vido; kanaloj sen emblemo montras komencliterojn anstataŭ blankan kampon (https://github.com/nordfalk/EsperantoRadio/pull/174)

## [3.1.1] - 2026-10-31


### Ŝanĝita

- Erar-raportado: en konstruoj el eksteraj vendejoj (F-Droid) ĝi petas vian permeson unue; en la Play-eldono ĝi restas ŝaltita kaj estas malŝaltebla en Agordoj → Privateco (https://github.com/nordfalk/EsperantoRadio/pull/148)
- Serĉo: trovoj estas grupigitaj laŭ graveco — unue kanaltitoloj, poste kanalpriskriboj, poste elsendtitoloj, poste elsendpriskriboj; klako sur trafita kanalo malfermas la kanalon (https://github.com/nordfalk/EsperantoRadio/pull/150)
- Hejmo: la supra breto nun havas serĉo-butonon anstataŭ la elŝuto-butono (elŝutoj restas en la naviga tarkesto); en la elsend-listo la dato aperas maldekstre de la daŭro anstataŭ kiel aparta titolo (https://github.com/nordfalk/EsperantoRadio/pull/150)

### Riparita

- Samtempa ŝargo de la sama kanalo (ekz. malsupren-tiro dum aŭtomata ŝargo aŭ vekhorloĝo dum ekran-ŝargo) ne plu elŝutas la RSS-fluon duoble — malpli da reta trafiko kaj pli rapida ŝargo (https://github.com/nordfalk/EsperantoRadio/pull/147)
- Ekludo komencita per klako sur sciigo ne plu restartas de la komenco dum ekranturno (https://github.com/nordfalk/EsperantoRadio/pull/149)

## [3.1.0] - 2026-10-25

### Aldonita

- La malsupra naviga breto estas anstataŭigita per naviga tirkesto (https://github.com/nordfalk/EsperantoRadio/pull/120)
- Hejmo: klako sur la sekcio-titolo „Kanaloj“ kondukas al la kanala vido (https://github.com/nordfalk/EsperantoRadio/pull/131)
- Vekhorloĝo: la tempo elekteblas per ciferplato en dialogo (kun eblo klavare enigi) kaj la kanalo per kanal-elektilo (https://github.com/nordfalk/EsperantoRadio/pull/114)

### Ŝanĝita

- La mini-ludilbreto restas videbla ankaŭ kiam nenio ludas: ĝi montras la laste vidatan kanalon/elsendon (sekvante svipojn) aŭ la laste ludatan enhavon kun ludi-butono kaj ne ŝanĝas la enhavon je nura navigado — reen-iro al la ĉefekrano ne plu ŝanĝas la montratan elsendon; klako sur la breto ludas la enhavon kiam oni jam estas sur ĝia ekrano — kanalo kun rekta fluo ludas la fluon, podkasta kanalo ludas sian plej novan elsendon (https://github.com/nordfalk/EsperantoRadio/pull/131)
- Plibonigita esperanta lingvaĵo en la tuta apo kaj dokumentaro: pli ĝustaj terminoj kaj frazoj en kanaloj, diagnozo, alarmoj kaj sciigoj (https://github.com/nordfalk/EsperantoRadio/pull/137)
- Sciigoj pri novaj elsendoj ne plu amasiĝas: maksimume 7 samtempe kaj maksimume 3 po kanalo — kiam la limoj atingiĝas, la plej malnovaj sciigoj malaperas (https://github.com/nordfalk/EsperantoRadio/pull/130)
- Dekstra tro-tiro sur la horizontalaj vicoj de la ĉefekrano (kiam la vico ne povas ruli pli reen) malfermas la navigan tirkeston — ĝi sekvas la fingron kaj solviĝas kiel la normala tirkesto-gesto (https://github.com/nordfalk/EsperantoRadio/pull/131)
- Pli fluida navigado: langet-ŝanĝoj transiras per fado kaj detalaj ekranoj glitas horizontale — ankaŭ sur komputilo kaj retumilo, kie antaŭe ekranŝanĝo estis tute senmovigita (https://github.com/nordfalk/EsperantoRadio/pull/116)
- Unueca navigado sur flankaj ekranoj: Elŝutoj, Ludvico kaj Diagnozo estas nun tutekranoj sen suba naviga breto, same kiel Agordoj kaj Alarmoj (https://github.com/nordfalk/EsperantoRadio/pull/116)
- Ripeta klako (ekz. sur la mini-ludilbreto) ne plu povas malfermi du identajn ekranojn super unu la alia (https://github.com/nordfalk/EsperantoRadio/pull/116)
- Vekhorloĝo: la alarmoj ne plu montras fiksigitajn etikedojn (ekz. "Muzaiko semajnfine") kiuj ne kongruis kun la enhavo — la priskriba teksto nun generiĝas el la agordo de la alarmo (kanalo + ripetotagoj) (https://github.com/nordfalk/EsperantoRadio/pull/114)
- Debug-konstruoj, komputilaj ruladoj (desktop) kaj emuliloj ne plu sendas ion ajn al la erar-monitorado — nur veraj uzantoj de la eldonitaj versioj (https://github.com/nordfalk/EsperantoRadio/pull/109)
- La protokola kvoto montriĝis ne-problema: "detala protokolado" estas nun defaŭlte ŝaltita, do ankaŭ la ordinaraj protokoloj (navigado, klakoj) denove sendiĝas; malŝaltebla en Agordoj → Privateco (https://github.com/nordfalk/EsperantoRadio/pull/109)
- Erar-monitorado: eraroj estas duone specimenataj kaj atendantaj fiaskoj (reto, ludado, elŝuto) ne plu kalkuliĝas kiel eraroj — la preskaŭ elĉerpita monata eraroj-kvoto estas tiele protektata (https://github.com/nordfalk/EsperantoRadio/pull/109)

### Riparita

- Kaŝita averto-karto (ekz. "Bateri-optimumado estas ŝaltita") ne plu reaperas post ĉiu relanĉo de la apo (https://github.com/nordfalk/EsperantoRadio/pull/132)
- La kanal- kaj elsendolistoj ne plu reŝargiĝas je ĉiu ekran-vizito — ŝargadoj dedupliĝas, havas 5-minutan aĝ-limon, kaj la ŝarĝindikilo aperas nur kiam efektive ŝargiĝas (https://github.com/nordfalk/EsperantoRadio/pull/129)
- La apo ne plu kraŝas pro manko de memoro kiam kanal-fluo redonas tro grandan aŭ misdirektitan respondon (ekz. son-dosieron anstataŭ RSS-fluo) — la legado estas limigata al 1 MB (https://github.com/nordfalk/EsperantoRadio/pull/128)
- Malofte la apo tute kraŝis, kiam Android restartigis la fonan ludado-servon sen aktiva ludado (ekz. post kiam la sistemo liberigis memoron) (https://github.com/nordfalk/EsperantoRadio/pull/124)
- La alarma sciigo (daŭra dum la alarmo sonas) estas nun nuligata kiam la ludado haltiĝas aŭ finiĝas — antaŭe ĝi restis en la ombrumo por ĉiam
- La rezerva alarm-sono (kiam la kanalo ne disponeblas) estas nun haltigebla per "Halti" aŭ per tuŝo de la sciigo kaj mem ĉesas post 5 minutoj — antaŭe ĝi sonis senfine

## [3.0.3] - 2026-10-12

### Aldonita

- Vekhorloĝo: se ĉiuj elsendoj de la kanalo estas jam aŭskultitaj, la alarmo nun reludas la plej novan sane ludeblan anstataŭ eble eraran elsendon (https://github.com/nordfalk/EsperantoRadio/pull/95)
- La averto pri detektitaj problemoj sur la ĉefekrano havas "x"-butonon por kaŝi ĝin; ĝi kondukas al la agordoj, kie la averto ĉiam restas videbla ĉe "Diagnozo". Kiam nova problemo aperas, la averto reaperas sur la ĉefekrano (https://github.com/nordfalk/EsperantoRadio/pull/105)
- Novaĵoj: kiel en la malnova apo, grava sciigo pri la apo (ekz. versio-anonco aŭ ke kanalo ne funkcias) montriĝas kiel dialogo unufoje kiam ĝi ŝanĝiĝas (https://github.com/nordfalk/EsperantoRadio/pull/106)
- Nova agordo "Ŝaltu detalan protokoladon" (Agordoj → Privateco): defaŭlte nur eraroj kaj gravaj eventoj (malfermo de la apo, ekludo de elsendo, vekiĝo) sendiĝas al la erar-monitorado; ŝaltu por sendi ankaŭ la ceterajn protokolajn informojn (https://github.com/nordfalk/EsperantoRadio/pull/107)

### Ŝanĝita

- Novaj ekranfotoj kaj priskribo por Google Play: 8 ekranfotoj el la nova apo (anstataŭ 3 malnovaj) kaj tute nova priskribo kun listo de ĉiuj 27 kanaloj (https://github.com/nordfalk/EsperantoRadio/pull/108)
- Vekhorloĝo: la permesoj `SCHEDULE_EXACT_ALARM`, `USE_EXACT_ALARM` kaj `USE_FULL_SCREEN_INTENT` estas forigitaj (laŭ postulo de Google Play). Sur Android 12+ alarmoj povas malfrui ĝis 10 minutoj kaj la ekrano ne vekiĝas aŭtomate — la sono ĉiam ludas. Sur Android 11 kaj sube ĉio funkcias same kiel antaŭe.

### Riparita

- La vekhorloĝo nun ludas tuj je la ĝusta tempo ankaŭ kiam la telefono dormas kun malŝaltita ekrano — antaŭe ĝi atentis ĝis vi mem vekis la telefonon (https://github.com/nordfalk/EsperantoRadio/pull/94)
- Ne plu perdiĝas jam elŝutita kanal-enhavo kiam la servilo respondas per eraro-paĝo aŭ kaptiva portalo (https://github.com/nordfalk/EsperantoRadio/pull/89)
- La sciigoj pri novaj elsendoj nun funkcias ankaŭ kiam la apo estas fermita (la fonprocezo antaŭe havis neniun kuntekston) (https://github.com/nordfalk/EsperantoRadio/pull/89)
- Sur Android la ludado ne plu povas rekomenciĝi per si mem post kiam oni premis "Halti" (https://github.com/nordfalk/EsperantoRadio/pull/89)
- Klako sur ero en la ludvico nun malfermas la elsendon (antaŭe la klako faris nenion) (https://github.com/nordfalk/EsperantoRadio/pull/89)
- Alarmo-sugestoj montras ĝustajn supersignojn (ĥ, Ŝ, Ŭ ktp.) (https://github.com/nordfalk/EsperantoRadio/pull/89)
- Kanaloj kun plej-malnovaj-unue fluoj (ekz. Internacia Retradio) montras la plej novajn elsendojn supre kaj aŭtoludas en la ĝusta direkto (https://github.com/nordfalk/EsperantoRadio/pull/89)
- Triligitaj elŝutoj ne plu estas konservataj kiel "pretaj"; partaj dosieroj estas forigataj post eraro, paŭzo kaj restarto (https://github.com/nordfalk/EsperantoRadio/pull/89)
- La fona aŭtoludo ne plu povas erare marki la sekvan elsendon "fininta" kiam la servo kaj la ludilo ambaŭ raportas la saman finon (https://github.com/nordfalk/EsperantoRadio/pull/89)
- Priskriboj de Varsovia Vento estas sen reklamaj alineoj kaj enkonstruitaj son-ludiloj (kun la vera enhavo nedifektita) (https://github.com/nordfalk/EsperantoRadio/pull/91)
- Vinilkosmon montras la verajn titolojn de la elsendoj kaj priskribojn sen la "has posted"-alineo (https://github.com/nordfalk/EsperantoRadio/pull/91)
- Elsendoj kun sono nur en la priskribo (aŭ ĉe video-gastigantoj kiel YouTube) ne plu rompas la kanalan liston (https://github.com/nordfalk/EsperantoRadio/pull/91)
- Sur la reto (web) la progreso-linio moviĝas dum ludado kaj la pozicio ĝuste konserviĝas (https://github.com/nordfalk/EsperantoRadio/pull/92)
- Sur la komputilo (desktop) daŭrigi post paŭzo ne rekomencigas la pozicion de nul (https://github.com/nordfalk/EsperantoRadio/pull/92)
- Vekhorloĝo sonas ankaŭ kiam la sistemo blokas la lanĉon de la aplikaĵo (plenekrana sciigo + sistema son-retrofalo) (https://github.com/nordfalk/EsperantoRadio/pull/92)
- La serĉo ne plu retropasas malnovajn rezultojn kaj toleras erarojn; la serĉteksto kaj la alarmo-redaktilo plu restas post ekranturno
- Alarmo-minuto kaj -horo malfermas ciferecan klavaron

### Sekureco

- HTTP (klara teksto) estas nun permesata nur por la heredaĵaj gastigantoj kiuj bezonas ĝin — ne por la tuta trafiko (https://github.com/nordfalk/EsperantoRadio/pull/89)
- Fluo- kaj bildligiloj el la radi-fluoj estas kontrolataj: nur http/https estas ludebla (ne ekz. file://) (https://github.com/nordfalk/EsperantoRadio/pull/89)
- Falsitaj sciigo-intencoj de aliaj aplikoj estas rifuzataj (privata po-instala kodo) (https://github.com/nordfalk/EsperantoRadio/pull/89)
- Ligiloj en la elsendo-priskriboj malfermiĝas ekstere, ne ene de la priskribo-vido; danĝeraj skemoj (intent://, data:, javascript:) estas forigitaj (https://github.com/nordfalk/EsperantoRadio/pull/89)

### Aldonita

- 7 novaj podkastaj kanaloj: Fremdulo 3, Usone Persone, Ne Parolu pri Esperanto, Radikala tenero, Esperanto Stories, Le Monde diplomatique en Esperanto kaj Rakonta Tempo (https://github.com/nordfalk/EsperantoRadio/pull/83)
- 2 pliaj kanaloj: Internacia Retradio (IRo) kaj Esp. Magazino Tuluzo (https://github.com/nordfalk/EsperantoRadio/pull/86)
- La ludilbreto kolapsas per reen-butono aŭ klako ekstere, kaj sekvas la navigadon kiam nenio ludas — montras la nunan kanalon/elsendon kun ludi-butono (https://github.com/nordfalk/EsperantoRadio/pull/87)
- Mallongaj priskriboj de ĉiuj kanaloj videblaj en la kanalaro kaj en la kanala paĝo (https://github.com/nordfalk/EsperantoRadio/pull/88)
- Luditaj elsendoj malaperas de "Kio novas" kaj aperas en "Lastatempe ludata" nur kiam la ludado vere ekis; la nune ludata karto restas en "Kio novas" (https://github.com/nordfalk/EsperantoRadio/pull/85)
- "Kio novas" montras maksimume 5 elsendojn po kanalo por lasi spacon al aliaj (https://github.com/nordfalk/EsperantoRadio/pull/85)
- Varsovia Vento kaj Kernpunkto estas defaŭlte ŝatataj (sciigoj pri novaj elsendoj) (https://github.com/nordfalk/EsperantoRadio/pull/85)

## [3.0.2] - 2026-10-08

### Aldonita

- Elfaldebla ludilbreto, ŝovebla progresoŝovilo, reen-/antaŭen-butonoj kaj laŭteco-regilo, kiel en la malnova apo (https://github.com/nordfalk/EsperantoRadio/pull/77)
- Nova diagnoza ekrano (Agordoj → Sistemo → Diagnozo) kontrolas la aparaton por oftaj problemoj (bateri-optimumigo, sciigpermeso, ekzaktaj alarmoj, DNS) kaj gvidas al la ĝustaj sistem-agordoj (https://github.com/nordfalk/EsperantoRadio/pull/79)
- Avertosigno pri detektitaj problemoj aperas sur la ĉefekrano kaj kondukas rekte al la diagnozo (https://github.com/nordfalk/EsperantoRadio/pull/79)

### Ŝanĝita

- Elsendoj ne rezignas tuj kiam arkiva servilo eraras (HTTP 5xx): la ludvico reprovas anstataŭ salti al la sekva (https://github.com/nordfalk/EsperantoRadio/pull/76)
- Frontpaĝo: la kanala vico montras unue la aktivajn kanalojn (kun elsendoj dum la pasinta jaro), poste dividilon "Arkivo" kaj la kanalojn kies lasta elsendo estas pli aĝa ol unu jaro; la flava markilo ĉiam montras la aĝon de la elsendo — sur kanaloj tiun de la plej nova elsendo, neniam la ludprogreson (https://github.com/nordfalk/EsperantoRadio/pull/78)
- Aŭtomata daŭrigo al la sekva elsendo funkcias ankaŭ kiam la apo estas en la fono (la servo mem lanĉas la sekvan elsendon) (https://github.com/nordfalk/EsperantoRadio/pull/79)

## [3.0.1] - 2026-09-26

### Aldonita

- La versio de la apo nun estas videbla en la agordoj (https://github.com/nordfalk/EsperantoRadio/pull/74)
- Eksponenta reprovo: pasemaj ludo-eraroj reproviĝas aŭtomate (ĝis 10 fojojn) (https://github.com/nordfalk/EsperantoRadio/pull/68)
- Malsupren-tiro por refreŝigi sur Hejmo, Kanaloj kaj kanalvido (https://github.com/nordfalk/EsperantoRadio/pull/69)
- Vekhorloĝo ludas la plej freŝan neaŭskultitan podkaston de la kanalo, ne nur la rektsendon (https://github.com/nordfalk/EsperantoRadio/pull/68)
- Funkcianta retumila versio de la apo (wasmJs) (https://github.com/nordfalk/EsperantoRadio/pull/71)
- Averto kun "Permesi"-butono kiam mankas la permeso por ekzaktaj alarmoj (https://github.com/nordfalk/EsperantoRadio/pull/70)

### Riparita

- "Malapero de aktoro Benda (3/3)" kaj 6 pluaj Esperanta Retradio-elsendoj ne ludeblis: la apo divenis la dosiernomon ĉe archive.org anstataŭ demandi (https://github.com/nordfalk/EsperantoRadio/pull/75)
- La mini-ludilbreto malaperis post rekreo de la aktiveco, kaj nova ludado silente ne funkciis (https://github.com/nordfalk/EsperantoRadio/pull/68)
- La "Ludi"-butono en sciigoj pri novaj elsendoj neniam funkciis (kraŝis) (https://github.com/nordfalk/EsperantoRadio/pull/68)
- La tuja elsendfluo de Muzaiko ne ludis sur Android (https://github.com/nordfalk/EsperantoRadio/pull/68)
- Sen la permeso por ekzaktaj alarmoj, alarmoj tute ne ekigis — nun maksimume 10 minutojn malfrue (https://github.com/nordfalk/EsperantoRadio/pull/70)
- La alarmo-redaktilo perdis la etikedon de la alarmo ĉe konservado (https://github.com/nordfalk/EsperantoRadio/pull/70)
- Unufoja alarmo restis ŝaltita post ekigo kaj re-ekigis la sekvan tagon (https://github.com/nordfalk/EsperantoRadio/pull/70)
- Unu mortinta kanal-fluo blokis la ŝargadon de ĉiuj aliaj kanaloj (https://github.com/nordfalk/EsperantoRadio/pull/71)

## [3.0.0] - 2026-09-21

Kompleta reverko: la nova plursistema Compose-apo anstataŭigas la malnovan
DR-Radio-derivitan Android-aplon (2.x).

### Aldonita

- Nova plursistema apo: Android kaj Desktop el komuna KMP-kodo, pretas por Web kaj iOS
- Kanalaro kun 26 radiaj/podkastaj fontoj, kun emblemoj
- Kanalvido kaj elsendodetalo kun horizontala svipo kaj riĉa HTML-vidigo
- Ludado de rektsendoj kaj podkastoj, kun "Daŭrigi de X:XX"
- Ludvico kun aŭtomata sekva-ludado kaj "Lastatempe ludata"
- Elŝutoj kun eksterreta ludado
- Vekhorloĝo kun ripetantaj alarmoj kaj sugestoj
- Sciigoj pri novaj elsendoj de ŝatataj kanaloj
- Serĉo, plejŝatataj kanaloj kaj agordoj
- Erarmonitorado per Sentry.io

### Forigita

- La malnova apo (2.x) — anstataŭigita de la KMP-apo; la kodo restas en `malnova/` por referenco

<!--
Kompar-ligoj por Keep a Changelog. kiam vi eldonas version, aldonu:
[X.Y.Z]: https://github.com/nordfalk/EsperantoRadio/compare/vANTAŬA...vX.Y.Z
Post kiam la etikedo v3.0.0 estos kreita sur la eldona komito 294834b,
anstataŭigu la haketaĵon per la etikedo:
-->
[3.3.2]: https://github.com/nordfalk/EsperantoRadio/compare/v3.3.1...v3.3.2
[3.3.1]: https://github.com/nordfalk/EsperantoRadio/compare/v3.3.0...v3.3.1
[3.3.0]: https://github.com/nordfalk/EsperantoRadio/compare/v3.2.0...v3.3.0
[3.2.0]: https://github.com/nordfalk/EsperantoRadio/compare/v3.1.1...v3.2.0
[3.1.1]: https://github.com/nordfalk/EsperantoRadio/compare/v3.1.0...v3.1.1
[3.1.0]: https://github.com/nordfalk/EsperantoRadio/compare/v3.0.3...v3.1.0
[3.0.3]: https://github.com/nordfalk/EsperantoRadio/compare/v3.0.2...v3.0.3
[3.0.2]: https://github.com/nordfalk/EsperantoRadio/compare/v3.0.1...v3.0.2
[3.0.1]: https://github.com/nordfalk/EsperantoRadio/compare/294834b...v3.0.1
[3.0.0]: https://github.com/nordfalk/EsperantoRadio/compare/fresxa_versio...294834b
