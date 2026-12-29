package dk.nordfalk.esperanto.server

import dk.nordfalk.esperanto.data.config.KanalAgordoLeganto
import dk.nordfalk.esperanto.data.config.alKanalo
import dk.nordfalk.esperanto.domain.model.PlenaArkivaAnkro
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * ArkivKontoj — la (D, N)-ankro, kiun la konstruilo enmetas en la PUBLIKIGATAN
 * kanalkonfiguron, por ke la apo kalkulu la realan totalon da elsendoj
 * (vidu la KDoc de [ArkivKontoj]).
 *
 * Ĉi tie konscie neniu dorsostreko: la fiksaĵo kaj la asertoj uzas krudajn
 * ĉenojn kun realaj taboj kaj linisaltoj.
 */
class ArkivKontojTest {

    /** Minimuma purigita konfiguro kun tri kanaloj (tab-indento, kiel la vera). */
    private val provaKonfiguro = """
{
	"kanaloj": [
		{
			"kodo": "alfa",
			"nomo": "Alfa",
			"elsendojRssUrl": "https://alfa.example/feed/",
			"emblemoUrl": "https://alfa.example/logo.png"
		}
	,{
			"kodo": "beta",
			"nomo": "Beta",
			"elsendojRssUrl": "https://beta.example/feed/",
			"arkivo": {
				"maksPaĝoj": 25
			}
		}
	,{
			"kodo": "gama",
			"nomo": "Gama",
			"elsendojHtmlUrl": "https://gama.example/podkastoj",
			"uziWebViewPorElsendo": false
		}
	]
}
"""

    private val kontoj = mapOf(
        "alfa" to ("2026-09-26" to 1250),
        "beta" to ("2026-09-26" to 7),
        "gama" to ("2026-09-26" to 9),
    )

    @Test
    fun kalkuluRedonasNullSeNeLimigita() {
        assertNull(ArkivKontoj.kalkulu(listOf("2020-01-01"), limigita = false, hodiau = LocalDate.of(2026, 12, 26)))
    }

    @Test
    fun kalkuluKalkulasAnkronKajNombon() {
        val datoj = listOf(
            "2026-12-01", "2026-10-01", // post la ankro (2026-09-26)
            "2026-09-26",               // ĝuste je la ankro — NE en N (dato < D)
            "2026-09-25", "2020-05-05", // antaŭ la ankro → N = 2
        )
        val paro = ArkivKontoj.kalkulu(datoj, limigita = true, hodiau = LocalDate.of(2026, 12, 26))
        assertEquals("2026-09-26" to 2, paro)
    }

    @Test
    fun enmetuKajElprenuRondiro() {
        val kunKontoj = ArkivKontoj.enmetu(provaKonfiguro, kontoj)

        // Sen `arkivo`: la ankro staras tuj post la RSS-font-URL.
        val atendataAlfa = """
			"elsendojRssUrl": "https://alfa.example/feed/",
			"plenaArkivaAnkro": {
				"antaŭDato": "2026-09-26",
				"elsendoNombro": 1250
			},
			"emblemoUrl": "https://alfa.example/logo.png"
"""
        assertTrue(atendataAlfa in kunKontoj, kunKontoj)

        // Kun `arkivo`: la ankro staras tuj ANTAŬ tiu objekto.
        val atendataBeta = """
			"plenaArkivaAnkro": {
				"antaŭDato": "2026-09-26",
				"elsendoNombro": 7
			},
			"arkivo": {
"""
        assertTrue(atendataBeta in kunKontoj, kunKontoj)

        // Ankaŭ HTML-fonto sen RSS sekvas la saman regulon.
        val atendataGama = """
			"elsendojHtmlUrl": "https://gama.example/podkastoj",
			"plenaArkivaAnkro": {
				"antaŭDato": "2026-09-26",
				"elsendoNombro": 9
			},
			"uziWebViewPorElsendo": false
"""
        assertTrue(atendataGama in kunKontoj, kunKontoj)

        assertEquals(kontoj, ArkivKontoj.elprenu(kunKontoj))
        assertEquals(3, Regex("\"plenaArkivaAnkro\"").findAll(kunKontoj).count())
        assertFalse("arkivoAntaŭDato" in kunKontoj)
        assertFalse("arkivoAntaŭNombro" in kunKontoj)
        assertEquals(kunKontoj, ArkivKontoj.enmetu(kunKontoj, kontoj), "Ripeta rulo estu idempotenta")
    }

