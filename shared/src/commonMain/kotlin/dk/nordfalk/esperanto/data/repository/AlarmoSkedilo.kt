package dk.nordfalk.esperanto.data.repository

import dk.nordfalk.esperanto.domain.model.Alarmo

/**
 * Planas aŭ mallumas alarmon sur la platformo.
 * - Android: AlarmManager + PendingIntent + BroadcastReceiver
 * - Desktop/wasmJs/iOS: NoOp (nur UI)
 *
 * Nur aktivaj alarmoj estas skeditaj.
 */
expect class AlarmoSkedilo() {
    /** Plani alarmon — se aktiva, vekos la aparaton je la specifita tempo. */
    fun skedi(alarmo: Alarmo)
    /** Mallas la PendingIntent por ĉi tiu alarmo. */
    fun malplani(alarmoId: Int)
    /** Replanas ĉiujn aktivajn alarmojn (ekz. post praŝargo). */
    fun reskediĈiujn(alarmoj: List<Alarmo>)
}

/**
 * Ĉu ĉi tiu platformo vere subtenas vekhorloĝon (vekigas la aparaton).
 * - Android: true (AlarmManager)
 * - Desktop/wasmJs/iOS: false (nur UI, ne vere vekas)
 */
expect val subtenasVekhorloĝon: Boolean

/**
 * Ĉu la apo rajtas skedi ekzaktajn alarmojn.
 * - Android 11 kaj sube: ĉiam true (neniu permeso bezonata)
 * - Android 12+: laŭ la stato de la permeso SCHEDULE_EXACT_ALARM (deklarita en la
 *   manifest ekde 2026-12-26; sur Android 13+ defaŭlte ne donita — la uzanto petatas
 *   ĝin kiam li ŝaltas alarmon, vidu AlarmoEkrano). Sen ĝi la alarmo tamen ekigas,
 *   sed eble ĝis 10 minutoj malfrue (setWindow).
 * - aliaj platformoj: ĉiam true
 */
expect fun ekzaktajAlarmojPermesataj(): Boolean

/**
 * Malfermas la sisteman agordo-paĝon, kie la uzanto donas la permeson pri
 * ekzaktaj alarmoj (Android: Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).
 * Aliaj platformoj: no-op.
 */
expect fun malfermuEkzaktaAlarmPermesAgordon()
