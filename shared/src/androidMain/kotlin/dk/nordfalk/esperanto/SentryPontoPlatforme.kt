package dk.nordfalk.esperanto

/**
 * Android-aktualigo de SentryPonto: no-op — la KMP-Sentry-SDK mem raportas
 * (vidu SentryAgordo.kt kaj ProtokoloUtil.kt).
 */
actual fun sentryProtokoluPlatforme(nivelo: String, teksto: String) {}
actual fun sentryKaptuEsceptonPlatforme(teksto: String, staktraco: String) {}
actual fun sentryEtikeduPlatforme(ŝlosilo: String, valoro: String) {}
actual fun sinkroniguRaportadanKonsentonPlatforme(aktiva: Boolean) {}

/**
 * Atribuo per la nativa Android-SDK (la KMP-SDK 0.28.0 ne ekspozicias
 * scope-atribuojn en commonMain — same kiel ĉe metrics). Gardita per
 * isEnabled(): sen inicialigita SDK la voko estus senefika.
 */
actual fun sentryAtributuPlatforme(ŝlosilo: String, valoro: String) {
    if (io.sentry.Sentry.isEnabled()) io.sentry.Sentry.setAttribute(ŝlosilo, valoro)
}

/**
 * Metrics per la nativa Android-SDK (la KMP-SDK 0.28.0 ankoraŭ ne havas
 * `Sentry.metrics()` en commonMain — PR sentry-kotlin-multiplatform#572).
 */
actual fun metrikaCountPlatforme(nomo: String, valoro: Double, etikedoj: Map<String, String>) {
    val params = io.sentry.metrics.SentryMetricsParameters.create(etikedoj.mapValues { it.value })
    io.sentry.Sentry.metrics().count(nomo, valoro, null, params)
}
