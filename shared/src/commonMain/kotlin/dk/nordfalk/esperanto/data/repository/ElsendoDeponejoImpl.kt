package dk.nordfalk.esperanto.data.repository

import kotlinx.coroutines.CancellationException
import dk.nordfalk.esperanto.data.parser.RssParsilo
import dk.nordfalk.esperanto.logd
import dk.nordfalk.esperanto.logi
import dk.nordfalk.esperanto.loge
import dk.nordfalk.esperanto.logw
import dk.nordfalk.esperanto.raportadoAktiva
import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.domain.repository.ElsendoDeponejo
import io.ktor.client.*
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.plugins.timeout
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.sentry.kotlin.multiplatform.Sentry
import io.sentry.kotlin.multiplatform.protocol.Breadcrumb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.Serializable
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Tempolimo por petoj al nia arkiva servilo (optimumigo, ne rajtas bloki horloĝon — vidu [ElsendoDeponejoImpl]). */
private const val ARKIVA_PETO_TEMPOLIMITO_MS = 10_000L

/** Tempolimo por la originala fluo KIEL ALDONA fonto (apud la arkivo) — sola originalo uzas la defaŭltan de la kliento. */
private const val ORIGINALA_PETO_TEMPOLIMITO_MS = 15_000L

/**
 * Tempolimo por la UZANT-INICITA elŝuto de plena arkivo (`_plena.xml`): la dosieroj
 * estas pluraj MB (peranto_plena.xml ≈ 19 MB, 2026-12-26), do la 10 s de la
 * aŭtomataj petoj ne sufiĉas. La uzanto vidas spinilon dum la ŝargo.
 */
private const val PLENA_ARKIVO_TEMPOLIMITO_MS = 120_000L

/**
 * Grandec-limo por plena arkivo — multe super la 8 MB de la limigita arkiva fluo
 * (peranto_plena.xml ≈ 19 MB, 2026-12-26). La URL estas ĉe nia propra servilo,
 * do la risko de misdirektita respondo (MP3 anstataŭ fluo — G45) estas malgranda.
 */
private const val PLENA_ARKIVO_GRANDEC_LIMO_BITOKOJ = 64L * 1024 * 1024

/**
 * TTL de la en-memora kaŝo po kanalo (issue #278): post tiom da tempo ordinara
 * ŝargo (`fortoRefresigi = false`) denove elŝutas la fluojn el la reto eĉ se
 * la kaŝo jam ekzistas — alie jam malfermita sesio (precipe sur wasmJs, kie la
 * diska kaŝo estas no-op) neniam vidus novajn elsendojn sen plena reŝargo.
 * Ene de la TTL kaj dum samtempaj vokoj restas la dedupligo.
 */
private val DEFAŬLTA_KAŜMEMORA_TTL: Duration = 5.minutes

/**
 * Unu elŝutota fonto: la URL, ĉu ĝi estas nia arkiva fluo (deArkivo), kaj propraj
 * limoj. `tempolimoMs` / `grandecLimoBitokoj` = null → la defaŭltoj laŭ la
 * fonto-speco (kalkulataj en [elŝutuKajParsu] resp. [elŝutuKajParsuUnu]).
 * La PLENA arkivo (_plena.xml) portas siajn proprajn, pli altajn limojn
 * (120 s / 64 MiB) — ankaŭ ĉe ordinaraj refreŝigoj post plena aktivigo,
 * alie ekz. peranto_plena.xml ≈ 19 MB fiaskus ĉe la 8 MiB-limo (CodeRabbit, PR #271).
 */
private data class Fonto(
    val url: String,
    val deArkivo: Boolean,
    val markiluPlenanArkivon: Boolean = false,
    val tempolimoMs: Long? = null,
    val grandecLimoBitokoj: Long? = null,
)

/** Rezulto de unu fonto: sukceso (parsitaj elsendoj + kruda teksto por la kaŝo) aŭ fiasko. */
private sealed interface FontoRezulto {
    data class Sukceso(val fonto: Fonto, val elsendoj: List<Elsendo>, val kruda: String) : FontoRezulto
    data class Fiasko(val fonto: Fonto, val eraro: Throwable) : FontoRezulto
}

/**
 * Diska JSON-kaŝo de unu kanalo (formato ekde 2026-12-26): la parsitaj elsendoj KAJ —
 * se la limigita fluo ĝin markis — la URL de la plena arkivo (`_plena.xml`), por ke
 * «N+ elsendoj» kaj la butono «Ŝarĝu ĉiujn elsendojn» funkciu ankaŭ ĉe apstarto el
 * kaŝo (sen reta peto). La malnova formato (nura JSON-aro `List<Elsendo>`) restas
 * legeblas — vidu [ElsendoDeponejoImpl.leguKaŝitajnElsendojn].
 */
@Serializable
internal data class KaŝitaKanaloJson(
    val elsendoj: List<Elsendo>,
    val plenaArkivoUrl: String? = null,
)

/**
 * ElsendoDeponejo-implentaĵo. Elŝutas RSS-fluojn per Ktor, parsas per RssParsilo,
 * kaŝenas en memoro (StateFlow). Tolerema: eraro → liveri kaŝenitan datumon.
 */
