package dk.nordfalk.esperanto

import dk.nordfalk.esperanto.data.config.KanalAgordoLeganto
import dk.nordfalk.esperanto.data.config.kreuDeforanElŝutilon
import dk.nordfalk.esperanto.data.config.leguAgordonKunRezervo
import dk.nordfalk.esperanto.data.config.leguPakititanKanalkonfiguron
import dk.nordfalk.esperanto.data.parser.RssParsilo
import dk.nordfalk.esperanto.data.repository.AgordojDeponejoImpl
import dk.nordfalk.esperanto.data.repository.ArchiveOrgDosiernomoKaŝo
import dk.nordfalk.esperanto.data.repository.ElsendoDeponejoImpl
import dk.nordfalk.esperanto.data.repository.ApajNovaĵojDeponejo
import dk.nordfalk.esperanto.data.repository.KanaloDeponejoImpl
import dk.nordfalk.esperanto.data.repository.PersistaAlarmoDeponejo
import dk.nordfalk.esperanto.data.repository.PersistaPlejŝatatajDeponejo
import dk.nordfalk.esperanto.data.repository.PersistaLudatojDeponejo
import dk.nordfalk.esperanto.data.repository.PersistaProprajFontojDeponejo
import dk.nordfalk.esperanto.data.repository.SerĉoDeponejoImpl
import dk.nordfalk.esperanto.data.repository.SettingsKeys
import dk.nordfalk.esperanto.data.repository.kreuAlarmoSkedilo
import dk.nordfalk.esperanto.data.repository.kreuElŝutDeponejo
import dk.nordfalk.esperanto.domain.DiagnozoRegilo
import dk.nordfalk.esperanto.domain.ĉuNovaVersio
import dk.nordfalk.esperanto.domain.kreuDiagnozoRegilon
import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.domain.model.ElŝutStato
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.domain.model.koercita
import dk.nordfalk.esperanto.domain.player.LudiloRegilo
import dk.nordfalk.esperanto.domain.player.LudvicoRegilo
import dk.nordfalk.esperanto.domain.player.elektuAlarmElsendon
import dk.nordfalk.esperanto.domain.repository.ElŝutDeponejo
import dk.nordfalk.esperanto.domain.repository.ProprajFontojDeponejo
import dk.nordfalk.esperanto.ui.HejmoViewModel
import dk.nordfalk.esperanto.ui.KanalaroViewModel
import dk.nordfalk.esperanto.ui.KanaloViewModel
import dk.nordfalk.esperanto.ui.Platformo
import dk.nordfalk.esperanto.ui.platformo
import com.russhwolf.settings.Settings
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import dk.nordfalk.esperanto.data.repository.httpMotoro
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * Proceznivela unuopulo por deponejoj kaj ViewModel-oj.
 * Pluvivas dum la tuta procezo-vivdaŭro — je Activity-rekreo (ekranturno),
 * la ekzistantaj instancoj estas reuzataj anstataŭ krei novajn.
 */
object AppStato {
    /**
     * Ĉu la apo ruliĝas en evolua medio (debug-konstruo aŭ emulilo sur
     * Android; Desktop kaj Web ĉiam). La platforma enirpunkto ŝaltas ĝin
     * ĉe starto, antaŭ la unua kunmetaĵo. En evolua medio la
     * "Apaj novaĵoj"-dialogo ne montriĝas — ĝi aperus ĉe ĉiu freŝa
     * instalaĵo (agordoj malaperas) kaj ĝenus dum programado;
     * - la DEFORA kanalkonfiguro tute ne uziĝas (nek la persistigita kopio
     *   ĉe starto, nek la refreŝigo — [leguAgordonKunRezervo]): la paktita
     *   konfiguro venkas, por ke ŝanĝoj el la Git-branĉo tuj testiĝu sen
     *   rsync al la servilo. La retumilo agordas la flagon nur por LOKAJ
     *   ruloj (localhost, la evoluiga servilo); la publikigita retversio
     *   havas ĝin falsa — ĝi bezonas la servilajn spegulitajn emblemojn
     *   (CORS-bloko de la paktitaj emblemo-URL-oj, malkovrite 2026-11-26).
     */
    var estasEvoluaMedio: Boolean = false

    /**
     * Ĉu temas pri debug-konstruo (alfaversio). La Android-enirpunkto ŝaltas
     * ĝin laŭ FLAG_DEBUGGABLE; Desktop kaj Web lasas `false`. Debug-konstruo
     * montras la titolon «EsperαntoRαdio alfa» en la hejmoekrano.
     */
    var estasAlfaKonstruo: Boolean = false

