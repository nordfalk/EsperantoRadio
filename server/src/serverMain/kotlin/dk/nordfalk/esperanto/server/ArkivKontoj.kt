package dk.nordfalk.esperanto.server

import java.time.LocalDate

/**
 * Arkiv-kontoj por la publikigata kanalkonfiguro (2026-12-26).
 *
 * La publika fluo `kanaloj/<slug>.xml` enhavas nur la 100 plej novajn elsendojn
 * (MAKS_ELSENDOJ_EN_ARKIVO); la plena historio staras en `<slug>_plena.xml`, kiun
 * la apo ne elŝutas aŭtomate (ĝia grandeco — ekz. peranto_plena.xml ≈ 19 MB).
 * Por ke la apo tamen povu montri la REALAN nombron da elsendoj en la
 * kanal-superrigardo, la konstruilo kalkulas po limigita kanalo paron:
 *
 *   - `arkivoAntaŭDato`: dato D (ĉi tie: 3 monatojn antaŭ la rulo),
 *   - `arkivoAntaŭNombro`: N = kiom da elsendoj de la plena arkivo havas daton < D.
 *
 * La apo tiam kalkulas: totalo = N + (ŝargitaj elsendoj kun dato ≥ D). Tio validas
 * ĉar la datoj de malnovaj elsendoj ne ŝanĝiĝas (N restas vera), kaj la apo mem
 * kontrolas, ĉu ĝia fluo de 100 plej novaj atingas reen ĝis D — alie ĝi montras
 * «N+ elsendoj» kiel antaŭe. Ĉar D ĉiu-rule avančas kaj N rekalkuliĝas el la plena
 * listo, la paro aŭtomate restas freŝa (ankaŭ post retroaktive aldonitaj malnovaj
 * elsendoj).
 *
 * La paro skribiĝas NUR en la PUBLIKIGATAN konfiguron (publika/esperantoradio_
 * konfiguro.json) — ne en la paktitan fonton. Ĉe partaj ruloj (--args=slug)
 * la kontoj de la ne-prilaboritaj kanaloj transpreniĝas el la antaŭa publikigita
 * konfiguro.
 */
object ArkivKontoj {

    /** Kiom da monatoj antaŭ la rulo staras la ankro-dato D. */
    const val ANKRO_MONATOJ = 3L

    /** JSON-ŝlosiloj en la publikigata kanalkonfiguro (legataj de la apo). */
    const val ŜLOSILO_DATO = "arkivoAntaŭDato"
    const val ŜLOSILO_NOMBRO = "arkivoAntaŭNombro"

    /**
     * Kalkulas la ankro-paron (D, N) por kanalo el ĝia PLENA elsendo-listo.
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
     * Elprenas la ekzistantajn arkiv-kontojn el publikigita konfigur-teksto
     * (por transpreni ilin ĉe partaj ruloj). Redonas slug → (D, N).
     * Kruda ĉeno (triple-quote): la dorsostrekoj estas regex-oj, ne eskapoj.
     */
    fun elprenu(konfiguroTeksto: String): Map<String, Pair<String, Int>> {
        val rezulto = mutableMapOf<String, Pair<String, Int>>()
        // La kontoj staras ene de la sama kanala objekto kiel la „kodo“ (la
        // [^}]*? ne transpasas la fermantan } de la objekto).
        val regex = Regex(""""kodo":\s*"([^"]+)"[^}]*?"$ŜLOSILO_DATO":\s*"([^"]+)"[^}]*?"$ŜLOSILO_NOMBRO":\s*(\d+)""")
        for (m in regex.findAll(konfiguroTeksto)) {
            rezulto[m.groupValues[1]] = m.groupValues[2] to m.groupValues[3].toInt()
        }
        return rezulto
    }

    /**
     * Enmetas la arkiv-kontojn en purigitan konfigur-tekston: po kanalo du novaj
     * linioj tuj post ĝia „kodo“-linio, kun la sama indento. La resto de la
     * teksto restas bitokoe sama (minimala difuzo en la git-historio).
     *
     * Slug-oj, kies „kodo“-linio mankas en la teksto (kanalo forigita el la
     * konfiguro), estas preterlasataj kun averto; se la linio ekzistas sed ne
     * kongruas (formatŝanĝo), oni ĵetas eraron — ne silente preterlasu.
     */
    fun enmetu(konfiguroTeksto: String, kontoj: Map<String, Pair<String, Int>>): String {
        if (kontoj.isEmpty()) return konfiguroTeksto
        var teksto = konfiguroTeksto
        for ((slug, paro) in kontoj) {
            val (dato, nombro) = paro
            val kodoLinio = Regex("""(^|\n)(\t+)"kodo":\s*"${Regex.escape(slug)}",\n""")
            val m = kodoLinio.find(teksto)
            if (m == null) {
                // Ĉu la kanalo entute mankas, aŭ nur ĝia linio-format ŝanĝiĝis?
                val serĉataKodo = Regex(""""kodo":\s*"${Regex.escape(slug)}""" + "\"")
                if (serĉataKodo.containsMatchIn(teksto)) {
                    throw IllegalStateException(
                        "ArkivKontoj: la „kodo“-linio de $slug ne kongruas — eble formatŝanĝo en la konfiguro"
                    )
                }
                System.err.println("ArkivKontoj: $slug ne estas en la konfiguro — preterlasas ĝian konton")
                continue
            }
            val indento = m.groupValues[2]
            val nova = m.value +
                "$indento\"$ŜLOSILO_DATO\": \"$dato\",\n" +
                "$indento\"$ŜLOSILO_NOMBRO\": $nombro,\n"
            teksto = teksto.replaceRange(m.range, nova)
        }
        return teksto
    }
}
