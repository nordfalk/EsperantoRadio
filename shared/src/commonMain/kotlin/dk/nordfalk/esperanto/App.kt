package dk.nordfalk.esperanto

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.savedstate.serialization.SavedStateConfiguration
import dk.nordfalk.esperanto.data.config.kreuSettings
import dk.nordfalk.esperanto.data.repository.AgordojDeponejoImpl
import dk.nordfalk.esperanto.data.repository.ĝisdatiguSciigSkedon
import dk.nordfalk.esperanto.data.repository.kreuFluanElŝutilon
import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.domain.model.ElŝutitaElsendo
import dk.nordfalk.esperanto.domain.model.Sonfonto
import dk.nordfalk.esperanto.domain.PLAY_STORE_LIGILO
import dk.nordfalk.esperanto.domain.player.LudiloRegilo
import dk.nordfalk.esperanto.domain.player.SciigoKontroloj
import dk.nordfalk.esperanto.domain.player.TranssaltaSciigo
import dk.nordfalk.esperanto.domain.player.kreuDefaŭltanLudiloRegilon
import dk.nordfalk.compose.material3.rememberDrawerState
import io.sentry.kotlin.multiplatform.Sentry
import io.sentry.kotlin.multiplatform.protocol.Breadcrumb
import dk.nordfalk.esperanto.navigation.RetumilaNavigado
import dk.nordfalk.esperanto.navigation.Vojo
import dk.nordfalk.esperanto.navigation.vojaTitolo
import dk.nordfalk.esperanto.ui.*
import dk.nordfalk.esperanto.ui.MuzaikoTiparo
import dk.nordfalk.esperanto.ui.MuzaikoFormoj
import dk.nordfalk.esperanto.ui.temuKolorskemo
import dk.nordfalk.esperanto.ui.TemoNomo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic

// internal: la UI-testoj reuzas ĝin por rememberNavBackStack (vidu PuŝoSenDuplikatoTest)
internal val navConfig = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(Vojo.Hejmo::class, Vojo.Hejmo.serializer())
            subclass(Vojo.Kanalaro::class, Vojo.Kanalaro.serializer())
            subclass(Vojo.KioNovas::class, Vojo.KioNovas.serializer())
            subclass(Vojo.Plejŝatataj::class, Vojo.Plejŝatataj.serializer())
            subclass(Vojo.Serĉo::class, Vojo.Serĉo.serializer())
            subclass(Vojo.Elŝutoj::class, Vojo.Elŝutoj.serializer())
            subclass(Vojo.Ludvico::class, Vojo.Ludvico.serializer())
            subclass(Vojo.Alarmoj::class, Vojo.Alarmoj.serializer())
            subclass(Vojo.Agordoj::class, Vojo.Agordoj.serializer())
            subclass(Vojo.Diagnozo::class, Vojo.Diagnozo.serializer())
            subclass(Vojo.KanaloDetalo::class, Vojo.KanaloDetalo.serializer())
            subclass(Vojo.ElsendoDetalo::class, Vojo.ElsendoDetalo.serializer())
            subclass(Vojo.FontaRedakto::class, Vojo.FontaRedakto.serializer())
        }
    }
}

/**
 * Ĉu du nav-ŝlosiloj celas la SAMAN enirejon. La cel-identeco de la detalaj
 * vojoj estas nur la identigilo (slug aŭ id+kanaloSlug) — la vizito-kodo ne
 * gravas (ĉiu puŝo estas aparta vizito kun propra nav3-stato — vidu Vojoj.kt).
 * Por ĉiuj aliaj vojoj valoro-egalo sufiĉas.
 */
internal fun estasSamaCelo(a: NavKey?, b: Vojo): Boolean = when {
    a is Vojo.ElsendoDetalo && b is Vojo.ElsendoDetalo ->
        a.id == b.id && a.kanaloSlug == b.kanaloSlug
    a is Vojo.KanaloDetalo && b is Vojo.KanaloDetalo -> a.slug == b.slug
    a is Vojo.FontaRedakto && b is Vojo.FontaRedakto -> a.slug == b.slug
    else -> a == b
}

/**
 * Puŝas [vojo] al la nav-stako kaj antaŭe forigas ĉiun vojon de la SAMA celo
 * (nav-ŝlosila egalo aŭ, por ElsendoDetalo, la sama id+kanaloSlug) el la TUTA stako — ne nur el la supro.
 *
 * Kial: nav3 ŝargas kaj konservas la staton de eniro per ĝia `contentKey`
 * (`"$key:${key::class}"`), kiu dependas de la tuta VOJ-VALORO. La sama celo
 * dufoje en la stako estus konfuza (revenigo trairus la saman detalon dufoje);
 * la celo do aperu nur unufoje, ĉe la supro — revenigo el la nova eniro
 * kondukas reen al la ekrano, el kiu oni puŝis (ekz. la kanal-ekranon
 * anstataŭ malnova, forlasita detalo de la sama elsendo).
 *
 * @return ĉu estis forigita malnova vojo de la sama celo (anstataŭigo)
 */
internal fun puŝuVojon(backStack: MutableList<NavKey>, vojo: Vojo): Boolean {
    val anstataŭigis = backStack.removeAll { estasSamaCelo(it, vojo) }
    backStack.add(vojo)
    return anstataŭigis
}

/**
 * La elsendo por la detala eniro: la kanala fluo venkas; se ĝi ne plu havas la
 * elsendon, sed ĝi estas elŝutita, uzeblas la elŝutita kopio (eksterrete).
 */
