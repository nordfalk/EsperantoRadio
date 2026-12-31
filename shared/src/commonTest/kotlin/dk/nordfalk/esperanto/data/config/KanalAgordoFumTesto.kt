package dk.nordfalk.esperanto.data.config

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fum-testo de la VERA kanalkonfiguro (PR #89).
 *
 * `KanalAgordoLegantoTest` testas nur sintezitan JSONC. Sed la vera
 * `esperantoradio_konfiguro.json` estas la kerno de la apo (AGENTS.md regulo A5):
 * se iu enmetas eraron en ĝin (ekz. `/* */`-blokkomenton, kiun la striptigilo ne
 * subtenas, aŭ forgesitan komon), la apo kraŝus ĉe ekfunkciigo — kaj neniu alia
 * testo kaptus tion.
 */
class KanalAgordoFumTesto {

    @Test
    fun veraKanalkonfiguroParsiĝasKajEstasSana() {
        val teksto = leguPakititanKanalkonfiguron()
        assertTrue(teksto.isNotBlank(), "La pakita konfiguro ne estu malplena")

        val agordo = KanalAgordoLeganto().legu(teksto)

        // Ne hardkodu la ekzaktan nombron (ĝi kreskas kun ĉiu nova kanalo) —
        // sufiĉa sano-kontrolo: multaj kanaloj, ĉiuj kun kodo kaj nomo
        assertTrue(agordo.kanaloj.size >= 20, "Atendis almenaŭ 20 kanalojn, havas ${agordo.kanaloj.size}")
        assertTrue(agordo.kanaloj.isNotEmpty())

        for (kanalo in agordo.kanaloj) {
            assertTrue(kanalo.kodo.isNotBlank(), "Kanalo sen kodo: $kanalo")
            assertTrue(kanalo.nomo.isNotBlank(), "Kanalo ${kanalo.kodo} sen nomo")
        }

        // Kodoj devas esti unikaj (ili estas ŝlosiloj: slug-identigiloj)
        val kodoj = agordo.kanaloj.map { it.kodo }
        assertEquals(kodoj.size, kodoj.distinct().size, "Kanalo-kodoj devas esti unikaj: ${kodoj}")

        // ID-oj de la alarm-sugestoj devas esti unikaj — duplicito (2026-12-26:
        // radiovatikana havis la saman id=10003 kiel polaretradio) kaŭzis
        // ĉiustartajn «ID-kolizio»-protokolojn ĉar sugestoj ne persistiĝas
        val sugestIdj = agordo.sugestoj_por_alarmoj.orEmpty().map { it.id }
        assertEquals(
            sugestIdj.size, sugestIdj.distinct().size,
            "Alarm-sugest-ID-oj devas esti unikaj: $sugestIdj",
        )

        // La servil-flankaj paĝig-agordoj staras en la nestita objekto „arkivo“
        // (2026-12-26) — kontrolu, ke la veraj kanaloj portas ilin ĝuste
        val arkivaj = agordo.kanaloj.filter { it.arkivo != null }.associate { it.kodo to it.arkivo!! }
        val atendatajArkivaj = setOf("varsoviavento", "3zzzenesperanto", "polaretradio", "kernpunkto", "peranto", "tuluzo")
        assertTrue(
            atendatajArkivaj.all { it in arkivaj.keys },
            "Atendis arkiv-objektojn almenaŭ ĉe $atendatajArkivaj; trovis: ${arkivaj.keys}",
        )
        assertEquals(200, arkivaj["polaretradio"]!!.maksPaĝoj)
        assertEquals("https://pola-retradio.org/category/elsendoj/feed/?paged=%d", arkivaj["polaretradio"]!!.paginacio)
        assertEquals(250, arkivaj["peranto"]!!.maksPaĝoj)
        assertNull(arkivaj["peranto"]!!.paginacio, "peranto uzas rel=next, ne paginacio-ŝablonon")
        assertEquals(30, arkivaj["kernpunkto"]!!.maksPaĝoj)
        assertEquals(50, arkivaj["tuluzo"]!!.maksPaĝoj)
        // …kaj ke ili efektive trafas la domajnan modelon (tiin uzas la konstruilo)
        val polaretradio = agordo.kanaloj.first { it.kodo == "polaretradio" }.alKanalo()
        assertEquals(200, polaretradio.maksPaĝoj)
        assertEquals("https://pola-retradio.org/category/elsendoj/feed/?paged=%d", polaretradio.paginacio)

        // Almenaŭ kelkaj kanaloj havas RSS-fluon — alie la apo estas senenhava
        val kunRss = agordo.kanaloj.count { !it.elsendojRssUrl.isNullOrBlank() }
        assertTrue(kunRss >= 15, "Atendis almenaŭ 15 kanalojn kun RSS-fluo, havas $kunRss")

        // La ŝlosilo de apaj novaĵoj devas ekzisti en la konfiguro
        // (la enhavo povas esti malplena — tiam neniu dialogo montriĝas)
        assertNotNull(agordo.android, "La android-sekcio devas ekzisti en la konfiguro")
        assertNotNull(agordo.android!!.apajNovaĵoj, "apaj_novaĵoj devas ekzisti en la konfiguro")
        // Plurlinia ĉeno (\ + linisalto) estas kunfaldata — fizika linisalto en la
        // valoro signifus, ke la lin-daŭrigo ne funkciis
        assertTrue(
            !agordo.android!!.apajNovaĵoj!!.contains('\n'),
            "apaj_novaĵoj ne devas enhavi fizikan linisalton (lin-daŭrigo \\ ne funkciis?)",
        )

        // aktualaVersio (C61a): devas esti aktuala versio-ĉeno „X.Y.Z“ —
        // ĝi pelas la ĝisdatigo-indikilon de la ĉefekrano
        val aktualaVersio = agordo.android!!.aktualaVersio
        assertNotNull(aktualaVersio, "aktualaVersio devas ekzisti en la konfiguro")
        assertTrue(
            Regex("""\d+\.\d+\.\d+.*""").matches(aktualaVersio),
            "aktualaVersio devas esti versio-ĉeno kiel „3.2.0“, havas „$aktualaVersio“",
        )

        // Regulo P6.6: la kanaloj kun reklamaj priskriboj havas purigajn modelojn (PR #91)
        val varsoviavento = agordo.kanaloj.first { it.kodo == "varsoviavento" }
        assertTrue(varsoviavento.puriguModeloj.isNotEmpty(), "varsoviavento havas puriguModelojn")
        assertTrue(varsoviavento.puriguModeloj.any { it.contains("audio") }, "varsoviavento purigas <audio>-ludilojn")
        val vinilkosmo = agordo.kanaloj.first { it.kodo == "vinilkosmo" }
        assertTrue(vinilkosmo.puriguModeloj.isNotEmpty(), "vinilkosmo havas puriguModelojn")

        val triZzz = agordo.kanaloj.first { it.kodo == "3zzzenesperanto" }.alKanalo()
        assertEquals(27.0f, triZzz.transsaltajSekundojPor("2025-06-02"), "2025 = malnova enkonduko ~27 s")
        assertEquals(0.0f, triZzz.transsaltajSekundojPor("2025-06-09"), "2025-06-09 estas sen enkonduko")
        assertEquals(26.0f, triZzz.transsaltajSekundojPor("2026-03-02"), "ekde 2026-01-05 = nova enkonduko ~26 s")
        assertEquals(62.0f, triZzz.transsaltajSekundojPor("2026-05-11"), "2026-05-04…25 = kvar epizodoj kun egala 62 s-enkonduko")
        assertEquals(26.0f, triZzz.transsaltajSekundojPor("2026-05-03"), "komence de 2026 = nova enkonduko ~26 s")
        assertEquals(21.0f, triZzz.transsaltajSekundojPor("2026-07-20"), "ekde 2026-05-26 = par-minimumo 21 s")
        assertEquals(0.0f, triZzz.transsaltajSekundojPor("2026-10-12"), "2026-10-12 perdis la enkondukon")
        assertEquals(21.0f, triZzz.transsaltajSekundojPor("2026-10-19"), "revenis je 2026-10-19 (21 s)")
        assertEquals(21.0f, triZzz.transsaltajSekundojPor("2030-01-01"), "estontaj elsendoj = la lasta valoro")
    }
}
