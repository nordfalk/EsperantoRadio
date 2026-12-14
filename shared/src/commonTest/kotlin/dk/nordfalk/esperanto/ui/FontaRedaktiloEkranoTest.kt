package dk.nordfalk.esperanto.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.material3.DrawerValue
import dk.nordfalk.compose.material3.DrawerState
import dk.nordfalk.esperanto.data.repository.AgordojDeponejoImpl
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.domain.repository.KanaloDeponejo
import dk.nordfalk.esperanto.domain.repository.ProprajFontojDeponejo
import dk.nordfalk.esperanto.navigation.Vojo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * UI-testoj por la redaktilo de propraj RSS-fontoj ([FontaRedaktiloEkrano]) kaj
 * por la aldon-/redakt-butonoj (kanalaro kaj kanala ekrano).
 *
 * La elŝuto estas falsita per fiksaĵo `feeds/bonapineo_feed.xml` (real-elŝutita
 * kopio de https://prestocast.com/bonapineo/feed — la fluo mem NE estas kanalo
 * de la apo, ĝi estas nur por testi la funkcion).
 */
@OptIn(ExperimentalTestApi::class)
class FontaRedaktiloEkranoTest {

    private class MemoraProprajFontojDeponejo(initial: List<Kanalo> = emptyList()) : ProprajFontojDeponejo {
        private val _f = MutableStateFlow(initial)
        val konservitaj = mutableListOf<Kanalo>()
        val forgitaj = mutableListOf<String>()
        override fun observiProprajnFontojn(): StateFlow<List<Kanalo>> = _f.asStateFlow()
        override suspend fun getFonto(slug: String) = _f.value.find { it.slug == slug }
        override suspend fun konservuFonton(kanalo: Kanalo) {
            konservitaj.add(kanalo)
            _f.value = _f.value.filter { it.slug != kanalo.slug } + kanalo
        }
        override suspend fun forigiFonton(slug: String) {
            forgitaj.add(slug)
            _f.value = _f.value.filter { it.slug != slug }
        }
    }

    private class FalsaKanaloDeponejo(kanaloj: List<Kanalo>) : KanaloDeponejo {
        private val _kanaloj = MutableStateFlow(kanaloj)
        override fun observiKanalojn(): StateFlow<List<Kanalo>> = _kanaloj.asStateFlow()
        override suspend fun getKanalojn(fortoRefresigi: Boolean): List<Kanalo> = _kanaloj.value
        override suspend fun getKanalo(slug: String): Kanalo? = _kanaloj.value.find { it.slug == slug }
    }

    private fun leguFiksaĵon(nomo: String): String {
        val fluo = Thread.currentThread().contextClassLoader
            ?.getResourceAsStream("feeds/$nomo")
            ?: error("Fiksaĵo $nomo ne trovita")
        return fluo.bufferedReader().use { it.readText() }
    }

    @Test
    fun novaFontoElŝutoPlenigasProponojnKajKonservas() = runComposeUiTest {
        val deponejo = MemoraProprajFontojDeponejo()
        val fluo = leguFiksaĵon("bonapineo_feed.xml")
        var konservita: Kanalo? = null
        setContent {
            FontaRedaktiloEkrano(
                proprajFontojDeponejo = deponejo,
                elŝutuFluon = { fluo },
                onKonservita = { konservita = it },
            )
        }
        waitForIdle()
        onNodeWithTag("fontoUrl").performTextInput("https://prestocast.com/bonapineo/feed")
        onNodeWithText("Elŝuti kaj antaŭrigardi").performClick()
        // Atendu la info-linion pri la nombro da elsendoj (post la analizo)
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Trovitaj", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithText("Trovitaj 21 elsendoj", substring = true).assertIsDisplayed()
        waitForIdle() // rekalkulu la butonon "Konservi" kiel ebligita (nomo nun plenigita)
        onNodeWithText("Konservi").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { konservita != null }
        val k = konservita!!
        // La proponoj el la fluo estis transprenitaj en la konservitan kanalon
        assertEquals("Minuto en Esperanto", k.nomo)
        assertEquals("https://prestocast.com/bonapineo/feed", k.podkastaRssUrl)
        assertEquals("https://prestocast.com/bonapineo", k.retejoUrl)
        assertEquals("bonapineo@gmail.com", k.retpoŝto)
        assertEquals(
            "https://prestocast.com/media/covers/575567bb-e364-4aed-bfe1-451655bcdb12.jpg?v=1774813242",
            k.emblemoUrl
        )
        assertTrue(k.estasPropra)
        assertTrue(k.slug.startsWith("propra-"), "slug: ${k.slug}")
        assertEquals(1, deponejo.konservitaj.size)
    }

    @Test
    fun redaktoAntaŭplenigasKajKonservasKunSamaSlug() = runComposeUiTest {
        val deponejo = MemoraProprajFontojDeponejo()
        val ekzistanta = Kanalo(
            slug = "propra-abc12345", nomo = "Malnova nomo", priskribo = "malnova priskribo",
            podkastaRssUrl = "https://prestocast.com/bonapineo/feed", estasPropra = true,
        )
        deponejo.konservuFonton(ekzistanta)
        var konservita: Kanalo? = null
        setContent {
            FontaRedaktiloEkrano(
                komencaFonto = ekzistanta,
                proprajFontojDeponejo = deponejo,
                elŝutuFluon = null,
                onKonservita = { konservita = it },
            )
        }
        waitForIdle()
        // La kampo „Nomo“ estas antaŭplenigita — nuligu kaj tajpu novan nomon
        onNodeWithTag("fontoNomo").performTextClearance()
        onNodeWithTag("fontoNomo").performTextInput("Minuto en Esperanto")
        onNodeWithText("Konservi").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { konservita != null }
        assertEquals("propra-abc12345", konservita!!.slug) // la slug restas stabila
        assertEquals("Minuto en Esperanto", konservita!!.nomo)
        assertEquals("https://prestocast.com/bonapineo/feed", konservita!!.podkastaRssUrl)
        assertEquals("malnova priskribo", konservita!!.priskribo)
    }

