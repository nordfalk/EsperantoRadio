package dk.nordfalk.esperanto.data.repository

import com.russhwolf.settings.Settings
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.domain.repository.ProprajFontojDeponejo
import dk.nordfalk.esperanto.logi
import dk.nordfalk.esperanto.loge
import dk.nordfalk.esperanto.logw
import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.plugins.timeout
import io.ktor.client.request.prepareGet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** La origino (skemo + gastiganto, sen vojo/demando) de URL — por relativeco-kontroloj. */
fun originoDe(url: String): String? =
    Regex("(?i)^(https?://[^/?#]+)").find(url.trim())?.groupValues?.get(1)

/** Prefikso de la slug de ĉiu propra (uzant-aldonita) RSS-fonto. */
const val PROPRA_SLUG_PREFIKSO = "propra-"

/**
 * Generas la slug-on de nova propra fonto el ĝia RSS-URL: `propra-` + 8-signa
 * haketaĵo de la URL. La slug estas STABILA (dependas nur de la URL) — redakto
 * de la fonto ne ŝanĝas ĝin, tiel ke la elsendo-ID-oj (`<slug>:<guid>`), la
 * diska kaŝmemoro kaj la uzantdatumoj (ludpozicioj, elŝutoj) restas ligitaj.
 */
fun novaPropraSlug(rssUrl: String): String =
    PROPRA_SLUG_PREFIKSO + rssUrl.trim().hashCode().toUInt().toString(16).padStart(8, '0')

/**
 * Generas slug por NOVA propra fonto, evitante koliziojn kun jam okupitaj slug-oj
 * (haketaĵ-kolizio, aŭ fonto kies RSS-URL poste estis redaktita al alia adreso —
 * tia fonto konservas sian originan slug kaj „re-aldono“ de la malnova URL ne rajtas
 * anstataŭigi ĝin). Se la bazo-slug estas okupita, aldonas numeran sufikson
 * (`-2`, `-3`, …) ĝis libera. (CodeRabbit-trovo en PR #239)
 */
fun novaPropraSlugEvanteKolizion(rssUrl: String, okupitajSlugoj: Set<String>): String {
    val bazo = novaPropraSlug(rssUrl)
    if (bazo !in okupitajSlugoj) return bazo
    var n = 2
    while ("$bazo-$n" in okupitajSlugoj) n++
    return "$bazo-$n"
}

/**
 * Nesentema identigilo de URL por protokoloj (ankaŭ Sentry): nur skemo + gastiganto
 * (origino). Vojo kaj demandoparametroj povas enhavi alirsekretojn (ekz. token
 * en `?token=…`) kaj ne aperu en la protokoloj. (CodeRabbit-trovo en PR #239)
 */
fun nesentemaUrlIdentigilo(url: String?): String {
    if (url.isNullOrBlank()) return ""
    // sen origino (ne-http): detranĉu demandon/fragmenton (eble token), forigu akreditaĵojn, nur mallongigu
    val origino = originoDe(url) ?: return url.trim().substringBefore('?').substringBefore('#')
        .replace(Regex("^[^/]*@"), "").take(40)
    // forigu eventualajn akreditaĵojn (uzanto:pasvorto@, grexis la lastan '@') — neniam en protokolojn (CWE-532)
    return origino.replace(Regex("(?i)^(https?://).*@"), "$1")
}

/** Tempolimo por la elŝuto de propra RSS-fluo dum la antaŭrigardo en la redaktilo. */
const val FONTO_ELŜUTO_TEMPOLIMO_MS = 15_000L

/**
 * La produktada elŝutilo de arbitra RSS-fluo por la fonto-redaktilo
 * (antaŭrigardo de proponoj): `expectSuccess` (4xx/5xx → escepto, ĵetata ene de
 * `execute` ANTAŬ ol la korpo estas legata), propra peto-tempolimo kaj
 * grandec-limigita korpo-legado (G45).
 *
 * ATENTU: `prepareGet(...).execute { … }` estas uzata INTENCE — en Ktor 3 la
 * simpla `get()` jam enmemorigas la tutan korpon antaŭ reveno, do
 * `leguKorponLimigite` aplikus la limon tro malfrue (nur Content-Length
 * protektus, kaj ne ĉe chunked-respondoj). Ene de `execute` la korpo estas
 * legata PECETE per la kanalo kaj la limo ĉesigas la legadon tuj ĉe transpaso.
 * (CodeRabbit-trovo en PR #239)
 *
 * Injektata kiel lambdo, por ke testoj povu anstataŭigi ĝin.
 */
