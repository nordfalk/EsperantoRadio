package dk.nordfalk.esperanto.data.repository

import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.leguFiksaĵon
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Testoj por la kerna kunfanda logiko [kunfanduElsendojn] (arkivo + originalo)
 * kaj por la plena-arkiva markilo ([aktualaMarkiloVersio] / [plenaArkivoUrloj]).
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

    private fun kanalo() = Kanalo(
        slug = "testkanalo",
        nomo = "Testkanalo",
        podkastaRssUrl = "https://testkanalo.example/feed.xml",
    )

    private fun kliento(enh: String) = HttpClient(MockEngine {
        respond(enh, HttpStatusCode.OK, headersOf("Content-Type", "application/rss+xml"))
    })

    @Test
    fun markiloVersioKreskasKajMalaperasPostLimigitaDecido() = runTest {
        var respondo = leguFiksaĵon("testkanalo-markilo.xml")
        val kliento = HttpClient(MockEngine {
            respond(respondo, HttpStatusCode.OK, headersOf("Content-Type", "application/rss+xml"))
        })
        val deponejo = ElsendoDeponejoImpl(
            kliento,
            arkivoBazoUrl = "https://arkivo.example/kanaloj/",
            uzuOriginajnFluojn = false,
        )

        assertEquals(0L, deponejo.aktualaMarkiloVersio("testkanalo"))
        val ŝargitaj = deponejo.ŝargiElsendojnPorKanal(kanalo(), fortoRefresigi = true)
        assertEquals(1, ŝargitaj.size)
        assertEquals(
            "https://arkivo.example/kanaloj/testkanalo_plena.xml",
            deponejo.plenaArkivoUrloj.value["testkanalo"],
            "la markilo el la limigita fluo aperas",
        )
        assertEquals(1L, deponejo.aktualaMarkiloVersio("testkanalo"), "limigita decido pliigas la version")

        // Dua rulo: la limigita fluo nun SEN markilo → la plena arkivo forviŝu, versio kreskas
        respondo = leguFiksaĵon("testkanalo-sen-markilo.xml")
        deponejo.ŝargiElsendojnPorKanal(kanalo(), fortoRefresigi = true)
        assertFalse("testkanalo" in deponejo.plenaArkivoUrloj.value, "sen markilo la plena arkivo forviŝiĝas")
        assertEquals(2L, deponejo.aktualaMarkiloVersio("testkanalo"))
    }
}
