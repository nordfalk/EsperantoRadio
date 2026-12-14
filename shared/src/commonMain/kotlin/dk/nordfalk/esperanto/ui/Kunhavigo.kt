package dk.nordfalk.esperanto.ui

/**
 * La korpo de kunhavigota teksto, kiam la platformo ne havas share-menuon
 * (web, desktop, iOS): la titolo sekvas kiel unua linio, por ke ĝi ne perdiĝu
 * en la tondujo.
 */
fun kunhavigaKorpo(titolo: String, teksto: String): String = "$titolo\n\n$teksto"

/**
 * Kiel sukcesis la kunhavigo — por ke la UI montru konfirmon laŭ la EFEKTIVA
 * rezulto (ankaŭ sur Android, se la share-menuo malsukcesas kaj kopiiĝas
 * al la tondujo, la uzanto devas vidi tion).
 */
enum class KunhavigRezulto {
    /** La sistemo mem montris la share-menuon (Android). */
    SISTEMO,
    /** La teksto (kun titolo) estas kopiita en la tondujo — la UI montru konfirmon. */
    TONDUJO,
    /** Nenio funkciis — la UI montru erarmesaĝon. */
    NE_POVIS,
}

/**
 * Kunhavigas tekston: unue per la sistemo mem (sur Android aperas la share-menuo
 * kun [titolo] kaj [teksto]); se tio ne eblas, la teksto kune kun la titolo
 * kopiiĝas en la tondujo (vidu [kunhavigaKorpo]).
 */
suspend fun kunhaviguTekston(titolo: String, teksto: String): KunhavigRezulto {
    if (kunhaviguPerSistemo(titolo, teksto)) return KunhavigRezulto.SISTEMO
    return if (kopiuTekston(kunhavigaKorpo(titolo, teksto))) KunhavigRezulto.TONDUJO else KunhavigRezulto.NE_POVIS
}
