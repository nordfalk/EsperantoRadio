package dk.nordfalk.esperanto.data.repository

import dk.nordfalk.esperanto.domain.model.Elsendo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Testoj por la novaĵ-sciiga logiko — certigo, ke la sama elsendo neniam
 * ricevas du sciigojn (2026-12-14: du samtempaj Worker-ruloj sendis ĉiun
 * novan elsendon dufoje, ekz. „Esperanta Retradio — Legado liberigas“).
 */
class NovajElsendojLogikoTest {

    private fun elsendo(id: String, fluo: String, titolo: String = id) = Elsendo(
        id = id,
        kanaloSlug = "peranto",
        titolo = titolo,
        dato = "2026-12-13",
        fluo = fluo,
    )

    @Test
    fun novajFiltriĝasLaŭId() {
        val a = elsendo("peranto:a", "https://x/a.mp3")
        val b = elsendo("peranto:b", "https://x/b.mp3")
        val novaj = NovajElsendojLogiko.filtruNovajn(listOf(a, b), setOf("peranto:a"), emptySet())
        assertEquals(listOf(b), novaj)
    }

    @Test
    fun samaElsendoDufojeEnFluoAperasUnufoje() {
        // sama fluo-URL, malsamaj id-oj (ekz. la fonto liveras la eron dufoje)
        val e1 = elsendo("peranto:id1", "https://x/legado.mp3", "Legado liberigas")
        val e2 = elsendo("peranto:id2", "https://x/legado.mp3", "Legado liberigas")
        val novaj = NovajElsendojLogiko.filtruNovajn(listOf(e1, e2), emptySet(), emptySet())
        assertEquals(1, novaj.size, "Duobla ero en la fluo rajtas aperi nur unufoje")
        assertEquals("peranto:id1", novaj.single().id)
    }

    @Test
    fun jamViditaFluoFiltriĝasAnkaŭKunNovaId() {
        // la id ŝanĝiĝis inter du ruloj, sed la fluo estas la sama
        val e = elsendo("peranto:novaId", "https://x/legado.mp3", "Legado liberigas")
        val novaj = NovajElsendojLogiko.filtruNovajn(listOf(e), emptySet(), setOf("https://x/legado.mp3"))
        assertTrue(novaj.isEmpty(), "Jam sciigita fluo ne rajtas denove aperi kiel nova")
    }

    @Test
    fun markoAntaŭSciigoSekvasDuaRuloNeVidasNovajn() {
        // simulas du sinsekvajn Worker-rulojn kun persistita stato inter ili
        val e = elsendo("peranto:id1", "https://x/legado.mp3", "Legado liberigas")
        val viditajIdoj = mutableSetOf<String>()
        val viditajFluoj = mutableSetOf<String>()

        val unua = NovajElsendojLogiko.filtruNovajn(listOf(e), viditajIdoj, viditajFluoj)
        assertEquals(1, unua.size)
        NovajElsendojLogiko.markuViditajn(unua, viditajIdoj, viditajFluoj)

        val dua = NovajElsendojLogiko.filtruNovajn(listOf(e), viditajIdoj, viditajFluoj)
        assertTrue(dua.isEmpty(), "Post marko la dua rulo ne plu rajtas sciigi pri la sama elsendo")
    }

    @Test
    fun gardiloPermesasNurUnuSamtempanRulon() {
        val gardilo = NovajElsendojGardilo()
        assertTrue(gardilo.provuEkpreni())
        assertTrue(gardilo.estasAktiva)
        assertFalse(gardilo.provuEkpreni(), "Dua samtempa rulo devas esti rifuzita")
        gardilo.lasu()
        assertFalse(gardilo.estasAktiva)
        assertTrue(gardilo.provuEkpreni(), "Post liberigo nova rulo rajtas ekpreni")
        gardilo.lasu()
    }
}
