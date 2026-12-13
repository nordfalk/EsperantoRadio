package dk.nordfalk.esperanto.data.repository

import dk.nordfalk.esperanto.data.config.KANALKONFIGURO_KAŜNOMO
import dk.nordfalk.esperanto.data.config.KANALKONFIGURO_URL
import dk.nordfalk.esperanto.data.config.KanalAgordo
import dk.nordfalk.esperanto.data.config.KanalAgordoLeganto
import dk.nordfalk.esperanto.data.config.alKanalo
import dk.nordfalk.esperanto.data.config.konservuKanalkonfiguron
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.domain.repository.KanaloDeponejo
import dk.nordfalk.esperanto.domain.repository.ProprajFontojDeponejo
import dk.nordfalk.esperanto.logw
import dk.nordfalk.esperanto.logd
import dk.nordfalk.esperanto.loge
import dk.nordfalk.esperanto.logi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * KanaloDeponejo-implentaĵo.
 *
 * Kiel en la malnova apo («grunddata») la konfiguro havas du tavolojn:
 * 1. **Komenca agordo** — jam parsita ĉe starto fare de `AppStato.inicialigu`
 *    (unue la persistigita defora versio el la diska kaŝmemoro, rezerve la
 *    paktita risurco — `leguAgordonKunRezervo`).
 * 2. **Defora refreŝigo** — [refreŝiguDefore] (unufoje po starto, lanĉita de
 *    `AppStato.inicialigu`) elŝutas la konfiguron de la servilo; nur se la
 *    teksto ŝanĝis KAJ estas parsigebla kun ne-malplena kanalaro, ĝi
 *    anstataŭigas la nunan kanal-liston (StateFlow) kaj persistiĝos por la
 *    sekva starto. Fiasko aŭ ne-parsigebla respondo neniam tuŝas la nunan
 *    staton (A4).
 */
