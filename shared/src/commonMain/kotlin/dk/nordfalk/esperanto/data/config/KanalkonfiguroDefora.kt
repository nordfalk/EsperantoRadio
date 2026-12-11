package dk.nordfalk.esperanto.data.config

import dk.nordfalk.esperanto.AppStato
import dk.nordfalk.esperanto.data.repository.foriguKaŝon
import dk.nordfalk.esperanto.data.repository.httpMotoro
import dk.nordfalk.esperanto.data.repository.leguKaŝonJson
import dk.nordfalk.esperanto.data.repository.leguKorponLimigite
import dk.nordfalk.esperanto.data.repository.foriguKaŝon
import dk.nordfalk.esperanto.data.repository.skribuKaŝonJson
import dk.nordfalk.esperanto.logd
import dk.nordfalk.esperanto.loge
import dk.nordfalk.esperanto.logw
import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * URL de la defore elŝutebla kanalkonfiguro — la purigita strikta JSON-kopio, kiun
 * la arkiv-servilo publikigas je ĉiu rulo (vidu la skill-on `servilo-arkivo`).
 *
 * Ĝi estas la sama enhavo kiel la paktita `esperantoradio_konfiguro.json`, sed
 * sen komentoj — [KanalAgordoLeganto] tamen traktas ambaŭ formojn.
 */
const val KANALKONFIGURO_URL = "https://javabog.dk/esperanto-radio/esperantoradio_konfiguro.json"

/**
 * Kaŝnomo de la persistigita defora konfiguro: dosiero en la diska kaŝmemoro
 * (`defora_kanalkonfiguro.json`). ATENTU: pluraj KB da teksto NE persistiĝu en
 * `Settings` — sur Desktop la java.util.prefs-realigo rifuzas valorojn super
 * ~6 KB («Value too long», malkovrite 2026-11-22 ĉe reala rulado).
 */
const val KANALKONFIGURO_KAŜNOMO = "defora_kanalkonfiguro"

/**
 * Tempolimo por la elŝutpeto de la konfiguro (malgranda dosiero, ne rajtas bloki).
 */
const val KANALKONFIGURO_PETO_TEMPOLIMITO_MS = 15_000L

/**
 * Maksimuma grandeco de la konfigur-respondo en bitokoj — la vera konfiguro estas
 * ~21 KB; 256 KB estas malproksima supra limo. `leguKorponLimigite` readas
 * pecete kaj ĵetas tuj ĉe transpaso (misdirektita respondo ne enmemorigiĝas).
 */
const val KANALKONFIGURO_MAKSUMA_GRANDECO_BITOKOJ: Long = 256L * 1024

/**
 * La produktada elŝutilo por la defora kanalkonfiguro: `expectSuccess` (erarpaĝo
 * kun HTTP 200 ne plu povas trudi HTML-on kiel konfiguron sen kontrolado — kaj
 * ĝi jam ne pasas la pars-provon), propra peto-tempolimo kaj grandec-limigita
 * korpo-legado. Injektata kiel lambdo en `KanaloDeponejoImpl` (testoj povas
 * anstataŭigi ĝin).
 */
fun kreuDeforanElŝutilon(httpKliento: HttpClient): suspend (url: String) -> String = { url ->
    httpKliento.get(url) {
        expectSuccess = true
        timeout { requestTimeoutMillis = KANALKONFIGURO_PETO_TEMPOLIMITO_MS }
    }.leguKorponLimigite(limo = KANALKONFIGURO_MAKSUMA_GRANDECO_BITOKOJ)
}

/**
 * Antaŭakiras la deforan konfiguron por la unua komponado de la retversio: la
 * paktitaj emblemo-URL-oj estas CORS-blokataj en la retumilo, kaj la ordinara
 * FONA refreŝigo venas tro malfrue — la uzanto vidus rompitajn emblemojn dum
 * minutoj (malkovrite 2026-11-28). La servila konfiguro estas samdevena kaj
 * malgranda, do la retumila starto ĝin atendu (kun tempolimo).
 *
 * Revenas `null` ĉe ĉia fiasko (reto, CORS, tempolimo) — la normala ĉeno
 * (kaŝo → paktita) tiam uziĝas kiel ĝis nun (regulo A4).
 */
suspend fun antaŭakiruDeforanKonfiguron(): String? {
    val kliento = HttpClient(httpMotoro)
    try {
        return antaŭakiruDeforanKonfiguron {
            // withTimeoutOrNull (ne withTimeout): tempolimo redonu null —
            // TimeoutCancellationException heredas CancellationException, do reĵeto de ĝi
            // ĉesigus la startan korutinon antaŭ ol la UI komponiĝas (CodeRabbit-trovo, PR #230).
            withTimeoutOrNull(KANALKONFIGURO_ANTAŬAKIRO_TEMPOLIMO_MS) {
                kreuDeforanElŝutilon(kliento)(KANALKONFIGURO_URL)
            }
        }
    } finally {
        kliento.close()
    }
}

/**
 * Testebla kerno de la antaŭakiro: [elŝuto] liveras la konfiguran tekston aŭ
 * `null` (tempolimo / fiasko) — ĝia rezulto redoniĝas sen ŝanĝo; ĉia alia
 * ĵetaĵo protokoliĝas kaj iĝas `null`, KROM `CancellationException`, kiu
 * disvastiĝu (ekstera nuligo ne estas "tempolimo preterpasita").
 */
