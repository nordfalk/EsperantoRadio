package dk.nordfalk.esperanto.data.config

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmuliloDetektoTest {

    // La reala evento Sentry KMP-1F (lastfoje 2026-12-23, release 3.2.0):
    // QEMU kun Android-x86 — la malnova heŭristiko preterlasis ĝin
    @Test
    fun qemuAndroidX86() {
        assertTrue(
            estasEmuliloLaŭBuild(
                fingerprint = "Android-x86/android_x86_64/x86_64:8.1.0/OPM8.190605.003/eng.cwhuang.0613:userdebug/test-keys",
                model = "Standard PC (i440FX + PIIX, 1996)",
                manufacturer = "QEMU",
                brand = "Android-x86",
                device = "x86_64",
                hardware = "android_x86_64",
            ),
            "QEMU/Android-x86 devas esti detektata kiel emulilo (KMP-1F)",
        )
    }

    @Test
    fun qemuMalgrandajLiteroj() {
        assertTrue(
            estasEmuliloLaŭBuild(
                fingerprint = "generic_x86_64/userdebug/test-keys",
                model = "qemu-system-x86_64",
                manufacturer = "qemu",
                brand = "generic",
                device = "generic_x86_64",
                hardware = "qemu",
            ),
        )
    }

    @Test
    fun avaSdkGphone() {
        assertTrue(
            estasEmuliloLaŭBuild(
                fingerprint = "google/sdk_gphone64_x86_64/emu64x:14/UE1A.230829.036.A1/11000000:userdebug/dev-keys",
                model = "sdk_gphone64_x86_64",
                manufacturer = "Google",
                brand = "google",
                device = "emu64x",
                hardware = "ranchu",
            ),
        )
    }

    @Test
    fun genymotion() {
        assertTrue(
            estasEmuliloLaŭBuild(
                fingerprint = "Genymotion/vbox86p/vbox86p:8.0/OPR1.170623.032/1:userdebug/test-keys",
                model = "Custom Phone",
                manufacturer = "Genymotion",
                brand = "Genymotion",
                device = "vbox86p",
                hardware = "vbox86",
            ),
        )
    }

    @Test
    fun realaPixelNeEstuEmulilo() {
        assertFalse(
            estasEmuliloLaŭBuild(
                fingerprint = "google/walleye/walleye:8.1.0/OPM1.171019.011/4448085:user/release-keys",
                model = "Pixel 2",
                manufacturer = "Google",
                brand = "google",
                device = "walleye",
                hardware = "walleye",
            ),
            "Reala Pixel devas NE esti detektata kiel emulilo",
        )
    }

    @Test
    fun realaSamsungNeEstuEmulilo() {
        assertFalse(
            estasEmuliloLaŭBuild(
                fingerprint = "samsung/beyond1q/beyond1q:10/QP1A.190711.020/G975FXXU1ASBA:user/release-keys",
                model = "SM-G975F",
                manufacturer = "samsung",
                brand = "samsung",
                device = "beyond1q",
                hardware = "exynos9820",
            ),
            "Reala Samsung devas NE esti detektata kiel emulilo",
        )
    }
}
