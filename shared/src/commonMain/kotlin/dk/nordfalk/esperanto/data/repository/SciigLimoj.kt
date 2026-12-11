package dk.nordfalk.esperanto.data.repository

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Ero de la sciig-registrejo: sciig-ID + la kanalo al kiu ĝi apartenas
 * (bezona por la po-kanala limo). La registrejo estas ordigita de la
 * plej malnova al la plej nova ero.
 */
data class SciigRegistrejoEro(val sciigId: Int, val kanaloSlug: String)

/**
 * Rezulto de [limiguSciigojn]: la nova stato de la registrejo kaj la
 * ID-oj de sciigoj kiujn la fino devas forigi.
 */
data class SciigLimaRezulto(
    /** La sciigoj kiuj restas aktivaj (kun la nova ero), plej malnova unue. */
    val aktivaj: List<SciigRegistrejoEro>,
    /** ID-oj forigendaj ĉar ili superus la limojn. */
    val forigotaj: List<Int>,
)

/**
 * Limoj por la sciigoj pri novaj elsendoj (uzanta deziro, 2026-10-20):
 * maksimume [SCIIG_LIMO_SUMA] samtempaj sciigoj, maksimume [SCIIG_LIMO_PO_KANALO]
 * de la sama kanalo. Kiam limo atingiĝas, la plej malnovaj sciigoj malaperas —
 * tiel oni ne dronas pri sciigoj.
 */
const val SCIIG_LIMO_SUMA = 7
const val SCIIG_LIMO_PO_KANALO = 3

/**
 * La fiksa sciig-ID de la alarmo (vidu `AlarmoReceivilo.SCIIGO_ID` en androidMain) —
 * la kreskanta serio de sciigoj pri novaj elsendoj devas neniam transpreni ĝin.
 */
const val REZERVITA_SCIIG_ID = 4711

/**
 * Rezervita zono por la ID-oj de la kanalaj grup-sumaj sciigoj (unu stabila ID
 * po kanalo — vidu [sumoSciigIdPorKanalo]). La kreskanta serio de sciigoj pri
 * novaj elsendoj saltas la tutan zonon per [sekvaSciigId].
 */
const val SUMO_ZONO_MIN = 4720
const val SUMO_ZONO_MAKS = 4799

/**
 * La sekva sciig-ID el la kreskanta serio — sed neniam en la rezervitaj zonoj:
 * [REZERVITA_SCIIG_ID] - 1 kaj [REZERVITA_SCIIG_ID] (la alarma sciigo; ankaŭ
 * evitata pro la „Ludi“-ago de sciigo, kiu uzas la pet-identigilon sciigId + 1),
 * kaj la sumo-zono [SUMO_ZONO_MIN]..[SUMO_ZONO_MAKS] (la grup-sumaj sciigoj).
 * Transpreno anstataŭigus la rezervitan sciigon per sciigo pri nova elsendo
 * (kaj inverse).
 */
fun sekvaSciigId(nuna: Int): Int {
    var id = (nuna + 1).coerceAtMost(Int.MAX_VALUE - 2)
    if (id in (REZERVITA_SCIIG_ID - 1)..SUMO_ZONO_MAKS) {
        id = SUMO_ZONO_MAKS + 1
    }
    return id
}

/** Protektas la legado-modifado-skribon de la sum-ID-mapado kontraŭ samtempaj worker-oj. */
private val sumoSciigIdMutex = Mutex()

/**
 * Donas la stabila sciig-ID de la grup-suma sciigo por kanalo [slug].
 *
 * Ĉiu kanalo ricevas unu ID el la zono [SUMO_ZONO_MIN]..[SUMO_ZONO_MAKS],
 * konservita en Settings ([SettingsKeys.SUMO_SCIIGAJ_IDJ] kiel "slug:id,slug:id") —
 * do la sama kanalo ĉiam ricevas la saman ID-on kaj ĝia suma sciigo ĝisdatiĝas
 * anstataŭ stakiĝi, ankaŭ post aplik-ĝisdatigoj.
 *
 * La legado-modifado-skribo estas protektata per [sumoSciigIdMutex], ĉar du
 * samtempaj worker-oj (matene kaj posttagmeze estas apartaj unikaj laboroj)
 * povus alie asigni la saman ID-on al du malsamaj kanaloj.
 */
