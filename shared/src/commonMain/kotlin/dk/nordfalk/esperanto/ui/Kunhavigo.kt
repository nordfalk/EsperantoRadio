package dk.nordfalk.esperanto.ui

/**
 * La korpo de kunhavigota teksto, kiam la platformo ne havas share-menuon
 * (web, desktop sen retpoŝto-programo): la titolo sekvas kiel unua linio,
 * por ke ĝi ne perdiĝu en la tondujo.
 */
fun kunhavigaKorpo(titolo: String, teksto: String): String = "$titolo\n\n$teksto"
