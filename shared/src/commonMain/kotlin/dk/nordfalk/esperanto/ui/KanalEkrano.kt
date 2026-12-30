package dk.nordfalk.esperanto.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import coil3.compose.AsyncImage
import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.domain.model.LudantoStato
import dk.nordfalk.esperanto.domain.model.Sonfonto
import dk.nordfalk.esperanto.domain.player.LudiloRegilo
import dk.nordfalk.esperanto.data.repository.ElsendoDeponejoImpl
import dk.nordfalk.esperanto.domain.repository.PlejŝatatajDeponejo
import dk.nordfalk.esperanto.domain.repository.AgordojDeponejo
import dk.nordfalk.esperanto.AppStato
import dk.nordfalk.esperanto.logd
import dk.nordfalk.esperanto.logi
import dk.nordfalk.esperanto.loge
import dk.nordfalk.esperanto.logw
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

class KanaloViewModel(
    private val kanalo: Kanalo,
    private val elsendoDeponejo: ElsendoDeponejoImpl,
) {
    // La ekrano observas REKTE la deponejan fluon: konservu() en la deponejo
    // ĝisdatigas ĝin ĉe ĈIU publikigo (ordinara refreŝigo, plena aktivigo), do
    // malaktuala rezulto de ŝargo ne povas anstataŭigi pli freŝan liston
    // (CodeRabbit, PR #271).
    val elsendoj: StateFlow<List<Elsendo>> = elsendoDeponejo.observiElsendojn(kanalo.slug)

    private val _ŝargas = MutableStateFlow(false)
    val ŝargas = _ŝargas.asStateFlow()

    /** Ĉu la plena arkivo (`_plena.xml`) estas ŝargata — la butono tiam montras spinilon. */
    private val _ŝargasPlenan = MutableStateFlow(false)
    val ŝargasPlenan = _ŝargasPlenan.asStateFlow()

    /**
     * Fona skopo en la ViewModel — transvivas navigadon (KMP-X/KMP-W:
     * rememberCoroutineScope nuligus la ŝargadon ĉe ekranforiro).
     */
    private val skopo = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Dedupigo + TTL: re-eniro al la ekrano ne reŝargas ĵus ŝargitan datenon. */
    private val ŝargilo = ŜargaKontrolilo()

    /** @param fortoRefresigi true = ignoru la memoran kaŝmemoron kaj elŝutu la fluon denove (malsupren-tiro). */
    fun ŝargi(fortoRefresigi: Boolean = false) {
        skopo.launch { ŝargilo.rulu("KanaloViewModel", fortoRefresigi) { ŝargiInterna(fortoRefresigi) } }
    }

    /**
     * Ŝargas la PLENAN arkivon (`_plena.xml`) de la kanalo — la tutan historion,
     * ne nur la plej novajn 100 elsendojn de la limigita fluo. La rezulto
     * anstataŭigas la liston; fiasko estas tolerata ene de la deponejo
     * (logw, la malnova listo restas — regulo A4), la butono tiam restas videbla.
     */
    fun ŝarguPlenanArkivon() {
        skopo.launch {
            _ŝargasPlenan.value = true
            try {
                // La rezulto publikiĝas en la deponejo (konservu → la observata fluo)
                elsendoDeponejo.ŝarguPlenanArkivon(kanalo)
            } finally {
                _ŝargasPlenan.value = false
            }
        }
    }

    private suspend fun ŝargiInterna(fortoRefresigi: Boolean) {
        // Paŝo 1: Legu diskan kaŝmemoron (rapida — loka dosier-I/O + re-parsado).
        // Ĝi plenigas la deponejan kaŝmemoron, kaj konservu ĝisdatigas la
        // observatan fluon.
        elsendoDeponejo.leguKaŝitajnElsendojn(kanalo)

        // Paŝo 2: Reto-elŝuto (malrapida) — la rezulto publikiĝas en la deponejo
        // (konservu ĝisdatigas la observatan fluon).
        _ŝargas.value = true
        try {
            elsendoDeponejo.ŝargiElsendojn(kanalo, fortoRefresigi)
        } catch (e: Exception) {
            loge("KanaloViewModel", "Malsukcesis ŝargi elsendojn por ${kanalo.slug}", e)
        } finally {
            _ŝargas.value = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KanaloEkrano(
    kanalo: Kanalo,
    elsendoDeponejo: ElsendoDeponejoImpl,
    plejŝatatajDeponejo: PlejŝatatajDeponejo,
    agordojDeponejo: AgordojDeponejo,
    onReen: () -> Unit,
    onElsendo: (Elsendo) -> Unit = {},
    onLudi: (Sonfonto) -> Unit = {},
    onAgordoj: () -> Unit = {},
    /** Malfermas la redaktilon de propra RSS-fonto (nur vokata por `kanalo.estasPropra`). */
    onRedaktiFonton: (Kanalo) -> Unit = {},
    ludilo: LudiloRegilo? = null,
    /** La ludvico — por la ludvico-butono en la supra breto (montriĝas nur se ne malplena). */
    ludvicoVico: StateFlow<List<Elsendo>>? = null,
    onLudvico: () -> Unit = {},
    /**
     * Komuna reĝimo (uzata de [KanalEkranoKunSvipo]): false = la supra breto kun la agoj
     * kaj la SnackbarHost estas prizorgataj de la ĉirkaŭanto, kiu montras fiksan breton
     * kaj langet-strion super la paĝilo.
     */
    montruPropranSupranBreton: Boolean = true,
    /** Dividita snackbar-stato el la ĉirkaŭanto (null = propra stato). */
    dividitaSnackbarStato: SnackbarHostState? = null,
    /**
     * Ĉu la RSS-adres-karteto videblas — stato el la ĉirkaŭanto (null = propra stato).
     * Se donita, la RSS-butono de la propra breto ne plu efikas (ambaŭ ne uzatas samtempe).
     */
    montruRssElĈirkaŭanto: Boolean? = null,
) {
    val viewModel = remember(kanalo.slug) {
        AppStato.kanaloViewModelj.getOrPut(kanalo.slug) { KanaloViewModel(kanalo, elsendoDeponejo) }
    }
    val elsendoj by viewModel.elsendoj.collectAsState()
    val ŝargas by viewModel.ŝargas.collectAsState()
    val ŝargasPlenan by viewModel.ŝargasPlenan.collectAsState()
    // «Ŝarĝu ĉiujn elsendojn»: la limigita fluo `<slug>.xml` montras nur la plej
    // novajn 100 elsendojn kaj markas la plenan arkivon (`_plena.xml`); la butono
    // aperas nur kiam la markilo estas konata kaj la plena arkivo ankoraŭ ne ŝargita.
    val plenaArkivoUrloj by elsendoDeponejo.plenaArkivoUrloj.collectAsState()
    val plenaAktivajKanaloj by elsendoDeponejo.plenaAktivajKanaloj.collectAsState()
    val montrasPlenanButonon = kanalo.slug in plenaArkivoUrloj && kanalo.slug !in plenaAktivajKanaloj
    val scope = rememberCoroutineScope()
    val plejŝatataj by plejŝatatajDeponejo.observiPlejŝatatajn().collectAsState()
    val sciigoj by agordojDeponejo.sciigoj.collectAsState()
    val evoluo by agordojDeponejo.evoluo.collectAsState()
    val estasPlejŝatata = kanalo.slug in plejŝatataj
    val snackbarStato = remember(dividitaSnackbarStato) { dividitaSnackbarStato ?: SnackbarHostState() }
    // La lista kolumno (C56-beta): musa radeto/treno sur la retversio kaj Desktop
    val kolumnStato = rememberLazyListState()
    val internaMontruRss = remember { mutableStateOf(false) }
    val montruRss = montruRssElĈirkaŭanto ?: internaMontruRss.value

    /** Kunhavigas la kanalon (invita mesaĝo) kaj montras konfirmon/eraron laŭ la efektiva rezulto. */
    val kunhavigiKanalon: () -> Unit = { kunhavigiKanaloKunSciigo(kanalo, scope, snackbarStato) }

    LaunchedEffect(kanalo.slug) {
        viewModel.ŝargi()
    }

    Scaffold(
        topBar = {
            if (montruPropranSupranBreton) {
                KanaloSupraBreto(
                    kanalo = kanalo,
                    estasPlejŝatata = estasPlejŝatata,
                    onReen = onReen,
                    onKunhavigi = kunhavigiKanalon,
                    onBaskuliPlejŝaton = {
                        baskuliPlejŝatonKunSciigo(
                            kanalo = kanalo,
                            estasPlejŝatata = estasPlejŝatata,
                            sciigoj = sciigoj,
                            plejŝatatajDeponejo = plejŝatatajDeponejo,
                            skopo = scope,
                            snackbarStato = snackbarStato,
                            onAgordoj = onAgordoj,
                        )
                    },
                    ludvicoVico = ludvicoVico,
                    onLudvico = onLudvico,
                    onBaskuliRss = { internaMontruRss.value = !internaMontruRss.value },
                    onRedaktiFonton = onRedaktiFonton,
                )
            }
        },
        snackbarHost = { if (montruPropranSupranBreton) SnackbarHost(snackbarStato) },
        // En komuna reĝimo la ĉirkaŭanto jam konsumis la sistem-bretojn
        contentWindowInsets = if (montruPropranSupranBreton) ScaffoldDefaults.contentWindowInsets else WindowInsets(0, 0, 0, 0),
    ) { padding -> PullToRefreshBox(
        // La granda spinilo en la listo montras la unuan ŝarĝon; ĉi tiu nur kiam jam estas elsendoj
        isRefreshing = ŝargas && elsendoj.isNotEmpty(),
        onRefresh = { logi("Klako", "malsupren-tiro (${kanalo.slug})"); viewModel.ŝargi(fortoRefresigi = true) },
        modifier = Modifier.fillMaxSize().padding(padding),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().rulumuKolumnonPerMuso(kolumnStato),
            state = kolumnStato,
            contentPadding = PaddingValues(8.dp)
        ) {
            // Kanalinformoj: emblemo, nomo, retejo, retpoŝto
            item { KanalInformoj(kanalo, ludilo, evoluo = evoluo) }

            val rss = kanalo.podkastaRssUrl
            if (rss != null) {
                item {
                    AnimatedVisibility(
                        visible = montruRss,
                        // pure vertikala elfaldo (de supre malsupren), ne la defaŭlta svaga skalo
                        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                    ) {
                        RssAdresVico(
                            rss = rss,
                            kanaloNomo = kanalo.nomo,
                            onKopii = {
                                scope.launch {
                                    val sukceso = kopiuTekston(rss)
                                    snackbarStato.showSnackbar(
                                        if (sukceso) "RSS-URL kopiita en la tondujo."
                                        else "Ne povis kopii en la tondujo."
                                    )
                                }
                            },
                            onKunhavigi = kunhavigiKanalon,
                        )
                    }
                }
            }

            // Ŝargado
            if (ŝargas && elsendoj.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Text("Ŝarĝas elsendojn…", modifier = Modifier.padding(8.dp))
                        }
                    }
                }
            } else if (elsendoj.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Neniu elsendo trovita")
                    }
                }
            } else {
                // Rekta elsendo-butono se la kanalo havas tujan elsendfluon
                if (kanalo.estasRekta) {
                    item {
                        Surface(
                            onClick = { logi("Klako", "ludi rekte — ${kanalo.slug}"); onLudi(Sonfonto.RektaKanalo(kanalo)) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = androidx.compose.foundation.shape.CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = "Ludi", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Text("Aŭskulti rekte", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
                }

                // Plata listo — la dato nun aperas en la ero mem (maldekstre de la daŭro)
                items(elsendoj, key = { it.id }) { elsendo ->
                    ElsendoEro(elsendo = elsendo, onClick = { logi("Klako", "elsendo ${elsendo.id}"); onElsendo(elsendo) })
                }

                // Je la fundo: «Ŝarĝu ĉiujn elsendojn» — elŝutas la plenan arkivon
                // (_plena.xml) kaj aldonas la mankantajn elsendojn al la listo.
                if (montrasPlenanButonon) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (ŝargasPlenan) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator()
                                    Text("Ŝarĝas ĉiujn elsendojn…", modifier = Modifier.padding(8.dp))
                                }
                            } else {
                                OutlinedButton(onClick = {
                                    logi("Klako", "ŝargi ĉiujn elsendojn — ${kanalo.slug}")
                                    viewModel.ŝarguPlenanArkivon()
                                }) {
                                    Text("Ŝarĝu ĉiujn elsendojn")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

/**
 * La supra breto de la kanala ekrano: reen-sago, kanal-nomo kaj la agoj
 * (ludvico, kunhavigi, plejŝatata, RSS, redakti). Elprenita el [KanaloEkrano] por ke
 * [KanalEkranoKunSvipo] povu montri ĝin fikse super la paĝilo (komuna reĝimo) —
 * ambaŭ reĝimoj uzas do la saman kodon.
 *
 * Se [kanaloj] estas donita, la kanal-nomo estas klakebla kaj malfermas
 * faldmenuon ([KanaloTitleKunMenuo]) por elekti kanalon — plia vojo krom la
 * langet-strio kaj la svipado.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KanaloSupraBreto(
    kanalo: Kanalo,
    estasPlejŝatata: Boolean,
    onReen: () -> Unit,
    onKunhavigi: () -> Unit,
    onBaskuliPlejŝaton: () -> Unit,
    ludvicoVico: StateFlow<List<Elsendo>>? = null,
    onLudvico: () -> Unit = {},
    onBaskuliRss: () -> Unit = {},
    onRedaktiFonton: (Kanalo) -> Unit = {},
    /** Ĉiuj kanaloj por la faldmenuo sub la titolo (null = neniu menuo, titolo ne klakebla). */
    kanaloj: List<Kanalo>? = null,
    /** Vokata kun la indekso de la kanalo elektita el la faldmenuo. */
    onElektuKanaloElMenuo: ((Int) -> Unit)? = null,
) {
    TopAppBar(
        title = {
            if (kanaloj != null && onElektuKanaloElMenuo != null) {
                KanaloTitleKunMenuo(kanalo, kanaloj, onElektuKanaloElMenuo)
            } else {
                Text(kanalo.nomo, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        navigationIcon = {
            IconButton(onClick = { logi("Klako", "reen (KanaloEkrano)"); onReen() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Reen") }
        },
        actions = {
            ludvicoVico?.let { LudvicoButono(vico = it, onLudvico = onLudvico) }
            // Kunhavigi la kanalon — ĉiam videbla en la supra breto, ankaŭ por kanaloj sen RSS
            IconButton(onClick = onKunhavigi) {
                Icon(Icons.Filled.Share, contentDescription = "Kunhavigi kanalon")
            }
            IconButton(onClick = onBaskuliPlejŝaton) {
                Icon(
                    imageVector = if (estasPlejŝatata) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (estasPlejŝatata) "Forigi ŝaton" else "Aldoni ŝaton",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            // (C54) RSS-ikono: montras/malmontras la RSS-adreson sub la supra breto
            if (kanalo.podkastaRssUrl != null) {
                IconButton(onClick = {
                    logi("Klako", "montri/malmontri RSS-adreson: ${kanalo.slug}")
                    onBaskuliRss()
                }) {
                    Icon(Icons.Filled.RssFeed, contentDescription = "Montri RSS-adreson")
                }
            }
            // Propra (uzant-aldonita) fonto: redakto-butono por poste korekti nomon, fluojn ktp.
            if (kanalo.estasPropra) {
                IconButton(onClick = {
                    logi("Klako", "redakti propran fonton: ${kanalo.slug}")
                    onRedaktiFonton(kanalo)
                }) {
                    Icon(Icons.Filled.Edit, contentDescription = "Redakti fonton")
                }
            }
        }
    )
}

/**
 * La kanal-nomo en la supra breto, klakebla: malfermas faldmenuon kun ĉiuj
 * [kanaloj] por elekti kanalon (plia vojo krom la langet-strio kaj la svipado).
 * La nuna kanalo estas markita per dika teksto kaj kontrolsigno.
 *
 * Propra [Popup] anstataŭ material3-a [DropdownMenu]: DropdownMenu petas la
 * intrinsekan mezuradon de sia enhavo, kiun lazy list (SubcomposeLayout) ne
 * subtenas — kraŝo. La menuo ruliĝas ĉe multaj kanaloj (maks. 480dp alta).
 */
@Composable
private fun KanaloTitleKunMenuo(
    kanalo: Kanalo,
    kanaloj: List<Kanalo>,
    onElektu: (Int) -> Unit,
) {
    var menuMalfermita by remember { mutableStateOf(false) }
    val nunaIndekso = kanaloj.indexOfFirst { it.slug == kanalo.slug }
    // Poziciigu la menuon SUB la titolo (ĝia supra rando ĉe la malsupra rando
    // de la ankro), limigita ene de la fenestro — ne Alignment.BottomStart,
    // kiu vicigas la malsuprajn randojn kaj lasus altan menuon etendiĝi
    // supren super la breton. (CodeRabbit, PR #274)
    val menuPoziciigilo = remember {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val x = anchorBounds.left.coerceIn(
                    0,
                    (windowSize.width - popupContentSize.width).coerceAtLeast(0),
                )
                val y = anchorBounds.bottom.coerceIn(
                    0,
                    (windowSize.height - popupContentSize.height).coerceAtLeast(0),
                )
                return IntOffset(x, y)
            }
        }
    }
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable {
                    logi("Klako", "malfermi kanal-menuon: ${kanalo.slug}")
                    menuMalfermita = true
                }
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .testTag("kanaloTitleMenuo"),
        ) {
            Text(
                kanalo.nomo,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Elekti kanalon")
        }
        if (menuMalfermita) {
            Popup(
                popupPositionProvider = menuPoziciigilo,
                onDismissRequest = { menuMalfermita = false },
                properties = PopupProperties(focusable = true),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    shadowElevation = 8.dp,
                    tonalElevation = 3.dp,
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .heightIn(max = 480.dp)
                            .widthIn(max = 340.dp)
                    ) {
                        itemsIndexed(kanaloj, key = { _, k -> k.slug }) { indekso, k ->
                            val nuna = indekso == nunaIndekso
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        menuMalfermita = false
                                        logi("Klako", "kanalo el faldmenuo: ${k.slug}")
                                        onElektu(indekso)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .testTag("kanaloMenuEro_${k.slug}"),
                            ) {
                                Text(
                                    k.nomo,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (nuna) FontWeight.Bold else FontWeight.Normal,
                                    color = if (nuna) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (nuna) {
                                    Spacer(Modifier.width(8.dp))
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Kunhavigas la kanalon (invita mesaĝo) kaj montras konfirmon/eraron en [snackbarStato]
 * laŭ la efektiva rezulto. Uzata en ambaŭ reĝimoj de la supra breto.
 */
fun kunhavigiKanaloKunSciigo(
    kanalo: Kanalo,
    skopo: CoroutineScope,
    snackbarStato: SnackbarHostState,
) {
    logi("Klako", "kunhavigi kanalon: ${kanalo.slug}")
    skopo.launch {
        when (kunhaviguTekston(
            titolo = "Kunhavigi kanalon",
            teksto = kanaloInvitaMesaĝo(kanalo),
        )) {
            // la share-menuo mem estas la konfirmo
            KunhavigRezulto.SISTEMO -> {}
            KunhavigRezulto.TONDUJO -> snackbarStato.showSnackbar("Invitmesaĝo kopiita en la tondujo.")
            KunhavigRezulto.NE_POVIS -> snackbarStato.showSnackbar("Ne povis kunhavigi la kanalon.")
        }
    }
}

/**
 * Baskulas la plejŝaton de [kanalo] kaj montras sciigon nur kiam oni ALDONAS ŝaton
 * (ne kiam oni forigas). Uzata en ambaŭ reĝimoj de la supra breto.
 */
fun baskuliPlejŝatonKunSciigo(
    kanalo: Kanalo,
    estasPlejŝatata: Boolean,
    sciigoj: Boolean,
    plejŝatatajDeponejo: PlejŝatatajDeponejo,
    skopo: CoroutineScope,
    snackbarStato: SnackbarHostState,
    onAgordoj: () -> Unit,
) {
    logi("Klako", "baskulas plejŝaton: ${kanalo.slug}")
    val antaŭa = estasPlejŝatata
    skopo.launch {
        plejŝatatajDeponejo.baskuliPlejŝaton(kanalo.slug)
        // Montru sciigon nur kiam oni ALDONAS ŝaton (ne kiam oni forigas)
        if (!antaŭa && sciigoj) {
            snackbarStato.showSnackbar(
                message = "Vi ricevos sciigon kiam aperas nova elsendo el ${kanalo.nomo}.",
                actionLabel = "Agordoj",
                duration = SnackbarDuration.Long,
            )?.let { rezulto ->
                if (rezulto == SnackbarResult.ActionPerformed) {
                    onAgordoj()
                    logi("Klako", "Navigas al Agordoj de Snackbar")
                }
            }
        }
    }
}

/**
 * Komponas la invitan mesaĝon, kiun oni kunhavigas pri kanalo (ekz. per
 * retpoŝto): nomo kaj priskribo de la kanalo, poste hjempaĝo, RSS-adreso
 * kaj eventuale la tuja elsendo (rekta elsendfluo).
 */
fun kanaloInvitaMesaĝo(kanalo: Kanalo): String = buildString {
    append(kanalo.nomo)
    if (!kanalo.priskribo.isNullOrBlank()) append("\n\n").append(kanalo.priskribo)
    kanalo.retejoUrl?.let { append("\n\nHejmpaĝo: $it") }
    kanalo.podkastaRssUrl?.let { append("\n\nRSS: $it") }
    kanalo.rektaElsendaSonoUrl?.let { append("\n\nTuja elsendo: $it") }
}

/**
 * Diskreta vico sub la supra breto: montras la RSS-adreson de la kanalo kun klarigo
 * kaj butonoj por kopii kaj "Kunhavigi kanalon" — tio sendas invitan mesaĝon
 * (priskribo, hjempaĝo, RSS) per la sistemo, ekz. retpoŝto (C54).
 */
@Composable
fun RssAdresVico(
    rss: String,
    kanaloNomo: String,
    onKopii: () -> Unit,
    onKunhavigi: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                "RSS-adreso de $kanaloNomo:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // La ligilo mem estas klakebla — malfermas ĝin en nova fenestro/krozilo
            Text(
                rss,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                modifier = Modifier.clickable { malfermuLigon(rss) }
            )
            Text(
                "Uzu ĝin por aboni la kanalon en alia podkasto-ludilo, ekzemple AntennaPod, Pocket Casts aŭ Podcast Addict.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                OutlinedButton(onClick = onKopii) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Kopii")
                }
                OutlinedButton(onClick = onKunhavigi) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Kunhavigi kanalon")
                }
            }
        }
    }
}

/**
 * Envolvas [KanalEkrano] en [HorizontalPager] por ebligi horizontalan svipon
 * inter kanaloj.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KanalEkranoKunSvipo(
    komencaKanalo: Kanalo,
    kanaloj: List<Kanalo>,
    elsendoDeponejo: ElsendoDeponejoImpl,
    plejŝatatajDeponejo: PlejŝatatajDeponejo,
    agordojDeponejo: AgordojDeponejo,
    onReen: () -> Unit,
    /** Raportas la nune VIDATAN kanalon (sekvas svipojn) — por la mini-ludilbreto kiam nenio ludas. */
    onVidataKanalo: (Kanalo) -> Unit = {},
    onElsendo: (Elsendo) -> Unit = {},
    onLudi: (Sonfonto) -> Unit = {},
    onAgordoj: () -> Unit = {},
    onRedaktiFonton: (Kanalo) -> Unit = {},
    ludilo: LudiloRegilo? = null,
    /** La ludvico — por la ludvico-butono en la supra breto (montriĝas nur se ne malplena). */
    ludvicoVico: StateFlow<List<Elsendo>>? = null,
    onLudvico: () -> Unit = {},
) {
    if (kanaloj.size <= 1) {
        val k = kanaloj.firstOrNull() ?: komencaKanalo
        KanaloEkrano(
            kanalo = k,
            elsendoDeponejo = elsendoDeponejo,
            plejŝatatajDeponejo = plejŝatatajDeponejo,
            agordojDeponejo = agordojDeponejo,
            onReen = onReen,
            onElsendo = onElsendo,
            onLudi = onLudi,
            onAgordoj = onAgordoj,
            onRedaktiFonton = onRedaktiFonton,
            ludilo = ludilo,
            ludvicoVico = ludvicoVico,
            onLudvico = onLudvico,
        )
        LaunchedEffect(k) { onVidataKanalo(k) }
        return
    }

    val komencaPaĝo = kanaloj.indexOfFirst { it.slug == komencaKanalo.slug }.let { if (it < 0) 0 else it }
    val paĝoStato = rememberPagerState(initialPage = komencaPaĝo) { kanaloj.size }
    val skopo = rememberCoroutineScope()
    val snackbarStato = remember { SnackbarHostState() }

    // La RSS-karteto montriĝas po kanalo — la fiksa supra breto agas je la vidata kanalo
    val montruRssPoKanalo = remember { mutableStateMapOf<String, Boolean>() }

    // La fiksa supra breto bezonas scii, ĉu la vidata kanalo estas plejŝatata, kaj ĝian sciig-agordon
    val plejŝatataj by plejŝatatajDeponejo.observiPlejŝatatajn().collectAsState()
    val sciigoj by agordojDeponejo.sciigoj.collectAsState()

    // Sekvu svipojn: la vidata kanalo ŝanĝiĝas kiam paĝo ekvidiĝas (settledPage)
    LaunchedEffect(paĝoStato.settledPage, kanaloj) {
        kanaloj.getOrNull(paĝoStato.settledPage)?.let(onVidataKanalo)
    }

    // La supra breto sekvas settledPage (stabila: titolo kaj agoj ne ŝanĝiĝas dum
    // la moviĝo); la langet-strio legas la paĝ-staton rekte (glitanta bloko +
    // kun-rulado laŭ la svipa frakcio).
    val vidataKanalo = kanaloj.getOrNull(paĝoStato.settledPage) ?: komencaKanalo

    // Komuna vojo por ŝanĝi kanalon: langet-klako AŬ faldmenuo sub la titolo —
    // ambaŭ glitigas la paĝilon, kaj la strio sekvas per sia kun-rulado.
    val iruAlPaĝo: (Int) -> Unit = { indekso ->
        skopo.launch {
            try {
                paĝoStato.animateScrollToPage(indekso)
            } catch (e: CancellationException) {
                // Uzanta svipo interrompis la animacion — nur la propra
                // nuligo disvastiĝu (regulo el #205)
                coroutineContext.ensureActive()
                logd("KanalEkranoKunSvipo", "Paĝa animacio interrompiĝis: ${e.message}")
            }
        }
    }

    Scaffold(
        topBar = {
            Column {
                KanaloSupraBreto(
                    kanalo = vidataKanalo,
                    estasPlejŝatata = vidataKanalo.slug in plejŝatataj,
                    onReen = onReen,
                    onKunhavigi = { kunhavigiKanaloKunSciigo(vidataKanalo, skopo, snackbarStato) },
                    onBaskuliPlejŝaton = {
                        baskuliPlejŝatonKunSciigo(
                            kanalo = vidataKanalo,
                            estasPlejŝatata = vidataKanalo.slug in plejŝatataj,
                            sciigoj = sciigoj,
                            plejŝatatajDeponejo = plejŝatatajDeponejo,
                            skopo = skopo,
                            snackbarStato = snackbarStato,
                            onAgordoj = onAgordoj,
                        )
                    },
                    ludvicoVico = ludvicoVico,
                    onLudvico = onLudvico,
                    onBaskuliRss = {
                        val slug = vidataKanalo.slug
                        montruRssPoKanalo[slug] = montruRssPoKanalo[slug] != true
                    },
                    onRedaktiFonton = onRedaktiFonton,
                    kanaloj = kanaloj,
                    onElektuKanaloElMenuo = iruAlPaĝo,
                )
                KanaloTabStrio(
                    kanaloj = kanaloj,
                    paĝoStato = paĝoStato,
                    onElektu = iruAlPaĝo,
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarStato) },
    ) { padding ->
        HorizontalPager(
            state = paĝoStato,
            modifier = Modifier.padding(padding),
        ) { paĝo ->
            val kanalo = kanaloj[paĝo]
            KanaloEkrano(
                kanalo = kanalo,
                elsendoDeponejo = elsendoDeponejo,
                plejŝatatajDeponejo = plejŝatatajDeponejo,
                agordojDeponejo = agordojDeponejo,
                onReen = onReen,
                onElsendo = onElsendo,
                onLudi = onLudi,
                onAgordoj = onAgordoj,
                onRedaktiFonton = onRedaktiFonton,
                ludilo = ludilo,
                ludvicoVico = ludvicoVico,
                onLudvico = onLudvico,
                // Komuna reĝimo: la fiksa breto + strio supre jam anstataŭas la propran breton
                montruPropranSupranBreton = false,
                dividitaSnackbarStato = snackbarStato,
                montruRssElĈirkaŭanto = montruRssPoKanalo[kanalo.slug] == true,
            )
        }
    }
}

@Composable
private fun KanalInformoj(kanalo: Kanalo, ludilo: LudiloRegilo?, evoluo: Boolean = false) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Emblemo — tutpaĝa larĝo, adaptas aldon altecon
        if (kanalo.emblemoUrl != null) {
            AsyncImage(
                model = kanalo.emblemoUrl,
                contentDescription = "Emblemo de ${kanalo.nomo}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(12.dp))
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth().height(120.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }

        // Neniu kanal-nomo sub la emblemo: ĝi videblas en la bildo mem
        // (aŭ en la langet-strio, se la kanalo ne havas emblemon).

        // Mallonga priskribo el la kanalkonfiguro (nedeviga)
        if (!kanalo.priskribo.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                kanalo.priskribo,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        // Retejo kaj retpoŝto — kiel klakeblaj tekstoj (ne butonoj), por ŝpari vertikalan spacon
        if (kanalo.retejoUrl != null || kanalo.retpoŝto != null) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (kanalo.retejoUrl != null) {
                    Text(
                        kanalo.retejoUrl.removePrefix("https://").removePrefix("http://").removeSuffix("/"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clickable { logi("Klako", "retejo ${kanalo.slug}"); malfermuLigon(kanalo.retejoUrl) }
                            .padding(4.dp)
                    )
                    if (kanalo.retpoŝto != null) Spacer(Modifier.width(12.dp))
                }
                if (kanalo.retpoŝto != null) {
                    Text(
                        text = kanalo.retpoŝto,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clickable(onClick = {
                            logi("Klako", "retpoŝto ${kanalo.slug}")
                            val stato = ludilo?.stato?.value
                            val nunaElsendo: Elsendo? = when (stato?.nunaFonto) {
                                is Sonfonto.ElsendoFonto -> (stato.nunaFonto as Sonfonto.ElsendoFonto).elsendo
                                is Sonfonto.LokaElsendo -> (stato.nunaFonto as Sonfonto.LokaElsendo).elsendo
                                else -> null
                            }?.takeIf { it.kanaloSlug == kanalo.slug }
                            val teksto = if (nunaElsendo != null) {
                                val verbTempo = if (stato?.stato is LudantoStato.Ludas || stato?.stato is LudantoStato.Konektas)
                                    "aŭskultas" else "aŭskultis"
                                "Mi $verbTempo la elsendon (${nunaElsendo.titolo} — ${nunaElsendo.dato}) kaj havas komenton"
                            } else {
                                "Mi aŭskultas la elsendon kaj havas komenton"
                            }
                            malfermuRetpoŝton(
                                retpoŝto = kanalo.retpoŝto,
                                temo = "Pri ${kanalo.nomo}",
                                teksto = teksto,
                            )
                        })
                    )
                }
            }
        }

        // Programista reĝimo: la agord-datumoj de tiu kanalo (1 linio, klakeble elfaldebla)
        if (evoluo) {
            var elfaldita by remember(kanalo.slug) { mutableStateOf(false) }
            Spacer(Modifier.height(4.dp))
            Text(
                kanalo.toString(),
                maxLines = if (elfaldita) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        logi("Klako", "kanalo-datumoj de ${kanalo.slug}: ${if (elfaldita) "enfoldigu" else "elfaldu"}")
                        elfaldita = !elfaldita
                    }
                    .padding(horizontal = 16.dp),
            )
        }

        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
internal fun ElsendoEro(
    elsendo: Elsendo,
    onClick: () -> Unit,
    /** Kanala nomo — aldoniĝas al la subtekstoj, kiam la listo miksas kanalojn
     *  (ekz. la plena "Kio novas"-paĝo). Ĉe null (defaŭlto) nenio aldoniĝas. */
    kanaloNomo: String? = null,
) {
    ListItem(
        headlineContent = {
            Text(
                elsendo.titolo,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium
            )
        },
        supportingContent = {
            // Dato maldekstre de la daŭro (anstataŭ aparta datum-titolo super la grupo)
            val partoj = mutableListOf<String>()
            if (elsendo.dato.isNotBlank()) partoj.add(elsendo.dato)
            if (kanaloNomo != null) partoj.add(kanaloNomo)
            val daŭro = elsendo.daŭro
            if (daŭro != null && daŭro > 0) {
                val min = daŭro / 60
                val sek = daŭro % 60
                partoj.add("$min:${sek.toString().padStart(2, '0')}")
            }
            if (partoj.isNotEmpty()) {
                Text(
                    partoj.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        leadingContent = {
            if (elsendo.bildoUrl != null) {
                AsyncImage(
                    model = elsendo.bildoUrl,
                    contentDescription = "Bildeto de ${elsendo.titolo}",
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
                )
            } else {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
        },
        modifier = Modifier.clickable(onClick = onClick)
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Preview(name = "KanaloEkrano", showBackground = true, heightDp = 400)
@Composable
fun KanaloEkranoPreview() {
    pTemo {
        KanaloEkrano(
            kanalo = pKanaloj[1],
            elsendoDeponejo = PreviewElsendoDeponejo(listOf(pElsendo)),
            plejŝatatajDeponejo = pPlejŝatatajDeponejo(),
            agordojDeponejo = dk.nordfalk.esperanto.data.repository.AgordojDeponejoImpl(),
            onReen = {},
        )
    }
}