internal fun trovuElsendonPorDetalo(
    kanalajElsendoj: List<Elsendo>,
    elŝutoj: Map<String, ElŝutitaElsendo>,
    id: String,
): Elsendo? = kanalajElsendoj.firstOrNull { it.id == id } ?: elŝutoj[id]?.elsendo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EsperantoRadioApp(
    ludilo: LudiloRegilo = kreuDefaŭltanLudiloRegilon(),
) {
    val malhela = androidx.compose.foundation.isSystemInDarkTheme()
    val settings = remember { kreuSettings() }
    val agordojDeponejo = remember { AgordojDeponejoImpl(settings) }
    val temoNomo by agordojDeponejo.temo.collectAsState()
    val temo = runCatching { TemoNomo.valueOf(temoNomo) }.getOrDefault(TemoNomo.ANTONIA)

    MaterialTheme(
        colorScheme = temuKolorskemo(temo, malhela),
        typography = MuzaikoTiparo,
        shapes = MuzaikoFormoj,
    ) {
        if (!AppStato.inicialigita()) {
            AppStato.inicialigu(ludilo, settings, agordojDeponejo)
        }
        val kanaloDeponejo = AppStato.kanaloDeponejo!!
        val proprajFontojDeponejo = AppStato.proprajFontojDeponejo!!
        val elsendoDeponejo = AppStato.elsendoDeponejo!!
        val kanalaroViewModel = AppStato.kanalaroViewModel!!
        val hejmoViewModel = AppStato.hejmoViewModel!!
        val plejŝatatajDeponejo = AppStato.plejŝatatajDeponejo!!
        val serĉoDeponejo = AppStato.serĉoDeponejo!!
        val elŝutDeponejo = AppStato.elŝutDeponejo!!
        val alarmoDeponejo = AppStato.alarmoDeponejo!!
        val ludatojDeponejo = AppStato.ludatojDeponejo!!
        val ludvicoRegilo = AppStato.ludvicoRegilo!!
        val diagnozoRegilo = AppStato.diagnozoRegilo!!
        val apajNovaĵojDeponejo = AppStato.apajNovaĵojDeponejo!!
        val scope = rememberCoroutineScope()

        LaunchedEffect(Unit) { ludvicoRegilo.komenci() }

        // Konektu sciigo-kontrolon (Venonta) al LudvicoRegilo
        LaunchedEffect(Unit) {
            SciigoKontroloj.onVenonta = {
                val nunaElsendo = when (val fonto = ludvicoRegilo.stato.value.nunaFonto) {
                    is Sonfonto.ElsendoFonto -> fonto.elsendo
                    is Sonfonto.LokaElsendo -> fonto.elsendo
                    else -> null
                }
                ludvicoRegilo.ludiSekvan(nunaElsendo)
            }
        }

        // Savu pozicion kiam la komponanto detruiĝas (ekz. fermo de la apo).
        DisposableEffect(ludvicoRegilo) {
            onDispose {
                CoroutineScope(Dispatchers.Main).launch { ludvicoRegilo.savuPozicionNun() }
            }
        }

        val backStack = rememberNavBackStack(navConfig, Vojo.Hejmo)
        val kanaloj by kanaloDeponejo.observiKanalojn().collectAsState()
        val ludantoStato by ludilo.stato.collectAsState()

        val nunaVojo = backStack.lastOrNull()

        // Hoistita elfaldita-ŝtato de la mini-ludilbreto — por ke reen-butono kaj
        // klako ekstere povu kolapsi ĝin
        var elfaldita by rememberSaveable { mutableStateOf(false) }

        // Ĉu la novaĵ-dialogo estas montrata per la turkest-ero „Apaj novaĵoj“
        var novaĵojMontratajPerMenua by remember { mutableStateOf(false) }

        // Gluiĝema sekvanta enhavo: kiam nenio ludas, la miniludilbreto montras la
        // LASTE MONSTRITAN enhavon — la lastan vidatan detalan celon (sekvante
        // svipojn) aŭ la lastan ludatan elsendon/kanalon. Nur vidado kaj ludado
        // ĝisdatigas ĝin; nura navigado (reen, langetoj, tirkesto) ne.
        // Bazo-eltenaĵo post restarto: la lasta elsendo laŭ la persistaj ludatoj.
        val lastatempeLudatajFluo = remember {
            AppStato.hejmoViewModel?.lastatempeLudataj ?: MutableStateFlow(emptyList<Elsendo>())
        }
        val lastatempeLudataj by lastatempeLudatajFluo.collectAsState()
        val sekvantaRegilo = remember {
            SekvantaEnhavoRegilo(semo = { lastatempeLudataj.firstOrNull() })
        }
        LaunchedEffect(ludantoStato.nunaFonto) { sekvantaRegilo.ludisFonton(ludantoStato.nunaFonto) }

        // Enkonduk-transsalto (C59a): kiam la ludilo transsaltas la enkondukon
        // de kanalo, montru mallongan snackbar-on; klako sur „Agordoj“ malfermas
        // klarigan dialogon kun vojo al la agordoj (vidu transsaltaDialogo malsupre).
        val transsaltaSnackbarStato = remember { SnackbarHostState() }
        var transsaltaDialogo by remember { mutableStateOf<TranssaltaSciigo?>(null) }
        LaunchedEffect(Unit) {
            ludvicoRegilo.transsaltajSciigoj.collect { sciigo ->
                if (agordojDeponejo.montruTranssaltanSciigon.value) {
                    val rezulto = transsaltaSnackbarStato.showSnackbar(
                        message = "Transsaltis la enkondukon",
                        actionLabel = "Agordoj",
                        duration = SnackbarDuration.Short,
                    )
                    if (rezulto == SnackbarResult.ActionPerformed) {
                        logi("Klako", "Transsalta snackbar → dialogo (${sciigo.kanaloSlug}, ${sciigo.sekundoj}s)")
                        transsaltaDialogo = sciigo
                    }
                }
            }
        }

        // Observi ŝanĝojn de ŝatoj kaj sciigoj por ĝisdatigi la fonan skedon
        val plejŝatataj by plejŝatatajDeponejo.observiPlejŝatatajn().collectAsState()
        val sciigoj by agordojDeponejo.sciigoj.collectAsState()
        LaunchedEffect(plejŝatataj, sciigoj) {
            ĝisdatiguSciigSkedon(plejŝatataj, sciigoj)
        }

        // Observi atendantan elsendo-navigadon (de sciigo-klako)
        val atendantaElsendo by dk.nordfalk.esperanto.data.repository.AtendantaElsendoNavigacio.elsendo.collectAsState()

        fun switchTab(vojo: Vojo) {
            val antaŭa = nunaVojo?.let { it::class.simpleName } ?: "nenio"
            logi("Nav", "→ tab: $vojo")
            if (raportadoAktiva) Sentry.addBreadcrumb(Breadcrumb.navigation(antaŭa, vojo::class.simpleName ?: "?"))
            backStack.clear()
            puŝuVojon(backStack, Vojo.Hejmo)
            if (vojo !is Vojo.Hejmo) puŝuVojon(backStack, vojo)
        }

        fun push(vojo: Vojo) {
            // Evitu duplikatan celon supre de la stako — ekz. klako sur la
            // mini-ludilbreto dum la elsendo jam estas malfermita ne puŝu duan viziton
            if (estasSamaCelo(backStack.lastOrNull(), vojo)) {
                logi("Nav", "→ push preterlasita (jam supre): $vojo")
                return
            }
            val antaŭa = nunaVojo?.let { it::class.simpleName } ?: "nenio"
            logi("Nav", "→ push: $vojo")
            if (raportadoAktiva) Sentry.addBreadcrumb(Breadcrumb.navigation(antaŭa, vojo::class.simpleName ?: "?"))
            // Forigu eventualan malnovan vojon de la sama celo el la tuta stako (vidu puŝuVojon):
            // la sama detalo ne aperu dufoje en la stako
            if (puŝuVojon(backStack, vojo)) {
                logi("Nav", "→ anstataŭigis malnovan vojon de la sama celo (${vojo::class.simpleName})")
            }
        }

        LaunchedEffect(atendantaElsendo) {
            atendantaElsendo?.let {
                logi("Nav", "→ sciigo: malfermas elsendon ${it.id}")
                push(Vojo.ElsendoDetalo(it.id, it.kanaloSlug))
                dk.nordfalk.esperanto.data.repository.AtendantaElsendoNavigacio.setu(null)
            }
        }

        fun reen() {
            logi("Nav", "← reen")
            if (backStack.size > 1) backStack.removeLastOrNull()
        }

        // Retumila integrigo — finfajnigo de la reta versio (C56): je la retumilo la reen-butono de la
        // retumilo navigu en la apo (Historio-API) anstataŭ forlasi la paĝon,
        // kaj la langeta titolo (document.title) sekvu la aktualan ekranon.
        // La reen-prioritato spegulas la platforman reen-butonon: unue la internaj
        // traktiloj (kolapso de la elfaldita mini-ludilbreto — por Android ĝi vivas en la
        // NavigationBackHandler malsupre), nur poste la nav-stako.
        LaunchedEffect(Unit) {
            RetumilaNavigado.startu(
                onReen = { reen() },
                onReenProponata = {
                    if (elfaldita) {
                        logi("Nav", "← reen (retumilo): enfoldigas ludilbreton")
                        elfaldita = false
                        true
                    } else {
                        false
                    }
                },
            )
        }
        val paĝotitolo = vojaTitolo(nunaVojo, kanaloj)
        LaunchedEffect(nunaVojo, backStack.size, paĝotitolo) {
            RetumilaNavigado.stakŜanĝiĝis(backStack.size, paĝotitolo)
        }

        // Flankaj ekranoj (dua nivelo) estas tutekranoj sen mini-ludilbreto —
        // unueca modelo por Agordoj, Alarmoj, Elŝutoj, Ludvico kaj Diagnozo
        fun estasFlankaEkrano(vojo: Any?) = vojo is Vojo.Agordoj ||
            vojo is Vojo.Alarmoj || vojo is Vojo.Elŝutoj ||
            vojo is Vojo.Ludvico || vojo is Vojo.Diagnozo

        val montruMiniLudilbreton = !estasFlankaEkrano(nunaVojo)

        fun estasĈefaEkrano(vojo: Any?) =
            vojo is Vojo.Hejmo || vojo is Vojo.Kanalaro ||
            vojo is Vojo.Plejŝatataj || vojo is Vojo.Serĉo

        // Ĉiuj tirkest-eroj kondutas kiel supranivelaj celoj: la stako rekomenciĝas
        // je [Hejmo, elektita vojo], reen-gesto revenas al Hejmo.
        val tirkestStato = rememberDrawerState(DrawerValue.Closed)
        fun elektuTirkeste(vojo: Vojo) {
            scope.launch { tirkestStato.close() }
            switchTab(vojo)
        }

        // Langet-ŝanĝoj fadas (fade-through); detalaj puŝoj/reenigoj glitas horizontale.
        // La implicitaj transiroj de NavDisplay estas platform-dependaj (sur Desktop kaj
        // Web ili tute mankas), do ni difinas ilin eksplicite por ĉiuj platformoj.

        // La tirkesto mem vivas interne de ĉiu ĉefekrano, sub la supra breto
        // (vidu HejmoEkrano ktp.); ĉi tie ni transdonas nur la staton kaj la enhavon.
        val tirkestEnhavo: @Composable () -> Unit = {
            NavigaTirkesto(
                tirkestStato = tirkestStato,
                nunaVojo = nunaVojo,
                onElektu = ::elektuTirkeste,
                onApajNovaĵoj = {
                    logi("Nav", "→ turkesto: montras la apajn novaĵojn")
                    novaĵojMontratajPerMenua = true
                },
                onAldoniFonton = {
                    logi("Nav", "→ turkesto: aldoni propran RSS-fonton")
                    push(Vojo.FontaRedakto(null))
                },
                prizorgantaRetpoŝto = AppStato.prizorgantaRetpoŝto,
            )
        }

        // La SUPRA sistem-rando (statusbreto) estas konscie NE konsumita ĉi tie:
        // ĉiu ekrano havas TopAppBar, kiu defaŭlte desegnas sian fonkoloron
        // malantaŭ la statusbreto kaj surmetas sian propran supran enmeton
        // (TopAppBarDefaults.windowInsets = sistem-randoj limigita al Supro+
        // Horizontalo). Scaffold kalkulas la supran enmeton de la enhavo el la
        // MEZURITA alto de la breto (kiu jam enhavas la statusbreton) — do ne
        // okazas duobla enmeto. Malsupro kaj flankoj restas tutmonde konsumitaj
        // (mini-ludilbreto, snackbar-oj, tirkesto).
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.systemBars.only(
                        WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                    )
                )
        ) {
            Box(modifier = Modifier.weight(1f)) {
                NavDisplay(
                    backStack = backStack,
                    onBack = { reen() },
                    transitionSpec = {
                        if (estasĈefaEkrano(initialState.key) && estasĈefaEkrano(targetState.key)) {
                            // langet-ŝanĝo: subtila fade-through
                            fadeIn(tween(200)) togetherWith fadeOut(tween(90))
                        } else {
                            // detala puŝo: nova ekrano glitas el dekstre
                            (slideInHorizontally(tween(240)) { it / 4 } + fadeIn(tween(240))) togetherWith
                                (slideOutHorizontally(tween(240)) { -it / 4 } + fadeOut(tween(240)))
                        }
                    },
                    popTransitionSpec = {
                        if (estasĈefaEkrano(initialState.key) && estasĈefaEkrano(targetState.key)) {
                            fadeIn(tween(200)) togetherWith fadeOut(tween(90))
                        } else {
                            // reenigo: detala ekrano glitas reen dekstren
                            (slideInHorizontally(tween(240)) { -it / 4 } + fadeIn(tween(240))) togetherWith
                                (slideOutHorizontally(tween(240)) { it / 4 } + fadeOut(tween(240)))
                        }
                    },
                    entryProvider = entryProvider {
                        entry<Vojo.Hejmo> {
                            HejmoEkrano(
                                kanaloDeponejo = kanaloDeponejo,
                                elsendoDeponejo = elsendoDeponejo,
                                onKanalo = { kanalo -> push(Vojo.KanaloDetalo(kanalo.slug)) },
                                onKanalaro = { switchTab(Vojo.Kanalaro) },
                                onKioNovas = { push(Vojo.KioNovas) },
                                tirkestStato = tirkestStato,
                                tirkestEnhavo = tirkestEnhavo,
                                onElsendo = { elsendo -> push(Vojo.ElsendoDetalo(elsendo.id, elsendo.kanaloSlug)) },
                                onLudi = { elsendo ->
                                    logi("Nav", "Hejmo: ludas elsendon ${elsendo.id}")
                                    scope.launch { ludvicoRegilo.ludiElsendon(elsendo) }
                                },
                                onAgordoj = { push(Vojo.Agordoj) },
                                onSerĉo = { push(Vojo.Serĉo) },
                                onAlarmoj = { push(Vojo.Alarmoj) },
                                onElŝutoj = { push(Vojo.Elŝutoj) },
                                onKaŝuHejmajnAvertojn = {
                                    // Kaŝu la NUNAJN problemo-tipojn; nova problemo poste reaperigos la karton
                                    agordojDeponejo.kaŝuAvertojn(diagnozoRegilo.problemoj.value.map { it.tipo }.toSet())
                                },
                                diagnozoProblemoj = diagnozoRegilo.problemoj,
                                kaŝitajAvertoj = agordojDeponejo.kaŝitajAvertoj,
                                novaVersio = AppStato.novaVersio,
                                onNovaVersio = {
                                    // La versio-karto remalfermas la apajn novaĵojn —
                                    // la dialogo montras tiam ankaŭ la ĝisdatig-butonon
                                    logi("Nav", "versio-karto → montras la apajn novaĵojn")
                                    novaĵojMontratajPerMenua = true
                                },
                                onElŝuti = { elsendo ->
                                    logi("Nav", "Hejmo: elŝutas ${elsendo.id}")
                                    scope.launch { elŝutDeponejo.elŝuti(elsendo) }
                                },
                                onAldoniAlVico = { elsendo ->
                                    logi("Nav", "Hejmo: aldonas al ludvico ${elsendo.id}")
                                    scope.launch { ludvicoRegilo.aldoniAlVico(elsendo) }
                                },
                                ludatojDeponejo = ludatojDeponejo,
                                ludilo = ludilo,
                                elŝutDeponejo = elŝutDeponejo,
                                ludvicoVico = ludvicoRegilo.vico,
                                onLudvico = { push(Vojo.Ludvico) },
                            )
                        }
                        entry<Vojo.KioNovas> {
                            KioNovasEkrano(
                                viewModel = hejmoViewModel,
                                onReen = { reen() },
                                onElsendo = { elsendo -> push(Vojo.ElsendoDetalo(elsendo.id, elsendo.kanaloSlug)) },
                                ludvicoVico = ludvicoRegilo.vico,
                                onLudvico = { push(Vojo.Ludvico) },
                            )
                        }
                        entry<Vojo.Kanalaro> {
                            KanalaroEkrano(
                                viewModel = kanalaroViewModel,
                                onKanalo = { kanalo -> push(Vojo.KanaloDetalo(kanalo.slug)) },
                                tirkestStato = tirkestStato,
                                tirkestEnhavo = tirkestEnhavo,
                                onElŝutoj = { push(Vojo.Elŝutoj) },
                                onAlarmoj = { push(Vojo.Alarmoj) },
                                onAgordoj = { push(Vojo.Agordoj) },
                                onAldoniFonton = {
                                    logi("Nav", "→ nova propra RSS-fonto")
                                    push(Vojo.FontaRedakto(null))
                                },
                                ludvicoVico = ludvicoRegilo.vico,
                                onLudvico = { push(Vojo.Ludvico) },
                                onLudi = { fonto ->
                                    logi("Nav", "Ludas: $fonto")
                                    scope.launch {
                                        when (fonto) {
                                            is Sonfonto.ElsendoFonto -> ludvicoRegilo.ludiElsendon(fonto.elsendo)
                                            is Sonfonto.LokaElsendo -> ludvicoRegilo.ludiElsendon(fonto.elsendo)
                                            // (PR #92) tra la regilo — reprovo/kalkuloj/dedup restas koheraj
                                            is Sonfonto.RektaKanalo -> ludvicoRegilo.ludiRektan(fonto.kanalo)
                                        }
                                    }
                                },
                            )
                        }
                        entry<Vojo.Plejŝatataj> {
                            PlejŝatatajEkrano(
                                plejŝatatajDeponejo = plejŝatatajDeponejo,
                                kanaloDeponejo = kanaloDeponejo,
                                onKanalo = { kanalo -> push(Vojo.KanaloDetalo(kanalo.slug)) },
                                ludvicoVico = ludvicoRegilo.vico,
                                onLudvico = { push(Vojo.Ludvico) },
                                tirkestStato = tirkestStato,
                                tirkestEnhavo = tirkestEnhavo,
                            )
                        }
                        entry<Vojo.Serĉo> {
                            SerĉoEkrano(
                                serĉoDeponejo = serĉoDeponejo,
                                ludvicoVico = ludvicoRegilo.vico,
                                onLudvico = { push(Vojo.Ludvico) },
                                tirkestStato = tirkestStato,
                                tirkestEnhavo = tirkestEnhavo,
                                onElsendo = { elsendo -> push(Vojo.ElsendoDetalo(elsendo.id, elsendo.kanaloSlug)) },
                                onKanalo = { kanalo -> push(Vojo.KanaloDetalo(kanalo.slug)) },
                            )
                        }
                        entry<Vojo.Elŝutoj> {
                            ElŝutitajEkrano(
                                elŝutDeponejo = elŝutDeponejo,
                                ludilo = ludilo,
                                onReen = { reen() },
                                onLudi = { fonto ->
                                    logi("Nav", "Ludas elŝutitan: $fonto")
                                    val elsendo = when (fonto) {
                                        is Sonfonto.ElsendoFonto -> fonto.elsendo
                                        is Sonfonto.LokaElsendo -> fonto.elsendo
                                        is Sonfonto.RektaKanalo -> null
                                    }
                                    if (elsendo != null) {
                                        scope.launch { ludvicoRegilo.ludiElsendon(elsendo) }
                                    } else {
                                        // fonto estas RektaKanalo — same kiel en la Kanalaro-listo (PR #92)
                                        scope.launch { ludvicoRegilo.ludiRektan((fonto as Sonfonto.RektaKanalo).kanalo) }
                                    }
                                },
                                onElsendo = { elsendo -> push(Vojo.ElsendoDetalo(elsendo.id, elsendo.kanaloSlug)) },
                            )
                        }
                        entry<Vojo.Ludvico> {
                            LudvicoEkrano(
                                ludvicoRegilo = ludvicoRegilo,
                                onReen = { reen() },
                                onElsendo = { elsendo -> push(Vojo.ElsendoDetalo(elsendo.id, elsendo.kanaloSlug)) },
                            )
                        }
                        entry<Vojo.Alarmoj> {
                            AlarmoEkrano(
                                alarmoDeponejo = alarmoDeponejo,
                                kanaloDeponejo = kanaloDeponejo,
                                onReen = { reen() },
                            )
                        }
                        entry<Vojo.Agordoj> {
                            AgordojEkrano(
                                agordojDeponejo = agordojDeponejo,
                                onReen = { reen() },
                                onDiagnozo = { push(Vojo.Diagnozo) },
                                diagnozoProblemoj = diagnozoRegilo.problemoj,
                            )
                        }
                        entry<Vojo.Diagnozo> {
                            DiagnozoEkrano(
                                diagnozoRegilo = diagnozoRegilo,
                                onReen = { reen() },
                            )
                        }
                        entry<Vojo.KanaloDetalo> { vojo ->
                            val kanalo = kanaloj.find { it.slug == vojo.slug }
                            if (kanalo == null) {
                                NetroveblasEkrano(
                                    mesaĝo = "La kanalo ne plu ekzistas (ĝia slug: ${vojo.slug}).",
                                    onReen = { reen() },
                                )
                                return@entry
                            }
                            KanalEkranoKunSvipo(
                                komencaKanalo = kanalo,
                                kanaloj = kanaloj,
                                elsendoDeponejo = elsendoDeponejo,
                                plejŝatatajDeponejo = plejŝatatajDeponejo,
                                agordojDeponejo = agordojDeponejo,
                                onReen = { reen() },
                                onAgordoj = { push(Vojo.Agordoj) },
                                onRedaktiFonton = { k ->
                                    logi("Nav", "→ redakti propran fonton: ${k.slug}")
                                    push(Vojo.FontaRedakto(k.slug))
                                },
                                onVidataKanalo = { sekvantaRegilo.vidisKanalon(it) },
                                onElsendo = { elsendo -> push(Vojo.ElsendoDetalo(elsendo.id, elsendo.kanaloSlug)) },
                                onLudi = { fonto ->
                                    logi("Nav", "Ludas rekte: ${vojo.slug}")
                                    scope.launch {
                                        when (fonto) {
                                            is Sonfonto.ElsendoFonto -> ludvicoRegilo.ludiElsendon(fonto.elsendo)
                                            is Sonfonto.LokaElsendo -> ludvicoRegilo.ludiElsendon(fonto.elsendo)
                                            is Sonfonto.RektaKanalo -> ludvicoRegilo.ludiRektan(fonto.kanalo)
                                        }
                                    }
                                },
                                ludilo = ludilo,
                                ludvicoVico = ludvicoRegilo.vico,
                                onLudvico = { push(Vojo.Ludvico) },
                            )
                        }
                        entry<Vojo.ElsendoDetalo> { vojo ->
                            val kanalo = kanaloj.find { it.slug == vojo.kanaloSlug }
                            val kanalajElsendoj by elsendoDeponejo.observiElsendojn(vojo.kanaloSlug).collectAsState()
                            val elŝutoj by elŝutDeponejo.observiElŝutojn().collectAsState()
                            val elsendo = trovuElsendonPorDetalo(kanalajElsendoj, elŝutoj, vojo.id)
                            var serĉoDaŭras by remember(vojo.vizito) { mutableStateOf(true) }
                            LaunchedEffect(vojo.vizito) {
                                try {
                                    if (kanalo != null && kanalajElsendoj.none { it.id == vojo.id }) {
                                        elsendoDeponejo.trovuElsendon(kanalo, vojo.id)
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    logw("Nav", "Serĉo de elsendo fiaskis: ${vojo.id}", e)
                                } finally {
                                    serĉoDaŭras = false
                                }
                            }
                            if (elsendo == null) {
                                when {
                                    kanalo == null -> NetroveblasEkrano(
                                        mesaĝo = "La kanalo de tiu ĉi elsendo ne plu ekzistas (ĝia slug: ${vojo.kanaloSlug}).",
                                        onReen = { reen() },
                                    )
                                    // Ŝarg-indikilo NUR dum la serĉo daŭras; poste klarigo —
                                    // neniu eterna ŝargado eĉ se la fluo intertempe perdis la elsendon
                                    serĉoDaŭras -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator()
                                    }
                                    else -> NetroveblasEkrano(
                                        mesaĝo = "La elsendo ne troviĝas en la kanalo — eble ĝi estis forigita aŭ vi estas eksterrete.",
                                        onReen = { reen() },
                                    )
                                }
                                return@entry
                            }
                            // La vidata elsendon raportas ElsendoEkranoKunSvipo mem
                            // (eniro kaj svipoj) al la sekvanta regilo
                            ElsendoEkranoKunSvipo(
                                komencaId = vojo.id,
                                // Paĝilo: la tuta kanala fluo; sed se la fluo ne plu
                                // havas la elsendon, nur la (elŝutita) kopio ĝis la fluo ree ŝargiĝos
                                elsendoj = if (kanalajElsendoj.any { it.id == vojo.id }) kanalajElsendoj else listOf(elsendo),
                                kanalo = kanalo,
                                onKanalo = { k -> push(Vojo.KanaloDetalo(k.slug)) },
                                onReen = { reen() },
                                onVidataElsendo = { sekvantaRegilo.vidisElsendon(it) },
                                onLudi = { e ->
                                    logi("Nav", "Ludas elsendon: ${e.id}")
                                    scope.launch { ludvicoRegilo.ludiElsendon(e) }
                                },
                                onElŝuti = { e ->
                                    logi("Nav", "Elŝutas elsendon: ${e.id}")
                                    scope.launch { elŝutDeponejo.elŝuti(e) }
                                },
                                onHaltigiElŝuton = { e ->
                                    logi("Nav", "Haltigas elŝuton: ${e.id}")
                                    scope.launch { elŝutDeponejo.haltigi(e.id) }
                                },
                                onForigiElŝuton = { e ->
                                    logi("Nav", "Forigas elŝuton: ${e.id}")
                                    scope.launch { elŝutDeponejo.forigi(e.id) }
                                },
                                onAldoniAlVico = { e ->
                                    logi("Nav", "Aldonas al ludvico: ${e.id}")
                                    scope.launch { ludvicoRegilo.aldoniAlVico(e) }
                                },
                                onMontriLudvicon = {
                                    logi("Nav", "Montri ludvicon")
                                    push(Vojo.Ludvico)
                                },
                                elŝutDeponejo = elŝutDeponejo,
                                ludatojDeponejo = ludatojDeponejo,
                                ludilo = ludilo,
                                ludvicoVico = ludvicoRegilo.vico,
                                onLudvico = { push(Vojo.Ludvico) },
                                agordojDeponejo = agordojDeponejo,
                                // (PR #92) paŭzigi/daŭrigi tra LudvicoRegilo — rekta ludilo-voko
                                // ne nuligas planitan reprovon
                                onPaŭzigi = { scope.launch { ludvicoRegilo.paŭziguLudadon() } },
                                onDaŭrigi = { scope.launch { ludvicoRegilo.daŭriguLudadon() } },
                            )
                        }
                        entry<Vojo.FontaRedakto> { vojo ->
                            // Sur la retumilo la ebleco tute ne aperas (nek butono, nek
                            // menuero); se la vojo tamen atingiĝas (ekz. per reŝarĝita
                            // nav-stato), montru klarigon anstataŭ rompitan ekranon.
                            if (platformo == Platformo.RETUMILO) {
                                NetroveblasEkrano(
                                    mesaĝo = "Aldoni propran fonton ne eblas en la retversio — la fluoj de eksteraj serviloj estas tie blokataj (CORS).",
                                    onReen = { reen() },
                                )
                                return@entry
                            }
                            val fonto = vojo.slug?.let { s -> kanaloj.find { it.slug == s } }
                            if (vojo.slug != null && fonto == null) {
                                NetroveblasEkrano(
                                    mesaĝo = "La propra fonto ne plu ekzistas (ĝia slug: ${vojo.slug}).",
                                    onReen = { reen() },
                                )
                                return@entry
                            }
                            FontaRedaktiloEkrano(
                                komencaFonto = fonto,
                                proprajFontojDeponejo = proprajFontojDeponejo,
                                elŝutuFluon = AppStato.httpKliento?.let { kreuFluanElŝutilon(it) },
                                onKonservita = { kanalo ->
                                    // Nova fonto → malfermu la kanalon; redakto → reen
                                    if (vojo.slug == null) {
                                        logi("Nav", "Fonto konservita: ${kanalo.slug} — malfermas la kanalon")
                                        push(Vojo.KanaloDetalo(kanalo.slug))
                                    } else {
                                        logi("Nav", "Fonto ĝisdatigita: ${kanalo.slug} — reen")
                                        reen()
                                    }
                                },
                                onReen = { reen() },
                                onForigita = {
                                    // Forigu la nun malvalidan detalan vojon de la
                                    // forigita kanalo el la TUTA stako, poste reen —
                                    // aliokaze la suba ekrano montrus „ne plu ekzistas“
                                    // kvankam la forigo sukcesis (CodeRabbit, PR #239)
                                    backStack.removeAll { it is Vojo.KanaloDetalo && it.slug == vojo.slug }
                                    reen()
                                },
                            )
                        }
                    },
                )

                // Malhela fono (scrim): klakoj ekstere kolapsas la elfalditan ludilbreton
                if (elfaldita) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable {
                                logi("Klako", "malhela fono → enfoldigi la ludilon")
                                elfaldita = false
                            }
                    )
                }

                // Kaptu reen-butonon por enfoldigi la ludilbreton — devas esti post
                // NavDisplay por havi prioritaton (laste komponita traktilo venkas)
                val kolapsoStato = rememberNavigationEventState(NavigationEventInfo.None)
                NavigationBackHandler(
                    state = kolapsoStato,
                    isBackEnabled = elfaldita,
                    onBackCompleted = {
                        logi("Nav", "← reen: enfoldigas ludilbreton (NavigationBackHandler)")
                        elfaldita = false
                    },
                )

                // Snackbar pri transsaltita enkonduko — ĉe la malsupro de la
                // enhav-areo, do super la mini-ludilbreto
                SnackbarHost(
                    transsaltaSnackbarStato,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            if (montruMiniLudilbreton) {
                val reprovo by ludvicoRegilo.reprovo.collectAsState()

                // Sekvanta enhavo (gluiĝema) — kiam nenio ludas, la breto
                // montras la laste montritan enhavon el la regilo: kanalo venas unue,
                // poste elsendo (gluiĝema aŭ la restarta semo).
                val k = sekvantaRegilo.sekvantaKanalo
                val e = sekvantaRegilo.elsendo()
                val sekvantaTitolo = k?.nomo ?: e?.titolo
                val sekvantaSubtitolo = if (k != null) "Kanalo" else e?.kanaloNomo
                val sekvantaBildoUrl = k?.emblemoUrl ?: e?.bildoUrl
                val onLudiSekvantan: () -> Unit =
                    if (k != null) {
                        {
                            // Kiel la ludo-butono en la Kanalaro-listo: rekta kanalo
                            // → la rekta fluo; podkasta kanalo → la plej nova elsendo
                            if (k.estasRekta) {
                                logi("Nav", "Sekvanta: ludas rekte ${k.slug}")
                                scope.launch { ludvicoRegilo.ludiRektan(k) }
                            } else {
                                scope.launch {
                                    // Tolerema ŝargilo — liveras kaŝaĵon ĉe ret-eraro
                                    val lasta = elsendoDeponejo.ŝargiElsendojnPorKanal(k).maxByOrNull { it.dato }
                                    if (lasta != null) {
                                        logi("Nav", "Sekvanta: ludas lastan elsendon de ${k.slug} (${lasta.id})")
                                        ludvicoRegilo.ludiElsendon(lasta)
                                    } else {
                                        logi("Nav", "Sekvanta: ${k.slug} havas nek rektan fluon nek elsendojn — nenio ludebla")
                                    }
                                }
                            }
                        }
                    } else if (e != null) {
                        {
                            logi("Nav", "Sekvanta: ludas elsendon ${e.id}")
                            scope.launch { ludvicoRegilo.ludiElsendon(e) }
                        }
                    } else {
                        {}
                    }
                // Klako sur la sekvanta breto navigas al la enhavo; null = jam sur
                // ĝia ekrano — tiam la klako ludas la enhavon (vidu onClick malsupre)
                val sekvantaVojo: Vojo? = when {
                    k != null ->
                        if (nunaVojo is Vojo.KanaloDetalo && nunaVojo.slug == k.slug) null
                        else Vojo.KanaloDetalo(k.slug)
                    e != null ->
                        if (nunaVojo is Vojo.ElsendoDetalo && nunaVojo.id == e.id) null
                        else Vojo.ElsendoDetalo(e.id, e.kanaloSlug)
                    else -> null
                }

                MiniLudilbreto(
                    ludilo = ludilo,
                    reprovo = reprovo,
                    elfaldita = elfaldita,
                    onElfalditaŜanĝo = { elfaldita = it },
                    sekvantaTitolo = sekvantaTitolo,
                    sekvantaSubtitolo = sekvantaSubtitolo,
                    sekvantaBildoUrl = sekvantaBildoUrl,
                    onLudiSekvantan = onLudiSekvantan,
                    onHaltigi = { ludvicoRegilo.haltuLudadon() },
                    onPaŭzigi = { ludvicoRegilo.paŭziguLudadon() },
                    onDaŭrigi = { ludvicoRegilo.daŭriguLudadon() },
                    onClick = {
                        val fonto = ludantoStato.nunaFonto
                        when (fonto) {
                            is Sonfonto.ElsendoFonto -> push(Vojo.ElsendoDetalo(fonto.elsendo.id, fonto.elsendo.kanaloSlug))
                            is Sonfonto.LokaElsendo -> push(Vojo.ElsendoDetalo(fonto.elsendo.id, fonto.elsendo.kanaloSlug))
                            is Sonfonto.RektaKanalo -> push(Vojo.KanaloDetalo(fonto.kanalo.slug))
                            // Nenio ludas: navigu al la sekvanta enhavo; se oni jam
                            // estas sur ĝia ekrano (ekz. klako sur la breto sur la
                            // kanala ekrano), ludu ĝin kiel la lud-butono de la ekrano
                            null -> sekvantaVojo?.let { push(it) } ?: onLudiSekvantan()
                        }
                    },
                )
            }
        }

        // Apaj novaĵoj — novaĵo-mesaĝo el la kanalkonfiguro; dialogo aperas
        // aŭtomate unufoje por ĉiu nova mesaĝo ("Bone" persistas la haketaĵon
        // en la agordoj) kaj krome iam ajn per la turkest-ero „Apaj novaĵoj".
        // En evolua medio la aŭtomata dialogo ne montriĝas — ĉe freŝa instalaĵo
        // la haketaĵo forestas kaj la dialogo aperus ĉiufoje, ĝene dum programado.
        val apajNovaĵoj by apajNovaĵojDeponejo.observuMontratan().collectAsState()
        val novaVersio by AppStato.novaVersio.collectAsState()
        val montrataMesaĝo = apajNovaĵoj?.takeIf { !AppStato.estasEvoluaMedio }
            ?: if (novaĵojMontratajPerMenua) apajNovaĵojDeponejo.mesaĝo else null
        montrataMesaĝo?.let { mesaĝo ->
            LaunchedEffect(mesaĝo) {
                logi("ApajNovaĵoj", "Montras la apajn novaĵojn (haketaĵo=${mesaĝo.hashCode()})")
            }
            AlertDialog(
                // Kiel en la malnova apo: nur la "Bone"-butono fermas la dialogon
                onDismissRequest = { },
                title = { Text("Novaĵoj") },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        // uzuWebView=false → AnnotatedString-vidigo (la elekto de la uzanto)
                        HtmlVido(html = mesaĝo, uzuWebView = false, modifier = Modifier.fillMaxWidth())

                        // Faldebla sekcio kun la pasintaj novaĵoj, plej sube
                        val pasintaj = apajNovaĵojDeponejo.pasintaj
                        if (pasintaj.isNotEmpty()) {
                            var pasintajFalditaj by remember { mutableStateOf(true) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { pasintajFalditaj = !pasintajFalditaj }
                                    .padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Pasintaj novaĵoj",
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(end = 4.dp),
                                )
                                Icon(
                                    if (pasintajFalditaj) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                                    contentDescription = if (pasintajFalditaj) "Malfaldi pasintajn novaĵojn" else "Faldi pasintajn novaĵojn",
                                )
                            }
                            if (!pasintajFalditaj) {
                                pasintaj.forEachIndexed { indekso, pasinta ->
                                    if (indekso > 0) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            thickness = 1.5.dp,
                                            color = MaterialTheme.colorScheme.outline,
                                        )
                                    }
                                    HtmlVido(html = pasinta, uzuWebView = false, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
                                }
                            }
                        }

                        // Ĝisdatigo-indikilo: la konfiguro portas version pli novan ol
                        // la instalita apo (C61a; `novaVersio` estas ne-null nur sur
                        // Android) — plej sube butono, kiu malfermas Google Play.
                        novaVersio?.let { versio ->
                            Button(
                                onClick = {
                                    logi("Novaĵoj", "Malfermas Google Play por ĝisdatigi al $versio")
                                    malfermuLigon(PLAY_STORE_LIGILO)
                                },
                                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                            ) { Text("Ĝisdatigu al versio $versio") }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        logi("ApajNovaĵoj", "Uzanto konfirmis la apajn novaĵojn")
                        apajNovaĵojDeponejo.konfirmu()
                        novaĵojMontratajPerMenua = false
                    }) { Text("Bone") }
                },
            )
        }

        // Klara dialogo pri la enkonduk-transsalto — malfermiĝas per la snackbar-ago
        // „Agordoj“. Ene, „Agordoj“ navigas al la agordoj; „Bone“
        // kaŝas la snackbar-on estonte (restarigebla en la agordoj).
        transsaltaDialogo?.let { sciigo ->
            AlertDialog(
                onDismissRequest = { transsaltaDialogo = null },
                title = { Text("Transsaltis la enkondukon") },
                text = {
                    Text(
                        "Se vi jam aŭskultis la enkondukon (la unuaj ${sciigo.sekundoj} sekundoj " +
                            "de ${sciigo.kanaloNomo}), la ludilo transsaltas ĝin dum la venonta semajno. " +
                            "Tio eblas ŝanĝi en la agordoj."
                    )
                },
                dismissButton = {
                    TextButton(onClick = {
                        logi("Klako", "Transsalta dialogo → Agordoj")
                        transsaltaDialogo = null
                        push(Vojo.Agordoj)
                    }) { Text("Agordoj") }
                },
                confirmButton = {
                    TextButton(onClick = {
                        logi("Klako", "Transsalta dialogo → Bone (kaŝas la snackbar-on estonte)")
                        agordojDeponejo.fiksiMontruTranssaltanSciigon(false)
                        transsaltaDialogo = null
                    }) { Text("Bone") }
                },
            )
        }

        // Konsento pri erar-raportado (C50/F-Droid). Nur en konstruoj SEN nia
        // subskribo (tiel F-Droid konstruas) la defaŭlto estas malŝaltita kaj
        // la uzanto ricevas unufojan demandon ĉe la unua starto; "Jes" ŝaltas,
        // "Ne" nur memoras la respondon. Nur instalaĵoj el KONATAJ ne-F-Droid-
        // kanaloj (Google Play, la sistema surŝutilo) raportas defaŭlte kaj
        // neniam vidas la demandon; F-Droid kaj ĉiu nekonata instala fonto
        // demandas. En evolua medio ĝi ne montriĝas (sama logiko kiel la
        // Apaj novaĵoj).
        val erarRaportado by agordojDeponejo.erarRaportado.collectAsState()
        val erarRaportadoDemandita by agordojDeponejo.erarRaportadoDemandita.collectAsState()
        if (!AppStato.estasEvoluaMedio && !erarRaportado && !erarRaportadoDemandita) {
            AlertDialog(
                // Kiel ĉe Apaj novaĵoj: nur la butonoj fermas la dialogon
                onDismissRequest = { },
                title = { Text("Helpu plibonigi la apon") },
                text = {
                    Text(
                        "Ĉu la apo rajtas aŭtomate sendi sennomajn erar-raportojn kaj " +
                            "protokolojn al la erar-monitorado (Sentry) de la evoluigisto? " +
                            "Tio helpas trovi kaj ripari problemojn. Neniuj personaj datumoj " +
                            "estas kolektataj. Vi povas ŝanĝi tion poste en Agordoj → Privateco."
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        logi("Konsento", "Uzanto konsentis al erar-raportado")
                        agordojDeponejo.fiksiErarRaportadon(true)
                    }) { Text("Jes, permesu") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        logi("Konsento", "Uzanto rifuzis erar-raportadon")
                        agordojDeponejo.konfirmuErarRaportadoDemandon()
                    }) { Text("Ne, dankon") }
                },
            )
        }
    }
}

/**
 * Fina stato de detala eniro kiam la enhavo NE povas aperi: kanalo aŭ elsendo
 * ne plu ekzistas (forigita el la konfiguro / la fluo) resp. la elsendo ne
 * troviĝas eĉ post forta refreŝigo (forigita / eksterrete). Anstataŭ eterna
 * ŝarg-indikilo la uzanto ricevas klarigon kaj elirejon.
 */
@Composable
fun NetroveblasEkrano(
    mesaĝo: String,
    onReen: () -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // ne troveblas: malklara fino de la ŝargado — klarigo + elirejo
            Text(mesaĝo, Modifier.padding(32.dp), textAlign = TextAlign.Center)
            OutlinedButton(onClick = onReen) { Text("Reen") }
        }
    }
}
