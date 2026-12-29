package dk.nordfalk.esperanto.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.tooling.preview.Preview
import coil3.compose.AsyncImage
import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.domain.model.Sonfonto
import dk.nordfalk.esperanto.domain.repository.ElsendoDeponejo
import dk.nordfalk.esperanto.data.repository.ElsendoDeponejoImpl
import dk.nordfalk.compose.material3.DrawerState
import dk.nordfalk.compose.material3.ModalNavigationDrawer
import dk.nordfalk.compose.material3.rememberDrawerState
import dk.nordfalk.esperanto.logi
import dk.nordfalk.esperanto.loge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Stato por la kanalaro-ekrano.
 */
class KanalaroViewModel(
    private val deponejo: dk.nordfalk.esperanto.domain.repository.KanaloDeponejo,
    private val elsendoDeponejo: ElsendoDeponejo? = null,
) {
    val kanaloj = deponejo.observiKanalojn()

    private val _ŝargas = MutableStateFlow(false)
    val ŝargas = _ŝargas.asStateFlow()

    /** Mapo: kanaloSlug → nombro da elsendoj */
    private val _elsendoKontoj = MutableStateFlow<Map<String, Int>>(emptyMap())
    val elsendoKontoj = _elsendoKontoj.asStateFlow()

    /** Mapo: kanaloSlug → plej nova elsendo (por ludi per la ludo-butono) */
    private val _lastajElsendoj = MutableStateFlow<Map<String, Elsendo>>(emptyMap())
    val lastajElsendoj = _lastajElsendoj.asStateFlow()

    /**
     * Mapo: kanaloSlug → REALA totalo da elsendoj, kalkulita el la servile
     * publikigita ankro ([Kanalo.plenaArkivaAnkro]) + la ŝargitaj elsendoj
     * ([kalkuluArkivanTotalon]). Ĉe tiuj kanaloj la superrigardo montras la
     * precizan nombron anstataŭ «N+ elsendoj».
     */
    private val _realajTotaloj = MutableStateFlow<Map<String, Int>>(emptyMap())
    val realajTotaloj = _realajTotaloj.asStateFlow()

    /** Ĉu la fluo de la kanalo estas limigita kaj ĝia plena arkivo ankoraŭ ne ŝargita. */
    private fun fluoLimigita(slug: String): Boolean {
        val impl = elsendoDeponejo as? ElsendoDeponejoImpl ?: return false
        return slug in impl.plenaArkivoUrloj.value && slug !in impl.plenaAktivajKanaloj.value
    }

    /**
     * Antaŭ publikigo de la kontoj: kanaloj, kiuj (intertempe) estas plena
     * aktivaj, prenu sian nombron el la AKTUALA deponeja kaŝo — ne el la eble
     * malaktuala ĵus ŝargita listo (CodeRabbit, PR #271). Se aktivigo okazas
     * ĝuste dum la publikigo, la kolektanto de kanalojKunPli korektas poste
     * (ambaŭ kurantas sur Main, do sen interplektiĝo inter la paŝoj).
     */
    private suspend fun ĝustiguKontojnPorPlenAktivaj(kontoj: MutableMap<String, Int>, totaloj: MutableMap<String, Int>) {
        val impl = elsendoDeponejo as? ElsendoDeponejoImpl ?: return
        for (slug in impl.plenaAktivajKanaloj.value) {
            kontoj[slug] = impl.getElsendojn(slug, fortoRefresigi = false).size
            totaloj.remove(slug)
        }
    }

    /**
     * Kanaloj, kies arkivo havas PLI da elsendoj ol la videblaj: la limigita fluo
     * markis plenan arkivon (`_plena.xml`), kiun la uzanto ankoraŭ ne ŝargis.
     * Ĉe ili la superrigardo montras «N+ elsendoj» anstataŭ la precizan nombron.
     */
    private val _kanalojKunPli = MutableStateFlow<Set<String>>(emptySet())
    val kanalojKunPli = _kanalojKunPli.asStateFlow()

    /**
     * Fona skopo en la ViewModel — transvivas navigadon (KMP-X/KMP-W:
     * rememberCoroutineScope nuligus la ŝargadon ĉe ekranforiro).
     */
    private val skopo = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Dedupigo + TTL: re-eniro al la ekrano ne reŝargas ĵus ŝargitan datenon. */
    private val ŝargilo = ŜargaKontrolilo()

    init {
        // Observu la scion de la deponejo pri plenaj arkivoj (ĝi kreskas dum la ŝargoj):
        // markita plena arkivo, kiun la uzanto ankoraŭ ne ŝargis → «N+ elsendoj».
        (elsendoDeponejo as? ElsendoDeponejoImpl)?.let { impl ->
            skopo.launch {
                combine(impl.plenaArkivoUrloj, impl.plenaAktivajKanaloj) { urloj, aktivaj ->
                    urloj.keys - aktivaj
                }.collect { novaKunPli ->
                    val ĵusAktivaj = _kanalojKunPli.value - novaKunPli
                    _kanalojKunPli.value = novaKunPli
                    // Kanalo ĵus forlasis la «kun pli»-aron (plena arkivo aktiviĝis aŭ
                    // la markilo malaperis): rekalkulu la montras nombrojn el la
                    // AKTUALA listo — alie «100+ elsendoj» fariĝus misgvida «100
                    // elsendoj» anstataŭ la reala plena nombro (CodeRabbit, PR #271).
                    for (slug in ĵusAktivaj) {
                        val listo = impl.getElsendojn(slug, fortoRefresigi = false)
                        _elsendoKontoj.value = _elsendoKontoj.value + (slug to listo.size)
                        // fluoLimigita(slug) estas nun false → neniu ankro-totalo plu validas
                        _realajTotaloj.value = _realajTotaloj.value - slug
                    }
                }
            }
        }
    }

    /** @param fortoRefresigi true = ignoru la memoran kaŝmemoron kaj elŝutu ĉiujn fluojn denove (malsupren-tiro). */
    fun ŝargi(fortoRefresigi: Boolean = false) {
        skopo.launch { ŝargilo.rulu("KanalaroViewModel", fortoRefresigi) { ŝargiInterna(fortoRefresigi) } }
    }

    private suspend fun ŝargiInterna(fortoRefresigi: Boolean) {
        val kanaloj = deponejo.getKanalojn()

        // Paŝo 1: Legu diskan kaŝmemoron (rapida — loka dosier-I/O + re-parsado)
        if (elsendoDeponejo != null) {
            val kaŝitaj = (elsendoDeponejo as? ElsendoDeponejoImpl)?.leguĈiujnKaŝitajnElsendojn(kanaloj) ?: emptyList()
            if (kaŝitaj.isNotEmpty()) {
                val kontoj = mutableMapOf<String, Int>()
                val lastaj = mutableMapOf<String, Elsendo>()
                val totaloj = mutableMapOf<String, Int>()
                for (kanalo in kanaloj.filter { it.havasPodkastojn }) {
                    val els = kaŝitaj.filter { it.kanaloSlug == kanalo.slug }
                    kontoj[kanalo.slug] = els.size
                    els.maxByOrNull { it.dato }?.let { lastaj[kanalo.slug] = it }
                    kalkuluArkivanTotalon(kanalo, els, fluoLimigita(kanalo.slug))?.let { totaloj[kanalo.slug] = it }
                }
                ĝustiguKontojnPorPlenAktivaj(kontoj, totaloj)
                _elsendoKontoj.value = kontoj
                _lastajElsendoj.value = lastaj
                _realajTotaloj.value = totaloj
                logi("KanalaroViewModel", "Diska kaŝmemoro: ${kontoj.values.sum()} elsendoj por ${kontoj.size} kanaloj")
            }
        }

        // Paŝo 2: Reto-elŝuto (malrapida)
        _ŝargas.value = true
        try {
            if (elsendoDeponejo != null) {
                val rezultoj = coroutineScope {
                    kanaloj
                        .filter { it.havasPodkastojn }
                        .map { kanalo -> async { kanalo to elsendoDeponejo.ŝargiElsendojnPorKanal(kanalo, fortoRefresigi) } }
                        .awaitAll()
                }
                val kontoj = mutableMapOf<String, Int>()
                val lastaj = mutableMapOf<String, Elsendo>()
                val totaloj = mutableMapOf<String, Int>()
                for ((kanalo, elsendoj) in rezultoj) {
                    kontoj[kanalo.slug] = elsendoj.size
                    elsendoj.maxByOrNull { it.dato }?.let { lastaj[kanalo.slug] = it }
                    kalkuluArkivanTotalon(kanalo, elsendoj, fluoLimigita(kanalo.slug))?.let { totaloj[kanalo.slug] = it }
                }
                ĝustiguKontojnPorPlenAktivaj(kontoj, totaloj)
                _elsendoKontoj.value = kontoj
                _lastajElsendoj.value = lastaj
                _realajTotaloj.value = totaloj
                logi("KanalaroViewModel", "Ŝargis ${kontoj.values.sum()} elsendojn por ${kontoj.size} kanaloj")
            }
        } catch (e: Exception) {
            loge("KanalaroViewModel", "Malsukcesis ŝargi kanalojn", e)
        } finally {
            _ŝargas.value = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KanalaroEkrano(
    viewModel: KanalaroViewModel,
    onKanalo: (Kanalo) -> Unit = {},
    tirkestStato: DrawerState = rememberDrawerState(DrawerValue.Closed),
    tirkestEnhavo: @Composable () -> Unit = {},
    onLudi: (Sonfonto) -> Unit = {},
    onElŝutoj: () -> Unit = {},
    onAlarmoj: () -> Unit = {},
    onAgordoj: () -> Unit = {},
    /** Malfermas la redaktilon por aldoni propran RSS-fonton. */
    onAldoniFonton: () -> Unit = {},
    /** La ludvico — por la ludvico-butono en la supra breto (montriĝas nur se ne malplena). */
    ludvicoVico: StateFlow<List<Elsendo>>? = null,
    onLudvico: () -> Unit = {},
) {
    val kanaloj by viewModel.kanaloj.collectAsState()
    // La lista kolumno (C56-beta): musa radeto/treno sur la retversio kaj Desktop
    val kolumnStato = rememberLazyListState()
    val ŝargas by viewModel.ŝargas.collectAsState()
    val elsendoKontoj by viewModel.elsendoKontoj.collectAsState()
    val lastajElsendoj by viewModel.lastajElsendoj.collectAsState()
    val kanalojKunPli by viewModel.kanalojKunPli.collectAsState()
    val realajTotaloj by viewModel.realajTotaloj.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.ŝargi()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { TirkestButono(tirkestStato) },
                title = { Text("Kanaloj") },
                actions = {
                    ludvicoVico?.let { LudvicoButono(vico = it, onLudvico = onLudvico) }
                    // Aldoni propran RSS-fonton (uzanto-fonto, poste redaktebla per la kanala ekrano).
                    // Nur kie la ebleco ekzistas: sur la retumilo (wasmJs) la originalaj
                    // fluoj estas CORS-blokitaj, do la butono tute ne aperas tie.
                    if (platformo != Platformo.RETUMILO) {
                        IconButton(onClick = { logi("Klako", "aldoni propran RSS-fonton"); onAldoniFonton() }) {
                            Icon(Icons.Filled.Add, contentDescription = "Aldoni propran RSS-fonton")
                        }
                    }
                    // Elŝutoj nur sur platformoj kiuj ilin subtenas (Android, Desktop)
                    if (platformo == Platformo.ANDROIDO || platformo == Platformo.DESKTOPO) {
                        IconButton(onClick = { logi("Klako", "elŝutoj-butono"); onElŝutoj() }) { Icon(Icons.Filled.Download, contentDescription = "Elŝutoj") }
                    }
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
        if (ŝargas && kanaloj.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else PullToRefreshBox(
            isRefreshing = ŝargas,
            onRefresh = { logi("Klako", "malsupren-tiro (Kanalaro)"); viewModel.ŝargi(fortoRefresigi = true) },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().rulumuKolumnonPerMuso(kolumnStato),
                state = kolumnStato,
                contentPadding = PaddingValues(8.dp)
            ) {
                items(kanaloj, key = { it.slug }) { kanalo ->
                    val lastaElsendo = lastajElsendoj[kanalo.slug]
                    KanaloEro(
                        kanalo = kanalo,
                        elsendoKonto = elsendoKontoj[kanalo.slug],
                        havasPliDaElsendoj = kanalo.slug in kanalojKunPli,
                        realajTotalo = realajTotaloj[kanalo.slug],
                        onClick = { logi("Klako", "kanalo ${kanalo.slug}"); onKanalo(kanalo) },
                        onLudi = if (kanalo.estasRekta) {
                            { logi("Klako", "ludi rekte ${kanalo.slug}"); onLudi(Sonfonto.RektaKanalo(kanalo)) }
                        } else if (lastaElsendo != null) {
                            { logi("Klako", "ludi lastan elsendon de ${kanalo.slug}"); onLudi(Sonfonto.ElsendoFonto(lastaElsendo)) }
                        } else null
                    )
                }
            }
        }
        }
    }
}

@Composable
internal fun KanaloEro(
    kanalo: Kanalo,
    onClick: () -> Unit,
    onLudi: (() -> Unit)? = null,
    elsendoKonto: Int? = null,
    /** Ĉu la arkivo havas pli da elsendoj ol la videblaj («N+ elsendoj» — la plena arkivo `_plena.xml` ankoraŭ ne estas ŝargita). */
    havasPliDaElsendoj: Boolean = false,
    /** Reala totalo kalkulita el la servila ankro-paro ([kalkuluArkivanTotalon]) — se ne null, ĝi anstataŭas la ŝargitan nombron (ankaŭ la «+»). */
    realajTotalo: Int? = null,
) {
    ListItem(
        headlineContent = {
            Text(
                kanalo.nomo,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        supportingContent = {
            val tipo = when {
                kanalo.estasRekta -> "Rekta elsendo"
                kanalo.havasPodkastojn -> "Podkasto"
                else -> "Neniu fluo"
            }
            val teksto = when {
                elsendoKonto == null || elsendoKonto <= 0 -> tipo
                realajTotalo != null -> "$tipo · $realajTotalo elsendoj"
                havasPliDaElsendoj -> "$tipo · $elsendoKonto+ elsendoj"
                else -> "$tipo · $elsendoKonto elsendoj"
            }
            Column {
                // Mallonga priskribo el la kanalkonfiguro (nedeviga)
                if (!kanalo.priskribo.isNullOrBlank()) {
                    Text(
                        kanalo.priskribo,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    teksto,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        leadingContent = {
            if (kanalo.emblemoUrl != null) {
                AsyncImage(
                    model = kanalo.emblemoUrl,
                    contentDescription = "Emblemo de ${kanalo.nomo}",
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            kanalo.nomo.take(2),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        trailingContent = {
            if (onLudi != null) {
                Surface(
                    onClick = onLudi,
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Ludi", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                    }
                }
            }
        },
        modifier = Modifier.clickable(onClick = onClick)
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Preview(name = "Kanalaro", showBackground = true, heightDp = 250)
@Composable
fun KanalaroEkranoPreview() {
    pTemo { KanalaroEkrano(viewModel = KanalaroViewModel(pKanaloDeponejo())) }
}

/**
 * Kalkulas la REALAN totalon da elsendoj de kanalo el la servile publikigita
 * plena arkiva ankro ([Kanalo.plenaArkivaAnkro]) kaj la ŝargitaj elsendoj:
 * **totalo = ankro.elsendoNombro + (elsendoj kun dato ≥ ankro.antaŭDato)**.
 *
 * La servo kalkulas la nombron el la PLENA arkivo (`_plena.xml`) ĉe ĉiu rulo; la datoj de
 * malnovaj elsendoj ne ŝanĝiĝas, do ĝi restas valida. La apo aldonas la elsendojn
 * ekde la ankro-dato, kiujn ĝi vidas en la normala fluo.
 *
 * Redonas null, se la kalkulo ne validas:
 * - mankas la ankro (kanalo ne limigita, malnova/nepublikigita konfiguro),
 * - [fluoLimigita] estas false (la fluo montras ĈIUJn elsendojn — la ŝargita
 *   nombro jam estas la totalo; aŭ la plena arkivo jam estas ŝargita),
 * - la listo estas malplena,
 * - la plej malnova ŝargita elsendo estas PLI NOVA ol la ankro-dato aŭ ĝuste JE ĝi: la fluo de
 *   la 100 plej novaj ne atingas reen PRETER ĝin, do mankus elsendoj inter la dato kaj nun
 *   (aŭ samdataj eroj je la dato estus tranĉitaj de la servila take(100)) — tiam la
 *   UI denove montras «N+ elsendoj».
 *
 * La datoj estas yyyy-MM-dd-ĉenoj, do ili kompareblas leksikografie (kronologie).
 */
internal fun kalkuluArkivanTotalon(kanalo: Kanalo, elsendoj: List<Elsendo>, fluoLimigita: Boolean): Int? {
    val ankro = kanalo.plenaArkivaAnkro ?: return null
    if (!fluoLimigita || elsendoj.isEmpty()) return null
    // Ankaŭ EGALECO kun la ankro-dato ne sufiĉas kiel pruvo de kompleta kovrado: la servilo
    // tranĉas per simpla take(100), do samdataj eroj je ĝi povus esti tranĉitaj — ili
    // aperus nek en la ankro-nombro (dato < D) nek en la videbla listo (CodeRabbit, PR #271).
    if (elsendoj.minOf { it.dato } >= ankro.antaŭDato) return null
    return ankro.elsendoNombro + elsendoj.count { it.dato >= ankro.antaŭDato }
}
