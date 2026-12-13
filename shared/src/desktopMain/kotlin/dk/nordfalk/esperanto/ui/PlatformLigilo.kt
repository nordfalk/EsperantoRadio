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

actual fun malfermuRetpoŝton(retpoŝto: String, temo: String, teksto: String) {
    logi("Ligilo", "Malfermas retpoŝton al: $retpoŝto")
    try {
        val uri = URI("mailto:$retpoŝto?subject=${java.net.URLEncoder.encode(temo, "UTF-8")}&body=${java.net.URLEncoder.encode(teksto, "UTF-8")}")
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().mail(uri)
        }
    } catch (e: Exception) {
        logw("Ligilo", "Ne povas malfermi retpoŝto-programon", e)
    }
}

actual fun kopiuTekston(teksto: String) {
    try {
        val tondujo = java.awt.Toolkit.getDefaultToolkit().systemClipboard
        tondujo.setContents(java.awt.datatransfer.StringSelection(teksto), null)
        logi("Ligilo", "Teksto kopiita en la tondujo (${teksto.length} signoj)")
    } catch (e: Exception) {
        logw("Ligilo", "Ne povas kopii en la tondujo", e)
    }
}

actual fun kunhaviguTekston(titolo: String, teksto: String) {
    // sur desktop: provu malfermi la retpoŝto-programon kun la preta mesaĝo;
    // se tio ne eblas, kopiu la tekston kun la titolo en la tondujo
    try {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.MAIL)) {
            val uri = URI("mailto:?subject=${java.net.URLEncoder.encode(titolo, "UTF-8")}&body=${java.net.URLEncoder.encode(teksto, "UTF-8")}")
            Desktop.getDesktop().mail(uri)
            logi("Ligilo", "Malfermas retpoŝton por kunhavigi: $titolo")
            return
        }
    } catch (e: Exception) {
        logw("Ligilo", "Ne povis malfermi la retpoŝto-programon — kopias en la tondujo", e)
    }
    kopiuTekston(kunhavigaKorpo(titolo, teksto))
}
