package dk.nordfalk.esperanto.ui

import dk.nordfalk.esperanto.data.repository.nesentemaUrlIdentigilo
import dk.nordfalk.esperanto.logd
import dk.nordfalk.esperanto.logi
import dk.nordfalk.esperanto.logw
import kotlinx.coroutines.await

actual val platformo: Platformo = Platformo.RETUMILO

/** JavaScript `encodeURIComponent` — en Kotlin/Wasm `js(...)` devas esti la tuta korpo de supra-nivela funkcio. */
private fun kodiguUriKomponanton(teksto: String): String = js("encodeURIComponent(teksto)")

actual fun malfermuLigon(url: String) {
    logi("Ligilo", "Malfermas: ${nesentemaUrlIdentigilo(url)}")
    try {
        kotlinx.browser.window.open(url, "_blank")
    } catch (e: Throwable) {
        // La escepto mem povas enhavi la krudan URL-on (ekz. URISyntaxException) —
        // ne transdonu ĝin al Sentry; la staktraco restas loka (logd).
        logd("Ligilo", "malfermuLigon fiaskis: ${e.stackTraceToString()}")
        logw("Ligilo", "Ne povas malfermi ligilon: ${nesentemaUrlIdentigilo(url)} (${e::class.simpleName})")
    }
}

actual fun malfermuRetpoŝton(retpoŝto: String, temo: String, teksto: String) {
    logi("Ligilo", "Malfermas retpoŝton (adreso ne protokolata)")
    try {
        val url = "mailto:$retpoŝto?subject=${kodiguUriKomponanton(temo)}&body=${kodiguUriKomponanton(teksto)}"
        kotlinx.browser.window.open(url, "_blank")
    } catch (e: Throwable) {
        // La escepto povas enhavi la krudan mailto:-URI-on kun la adreso — ne transdonu ĝin al Sentry.
        logd("Ligilo", "malfermuRetpoŝton fiaskis: ${e.stackTraceToString()}")
        logw("Ligilo", "Ne povas malfermi retpoŝto-programon (${e::class.simpleName})")
    }
}

actual suspend fun kopiuTekston(teksto: String): Boolean {
    // await: redonas true nur post sukcesa plenumo de writeText
    return try {
        kotlinx.browser.window.navigator.clipboard.writeText(teksto).await()
        logi("Ligilo", "Teksto kopiita en la tondujo (${teksto.length} signoj)")
        true
    } catch (e: Throwable) {
        logw("Ligilo", "Ne povas kopii en la tondujo", e)
        false
    }
}

actual suspend fun kunhaviguPerSistemo(titolo: String, teksto: String): Boolean {
    // sur la web: la retumilo ofte ne havas share-menuon — la commonMain kopias
    // la tekston kun la titolo en la tondujo (por ke la titolo ne perdiĝu)
    logi("Ligilo", "Kunhavigus tekston per la sistemo: $titolo")
    return false
}
