package dk.nordfalk.esperanto.data.repository

import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.leguFiksaĵon
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.expectSuccess
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Plena arkivo (`<slug>_plena.xml`, PR #231): la limigita publika fluo `<slug>.xml`
 * portas markilon (`atom:link title="Plena arkivo"`) kiam la arkivo havas pli ol
 * 100 elsendojn. La deponejo devas:
 * 1. registri la URL-on de la plena arkivo el la markilo ([plenaArkivoUrloj]),
 * 2. ŝargi kaj kunfandi ĝin per [ElsendoDeponejoImpl.ŝarguPlenanArkivon] — la plena
 *    arkivo venkas ĉe konflikto, la jam konataj aldonas novajn ID-ojn,
 * 3. marki la kanalon kiel «plena aktiva» — la sekvaj refreŝigoj elŝutas
 *    `_plena.xml` anstataŭ la limigita `<slug>.xml`,
 * 4. tolerati fiaskon de la plena elŝuto (regulo A4: logw, malnova listo restas).
 */
class ElsendoDeponejoPlenaArkivoTest {

    private val arkivoBazo = "https://javabog.dk/esperanto-radio/kanaloj/"
    private val limigitaUrl = arkivoBazo + "testa.xml"
    private val plenaUrl = arkivoBazo + "testa_plena.xml"

    // Sen originala fluo — nur la arkiva datumvojo (pli simplaj asertoj)
    private val kanalo = Kanalo(slug = "testa", nomo = "Testa")

    /** La limigita fluo: nur ero A + la markilo pri la plena arkivo. */
    private fun limigitaFluo(kunMarkilo: Boolean = true) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <rss version="2.0" xmlns:atom="http://www.w3.org/2005/Atom" xml:lang="eo">
          <channel><title>Testa</title><link>https://fonto.example/</link>
            ${if (kunMarkilo) """<atom:link rel="alternate" type="application/rss+xml" title="Plena arkivo" href="$plenaUrl"/>""" else ""}
            <item><title>Arkiva ero A</title><guid>testa:https://fonto.example/a</guid>
              <pubDate>Wed, 18 Nov 2026 12:00:00 +0000</pubDate>
              <description><![CDATA[Limigita priskribo de A]]></description>
              <enclosure url="https://fonto.example/a.mp3" type="audio/mpeg"/></item>
          </channel></rss>
    """.trimIndent()

    /** La plena arkivo: A (riĉa priskribo) + la pli malnovaj B kaj C. */
    private val plenaFluo = """
        <?xml version="1.0" encoding="UTF-8"?>
        <rss version="2.0" xml:lang="eo">
          <channel><title>Testa</title><link>https://fonto.example/</link>
            <item><title>Arkiva ero A</title><guid>testa:https://fonto.example/a</guid>
              <pubDate>Wed, 18 Nov 2026 12:00:00 +0000</pubDate>
              <description><![CDATA[Plena priskribo de A kun AI-rezumo]]></description>
              <enclosure url="https://fonto.example/a.mp3" type="audio/mpeg"/></item>
            <item><title>Arkiva ero B</title><guid>testa:https://fonto.example/b</guid>
              <pubDate>Fri, 13 Nov 2026 12:00:00 +0000</pubDate>
              <description><![CDATA[Priskribo de B]]></description>
              <enclosure url="https://fonto.example/b.mp3" type="audio/mpeg"/></item>
            <item><title>Arkiva ero C</title><guid>testa:https://fonto.example/c</guid>
              <pubDate>Mon, 09 Nov 2026 12:00:00 +0000</pubDate>
              <description><![CDATA[Priskribo de C]]></description>
              <enclosure url="https://fonto.example/c.mp3" type="audio/mpeg"/></item>
          </channel></rss>
    """.trimIndent()

    // Ne skribu al la vera uzanta kaŝo dum la testoj (PR #89)
    private val malnovaBazo = dosierKaŝoBazo
    private val provizora: File = File.createTempFile("esperantoradio-plena-test", "").let { f ->
        f.delete()
        File(f.absolutePath + ".dir").apply { mkdirs() }
    }

    init {
        dosierKaŝoBazo = provizora.absolutePath
    }

    @AfterTest
    fun purigu() {
        dosierKaŝoBazo = malnovaBazo
        provizora.deleteRecursively()
    }

    private fun deponejo(kondiĉoj: Map<String, Pair<HttpStatusCode, String>>): Pair<ElsendoDeponejoImpl, MockEngine> {
        val motoro = MockEngine { peto ->
            val kond = kondiĉoj[peto.url.toString()]
                ?: throw IllegalStateException("Neatendita URL: ${peto.url}")
            if (kond.first.isSuccess()) respond(kond.second, kond.first)
            else respond("eraro", kond.first)
        }
        return ElsendoDeponejoImpl(
            HttpClient(motoro) { expectSuccess = true },
            arkivoBazoUrl = arkivoBazo,
        ) to motoro
    }

    @Test
    fun limigitaFluoKunMarkiloRegistrigasPlenanArkivon() = runTest {
        val (deponejo, _) = deponejo(mapOf(limigitaUrl to (HttpStatusCode.OK to limigitaFluo())))

        deponejo.ŝargiElsendojn(kanalo, fortoRefresigi = true)

        assertEquals(plenaUrl, deponejo.plenaArkivoUrloj.value["testa"])
        assertTrue(deponejo.plenaAktivajKanaloj.value.isEmpty(), "Nenio ankoraŭ aktivigita")
    }

    @Test
    fun fluoSenMarkiloNeRegistrigasPlenanArkivon() = runTest {
        val (deponejo, _) = deponejo(mapOf(limigitaUrl to (HttpStatusCode.OK to limigitaFluo(kunMarkilo = false))))

        deponejo.ŝargiElsendojn(kanalo, fortoRefresigi = true)

        assertTrue(deponejo.plenaArkivoUrloj.value.isEmpty())
    }

    @Test
    fun markiloVersioKreskasKajMalaperasPostLimigitaDecido() = runTest {
        // El commonTest movita ĉi tien (2026-12-31): ĝi skribas diskkaŝon, kaj nur en
        // desktopTest [dosierKaŝoBazo] estas direktata al provizora dosierujo.
        var respondo = leguFiksaĵon("testkanalo-markilo.xml")
        val motoro = MockEngine { peto ->
            respond(respondo, HttpStatusCode.OK)
        }
        val deponejo = ElsendoDeponejoImpl(
            HttpClient(motoro) { expectSuccess = true },
            arkivoBazoUrl = "https://arkivo.example/kanaloj/",
            uzuOriginajnFluojn = false,
        )
        val kanalo = Kanalo(slug = "testkanalo", nomo = "Testkanalo", podkastaRssUrl = "https://testkanalo.example/feed.xml")

        assertEquals(0L, deponejo.aktualaMarkiloVersio("testkanalo"))
        val ŝargitaj = deponejo.ŝargiElsendojnPorKanal(kanalo, fortoRefresigi = true)
        assertEquals(1, ŝargitaj.size)
        assertEquals(
            "https://arkivo.example/kanaloj/testkanalo_plena.xml",
            deponejo.plenaArkivoUrloj.value["testkanalo"],
            "la markilo el la limigita fluo aperas",
        )
        assertEquals(1L, deponejo.aktualaMarkiloVersio("testkanalo"), "limigita decido pliigas la version")

        // Dua rulo: la limigita fluo nun SEN markilo → la plena arkivo forviŝu, versio kreskas
        respondo = leguFiksaĵon("testkanalo-sen-markilo.xml")
        deponejo.ŝargiElsendojnPorKanal(kanalo, fortoRefresigi = true)
        assertFalse("testkanalo" in deponejo.plenaArkivoUrloj.value, "sen markilo la plena arkivo forviŝiĝas")
        assertEquals(2L, deponejo.aktualaMarkiloVersio("testkanalo"))
    }

    @Test
    fun malplenaLimigitaFluoKonservasListonKajMarkilon() = runTest {
        // La fonto komence liveras la normalan limigitan fluon kun markilo,
        // poste (dum "prizorgado") nur skeleton sen eroj kaj sen markilo.
        var respondo = limigitaFluo(kunMarkilo = true)
        val motoro = MockEngine { peto ->
            if (peto.url.toString() == limigitaUrl) respond(respondo, HttpStatusCode.OK)
            else throw IllegalStateException("Neatendita URL: ${'$'}{peto.url}")
        }
        val deponejo = ElsendoDeponejoImpl(HttpClient(motoro) { expectSuccess = true }, arkivoBazoUrl = arkivoBazo)

        val unua = deponejo.ŝargiElsendojn(kanalo, fortoRefresigi = true)
        assertEquals(1, unua.size)
        assertEquals(plenaUrl, deponejo.plenaArkivoUrloj.value["testa"])

        respondo = """<?xml version="1.0" encoding="UTF-8"?><rss version="2.0"><channel><title>Testa</title></channel></rss>"""
        val dua = deponejo.ŝargiElsendojn(kanalo, fortoRefresigi = true)

        assertEquals(unua, dua, "Malplena fluo ne rajtas anstataŭigi la kaŝitan liston")
        assertEquals(plenaUrl, deponejo.plenaArkivoUrloj.value["testa"], "Malplena fluo ne rajtas forigi la plen-arkivan markilon")
    }

    @Test
    fun plenaŜargoKunfandasAktivigasKajSekvaRefreŝigoUzasPlenan() = runTest {
        val (deponejo, motoro) = deponejo(mapOf(
            limigitaUrl to (HttpStatusCode.OK to limigitaFluo()),
            plenaUrl to (HttpStatusCode.OK to plenaFluo),
        ))

        // 1. Kutima ŝargo: nur la limigita fluo (1 ero) + markilo registrita
        val unue = deponejo.ŝargiElsendojn(kanalo, fortoRefresigi = true)
        assertEquals(1, unue.size)
        assertEquals(plenaUrl, deponejo.plenaArkivoUrloj.value["testa"])

        // 2. Plena ŝargo: A (plena priskribo venkas) + B + C = 3 elsendoj
        val plenaj = deponejo.ŝarguPlenanArkivon(kanalo)
        assertEquals(3, plenaj.size)
        assertEquals("testa:https://fonto.example/a", plenaj[0].id)
        assertTrue(plenaj[0].priskribo!!.contains("Plena priskribo de A"), plenaj[0].priskribo)
        assertEquals("testa:https://fonto.example/c", plenaj[2].id, "Plej malnova lasta")
        assertTrue("testa" in deponejo.plenaAktivajKanaloj.value, "La kanalo estas plena aktiva")

        // 3. Sekva refreŝigo elŝutas _plena.xml (ne la limigitan <slug>.xml)
        val antaŭe = motoro.requestHistory.size
        val refreŝitaj = deponejo.ŝargiElsendojn(kanalo, fortoRefresigi = true)
        assertEquals(listOf(plenaUrl), motoro.requestHistory.drop(antaŭe).map { it.url.toString() })
        assertEquals(3, refreŝitaj.size, "La plena listo restas post refreŝigo")
    }

    @Test
    fun markiloTransvivasApstartonPerJsonKaŝo() = runTest {
        // 1. Unua sesio: reta ŝargo de la limigita fluo kun markilo skribas la
        //    JSON-kaŝon (KaŝitaKanaloJson kun plenaArkivoUrl).
        val (unua, _) = deponejo(mapOf(limigitaUrl to (HttpStatusCode.OK to limigitaFluo())))
        unua.ŝargiElsendojn(kanalo, fortoRefresigi = true)
        assertEquals(plenaUrl, unua.plenaArkivoUrloj.value["testa"])

        // 2. "Apstarto": NOVA deponejo-instanco (malplena memoro), neniu reto.
        //    La markilo devas reveni el la JSON-kaŝo — alie «N+ elsendoj» kaj la
        //    butono mankus ĉe ĉiu starto.
        val (dua, _) = deponejo(emptyMap())
        val kaŝitaj = dua.leguKaŝitajnElsendojn(kanalo)
        assertEquals(1, kaŝitaj?.size)
        assertEquals(plenaUrl, dua.plenaArkivoUrloj.value["testa"], "Markilo el la JSON-kaŝo")
    }

    @Test
    fun plenaFiaskoToleratas() = runTest {
        val (deponejo, _) = deponejo(mapOf(
            limigitaUrl to (HttpStatusCode.OK to limigitaFluo()),
            plenaUrl to (HttpStatusCode.NotFound to "ne trovita"),
        ))

        val unue = deponejo.ŝargiElsendojn(kanalo, fortoRefresigi = true)
        assertEquals(1, unue.size)

        // Fiasko de la plena elŝuto: la malnova listo restas, neniu aktivigo (A4)
        val rezulto = deponejo.ŝarguPlenanArkivon(kanalo)
        assertEquals(1, rezulto.size)
        assertEquals("testa:https://fonto.example/a", rezulto[0].id)
        assertTrue(deponejo.plenaAktivajKanaloj.value.isEmpty(), "Fiasko ne aktivigu")
    }

    // === Regreso (PR #271, CodeRabbit): malfrua limigita refreŝigo kontraŭ plena ŝargo ===
    //
    // Interplektiĝo: ordinara refreŝigo jam elŝutas la LIMIGITAN fluon, kiam la
    // uzanto klakas «Ŝarĝu ĉiujn elsendojn» — la plena ŝargo finiĝas UNUE. Kiam la
    // blokita refreŝigo poste finiĝas, ĝia malnova limigita rezulto NE devas
    // anstataŭigi la plenan liston — nek en la memora kaŝo, nek en la diska kaŝo,
    // nek en la observata fluo, kiun la ekrano montras.

    @Test
    fun malfruaLimigitaRefreŝigoNeAnstataŭigasPlenanListon() = runTest {
        val refreŝigoPetoAlvenis = CompletableDeferred<Unit>()
        val liberiguRefreŝigon = CompletableDeferred<Unit>()
        val limigitajPetoj = AtomicInteger(0)
        val motoro = MockEngine { peto ->
            when (peto.url.toString()) {
                limigitaUrl -> {
                    if (limigitajPetoj.incrementAndGet() >= 2) {
                        // La dua peto estas la refreŝigo: tenu ĝin blokita, dum la
                        // plena ŝargo finiĝas unue (determinisma interplektiĝo).
                        refreŝigoPetoAlvenis.complete(Unit)
                        liberiguRefreŝigon.await()
                    }
                    respond(limigitaFluo(), HttpStatusCode.OK)
                }
                plenaUrl -> respond(plenaFluo, HttpStatusCode.OK)
                else -> throw IllegalStateException("Neatendita URL: ${peto.url}")
            }
        }
        val deponejo = ElsendoDeponejoImpl(
            HttpClient(motoro) { expectSuccess = true },
            arkivoBazoUrl = arkivoBazo,
        )

        // 1. Unua ŝargo: nur la limigita listo (1 ero) + la markilo pri _plena.xml
        val unua = deponejo.ŝargiElsendojn(kanalo, fortoRefresigi = true)
        assertEquals(1, unua.size)
        assertEquals(plenaUrl, deponejo.plenaArkivoUrloj.value["testa"])

        // 2. Ordinara refreŝigo ekas — ĝi blokiĝos ĉe la dua limigita peto
        val refreŝigo = async { deponejo.ŝargiElsendojn(kanalo, fortoRefresigi = true) }
        refreŝigoPetoAlvenis.await()

        // 3. Dum la refreŝigo blokitas, la uzanto ŝargas la plenan arkivon:
        //    ĝi finiĝas unue kaj publikigas la 3 erojn
        val plenaj = deponejo.ŝarguPlenanArkivon(kanalo)
        assertEquals(3, plenaj.size)
        assertTrue("testa" in deponejo.plenaAktivajKanaloj.value)

        // 4. La malfrua refreŝigo finiĝas: ĝia limigita rezulto (1 ero) NE
        //    anstataŭigu la plenan liston
        liberiguRefreŝigon.complete(Unit)
        val rezulto = refreŝigo.await()
        assertEquals(3, rezulto.size, "La refreŝigo redonu la aktualan plenan kaŝon")
        assertEquals(3, deponejo.getElsendojn("testa", fortoRefresigi = false).size,
            "La memora kaŝo restu plena")
        assertEquals(3, deponejo.observiElsendojn("testa").value.size,
            "La observata fluo (la ekrano) restu plena")

        // 5. Ankaŭ la diska kaŝo restu plena — «apstarto» per nova deponejo-instanco
        val (dua, _) = deponejo(emptyMap())
        assertEquals(3, dua.leguKaŝitajnElsendojn(kanalo)?.size, "La diska kaŝo restu plena")
    }

    // === 4-a CodeRabbit-recenzo (PR #271) ===

    /** Originala (ne-arkiva) fluo kun donitaj eroj; la guid NE portas la slug-prefikson. */
    private fun originalaFluo(eroIds: List<String>) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <rss version="2.0" xml:lang="eo">
          <channel><title>Testa</title><link>https://fonto.example/</link>
            ${eroIds.joinToString("\n") { id ->
        """<item><title>Ero $id</title><guid>https://fonto.example/$id</guid>
                  <pubDate>${if (id == "d") "Fri, 20 Nov 2026 12:00:00 +0000" else "Wed, 18 Nov 2026 12:00:00 +0000"}</pubDate>
                  <description><![CDATA[Priskribo de $id]]></description>
                  <enclosure url="https://fonto.example/$id.mp3" type="audio/mpeg"/></item>"""
    }}
          </channel></rss>
    """.trimIndent()

    @Test
    fun plenaŜargoKunfandasKunAktualaKaŝoDumElŝuto() = runTest {
        // Dum la (longa) plena elŝuto ordinara refreŝigo publikigas novan elsendon D
        // el la originala fluo. La plena ŝargo devas kunfandi kun TIU freŝa kaŝo
        // (ene de la publikig-ŝlosilo), ne kun la listo kaptita antaŭ la elŝuto —
        // alie D malaperus (CodeRabbit, PR #271).
        val originalaUrl = "https://fonto.example/originala.rss"
        val kanaloKunOriginalo = Kanalo(slug = "testa", nomo = "Testa", podkastaRssUrl = originalaUrl)
        val pordo = CompletableDeferred<Unit>()
        val plenaPetoAlvenis = CompletableDeferred<Unit>()
        val originalajEroj = AtomicReference(listOf("a"))
        val motoro = MockEngine { peto ->
            when (peto.url.toString()) {
                limigitaUrl -> respond(limigitaFluo(), HttpStatusCode.OK)
                plenaUrl -> {
                    plenaPetoAlvenis.complete(Unit)
                    pordo.await() // tenu la plenan elŝuton blokita
                    respond(plenaFluo, HttpStatusCode.OK)
                }
                originalaUrl -> respond(originalaFluo(originalajEroj.get()), HttpStatusCode.OK)
                else -> throw IllegalStateException("Neatendita URL: ${peto.url}")
            }
        }
        val deponejo = ElsendoDeponejoImpl(
            HttpClient(motoro) { expectSuccess = true },
            arkivoBazoUrl = arkivoBazo,
        )

        // 1. Unua ŝargo: limigita arkivo (A) + originala (A) → 1 ero; markilo registrita
        val unua = deponejo.ŝargiElsendojn(kanaloKunOriginalo, fortoRefresigi = true)
        assertEquals(1, unua.size)
        assertEquals(plenaUrl, deponejo.plenaArkivoUrloj.value["testa"])

        // 2. Plena ŝargo ekas kaj blokiĝas ĉe la elŝuto
        val plenaŜargo = async { deponejo.ŝarguPlenanArkivon(kanaloKunOriginalo) }
        plenaPetoAlvenis.await()

        // 3. Dum la plena elŝuto daŭras, ordinara refreŝigo ricevas novan eron D
        //    el la originala fluo kaj publikigas [A, D]
        originalajEroj.set(listOf("a", "d"))
        val refreŝigo = deponejo.ŝargiElsendojn(kanaloKunOriginalo, fortoRefresigi = true)
        assertEquals(2, refreŝigo.size)

        // 4. La plena elŝuto finiĝas: ĝi devas kunfandi [A,B,C] kun la AKTUALA [A,D]
        pordo.complete(Unit)
        val plenaj = plenaŜargo.await()
        assertEquals(4, plenaj.size, "D devas survivi la plenan ŝargon")
        assertTrue(plenaj.any { it.id == "testa:https://fonto.example/d" }, "D estu en la rezulto")
        assertEquals(4, deponejo.getElsendojn("testa", fortoRefresigi = false).size, "Memora kaŝo")
        assertEquals(4, deponejo.observiElsendojn("testa").value.size, "Observata fluo")
    }

    @Test
    fun restarigoNeRevivigasMarkilonPostLimigitaRespondo() = runTest {
        // La disk-legado komenciĝas ANTAŬ la reta ŝargo. La limigita respondo
        // sukcesas sen atom:link kaj forigas la malnovan URL-on; la malfrua
        // diskrestarigo ne rajtas revivigi ĝin, sed devas konservi la freŝan liston.
        val (deponejo, _) = deponejo(mapOf(limigitaUrl to (HttpStatusCode.OK to limigitaFluo(kunMarkilo = false))))
        val kaptitaVersio = deponejo.kaptuMarkiloVersio("testa")
        deponejo.ŝargiElsendojn(kanalo, fortoRefresigi = true)
        assertEquals(1, deponejo.getElsendojn("testa", fortoRefresigi = false).size)
        assertNull(deponejo.plenaArkivoUrloj.value["testa"], "Reta ŝargo sen markilo")

        val rezulto = deponejo.publikiguRestarigitanListon("testa", emptyList(), plenaUrl, kaptitaVersio)
        assertEquals(1, rezulto.size, "Redonu la freŝan memoran liston, ne la diskan")
        assertEquals(1, deponejo.getElsendojn("testa", fortoRefresigi = false).size, "Memoro netuŝita")
        assertNull(deponejo.plenaArkivoUrloj.value["testa"], "Malnova diska markilo ne reviviĝu")
    }

    @Test
    fun restarigoRegistrasMarkilonKiamNurOriginalaFontoSukcesis() = runTest {
        // Se la limigita peto fiaskas kaj nur la originala fonto sukcesas, la
        // markilo-versio ne ŝanĝiĝas; la diska markilo do restu valida rezervo.
        val originalaUrl = "https://fonto.example/originala.rss"
        val kanaloKunOriginalo = Kanalo(slug = "testa", nomo = "Testa", podkastaRssUrl = originalaUrl)
        val (deponejo, _) = deponejo(mapOf(
            limigitaUrl to (HttpStatusCode.InternalServerError to "eraro"),
            originalaUrl to (HttpStatusCode.OK to originalaFluo(listOf("a"))),
        ))
        val kaptitaVersio = deponejo.kaptuMarkiloVersio("testa")
        deponejo.ŝargiElsendojn(kanaloKunOriginalo, fortoRefresigi = true)
        assertNull(deponejo.plenaArkivoUrloj.value["testa"])

        val rezulto = deponejo.publikiguRestarigitanListon("testa", emptyList(), plenaUrl, kaptitaVersio)
        assertEquals(1, rezulto.size, "La freŝa originala listo restu")
        assertEquals(plenaUrl, deponejo.plenaArkivoUrloj.value["testa"], "Kazo kun nur originala fonto permesu la disk-markilon")
    }

    @Test
    fun restarigoNeŜanĝasMarkilonPostPlenaAktivigo() = runTest {
        val (deponejo, _) = deponejo(mapOf(
            limigitaUrl to (HttpStatusCode.OK to limigitaFluo()),
            plenaUrl to (HttpStatusCode.OK to plenaFluo),
        ))
        deponejo.ŝargiElsendojn(kanalo, fortoRefresigi = true)
        deponejo.ŝarguPlenanArkivon(kanalo)
        assertTrue("testa" in deponejo.plenaAktivajKanaloj.value)
        assertEquals(plenaUrl, deponejo.plenaArkivoUrloj.value["testa"])

        // Malfrua restarigo kun ALIA URL de markilo ne ŝanĝu la registritan markilon
        // (post plena aktivigo markilo misgvidus per «N+» pri jam plena listo)
        val aliaUrl = "https://alia.example/testa_plena.xml"
        val rezulto = deponejo.publikiguRestarigitanListon(
            "testa", emptyList(), aliaUrl, deponejo.kaptuMarkiloVersio("testa"),
        )
        assertEquals(3, rezulto.size, "Redonu la plenan memoran liston")
        assertEquals(plenaUrl, deponejo.plenaArkivoUrloj.value["testa"], "Markilo restu netuŝita")
        assertEquals(3, deponejo.getElsendojn("testa", fortoRefresigi = false).size, "Plena listo netuŝita")
    }

    @Test
    fun observitaFluoĜisdatigasPostPublisher() = runTest {
        // La fluo akirita ANTAŬ la unua publikigo devas ricevi la publikigojn —
        // konservu ĝisdatigas registritajn fluojn kaj ne plu kreas proprajn, kiu
        // povus orfigi la observatan fluon (CodeRabbit, PR #271).
        val (deponejo, _) = deponejo(mapOf(limigitaUrl to (HttpStatusCode.OK to limigitaFluo(kunMarkilo = false))))
        val fluo = deponejo.observiElsendojn("testa")
        assertEquals(0, fluo.value.size)
        deponejo.ŝargiElsendojn(kanalo, fortoRefresigi = true)
        assertEquals(1, fluo.value.size, "La antaŭe akirita fluo devas ĝisdatigi")
    }

    @Test
    fun malfruaUnuaObservoKomencasKunAktualaKaŝoKajSekvasPublisher() = runTest {
        // konservu ne kreas fluojn — malfrua unua observo devas legi la aktualan
        // kaŝmemoron por sia komenca valoro, kaj poste sekvi la publikigojn.
        val duaFluo = AtomicBoolean(false)
        val motoro = MockEngine { peto ->
            when (peto.url.toString()) {
                limigitaUrl -> respond(
                    if (duaFluo.get()) plenaFluo else limigitaFluo(kunMarkilo = false),
                    HttpStatusCode.OK,
                )
                else -> throw IllegalStateException("Neatendita URL: ${peto.url}")
            }
        }
        val deponejo = ElsendoDeponejoImpl(
            HttpClient(motoro) { expectSuccess = true },
            arkivoBazoUrl = arkivoBazo,
        )
        deponejo.ŝargiElsendojn(kanalo, fortoRefresigi = true)
        val fluo = deponejo.observiElsendojn("testa")
        assertEquals(1, fluo.value.size, "Malfrua observo legu la aktualan kaŝon")
        duaFluo.set(true)
        deponejo.ŝargiElsendojn(kanalo, fortoRefresigi = true)
        assertEquals(3, fluo.value.size, "La registrita fluo devas sekvi la sekvan publikigon")
    }
}
