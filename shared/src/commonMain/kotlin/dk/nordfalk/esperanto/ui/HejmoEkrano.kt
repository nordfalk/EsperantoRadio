package dk.nordfalk.esperanto.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import androidx.compose.ui.tooling.preview.Preview
import dk.nordfalk.esperanto.domain.model.DiagnozoRezulto
import dk.nordfalk.esperanto.domain.model.DiagnozoTipo
import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.domain.model.ElŝutStato
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.domain.model.LudataElsendo
import dk.nordfalk.esperanto.domain.model.LudantoInformo
import dk.nordfalk.esperanto.domain.model.LudantoStato
import dk.nordfalk.esperanto.domain.model.Sonfonto
import dk.nordfalk.esperanto.domain.repository.ElsendoDeponejo
import dk.nordfalk.esperanto.domain.repository.ElŝutDeponejo
import dk.nordfalk.esperanto.domain.repository.KanaloDeponejo
import dk.nordfalk.esperanto.domain.repository.LudatojDeponejo
import dk.nordfalk.esperanto.domain.player.LudiloRegilo
import dk.nordfalk.esperanto.AppStato
import dk.nordfalk.esperanto.data.repository.ElsendoDeponejoImpl
import dk.nordfalk.compose.material3.DrawerState
import dk.nordfalk.compose.material3.ModalNavigationDrawer
import dk.nordfalk.compose.material3.rememberDrawerState
import dk.nordfalk.esperanto.logd
import dk.nordfalk.esperanto.logi
import dk.nordfalk.esperanto.loge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.todayIn

/**
 * Ĉu la dato estas ene de la donita nombro da tagoj?
 * Hodiaŭaj kaj estontaj datoj validas; neparseblaj datoj ne.
 */
@OptIn(ExperimentalTime::class)
fun estasEneDe(
    dato: String,
    eneDeTagoj: Int,
    nunaDatumo: LocalDate = Clock.System.todayIn(TimeZone.UTC),
): Boolean {
    val tagoj = runCatching { LocalDate.parse(dato) }.getOrNull()?.daysUntil(nunaDatumo) ?: return false
    return tagoj < eneDeTagoj
}

/**
 * Ĉu la dato estas ene de la pasintaj 6 monatoj (180 tagoj)?
 * Regas kiuj elsendoj aperas en "Kio novas".
 */
@OptIn(ExperimentalTime::class)
fun estasEneDeSesMonatoj(
    dato: String,
    nunaDatumo: LocalDate = Clock.System.todayIn(TimeZone.UTC),
): Boolean = estasEneDe(dato, 180, nunaDatumo)

/**
 * Ĉu la dato estas ene de la pasinta jaro (365 tagoj)?
 * Regas kiuj kanaloj estas "aktivaj" (kontraŭe: arkivaj, pli aĝaj ol unu jaro).
 */
@OptIn(ExperimentalTime::class)
fun estasEneDeUnuJaro(
    dato: String,
    nunaDatumo: LocalDate = Clock.System.todayIn(TimeZone.UTC),
): Boolean = estasEneDe(dato, 365, nunaDatumo)

/**
 * Kalkulas la aĝon de elsendo kiel homlegebla teksto — ĉiam redonas tekston,
 * ankaŭ por elsendoj pli malnovaj ol 6 monatoj ("6 monatoj", "1 jaro", ktp.).
 * Redonas null nur se la dato ne parseblas.
 *
 * Uzata por la flava markilo sur la kartoj: ĝi ĉiam montras la aĝon de la
 * elsendo, neniam kiom multe oni aŭskultis.
 */
@OptIn(ExperimentalTime::class)
fun kalkuliAĝon(
    dato: String,
    nunaDatumo: LocalDate = Clock.System.todayIn(TimeZone.UTC),
): String? {
    val parsita = runCatching { LocalDate.parse(dato) }.getOrNull() ?: return null
    val tagoj = maxOf(0, parsita.daysUntil(nunaDatumo))
    val monatoj = tagoj / 30
    val jaroj = tagoj / 365
    return when {
        tagoj == 0 -> "hodiaŭ"
        tagoj == 1 -> "hieraŭ"
        tagoj <= 14 -> "$tagoj tagoj"
        tagoj < 60 -> "${tagoj / 7} semajnoj"
        monatoj < 12 -> "$monatoj monatoj"
        jaroj <= 1 -> "1 jaro"
        else -> "$jaroj jaroj"
    }
}

/**
 * Teksto pri ludata elsendo por montri sur karto.
 *
 * - Se finludita: "aŭdis"
 * - Se parte ludita kun konata daŭro: "aŭdis XX%"
 * - Alie: null (ne ludita aŭ mankas informo)
 */
private fun ludataTeksto(ludata: LudataElsendo): String? {
    if (ludata.lasteLudita <= 0) return null
    return when {
        ludata.finita -> "aŭdis"
        ludata.pozicioMs > 0 && ludata.daŭroMs > 0 -> {
            val procento = (ludata.pozicioMs.toFloat() / ludata.daŭroMs * 100).toInt().coerceIn(0, 99)
            "aŭdis $procento%"
        }
        else -> null
    }
}

/**
 * Datumo por unu karto en "Ĉiuj kanaloj" — kanalo + ĝia plej nova elsendo.
 */
data class KanalKarto(val kanalo: Kanalo, val plejNovaElsendo: Elsendo?)

/**
 * Dividas kanalkartojn en aktivaj kaj arkivaj.
 * Aktiva = la kanalo havas elsendon dum la pasinta jaro
 * (la plej nova elsendo estas malpli ol 365 tagojn for);
 * arkiva = la plej nova elsendo estas pli aĝa ol unu jaro.
 */
@OptIn(ExperimentalTime::class)
fun dividuKanalojn(
    kartaro: List<KanalKarto>,
    nunaDatumo: LocalDate = Clock.System.todayIn(TimeZone.UTC),
): Pair<List<KanalKarto>, List<KanalKarto>> =
    kartaro.partition { karto ->
        karto.plejNovaElsendo?.let { estasEneDeUnuJaro(it.dato, nunaDatumo) } == true
    }

/**
 * Stato por la hejmekrano. Dum starto ĝi ŝargas ĉiujn kanalojn kaj iliajn
 * RSS-fluojn, kolektas ĉiujn elsendojn, kaj disponigas:
 * - [novajElsendoj] — ĉiuj elsendoj ordigitaj laŭ dato (plej nova unue) por "Kio novas"
 * - [popularajElsendoj] — hazardaj elsendoj por "Kio popularas"
 * - [aktivajKanaloj] / [arkivajKanaloj] — unu karto po kanalo kun la plej nova elsendo,
 *   dividitaj laŭ ĉu la kanalo aktivas (elsendo dum la pasinta jaro; arkivo = pli aĝa ol unu jaro)
 */