    /**
     * Antaŭakirita defora kanalkonfiguro (kruda teksto) — nur la retversio
     * (produktada rulo): la wasmJs-enirpunkto elŝutas ĝin ANTAŬ la unua
     * komponado (`antaŭakiruDeforanKonfiguron`), por ke la unua ekrano jam havu
     * la samdevenajn spegulitajn emblemo-URL-ojn anstataŭ la CORS-blokatajn
     * paktitajn. [inicialigu] konsumas kaj nuligas ĝin; ĉiuj aliaj platformoj
     * lasas ĝin null (nenia efiko).
     */
    var antaŭakiritaKanalkonfiguro: String? = null

    /**
     * Nomo de la git-branĉo, el kiu la apo estis konstruita (`null` ĉe master
     * kaj ekster Android). Montriĝas en Agordoj post la versio, por ke oni
     * vidas el kiu branĉo venas la konstruo.
     */
    var branĉoNomo: String? = null

    /**
     * Instalaĵo-specifa defaŭlto de la erar-raportado (PR #148/C50; la
     * instal-fontan variaĵon vidu [erarRaportadaDefaŭltoLaŭInstalanto],
     * 2026-11-24 — decido de la posedanto: **nur konataj ne-F-Droid-kanaloj
     * estas opt-out; F-Droid kaj ĉio nekonata estas opt-in**):
     * - instalaĵo el konata ne-F-Droid-kanalo (Google Play, la sistema
     *   surŝutilo): `true` — la apo raportas defaŭlte (sen demando;
     *   malŝaltebla en Agordoj → Privateco);
     * - instalaĵo el la F-Droid-kliento (`org.fdroid.*`) aŭ NEKONATA
     *   instala fonto: `false` — opt-in per unufoja konsento-demando
     *   (F-Droid-kontraŭeco "Tracking" alie).
     * ATENTU: la distingo NE plu okazas per la subskriba atestilo — per
     * reprodukteblaj konstruoj F-Droid distribuas APK-on kun NIA atestilo
     * (RB, `Binaries`/`AllowedAPKSigningKeys`, MR !55129). La platforma
     * enirpunkto ŝaltas ĝin ĉe starto rultempe el la instal-fonto de la
     * pako (Android: `leguInstalanto()` en `EsperantoRadioAplikaĵo` — ne
     * BuildConfig, kiu malebligus reprodukteblan konstruon; Desktop/Web
     * lasas `false`).
     */
    var erarRaportadoDefaŭlta: Boolean = false

    var httpKliento: HttpClient? = null
        private set
    var kanaloDeponejo: KanaloDeponejoImpl? = null
        private set
    /** La propraj (uzant-aldonitaj) RSS-fontoj — kunfandiĝas kun la konfiguroj kanaloj en [kanaloDeponejo]. */
    var proprajFontojDeponejo: ProprajFontojDeponejo? = null
        private set
    var elsendoDeponejo: ElsendoDeponejoImpl? = null
        private set
    var kanalaroViewModel: KanalaroViewModel? = null
        private set
    var hejmoViewModel: HejmoViewModel? = null
        private set
    var plejŝatatajDeponejo: PersistaPlejŝatatajDeponejo? = null
        private set
    var serĉoDeponejo: SerĉoDeponejoImpl? = null
        private set
    var elŝutDeponejo: ElŝutDeponejo? = null
        private set
    var alarmoDeponejo: PersistaAlarmoDeponejo? = null
        private set
    var ludatojDeponejo: PersistaLudatojDeponejo? = null
        private set
    var ludvicoRegilo: LudvicoRegilo? = null
        private set
    var diagnozoRegilo: DiagnozoRegilo? = null
        private set
    var apajNovaĵojDeponejo: ApajNovaĵojDeponejo? = null
        private set

    /** Retpoŝto de la prizorganto (el la agordo) — celo de „Proponi kanalon“. */
    var prizorgantaRetpoŝto: String = "jacob.nordfalk@proton.me"   // restaŭvaloro, se la agordo mankas la kampon
        private set

    /**
     * Versio havebla en la konfiguro (`aktualaVersio`), se ĝi estas pli nova ol
     * la instalita apo (FAROTA C61a) — la ĉefekrano montras tiam
     * ĝisdatigo-indikilon. Nur sur Android (la sola platformo kun Google Play);
     * `null` alie.
     */
    private val _novaVersio = MutableStateFlow<String?>(null)
    val novaVersio: StateFlow<String?> = _novaVersio.asStateFlow()

