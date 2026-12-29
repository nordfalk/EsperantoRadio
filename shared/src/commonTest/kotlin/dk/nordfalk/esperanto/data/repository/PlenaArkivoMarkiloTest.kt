package dk.nordfalk.esperanto.data.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * La servilo (FluSkribilo) markas la LIMIGITAN publikan fluon `<slug>.xml` per
 * `<atom:link rel="alternate" type="application/rss+xml" title="Plena arkivo" href="…_plena.xml"/>`
 * — nur kiam la arkivo havas pli ol MAKS_ELSENDOJ_EN_ARKIVO (100) elsendojn
 * (2026-12-03/04, PR #231). Ĉi tiuj testoj kontrolas la elĉerpadon de tiu URL
 * el la kruda fluo ([elĉerpuPlenanArkivanUrl]).
 */
class PlenaArkivoMarkiloTest {

    @Test
    fun servilaMarkiloElĉerpitas() {
        // Ĝuste la formato, kiun FluSkribilo skribas (ordo de la atributoj: rel, type, title, href)
        val fluo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd" xmlns:atom="http://www.w3.org/2005/Atom" xml:lang="eo">
              <channel>
                <title><![CDATA[Pola Retradio]]></title>
                <!-- Ĉi tiu fluo enhavas nur parton de la arkivo (la plej novaj elsendoj). -->
                <atom:link rel="alternate" type="application/rss+xml" title="Plena arkivo" href="https://javabog.dk/esperanto-radio/kanaloj/polaretradio_plena.xml"/>
                <item><title>Ero</title><guid>polaretradio:https://fonto.example/a</guid></item>
              </channel>
            </rss>
        """.trimIndent()

        assertEquals(
            "https://javabog.dk/esperanto-radio/kanaloj/polaretradio_plena.xml",
            elĉerpuPlenanArkivanUrl(fluo),
        )
    }

    @Test
    fun markiloKunHrefUnueElĉerpitas() {
        // La ordo de la atributoj estas liberaj — href povas stari unue
        val fluo = """<rss version="2.0" xmlns:atom="http://www.w3.org/2005/Atom"><channel>
            <atom:link href="https://ekzemplo.example/kanaloj/ekzemplo_plena.xml" title="Plena arkivo" rel="alternate"/>
            </channel></rss>"""

        assertEquals(
            "https://ekzemplo.example/kanaloj/ekzemplo_plena.xml",
            elĉerpuPlenanArkivanUrl(fluo),
        )
    }

    @Test
    fun fluoSenMarkiloRedonasNull() {
        val fluo = """<?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xml:lang="eo"><channel><title>Testa</title>
            <item><title>Ero</title><guid>testa:x</guid></item>
            </channel></rss>"""

        assertNull(elĉerpuPlenanArkivanUrl(fluo))
    }

    @Test
    fun aliajAtomLigilojNeKongruas() {
        // ekz. kernpunkto: atom:link rel="alternate" pri m4a/opus-varioj de la fluo mem
        val fluo = """<rss version="2.0" xmlns:atom="http://www.w3.org/2005/Atom"><channel>
            <atom:link rel="alternate" type="application/rss+xml" title="kern.punkto (m4a)" href="https://kern.punkto.info/feed/m4a/" />
            <atom:link rel="self" type="application/rss+xml" href="https://kern.punkto.info/feed/" />
            </channel></rss>"""

        assertNull(elĉerpuPlenanArkivanUrl(fluo))
    }

    @Test
    fun dataHrefNeKongruas() {
        // Nura "href" post spaco kongruas — ne ekz. data-href
        val fluo = """<rss version="2.0" xmlns:atom="http://www.w3.org/2005/Atom"><channel>
            <atom:link rel="alternate" data-href="https://ekzemplo.example/falsa_plena.xml" href="https://ekzemplo.example/reala.xml"/>
            </channel></rss>"""

        assertNull(elĉerpuPlenanArkivanUrl(fluo))
    }
}
