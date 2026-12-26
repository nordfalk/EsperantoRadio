package dk.nordfalk.esperanto.navigation

import androidx.navigation3.runtime.NavKey
import kotlin.random.Random
import kotlinx.serialization.Serializable

/**
 * Vojoj (routes) por Navigation 3.
 *
 * Radikaj ekranoj (elekteblaj en la naviga tirkesto): [Hejmo], [Kanalaro],
 * [Plejŝatataj], [Serĉo] plus la flankaj [Elŝutoj], [Alarmoj], [Agordoj].
 * Detal-ekranoj: [KanaloDetalo], [ElsendoDetalo]
 * Plenekranoj (ekster la tirkesto): [Ludvico], [Diagnozo]
 * Puŝita paĝo el la hejma sekcio "Kio novas": [KioNovas]
 */
@Serializable
sealed interface Vojo : NavKey {
    @Serializable data object Hejmo : Vojo
    @Serializable data object Kanalaro : Vojo
    @Serializable data object KioNovas : Vojo
    @Serializable data object Plejŝatataj : Vojo
    @Serializable data object Serĉo : Vojo
    @Serializable data object Elŝutoj : Vojo
    @Serializable data object Ludvico : Vojo
    @Serializable data object Alarmoj : Vojo
    @Serializable data object Agordoj : Vojo
    @Serializable data object Diagnozo : Vojo
    // DETALAJ ŜLOSILOJ: ŝlosiloj portas identigilojn + vizito-kodon unikan po malfermo
    @Serializable data class KanaloDetalo(
        val slug: String,
        val vizito: String = Random.nextLong().toString(36),
    ) : Vojo
    @Serializable data class ElsendoDetalo(
        val id: String,
        val kanaloSlug: String,
        val vizito: String = Random.nextLong().toString(36),
    ) : Vojo
    /**
     * Redaktilo de propra RSS-fonto: [slug] = null → nova fonto (nur URL-enigo kaj
     * antaŭrigardo), alie redakto de la ekzistanta propra kanalo (kampoj
     * antaŭplenigitaj). La vizito-kodo igas ĉiun malfermon unika (kiel ĉe la
     * detalaj vojoj — vidu la komenton supre).
     */
    @Serializable data class FontaRedakto(
        val slug: String?,
        val vizito: String = Random.nextLong().toString(36),
    ) : Vojo
}
