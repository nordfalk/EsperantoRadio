package dk.nordfalk.esperanto.server

import dk.nordfalk.esperanto.logw
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Ankroj por la publikigata kanalkonfiguro (2026-12-26).
 *
 * La publika fluo `kanaloj/<slug>.xml` enhavas nur la 100 plej novajn elsendojn
 * (MAKS_ELSENDOJ_EN_ARKIVO); la plena historio staras en `<slug>_plena.xml`, kiun
 * la apo ne elŝutas aŭtomate (ĝia grandeco — ekz. peranto_plena.xml ≈ 19 MB).
 * Por ke la apo tamen povu montri la REALAN nombron da elsendoj en la
 * kanal-superrigardo, la konstruilo kalkulas po limigita kanalo ankron:
 *
 *   - `antaŭDato`: dato D (ĉi tie: 3 monatojn antaŭ la rulo),
 *   - `elsendoNombro`: N = kiom da elsendoj de la plena arkivo havas daton < D.
 *
 * La apo tiam kalkulas: totalo = N + (ŝargitaj elsendoj kun dato ≥ D). Tio validas
 * ĉar la datoj de malnovaj elsendoj ne ŝanĝiĝas (N restas vera), kaj la apo mem
 * kontrolas, ĉu ĝia fluo de 100 plej novaj atingas reen ĝis D — alie ĝi montras
 * «N+ elsendoj» kiel antaŭe. Ĉar D ĉiu-rule avančas kaj N rekalkuliĝas el la plena
 * listo, la ankro aŭtomate restas freŝa (ankaŭ post retroaktive aldonitaj malnovaj
 * elsendoj).
 *
 * La ankro skribiĝas kiel nestita objekto `plenaArkivaAnkro` NUR en la
 * PUBLIKIGATAN konfiguron (publika/esperantoradio_konfiguro.json) — ne en la
 * paktitan fonton. Ĝi staras tuj antaŭ `arkivo`, se tiu objekto ekzistas, alie
 * tuj post `elsendojRssUrl` resp. `elsendojHtmlUrl`. Ĉe partaj ruloj (--args=slug)
 * la ankroj de la ne-prilaboritaj kanaloj transpreniĝas el la antaŭa publikigita
 * konfiguro. La malnovaj plataj kampoj `arkivoAntaŭDato`/`arkivoAntaŭNombro`
 * estas legataj kaj forigataj dum migrado, sed neniam nove skribataj.
 */
object ArkivKontoj {

    /** Kiom da monatoj antaŭ la rulo staras la ankro-dato D. */
    const val ANKRO_MONATOJ = 3L

    /** JSON-ŝlosiloj en la publikigata kanalkonfiguro (legataj de la apo). */
    const val ŜLOSILO_ANKRO = "plenaArkivaAnkro"
    const val ŜLOSILO_DATO = "antaŭDato"
    const val ŜLOSILO_NOMBRO = "elsendoNombro"

    /** Malnovaj plataj ŝlosiloj — nur por legi kaj migri antaŭajn publikigojn. */
    private const val HEREDITA_ŜLOSILO_DATO = "arkivoAntaŭDato"
    private const val HEREDITA_ŜLOSILO_NOMBRO = "arkivoAntaŭNombro"

    private val json = Json.Default

    /**
     * Kalkulas la ankron (D, N) por kanalo el ĝia PLENA elsendo-listo.
     * Redonas null, se la listo ne superas la publik-fluan limon (tiam la apo
     * jam vidas ĉiujn elsendojn kaj neniu noto bezoniĝas).
     *
     * @param datoj la datoj (yyyy-MM-dd) de ĈIUJ elsendoj de la arkivo
     * @param limigita ĉu la publika fluo estas limigita (pli ol 100 elsendoj)
     * @param hodiau la aktuala dato (injektita por testebleco)
     */
    fun kalkulu(datoj: List<String>, limigita: Boolean, hodiau: LocalDate): Pair<String, Int>? {
        if (!limigita) return null
        val ankro = hodiau.minusMonths(ANKRO_MONATOJ).toString() // yyyy-MM-dd
        // yyyy-MM-dd-ĉenoj kompareblas leksikografie (kronologie)
        return ankro to datoj.count { it < ankro }
    }

