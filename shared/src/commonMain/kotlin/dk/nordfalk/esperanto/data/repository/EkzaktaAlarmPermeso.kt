package dk.nordfalk.esperanto.data.repository

/**
 * Ĉu la UI devas peti la permeson pri ekzaktaj alarmoj — nur sur platformoj
 * kun vera vekhorloĝo kaj nur kiam la permeso mankas. Pura regulo, testata
 * (EkzaktaAlarmPermesoTest).
 *
 * Propra dosiero: ne metu ordinaran supra-nivelan funkcion en AlarmoSkedilo.kt
 * (commonMain-dosiero kun samnomaj platformaj dosieroj) — tio kaŭzus
 * "Duplicate JVM class name" (regulo en AGENTS.md).
 */
fun devasPetisEkzaktaAlarmPermeson(vekhorloĝoSubtenata: Boolean, ekzaktajPermesataj: Boolean): Boolean =
    vekhorloĝoSubtenata && !ekzaktajPermesataj
