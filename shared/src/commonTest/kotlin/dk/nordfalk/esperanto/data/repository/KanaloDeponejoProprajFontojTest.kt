package dk.nordfalk.esperanto.data.repository

import dk.nordfalk.esperanto.data.config.KanalAgordoLeganto
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.domain.repository.ProprajFontojDeponejo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

/**
 * Testoj por la kunfandado de la propraj (uzant-aldonitaj) RSS-fontoj kun la
 * konfiguroj kanaloj en [KanaloDeponejoImpl]: la propraj fontoj aperas en la
 * komuna listo kaj PLUVIVAS la deforan refreŝigon de la kanalkonfiguro.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class KanaloDeponejoProprajFontojTest {

    private val leganto = KanalAgordoLeganto()

    /**
     * Skopo por la kombina kolekto de KanaloDeponejoImpl: NE la TestScope mem
     * (la collect neniam finiĝas — runTest ĵetus UncompletedCoroutinesError),
     * sed aparta skopo sur UnconfinedTestDispatcher: la kolekto rulas tuj kaj
     * StateFlow-ŝanĝoj disvastiĝas sinkrone.
     */
    private fun fontoSkopo(testScheduler: kotlinx.coroutines.test.TestCoroutineScheduler) =
        CoroutineScope(UnconfinedTestDispatcher(testScheduler))

    /** Memora ProprajFontojDeponejo por la testoj. */
    private class MemoraProprajFontojDeponejo(initial: List<Kanalo> = emptyList()) : ProprajFontojDeponejo {
        private val _f = MutableStateFlow(initial)
        override fun observiProprajnFontojn(): StateFlow<List<Kanalo>> = _f.asStateFlow()
        override suspend fun getFonto(slug: String) = _f.value.find { it.slug == slug }
        override suspend fun konservuFonton(kanalo: Kanalo) {
            _f.value = _f.value.filter { it.slug != kanalo.slug } + kanalo.copy(estasPropra = true)
        }
        override suspend fun forigiFonton(slug: String) {
            _f.value = _f.value.filter { it.slug != slug }
        }
    }

    private fun agordoTeksto(vararg kodoj: String) =
        """{"kanaloj":[${kodoj.joinToString(",") { """{"kodo":"$it","nomo":"Nomo $it"}""" }}]}"""

    private fun deponejo(
        proparj: ProprajFontojDeponejo,
        komenca: String = agordoTeksto("muzaiko"),
        elŝutuDefore: (suspend (String) -> String)? = null,
        skopo: CoroutineScope,
    ) = KanaloDeponejoImpl(
        leganto = leganto,
        komencaAgordo = leganto.legu(komenca),
        elŝutuDefore = elŝutuDefore,
        leguKonservitan = { null },
        skribuKonservitan = {},
        proprajFontoj = proparj,
        fontoSkopo = skopo,
    )

    @Test
    fun proparjFontojKunfandiĝasKunKonfigurojKanaloj() = runTest {
        val proparj = MemoraProprajFontojDeponejo()
        val deponejo = deponejo(proparj, skopo = fontoSkopo(testScheduler))
        advanceUntilIdle()
        assertEquals(listOf("muzaiko"), deponejo.observiKanalojn().value.map { it.slug })

        proparj.konservuFonton(Kanalo(slug = "propra-1", nomo = "Minuto", podkastaRssUrl = "https://x/feed", estasPropra = true))
        advanceUntilIdle()
        // Konfiguroj kanaloj unue, propraj poste
        assertEquals(listOf("muzaiko", "propra-1"), deponejo.observiKanalojn().value.map { it.slug })
        assertEquals("Minuto", deponejo.getKanalo("propra-1")?.nomo)
        assertEquals(listOf("muzaiko", "propra-1"), deponejo.getKanalojn().map { it.slug })

        proparj.forigiFonton("propra-1")
        advanceUntilIdle()
        assertEquals(listOf("muzaiko"), deponejo.observiKanalojn().value.map { it.slug })
    }

    @Test
    fun deforaRefreŝigoKonservasProprajnFontojn() = runTest {
        val proparj = MemoraProprajFontojDeponejo()
        val deponejo = deponejo(
            proparj,
            komenca = agordoTeksto("malnova"),
            elŝutuDefore = { agordoTeksto("nova") },
            skopo = fontoSkopo(testScheduler),
        )
        proparj.konservuFonton(Kanalo(slug = "propra-9", nomo = "Propra", podkastaRssUrl = "https://x/f", estasPropra = true))
        advanceUntilIdle()
        assertEquals(listOf("malnova", "propra-9"), deponejo.observiKanalojn().value.map { it.slug })

        deponejo.refreŝiguDefore()
        advanceUntilIdle()
        // La konfiguro anstataŭiĝis, sed la propra fonto restas
        assertEquals(listOf("nova", "propra-9"), deponejo.observiKanalojn().value.map { it.slug })
    }

    @Test
    fun slugKolizioLaKonfiguroVenkas() = runTest {
        val proparj = MemoraProprajFontojDeponejo()
        val deponejo = deponejo(proparj, skopo = fontoSkopo(testScheduler))
        advanceUntilIdle()
        // Propra fonto kun slug de konfiguro kanalo: la konfiguro (kun ĝia nomo) venkas
        proparj.konservuFonton(Kanalo(slug = "muzaiko", nomo = "Falsa Muzaiko", podkastaRssUrl = "https://x/f", estasPropra = true))
        advanceUntilIdle()
        val kanaloj = deponejo.observiKanalojn().value
        assertEquals(1, kanaloj.size)
        assertEquals("Nomo muzaiko", kanaloj.first().nomo)
        assertTrue(!kanaloj.first().estasPropra)
    }
}
