package dk.nordfalk.esperanto

/**
 * Platform-specifaj protokolaj funkcioj (expect/actual).
 *
 * Ĉiu platformo eligas per sia propra mekanismo:
 * - Android: android.util.Log
 * - Desktop/JVM: System.err.println
 * - wasmJs: println (console.log)
 * - iOS: NSLog
 *
 * La komunaj logi/logd/logw/loge funkcioj, kiuj aldonas la malproksiman
 * protokoladon (Sentry — vidu la cela matricon en ProtokoloUtil.kt),
 * estas en ProtokoloUtil.kt.
 *
 * Konvencio: [Komponanto] mesaĝo
 * Niveloj: d = debug, i = info, w = averto, e = eraro, g = grava (malmultaj eventoj)
 */
expect fun platformLogi(tag: String, msg: String)
expect fun platformLogd(tag: String, msg: String)
expect fun platformLogw(tag: String, msg: String)
expect fun platformLoge(tag: String, msg: String)