    @Test
    fun enmetuMigrasHerizitajnPlatajnKampojn() {
        val heredita = provaKonfiguro
            .replace(
                "\t\t\t\"kodo\": \"alfa\",\n",
                "\t\t\t\"kodo\": \"alfa\",\n" +
                    "\t\t\t\"arkivoAntaŭDato\": \"2020-01-01\",\n" +
                    "\t\t\t\"arkivoAntaŭNombro\": 1,\n",
            )
            .replace(
                "\t\t\t\"kodo\": \"beta\",\n",
                "\t\t\t\"kodo\": \"beta\",\n" +
                    "\t\t\t\"arkivoAntaŭDato\": \"2020-01-01\",\n" +
                    "\t\t\t\"arkivoAntaŭNombro\": 2,\n",
            )
        val novaKontoj = mapOf(
            "alfa" to ("2026-09-26" to 1250),
            "beta" to ("2026-09-26" to 7),
        )

        val migrita = ArkivKontoj.enmetu(heredita, novaKontoj)

        assertEquals(novaKontoj, ArkivKontoj.elprenu(migrita))
        assertFalse("arkivoAntaŭDato" in migrita)
        assertFalse("arkivoAntaŭNombro" in migrita)
        assertEquals(migrita, ArkivKontoj.enmetu(migrita, novaKontoj))
    }

    @Test
    fun enmetuNeTuŝasKanalojnSenKonto() {
        val kunKontoj = ArkivKontoj.enmetu(provaKonfiguro, mapOf("alfa" to ("2026-09-26" to 1250)))
        assertEquals(mapOf("alfa" to ("2026-09-26" to 1250)), ArkivKontoj.elprenu(kunKontoj))
    }

    @Test
    fun enmetuPreterlasasNekonatanSlugon() {
        val rezulto = ArkivKontoj.enmetu(provaKonfiguro, mapOf("forigita" to ("2026-09-26" to 5)))
        assertEquals(provaKonfiguro, rezulto)
    }

    @Test
    fun enmetuKonservasSpacanIndenton() {
        // La reala `humilopinie` uzas spacojn anstataŭ taboj. Ĉiu nivelo ricevu
        // kvar spacojn, kaj la rezulto restu strikte valida JSON.
        val spaca = provaKonfiguro.replace("\t", "    ")
        val rezulto = ArkivKontoj.enmetu(spaca, kontoj)

        assertEquals(kontoj, ArkivKontoj.elprenu(rezulto))
        assertFalse("\t" in rezulto)
        assertEquals(rezulto, ArkivKontoj.enmetu(rezulto, kontoj), "Ankaŭ la spaca formato estu idempotenta")
    }

    @Test
    fun enmetuĴetasEraronCeFuŝaKodoLinio() {
        // „kodo“ ekzistas, sed mankas la postulata komo — tio estas vera
        // formatŝanĝo, kiun ni ne silente preterlasu.
        val fuŝa = provaKonfiguro.replace("\"kodo\": \"alfa\",", "\"kodo\": \"alfa\"")
        assertFailsWith<IllegalStateException> {
            ArkivKontoj.enmetu(fuŝa, mapOf("alfa" to ("2026-09-26" to 1250)))
        }
    }

    @Test
    fun enmetuPreterlasasEmeritajnKanalojn() {
        val kunEmeritaj = provaKonfiguro.removeSuffix("}\n") + """
,"FORPRENITAJ_KANALOJ": [
		{
			"kodo": "radioaktiva",
			"elsendojRssUrl_HAVAS_ERARON": "https://malnova.example/feed/"
		},
		{
			"kodo": "alfa",
			"elsendojRssUrl": "https://emerita.example/feed/"
		}
	]
}
"""
        val petataj = mapOf(
            "alfa" to ("2026-09-26" to 1250),
            "radioaktiva" to ("2026-09-26" to 5),
        )
        val rezulto = ArkivKontoj.enmetu(kunEmeritaj, petataj)

        assertEquals(mapOf("alfa" to ("2026-09-26" to 1250)), ArkivKontoj.elprenu(rezulto))
        assertEquals(1, Regex("\"plenaArkivaAnkro\"").findAll(rezulto).count())
        assertTrue("https://emerita.example/feed/" in rezulto)
        assertEquals(rezulto, ArkivKontoj.enmetu(rezulto, petataj))
    }

