package dk.nordfalk.esperanto.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.domain.repository.ElsendoDeponejo
import dk.nordfalk.esperanto.domain.repository.KanaloDeponejo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * UI-testoj por la plena "Kio novas"-paĝo (KioNovasEkrano) — ĈIUJ elsendoj de
 * ĉiuj kanaloj, sen la hejmaj limoj (per-kanala take(4), 6-monata aĝo-limo,
 * ludit-filtrilo).
 *
 * Datoj estas fiksaj (2026-11-20) — la horloĝo estas injektita en la
 * ViewModel, do la testoj estas plene determinismaj.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalTime::class)
class KioNovasEkranoTest {

    private val hodiaŭ = LocalDate(2026, 11, 20)

    private fun datoAntaŭ(tagoj: Int): String =
        (hodiaŭ.minus(DatePeriod(days = tagoj))).toString()

    private val testKanaloj = listOf(
        Kanalo(slug = "kernpunkto", nomo = "Kernpunkto", podkastaRssUrl = "https://x.com/k.rss"),
        Kanalo(slug = "varsoviavento", nomo = "Varsovia Vento", podkastaRssUrl = "https://x.com/v.rss"),
    )

    /**
     * 6 elsendoj de kernpunkto (PLI ol la hejma per-kanala limo 4), unu de
     * varsoviavento kaj unu pli ol 6 monatojn malnova (kiun la hejmo kaŝas).
     * Titolo ne enhavu la kanalan nomon — por unuklaraj tekst-asertoj.
     */
    private val testElsendoj = listOf(
        Elsendo(id = "kp:1", kanaloSlug = "kernpunkto", titolo = "Epizodo 1", fluo = "", dato = datoAntaŭ(1)),
        Elsendo(id = "kp:2", kanaloSlug = "kernpunkto", titolo = "Epizodo 2", fluo = "", dato = datoAntaŭ(2)),
        Elsendo(id = "vv:1", kanaloSlug = "varsoviavento", titolo = "Vento epizodo", fluo = "", dato = datoAntaŭ(3)),
        Elsendo(id = "kp:3", kanaloSlug = "kernpunkto", titolo = "Epizodo 3", fluo = "", dato = datoAntaŭ(4)),
        Elsendo(id = "kp:4", kanaloSlug = "kernpunkto", titolo = "Epizodo 4", fluo = "", dato = datoAntaŭ(5)),
        Elsendo(id = "kp:5", kanaloSlug = "kernpunkto", titolo = "Epizodo 5", fluo = "", dato = datoAntaŭ(6)),
        Elsendo(id = "kp:6", kanaloSlug = "kernpunkto", titolo = "Epizodo 6", fluo = "", dato = datoAntaŭ(7)),
        Elsendo(id = "kp:malnova", kanaloSlug = "kernpunkto", titolo = "Malnova epizodo", fluo = "", dato = datoAntaŭ(200)),
    )

    private fun falsaKanaloDeponejo() = object : KanaloDeponejo {
        private val f = MutableStateFlow(testKanaloj)
        override fun observiKanalojn() = f.asStateFlow()
        override suspend fun getKanalojn(fortoRefresigi: Boolean) = f.value
        override suspend fun getKanalo(slug: String) = f.value.find { it.slug == slug }
    }

    private fun falsaElsendoDeponejo(elsendoj: List<Elsendo> = testElsendoj) = object : ElsendoDeponejo {
        override fun observiElsendojn(kanaloSlug: String): Flow<List<Elsendo>> =
            MutableStateFlow(elsendoj.filter { it.kanaloSlug == kanaloSlug }).asStateFlow()
        override suspend fun getElsendojn(kanaloSlug: String, fortoRefresigi: Boolean): List<Elsendo> =
            elsendoj.filter { it.kanaloSlug == kanaloSlug }
        override suspend fun getElsendo(id: String): Elsendo? = elsendoj.find { it.id == id }
        override suspend fun serĉiElsendojn(teksto: String, limo: Int): List<Elsendo> =
            elsendoj.filter { it.titolo.contains(teksto, ignoreCase = true) }.take(limo)
        override suspend fun ŝargiElsendojnPorKanal(kanalo: Kanalo, fortoRefresigi: Boolean): List<Elsendo> =
            elsendoj.filter { it.kanaloSlug == kanalo.slug }
    }

