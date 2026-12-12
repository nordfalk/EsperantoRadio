package dk.nordfalk.esperanto.data.parser

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * Testoj por [RssParsilo.analizuFluon] — la analizilo uzata en la fonto-redaktilo
 * por proponi nomon, priskribon, emblemon, retejon kaj retpoŝton el la fluo.
 *
 * Fiksaĵo: reala elŝuto de `https://prestocast.com/bonapineo/feed` (21 eroj,
 * itunes-metadatumoj) — la fluo mem NE estas kanalo de la apo (nur test-fiksaĵo).
 */
class RssParsiloFontoAnalizoTest {

    private val parsilo = RssParsilo()

    private fun leguFiksaĵon(nomo: String): String {
        val fluo = Thread.currentThread().contextClassLoader
            ?.getResourceAsStream("feeds/$nomo")
            ?: error("Fiksaĵo $nomo ne trovita")
        return fluo.bufferedReader().use { it.readText() }
    }

    @Test
    fun analizuFluonElprenasKanalajnMetadatumojnElPrestocast() = runTest {
        val fluo = leguFiksaĵon("bonapineo_feed.xml")
        val analizo = parsilo.analizuFluon(fluo, "https://prestocast.com/bonapineo/feed")

        // Kanalaj proponoj el <channel>: titolo, priskribo, itunes:image, link, itunes:owner/email
        assertEquals("Minuto en Esperanto", analizo.titolo)
        assertNotNull(analizo.priskribo)
        assertTrue(analizo.priskribo!!.contains("Minuto en Esperanto"))
        assertEquals(
            "https://prestocast.com/media/covers/575567bb-e364-4aed-bfe1-451655bcdb12.jpg?v=1774813242",
            analizo.emblemoUrl
        )
        assertEquals("https://prestocast.com/bonapineo", analizo.retejoUrl)
        assertEquals("bonapineo@gmail.com", analizo.retpoŝto)
    }

    @Test
    fun analizuFluonPlenigasLaElsendojnPorLaInfo() = runTest {
        val fluo = leguFiksaĵon("bonapineo_feed.xml")
        val analizo = parsilo.analizuFluon(fluo, "https://prestocast.com/bonapineo/feed")

        // Ĉiuj 21 eroj havas enclosure + pubDate → 21 ludeblaj elsendoj
        assertEquals(21, analizo.elsendoj.size)
        val unua = analizo.elsendoj.first()
        assertTrue(unua.fluo.startsWith("https://"), "fluo: ${unua.fluo}")
        assertTrue(unua.dato.matches(Regex("\\d{4}-\\d{2}-\\d{2}")), "dato: ${unua.dato}")
        // La lasta elsendo (laŭ dato) estas la unua ero de la fluo (plej freŝa)
        val lasta = analizo.lastaElsendo
        assertNotNull(lasta)
        assertEquals("2026-12-10", lasta!!.dato)
        assertEquals("21. Esperanto kaj Vikipedio", lasta.titolo)
        // La provizora kanalo ricevis la RSS-URL-on (por relativaj URL-oj) kaj la slug-on
        assertEquals("fonto-analizo", unua.kanaloSlug)
        assertTrue(unua.id.startsWith("fonto-analizo:"), "id: ${unua.id}")
    }

    @Test
    fun analizuFluonRifuzasNeFluon() = runTest {
        // HTML-erarpaĝo (kaptiva portalo) kun HTTP 200 ne estas akceptata kiel fluo
        assertFailsWith<IllegalArgumentException> {
            parsilo.analizuFluon("<html><head><title>Hotspot</title></head><body>Bonvenon</body></html>", "https://ekzemplo.org/feed")
        }
    }
}
