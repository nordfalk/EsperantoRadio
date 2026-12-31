package dk.nordfalk.esperanto.data.repository

import com.russhwolf.settings.Settings
import dk.nordfalk.esperanto.domain.model.Kanalo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import dk.nordfalk.esperanto.TestMapSettings

/**
 * Testoj por [PersistaProprajFontojDeponejo] (persisto de la propraj RSS-fontoj
 * kiel JSON en Settings) kaj por [novaPropraSlug].
 */
class ProprajFontojDeponejoTest {

    private fun fonto(slug: String, nomo: String = "Fonto $slug", rss: String = "https://ekzemplo.org/$slug/feed") =
        Kanalo(slug = slug, nomo = nomo, podkastaRssUrl = rss)

    @Test
    fun konservuKajForigu() = runTest {
        val deponejo = PersistaProprajFontojDeponejo(TestMapSettings())
        assertTrue(deponejo.observiProprajnFontojn().value.isEmpty())

        deponejo.konservuFonton(fonto("propra-a", "Minuto"))
        assertEquals(listOf("propra-a"), deponejo.observiProprajnFontojn().value.map { it.slug })
        // estasPropra estas devigata al true eĉ se la vokanto forgesus ĝin
        deponejo.konservuFonton(fonto("propra-b").copy(estasPropra = false))
        assertTrue(deponejo.observiProprajnFontojn().value.all { it.estasPropra })

        // Sama slug → anstataŭigo, ne duoblaĵo
        deponejo.konservuFonton(fonto("propra-a", "Nova nomo"))
        val postAnstataŭigo = deponejo.observiProprajnFontojn().value
        assertEquals(2, postAnstataŭigo.size)
        assertEquals("Nova nomo", postAnstataŭigo.first { it.slug == "propra-a" }.nomo)

        deponejo.forigiFonton("propra-a")
        assertEquals(listOf("propra-b"), deponejo.observiProprajnFontojn().value.map { it.slug })
        // Forigi neekzistantan ne faras nenion kaj ne ĵetas
        deponejo.forigiFonton("propra-ne")
        assertEquals(listOf("propra-b"), deponejo.observiProprajnFontojn().value.map { it.slug })
        assertEquals("propra-b", deponejo.getFonto("propra-b")?.slug)
        assertNull(deponejo.getFonto("propra-a"))
    }

    @Test
    fun persistoTransInstancoj() = runTest {
        val settings = TestMapSettings()
        val unua = PersistaProprajFontojDeponejo(settings)
        unua.konservuFonton(
            Kanalo(
                slug = "propra-x", nomo = "Minuto en Esperanto",
                priskribo = "Aktualaĵoj", emblemoUrl = "https://ekzemplo.org/bildo.jpg",
                podkastaRssUrl = "https://prestocast.com/bonapineo/feed",
                retejoUrl = "https://prestocast.com/bonapineo", retpoŝto = "bonapineo@gmail.com",
                estasPropra = true,
            )
        )
        // Nova instanco el la SAMA Settings (kiel post restartigo de la apo)
        val dua = PersistaProprajFontojDeponejo(settings)
        val ŝargita = dua.observiProprajnFontojn().value
        assertEquals(1, ŝargita.size)
        val k = ŝargita.first()
        assertEquals("propra-x", k.slug)
        assertEquals("Minuto en Esperanto", k.nomo)
        assertEquals("https://prestocast.com/bonapineo/feed", k.podkastaRssUrl)
        assertEquals("https://prestocast.com/bonapineo", k.retejoUrl)
        assertEquals("bonapineo@gmail.com", k.retpoŝto)
        assertTrue(k.estasPropra)
    }

    @Test
    fun rompitaJsonNePaneas() = runTest {
        val settings = TestMapSettings()
        settings.putString(SettingsKeys.PROPRAJ_FONTOJ, "{ tio ne estas json")
        val deponejo = PersistaProprajFontojDeponejo(settings)
        assertTrue(deponejo.observiProprajnFontojn().value.isEmpty())
        // Kaj poste denove funkcias
        deponejo.konservuFonton(fonto("propra-y"))
        assertEquals(listOf("propra-y"), PersistaProprajFontojDeponejo(settings).observiProprajnFontojn().value.map { it.slug })
    }

    @Test
    fun novaPropraSlugEstasStabilaKajUnika() {
        val url = "https://prestocast.com/bonapineo/feed"
        val s1 = novaPropraSlug(url)
        val s2 = novaPropraSlug(url)
        assertEquals(s1, s2, "la slug devas esti stabila por la sama URL")
        assertTrue(s1.startsWith(PROPRA_SLUG_PREFIKSO), "slug: $s1")
        assertFalse(novaPropraSlug(url) == novaPropraSlug("https://alia.org/feed"))
        // Spacetoj ĉirkaŭ la URL ne ŝanĝas la slug-on
        assertEquals(s1, novaPropraSlug("  $url  "))
    }

    @Test
    fun novaPropraSlugEvitasKoliziojn() {
        val url = "https://ekzemplo.org/feed"
        val bazo = novaPropraSlug(url)
        // libera slug → sen ŝanĝo
        assertEquals(bazo, novaPropraSlugEvanteKolizion(url, emptySet()))
        // okupita (haketaĵ-kolizio aŭ fonto kun alia URL sed sama slug) → sufikso
        assertEquals("$bazo-2", novaPropraSlugEvanteKolizion(url, setOf(bazo)))
        assertEquals("$bazo-3", novaPropraSlugEvanteKolizion(url, setOf(bazo, "$bazo-2")))
        // alia URL kun alia bazo ne estas tuŝita
        val alia = novaPropraSlug("https://alia.org/feed")
        assertEquals(alia, novaPropraSlugEvanteKolizion("https://alia.org/feed", setOf(bazo)))
    }

    @Test
    fun nesentemaUrlIdentigiloNeMontrasSekretojn() {
        // Nur skemo+gastiganto — vojo kaj demandoparametroj (eble kun token) mankas
        assertEquals(
            "https://prestocast.com",
            nesentemaUrlIdentigilo("https://prestocast.com/bonapineo/feed?token=sekreto123")
        )
        assertEquals("http://ekzemplo.org", nesentemaUrlIdentigilo("http://ekzemplo.org/feed/rss.xml"))
        assertEquals("", nesentemaUrlIdentigilo(null))
        assertEquals("", nesentemaUrlIdentigilo("  "))
        // sen skemo: neniam la parto post '?' (eble kun token) aperu
        assertEquals("ekzemplo.org/feed", nesentemaUrlIdentigilo("ekzemplo.org/feed?token=sekreto123"))
        // nek akreditaĵoj (uzanto:pasvorto@) aperu (CWE-532)
        assertEquals("https://ekzemplo.org", nesentemaUrlIdentigilo("https://uzanto:pasvorto@ekzemplo.org/feed?token=sekreto123"))
        // uskleco de la skemo kaj '@' ene de la pasvorto: nenio restu
        assertEquals("HTTPS://ekzemplo.org", nesentemaUrlIdentigilo("HTTPS://uzanto:pasvorto@ekzemplo.org/feed"))
        assertEquals("https://ekzemplo.org", nesentemaUrlIdentigilo("https://u:p@ss@ekzemplo.org/feed"))
        // sen skemo: same forigu akreditaĵojn
        assertEquals("ekzemplo.org/feed", nesentemaUrlIdentigilo("u:p@ekzemplo.org/feed?token=x"))
    }
}