    @Test
    fun forigiFontonPostKonfirmo() = runComposeUiTest {
        val deponejo = MemoraProprajFontojDeponejo()
        val ekzistanta = Kanalo(slug = "propra-abc12345", nomo = "Minuto", podkastaRssUrl = "https://x/f", estasPropra = true)
        deponejo.konservuFonton(ekzistanta)
        var forigita = false
        setContent {
            FontaRedaktiloEkrano(
                komencaFonto = ekzistanta,
                proprajFontojDeponejo = deponejo,
                elŝutuFluon = null,
                onForigita = { forigita = true },
            )
        }
        waitForIdle()
        onNodeWithText("Forigi fonton").performScrollTo().performClick()
        waitForIdle()
        // La konfirma dialogo kreas apartan radikon; "Forigi" aperas nur en ĝi
        onNodeWithText("Forigi").performClick()
        waitUntil(timeoutMillis = 5_000) { forigita }
        assertEquals(listOf("propra-abc12345"), deponejo.forgitaj)
    }

    @Test
    fun malsukcesaAntaŭrigardoMontrasEraron() = runComposeUiTest {
        val deponejo = MemoraProprajFontojDeponejo()
        setContent {
            FontaRedaktiloEkrano(
                proprajFontojDeponejo = deponejo,
                elŝutuFluon = { "<html><body>erarpaĝo</body></html>" }, // HTTP-200-erpaĝo, ne fluo
            )
        }
        waitForIdle()
        onNodeWithTag("fontoUrl").performTextInput("https://ekzemplo.org/feed")
        onNodeWithText("Elŝuti kaj antaŭrigardi").performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Ne povis elŝuti", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        // Nenio konservita
        assertTrue(deponejo.konservitaj.isEmpty())
    }

    @Test
    fun turkestoMontrasAldoniKanalonSuperProponiKanalon() = runComposeUiTest {
        var aldonita = false
        setContent {
            NavigaTirkesto(
                tirkestStato = DrawerState(DrawerValue.Open),
                nunaVojo = Vojo.Hejmo,
                onElektu = {},
                onApajNovaĵoj = {},
                onAldoniFonton = { aldonita = true },
                prizorgantaRetpoŝto = "prizorganto@ekzemplo.org",
            )
        }
        waitForIdle()
        onNodeWithText("Aldoni kanalon").assertIsDisplayed()
        onNodeWithText("Proponi kanalon").assertIsDisplayed()
        // „Aldoni kanalon“ aperas SUPER „Proponi kanalon“ (malpli granda y-koordinato)
        val yAldoni = onNodeWithText("Aldoni kanalon").fetchSemanticsNode().positionInRoot.y
        val yProponi = onNodeWithText("Proponi kanalon").fetchSemanticsNode().positionInRoot.y
        assertTrue(yAldoni < yProponi, "Aldoni kanalon devas aperi super Proponi kanalon ($yAldoni < $yProponi)")
        onNodeWithText("Aldoni kanalon").performClick()
        waitForIdle()
        assertTrue(aldonita, "klako sur „Aldoni kanalon“ devas voki onAldoniFonton")
    }

    @Test
    fun kanalaroMontrasAldonButonon() = runComposeUiTest {
        var aldonita = false
        val viewModel = KanalaroViewModel(
            FalsaKanaloDeponejo(listOf(Kanalo(slug = "muzaiko", nomo = "Muzaiko", rektaElsendaSonoUrl = "https://x/live.m3u8")))
        )
        setContent { KanalaroEkrano(viewModel = viewModel, onAldoniFonton = { aldonita = true }) }
        waitForIdle()
        onNodeWithContentDescription("Aldoni propran RSS-fonton").performClick()
        waitForIdle()
        assertTrue(aldonita)
    }

    @Test
    fun kanalEkranoMontrasRedaktButononNurPorProprajFontoj() = runComposeUiTest {
        var redakto: Kanalo? = null
        setContent {
            KanaloEkrano(
                kanalo = Kanalo(slug = "propra-x", nomo = "Min", podkastaRssUrl = "https://x/f", estasPropra = true),
                elsendoDeponejo = PreviewElsendoDeponejo(emptyList()),
                plejŝatatajDeponejo = pPlejŝatatajDeponejo(),
                agordojDeponejo = AgordojDeponejoImpl(),
                onReen = {},
                onRedaktiFonton = { redakto = it },
            )
        }
        waitForIdle()
        onNodeWithContentDescription("Redakti fonton").assertIsDisplayed()
        onNodeWithContentDescription("Redakti fonton").performClick()
        waitForIdle()
        assertEquals("propra-x", redakto?.slug)
    }

    @Test
    fun kanalEkranoNeMontrasRedaktButononPorAgordajKanaloj() = runComposeUiTest {
        setContent {
            KanaloEkrano(
                kanalo = Kanalo(slug = "muzaiko", nomo = "Muzaiko", rektaElsendaSonoUrl = "https://x/live.m3u8"),
                elsendoDeponejo = PreviewElsendoDeponejo(emptyList()),
                plejŝatatajDeponejo = pPlejŝatatajDeponejo(),
                agordojDeponejo = AgordojDeponejoImpl(),
                onReen = {},
            )
        }
        waitForIdle()
        onAllNodesWithContentDescription("Redakti fonton").assertCountEquals(0)
    }
}
