package dk.nordfalk.esperanto.ui

import java.awt.Desktop
import java.net.URI
import dk.nordfalk.esperanto.data.repository.nesentemaUrlIdentigilo
import dk.nordfalk.esperanto.logd
import dk.nordfalk.esperanto.logi
import dk.nordfalk.esperanto.logw

actual val platformo: Platformo = Platformo.DESKTOPO

actual fun malfermuLigon(url: String) {
    logi("Ligilo", "Malfermas: ${nesentemaUrlIdentigilo(url)}")
    try {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().browse(URI(url))
        }
    } catch (e: Exception) {
        // La escepto mem povas enhavi la krudan URL-on (ekz. URISyntaxException) —
        // ne transdonu ĝin al Sentry; la staktraco restas loka (logd).
        logd("Ligilo", "malfermuLigon fiaskis: ${e.stackTrace.joinToString("\n") { "    at $it" }}")
        logw("Ligilo", "Ne povas malfermi ligilon: ${nesentemaUrlIdentigilo(url)} (${e::class.simpleName})")
    }
}

/** Kodas parametron de `mailto:`-URI laŭ RFC 6068: spacoj kiel `%20` (`URLEncoder` metas `+`, kiu en mailto estas laŭlitera). */
private fun mailtoParametro(valoro: String): String =
    java.net.URLEncoder.encode(valoro, "UTF-8").replace("+", "%20")

actual fun malfermuRetpoŝton(retpoŝto: String, temo: String, teksto: String) {
    logi("Ligilo", "Malfermas retpoŝton (adreso ne protokolata)")
    try {
        val uri = URI("mailto:$retpoŝto?subject=${mailtoParametro(temo)}&body=${mailtoParametro(teksto)}")
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().mail(uri)
        }
    } catch (e: Exception) {
        // La escepto povas enhavi la krudan mailto:-URI-on kun la adreso — ne transdonu ĝin al Sentry.
        logd("Ligilo", "malfermuRetpoŝton fiaskis: ${e.stackTrace.joinToString("\n") { "    at $it" }}")
        logw("Ligilo", "Ne povas malfermi retpoŝto-programon (${e::class.simpleName})")
    }
}

actual suspend fun kopiuTekston(teksto: String): Boolean {
    try {
        val tondujo = java.awt.Toolkit.getDefaultToolkit().systemClipboard
        tondujo.setContents(java.awt.datatransfer.StringSelection(teksto), null)
        logi("Ligilo", "Teksto kopiita en la tondujo (${teksto.length} signoj)")
        return true
    } catch (e: Exception) {
        logw("Ligilo", "Ne povas kopii en la tondujo", e)
        return false
    }
}

actual suspend fun kunhaviguPerSistemo(titolo: String, teksto: String): Boolean {
    // sur desktop: neniu share-menuo — la commonMain (kunhaviguTekston) kopias la tekston en la tondujo
    return false
}
