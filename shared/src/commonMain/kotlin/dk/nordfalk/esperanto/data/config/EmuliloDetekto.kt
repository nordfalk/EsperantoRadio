package dk.nordfalk.esperanto.data.config

/**
 * Pura heŭristiko por detekti Android-emulilon el la `Build`-kampoj de la
 * aparato. Ekstraktita el `EsperantoRadioAplikaĵo.estasEmulilo()` por esti
 * testebla en `desktopTest`.
 *
 * Fono (2026-12-26, Sentry KMP-1F): release-konstruo (3.2.0) sur QEMU kun
 * Android-x86 raportis SIGSEGV-ojn al Sentry, ĉar la malnova heŭristiko ne
 * rekonis ĝin — ĝiaj signaturoj estis manufacturer «QEMU», model
 * «Standard PC (i440FX + PIIX, 1996)», brand «Android-x86»,
 * os.build «android_x86_64-userdebug … test-keys». La heŭristiko estas
 * do plilarĝigita per tiuj signaturoj.
 *
 * Kompromiso pri falsaj pozitivoj: «Android-x86» povas ruli ankaŭ sur
 * reala x86-komputilo, kaj QEMU povas esti uzata por aliaj celoj — tiaj
 * raportoj tamen venas de nekutima medio, kiun ni preferas teni ekster
 * la erar-statistikoj (emuliloj ne inicialigas Sentry-n, vidu
 * `EsperantoRadioAplikaĵo`).
 */
fun estasEmuliloLaŭBuild(
    fingerprint: String,
    model: String,
    manufacturer: String,
    brand: String,
    device: String,
    hardware: String,
): Boolean =
    fingerprint.startsWith("generic") ||
        fingerprint.contains("emulator", ignoreCase = true) ||
        fingerprint.contains("android_x86", ignoreCase = true) ||
        model.contains("emulator", ignoreCase = true) ||
        model.contains("Android SDK built for") ||
        model.contains("sdk_gphone") ||
        model.contains("Standard PC", ignoreCase = true) ||
        manufacturer.contains("Genymotion", ignoreCase = true) ||
        manufacturer.contains("QEMU", ignoreCase = true) ||
        (brand.startsWith("generic") && device.startsWith("generic")) ||
        brand.contains("Android-x86", ignoreCase = true) ||
        hardware.contains("goldfish") ||
        hardware.contains("ranchu") ||
        hardware.contains("qemu", ignoreCase = true)
