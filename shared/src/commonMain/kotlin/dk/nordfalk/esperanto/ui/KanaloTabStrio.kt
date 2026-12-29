package dk.nordfalk.esperanto.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.logd
import dk.nordfalk.esperanto.logi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/**
 * Fiksa, horizontale rulumenda langet-strio super la kanala paĝilo —
 * fidela rekreo de la PagerSlidingTabStrip de la malnova apo:
 *
 * - kompaktaj rektangulaj ĉeloj kun vertikalaj disigiloj (la malnova
 *   dividerPaint, 1px),
 * - solida indikila bloko, kiu GLITAS kontinue inter la nuna kaj la sekva
 *   langeto dum svipo — interpolata laŭ currentPageOffsetFraction en
 *   drawBehind (kiel la malnova onDraw kun indicatorHeight),
 * - la strio mem ruliĝas kun la fingro: la nuna langeto estas fiksita je
 *   52dp de la maldekstra rando (la malnova scrollOffset) kaj glitas
 *   maldekstren po frakcio × langetlarĝo je ĉiu kadro (kiel la malnova
 *   scrollToChild) — je frakcio = 1 la sekva langeto precize transprenas
 *   la lokon, do la transdono estas senjunta.
 *
 * La paĝ-stato estas legata rekte el [paĝoStato] en desegno kaj
 * snapshotFlow (sen rekomponado po kadro); [onElektu] devas movi la
 * paĝilon (ekz. animateScrollToPage) — dum tiu animacio la strio glitas
 * kun ĝi per la sama mekanismo.
 */
