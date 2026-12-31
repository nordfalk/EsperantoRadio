package dk.nordfalk.esperanto.data.repository

import com.russhwolf.settings.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import dk.nordfalk.esperanto.TestMapSettings

/**
 * Testoj por [ApajNovaĵojDeponejo] — la apaj novaĵoj: montrataj
 * unufoje por ĉiu nova enhavo, haketaĵo persistas je konfirmo.
 */
class ApajNovaĵojTest {

    @Test
    fun novaMesaĝoMontriĝas() {
        val deponejo = ApajNovaĵojDeponejo(TestMapSettings(), "Versio 3.0.2 eldoniĝis")
        assertEquals("Versio 3.0.2 eldoniĝis", deponejo.observuMontratan().value)
    }

    @Test
    fun malplenaMesaĝoNeniamMontriĝas() {
        val deponejo = ApajNovaĵojDeponejo(TestMapSettings(), "")
        assertNull(deponejo.observuMontratan().value)

        val blanka = ApajNovaĵojDeponejo(TestMapSettings(), "   ")
        assertNull(blanka.observuMontratan().value, "Nur blanksignoj devas esti traktataj kiel malplena mesaĝo")
    }

    @Test
    fun konfirmoPersistasHaketaĵonKajNeRemontras() {
        val settings = TestMapSettings()
        val mesaĝo = "Majo 2022: Muzaiko ne plu funkcias"
        val deponejo = ApajNovaĵojDeponejo(settings, mesaĝo)
        assertEquals(mesaĝo, deponejo.observuMontratan().value)

        deponejo.konfirmu()
        assertNull(deponejo.observuMontratan().value)
        assertEquals(mesaĝo.hashCode(), settings.getInt(SettingsKeys.APAJ_NOVAĴOJ_HAKETAĴO, -1))

        // Nova lego (ekz. restarto) kun la sama mesaĝo ne plu montras
        val restarto = ApajNovaĵojDeponejo(settings, mesaĝo)
        assertNull(restarto.observuMontratan().value)
    }

    @Test
    fun ŝanĝitaMesaĝoReaperas() {
        val settings = TestMapSettings()
        ApajNovaĵojDeponejo(settings, "Unua mesaĝo").let { it.konfirmu() }

        val dua = ApajNovaĵojDeponejo(settings, "Dua mesaĝo")
        assertEquals("Dua mesaĝo", dua.observuMontratan().value)
    }

    @Test
    fun decidlogikoEstasPuraKajKongruaKunMalnovaApo() {
        // Malplena mesaĝo neniam montriĝas — eĉ sen konservita haketaĵo
        assertNull(ApajNovaĵojDeponejo.deciduMontratan("", ApajNovaĵojDeponejo.MALPLENA_HAKETAĴO))

        // Ne-malplena mesaĝo kun ne-kongrua haketaĵo montriĝas
        assertEquals("nova", ApajNovaĵojDeponejo.deciduMontratan("nova", 12345))

        // Kongrua haketaĵo (jam konfirmita) ne montriĝas
        assertNull(ApajNovaĵojDeponejo.deciduMontratan("nova", "nova".hashCode()))

        // La haketaĵo de malplena ĉeno estas MALPLENA_HAKETAĴO (komenca stato de novaj instalaĵoj)
        assertEquals(ApajNovaĵojDeponejo.MALPLENA_HAKETAĴO, "".hashCode())
    }

    @Test
    fun traktasNulanMesaĝonElKonfiguro() {
        val deponejo = ApajNovaĵojDeponejo(TestMapSettings(), null)
        assertNull(deponejo.observuMontratan().value)
    }

    @Test
    fun pasintajNovaĵojEksponitajPorFaldeblaSekcio() {
        val deponejo = ApajNovaĵojDeponejo(TestMapSettings(), "Nuna novaĵo", listOf("  Unua pasinta  ", "", "   ", "Dua pasinta"))
        assertEquals(listOf("Unua pasinta", "Dua pasinta"), deponejo.pasintaj)

        assertEquals(emptyList(), ApajNovaĵojDeponejo(TestMapSettings(), "Nuna", null).pasintaj)
        assertEquals(emptyList(), ApajNovaĵojDeponejo(TestMapSettings(), "Nuna", emptyList()).pasintaj)
    }

    @Test
    fun mesaĝoEstasEksponitaPorLaEkrano() {
        // La ekrano „Apaj novaĵoj“ montras la mesaĝon sendepende de la konfirmo
        val deponejo = ApajNovaĵojDeponejo(TestMapSettings(), "  Versio 3.2 eldoniĝis  ")
        assertEquals("Versio 3.2 eldoniĝis", deponejo.mesaĝo)
        deponejo.konfirmu()
        assertEquals("Versio 3.2 eldoniĝis", deponejo.mesaĝo, "Ankaŭ post konfirmo la mesaĝo restas legebla en la ekrano")

        assertEquals("", ApajNovaĵojDeponejo(TestMapSettings(), null).mesaĝo)
    }

    @Test
    fun ĝisdatigoMezeDeSeancoKunNovaMesaĝoMontriĝas() {
        // Freŝa defora konfiguro alvenas meze de la seanco (KanaloDeponejoImpl.refreŝiguDefore)
        val settings = TestMapSettings()
        val deponejo = ApajNovaĵojDeponejo(settings, "Unua mesaĝo")
        assertEquals("Unua mesaĝo", deponejo.observuMontratan().value)

        deponejo.ĝisdatigu("Dua mesaĝo", listOf("Unua mesaĝo"))
        assertEquals("Dua mesaĝo", deponejo.observuMontratan().value)
        assertEquals("Dua mesaĝo", deponejo.mesaĝo)
        assertEquals(listOf("Unua mesaĝo"), deponejo.pasintaj)
    }

    @Test
    fun ĝisdatigoKunJamKonfirmitaMesaĝoNeRemontras() {
        val settings = TestMapSettings()
        val deponejo = ApajNovaĵojDeponejo(settings, "Unua mesaĝo")
        deponejo.konfirmu()
        assertNull(deponejo.observuMontratan().value)

        // La sama mesaĝo re-alvenas (ekz. identa servila konfiguro) — ne remontriĝu
        deponejo.ĝisdatigu("Unua mesaĝo", null)
        assertNull(deponejo.observuMontratan().value)
    }

    @Test
    fun ĝisdatigoKunMalplenaMesaĝoKaŝasDialogon() {
        val settings = TestMapSettings()
        val deponejo = ApajNovaĵojDeponejo(settings, null, null)
        assertNull(deponejo.observuMontratan().value)

        deponejo.ĝisdatigu("Grava novaĵo", null)
        assertEquals("Grava novaĵo", deponejo.observuMontratan().value)

        deponejo.ĝisdatigu(null, listOf("Grava novaĵo"))
        assertNull(deponejo.observuMontratan().value, "Malplena mesaĝo neniam montriĝas")
        assertEquals("", deponejo.mesaĝo)
        assertEquals(listOf("Grava novaĵo"), deponejo.pasintaj)
    }
}
