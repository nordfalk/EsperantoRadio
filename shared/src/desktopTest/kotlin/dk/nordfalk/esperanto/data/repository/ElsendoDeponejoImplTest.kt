package dk.nordfalk.esperanto.data.repository

import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.test.kalkuliloDeCedoj
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.request.prepareGet
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Testoj por ElsendoDeponejoImpl — (PR #89) (fiaskpaĝo ne anstataŭigu la kaŝon)
 * kaj G9 (ordigo plej-freŝe-unue, anstataŭ la fluo-ordo de ekz. IRo).
 *
 * Rulas en desktopTest ĉar ĝi bezonas veran diskan kaŝon — [dosierKaŝoBazo] estas
 * direktata al provizora dosierujo (nenia poluado de ~/.esperantoradio/cache/,
 * kontraste al DiskaKaŝoTest — (PR #89) restas malfermita por tiu).
 */
@OptIn(ExperimentalTime::class)
class ElsendoDeponejoImplTest {

    private val malnovaBazo = dosierKaŝoBazo
    private val provizora: File = File.createTempFile("esperantoradio-test", "").let { f ->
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

    /** Fluo kiu listigas plej-malnovajn unue (kiel IRo). */
    private val fluoPlejMalnovajUnue = """
        <?xml version="1.0"?><rss version="2.0"><channel><title>Testa</title>
        <item><title>Malnova</title><pubDate>Mon, 1 Jan 2024 00:00:00 +0000</pubDate>
        <enclosure url="https://x.example/malnova.mp3" type="audio/mpeg"/></item>
        <item><title>Nova</title><pubDate>Wed, 1 Jan 2025 00:00:00 +0000</pubDate>
        <enclosure url="https://x.example/nova.mp3" type="audio/mpeg"/></item>
        </channel></rss>
    """.trimIndent()

    private val fiaskpaĝo = "<html><body><h1>404 Not Found</h1></body></html>"

    private fun kanalo(slug: String) = Kanalo(
        slug = slug, nomo = "Testa", podkastaRssUrl = "https://x.example/feed"
    )

    private fun provaElsendo(id: String) = Elsendo(
        id = id,
        kanaloSlug = "testa",
        titolo = id,
        dato = "2026-11-18",
        fluo = "https://x.example/$id.mp3",
    )

    @Test
    fun ordigasPlejFreŝajnUnue() = runTest {
        // G9: IRo listigas plej-malnovajn unue — la deponejo, ne la UI, devas devigi la ordon
        val motoro = MockEngine { respond(fluoPlejMalnovajUnue, HttpStatusCode.OK) }
        val deponejo = ElsendoDeponejoImpl(HttpClient(motoro))

        val elsendoj = deponejo.ŝargiElsendojn(kanalo("test_ordo"), fortoRefresigi = true)

        assertEquals(listOf("Nova", "Malnova"), elsendoj.map { it.titolo })
    }

    @Test
    fun http404NeAnstataŭigasKaŝon() = runTest {
        // K1: HTTP 404 ĵetas escepton (expectSuccess) → la kaŝitaj elsendoj estas liverataj
        var reĝimo = "bona"
        val motoro = MockEngine {
            if (reĝimo == "404") respond(fiaskpaĝo, HttpStatusCode.NotFound)
            else respond(fluoPlejMalnovajUnue, HttpStatusCode.OK)
        }
        val deponejo = ElsendoDeponejoImpl(HttpClient(motoro))
        val k = kanalo("test_404")

        val unuaj = deponejo.ŝargiElsendojn(k, fortoRefresigi = true)
        assertEquals(2, unuaj.size)

        reĝimo = "404"
        val duaj = deponejo.ŝargiElsendojn(k, fortoRefresigi = true)
        assertEquals(2, duaj.size, "Kaŝitaj elsendoj devas esti liverataj, ne malplena listo")
        assertTrue(
            leguKaŝon("test_404")!!.contains("<rss"),
            "La diska kaŝo devas enhavi la fluon, ne la fiaskpaĝon"
        )
    }

    @Test
    fun fiaskpaĝoKunHttp200NeAnstataŭigasKaŝon() = runTest {
        // K1: fiaskpaĝo kun HTTP 200 (prokura servilo, kaptiva portalo) ne aspektas kiel fluo —
        // kontroluFluecon ĵetas → la kaŝo restas
        var reĝimo = "bona"
        val motoro = MockEngine {
            if (reĝimo == "fiasko200") respond(fiaskpaĝo, HttpStatusCode.OK)
            else respond(fluoPlejMalnovajUnue, HttpStatusCode.OK)
        }
        val deponejo = ElsendoDeponejoImpl(HttpClient(motoro))
        val k = kanalo("test_200fiasko")

        val unuaj = deponejo.ŝargiElsendojn(k, fortoRefresigi = true)
        assertEquals(2, unuaj.size)

        reĝimo = "fiasko200"
        val duaj = deponejo.ŝargiElsendojn(k, fortoRefresigi = true)
        assertEquals(2, duaj.size, "Kaŝitaj elsendoj devas esti liverataj, ne malplena listo")
        assertTrue(
            leguKaŝon("test_200fiasko")!!.contains("<rss"),
            "La diska kaŝo devas enhavi la fluon, ne la fiaskpaĝon"
        )
    }

    @Test
    fun malpuraKaŝoEstasForigata() = runTest {
        // KMP-1S (2026-10-13): kaŝo verkita de antaŭ-#89 versio povas enhavi
        // fiaskpaĝon (kaptiva portalo). Legado devas revenigi null KAJ forigi
        // la malpuran kaŝon — alikaze la sama fiasko ripetiĝus je ĉiu apomfermo.
        skribuKaŝon("test_malpura", fiaskpaĝo)
        val deponejo = ElsendoDeponejoImpl(HttpClient(MockEngine { respond(fluoPlejMalnovajUnue, HttpStatusCode.OK) }))

        val k = kanalo("test_malpura")
        assertNull(deponejo.leguKaŝitajnElsendojn(k), "Malpura kaŝo ne estas legebla kiel flue")
        assertNull(leguKaŝon(k.slug), "La malpura kaŝo devas esti forigita por ke la venonta ŝargado skribu puran")
    }

    // === C39 — in-flight dedup: samtempaj vokoj por la sama kanalo → unu HTTP-peto ===

    @Test
    fun samtempajVokojPorSamaKanaloDedupatas() = runTest {
        val petoj = AtomicInteger(0)
        val unuaPetoEnAgi = CompletableDeferred<Unit>()
        val liberiguUnuanPeton = CompletableDeferred<Unit>()
        val motoro = MockEngine {
            petoj.incrementAndGet()
            unuaPetoEnAgi.complete(Unit)
            liberiguUnuanPeton.await() // tenas la unuan peton en flugo dum la dua voko alvenas
            respond(fluoPlejMalnovajUnue, HttpStatusCode.OK)
        }
        val deponejo = ElsendoDeponejoImpl(HttpClient(motoro))
        val k = kanalo("test_dedup")

        val rezultoj = coroutineScope {
            val unua = async { deponejo.ŝargiElsendojn(k, fortoRefresigi = true) }
            unuaPetoEnAgi.await() // la unua ŝargo jam ekis kaj estas registrita en la deponejo
            val dua = async { deponejo.ŝargiElsendojn(k, fortoRefresigi = true) }
            repeat(10) { yield() } // la dua voko certe aliĝis al la daŭranta ŝargo
            liberiguUnuanPeton.complete(Unit)
            listOf(unua.await(), dua.await())
        }

        assertEquals(1, petoj.get(), "Du samtempaj vokoj devas fari nur unu HTTP-peton")
        assertEquals(2, rezultoj[0].size)
        assertEquals(rezultoj[0], rezultoj[1], "Ambaŭ vokantoj ricevas la saman rezulton")

        // Post la fino la in-flight ero estas forigita: nova forta ŝargo denove elŝutas
        deponejo.ŝargiElsendojn(k, fortoRefresigi = true)
        assertEquals(2, petoj.get(), "Post la fino de la ŝargo nova voko devas denove elŝuti")
    }

    // === G45 (KMP-1H/1R) — limigita korpo-legado kontraŭ OutOfMemoryError ===

    @Test
    fun troGrandaRespondoNeAnstataŭigasKaŝon() = runTest {
        // Misdirektita respondo (ekz. 60 MB MP3 anstataŭ fluo): la ContentLength-
        // antaŭkontrolo ĵetas tuj — neniu bitoko estas legata, la kaŝo restas
        // kaj la apo ne provas enmemorigi la tutan korpon.
        var reĝimo = "bona"
        val motoro = MockEngine {
            if (reĝimo == "trogranda") respond(
                fluoPlejMalnovajUnue, HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentLength, (MAKSIMUMA_FLUA_GRANDECO_BITOKOJ + 1).toString()),
            )
            else respond(fluoPlejMalnovajUnue, HttpStatusCode.OK)
        }
        val deponejo = ElsendoDeponejoImpl(HttpClient(motoro))
        val k = kanalo("test_trogranda")

        val unuaj = deponejo.ŝargiElsendojn(k, fortoRefresigi = true)
        assertEquals(2, unuaj.size)

        reĝimo = "trogranda"
        val duaj = deponejo.ŝargiElsendojn(k, fortoRefresigi = true)
        assertEquals(2, duaj.size, "Tro granda respondo devas liveri la kaŝitajn elsendojn, ne kraŝi")
        assertTrue(
            leguKaŝon("test_trogranda")!!.contains("<rss"),
            "La diska kaŝo devas resti netuŝita — tro granda respondo ne estas kaŝata",
        )
    }

    @Test
    fun leguKorponLimigiteSekvasLaLimon() = runTest {
        val korpo = "abcdefgh"
        val kliento = HttpClient(MockEngine { respond(korpo, HttpStatusCode.OK) })

        // Sufiĉe granda limo: la tuta korpo estas legata ĝuste
        assertEquals(korpo, kliento.get("https://x.example/feed").leguKorponLimigite(limo = 1000))

        // Korpo transpasas la limon laŭ Content-Length → tuj, sen legi
        val troGranda = assertFailsWith<RespondoTroGrandaException> {
            kliento.get("https://x.example/feed").leguKorponLimigite(limo = 2)
        }
        assertEquals(2L, troGranda.limo, "La limo devas esti raportata en la escepto")
    }

    @Test
    fun leguKorponLimigiteCedasInterPecoj() = runTest {
        val korpo = ByteArray(200 * 1024) { (it % 26 + 65).toByte() }
        val kliento = HttpClient(MockEngine { respond(korpo, HttpStatusCode.OK) })
        val kalkulilo = kalkuliloDeCedoj()

        val laboro = async(context = kalkulilo, start = CoroutineStart.UNDISPATCHED) {
            kliento.prepareGet("https://x.example/feed").execute { respondo ->
                respondo.leguKorponLimigite(limo = korpo.size + 1L)
            }
        }

        assertFalse(laboro.isCompleted, "Plurpeca korpo-legado devas cedi la fadenon inter la pecoj")
        assertEquals(korpo.decodeToString(), laboro.await())
        // La testa motoro liveras la 200-KiB-an korpon en 25 segmentoj de 8 KiB.
        // Tio kontrolas cedojn inter ĉiuj segmentoj, ne nur la unuan suspendon.
        assertEquals(25, kalkulilo.cedoj, "Devas esti unu cedo po legebla korpo-peco")
    }

    @Test
    fun leguKorponLimigiteFlueTranslimasSenContentLength() = runTest {
        // Chunked-respondo sen Content-Length: la limo estas devigata dum la
        // flu-legado — la legado ĉesas tuj post translimo, ne ĉe la korpa fino.
        val kliento = HttpClient(MockEngine {
            respond(
                ByteReadChannel("tro-longa-respondo".toByteArray()),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.TransferEncoding, "chunked"),
            )
        })
        assertFailsWith<RespondoTroGrandaException> {
            kliento.get("https://x.example/feed").leguKorponLimigite(limo = 5)
        }
    }

    @Test
    fun resinkronigoNeSuperregasPliNovanFluvaloron() = runTest {
        val deponejo = ElsendoDeponejoImpl(HttpClient(MockEngine { respond(fluoPlejMalnovajUnue) }))
        val komenca = listOf(provaElsendo("a"))
        val nova = MutableStateFlow(komenca)
        val pliNova = listOf(provaElsendo("b"))
        val malnovaMomentfoto = listOf(provaElsendo("malnova"))

        deponejo.resinkroniguFluon(
            nova = nova,
            komenca = komenca,
            leguAktualan = {
                // Simulatu publikigon inter la legado kaj la identec-kontrolo.
                nova.value = pliNova
                malnovaMomentfoto
            },
            ĉuRegistrita = { true },
        )

        assertSame(pliNova, nova.value, "La malnova momentfoto ne superregu la pli novan fluon")
    }

    @Test
    fun resinkronigoĜisdatigasSeNeniuPliNovaPublikigoOkazis() = runTest {
        val deponejo = ElsendoDeponejoImpl(HttpClient(MockEngine { respond(fluoPlejMalnovajUnue) }))
        val komenca = listOf(provaElsendo("a"))
        val nova = MutableStateFlow(komenca)
        val aktuala = listOf(provaElsendo("b"))

        deponejo.resinkroniguFluon(
            nova = nova,
            komenca = komenca,
            leguAktualan = { aktuala },
            ĉuRegistrita = { true },
        )

        assertSame(aktuala, nova.value)
    }

    @Test
    fun resinkronigoPreterlasasNeRegistritanFluon() = runTest {
        val deponejo = ElsendoDeponejoImpl(HttpClient(MockEngine { respond(fluoPlejMalnovajUnue) }))
        val komenca = listOf(provaElsendo("a"))
        val nova = MutableStateFlow(komenca)
        var legita = false

        deponejo.resinkroniguFluon(
            nova = nova,
            komenca = komenca,
            leguAktualan = {
                legita = true
                listOf(provaElsendo("b"))
            },
            ĉuRegistrita = { false },
        )

        assertFalse(legita, "Ne-registra fluo ne estu legita nek skribita")
        assertSame(komenca, nova.value)
    }

    @Test
    fun resinkronigoNeŜanĝasSeNeEstasNovaValoro() = runTest {
        val deponejo = ElsendoDeponejoImpl(HttpClient(MockEngine { respond(fluoPlejMalnovajUnue) }))
        val komenca = listOf(provaElsendo("a"))
        val nova = MutableStateFlow(komenca)

        deponejo.resinkroniguFluon(
            nova = nova,
            komenca = komenca,
            leguAktualan = { null },
            ĉuRegistrita = { true },
        )
        assertSame(komenca, nova.value)

        deponejo.resinkroniguFluon(
            nova = nova,
            komenca = komenca,
            leguAktualan = { komenca },
            ĉuRegistrita = { true },
        )
        assertSame(komenca, nova.value)
    }

    @Test
    fun resinkronigoTenusLaŜlosilonDumLaLegado() = runBlocking {
        val deponejo = TesteblaDeponejo(HttpClient(MockEngine { respond(fluoPlejMalnovajUnue) }))
        val komenca = listOf(provaElsendo("a"))
        val aktuala = listOf(provaElsendo("b"))
        val nova = MutableStateFlow(komenca)
        val legadoKomencis = CountDownLatch(1)
        val liberiguLegadon = CountDownLatch(1)
        val publikigoKomencis = CountDownLatch(1)
        val publikigoFinita = CountDownLatch(1)

        val helpanto = thread {
            runBlocking {
                deponejo.resinkroniguFluon(
                    nova = nova,
                    komenca = komenca,
                    leguAktualan = {
                        legadoKomencis.countDown()
                        liberiguLegadon.await()
                        aktuala
                    },
                    ĉuRegistrita = { true },
                )
            }
        }
        val legadoEniris = legadoKomencis.await(5, TimeUnit.SECONDS)
        val publikigo = thread {
            runBlocking {
                publikigoKomencis.countDown()
                deponejo.publikiguPorTesto("testa", aktuala)
                publikigoFinita.countDown()
            }
        }
        val publikigoEniris = publikigoKomencis.await(5, TimeUnit.SECONDS)
        val publikigoFinitaDumAtendo = publikigoFinita.await(250, TimeUnit.MILLISECONDS)

        // Ĉiam liberigu kaj kunigu la fadenojn, ankaŭ se aserto poste fiaskas.
        liberiguLegadon.countDown()
        helpanto.join(5000)
        publikigo.join(5000)

        assertTrue(legadoEniris, "La helpanto devas eniri la leganton")
        assertTrue(publikigoEniris, "La publikigo devas starti")
        assertFalse(publikigoFinitaDumAtendo, "Publikigo devas atendi la mapMutex de la helpanto")
        assertFalse(helpanto.isAlive, "La helpanto devas finiĝi")
        assertFalse(publikigo.isAlive, "La publikigo devas finiĝi")
        assertTrue(publikigoFinita.await(5, TimeUnit.SECONDS))
    }

    // === Issue #278 — en-memora kaŝo kun TTL: post la TTL ordinara ŝargo refreŝiĝas el la reto ===

    /** Falsa horloĝo — tempopunktojn ni ŝovas permane (kiel en ŜargaKontroliloTest). */
    private class FalsaHorloĝo : () -> Instant {
        var tempo = Instant.parse("2026-12-31T10:00:00Z")
        override fun invoke(): Instant = tempo
        fun pasigu(minutoj: Long) {
            tempo = Instant.fromEpochMilliseconds(tempo.toEpochMilliseconds() + minutoj * 60_000)
        }
    }

    /** RSS-fluo kun unu ero. */
    private fun fluoKunEro(guid: String, dato: String = "2026-12-30") = """
        <?xml version="1.0"?><rss version="2.0"><channel><title>Testa</title>
        <item><guid>$guid</guid><title>Elsendo $guid</title>
        <pubDate>Wed, 30 Dec 2026 12:00:00 +0000</pubDate>
        <enclosure url="https://x.example/$guid.mp3" type="audio/mpeg"/></item>
        </channel></rss>
    """.trimIndent()

    /** RSS-fluo kun du eroj (la dua estas "nova"). */
    private fun fluoKunDuEroj() = """
        <?xml version="1.0"?><rss version="2.0"><channel><title>Testa</title>
        <item><guid>nova</guid><title>Elsendo nova</title>
        <pubDate>Wed, 30 Dec 2026 12:00:00 +0000</pubDate>
        <enclosure url="https://x.example/nova.mp3" type="audio/mpeg"/></item>
        <item><guid>malnova</guid><title>Elsendo malnova</title>
        <pubDate>Tue, 29 Dec 2026 12:00:00 +0000</pubDate>
        <enclosure url="https://x.example/malnova.mp3" type="audio/mpeg"/></item>
        </channel></rss>
    """.trimIndent()

    @Test
    fun postTtlOrdinaraŜargoRefreŝiĝasElRete() = runTest {
        var nunaFluo = fluoKunEro("malnova")
        val petoj = AtomicInteger(0)
        val motoro = MockEngine {
            petoj.incrementAndGet()
            respond(nunaFluo, HttpStatusCode.OK)
        }
        val horloĝo = FalsaHorloĝo()
        val deponejo = ElsendoDeponejoImpl(
            HttpClient(motoro),
            kaŝmemoraTTL = 5.minutes,
            horloĝo = horloĝo,
        )
        val k = kanalo("test_ttl_refreŝigo")

        // Unua ŝargo: 1 elsendo el la reto
        val unuaj = deponejo.ŝargiElsendojn(k, fortoRefresigi = false)
        assertEquals(1, unuaj.size)
        assertEquals(1, petoj.get())

        // Dua ŝargo ENE de la TTL: neniu nova HTTP-peto, kaŝo redonita (dedupligo)
        val duaj = deponejo.ŝargiElsendojn(k, fortoRefresigi = false)
        assertEquals(1, petoj.get(), "Ene de la TTL neniu nova HTTP-peto rajtas okazi")
        assertEquals(1, duaj.size)

        // Nova elsendo aperas en la fluo; horloĝo pasas preter la TTL
        nunaFluo = fluoKunDuEroj()
        horloĝo.pasigu(6)

        // Post la TTL: ordinara ŝargo DEVAS elŝuti kaj montri la novan elsendon (issue #278)
        val triaj = deponejo.ŝargiElsendojn(k, fortoRefresigi = false)
        assertEquals(2, petoj.get(), "Post la TTL ordinara ŝargo devas fari HTTP-peton (issue #278)")
        assertEquals(2, triaj.size, "La nova elsendo devas aperi post la TTL sen fortoRefresigi")
        assertTrue(triaj.any { it.id == "test_ttl_refreŝigo:nova" }, "La nova ero 'nova' devas esti en la listo")
    }

    @Test
    fun eneDeTtlNeniuNovaPeto() = runTest {
        val petoj = AtomicInteger(0)
        val motoro = MockEngine {
            petoj.incrementAndGet()
            respond(fluoKunEro("unua"), HttpStatusCode.OK)
        }
        val horloĝo = FalsaHorloĝo()
        val deponejo = ElsendoDeponejoImpl(
            HttpClient(motoro),
            kaŝmemoraTTL = 5.minutes,
            horloĝo = horloĝo,
        )
        val k = kanalo("test_ttl_dedup")

        deponejo.ŝargiElsendojn(k, fortoRefresigi = false)
        assertEquals(1, petoj.get())

        // Pluraj ordinaraj vokoj ene de la TTL — neniu plia peto
        horloĝo.pasigu(1)
        deponejo.ŝargiElsendojn(k, fortoRefresigi = false)
        horloĝo.pasigu(2)
        deponejo.ŝargiElsendojn(k, fortoRefresigi = false)
        horloĝo.pasigu(1) // entute 4 minutoj — ankoraŭ ene de la 5-minuta TTL
        deponejo.ŝargiElsendojn(k, fortoRefresigi = false)

        assertEquals(1, petoj.get(), "Ene de la TTL ĉiuj ordinaraj vokoj devas esti dedupligitaj")
    }

    @Test
    fun fortoRefresigiĈiamElŝutas() = runTest {
        val petoj = AtomicInteger(0)
        val motoro = MockEngine {
            petoj.incrementAndGet()
            respond(fluoKunEro("ero$petoj"), HttpStatusCode.OK)
        }
        val horloĝo = FalsaHorloĝo()
        val deponejo = ElsendoDeponejoImpl(
            HttpClient(motoro),
            kaŝmemoraTTL = 5.minutes,
            horloĝo = horloĝo,
        )
        val k = kanalo("test_ttl_forto")

        deponejo.ŝargiElsendojn(k, fortoRefresigi = false)
        assertEquals(1, petoj.get())

        // Forta refreŝigo ene de la TTL — devas elŝuti malgraŭ freŝa kaŝo
        deponejo.ŝargiElsendojn(k, fortoRefresigi = true)
        assertEquals(2, petoj.get(), "fortoRefresigi=true devas ĉiam elŝuti, eĉ ene de la TTL")

        deponejo.ŝargiElsendojn(k, fortoRefresigi = true)
        assertEquals(3, petoj.get())
    }

    @Test
    fun retaFiaskoPostTtlRedonasKaŝon() = runTest {
        var reĝimo = "bona"
        val petoj = AtomicInteger(0)
        val motoro = MockEngine {
            petoj.incrementAndGet()
            if (reĝimo == "fiasko") respond("<html>Servila eraro</html>", HttpStatusCode.InternalServerError)
            else respond(fluoKunEro("malnova"), HttpStatusCode.OK)
        }
        val horloĝo = FalsaHorloĝo()
        val deponejo = ElsendoDeponejoImpl(
            HttpClient(motoro),
            kaŝmemoraTTL = 5.minutes,
            horloĝo = horloĝo,
        )
        val k = kanalo("test_ttl_fiasko")

        // Unua sukcesa ŝargo
        val unuaj = deponejo.ŝargiElsendojn(k, fortoRefresigi = false)
        assertEquals(1, unuaj.size)

        // Reto fiaskas post la TTL — la kaŝo devas esti redonita, neniu kraŝo (regulo A4)
        reĝimo = "fiasko"
        horloĝo.pasigu(6)
        val duaj = deponejo.ŝargiElsendojn(k, fortoRefresigi = false)
        assertEquals(2, petoj.get(), "Post la TTL la ŝargo ja provis la reton")
        assertEquals(1, duaj.size, "Ĉe reta fiasko la lasta konata kaŝo devas esti redonita (A4)")
        assertEquals(unuaj, duaj)
    }

    @Test
    fun samtempajVokojPostTtlAnkoraŭDedupliĝas() = runTest {
        // Post la TTL, du SAMTEMPAJ vokoj devas ankoraŭ fari nur unu HTTP-peton (in-flight dedup)
        var nunaFluo = fluoKunEro("unua")
        val petoj = AtomicInteger(0)
        val unuaPetoEnAgi = CompletableDeferred<Unit>()
        var liberigu = CompletableDeferred<Unit>()
        val motoro = MockEngine {
            petoj.incrementAndGet()
            unuaPetoEnAgi.complete(Unit)
            liberigu.await()
            respond(nunaFluo, HttpStatusCode.OK)
        }
        val horloĝo = FalsaHorloĝo()
        val deponejo = ElsendoDeponejoImpl(
            HttpClient(motoro),
            kaŝmemoraTTL = 5.minutes,
            horloĝo = horloĝo,
        )
        val k = kanalo("test_ttl_dedup_samtempaj")

        // Unua ŝargo plenigas la kaŝon
        liberigu.complete(Unit)
        deponejo.ŝargiElsendojn(k, fortoRefresigi = true)
        assertEquals(1, petoj.get())

        // Nova fluo kaj horloĝo preter la TTL
        nunaFluo = fluoKunDuEroj()
        horloĝo.pasigu(6)
        liberigu = CompletableDeferred()

        // Du samtempaj vokoj post la TTL — ambaŭ devas aliĝi al unu ŝargo
        val rezultoj = coroutineScope {
            val unua = async { deponejo.ŝargiElsendojn(k, fortoRefresigi = false) }
            unuaPetoEnAgi.await()
            val dua = async { deponejo.ŝargiElsendojn(k, fortoRefresigi = false) }
            repeat(10) { yield() }
            liberigu.complete(Unit)
            listOf(unua.await(), dua.await())
        }

        assertEquals(2, petoj.get(), "Du samtempaj vokoj post la TTL devas fari nur unu HTTP-peton")
        assertEquals(2, rezultoj[0].size)
        assertEquals(rezultoj[0], rezultoj[1])
    }
}

private class TesteblaDeponejo(kliento: HttpClient) : ElsendoDeponejoImpl(kliento) {
    suspend fun publikiguPorTesto(kanaloSlug: String, elsendoj: List<Elsendo>) {
        konservu(kanaloSlug, elsendoj)
    }
}