class KanaloDeponejoImpl(
    private val leganto: KanalAgordoLeganto,
    komencaAgordo: KanalAgordo,
    /** Elŝutas la konfiguran tekston defore; ĵetas ĉe ret-fiasko. Nul = defora refreŝigo malŝaltita. */
    private val elŝutuDefore: (suspend (url: String) -> String)? = null,
    /** URL de la defora konfiguro. */
    private val konfiguroUrl: String = KANALKONFIGURO_URL,
    /** Legas la persistigitan konfiguran tekston (diska kaŝmemoro). */
    private val leguKonservitan: () -> String? = { leguKaŝonJson(KANALKONFIGURO_KAŜNOMO) },
    /** Skribas la konfiguran tekston en la kaŝmemoron. */
    private val skribuKonservitan: (String) -> Unit = ::konservuKanalkonfiguron,
    /** Alvokata kiam freŝa, sukcese parsita defora agordo anstataŭigas la malnovan (kanal-listo, apaj novaĵoj k.a.). */
    private val alFreŝaAgordo: (KanalAgordo) -> Unit = {},
    /**
     * Deponejo de la propraj (uzant-aldonitaj) RSS-fontoj. Se donita, ili estas
     * AŬTOMATE kunfandataj kun la konfiguroj kanaloj (konfiguroj kanaloj unue,
     * propraj poste; slug-kolizio → la konfiguro venkas) — ankaŭ post defora
     * refreŝigo, ĉar tiam nur [_konfiguaj] anstataŭiĝas.
     */
    private val proprajFontoj: ProprajFontojDeponejo? = null,
    /** Skopo por la kombina kolekto de [_konfiguaj] + propraj fontoj; en testoj transdoneblas la testa amplekso. */
    private val fontoSkopo: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
) : KanaloDeponejo {

    /** La kanaloj el la (komenca aŭ defore refreŝigita) kanalkonfiguro. */
    private val _konfiguaj = MutableStateFlow(komencaAgordo.kanaloj.map { it.alKanalo() })

    /** La tuta videbla listo: konfiguroj + propraj fontoj (kombiniu). */
    private val _kanaloj = MutableStateFlow(kombiniu(_konfiguaj.value, proprajFontoj?.observiProprajnFontojn()?.value ?: emptyList()))
    override fun observiKanalojn(): StateFlow<List<Kanalo>> = _kanaloj.asStateFlow()

    /** Konfiguroj kanaloj unue, propraj poste; propra fonto kies slug kolizias kun konfiguro estas faldata. */
    private fun kombiniu(konfiguaj: List<Kanalo>, propraj: List<Kanalo>): List<Kanalo> {
        val slugs = konfiguaj.map { it.slug }.toSet()
        return konfiguaj + propraj.filter { it.slug !in slugs }
    }

    init {
        logi("KanaloDeponejo", "Ŝargis ${_konfiguaj.value.size} kanalojn (konservita aŭ paktita konfiguro)")
        proprajFontoj?.let { proparj ->
            fontoSkopo.launch {
                combine(_konfiguaj, proparj.observiProprajnFontojn()) { konf, propraj -> kombiniu(konf, propraj) }
                    .collect { _kanaloj.value = it }
            }
        }
    }

    override suspend fun getKanalojn(fortoRefresigi: Boolean): List<Kanalo> {
        if (_kanaloj.value.isEmpty()) {
            logw("KanaloDeponejo", "Kanallisto malplena — la komenca agordo havis neniun kanalon")
        }
        return _kanaloj.value
    }

    override suspend fun getKanalo(slug: String): Kanalo? {
        return _kanaloj.value.find { it.slug == slug }
    }

    /**
     * Elŝutas la kanalkonfiguron defore kaj, se vere nova, parsigebla kaj
     * ne-malplena, anstataŭigas la kanalliston kaj persistigas la tekston — la
     * fluo de la malnova apo `hentEvtNyeGrunddata`: komparo kontraŭ la konservita
     * teksto, pars-provo en freŝa objekto (neniam rompu la nunan staton), nur post
     * sukceso skribo kaj anstataŭigo. Fiasko estas atendata kaj nur protokoliĝas.
     *
     * ATENTU: en EVOLUA medio (debug-konstruo/emulilo; la retumilo nur ĉe
     * LOKAJ ruloj) la lanĉanto (AppStato) NENIAM vokas tion — tie la paktita
     * konfiguro devas venki (vidu leguAgordonKunRezervo).
     */
    suspend fun refreŝiguDefore() {
        val elŝutilo = elŝutuDefore ?: return
        val novaTeksto = try {
            elŝutilo(konfiguroUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Throwable, ne Exception: la retumila Ktor-motoro (Js) ĵetas kotlin.Error("Fail to fetch")
            // ĉe CORS-blokado (vidu ElsendoDeponejoToleremoTest). Atendata fiasko — A4.
            logw("KanaloDeponejo", "Ne povis elŝuti la kanalkonfiguron de $konfiguroUrl", e)
            return
        }
        if (novaTeksto.isBlank()) {
            logw("KanaloDeponejo", "La konfigura respondo havis malplenan korpon — konservas la nunan")
            return
        }
        if (novaTeksto.trim() == leguKonservitan()?.trim()) {
            logd("KanaloDeponejo", "Defora kanalkonfiguro samas kiel la konservita — neniu ĝisdatigo")
            return
        }
        val novaAgordo = try {
            leganto.legu(novaTeksto)
        } catch (e: Exception) {
            // Vera problemo: la servilo redonis ne-parsigeblan konfiguron
            // (aŭ HTML-erarpaĝon). NENIAM anstataŭigi la nunan staton (A4).
            logw("KanaloDeponejo", "Defora kanalkonfiguro ne estas parsigebla — konservas la nunan", e)
            return
        }
        if (novaAgordo.kanaloj.isEmpty()) {
            // Gardilo: konfiguro sen ajna kanalo estas preskaŭ certe fuŝa
            // (erarpaĝo redonita kun HTTP 200, duon-skribita dosiero) — ne akceptu.
            logw("KanaloDeponejo", "Defora kanalkonfiguro havas neniun kanalon — verŝajne fuŝa, konservas la nunan")
            return
        }
        try {
            skribuKonservitan(novaTeksto)
        } catch (e: Exception) {
            // Persistigo fiaskis (ekz. plena disko) — la viva ĝisdatigo tamen okazas;
            // nur la SEKVA starto restas ĉe la malnova versio (kaj tiam refreŝiĝas).
            logw("KanaloDeponejo", "Ne povis persistigi la freŝan kanalkonfiguron", e)
        }
        // Nur la konfiguroj parto anstataŭiĝas — la kombina kolekto (init) mem
        // re-kunfandas ĝin kun la propraj fontoj, do ili pluvivas la refreŝigon.
        // Sen propraj fontoj (null) neniu kolektas, do _kanaloj estas aktualigata
        // rekte ĉi tie.
        _konfiguaj.value = novaAgordo.kanaloj.map { it.alKanalo() }
        if (proprajFontoj == null) _kanaloj.value = _konfiguaj.value
        // Nombro de la propraj fontoj rekte el la deponejo — _kanaloj ankoraŭ
        // enhavas la MALNOVAN kombinaĵon (la kolektanto ĵus ekigos) (PR #239)
        val nPropraj = proprajFontoj?.observiProprajnFontojn()?.value?.size ?: 0
        logi("KanaloDeponejo", "Ricevis freŝan kanalkonfiguron: ${_konfiguaj.value.size} konfiguroj kanaloj (+ $nPropraj propraj)")
        try {
            alFreŝaAgordo(novaAgordo)
        } catch (e: Exception) {
            loge("KanaloDeponejo", "Eraro en la reagado al freŝa kanalkonfiguro", e)
        }
    }
}
