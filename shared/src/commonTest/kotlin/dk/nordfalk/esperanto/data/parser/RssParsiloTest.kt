package dk.nordfalk.esperanto.data.parser

import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.test.kalkuliloDeCedoj
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RssParsiloTest {

    private val parsilo = RssParsilo()

    private fun leguFiksaĵon(nomo: String): String {
        val fluo = Thread.currentThread().contextClassLoader
            ?.getResourceAsStream("feeds/$nomo")
            ?: error("Fiksaĵo $nomo ne trovita")
        return fluo.bufferedReader().use { it.readText() }
    }

    /** Arkiva RSS-fluo super la limo por flua parsado, kun namespace-oj kaj HTML-CDATA. */
    private fun grandaArkivaFluo(): String {
        val eroj = (1..40).joinToString("\n") { i ->
            """
                <item>
                  <title>Elsendo $i</title>
                  <guid>ekzemplo:$i</guid>
                  <pubDate>Wed, 1 Jan 2025 12:00:00 +0000</pubDate>
                  <itunes:duration>01:02:03</itunes:duration>
                  <itunes:image href="https://ekzemplo.test/$i.jpg"/>
                  <content:encoded><![CDATA[<p>Priskribo <b>$i</b> — ${"teksto ".repeat(4000)}</p>]]></content:encoded>
                  <enclosure url="https://ekzemplo.test/$i.mp3" type="audio/mpeg"/>
                  <link>https://ekzemplo.test/$i</link>
                </item>
            """.trimIndent()
        }
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"
                 xmlns:content="http://purl.org/rss/1.0/modules/content/"
                 xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
              <channel><title>Ekzemplo</title>
                $eroj
              </channel>
            </rss>
        """.trimIndent()
    }

    // === Arkiva fluo de nia servilo (javabog.dk) — deArkivo=true konservas la id-on ===
    // (Pli fruaj arkivaj fluoj havis GRANDLITERAJN datojn kiel "WED, 18 NOV 2026" — tial
    // normigiDaton estas usklec-sensema; vidu la teston normigiDatonUsklecSensiva sube.)

    @Test
    fun parsasArkivanFluonDeNiaServilo() = kotlinx.coroutines.test.runTest {
        val fluo = leguFiksaĵon("radiovatikana-arkivo.xml")
        val kanalo = Kanalo(
            slug = "radiovatikana",
            nomo = "Radio Vatikana",
            podkastaRssUrl = "https://www.vaticannews.va/eo/podcast/esperanto-programo.podcast.xml"
        )

        val elsendoj = parsilo.parsuRss(fluo, kanalo, deArkivo = true)

        assertEquals(3, elsendoj.size)
        val unua = elsendoj.first()
        // nia servilo skribas la finan id-on kiel guid kun prefikso "slug:" — deArkivo konservas ĝin
        assertTrue(unua.id.startsWith("radiovatikana:"), "id: ${unua.id}")
        // la servilo anstataŭas la ripetiĝantan dat-titolon per temo el la rezumo
        assertTrue(unua.titolo.startsWith("Post sia apostola vojaĝo"), unua.titolo)
        assertTrue(unua.fluo.endsWith(".mp3"), unua.fluo)
        assertEquals(479, unua.daŭro, "7:59 = 479 s")
        // AI-rezulto estas HTML (kiel la priskriboj de aliaj elsendoj) kun averto en <em>
        assertTrue(unua.priskriboHtml?.contains("<p>") == true, unua.priskriboHtml)
        assertTrue(unua.priskriboHtml?.contains("<em>Rezumo farita de la sondosiero per AI") == true, unua.priskriboHtml)
        // la plata teksto (serĉo/listoj) ankoraŭ enhavas la averto-tekston
        assertTrue(elsendoj.any { it.priskribo?.contains("Rezumo farita de la sondosiero per AI") == true })
    }

    @Test
    fun grandaArkivaFluoRedonasSamonFluoeKajPerDom() = runTest {
        val fluo = grandaArkivaFluo()
        val kanalo = Kanalo(slug = "ekzemplo", nomo = "Ekzemplo")
        assertTrue(fluo.length > RssParsilo.ARKIVA_FLUA_PARSADO_LIMO_SIGNOJ)

        val perDom = parsilo.parsuArkivon(fluo, kanalo, uzuFluanParsadon = false)
        val fluoe = parsilo.parsuArkivon(fluo, kanalo, uzuFluanParsadon = true)

        assertEquals(perDom.size, fluoe.size)
        perDom.zip(fluoe).forEach { (a, b) ->
            assertTrue(a == b, "Elsendo ${a.id} malsamas inter la malnova kaj flua parsado")
        }
    }

    @Test
    fun fluaKajDomParsadoElektasLaSamajnElementojn() = runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:media="https://ekzemplo.test/media">
              <channel>
                <item>
                  <title>RSS</title><guid>ekzemplo:rss</guid>
                  <pubDate>Wed, 1 Jan 2025 12:00:00 +0000</pubDate>
                  <enclosure url="https://ekzemplo.test/rss.mp3" type="audio/mpeg"/>
                </item>
                <ITEM>
                  <title>Grandlitera</title><guid>ekzemplo:grandlitera</guid>
                  <pubDate>Thu, 2 Jan 2025 12:00:00 +0000</pubDate>
                  <enclosure url="https://ekzemplo.test/grandlitera.mp3" type="audio/mpeg"/>
                </ITEM>
                <media:item>
                  <title>Namespacita RSS</title><guid>ekzemplo:media-rss</guid>
                  <pubDate>Fri, 3 Jan 2025 12:00:00 +0000</pubDate>
                  <enclosure url="https://ekzemplo.test/media-rss.mp3" type="audio/mpeg"/>
                </media:item>
                <entry>
                  <title>Atom</title><id>ekzemplo:atom</id>
                  <published>2025-01-04T12:00:00Z</published>
                  <link rel="enclosure" href="https://ekzemplo.test/atom.mp3" type="audio/mpeg"/>
                </entry>
                <media:entry>
                  <title>Namespacita Atom</title><id>ekzemplo:media-atom</id>
                  <published>2025-01-05T12:00:00Z</published>
                  <link rel="enclosure" href="https://ekzemplo.test/media-atom.mp3" type="audio/mpeg"/>
                </media:entry>
              </channel>
            </rss>
        """.trimIndent()
        val kanalo = Kanalo(slug = "ekzemplo", nomo = "Ekzemplo")

        val perDom = parsilo.parsuArkivon(fluo, kanalo, uzuFluanParsadon = false)
        val fluoe = parsilo.parsuArkivon(fluo, kanalo, uzuFluanParsadon = true)

        assertEquals(listOf("RSS", "Grandlitera", "Atom"), perDom.map { it.titolo })
        assertEquals(perDom, fluoe)
    }

    @Test
    fun grandaArkivaFluoCedasLaFadenonDumParsado() = runTest {
        val kanalo = Kanalo(slug = "ekzemplo", nomo = "Ekzemplo")
        val kalkulilo = kalkuliloDeCedoj()
        val laboro = async(context = kalkulilo, start = CoroutineStart.UNDISPATCHED) {
            parsilo.parsuRss(grandaArkivaFluo(), kanalo, deArkivo = true)
        }

        assertFalse(laboro.isCompleted, "Granda arkivo devas cedi la fadenon post ĉiu elsendo")
        assertEquals(40, laboro.await().size)
        assertEquals(40, kalkulilo.cedoj, "Devas esti unu cedo po elsendo, ankaŭ inter la eroj")
    }

    @Test
    fun normigiDatonUsklecSensiva() {
        // kelkaj fluoj (ankaŭ pli fruaj arkivaj fluoj de nia servilo) skribas la monaton grandlitere
        assertEquals("2026-11-18", parsilo.normigiDaton("WED, 18 NOV 2026 12:00:00 +0000"))
        assertEquals("2026-11-18", parsilo.normigiDaton("Wed, 18 Nov 2026 21:20:00 +0100"))
        assertEquals("2026-04-06", parsilo.normigiDaton("2026-04-06"))
    }

    // === Regulo P6.1 — Ĝenerala parsado (Kernpunkto) ===

    @Test
    fun parsasKernpunkton() = kotlinx.coroutines.test.runTest {
        val fluo = leguFiksaĵon("kernpunkto_feed.xml")
        val kanalo = Kanalo(
            slug = "kernpunkto",
            nomo = "Kernpunkto",
            podkastaRssUrl = "https://kern.punkto.info/feed/mp3/"
        )

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertTrue(elsendoj.isNotEmpty(), "Kernpunkto devas havi elsendojn")
        println("Kernpunkto: ${elsendoj.size} elsendoj")

        // Unua elsendo
        val unua = elsendoj.first()
        assertTrue(unua.titolo.contains("KP"), "Titolo devas enhavi KP: ${unua.titolo}")
        assertTrue(unua.fluo.startsWith("https://"), "Stream devas komenciĝi per https://: ${unua.fluo}")
        assertTrue(unua.fluo.endsWith(".mp3"), "Stream devas finii per .mp3: ${unua.fluo}")
        assertNotNull(unua.dato, "Dato ne estu nul")
        assertTrue(unua.dato.matches(Regex("\\d{4}-\\d{2}-\\d{2}")), "Dato devas esti yyyy-MM-dd: ${unua.dato}")

        // La dua plej nova ero en la fiksaĵo estas KP226
        val kp226 = elsendoj.find { it.titolo.contains("KP226") }
        assertNotNull(kp226, "KP226 devas ekzisti")
        assertEquals("2025-04-06", kp226.dato)
        assertTrue(kp226.daŭro != null && kp226.daŭro!! > 0, "Daŭro devas esti > 0: ${kp226.daŭro}")
    }

    @Test
    fun kernpunktoHavasHttpsNeHttp() = kotlinx.coroutines.test.runTest {
        val fluo = leguFiksaĵon("kernpunkto_feed.xml")
        val kanalo = Kanalo(
            slug = "kernpunkto",
            nomo = "Kernpunkto",
            podkastaRssUrl = "https://kern.punkto.info/feed/mp3/"
        )

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        // Ĉiuj streamoj devas esti https:// (ne http://) por Kernpunkto
        for (e in elsendoj) {
            assertTrue(e.fluo.startsWith("https://"), "Stream devas esti https://: ${e.fluo}")
        }
    }

    @Test
    fun relativajUrljEnFluoSolviĝasKontraŭLaFluoBazo() = kotlinx.coroutines.test.runTest {
        // Malnovaj afiŝoj de pola-retradio.org uzas relativajn enclosure/link-URL-ojn (2026-12-01)
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"><channel>
            <title>Pola Retradio</title>
            <item>
              <title>E_elsendo el la 15.04.2016</title>
              <pubDate>Fri, 15 Apr 2016 18:06:44 +0000</pubDate>
              <guid isPermaLink="false">https://pola-retradio.org/?p=7493</guid>
              <enclosure url="/wp-content/uploads/2016/04/RetRadio.mp3" length="22615593" type="audio/mpeg" />
              <link>/2016/04/e_elsendo.html</link>
            </item>
            <item>
              <title>E_elsendo el la 12.04.2016</title>
              <pubDate>Tue, 12 Apr 2016 20:12:12 +0000</pubDate>
              <guid isPermaLink="false">https://pola-retradio.org/?p=7477</guid>
              <enclosure url="//cdn.example.com/RetRadio2.mp3" length="21051135" type="audio/mpeg" />
            </item>
            </channel></rss>
        """.trimIndent()
        val kanalo = Kanalo(
            slug = "polaretradio",
            nomo = "Pola Retradio",
            podkastaRssUrl = "https://pola-retradio.org/category/elsendoj/feed/"
        )

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(2, elsendoj.size)
        assertEquals("https://pola-retradio.org/wp-content/uploads/2016/04/RetRadio.mp3", elsendoj[0].fluo)
        assertEquals("https://pola-retradio.org/2016/04/e_elsendo.html", elsendoj[0].retpaĝoUrl)
        assertEquals("https://cdn.example.com/RetRadio2.mp3", elsendoj[1].fluo)
    }

    @Test
    fun originoNeInkluzivasDemandParametrojn() = kotlinx.coroutines.test.runTest {
        // Se la fluo-URL enhavas demando-parametron rekte post la gastiganto
        // (https://ekzemplo.org?feed=rss2), la origino devas ĉesi antaŭ `?` (2026-12-04)
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"><channel>
            <title>Testo</title>
            <item>
              <title>Ero</title>
              <pubDate>Fri, 15 Apr 2016 18:06:44 +0000</pubDate>
              <guid>https://ekzemplo.org/?p=1</guid>
              <enclosure url="/wp-content/a.mp3" length="100" type="audio/mpeg" />
            </item>
            </channel></rss>
        """.trimIndent()
        val kanalo = Kanalo(
            slug = "testo",
            nomo = "Testo",
            podkastaRssUrl = "https://ekzemplo.org?feed=rss2"
        )

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(1, elsendoj.size)
        assertEquals("https://ekzemplo.org/wp-content/a.mp3", elsendoj[0].fluo)
    }

    @Test
    fun kernpunktoIdFormato() = kotlinx.coroutines.test.runTest {
        val fluo = leguFiksaĵon("kernpunkto_feed.xml")
        val kanalo = Kanalo(slug = "kernpunkto", nomo = "Kernpunkto")

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        for (e in elsendoj) {
            // G16: kun guid la ID estas <slug>:<guid> (unu prefikso) — la kernpunkto-
            // fiksaĵo havas UUID-guidojn kiel "11a27dc1-…"
            assertTrue(e.id.startsWith("kernpunkto:"), "ID devas komenciĝi per 'kernpunkto:': ${e.id}")
            assertFalse(e.id.startsWith("kernpunkto:kernpunkto:"), "Neniam duobla prefikso: ${e.id}")
        }
        // Ĉiuj ID-oj devas esti unikaj
        assertEquals(elsendoj.size, elsendoj.map { it.id }.distinct().size, "ID-oj devas esti unikaj")
    }

    // === G16 — ID-konvencio (docs/nova/04, "ID-konvencioj") ===

    @Test
    fun idGvidasSenPrefiksoKiamGvidasJamKomencaPerSlugo() = kotlinx.coroutines.test.runTest {
        // guid kiu jam komencas per "<slug>:" restas senŝanĝa — neniam duobla prefikso
        val fluo = """
            <?xml version="1.0"?><rss version="2.0"><channel><title>T</title>
            <item><title>Test</title><pubDate>Wed, 1 Jan 2025 00:00:00 +0000</pubDate>
              <enclosure url="https://x.example/a.mp3" type="audio/mpeg"/>
              <guid>test:1234-abc</guid></item>
            </channel></rss>
        """.trimIndent()
        val kanalo = Kanalo(slug = "test", nomo = "Test")
        assertEquals("test:1234-abc", parsilo.parsuRss(fluo, kanalo)[0].id)
    }

    @Test
    fun idAldonasPrecizeUnuPrefiksonAlEksteraGuid() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0"?><rss version="2.0"><channel><title>T</title>
            <item><title>Test</title><pubDate>Wed, 1 Jan 2025 00:00:00 +0000</pubDate>
              <enclosure url="https://x.example/a.mp3" type="audio/mpeg"/>
              <guid>https://anchor.fm/ekzemplo/epizodo</guid></item>
            </channel></rss>
        """.trimIndent()
        val kanalo = Kanalo(slug = "test", nomo = "Test")
        assertEquals("test:https://anchor.fm/ekzemplo/epizodo", parsilo.parsuRss(fluo, kanalo)[0].id)
    }

    @Test
    fun deArkivoUzasGuidonSenAjnaPrefikso() = kotlinx.coroutines.test.runTest {
        // La arkiva servilo skribas la jam FINAN ID-on kiel guid; la apo devas uzi
        // ĝin senŝanĝe — eĉ se ĝi ne komencas per "<slug>:" — alikaze la ID kreskus
        // ĉiun rondiron kaj la inkrementa kunfando (docs/nova/06) neniam trafus.
        val fluo = """
            <?xml version="1.0"?><rss version="2.0"><channel><title>T</title>
            <item><title>Test</title><pubDate>Wed, 1 Jan 2025 00:00:00 +0000</pubDate>
              <enclosure url="https://arkivo.example/a.mp3" type="audio/mpeg"/>
              <guid>kernpunkto:2022-11-09</guid></item>
            <item><title>Test2</title><pubDate>Thu, 2 Jan 2025 00:00:00 +0000</pubDate>
              <enclosure url="https://arkivo.example/b.mp3" type="audio/mpeg"/>
              <guid>ekstera-ID</guid></item>
            </channel></rss>
        """.trimIndent()
        val kanalo = Kanalo(
            slug = "kernpunkto", nomo = "Kernpunkto",
            podkastaRssUrl = "https://servilo.example/podkasta_arkivo/kernpunkto.xml",
        )
        val elsendoj = parsilo.parsuRss(fluo, kanalo)
        assertEquals(listOf("kernpunkto:2022-11-09", "ekstera-ID"), elsendoj.map { it.id })
    }

    @Test
    fun idEstasStabilaTransRondiro() = kotlinx.coroutines.test.runTest {
        // Rondiro kun la arkiva servilo: la apo konstruas ID-on, la servilo skribas
        // ĝin kiel guid en sian fluon, la apo re-parsas — la ID devas resti SAMA.
        val komencaFluo = """
            <?xml version="1.0"?><rss version="2.0"><channel><title>T</title>
            <item><title>Test</title><pubDate>Wed, 1 Jan 2025 00:00:00 +0000</pubDate>
              <enclosure url="https://x.example/a.mp3" type="audio/mpeg"/>
              <guid>er-abc-123</guid></item>
            </channel></rss>
        """.trimIndent()
        val kanalo = Kanalo(slug = "test", nomo = "Test")

        val unua = parsilo.parsuRss(komencaFluo, kanalo)[0]
        // La servilo skribas Elsendo.id kiel guid en sian eldonitan fluon:
        val servilaFluo = """
            <?xml version="1.0"?><rss version="2.0"><channel><title>T</title>
            <item><title>Test</title><pubDate>Wed, 1 Jan 2025 00:00:00 +0000</pubDate>
              <enclosure url="https://x.example/a.mp3" type="audio/mpeg"/>
              <guid>${unua.id}</guid></item>
            </channel></rss>
        """.trimIndent()

        assertEquals(unua.id, parsilo.parsuRss(servilaFluo, kanalo)[0].id,
            "Re-parsado devas redoni la saman ID-on (stabileco de la rondiro)")
    }

    @Test
    fun konstruuIdSekvasLaKonvencion() {
        val kanalo = Kanalo(slug = "test", nomo = "Test")
        // senŝanĝe: jam prefiksita
        assertEquals("test:abc", parsilo.konstruuId(kanalo, "test:abc", "2025-01-01"))
        // unu prefikso
        assertEquals("test:abc", parsilo.konstruuId(kanalo, "abc", "2025-01-01"))
        // sen guid → <slug>:<dato>
        assertEquals("test:2025-01-01", parsilo.konstruuId(kanalo, null, "2025-01-01"))
        // deArkivo → guid ĉiam senŝanĝe
        assertEquals("aliakanalo:xyz", parsilo.konstruuId(kanalo, "aliakanalo:xyz", "2025-01-01", deArkivo = true))
        assertEquals("nuda-guid", parsilo.konstruuId(kanalo, "nuda-guid", "2025-01-01", deArkivo = true))
    }

    // === Regulo P6.1 — Ĝenerala parsado (La Malfamuloj, anchor.fm — G41-fiksaĵo) ===

    @Test
    fun parsasLamalfamulojn() = kotlinx.coroutines.test.runTest {
        val fluo = leguFiksaĵon("lamalfamuloj_feed.xml")
        val kanalo = Kanalo(
            slug = "lamalfamuloj",
            nomo = "La Malfamuloj",
            podkastaRssUrl = "https://anchor.fm/s/1e1d5f38/podcast/rss",
        )

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertTrue(elsendoj.size >= 114, "La Malfamuloj devas havi almenaŭ 114 elsendojn: ${elsendoj.size}")

        // La konata ero (docs/nova/04, ora test-tabelo): Thu, 26 Dec 2024,
        // daŭro 00:51:17, enclosure enhavanta 392138630…mp3
        val e2sp6gp = elsendoj.first { it.dato == "2024-12-26" }
        assertEquals(3_077L, e2sp6gp.daŭro, "Daŭro devas esti 00:51:17 = 3077 s")
        assertTrue(e2sp6gp.fluo.startsWith("https://"), "Stream devas esti https: ${e2sp6gp.fluo}")
        assertTrue(e2sp6gp.fluo.contains("392138630"), "Stream devas enhavi 392138630: ${e2sp6gp.fluo}")
        assertTrue(e2sp6gp.fluo.endsWith(".mp3"), "Stream devas finii per .mp3: ${e2sp6gp.fluo}")

        // G16: anchor.fm-eroj havas UUID-guidon → ID = <slug>:<guid> (unu prefikso)
        for (e in elsendoj) {
            assertTrue(e.id.startsWith("lamalfamuloj:"), "ID devas komenciĝi per 'lamalfamuloj:': ${e.id}")
            assertTrue(e.fluo.startsWith("https://"), "Ĉiuj fluoj devas esti https: ${e.fluo}")
        }
        assertEquals(elsendoj.size, elsendoj.map { it.id }.distinct().size, "ID-oj devas esti unikaj")
    }

    // === Regulo P6.1/P6.6 — HUMILOPINIE (ManchaPod, spreaker; C53) ===

    @Test
    fun parsasHumilopinion() = kotlinx.coroutines.test.runTest {
        val fluo = leguFiksaĵon("humilopinie_feed.xml")
        val kanalo = Kanalo(
            slug = "humilopinie",
            nomo = "HUMILOPINIE",
            podkastaRssUrl = "https://www.spreaker.com/show/6684993/episodes/feed",
            puriguModeloj = listOf("Enigu min en la debato:(?:(?!</ul>).)*?</ul>(<br />)?"),
        )

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertTrue(elsendoj.size >= 33, "HUMILOPINIE devas havi almenaŭ 33 elsendojn: ${elsendoj.size}")

        // La plej nova ero: "Jaroj kaj Jaroj", 2026-06-25, daŭro 70 s, spreaker-gvidilo
        val jaroj = elsendoj.first { it.titolo == "Jaroj kaj Jaroj" }
        assertEquals("humilopinie:https://api.spreaker.com/episode/72602928", jaroj.id)
        assertEquals("2026-06-25", jaroj.dato)
        assertEquals(70L, jaroj.daŭro, "Daŭro devas esti 70 s")
        assertTrue(jaroj.fluo.endsWith(".mp3"), "Fluo devas finii per .mp3: ${jaroj.fluo}")
        assertTrue(jaroj.fluo.contains("api.spreaker.com/download/episode/"), "Fluo: ${jaroj.fluo}")

        // P6.6: la purig-modelo forigas la ripetan "Enigu min en la debato"-blokon
        // el ĉiuj priskriboj (la temperita formo ne transiras alineojn)
        for (e in elsendoj) {
            assertTrue(e.priskribo?.contains("Enigu min en la debato") != true, "Priskribo devas esti purigita: ${e.priskribo?.take(60)}")
            assertTrue(e.id.startsWith("humilopinie:"), "ID devas komenciĝi per 'humilopinie:': ${e.id}")
            assertTrue(e.fluo.startsWith("https://"), "Fluo devas esti https: ${e.fluo}")
        }
        assertEquals(elsendoj.size, elsendoj.map { it.id }.distinct().size, "ID-oj devas esti unikaj")
    }

    // === Radio FM Esperanto (iVoox-RSS: CDATA-titoloj, enclosure-kun-302-alidirekto) ===

    @Test
    fun parsasRadioFmEsperanton() = kotlinx.coroutines.test.runTest {
        val fluo = leguFiksaĵon("radiofmkubo_feed.xml")
        val kanalo = Kanalo(
            slug = "radiofmkubo",
            nomo = "Radio FM Esperanto",
            podkastaRssUrl = "https://feeds.ivoox.com/feed_fg_f11930887_filtro_1.xml"
        )

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertTrue(elsendoj.size >= 30, "Radio FM Esperanto devas havi almenaŭ 30 elsendojn: ${elsendoj.size}")

        // La plej nova ero de la fiksaĵo: RHC-reludo de 2025-07-21, daŭro 26:59 = 1619 s
        val rhk = elsendoj.first { it.id == "radiofmkubo:https://www.ivoox.com/153431806" }
        assertTrue(rhk.titolo.contains("Radio Havano Kubo"), "Titolo: ${rhk.titolo}")
        assertEquals("2025-07-21", rhk.dato)
        assertEquals(1619L, rhk.daŭro, "Daŭro devas esti 1619 s (26:59)")
        assertTrue(rhk.fluo.endsWith("_feed_1.mp3"), "Fluo devas esti la iVoox-enclosure: ${rhk.fluo}")

        // iVoox-enclosure-oj estas stabilaj https-ligoj, kiuj redirektas (302) al
        // provizora subskribita audio.ivoox.com-URL — la ludilo devas sekvi alidirektojn
        for (e in elsendoj) {
            assertTrue(e.fluo.startsWith("https://www.ivoox.com/"), "Fluo devas esti https iVoox: ${e.fluo}")
            assertTrue(e.id.startsWith("radiofmkubo:"), "ID devas komenciĝi per 'radiofmkubo:': ${e.id}")
            assertNotNull(e.dato, "Dato ne estu nul por ${e.titolo.take(40)}")
        }
        assertEquals(elsendoj.size, elsendoj.map { it.id }.distinct().size, "ID-oj devas esti unikaj")
    }

    // === Panama Radio en Esperanto — ĝenerala parsado; propra fluo kun tri interplektitaj serioj ===
    // (Panama Raporto 2004–2005, Panama Radio 2010, nova serio ekde 2023 — eroj venas en fluo-ordo, ne laŭ dato)

    @Test
    fun parsasPanamaRadion() = kotlinx.coroutines.test.runTest {
        val fluo = leguFiksaĵon("panamaradio_feed.xml")
        val kanalo = Kanalo(
            slug = "panamaradio",
            nomo = "Panama Radio en Esperanto",
            podkastaRssUrl = "https://roberto.perez-franco.com/feeds/panama-radio-en-esperanto.xml"
        )

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(24, elsendoj.size, "La fiksaĵo havas 24 elsendojn")

        // La unua ero de la fluo: 1-a Elsendo de Panama Radio (2010-10-10, 6:04 = 364 s)
        val unua = elsendoj.first()
        assertEquals("1-a Elsendo", unua.titolo)
        assertEquals("2010-10-10", unua.dato)
        assertEquals(364L, unua.daŭro, "Daŭro devas esti 364 s (6:04)")
        assertTrue(unua.id.startsWith("panamaradio:"), "ID devas komenciĝi per 'panamaradio:': ${unua.id}")

        // La plej nova elsendo de la fiksaĵo: 7-a Elsendo (2023-11-04)
        val plejNova = elsendoj.first { it.dato == "2023-11-04" }
        assertEquals("7-a Elsendo", plejNova.titolo)
        assertTrue(plejNova.fluo.startsWith("https://roberto.au/media/podcasts/panama-radio-en-esperanto/"), "Fluo: ${plejNova.fluo}")
        assertTrue(plejNova.fluo.endsWith(".mp3"), "Fluo devas finii per .mp3: ${plejNova.fluo}")

        // Ĉiuj elsendoj venas de la propra roberto.au-gastiganto kaj havas datumojn
        for (e in elsendoj) {
            assertTrue(e.fluo.startsWith("https://roberto.au/media/podcasts/panama-radio-en-esperanto/"), "Fluo devas esti https roberto.au: ${e.fluo}")
            assertNotNull(e.dato, "Dato ne estu nul por ${e.titolo.take(40)}")
            assertTrue(e.priskribo?.isNotEmpty() == true, "Priskribo ne estu malplena por ${e.titolo}")
        }
        assertEquals(elsendoj.size, elsendoj.map { it.id }.distinct().size, "ID-oj devas esti unikaj")
    }

    // === Bonapineo / Minuto en Esperanto (PrestoCast; op3.dev-enclosure kun 302-alidirekto, UUID-guid) ===

    @Test
    fun parsasBonapineon() = kotlinx.coroutines.test.runTest {
        val fluo = leguFiksaĵon("bonapineo_feed.xml")
        val kanalo = Kanalo(
            slug = "bonapineo",
            nomo = "Minuto en Esperanto (Bonapineo)",
            podkastaRssUrl = "https://prestocast.com/bonapineo/feed",
            puriguModeloj = listOf("<p>Este es el episodio(?:(?!</p>).)*?</p>"),
        )

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(21, elsendoj.size, "La fiksaĵo havas 21 elsendojn")

        // La unua ero de la fluo: "21. Esperanto kaj Vikipedio" (2026-12-10, 0:42 = 42 s, UUID-guid)
        val unua = elsendoj.first()
        assertEquals("21. Esperanto kaj Vikipedio", unua.titolo)
        assertEquals("2026-12-10", unua.dato)
        assertEquals(42L, unua.daŭro, "Daŭro devas esti 42 s (0:42)")
        assertEquals("bonapineo:54eb6700-335a-48c6-9f08-1a32f0a309f2", unua.id)
        // op3.dev-enclosure redirektas (302) al prestocast.com — la ludilo devas sekvi alidirektojn
        assertTrue(unua.fluo.startsWith("https://op3.dev/e/https://prestocast.com/play/"), "Fluo: ${unua.fluo}")
        assertTrue(unua.fluo.endsWith(".m4a"), "Fluo devas fini per .m4a: ${unua.fluo}")

        // P6.6: la purig-modelo forigas la hispanan ŝablonan alineon el ĉiuj priskriboj
        for (e in elsendoj) {
            assertTrue(e.priskribo?.contains("Este es el episodio") != true, "Priskribo devas esti purigita: ${e.priskribo?.take(60)}")
            assertTrue(e.priskribo?.isNotEmpty() == true, "Priskribo ne estu malplena por ${e.titolo}")
            assertTrue(e.id.startsWith("bonapineo:"), "ID devas komenciĝi per 'bonapineo:': ${e.id}")
            assertTrue(e.fluo.startsWith("https://"), "Fluo devas esti https: ${e.fluo}")
            assertNotNull(e.dato, "Dato ne estu nul por ${e.titolo.take(40)}")
        }
        assertEquals(elsendoj.size, elsendoj.map { it.id }.distinct().size, "ID-oj devas esti unikaj")
    }

    // === Regulo P6.2 — Varsovia Vento (pluraj <audio> po ero) ===

    @Test
    fun parsasVarsoviaVenton() = kotlinx.coroutines.test.runTest {
        val fluo = leguFiksaĵon("varsoviavento_feed.xml")
        // La purigaj modeloj kiel en la vera kanalkonfiguro (regulo P6.6, PR #91).
        // Temperitaj modeloj (?:(?!</p>).) — ili ne povas transiri alineon.
        val kanalo = Kanalo(
            slug = "varsoviavento",
            nomo = "Varsovia Vento",
            podkastaRssUrl = "https://www.podkasto.net/feed/",
            puriguModeloj = listOf(
                "<audio .+?</audio>",
                "<p>(?:(?!</p>).)*?tempo-daŭro(?:(?!</p>).)*?</p>",
                "<p>(?:(?!</p>).)*?Subtenu nin(?:(?!</p>).)*?</p>",
            ),
        )

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        // Preciza kalkulo (PR #91): 10 eroj → 31 elsendoj (9 × 3 partoj + 182a × 4)
        assertEquals(31, elsendoj.size, "Varsovia Vento devas havi 31 elsendojn")

        // "La 185a elsendo" (2025-04-24) havas 3 partojn kun konataj fluoj
        val vv185 = elsendoj.filter { it.titolo.startsWith("La 185a elsendo") }
        assertEquals(3, vv185.size, "La 185a elsendo havas 3 partojn")
        assertEquals(
            listOf("varsoviavento:2025-04-24:1", "varsoviavento:2025-04-24:2", "varsoviavento:2025-04-24:3"),
            vv185.map { it.id },
        )
        assertEquals(
            listOf("1a parto", "2a parto", "3a parto"),
            vv185.map { it.titolo.removePrefix("La 185a elsendo ") },
        )
        assertTrue(vv185.all { it.fluo.contains("250424VVE185P1") || it.fluo.contains("250424VVE185P2") || it.fluo.contains("250424VVE185P3") },
            "La fluoj de la 185a devas esti VVE185P1/P2/P3: ${vv185.map { it.fluo }}")

        // Regres-kontrolo kontraŭ la malnova "<p>.+?FRazo.+?</p>"-formo: la enkonduka
        // alineo de la 185a-ero devas PLUVIVI la purigadon
        assertTrue(
            (vv185.first().priskribo ?: "").startsWith("Mikrofona renkontiĝo kun Matt"),
            "La enkonduko devas pluvivi: ${vv185.first().priskribo?.take(80)}",
        )

        // Bildeto: la unua bildo supre de la enhavo iĝas la bildeto de ĉiuj partoj.
        // Ĝi RESTAS en la priskribo-HTML — la bildo de Varsovia Vento apartenas al
        // sia priskriba teksto (bildo-kun-priskribo en la sama alineo)
        for (e in vv185) {
            assertEquals(
                "https://www.podkasto.net/wp-content/uploads/2025/04/matt_.jpg",
                e.bildoUrl,
                "La bildeto de la 185a devas esti la unua bildo de la enhavo",
            )
            assertTrue(
                (e.priskriboHtml ?: "").contains("matt_.jpg"),
                "La bildo devas resti en la priskribo-HTML: ${e.priskriboHtml?.take(120)}",
            )
        }
        // Ĉiuj eroj de la fiksaĵo havas almenaŭ unu bildon → ĉiu elsendo havas bildeton
        assertTrue(elsendoj.all { it.bildoUrl != null }, "Ĉiu Varsovia-Vento-elsendo devas havi bildeton")
        // Kaj la bildo restas en la priskribo-HTML de ĉiu elsendo
        for (e in elsendoj) {
            assertTrue(
                (e.priskriboHtml ?: "").contains(e.bildoUrl ?: "⟨neniu⟩"),
                "La bildo (${e.bildoUrl}) devas resti en la priskribo-HTML: ${e.priskriboHtml?.take(120)}",
            )
        }

        // Regulo P6.6 (PR #91): la priskribo estas purigata — neniu parto-listilo,
        // neniu reklamo, neniu enkonstruita <audio>-ludilo
        for (e in elsendoj) {
            val priskribo = e.priskribo ?: ""
            assertTrue(priskribo.isNotBlank(), "La priskribo devas havi veran enhavon post la purigado")
            assertFalse(priskribo.contains("tempo-daŭro"), "Parto-listilo devas esti purigita: ${priskribo.take(80)}")
            assertFalse(priskribo.contains("Subtenu nin"), "Reklamo devas esti purigita")
            assertFalse(priskribo.contains("elŝutu"), "Elŝut-ligiloj devas esti purigita")
            assertFalse((e.priskriboHtml ?: "").contains("<audio"), "Enkonstruita ludilo devas esti purigita")
        }

        // Ĉiuj ID-oj devas havi la formaton varsoviavento:yyyy-MM-dd:n
        for (e in elsendoj) {
            assertTrue(e.id.startsWith("varsoviavento:"), "ID: ${e.id}")
            assertTrue(e.kanaloSlug == "varsoviavento")
        }
    }

    // === Bildeto-elekto el la priskribo-HTML ===

    @Test
    fun ĝeneralaParsiloElektasBildetonElPriskriboHTML() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
              <channel>
                <item>
                  <title>Epizodo kun bildo en la priskribo</title>
                  <pubDate>Mon, 15 Jan 2024 12:00:00 +0000</pubDate>
                  <enclosure url="https://ekzemplo.com/ep1.mp3" type="audio/mpeg"/>
                  <description><![CDATA[<p><a href="https://ekzemplo.com/bildo.jpg"><img src="https://ekzemplo.com/bildo.jpg" width="500" height="300" /></a></p><p>Teksto pri la elsendo.</p>]]></description>
                </item>
                <item>
                  <title>Epizodo kun iTunes-bildo kaj emoji</title>
                  <itunes:image href="https://ekzemplo.com/emblemo.jpg"/>
                  <pubDate>Tue, 16 Jan 2024 12:00:00 +0000</pubDate>
                  <enclosure url="https://ekzemplo.com/ep2.mp3" type="audio/mpeg"/>
                  <description><![CDATA[<p>Bonan <img src="https://s.w.org/images/core/emoji/72x72/1f600.png" class="wp-smiley" width="72" height="72" /> tagon 🎵<img src="https://ekzemplo.com/emblemo.jpg" width="600" /></p>]]></description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val kanalo = Kanalo(slug = "ekzemplo", nomo = "Ekzemplo", podkastaRssUrl = "https://ekzemplo.com/fluo.xml")
        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(2, elsendoj.size, "Ambaŭ eroj devas esti parsataj")

        // Ero 1: neniuj <itunes:image> → la unua <img> de la priskribo iĝas la bildeto.
        // La HTML RESTAS NETUŜITA — la bildo ankaŭ plu aperas en la priskribo-HTML
        // (la detala ekrano deduobligas per montrado de la kanal-emblemo)
        val unua = elsendoj[0]
        assertEquals("https://ekzemplo.com/bildo.jpg", unua.bildoUrl)
        assertTrue((unua.priskriboHtml ?: "").contains("bildo.jpg"), "La bildo devas resti en la HTML")
        assertEquals("Teksto pri la elsendo.", unua.priskribo, "Priskribo: ${unua.priskribo}")

        // Ero 2: <itunes:image> restas la bildeto (la emoji ne taŭgas); la HTML
        // (kaj la emoji, kaj la bildeto) restas netuŝita
        val dua = elsendoj[1]
        assertEquals("https://ekzemplo.com/emblemo.jpg", dua.bildoUrl)
        assertTrue((dua.priskriboHtml ?: "").contains("emblemo.jpg"), "La bildo devas resti en la HTML")
        assertTrue((dua.priskriboHtml ?: "").contains("wp-smiley"), "La emoji devas resti en la enhavo: ${dua.priskriboHtml}")
    }

    @Test
    fun elektuBildetonSaltasOrnamajnBildetojn() {
        val html = """
            <p>Bonan <img src="https://s.w.org/images/core/emoji/72x72/1f600.png" class="wp-smiley" width="72" height="72" /> tagon</p>
            <p><img src="https://ekzemplo.com/eta.png" width="50" /> malgranda bildo</p>
            <p><img src="https://ekzemplo.com/bildo.png" width="500" height="300" /> la vera bildeto</p>
        """.trimIndent()

        // Smileyo (klaso) kaj eta bildo (width) estas preterpasataj; nur la vera bildo elektiĝas
        assertEquals("https://ekzemplo.com/bildo.png", parsilo.elektuBildeton(html))

        // Sen taŭga bildo: null
        assertNull(parsilo.elektuBildeton("<p>Nur teksto, neniu bildo.</p>"))

        // Jam donita bildeto (ekz. el <itunes:image>) havas prioritaton
        assertEquals(
            "https://ekzemplo.com/emblemo.jpg",
            parsilo.elektuBildeton(html, jamBildetoUrl = "https://ekzemplo.com/emblemo.jpg"),
        )
    }

    // === Regulo P6.4 — Vinilkosmo (ipernity-Atom) ===

    @Test
    fun parsasVinilkosmon() = kotlinx.coroutines.test.runTest {
        val fluo = leguFiksaĵon("vinilkosmo_feed.xml")
        // La puriga modelo kiel en la vera kanalkonfiguro (regulo P6.6, (PR #91))
        val kanalo = Kanalo(
            slug = "vinilkosmo",
            nomo = "Vinilkosmo",
            podkastaRssUrl = "http://api.ipernity.com/feed/doc?user_id=vinilkosmo&only=audio",
            puriguModeloj = listOf("""<p class="who">(?:(?!</p>).)*?</p>"""),
        )

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertTrue(elsendoj.isNotEmpty(), "Vinilkosmo devas havi elsendojn")

        // G29: la titolo venas el <title> de la ero — NE derivita el la enhavo
        // (antaŭe: "VINILKOSMO … has posted: …")
        val amsterdamo = elsendoj.first { it.titolo.contains("Amsterdam") }
        assertTrue(
            amsterdamo.titolo.contains("La Kompanoj kantas Brel"),
            "La titolo de la Amsterdam-ero venas el <title>: ${amsterdamo.titolo}",
        )
        for (e in elsendoj) {
            assertFalse(e.titolo.contains("has posted"), "Titolo ne devenu de la enhavo: ${e.titolo}")
        }

        // G15: la "<p class='who'>…has posted…</p>"-alineo estas purigata el la priskribo
        for (e in elsendoj) {
            assertFalse((e.priskribo ?: "").contains("has posted"), "Priskribo devas esti purigita")
        }

        // ID-formato: vk:<publikigita-sen-tempzono>
        for (e in elsendoj) {
            assertTrue(e.id.startsWith("vk:"), "ID devas komenciĝi per 'vk:': ${e.id}")
            assertTrue(e.fluo.contains("ipernity.com"), "Stream devas enhavi ipernity.com: ${e.fluo}")
            assertTrue(e.fluo.contains(".mp3"), "Stream devas enhavi .mp3: ${e.fluo}")
            assertTrue(e.dato.matches(Regex("\\d{4}-\\d{2}-\\d{2}")), "Dato: ${e.dato}")
        }
    }

    // === Regulo P6.5 — Titol-derivado ===

    @Test
    fun ignoruTitolonDerivasTitolonElPriskribo() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <item>
                  <title>2024-01-15</title>
                  <pubDate>Mon, 15 Jan 2024 12:00:00 +0000</pubDate>
                  <enclosure url="https://ekzemplo.com/epizodo.mp3" type="audio/mpeg"/>
                  <description><![CDATA[<p>Tio estas priskribo kun <b>HTML</b> etikedoj kaj ĝi estas sufiĉe longa por esti uzata kiel titolo anstataŭ la senutila dato en la titolo-kampo.</p>]]></description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val kanalo = Kanalo(
            slug = "muzaiko",
            nomo = "Muzaiko",
            ignoruTitolon = true
        )

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(1, elsendoj.size)
        val titolo = elsendoj[0].titolo
        assertTrue(titolo.contains("priskribo"), "Titolo devas veni el priskribo: $titolo")
        assertTrue(!titolo.contains("<"), "Titolo ne enhavas HTML: $titolo")
        assertTrue(titolo.length <= 200, "Titolo devas esti ≤ 200 signoj: ${titolo.length}")
    }

    @Test
    fun ignoruTitolonSenPriskriboRezervasAlOriginalaTitolo() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <item>
                  <title>2007-05-28</title>
                  <pubDate>Mon, 28 May 2007 12:00:00 +0000</pubDate>
                  <enclosure url="https://ekzemplo.com/epizodo.mp3" type="audio/mpeg"/>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val kanalo = Kanalo(
            slug = "3zzzenesperanto",
            nomo = "3ZZZ en Esperanto",
            ignoruTitolon = true
        )

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(1, elsendoj.size)
        assertEquals("2007-05-28", elsendoj[0].titolo)
    }

    // === Regulo P6.7 — Paĝigo ===

    @Test
    fun leguNextLinkElKernpunkto() = kotlinx.coroutines.test.runTest {
        val fluo = leguFiksaĵon("kernpunkto_feed.xml")

        val nextLink = parsilo.leguNextLink(fluo)

        assertNotNull(nextLink, "Kernpunkto devas havi next-link")
        assertTrue(nextLink.contains("paged=2"), "Next-link devas enhavi paged=2: $nextLink")
    }

    // === Sen fluo → forĵetu ===

    @Test
    fun eroSenStreamEstasForĵetita() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <item>
                  <title>Kun sono</title>
                  <pubDate>Mon, 15 Jan 2024 12:00:00 +0000</pubDate>
                  <enclosure url="https://ekzemplo.com/kun.mp3" type="audio/mpeg"/>
                  <description>Bona elsendo</description>
                </item>
                <item>
                  <title>Sen sono</title>
                  <pubDate>Tue, 16 Jan 2024 12:00:00 +0000</pubDate>
                  <description>Manka audio</description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val kanalo = Kanalo(slug = "test", nomo = "Test")
        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(1, elsendoj.size, "Nur ero kun fluo devas resti")
        assertEquals("Kun sono", elsendoj[0].titolo)
    }

    // === Dat-normigo ===

    @Test
    fun normigasRfc822Daton() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <item>
                  <title>Test</title>
                  <pubDate>Wed, 09 Nov 2022 20:59:06 +0000</pubDate>
                  <enclosure url="https://x.com/a.mp3" type="audio/mpeg"/>
                  <description>x</description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val kanalo = Kanalo(slug = "test", nomo = "Test")
        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(1, elsendoj.size)
        assertEquals("2022-11-09", elsendoj[0].dato)
    }

    @Test
    fun normigasDatonKunDupunktaTempzono() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <item>
                  <title>Test</title>
                  <pubDate>Thu, 01 Aug 2013 12:01:01 +02:00</pubDate>
                  <enclosure url="https://x.com/a.mp3" type="audio/mpeg"/>
                  <description>x</description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val kanalo = Kanalo(slug = "test", nomo = "Test")
        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(1, elsendoj.size)
        assertEquals("2013-08-01", elsendoj[0].dato)
    }

    @Test
    fun normigasIso8601Daton() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>Test</title>
                <published>2018-03-21T17:00:56+00:00</published>
                <link rel="enclosure" type="audio/mpeg" href="https://x.com/a.mp3"/>
                <content>x</content>
              </entry>
            </feed>
        """.trimIndent()

        val kanalo = Kanalo(slug = "test", nomo = "Test")
        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(1, elsendoj.size)
        assertEquals("2018-03-21", elsendoj[0].dato)
    }

    // === iTunes-daŭro ===

    @Test
    fun legasDaŭronFormatoHhMmSs() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
              <channel>
                <item>
                  <title>Test</title>
                  <pubDate>Wed, 09 Nov 2022 20:59:06 +0000</pubDate>
                  <enclosure url="https://x.com/a.mp3" type="audio/mpeg"/>
                  <itunes:duration>01:55:16</itunes:duration>
                  <description>x</description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val kanalo = Kanalo(slug = "test", nomo = "Test")
        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(1, elsendoj.size)
        assertEquals(6916L, elsendoj[0].daŭro)
    }

    @Test
    fun legasDaŭronFormatoSekundoj() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
              <channel>
                <item>
                  <title>Test</title>
                  <pubDate>Wed, 09 Nov 2022 20:59:06 +0000</pubDate>
                  <enclosure url="https://x.com/a.mp3" type="audio/mpeg"/>
                  <itunes:duration>3077</itunes:duration>
                  <description>x</description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val kanalo = Kanalo(slug = "test", nomo = "Test")
        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(1, elsendoj.size)
        assertEquals(3077L, elsendoj[0].daŭro)
    }

    // === Regulo P6.3 — Peranto (Esperanta Retradio) ===

    @Test
    fun parsasPeranton() = kotlinx.coroutines.test.runTest {
        val fluo = leguFiksaĵon("peranto_feed.xml")
        val kanalo = Kanalo(
            slug = "peranto",
            nomo = "Esperanta Retradio",
            podkastaRssUrl = "https://esperantaretradio.blogspot.com/feeds/posts/default",
            ignoruTitolon = true,
        )

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertTrue(elsendoj.isNotEmpty(), "Peranto devas havi elsendojn")
        println("Peranto: ${elsendoj.size} elsendoj")

        // Ĉiuj fluo-oj devas esti archive.org/download/...mp3
        for (e in elsendoj) {
            assertTrue(e.fluo.contains("archive.org/download/"), "Stream devas enhavi archive.org/download/: ${e.fluo}")
            assertTrue(e.fluo.endsWith(".mp3"), "Stream devas finii per .mp3: ${e.fluo}")
            assertTrue(e.id.startsWith("peranto:"), "ID devas komenciĝi per 'peranto:': ${e.id}")
            assertTrue(e.dato.matches(Regex("\\d{4}-\\d{2}-\\d{2}")), "Dato: ${e.dato}")
        }
    }

    @Test
    fun perantoArchiveOrgRekonstruasMallonganUrlon() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>Seksismo sabotas gruplaboron</title>
                <published>2025-05-03T08:00:00.001+02:00</published>
                <content type='html'>&lt;iframe src=&quot;https://archive.org/embed/seksismo_sabotas&quot;&gt;&lt;/iframe&gt;</content>
                <link rel="alternate" href="https://esperantaretradio.blogspot.com/2025/05/seksismo-sabotas-gruplaboron.html"/>
              </entry>
            </feed>
        """.trimIndent()

        val kanalo = Kanalo(slug = "peranto", nomo = "Peranto")
        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(1, elsendoj.size)
        assertEquals("https://archive.org/download/seksismo_sabotas/seksismo_sabotas.mp3", elsendoj[0].fluo)
        assertEquals("peranto:2025-05-03", elsendoj[0].id, "Sen guid la ID estas <slug>:<dato> (G16)")
    }

    @Test
    fun perantoKorektasOrkestroSkavidojj() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>Test</title>
                <published>2020-01-01T08:00:00.000+02:00</published>
                <content type='html'>&lt;iframe src=&quot;https://archive.org/embed/orkestro_sklavidojj&quot;&gt;&lt;/iframe&gt;</content>
              </entry>
            </feed>
        """.trimIndent()

        val kanalo = Kanalo(slug = "peranto", nomo = "Peranto")
        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(1, elsendoj.size)
        assertEquals("https://archive.org/download/orkestro_sklavidoj/orkestro_sklavidoj.mp3", elsendoj[0].fluo)
    }

    @Test
    fun perantoRekonstruasGoogleDriveUrlon() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>Test</title>
                <published>2020-06-15T08:00:00.000+02:00</published>
                <content type='html'>&lt;iframe src=&quot;https://drive.google.com/file/d/1ABC123XYZ/view&quot;&gt;&lt;/iframe&gt;</content>
              </entry>
            </feed>
        """.trimIndent()

        val kanalo = Kanalo(slug = "peranto", nomo = "Peranto")
        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(1, elsendoj.size)
        assertEquals("https://drive.google.com/u/1/uc?id=1ABC123XYZ&export=download", elsendoj[0].fluo)
    }

    @Test
    fun perantoSaltasNesubtenatajnGastigantojn() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>YouTube</title>
                <published>2020-01-01T08:00:00.000+02:00</published>
                <content type='html'>&lt;iframe src=&quot;https://www.youtube.com/embed/dQw4w9WgXcQ&quot;&gt;&lt;/iframe&gt;</content>
              </entry>
              <entry>
                <title>SoundCloud</title>
                <published>2020-01-02T08:00:00.000+02:00</published>
                <content type='html'>&lt;iframe src=&quot;https://w.soundcloud.com/player/?url=xyz&quot;&gt;&lt;/iframe&gt;</content>
              </entry>
              <entry>
                <title>Vimeo</title>
                <published>2020-01-03T08:00:00.000+02:00</published>
                <content type='html'>&lt;iframe src=&quot;https://vimeo.com/12345&quot;&gt;&lt;/iframe&gt;</content>
              </entry>
              <entry>
                <title>Bona</title>
                <published>2020-01-04T08:00:00.000+02:00</published>
                <content type='html'>&lt;iframe src=&quot;https://archive.org/embed/bona&quot;&gt;&lt;/iframe&gt;</content>
              </entry>
            </feed>
        """.trimIndent()

        val kanalo = Kanalo(slug = "peranto", nomo = "Peranto")
        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(1, elsendoj.size, "Nur archive.org-ero devas resti")
        assertEquals("Bona", elsendoj[0].titolo)
    }

    @Test
    fun perantoSaltasKonatajnMalplenajnDatojn() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>Malplena1</title>
                <published>2019-11-08T08:00:00.000+02:00</published>
                <content type='html'>&lt;iframe src=&quot;https://archive.org/embed/xxx&quot;&gt;&lt;/iframe&gt;</content>
              </entry>
              <entry>
                <title>Malplena2</title>
                <published>2019-09-29T08:00:00.000+02:00</published>
                <content type='html'>&lt;iframe src=&quot;https://archive.org/embed/yyy&quot;&gt;&lt;/iframe&gt;</content>
              </entry>
              <entry>
                <title>Bona</title>
                <published>2020-01-04T08:00:00.000+02:00</published>
                <content type='html'>&lt;iframe src=&quot;https://archive.org/embed/bona&quot;&gt;&lt;/iframe&gt;</content>
              </entry>
            </feed>
        """.trimIndent()

        val kanalo = Kanalo(slug = "peranto", nomo = "Peranto")
        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(1, elsendoj.size, "Malplenaj datoj devas esti saltitaj")
        assertEquals("Bona", elsendoj[0].titolo)
    }

    @Test
    fun perantoSenIframeEstasSaltita() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>Sen iframe</title>
                <published>2020-01-01T08:00:00.000+02:00</published>
                <content type='html'>Neniu iframe ĉi tie</content>
              </entry>
            </feed>
        """.trimIndent()

        val kanalo = Kanalo(slug = "peranto", nomo = "Peranto")
        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(0, elsendoj.size, "Ero sen iframe devas esti saltita")
    }

    /**
     * La MP3-dosiernomo ene de archive.org-arkivaĵo ne ĉiam egalas al la identigilo:
     * `malapero-benda-3` enhavas `Malapero_Benda3.mp3`. La parsilo devas demandi
     * la API de metadatumoj kaj uzi la veran dosiernomon (regulo P6.3).
     */
    @Test
    fun perantoArchiveOrgUzasVeraDosiernomonElMetadatumoj() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>Malapero de aktoro Benda (3/3)</title>
                <published>2026-09-13T08:00:00.000+02:00</published>
                <content type='html'>&lt;iframe src=&quot;https://archive.org/embed/malapero-benda-3&quot;&gt;&lt;/iframe&gt;</content>
              </entry>
            </feed>
        """.trimIndent()

        val kanalo = Kanalo(slug = "peranto", nomo = "Peranto")
        val elsendoj = parsilo.parsuRss(fluo, kanalo) { url ->
            // Falsa httpKliento: nur petoj pri metadatumoj estas atendataj
            assertEquals("https://archive.org/metadata/malapero-benda-3", url)
            """
                {"files":[
                  {"name":"Malapero_Benda3.mp3","source":"original","format":"VBR MP3"},
                  {"name":"Malapero_Benda3.png","source":"derivative","format":"PNG"},
                  {"name":"Malapero_Benda3_spectrogram.png","source":"derivative","format":"Spectrogram"}
                ]}
            """.trimIndent()
        }

        assertEquals(1, elsendoj.size)
        assertEquals(
            "https://archive.org/download/malapero-benda-3/Malapero_Benda3.mp3",
            elsendoj[0].fluo,
            "Devas uzi la veran dosiernomon el la metadatumoj, ne la divenitan"
        )
    }

    /** Se la peto pri metadatumoj eraras (CORS, senrete), la elsendo tamen aperas kun la divenita URL (regulo A4). */
    @Test
    fun perantoArchiveOrgTolerasMetadatanEraron() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>Test</title>
                <published>2026-09-13T08:00:00.000+02:00</published>
                <content type='html'>&lt;iframe src=&quot;https://archive.org/embed/malapero-benda-3&quot;&gt;&lt;/iframe&gt;</content>
              </entry>
            </feed>
        """.trimIndent()

        val kanalo = Kanalo(slug = "peranto", nomo = "Peranto")
        // Kiel la Js-motoro: ĵetas kotlin.Error (ne Exception) ĉe reteraroj
        val elsendoj = parsilo.parsuRss(fluo, kanalo) { throw Error("Fail to fetch") }

        assertEquals(1, elsendoj.size)
        assertEquals(
            "https://archive.org/download/malapero-benda-3/malapero-benda-3.mp3",
            elsendoj[0].fluo,
            "Reteraro devas retrofali al la divenita dosiernomo"
        )
    }

    /** Malplena aŭ rompita respondo pri metadatumoj → retrofalo al la divenita dosiernomo. */
    @Test
    fun perantoArchiveOrgMalplenajMetadatumojRetrofalas() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>Test</title>
                <published>2026-09-13T08:00:00.000+02:00</published>
                <content type='html'>&lt;iframe src=&quot;https://archive.org/embed/neniomp3-arkivo&quot;&gt;&lt;/iframe&gt;</content>
              </entry>
            </feed>
        """.trimIndent()

        val kanalo = Kanalo(slug = "peranto", nomo = "Peranto")
        val elsendoj = parsilo.parsuRss(fluo, kanalo) { "{}" }

        assertEquals(1, elsendoj.size)
        assertTrue(elsendoj[0].fluo.endsWith("/neniomp3-arkivo.mp3"), "Devas retrofali al la divenita nomo: ${elsendoj[0].fluo}")
    }

    /** Peto pri metadatumoj kiu daŭras tro longe → tempolimo, retrofalo al la divenita dosiernomo. */
    @Test
    fun perantoArchiveOrgMetadatumojPetoTranslimas() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>Test</title>
                <published>2026-09-13T08:00:00.000+02:00</published>
                <content type='html'>&lt;iframe src=&quot;https://archive.org/embed/malapero-benda-3&quot;&gt;&lt;/iframe&gt;</content>
              </entry>
            </feed>
        """.trimIndent()

        val kanalo = Kanalo(slug = "peranto", nomo = "Peranto")
        // La falsa kliento pendegas preter la limtempo (runTest uzas virtualan horloĝon)
        val elsendoj = parsilo.parsuRss(fluo, kanalo) { _ ->
            kotlinx.coroutines.delay(RssParsilo.METADATUMOJ_LIMTEMPO_MS + 1_000)
            """{"files":[{"name":"Malapero_Benda3.mp3","source":"original"}]}"""
        }

        assertEquals(1, elsendoj.size)
        assertEquals(
            "https://archive.org/download/malapero-benda-3/malapero-benda-3.mp3",
            elsendoj[0].fluo,
            "Translima peto pri metadatumoj devas retrofali al la divenita nomo"
        )
    }

    // === HTML-stripa bug-riparo ===

    @Test
    fun ĝeneralaParsiloTraktasEntioEskapitanHtml() = kotlinx.coroutines.test.runTest {
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <item>
                  <title>Test</title>
                  <pubDate>Wed, 09 Nov 2022 20:59:06 +0000</pubDate>
                  <enclosure url="https://x.com/a.mp3" type="audio/mpeg"/>
                  <description>&lt;p&gt;Hello &lt;b&gt;world&lt;/b&gt;&lt;/p&gt;</description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val kanalo = Kanalo(slug = "test", nomo = "Test")
        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(1, elsendoj.size)
        val priskribo = elsendoj[0].priskribo
        assertNotNull(priskribo)
        assertTrue(priskribo!!.contains("Hello"), "Priskribo devas enhavi 'Hello': $priskribo")
        assertTrue(priskribo.contains("world"), "Priskribo devas enhavi 'world': $priskribo")
        assertFalse(priskribo.contains("<"), "Priskribo ne enhavas HTML-etikedojn: $priskribo")
        // priskriboHtml devas enhavi la etikedojn
        val html = elsendoj[0].priskriboHtml
        assertNotNull(html, "priskriboHtml ne estu nul")
        assertTrue(html!!.contains("<p>"), "priskriboHtml devas enhavi <p>: $html")
        assertTrue(html.contains("<b>"), "priskriboHtml devas enhavi <b>: $html")
    }

    @Test
    fun puriguHtmlTraktasDuobleEskapitanEniron() = kotlinx.coroutines.test.runTest {
        val eniro = "&lt;p&gt;Test&lt;/p&gt;"
        val rezulto = parsilo.puriguHtml(eniro)
        assertEquals("Test", rezulto, "puriguHtml devas forigi duoble-eskapitan HTML-on: $rezulto")
    }

    @Test
    fun purigAntaŭfiltriloTrovasNurNeprasLiteralojn() {
        val temperita = "<p>(?:(?!</p>).)*?tempo-daŭro(?:(?!</p>).)*?</p>"
        assertTrue(parsilo.mankasNeprasLiteralo(temperita, "<p>Alia teksto</p>"))
        assertFalse(parsilo.mankasNeprasLiteralo(temperita, "<p>La tempo-daŭro estas 10 minutoj</p>"))
        assertTrue(parsilo.mankasNeprasLiteralo("<audio .+?</audio>", "<p>Sen ludilo</p>"))
        assertFalse(parsilo.mankasNeprasLiteralo("<audio .+?</audio>", "<audio src=\"x\"></audio>"))

        // Nedevigaj grupoj, alternativoj, eskapitaj signoj kaj krampoj devas malŝalti la
        // filtrilon — ĝi ne rajtas supozi literon, kiu eble ne estas nepra.
        assertFalse(parsilo.mankasNeprasLiteralo("(<ekzemplo>)?(?:(?!</p>).)*?", ""))
        assertFalse(parsilo.mankasNeprasLiteralo("ekzemplo|(?:(?!</p>).)*?", ""))
        assertFalse(parsilo.mankasNeprasLiteralo("ekzemplo\\.(?:(?!</p>).)*?", ""))
        assertFalse(parsilo.mankasNeprasLiteralo("ekzemplo{2}(?:(?!</p>).)*?", ""))
        assertFalse(parsilo.mankasNeprasLiteralo("(?i)ekzemplo", "EKZEMPLO"))
        assertFalse(parsilo.mankasNeprasLiteralo("(ekzemplo", ""))
    }

    @Test
    fun vinilkosmoHavasNeMalplenanPriskribon() = kotlinx.coroutines.test.runTest {
        val fluo = leguFiksaĵon("vinilkosmo_feed.xml")
        val kanalo = Kanalo(
            slug = "vinilkosmo",
            nomo = "Vinilkosmo",
            podkastaRssUrl = "http://api.ipernity.com/feed/doc?user_id=vinilkosmo&only=audio"
        )

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertTrue(elsendoj.isNotEmpty())
        for (e in elsendoj) {
            assertNotNull(e.priskribo, "Priskribo ne estu nul por ${e.id}")
            assertTrue(e.priskribo!!.isNotEmpty(), "Priskribo ne estu malplena por ${e.id}")
        }
    }

    @Test
    fun puriguHtmlKunEtikedojnForigasDanĝerajnEtikedojn() = kotlinx.coroutines.test.runTest {
        val eniro = "<p>Hi</p><script>alert(1)</script><iframe src='evil.com'></iframe>"
        val rezulto = parsilo.puriguHtmlKunEtikedojn(eniro)
        assertFalse(rezulto.contains("<script"), " Rezulto ne enhavas <script>: $rezulto")
        assertFalse(rezulto.contains("<iframe"), "Rezulto ne enhavas <iframe>: $rezulto")
        assertTrue(rezulto.contains("Hi"), "Rezulto devas enhavi 'Hi': $rezulto")
        assertTrue(rezulto.contains("<p>"), "Rezulto devas konservi <p>: $rezulto")
    }

    // === (PR #89) — nur http(s)-fluoj el nefidinda RSS ===

    @Test
    fun forĵasElsendojnKunNeRetajSkemoj() = kotlinx.coroutines.test.runTest {
        // file://, content:// kaj javascript:// el difektita/malica fluo ne estu ludeblaj:
        // ExoPlayer/Coil scipovas malfermi file:// kaj content://
        val rss = """
            <?xml version="1.0"?><rss version="2.0"><channel><title>T</title>
            <item><title>Bona</title><pubDate>Wed, 1 Jan 2025 00:00:00 +0000</pubDate>
              <enclosure url="https://x.example/bona.mp3" type="audio/mpeg"/></item>
            <item><title>Dosiero</title><pubDate>Thu, 2 Jan 2025 00:00:00 +0000</pubDate>
              <enclosure url="file:///data/data/sekreto.mp3" type="audio/mpeg"/></item>
            <item><title>Content</title><pubDate>Fri, 3 Jan 2025 00:00:00 +0000</pubDate>
              <enclosure url="content://media/external/audio/1" type="audio/mpeg"/></item>
            <item><title>Skripto</title><pubDate>Sat, 4 Jan 2025 00:00:00 +0000</pubDate>
              <enclosure url="javascript:alert(1)" type="audio/mpeg"/></item>
            </channel></rss>
        """.trimIndent()
        val kanalo = Kanalo(slug = "test", nomo = "Test")

        val elsendoj = parsilo.parsuRss(rss, kanalo)

        assertEquals(1, elsendoj.size, "Nur la https-fluo devas resti: ${elsendoj.map { it.titolo }}")
        assertEquals("Bona", elsendoj[0].titolo)
    }

    @Test
    fun saniguRetUrlonNuligasNepermesatajnSkemojn() {
        assertEquals("https://x.example/a.mp3", parsilo.saniguRetUrlon("https://x.example/a.mp3"))
        assertEquals("http://x.example/a.mp3", parsilo.saniguRetUrlon(" http://x.example/a.mp3 "))
        assertNull(parsilo.saniguRetUrlon("file:///sekreto"))
        assertNull(parsilo.saniguRetUrlon("content://media/1"))
        assertNull(parsilo.saniguRetUrlon("intent://malico/#Intent;end"))
        assertNull(parsilo.saniguRetUrlon("javascript:alert(1)"))
        assertNull(parsilo.saniguRetUrlon(""))
        assertNull(parsilo.saniguRetUrlon(null))
    }

    // === (PR #89) — ligilo-sanigado en priskriboj ===

    @Test
    fun puriguHtmlForigasDanxerajnLigilojn() {
        val html = "<p>Saluton " +
            "<a href=\"intent://malico/#Intent;action=android.intent.action.CALL;end\">voku</a>" +
            "<a href=\"JaVaScRiPt:alert(1)\">kliku</a>" +
            "<a href=\"data:text/html;base64,PHNjcmlwdD4=\">datumo</a>" +
            "<a href=\"https://bone.example/paĝo\">ĝusta ligilo</a></p>"
        val purigita = parsilo.puriguHtmlKunEtikedojn(html)
        assertFalse(purigita.contains("intent://"), "intent:// devas esti forigita: $purigita")
        assertFalse(purigita.lowercase().contains("javascript:"), "javascript: devas esti forigita: $purigita")
        assertFalse(purigita.contains("data:text/html"), "data:-URL devas esti forigita: $purigita")
        assertTrue(purigita.contains("https://bone.example/paĝo"), "http(s)-ligilo devas resti: $purigita")
    }

    // === (PR #91) — <audio>-rezervo ene de la priskribo-HTML ===

    @Test
    fun aŭdioFallbackElPriskriboHtml() = kotlinx.coroutines.test.runTest {
        // Regulo P6.1.4: fluo kies sola sono estas en <audio><source> ene de la priskribo
        // (CDATA/eskapita) — antaŭe la serĉo okazis en la XML-dokumento kaj trovis nenion
        val rss = """
            <?xml version="1.0"?><rss version="2.0"><channel><title>T</title>
            <item><title>Kun sono en priskribo</title>
              <pubDate>Wed, 1 Jan 2025 00:00:00 +0000</pubDate>
              <description><![CDATA[<p>Aŭdu: <audio><source src="https://x.example/sono.mp3" type="audio/mpeg"></audio></p>]]></description>
            </item>
            </channel></rss>
        """.trimIndent()
        val kanalo = Kanalo(slug = "test", nomo = "Test")

        val elsendoj = parsilo.parsuRss(rss, kanalo)

        assertEquals(1, elsendoj.size, "La ero devas esti trovita per la priskribo-<audio>")
        assertEquals("https://x.example/sono.mp3", elsendoj[0].fluo)
    }

    // === (PR #91) — ĝenerala salto-listo de nesubtenataj gastigantoj ===

    @Test
    fun forĵasElsendojnKunNesubtenatajGastigantoj() = kotlinx.coroutines.test.runTest {
        val rss = """
            <?xml version="1.0"?><rss version="2.0"><channel><title>T</title>
            <item><title>Bona</title><pubDate>Wed, 1 Jan 2025 00:00:00 +0000</pubDate>
              <enclosure url="https://x.example/bona.mp3" type="audio/mpeg"/></item>
            <item><title>YouTube</title><pubDate>Thu, 2 Jan 2025 00:00:00 +0000</pubDate>
              <enclosure url="https://www.youtube.com/watch?v=abc" type="video/mpeg"/></item>
            <item><title>SoundCloud</title><pubDate>Fri, 3 Jan 2025 00:00:00 +0000</pubDate>
              <enclosure url="https://soundcloud.com/uzanto/kanto" type="audio/mpeg"/></item>
            <item><title>Vimeo</title><pubDate>Sat, 4 Jan 2025 00:00:00 +0000</pubDate>
              <enclosure url="https://vimeo.com/12345" type="video/mp4"/></item>
            </channel></rss>
        """.trimIndent()
        val kanalo = Kanalo(slug = "test", nomo = "Test")

        val elsendoj = parsilo.parsuRss(rss, kanalo)

        assertEquals(listOf("Bona"), elsendoj.map { it.titolo },
            "Nur la ludebla fluo devas resti (video-gastigantoj estas saltataj)")
    }

    // === (PR #91) — dato-, daŭro- kaj enclosure-randaĵoj ===

    @Test
    fun normigasDatojnSenTempoKajKunKvarliteraMonato() {
        // "2024-01-05" sen T — antaŭe la tuta ero estis forĵetita (return null)
        assertEquals("2024-01-05", parsilo.normigiDaton("2024-01-05"))
        // "Sept" (4 literoj) — antaŭe ne rekonita
        assertEquals("2024-09-05", parsilo.normigiDaton("5 Sept 2024"))
        // ...kaj la 3-literaj formoj daŭre funkcias
        assertEquals("2025-04-24", parsilo.normigiDaton("Thu, 24 Apr 2025 12:00:00 +0000"))
        assertNull(parsilo.normigiDaton("ne estas dato"))
    }

    @Test
    fun leguDaŭronKunFrakciajSekundoj() {
        assertEquals(3_077L, parsilo.leguDaŭron("00:51:17.47"))
        assertEquals(3_077L, parsilo.leguDaŭron("00:51:17"))
        assertEquals(90L, parsilo.leguDaŭron("1:30"))
        assertNull(parsilo.leguDaŭron("abc"))
    }

    @Test
    fun preferasAŭdianEnclosure() = kotlinx.coroutines.test.runTest {
        // Iuj fluoj metas bild-enclosure unue — la audio devas veni unue (PR #91)
        val rss = """
            <?xml version="1.0"?><rss version="2.0"><channel><title>T</title>
            <item><title>Bilda unue</title><pubDate>Wed, 1 Jan 2025 00:00:00 +0000</pubDate>
              <enclosure url="https://x.example/bildo.jpg" type="image/jpeg" length="1000"/>
              <enclosure url="https://x.example/sono.mp3" type="audio/mpeg" length="999999"/>
            </item>
            </channel></rss>
        """.trimIndent()
        val kanalo = Kanalo(slug = "test", nomo = "Test")

        val elsendoj = parsilo.parsuRss(rss, kanalo)

        assertEquals(1, elsendoj.size)
        assertEquals("https://x.example/sono.mp3", elsendoj[0].fluo,
            "La audio-enclosure devas esti preferata super la bildo")
    }

    // === Kruda ne-XML-a entito (&nbsp;) rekte en la fluo (C44g) ===

    @Test
    fun krudaNbspEnFluoNeRompasParsadon() = kotlinx.coroutines.test.runTest {
        val fluo = leguFiksaĵon("kruda-nbsp.xml")
        val kanalo = Kanalo(slug = "nbsptesto", nomo = "NBSP-Testo", podkastaRssUrl = "https://ekzemplo.test/feed")

        val elsendoj = parsilo.parsuRss(fluo, kanalo)

        assertEquals(1, elsendoj.size)
        assertTrue(elsendoj[0].titolo.contains("42"), "titolo: ${elsendoj[0].titolo}")
        assertEquals("https://ekzemplo.test/e42.mp3", elsendoj[0].fluo)
    }
}
