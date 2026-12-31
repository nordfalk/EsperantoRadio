package dk.nordfalk.esperanto.data.repository

import dk.nordfalk.esperanto.domain.model.Elsendo
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Testoj por la pura kunfanda logiko [kunfanduElsendojn] (arkivo + originalo).
 *
 * La markilo-/versio-testo (kiu skribas diskkaŝon) staras en desktopTest:
 * `ElsendoDeponejoPlenaArkivoTest.markiloVersioKreskasKajMalaperasPostLimigitaDecido`
 * — ĉi tie en commonTest nenio rajtas skribi al la vera uzanta kaŝo.
 */
class KunfandoKajMarkiloTest {

    private fun elsendo(id: String, dato: String, titolo: String = id) =
        Elsendo(id = id, kanaloSlug = "testkanalo", titolo = titolo, fluo = "https://x/$id.mp3", dato = dato)

    @Test
    fun arkivoVenkasKajOriginaloAldonasNovajn() {
        val arkivaj = listOf(
            elsendo("a", "2026-01-01", "A-arkiva"),
            elsendo("b", "2026-02-01", "B-arkiva"),
        )
        val originalaj = listOf(
            elsendo("b", "2026-02-01", "B-originala"), // sama ID: la arkivo devas venki
            elsendo("c", "2026-03-01", "C"),          // nova: la originalo aldonas
        )
        val rezulto = kunfanduElsendojn(arkivaj, originalaj)
        assertEquals(listOf("c", "b", "a"), rezulto.map { it.id }, "plej-freŝe-unue ordigita")
        assertEquals("B-arkiva", rezulto.find { it.id == "b" }!!.titolo, "ĉe ID-konflikto la arkivo venkas")
    }

    @Test
    fun kunfandoKunMalplenaOriginaloRedonasLaArkivon() {
        val arkivaj = listOf(elsendo("a", "2026-01-01"))
        assertEquals(listOf("a"), kunfanduElsendojn(arkivaj, emptyList()).map { it.id })
    }
}
