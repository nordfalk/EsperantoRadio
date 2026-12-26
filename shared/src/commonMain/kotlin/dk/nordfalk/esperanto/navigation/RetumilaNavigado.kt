package dk.nordfalk.esperanto.navigation

import androidx.navigation3.runtime.NavKey
import dk.nordfalk.esperanto.domain.model.Kanalo

/**
 * La paĝotitolo (langeta titolo) por la nuna vojo — sur la retumilo ĝi iĝas
 * `document.title`, do ĝi estu homlegebla anstataŭ teknika. La beta-averto de
 * la retversio vivas en la videbla supra breto kaj en index.html, ne en la titolo.
 */
fun vojaTitolo(vojo: NavKey?, kanaloj: List<Kanalo>): String {
    fun kanalNomo(slug: String) = kanaloj.firstOrNull { it.slug == slug }?.nomo ?: slug
    // null = Hejmo, nekonata vojo: sola marka titolo sen ekrannomo
    val ekrano = when (vojo) {
        is Vojo.Kanalaro -> "Ĉiuj kanaloj"
        is Vojo.KioNovas -> "Kio novas"
        is Vojo.Plejŝatataj -> "Plej ŝatataj"
        is Vojo.Serĉo -> "Serĉo"
        is Vojo.Elŝutoj -> "Elŝutoj"
        is Vojo.Ludvico -> "Ludvico"
        is Vojo.Alarmoj -> "Alarmoj"
        is Vojo.Agordoj -> "Agordoj"
        is Vojo.Diagnozo -> "Diagnozo"
        is Vojo.KanaloDetalo -> kanalNomo(vojo.slug)
        is Vojo.ElsendoDetalo -> kanalNomo(vojo.kanaloSlug)
        is Vojo.FontaRedakto -> if (vojo.slug == null) "Nova fonto" else kanalNomo(vojo.slug)
        else -> null
    }
    return if (ekrano == null) "EsperantoRadio" else "$ekrano · EsperantoRadio"
}

/**
 * Kiom da historiajn nivelojn la retumilo devas iri reen kiam la nav-stako
 * malpliiĝis pro ENPROPA reen-ago (reen-sago, tirkesta restartigo) — aŭ NULL,
 * se la historio devas resti netuŝita: la retumilo MEM jam iris reen
 * (popstate direktis la nav-popon, la profundoj kongruas) kaj dua `back()`
 * forlasus la paĝon.
 *
 * [planitaHistoriaProfundo] estas nia SINKRONA modelo de la historia pozicio —
 * inkluzive de trairoj jam planitaj per `history.go()`, kiuj `history.state`
 * ankoraŭ NE reflektas (ĝi ĝisdatiĝas nur nesinkrone). Du rapidaj enpropraj
 * reen-agoj legantaj `history.state` do povus plani tro saltojn kaj eliri
 * el la paĝo; la planita pozicio ne povas. (CodeRabbit, PR #216)
 */
fun historiaReeniro(
    memoritaNavProfundo: Int,
    novaNavProfundo: Int,
    planitaHistoriaProfundo: Int,
): Int? =
    if (novaNavProfundo < memoritaNavProfundo && planitaHistoriaProfundo > novaNavProfundo) {
        // Post antaŭen-trairo la planita pozicio povas superi la memoritan
        // profundecon — la paŝo devas eliri de ĝi. Defende: neniam iru sub
        // historian pozicion 1 (tio elirus el la apo).
        (planitaHistoriaProfundo - novaNavProfundo).coerceAtMost(planitaHistoriaProfundo - 1)
    } else {
        null
    }

/**
 * La profund-indikoj ({d}) de la historiaj eniroj, kiujn nova puŝo de la
 * nav-stako devas KREI per `pushState`. Malplena, se neniu mankas: post
 * antaŭen-trairo la antaŭen-restantaj eniroj REUZIĜAS por la novaj niveloj —
 * `pushState` ĉiam kreas NOVAN eniron, kaj dua eniro kun la sama {d} igus la
 * sekvan retumilan reeniron senefika (la popstate de la malnova eniro
 * kongruus kun la memorita profundo kaj ŝajnus nenio). (CodeRabbit, PR #216)
 */
fun historiajPuŝoj(
    memoritaNavProfundo: Int,
    planitaHistoriaProfundo: Int,
    novaNavProfundo: Int,
): IntRange =
    (maxOf(memoritaNavProfundo, planitaHistoriaProfundo) + 1)..novaNavProfundo

