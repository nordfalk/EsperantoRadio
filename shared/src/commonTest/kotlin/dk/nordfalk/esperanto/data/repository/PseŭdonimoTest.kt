package dk.nordfalk.esperanto.data.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Testoj por la pseŭdonimoj ("adjektivo substantivo") uzataj en la protokolado.
 */
class PseŭdonimoTest {

    @Test
    fun listojHavasLaAtenditajnKvantojn() {
        assertTrue(PSEŬDONIMAJ_ADJEKTIVOJ.size > 100, "sufiĉe da adjektivoj")
        assertTrue(PSEŬDONIMAJ_SUBSTANTIVOJ.size > 100, "sufiĉe da substantivoj")
        assertEquals(PSEŬDONIMAJ_ADJEKTIVOJ.size, PSEŬDONIMAJ_ADJEKTIVOJ.toSet().size, "adjektivoj unikaj")
        assertEquals(PSEŬDONIMAJ_SUBSTANTIVOJ.size, PSEŬDONIMAJ_SUBSTANTIVOJ.toSet().size, "substantivoj unikaj")
    }

    @Test
    fun generitaNomoHavasFormonAdjektivoSubstantivo() {
        repeat(100) {
            val partoj = generuPseŭdonimon().split(" ")
            assertEquals(2, partoj.size, "Nomo devas konsisti el du vortoj")
            assertTrue(partoj[0] in PSEŬDONIMAJ_ADJEKTIVOJ, "'${partoj[0]}' ne estas en la adjektiva listo")
            assertTrue(partoj[1] in PSEŬDONIMAJ_SUBSTANTIVOJ, "'${partoj[1]}' ne estas en la substantiva listo")
        }
    }
}
