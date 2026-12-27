package dk.nordfalk.esperanto.server

import com.sun.net.httpserver.HttpServer
import dk.nordfalk.esperanto.data.parser.RssParsilo
import dk.nordfalk.esperanto.domain.model.Kanalo
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Testoj de la paĝiga kolektado ([ArkivKonstruilo.kolektuElsendojn]) kontraŭ
 * loka HTTP-servilo (la sama modelo kiel [ArkivKonstruiloFluoTest]).
 *
 * Regresoj riparitaj en PR #253 (CodeRabbit-trovoj kaj reagoj):
 * - HTTP-erarpaĝo (ekz. 429/500, aŭ 404 KUN HTML) NE estu traktata kiel
 *   «malplena paĝo» — alie post 2 sinsekvaj la paĝigo haltus kun kompleta=true;
 * - la atendata fino de WordPress (HTTP 404 KUN valida malplena RSS) ja estu
 *   akceptata kiel normala paĝo, alie ĉiu kolekto markiĝus nekompleta;
 * - kaŝa reĝimo (`--kaŝo`) konservu la antaŭan kompleta-valoron kaj ne paĝigu
 *   (la kaŝo enhavas nur la unuan paĝon).
 */
class ArkivKonstruiloPaginacioTest {

    private val servilo = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val kliento = HttpClient(CIO) { install(HttpTimeout) }
    private val privata = Files.createTempDirectory("arkiv-test-privata").toFile()
    private val publika = Files.createTempDirectory("arkiv-test-publika").toFile()
    private val parsilo = RssParsilo()
    /** Paĝ-numeroj efektive petataj dum la testo (por aserti fruan halton). */
    private val petatajPaĝoj = mutableListOf<Int>()

    @AfterTest
    fun fermu() {
        servilo.stop(0)
        kliento.close()
        privata.deleteRecursively()
        publika.deleteRecursively()
    }

    /** RSS-fluo kun la donitaj eroj (ĉiu: titolo, guid, pubDate). */
    private fun rss(vararg eroj: Triple<String, String, String>): String {
        val itemoj = eroj.joinToString("\n") { (titolo, guid, dato) ->
            """
            <item>
              <title>$titolo</title>
              <guid>$guid</guid>
              <pubDate>$dato</pubDate>
              <enclosure url="https://ekzemplo.com/$guid.mp3" type="audio/mpeg"/>
            </item>
            """.trimIndent()
        }
        return """<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0"><channel><title>Testo</title>
$itemoj
</channel></rss>"""
    }

    private val ER1 = Triple("El unu", "https://ekzemplo.com/1", "Mon, 15 Jan 2024 12:00:00 +0000")
    private val ER2 = Triple("El du", "https://ekzemplo.com/2", "Mon, 08 Jan 2024 12:00:00 +0000")
    private val ER3 = Triple("El tri", "https://ekzemplo.com/3", "Mon, 01 Jan 2024 12:00:00 +0000")
    private val ER4 = Triple("El kvar", "https://ekzemplo.com/4", "Mon, 25 Dec 2023 12:00:00 +0000")

    /** Arkiva fluo kiel la konstruilo mem skribus ĝin: la guid estas la FINA ID
     *  (kun `slug:`-prefikso, vidu [RssParsilo.konstruuId]) — alie la konataj-ID-oj
     *  ne kongruus kun freŝe parsitaj eroj. */
    private fun arkivaRss(vararg eroj: Triple<String, String, String>): String =
        rss(*eroj).replace("<guid>https://ekzemplo.com/", "<guid>testkanalo:https://ekzemplo.com/")

    /** Servas /feed/?paged=N laŭ la donita mapo; mankanta N → 200 malplena fluo. */
    private fun ekiguServilon(paĝoj: Map<Int, Pair<Int, String>>) {
        servilo.createContext("/feed/") { interŝanĝo ->
            val n = interŝanĝo.requestURI.rawQuery
                ?.removePrefix("paged=")?.toIntOrNull() ?: 1
            val (statuso, korpo) = paĝoj[n] ?: (200 to rss())
            val bitokoj = korpo.toByteArray()
            interŝanĝo.sendResponseHeaders(statuso, bitokoj.size.toLong())
            interŝanĝo.responseBody.use { it.write(bitokoj) }
        }
        servilo.start()
    }

