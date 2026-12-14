package dk.nordfalk.esperanto.ui

/**
 * La korpo de kunhavigota teksto, kiam la platformo ne havas share-menuon
 * (web, desktop, iOS): la titolo sekvas kiel unua linio, por ke ĝi ne perdiĝu
 * en la tondujo.
 */
fun kunhavigaKorpo(titolo: String, teksto: String): String = "$titolo\n\n$teksto"

/**
 * Kunhavigas tekston: unue per la sistemo mem (sur Android aperas la share-menuo
 * kun [titolo] kaj [teksto]); se la platformo tion ne subtenas, la teksto kune
 * kun la titolo kopiiĝas en la tondujo (vidu [kunhavigaKorpo]).
 *
 * @return true se sukcesis — share-menuo montrita aŭ teksto kopiita
 */
suspend fun kunhaviguTekston(titolo: String, teksto: String): Boolean {
    if (kunhaviguPerSistemo(titolo, teksto)) return true
    return kopiuTekston(kunhavigaKorpo(titolo, teksto))
}
