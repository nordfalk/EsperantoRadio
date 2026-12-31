package dk.nordfalk.esperanto.ui

import dk.nordfalk.esperanto.data.repository.nesentemaUrlIdentigilo
import dk.nordfalk.esperanto.logw

actual val platformo: Platformo = Platformo.IOS

// TODO (iOS ankoraŭ sen Xcode-projekto): deep links / universal links ankoraŭ ne estas
// agorditaj — vidu FAROTA C58 ("white label"-ligilo) kaj C34 en la git-historio.

actual fun malfermuLigon(url: String) {
    // TODO: UIKit UIApplication.shared.open(url) — ĝis tiam nur protokolu (A8)
    // Nur la nesentema identigilo (gastiganto) — la URL povas enhavi alirsekreton
    // en vojo/demandoparametroj (propraj fontoj, PR #239; 2026-12-31, CodeRabbit PR #277).
    logw("PlatformLigilo", "iOS: malfermuLigon ne ankoraŭ implementita: ${nesentemaUrlIdentigilo(url)}")
}

actual fun malfermuRetpoŝton(retpoŝto: String, temo: String, teksto: String) {
    // TODO: MFMailComposeViewController — ĝis tiam nur protokolu (A8)
    logw("PlatformLigilo", "iOS: malfermuRetpoŝton ne ankoraŭ implementita (adreso ne protokolata)")
}

actual suspend fun kopiuTekston(teksto: String): Boolean {
    platform.UIKit.UIPasteboard.generalPasteboard.setString(teksto)
    return true
}

actual suspend fun kunhaviguPerSistemo(titolo: String, teksto: String): Boolean {
    // TODO: UIActivityViewController kun la teksto; ĝis tiam la commonMain kopias en la tondujo (UIPasteboard)
    return false
}