@Composable
fun KanaloTabStrio(
    kanaloj: List<Kanalo>,
    paĝoStato: PagerState,
    onElektu: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listoStato = rememberLazyListState()
    // La malnova scrollOffset = 52dp: la nuna langeto ripozas je 52dp de la
    // maldekstra rando, do la vosto de la antaŭa langeto restas videbla.
    val pinPx = with(LocalDensity.current) { 52.dp.roundToPx() }

    // Ruligu la strion kun la paĝilo (la malnova scrollToChild).
    // withFrameNanos + conflate: scrollToItem NE rajtas ruli dum la mezura
    // fazo (Compose tiam ĵetas eraron pri mezuro vokita dum mezuro) — la
    // paĝilo skribas sian frakcion ĝuste dum sia mezuro, do ni atendas la
    // sekvan kadron; conflate lasas nur la plej freŝan frakcion (unu rulo
    // po kadro).
    LaunchedEffect(paĝoStato, listoStato) {
        snapshotFlow { paĝoStato.currentPage to paĝoStato.currentPageOffsetFraction }
            .distinctUntilChanged()
            .conflate()
            .collect { (krudaPaĝo, krudaFrakcio) ->
                withFrameNanos { }
                val (paĝo, frakcio) = normaliguPaĝon(krudaPaĝo, krudaFrakcio)
                val larĝo = listoStato.layoutInfo.visibleItemsInfo
                    .firstOrNull { it.index == paĝo }?.size
                try {
                    // scrollToItem(index, scrollOffset) metas la item-komencon je
                    // x = −scrollOffset: je frakcio 0 la nuna langeto ripozas je
                    // +pinPx, je frakcio 1 la sekva transprenas.
                    listoStato.scrollToItem(
                        paĝo,
                        (if (larĝo != null) (frakcio * larĝo).roundToInt() else 0) - pinPx,
                    )
                } catch (e: CancellationException) {
                    // Uzanta trenado de la strio povas nuligi tiun rulon (pli
                    // prioritata mutatoro) — la kolektanto NE mortu; nur la
                    // propra nuligo de la efiko disvastiĝu (ensureActive tiam
                    // ĵetas ĝin denove). (CodeRabbit, PR #274)
                    coroutineContext.ensureActive()
                    logd("KanaloTabStrio", "Rulo nulita de uzanta gesto: ${e.message}")
                }
            }
    }

    // Kiel la malnova apo (griza strio + blanka glitanta bloko + malhela teksto):
    // la strio estas nuanco el onSurfaceVariant super la suba fono, la bloko
    // estas surface — tiel la bloko ĉiam kontrastas kun la strio, en hela kaj
    // malhela temoj, kaj la teksto (onSurfaceVariant) legeblas sur ambaŭ.
    val striaFono = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
    val blokaKoloro = MaterialTheme.colorScheme.surface
    val disigaKoloro = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(striaFono)
    ) {
        LazyRow(
            state = listoStato,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .testTag("kanaloTabStrio")
                // La glitanta indikila bloko — desegnata MALANTAŬ la ĉeloj,
                // interpolata inter la nuna kaj la sekva langeto laŭ la
                // svipa frakcio (kiel la malnova onDraw).
                .drawBehind {
                    val vidataj = listoStato.layoutInfo.visibleItemsInfo
                    // currentPageOffsetFraction varias inter −0.5 kaj +0.5 kaj
                    // ŝanĝas signon kiam currentPage antaŭeniras — normaligu al
                    // (planka paĝo, frakcio ∈ [0,1)), kiel la malnova ViewPager.
                    // Alie la bloko saltus ĉe malegalaj langetlarĝoj. (CodeRabbit, PR #274)
                    val (paĝo, frakcio) = normaliguPaĝon(
                        paĝoStato.currentPage,
                        paĝoStato.currentPageOffsetFraction,
                    )
                    val nuna = vidataj.firstOrNull { it.index == paĝo } ?: return@drawBehind
                    val sekva = vidataj.firstOrNull { it.index == paĝo + 1 }
                    val maldekstra = if (sekva != null)
                        lerp(nuna.offset.toFloat(), sekva.offset.toFloat(), frakcio)
                    else nuna.offset.toFloat()
                    val dekstra = if (sekva != null)
                        lerp((nuna.offset + nuna.size).toFloat(), (sekva.offset + sekva.size).toFloat(), frakcio)
                    else (nuna.offset + nuna.size).toFloat()
                    drawRect(
                        color = blokaKoloro,
                        topLeft = Offset(maldekstra, 0f),
                        size = Size(dekstra - maldekstra, size.height),
                    )
                },
        ) {
            itemsIndexed(kanaloj, key = { _, kanalo -> kanalo.slug }) { indekso, kanalo ->
                Row(modifier = Modifier.fillMaxHeight()) {
                    KanaloLangeto(
                        kanalo = kanalo,
                        elektita = indekso == paĝoStato.currentPage,
                        onKlako = { onElektu(indekso) },
                    )
                    // Vertikala disigilo post ĉiu langeto krom la lasta
                    if (indekso < kanaloj.lastIndex) {
                        Box(
                            Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(disigaKoloro)
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = disigaKoloro)
    }
}

/**
 * Normaligu la paĝ-staton al la malnova ViewPager-konvencio: [PagerState]
 * raportas `currentPage` kiel la PLEJ PROKSIMAN paĝon kaj
 * `currentPageOffsetFraction` inter −0.5 kaj +0.5 (ĝia signo ŝanĝiĝas kiam
 * `currentPage` antaŭeniras), dum la malnova ViewPager ĉiam raportis
 * `position = floor(sia pozicio)` kaj `positionOffset ∈ [0,1)`.
 *
 * Redonas (paĝo = floor, frakcio ∈ [0,1)) — uzata de la glitanta bloko kaj de
 * la kun-rulado, por ke ambaŭ ĝuste interpolu ankaŭ ĉe negativaj frakcioj
 * kaj malegalaj langetlarĝoj. (CodeRabbit, PR #274)
 */
internal fun normaliguPaĝon(krudaPaĝo: Int, krudaFrakcio: Float): Pair<Int, Float> =
    if (krudaFrakcio < 0f) {
        (krudaPaĝo - 1).coerceAtLeast(0) to (krudaFrakcio + 1f)
    } else {
        krudaPaĝo to krudaFrakcio
    }

@Composable
private fun KanaloLangeto(
    kanalo: Kanalo,
    elektita: Boolean,
    onKlako: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .selectable(
                selected = elektita,
                onClick = {
                    logi("Klako", "kanalo-langeto: ${kanalo.slug}")
                    onKlako()
                },
                role = Role.Tab,
            )
            .testTag("kanaloTab_${kanalo.slug}")
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = kanalo.nomo,
            maxLines = 1,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