@OptIn(ExperimentalTime::class)
class HejmoViewModel(
    private val kanaloDeponejo: KanaloDeponejo,
    private val elsendoDeponejo: ElsendoDeponejo,
    private val ludatojDeponejo: LudatojDeponejo? = null,
    /** Horloĝo por la "nuna dato" — injektebla en testoj (C26). */
    private val hodiaŭ: () -> LocalDate = { Clock.System.todayIn(TimeZone.UTC) },
) {
    val kanaloj: StateFlow<List<Kanalo>> = kanaloDeponejo.observiKanalojn()

    private val _novajElsendoj = MutableStateFlow<List<Elsendo>>(emptyList())
    val novajElsendoj = _novajElsendoj.asStateFlow()

    /**
     * Kreskas po ĉiu plenigu en kiu eniĝas almenaŭ unu elsendo ne iam ajn vidita
     * (vera alveno). Re-vidiĝo de elsendo kaŝita en "Kio novas" (ludita, aĝo-limo,
     * per-kanala take(4)) NE kreskigas la kalkulon. La hejmo rulumas al la unua
     * karto kiam tiu ĉi kalkulo kreskas (vidu HejmoEkrano).
     */
    private val _novajAldonojKalkulo = MutableStateFlow(0)
    val novajAldonojKalkulo = _novajAldonojKalkulo.asStateFlow()

    /** ID-oj de ĉiuj iam ajn viditaj elsendoj — por rekoni verajn alvenojn en plenigu. */
    private val viditajElsendojIdj = HashSet<String>()

    private val _popularajElsendoj = MutableStateFlow<List<Elsendo>>(emptyList())
    val popularajElsendoj = _popularajElsendoj.asStateFlow()

    /** Lastatempe ludataj elsendoj — ordigitaj laŭ lasteLudita (plej freŝa unue). */
    private val _lastatempeLudataj = MutableStateFlow<List<Elsendo>>(emptyList())
    val lastatempeLudataj = _lastatempeLudataj.asStateFlow()

    /**
     * Kruda listo de ĉiuj elsendoj de ĉiuj kanaloj (ordigita laŭ dato, plej nova
     * unue) — uzata por reaktualigi kiam ludatoj ŝanĝiĝas, kaj por la plena
     * "Kio novas"-paĝo (KioNovasEkrano), kiu montras ĈIUJ elsendoj sen la
     * hejmaj limoj (per-kanala take(4), aĝo-limo, ludit-filtrilo).
     */
    private val _ĉiujElsendoj = MutableStateFlow<List<Elsendo>>(emptyList())
    val ĉiujElsendoj = _ĉiujElsendoj.asStateFlow()

    /**
     * ID de la elsendo kiu nun estas ŝargita en la ludilo (ludas aŭ paŭzita).
     * Ĝi restas en "Kio novas" dum ĝi estas la nuna ludata elsendo.
     */
    private var nunaLudataId: String? = null

    /**
     * Antaŭmiksita ordo por "Aliaj elsendoj" (Kio popularas) — unufoje po ŝarĝado.
     * Evitas ke la sekcio re-miksigas ĉe ĉiu rekomputado (ekz. pozicio-savoj).
     */
    private var aliajKandidatoj: List<Elsendo> = emptyList()

    /** Aktivaj kanaloj — kun elsendo dum la pasinta jaro (montrataj unue). */
    private val _aktivajKanaloj = MutableStateFlow<List<KanalKarto>>(emptyList())
    val aktivajKanaloj = _aktivajKanaloj.asStateFlow()

    /** Arkivaj kanaloj — kies plej nova elsendo estas pli aĝa ol unu jaro (post la dividilo). */
    private val _arkivajKanaloj = MutableStateFlow<List<KanalKarto>>(emptyList())
    val arkivajKanaloj = _arkivajKanaloj.asStateFlow()

    private val _ŝargas = MutableStateFlow(false)
    val ŝargas = _ŝargas.asStateFlow()

    /**
     * Fona skopo en la ViewModel — transvivas navigadon. rememberCoroutineScope
     * (Compose) nuligus la ŝargadon kiam la uzanto forlasas la ekranon kaj la
     * Ktor-motoro poste ĵetus ForgottenCoroutineScopeException (KMP-X/KMP-W).
     * Main-dispatcher kiel la oficiala viewModelScope; la suspendaj ret-vokoj
     * mem liberigas la fadenon.
     */
    private val skopo = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Dedupigo + TTL: re-eniro al la ekrano ne reŝargas ĵus ŝargitan datenon. */
    private val ŝargilo = ŜargaKontrolilo()

    /** @param fortoRefresigi true = ignoru la memoran kaŝmemoron kaj elŝutu ĉiujn fluojn denove (malsupren-tiro). */
    fun ŝargi(fortoRefresigi: Boolean = false) {
        skopo.launch { ŝargilo.rulu("HejmoViewModel", fortoRefresigi) { ŝargiInterna(fortoRefresigi) } }
    }

    private suspend fun ŝargiInterna(fortoRefresigi: Boolean) {
        val kanaloj = kanaloDeponejo.getKanalojn()
        logi("HejmoViewModel", "Ŝargas elsendojn por ${kanaloj.size} kanaloj (fortoRefresigi=$fortoRefresigi)")

        // Paŝo 1: Legu diskan kaŝmemoron — PROGRESIVE: ĉiu preta kanalo tuj montriĝas
        _ŝargas.value = true
        val kolektitaj = mutableListOf<Elsendo>()
        val kaŝitaj = (elsendoDeponejo as? ElsendoDeponejoImpl)?.leguĈiujnKaŝitajnElsendojn(kanaloj) { ero ->
            kolektitaj.addAll(ero)
            plenigu(kanaloj, kolektitaj.toList())
        } ?: emptyList()
        if (kaŝitaj.isNotEmpty()) {
            plenigu(kanaloj, kaŝitaj)
            logi("HejmoViewModel", "Diska kaŝmemoro: ${kaŝitaj.size} elsendoj — tuj montras")
        }

        // Paŝo 2: Reto-elŝuto (malrapida)
        try {
            val retElsendoj = coroutineScope {
                kanaloj
                    .filter { it.havasPodkastojn }
                    .map { kanalo -> async { elsendoDeponejo.ŝargiElsendojnPorKanal(kanalo, fortoRefresigi) } }
                    .awaitAll()
                    .flatten()
            }
            logi("HejmoViewModel", "Ŝargis ${retElsendoj.size} elsendojn entute")
            plenigu(kanaloj, retElsendoj)
        } catch (e: Exception) {
            loge("HejmoViewModel", "Malsukcesis ŝargi hejmon", e)
        } finally {
            _ŝargas.value = false
        }
    }

    /**
     * Rekte plenigas la fluojn sen asinkrona ŝargado — uzata por antaŭvidoj.
     */
    @OptIn(ExperimentalTime::class)
    fun plenigu(kanaloj: List<Kanalo>, elsendoj: List<Elsendo>) {
        // Vera alveno: almenaŭ unu ID ne iam ajn vidita — este diferenca de ŝanĝo
        // nur en la FILTRITA listo, ĉar elsendo kaŝita ekz. per take(4) povas
        // revidiĝi sen ke io nova alvenis
        if (elsendoj.count { viditajElsendojIdj.add(it.id) } > 0) _novajAldonojKalkulo.value++
        _ĉiujElsendoj.value = elsendoj.sortedByDescending { it.dato }
        // Antaŭmiksu la kandidatojn por "Aliaj elsendoj" unufoje po ŝarĝado,
        // kun semo derivita de la enhavo — la ordo restas stabila inter rekomputadoj.
        aliajKandidatoj = elsendoj.shuffled(Random(elsendoj.hashCode().toLong()))
        val nunaDatumo = hodiaŭ()

        val ĉiujKanalojKartog = kanaloj
            .filter { it.havasPodkastojn }
            .map { kanalo ->
                KanalKarto(kanalo, elsendoj.filter { it.kanaloSlug == kanalo.slug }.maxByOrNull { it.dato })
            }
            .filter { it.plejNovaElsendo != null }
        val (aktivaj, arkivaj) = dividuKanalojn(ĉiujKanalojKartog, nunaDatumo)
        _aktivajKanaloj.value = aktivaj
        _arkivajKanaloj.value = arkivaj

        aktualigiuLudatajnInterna()
    }

    /**
     * Reaktualigas "Kio novas", "Lastatempe ludata" kaj "Kio popularas" surbaze
     * de la nunaj ludatoj kaj de la nune ludata elsendo.
     *
     * - Jam luditaj elsendoj malaperas de "Kio novas" kaj aperas en "Lastatempe ludata";
     *   la nune ludata elsendo tamen RESTAS en "Kio novas" (kaj ankaŭ aperas en "Lastatempe ludata")
     * - Maksimume 4 plej novaj elsendoj po kanalo en "Kio novas"
     */
    @OptIn(ExperimentalTime::class)
    fun aktualigiuLudatajn(nunaElsendoId: String?) {
        nunaLudataId = nunaElsendoId
        aktualigiuLudatajnInterna()
    }

    @OptIn(ExperimentalTime::class)
    private fun aktualigiuLudatajnInterna() {
        val elsendoj = _ĉiujElsendoj.value
        if (elsendoj.isEmpty()) return
        val nunaDatumo = hodiaŭ()

        val ludatoj = ludatojDeponejo?.observiLudatojn()?.value ?: emptyMap()
        val luditajIdj = ludatoj.values
            .filter { it.lasteLudita > 0 }
            .map { it.elsendoId }
            .toSet()

        // "Kio novas" — ekskludu luditajn (krom la nune ludata), maks 4 po kanalo
        val novaj = elsendoj
            .filter { estasEneDeSesMonatoj(it.dato, nunaDatumo) && (it.id !in luditajIdj || it.id == nunaLudataId) }
            .groupBy { it.kanaloSlug }
            .flatMap { (_, grupo) -> grupo.sortedByDescending { it.dato }.take(4) }
            .sortedByDescending { it.dato }
            .take(50)
        _novajElsendoj.value = novaj

        // "Lastatempe ludata" — elsendoj kiuj estis luditaj, ordigitaj laŭ lasteLudita
        val lastatempe = ludatoj.values
            .filter { it.lasteLudita > 0 }
            .sortedByDescending { it.lasteLudita }
            .mapNotNull { ludato -> elsendoj.find { it.id == ludato.elsendoId } }
            .take(20)
        _lastatempeLudataj.value = lastatempe

        // "Kio popularas" — ekskludu novajn, kanalajn kaj luditajn.
        // Uzas la antaŭmiksitan kandidatliston (vidu plenigu) — la ordo de la
        // restantaj kartoj ne ŝanĝiĝas kiam la ekskludoj ŝanĝiĝas.
        val kanalajIdj = (aktivajKanaloj.value + arkivajKanaloj.value)
            .mapNotNull { it.plejNovaElsendo?.id }
            .toSet()
        val ekskluditaj = (novaj.take(20).map { it.id } + kanalajIdj + luditajIdj).toSet()
        _popularajElsendoj.value = aliajKandidatoj
            .filter { it.id !in ekskluditaj }
            .take(20)
    }
}