    /** KanaloViewModel-oj, ŝlositaj laŭ slug. */
    val kanaloViewModelj = mutableMapOf<String, KanaloViewModel>()

    fun inicialigita(): Boolean = httpKliento != null

    /**
     * Versio-kontrolo el la konfiguro (FAROTA C61a): se `aktualaVersio` estas pli
     * nova ol la instalita apo, ludigas la ĝisdatigo-indikilon (nur Android —
     * la sola platformo kun aldonaĵo-vendejo). La valoro malaperas mem kiam la
     * uzanto ĝisdatigas la apopaakon.
     */
    private fun ĝisdatiguNovaVersion(aktualaVersio: String?) {
        _novaVersio.value =
            if (platformo == Platformo.ANDROIDO && aktualaVersio != null && ĉuNovaVersio(ApoVersio.VERSION, aktualaVersio)) aktualaVersio
            else null
    }

    /**
     * Trovas la elsendon kiun alarmo ludu por podkasta kanalo (komuna por la
     * alarmo-ricevilo kaj la ĉefaktivon). Provas laŭvice:
     * reton (freŝa RSS), diskan kaŝmemoron, kaj elŝutitajn elsendojn — ĉar ĉe vekiĝo
     * la reto ofte ankoraŭ ne pretas. Poste elektas per [elektuAlarmElsendon].
     *
     * Revenas null se AppStato ne estas inicialigita aŭ neniu elsendo troveblas.
     */
    suspend fun trovuAlarmElsendon(kanalo: Kanalo): Elsendo? {
        val elsendoDeponejo = elsendoDeponejo
            ?: return null.also { logw("AppStato", "Ne inicialigita — ne povas trovi elsendon por alarmo") }
        // (Ĉe malplena reta rezulto la gardo en elŝutuKajParsu mem antaŭlegas la diskkaŝon
        // kaj rifuzas la malplenan fluon — 2026-12-31, CodeRabbit PR #277.)
        val elsendoj = elsendoDeponejo.ŝargiElsendojn(kanalo, fortoRefresigi = true)
            .ifEmpty { elsendoDeponejo.leguKaŝitajnElsendojn(kanalo, senRetaMetadatumado = true) ?: emptyList() }
            .ifEmpty {
                elŝutDeponejo?.observiElŝutojn()?.value?.values
                    ?.filter { it.elsendo.kanaloSlug == kanalo.slug && it.stato is ElŝutStato.Preta }
                    ?.map { it.elsendo } ?: emptyList()
            }
        val ludatoj = ludatojDeponejo?.observiLudatojn()?.value ?: emptyMap()
        return elektuAlarmElsendon(elsendoj, ludatoj)
    }

    /**
     * Intence raportas statistikan "eraron" (do erar-eventon kun geo el la IP
     * ĉe Sentry) por landa statistiko — maks. unufoje tage po uzanto.
     * NE vera eraro; konsumas la erar-kvoton (po ~1 evento/uzanto/tago).
     */
    private fun raportuGeoStatistikon(settings: Settings) {
        try {
            val nun = kotlin.time.Clock.System.now().toEpochMilliseconds()
            val lasta = settings.getLong(SettingsKeys.LASTA_GEO_STATISTIKO, 0L)
            if (lasta != 0L && nun - lasta < 24L * 60 * 60 * 1000) return
            settings.putLong(SettingsKeys.LASTA_GEO_STATISTIKO, nun)
            loge(
                "Statistiko",
                "Geo-statistiko (intence raportita por lando-statistiko, ne vera eraro)",
                Exception("geo-statistiko")
            )
        } catch (e: Throwable) {
            logw("Statistiko", "Geo-statistiko fiaskis", e)
        }
    }

