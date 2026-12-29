package dk.nordfalk.esperanto.data.config

import dk.nordfalk.esperanto.domain.model.Alarmo
import dk.nordfalk.esperanto.domain.model.PlenaArkivaAnkro
import dk.nordfalk.esperanto.domain.model.koercita
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KanalAgordoLegantoTest {

    private val leganto = KanalAgordoLeganto()

    @Test
    fun legasKomentojnKajPlurliniajnĈenojn() {
        val jsonc = """
            {
                // Tio estas komento
                "kanaloj": [
                    {
                        "kodo": "muzaiko",
                        "nomo": "Muzaiko",
                        "elsendojRssUrl": "https://ekzemplo.com/feed/",
                        "elsendojRssIgnoruTitolon": true
                    }
                ],
                "sugestoj_por_alarmoj": [
                    { "id": 10000, "horo": 6, "minuto": 45, "ripeto": 31, "kanaloSlug": "muzaiko", "aktiva": false, "etikedo": "Muzaiko matene" },
                    { "id": 10001, "horo": 10, "minuto": 0, "ripeto": 96, "kanaloSlug": "muzaiko", "aktiva": false }
                ]
            }
        """.trimIndent()

        val agordo = leganto.legu(jsonc)

        assertEquals(1, agordo.kanaloj.size)
        assertEquals("muzaiko", agordo.kanaloj[0].kodo)
        assertEquals("Muzaiko", agordo.kanaloj[0].nomo)
        assertEquals("https://ekzemplo.com/feed/", agordo.kanaloj[0].elsendojRssUrl)
        assertTrue(agordo.kanaloj[0].elsendojRssIgnoruTitolon)
        // sugestoj estas nun List<Alarmo> — sama formato kiel la persistitaj alarmoj
        assertEquals(2, agordo.sugestoj_por_alarmoj?.size)
        assertEquals("Muzaiko matene", agordo.sugestoj_por_alarmoj?.get(0)?.etikedo)
        assertEquals(31, agordo.sugestoj_por_alarmoj?.get(0)?.ripeto)
        assertEquals(null, agordo.sugestoj_por_alarmoj?.get(1)?.etikedo)
    }

    @Test // (FAROTA C8) blokkomentoj /* */ estas striptitaj kiel //-komentoj
    fun legasBlokkomentojn() {
        val jsonc = """
            {
                /* plura-linia
                   blokkomento */
                "kanaloj": [
                    {
                        "kodo": "muzaiko", /* komento post kampo */
                        "nomo": "Muzaiko",
                        "elsendojRssUrl": "https://ekzemplo.com/feed/" // lini-komento
                    }
                ] /* alia bloko
                     inter elementoj */
            }
        """.trimIndent()

        val agordo = leganto.legu(jsonc)

        assertEquals(1, agordo.kanaloj.size)
        assertEquals("muzaiko", agordo.kanaloj[0].kodo)
        assertEquals("Muzaiko", agordo.kanaloj[0].nomo)
    }

    @Test // (FAROTA C8) koment-simboloj ENE de teksta ĉeno ne estas striptitaj
    fun komentSimbolojEnCenoNeEstasStriptitaj() {
        val jsonc = """
            {
                "kanaloj": [
                    {
                        "kodo": "muzaiko",
                        "nomo": "Muzaiko",
                        "elsendojRssUrl": "https://ekzemplo.com/feed/*ne-komento*/",
                        "priskribo": "Vidu // kaj /* kaj \" kaj \\ tie"
                    }
                ]
            }
        """.trimIndent()

        val agordo = leganto.legu(jsonc)

        assertEquals("https://ekzemplo.com/feed/*ne-komento*/", agordo.kanaloj[0].elsendojRssUrl)
        assertEquals("Vidu // kaj /* kaj \" kaj \\ tie", agordo.kanaloj[0].priskribo)
    }

    @Test // (FAROTA C8) nefinita blokkomento estas striptita ĝis la fino (milda)
    fun nefinitaBlokkomentoStrippitasGisFino() {
        val jsonc = """
            {
                "komenca_kanalo": "muzaiko",
                "kanaloj": []
            }
            /* neniam fermita — ĉio de ĉi tie estas komento
        """.trimIndent()

        val agordo = leganto.legu(jsonc)

        assertEquals("muzaiko", agordo.komenca_kanalo)
        assertTrue(agordo.kanaloj.isEmpty())
    }

    @Test
    fun legasPriskribonKajPlueAlKanalo() {
        val jsonc = """
            {
                "kanaloj": [
                    {
                        "kodo": "muzaiko",
                        "nomo": "Muzaiko",
                        "priskribo": "24-hora Esperanto-retradio: muziko kaj parolataj programeroj.",
                        "elsendojRssUrl": "https://ekzemplo.com/feed/"
                    },
                    {
                        "kodo": "senpriskribo",
                        "nomo": "Sen priskribo",
                        "elsendojRssUrl": "https://ekzemplo.com/alia/"
                    }
                ]
            }
        """.trimIndent()

        val agordo = leganto.legu(jsonc)

        assertEquals("24-hora Esperanto-retradio: muziko kaj parolataj programeroj.", agordo.kanaloj[0].priskribo)
        assertEquals("24-hora Esperanto-retradio: muziko kaj parolataj programeroj.", agordo.kanaloj[0].alKanalo().priskribo)
        assertNull(agordo.kanaloj[1].priskribo)
    }

    @Test
    fun legasRektaElsendaSonoUrl() {
        val jsonc = """
            {
                "kanaloj": [
                    {
                        "kodo": "muzaiko",
                        "nomo": "Muzaiko",
                        "rektaElsendaSonoUrl": "https://fluo.muzaiko.info/hls/muzaiko/live.m3u8"
                    }
                ]
            }
        """.trimIndent()

        val agordo = leganto.legu(jsonc)

        assertEquals("https://fluo.muzaiko.info/hls/muzaiko/live.m3u8", agordo.kanaloj[0].rektaElsendaSonoUrl)
    }

    @Test
    fun ignorasNekonatajnKampojn() {
        val jsonc = """
            {
                "android": {
                    "kontakt_url": "https://ekzemplo.com",
                    "neEkzistantaKampo": "ignoru min"
                },
                "kanaloj": [
                    {
                        "kodo": "test",
                        "nomo": "Test",
                        "XXXelsendojRssUrl": "malaktivigita"
                    }
                ]
            }
        """.trimIndent()

        val agordo = leganto.legu(jsonc)

        assertEquals(1, agordo.kanaloj.size)
        assertEquals("test", agordo.kanaloj[0].kodo)
        assertNull(agordo.kanaloj[0].elsendojRssUrl) // XXX-prefikso estas nekonata kampo
        assertNotNull(agordo.android) // kontakt_url estas nekonata kampo kaj estas ignorata
    }

    @Test
    fun legasApajnNovaĵojn() {
        val jsonc = """
            {
                "android": {
                    "apaj_novaĵoj": "Majo 2022: Muzaiko ne plu funkcias"
                },
                "kanaloj": []
            }
        """.trimIndent()

        val agordo = leganto.legu(jsonc)

        assertNotNull(agordo.android)
        assertEquals("Majo 2022: Muzaiko ne plu funkcias", agordo.android!!.apajNovaĵoj)
    }

    @Test // \ + linisalto ene de ĉeno = lin-daŭrigo (forigata) — tiel apaj_novaĵoj estas legebla plurlinie
    fun legasPlurlinianApajnNovaĵojnPerLinidaŭrigo() {
        val jsonc = "{\n" +
            "  \"android\": {\n" +
            "    \"apaj_novaĵoj\": \"Unu<br>\\\n" +
            "      Du<br>\\\n" +
            "      Tri\"\n" +
            "  },\n" +
            "  \"kanaloj\": []\n" +
            "}"

        val agordo = leganto.legu(jsonc)

        // La \ + linisalto kaj la krommarĝeno de la daŭrigaj linioj foriras
        assertEquals("Unu<br>Du<br>Tri", agordo.android!!.apajNovaĵoj)
    }

    @Test
    fun legasAktualanVersion() {
        val jsonc = """
            {
                "android": {
                    "aktualaVersio": "3.2.0"
                },
                "kanaloj": []
            }
        """.trimIndent()

        val agordo = leganto.legu(jsonc)

        assertNotNull(agordo.android)
        assertEquals("3.2.0", agordo.android!!.aktualaVersio)
        // Mankanta ŝlosilo → null (agord-kongrueco de pli malnovaj fluoj)
        assertNull(KanalAgordoLeganto().legu("""{"android":{}, "kanaloj":[]}""").android!!.aktualaVersio)
    }

    @Test
    fun legasKomencaKanalon() {
        val jsonc = """
            {
                "komenca_kanalo": "muzaiko",
                "kanaloj": []
            }
        """.trimIndent()

        val agordo = leganto.legu(jsonc)

        assertEquals("muzaiko", agordo.komenca_kanalo)
    }

    @Test
    fun malplenaJsonRezultigasMalplenanListon() {
        val jsonc = """{}"""

        val agordo = leganto.legu(jsonc)

        assertTrue(agordo.kanaloj.isEmpty())
    }

    // === sugestoj_por_alarmoj: nun List<Alarmo>, sama JSON-formato kiel la persistitaj alarmoj ===

    @Test
    fun sugestojRoundTripKielAlarmoJson() {
        // La sama Json-agordo kiel en PersistaAlarmoDeponejo (defaults ne enkodataj)
        val json = Json { ignoreUnknownKeys = true }
        val originalaj = listOf(
            Alarmo(
                id = 10000, horo = 6, minuto = 45, ripeto = 31,
                kanaloSlug = "muzaiko", aktiva = false, etikedo = "Matena ĥoro de Ŭato"
            ),
            Alarmo(
                id = 10001, horo = 99, minuto = -5, ripeto = 0x123, kanaloSlug = "muzaiko", aktiva = true
            ),
        )
        val kodita = json.encodeToString(ListSerializer(Alarmo.serializer()), originalaj)
        val jsonc = """{ "sugestoj_por_alarmoj": $kodita }"""

        val agordo = leganto.legu(jsonc)

        assertEquals(2, agordo.sugestoj_por_alarmoj?.size)
        assertEquals("Matena ĥoro de Ŭato", agordo.sugestoj_por_alarmoj?.get(0)?.etikedo)
        assertEquals(31, agordo.sugestoj_por_alarmoj?.get(0)?.ripeto)
        // dua ero: ekstervaloraj kampoj (horo=99, minuto=-5) estas konservitaj krude ĉi tie;
        // la koerco okazas en AppStato (PR #95) — kontrolu nur, ke la valoroj parseblas
        assertEquals(99, agordo.sugestoj_por_alarmoj?.get(1)?.horo)
    }

    @Test // (PR #95) ekstervalora horo/minuto/ripeto el la agordo ne rajtas kraŝi la skedadon (regulo A4)
    fun koercasEkstervalorajnSugestojn() {
        // horo=99, minuto=-5, ripeto=0x123 (ekster la 7 tago-bitoj)
        val a = Alarmo(id = 10001, horo = 99, minuto = -5, ripeto = 0x123, kanaloSlug = "muzaiko").koercita()

        assertEquals(23, a.horo)
        assertEquals(0, a.minuto)
        assertEquals(0x23, a.ripeto, "ripeto devas esti maskita al la 7 tago-bitoj (0x123 & 0x7f = 0x23 = Lu+Ma+Sa)")
    }

    @Test
    fun legasPuriguModelojn() {
        // Regulo P6.6 (PR #91): kanal-specifaj purigaj regex-modeloj el la konfiguro
        val jsonc = """
            {
                "kanaloj": [
                    {
                        "kodo": "varsoviavento",
                        "nomo": "Varsovia Vento",
                        "puriguModeloj": [
                            "<p>.+?Elŝutu podkaston.+?</p>",
                            "<audio .+?</audio>"
                        ]
                    },
                    {
                        "kodo": "senmodeloj",
                        "nomo": "Sen Modeloj"
                    }
                ]
            }
        """.trimIndent()

        val agordo = leganto.legu(jsonc)

        val vv = agordo.kanaloj[0].alKanalo()
        assertEquals(2, vv.puriguModeloj.size)
        assertTrue(vv.puriguModeloj[0].contains("Elŝutu podkaston"))
        // Kanalo sen la kampo ricevas malplenan liston (defaŭlto)
        assertTrue(agordo.kanaloj[1].alKanalo().puriguModeloj.isEmpty())
    }

    @Test
    fun legasLaŭdatajnTranssaltajnValorojn() {
        // C59a: transsaltuKomenceSekundojn — valoro laŭ la publikig-dato de la elsendo
        val jsonc = """
            {
                "kanaloj": [
                    {
                        "kodo": "ŝanĝiĝema",
                        "nomo": "Ŝanĝiĝema",
                        "transsaltuKomenceSekundojn": [
                            { "sekundoj": 50.0, "ĝis": "2025-06-10" },
                            { "sekundoj": 30.0 }
                        ]
                    },
                    {
                        "kodo": "simpla",
                        "nomo": "Simpla",
                        "transsaltuKomenceSekundojn": [{ "sekundoj": 22.0 }]
                    }
                ]
            }
        """.trimIndent()

        val agordo = leganto.legu(jsonc)

        val ŝanĝiĝema = agordo.kanaloj[0].alKanalo()
        assertEquals(2, ŝanĝiĝema.transsaltuKomenceSekundojn.size)
        assertEquals(50.0f, ŝanĝiĝema.transsaltuKomenceSekundojn[0].sekundoj)
        assertEquals("2025-06-10", ŝanĝiĝema.transsaltuKomenceSekundojn[0].ĝis)
        assertNull(ŝanĝiĝema.transsaltuKomenceSekundojn[1].ĝis, "La lasta ero estas sen fina dato (estontaj elsendoj)")
        // Elekto laŭ elsendo-dato
        assertEquals(50.0f, ŝanĝiĝema.transsaltajSekundojPor("2025-06-10"), "La fina dato estas inkluziva")
        assertEquals(50.0f, ŝanĝiĝema.transsaltajSekundojPor("2025-01-01"))
        assertEquals(30.0f, ŝanĝiĝema.transsaltajSekundojPor("2025-06-11"))
        assertEquals(30.0f, ŝanĝiĝema.transsaltajSekundojPor("2030-01-01"), "Estontaj elsendoj → la lasta valoro")
        assertEquals(30.0f, ŝanĝiĝema.transsaltajSekundojPor(""), "Nekonata dato → la lasta valoro")
        // Unuopa valoro sen fina dato — valida por ĉiu elsendo-dato
        val simpla = agordo.kanaloj[1].alKanalo()
        assertEquals(1, simpla.transsaltuKomenceSekundojn.size)
        assertEquals(22.0f, simpla.transsaltajSekundojPor("2030-01-01"))
        assertEquals(22.0f, simpla.transsaltajSekundojPor("2020-01-01"))
    }

    @Test
    fun malplenaEmblemoUrlIĝasNull() {
        // Kanaloj kun "emblemoUrl": "" devas havi null, por ke la UI montru la
        // rezervan komencliteran bildon anstataŭ provi ŝargi malplenan URL-on.
        val jsonc = """
            {
                "kanaloj": [
                    {
                        "kodo": "malplena",
                        "nomo": "Malplena",
                        "emblemoUrl": ""
                    },
                    {
                        "kodo": "kunBildo",
                        "nomo": "Kun bildo",
                        "emblemoUrl": "https://ekzemplo.com/bildo.png"
                    },
                    {
                        "kodo": "senKampo",
                        "nomo": "Sen kampo"
                    }
                ]
            }
        """.trimIndent()

        val agordo = leganto.legu(jsonc)

        assertNull(agordo.kanaloj[0].alKanalo().emblemoUrl)
        assertEquals("https://ekzemplo.com/bildo.png", agordo.kanaloj[1].alKanalo().emblemoUrl)
        assertNull(agordo.kanaloj[2].alKanalo().emblemoUrl)
    }

    @Test
    fun legasArkivanObjektonNurPorLaKonstruilo() {
        // 2026-12-26: paginacio/maksPaĝoj estas nestitaj en la objekto „arkivo“,
        // ĉar ilin uzas NUR la arkiv-konstruilo (servilo) — ne la apo.
        val jsonc = """
            {
                "kanaloj": [
                    {
                        "kodo": "kunArkivo",
                        "nomo": "Kun arkivo",
                        "elsendojRssUrl": "https://ekzemplo.com/feed/",
                        "arkivo": {
                            "paginacio": "https://ekzemplo.com/feed/?paged=%d",
                            "maksPaĝoj": 200
                        }
                    },
                    {
                        "kodo": "kunNuraLimo",
                        "nomo": "Kun nura limo",
                        "arkivo": { "maksPaĝoj": 30 }
                    },
                    {
                        "kodo": "malnovaFormo",
                        "nomo": "Malnova plata formo",
                        "paginacio": "https://ekzemplo.com/feed/?paged=%d",
                        "maksPaĝoj": 99
                    },
                    {
                        "kodo": "senArkivo",
                        "nomo": "Sen arkivo"
                    }
                ]
            }
        """.trimIndent()

        val agordo = leganto.legu(jsonc)

        val kunArkivo = agordo.kanaloj[0].alKanalo()
        assertEquals("https://ekzemplo.com/feed/?paged=%d", kunArkivo.paginacio)
        assertEquals(200, kunArkivo.maksPaĝoj)

        val kunNuraLimo = agordo.kanaloj[1].alKanalo()
        assertNull(kunNuraLimo.paginacio)
        assertEquals(30, kunNuraLimo.maksPaĝoj)

        // La malnova plata formo ne plu estas legata (ĝi estas nekonata kampo)
        val malnova = agordo.kanaloj[2].alKanalo()
        assertNull(malnova.paginacio)
        assertNull(malnova.maksPaĝoj)

        val senArkivo = agordo.kanaloj[3].alKanalo()
        assertNull(senArkivo.paginacio)
        assertNull(senArkivo.maksPaĝoj)
    }

    @Test
    fun legasNovanKajHereditanArkivanAnkron() {
        val jsonc = """
            {
                "kanaloj": [
                    {
                        "kodo": "kunKonto",
                        "nomo": "Kun konto",
                        "plenaArkivaAnkro": {
                            "antaŭDato": "2026-09-26",
                            "elsendoNombro": 1250
                        }
                    },
                    {
                        "kodo": "hereditaKonto",
                        "nomo": "Heredita konto",
                        "arkivoAntaŭDato": "2026-09-26",
                        "arkivoAntaŭNombro": 7
                    },
                    {
                        "kodo": "senKonto",
                        "nomo": "Sen konto"
                    }
                ]
            }
        """.trimIndent()

        val agordo = leganto.legu(jsonc)

        assertEquals(
            PlenaArkivaAnkro(antaŭDato = "2026-09-26", elsendoNombro = 1250),
            agordo.kanaloj[0].alKanalo().plenaArkivaAnkro,
        )
        assertEquals(
            PlenaArkivaAnkro(antaŭDato = "2026-09-26", elsendoNombro = 7),
            agordo.kanaloj[1].alKanalo().plenaArkivaAnkro,
            "La malnovaj plataj kampoj restu legeblaj dum transiro",
        )
        assertNull(agordo.kanaloj[2].alKanalo().plenaArkivaAnkro)
    }

    @Test
    fun nekompletaPlenaArkivaAnkroNeValidas() {
        val jsonc = """
            {
                "kanaloj": [
                    {
                        "kodo": "nekompleta",
                        "nomo": "Nekompleta",
                        "plenaArkivaAnkro": { "antaŭDato": "2026-09-26" }
                    }
                ]
            }
        """.trimIndent()

        assertNull(leganto.legu(jsonc).kanaloj[0].alKanalo().plenaArkivaAnkro)
    }
}
