package dk.nordfalk.esperanto.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.domain.model.PlenaArkivaAnkro
import dk.nordfalk.esperanto.domain.repository.KanaloDeponejo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * UI-testo por la kanalaro-ekrano.
 *
 * Uzas falsan deponejon kun antaŭdifinitaj kanaloj por testi la UI sen reto.
 */
@OptIn(ExperimentalTestApi::class)
class KanalaroEkranoTest {

    private class FalsaKanaloDeponejo(kanaloj: List<Kanalo>) : KanaloDeponejo {
        private val _kanaloj = MutableStateFlow(kanaloj)
        override fun observiKanalojn(): StateFlow<List<Kanalo>> = _kanaloj.asStateFlow()
        override suspend fun getKanalojn(fortoRefresigi: Boolean): List<Kanalo> = _kanaloj.value
        override suspend fun getKanalo(slug: String): Kanalo? = _kanaloj.value.find { it.slug == slug }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun kanalaroMontrasKanalojn() = runComposeUiTest {
        val deponejo = FalsaKanaloDeponejo(
            listOf(
                Kanalo(
                    slug = "muzaiko", nomo = "Muzaiko", rektaElsendaSonoUrl = "x",
                    priskribo = "24-hora Esperanto-retradio: muziko kaj parolataj programeroj."
                ),
                Kanalo(slug = "kernpunkto", nomo = "Kernpunkto", podkastaRssUrl = "y"),
            )
        )
        val viewModel = KanalaroViewModel(deponejo)

        setContent {
            KanalaroEkrano(viewModel = viewModel)
        }

        waitForIdle()
        onNodeWithText("Muzaiko").assertIsDisplayed()
        onNodeWithText("Kernpunkto").assertIsDisplayed()
        onNodeWithText("Rekta elsendo").assertIsDisplayed()
        onNodeWithText("Podkasto").assertIsDisplayed()
        // Priskribo el la kanalkonfiguro vidigatas en la listero
        onNodeWithText("24-hora Esperanto-retradio: muziko kaj parolataj programeroj.").assertIsDisplayed()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun kanaleroMontrasPlusonKiamPliDaElsendojEkzistas() = runComposeUiTest {
        // La limigita fluo montras 100 elsendojn, sed la arkivo havas pli
        // (markita plena arkivo _plena.xml, ankoraŭ ne ŝargita) → «100+ elsendoj»
        setContent {
            KanaloEro(
                kanalo = Kanalo(slug = "polaretradio", nomo = "Pola Retradio", podkastaRssUrl = "y"),
                onClick = {},
                elsendoKonto = 100,
                havasPliDaElsendoj = true,
            )
        }

        onNodeWithText("Podkasto · 100+ elsendoj").assertIsDisplayed()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun kanaleroMontrasPrecizanNombronSenPluso() = runComposeUiTest {
        setContent {
            KanaloEro(
                kanalo = Kanalo(slug = "kernpunkto", nomo = "Kernpunkto", podkastaRssUrl = "y"),
                onClick = {},
                elsendoKonto = 42,
            )
        }

        onNodeWithText("Podkasto · 42 elsendoj").assertIsDisplayed()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun kanaleroMontrasRealanTotalonElLaAnkroparo() = runComposeUiTest {
        // La servila ankro-paro ebligas la realan totalon anstataŭ «100+»
        setContent {
            KanaloEro(
                kanalo = Kanalo(slug = "polaretradio", nomo = "Pola Retradio", podkastaRssUrl = "y"),
                onClick = {},
                elsendoKonto = 100,
                havasPliDaElsendoj = true,
                realajTotalo = 1403,
            )
        }

        onNodeWithText("Podkasto · 1403 elsendoj").assertIsDisplayed()
    }

    // === kalkuluArkivanTotalon ===

    private fun ero(dato: String) = Elsendo(
        id = "testa:$dato",
        kanaloSlug = "testa",
        titolo = "Ero $dato",
        dato = dato,
        fluo = "https://ekzemplo.com/$dato.mp3",
    )

    private val kanaloKunAnkro = Kanalo(
        slug = "testa", nomo = "Testa", podkastaRssUrl = "y",
        plenaArkivaAnkro = PlenaArkivaAnkro(antaŭDato = "2026-09-26", elsendoNombro = 1250),
    )

    @Test
    fun totaloElAnkroKajVideblajElsendoj() {
        // 1250 antaŭ D + 3 videblaj ekde D = 1253. La plej malnova videbla ero
        // (09-20) staras ANTAŬ D — nur tiam la kovrado preter D estas pruvita
        // (ĉe egaleco kun D la servila take(100) povus esti tranĉinta samdatajn
        // erojn — vidu totaloNullSePlejMalnovaDatoEgalasLaAnkron, CodeRabbit PR #271).
        val elsendoj = listOf(ero("2026-12-01"), ero("2026-10-01"), ero("2026-09-26"), ero("2026-09-20"))
        assertEquals(1253, kalkuluArkivanTotalon(kanaloKunAnkro, elsendoj, fluoLimigita = true))
    }

    @Test
    fun totaloNullSeMankasAnkro() {
        val senAnkro = Kanalo(slug = "testa", nomo = "Testa", podkastaRssUrl = "y")
        assertNull(kalkuluArkivanTotalon(senAnkro, listOf(ero("2026-12-01")), fluoLimigita = true))
    }

    @Test
    fun totaloNullSeFluoNeLimigita() {
        // La fluo montras ĉiujn elsendojn — la ŝargita nombro jam estas la totalo
        assertNull(kalkuluArkivanTotalon(kanaloKunAnkro, listOf(ero("2026-12-01")), fluoLimigita = false))
    }

    @Test
    fun totaloNullSeLaFluoNeAtingasLaAnkron() {
        // Ĉiuj videblaj elsendoj estas pli novaj ol D — la 100 plej novaj ne
        // atingas reen ĝis D, do mankus elsendoj inter D kaj nun
        val elsendoj = listOf(ero("2026-12-01"), ero("2026-11-01"))
        assertNull(kalkuluArkivanTotalon(kanaloKunAnkro, elsendoj, fluoLimigita = true))
    }

    @Test
    fun totaloNullSeMalplenaListo() {
        assertNull(kalkuluArkivanTotalon(kanaloKunAnkro, emptyList(), fluoLimigita = true))
    }

    @Test
    fun totaloKalkulasĜustanLimkazonJeLaAnkro() {
        // Elsendo ĝuste je D kalkuliĝas en la videbla parto (dato ≥ D), ne en N
        val elsendoj = listOf(ero("2026-09-26"), ero("2026-09-25"))
        // plej malnova = 2026-09-25 < D → validas; videblaj ekde D = 1 (nur 09-26)
        assertEquals(1251, kalkuluArkivanTotalon(kanaloKunAnkro, elsendoj, fluoLimigita = true))
    }

    @Test
    fun totaloNullSePlejMalnovaDatoEgalasLaAnkron() {
        // Ĉiuj videblaj elsendoj estas je D aŭ pli novaj: la servila take(100) povis
        // tranĉi samdatajn erojn je D, kiuj aperus nek en N (dato < D) nek en la
        // videbla listo — do «N+» anstataŭ misgvida preciza totalo
        // (CodeRabbit, PR #271).
        val elsendoj = listOf(ero("2026-09-26"), ero("2026-10-01"))
        assertNull(kalkuluArkivanTotalon(kanaloKunAnkro, elsendoj, fluoLimigita = true))
    }
}