suspend fun sumoSciigIdPorKanalo(settings: com.russhwolf.settings.Settings, slug: String): Int =
    sumoSciigIdMutex.withLock {
        val mapo = settings.getString(SettingsKeys.SUMO_SCIIGAJ_IDJ, "")
            .split(",")
            .mapNotNull { ero ->
                val s = ero.substringBefore(':')
                val id = ero.substringAfter(':', "").toIntOrNull()
                if (s.isBlank() || id == null) null else s to id
            }
            .toMap()
            .toMutableMap()
        mapo[slug]?.let { return@withLock it }
        // toSet(), ne toSortedSet() — tiu ĉi lasta estas JVM-nur kaj rompas la wasmJs-kompiladon
        val uzitaj = mapo.values.toSet()
        val id = (SUMO_ZONO_MIN..SUMO_ZONO_MAKS).firstOrNull { it !in uzitaj }
            // Teorie neatingebla: la konfiguro havas ≤26 kanalojn, la zono 80 lokojn —
            // sed se la zono pleniĝus, la kolizia rezervo estas preferebla ol ĵeti
            ?: (SUMO_ZONO_MIN + ((slug.hashCode() and 0x7fffffff) % (SUMO_ZONO_MAKS - SUMO_ZONO_MIN + 1)))
        mapo[slug] = id
        settings.putString(
            SettingsKeys.SUMO_SCIIGAJ_IDJ,
            mapo.entries.joinToString(",") { "${it.key}:${it.value}" },
        )
        id
    }

/**
 * Enmetas novan sciigon en la registrejon kaj aplikas la limojn.
 *
 * La po-kanala limo aplikiĝas unue (je la kanalo de la nova sciigo), poste la
 * suma. La forigotaj eroj estas ĉiam la plej malnovaj — do la uzanto vidas
 * ĉiam la plej freŝajn sciigojn, maksimume 3 po kanalo kaj 7 entute.
 *
 * @param aktivaj la nunaj eroj, plej malnova unue (malplena ĉe la unua sciigo)
 * @param nova la ĵus sendota sciigo
 */
fun limiguSciigojn(
    aktivaj: List<SciigRegistrejoEro>,
    nova: SciigRegistrejoEro,
): SciigLimaRezulto {
    // La nova anstataŭigas eblan sam-ID-an eron kaj venas laste (plej nova)
    val kunNova = aktivaj.filter { it.sciigId != nova.sciigId } + nova
    val restantaj = kunNova.toMutableList()
    val forigotaj = mutableListOf<SciigRegistrejoEro>()

    // 1. Po-kanala limo: de la kanalo de la nova sciigo gardu nur la plej novajn
    val deKanalo = restantaj.filter { it.kanaloSlug == nova.kanaloSlug }
    if (deKanalo.size > SCIIG_LIMO_PO_KANALO) {
        val malnovaj = deKanalo.take(deKanalo.size - SCIIG_LIMO_PO_KANALO)
        forigotaj.addAll(malnovaj)
        restantaj.removeAll(malnovaj.toSet())
    }

    // 2. Suma limo: gardu nur la plej novajn
    if (restantaj.size > SCIIG_LIMO_SUMA) {
        val malnovaj = restantaj.take(restantaj.size - SCIIG_LIMO_SUMA)
        forigotaj.addAll(malnovaj)
        restantaj.removeAll(malnovaj.toSet())
    }

    return SciigLimaRezulto(aktivaj = restantaj.toList(), forigotaj = forigotaj.map { it.sciigId })
}

/**
 * Legas la sciig-registrejon el la agordo. Formato: CSV de "id:slug",
 * ekz. "1001:kernpunkto,1002:muzaiko" (slugs ne enhavas ',' nek ':').
 */
fun leguSciigRegistrejon(settings: com.russhwolf.settings.Settings): List<SciigRegistrejoEro> {
    val teksto = settings.getString(SettingsKeys.SCIIG_REGISTREJO, "")
    if (teksto.isBlank()) return emptyList()
    return teksto.split(",").mapNotNull { ero ->
        val id = ero.substringBefore(':').toIntOrNull() ?: return@mapNotNull null
        val slug = ero.substringAfter(':', "")
        if (slug.isBlank()) return@mapNotNull null
        SciigRegistrejoEro(id, slug)
    }
}

/** Skribas la sciig-registrejon en la agordon (maks. [SCIIG_LIMO_SUMA] eroj). */
fun skribuSciigRegistrejon(settings: com.russhwolf.settings.Settings, eroj: List<SciigRegistrejoEro>) {
    settings.putString(
        SettingsKeys.SCIIG_REGISTREJO,
        eroj.joinToString(",") { "${it.sciigId}:${it.kanaloSlug}" },
    )
}