    private fun kanalo(bazo: String) = Kanalo(
        slug = "testkanalo",
        nomo = "Testkanalo",
        podkastaRssUrl = "$bazo/feed/?paged=1",
        paginacio = "$bazo/feed/?paged=%d",
        maksPaĝoj = 5,
    )

    /** Kanalo por rel="next"-paĝigo: NENIU `paginacio`-agordo, nur la fluo mem. */
    private fun relNextKanalo(bazo: String) = Kanalo(
        slug = "testkanalo",
        nomo = "Testkanalo",
        podkastaRssUrl = "$bazo/feed/1",
        maksPaĝoj = 5,
    )

    /**
     * Servas /feed/N laŭ la donita mapo; ĉiu sukcesa paĝo N < [lastaPaĝo] portas
     * `atom:link rel="next"` al /feed/N+1 (la lasta paĝo ne). Mankanta N → 200
     * malplena fluo. Ĉiu peto registriĝas en [petatajPaĝoj].
     */
    private fun ekiguRelNextServilon(paĝoj: Map<Int, Pair<Int, String>>, lastaPaĝo: Int) {
        servilo.createContext("/feed/") { interŝanĝo ->
            val n = interŝanĝo.requestURI.path.removePrefix("/feed/").toIntOrNull() ?: 1
            petatajPaĝoj.add(n)
            val (statuso, korpo) = paĝoj[n] ?: (200 to rss())
            val teksto = if (statuso == 200 && n < lastaPaĝo) {
                korpo.replace(
                    "<rss version=\"2.0\">",
                    "<rss version=\"2.0\" xmlns:atom=\"http://www.w3.org/2005/Atom\">",
                ).replace(
                    "</channel>",
                    "<atom:link rel=\"next\" href=\"http://127.0.0.1:${servilo.address.port}/feed/${n + 1}\"/></channel>",
                )
            } else korpo
            val bitokoj = teksto.toByteArray()
            interŝanĝo.sendResponseHeaders(statuso, bitokoj.size.toLong())
            interŝanĝo.responseBody.use { it.write(bitokoj) }
        }
        servilo.start()
    }

    @Test
    fun httpErarpaĝoHaltigasKunNekompletaKolekto() = runBlocking {
        // Paĝoj 1–2 sukcesas, paĝo 3 redonas HTTP 500 (erarpaĝo SEN <item>).
        // Malnova konduto: la erarpaĝo estus «malplena paĝo» → post paĝo 4
        // (ankaŭ 500) halto kun kompleta=true. Nova: tuj paĝa fiasko → false.
        ekiguServilon(mapOf(
            1 to (200 to rss(ER1, ER2)),
            2 to (200 to rss(ER3, ER4)),
            3 to (500 to "<html>Internacia servila eraro</html>"),
            4 to (500 to "<html>Internacia servila eraro</html>"),
        ))
        val bazo = "http://127.0.0.1:${servilo.address.port}"

        val (elsendoj, kompleta) = ArkivKonstruilo.kolektuElsendojn(
            kanalo(bazo), parsilo, kliento,
            uzuKaŝon = false, antaŭeKompleta = false,
            privata = privata, publika = publika,
        )

        assertEquals(4, elsendoj.size, "La eroj de paĝoj 1–2 devas esti kolektitaj")
        assertFalse(kompleta, "Paĝa HTTP-fiasko devas marki la kolekton nekompleta")
    }

