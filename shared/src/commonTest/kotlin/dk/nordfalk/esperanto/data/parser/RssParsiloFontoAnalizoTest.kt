package dk.nordfalk.esperanto.data.parser

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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

    @Test
    fun analizuFluonKontrolasLaRadikonNeSubĉenon() = runTest {
        // „<rss“ ene de HTML-komento NE sufiĉas — la radika elemento devas esti rss/feed/RDF
        // (antaŭe la subĉena kontrolo akceptus tian tekston kaj redonus 0 elsendojn)
        assertFailsWith<IllegalArgumentException> {
            parsilo.analizuFluon("<html><!-- <rss version=\"2.0\"> --><body>reklameto</body></html>", "https://ekzemplo.org/feed")
        }
    }

    @Test
    fun analizuFluonNePrimasKanalajnKampojnElLaEroj() = runTest {
        // Kanalo SEN propra priskribo/emblemo: la analizo ne rajtas preni la
        // priskribon/itunes:image de la UNUA ero kiel kanalan proponon
        val fluo = """
            <?xml version="1.0"?>
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
              <channel>
                <title>Kanalo</title>
                <link>https://ekzemplo.org</link>
                <item>
                  <title>Ero 1</title>
                  <description>priskribo de la ero mem</description>
                  <itunes:image href="https://ekzemplo.org/ero.jpg"/>
                  <pubDate>Mon, 01 Dec 2026 10:00:00 +0000</pubDate>
                  <enclosure url="https://ekzemplo.org/ero.mp3" type="audio/mpeg" length="123"/>
                </item>
              </channel>
            </rss>
        """.trimIndent()
        val analizo = parsilo.analizuFluon(fluo, "https://ekzemplo.org/feed")
        assertEquals("Kanalo", analizo.titolo)
        assertEquals("https://ekzemplo.org", analizo.retejoUrl)
        assertNull(analizo.priskribo, "la priskribo de la ero ne iĝu kanala priskribo")
        assertNull(analizo.emblemoUrl, "la itunes:image de la ero ne iĝu kanala emblemo")
        assertEquals(1, analizo.elsendoj.size)
    }

    @Test
    fun analizuFluonElektasAtomLigilonLaŭRel() = runTest {
        // Atom: pluraj <link> — elektu rel="alternate" (aŭ sen rel), ne rel="self" (la fluo mem)
        val fluo = """
            <?xml version="1.0"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>Atoma kanalo</title>
              <link rel="self" href="https://ekzemplo.org/feed.atom"/>
              <link rel="alternate" href="https://ekzemplo.org/"/>
              <entry>
                <title>E</title><id>e1</id>
                <updated>2026-12-01T10:00:00Z</updated>
                <link rel="enclosure" type="audio/mpeg" href="https://ekzemplo.org/e.mp3"/>
              </entry>
            </feed>
        """.trimIndent()
        val analizo = parsilo.analizuFluon(fluo, "https://ekzemplo.org/feed.atom")
        assertEquals("Atoma kanalo", analizo.titolo)
        assertEquals("https://ekzemplo.org/", analizo.retejoUrl, "retejo devas esti la alternate-ligilo, ne la self-fluo")
    }
}
