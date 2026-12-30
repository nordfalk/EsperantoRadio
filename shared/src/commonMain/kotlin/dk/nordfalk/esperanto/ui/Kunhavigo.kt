package dk.nordfalk.esperanto.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dk.nordfalk.compose.material3.DrawerState
import dk.nordfalk.compose.material3.ModalNavigationDrawer
import dk.nordfalk.esperanto.domain.model.LudantoInformo
import dk.nordfalk.esperanto.domain.model.LudantoStato
import dk.nordfalk.esperanto.domain.model.Sonfonto
import dk.nordfalk.esperanto.logi

/**
 * La korpo de kunhavigota teksto, kiam la platformo ne havas share-menuon
 * (web, desktop, iOS): la titolo sekvas kiel unua linio, por ke ĝi ne perdiĝu
 * en la tondujo.
 */
fun kunhavigaKorpo(titolo: String, teksto: String): String = "$titolo\n\n$teksto"

/**
 * Kiel sukcesis la kunhavigo — por ke la UI montru konfirmon laŭ la EFEKTIVA
 * rezulto (ankaŭ sur Android, se la share-menuo malsukcesas kaj kopiiĝas
 * al la tondujo, la uzanto devas vidi tion).
 */
enum class KunhavigRezulto {
    /** La sistemo mem montris la share-menuon (Android). */
    SISTEMO,
    /** La teksto (kun titolo) estas kopiita en la tondujo — la UI montru konfirmon. */
    TONDUJO,
    /** Nenio funkciis — la UI montru erarmesaĝon. */
    NE_POVIS,
}

/**
 * Kunhavigas tekston: unue per la sistemo mem (sur Android aperas la share-menuo
 * kun [titolo] kaj [teksto]); se tio ne eblas, la teksto kune kun la titolo
 * kopiiĝas en la tondujo (vidu [kunhavigaKorpo]).
 */
suspend fun kunhaviguTekston(titolo: String, teksto: String): KunhavigRezulto {
    if (kunhaviguPerSistemo(titolo, teksto)) return KunhavigRezulto.SISTEMO
    return if (kopiuTekston(kunhavigaKorpo(titolo, teksto))) KunhavigRezulto.TONDUJO else KunhavigRezulto.NE_POVIS
}

// --- Unuigitaj helpiloj (el pluraj ekranoj, 2026-12-30) ---

/** La ID de la elsendo, se [fonto] estas elsendo-fonto (nek rekta kanalo). */
fun elsendoIdDeFonto(fonto: Sonfonto?): String? = when (fonto) {
    is Sonfonto.ElsendoFonto -> fonto.elsendo.id
    is Sonfonto.LokaElsendo -> fonto.elsendo.id
    else -> null
}

/** (ludas, paŭzita) — ĉu [elsendoId] estas la nune ludata/paŭzita elsendo en la ludilo. */
fun ludStato(ludanto: LudantoInformo, elsendoId: String): Pair<Boolean, Boolean> {
    val samas = elsendoIdDeFonto(ludanto.nunaFonto) == elsendoId
    return (samas && ludanto.stato is LudantoStato.Ludas) to (samas && ludanto.stato is LudantoStato.Haltita)
}

/** Formatas daŭron el milisekundoj: `h:mm:ss`, sub unu horo `m:ss`. */
fun formatuDaŭron(ms: Long): String {
    val sekundoj = ms / 1000
    val hor = sekundoj / 3600
    val min = (sekundoj % 3600) / 60
    val sek = sekundoj % 60
    return if (hor > 0) {
        "$hor:${min.toString().padStart(2, '0')}:${sek.toString().padStart(2, '0')}"
    } else {
        "$min:${sek.toString().padStart(2, '0')}"
    }
}

/**
 * La navigada yorkesto ĉirkaŭ ĉefekrano — la titolo kaj la hamburgero restas
 * videblaj, ĉar la yorkesto kaj la ombreco vivas SUB la supra breto.
 */
@Composable
fun ĈefEkranoKunTirkesto(
    turkestStato: DrawerState,
    turkestEnhavo: @Composable () -> Unit,
    padding: PaddingValues,
    content: @Composable () -> Unit,
) {
    ModalNavigationDrawer(
        drawerState = turkestStato,
        drawerContent = { turkestEnhavo() },
        modifier = Modifier.padding(padding),
    ) {
        content()
    }
}

@Composable
fun SekcioTitolo(titolo: String, onClick: (() -> Unit)? = null) {
    if (onClick == null) {
        Text(
            text = titolo,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp)
        )
        return
    }
    Row(
        modifier = Modifier
            .clickable {
                logi("Klako", "sekcio-titolo \"$titolo\"")
                onClick()
            }
            .padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = titolo,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
