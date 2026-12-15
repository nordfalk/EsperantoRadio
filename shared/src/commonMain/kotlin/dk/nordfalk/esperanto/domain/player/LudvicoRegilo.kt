package dk.nordfalk.esperanto.domain.player

import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.domain.model.LudataElsendo
import dk.nordfalk.esperanto.domain.model.LudantoInformo
import dk.nordfalk.esperanto.domain.model.LudantoStato
import dk.nordfalk.esperanto.domain.model.Sonfonto
import dk.nordfalk.esperanto.domain.repository.ElsendoDeponejo
import dk.nordfalk.esperanto.domain.repository.KanaloDeponejo
import dk.nordfalk.esperanto.domain.repository.LudatojDeponejo
import dk.nordfalk.esperanto.domain.repository.PlejŝatatajDeponejo
import dk.nordfalk.esperanto.logGrava
import dk.nordfalk.esperanto.logd
import dk.nordfalk.esperanto.loge
import dk.nordfalk.esperanto.logi
import dk.nordfalk.esperanto.logw
import dk.nordfalk.esperanto.metrikaCount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile
import kotlin.time.Clock

/**
 * Sciigo ke la ludilo transsaltis la ripetiĝantan enkondukon de kanalo (C59a).
 * La UI montras snackbar-on kun klariga dialogo (kanalo + kiom da sekundoj).
 */
data class TranssaltaSciigo(
    val kanaloSlug: String,
    val kanaloNomo: String,
    /** Kiom da sekundoj estis transsaltitaj (rondigita malsupren). */
    val sekundoj: Int,
)

/**
 * LudvicoRegilo — kontrolas daŭran ludadon kun aŭtomata sekva-ludado.
 *
 * Respondecoj:
 * - **Pozicio-spurado**: dum ludado, perioda savas la pozicion (ĉiu 5s)
 * - **Resumigo**: kiam komencas elsendon, kontrolas ĉu ekzistas savita pozicio
 *   kaj komencas de tie (se ne finita)
 * - **Aŭtoludo**: kiam LudiloRegilo elsendas Finita, decidas kion ludi sekve
 *   per LudvicoLogiko kaj aŭtomate komencas ĝin
 * - **Eksplicita ludvico**: la uzanto povas aldoni elsendojn al la vico;
 *   kiam la nuna finas, la sekva el la vico estas ludita antaŭ la aŭtomata
 *   decido
 *
 * @param ludilo la suba platforma ludilo
 * @param elsendoDeponejo por ŝargi elsendojn de kanalo (por priority 1)
 * @param kanaloDeponejo por trovi kanalon laŭ slug
 * @param plejŝatatajDeponejo por scii kiuj kanaloj estas ŝatataj (priority 2)
 * @param ludatojDeponejo por persisto de pozicioj kaj finstato
 * @param elŝutDeponejo por kontrolado de loka dosiero (eksterreta ludado)
 * @param aŭtomataDaŭrigo se true (defaŭlte), aŭtomate daŭrigas kun alia elsendo post fino;
 *   se false, haltas post ĉiu finita elsendo
 */
