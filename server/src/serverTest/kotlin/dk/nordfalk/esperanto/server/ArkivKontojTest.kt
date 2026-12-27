package dk.nordfalk.esperanto.server

import dk.nordfalk.esperanto.data.config.KanalAgordoLeganto
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * ArkivKontoj — la (D, N)-paro, kiun la konstruilo enmetas en la PUBLIKIGATAN
 * kanalkonfiguron, por ke la apo kalkulu la realan totalon da elsendoj
 * (vidu la KDoc de [ArkivKontoj]).
 *
 * Ĉi tie konscie neniu dorsostreko: la fiksaĵo kaj la asertoj uzas krudajn
 * ĉenojn kun realaj taboj kaj linisaltoj.
 */
class ArkivKontojTest {

    /** Minimuma purigita konfiguro kun du kanaloj (tab-indento, kiel la vera). */
    private val provaKonfiguro = """
{
	"kanaloj": [
		{
			"kodo": "alfa",
			"nomo": "Alfa"
		}
	,{
			"kodo": "beta",
			"nomo": "Beta",
			"arkivo": {
				"maksPaĝoj": 25
			}
		}
	]
}
"""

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
        val kunKontoj = ArkivKontoj.enmetu(
            provaKonfiguro,
            mapOf("alfa" to ("2026-09-26" to 1250), "beta" to ("2026-09-26" to 7)),
        )
        // La kontoj staras tuj post la „kodo“-linio, kun la sama tab-indento
        val atendataAlfa = """
			"kodo": "alfa",
			"arkivoAntaŭDato": "2026-09-26",
			"arkivoAntaŭNombro": 1250,
"""
        assertTrue(atendataAlfa in kunKontoj, kunKontoj)
        val atendataBeta = """
			"kodo": "beta",
			"arkivoAntaŭDato": "2026-09-26",
			"arkivoAntaŭNombro": 7,
"""
        assertTrue(atendataBeta in kunKontoj, kunKontoj)
        // La resto de la teksto restas netuŝita
        assertTrue("Beta" in kunKontoj)
        assertEquals(
            mapOf("alfa" to ("2026-09-26" to 1250), "beta" to ("2026-09-26" to 7)),
            ArkivKontoj.elprenu(kunKontoj),
        )
    }

    @Test
    fun enmetuNeTuŝasKanalojnSenKonto() {
        val kunKontoj = ArkivKontoj.enmetu(provaKonfiguro, mapOf("alfa" to ("2026-09-26" to 1250)))
        // beta restas sen konto — kaj elprenu ne inventu ĝin
        assertEquals(mapOf("alfa" to ("2026-09-26" to 1250)), ArkivKontoj.elprenu(kunKontoj))
    }

    @Test
    fun enmetuPreterlasasNekonatanSlugon() {
        // Kanalo forigita el la konfiguro: averto, ne kraŝo
        val rezulto = ArkivKontoj.enmetu(provaKonfiguro, mapOf("forigita" to ("2026-09-26" to 5)))
        assertEquals(provaKonfiguro, rezulto)
    }

    @Test
    fun enmetuĴetasEraronCeFormatŝanĝo() {
        // „kodo“ ekzistas, sed ne en la atendata linio-formato (spacoj anstataŭ taboj)
        val fuŝa = provaKonfiguro.replace(
            """
			"kodo": "alfa",""",
            """
        "kodo": "alfa",""",
        )
        assertFailsWith<IllegalStateException> {
            ArkivKontoj.enmetu(fuŝa, mapOf("alfa" to ("2026-09-26" to 1250)))
        }
    }

    @Test
    fun enmetuMalplenaMapoNeŝanĝasNenion() {
        assertEquals(provaKonfiguro, ArkivKontoj.enmetu(provaKonfiguro, emptyMap()))
    }

    @Test
    fun veraPublikigitaKonfiguroAkceptasKontojn() {
        // Fum-testo kontraŭ la vera publikigita konfiguro: la enmetitaj kontoj ne
        // rompu la striktan JSON-on, kaj la komuna KanalAgordoLeganto (uzata de la
        // apo) devas legi ilin. La dosiero estas VERSIONITA — serĉu ĝin ekde la
        // deponeja radiko: la labordosierujo de :server:serverTest estas server/
        // mem, do relativa pado «server/data/...» tie serĉus server/server/data/
        // kaj silente preterlasus la teston (CodeRabbit, PR #271).
        val dosiero = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
            .map { File(it, "server/data/publika/esperantoradio_konfiguro.json") }
            .firstOrNull { it.isFile }
        assertNotNull(dosiero, "La versionita publikigita konfiguro devas esti trovebla el la testa labordosierujo")
        val teksto = dosiero.readText()
        val unuaSlug = Regex(""""kodo": "([^"]+)""").find(teksto)!!.groupValues[1]
        // La vera konfiguro jam povas porti kontojn (ekz. el regenerita rulo) —
        // la rondiro devas konservi ilin kaj aldoni/anstataŭigi nur la nian.
        val antaua = ArkivKontoj.elprenu(teksto)
        val kunKonto = ArkivKontoj.enmetu(teksto, mapOf(unuaSlug to ("2026-09-26" to 42)))
        assertEquals(antaua + (unuaSlug to ("2026-09-26" to 42)), ArkivKontoj.elprenu(kunKonto))
        // La apo-leganto devas akcepti la rezultojn (ankaŭ kun la novaj kampoj)
        val agordo = KanalAgordoLeganto().legu(kunKonto)
        assertTrue(agordo.kanaloj.any { it.kodo == unuaSlug })
    }
}