    @Test
    fun kaŝaReĝimoKonservasAntaŭanKompletanValoron() = runBlocking {
        // La kaŝo enhavas nur la unuan paĝon; la URL-oj montras al fermita
        // pordo (127.0.0.1:1) — se io provus reton, la testo fiaskus.
        File(privata, "kaŝo").mkdirs()
        File(privata, "kaŝo/testkanalo.xml").writeText(rss(ER1, ER2))
        val kanalo = kanalo("http://127.0.0.1:1")

        val (elsendoj1, kompleta1) = ArkivKonstruilo.kolektuElsendojn(
            kanalo, parsilo, kliento,
            uzuKaŝon = true, antaŭeKompleta = false,
            privata = privata, publika = publika,
        )
        assertEquals(2, elsendoj1.size, "La kaŝaj eroj devas esti kolektitaj")
        assertFalse(kompleta1, "Kaŝa reĝimo ne rajtas deklari kompletan el paĝon-1-kaŝo")

        val (elsendoj2, kompleta2) = ArkivKonstruilo.kolektuElsendojn(
            kanalo, parsilo, kliento,
            uzuKaŝon = true, antaŭeKompleta = true,
            privata = privata, publika = publika,
        )
        assertEquals(2, elsendoj2.size)
        assertTrue(kompleta2, "Jam kompleta valoro devas resti kompleta")
    }

    @Test
    fun atendataFinoPer404KunValidaRssRestasKompleta() = runBlocking {
        // WordPress redonas HTTP 404 KUN valida malplena RSS post la lasta paĝo
        // (kontrolita ĉe melburno.org.au, paĝoj 23+). Tio estas la atendata
        // fino — ne fiasko — do la kolekto restu kompleta.
        ekiguServilon(mapOf(
            1 to (200 to rss(ER1, ER2)),
            2 to (200 to rss(ER3, ER4)),
            3 to (404 to rss()),
            4 to (404 to rss()),
        ))
        val bazo = "http://127.0.0.1:${servilo.address.port}"

        val rezulto = ArkivKonstruilo.kolektuElsendojn(
            kanalo(bazo), parsilo, kliento,
            uzuKaŝon = false, antaŭeKompleta = false,
            privata = privata, publika = publika,
        )

        assertEquals(4, rezulto.elsendoj.size)
        assertTrue(rezulto.kompleta, "404 kun valida malplena RSS estas la atendata fino")
        assertFalse(rezulto.paĝaFiasko)
    }

    @Test
    fun vera404KunHtmlMezeDeKolektoHaltigasNekompetan() = runBlocking {
        // 404 KUN HTML-erarpaĝo meze de la kolekto estas vera fiasko — ne
        // konfuzebla kun la atendata fino (404 + valida RSS).
        ekiguServilon(mapOf(
            1 to (200 to rss(ER1, ER2)),
            2 to (200 to rss(ER3, ER4)),
            3 to (404 to "<html><body>Ne trovita</body></html>"),
            4 to (404 to "<html><body>Ne trovita</body></html>"),
        ))
        val bazo = "http://127.0.0.1:${servilo.address.port}"

        val rezulto = ArkivKonstruilo.kolektuElsendojn(
            kanalo(bazo), parsilo, kliento,
            uzuKaŝon = false, antaŭeKompleta = false,
            privata = privata, publika = publika,
        )

        assertEquals(4, rezulto.elsendoj.size, "La eroj de paĝoj 1–2 devas esti kolektitaj")
        assertFalse(rezulto.kompleta, "Vera 404 kun HTML devas marki la kolekton nekompleta")
        assertTrue(rezulto.paĝaFiasko)
    }

    @Test
    fun sukcesaPaĝigoRestasKompletaĜisVeraFino() = runBlocking {
        // Paĝoj 1–2 kun eroj, paĝoj 3–4 malplenaj (200) → vera fino post
        // 2 sinsekvaj malplenaj paĝoj, kompleta=true.
        ekiguServilon(mapOf(
            1 to (200 to rss(ER1, ER2)),
            2 to (200 to rss(ER3, ER4)),
            3 to (200 to rss()),
            4 to (200 to rss()),
        ))
        val bazo = "http://127.0.0.1:${servilo.address.port}"

        val (elsendoj, kompleta) = ArkivKonstruilo.kolektuElsendojn(
            kanalo(bazo), parsilo, kliento,
            uzuKaŝon = false, antaŭeKompleta = false,
            privata = privata, publika = publika,
        )

        assertEquals(4, elsendoj.size)
        assertTrue(kompleta, "Sukcesa kolekto ĝis la vera fino devas esti kompleta")
    }

