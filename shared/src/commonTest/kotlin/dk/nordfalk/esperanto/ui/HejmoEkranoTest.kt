package dk.nordfalk.esperanto.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import dk.nordfalk.esperanto.data.repository.LudatojDeponejoMaketo
import dk.nordfalk.compose.material3.DrawerState
import dk.nordfalk.esperanto.domain.model.DiagnozoRezulto
import dk.nordfalk.esperanto.domain.model.DiagnozoTipo
import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.domain.model.ElŝutStato
import dk.nordfalk.esperanto.domain.model.ElŝutitaElsendo
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.domain.model.Severeco
import dk.nordfalk.esperanto.domain.repository.ElsendoDeponejo
import dk.nordfalk.esperanto.domain.repository.ElŝutDeponejo
import dk.nordfalk.esperanto.domain.repository.KanaloDeponejo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * UI-testoj por HejmoEkrano — testas plurajn tavolojn (UI + deponejo).
 *
 * Uzas falsan ElsendoDeponejo kiu liveras realajn testelsendojn
 * por "Kio novas" kaj "Kio popularas".
 *
 * Datoj estas fiksaj (2026-11-20) — la horloĝo estas injektita en la
 * ViewModel kaj la ekrano (C26), do la testoj estas plene determinismaj
 * kaj ne malnoviĝas.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalTime::class)
class HejmoEkranoTest {

    private val hodiaŭ = LocalDate(2026, 11, 20)

    private fun datoAntaŭ(tagoloj: Int): String =
        (hodiaŭ.minus(DatePeriod(days = tagoloj))).toString()

    private val testKanaloj = listOf(
        Kanalo(slug = "muzaiko", nomo = "Muzaiko", rektaElsendaSonoUrl = "https://x.com/m.m3u8"),
        Kanalo(slug = "kernpunkto", nomo = "Kernpunkto", podkastaRssUrl = "https://x.com/k.rss"),
        Kanalo(slug = "varsoviavento", nomo = "Varsovia Vento", podkastaRssUrl = "https://x.com/v.rss"),
    )

    private val testElsendoj = listOf(
        Elsendo(id = "kp:1", kanaloSlug = "kernpunkto", titolo = "Kernpunkto epizodo 1", fluo = "", dato = datoAntaŭ(5)),
        Elsendo(id = "kp:2", kanaloSlug = "kernpunkto", titolo = "Kernpunkto epizodo 2", fluo = "", dato = datoAntaŭ(12)),
        Elsendo(id = "vv:1", kanaloSlug = "varsoviavento", titolo = "Varsovia Vento epizodo 1", fluo = "", dato = datoAntaŭ(3)),
        Elsendo(id = "vv:2", kanaloSlug = "varsoviavento", titolo = "Varsovia Vento epizodo 2", fluo = "", dato = datoAntaŭ(17)),
        // Malnovaj elsendoj (>6 monatoj) — ne aperas en "Kio novas", nur en "Kio popularas"
        Elsendo(id = "kp:malnova", kanaloSlug = "kernpunkto", titolo = "Kernpunkto malnova", fluo = "", dato = datoAntaŭ(200)),
        Elsendo(id = "vv:malnova", kanaloSlug = "varsoviavento", titolo = "Varsovia Vento malnova", fluo = "", dato = datoAntaŭ(220)),
    )

    private fun falsaKanaloDeponejo(kanaloj: List<Kanalo> = testKanaloj) = object : KanaloDeponejo {
        private val f = MutableStateFlow(kanaloj)
        override fun observiKanalojn() = f.asStateFlow()
        override suspend fun getKanalojn(fortoRefresigi: Boolean) = f.value
        override suspend fun getKanalo(slug: String) = f.value.find { it.slug == slug }
    }

    /** Registras la `fortoRefresigi`-parametron de ĉiu voko al ŝargiElsendojnPorKanal. */
    private val refreŝigoVokoj = mutableListOf<Boolean>()

    private fun falsaElsendoDeponejo(elsendoj: List<Elsendo> = testElsendoj) = object : ElsendoDeponejo {
        override fun observiElsendojn(kanaloSlug: String): Flow<List<Elsendo>> =
            MutableStateFlow(elsendoj.filter { it.kanaloSlug == kanaloSlug }).asStateFlow()

        override suspend fun getElsendojn(kanaloSlug: String, fortoRefresigi: Boolean): List<Elsendo> =
            elsendoj.filter { it.kanaloSlug == kanaloSlug }

        override suspend fun getElsendo(id: String): Elsendo? = elsendoj.find { it.id == id }

        override suspend fun serĉiElsendojn(teksto: String, limo: Int): List<Elsendo> =
            elsendoj.filter { it.titolo.contains(teksto, ignoreCase = true) }.take(limo)

        override suspend fun ŝargiElsendojnPorKanal(kanalo: Kanalo, fortoRefresigi: Boolean): List<Elsendo> {
            refreŝigoVokoj += fortoRefresigi
            return elsendoj.filter { it.kanaloSlug == kanalo.slug }
        }
    }

    @Test
    fun malsuprenTiroRefreŝigasKunForto() = runComposeUiTest {
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        // Unua ŝargo: 2 podkastaj kanaloj, sen forto
        assertEquals(listOf(false, false), refreŝigoVokoj)

        // Tiru de la supro de la listo ĝis la fundo (la sojlo estas ~80dp post rezisto)
        onRoot().performTouchInput { swipeDown(startY = top + height * 0.2f, endY = bottom) }
        waitForIdle()
        waitUntil(timeoutMillis = 5_000) { refreŝigoVokoj.size >= 3 }
        assertTrue(refreŝigoVokoj.drop(2).isNotEmpty(), "Malsupren-tiro ne ekigis refreŝigon: $refreŝigoVokoj")
        assertTrue(refreŝigoVokoj.drop(2).all { it }, "Refreŝigo devas uzi fortoRefresigi=true: $refreŝigoVokoj")
    }

