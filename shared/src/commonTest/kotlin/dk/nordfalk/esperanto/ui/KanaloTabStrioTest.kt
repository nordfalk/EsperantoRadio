package dk.nordfalk.esperanto.ui

import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import dk.nordfalk.esperanto.data.repository.AgordojDeponejoImpl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * UI-testoj por la kanala langet-strio ([KanaloTabStrio]), ĝia integrigo
 * en [KanalEkranoKunSvipo] (fiksa supra breto + strio super la paĝilo) kaj la
 * faldmenuo sub la kanal-titolo.
 *
 * Rulu per: ./gradlew :shared:desktopTest --tests "*KanaloTabStrioTest*"
 */
@OptIn(ExperimentalTestApi::class)
class KanaloTabStrioTest {

    @Test
    fun strioMontrasKanalojnKajMarkasElektitan() = runComposeUiTest {
        var elektitaIndekso = -1
        setContent {
            pTemo {
                val paĝoStato = rememberPagerState(initialPage = 1) { pKanaloj.size }
                KanaloTabStrio(
                    kanaloj = pKanaloj,
                    paĝoStato = paĝoStato,
                    onElektu = { elektitaIndekso = it },
                )
            }
        }
        waitForIdle()
        onNodeWithText("Muzaiko").assertIsDisplayed()
        onNodeWithText("Kernpunkto").assertIsDisplayed()
        onNodeWithText("Varsovia Vento").assertIsDisplayed()
        onNodeWithTag("kanaloTab_kernpunkto").assertIsSelected()
        onNodeWithTag("kanaloTab_muzaiko").assertIsNotSelected()
        onNodeWithTag("kanaloTab_varsoviavento").performClick()
        waitForIdle()
        assertEquals(2, elektitaIndekso)
    }

    @Test
    fun kunSvipoMontrasFiksanBretonKajStrion() = runComposeUiTest {
        setContent {
            pTemo {
                KanalEkranoKunSvipo(
                    komencaKanalo = pKanaloj[0],
                    kanaloj = pKanaloj,
                    elsendoDeponejo = PreviewElsendoDeponejo(emptyList()),
                    plejŝatatajDeponejo = pPlejŝatatajDeponejo(),
                    agordojDeponejo = AgordojDeponejoImpl(),
                    onReen = {},
                )
            }
        }
        waitForIdle()
        // La langet-strio super la paĝilo, kun la unua kanalo elektita
        onNodeWithTag("kanaloTabStrio").assertIsDisplayed()
        onNodeWithTag("kanaloTab_muzaiko").assertIsSelected()
        // La fiksa supra breto kun siaj agoj (la paĝoj mem ne montras breton)
        onNodeWithContentDescription("Reen").assertIsDisplayed()
        onNodeWithContentDescription("Kunhavigi kanalon").assertIsDisplayed()
    }

    @Test
    fun klakoSurLangetoŜanĝasLaVidataKanalo() = runComposeUiTest {
        var vidataSlug = ""
        setContent {
            pTemo {
                KanalEkranoKunSvipo(
                    komencaKanalo = pKanaloj[0],
                    kanaloj = pKanaloj,
                    elsendoDeponejo = PreviewElsendoDeponejo(emptyList()),
                    plejŝatatajDeponejo = pPlejŝatatajDeponejo(),
                    agordojDeponejo = AgordojDeponejoImpl(),
                    onReen = {},
                    onVidataKanalo = { vidataSlug = it.slug },
                )
            }
        }
        waitForIdle()
        assertEquals("muzaiko", vidataSlug)
        onNodeWithTag("kanaloTab_varsoviavento").performClick()
        // La paĝilo glitas al la klakita kanalo: la langeto fariĝas elektita
        // (currentPage) kaj la vidata kanalo sekvas (settledPage)
        waitUntil(timeoutMillis = 5_000) {
            onNodeWithTag("kanaloTab_varsoviavento").fetchSemanticsNode()
                .config.getOrNull(SemanticsProperties.Selected) == true
        }
        waitUntil(timeoutMillis = 5_000) { vidataSlug == "varsoviavento" }
        assertTrue(vidataSlug == "varsoviavento")
    }

    @Test
    fun normaligoDeFrakcio() {
        // currentPageOffsetFraction varias inter −0.5 kaj +0.5; negativa frakcio
        // signifas, ke currentPage jam antaŭeniris — la planka paĝo estas la antaŭa.
        val (p1, f1) = normaliguPaĝon(1, -0.3f)
        assertEquals(0, p1)
        assertTrue(kotlin.math.abs(f1 - 0.7f) < 0.0001f)
        assertEquals(0 to 0.3f, normaliguPaĝon(0, 0.3f))
        assertEquals(2 to 0f, normaliguPaĝon(2, 0f))
        // Defenda kazo: negativa frakcio ĉe paĝo 0 ne iru sub nulon.
        val (p2, f2) = normaliguPaĝon(0, -0.5f)
        assertEquals(0, p2)
        assertTrue(kotlin.math.abs(f2 - 0.5f) < 0.0001f)
        Unit
    }

    @Test
    fun faldmenuoSubLaTitleElektasKanalo() = runComposeUiTest {
        var vidataSlug = ""
        setContent {
            pTemo {
                KanalEkranoKunSvipo(
                    komencaKanalo = pKanaloj[0],
                    kanaloj = pKanaloj,
                    elsendoDeponejo = PreviewElsendoDeponejo(emptyList()),
                    plejŝatatajDeponejo = pPlejŝatatajDeponejo(),
                    agordojDeponejo = AgordojDeponejoImpl(),
                    onReen = {},
                    onVidataKanalo = { vidataSlug = it.slug },
                )
            }
        }
        waitForIdle()
        assertEquals("muzaiko", vidataSlug)
        // Klako sur la kanal-nomo en la supra breto malfermas la faldmenuon
        onNodeWithTag("kanaloTitleMenuo").performClick()
        waitForIdle()
        onNodeWithTag("kanaloMenuEro_varsoviavento").performClick()
        // La paĝilo glitas al la elektita kanalo kaj la vidata kanalo sekvas
        waitUntil(timeoutMillis = 5_000) { vidataSlug == "varsoviavento" }
        assertEquals("varsoviavento", vidataSlug)
    }
}