    /**
     * Kreas ĉiujn deponejojn kaj ViewModel-ojn. Idempotenta — se jam inicialigita, faras nenion.
     *
     * @param ludilo la ludilo-regilo (platform-specifa, transdonita de la enirpunkto)
     * @param settings platform-specifaj agordoj (SharedPreferences / Preferences)
     * @param agordojDeponejo la agordoj-deponejo (necesas por aŭtomataDaŭrigo-fluo)
     */
    fun inicialigu(
        ludilo: LudiloRegilo,
        settings: Settings,
        agordojDeponejo: AgordojDeponejoImpl,
    ) {
        if (httpKliento != null) return

        logGrava("AppStato", "Apo malfermita (versio ${ApoVersio.VERSION})")
        metrikaCount("malfermo", 1.0, mapOf("versio" to ApoVersio.VERSION))
        raportuGeoStatistikon(settings)
        logi("AppStato", "Inicialigas deponejojn kaj ViewModel-ojn")

        httpKliento = HttpClient(httpMotoro) {
            install(Logging) { level = LogLevel.INFO }
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            install(HttpTimeout) {
                requestTimeoutMillis = 30_000
                connectTimeoutMillis = 10_000
                // (PR #93) sen tio servilo kiu akceptas kaj poste silentegas povas
                // teni la peton viva pli longe ol la dezirata limo
                socketTimeoutMillis = 30_000
            }
        }

        val leganto = KanalAgordoLeganto()
        // Kiel «grunddata» en la malnova apo: unue la persistigita defora konfiguro
        // el la diska kaŝmemoro, rezerve la paktita risurco (vidu leguAgordonKunRezervo).
        // Nur la retversio havas antaŭakiritan servilan version (vidu ĝian KDoc):
        // ĝi venkas kaj konsumiĝas ĉi tie.
        val antaŭakirita = antaŭakiritaKanalkonfiguro
        antaŭakiritaKanalkonfiguro = null
        val agordo = leguAgordonKunRezervo(leganto, ::leguPakititanKanalkonfiguron, antaŭakirita = antaŭakirita)

        // Propraj RSS-fontoj de la uzanto — kreataj ANTAŬ la kanalo-deponejo, ĉar
        // tiu kunfandas ilin kun la konfiguroj kanaloj (ankaŭ post defora refreŝigo)
        val deponejoDeProprajFontoj = PersistaProprajFontojDeponejo(settings)
        proprajFontojDeponejo = deponejoDeProprajFontoj

        val deponejoDeKanaloj = KanaloDeponejoImpl(
            leganto = leganto,
            komencaAgordo = agordo,
            elŝutuDefore = kreuDeforanElŝutilon(httpKliento!!),
            proprajFontoj = deponejoDeProprajFontoj,
            alFreŝaAgordo = { freŝa ->
                // Derivaĵoj de la konfiguro, ĝisdatigeblaj meze de la seanco.
                // (arkivoBazoUrl kaj alarm-sugestoj restas de la starto-valoro —
                // ili dependas de deponejoj, kiuj ne estas rekreieblaj vive.)
                apajNovaĵojDeponejo?.ĝisdatigu(freŝa.android?.apajNovaĵoj, freŝa.android?.apajNovaĵojPasintaj)
                freŝa.android?.prizorgantaRetpoŝto?.let { prizorgantaRetpoŝto = it }
                ĝisdatiguNovaVersion(freŝa.android?.aktualaVersio)
            },
        )
        kanaloDeponejo = deponejoDeKanaloj

        elsendoDeponejo = ElsendoDeponejoImpl(
            httpKliento!!,
            RssParsilo(ArchiveOrgDosiernomoKaŝo(settings)),
            arkivoBazoUrl = agordo.arkivoBazoUrl,
            uzuOriginajnFluojn = platformo != Platformo.RETUMILO,
        )

        kanalaroViewModel = KanalaroViewModel(kanaloDeponejo!!, elsendoDeponejo!!)

        val defaŭltajŜatataj = agordo.kanaloj
            .filter { it.defaŭltŜatata }
            .map { it.kodo }
            .toSet()
        plejŝatatajDeponejo = PersistaPlejŝatatajDeponejo(settings, defaŭltajŜatataj)

        serĉoDeponejo = SerĉoDeponejoImpl(elsendoDeponejo!!, kanaloDeponejo!!)

        elŝutDeponejo = kreuElŝutDeponejo(httpKliento!!)

        // (PR #95, A4) koercu ekstervalorajn horo/minuto/ripeto — malbona kampo en la agordo
        // ne rajtas kraŝi la skedadon
        val sugestoj = (agordo.sugestoj_por_alarmoj ?: emptyList()).map { it.koercita() }
        alarmoDeponejo = PersistaAlarmoDeponejo(settings, sugestoj, kreuAlarmoSkedilo())

        // Apaj novaĵoj (novaĵo-mesaĝo de la apo) el la android-sekcio de la konfiguro
        apajNovaĵojDeponejo = ApajNovaĵojDeponejo(settings, agordo.android?.apajNovaĵoj, agordo.android?.apajNovaĵojPasintaj)
        agordo.android?.prizorgantaRetpoŝto?.let { prizorgantaRetpoŝto = it }
        ĝisdatiguNovaVersion(agordo.android?.aktualaVersio)

        ludatojDeponejo = PersistaLudatojDeponejo(settings)

        hejmoViewModel = HejmoViewModel(kanaloDeponejo!!, elsendoDeponejo!!, ludatojDeponejo!!)

        ludvicoRegilo = LudvicoRegilo(
            ludilo = ludilo,
            elsendoDeponejo = elsendoDeponejo!!,
            kanaloDeponejo = kanaloDeponejo!!,
            plejŝatatajDeponejo = plejŝatatajDeponejo!!,
            ludatojDeponejo = ludatojDeponejo!!,
            getLokaDosieroVojo = { id -> elŝutDeponejo!!.getLokaDosieroVojo(id) },
            aŭtomataDaŭrigo = agordojDeponejo.aŭtomataDaŭrigo,
            transsaltuEnkondukojn = agordojDeponejo.transsaltuEnkondukojn,
        )

        diagnozoRegilo = kreuDiagnozoRegilon()

        // Defora refreŝigo de la kanalkonfiguro — unufoje po starto, kiel
        // «hentEvtNyeGrunddata» en la malnova apo. La UI jam funkcias per la
        // konservita/paktita versio; se la servilo havas novan (kaj parsigeblan)
        // konfiguron, la kanallisto, apaj novaĵoj kaj prizorganto-retpoŝto
        // ĝisdatiĝas vive kaj la teksto persistiĝas por la sekva starto.
        // Evolua medio (debug-konstruo/emulilo, loka retversio): NE rulu — la
        // defora konfiguro anstataŭigus la ĵus ŝanĝitan paktitan (vidu
        // leguAgordonKunRezervo); testado de novaj kanaloj restas ĉe Git.
        if (!estasEvoluaMedio) {
            CoroutineScope(Dispatchers.Default + SupervisorJob()).launch {
                try {
                    deponejoDeKanaloj.refreŝiguDefore()
                } catch (e: CancellationException) {
                    logd("AppStato", "Defora refreŝigo nuligita — reĵetas:\n${e.stackTraceToString()}")
                    throw e
                } catch (e: Exception) {
                    logw("AppStato", "Defora refreŝigo de la kanalkonfiguro fiaskis", e)
                }
            }
        } else {
            logd("AppStato", "Evolua medio — ne elŝutas la deforan kanalkonfiguron")
        }

        // Aŭtomata rapida kontrolo en la fono — por montri avertosignon sur la
        // ĉefekrano. Dispatchers.Default, ne IO: IO ne ekzistas sur wasmJs (la
        // DNS-testo de la Android-implemento rulas en propra fadeno interne).
        // La rezulto ankaŭ purigas la kaŝojn de problemoj kiuj ne plu ekzistas:
        // se problemo malaperas (ekz. la uzanto riparis ĝin), ĝia kaŝo
        // forgesiĝas — se ĝi poste revenas, la avertokarto reaperos.
        // ATENTU: purigu nur per la kontrol-REZULTO, neniam per elsendo de
        // `problemoj` — la komenca elsendo de tiu StateFlow estas la malplena
        // listo ANTAŬ la unua kontrolo, kaj purigi per ĝi forviŝus la
        // persistitan kaŝon je ĉiu apstarto (2026-10-22: la averto-karto
        // reaperis post ĉiu relanĉo).
        CoroutineScope(Dispatchers.Default + SupervisorJob()).launch {
            try {
                val rezultoj = diagnozoRegilo?.kontroliRapide() ?: return@launch
                agordojDeponejo.puriguKaŝitajnAvertojn(rezultoj.map { it.tipo }.toSet())
            } catch (e: CancellationException) {
                logd("AppStato", "Fona diagnoza kontrolo nuligita — reĵetas:\n${e.stackTraceToString()}")
                throw e
            } catch (e: Exception) {
                logw("AppStato", "Malsukcesa kontrolo de diagnozo", e)
            }
        }

        logi("AppStato", "Inicialigito completa")
    }

    /**
     * Forigas ĉiujn referencojn. Uzata en testoj por eviti stat-poluadon.
     */
    fun reset() {
        httpKliento = null
        kanaloDeponejo = null
        proprajFontojDeponejo = null
        elsendoDeponejo = null
        kanalaroViewModel = null
        hejmoViewModel = null
        plejŝatatajDeponejo = null
        serĉoDeponejo = null
        elŝutDeponejo = null
        alarmoDeponejo = null
        ludatojDeponejo = null
        ludvicoRegilo = null
        diagnozoRegilo = null
        apajNovaĵojDeponejo = null
        prizorgantaRetpoŝto = "jacob.nordfalk@proton.me"
        _novaVersio.value = null
        kanaloViewModelj.clear()
    }
}
