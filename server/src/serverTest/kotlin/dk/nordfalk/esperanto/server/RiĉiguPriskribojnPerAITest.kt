package dk.nordfalk.esperanto.server

import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.domain.model.Kanalo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Riĉigo de priskriboj per AI-rezumo (ArkivKonstruilo.riĉigu): la sojlo 150 signoj,
 * la konservado de la originala priskribo kaj la averto inter ĝi kaj la rezumo.
 * La rezumo-kaŝo estas provizora dosierujo — neniu dependeco de realaj datumoj.
 */
class RiĉiguPriskribojnPerAITest {

    private val averto = "Jen rezumo farita de la sondosiero per AI. Eraroj povas okazi:"

    private fun provizorujo(rezumo: String?): File {
        val dir = File.createTempFile("ricxigu", "").let { it.delete(); it.mkdir(); it }
        val kanalo = Kanalo(slug = "tests", nomo = "Testo")
        val elsendo = Elsendo(
            id = "tests:abc",
            kanaloSlug = kanalo.slug,
            kanaloNomo = kanalo.nomo,
            titolo = "Elsendo 01.01.2026",
            priskribo = if (rezumo == null) "" else "Komuna priskribo de la elsendo kun sufiĉe da frazoj. Jen la dua frazo. Kaj tria frazo pri la enhavo. Kvara frazo por plenigi la rezumon.",
            dato = "2026-01-01",
            fluo = "https://ekzemplo/a.mp3",
        )
        if (rezumo != null) {
            val nomo = ArkivKonstruilo.transkriptoDosieroNomo(elsendo.id)
            File(dir, "rezumoj/${kanalo.slug}").mkdirs()
            File(dir, "rezumoj/${kanalo.slug}/$nomo.txt").writeText(rezumo)
        }
        return dir
    }