internal suspend fun antaŭakiruDeforanKonfiguron(elŝuto: suspend () -> String?): String? =
    try {
        elŝuto()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        // Throwable, ne Exception: la retumila Ktor-motoro (Js) ĵetas kotlin.Error("Fail to fetch")
        // ĉe CORS-blokado. Atendata fiasko — A4.
        logw("Kanalkonfiguro", "Antaŭakiro de la defora kanalkonfiguro fiaskis", e)
        null
    }

/** Tempolimo por la antaŭakiro — la unua ekrano ne rajtas atendi longe. */
const val KANALKONFIGURO_ANTAŬAKIRO_TEMPOLIMO_MS = 5_000L

/**
 * Elektas kaj legas la kanalkonfiguron uzotan ĉe starto, kiel la «grunddata»-fluo
 * de la malnova apo (`App.initData`): unue la persistigita (defore elŝutita)
 * versio el la diska kaŝmemoro, kun rezervo al la paktita risurco. Se la
 * persistigita teksto ne estas parsigebla (ekz. duone skribita dosiero), ĝi
 * forgesiĝas kaj la paktita uziĝas (regulo A4: unu eraro ne rajtas panei la apon).
 *
 * [antaŭakirita] (nur retversio: rezulto de [antaŭakiruDeforanKonfiguron]) venkas
 * ĉiujn aliajn — ĝi estas la plej freŝa servila versio, akirita antaŭ la unua
 * komponado; sukcese parsita ĝi ankaŭ persistiĝas, por ke la fona refreŝigo
 * videru ĝin samteksta kaj ne ĝisdatigu.
 *
 * En EVOLUA medio ([uzuDeforanKonfiguron] = falsa) neniom da tio okazas: la
 * PAKTITA konfiguro uziĝas ĉiam, kaj ankaŭ la defora refreŝigo ne ruliĝas
 * (vidu [KanaloDeponejoImpl.refreŝiguDefore]). Tiel novaj kanaloj el la
 * Git-branĉo testiĝas sen rsync al la servilo — la defora konfiguro venkus
 * la novan paktitan liston ĝis la sekva eldono. La retumilo havas evoluan
 * medion nur por LOKAJ ruloj (localhost); la publikigita retversio uzas la
 * deforan konfiguron — la paktitaj emblemo-URL-oj estas CORS-blokataj en la
 * retumilo kaj la servila versio portas la spegulitajn (2026-11-26).
 */
fun leguAgordonKunRezervo(
    leganto: KanalAgordoLeganto,
    paktitaTeksto: () -> String,
    leguKonservitan: () -> String? = { leguKaŝonJson(KANALKONFIGURO_KAŜNOMO) },
    foriguKonservitan: () -> Unit = { foriguKaŝon(KANALKONFIGURO_KAŜNOMO) },
    uzuDeforanKonfiguron: Boolean = !AppStato.estasEvoluaMedio,
    antaŭakirita: String? = null,
    skribuKonservitan: (String) -> Unit = ::konservuKanalkonfiguron,
): KanalAgordo {
    if (!uzuDeforanKonfiguron) {
        logd("Kanalkonfiguro", "Evolua medio — uzas nur la paktitan kanalkonfiguron")
        return leganto.legu(paktitaTeksto())
    }
    if (antaŭakirita != null) {
        try {
            val agordo = leganto.legu(antaŭakirita)
            if (agordo.kanaloj.isNotEmpty()) {
                try {
                    skribuKonservitan(antaŭakirita)
                } catch (e: Exception) {
                    logw("Kanalkonfiguro", "Ne povis persistigi la antaŭakiritan konfiguron", e)
                }
                logd("Kanalkonfiguro", "Uzas la antaŭakiritan konfiguron (${agordo.kanaloj.size} kanaloj)")
                return agordo
            }
            logw("Kanalkonfiguro", "Antaŭakirita konfiguro havas neniun kanalon — uzas la kutiman ĉenon")
        } catch (e: Exception) {
            logw("Kanalkonfiguro", "Antaŭakirita konfiguro ne estas parsigebla — uzas la kutiman ĉenon", e)
        }
    }
    val konservita = try {
        leguKonservitan()
    } catch (e: Exception) {
        logw("Kanalkonfiguro", "Ne povis legi la konservitan kanalkonfiguron", e)
        null
    }
    if (konservita != null) {
        try {
            return leganto.legu(konservita)
        } catch (e: Exception) {
            // A8: protokolu kun stacktrace; forgesu la putritan dosieron — la defora
            // refreŝigo povas skribi novan, kaj la paktita validas ĝis tiam.
            loge("Kanalkonfiguro", "Konservita kanalkonfiguro ne estas parsigebla — uzas la paktitan kaj forgesas ĝin", e)
            try {
                foriguKonservitan()
            } catch (e2: Exception) {
                logw("Kanalkonfiguro", "Ne povis forigi la putritan kanalkonfiguron", e2)
            }
        }
    }
    return leganto.legu(paktitaTeksto())
}

/** Skribas la krudan tekston de (sukcese parsita) defora konfiguro en la kaŝmemoron. */
fun konservuKanalkonfiguron(teksto: String) {
    skribuKaŝonJson(KANALKONFIGURO_KAŜNOMO, teksto)
}
