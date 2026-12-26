package dk.nordfalk.esperanto.data.repository

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Testoj por la regulo, ĉu la UI petu la permeson pri ekzaktaj alarmoj
 * (2026-12-26): petu nur sur platformoj kun vera vekhorloĝo kaj nur kiam
 * la permeso mankas.
 */
class EkzaktaAlarmPermesoTest {

    @Test
    fun petasKiamVekhorloĝoSubtenataKajPermesoMankas() {
        assertTrue(devasPetisEkzaktaAlarmPermeson(vekhorloĝoSubtenata = true, ekzaktajPermesataj = false))
    }

    @Test
    fun nePetasKiamPermesoJamDonita() {
        assertFalse(devasPetisEkzaktaAlarmPermeson(vekhorloĝoSubtenata = true, ekzaktajPermesataj = true))
    }

    @Test
    fun nePetasSurPlatformojSenVekhorloĝo() {
        assertFalse(devasPetisEkzaktaAlarmPermeson(vekhorloĝoSubtenata = false, ekzaktajPermesataj = false))
        assertFalse(devasPetisEkzaktaAlarmPermeson(vekhorloĝoSubtenata = false, ekzaktajPermesataj = true))
    }
}
