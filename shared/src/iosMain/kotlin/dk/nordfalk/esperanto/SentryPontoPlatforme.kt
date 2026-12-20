package dk.nordfalk.esperanto

/**
 * iOS-aktualigo de SentryPonto: no-op — la KMP-Sentry-SDK mem raportas.
 */
actual fun sentryProtokoluPlatforme(nivelo: String, teksto: String) {}
actual fun sentryKaptuEsceptonPlatforme(teksto: String, staktraco: String) {}
actual fun sentryEtikeduPlatforme(ŝlosilo: String, valoro: String) {}
actual fun sinkroniguRaportadanKonsentonPlatforme(aktiva: Boolean) {}

/** iOS: no-op — la KMP-SDK 0.28.0 ne ekspozicias scope-atribuojn (ankoraŭ
 *  neniu iOS-apo: la Xcode-projekto restas estonta). */
actual fun sentryAtributuPlatforme(ŝlosilo: String, valoro: String) {}

/** iOS: no-op — la KMP-SDK 0.28.0 ankoraŭ ne ekspozicias metrics (PR #572). */
actual fun metrikaCountPlatforme(nomo: String, valoro: Double, etikedoj: Map<String, String>) {}