@OptIn(ExperimentalTime::class)
open class ElsendoDeponejoImpl(
    private val httpKliento: HttpClient,
    private val parsilo: RssParsilo = RssParsilo(),
    /** Bazo de nia arkiv-servilo (riĉigitaj fluoj). Se difinita: provi unue `<bazo><slug>.xml`, poste la originalan fluon. */
    private val arkivoBazoUrl: String? = null,
    /**
     * Ĉu ankaŭ la originalan fluon (`podkastaRssUrl`) elŝuti kiel aldona fonto apud la
     * arkivo (la arkivo venkas, la originalo aldonas ĝis tiam ne-arkivitajn elsendojn).
     * Sur la retumilo (wasmJs) la originalaj fluoj estas CORS-blokitaj (FAROTA C56):
     * la retversio gastigas samdevene apud la arkivo (javabog.dk/esperanto-radio/apo/)
     * kaj uzas nur la arkivan datumvojon — `AppStato` ŝaltas tion laŭ la platformo.
     */
    private val uzuOriginajnFluojn: Boolean = true,
    /**
     * TTL de la en-memora kaŝo po kanalo (issue #278): post tiom da tempo ordinara ŝargo
     * (`fortoRefresigi = false`) denove elŝutas el la reto eĉ se la kaŝo jam ekzistas.
     * Defaŭlte 5 minutoj — same kiel [dk.nordfalk.esperanto.ui.ŜargaKontrolilo], tiel
     * ke kiam la ekran-nivela kontrolo lasas ŝargon tra, la deponeja kaŝo jam estas
     * "malfreŝa" kaj efektive refreŝiĝas.
     */
    private val kaŝmemoraTTL: Duration = DEFAŬLTA_KAŜMEMORA_TTL,
    /** Horloĝo por la TTL-kontrolo — injektebla por determinismaj testoj. */
    private val horloĝo: () -> Instant = { Clock.System.now() },
) : ElsendoDeponejo {

    /**
     * Nemutablaj momentfotoj anstataŭ mutableMapOf (PR #91): la mapoj estas
     * legitaj (getElsendo/serĉi) dum alia korutino skribas — kun mutable mapo
     * tio estis ConcurrentModificationException-risko. Skriboj nur per [konservu]
     * (Mutex); legoj estas sekuraj ĉar la momentfoto neniam ŝanĝiĝas surloke.
     */
    @Volatile protected var kaŝmemoro: Map<String, List<Elsendo>> = emptyMap()
    @Volatile protected var fluoj: Map<String, MutableStateFlow<List<Elsendo>>> = emptyMap()
    private val mapMutex = Mutex()

    /**
     * Po-kanala tempo de la lasta SUKCESA reta elŝuto (issue #278). Se la kaŝo
     * estas pli aĝa ol [kaŝmemoraTTL], ordinara ŝargo refreŝiĝas el la reto.
     * Disk-kaŝa restarigo ([leguKaŝitajnElsendojn]) NE metas tiun markilon —
     * post apstarto ni ja volas tuj kontroli la reton pri novaj elsendoj.
     * Skriboj sub [mapMutex] (kun la ceteraj kaŝ-statoj), legoj per @Volatile.
     */
    @Volatile private var lastaRetaSukceso: Map<String, Instant> = emptyMap()

    /**
     * KanaloSlug → URL de la plena arkivo (`<slug>_plena.xml`). Konata el la markilo
     * (`atom:link title="Plena arkivo"`), kiun la servilo skribas NUR en la limigita
     * publika fluo `<slug>.xml`, kiam la arkivo havas pli ol 100 elsendojn
     * (MAKS_ELSENDOJ_EN_ARKIVO, PR #231). Uzata de la UI: «N+ elsendoj» en la
     * kanal-superrigardo kaj la butono «Ŝarĝu ĉiujn elsendojn» en la kanala ekrano.
     */
    private val _plenaArkivoUrloj = MutableStateFlow<Map<String, String>>(emptyMap())
    val plenaArkivoUrloj: StateFlow<Map<String, String>> = _plenaArkivoUrloj.asStateFlow()

    /** Monotona versio po kanalo: pliigiĝas ĉe ĉiu sukcesa LIMIGITA markilo-decido. */
    private val markiloVersioj = mutableMapOf<String, Long>()

    /**
     * Kanaloj, por kiuj la uzanto jam ŝargis la plenan arkivon per
     * [ŝarguPlenanArkivon]. La sekvaj refreŝigoj elŝutas `_plena.xml` anstataŭ la
     * limigita `<slug>.xml` (ĝi estas superaro de ĝi — la servilo reskribas ĝin je
     * ĉiu arkiv-konstruo). Nur en-memora (sesio): post aporekomenco la diska kaŝo
     * ankoraŭ montras la plenan liston, sed refreŝigo denove uzas `<slug>.xml`.
     */
    private val _plenaAktivajKanaloj = MutableStateFlow<Set<String>>(emptySet())
    val plenaAktivajKanaloj: StateFlow<Set<String>> = _plenaAktivajKanaloj.asStateFlow()

    /** URL de la limigita publika arkiva fluo `<slug>.xml` (aŭ null se ne agordita). */
    private fun limigitaArkivaUrl(kanaloSlug: String): String? =
        arkivoBazoUrl?.trimEnd('/')?.plus("/$kanaloSlug.xml")

    /** URL de la plena arkivo: la markita URL se konata, alie la konstruita `<slug>_plena.xml`. */
    private fun plenaArkivaUrl(kanaloSlug: String): String? =
        _plenaArkivoUrloj.value[kanaloSlug]
            ?: arkivoBazoUrl?.trimEnd('/')?.plus("/${kanaloSlug}_plena.xml")

    /**
     * Markas la plenan arkivon de kanalo en [plenaArkivoUrloj]: `url` null → forigas
     * la eron (uzata nur post sukcesa elŝuto de la LIMIGITA fluo sen markilo — la
     * arkivo eble ŝrumpis sub la limon). El aliaj fontoj (originala fluo, plena
     * arkivo, diska kaŝo) oni vokas ĝin nur kun trovita URL — manko de markilo tie
     * ne signifas, ke la plena arkivo ne ekzistas. [limigitaDecido] devas esti
     * true nur por sukcesa LIMIGITA respondo; ĝi pliigas la versionon, por ke
     * malfrua diskrestarigo ne povu superregi tiun decidon.
     */
    private suspend fun markuPlenanArkivon(kanaloSlug: String, url: String?, limigitaDecido: Boolean = false) {
        mapMutex.withLock {
            val malnova = _plenaArkivoUrloj.value
            val nova = if (url != null) malnova + (kanaloSlug to url) else malnova - kanaloSlug
            if (limigitaDecido) {
                markiloVersioj[kanaloSlug] = (markiloVersioj[kanaloSlug] ?: 0L) + 1
            }
            if (nova != malnova) _plenaArkivoUrloj.value = nova
        }
    }

    /** Legas la versionon, kiun diskrestarigo devas kompari kun sia komenca momento. */
    internal suspend fun aktualaMarkiloVersio(kanaloSlug: String): Long = mapMutex.withLock {
        markiloVersioj[kanaloSlug] ?: 0L
    }

    /**
     * Po-kanalaj Mutex-oj por la PUBLIKIGO de ŝargaj rezultoj (kaŝ-skriboj +
     * [konservu] + plena-aktiviga flago). Ili serialigas la ordinaran refreŝigon
     * kaj [ŝarguPlenanArkivon], por ke la gardo-kontrolo kaj la skriboj estu
     * atomaj rilate al si — alie malfrua limigita rezulto povus anstataŭigi
     * ĵus publikigitan plenan liston (CodeRabbit, PR #271).
     */
    private val publikigMutexMapMutex = Mutex()
    private val publikigMutexoj = mutableMapOf<String, Mutex>()

    private suspend fun publikigMutexo(kanaloSlug: String): Mutex = publikigMutexMapMutex.withLock {
        publikigMutexoj.getOrPut(kanaloSlug) { Mutex() }
    }

    /** Kaptas versionon sub la publikig-ŝlosilo, do ne inter la markilo kaj la listo. */
    internal suspend fun kaptuMarkiloVersio(kanaloSlug: String): Long =
        publikigMutexo(kanaloSlug).withLock { aktualaMarkiloVersio(kanaloSlug) }

    /**
     * In-flight dedup (FAROTA C39): se ŝargo por kanalo jam daŭras (ekz.
     * malsupren-tiro dum aŭtomata ŝargo, aŭ alarmo dum ekran-ŝargo), dua
     * samtempa voko aliĝas al la sama [Deferred] anstataŭ elŝuti la saman
     * fluon duoble. La ero foriĝas post la fino, do la sekva voko denove
     * taksas la kaŝmemoron.
     */
    private val ŝargMutex = Mutex()
    private val ŝargadoj = mutableMapOf<String, Deferred<List<Elsendo>>>()

    /**
     * Skopo por la daŭranta ŝargo — sendependa de la vokanto, ke la elŝuto
     * finiĝu kaj plenigu la kaŝon eĉ se la unua vokanto (ekz. ekran-foriro)
     * estas nuligita. Default, ne IO — IO ne ekzistas sur wasmJs.
     */
    private val ŝargSkopo = CoroutineScope(Dispatchers.Default + SupervisorJob())

    /** JSON por la kaŝo de jam parsitaj elsendoj ([leguKaŝonJson]/[skribuKaŝonJson]). */
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Skribas la kanal-rezulton atome en la memoran kaŝon kaj la fluon.
     * La nura vojo por mutacii la mapojn (ankaŭ por subklasoj).
     */
    protected suspend fun konservu(kanaloSlug: String, elsendoj: List<Elsendo>) {
        mapMutex.withLock {
            kaŝmemoro = kaŝmemoro + (kanaloSlug to elsendoj)
            // Ne kreas fluon ĉi tie: la kreo povus interplektiĝi kun la senŝlosila
            // registrado de observiElsendojn kaj lasi ekranon observanta orfigitan
            // fluon, kiu neniam plu ĝisdatigus (CodeRabbit, PR #271). observiElsendojn
            // legas kaŝmemoron por sia komenca valoro, do malfrua unua observo
            // ĉiam startas kun la aktuala listo.
            fluoj[kanaloSlug]?.value = elsendoj
        }
    }

    /**
     * Peto pri la metadatumoj de archive.org (regulo P6.3) — ankaŭ uzata ĉe la re-parsado
     * de la diska kaŝo: sen ĝi la Peranto-elsendoj ricevus DIVENITAJN (ofte 404-ajn)
     * dosiernomojn ĝis la unua sukcesa reta refreŝo (PR #91).
     */
    private val arhivaPeto: suspend (String) -> String = { urlD ->
        httpKliento.get(urlD) { expectSuccess = true }.bodyAsText()
    }

    override fun observiElsendojn(kanaloSlug: String): StateFlow<List<Elsendo>> {
        fluoj[kanaloSlug]?.let { return it.asStateFlow() }
        // La registrado devas esti atoma rilate al konservu (kiu ĝisdatigas
        // kaŝmemoron kaj la fluojn ene de mapMutex) — alie la ekrano povus
        // observi malplenan aŭ orfigitan fluon (CodeRabbit, PR #271). mapMutex
        // estas suspenda ŝlosilo, do unue provu tryLock; la kritika sekcio
        // neniam suspensas, do sur unufadena wasmJs tryLock ĉiam sukcesas.
        if (mapMutex.tryLock()) {
            try {
                fluoj[kanaloSlug]?.let { return it.asStateFlow() }
                val nova = MutableStateFlow(kaŝmemoro[kanaloSlug] ?: emptyList())
                fluoj = fluoj + (kanaloSlug to nova)
                return nova.asStateFlow()
            } finally {
                mapMutex.unlock()
            }
        }
        // Optimisma vojo (mapMutex okupata — publikigo okazas ĝuste nun): konservu
        // ne kreas fluojn, do nia registrado ne kolizias kun ĝia kreo. La posta
        // re-sinkronigo okazu EN mapMutex en fona korutino: tiel la lego, la
        // identec-kontrolo kaj la skribo estas atomaj rilate al konservu, sen
        // ripeta reprovado aŭ atoma komparo per egaleco (Elsendo estas data class).
        // Se la ŝlosilo restas okupata, la korektado finiĝas poste; la komenca
        // valoro povas esti vidata dum tiu mallonga atendado, sed neniam malnova
        // momentfoto superregas pli novan publikigon.
        //
        // AKCEPTITA RESTA RISKO (decido de la posedanto 2026-12-27, PR #271,
        // CodeRabbit): du samtempaj UNUAJ observoj de la sama kanalo, kiuj ambaŭ
        // malsukcesas ĉe tryLock, povus registri du fluojn — la unua observanto
        // tiam retenus orfigitan fluon, kiu ne plu ĝisdatigus. Atingebleco:
        // sur wasmJs la rezerva vojo estas NEATINGEBLA (unufadena motoro kaj
        // neniam suspendaj kritikaj sekcioj → tryLock ĉiam sukcesas el
        // ne-suspenda kunteksto); sur Android ambaŭ vok-lokoj (KanaloViewModel
        // kaj la komponaĵo en App.kt) rulas sur la ĈEFA fadeno. Pura solvo estus
        // suspenda observiElsendojn (interfaca ŝanĝo, kiu etendiĝus al la vok-lokoj
        // kaj la testaj falsaj implementoj) — malakceptita kiel tro ampleksa por
        // ĉi tiu eta risko.
        val komenca = kaŝmemoro[kanaloSlug] ?: emptyList()
        val nova = MutableStateFlow(komenca)
        fluoj = fluoj + (kanaloSlug to nova)
        // Se alia unua observo registris sian fluon intertempe, uzu TIUN — ĝi estas
        // la registrita en la mapo kaj do ricevos la sekvajn publikigojn.
        fluoj[kanaloSlug]?.let { if (it !== nova) return it.asStateFlow() }
        ŝargSkopo.launch(start = CoroutineStart.UNDISPATCHED) {
            resinkroniguFluon(
                nova = nova,
                komenca = komenca,
                leguAktualan = { kaŝmemoro[kanaloSlug] },
                ĉuRegistrita = { fluoj[kanaloSlug] === nova },
            )
        }
        return nova.asStateFlow()
    }

    /**
     * Resinkronigas optimisme registritan fluon sub [mapMutex]. La legantoj estas
     * injekteblaj por determinismaj testoj; en la apo ili legas la aktualan kaŝon
     * kaj kontrolas, ĉu la fluo ankoraŭ estas la registrita.
     */
    internal suspend fun resinkroniguFluon(
        nova: MutableStateFlow<List<Elsendo>>,
        komenca: List<Elsendo>,
        leguAktualan: () -> List<Elsendo>?,
        ĉuRegistrita: () -> Boolean,
    ) {
        mapMutex.withLock {
            if (!ĉuRegistrita()) return@withLock
            val aktuala = leguAktualan()
            if (aktuala != null && aktuala !== komenca && nova.value === komenca) {
                nova.value = aktuala
            }
        }
    }

    /**
     * (FAROTA C38) Kaŝo-nur: redonas la en-memorajn elsendojn de la kanalo,
     * neniam elŝutas — por reta ŝargo/aktualigo uzu [ŝargiElsendojnPorKanal].
     * `fortoRefresigi` estas konservita nur por interfaca kongruo; ĝi ne ŝargas.
     */
    override suspend fun getElsendojn(kanaloSlug: String, fortoRefresigi: Boolean): List<Elsendo> =
        kaŝmemoro[kanaloSlug] ?: emptyList()

    /**
     * Trovas la elsendon laŭ [id] por la detala ekrano, kun ŝargo kiel rezervaj paŝoj:
     * 1. serĉo en la kaŝo (nelimigite rapida);
     * 2. se mankas — kutima kanal-ŝargo (kaŝo/disko, bezone rete);
     * 3. se ankoraŭ mankas — unu forta refreŝigo preter la kaŝo (la kaŝo povas esti
     *    pli malnova ol la elsendo — ekz. sciigo pri brandnova elsendo je malvarma starto).
     *
     * Redonas la elsendon aŭ null se ĝi ne troviĝas eĉ post la refreŝigo
     * (forigita el la fluo, aŭ eksterrete sen iu ajn kaŝo). Ne ĵetas.
     */
    suspend fun trovuElsendon(kanalo: Kanalo, id: String): Elsendo? {
        getElsendojn(kanalo.slug).find { it.id == id }?.let { return it }
        ŝargiElsendojn(kanalo).find { it.id == id }?.let { return it }
        return ŝargiElsendojn(kanalo, fortoRefresigi = true).find { it.id == id }
    }

    /**
     * Elŝutas kaj parsas la RSS-fluon por specifa kanalo.
     * Tolerema: eraro → liveri kaŝenitan datumon, ne ĵeti.
     *
     * Samtempaj vokoj por la sama kanalo estas dedupataj (C39): ili dividas
     * unu in-flight [Deferred] kaj do unu HTTP-peton.
     */
    open suspend fun ŝargiElsendojn(kanalo: Kanalo, fortoRefresigi: Boolean = false): List<Elsendo> {
        // Arkivo unue (riĉigitaj fluoj kun AI-rezultoj), originala fluo kiel rezervo (FAROTA: arkivo-unue).
        // Fonto portas la flagon deArkivo eksplicite — neniom da URL-ĉena komparo poste.
        val fontoj = buildList {
            if (!arkivoBazoUrl.isNullOrBlank()) {
                // Se la uzanto jam ŝargis la plenan arkivon de ĉi tiu kanalo, la sekvaj
                // refreŝigoj uzas _plena.xml (superaro de la limigita fluo); alie la
                // limigita <slug>.xml, kies markilo pri la plena arkivo estas legata.
                val plenaAktiva = kanalo.slug in _plenaAktivajKanaloj.value
                val arkivaUrl = if (plenaAktiva) plenaArkivaUrl(kanalo.slug) else limigitaArkivaUrl(kanalo.slug)
                if (arkivaUrl != null) {
                    if (plenaAktiva) {
                        // Refreŝigo post plena aktivigo elŝutas _plena.xml — kun ĝiaj
                        // propraj limoj (CodeRabbit, PR #271).
                        add(
                            Fonto(
                                arkivaUrl, deArkivo = true,
                                tempolimoMs = PLENA_ARKIVO_TEMPOLIMITO_MS,
                                grandecLimoBitokoj = PLENA_ARKIVO_GRANDEC_LIMO_BITOKOJ,
                            )
                        )
                    } else {
                        add(Fonto(arkivaUrl, deArkivo = true, markiluPlenanArkivon = true))
                    }
                }
            }
            if (uzuOriginajnFluojn) {
                kanalo.podkastaRssUrl?.let { add(Fonto(it, deArkivo = false)) }
            } else if (kanalo.podkastaRssUrl != null) {
                // C56: sur la retumilo la originalaj fluoj estas CORS-blokitaj — ilia peto
                // ĉiukaze fiaskus (post konsiderinda atendo), do tute ne elŝutu ilin.
                logd("ElsendoDeponejo", "${kanalo.slug}: nur-arkiva datumvojo (C56) — preterlasas ${kanalo.podkastaRssUrl}")
            }
        }.distinctBy { it.url }
        if (fontoj.isEmpty()) {
            logw("ElsendoDeponejo", "${kanalo.slug}: neniu RSS-URL — saltas")
            return kaŝmemoro[kanalo.slug] ?: emptyList()
        }
        val kaŝenitaj = kaŝmemoro[kanalo.slug]

        // Issue #278: la kaŝo servas nur ene de la TTL — post tio ordinara ŝargo
        // efektive elŝutas el la reto (eĉ se la kaŝo jam ekzistas). Tiel jam
        // malfermita sesio vidas novajn elsendojn post la TTL sen reŝargo.
        // Ene de la TTL kaj dum samtempaj vokoj restas la dedupligo (malsupre).
        val lastaReta = lastaRetaSukceso[kanalo.slug]
        val kaŝoFreŝa = lastaReta != null && (horloĝo() - lastaReta) < kaŝmemoraTTL
        if (kaŝenitaj != null && !fortoRefresigi && kaŝoFreŝa) {
            logd("ElsendoDeponejo", "${kanalo.slug}: uzas kaŝenitan datumon (${kaŝenitaj.size} elsendoj, aĝo ${horloĝo() - lastaReta})")
            return kaŝenitaj
        }
        if (kaŝenitaj != null && !fortoRefresigi) {
            logd("ElsendoDeponejo", "${kanalo.slug}: kaŝo pli aĝa ol $kaŝmemoraTTL — refreŝiĝas el la reto (issue #278)")
        }

        val ŝargo = ŝargMutex.withLock {
            ŝargadoj[kanalo.slug]?.also {
                logd("ElsendoDeponejo", "${kanalo.slug}: aliĝas al daŭranta ŝargo anstataŭ duobla elŝuto")
            } ?: ŝargSkopo.async { elŝutuKajParsu(kanalo, fontoj, kaŝenitaj) }
                .also { nova ->
                    ŝargadoj[kanalo.slug] = nova
                    // Forigu la eron kiam la ŝargo FINIĜAS (ne kiam vokanto finiĝas —
                    // la unua vokanto povas esti nuligita dum la ŝargo daŭras).
                    // Nur nian propran eron, intertempe povas aperi pli nova.
                    nova.invokeOnCompletion {
                        ŝargSkopo.launch {
                            ŝargMutex.withLock {
                                if (ŝargadoj[kanalo.slug] === nova) ŝargadoj.remove(kanalo.slug)
                            }
                        }
                    }
                }
        }
        return try {
            ŝargo.await()
        } finally {
            // Forigu la eron se la ŝargo jam finiĝis (kutima vojo — la sekva voko
            // denove taksas la kaŝmemoron). Se la vokanto estis nuligita meze de
            // la ŝargo, la ero restas kaj invokeOnCompletion forigas ĝin ĉe la fino.
            ŝargMutex.withLock {
                if (ŝargo.isCompleted && ŝargadoj[kanalo.slug] === ŝargo) ŝargadoj.remove(kanalo.slug)
            }
        }
    }

    /**
     * La reta parto de [ŝargiElsendojn]: elŝutas ĈIUJN fontojn (arkivo + originalo) parolele
     * kaj kunfandas la rezultojn — la arkivo venkas ĉe konflikto (riĉa priskribo/titolo),
     * la originalo aldonas la novajn elsendojn, kiuj ankoraŭ ne estas en la arkivo.
     * Tolerema: fiasko de unu fonto ne haltigas la aliajn (regulo A4); se ĈIUJ fiaskas,
     * redonas la kaŝon — unue la enmemoran, poste la diskan.
     */
    private suspend fun elŝutuKajParsu(kanalo: Kanalo, fontoj: List<Fonto>, kaŝenitaj: List<Elsendo>?): List<Elsendo> = coroutineScope {
        val rezultoj = fontoj.map { fonto ->
            async {
                // Tempolimoj: la arkivo neniam rajtas bloki horloĝon (10 s); la originalo
                // kiel sola fonto uzas la defaŭltan de la kliento, kiel aldona fonto 15 s.
                // Fonto povas porti propran limon (ekz. la plena arkivo — 120 s).
                val tempolimoMs = fonto.tempolimoMs ?: when {
                    fonto.deArkivo -> ARKIVA_PETO_TEMPOLIMITO_MS
                    fontoj.size > 1 -> ORIGINALA_PETO_TEMPOLIMITO_MS
                    else -> null
                }
                try {
                    val (elsendoj, kruda) = elŝutuKajParsuUnu(kanalo, fonto, tempolimoMs)
                    FontoRezulto.Sukceso(fonto, elsendoj, kruda)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    // Throwable, ne Exception: la retumila Ktor-motoro (Js) ĵetas kotlin.Error("Fail to fetch")
                    // ekz. ĉe CORS-blokado. Se ĝi eskapus, ĝi nuligus la ŝargadon de ĈIUJ aliaj kanaloj (regulo A4).
                    // logw (ne loge): retaj malsukcesoj estas ATENDATAJ (sen reto, kaptiva portalo) —
                    // ili devas NE iĝi erar-nivelaj Sentry-eventoj (PR #93).
                    // Nur la nesentema identigilo de la URL (gastiganto) — propraj fontoj
                    // povas havi sekretojn en vojo/demandoparametroj (PR #239)
                    logw("ElsendoDeponejo", "${kanalo.slug}: ${nesentemaUrlIdentigilo(fonto.url)} malsukcesa — uzos la aliajn fontojn / la kaŝon", e)
                    FontoRezulto.Fiasko(fonto, e)
                }
            }
        }.awaitAll()

        val sukcesoj = rezultoj.filterIsInstance<FontoRezulto.Sukceso>()
        // La limigita arkiva fluo portas la markilon pri la plena arkivo (_plena.xml);
        // el ĝi ni sciiĝas, ĉu la kanalo havas pli da elsendoj ol la videblaj (PR #231).
        // La URL ankaŭ skribiĝas en la JSON-kaŝon (KaŝitaKanaloJson), por ke la scio
        // transvivu rekomencojn de la apo. Nur el la LIMIGITA fluo: sukceso de nura originala
        // fluo nek aldonas nek forigas markilon.
        val limigitaSukceso = sukcesoj.firstOrNull { it.fonto.markiluPlenanArkivon }
        val plenaMarkiloUrl = limigitaSukceso?.let { elĉerpuPlenanArkivanUrl(it.kruda) }
        // La limigita markilo-decido aplikiĝas ene de publikigMutexo sube, kune
        // kun la lista publikigo, por ke diskrestarigo ne interplektiĝu inter ili.
        // La JSON-kaŝo konservu la markilon ankaŭ kiam la LIMIGITA peto fiaskis (sed
        // la originala sukcesis) — alie la scio pri _plena.xml perdus ĉe rekomenco
        // (CodeRabbit, PR #271). Post plena aktivigo la kaŝo enhavas la TUTON —
        // tiam neniu markilo (alie «N+» misgvidus pri jam plena listo).
        val kaŝataMarkiloUrl = when {
            kanalo.slug in _plenaAktivajKanaloj.value -> null
            limigitaSukceso != null -> plenaMarkiloUrl
            else -> _plenaArkivoUrloj.value[kanalo.slug]
        }
        val arkiva = sukcesoj.firstOrNull { it.fonto.deArkivo }
        val originala = sukcesoj.firstOrNull { !it.fonto.deArkivo }
        val kunfanditaj = when {
            arkiva != null && originala != null -> kunfanduElsendojn(arkiva.elsendoj, originala.elsendoj)
            arkiva != null -> arkiva.elsendoj
            else -> originala?.elsendoj
        }
        if (kunfanditaj != null) {
            // La publikigo (gardo + kaŝ-skriboj + konservu) okazas ene de la
            // po-kanala Mutex — atomaj rilate al la plena aktivigo (malsupre).
            val publikigita = publikigMutexo(kanalo.slug).withLock {
                if (limigitaSukceso != null) {
                    markuPlenanArkivon(kanalo.slug, plenaMarkiloUrl, limigitaDecido = true)
                }
                // Ne publikigu, se la kanalo estas plena aktiva sed la PLENA fonto
                // ne sukcesis en ĉi tiu refreŝigo: kunfanditaj tiam estus nur la
                // (mallonga) originala listo aŭ malaktuala limigita rezulto, kiu
                // anstataŭigus la plenan kaŝon (CodeRabbit, PR #271). La kontrolo
                // kaj la skriboj staras ene de la sama po-kanala Mutex kiel la
                // plena aktivigo — neniu interplektiĝo eblas.
                val plenaFontoSukcesis = sukcesoj.any { it.fonto.deArkivo && !it.fonto.markiluPlenanArkivon }
                val rezulto = if (kanalo.slug in _plenaAktivajKanaloj.value && !plenaFontoSukcesis) {
                    logd("ElsendoDeponejo", "${kanalo.slug}: preterlasas rezulton sen sukcesa plena fonto — plena arkivo aktiva")
                    false
                } else {
                    // Diska kaŝo: la arkiva kruda teksto se sukcesa, alie la originala (unu dosiero po kanalo)
                    skribuKaŝon(kanalo.slug, (arkiva ?: originala)!!.kruda)
                    // Krome JSON de la PARSITAJ elsendoj: la sekva starto malkodas ĝin rekte
                    // (~10× pli rapide ol re-parsi la krudan RSS — mezurite 2026-11-21: peranto
                    // 250 eroj, parse 714 ms, JSON-decode 69 ms). Ne fatala: nur malrapidigo.
                    // La JSON-kaŝo (KaŝitaKanaloJson) portas ankaŭ la markilon pri plena arkivo
                    // ([kaŝataMarkiloUrl] supre): freŝa el la limigita fluo, konservata kiam
                    // la limigita peto fiaskis, kaj neniu post plena aktivigo (la kaŝo tiam
                    // enhavas la TUTON — markilo misgvidus per «N+» pri plena listo).
                    try {
                        skribuKaŝonJson(kanalo.slug, json.encodeToString(KaŝitaKanaloJson(kunfanditaj, kaŝataMarkiloUrl)))
                    } catch (e: Exception) {
                        logw("ElsendoDeponejo", "${kanalo.slug}: ne povis skribi la JSON-kaŝon", e)
                    }
                    konservu(kanalo.slug, kunfanditaj)
                    true
                }
                // Issue #278 + CodeRabbit (PR #282): memoru la TTL-markilon POST la
                // publikigo (konservu), ene de la sama publikigMutexo — tiel samtempaj
                // vokoj ĝis tiam aliĝas al la daŭranta ŝargo (in-flight dedup) kaj ne
                // ricevas la malnovan kaŝon pro tro frue freŝa markilo. Ankaŭ en la
                // preterlasita vojo: la reto ja estis sukcese atingita, do la sekva
                // ŝargo rajtas atendi la TTL-on.
                mapMutex.withLock {
                    lastaRetaSukceso = lastaRetaSukceso + (kanalo.slug to horloĝo())
                }
                rezulto
            }
            logd("ElsendoDeponejo", "${kanalo.slug}: parsado kompleta — ${kunfanditaj.size} elsendoj (fontoj: ${sukcesoj.size}/${fontoj.size})")
            return@coroutineScope if (publikigita) kunfanditaj else (kaŝmemoro[kanalo.slug] ?: kunfanditaj)
        }
        // Ĉiuj fontoj malsukcesaj: unue enmemora kaŝo, poste diska kaŝo (regulo A4)
        val lastaEraro = rezultoj.filterIsInstance<FontoRezulto.Fiasko>().lastOrNull()?.eraro
        logw(
            "ElsendoDeponejo",
            "RSS-malsukcesa por ${kanalo.slug} — uzas la kaŝon",
            lastaEraro ?: IllegalStateException("Neniu fonto difinita por ${kanalo.slug}")
        )
        // Redonu la AKTUALAN en-memoran kaŝon — ne la antaŭ la ŝargo kaptitan
        // [kaŝenitaj]: plena ŝargo povis intertempe plenigi ĝin (CodeRabbit, PR #271).
        kaŝmemoro[kanalo.slug]?.let { return@coroutineScope it }
        kaŝenitaj?.let { return@coroutineScope it }
        leguKaŝitajnElsendojn(kanalo) ?: emptyList()
    }

    private suspend fun elŝutuKajParsuUnu(kanalo: Kanalo, fonto: Fonto, tempolimoMs: Long?): Pair<List<Elsendo>, String> {
        logd("ElsendoDeponejo", "${kanalo.slug}: elŝutas RSS-fluon: ${fonto.url}")
        // Breadcrumb nur kun la nesentema identigilo (gastiganto) — propraj fontoj
        // povas havi sekretojn en la URL (vojo/demandoparametroj) (PR #239)
        if (raportadoAktiva) Sentry.addBreadcrumb(Breadcrumb.http(nesentemaUrlIdentigilo(fonto.url), "GET"))
        // expectSuccess=true: 4xx/5xx ĵetas escepton → la catch en elŝutuKajParsu. Sen tio,
        // fiaskpaĝo (HTML de 404/500) estus parsata kiel fluo kaj anstataŭigus la kaŝon.
        // leguKorponLimigite (G45): korpo pli granda ol la limo ne estas legata en la
        // memoron — misdirektita respondo (MP3 anstataŭ fluo) kaŭzis OutOfMemoryError.
        // Niaj arkivaj fluoj povas esti pli grandaj ol 1 MB (profunda historio, ekz.
        // peranto.xml ≈ 4,5 MB) — por ili ni permesas pli, ĉar ni regas la servilon.
        // La plena arkivo (_plena.xml) portas propran, pli altan limon en [Fonto].
        val limo = fonto.grandecLimoBitokoj ?: if (fonto.deArkivo) 8L * 1024 * 1024 else MAKSIMUMA_FLUA_GRANDECO_BITOKOJ
        // prepareGet().execute { } INTENCE (ne get()): en Ktor 3 get() jam enmemorigas
        // la TUTAN korpon antaŭ reveno, do leguKorponLimigite aplikus la limon tro
        // malfrue. Ene de execute la korpo estas legata pecete kaj la limo ĉesigas
        // la legadon tuj ĉe transpaso (G45; CodeRabbit, PR #271 — la sama modelo kiel
        // la flua elŝuto en ProprajFontoj.kt).
        val respondo = httpKliento.prepareGet(fonto.url) {
            expectSuccess = true
            if (tempolimoMs != null) timeout { requestTimeoutMillis = tempolimoMs }
        }.execute { respondo -> respondo.leguKorponLimigite(limo) }
        kontroluFluecon(respondo)
        logd("ElsendoDeponejo", "${kanalo.slug}: RSS-elŝuto kompleta — ${respondo.length} signoj")
        val elsendoj = parsilo.parsuRss(respondo, kanalo, deArkivo = fonto.deArkivo, httpKliento = arhivaPeto)
            .ordigitajPlejFreŝajUnue()
        return elsendoj to respondo
    }

    override suspend fun ŝargiElsendojnPorKanal(kanalo: Kanalo, fortoRefresigi: Boolean): List<Elsendo> =
        ŝargiElsendojn(kanalo, fortoRefresigi)

    /**
     * Ŝargas la PLENAN arkivon de kanalo (`<slug>_plena.xml`) kaj kunfandas ĝin kun la
     * jam konataj elsendoj: la plena arkivo venkas ĉe ID-konflikto (riĉa priskribo),
     * la jam konataj aldonas ID-ojn, kiujn ĝi ne enhavas (ekz. brandnovaj el la
     * originala fluo). La rezulto estas skribita en la diskan kaŝon (kruda + JSON).
     *
     * Post sukceso la kanalo estas markita en [plenaAktivajKanaloj]: la sekvaj
     * refreŝigoj elŝutas `_plena.xml` anstataŭ la limigita `<slug>.xml`.
     *
     * Tolerema (regulo A4): fiasko → `logw` kaj redonas la nenioŝanĝitan liston.
     * La peza laboro (elŝuto + parsado de plur-MB fluo) okazas sur [Dispatchers.Default].
     */
    suspend fun ŝarguPlenanArkivon(kanalo: Kanalo): List<Elsendo> {
        val ekzistantaj = kaŝmemoro[kanalo.slug] ?: emptyList()
        val url = plenaArkivaUrl(kanalo.slug) ?: return ekzistantaj
        return try {
            withContext(Dispatchers.Default) {
                val fonto = Fonto(
                    url, deArkivo = true,
                    tempolimoMs = PLENA_ARKIVO_TEMPOLIMITO_MS,
                    grandecLimoBitokoj = PLENA_ARKIVO_GRANDEC_LIMO_BITOKOJ,
                )
                val (plenaj, kruda) = elŝutuKajParsuUnu(kanalo, fonto, tempolimoMs = fonto.tempolimoMs)
                // La kunfando okazas ENE de la publikig-ŝlosilo kun la AKTUALA kaŝo:
                // dum la (longa) elŝuto ordinara refreŝigo povis publikigi novajn
                // elsendojn, kiuj alie perdiĝus (CodeRabbit, PR #271). La kaŝ-skriboj,
                // la konservado kaj la aktiviga flago restas kune ene de la sama
                // po-kanala Mutex; konservu la plenan liston ANTAŬ la flago, por ke
                // la observanto de la aktiviga evento jam vidu la plenan nombron.
                val kunfanditaj = publikigMutexo(kanalo.slug).withLock {
                    val aktualaj = kaŝmemoro[kanalo.slug] ?: emptyList()
                    val kunfanditaj = kunfanduElsendojn(plenaj, aktualaj)
                    skribuKaŝon(kanalo.slug, kruda)
                    try {
                        // La kaŝo nun enhavas la TUTAN liston — neniu markilo pri plena
                        // arkivo (alie «N+ elsendoj» kaj la butono misgvidus pri jam plena listo).
                        skribuKaŝonJson(kanalo.slug, json.encodeToString(KaŝitaKanaloJson(kunfanditaj)))
                    } catch (e: Exception) {
                        logw("ElsendoDeponejo", "${kanalo.slug}: ne povis skribi la JSON-kaŝon de la plena arkivo", e)
                    }
                    konservu(kanalo.slug, kunfanditaj)
                    mapMutex.withLock {
                        _plenaAktivajKanaloj.value = _plenaAktivajKanaloj.value + kanalo.slug
                    }
                    kunfanditaj
                }
                logi("ElsendoDeponejo", "${kanalo.slug}: plena arkivo ŝargita — ${kunfanditaj.size} elsendoj")
                kunfanditaj
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Throwable, ne Exception: la retumila Ktor-motoro (Js) ĵetas kotlin.Error (C56).
            logw("ElsendoDeponejo", "${kanalo.slug}: malsukcesis ŝargi la plenan arkivon (${nesentemaUrlIdentigilo(url)})", e)
            // Redonu la AKTUALAN kaŝon — dum la fiaskinta elŝuto alia vojo povis publikigi.
            kaŝmemoro[kanalo.slug] ?: ekzistantaj
        }
    }

    /**
     * Legas la krudan RSS-tekston el diska kaŝmemoro kaj re-parsas ĝin.
     * Se neniu kaŝo ekzistas, revenigas null.
     * Ankaŭ plenigas la en-memoran [kaŝmemoro]-n kaj [fluoj]-n.
     */
    suspend fun leguKaŝitajnElsendojn(kanalo: Kanalo): List<Elsendo>? {
        // Kaptu la versionon sub publikig-ŝlosilo ANTAŬ la memora kontrolo kaj
        // disk-I/O. Se limigita respondo publikiĝas dum la legado, la versio
        // ŝanĝiĝas kaj la malnova diska markilo ne rajtas revivigi forigitan URL-on.
        val kaptitaMarkiloVersio = kaptuMarkiloVersio(kanalo.slug)
        // La en-memora kaŝo jam havas la kanalon (el aŭ disko aŭ reto) — ne
        // re-legu kaj re-parsu la diskon senbezone (KMP-esplorado 2026-10-20:
        // la ekranoj vokas tion je ĉiu eniro).
        kaŝmemoro[kanalo.slug]?.let { return it }
        // Legado (bloka dosier-I/O) kaj parsado okazas sur Dispatchers.Default — vokoj
        // ofte venas de la ĉefa fadeno (HejmoViewModel), kaj granda arkiva kaŝo
        // (ekz. peranto ≈ 1,6 MB) blokus la unuan kadron dum pluraj sekundoj
        // (logcat 2026-11-21: "Skipped 213 frames", Davey 3779 ms).
        return withContext(Dispatchers.Default) {
            // Unue la JSON-kaŝo de jam parsitaj elsendoj — multe pli rapida ol
            // re-parsi la krudan RSS (Ksoup); la kruda .rss restas kiel rezervo.
            leguKaŝonJson(kanalo.slug)?.let { jsonTeksto ->
                try {
                    // Formato ekde 2026-12-26: envolvita objekto (elsendoj + markilo pri
                    // plena arkivo); la malnova formato estas nura JSON-aro — ambaŭ legeblas.
                    val kaŝo: KaŝitaKanaloJson = if (jsonTeksto.trimStart().startsWith("[")) {
                        KaŝitaKanaloJson(json.decodeFromString(jsonTeksto))
                    } else {
                        json.decodeFromString(jsonTeksto)
                    }
                    val elsendoj = kaŝo.elsendoj.ordigitajPlejFreŝajUnue()
                    // La markilo el la kaŝo: «N+ elsendoj» kaj la butono «Ŝarĝu ĉiujn
                    // elsendojn» funkciu ankaŭ ĉe apstarto sen reta peto.
                    val publikigita = publikiguRestarigitanListon(kanalo.slug, elsendoj, kaŝo.plenaArkivoUrl, kaptitaMarkiloVersio)
                    logd("ElsendoDeponejo", "${kanalo.slug}: JSON-kaŝo malkodita — ${elsendoj.size} elsendoj")
                    return@withContext publikigita
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    logw("ElsendoDeponejo", "${kanalo.slug}: rompita JSON-kaŝo — uzas la krudan RSS", e)
                }
            }
            val respondo = leguKaŝon(kanalo.slug) ?: return@withContext null
            logd("ElsendoDeponejo", "${kanalo.slug}: legas diskan kaŝmemoron (${respondo.length} signoj)")
            try {
                // Mem-sangigo: kaŝoj skribitaj de antaŭ-riparaj versioj povas enhavi fiaskpaĝon
                // (HTTP 200 de kaptiva portalo) — ne re-parsu ĝin kiel fluon
                kontroluFluecon(respondo)
                // Detekto: niaj arkivaj fluoj skribas la finan id-on kiel guid kun prefikso
                // "<slug>:" (la servilo envolvas la guid en CDATA — tial la regexo)
                val elArkivo = Regex("<guid>(?:<!\\[CDATA\\[)?${Regex.escape(kanalo.slug)}:").containsMatchIn(respondo)
                val elsendoj = parsilo.parsuRss(respondo, kanalo, deArkivo = elArkivo, httpKliento = arhivaPeto).ordigitajPlejFreŝajUnue()
                // Se la kaŝita kruda fluo estas nia limigita arkiva fluo, ĝi portas la
                // markilon pri la plena arkivo — sciigu la UI tuj (antaŭ reta refreŝigo).
                // Nur ALDONI ĉi tie, neniam forigi: la kaŝo povas esti originala fluo
                // (sen markilo), kio ne signifas, ke la plena arkivo ne ekzistas.
                val publikigita = publikiguRestarigitanListon(kanalo.slug, elsendoj, elĉerpuPlenanArkivanUrl(respondo), kaptitaMarkiloVersio)
                logd("ElsendoDeponejo", "${kanalo.slug}: diska kaŝmemoro parsita — ${elsendoj.size} elsendoj")
                publikigita
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Rompita parsado de la loka kaŝdosiero (Sentry montris IllegalArgumentException
                // — do interna cimo, ne kaptiva portalo): forigu la malpuran kaŝon, alikaze
                // tiu fiasko ripetiĝus je ĉiu apomfermo (KMP-1S). loge: erar-evento, ĉar la
                // kaŝmemoro estas loka kaj la eraro do indikas kod-cimon.
                loge("ElsendoDeponejo", "${kanalo.slug}: malsukcesa re-parsado de diska kaŝmemoro — forigas la kaŝon", e)
                foriguKaŝon(kanalo.slug)
                null
            }
        }
    }

    /**
     * Publikigas restarigitan (el diska kaŝo) liston — sed NUR se neniu alia vojo
     * (reta ŝargo, plena ŝargo aŭ alia restarigo) publikigis liston dum la
     * malrapida diska legado; alie la malnova diska listo anstataŭigus la freŝan
     * (CodeRabbit, PR #271). La kontrolo kaj la skriboj staras ene de la sama
     * po-kanala publikig-ŝlosilo kiel la plena aktivigo.
     * [kaptitaMarkiloVersio] estas legita antaŭ la diska I/O. La markilo
     * registriĝas ankaŭ kiam la listo estis preterlasita, sed NUR se la versio
     * ne ŝanĝiĝis: sukcesa limigita respondo tiam jam decidis la markilon, dum
     * sukceso de nur la originala fonto lasas la disk-markilan rezervon valida. Ankaŭ post
     * plena aktivigo la markilo ne registriĝas (tie ĝi misgvidus per «N+»).
     * Redonas la effektiv publikigitan liston (la freŝan memoran, se la
     * restarigo estis preterlasita).
     */
    internal suspend fun publikiguRestarigitanListon(
        kanaloSlug: String,
        elsendoj: List<Elsendo>,
        markiloUrl: String?,
        kaptitaMarkiloVersio: Long,
    ): List<Elsendo> =
        publikigMutexo(kanaloSlug).withLock {
            val jamEkzistas = kaŝmemoro[kanaloSlug]
            if (jamEkzistas == null) {
                konservu(kanaloSlug, elsendoj)
            }
            val markiloAnkoraŭValida = aktualaMarkiloVersio(kanaloSlug) == kaptitaMarkiloVersio
            if (markiloUrl != null && markiloAnkoraŭValida && kanaloSlug !in _plenaAktivajKanaloj.value) {
                markuPlenanArkivon(kanaloSlug, markiloUrl)
            }
            jamEkzistas ?: elsendoj
        }

    /**
     * Legas ĉiujn kaŝitajn dosierojn (JSON unue, aliokaze kruda RSS) por la donitaj
     * kanaloj. Por ĉiu kanalo kun kaŝo, plenigas la en-memoran [kaŝmemoro]-n kaj
     * [fluoj]-n. Redonas ĉiujn elsendojn kune (plata listo).
     *
     * La kanaloj estas legataj PARALELE (ĉiu sur Dispatchers.Default ene de
     * [leguKaŝitajnElsendojn]) — sinsekva legado sur la vokanta fadeno (kutime la
     * ĉefa) blokus la unuan kadron dum ~3,5 s ĉe grandaj arkivaj kaŝoj.
     *
     * [poKanalRicevita] estas vokata tuj kiam unu kanalo pretas (sur la fadeno de
     * la vokanto — kutime la ĉefa), por ke la vokanto povu montri progresive
     * anstataŭ atendi ĉiujn kanalojn (2026-11-21).
     */
    suspend fun leguĈiujnKaŝitajnElsendojn(
        kanaloj: List<Kanalo>,
        poKanalRicevita: (List<Elsendo>) -> Unit = {},
    ): List<Elsendo> = coroutineScope {
        val kanalo = Channel<Pair<Kanalo, List<Elsendo>?>>(Channel.UNLIMITED)
        val infanoj = kanaloj
            .filter { it.havasPodkastojn }
            .map { k -> launch { kanalo.send(k to leguKaŝitajnElsendojn(k)) } }
        launch { infanoj.joinAll(); kanalo.close() }
        val ĉiuj = mutableListOf<Elsendo>()
        for ((_, rezulto) in kanalo) {
            if (rezulto != null) {
                ĉiuj.addAll(rezulto)
                poKanalRicevita(rezulto)
            }
        }
        logd("ElsendoDeponejo", "Diska kaŝmemoro: ${ĉiuj.size} elsendoj el ${kanaloj.count { it.havasPodkastojn }} kanaloj")
        return@coroutineScope ĉiuj
    }

    override suspend fun getElsendo(id: String): Elsendo? {
        for ((_, elsendoj) in kaŝmemoro) {
            val e = elsendoj.find { it.id == id }
            if (e != null) return e
        }
        return null
    }

    override suspend fun serĉiElsendojn(teksto: String, limo: Int): List<Elsendo> {
        val ĉiuj = kaŝmemoro.values.flatten()
        val rezulto = ĉiuj.filter {
            it.titolo.contains(teksto, ignoreCase = true) ||
            (it.priskribo?.contains(teksto, ignoreCase = true) ?: false)
        }.take(limo)
        logd("ElsendoDeponejo", "Serĉas '$teksto' en ${ĉiuj.size} elsendoj — ${rezulto.size} trovoj")
        return rezulto
    }

    /** C60: grupigita serĉo — titolo-trovoj kaj nur-priskribo-trovoj en unu paŝo (partition). */
    override suspend fun serĉiElsendojnGrupigite(teksto: String, limo: Int): Pair<List<Elsendo>, List<Elsendo>> {
        val (titolo, resto) = kaŝmemoro.values.flatten()
            .partition { it.titolo.contains(teksto, ignoreCase = true) }
        return titolo.take(limo) to resto
            .filter { it.priskribo?.contains(teksto, ignoreCase = true) == true }
            .take(limo)
    }

    /**
     * Forigas la kaŝon de kanalo (enmemora + diska `.rss`/`.json`) — vokata post
     * redakto de la RSS-URL aŭ forigo de propra fonto: la kaŝoj estas ŝlositaj
     * nur laŭ slug, do sen tio la sekva ŝargo plu uzus la malnovan adreson.
     */
    suspend fun foriguKaŝonDeKanalo(kanaloSlug: String) {
        mapMutex.withLock {
            kaŝmemoro = kaŝmemoro - kanaloSlug
            fluoj = fluoj - kanaloSlug
            lastaRetaSukceso = lastaRetaSukceso - kanaloSlug
        }
        try {
            foriguKaŝon(kanaloSlug)
        } catch (e: Exception) {
            logw("ElsendoDeponejo", "Ne povis forigi la diskkaŝon de $kanaloSlug", e)
        }
    }

    /**
     * Kontrolas ke la respondo aspektas kiel RSS/Atom-fluo. Fiaskpaĝo kun HTTP 200
     * (prokura servilo, kaptiva portalo) ne devas anstataŭigi la kaŝon.
     * Ĵetas [IllegalArgumentException] se ne — la vokanto kaptas kaj konservas la kaŝon.
     */
    private fun kontroluFluecon(respondo: String) {
        // Ne lowercase la tutan plur-MB-an dokumenton: tio kreis grandan kopion kaj
        // plurajn sekundojn da GC en wasmJs (2026-12-29).
        require(
            respondo.contains("<rss", ignoreCase = true) ||
                respondo.contains("<feed", ignoreCase = true) ||
                respondo.contains("<rdf", ignoreCase = true)
        ) {
            "La respondo ne estas RSS/Atom-fluo"
        }
    }
}

/**
 * Ordigas elsendojn plej-freŝe-unue.
 *
 * La dato estas "yyyy-MM-dd"-ĉeno, do leksikografia ordo estas kronologica ordo.
 * Ne ĉiuj fluoj estas plej-freŝe-unue (ekz. IRo listigas plej-malnovajn unue;
 * `LudvicoLogiko` kaj la kanal-vido supozas plej-freŝe-unue) — tial la deponejo
 * devigas la ordon ĉe unu loko.
 */
internal fun List<Elsendo>.ordigitajPlejFreŝajUnue(): List<Elsendo> = sortedByDescending { it.dato }

/**
 * Kunfandas arkivajn kaj originalajn elsendojn laŭ ID: la arkivo venkas ĉe konflikto
 * (riĉa HTML-priskribo, derivita titolo, solvitanaj URL-oj), la originalo aldonas nur
 * la novajn ID-ojn (elsendoj, kiuj ankoraŭ ne estas en la arkivo). Rezulto: plej-freŝe-unue.
 */
internal fun kunfanduElsendojn(arkivaj: List<Elsendo>, originalaj: List<Elsendo>): List<Elsendo> {
    val arkivajIdoj = arkivaj.map { it.id }.toSet()
    return (arkivaj + originalaj.filter { it.id !in arkivajIdoj }).ordigitajPlejFreŝajUnue()
}

/**
 * Elĉerpas la URL-on de la plena arkivo (`<slug>_plena.xml`) el kruda arkiva fluo.
 *
 * La servilo (FluSkribilo) skribas
 * `<atom:link rel="alternate" type="application/rss+xml" title="Plena arkivo" href="…_plena.xml"/>`
 * NUR en la limigita publika fluo `<slug>.xml`, kaj nur kiam la arkivo havas pli ol
 * MAKS_ELSENDOJ_EN_ARKIVO (100) elsendojn (2026-12-03/04, PR #231). La regula
 * esprimo serĉas `atom:link`-etikedon, kies `href` finiĝas je `_plena.xml` — la
 * ordo de la atributoj estas liberaj, kaj aliaj `atom:link`-oj (ekz. de originalaj fluoj)
 * ne kongruas.
 */
internal fun elĉerpuPlenanArkivanUrl(krudaFluo: String): String? =
    Regex("<atom:link\\b[^>]*?\\s+href=\"([^\"]*_plena\\.xml)\"").find(krudaFluo)?.groupValues?.get(1)