    @Test
    fun relNextPaĝaFiaskoMarkasNekompleta() = runBlocking {
        // rel="next"-fluo SEN `paginacio`-agordo: paĝo 1 sukcesas, paĝo 2 redonas
        // HTTP 500. Antaŭ la riparo (PR #260, CodeRabbit-trovo) la kompleta-flago
        // estus true por rel="next"-fluoj eĉ post paĝa fiasko.
        ekiguRelNextServilon(mapOf(
            1 to (200 to rss(ER1, ER2)),
            2 to (500 to "<html>Internacia servila eraro</html>"),
        ), lastaPaĝo = 3)
        val bazo = "http://127.0.0.1:${servilo.address.port}"

        val rezulto = ArkivKonstruilo.kolektuElsendojn(
            relNextKanalo(bazo), parsilo, kliento,
            uzuKaŝon = false, antaŭeKompleta = false,
            privata = privata, publika = publika,
        )

        assertEquals(2, rezulto.elsendoj.size, "La eroj de paĝo 1 devas esti kolektitaj")
        assertFalse(rezulto.kompleta, "Paĝa fiasko ĉe rel=\"next\" devas marki la kolekton nekompleta")
        assertTrue(rezulto.paĝaFiasko)
    }

    @Test
    fun relNextPostFiaskoSekvaKuroDaŭrigasPaĝigon() = runBlocking {
        // Simulas la sekvon de paĝa fiasko: la arkivo enhavas nur la erojn de
        // paĝo 1 kaj la marko estas false (antaŭeKompleta=false). Antaŭ la riparo
        // la kuro frue haltus ĉe paĝo 1 (ĉiuj ĝiaj eroj jam konataj) kaj la parta
        // arkivo restus porĉiame «kompleta»; nun ĝi daŭrigas kaj kolektas paĝon 2.
        File(publika, "kanaloj").mkdirs()
        File(publika, "kanaloj/testkanalo.xml").writeText(arkivaRss(ER1, ER2))
        ekiguRelNextServilon(mapOf(
            1 to (200 to rss(ER1, ER2)),
            2 to (200 to rss(ER3, ER4)),
        ), lastaPaĝo = 2)
        val bazo = "http://127.0.0.1:${servilo.address.port}"

        val rezulto = ArkivKonstruilo.kolektuElsendojn(
            relNextKanalo(bazo), parsilo, kliento,
            uzuKaŝon = false, antaŭeKompleta = false,
            privata = privata, publika = publika,
        )

        assertEquals(listOf(1, 2), petatajPaĝoj, "La kuro devas peti ankaŭ paĝon 2")
        assertEquals(4, rezulto.elsendoj.size, "Malnovaj + novaj eroj devas kunfandiĝi")
        assertTrue(rezulto.kompleta, "Sukcesa plena pasi denove markas la kolekton kompleta")
    }

    @Test
    fun relNextKunAntaŭaKompletecoHaltasFrueĈeKonataPaĝo() = runBlocking {
        // Regres-gardilo: kun antaŭeKompleta=true la frua halto devas funkcii kiel
        // antaŭe — alie ĉiu nokta rulo paĝigus la tutan fluon.
        File(publika, "kanaloj").mkdirs()
        File(publika, "kanaloj/testkanalo.xml").writeText(arkivaRss(ER1, ER2, ER3, ER4))
        ekiguRelNextServilon(mapOf(
            1 to (200 to rss(ER1, ER2)),
            2 to (200 to rss(ER3, ER4)),
        ), lastaPaĝo = 2)
        val bazo = "http://127.0.0.1:${servilo.address.port}"

        val rezulto = ArkivKonstruilo.kolektuElsendojn(
            relNextKanalo(bazo), parsilo, kliento,
            uzuKaŝon = false, antaŭeKompleta = true,
            privata = privata, publika = publika,
        )

        assertEquals(listOf(1), petatajPaĝoj, "Paĝo 1 plene konata → halto, paĝo 2 ne petata")
        assertEquals(4, rezulto.elsendoj.size, "La arkivaj eroj devas resti")
        assertTrue(rezulto.kompleta)
    }

