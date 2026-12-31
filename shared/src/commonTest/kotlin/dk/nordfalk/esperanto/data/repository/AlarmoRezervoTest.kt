package dk.nordfalk.esperanto.data.repository

import com.russhwolf.settings.Settings
import dk.nordfalk.esperanto.domain.model.Alarmo
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import dk.nordfalk.esperanto.TestMapSettings

/**
 * Testoj por la korupta-JSON-rezervo de PersistaAlarmoDeponejo (PR #95).
 */
class AlarmoRezervoTest {

    private val sugestoj = listOf(
        Alarmo(id = 900, horo = 7, minuto = 0, kanaloSlug = "muzaiko", aktiva = false, etikedo = "Sugesto"),
    )

    @Test
    fun legasKajPersistasAlarmojn() = runTest {
        val settings = TestMapSettings()
        val deponejo = PersistaAlarmoDeponejo(settings, sugestoj)

        assertEquals(1, deponejo.observiAlarmojn().value.size, "Komenca stato montras la sugestojn")
        deponejo.krei(Alarmo(id = 0, horo = 16, minuto = 10, kanaloSlug = "peranto"))
        val persistita = settings.getString(SettingsKeys.ALARMOJ, "")
        assertTrue(persistita.contains("\"peranto\""), "La nova alarmo devas esti persistita: $persistita")

        // Nova deponejo-lego devas vidi la persistitajn alarmojn
        val deponejo2 = PersistaAlarmoDeponejo(settings, sugestoj)
        assertTrue(
            deponejo2.observiAlarmojn().value.any { it.kanaloSlug == "peranto" },
            "Persistita alarmo devas supervivi rekreon de la deponejo",
        )
    }

    @Test // (PR #95) korupta JSON devas esti REZERVATA antaŭ ol ĝi estos anstataŭigita
    fun koruptaJsonKreigasRezervon() = runTest {
        val settings = TestMapSettings()
        settings.putString(SettingsKeys.ALARMOJ, "{\"NE VALIDAS")

        val deponejo = PersistaAlarmoDeponejo(settings, sugestoj)

        assertEquals(1, deponejo.observiAlarmojn().value.size, "Falilo al la sugestoj")
        assertEquals(
            "{\"NE VALIDAS",
            settings.getString(SettingsKeys.ALARMOJ_REZERVO, ""),
            "La kruda korupta valoro devas esti konservita kiel rezervo — la uzantaj " +
                "alarmoj ne estas definitive perditaj kiam persistu() anstataŭigas la ĉefan ŝlosilon",
        )
    }
}