/**
 * Determinas ĉu la donita elsendo nun ludas aŭ paŭzas, surbaze de la ludanto-stato.
 * Redonas (ludas, paŭzita).
 */
private fun elsendoLudas(elsendoId: String, stato: LudantoInformo): Pair<Boolean, Boolean> {
    val fonto = stato.nunaFonto
    val kongruas = when (fonto) {
        is Sonfonto.ElsendoFonto -> fonto.elsendo.id == elsendoId
        is Sonfonto.LokaElsendo -> fonto.elsendo.id == elsendoId
        else -> false
    }
    val s = stato.stato
    return Pair(kongruas && s is LudantoStato.Ludas, kongruas && s is LudantoStato.Haltita)
}


/**
 * Nova hejmekrano laŭ Figma-dizajno "Muzaiko — Antonia".
 *
 * Horizontalaj rulantaj sekcioj:
 * - "Kio novas" — novaj elsendoj de ĉiuj kanaloj (horizontala LazyRow de kartoj)
 * - "Lastatempe ludata" — laste luditaj (nur se ekzistas)
 * - "Kio popularas" — hazardaj elsendoj (horizontala LazyRow de kartoj)
 * - "Ĉiuj kanaloj" — unu karto po kanalo kun la plej nova elsendo
 *
 * Malsupra naviga breto (NavigationBar) kun 4 langetoj.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HejmoEkrano(
    kanaloDeponejo: KanaloDeponejo,
    elsendoDeponejo: ElsendoDeponejo,
    onKanalo: (Kanalo) -> Unit = {},
    /** Klako sur la sekcio-titolo "Kanaloj" — navigas al la kanala vido (Kanalaro). */
    onKanalaro: () -> Unit = {},
    /** Klako sur la sekcio-titolo "Kio novas" — navigas al la plena Kio-novas-paĝo. */
    onKioNovas: () -> Unit = {},
    tirkestStato: DrawerState = rememberDrawerState(DrawerValue.Closed),
    tirkestEnhavo: @Composable () -> Unit = {},
    onElsendo: (Elsendo) -> Unit = {},
    onLudi: (Elsendo) -> Unit = {},
    onAgordoj: () -> Unit = {},
    onSerĉo: () -> Unit = {},
    onAlarmoj: () -> Unit = {},
    onElŝutoj: () -> Unit = {},
    onKaŝuHejmajnAvertojn: () -> Unit = {},
    diagnozoProblemoj: StateFlow<List<DiagnozoRezulto>> = MutableStateFlow(emptyList()),
    kaŝitajAvertoj: StateFlow<Set<DiagnozoTipo>> = MutableStateFlow(emptySet()),
    /** Havebla ĝisdatigo el la konfiguro (`aktualaVersio`) aŭ `null` (C61a). */
    novaVersio: StateFlow<String?> = MutableStateFlow(null),
    /** Klako sur la ĝisdatigo-karto — malfermas la dialogon kun la apaj novaĵoj. */
    onNovaVersio: () -> Unit = {},
    onElŝuti: (Elsendo) -> Unit = {},
    onAldoniAlVico: (Elsendo) -> Unit = {},
    ludatojDeponejo: LudatojDeponejo? = null,
    ludilo: LudiloRegilo? = null,
    /** Elŝut-deponejo — por la progres-karto, kiu montriĝas dum daŭranta elŝuto. */
    elŝutDeponejo: ElŝutDeponejo? = null,
    /** La ludvico — por la ludvico-butono en la supra breto (montriĝas nur se ne malplena). */
    ludvicoVico: StateFlow<List<Elsendo>>? = null,
    onLudvico: () -> Unit = {},
    viewModel: HejmoViewModel? = null,
    /** Hodiaŭa dato por aĝ-kalkuloj — injektebla en testoj. */
    nunaDatumo: LocalDate = Clock.System.todayIn(TimeZone.UTC),
) {
    val vm = viewModel ?: AppStato.hejmoViewModel ?: remember { HejmoViewModel(kanaloDeponejo, elsendoDeponejo, ludatojDeponejo, hodiaŭ = { nunaDatumo }) }
    val kanaloj by vm.kanaloj.collectAsState()
    val novajElsendoj by vm.novajElsendoj.collectAsState()
    val ĉiujElsendoj by vm.ĉiujElsendoj.collectAsState()
    // En "Kio novas" la LASTA (plej malnova) montrata elsendo po kanalo ricevas
    // flosantan «>»-butonon super la titolo, kiu navigas al la elsendlisto de
    // la kanalo. La listo estas ordigita laŭ dato (plej nova unue), do la lasta
    // okazo po kanaloSlug estas la plej malnova montrata elsendo.
    val lastajMontratajElsendIdjPoKanalo = remember(novajElsendoj) {
        novajElsendoj.asReversed().distinctBy { it.kanaloSlug }.mapTo(HashSet()) { it.id }
    }
    val popularajElsendoj by vm.popularajElsendoj.collectAsState()
    val lastatempeLudataj by vm.lastatempeLudataj.collectAsState()
    val aktivajKanaloj by vm.aktivajKanaloj.collectAsState()
    val arkivajKanaloj by vm.arkivajKanaloj.collectAsState()
    val ŝargas by vm.ŝargas.collectAsState()
    val problemoj by diagnozoProblemoj.collectAsState()
    val kaŝitaj by kaŝitajAvertoj.collectAsState()
    val neKaŝitajProblemoj = problemoj.filter { it.tipo !in kaŝitaj }
    val ĝisdatigoVersio by novaVersio.collectAsState()

    val ludatojMapo by (ludatojDeponejo?.observiLudatojn()?.collectAsState() ?: remember { mutableStateOf(emptyMap()) })

    // Daŭranta elŝuto (unua el pluraj) — ĝia progreso montriĝas sur la frontpaĝo
    // anstataŭ la problem-karto (decido 2026-12-26)
    val elŝutojMapo by (elŝutDeponejo?.observiElŝutojn()?.collectAsState() ?: remember { mutableStateOf(emptyMap()) })
    val daŭrantaElŝuto = elŝutojMapo.values.mapNotNull { e ->
        (e.stato as? ElŝutStato.Elŝutanta)?.let { e to it }
    }.firstOrNull()

    // La nune ludata elsendo (el la ludilo) — ĝi restas videbla en "Kio novas"
    val ludantoStato by (ludilo?.stato?.collectAsState() ?: remember { mutableStateOf(LudantoInformo(stato = LudantoStato.Haltita)) })
    val nunaElsendoId = when (val fonto = ludantoStato.nunaFonto) {
        is Sonfonto.ElsendoFonto -> fonto.elsendo.id
        is Sonfonto.LokaElsendo -> fonto.elsendo.id
        else -> null
    }

    // Reaktualigu "Kio novas" kaj "Lastatempe ludata" kiam ludatoj aŭ la nuna ludata elsendo ŝanĝiĝas
    LaunchedEffect(ludatojMapo, nunaElsendoId) {
        vm.aktualigiuLudatajn(nunaElsendoId)
    }

    // "Kio novas": kiam eniĝas novaj elsendoj (la VM kalkulas la alvenojn surbaze
    // de la fonto-datumoj — la listo ŝanĝiĝas ankaŭ pro forlasoj kaj re-vidiĝoj,
    // ekz. luditaj elsendoj aŭ la per-kanala limo), rulu la vicon trankvile al la
    // unua karto. drop(1) preterlasas la kalkulon jam faritan antaŭ la komponado —
    // restarigo de la ekrano aŭ re-eniro konservas la rulpozicion de la vico.
    // Gestoj de la uzanto povas interrompi la animacion: tio NE mortigu la
    // kolektanton (sia propra nuligo — ekz. forlaso de la ekrano — disvastiĝu).
    val kioNovasVicoStato = rememberLazyListState()
    LaunchedEffect(Unit) {
        vm.novajAldonojKalkulo.drop(1).collect {
            try {
                kioNovasVicoStato.animateScrollToItem(0)
            } catch (e: CancellationException) {
                coroutineContext.ensureActive()
                logd("HejmoEkrano", "Aŭtomata rulumado interrompita de uzanta gesto: ${e.message}")
            }
        }
    }

    // "Lastatempe ludata": kiam nova karto aldoniĝas maldekstre, rulu la vicon por montri ĝin
    val luditajVicoStato = rememberLazyListState()
    // La ĉefa kolumno (C56-beta): musa radeto/treno sur la retversio kaj Desktop
    val hejmaKolumnStato = rememberLazyListState()
    var antaŭaUnuaLudataId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(lastatempeLudataj) {
        val unuaId = lastatempeLudataj.firstOrNull()?.id
        if (unuaId != null && unuaId != antaŭaUnuaLudataId) {
            antaŭaUnuaLudataId = unuaId
            luditajVicoStato.animateScrollToItem(0)
        }
    }

    if (viewModel == null) {
        LaunchedEffect(Unit) {
            vm.ŝargi()
        }
    }

    /** Ludata teksto (se ludita) aŭ aĝo de la elsendo (se ne ludita). */
    fun montruTekston(elsendo: Elsendo, ludata: LudataElsendo?): String? =
        ludata?.let { ludataTeksto(it) } ?: kalkuliAĝon(elsendo.dato, nunaDatumo)

    /**
     * Karto de kanalo en la "Kanaloj"-vico. La flava markilo ĉiam montras la
     * tempon de la plej nova elsendo — neniam kiom multe oni aŭskultis ĝin.
     */
    @Composable
    fun kanaloKarto(kanto: KanalKarto) {
        val elsendo = kanto.plejNovaElsendo ?: return
        ElsendoKarto(
            elsendo = elsendo,
            kanalo = kanto.kanalo,
            montruTekston = kalkuliAĝon(elsendo.dato, nunaDatumo),
            ludilo = ludilo,
            onLudi = onLudi,
            onElŝuti = { onElŝuti(elsendo) },
            onAldoniAlVico = { onAldoniAlVico(elsendo) },
            onClick = { logi("Klako", "kanalo ${kanto.kanalo.slug}"); onKanalo(kanto.kanalo) },
        )
    }

    val snackbarStato = remember { SnackbarHostState() }
    val amplekso = rememberCoroutineScope()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarStato) },
        topBar = {
            TopAppBar(
                navigationIcon = { TirkestButono(tirkestStato) },
                // En alfaversio (debug-konstruo) la titolo montras «EsperαntoRαdio alfa»;
                // sur la retumilo ĝi signalas, ke la retversio estas beta, ne finpreta (C56)
                title = {
                    Text(
                        when {
                            AppStato.estasAlfaKonstruo -> "EsperαntoRαdio alfa"
                            platformo == Platformo.RETUMILO -> "EsperantoRadio beta (ne finpreta)"
                            else -> "EsperantoRadio"
                        },
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    // Ludvico-butono unue — nur videbla se la vico enhavas elementojn
                    ludvicoVico?.let { LudvicoButono(vico = it, onLudvico = onLudvico) }
                    // Refreŝigo-butono apud la serĉo — nur en la reta versio kaj ĉe
                    // Desktop; sur poŝtelefonoj (Android/iOS) sufiĉas malsupren-tiri.
                    // La progresoŝovilo de PullToRefreshBox montras la ŝargon.
                    if (platformo == Platformo.RETUMILO || platformo == Platformo.DESKTOPO) {
                        IconButton(
                            onClick = { logi("Klako", "refreŝigo-butono"); vm.ŝargi(fortoRefresigi = true) },
                            enabled = !ŝargas,
                        ) { Icon(Icons.Filled.Refresh, contentDescription = "Refreŝigi") }
                    }
                    // Serĉo-butono plej supre; elŝutoj restas atingeblaj per la naviga tirkesto
                    IconButton(onClick = { logi("Klako", "serĉo-butono"); onSerĉo() }) { Icon(Icons.Filled.Search, contentDescription = "Serĉi") }
                    // Vekhorloĝo nur sur Android (AlarmoSkedilo)
                    if (platformo == Platformo.ANDROIDO) {
                        IconButton(onClick = { logi("Klako", "alarmoj-butono"); onAlarmoj() }) { Icon(Icons.Filled.Alarm, contentDescription = "Vekhorloĝo") }
                    }
                    IconButton(onClick = { logi("Klako", "agordoj-butono"); onAgordoj() }) { Icon(Icons.Filled.Settings, contentDescription = "Agordoj") }
                }
            )
        }
    ) { padding ->
        // La tirkesto vivas SUB la supra breto: la titolo kaj la hamburgero
        // restas videblaj kaj la tirkesto ne kovras ilin (kiel en la malnova apo)
        ModalNavigationDrawer(
            drawerState = tirkestStato,
            drawerContent = { tirkestEnhavo() },
            // La tirkesto kaj la ombreco vivas SUB la supra breto
            modifier = Modifier.padding(padding),
        ) {
        if (ŝargas && novajElsendoj.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Text("Ŝarĝas elsendojn…", modifier = Modifier.padding(8.dp))
                }
            }
        } else PullToRefreshBox(
            isRefreshing = ŝargas,
            onRefresh = { logi("Klako", "malsupren-tiro (Hejmo)"); vm.ŝargi(fortoRefresigi = true) },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().rulumuKolumnonPerMuso(hejmaKolumnStato),
                state = hejmaKolumnStato,
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {

                // Dum daŭranta elŝuto ĝia progreso anstataŭas la problem-karton (decido 2026-12-26)
                if (daŭrantaElŝuto != null) {
                    item {
                        ElŝutoProgresoKarto(
                            elsendo = daŭrantaElŝuto.first.elsendo,
                            stato = daŭrantaElŝuto.second,
                            onMalfermu = onElŝutoj,
                        )
                    }
                } else if (neKaŝitajProblemoj.isNotEmpty()) {
                    // Avertosigno pri detektitaj problemoj
                    item {
                        DiagnozoAvertoKarto(
                            problemoj = neKaŝitajProblemoj,
                            onAgordoj = onAgordoj,
                            onKaŝu = {
                                onKaŝuHejmajnAvertojn()
                                // Montru kiel trovi la kaŝitan averton poste
                                amplekso.launch {
                                    snackbarStato.showSnackbar(
                                        message = "Vi povas poste solvi en la agordoj.",
                                        actionLabel = "Agordoj",
                                        duration = SnackbarDuration.Long,
                                    )?.let { rezulto ->
                                        if (rezulto == SnackbarResult.ActionPerformed) {
                                            logi("Klako", "Navigas al Agordoj de Snackbar")
                                            onAgordoj()
                                        }
                                    }
                                }
                            },
                        )
                    }
                }

                // Ĝisdatigo-indikilo — la konfiguro portas version pli novan ol la instalita apo (C61a)
                val versio = ĝisdatigoVersio
                if (versio != null) {
                    item {
                        VersioĜisdatigoKarto(novaVersio = versio, onMalfermu = onNovaVersio)
                    }
                }

                // "Kanaloj" — unue la aktivaj kanaloj (elsendo en la pasinta jaro),
                // poste dividilo kun "Arkivo" kaj la arkivaj (pli ol jaron malnovaj)
                if (aktivajKanaloj.isNotEmpty() || arkivajKanaloj.isNotEmpty()) {
                    item { SekcioTitolo("Kanaloj", onClick = onKanalaro) }
                    item {
                        val kanalaroVicoStato = rememberLazyListState()
                        LazyRow(
                            state = kanalaroVicoStato,
                            modifier = Modifier.rulumuViconPerMuso(kanalaroVicoStato),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(aktivajKanaloj, key = { it.kanalo.slug }) { karto -> kanaloKarto(kanto = karto) }
                            if (arkivajKanaloj.isNotEmpty()) {
                                item { ArkivoDividilo() }
                            }
                            items(arkivajKanaloj, key = { it.kanalo.slug }) { karto -> kanaloKarto(kanto = karto) }
                        }
                    }
                }

                // "Kio novas"
                // La sekcio-titolo (kun la ligilo al la plena paĝo) montriĝas jam
                // kiam IU elsendo estas ŝargita — ankaŭ se la FILTRITA hejma listo
                // estas malplena (ekz. ĉiuj elsendoj pli ol 6 monatojn aĝaj aŭ jam
                // luditaj); tiam la plena paĝo ĝuste estas la vojo al ili.
                // Nur la vico de kartoj dependas de la filtrita listo (CodeRabbit, PR #265).
                if (ĉiujElsendoj.isNotEmpty()) {
                    item { SekcioTitolo("Kio novas", onClick = onKioNovas) }
                    if (novajElsendoj.isNotEmpty()) {
                        item {
                            LazyRow(
                                state = kioNovasVicoStato,
                                modifier = Modifier.rulumuViconPerMuso(kioNovasVicoStato),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(novajElsendoj, key = { it.id }) { elsendo ->
                                    val kanalo = kanaloj.find { it.slug == elsendo.kanaloSlug }
                                    ElsendoKarto(
                                        elsendo = elsendo,
                                        kanalo = kanalo,
                                        montruTekston = montruTekston(elsendo, ludatojMapo[elsendo.id]),
                                        ludilo = ludilo,
                                        onLudi = onLudi,
                                        onElŝuti = { onElŝuti(elsendo) },
                                        onAldoniAlVico = { onAldoniAlVico(elsendo) },
                                        onClick = { logi("Klako", "elsendo ${elsendo.id}"); onElsendo(elsendo) },
                                        // «>»-butono nur ĉe la lasta (plej malnova) montrata elsendo po kanalo
                                        onMalfermuKanalo = kanalo?.let { k ->
                                            if (elsendo.id in lastajMontratajElsendIdjPoKanalo) {
                                                { logi("Klako", "kanala elsendlisto — ${k.slug}"); onKanalo(k) }
                                            } else null
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // "Lastatempe ludata" — elsendoj kiuj estis luditaj; la vico
                // aŭtomate rulas al la plej nova karto (maldekstre)
                if (lastatempeLudataj.isNotEmpty()) {
                    item { SekcioTitolo("Lastatempe ludata") }
                    item {
                        LazyRow(
                            state = luditajVicoStato,
                            modifier = Modifier.rulumuViconPerMuso(luditajVicoStato),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(lastatempeLudataj, key = { it.id }) { elsendo ->
                                val kanalo = kanaloj.find { it.slug == elsendo.kanaloSlug }
                                ElsendoKarto(
                                    elsendo = elsendo,
                                    kanalo = kanalo,
                                    montruTekston = montruTekston(elsendo, ludatojMapo[elsendo.id]),
                                    ludilo = ludilo,
                                    onLudi = onLudi,
                                    onElŝuti = { onElŝuti(elsendo) },
                                    onAldoniAlVico = { onAldoniAlVico(elsendo) },
                                    onClick = { logi("Klako", "elsendo ${elsendo.id}"); onElsendo(elsendo) },
                                )
                            }
                        }
                    }
                }

                // "Kio popularas" — hazardaj elsendoj
                if (popularajElsendoj.isNotEmpty()) {
                    item { SekcioTitolo("Aliaj elsendoj") }
                    item {
                        val aliajVicoStato = rememberLazyListState()
                        LazyRow(
                            state = aliajVicoStato,
                            modifier = Modifier.rulumuViconPerMuso(aliajVicoStato),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(popularajElsendoj, key = { it.id }) { elsendo ->
                                val kanalo = kanaloj.find { it.slug == elsendo.kanaloSlug }
                                ElsendoKarto(
                                    elsendo = elsendo,
                                    kanalo = kanalo,
                                    montruTekston = montruTekston(elsendo, ludatojMapo[elsendo.id]),
                                    ludilo = ludilo,
                                    onLudi = onLudi,
                                    onElŝuti = { onElŝuti(elsendo) },
                                    onAldoniAlVico = { onAldoniAlVico(elsendo) },
                                    onClick = { logi("Klako", "elsendo ${elsendo.id}"); onElsendo(elsendo) },
                                )
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
        }
    }
}

/**
 * Titolo de horizontala sekcio sur la hejmekrano. Kun [onClick] ĝi iĝas klakebla
 * kaj montras sag-piktogramon kiel videblan indikon (ekz. "Kanaloj" → Kanalaro).
 */
@Composable
private fun SekcioTitolo(titolo: String, onClick: (() -> Unit)? = null) {
    if (onClick == null) {
        Text(
            text = titolo,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp)
        )
        return
    }
    Row(
        modifier = Modifier
            .clickable {
                logi("Klako", "sekcio-titolo \"$titolo\"")
                onClick()
            }
            .padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = titolo,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Dividilo inter la aktivaj kaj arkivaj kanaloj en la "Kanaloj"-vico:
 * vertikala linio kun la etikedo "Arkivo" dekstre de ĝi.
 */
@Composable
private fun ArkivoDividilo() {
    Row(
        modifier = Modifier.height(200.dp).padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VerticalDivider(
            modifier = Modifier.fillMaxHeight(0.75f),
            color = MaterialTheme.colorScheme.outlineVariant
        )
        Text(
            text = "Arkivo",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp)
        )
    }
}

/** Ludo/paŭzo-logiko por specifa elsendo. */
private fun ludiAŭPaŭzigi(
    elsendo: Elsendo, ludas: Boolean, paŭzita: Boolean,
    ludilo: LudiloRegilo?, onLudi: (Elsendo) -> Unit,
) {
    when {
        ludas -> { logi("Klako", "paŭzigi — ${elsendo.id}"); ludilo?.paŭzigi() }
        paŭzita -> { logi("Klako", "daŭrigi — ${elsendo.id}"); ludilo?.ludi() }
        else -> { logi("Klako", "ludi — ${elsendo.id}"); onLudi(elsendo) }
    }
}

@Composable
private fun ElsendoKarto(
    elsendo: Elsendo,
    kanalo: Kanalo?,
    onClick: () -> Unit,
    montruTekston: String? = null,
    ludilo: LudiloRegilo? = null,
    onLudi: (Elsendo) -> Unit = {},
    onElŝuti: () -> Unit = {},
    onAldoniAlVico: () -> Unit = {},
    /**
     * Klako sur la flosanta «>»-butono super la titolo (kanalo + elsendo) je la
     * fundo de la karto — navigas al la elsendlisto de la kanalo. Ĉe `null`
     * (defaŭlto) neniu butono montriĝas. Uzata en "Kio novas" ĉe la lasta
     * (plej malnova) montrata elsendo po kanalo.
     */
    onMalfermuKanalo: (() -> Unit)? = null,
) {
    val ludantoStato by (ludilo?.stato?.collectAsState() ?: remember { mutableStateOf(LudantoInformo(stato = LudantoStato.Haltita)) })
    val kanaloNomo = kanalo?.nomo ?: elsendo.kanaloSlug
    val bildoUrl = elsendo.bildoUrl ?: kanalo?.emblemoUrl
    val (ludas, paŭzita) = elsendoLudas(elsendo.id, ludantoStato)
    var menuMontrata by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.width(150.dp).height(200.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box {
                if (bildoUrl != null) {
                    AsyncImage(
                        model = bildoUrl,
                        contentDescription = "Bildeto de ${elsendo.titolo}",
                        modifier = Modifier.size(130.dp).clip(RoundedCornerShape(8.dp))
                    )
                } else {
                    Surface(
                        modifier = Modifier.size(130.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
                // Insigno: montruTekston (aĝo, ludata procento, ktp.)
                if (montruTekston != null) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp),
                        color = Color(0xFFFFC107),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = montruTekston,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                // Ludo-butono kaj tripunkta menuo, malsupre dekstre
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Tripunkta menuo
                    Box {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f))
                                .clickable {
                                    logi("Klako", "menuo — ${elsendo.id}")
                                    menuMontrata = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Menuo", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        DropdownMenu(
                            expanded = menuMontrata,
                            onDismissRequest = { menuMontrata = false }
                        ) {
                            // Elŝuti nur sur platformoj kiuj subtenas elŝutojn (Android, Desktop)
                            if (platformo == Platformo.ANDROIDO || platformo == Platformo.DESKTOPO) {
                                DropdownMenuItem(
                                    text = { Text("Elŝuti") },
                                    onClick = {
                                        menuMontrata = false
                                        logi("Klako", "elŝuti — ${elsendo.id}")
                                        onElŝuti()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Aldoni al ludvico") },
                                onClick = {
                                    menuMontrata = false
                                    logi("Klako", "aldoni al ludvico — ${elsendo.id}")
                                    onAldoniAlVico()
                                }
                            )
                        }
                    }
                    // Ludo/paŭzo-butono
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable {
                                logi("Klako", "ludo-butono — ${elsendo.id}")
                                ludiAŭPaŭzigi(elsendo, ludas, paŭzita, ludilo, onLudi)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (ludas) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (ludas) "Paŭzigi" else "Ludi",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            // La titoloj (kanalo + elsendo) — kun flosanta «>»-butono super ili
            Box(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text(
                        text = kanaloNomo,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = elsendo.titolo,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
                if (onMalfermuKanalo != null) {
                    // Flosanta super la titolo, je la fundo dekstre de la karto.
                    // La butono konsumas la klakon, do la karto mem (elsendo-detalo)
                    // ne malfermiĝas.
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable {
                                logi("Klako", "ĉiuj elsendoj de kanalo — ${elsendo.kanaloSlug}")
                                onMalfermuKanalo()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Ĉiuj elsendoj de $kanaloNomo",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "ElsendoKarto — ne ludata", showBackground = true, heightDp = 220, widthDp = 170)
@Composable
private fun ElsendoKartoPreviewNeLudata() {
    pTemo {
        ElsendoKarto(
            elsendo = pElsendo,
            kanalo = pKanaloj[1],
            montruTekston = "hodiaŭ",
            onClick = {},
        )
    }
}

@Preview(name = "ElsendoKarto — ludata", showBackground = true, heightDp = 220, widthDp = 170)
@Composable
private fun ElsendoKartoPreviewLudata() {
    val ludilo = PreviewLudiloRegilo(
        LudantoInformo(
            stato = LudantoStato.Ludas,
            nunaFonto = Sonfonto.ElsendoFonto(pElsendo),
            pozicioMs = 30000, daŭroMs = 6916000, estasRekta = false,
        )
    )
    pTemo {
        ElsendoKarto(
            elsendo = pElsendo,
            kanalo = pKanaloj[1],
            montruTekston = "aŭdis 42%",
            ludilo = ludilo,
            onClick = {},
        )
    }
}

@Preview(name = "ElsendoKarto — paŭzita", showBackground = true, heightDp = 220, widthDp = 170)
@Composable
private fun ElsendoKartoPreviewPaŭzita() {
    val ludilo = PreviewLudiloRegilo(
        LudantoInformo(
            stato = LudantoStato.Haltita,
            nunaFonto = Sonfonto.ElsendoFonto(pElsendo),
            pozicioMs = 30000, daŭroMs = 6916000, estasRekta = false,
        )
    )
    pTemo {
        ElsendoKarto(
            elsendo = pElsendo,
            kanalo = pKanaloj[1],
            montruTekston = "aŭdis 42%",
            ludilo = ludilo,
            onClick = {},
        )
    }
}

@Preview(name = "ElsendoKarto — kun flosanta «>»-butono", showBackground = true, heightDp = 220, widthDp = 170)
@Composable
private fun ElsendoKartoPreviewKunKanaloButono() {
    pTemo {
        ElsendoKarto(
            elsendo = pElsendo,
            kanalo = pKanaloj[1],
            montruTekston = "hodiaŭ",
            onClick = {},
            onMalfermuKanalo = {},
        )
    }
}

/**
 * Karto pri daŭranta elŝuto — montriĝas sur la frontpaĝo ANSTATAŬ la problem-karto
 * (decido 2026-12-26). Klako navigas al la Elŝutoj-ekrano (kie oni povas haltigi).
 * Sen konata longo (totalajBitokoj == 0) montriĝas nedeterminisma progresoŝovilo.
 */
@Composable
private fun ElŝutoProgresoKarto(
    elsendo: Elsendo,
    stato: ElŝutStato.Elŝutanta,
    onMalfermu: () -> Unit,
) {
    val procento = if (stato.totalajBitokoj > 0) (stato.progreso * 100).toInt() else null
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable { logi("Klako", "elŝuto-progreso-karto (Hejmo) → Elŝutoj"); onMalfermu() },
        colors = CardDefaults.elevatedCardColors(
            // Hela fono (secondaryContainer) — la malhela primaryContainer faris la
            // karton tro peza en hela temo; onSecondaryContainer donas kontraston
            // de almenaŭ 8,6:1 en ĉiu el la 6 tem-skemoj (mezurita 2026-12-26)
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.Download,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    elsendo.titolo,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (procento != null) "Elŝutas… $procento%" else "Elŝutas…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                if (procento != null) {
                    LinearProgressIndicator(
                        progress = { stato.progreso.coerceIn(0f, 1f) },
                        // Explicitaj koloroj: la defaŭlta trackColor (surfaceVariant)
                        // estus preskaŭ nevidebla sur secondaryContainer-fono
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        trackColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                } else {
                    // Nedeterminisma progresoŝovilo — la servilo ne anoncis la tutan longon
                    LinearProgressIndicator(
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        trackColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

/**
 * Averto-karto pri detektitaj problemoj — montrata supre de la ĉefekrano.
 */
@Composable
private fun DiagnozoAvertoKarto(
    problemoj: List<DiagnozoRezulto>,
    onAgordoj: () -> Unit,
    onKaŝu: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable { logi("Klako", "diagnozo-karto (Hejmo) → agordoj"); onAgordoj() },
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 4.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (problemoj.size == 1) "Problemo detektita" else "${problemoj.size} problemo(j) detektitaj",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    problemoj.first().titolo,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { logi("Klako", "kaŝu hejmajn avertojn"); onKaŝu() }) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "Kaŝu avertojn",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

/**
 * Karto pri havebla ĝisdatigo — montrata supre de la ĉefekrano same kiel la
 * diagnoza averto, kiam la konfiguro portas version pli novan ol la instalita
 * apo (`aktualaVersio`, C61a). Klako malfermas la dialogon kun la apaj
 * novaĵoj kaj la ĝisdatig-butono (nur Android).
 */
@Composable
private fun VersioĜisdatigoKarto(
    novaVersio: String,
    onMalfermu: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable { logi("Klako", "versio-karto (Hejmo) → apaj novaĵoj"); onMalfermu() },
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Nova versio $novaVersio havebla",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    "Tuŝu por legi la novaĵojn kaj ĝisdatigi",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}


@OptIn(ExperimentalTime::class)
@Preview(name = "HejmoEkrano", showBackground = true, heightDp = 600)
@Composable
fun HejmoEkranoPreview() {
    val hodiaŭ = Clock.System.todayIn(TimeZone.UTC).toString()
    val hieraŭ = (Clock.System.todayIn(TimeZone.UTC) - DatePeriod(days = 1)).toString()
    val antaŭ3tagoj = (Clock.System.todayIn(TimeZone.UTC) - DatePeriod(days = 3)).toString()
    val antaŭ200tagoj = (Clock.System.todayIn(TimeZone.UTC) - DatePeriod(days = 200)).toString()
    val antaŭJaro = (Clock.System.todayIn(TimeZone.UTC) - DatePeriod(days = 400)).toString()

    // Meznova kanalo (lasta elsendo antaŭ 200 tagoj) — aktiva, ĉar ene de unu jaro
    val meznovaKanalo = Kanalo(slug = "meznova", nomo = "Meznova Radio", podkastaRssUrl = "https://x.com/m.rss")
    // Arkiva kanalo (lasta elsendo pli aĝa ol unu jaro) por montri la "Arkivo"-dividilon
    val arkivaKanalo = Kanalo(slug = "antikva", nomo = "Antikva Radio", podkastaRssUrl = "https://x.com/a.rss")

    val previewElsendoj = listOf(
        pElsendo.copy(id = "kernpunkto:nova1", kanaloSlug = "kernpunkto", dato = hodiaŭ, titolo = "KP300 Nova elsendo hodiaŭ"),
        pElsendo.copy(id = "kernpunkto:nova2", kanaloSlug = "kernpunkto", dato = hieraŭ, titolo = "KP299 Hieraŭa elsendo"),
        pElsendo.copy(id = "varsoviavento:nova1", kanaloSlug = "varsoviavento", dato = antaŭ3tagoj, titolo = "VV150 Antaŭ tri tagoj"),
        pElsendo.copy(id = "meznova:meznova", kanaloSlug = "meznova", dato = antaŭ200tagoj, titolo = "MR50 Antaŭ 200 tagoj"),
        pElsendo.copy(id = "antikva:malnova", kanaloSlug = "antikva", dato = antaŭJaro, titolo = "AR100 Longa paŭzo"),
    )

    val vm = HejmoViewModel(pKanaloDeponejo(), pElsendoDeponejo()).also {
        it.plenigu(pKanaloj + meznovaKanalo + arkivaKanalo, previewElsendoj)
    }

    pTemo {
        HejmoEkrano(
            kanaloDeponejo = pKanaloDeponejo(),
            elsendoDeponejo = pElsendoDeponejo(),
            onLudi = {},
            onElŝuti = {},
            onAldoniAlVico = {},
            viewModel = vm,
        )
    }
}
