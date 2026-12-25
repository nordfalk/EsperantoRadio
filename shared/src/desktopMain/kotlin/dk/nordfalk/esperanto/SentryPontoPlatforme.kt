package dk.nordfalk.esperanto

/**
 * Desktop-aktualigo de SentryPonto: no-op — la KMP-Sentry-SDK mem raportas
 * (kaj Desktop ĝenerale ne inicialigas Sentry-n, vidu desktopApp/Main.kt).
 */
actual fun sentryProtokoluPlatforme(nivelo: String, teksto: String) {}
actual fun sentryKaptuEsceptonPlatforme(teksto: String, staktraco: String) {}
actual fun sentryEtikeduPlatforme(ŝlosilo: String, valoro: String) {}
actual fun sinkroniguRaportadanKonsentonPlatforme(aktiva: Boolean) {}

/**
 * Atribuo per la nativa Java-SDK — praktike no-op, ĉar Desktop ĝenerale ne
 * inicialigas Sentry-n (vidu desktopApp/Main.kt); la gardilo isEnabled()
 * tio certigas.
 */
actual fun sentryAtributuPlatforme(ŝlosilo: String, valoro: String) {
    if (io.sentry.Sentry.isEnabled()) io.sentry.Sentry.setAttribute(ŝlosilo, valoro)
}

/**
 * Metrics per la nativa Java-SDK (la KMP-SDK 0.28.0 ankoraŭ ne havas
 * `Sentry.metrics()` en commonMain — PR sentry-kotlin-multiplatform#572).
 */
actual fun metrikaCountPlatforme(nomo: String, valoro: Double, etikedoj: Map<String, String>) {
    val params = io.sentry.metrics.SentryMetricsParameters.create(etikedoj.mapValues { it.value })
    io.sentry.Sentry.metrics().count(nomo, valoro, null, params)
}
