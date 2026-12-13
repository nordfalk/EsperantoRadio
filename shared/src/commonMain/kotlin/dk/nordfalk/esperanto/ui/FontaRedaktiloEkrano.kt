package dk.nordfalk.esperanto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dk.nordfalk.esperanto.AppStato
import dk.nordfalk.esperanto.data.parser.RssParsilo
import dk.nordfalk.esperanto.data.repository.nesentemaUrlIdentigilo
import dk.nordfalk.esperanto.data.repository.novaPropraSlugEvanteKolizion
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.domain.repository.ProprajFontojDeponejo
import dk.nordfalk.esperanto.logd
import dk.nordfalk.esperanto.logi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Redaktilo de PROPRA RSS-fonto de la uzanto.
 *
 * Flue: la uzanto enigas la RSS-adreson, premas „Elŝuti kaj antaŭrigardi“ — la
 * fluo estas elŝutita kaj analizata ([RssParsilo.analizuFluon]), kaj la kampoj
 * (nomo, priskribo, emblemo, retejo, retpoŝto) estas PLENIGitaj per proponoj el
 * la fluo mem. Poste ĉio estas redaktebla; „Konservi“ konservas la fonton en la
 * [ProprajFontojDeponejo] (kaj tiel ĝi aperas kiel normala kanalo en la apo).
 *
 * Kun [komencaFonto] != null temas pri REDAKTO de ekzistanta propra fonto
 * (malfermita per la redakto-butono sur la kanala ekrano): la kampoj estas
 * antaŭplenigitaj kaj la slug NE ŝanĝiĝas (la elsendo-ID-oj kaj kaŝoj restas
 * stabilaj); krome aperas la butono „Forigi fonton“.
 *
 * @param elŝutuFluon elŝutas la RSS-fluon por la antaŭrigardo; null = la butono
 *   estas malaktivigita (ekz. sen reto-kliento). En produktado: `kreuFluanElŝutilon(httpKliento)`.
 * @param onKonservita vokata post sukcesa konservo (la navigado decidas la vokanto:
 *   nova fonto → malfermi la kanalon, redakto → reen)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FontaRedaktiloEkrano(
    /** null = nova fonto; alie la redaktata propra kanalo. */
    komencaFonto: Kanalo? = null,
    proprajFontojDeponejo: ProprajFontojDeponejo,
    parsilo: RssParsilo = RssParsilo(),
    elŝutuFluon: (suspend (url: String) -> String)? = null,
    onKonservita: (Kanalo) -> Unit = {},
    onReen: () -> Unit = {},
    onForigita: () -> Unit = onReen,
) {
    val estasNova = komencaFonto == null
    val ŝlosilo = komencaFonto?.slug

    var url by remember(ŝlosilo) { mutableStateOf(komencaFonto?.podkastaRssUrl ?: "") }
    var nomo by remember(ŝlosilo) { mutableStateOf(komencaFonto?.nomo ?: "") }
    var priskribo by remember(ŝlosilo) { mutableStateOf(komencaFonto?.priskribo ?: "") }
    var emblemo by remember(ŝlosilo) { mutableStateOf(komencaFonto?.emblemoUrl ?: "") }
    var retejo by remember(ŝlosilo) { mutableStateOf(komencaFonto?.retejoUrl ?: "") }
    var retpoŝto by remember(ŝlosilo) { mutableStateOf(komencaFonto?.retpoŝto ?: "") }
    var rektaFluo by remember(ŝlosilo) { mutableStateOf(komencaFonto?.rektaElsendaSonoUrl ?: "") }
    var ŝargas by remember(ŝlosilo) { mutableStateOf(false) }
    var eraro by remember(ŝlosilo) { mutableStateOf<String?>(null) }
    var info by remember(ŝlosilo) { mutableStateOf<String?>(null) }
    var forigiDialogon by remember(ŝlosilo) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val urlValida = parsilo.saniguRetUrlon(url.trim()) != null
    val povasKonservi = nomo.isNotBlank() && urlValida && !ŝargas

    fun elŝutuKajPlenigu() {
        val u = url.trim()
        val elŝutilo = elŝutuFluon
        if (elŝutilo == null) {
            eraro = "Elŝuto ne eblas sur ĉi tiu platformo."
            return
        }
        if (parsilo.saniguRetUrlon(u) == null) {
            eraro = "La adreso devas komenciĝi per http:// aŭ https://"
            return
        }
        scope.launch {
            ŝargas = true
            eraro = null
            info = null
            try {
                val teksto = elŝutilo(u)
                val analizo = parsilo.analizuFluon(teksto, u)
                // Plenigu la kampojn per la proponoj el la fluo — poste redakteblaj
                nomo = analizo.titolo ?: nomo
                priskribo = analizo.priskribo ?: ""
                emblemo = analizo.emblemoUrl ?: ""
                retejo = analizo.retejoUrl ?: ""
                retpoŝto = analizo.retpoŝto ?: ""
                val n = analizo.elsendoj.size
                val lasta = analizo.lastaElsendo
                info = if (n == 0) {
                    "Neniu ludebla elsendo trovita en la fluo — kontrolu la adreson."
                } else {
                    "Trovitaj $n elsendoj" + (lasta?.let { " — la lasta: «${it.titolo}» (${it.dato})" } ?: "")
                }
                // Protokolu nur la nesenteman identigilon (gastiganton) — la plena
                // URL povas enhavi sekretojn en vojo/demandoparametroj (PR #239)
                logi("FontaRedaktilo", "Antaŭrigardo de ${nesentemaUrlIdentigilo(u)}: titolo=${analizo.titolo}, $n elsendoj")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Throwable: la retumila Ktor-motoro (Js) ĵetas kotlin.Error("Fail to fetch") ĉe CORS/reteraroj.
                // Atendata fiasko (reto/CORS/404) — logd kun stacktrace, LOKE nur: la escepto-mesaĝo
                // de Ktor povas enhavi la plenan URL-on, do ĝi ne aperu en Sentry (PR #239)
                eraro = "Ne povis elŝuti aŭ analizi la fluon: ${e.message ?: e::class.simpleName}"
                // logd (loke, kun staktraco en la mesaĝo): la escepto-mesaĝo de Ktor
                // povas enhavi la plenan URL-on, do ĝi ne aperu en Sentry (PR #239)
                logd("FontaRedaktilo", "Antaŭrigardo de $u fiaskis: ${e::class.simpleName}\n${e.stackTraceToString()}")
            } finally {
                ŝargas = false
            }
        }
    }

    fun konservu() {
        val u = url.trim()
        if (nomo.isBlank() || parsilo.saniguRetUrlon(u) == null) {
            eraro = "Plenigu nomon kaj validan RSS-adreson (http://… aŭ https://…)"
            return
        }
        scope.launch {
            // Nova fonto: se alia propra fonto jam havas tiun RSS-URL-on, reuzu ĝian
            // slug (redakto anstataŭ duoblaĵo); alie nova stabila slug el la URL —
            // evitante kolizion kun okupitaj slug-oj (haketaĵ-kolizio aŭ fonto,
            // kies URL-on oni ĵus redaktis al alia adreso) per sufikso (PR #239)
            val ekzistantaj = proprajFontojDeponejo.observiProprajnFontojn().value
            val slug = komencaFonto?.slug
                ?: ekzistantaj.firstOrNull { it.podkastaRssUrl?.trim() == u }?.slug
                ?: novaPropraSlugEvanteKolizion(u, ekzistantaj.map { it.slug }.toSet())
            val kanalo = Kanalo(
                slug = slug,
                nomo = nomo.trim(),
                priskribo = priskribo.trim().ifEmpty { null },
                emblemoUrl = emblemo.trim().ifEmpty { null },
                podkastaRssUrl = u,
                rektaElsendaSonoUrl = rektaFluo.trim().ifEmpty { null },
                retejoUrl = retejo.trim().ifEmpty { null },
                retpoŝto = retpoŝto.trim().ifEmpty { null },
                estasPropra = true,
            )
            proprajFontojDeponejo.konservuFonton(kanalo)
            // Se la RSS-adreso ŝanĝiĝis (redakto), forigu la kaŝojn kaj la
            // ViewModel-on — ili estas ŝlositaj nur laŭ slug, do aliokaze la
            // sekva malfermo plu ŝargus de la MALNOVA adreso (PR #239)
            if (komencaFonto == null || komencaFonto.podkastaRssUrl?.trim() != u) {
                AppStato.kanaloViewModelj.remove(kanalo.slug)
                AppStato.elsendoDeponejo?.foriguKaŝonDeKanalo(kanalo.slug)
            }
            logi("FontaRedaktilo", "Konservis propran fonton: ${kanalo.slug} „${kanalo.nomo}“ (${nesentemaUrlIdentigilo(u)})")
            onKonservita(kanalo)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (estasNova) "Nova RSS-fonto" else "Redakti fonton") },
                navigationIcon = {
                    IconButton(onClick = { logi("Klako", "reen (FontaRedaktilo)"); onReen() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Reen")
                    }
                },
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (estasNova) {
                    "Algluu la RSS-adreson de via podkasto. La apo elŝutas la fluon kaj " +
                        "proponas nomon, priskribon, emblemon kaj aliajn datumojn — poste vi povas ĉion redakti."
                } else {
                    "Redaktu la datumojn de via propra fonto. La identigilo (slug) ne ŝanĝiĝas."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = url,
                onValueChange = { url = it; eraro = null },
                label = { Text("RSS-adreso (URL)") },
                singleLine = true,
                enabled = !ŝargas,
                modifier = Modifier.fillMaxWidth().testTag("fontoUrl"),
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { logi("Klako", "elŝuti kaj antaŭrigardi: ${nesentemaUrlIdentigilo(url)}"); elŝutuKajPlenigu() },
                    enabled = urlValida && !ŝargas && elŝutuFluon != null,
                ) { Text("Elŝuti kaj antaŭrigardi") }
                if (ŝargas) CircularProgressIndicator(modifier = Modifier.size(24.dp))
            }

            info?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium) }
            eraro?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }

            OutlinedTextField(
                value = nomo,
                onValueChange = { nomo = it; eraro = null },
                label = { Text("Nomo") },
                singleLine = true,
                enabled = !ŝargas,
                modifier = Modifier.fillMaxWidth().testTag("fontoNomo"),
            )
            OutlinedTextField(
                value = priskribo,
                onValueChange = { priskribo = it },
                label = { Text("Priskribo (nedeviga)") },
                minLines = 2,
                maxLines = 4,
                enabled = !ŝargas,
                modifier = Modifier.fillMaxWidth().testTag("fontoPriskribo"),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = emblemo,
                    onValueChange = { emblemo = it },
                    label = { Text("Emblemo-URL (nedeviga)") },
                    singleLine = true,
                    enabled = !ŝargas,
                    modifier = Modifier.weight(1f).testTag("fontoEmblemo"),
                )
                if (emblemo.isNotBlank()) {
                    AsyncImage(
                        model = emblemo.trim(),
                        contentDescription = "Antaŭrigardo de la emblemo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),
                    )
                }
            }
            OutlinedTextField(
                value = retejo,
                onValueChange = { retejo = it },
                label = { Text("Retejo (nedeviga)") },
                singleLine = true,
                enabled = !ŝargas,
                modifier = Modifier.fillMaxWidth().testTag("fontoRetejo"),
            )
            OutlinedTextField(
                value = retpoŝto,
                onValueChange = { retpoŝto = it },
                label = { Text("Retpoŝto (nedeviga)") },
                singleLine = true,
                enabled = !ŝargas,
                modifier = Modifier.fillMaxWidth().testTag("fontoRetpoŝto"),
            )
            OutlinedTextField(
                value = rektaFluo,
                onValueChange = { rektaFluo = it },
                label = { Text("Rekta elsenda fluo (nedeviga)") },
                singleLine = true,
                enabled = !ŝargas,
                modifier = Modifier.fillMaxWidth().testTag("fontoRektaFluo"),
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(
                    onClick = { logi("Klako", "konservi propran fonton: ${nomo.trim()}"); konservu() },
                    enabled = povasKonservi,
                    modifier = Modifier.weight(1f),
                ) { Text("Konservi") }
                OutlinedButton(onClick = { logi("Klako", "nuligi (FontaRedaktilo)"); onReen() }) { Text("Nuligi") }
                if (!estasNova) {
                    OutlinedButton(
                        onClick = { logi("Klako", "forigi fonton: ${komencaFonto?.slug}"); forigiDialogon = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Forigi fonton") }
                }
            }
        }
    }

    if (forigiDialogon && komencaFonto != null) {
        AlertDialog(
            onDismissRequest = { forigiDialogon = false },
            title = { Text("Forigi fonton?") },
            text = {
                Text(
                    "Ĉu vere forigi „${komencaFonto.nomo}“ (${komencaFonto.slug})? " +
                        "La kanalo malaperas el la apo; elŝutitaj dosieroj restas sur la aparato."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    forigiDialogon = false
                    scope.launch {
                        proprajFontojDeponejo.forigiFonton(komencaFonto.slug)
                        // Forigu ankaŭ la kaŝojn/ViewModel de la forigita fonto
                        AppStato.kanaloViewModelj.remove(komencaFonto.slug)
                        AppStato.elsendoDeponejo?.foriguKaŝonDeKanalo(komencaFonto.slug)
                        logi("FontaRedaktilo", "Forigis propran fonton: ${komencaFonto.slug}")
                        onForigita()
                    }
                }) { Text("Forigi") }
            },
            dismissButton = {
                TextButton(onClick = { forigiDialogon = false }) { Text("Nuligi") }
            },
        )
    }
}

@Preview(name = "FontaRedaktilo (nova)", showBackground = true, heightDp = 700)
@Composable
fun FontaRedaktiloEkranoPreview() {
    val fake = object : ProprajFontojDeponejo {
        private val f = MutableStateFlow(emptyList<Kanalo>())
        override fun observiProprajnFontojn(): StateFlow<List<Kanalo>> = f.asStateFlow()
        override suspend fun getFonto(slug: String) = null
        override suspend fun konservuFonton(kanalo: Kanalo) {}
        override suspend fun forigiFonton(slug: String) {}
    }
    pTemo {
        FontaRedaktiloEkrano(
            proprajFontojDeponejo = fake,
            elŝutuFluon = null,
        )
    }
}