    @Test
    fun mallongaPriskriboRicevasRezumonSubLaOriginalo() {
        val dir = provizorujo("Temo de la elsendo.\n- unua punkto\n- dua punkto")
        try {
            val kanalo = Kanalo(slug = "tests", nomo = "Testo")
            val elsendo = Elsendo(
                id = "tests:abc", kanaloSlug = kanalo.slug, kanaloNomo = kanalo.nomo,
                titolo = "Elsendo 01.01.2026", priskribo = "Mallonga priskribo.", dato = "2026-01-01", fluo = "https://x/a.mp3",
            )
            val (priskriboj, _) = ArkivKonstruilo.riĉigu(kanalo, listOf(elsendo), dir)
            val html = priskriboj[elsendo.id]!!
            assertTrue(html.startsWith("<p>Mallonga priskribo.</p>"), html)
            assertTrue("<p><em>$averto</em></p>" in html, html)
            assertTrue("<li>unua punkto</li>" in html, html)
            // la averto staras INTER la originalo kaj la rezumo
            assertTrue(html.indexOf("Mallonga priskribo") < html.indexOf("<em>$averto"), html)
            assertTrue(html.indexOf("<em>$averto") < html.indexOf("unua punkto"), html)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun malplenaPriskriboRicevasNurAvertonKajRezumon() {
        val dir = provizorujo("Temo de la elsendo.\n- unua punkto")
        try {
            val kanalo = Kanalo(slug = "tests", nomo = "Testo")
            val elsendo = Elsendo(
                id = "tests:abc", kanaloSlug = kanalo.slug, kanaloNomo = kanalo.nomo,
                titolo = "Elsendo 01.01.2026", priskribo = "", dato = "2026-01-01", fluo = "https://x/a.mp3",
            )
            val (priskriboj, _) = ArkivKonstruilo.riĉigu(kanalo, listOf(elsendo), dir)
            val html = priskriboj[elsendo.id]!!
            assertTrue(html.startsWith("<p><em>$averto</em></p>"), html)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun precizoLimoKvindekRicevasRezumo() {
        val dir = provizorujo("Temo.\n- punkto unu")
        try {
            val kanalo = Kanalo(slug = "tests", nomo = "Testo")
            val priskribo = "x".repeat(150)
            val elsendo = Elsendo(
                id = "tests:abc", kanaloSlug = kanalo.slug, kanaloNomo = kanalo.nomo,
                titolo = "Elsendo 01.01.2026", priskribo = priskribo, dato = "2026-01-01", fluo = "https://x/a.mp3",
            )
            val (priskriboj, _) = ArkivKonstruilo.riĉigu(kanalo, listOf(elsendo), dir)
            assertTrue(elsendo.id in priskriboj)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun troLongaPriskriboSenRezumoRestasSenRezumo() {
        val dir = provizorujo(null)
        try {
            val kanalo = Kanalo(slug = "tests", nomo = "Testo")
            val elsendo = Elsendo(
                id = "tests:abc", kanaloSlug = kanalo.slug, kanaloNomo = kanalo.nomo,
                titolo = "Elsendo 01.01.2026", priskribo = "x".repeat(151), dato = "2026-01-01", fluo = "https://x/a.mp3",
            )
            val (priskriboj, _) = ArkivKonstruilo.riĉigu(kanalo, listOf(elsendo), dir)
            assertEquals(emptyMap(), priskriboj)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun malplenaRezumoDosieroNeBlokasLaTransskripton() {
        // 2026-12-14: 0-bajta rezumo-dosiero ne estas "preta" — oni uzu la transskripton
        val dir = provizorujo("")
        try {
            val kanalo = Kanalo(slug = "tests", nomo = "Testo")
            val nomo = ArkivKonstruilo.transkriptoDosieroNomo("tests:abc")
            File(dir, "transkriptoj/${kanalo.slug}").mkdirs()
            File(dir, "transkriptoj/${kanalo.slug}/$nomo.txt")
                .writeText("Jen la transskribita teksto de la elsendo kun sufiĉe da vortoj por rezumi ĝin bone.")
            val elsendo = Elsendo(
                id = "tests:abc", kanaloSlug = kanalo.slug, kanaloNomo = kanalo.nomo,
                titolo = "Elsendo 01.01.2026", priskribo = "Mallonga priskribo.", dato = "2026-01-01", fluo = "https://x/a.mp3",
            )
            val (priskriboj, _) = ArkivKonstruilo.riĉigu(kanalo, listOf(elsendo), dir)
            assertTrue(elsendo.id in priskriboj, "malplena rezumo-dosiero ne rajtas bloki la ekstrakton el transskribo")
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun troLongaPriskriboKunRezumoKaŝoJaRicevasRezumon() {
        // 2026-12-14: preta rezumo el rezumoj/ ĉiam venkas, eĉ super longa originala priskribo
        val dir = provizorujo("Temo.\n- punkto unu")
        try {
            val kanalo = Kanalo(slug = "tests", nomo = "Testo")
            val elsendo = Elsendo(
                id = "tests:abc", kanaloSlug = kanalo.slug, kanaloNomo = kanalo.nomo,
                titolo = "Elsendo 01.01.2026", priskribo = "x".repeat(151), dato = "2026-01-01", fluo = "https://x/a.mp3",
            )
            val (priskriboj, _) = ArkivKonstruilo.riĉigu(kanalo, listOf(elsendo), dir)
            assertTrue(elsendo.id in priskriboj)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun senRezumoKajSenTransskriboNenioGeneratas() {
        val dir = provizorujo(null)
        try {
            val kanalo = Kanalo(slug = "tests", nomo = "Testo")
            val elsendo = Elsendo(
                id = "tests:abc", kanaloSlug = kanalo.slug, kanaloNomo = kanalo.nomo,
                titolo = "Elsendo 01.01.2026", priskribo = "", dato = "2026-01-01", fluo = "https://x/a.mp3",
            )
            val (priskriboj, _) = ArkivKonstruilo.riĉigu(kanalo, listOf(elsendo), dir)
            assertEquals(emptyMap(), priskriboj)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun jamRicigitaPriskriboNeRicigigasDuanFojon() {
        // priskribo re-legita el la arkivo jam portas la averton — sen nova preta rezumo
        // ĝi restas netuŝita (protekto kontraŭ duobla riĉigo)
        val dir = provizorujo(null)
        try {
            val kanalo = Kanalo(slug = "tests", nomo = "Testo")
            val elsendo = Elsendo(
                id = "tests:abc", kanaloSlug = kanalo.slug, kanaloNomo = kanalo.nomo,
                titolo = "Elsendo 01.01.2026",
                priskribo = "Io pri la elsendo. $averto Jen la rezumo de tiu ĉi elsendo, jam en la arkivo.",
                dato = "2026-01-01", fluo = "https://x/a.mp3",
            )
            val (priskriboj, _) = ArkivKonstruilo.riĉigu(kanalo, listOf(elsendo), dir)
            assertEquals(emptyMap(), priskriboj)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun korektitaRezumoAnstataŭasArkivitanAiSekcion() {
        // 2026-12-15: se nova/redaktita rezumo pretas en rezumoj/, ĝi anstataŭas la jam
        // arkivitan AI-sekcion — sen duobligi la originalan priskribon nek la averton
        val dir = provizorujo("Nova titolo-temo.\n- nova punkto")
        try {
            val kanalo = Kanalo(slug = "tests", nomo = "Testo")
            val elsendo = Elsendo(
                id = "tests:abc", kanaloSlug = kanalo.slug, kanaloNomo = kanalo.nomo,
                titolo = "Elsendo 01.01.2026",
                priskribo = "Io pri la elsendo. $averto Malnova rezumo jam en la arkivo.",
                priskriboHtml = "<p>Io pri la elsendo.</p>\n<p><em>$averto</em></p>\n<p>Malnova rezumo jam en la arkivo.</p>",
                dato = "2026-01-01", fluo = "https://x/a.mp3",
            )
            val (priskriboj, titoloj) = ArkivKonstruilo.riĉigu(kanalo, listOf(elsendo), dir)
            val html = priskriboj[elsendo.id]!!
            assertTrue(html.startsWith("<p>Io pri la elsendo.</p>"), html)
            assertEquals(1, html.split(averto).size - 1, "la averto aperu ekzakte unu fojon: $html")
            assertEquals(1, html.split("Io pri la elsendo.").size - 1, "la originala priskribo aperu ekzakte unu fojon: $html")
            assertTrue("nova punkto" in html, html)
            assertTrue("Malnova rezumo" !in html, html)
            assertTrue(titoloj[elsendo.id]?.contains("Nova titolo-temo") == true, "titolo: ${titoloj[elsendo.id]}")
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun priskriboHtmlKunNekonatajEtikedojRestasNeŝanĝita() {
        // 2026-12-15: priskriboHtml estas vera HTML — etikedoj ekster la blanklisto
        // (ekz. <figure>, <figcaption>) ne estu eskapataj dum la kunigo kun rezumo
        val dir = provizorujo("Temo.\n- punkto unu")
        try {
            val kanalo = Kanalo(slug = "tests", nomo = "Testo")
            val htmlOriginala = "<figure><figcaption>Bildeto pri la temo</figcaption></figure>"
            val elsendo = Elsendo(
                id = "tests:abc", kanaloSlug = kanalo.slug, kanaloNomo = kanalo.nomo,
                titolo = "Elsendo 01.01.2026",
                priskribo = "Bildeto pri la temo",
                priskriboHtml = htmlOriginala,
                dato = "2026-01-01", fluo = "https://x/a.mp3",
            )
            val (priskriboj, _) = ArkivKonstruilo.riĉigu(kanalo, listOf(elsendo), dir)
            val html = priskriboj[elsendo.id]!!
            assertTrue(html.startsWith(htmlOriginala), html)
            assertTrue("&lt;figure&gt;" !in html, html)
        } finally {
            dir.deleteRecursively()
        }
    }
}
