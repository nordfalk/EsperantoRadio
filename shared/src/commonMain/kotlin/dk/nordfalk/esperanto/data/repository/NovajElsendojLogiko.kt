package dk.nordfalk.esperanto.data.repository

import dk.nordfalk.esperanto.domain.model.Elsendo
import kotlinx.coroutines.sync.Mutex

/**
 * Pura, testebla logiko de la novaĵ-sciigoj (uzata de `NovajElsendojKontroloWorker`):
 *
 * - [filtruNovajn] / [markuViditajn] — kiuj elsendoj estas „novaj“ kaj kiel ili
 *   markiĝas kiel viditaj (laŭ id KAJ laŭ fluo-URL, tiel la sama elsendo neniam
 *   ricevas du sciigojn, eĉ se la fonto liveras ĝin dufoje kun malsamaj id-oj);
 * - [NovajElsendojGardilo] — enprocesa gardilo, ke nur unu Worker-rulo rulas
 *   samtempe (la du planitaj laboroj 7:00/16:00 povas starti samtempe, kaj tiam
 *   ambaŭ legus la saman viditan staton — 2026-12-14: duoblaj sciigoj).
 */
object NovajElsendojLogiko {

    /** Deduplik-ŝlosilo de elsendo: la audio-URL (fluo), se ekzistas, alie la id. */
    fun dedupŜlosilo(elsendo: Elsendo): String =
        if (elsendo.fluo.isNotBlank()) elsendo.fluo else elsendo.id

    /**
     * La novaj elsendoj el [plejNovaj]: sen duplikatoj ene de la fluo,
     * sen jam-viditaj id-oj, sen jam-viditaj fluo-URL-oj.
     */
    fun filtruNovajn(
        plejNovaj: List<Elsendo>,
        viditajIdoj: Set<String>,
        viditajFluoj: Set<String>,
    ): List<Elsendo> = plejNovaj
        .distinctBy { dedupŜlosilo(it) }
        .filter { it.id !in viditajIdoj && it.fluo !in viditajFluoj }

    /** Markas [novaj] kiel viditaj (la id kaj, se presente, la fluo-URL). */
    fun markuViditajn(
        novaj: List<Elsendo>,
        viditajIdoj: MutableSet<String>,
        viditajFluoj: MutableSet<String>,
    ) {
        for (elsendo in novaj) {
            viditajIdoj.add(elsendo.id)
            if (elsendo.fluo.isNotBlank()) viditajFluoj.add(elsendo.fluo)
        }
    }
}

/**
 * Enprocesa gardilo (Mutex): nur unu instanco de la Worker rajtas aktivi samtempe.
 * Se dua rulo provas ekpreni, ĝi ricevas `false` kaj devas ĉesi sen sciigi.
 */
class NovajElsendojGardilo {
    private val mutex = Mutex()

    /** `true` se la gardilo estis sukcese ekprenita, `false` se alia rulo jam aktivas. */
    fun provuEkpreni(): Boolean = mutex.tryLock()

    /** Liberigas la gardilon — voku en `finally`. */
    fun lasu() {
        mutex.unlock()
    }

    val estasAktiva: Boolean get() = mutex.isLocked
}