    /**
     * Elprenas la ekzistantajn ankrojn el publikigita konfigur-teksto (por
     * transpreni ilin ĉe partaj ruloj). Redonas slug → (D, N). Legas la novan
     * nestitan objekton kaj, kiel rezervon, la malnovajn platajn kampojn.
     */
    fun elprenu(konfiguroTeksto: String): Map<String, Pair<String, Int>> {
        val kanaloj = json.parseToJsonElement(konfiguroTeksto).jsonObject["kanaloj"]?.jsonArray.orEmpty()
        return kanaloj.mapNotNull { elemento ->
            val kanalo = elemento.jsonObject
            val slug = kanalo["kodo"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val ankro = kanalo[ŜLOSILO_ANKRO]?.jsonObject
            val novaDato = ankro?.get(ŜLOSILO_DATO)?.jsonPrimitive?.contentOrNull
            val novaNombro = ankro?.get(ŜLOSILO_NOMBRO)?.jsonPrimitive?.intOrNull
            val paro = if (novaDato != null && novaNombro != null) {
                novaDato to novaNombro
            } else {
                val malnovaDato = kanalo[HEREDITA_ŜLOSILO_DATO]?.jsonPrimitive?.contentOrNull
                val malnovaNombro = kanalo[HEREDITA_ŜLOSILO_NOMBRO]?.jsonPrimitive?.intOrNull
                if (malnovaDato != null && malnovaNombro != null) malnovaDato to malnovaNombro else null
            }
            if (paro == null) null else slug to paro
        }.toMap()
    }

    /**
     * Enmetas la ankrojn en purigitan konfigur-tekston. Antaŭe forigas la
     * malnovajn platajn kampojn kaj eventualan jam ekzistantan `plenaArkivaAnkro`
     * de la koncerna kanalo, do ripeta rulo ne kreas duoblajn ŝlosilojn.
     *
     * La nova objekto staras tuj antaŭ `arkivo`, se ĝi ekzistas, alie tuj post
     * `elsendojRssUrl` resp. `elsendojHtmlUrl`. La resto de la teksto restas
     * bitokoe sama (minimala difuzo en la git-historio), krom necesa komo ĉe
     * la limo de la enmetita objekto.
     *
     * Slug-oj, kies kanalo mankas en la teksto, estas preterlasataj kun averto;
     * se la kanalo ekzistas sed ĝia formato ne kongruas, oni ĵetas eraron — ne
     * silente preterlasu aŭ duobligu ŝlosilojn.
     */
    fun enmetu(konfiguroTeksto: String, kontoj: Map<String, Pair<String, Int>>): String {
        if (kontoj.isEmpty()) return konfiguroTeksto
        var teksto = konfiguroTeksto
        for ((slug, paro) in kontoj) {
            // Serĉu NUR en la aktiva `kanaloj`-aro: `FORPRENITAJ_KANALOJ` povas
            // porti la saman slug-on aŭ malnovajn ŝlosilojn sen valida font-URL.
            val aktivajLimoj = trovuAktivanKanalanAron(teksto)
            val aktivajKanaloj = teksto.substring(aktivajLimoj)
            val relativajLimoj = trovuKanaloLimojn(aktivajKanaloj, slug) ?: continue
            val ŝovo = aktivajLimoj.first
            val limoj = (relativajLimoj.first + ŝovo)..(relativajLimoj.last + ŝovo)
            val (dato, nombro) = paro
            val kanalo = teksto.substring(limoj)
            val purigita = foriguAnkrojn(kanalo, slug)
            val novaKanalo = enmetuEnKanalon(purigita, slug, dato, nombro)
            teksto = teksto.replaceRange(limoj, novaKanalo)
        }
        return teksto
    }

    /** Trovas la inkluzivajn limojn de la aktiva `kanaloj`-aro, ne de `FORPRENITAJ_KANALOJ`. */
    private fun trovuAktivanKanalanAron(teksto: String): IntRange {
        val linio = Regex("(?m)^[\\t ]*\"kanaloj\"\\s*:\\s*\\[").find(teksto)
            ?: throw IllegalStateException("ArkivKontoj: mankas la aktiva „kanaloj“-aro")
        val malfermo = linio.range.last
        val fermon = trovuKongruanKrampon(teksto, malfermo, "kanaloj", '[', ']', "kanaloj-aro")
        return malfermo..fermon
    }

    /** Trovas la inkluzivajn limojn de la kanal-objekto kiu portas [slug]. */
    private fun trovuKanaloLimojn(teksto: String, slug: String): IntRange? {
        val kodoLinio = Regex("""(^|\n)([\t ]+)"kodo":\s*"${Regex.escape(slug)}",\r?\n""").find(teksto)
        if (kodoLinio == null) {
            val serĉataKodo = Regex(""""kodo":\s*"${Regex.escape(slug)}""" + "\"")
            if (serĉataKodo.containsMatchIn(teksto)) {
                throw IllegalStateException(
                    "ArkivKontoj: la „kodo“-linio de $slug ne kongruas — eble formatŝanĝo en la konfiguro"
                )
            }
            logw("ArkivKontoj", "$slug ne estas en la aktivaj kanaloj — preterlasas ĝian ankron")
            return null
        }
        val kodoKomenco = kodoLinio.range.first + kodoLinio.value.indexOf("\"kodo\"")
        val malfermo = teksto.lastIndexOf('{', kodoKomenco)
        if (malfermo < 0) {
            throw IllegalStateException("ArkivKontoj: $slug — mankas la malferma krampo de la kanal-objekto")
        }
        return malfermo..trovuKongruanKrampon(teksto, malfermo, slug)
    }

    /** Trovas la kongruan ferman krampon, ignorante ĉenojn kaj la alian krampo-specon. */
    private fun trovuKongruanKrampon(
        teksto: String,
        malfermo: Int,
        slug: String,
        malfermaKrampo: Char = '{',
        fermaKrampo: Char = '}',
        priskribo: String = "kanal-objekto",
    ): Int {
        var profundo = 0
        var enĈeno = false
        var eskapita = false
        for (i in malfermo until teksto.length) {
            val c = teksto[i]
            if (enĈeno) {
                if (eskapita) eskapita = false
                else when (c) {
                    '\\' -> eskapita = true
                    '"' -> enĈeno = false
                }
                continue
            }
            when (c) {
                '"' -> enĈeno = true
                malfermaKrampo -> profundo++
                fermaKrampo -> {
                    profundo--
                    if (profundo == 0) return i
                }
            }
        }
        throw IllegalStateException("ArkivKontoj: $slug — nefermita $priskribo")
    }

    /** Forigas ĉiujn antaŭajn formojn de la generita ankro el unu kanal-objekto. */
    private fun foriguAnkrojn(kanaloTeksto: String, slug: String): String {
        val novaAnkro = Regex(
            """(?m)^[\t ]*"${Regex.escape(ŜLOSILO_ANKRO)}":\s*\{\r?\n""" +
                """[\t ]*"${Regex.escape(ŜLOSILO_DATO)}":\s*"[^"]*",\r?\n""" +
                """[\t ]*"${Regex.escape(ŜLOSILO_NOMBRO)}":\s*\d+,?\r?\n""" +
                """[\t ]*\},?\r?\n?"""
        )
        var rezulto = kanaloTeksto.replace(novaAnkro, "")
        for (ŝlosilo in listOf(HEREDITA_ŜLOSILO_DATO, HEREDITA_ŜLOSILO_NOMBRO)) {
            val malnovaLinio = Regex(
                """(?m)^[\t ]*"${Regex.escape(ŝlosilo)}":\s*(?:"[^"]*"|\d+),?\r?\n"""
            )
            rezulto = rezulto.replace(malnovaLinio, "")
        }
        // Se la forigita objekto estis la lasta kampo, forigu ankaŭ la komon
        // de la antaŭa kampo — alie la strikta JSON estus nevalida.
        rezulto = rezulto.replace(Regex(""",(?=\s*\}$)"""), "")
        val restaAnkro = listOf(ŜLOSILO_ANKRO, HEREDITA_ŜLOSILO_DATO, HEREDITA_ŜLOSILO_NOMBRO).any { ŝlosilo ->
            Regex("\"${Regex.escape(ŝlosilo)}\"\\s*:").containsMatchIn(rezulto)
        }
        if (restaAnkro) {
            throw IllegalStateException("ArkivKontoj: $slug — nekonata formato de ekzistanta ankro")
        }
        return rezulto
    }

    /** Enmetas la novan ankro-blokon en jam purigita kanal-objekto. */
    private fun enmetuEnKanalon(kanaloTeksto: String, slug: String, dato: String, nombro: Int): String {
        val arkivoLinio = Regex("""(?m)^([\t ]*)"arkivo"\s*:\s*\{""").find(kanaloTeksto)
        if (arkivoLinio != null) {
            val finigo = if (kanaloTeksto.startsWith("\r\n", arkivoLinio.range.last + 1)) "\r\n" else "\n"
            val bloko = ankroBloko(arkivoLinio.groupValues[1], dato, nombro, finaKomono = true, finigo = finigo)
            return kanaloTeksto.replaceRange(arkivoLinio.range.first, arkivoLinio.range.first, bloko)
        }

        val fontLinio = Regex(
            """(?m)^([\t ]*)"(?:elsendojRssUrl|elsendojHtmlUrl)"\s*:\s*"[^"\r\n]*"[\t ]*,?\r?\n"""
        ).find(kanaloTeksto) ?: throw IllegalStateException(
            "ArkivKontoj: $slug — nek „arkivo“ nek elsendojRssUrl/elsendojHtmlUrl troviĝis"
        )
        val postFonto = kanaloTeksto.substring(fontLinio.range.last + 1)
        val sekvasAliaKampo = postFonto.trimStart().startsWith("\"")
        val havasKomono = fontLinio.value.trimEnd().endsWith(",")
        if (sekvasAliaKampo && !havasKomono) {
            throw IllegalStateException("ArkivKontoj: $slug — la font-URL-linio ne kongruas")
        }
        val finigo = if (fontLinio.value.endsWith("\r\n")) "\r\n" else "\n"
        val novaFontLinio = if (havasKomono) {
            fontLinio.value
        } else {
            fontLinio.value.removeSuffix(finigo) + "," + finigo
        }
        val bloko = ankroBloko(
            fontLinio.groupValues[1], dato, nombro,
            finaKomono = sekvasAliaKampo, finigo = finigo,
        )
        return kanaloTeksto.replaceRange(
            fontLinio.range.first,
            fontLinio.range.last + 1,
            novaFontLinio + bloko,
        )
    }

    private fun ankroBloko(indento: String, dato: String, nombro: Int, finaKomono: Boolean, finigo: String): String {
        // Konservu la stilon de la kanalo: taboj por la plejparto de la
        // konfiguro, kvar spacoj por ekz. `humilopinie`, kiu uzas spacojn.
        val internaIndento = if ('\t' in indento) indento + "\t" else indento + "    "
        return "$indento\"$ŜLOSILO_ANKRO\": {" + finigo +
            "$internaIndento\"$ŜLOSILO_DATO\": \"$dato\"," + finigo +
            "$internaIndento\"$ŜLOSILO_NOMBRO\": $nombro" + finigo +
            "$indento}" + (if (finaKomono) "," else "") + finigo
    }
}
