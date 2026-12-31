package dk.nordfalk.esperanto.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import dk.nordfalk.esperanto.data.config.appContext
import dk.nordfalk.esperanto.data.repository.nesentemaUrlIdentigilo
import dk.nordfalk.esperanto.logd
import dk.nordfalk.esperanto.logi
import dk.nordfalk.esperanto.logw

actual val platformo: Platformo = Platformo.ANDROIDO

actual fun malfermuLigon(url: String) {
    logi("Ligilo", "Malfermas: ${nesentemaUrlIdentigilo(url)}")
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(intent)
    } catch (e: Exception) {
        // La escepto mem povas enhavi la krudan URL-on (ekz. URISyntaxException) —
        // ne transdonu ĝin al Sentry; la staktraco restas loka (logd).
        logd("Ligilo", "malfermuLigon fiaskis: ${e.stackTrace.joinToString("\n") { "    at $it" }}")
        logw("Ligilo", "Ne povas malfermi ligilon: ${nesentemaUrlIdentigilo(url)} (${e::class.simpleName})")
    }
}

actual fun malfermuRetpoŝton(retpoŝto: String, temo: String, teksto: String) {
    logi("Ligilo", "Malfermas retpoŝton (adreso ne protokolata)")
    try {
        // Enkodu temon kaj tekston en la mailto-URI — pli fidinde ol EXTRA_* kiujn
        // multaj retpoŝto-programoj ignoras ĉe ACTION_SENDTO.
        val uri = Uri.parse(
            "mailto:" + Uri.encode(retpoŝto) +
            "?subject=" + Uri.encode(temo) +
            "&body=" + Uri.encode(teksto)
        )
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            putExtra(Intent.EXTRA_SUBJECT, temo)
            putExtra(Intent.EXTRA_TEXT, teksto)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
    } catch (e: Exception) {
        // La escepto povas enhavi la krudan mailto:-URI-on kun la adreso — ne transdonu ĝin al Sentry.
        logd("Ligilo", "malfermuRetpoŝton fiaskis: ${e.stackTrace.joinToString("\n") { "    at $it" }}")
        logw("Ligilo", "Ne povas malfermi retpoŝto-programon (${e::class.simpleName})")
    }
}

actual suspend fun kopiuTekston(teksto: String): Boolean {
    try {
        val tondujo = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        tondujo.setPrimaryClip(ClipData.newPlainText("EsperantoRadio", teksto))
        logi("Ligilo", "Teksto kopiita en la tondujo (${teksto.length} signoj)")
        return true
    } catch (e: Exception) {
        logw("Ligilo", "Ne povas kopii en la tondujo", e)
        return false
    }
}

actual suspend fun kunhaviguPerSistemo(titolo: String, teksto: String): Boolean {
    try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, titolo)
            putExtra(Intent.EXTRA_TEXT, teksto)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(Intent.createChooser(intent, titolo).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        logi("Ligilo", "Kunhavigas tekston: $titolo")
        return true
    } catch (e: Exception) {
        logw("Ligilo", "Ne povas kunhavigi tekston: $titolo", e)
        return false
    }
}
