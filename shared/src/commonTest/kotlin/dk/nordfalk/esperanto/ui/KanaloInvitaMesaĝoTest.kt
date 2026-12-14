package dk.nordfalk.esperanto.ui

import dk.nordfalk.esperanto.domain.model.Kanalo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Testoj por la invitan mesaĝon, kiun "Kunhavigi kanalon" sendas (C54). */
class KanaloInvitaMesaĝoTest {

    @Test
    fun enhavasNomonPriskribonRetejonKajRss() {
        val kanalo = Kanalo(
            slug = "varsoviavento",
            nomo = "Varsovia Vento",
            priskribo = "Podkasto pri Esperanto.",
            retejoUrl = "https://varsoviavento.example",
            podkastaRssUrl = "https://varsoviavento.example/feed.xml",
        )
        val mesaĝo = kanaloInvitaMesaĝo(kanalo)
        assertTrue(mesaĝo.contains("Varsovia Vento"), "La mesaĝo devas enhavi la nomon")
        assertTrue(mesaĝo.contains("Podkasto pri Esperanto."), "La mesaĝo devas enhavi la priskribon")
        assertTrue(mesaĝo.contains("Hejmpaĝo: https://varsoviavento.example"), "La mesaĝo devas enhavi la hjempaĝon")
        assertTrue(mesaĝo.contains("RSS: https://varsoviavento.example/feed.xml"), "La mesaĝo devas enhavi la RSS-adreson")
    }

    @Test
    fun funkciasAnkaŭSenLaŭvolajKampoj() {
        val kanalo = Kanalo(
            slug = "kernpunkto",
            nomo = "Kernpunkto",
            podkastaRssUrl = "https://kernpunkto.example/feed.xml",
        )
        val mesaĝo = kanaloInvitaMesaĝo(kanalo)
        assertEquals("Kernpunkto\n\nRSS: https://kernpunkto.example/feed.xml", mesaĝo)
        assertFalse(mesaĝo.contains("Hejmpaĝo"), "Sen retejo ne aperu linio pri hjempaĝo")
    }

    @Test
    fun rektaKanaloHavasTujanElsendonSenRss() {
        val kanalo = Kanalo(
            slug = "muzaiko",
            nomo = "Muzaiko",
            priskribo = "Muziko 24/7.",
            retejoUrl = "https://muzaiko.example",
            rektaElsendaSonoUrl = "https://fluo.muzaiko.example/live.m3u8",
        )
        val mesaĝo = kanaloInvitaMesaĝo(kanalo)
        assertTrue(mesaĝo.contains("Tuja elsendo: https://fluo.muzaiko.example/live.m3u8"), "Rekta kanalo devas havi linion pri la tuja elsendo")
        assertFalse(mesaĝo.contains("RSS:"), "Sen RSS ne aperu RSS-linio")
    }

    @Test
    fun kunhavigaKorpoMetasTitolonAntaŭLaTeksto() {
        // sur platformoj sen share-menuo (web, desktop sen retpoŝto) la titolo
        // devas resti kiel unua linio, por ke ĝi ne perdiĝu en la tondujo
        assertEquals(
            "Kunhavigi kanalon\n\nKernpunkto\n\nRSS: https://kernpunkto.example/feed.xml",
            kunhavigaKorpo("Kunhavigi kanalon", "Kernpunkto\n\nRSS: https://kernpunkto.example/feed.xml"),
        )
    }
}
