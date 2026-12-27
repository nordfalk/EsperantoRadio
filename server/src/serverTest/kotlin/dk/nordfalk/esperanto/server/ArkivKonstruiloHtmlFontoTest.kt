package dk.nordfalk.esperanto.server

import com.sun.net.httpserver.HttpServer
import dk.nordfalk.esperanto.data.parser.RssParsilo
import dk.nordfalk.esperanto.domain.model.Kanalo
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Testoj de la HTML-font-kolektado ([ArkivKonstruilo.kolektuElHtmlFonto]) kontraŭ
 * loka HTTP-servilo. Ĉefa celo: la fiask-/limflagoj ([ArkivKonstruilo.KolektoRezulto]),
 * kiujn la arkiv-konta gardo en main uzas por ne kalkuli konton el nekompleta
 * arkivo (CodeRabbit, PR #271), kaj la frua halto nur kun kompleta antaŭa rulo.
 */
class ArkivKonstruiloHtmlFontoTest {

    private val servilo = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val kliento = HttpClient(CIO)
    private val parsilo = RssParsilo()
    private val privata = Files.createTempDirectory("html-test-privata").toFile()
    private val publika = Files.createTempDirectory("html-test-publika").toFile()
    private val petatajListPaĝoj = mutableListOf<Int>()

    @AfterTest
    fun finu() {
        servilo.stop(0)
        kliento.close()
    }

    private fun bazo() = "http://127.0.0.1:${servilo.address.port}/listo?fonto=eo"

    private fun kanalo() = Kanalo(
        slug = "testhtml",
        nomo = "Test HTML",
        htmlFontoUrl = bazo(),
    )

    /** List-paĝo kun la donitaj artikoloj (id al titolo); dato ĉiam 5.1.2026. */
    private fun listPaĝo(vararg eroj: Pair<Int, String>): String {
        val li = eroj.joinToString("\n") { (id, titolo) ->
            "<li><h3><a href=\"/artikolo?kartikel_id=$id\">$titolo</a></h3>" +
                "<p class=\"subject\">Priskribo $id</p>" +
                "<p class=\"datecomments\">5.1.2026</p></li>"
        }
        return "<html><body><ul>$li</ul></body></html>"
    }

    private fun artikolo(id: Int) =
        "<html><body><audio src=\"https://audio.example.com/ep$id.mp3\"></audio></body></html>"

    /** Minimuma arkiva fluo kun unu ero (guid = testhtml:101), kiel FluSkribilo skribus. */
    private fun arkivaRss() = """
        <?xml version="1.0" encoding="UTF-8"?>
        <rss version="2.0">
          <channel>
            <title>Test HTML</title>
            <item>
              <title>Malnova elsendo</title>
              <guid>testhtml:101</guid>
              <pubDate>Mon, 05 Jan 2026 10:00:00 GMT</pubDate>
              <enclosure url="https://audio.example.com/ep101.mp3" type="audio/mpeg" length="1"/>
            </item>
          </channel>
        </rss>
    """.trimIndent()

    private fun ekiguServilon(
        listPaĝoj: Map<Int, String>,
        artikoloj: Map<Int, String>,
        listStatusoj: Map<Int, Int> = emptyMap(),
        artikolStatusoj: Map<Int, Int> = emptyMap(),
    ) {
        servilo.createContext("/listo") { interŝanĝo ->
            val q = interŝanĝo.requestURI.rawQuery.orEmpty()
            val n = Regex("pPAGE=(\\d+)").find(q)?.groupValues?.get(1)?.toIntOrNull() ?: 1
            petatajListPaĝoj.add(n)
            val korpo = listPaĝoj[n] ?: "<html><body></body></html>"
            val bitokoj = korpo.toByteArray()
            interŝanĝo.sendResponseHeaders(listStatusoj[n] ?: 200, bitokoj.size.toLong())
            interŝanĝo.responseBody.use { it.write(bitokoj) }
        }
        servilo.createContext("/artikolo") { interŝanĝo ->
            val q = interŝanĝo.requestURI.rawQuery.orEmpty()
            val id = Regex("kartikel_id=(\\d+)").find(q)?.groupValues?.get(1)?.toIntOrNull()
            val korpo = artikoloj[id] ?: "<html><body>neniu mp3</body></html>"
            val bitokoj = korpo.toByteArray()
            interŝanĝo.sendResponseHeaders(artikolStatusoj[id] ?: 200, bitokoj.size.toLong())
            interŝanĝo.responseBody.use { it.write(bitokoj) }
        }
        servilo.start()
    }

    @Test
    fun htmlKolektoSukcesaRestasKompleta() = runBlocking {
        // Paĝo 1 listigas du artikolojn, paĝo 2 estas malplena → natura fino.
        ekiguServilon(
            listPaĝoj = mapOf(1 to listPaĝo(101 to "Unua", 102 to "Dua")),
            artikoloj = mapOf(101 to artikolo(101), 102 to artikolo(102)),
        )

        val rezulto = ArkivKonstruilo.kolektuElHtmlFonto(
            kanalo(), parsilo, kliento, uzuKaŝon = false,
            privata = privata, publika = publika,
        )

        assertEquals(2, rezulto.elsendoj.size)
        assertTrue(rezulto.kompleta)
        assertFalse(rezulto.paĝaFiasko)
        assertFalse(rezulto.atingisPaĝlimon)
        assertEquals(listOf(1, 2), petatajListPaĝoj, "Paĝo 2 (malplena) devas esti petata — natura fino")
    }

    @Test
    fun htmlArtikolFiaskoMarkasNekompletaKolekton() = runBlocking {
        // La dua artikolo petas mortan porton (konekto rifuzita) → la kapto
        // markas paĝaFiasko; la unua artikolo daŭrigas (regulo A4).
        val mortintaHref = "http://127.0.0.1:1/morta?kartikel_id=999"
        ekiguServilon(
            listPaĝoj = mapOf(
                1 to "<html><body><ul>" +
                    "<li><h3><a href=\"/artikolo?kartikel_id=101\">Unua</a></h3>" +
                    "<p class=\"datecomments\">5.1.2026</p></li>" +
                    "<li><h3><a href=\"$mortintaHref\">Morta</a></h3>" +
                    "<p class=\"datecomments\">4.1.2026</p></li>" +
                    "</ul></body></html>",
            ),
            artikoloj = mapOf(101 to artikolo(101)),
        )

        val rezulto = ArkivKonstruilo.kolektuElHtmlFonto(
            kanalo(), parsilo, kliento, uzuKaŝon = false,
            privata = privata, publika = publika,
        )

        assertEquals(1, rezulto.elsendoj.size, "Nur la sukcesa artikolo devas esti kolektita")
        assertTrue(rezulto.paĝaFiasko, "Artikol-fiasko devas marki la kolekton nekompleta")
        assertFalse(rezulto.kompleta, "Artikol-fiasko ne estu «kompleta» — alie la arkiv-konto estus tro malgranda")
        assertFalse(rezulto.atingisPaĝlimon)
    }

    @Test
    fun htmlFruaHaltoNurKunKompletaAntaŭaRulo() = runBlocking {
        // La arkivo jam enhavas testhtml:101; la list-paĝo listigas 101 (konata)
        // kaj 102 (nova) — 101 unue, kiel plej nova.
        File(publika, "kanaloj").mkdirs()
        File(publika, "kanaloj/testhtml.xml").writeText(arkivaRss())
        ekiguServilon(
            listPaĝoj = mapOf(1 to listPaĝo(101 to "Konata", 102 to "Nova")),
            artikoloj = mapOf(102 to artikolo(102)),
        )
        val kanalo = kanalo()

        // Antaŭa rulo kompleta → frua halto ĉe la unua konata ero: paĝo 2 NE petata.
        val kunAntaŭa = ArkivKonstruilo.kolektuElHtmlFonto(
            kanalo, parsilo, kliento, uzuKaŝon = false,
            antaŭeKompleta = true, privata = privata, publika = publika,
        )
        assertEquals(listOf(1), petatajListPaĝoj, "Kun kompleta antaŭa rulo la frua halto devas okazi")
        assertEquals(1, kunAntaŭa.elsendoj.size, "Nur la arkiva ero restas")
        assertTrue(kunAntaŭa.kompleta)

        // Antaŭa rulo NE kompleta → nenia frua halto: paĝo 2 petata, la nova ero kolektita.
        petatajListPaĝoj.clear()
        val senAntaŭa = ArkivKonstruilo.kolektuElHtmlFonto(
            kanalo, parsilo, kliento, uzuKaŝon = false,
            antaŭeKompleta = false, privata = privata, publika = publika,
        )
        assertEquals(listOf(1, 2), petatajListPaĝoj, "Sen kompleta antaŭa rulo la kolekto devas daŭrigi")
        assertEquals(2, senAntaŭa.elsendoj.size, "Arkiva 101 + nova 102")
    }

    @Test
    fun htmlListpaĝoHttpEraroNeEstuNaturaFino() = runBlocking {
        // HTTP 500 ĉe list-paĝo ne estu traktata kiel malplena paĝo (natura fino):
        // la escepto propagas al main, kiu markas la kanal-on erara — neniu
        // arkiv-konto el parta kolekto (CodeRabbit, PR #271).
        ekiguServilon(
            listPaĝoj = mapOf(1 to listPaĝo(101 to "Unua")),
            artikoloj = mapOf(101 to artikolo(101)),
            listStatusoj = mapOf(1 to 500),
        )

        assertFailsWith<IllegalStateException> {
            ArkivKonstruilo.kolektuElHtmlFonto(
                kanalo(), parsilo, kliento, uzuKaŝon = false,
                privata = privata, publika = publika,
            )
        }
        Unit // JUnit4: @Test-metodo devas redoni Unit (assertFailsWith redonas la escepton)
    }

    @Test
    fun htmlArtikoloHttpEraroMarkasPaĝaFiasko() = runBlocking {
        // HTTP 500 ĉe artikol-paĝo → la kapto po artikolo markas paĝaFiasko (ne silenta
        // preterlaso kiel «neniu mp3»); la ceteraj artikoloj daŭrigas (A4).
        ekiguServilon(
            listPaĝoj = mapOf(1 to listPaĝo(101 to "Unua", 102 to "Dua")),
            artikoloj = mapOf(101 to artikolo(101), 102 to artikolo(102)),
            artikolStatusoj = mapOf(102 to 500),
        )

        val rezulto = ArkivKonstruilo.kolektuElHtmlFonto(
            kanalo(), parsilo, kliento, uzuKaŝon = false,
            privata = privata, publika = publika,
        )

        assertEquals(1, rezulto.elsendoj.size, "Nur la sukcesa artikolo")
        assertTrue(rezulto.paĝaFiasko, "Artikola HTTP-eraro devas marki paĝaFiasko")
        assertFalse(rezulto.kompleta)
    }
}