fun kreuFluanElŝutilon(httpKliento: HttpClient): suspend (url: String) -> String = { url ->
    httpKliento.prepareGet(url) {
        expectSuccess = true
        timeout { requestTimeoutMillis = FONTO_ELŜUTO_TEMPOLIMO_MS }
    }.execute { respondo ->
        respondo.leguKorponLimigite(limo = MAKSIMUMA_FLUA_GRANDECO_BITOKOJ)
    }
}

/**
 * Persista deponejo de la propraj RSS-fontoj de la uzanto.
 *
 * Persisto: JSON-aro de [Kanalo] en Settings sub `propraj_fontoj` (kiel
 * PersistaLudatojDeponejo). ATENTU: sur Desktop la java.util.prefs-realigo
 * rifuzas valorojn super ~6 KB — la skribo estas do gardata (runCatching + logw,
 * regulo A8): tro multaj/longaj propraj fontoj restas tiam nur enmemoraj por la
 * aktuala seanco. (La diska kaŝmemoro ne taŭgus: sur wasmJs ĝi estas senefika,
 * kaj Settings funkcias tie per localStorage.)
 */
class PersistaProprajFontojDeponejo(
    private val settings: Settings,
) : ProprajFontojDeponejo {

    private val json = Json { ignoreUnknownKeys = true }

    private fun legu(): List<Kanalo> {
        val str = settings.getString(SettingsKeys.PROPRAJ_FONTOJ, "")
        if (str.isEmpty()) return emptyList()
        return runCatching { json.decodeFromString<List<Kanalo>>(str) }
            .getOrElse { e ->
                // Rompita JSON (duone skribita valoro k.a.) — ne mortigu la apon (A4)
                loge("ProprajFontoj", "Malsukcesis dekodi la proprajn fontojn — komencas freŝe", e)
                emptyList()
            }
            // Malnovaj skriboj povus havi la kampon mankanta — ĉiam devigu true
            .map { it.copy(estasPropra = true) }
    }

    private fun skribu(fontoj: List<Kanalo>) {
        runCatching { settings.putString(SettingsKeys.PROPRAJ_FONTOJ, json.encodeToString(fontoj)) }
            .onFailure { e -> logw("ProprajFontoj", "Ne povis persistigi la proprajn fontojn (eble tro longa valoro por la platformo)", e) }
    }

    private val _fontoj = MutableStateFlow(legu())
    override fun observiProprajnFontojn(): StateFlow<List<Kanalo>> = _fontoj.asStateFlow()

    /** Mutex ĉirkaŭ la legu-modifu-skribu-ciklo (kiel en PersistaLudatojDeponejo). */
    private val mutex = Mutex()

    override suspend fun getFonto(slug: String): Kanalo? = _fontoj.value.find { it.slug == slug }

    override suspend fun konservuFonton(kanalo: Kanalo) {
        mutex.withLock {
            val estasNova = _fontoj.value.none { it.slug == kanalo.slug }
            val nova = _fontoj.value.filter { it.slug != kanalo.slug } + kanalo.copy(estasPropra = true)
            skribu(nova)
            _fontoj.value = nova
            if (estasNova) {
                // Averto al la prizorganto (Sentry-logs kiel warn — NE erara kvoto):
                // la uzanto aldonis propran fonton, do eble indas aldoni la saman
                // kanalon MEM al la kanalkonfiguro (tiel ĝi aperus por ĉiuj uzantoj).
                // NE la plenan RSS-URL-on: vojo/demandoparametroj povas enhavi
                // alirsekretojn — nur nesenteman identigilon (gastiganton) + nomo + slug
                // (CodeRabbit-trovo pri sekureco en PR #239)
                logw(
                    "ProprajFontoj",
                    "Uzanto aldonis novan propran fonton: „${kanalo.nomo}“ " +
                        "(${nesentemaUrlIdentigilo(kanalo.podkastaRssUrl)}, slug ${kanalo.slug}) — " +
                        "eble pripensi aldoni la saman kanalon mem al la kanalkonfiguro"
                )
            }
            logi("ProprajFontoj", "Konservis ${kanalo.slug} „${kanalo.nomo}“ (${nova.size} propraj fontoj entute)")
        }
    }

    override suspend fun forigiFonton(slug: String) {
        mutex.withLock {
            val nova = _fontoj.value.filter { it.slug != slug }
            if (nova.size == _fontoj.value.size) return
            skribu(nova)
            _fontoj.value = nova
            logi("ProprajFontoj", "Forigis $slug (${nova.size} propraj fontoj restas)")
        }
    }
}
