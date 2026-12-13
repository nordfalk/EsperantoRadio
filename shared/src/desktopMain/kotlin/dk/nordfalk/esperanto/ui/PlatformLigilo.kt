package dk.nordfalk.esperanto.ui

import java.awt.Desktop
import java.net.URI
import dk.nordfalk.esperanto.logi
import dk.nordfalk.esperanto.logw

actual val platformo: Platformo = Platformo.DESKTOPO

actual fun malfermuLigon(url: String) {
    logi("Ligilo", "Malfermas: $url")
    try {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().browse(URI(url))
        }
    } catch (e: Exception) {
        logw("Ligilo", "Ne povas malfermi ligilon: $url", e)
    }
}

/** Kodas parametron de `mailto:`-URI laŭ RFC 6068: spacoj kiel `%20` (`URLEncoder` metas `+`, kiu en mailto estas laŭlitera). */
private fun mailtoParametro(valoro: String): String =
    java.net.URLEncoder.encode(valoro, "UTF-8").replace("+", "%20")

actual fun malfermuRetpoŝton(retpoŝto: String, temo: String, teksto: String) {
    logi("Ligilo", "Malfermas retpoŝton al: $retpoŝto")
    try {
        val uri = URI("mailto:$retpoŝto?subject=${mailtoParametro(temo)}&body=${mailtoParametro(teksto)}")
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().mail(uri)
        }
    } catch (e: Exception) {
        logw("Ligilo", "Ne povas malfermi retpoŝto-programon", e)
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

actual suspend fun kunhaviguTekston(titolo: String, teksto: String): KunhavigRezulto {
    // sur desktop: provu malfermi la retpoŝto-programon kun la preta mesaĝo;
    // se tio ne eblas, kopiu la tekston kun la titolo en la tondujo
    try {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.MAIL)) {
            val uri = URI("mailto:?subject=${mailtoParametro(titolo)}&body=${mailtoParametro(teksto)}")
            Desktop.getDesktop().mail(uri)
            logi("Ligilo", "Malfermas retpoŝton por kunhavigi: $titolo")
            return KunhavigRezulto.SISTEMO
        }
    } catch (e: Exception) {
        logw("Ligilo", "Ne povis malfermi la retpoŝto-programon — kopias en la tondujo", e)
    }
    return if (kopiuTekston(kunhavigaKorpo(titolo, teksto))) KunhavigRezulto.TONDUJO else KunhavigRezulto.NE_POVIS
}
