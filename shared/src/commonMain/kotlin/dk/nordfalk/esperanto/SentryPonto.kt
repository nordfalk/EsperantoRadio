package dk.nordfalk.esperanto

/**
 * Platformo-preno al la malproksima erar-raportado preter la KMP-SDK.
 *
 * Sur wasmJs la KMP-Sentry-SDK estas **no-op** (ĝia artefakto ne ekzistas por
 * wasmJs), sed la reta apo ŝargas la Sentry-JavaScript-SDK-n en sia
 * `index.html`. Ĉi tiuj `expect`-funkcioj portas la protokolojn, la
 * esceptojn, la etikedojn kaj la konsento-flagon al la retumila SDK:
 *
 * - **wasmJs**: transdonas al la `window.ert`-ponto (`SentryPonto.wasmJs.kt`);
 * - **ĉiuj aliaj platformoj**: no-op — la KMP-SDK mem raportas
 *   (`SentryPontoPlatforme.kt`).
 *
 * La alirrajton ("raportadoAktiva") ĉiam kontrolas la alvokanto (ProtokoloUtil)
 * — la ponto mem nur plenumas.
 */
internal expect fun sentryProtokoluPlatforme(nivelo: String, teksto: String)

/**
 * Vera escepto — error-evento, kiu konsumas la monatan erarojn-kvoton
 * (spegulo de `Sentry.captureException` sur wasmJs).
 */
internal expect fun sentryKaptuEsceptonPlatforme(teksto: String, staktraco: String)

/** Etikedo (tag) sur ĉiuj eventoj — ekz. la pseŭdonimo kiel "uzanto". */
internal expect fun sentryEtikeduPlatforme(ŝlosilo: String, valoro: String)

/**
 * Atribuo (attribute) sur la aktuala amplekso — malsame ol etikedo ĝi
 * alkroĉiĝas ANKAŬ al protokoloj (Sentry Logs) kaj metrikoj, ne nur al
 * erar-eventoj (etikedoj ne atingas la protokolojn). La KMP-SDK 0.28.0 ne
 * ekspozicias scope-atribuojn en commonMain, do la actual-oj vokas la
 * nativajn SDK-ojn rekte — same kiel [metrikaCountPlatforme].
 */
internal expect fun sentryAtributuPlatforme(ŝlosilo: String, valoro: String)

/**
 * Sinkronigas la konsento-flagon al la platformo. Necesa nur sur wasmJs,
 * kie la JS-flago `window.erarRaportadoAktiva` ankaŭ regas la sendependajn
 * JS-erarojn (window.onerror) per `beforeSend`.
 */
internal expect fun sinkroniguRaportadanKonsentonPlatforme(aktiva: Boolean)

/**
 * Metrics (Sentry Metrics) — preciza kalkulo, sendependa de la log-taksoj
 * (count() en Sentry Logs estas taksita, faktoro 8 — vidu uzado.html).
 *
 * La KMP-SDK 0.28.0 ankoraŭ ne ekspozicias `Sentry.metrics()` en commonMain
 * (PR getsentry/sentry-kotlin-multiplatform#572 ankoraŭ malfermita), do la
 * actual-oj uzas la nativajn SDK-ojn rekte: Android kaj JVM vokas
 * `io.sentry.Sentry.metrics().count(...)`; iOS kaj wasmJs estas no-op.
 */
internal expect fun metrikaCountPlatforme(nomo: String, valoro: Double, etikedoj: Map<String, String>)

/**
 * Vokas `metrics.count` nur se la raportado estas aktiva (kiel ĉiuj Sentry-vokoj,
 * vidu [raportadoAktiva] en ProtokoloUtil).
 */
fun metrikaCount(nomo: String, valoro: Double = 1.0, etikedoj: Map<String, String> = emptyMap()) {
    if (raportadoAktiva) metrikaCountPlatforme(nomo, valoro, etikedoj)
}