    @Test
    fun paĝLimoElĉerpitaMarkasAtinguPaĝlimon() = runBlocking {
        // Ĉiuj 5 paĝoj (la limo) portas erojn kaj neniu estas malplena — la ciklo
        // finas pro paĝoj >= maksPaĝoj, ne pro natura fino. Ĉe freŝa arkivo la
        // listo tiam estus nekompleta → la flago devas esti true (la arkiv-konto
        // ne rajtas esti kalkulita el tia kolekto).
        ekiguServilon(mapOf(
            1 to (200 to rss(ER1, ER2)),
            2 to (200 to rss(ER3, ER4)),
            3 to (200 to rss(ER1, ER2)),
            4 to (200 to rss(ER3, ER4)),
            5 to (200 to rss(ER1, ER2)),
        ))
        val bazo = "http://127.0.0.1:${servilo.address.port}"

        val rezulto = ArkivKonstruilo.kolektuElsendojn(
            kanalo(bazo), parsilo, kliento,
            uzuKaŝon = false, antaŭeKompleta = false,
            privata = privata, publika = publika,
        )

        assertTrue(rezulto.atingisPaĝlimon, "Paĝ-lima elĉerpo devas esti markita")
        assertFalse(rezulto.kompleta, "Paĝ-lima elĉerpo NE estu «kompleta» — alie la sekva rulo frue haltus kaj publikigus konton el nekompleta arkivo (CodeRabbit, PR #271)")
        assertFalse(rezulto.paĝaFiasko)
        // La paĝoj ripetas la samajn 4 guid-ojn → post forigo de duplikatoj restas 4 eroj
        assertEquals(4, rezulto.elsendoj.size)
    }

    @Test
    fun naturaFinoEneDeLaLimoNeMarkasPaĝlimon() = runBlocking {
        // Paĝoj 1–2 portas erojn, paĝoj 3–4 malplenas (mane → 200 malplena fluo):
        // post 2 sinsekvaj malplenaj la kolekto finas NATURE ene de la limo.
        ekiguServilon(mapOf(
            1 to (200 to rss(ER1, ER2)),
            2 to (200 to rss(ER3, ER4)),
        ))
        val bazo = "http://127.0.0.1:${servilo.address.port}"

        val rezulto = ArkivKonstruilo.kolektuElsendojn(
            kanalo(bazo), parsilo, kliento,
            uzuKaŝon = false, antaŭeKompleta = false,
            privata = privata, publika = publika,
        )

        assertFalse(rezulto.atingisPaĝlimon, "Natura fino ene de la limo ne estu markita")
        assertTrue(rezulto.kompleta)
        assertEquals(4, rezulto.elsendoj.size)
    }

    @Test
    fun relNextPaĝLimoElĉerpitaMarkasAtinguPaĝlimon() = runBlocking {
        // rel="next"-fluo kun next-ligilo sur ĉiu paĝo (lastaPaĝo = 99): la ciklo
        // atingas la limon de 5 paĝoj kun ankoraŭ konata sekva paĝo.
        ekiguRelNextServilon(mapOf(
            1 to (200 to rss(ER1, ER2)),
            2 to (200 to rss(ER3, ER4)),
            3 to (200 to rss(ER1, ER2)),
            4 to (200 to rss(ER3, ER4)),
            5 to (200 to rss(ER1, ER2)),
        ), lastaPaĝo = 99)
        val bazo = "http://127.0.0.1:${servilo.address.port}"

        val rezulto = ArkivKonstruilo.kolektuElsendojn(
            relNextKanalo(bazo), parsilo, kliento,
            uzuKaŝon = false, antaŭeKompleta = false,
            privata = privata, publika = publika,
        )

        assertTrue(rezulto.atingisPaĝlimon, "rel=next ĉe la paĝ-limo devas esti markita")
        assertFalse(rezulto.kompleta, "Ankaŭ ĉe rel=next paĝ-lima elĉerpo ne estu «kompleta» (CodeRabbit, PR #271)")
        assertEquals(listOf(1, 2, 3, 4, 5), petatajPaĝoj)
    }
}