    @Test
    fun refreŝigoButonoEnSupraBretoRefreŝigasKunForto() = runComposeUiTest {
        val vm = HejmoViewModel(falsaKanaloDeponejo(), falsaElsendoDeponejo(), hodiaŭ = { hodiaŭ })
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
                viewModel = vm,
            )
        }
        vm.ŝargi()
        waitForIdle()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        // Komenca ŝargo finita: 2 podkastaj kanaloj, sen forto
        waitUntil(timeoutMillis = 5_000) { !vm.ŝargas.value && refreŝigoVokoj.size == 2 }

        // La refreŝigo-butono en la supra breto (apud la serĉo) refreŝigas kun forto
        onNodeWithContentDescription("Refreŝigi").performClick()
        waitForIdle()
        waitUntil(timeoutMillis = 5_000) { refreŝigoVokoj.size >= 4 }
        assertTrue(refreŝigoVokoj.drop(2).all { it }, "La refreŝigo-butono devas refreŝigi kun fortoRefresigi=true: $refreŝigoVokoj")
    }

    @Test
    fun montrasSekciojn() = runComposeUiTest {
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Kio novas").assertIsDisplayed()
        onNodeWithText("Aliaj elsendoj").assertIsDisplayed()
        onNodeWithText("Kanaloj").assertIsDisplayed()
    }

    @Test
    fun montrasKanalNomojnEnElsendoj() = runComposeUiTest {
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        // "Kernpunkto": kp:1 (Kio novas + Ĉiuj kanaloj), kp:2 (Kio novas), kp:malnova (Kio popularas) = 4x
        // "Varsovia Vento": same 4x
        onAllNodesWithText("Kernpunkto").assertCountEquals(4)
        onAllNodesWithText("Varsovia Vento").assertCountEquals(4)
    }

    @Test
    fun montrasElsendojnEnKioNovas() = runComposeUiTest {
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        // Novaj elsendoj (kp:1, kp:2, vv:1, vv:2) aperas en "Kio novas".
        // La plej novaj (kp:1, vv:1) ankaŭ en "Ĉiuj kanaloj".
        // Malnovaj (kp:malnova, vv:malnova) nur en "Kio popularas".
        // Novaj ne aperas en "Kio popularas" (ekspluditaj).
        onAllNodesWithText("Kernpunkto epizodo 1").assertCountEquals(2) // Kio novas + Ĉiuj kanaloj
        onAllNodesWithText("Kernpunkto epizodo 2").assertCountEquals(1) // Kio novas
        onAllNodesWithText("Varsovia Vento epizodo 1").assertCountEquals(2) // Kio novas + Ĉiuj kanaloj
        onAllNodesWithText("Varsovia Vento epizodo 2").assertCountEquals(1) // Kio novas
        onAllNodesWithText("Kernpunkto malnova").assertCountEquals(1) // Kio popularas
        onAllNodesWithText("Varsovia Vento malnova").assertCountEquals(1) // Kio popularas
    }

    @Test
    fun montrasAĝajnEmblemetojn() = runComposeUiTest {
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        // Flavaj emblemetoj montras la aĝon de la elsendo — en "Kio novas", "Ĉiuj kanaloj" kaj "Kio popularas"
        // kp:1 (5 tagoj, plej nova): Kio novas + Ĉiuj kanaloj = 2
        // vv:1 (3 tagoj, plej nova): 2
        // kp:2 (12 tagoj): Kio novas = 1
        // vv:2 (17 tagoj → "2 semajnoj"): Kio novas = 1
        // kp:malnova (200 tagoj → "6 monatoj") kaj vv:malnova (220 tagoj → "7 monatoj"): Kio popularas = 1 po
        onAllNodesWithText("5 tagoj").assertCountEquals(2)
        onAllNodesWithText("3 tagoj").assertCountEquals(2)
        onAllNodesWithText("12 tagoj").assertCountEquals(1)
        onAllNodesWithText("2 semajnoj").assertCountEquals(1)
        onAllNodesWithText("6 monatoj").assertCountEquals(1)
        onAllNodesWithText("7 monatoj").assertCountEquals(1)
    }

    @Test
    fun lastaMontrataElsendKartoEnKioNovasMontrasButonoAlKanalaListo() = runComposeUiTest {
        var kanaloKlakoSlug: String? = null
        var elsendoKlakoj = 0
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
                onKanalo = { kanaloKlakoSlug = it.slug },
                onElsendo = { elsendoKlakoj++ },
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        // Po kanalo NUR la LASTA (plej malnova) montrata elsendo havas la «>»-butonon:
        // kp:2 (12 tagoj) jes, kp:1 (5 tagoj) ne; vv:2 (17 tagoj) jes, vv:1 (3 tagoj) ne.
        // La "Kanaloj"- kaj "Kio popularas"-kartoj neniam havas ĝin.
        onAllNodesWithContentDescription("Ĉiuj elsendoj de Kernpunkto").assertCountEquals(1)
        onAllNodesWithContentDescription("Ĉiuj elsendoj de Varsovia Vento").assertCountEquals(1)
        onNodeWithContentDescription("Ĉiuj elsendoj de Kernpunkto").assertIsDisplayed()

        // La butono devas flosi sur la karto de la PLEJ MALNOVA montrata elsendo
        // (kp:2) — nek sur la pli nova kp:1 nek sur alia kanalo — kaj vertikale
        // kovri la titolon (esti sube, ne super la bildo).
        val sagoKp = onNodeWithContentDescription("Ĉiuj elsendoj de Kernpunkto").fetchSemanticsNode()
        val kp1EnKioNovas = onAllNodesWithText("Kernpunkto epizodo 1").fetchSemanticsNodes().maxBy { it.positionInRoot.y }
        val kp2Titolo = onNodeWithText("Kernpunkto epizodo 2").fetchSemanticsNode() // aperas nur en "Kio novas"
        assertTrue(
            sagoKp.positionInRoot.x > kp1EnKioNovas.positionInRoot.x + kp1EnKioNovas.size.width,
            "la sago ne devas esti sur la karto de la pli nova kp:1",
        )
        assertTrue(
            sagoKp.positionInRoot.x < kp2Titolo.positionInRoot.x + 150,
            "la sago devas esti sur la karto de kp:2 (la plej malnova montrata)",
        )
        val sagoSupro = sagoKp.positionInRoot.y
        val sagoFundo = sagoSupro + sagoKp.size.height
        val titoloSupro = kp2Titolo.positionInRoot.y
        val titoloFundo = titoloSupro + kp2Titolo.size.height
        assertTrue(
            sagoFundo > titoloSupro && sagoSupro < titoloFundo,
            "la sago devas flosi super la titolo (vertikale kovri ĝin), ne super la bildo",
        )

        // Klako sur la butono navigas al la elsendlisto de la kanalo — kaj NE
        // malfermas la elsend-detalon (la butono konsumas la klakon)
        onNodeWithContentDescription("Ĉiuj elsendoj de Kernpunkto").performClick()
        assertEquals("kernpunkto", kanaloKlakoSlug, "La «>»-butono devas navigi al la kanalo")
        assertEquals(0, elsendoKlakoj, "La «>»-butono ne devas malfermi la elsend-detalon")
        // Ankaŭ la alia kanalo funkcias
        onNodeWithContentDescription("Ĉiuj elsendoj de Varsovia Vento").performClick()
        assertEquals("varsoviavento", kanaloKlakoSlug)
        assertEquals(0, elsendoKlakoj)
    }

    @Test
    fun montrasArkivajnKanalojnPostAktivajKunDividilo() = runComposeUiTest {
        val kanaloj = listOf(
            Kanalo(slug = "nova", nomo = "Nova Kanalo", podkastaRssUrl = "https://x.com/n.rss"),
            Kanalo(slug = "meznova", nomo = "Meznova Kanalo", podkastaRssUrl = "https://x.com/m.rss"),
            Kanalo(slug = "antikva", nomo = "Antikva Kanalo", podkastaRssUrl = "https://x.com/a.rss"),
        )
        val elsendoj = listOf(
            Elsendo(id = "nova:1", kanaloSlug = "nova", titolo = "Nova epizodo", fluo = "", dato = datoAntaŭ(5)),
            // Antaŭ 200 tagoj: pli aĝa ol 6 monatoj (ne en "Kio novas"), sed ene de unu jaro (aktiva)
            Elsendo(id = "meznova:1", kanaloSlug = "meznova", titolo = "Meznova epizodo", fluo = "", dato = datoAntaŭ(200)),
            // Pli aĝa ol unu jaro: arkiva
            Elsendo(id = "antikva:1", kanaloSlug = "antikva", titolo = "Antikva epizodo", fluo = "", dato = datoAntaŭ(400)),
        )
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(kanaloj),
                elsendoDeponejo = falsaElsendoDeponejo(elsendoj),
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        // Ĉiuj tri kanaloj aperas en la "Kanaloj"-vico: "Nova Kanalo" ankaŭ en "Kio novas",
        // "Meznova Kanalo" kaj "Antikva Kanalo" nur en la kanala vico
        onAllNodesWithText("Nova Kanalo").assertCountEquals(2)
        onAllNodesWithText("Meznova Kanalo").assertCountEquals(1)
        onAllNodesWithText("Antikva Kanalo").assertCountEquals(1)
        // Dividilo kun "Arkivo" inter la aktivaj kaj arkivaj kanaloj
        onNodeWithText("Arkivo").assertIsDisplayed()
        // La flavaj markiloj montras la aĝon de la plej nova elsendo de ĉiu kanalo
        onAllNodesWithText("5 tagoj").assertCountEquals(2) // "Kio novas" + "Kanaloj"
        onAllNodesWithText("6 monatoj").assertCountEquals(1) // meznova (200 tagoj)
        onAllNodesWithText("1 jaro").assertCountEquals(1) // antikva (400 tagoj)
        // La aktivaj kanaloj staras maldekstre de la dividilo, la arkiva dekstre
        fun xDe(teksto: String) = onAllNodesWithText(teksto).fetchSemanticsNodes().first().positionInRoot.x
        assertTrue(xDe("Nova Kanalo") < xDe("Meznova Kanalo"), "aktivaj kanaloj aperas en vico")
        assertTrue(xDe("Meznova Kanalo") < xDe("Arkivo"), "aktiva kanalo devas esti maldekstre de la dividilo")
        assertTrue(xDe("Arkivo") < xDe("Antikva Kanalo"), "arkiva kanalo devas esti dekstre de la dividilo")
    }

    @Test
    fun kanalaMarkiloMontrasAĝonAnkaŭSeLudita() = runComposeUiTest {
        val kanaloj = listOf(
            Kanalo(slug = "nova", nomo = "Nova Kanalo", podkastaRssUrl = "https://x.com/n.rss"),
        )
        val elsendoj = listOf(
            Elsendo(id = "nova:1", kanaloSlug = "nova", titolo = "Nova epizodo", fluo = "", dato = datoAntaŭ(5)),
        )
        // La uzanto aŭskultis 42% de la plej nova elsendo
        val ludatoj = LudatojDeponejoMaketo()
        runBlocking { ludatoj.registriPozicion("nova:1", "nova", pozicioMs = 252_000, daŭroMs = 600_000) }
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(kanaloj),
                elsendoDeponejo = falsaElsendoDeponejo(elsendoj),
                ludatojDeponejo = ludatoj,
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo).
        // ATENTU: ĉiuj elsendoj estas luditaj → "Kio novas" restas malplena; atendu la
        // "Lastatempe ludata"-karton mem.
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("aŭdis 42%").fetchSemanticsNodes().isNotEmpty() }
        // La flava markilo sur la kanalo montras la aĝon de la plej nova elsendo ("5 tagoj"),
        // neniam la ludprogreson — "aŭdis 42%" aperas nur sur la elsendo-kartoj
        onAllNodesWithText("5 tagoj").assertCountEquals(1)
        onAllNodesWithText("aŭdis 42%").assertCountEquals(1) // nur "Lastatempe ludata" (luditaj malaperas de "Kio novas")
    }

    @Test
    fun luditajElsendojMalaperasDeKioNovasKajAperasEnLastatempeLudata() = runComposeUiTest {
        val kanaloj = listOf(
            Kanalo(slug = "kernpunkto", nomo = "Kernpunkto", podkastaRssUrl = "https://x.com/k.rss"),
            Kanalo(slug = "varsoviavento", nomo = "Varsovia Vento", podkastaRssUrl = "https://x.com/v.rss"),
        )
        val elsendoj = listOf(
            Elsendo(id = "kp:1", kanaloSlug = "kernpunkto", titolo = "Kernpunkto epizodo 1", fluo = "", dato = datoAntaŭ(5)),
            Elsendo(id = "kp:2", kanaloSlug = "kernpunkto", titolo = "Kernpunkto epizodo 2", fluo = "", dato = datoAntaŭ(12)),
            Elsendo(id = "vv:1", kanaloSlug = "varsoviavento", titolo = "Varsovia Vento epizodo 1", fluo = "", dato = datoAntaŭ(3)),
        )
        // La uzanto aŭskultis kp:1
        val ludatoj = LudatojDeponejoMaketo()
        runBlocking { ludatoj.registriPozicion("kp:1", "kernpunkto", pozicioMs = 252_000, daŭroMs = 600_000) }
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(kanaloj),
                elsendoDeponejo = falsaElsendoDeponejo(elsendoj),
                ludatojDeponejo = ludatoj,
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        // kp:1 malaperas de "Kio novas" — nur aperas en "Lastatempe ludata" + "Kanaloj" (plej nova)
        onAllNodesWithText("Kernpunkto epizodo 1").assertCountEquals(2) // Lastatempe ludata + Kanaloj
        // kp:2 ankoraŭ en "Kio novas"
        onAllNodesWithText("Kernpunkto epizodo 2").assertCountEquals(1) // Kio novas
        // vv:1 ankoraŭ en "Kio novas" + "Kanaloj"
        onAllNodesWithText("Varsovia Vento epizodo 1").assertCountEquals(2) // Kio novas + Kanaloj
        // "Lastatempe ludata" sekcio aperas
        onNodeWithText("Lastatempe ludata").assertIsDisplayed()
    }

    @Test
    fun maksimumeKvarElsendojPoKanaloEnKioNovas() = runComposeUiTest {
        val kanaloj = listOf(
            Kanalo(slug = "kernpunkto", nomo = "Kernpunkto", podkastaRssUrl = "https://x.com/k.rss"),
        )
        // 7 novaj elsendoj de sama kanalo — nur 4 aperu en "Kio novas"
        val elsendoj = (1..7).map { i ->
            Elsendo(id = "kp:$i", kanaloSlug = "kernpunkto", titolo = "Kernpunkto epizodo $i", fluo = "", dato = datoAntaŭ(i))
        }
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(kanaloj),
                elsendoDeponejo = falsaElsendoDeponejo(elsendoj),
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        // Epizodoj 1-4 (plej novaj) aperas en "Kio novas" + epizodo 1 ankaŭ en "Kanaloj"
        onAllNodesWithText("Kernpunkto epizodo 1").assertCountEquals(2) // Kio novas + Kanaloj
        onAllNodesWithText("Kernpunkto epizodo 4").assertCountEquals(1) // Kio novas
        // Epizodoj 5-7 ne aperas en "Kio novas" (maks 4 po kanalo) — nur en "Kio popularas"
        onAllNodesWithText("Kernpunkto epizodo 5").assertCountEquals(1) // nur Kio popularas
        onAllNodesWithText("Kernpunkto epizodo 6").assertCountEquals(1) // nur Kio popularas
        onAllNodesWithText("Kernpunkto epizodo 7").assertCountEquals(1) // nur Kio popularas
    }

    // =========================================================================
    // ViewModel — nuna ludata restas en "Kio novas", aliaj elsendoj stabilas
    // =========================================================================

    @Test
    fun nunaLudataRestasEnKioNovasKajAperasEnLastatempeLudata() = runBlocking {
        val kanaloj = listOf(Kanalo(slug = "kernpunkto", nomo = "Kernpunkto", podkastaRssUrl = "https://x.com/k.rss"))
        val elsendoj = listOf(
            Elsendo(id = "kp:1", kanaloSlug = "kernpunkto", titolo = "Epizodo 1", fluo = "", dato = datoAntaŭ(1)),
            Elsendo(id = "kp:2", kanaloSlug = "kernpunkto", titolo = "Epizodo 2", fluo = "", dato = datoAntaŭ(2)),
        )
        val ludatoj = LudatojDeponejoMaketo()
        val vm = HejmoViewModel(falsaKanaloDeponejo(kanaloj), falsaElsendoDeponejo(elsendoj), ludatoj, hodiaŭ = { hodiaŭ })
        vm.plenigu(kanaloj, elsendoj)

        // Ludado vere ekis por kp:1
        ludatoj.markiLudita("kp:1", "kernpunkto")

        // Dum kp:1 ludas ĝi restas en "Kio novas" kaj aperas unue en "Lastatempe ludata"
        vm.aktualigiuLudatajn("kp:1")
        assertTrue(vm.novajElsendoj.value.any { it.id == "kp:1" }, "La nune ludata elsendo devas resti en Kio novas")
        assertEquals("kp:1", vm.lastatempeLudataj.value.firstOrNull()?.id, "La nune ludata elsendo devas esti unue en Lastatempe ludata")

        // Kiam alia elsendo ludas, kp:1 jam estas "ludita" kaj forlasas "Kio novas"
        vm.aktualigiuLudatajn("kp:2")
        assertTrue(!vm.novajElsendoj.value.any { it.id == "kp:1" }, "Ne-nuna luditaj elsendoj devas malaperi de Kio novas")
    }

    @Test
    fun aliajElsendojNeRemiksasJeRekomputado() = runBlocking {
        val kanaloj = listOf(Kanalo(slug = "kernpunkto", nomo = "Kernpunkto", podkastaRssUrl = "https://x.com/k.rss"))
        // Sufiĉe multaj elsendoj por ke "Kio popularas" havu kandidatojn
        val elsendoj = (1..12).map { i ->
            Elsendo(id = "kp:$i", kanaloSlug = "kernpunkto", titolo = "Epizodo $i", fluo = "", dato = datoAntaŭ(i))
        }
        val vm = HejmoViewModel(falsaKanaloDeponejo(kanaloj), falsaElsendoDeponejo(elsendoj), null, hodiaŭ = { hodiaŭ })
        vm.plenigu(kanaloj, elsendoj)
        val unua = vm.popularajElsendoj.value
        assertTrue(unua.isNotEmpty(), "Kio popularas devas havi kandidatojn")

        // Rekomputado (ekz. pozicio-savo dum ludado) ne devas re-miksi la ordon
        vm.aktualigiuLudatajn(null)
        assertEquals(unua, vm.popularajElsendoj.value, "Aliaj elsendoj devas havi stabilan ordon inter rekomputadoj")
    }

    /** Averto-rezulto uzata de la diagnozaj testoj. */
    private fun avertaProblemo() = DiagnozoRezulto(
        tipo = DiagnozoTipo.BATERIO_OPTIMIZATION,
        titolo = "Bateri-optimumigo estas ŝaltita",
        priskribo = "La sistemo povas limigi la aplikon en la fono.",
        severeco = Severeco.ERARO,
    )

    @Test
    fun avertokartoGvidasAlAgordojKajKaŝeblasPerX() = runComposeUiTest {
        val problemoj = MutableStateFlow(listOf(avertaProblemo()))
        val kaŝitaj = MutableStateFlow(emptySet<DiagnozoTipo>())
        var agordojKlakoj = 0
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
                onAgordoj = { agordojKlakoj++ },
                onKaŝuHejmajnAvertojn = {
                    // simulas la App.kt-dratadon: kaŝi la nunajn problemo-tipojn
                    kaŝitaj.value = problemoj.value.map { it.tipo }.toSet()
                },
                diagnozoProblemoj = problemoj,
                kaŝitajAvertoj = kaŝitaj,
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        // La karto videblas kaj klako kondukas al la agordoj (ne rekte al Diagnozo)
        onNodeWithText("Problemo detektita").assertIsDisplayed()
        onNodeWithText("Problemo detektita").performClick()
        assertEquals(1, agordojKlakoj, "Klako sur la avertokarto devas malfermi la agordojn")
        // La 'x'-butono kaŝas la avertojn de la ĉefekrano — sen navigi
        onNodeWithContentDescription("Kaŝu avertojn").performClick()
        waitForIdle()
        assertEquals(1, agordojKlakoj, "La 'x'-butono devas nur kaŝi, ne navigi al agordoj")
        onNodeWithText("Problemo detektita").assertDoesNotExist()
        // Kaŝi montras mesaĝon kun rekte al la agordoj
        onNodeWithText("Vi povas poste solvi en la agordoj.").assertIsDisplayed()
        onNodeWithText("Agordoj").performClick()
        waitForIdle()
        assertEquals(2, agordojKlakoj, "La Snackbar-ago devas navigi al la agordoj")
    }

    @Test
    fun avertokartoReaperasKiamNovaProblemoAperas() = runComposeUiTest {
        val problemoj = MutableStateFlow(listOf(avertaProblemo()))
        val kaŝitaj = MutableStateFlow(emptySet<DiagnozoTipo>())
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
                onKaŝuHejmajnAvertojn = {
                    kaŝitaj.value = problemoj.value.map { it.tipo }.toSet()
                },
                diagnozoProblemoj = problemoj,
                kaŝitajAvertoj = kaŝitaj,
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Problemo detektita").assertIsDisplayed()
        // Kaŝu la nunan problemon
        onNodeWithContentDescription("Kaŝu avertojn").performClick()
        waitForIdle()
        onNodeWithText("Problemo detektita").assertDoesNotExist()
        // Nova problemo aperas (alia tipo) — la karto reaperas, kun la nova problema titolo
        val nova = avertaProblemo().copy(tipo = DiagnozoTipo.DNS, titolo = "DNS-solvado malsukcesis")
        problemoj.value = problemoj.value + nova
        waitForIdle()
        onNodeWithText("Problemo detektita").assertIsDisplayed()
        onNodeWithText("DNS-solvado malsukcesis").assertIsDisplayed()
        // Kaŝu denove — nun la nova tipo estas en la kaŝita aro kaj la karto malaperas
        onNodeWithContentDescription("Kaŝu avertojn").performClick()
        waitForIdle()
        onNodeWithText("Problemo detektita").assertDoesNotExist()
    }

    @Test
    fun avertokartoNeAperasSeKaŝita() = runComposeUiTest {
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
                diagnozoProblemoj = MutableStateFlow(listOf(avertaProblemo())),
                kaŝitajAvertoj = MutableStateFlow(setOf(DiagnozoTipo.BATERIO_OPTIMIZATION)),
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Problemo detektita").assertDoesNotExist()
    }

    @Test
    fun versiokartoAperasKajMalfermasLaNovaĵojn() = runComposeUiTest {
        val novaVersio = MutableStateFlow<String?>("9.9.9")
        var novaĵojMalfermitaj = 0
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
                novaVersio = novaVersio,
                onNovaVersio = { novaĵojMalfermitaj++ },
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Nova versio 9.9.9 havebla").assertIsDisplayed()
        onNodeWithText("Nova versio 9.9.9 havebla").performClick()
        assertEquals(1, novaĵojMalfermitaj, "Klako sur la versiokarto devas malfermi la apajn novaĵojn")
        // La karto malaperas kiam la ĝisdatigo ne plu estas havebla (ekz. la
        // defora konfiguro refreŝiĝis aŭ la uzanto ĝisdatigis la apopaakon)
        novaVersio.value = null
        waitForIdle()
        onNodeWithText("Nova versio 9.9.9 havebla").assertDoesNotExist()
    }

    @Test
    fun versiokartoNeAperasSenNovaVersio() = runComposeUiTest {
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Nova versio 3.2.0 havebla").assertDoesNotExist()
        onNodeWithText("Tuŝu por legi la novaĵojn kaj ĝisdatigi").assertDoesNotExist()
    }

    @Test
    fun klakoSurSekcioTitoloKanalojVokasOnKanalaro() = runComposeUiTest {
        var kanalaroVokita = false
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
                onKanalaro = { kanalaroVokita = true },
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Kanaloj").assertIsDisplayed()
        onNodeWithText("Kanaloj").performClick()
        assertTrue(kanalaroVokita, "Klako sur \"Kanaloj\" devas navigi al la kanala vido")
    }

    @Test
    fun klakoSurSekcioTitoloKioNovasVokasOnKioNovas() = runComposeUiTest {
        var kioNovasVokita = false
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
                onKioNovas = { kioNovasVokita = true },
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Kio novas").assertIsDisplayed()
        onNodeWithText("Kio novas").performClick()
        assertTrue(kioNovasVokita, "Klako sur \"Kio novas\" devas navigi al la plena Kio-novas-paĝo")
    }

    @Test
    fun kioNovasTitoloRestasKlakablaKiamLaFiltritaListoEstasMalplena() = runComposeUiTest {
        // ĈIUJ elsendoj pli ol 6 monatojn aĝaj → la filtrita hejma listo estas
        // malplena, sed la ligilo al la plena paĝo devas resti alirebla
        // (CodeRabbit-trovaĵo, PR #265): la plena paĝo ĝuste montras ilin.
        val kanaloj = listOf(Kanalo(slug = "kernpunkto", nomo = "Kernpunkto", podkastaRssUrl = "https://x.com/k.rss"))
        val elsendoj = listOf(
            Elsendo(id = "kp:malnova", kanaloSlug = "kernpunkto", titolo = "Malnova epizodo", fluo = "", dato = datoAntaŭ(200)),
        )
        var kioNovasVokita = false
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(kanaloj),
                elsendoDeponejo = falsaElsendoDeponejo(elsendoj),
                onKioNovas = { kioNovasVokita = true },
            )
        }
        waitForIdle()
        // Atendu la ŝarĝon: la malnova elsendo aperas en "Aliaj elsendoj"
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Malnova epizodo").fetchSemanticsNodes().isNotEmpty() }
        // La vico de kartoj mankas (neniu nova elsendo), sed la ligilo en la titolo restas
        onNodeWithText("Kio novas").assertIsDisplayed()
        onNodeWithText("Kio novas").performClick()
        assertTrue(kioNovasVokita, "La ligilo devas resti alirebla ankaŭ kiam la filtrita listo estas malplena")
    }

    /**
     * La "Kio novas"-vico ruliĝas trankvile al la unua karto nur kiam vere ENIĜAS
     * novaj elsendoj — eĉ se la uzanto antaŭe rulis la vicon dekstren, kaj ankaŭ
     * kiam la aldono samtempe forpelas la antaŭan unuan karton (per-kanala take(4)).
     * Kiam la unua karto tamen nur FORLASAS la liston (ekz. ĝi iĝas ludita), la
     * rulpozicio devas resti.
     *
     * La baza listo (12 elsendoj de 3 podkastaj kanaloj, maks 4 po kanalo en
     * "Kio novas") certigas ke la vico necesas horizontalan ruladon ankaŭ en la
     * plata testfenestro — sen la tria kanalo la vico estus tro mallonga (maks.
     * 8 kartoj) kaj la unua karto restus parte videbla eĉ post plenaj svingoj.
     */
    @Test
    fun kioNovasRulumasAlLaUnuaKartoKiamVenasNovajElsendoj() = runComposeUiTest {
        // La pli suba kopio de "Varsovia Vento epizodo 1" estas en la "Kio novas"-vico.
        // Kernpunkto havas nur 3 epizodojn — sub la per-kanala limo (4) — tiel ke aldono
        // kaj forigo de kp:0 ne forpelu/revenigu pliajn kartojn per take(4).
        // Tria podkasta kanalo: kun nur du kanaloj la limo 4 lasus tro mallongan
        // vicon (maks. 8 kartoj) kaj la svingoj ne forrulus la unuan karton.
        val triKanaloj = testKanaloj + Kanalo(slug = "alia", nomo = "Alia Radio", podkastaRssUrl = "https://x.com/a.rss")
        val bazaElsendoj = listOf(
            Elsendo(id = "kp:1", kanaloSlug = "kernpunkto", titolo = "Kernpunkto epizodo 1", fluo = "", dato = datoAntaŭ(5)),
            Elsendo(id = "kp:2", kanaloSlug = "kernpunkto", titolo = "Kernpunkto epizodo 2", fluo = "", dato = datoAntaŭ(12)),
            Elsendo(id = "kp:3", kanaloSlug = "kernpunkto", titolo = "Kernpunkto epizodo 3", fluo = "", dato = datoAntaŭ(19)),
            Elsendo(id = "vv:1", kanaloSlug = "varsoviavento", titolo = "Varsovia Vento epizodo 1", fluo = "", dato = datoAntaŭ(3)),
            Elsendo(id = "vv:2", kanaloSlug = "varsoviavento", titolo = "Varsovia Vento epizodo 2", fluo = "", dato = datoAntaŭ(17)),
            Elsendo(id = "vv:3", kanaloSlug = "varsoviavento", titolo = "Varsovia Vento epizodo 3", fluo = "", dato = datoAntaŭ(31)),
            Elsendo(id = "vv:4", kanaloSlug = "varsoviavento", titolo = "Varsovia Vento epizodo 4", fluo = "", dato = datoAntaŭ(45)),
            Elsendo(id = "vv:5", kanaloSlug = "varsoviavento", titolo = "Varsovia Vento epizodo 5", fluo = "", dato = datoAntaŭ(59)),
            Elsendo(id = "ar:1", kanaloSlug = "alia", titolo = "Alia Radio epizodo 1", fluo = "", dato = datoAntaŭ(8)),
            Elsendo(id = "ar:2", kanaloSlug = "alia", titolo = "Alia Radio epizodo 2", fluo = "", dato = datoAntaŭ(22)),
            Elsendo(id = "ar:3", kanaloSlug = "alia", titolo = "Alia Radio epizodo 3", fluo = "", dato = datoAntaŭ(36)),
            Elsendo(id = "ar:4", kanaloSlug = "alia", titolo = "Alia Radio epizodo 4", fluo = "", dato = datoAntaŭ(50)),
        )

        val vm = HejmoViewModel(falsaKanaloDeponejo(triKanaloj), falsaElsendoDeponejo(), hodiaŭ = { hodiaŭ })
        vm.plenigu(triKanaloj, bazaElsendoj)
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
                viewModel = vm,
            )
        }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        // Ambaŭ kopioj de la unua karto ("Kanaloj" + "Kio novas") estas videblaj
        onAllNodesWithText("Varsovia Vento epizodo 1").assertCountEquals(2)
        onNodeWithText("Kernpunkto epizodo 0").assertDoesNotExist()

        // Rulu la "Kio novas"-vicon dekstren (maldekstren svingante) ĝis la unua karto
        // eliras la vidkampon — la "Kanaloj"-kopio de vv:1 restas (ne ŝanĝita)
        val y = onAllNodesWithText("Varsovia Vento epizodo 1").fetchSemanticsNodes()
            .maxOf { it.positionInRoot.y + it.size.height / 2f }
        repeat(3) {
            onRoot().performTouchInput { swipe(Offset(width * 0.8f, y), Offset(width * 0.2f, y)) }
            waitForIdle()
        }
        assertEquals(
            1, onAllNodesWithText("Varsovia Vento epizodo 1").fetchSemanticsNodes().size,
            "La svingo devas forruli la unuan karton el \"Kio novas\"",
        )

        // Nova elsendo venas — ĝi iĝas la unua karto de \"Kio novas\"
        val freŝa = Elsendo(id = "kp:0", kanaloSlug = "kernpunkto", titolo = "Kernpunkto epizodo 0", fluo = "", dato = datoAntaŭ(1))
        vm.plenigu(triKanaloj, bazaElsendoj + freŝa)

        // La vico aŭtomate ruliĝis trankvile reen al la unua (plej nova) karto.
        // "Kernpunkto epizodo 0" aperas nun 2-foje: en la "Kanaloj"-vico (plej nova
        // elsendo de la kanalo, supre) kaj kiel la unua karto de "Kio novas" (sube) —
        // la pli suba kopio devas esti ree en la vidkampon (la svingo rulis ĝin for)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kernpunkto epizodo 0").fetchSemanticsNodes().size == 2 }
        val kp0Nodoj = onAllNodesWithText("Kernpunkto epizodo 0")
        val kioNovasKopioIndekso = kp0Nodoj.fetchSemanticsNodes().indices.maxBy { kp0Nodoj.fetchSemanticsNodes()[it].positionInRoot.y }
        kp0Nodoj.get(kioNovasKopioIndekso).assertIsDisplayed()
        onAllNodesWithText("Varsovia Vento epizodo 1").assertCountEquals(2)

        // Kontraŭokazo: la nuna unua karto (kp:0) FORLASAS la liston (ekz. ĝi iĝas
        // ludita) — tio ne estas nova elsendo, do la rulpozicio devas resti.
        // Denove svingu la vicon dekstren, poste forigu kp:0 per re-plenigo de la baza listo
        repeat(3) {
            onRoot().performTouchInput { swipe(Offset(width * 0.8f, y), Offset(width * 0.2f, y)) }
            waitForIdle()
        }
        assertEquals(1, onAllNodesWithText("Kernpunkto epizodo 0").fetchSemanticsNodes().size, "La svingo devas forruli la unuan karton el \"Kio novas\" (restas la \"Kanaloj\"-kopio)")
        vm.plenigu(triKanaloj, bazaElsendoj)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kernpunkto epizodo 0").fetchSemanticsNodes().isEmpty() }
        waitForIdle()
        // La sekvanto (vv:1) iĝis la unua karto sen aldono — ĝia "Kio novas"-kopio
        // ne revenu en la vidkampon, do nur la "Kanaloj"-kopio estas komponita
        assertEquals(1, onAllNodesWithText("Varsovia Vento epizodo 1").fetchSemanticsNodes().size, "Forlaso de la unua karto ne devas rulumi la \"Kio novas\"-vicen")

        // Aldono kiu ANKAŬ forpelas la antaŭan unuan karton: kvin pli freŝaj
        // varsovia-vento-elsendoj — la per-kanala limo take(4) forigas vv:1 de la
        // listo, sed vere venis novaj elsendoj, do la vico devas rulumi al la nova unua
        val kvinFreŝaj = listOf(
            Elsendo(id = "vv:a", kanaloSlug = "varsoviavento", titolo = "Varsovia Vento freŝa 1", fluo = "", dato = datoAntaŭ(1)),
            Elsendo(id = "vv:b", kanaloSlug = "varsoviavento", titolo = "Varsovia Vento freŝa 2", fluo = "", dato = datoAntaŭ(1)),
            Elsendo(id = "vv:c", kanaloSlug = "varsoviavento", titolo = "Varsovia Vento freŝa 3", fluo = "", dato = datoAntaŭ(2)),
            Elsendo(id = "vv:d", kanaloSlug = "varsoviavento", titolo = "Varsovia Vento freŝa 4", fluo = "", dato = datoAntaŭ(2)),
            Elsendo(id = "vv:e", kanaloSlug = "varsoviavento", titolo = "Varsovia Vento freŝa 5", fluo = "", dato = datoAntaŭ(2)),
        )
        vm.plenigu(triKanaloj, bazaElsendoj + kvinFreŝaj)
        // La nova unua karto "Varsovia Vento freŝa 1" aperu en ambaŭ vicoj kaj la
        // aŭtomata rulumado revenigu ĝian "Kio novas"-kopion en la vidkampon
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Varsovia Vento freŝa 1").fetchSemanticsNodes().size == 2 }
        val freŝa1Nodoj = onAllNodesWithText("Varsovia Vento freŝa 1")
        val freŝa1KioNovasIndekso = freŝa1Nodoj.fetchSemanticsNodes().indices.maxBy { freŝa1Nodoj.fetchSemanticsNodes()[it].positionInRoot.y }
        freŝa1Nodoj.get(freŝa1KioNovasIndekso).assertIsDisplayed()
        // Ne asertu la malaperon de vv:1: forpelita de "Kio novas" ĝi rajtas aperi
        // en "Aliaj elsendoj", kiu kuŝas ekster la vidkampo de la testfenestro
    }

    /**
     * La alveno-kalkulo (novajAldonojKalkulo) kreskas nur ĉe VERAJ alvenoj —
     * ne kiam eks-kaŝita elsendo revidiĝas: kanalo kun 6 elsendoj montras nur 4
     * en "Kio novas" (per-kanala limo take(4)); kiam forlaso (ekz. elsendo iĝas
     * ludita) liberigas sloton, la kvina REVIDIĜAS sen ke io nova alvenis.
     */
    @Test
    fun novajAldonojKalkuloRekonasNurVeranAlvenon() {
        val vm = HejmoViewModel(falsaKanaloDeponejo(), falsaElsendoDeponejo(), hodiaŭ = { hodiaŭ })
        val ses = (1..6).map {
            Elsendo(id = "kp:$it", kanaloSlug = "kernpunkto", titolo = "Kernpunkto epizodo $it", fluo = "", dato = datoAntaŭ(it * 7))
        }
        vm.plenigu(testKanaloj, ses)
        assertEquals(1, vm.novajAldonojKalkulo.value, "La komenca plenigu kalkulas kiel unu alveno")

        // Forlaso de kp:2 (ekz. ĝi iĝis ludita) — la kvina revidiĝas en "Kio novas",
        // sed neniu nova elsendo alvenis
        vm.plenigu(testKanaloj, ses.filter { it.id != "kp:2" })
        assertEquals(1, vm.novajAldonojKalkulo.value, "Re-vidiĝo de eks-kaŝita elsendo ne kalkuliĝu")

        // Vera alveno kreskigas la kalkulon
        vm.plenigu(testKanaloj, ses.filter { it.id != "kp:2" } + Elsendo(id = "kp:nova", kanaloSlug = "kernpunkto", titolo = "Kernpunkto freŝa", fluo = "", dato = datoAntaŭ(1)))
        assertEquals(2, vm.novajAldonojKalkulo.value, "Vera alveno kreskigu la kalkulon")
    }

    /**
     * Falsa tirkest-enhavo kun reala larĝo — sen ĝi la ankroj degeneras al nul
     * kaj neniu tiro povas movi la tirkeston.
     */
    @Composable
    private fun tirkestEnhavoFolieto() {
        Box(Modifier.width(240.dp).height(320.dp)) { Text("Tirkesta enhavo") }
    }

    @Test
    fun longaDekstraTroTiroSurKanalojVicoNeRefreŝigasNekMalfermasTirkeston() = runComposeUiTest {
        val tirkestStato = DrawerState(DrawerValue.Closed)
        val vm = HejmoViewModel(falsaKanaloDeponejo(), falsaElsendoDeponejo(), hodiaŭ = { hodiaŭ })
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
                tirkestStato = tirkestStato,
                tirkestEnhavo = { tirkestEnhavoFolieto() },
                viewModel = vm,
            )
        }
        vm.ŝargi()
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        // Komenca ŝargo finita: 2 podkastaj kanaloj, sen forto
        waitUntil(timeoutMillis = 5_000) { !vm.ŝargas.value && refreŝigoVokoj.size == 2 }
        assertEquals(DrawerValue.Closed, tirkestStato.currentValue)

        // Longa dekstra tro-tiro sur la "Kanaloj"-vico (ĉe sia komenco): nek
        // refreŝigo nek malfermo de la tarkesto — nur la normala overscroll
        val karto = onAllNodesWithText("Kernpunkto epizodo 1").fetchSemanticsNodes().first()
        val y = karto.positionInRoot.y + karto.size.height / 2f
        onRoot().performTouchInput {
            swipe(
                start = Offset(centerX - width * 0.2f, y),
                end = Offset(centerX + width * 0.5f, y),
            )
        }
        waitForIdle()
        Thread.sleep(300) // lasu eventualan (eraran) refreŝigon starti
        waitForIdle()
        assertEquals(DrawerValue.Closed, tirkestStato.currentValue, "Tro-tiro sur la \"Kanaloj\"-vico ne rajtas malfermi la tirkeston")
        assertEquals(listOf(false, false), refreŝigoVokoj, "Tro-tiro sur la \"Kanaloj\"-vico ne devas ekigi refreŝigon: $refreŝigoVokoj")
    }

    @Test
    fun longaDekstraTroTiroSurKioNovasVicoAnkaŭNeRefreŝigasNekMalfermasTirkeston() = runComposeUiTest {
        val tirkestStato = DrawerState(DrawerValue.Closed)
        val vm = HejmoViewModel(falsaKanaloDeponejo(), falsaElsendoDeponejo(), hodiaŭ = { hodiaŭ })
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
                tirkestStato = tirkestStato,
                tirkestEnhavo = { tirkestEnhavoFolieto() },
                viewModel = vm,
            )
        }
        vm.ŝargi()
        waitForIdle()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        waitUntil(timeoutMillis = 5_000) { !vm.ŝargas.value && refreŝigoVokoj.size == 2 }

        // "Kernpunkto epizodo 2" aperas nur en la "Kio novas"-vico — longa dekstra
        // tiro tie havu NENIAN efikon: nek refreŝigo nek tarkesto (nur overscroll)
        val karto = onNodeWithText("Kernpunkto epizodo 2").fetchSemanticsNode()
        val y = karto.positionInRoot.y + karto.size.height / 2f
        onRoot().performTouchInput {
            swipe(
                start = Offset(centerX - width * 0.2f, y),
                end = Offset(centerX + width * 0.5f, y),
            )
        }
        waitForIdle()
        Thread.sleep(300) // lasu eventualan (eraran) refreŝigon starti
        waitForIdle()
        assertEquals(DrawerValue.Closed, tirkestStato.currentValue, "Tro-tiro sur la \"Kio novas\"-vico ne rajtas malfermi la tirkeston")
        assertEquals(listOf(false, false), refreŝigoVokoj, "Tro-tiro sur la \"Kio novas\"-vico ne devas ekigi refreŝigon: $refreŝigoVokoj")
    }

    @Test
    fun mallongaDekstraTroTiroSurVicoNeRefreŝigasNekMalfermasTirkeston() = runComposeUiTest {
        val tirkestStato = DrawerState(DrawerValue.Closed)
        val vm = HejmoViewModel(falsaKanaloDeponejo(), falsaElsendoDeponejo(), hodiaŭ = { hodiaŭ })
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
                tirkestStato = tirkestStato,
                tirkestEnhavo = { tirkestEnhavoFolieto() },
                viewModel = vm,
            )
        }
        vm.ŝargi()
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        waitUntil(timeoutMillis = 5_000) { !vm.ŝargas.value && refreŝigoVokoj.size == 2 }
        assertEquals(DrawerValue.Closed, tirkestStato.currentValue)

        // Mallonga tro-tiro (60 px): nek refreŝigo nek tirkesto — nur overscroll
        val karto = onAllNodesWithText("Kernpunkto epizodo 1").fetchSemanticsNodes().first()
        val y = karto.positionInRoot.y + karto.size.height / 2f
        onRoot().performTouchInput {
            swipe(
                start = Offset(centerX - width * 0.4f, y),
                end = Offset(centerX - width * 0.4f + 60f, y),
            )
        }
        waitForIdle()
        Thread.sleep(300) // lasu eventualan (eraran) refreŝigon starti
        waitForIdle()
        assertEquals(DrawerValue.Closed, tirkestStato.currentValue, "Mallonga tro-tiro ne rajtas malfermi la tirkeston")
        assertEquals(listOf(false, false), refreŝigoVokoj, "Mallonga tro-tiro ne devas ekigi refreŝigon: $refreŝigoVokoj")
    }

    /** Falsa ElŝutDeponejo kun donita mapo de elŝutoj (defaŭlte malplena). */
    private fun falsaElŝutDeponejo(elŝutoj: Map<String, ElŝutitaElsendo> = emptyMap()) = object : ElŝutDeponejo {
        private val f = MutableStateFlow(elŝutoj)
        override fun observiElŝutojn() = f.asStateFlow()
        override fun observiElŝutStaton(elsendoId: String) =
            MutableStateFlow(elŝutoj[elsendoId]?.stato ?: ElŝutStato.NeElŝutita).asStateFlow()
        override suspend fun elŝuti(elsendo: Elsendo) {}
        override suspend fun haltigi(elsendoId: String) {}
        override suspend fun forigi(elsendoId: String) {}
        override suspend fun getLokaDosieroVojo(elsendoId: String): String? = null
        override fun estasElŝutita(elsendoId: String): Boolean = false
    }

    @Test
    fun montrasProgresKartonDumDaŭrantaElŝutoAnstataŭProblemKarto() = runComposeUiTest {
        val daŭranta = mapOf(
            "kp:1" to ElŝutitaElsendo(testElsendoj[0], "/tmp/kp1.mp3", ElŝutStato.Elŝutanta(0.5f, 500L, 1000L)),
        )
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
                elŝutDeponejo = falsaElŝutDeponejo(daŭranta),
                diagnozoProblemoj = MutableStateFlow(listOf(avertaProblemo())),
            )
        }
        waitForIdle()
        // La listo (kaj do la kartoj) komponiĝas nur post la komenca ŝarĝo —
        // atendu ĝin eksplicite kiel la aliaj testoj (KMP-X-riparo)
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        // La progres-karto anstataŭas la problem-karton dum daŭranta elŝuto
        onNodeWithText("Elŝutas… 50%").assertIsDisplayed()
        onNodeWithText("Problemo detektita").assertDoesNotExist()
    }

    @Test
    fun montrasProblemKartonKiamNeniuElŝutoDaŭras() = runComposeUiTest {
        setContent {
            HejmoEkrano(
                nunaDatumo = hodiaŭ,
                kanaloDeponejo = falsaKanaloDeponejo(),
                elsendoDeponejo = falsaElsendoDeponejo(),
                elŝutDeponejo = falsaElŝutDeponejo(), // neniu daŭranta elŝuto
                diagnozoProblemoj = MutableStateFlow(listOf(avertaProblemo())),
            )
        }
        waitForIdle()
        // Atendu la komencan ŝarĝon — la listo komponiĝas nur poste
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("Kio novas").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Problemo detektita").assertIsDisplayed()
    }
}
