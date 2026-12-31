package dk.nordfalk.esperanto

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Testo ke [metrikaCount] neniam ĵetas — kun raportado malaktiva (nenio estas
 * sendata) kaj aktiva (sur JVM sen Sentry-init la SDK estas no-op).
 */
class MetrikojTest {
    @Test
    fun metrikaCount_ne_ĵetas() {
        val antaŭa = raportadoAktiva
        try {
            raportadoAktiva = false
            metrikaCount("testo", 1.0, mapOf("etikedo" to "valoro"))
            raportadoAktiva = true
            metrikaCount("testo", 1.0)
            metrikaCount("testo", 2.5, emptyMap())
        } finally {
            raportadoAktiva = antaŭa
        }
        assertEquals(antaŭa, raportadoAktiva, "raportadoAktiva devas esti restarigita")
    }
}