    @Test
    fun enmetuMalplenaMapoNeŝanĝasNenion() {
        assertEquals(provaKonfiguro, ArkivKontoj.enmetu(provaKonfiguro, emptyMap()))
    }

    @Test
    fun enmetuFunkciasKiamFontUrlEstasLaLastaKampo() {
        val lastaFonto = """
{
	"kanaloj": [
		{
			"kodo": "alfa",
			"nomo": "Alfa",
			"elsendojRssUrl": "https://alfa.example/feed/"
		}
	]
}
"""
        val konto = mapOf("alfa" to ("2026-09-26" to 1250))
        val unua = ArkivKontoj.enmetu(lastaFonto, konto)

        assertTrue(
            """
			"elsendojRssUrl": "https://alfa.example/feed/",
			"plenaArkivaAnkro": {
				"antaŭDato": "2026-09-26",
				"elsendoNombro": 1250
			}
		}
""" in unua,
            unua,
        )
        assertEquals(konto, ArkivKontoj.elprenu(unua), "La rezulto estu strikte valida JSON")
        assertEquals(unua, ArkivKontoj.enmetu(unua, konto), "Ankaŭ forigo de lasta ankro estu idempotenta")
    }

    @Test
    fun enmetuKonservasCrlfLinifinojn() {
        val crlf = provaKonfiguro.replace("\n", "\r\n")
        val rezulto = ArkivKontoj.enmetu(crlf, kontoj)

        assertEquals(kontoj, ArkivKontoj.elprenu(rezulto))
        assertFalse("\n" in rezulto.replace("\r\n", ""), "Neniu nuda LF restu post CRLF-koverto")
        assertEquals(rezulto, ArkivKontoj.enmetu(rezulto, kontoj), "Ankaŭ CRLF estu idempotenta")
    }

    @Test
    fun veraPublikigitaKonfiguroAkceptasKontojnPorCxiujAktivajKanaloj() {
        // Fum-testo kontraŭ la vera publikigita konfiguro: ĈIUJ aktivaj kanaloj
        // (inkluzive `humilopinie`, kiu uzas spacojn) akceptu ankron, dum la
        // emeritaj kanaloj restu netuŝitaj. La dosiero estas VERSIONITA —
        // serĉu ĝin ekde la deponeja radiko: la labordosierujo de :server:serverTest
        // estas server/ mem, do relativa pado «server/data/...» tie serĉus
        // server/server/data/ kaj silente preterlasus la teston (CodeRabbit, PR #271).
        val dosiero = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
            .map { File(it, "server/data/publika/esperantoradio_konfiguro.json") }
            .firstOrNull { it.isFile }
        assertNotNull(dosiero, "La versionita publikigita konfiguro devas esti trovebla el la testa labordosierujo")
        val teksto = dosiero.readText()
        val agordo = KanalAgordoLeganto().legu(teksto)
        val aktivajSlug = agordo.kanaloj.map { it.kodo }
        assertTrue(aktivajSlug.isNotEmpty())
        val niaAnkro = "2026-09-26" to 42
        // Tri emeritaj slug-oj el la reala dosiero: unu sen valida font-URL,
        // unu kun malnovaj ŝlosiloj kaj unu tute sen font-URL.
        val emeritajSlug = listOf("radioaktiva", "amindaradioesperanto", "verdastacio")
        val petataj = (aktivajSlug + emeritajSlug).associateWith { niaAnkro }
        val kunKontoj = ArkivKontoj.enmetu(teksto, petataj)

        assertEquals(aktivajSlug.associateWith { niaAnkro }, ArkivKontoj.elprenu(kunKontoj))
        assertEquals(kunKontoj, ArkivKontoj.enmetu(kunKontoj, petataj), "La reala konfiguro estu idempotenta")
        val markilo = "\"FORPRENITAJ_KANALOJ\""
        assertEquals(
            teksto.substring(teksto.indexOf(markilo)),
            kunKontoj.substring(kunKontoj.indexOf(markilo)),
            "La emeritaj kanaloj restu netuŝitaj",
        )
        // La apo-leganto devas akcepti la rezultojn kaj legi la novan nestitan formon.
        val novaAgordo = KanalAgordoLeganto().legu(kunKontoj)
        val atendataAnkro = PlenaArkivaAnkro(antaŭDato = "2026-09-26", elsendoNombro = 42)
        assertTrue(novaAgordo.kanaloj.all { it.alKanalo().plenaArkivaAnkro == atendataAnkro })
    }
}