class LudvicoRegilo(
    private val ludilo: LudiloRegilo,
    private val elsendoDeponejo: ElsendoDeponejo,
    private val kanaloDeponejo: KanaloDeponejo,
    private val plejŝatatajDeponejo: PlejŝatatajDeponejo,
    private val ludatojDeponejo: LudatojDeponejo,
    private val getLokaDosieroVojo: suspend (String) -> String? = { null },
    private val aŭtomataDaŭrigo: StateFlow<Boolean> = MutableStateFlow(true),
    /** Ĉu transsalti la ripetiĝantan enkondukon de kanaloj (agordo, C59a). */
    private val transsaltuEnkondukojn: StateFlow<Boolean> = MutableStateFlow(true),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob()),
    /** Atendo antaŭ reprovo n (null = rezignu). Anstataŭigebla en testoj. */
    private val reprovoAtendo: (Int) -> Long? = ReprovoLogiko::atendoMs,
) {
    /** Delegas la staton al la suba ludilo. */
    val stato: StateFlow<LudantoInformo> get() = ludilo.stato

    /** La eksplicita ludvico — elsendoj aldonitaj de la uzanto. */
    private val _vico = MutableStateFlow<List<Elsendo>>(emptyList())
    val vico: StateFlow<List<Elsendo>> = _vico.asStateFlow()

    /**
     * Unufojaj sciigoj ke la enkonduko de kanalo estis transsaltita (C59a).
     * La UI kolektas ilin por montri snackbar-on; neniu abonanto = neniom
     * bufritaj perdoj (DROP_OLDEST, ringo de 4).
     */
    private val _transsaltajSciigoj = MutableSharedFlow<TranssaltaSciigo>(
        extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val transsaltajSciigoj: SharedFlow<TranssaltaSciigo> = _transsaltajSciigoj

    private var observanto: Job? = null
    private var pozicioSavanto: Job? = null
    private val ludMutex = Mutex()
    @Volatile private var antaŭaStato: LudantoStato = LudantoStato.Haltita

    /**
     * Numero de la nuna reprovo de la sama fonto post eraro (0 = neniu reprovo).
     * La UI montras ĝin ("Reprovas 3/10…"). Nuliĝas kiam ludado sukcesas aŭ fonto ŝanĝiĝas.
     */
    private val _reprovo = MutableStateFlow(0)
    val reprovo: StateFlow<Int> = _reprovo.asStateFlow()
    private var reprovoJob: Job? = null
    /** Pliiĝas por ĉiu planita reprovo — por ke nur la plej lasta reprovo agu. */
    @Volatile private var reprovoGeneracio: Int = 0

    /** Nombro de sinsekvaj eraroj — haltas post MAKS_ERAROJ por eviti eternan buklon. */
    @Volatile private var erarojSinsekvaj: Int = 0

    /** Lasta pozicio antaŭ ol halti() forigis nunaFonton — uzata de savuPozicion kiel retroiro. */
    @Volatile private var lastaFonto: Sonfonto? = null
    @Volatile private var lastaPozicioMs: Long = 0
    @Volatile private var lastaSavitaPozicioMs: Long = 0
    @Volatile private var lastaDaŭroMs: Long = 0
    /**
     * Dedup-fenestro de la lastaj traktitaj fontoj — protektas kontraŭ malfruaj
     * duoblaj vokoj de la sama fino (servo + stato-observanto, eĉ post kiam la
     * aŭtoludo jam avancis al la sekva elsendo). Atoma per Mutex (PR #89).
     */
    private val traktitajFontoj = ArrayDeque<String>()
    private val traktitajMutex = Mutex()

    /** Atome markas fonton traktita; redonas true se ĝi jam estis traktita lastatempe. */
    private suspend fun markuTraktita(fontoId: String): Boolean = traktitajMutex.withLock {
        if (fontoId in traktitajFontoj) return@withLock true
        traktitajFontoj.addLast(fontoId)
        while (traktitajFontoj.size > TRAKTITAJ_FONTOJ_MAKS) traktitajFontoj.removeFirst()
        false
    }

    /** Malplenigas la dedup-fenestron — la uzanto eksplicite reludas, do la fino estu re-traktebla. */
    private suspend fun malpleniguTraktitajnFontojn() = traktitajMutex.withLock { traktitajFontoj.clear() }

    /**
     * Komencas observi la ludilon-staton por detekti Finita kaj ĝisdatigi pozicion.
     * Vokata unufoje ĉe apo-starto.
     */
    fun komenci() {
        if (observanto != null) return
        observanto = ludilo.stato
            .distinctUntilChangedBy { it.stato }
            .onEach { info ->
                traktiStatoŜanĝon(info)
            }
            .launchIn(scope)
    }

    private suspend fun traktiStatoŜanĝon(info: LudantoInformo) {
        val stato = info.stato
        when {
            stato == LudantoStato.Finita && antaŭaStato != LudantoStato.Finita -> {
                traktiFinon(stato, erara = false, finantaFonto = info.nunaFonto)
            }
            stato is LudantoStato.Eraro && antaŭaStato !is LudantoStato.Eraro -> {
                if (!stato.reprovebla || !provuReprovi()) traktiFinon(stato, erara = true, finantaFonto = info.nunaFonto)
            }
            stato == LudantoStato.Ludas -> {
                if (_reprovo.value > 0) logi("Ludvico", "Reprovo ${_reprovo.value} sukcesis")
                _reprovo.value = 0
                markiLudataElsendon()
                ĝisdatiguLastaPozicion()
                komenciPozicianSpuradon()
            }
            stato == LudantoStato.Haltita -> {
                haltiPozicianSpuradon()
                // Savu pozicion — halti() povas forigi nunaFonto, do savuPozicion uzas lastaPozicioMs kiel retroiron
                savuPozicion()
            }
            else -> {}
        }
        antaŭaStato = stato
    }

    /**
     * Post eraro: reprovas la saman fonton kun eksponenta atendo ([ReprovoLogiko]).
     * Por podkasto la ludado daŭras de la lasta pozicio. Lokaj dosieroj ne estas reprovataj
     * (reta problemo ne povas esti la kaŭzo).
     *
     * @return true se reprovo estas planita; false se oni rezignu (tiam traktiFinon)
     */
    private fun provuReprovi(): Boolean {
        val info = ludilo.stato.value
        // NunaFonto == null en Eraro-stato signifas ke la fonto estis forigita
        // (ekz. ĵus post halti()) — ne reprovu, alikaze la muziko rekomenciĝus
        // post ol la uzanto premis "Halti" (PR #89).
        val fonto = info.nunaFonto ?: return false
        if (fonto is Sonfonto.LokaElsendo) return false
        val provo = _reprovo.value + 1
        val atendo = reprovoAtendo(provo)
        if (atendo == null) {
            logw("Ludvico", "Rezignas post ${ReprovoLogiko.MAKS_PROVOJ} reprovoj")
            _reprovo.value = 0
            return false
        }
        val pozicio = when {
            fonto is Sonfonto.RektaKanalo -> 0L
            info.pozicioMs > 0 -> info.pozicioMs
            else -> lastaPozicioMs
        }
        _reprovo.value = provo
        logw("Ludvico", "Ludo-eraro — reprovo $provo/${ReprovoLogiko.MAKS_PROVOJ} post ${atendo}ms")
        reprovoJob?.cancel()
        val generacio = ++reprovoGeneracio
        reprovoJob = scope.launch {
            delay(atendo)
            // La uzanto eble haltigis aŭ elektis ion alian dume — tiam ne reprovu
            val nun = ludilo.stato.value
            if (generacio != reprovoGeneracio || nun.stato !is LudantoStato.Eraro ||
                nun.nunaFonto != fonto) {
                logi("Ludvico", "Reprovo nuligita — stato ${nun.stato}")
                _reprovo.value = 0
                return@launch
            }
            try {
                ludilo.fiksiFonton(fonto, pozicio)
                ludilo.ludi()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Throwable, ne Exception: la retumila ludilo ĵetas kotlin.Error (PR #89)
                logw("Ludvico", "Reprovo $provo ĵetis escepton", e)
            }
            // Sinkrona malsukceso (ekz. Desktop): la stato restas Eraro kaj la observanto ne vidas
            // novan ŝanĝon (distinctUntilChanged) — do planu la sekvan reprovon mem
            val poste = ludilo.stato.value.stato
            if (poste is LudantoStato.Eraro && generacio == reprovoGeneracio) {
                if (!poste.reprovebla || !provuReprovi()) traktiFinon(poste, erara = true, finantaFonto = fonto)
            }
        }
        return true
    }

    /** Nuligas planitan reprovon — vokata kiam la uzanto mem elektas ion por ludi. */
    private fun nuliguReprovon() {
        reprovoGeneracio++
        reprovoJob?.cancel()
        reprovoJob = null
        _reprovo.value = 0
    }

    /**
     * Komuna trakto por Finita kaj Eraro — markas la elsendon kaj aŭtoludas sekvan.
     *
     * @param finantaFonto la fonto kiu EFIKTIVE finiĝis — portata de la vokanto (la
     *   stato-emiso aŭ la servo), NE relegata el `ludilo.stato`: inter la fino kaj
     *   la traktado la aŭtoludo eble jam avancis al la sekva elsendo, kaj tiam ni
     *   markus la MALĜUSTAN elsendon (PR #89).
     */
    private suspend fun traktiFinon(stato: LudantoStato, erara: Boolean, finantaFonto: Sonfonto?) {
        if (finantaFonto == null) {
            // Fonto nekonata (ekz. rosta playerError post halti() sur Android, aŭ eraro en
            // fiksiFonton sur Desktop) — neniu elsendo finiĝis, do nenion marku kaj ne aŭtoludu
            // (alie "plej freŝa neludata" ekflus tuj post ol la uzanto premis "Halti") — (PR #89).
            logw("Ludvico", "Fino/eraro sen konata fonto — ignoras (neniu aŭtoludo)")
            return
        }
        // Protekto kontraŭ duobla traktado — la servo (EsperantoLudadoServo) kaj la
        // stato-observanto ambaŭ povas vidi la saman finon, ankaŭ MALFRUE (post kiam
        // la aŭtoludo jam avancis al la sekva elsendo). Atoma, ŝlosita sur la FINANTA
        // fonto (PR #89).
        val fontoId = fontoId(finantaFonto) ?: return
        if (markuTraktita(fontoId)) {
            logd("Ludvico", "Fonto jam traktita: $fontoId — ignoras duoblan vokon")
            return
        }
        val nunaElsendo = when (finantaFonto) {
            is Sonfonto.ElsendoFonto -> finantaFonto.elsendo
            is Sonfonto.LokaElsendo -> finantaFonto.elsendo
            else -> null
        }
        // Ne aŭtoludi post rekta kanalo — rekta elsendo ne havas sekvan
        if (finantaFonto is Sonfonto.RektaKanalo) {
            logi("Ludvico", "Rekta kanalo ${if (erara) "eraris" else "finiĝis"} — ne aŭtoludas")
            return
        }
        if (erara) {
            erarojSinsekvaj++
            if (erarojSinsekvaj >= MAKS_ERAROJ) {
                logw("Ludvico", "Atingis $MAKS_ERAROJ sinsekvajn erarojn — haltas por eviti eternan buklon")
                if (nunaElsendo != null) {
                    ludatojDeponejo.markiErara(nunaElsendo.id, nunaElsendo.kanaloSlug)
                }
                ludilo.halti()
                return
            }
            logw("Ludvico", "Ludado eraris ($erarojSinsekvaj/$MAKS_ERAROJ) — markas erara kaj daŭrigas")
            if (nunaElsendo != null) {
                ludatojDeponejo.markiErara(nunaElsendo.id, nunaElsendo.kanaloSlug)
            }
        } else {
            logi("Ludvico", "Ludado finiĝis (naturfino)")
            // Vera sukceso — la eraroj ne plu estas sinsekvaj ((PR #89) sen tio
            // 10 akumulitaj eraroj dum longa seanco haltegus la aŭtoludon)
            erarojSinsekvaj = 0
            if (nunaElsendo != null) {
                ludatojDeponejo.markiFinita(nunaElsendo.id, nunaElsendo.kanaloSlug)
            }
        }
        // Forigu la elsendon el la vico se ĝi estas tie
        if (nunaElsendo != null) {
            _vico.value = _vico.value.filterNot { it.id == nunaElsendo.id }
        }
        // Se aŭtomata daŭrigo estas malŝaltita, haltu post finio
        if (!aŭtomataDaŭrigo.value) {
            logi("Ludvico", "Aŭtomata daŭrigo malŝaltita — haltas")
            ludilo.halti()
            return
        }
        // Lanĉu sekvan en aparta korutino por eviti rekurson
        val elsendoPorLudi = nunaElsendo
        scope.launch {
            try { ludiSekvan(elsendoPorLudi) }
            catch (e: CancellationException) { throw e }
            catch (e: Throwable) { loge("Ludvico", "Malsukcesis ludi sekvan", e) }
        }
    }

    /**
     * Publika versio de [traktiFinon] — vokata de la servo (EsperantoLudadoServo)
     * kiam STATE_ENDED okazas, por ke la aŭtoludo funkciu eĉ se la aplika
     * procezo estas en kaŝmemoro aŭ la MediaController estas malrapida.
     * La servo devas transdoni la finantan fonton (el `currentMediaItem.mediaMetadata.extras`
     * per [SonfontoKodilo]) — la dedup-fenestro [markuTraktita] evitas duoblan traktadon.
     */
    suspend fun traktiFinonPublika(stato: LudantoStato, erara: Boolean, finantaFonto: Sonfonto?) =
        traktiFinon(stato, erara, finantaFonto)

    /** Redonas unikan ID por la fonto — uzata por eviti duoblan traktadon de la sama fino. */
    private fun fontoId(fonto: Sonfonto?): String? = when (fonto) {
        is Sonfonto.ElsendoFonto -> fonto.elsendo.id
        is Sonfonto.LokaElsendo -> fonto.elsendo.id
        is Sonfonto.RektaKanalo -> "rekta:${fonto.kanalo.slug}"
        null -> null
    }

    /**
     * Ludado vere ekis por la nuna elsendo — registrigu lasteLudita.
     * Tio igas la elsendon aperi en "Lastatempe ludata" kaj konservi ĝin videbla
     * en "Kio novas" dum ĝi ludas. Ne tuŝas pozicion aŭ daŭron.
     */
    private suspend fun markiLudataElsendon() {
        val info = ludilo.stato.value
        val elsendo = when (val fonto = info.nunaFonto) {
            is Sonfonto.ElsendoFonto -> fonto.elsendo
            is Sonfonto.LokaElsendo -> fonto.elsendo
            else -> return
        }
        ludatojDeponejo.markiLudita(elsendo.id, elsendo.kanaloSlug)
    }

    private fun komenciPozicianSpuradon() {
        pozicioSavanto?.cancel()
        pozicioSavanto = scope.launch {
            while (true) {
                delay(POZICIO_SAV_INTERVALO_MS)
                ĝisdatiguLastaPozicion()
                savuPozicion()
            }
        }
    }

    private fun haltiPozicianSpuradon() {
        pozicioSavanto?.cancel()
        pozicioSavanto = null
    }

    private suspend fun savuPozicion() {
        val info = ludilo.stato.value
        // Konservi la lastan pozicion dum nunaFonto ankoraŭ ekzistas
        if (info.nunaFonto != null) {
            lastaFonto = info.nunaFonto
            lastaPozicioMs = info.pozicioMs
            lastaDaŭroMs = info.daŭroMs
        }
        // Se nunaFonto estas null (halti forigis ĝin), uzu la konservitan retroiron
        val fonto = info.nunaFonto ?: lastaFonto ?: return
        val elsendo = when (fonto) {
            is Sonfonto.ElsendoFonto -> fonto.elsendo
            is Sonfonto.LokaElsendo -> fonto.elsendo
            else -> return
        }
        val pozicio = if (info.pozicioMs > 0) info.pozicioMs else lastaPozicioMs
        val daŭro = if (info.daŭroMs > 0) info.daŭroMs else lastaDaŭroMs
        if (pozicio > 0 && lastaSavitaPozicioMs != pozicio) {
            ludatojDeponejo.registriPozicion(elsendo.id, elsendo.kanaloSlug, pozicio, daŭro)
            lastaSavitaPozicioMs = pozicio
            logd("Ludvico", "Savis pozicion: ${elsendo.id} @ ${pozicio}ms")
        }
    }

    /** Ĝisdatigas la konservitan retroiron — vokata dum ludado. */
    private fun ĝisdatiguLastaPozicion() {
        val info = ludilo.stato.value
        if (info.nunaFonto != null) {
            lastaFonto = info.nunaFonto
            lastaPozicioMs = info.pozicioMs
            lastaDaŭroMs = info.daŭroMs
        }
    }

    /**
     * Komencas ludi elsendon. Se ekzistas savita pozicio (kaj la elsendo ne estas
     * finita), komencas de tiu pozicio. Se ne, komencas de la komenco.
     *
     * Ankaŭ savas la pozicion de la antaŭa elsendo se necesa.
     */
    suspend fun ludiElsendon(elsendo: Elsendo) {
        ludMutex.withLock {
            erarojSinsekvaj = 0
            nuliguReprovon()
            malpleniguTraktitajnFontojn() // nova eksplicita ludado — permesu trakti ĝian finon
            savuPozicion()
            // Se la elsendo estis finita, malmarku ĝin — la uzanto eksplicite reludas
            if (ludatojDeponejo.estasFinita(elsendo.id)) {
                ludatojDeponejo.malmarkiFinita(elsendo.id, elsendo.kanaloSlug)
            }
            ludiElsendonInterna(elsendo)
        }
    }

    /**
     * Eksplicite haltigas la ludadon — la ĝusta vojo por la "Halti"-butono.
     *
     * Kontraŭe al rekta `ludilo.halti()` tio ankaŭ nuligas planitan reprovon
     * (aliaflanke la reprovo rekomencigus la ludadon post la atendo — (PR #89))
     * kaj savas la pozicion antaŭ ol halti() forigas la fonton.
     */
    suspend fun haltuLudadon() {
        ludMutex.withLock {
            nuliguReprovon()
            savuPozicion()
            ludilo.halti()
        }
    }

    /**
     * Paŭzigas la nunan ludadon — tra la regilo, ne rekte al la ludilo (PR #92):
     * nuligas planitan reprovon, alikaze ĝi rekomencigus la ludadon dum la paŭzo.
     */
    suspend fun paŭziguLudadon() {
        ludMutex.withLock {
            nuliguReprovon()
            ludilo.paŭzigi()
        }
    }

    /**
     * Daŭrigas la ludadon post paŭzo — tra la regilo (PR #92):
     * nuligas planitan reprovon kaj rekomencas la kalkulon de sinsekvaj eraroj.
     */
    suspend fun daŭriguLudadon() {
        ludMutex.withLock {
            nuliguReprovon()
            erarojSinsekvaj = 0
            ludilo.ludi()
        }
    }

    /**
     * Ludas rektan kanalon (tuja elsendfluo) — tra la regilo, ne rekte al la ludilo (PR #92):
     * la reprovo-, eraro-kalkulo- kaj dedup-statoj restas koheraj.
     */
    suspend fun ludiRektan(kanalo: Kanalo) {
        ludMutex.withLock {
            erarojSinsekvaj = 0
            nuliguReprovon()
            malpleniguTraktitajnFontojn()
            try {
                // Grava evento — ĉiam al Sentry: ekludo de rekta kanalo
                logGrava("Ludvico", "Ekludo de rekta kanalo: ${kanalo.nomo}")
                metrikaCount("ludo", 1.0, mapOf("kanalo" to kanalo.slug, "rekta" to "true"))
                ludilo.fiksiFonton(Sonfonto.RektaKanalo(kanalo))
                ludilo.ludi()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logw("Ludvico", "Malsukcesis ludi rektan kanalon ${kanalo.slug}", e)
            }
        }
    }

    /**
     * Aldonas elsendon al la fino de la ludvico.
     * Se nenio ludas, tuj komencas ludi ĝin.
     */
    suspend fun aldoniAlVico(elsendo: Elsendo) {
        ludMutex.withLock {
            val nunaVico = _vico.value.toMutableList()
            if (elsendo.id !in nunaVico.map { it.id }) {
                nunaVico.add(elsendo)
                _vico.value = nunaVico
            }
            logi("Ludvico", "Aldonis al vico: ${elsendo.id} — vico nun ${nunaVico.size}")

            // Se nenio ludas, tuj komencu
            val stato = ludilo.stato.value.stato
            if (stato == LudantoStato.Haltita || stato == LudantoStato.Finita) {
                // Eksplicita nova ekuzo — malplenigu la dedup-fenestron (aliokaze la fino de
                // re-vicigita, jam-iam-fininta elsendo estus traktata kiel duobla voko)
                malpleniguTraktitajnFontojn()
                ludiSekvanInterna(null)
            }
        }
    }

    /**
     * Forigas elsendon el la ludvico.
     */
    fun forigiElVico(elsendoId: String) {
        _vico.value = _vico.value.filterNot { it.id == elsendoId }
        logi("Ludvico", "Forigis el vico: $elsendoId")
    }

    /**
     * Forigas ĉiujn el la ludvico.
     */
    fun malplenigiVicon() {
        _vico.value = emptyList()
        logi("Ludvico", "Malplenigis vicon")
    }

    /**
     * Decidas kion ludi sekve kaj komencas ludi.
     *
     * Se `nunaElsendo` estas donita kaj ankoraŭ ne estas finita (do la uzanto
     * eksplicite premis «Venonta»), ĝi estas markita kiel plene finaŭskultita —
     * nek la resumigo nek la aŭtoludo revenu al ĝi (sed eksplicita reludo ja
     * eblas, [ludiElsendon] malmarkas la finiton).
     *
     * Logiko:
     * 1. Se la eksplicita vico ne estas malplena → ludu la unuan
     * 2. Se la vico estas malplena → uzu LudvicoLogiko por aŭtomata decido
     * 3. Se nenio troviĝas → haltigu
     */
    suspend fun ludiSekvan(nunaElsendo: Elsendo?) {
        ludMutex.withLock {
            if (nunaElsendo != null && !ludatojDeponejo.estasFinita(nunaElsendo.id)) {
                logi("Ludvico", "Venonta: markas ${nunaElsendo.id} kiel finita (transsaltita de la uzanto)")
                ludatojDeponejo.markiFinita(nunaElsendo.id, nunaElsendo.kanaloSlug)
                _vico.value = _vico.value.filterNot { it.id == nunaElsendo.id }
            }
            ludiSekvanInterna(nunaElsendo)
        }
    }

    private suspend fun ludiSekvanInterna(nunaElsendo: Elsendo?) {
            // 1. Kontrolu la eksplicitan vicon
            val vico = _vico.value
            if (vico.isNotEmpty()) {
                val sekva = vico.first()
                _vico.value = vico.drop(1)
                logi("Ludvico", "Ludas sekvan el vico: ${sekva.id}")
                ludiElsendonInterna(sekva)
                return
            }

            // 2. Aŭtomata decido per LudvicoLogiko
            val samkanalaj = if (nunaElsendo != null) {
                elsendoDeponejo.getElsendojn(nunaElsendo.kanaloSlug)
            } else {
                emptyList()
            }

            val ĉiujElsendoj = ĉiujSargitajElsendoj()
            val plejŝatataj = plejŝatatajDeponejo.observiPlejŝatatajn().value
            val ludatoj = ludatojDeponejo.observiLudatojn().value

            val sekva = LudvicoLogiko.deciduSekvan(
                nunaElsendo = nunaElsendo,
                samkanalajElsendoj = samkanalaj,
                ĉiujElsendoj = ĉiujElsendoj,
                plejŝatatajKanaloj = plejŝatataj,
                ludatoj = ludatoj,
            )

            if (sekva != null) {
                // La ekludo mem estas protokolita per logGrava en ludiElsendonInterna —
                // Sentry.captureMessage ĉi tie kreus po-ŝanĝan eventon kaj plenigus la kvoton
                logi("Ludvico", "Aŭtomata sekva: ${sekva.id} — ${sekva.titolo}")
                ludiElsendonInterna(sekva)
            } else {
                logi("Ludvico", "Nenio por ludi sekve — haltas")
                ludilo.halti()
            }
    }

    /**
     * Interna helpilo: ludas elsendon kun resumigo.
     * Ne uzas mutex — vokenda el mutex-kunteksto.
     *
     * Neniu lasteLudita estas skribata ĉi tie — tio okazas nur kiam la ludado
     * vere ekis (stato Ludas, vidu [traktiStatoŜanĝon]), por ke la elsendo
     * ne tro frue moviĝu al "Lastatempe ludata".
     */
    private suspend fun ludiElsendonInterna(elsendo: Elsendo) {
        // Grava evento — ĉiam al Sentry: ekludo de elsendo kun la kanalo
        logGrava("Ludvico", "Ekludo: '${elsendo.titolo}' (kanalo: ${elsendo.kanaloNomo ?: elsendo.kanaloSlug})")
        metrikaCount("ludo", 1.0, mapOf("kanalo" to elsendo.kanaloSlug))
        val ludato = ludatojDeponejo.getLudato(elsendo.id)
        // C59a: transsaltu la ripetiĝantan enkondukon de la kanalo, se agordita —
        // sed nur se la uzanto JAM aŭskultis ion de tiu kanalo dum la pasinta
        // semajno (novaj aŭskultantoj unue aŭdu la enkonduk-identecon).
        // Dato-movita el la kanalkonfiguro; 0 = konduto senŝanĝa.
        // Forŝaltebla per la agordo „Transsalti enkondukon".
        val saltuMs = if (transsaltuEnkondukojn.value && aŭskultisDumPasintaSemajno(elsendo.kanaloSlug)) {
            ((kanaloDeponejo.observiKanalojn().value
                .find { it.slug == elsendo.kanaloSlug }
                ?.transsaltajSekundojPor(elsendo.dato) ?: 0.0f) * 1000.0f).toLong()
        } else {
            0L
        }
        val savitaPozicioMs = ludato?.takeIf { !it.finita }
            ?.let { LudvicoLogiko.komencaPozicio(it.pozicioMs, it.daŭroMs) } ?: 0L
        val komencoPozicio = if (ludato != null && !ludato.finita && ludato.pozicioMs > 0) {
            logi("Ludvico", "Resumas sekvan: ${elsendo.id} @ ${ludato.pozicioMs}ms")
            maxOf(ludato.pozicioMs, saltuMs)
        } else {
            saltuMs
        }
        // Sciigu la UI-on nur se la transsalto EFektive movis la komencan pozicion
        // (rekomenco de pozicio post la enkonduko ne transsaltis ion ajn).
        if (saltuMs > 0 && komencoPozicio > savitaPozicioMs) {
            logi("Ludvico", "Transsaltas enkondukon de ${elsendo.kanaloSlug}: komenco je ${komencoPozicio}ms")
            _transsaltajSciigoj.tryEmit(
                TranssaltaSciigo(
                    kanaloSlug = elsendo.kanaloSlug,
                    kanaloNomo = elsendo.kanaloNomo ?: elsendo.kanaloSlug,
                    sekundoj = (saltuMs / 1000.0f).toInt(),
                )
            )
        }

        val lokaVojo = getLokaDosieroVojo(elsendo.id)
        val fonto = if (lokaVojo != null) {
            Sonfonto.LokaElsendo(elsendo, lokaVojo)
        } else {
            Sonfonto.ElsendoFonto(elsendo)
        }
        try {
            ludilo.fiksiFonton(fonto, komencoPozicio)
            ludilo.ludi()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            logw("Ludvico", "Malsukcesis ludi: ${elsendo.id}", e)
        }
    }

    /**
     * Kolektas ĉiujn ŝargitajn elsendojn el ĉiuj kanaloj en la kaŝmemoro.
     * Uzas la ElsendoDeponejo por akiri la kaŝenitajn elsendojn.
     */
    private suspend fun ĉiujSargitajElsendoj(): List<Elsendo> {
        val kanaloj = kanaloDeponejo.observiKanalojn().value
        return kanaloj.flatMap { kanalo ->
            try {
                elsendoDeponejo.getElsendojn(kanalo.slug)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logw("Ludvico", "Malsukcesis akiri elsendojn por ${kanalo.slug}", e)
                emptyList()
            }
        }
    }

    fun halti() {
        haltiPozicianSpuradon()
        nuliguReprovon()
        observanto?.cancel()
        observanto = null
    }

    /** Eksplicite savu la nunan pozicion (ekz. antaŭ ol la apo fermiĝas). */
    suspend fun savuPozicionNun() {
        ĝisdatiguLastaPozicion()
        savuPozicion()
    }

    /**
     * Ĉu la uzanto aŭskultis iun elsendon de la kanalo dum la pasinta semajno —
     * kondiĉo de la enkonduk-transsalto (C59a): novaj aŭskultantoj unue aŭdu
     * la enkonduk-identecon de la kanalo.
     */
    @OptIn(kotlin.time.ExperimentalTime::class)
    private fun aŭskultisDumPasintaSemajno(kanaloSlug: String): Boolean {
        val limo = Clock.System.now().toEpochMilliseconds() - TRANSSALTA_SEMAJNO_MS
        return ludatojDeponejo.observiLudatojn().value.values.any {
            it.kanaloSlug == kanaloSlug && it.lasteLudita >= limo
        }
    }

    companion object {
        /** Kiom ofte savas pozicion dum ludado (ms). */
        const val POZICIO_SAV_INTERVALO_MS = 5000L
        /** Maksimumo de sinsekvaj eraroj antaŭ ol halti por eviti eternan buklon. */
        const val MAKS_ERAROJ = 10
        /** Grandeco de la dedup-fenestro por finoj (PR #89). */
        const val TRAKTITAJ_FONTOJ_MAKS = 4
        /** Kiom longe „ĵusa aŭskolto" validas por la enkonduk-transsalto (C59a). */
        const val TRANSSALTA_SEMAJNO_MS = 7L * 24 * 60 * 60 * 1000
    }
}
