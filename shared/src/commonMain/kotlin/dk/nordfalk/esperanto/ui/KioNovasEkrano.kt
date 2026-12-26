package dk.nordfalk.esperanto.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.logi
import kotlinx.coroutines.flow.StateFlow

/**
 * La plena "Kio novas"-paĝo: ĈIUJ elsendoj de ĉiuj kanaloj, ordigite laŭ dato
 * (plej nova unue) — sen la limoj de la hejma sekcio (per-kanala take(4),
 * 6-monata aĝo-limo, ludit-filtrilo, suma limo 50).
 *
 * La datumoj venas de [HejmoViewModel], kiu jam ŝargas ĉiujn podkast-kanalojn
 * por la hejmekrano (diska kaŝmemoro + reto, kunfandita arkivo + originalo) —
 * la paĝo do ne kaŭzas propran ret-ŝargon; [HejmoViewModel.ŝargi] estas
 * TTL-dedupliga per [ŜargaKontrolilo]. Atingeblas per la ligilo "Kio novas ›"
 * ĉe la hejma sekcio-titolo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KioNovasEkrano(
    viewModel: HejmoViewModel,
    onReen: () -> Unit,
    onElsendo: (Elsendo) -> Unit = {},
    /** La ludvico — por la ludvico-butono en la supra breto (montriĝas nur se ne malplena). */
    ludvicoVico: StateFlow<List<Elsendo>>? = null,
    onLudvico: () -> Unit = {},
) {
    val elsendoj by viewModel.ĉiujElsendoj.collectAsState()
    val kanaloj by viewModel.kanaloj.collectAsState()
    val ŝargas by viewModel.ŝargas.collectAsState()
    // La lista kolumno (C56-beta): musa radeto/treno sur la retversio kaj Desktop
    val kolumnStato = rememberLazyListState()

    LaunchedEffect(Unit) {
        viewModel.ŝargi()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { logi("Klako", "reen (KioNovasEkrano)"); onReen() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Reen")
                    }
                },
                title = { Text("Kio novas") },
                actions = {
                    ludvicoVico?.let { LudvicoButono(vico = it, onLudvico = onLudvico) }
                }
            )
        }
    ) { padding ->
        if (ŝargas && elsendoj.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else PullToRefreshBox(
            isRefreshing = ŝargas,
            onRefresh = { logi("Klako", "malsupren-tiro (Kio novas)"); viewModel.ŝargi(fortoRefresigi = true) },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            // LazyColumn ĈIAM — ankaŭ en la malplena stato (la mesaĝo estas item):
            // nur rulumebla infano liveras la rulumajn eventojn, per kiuj
            // PullToRefreshBox ekigas malsupren-tiron (CodeRabbit, PR #265).
            LazyColumn(
                modifier = Modifier.fillMaxSize().rulumuKolumnonPerMuso(kolumnStato),
                state = kolumnStato,
                contentPadding = PaddingValues(8.dp)
            ) {
                if (elsendoj.isEmpty()) {
                    item {
                        Box(
                            Modifier.fillMaxWidth().padding(top = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Neniu elsendo trovita")
                        }
                    }
                } else {
                    items(elsendoj, key = { it.id }) { elsendo ->
                        // Kanala nomo: unue el la elsendo mem (la parsilo plenigas ĝin),
                        // poste el la kanalkonfiguro, fine la slug
                        val kanaloNomo = elsendo.kanaloNomo
                            ?: kanaloj.firstOrNull { it.slug == elsendo.kanaloSlug }?.nomo
                            ?: elsendo.kanaloSlug
                        ElsendoEro(
                            elsendo = elsendo,
                            kanaloNomo = kanaloNomo,
                            onClick = { logi("Klako", "elsendo ${elsendo.id} (Kio novas)"); onElsendo(elsendo) },
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "KioNovasEkrano", showBackground = true, heightDp = 400)
@Composable
fun KioNovasEkranoPreview() {
    val vm = HejmoViewModel(pKanaloDeponejo(), pElsendoDeponejo()).also {
        it.plenigu(pKanaloj, listOf(pElsendo))
    }
    pTemo {
        KioNovasEkrano(viewModel = vm, onReen = {})
    }
}