/**
 * Kiom da nivelojn la retumilo devas iri REEN ĉe puŝo, kiam ĝi restis
 * ANTAŬE de la nova profundo (plurnivela antaŭen-trairo post retumila reenigo)
 * — aŭ NULL, se la historio bezonas neniun korekton (pura puŝo, aŭ reuzo).
 * La nova ekrano REUZAS la ekzistan eniron {d: novaNavProfundo} — ĝi nepre
 * ekzistas pli sube, ĉar la nav-stako iam estis almenaŭ tiel profunda.
 * (CodeRabbit, PR #216)
 *
 * La popstate de la korekta trairo alvenos kun `d == novaNavProfundo`, kiu
 * jam kongruas kun la (sinkrone ĝisdatigita) memorita profundo — do ĝi
 * traktiĝas kiel Nenio kaj ne ŝajnigu retumilan reenigon.
 */
fun historiaKorekto(
    planitaHistoriaProfundo: Int,
    novaNavProfundo: Int,
): Int? =
    if (planitaHistoriaProfundo > novaNavProfundo) planitaHistoriaProfundo - novaNavProfundo else null

/**
 * Kiel traktu popstate-eventon (la retumilo navigis — eventuale plurajn
 * nivelojn samtempe, per la historia menuo de la retumilo).
 */
sealed interface PopstateTraktado {
    /**
     * Neniu ago: antaŭen-trairo, aŭ nia propra sinkronigo (`history.back()` el
     * la stak-efekto — la memorita profundo jam ĝisdatiĝis ĝis la evento alvenis).
     */
    data object Nenio : PopstateTraktado

    /**
     * UNU-nivela reen: la internaj traktiloj de la apo rajtas unue konsumi ĝin
     * (kolapso de la elfaldita mini-ludilbreto — paralelo de la `NavigationBackHandler`-konduto
     * sur Android); nur se neniu konsumas, la nav-stako popiĝas.
     */
    data object Ununivela : PopstateTraktado

    /**
     * Plurnivela salto (historia menuo): popu [nombro] da vojoj; la internaj
     * traktiloj ricevas nur la eblon konsumi sen pop-efiko (kolapso de la breto
     * ne ŝanĝas la profundecon).
     */
    data class Plurnivela(val nombro: Int) : PopstateTraktado
}

fun popstateTraktado(memoritaNavProfundo: Int, historiaProfundo: Int): PopstateTraktado = when {
    historiaProfundo >= memoritaNavProfundo -> PopstateTraktado.Nenio
    historiaProfundo == memoritaNavProfundo - 1 -> PopstateTraktado.Ununivela
    else -> PopstateTraktado.Plurnivela(memoritaNavProfundo - historiaProfundo)
}



/**
 * Integrigo inter la nav-stako kaj la RETUMILO (Historio-API, `document.title`,
 * ŝarĝekrano). Nur la wasmJs-aktualigo faras ion; sur Android, Desktop kaj iOS
 * ĉiuj metodoj estas no-op.
 *
 * Kiel ĝi funkcias (unu historia eniro po nav-nivelo):
 * je starto la nuna eniro ricevas staton `{d:1}`; ĉiu puŝo faras `history.pushState`;
 * ĉiu enpropra reenigo (reen-sago) faras `history.back()`; `popstate` kun PLI MALALTA
 * `d` ol la memorita profundo signifas retumilan reen-butonon: UNU-nivele la internaj
 * traktiloj rajtas unue konsumi ĝin (kolapso de la miniludilbreto; la historia eniro
 * tiam REARMIĜAS per `pushState`), alie la nav-stako popiĝas samkiel sur Android.
 * Ĉe la radika ekrano [Hejmo] neniuj eniroj restas — due retumila reen forlasas
 * la paĝon, kiel „eliri el la apo“ sur Android.
 */
internal expect object RetumilaNavigado {
    /**
     * Unufoja starto: je la retumilo anstataŭigu la historian staton per {d:1},
     * registru la popstate-aŭskultilon kaj kaŝu la ŝarĝekranon.
     *
     * @param onReen popu UNU vojon el la nav-stako (unu retumila reen-paŝo).
     * @param onReenProponata proponu la reen-agon al la internaj traktiloj de la
     *   apo SEN tuŝi la nav-stakon (kolapso de la elfaldita mini-ludilbreto — la
     *   reta paralelo de la NavigationBackHandler-konduto sur Android). Revenu ĉu
     *   konsumita; se jes, la retumila historia eniro rearmiĝas (pushState) kaj
     *   la stako restas netuŝita.
     */
    fun startu(onReen: () -> Unit, onReenProponata: () -> Boolean)

    /**
     * La nav-stako ŝanĝiĝis (puŝo, reenigo, langet-ŝanĝo) — sinkronigu la
     * historian de la retumilo kaj ĝisdatigu `document.title`.
     */
    fun stakŜanĝiĝis(novaProfundo: Int, titolo: String?)
}