    private fun kreuVm(elsendoj: List<Elsendo> = testElsendoj) = HejmoViewModel(falsaKanaloDeponejo(), falsaElsendoDeponejo(elsendoj), hodiaŭ = { hodiaŭ }).also {
        it.plenigu(testKanaloj, elsendoj)
    }

    @Test
    fun montrasChiujnElsendojnSenHejmajLimoj() = runComposeUiTest {
        setContent { KioNovasEkrano(viewModel = kreuVm(), onReen = {}) }
        waitForIdle()
        // La ŝargado rulas en la propra VM-skopo — atendu ĝin eksplicite (KMP-X-riparo)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Epizodo 1").fetchSemanticsNodes().isNotEmpty() }
        // Ĉiuj 8 elsendoj aperas — inkluzive de tiuj, kiujn la hejmo kaŝus:
        onNodeWithText("Epizodo 1").assertIsDisplayed()
        onNodeWithText("Vento epizodo").assertIsDisplayed()
        // la 5-a kaj 6-a elsendo de kernpunkto (hejma limo: maks. 4 po kanalo)
        onNodeWithText("Epizodo 5").performScrollTo().assertIsDisplayed()
        onNodeWithText("Epizodo 6").performScrollTo().assertIsDisplayed()
        // la pli ol 6 monatojn malnova elsendo (hejma aĝo-limo: 6 monatoj)
        onNodeWithText("Malnova epizodo").performScrollTo().assertIsDisplayed()
        // La kanala nomo aperas en la subteksto de ĉiu vico ("<dato> · Kernpunkto" —
        // la ordo dato-unue sekvas la varianton de la posedanto en ElsendoEro, 2026-12-26)
        onNodeWithText("${datoAntaŭ(1)} · Kernpunkto").assertIsDisplayed()
        onNodeWithText("${datoAntaŭ(3)} · Varsovia Vento").assertIsDisplayed()
    }

    @Test
    fun elsendojOrdigitajDePlejNovaAlPlejMalnova() = runComposeUiTest {
        setContent { KioNovasEkrano(viewModel = kreuVm(), onReen = {}) }
        waitForIdle()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Epizodo 1").fetchSemanticsNodes().isNotEmpty() }
        fun yDe(teksto: String) = onNodeWithText(teksto).fetchSemanticsNode().positionInRoot.y
        // Epizodo 1 (1 tagon aĝa) super Epizodo 2 (2 tagojn), kiu super Vento epizodo (3 tagojn)
        assertTrue(yDe("Epizodo 1") < yDe("Epizodo 2"), "plej nova unue")
        assertTrue(yDe("Epizodo 2") < yDe("Vento epizodo"), "ordigo laŭ dato")
    }

    @Test
    fun klakoSurVicoMalfermasLaElsendonKajReenButonoVokasOnReen() = runComposeUiTest {
        var malfermitaId: String? = null
        var reenVokita = false
        setContent {
            KioNovasEkrano(
                viewModel = kreuVm(),
                onReen = { reenVokita = true },
                onElsendo = { malfermitaId = it.id },
            )
        }
        waitForIdle()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Epizodo 1").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Epizodo 1").performClick()
        assertEquals("kp:1", malfermitaId, "Klako sur vico devas malfermi la elsendon")
        onNodeWithContentDescription("Reen").performClick()
        assertTrue(reenVokita, "La reen-butono devas voki onReen")
    }

    @Test
    fun malplenaStatoMontrasMesaĝonEneDeRulumeblaListo() = runComposeUiTest {
        // Neniu elsendo entute → la mesaĝo aperas kiel item EN LazyColumn, do
        // PullToRefreshBox ricevas rulumajn eventojn kaj malsupren-tiro funkcias
        // (CodeRabbit-trovaĵo, PR #265)
        setContent { KioNovasEkrano(viewModel = kreuVm(emptyList()), onReen = {}) }
        waitForIdle()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Neniu elsendo trovita").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Neniu elsendo trovita").assertIsDisplayed()
    }
}
