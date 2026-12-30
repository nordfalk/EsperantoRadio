package dk.nordfalk.esperanto.data.repository

import com.russhwolf.settings.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import dk.nordfalk.esperanto.TestMapSettings

/**
 * Testoj por la migrado de la historiaj x-sistemaj agord-ŝlosiloj al la novaj
 * (veraj supersignoj): la malnova ŝlosilo uziĝas se la nova ne ekzistas;
 * skribo ĉiam iras al la nova kaj forigas la malnovan.
 */
class AgordoMigradoTest {

    @Test
    fun ĉenoMalnovaŜlosiloUziĝasKiamNovaMankas() {
        val settings = TestMapSettings()
        settings.putString("malnova", "AVALO")
        assertEquals("AVALO", settings.leguMigritanĈenon("nova", "malnova", "defaŭlto"))
    }

    @Test
    fun ĉenoNovaŜlosiloVenkas() {
        val settings = TestMapSettings()
        settings.putString("malnova", "AVALO")
        settings.putString("nova", "NOVA")
        assertEquals("NOVA", settings.leguMigritanĈenon("nova", "malnova", "defaŭlto"))
    }

    @Test
    fun ĉenoDefaŭltoKiamAmbaŭMankas() {
        val settings = TestMapSettings()
        assertEquals("defaŭlto", settings.leguMigritanĈenon("nova", "malnova", "defaŭlto"))
    }

    @Test
    fun ĉenoSkriboMigrasKajForigasLaMalnovan() {
        val settings = TestMapSettings()
        settings.putString("malnova", "AVALO")
        settings.skribuMigritanĈenon("nova", "malnova", "SKRIBITA")
        assertEquals("SKRIBITA", settings.getString("nova", ""))
        assertFalse(settings.hasKey("malnova"), "La malnova ŝlosilo foriĝas post skribo")
    }

    @Test
    fun buleoMalnovaŜlosiloUziĝasKiamNovaMankas() {
        val settings = TestMapSettings()
        settings.putBoolean("malnova", false)
        assertFalse(settings.leguMigritanBuleon("nova", "malnova", true))
    }

    @Test
    fun buleoDefaŭltoKiamAmbaŭMankas() {
        val settings = TestMapSettings()
        assertTrue(settings.leguMigritanBuleon("nova", "malnova", true))
    }

    @Test
    fun buleoSkriboMigrasKajForigasLaMalnovan() {
        val settings = TestMapSettings()
        settings.putBoolean("malnova", false)
        settings.skribuMigritanBuleon("nova", "malnova", true)
        assertTrue(settings.getBoolean("nova", false))
        assertFalse(settings.hasKey("malnova"))
    }

    @Test
    fun entjeroMalnovaŜlosiloUziĝasKiamNovaMankas() {
        val settings = TestMapSettings()
        settings.putInt("malnova", 4711)
        assertEquals(4711, settings.leguMigritanEntjeroKunNulo("nova", "malnova"))
    }

    @Test
    fun entjeroNuloKiamAmbaŭMankas() {
        val settings = TestMapSettings()
        assertNull(settings.leguMigritanEntjeroKunNulo("nova", "malnova"))
    }

    @Test
    fun entjeroSkriboMigrasKajForigasLaMalnovan() {
        val settings = TestMapSettings()
        settings.putInt("malnova", 4711)
        settings.skribuMigritanEntjeron("nova", "malnova", 1000)
        assertEquals(1000, settings.getInt("nova", -1))
        assertFalse(settings.hasKey("malnova"))
    }
}
