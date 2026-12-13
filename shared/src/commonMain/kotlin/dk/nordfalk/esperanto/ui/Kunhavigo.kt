package dk.nordfalk.esperanto.ui

/**
 * La korpo de kunhavigota teksto, kiam la platformo ne havas share-menuon
 * (web, desktop sen retpoŝto-programo): la titolo sekvas kiel unua linio,
 * por ke ĝi ne perdiĝu en la tondujo.
 */
fun kunhavigaKorpo(titolo: String, teksto: String): String = "$titolo\n\n$teksto"

/**
 * Kiel sukcesis la kunhavigo — por ke la UI povu montri ĝustan konfirmon.
 */
enum class KunhavigRezulto {
    /** La sistemo mem montris dialogon (share-menuo sur Android, retpoŝto-programo sur desktop). */
    SISTEMO,
    /** La teksto (kun titolo) estas kopiita en la tondujo — la UI montru konfirmon. */
    TONDUJO,
    /** Nenio funkciis — la UI montru erarmesaĝon. */
    NE_POVIS,
}
