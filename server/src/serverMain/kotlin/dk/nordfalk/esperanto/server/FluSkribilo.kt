package dk.nordfalk.esperanto.server

import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.logd
import dk.nordfalk.esperanto.logw
import dk.nordfalk.esperanto.domain.model.Kanalo
import java.io.File

/**
 * Skribas RSS 2.0-fluon kun iTunes-namespace. La priskriboj povas esti HTML
 * (AI-rezultoj). Fazo 1: simpla rekta XML-skribado (neniu ekstera biblioteko).
 */
object FluSkribilo {

    /**
     * Skribas la riĉigitan fluon por unu kanalo.
     * [priskriboj] estas HTML (la rezumoj estas konvertitaj per `analizuRezumon`)
     * kaj [titoloj] povas anstataŭigi la titolon de unuopa elsendo (laŭ id).
     */
    fun skribu(
        kanalo: Kanalo,
        elsendoj: List<Elsendo>,
        priskriboj: Map<String, String>,
        titoloj: Map<String, String>,
        celo: File,
        /** Se la skribata fluo estas nur parta (limigita), URL de la plena arkivo — la
         *  kanalo ricevas `atom:link rel="alternate"` kaj XML-komenton (2026-12-04). */
        plenaFluoUrl: String? = null,
    ) {
        celo.parentFile.mkdirs()
        val sb = StringBuilder()
        val atomNs = if (plenaFluoUrl != null) " xmlns:atom=\"http://www.w3.org/2005/Atom\"" else ""
        sb.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        sb.append("""<rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd" xmlns:podcast="https://podcastindex.org/namespace/1.0"$atomNs xml:lang="eo">""").append('\n')
        val kanaloPriskribo = kanalo.priskribo
        val retejo = kanalo.retejoUrl ?: kanalo.podkastaRssUrl
        val emblemo = kanalo.emblemoUrl
        sb.append("  <channel>\n")
        xml(sb, "    ", "title", kanalo.nomo)
        if (kanaloPriskribo != null) xml(sb, "    ", "description", kanaloPriskribo)
        if (retejo != null) xml(sb, "    ", "link", retejo)
        if (emblemo != null) {
            sb.append("    <itunes:image href=").append(citaĵo(emblemo)).append("/>\n")
        }
        if (plenaFluoUrl != null) {
            // Montras ke ĉi tiu fluo enhavas nur la plej novajn elsendojn; la plena
            // arkivo estas indikita per standarda atom:link rel="alternate".
            sb.append("    <!-- Ĉi tiu fluo enhavas nur parton de la arkivo (la plej novaj elsendoj). -->\n")
            sb.append("    <atom:link rel=\"alternate\" type=\"application/rss+xml\" title=\"Plena arkivo\" href=")
                .append(citaĵo(plenaFluoUrl)).append("/>\n")
        }
        for (e in elsendoj) {
            val priskribo = priskriboj[e.id] ?: e.priskriboHtml ?: e.priskribo
            val retpaĝo = e.retpaĝoUrl
            val daŭro = e.daŭro
            sb.append("    <item>\n")
            xml(sb, "      ", "title", titoloj[e.id] ?: e.titolo)
            xml(sb, "      ", "guid", e.id)
            xml(sb, "      ", "pubDate", rfc822(e.dato))
            if (priskribo != null) xml(sb, "      ", "description", priskribo)
            if (retpaĝo != null) xml(sb, "      ", "link", retpaĝo)
            // C56: la bildeto de la ero (ekde PR #214 ankaŭ spegulata samdevene).
            // La klienta RssParsilo preferas <itunes:image> antaŭ la unua <img> el
            // la priskribo — la retversio ne povas ŝargi eksterajn bildojn (CORS).
            val bildeto = e.bildoUrl
            if (bildeto != null) {
                sb.append("      <itunes:image href=").append(citaĵo(bildeto)).append("/>\n")
            }
            sb.append("      <enclosure url=").append(citaĵo(normiguFluanUrl(e.fluo))).append(" type=\"audio/mpeg\"/>\n")
            if (daŭro != null && daŭro > 0) {
                sb.append("      <itunes:duration>%02d:%02d:%02d</itunes:duration>\n".format(daŭro / 3600, (daŭro / 60) % 60, daŭro % 60))
            }
            sb.append("    </item>\n")
        }
        sb.append("  </channel>\n</rss>\n")
        // Atoma skribo (provizora dosiero + renomo): leganto neniam vidas parte skribitan
        // fluon, kaj fiasko ne lasas difektitan dosieron. La provizora nomo inkluzivas
        // la identigilon de la aktuala rulo, do samtempaj ruloj (cron + permana) ne
        // dividas ĝin (2026-12-04, PR-recenzado #231).
        val provizora = File(celo.parentFile, celo.name + "." + ProcessHandle.current().pid() + ".part")
        try {
            provizora.writeText(sb.toString())
            if (!provizora.renameTo(celo)) {
                throw IllegalStateException("ne eblis anstataŭigi ${celo.name} per ${provizora.name}")
            }
        } finally {
            provizora.delete() // post sukcesa renomo senefika; post fiasko forigas la restaĵon
        }
    }

    /**
     * Normaligas la fluan URL-on de la housingo: archive.org disponigas https je la
     * samnoma vojo, kaj `http://`-ligilo rompus sur https-retumilo-paĝo (miksita enhavo).
     * Aliaj `http://`-URL-oj ne tuŝiĝas — ne ĉiu fonto havas https-ekvivalenton.
     */
    fun normiguFluanUrl(url: String): String =
        if (url.startsWith("http://archive.org/")) "https://" + url.drop("http://".length) else url

    private fun xml(sb: StringBuilder, krommarĝeno: String, etikedo: String, teksto: String) {
        sb.append(krommarĝeno).append('<').append(etikedo).append('>')
            .append("<![CDATA[").append(teksto.replace("]]>", "]] >")).append("]]>")
            .append("</").append(etikedo).append(">\n")
    }

    private fun citaĵo(s: String): String =
        "\"" + s.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;") + "\""

    /** yyyy-MM-dd → RFC-822 proksimuma (tagmeze UTC; la preciza horo estas en la originala fluo). */
    private fun rfc822(dato: String): String {
        return try {
            val p = dato.split("-")
            val loka = java.time.LocalDate.of(p[0].toInt(), p[1].toInt(), p[2].toInt())
            // RFC-822 stilo: "Wed, 18 Nov 2026 …" (ne grandlitere — kelkaj parsiloj
            // distingas la monaton laŭ uskleco)
            val tago = loka.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH)
                .replace(".", "")
            val monato = loka.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH)
                .replace(".", "")
            "$tago, ${loka.dayOfMonth} $monato ${loka.year} 12:00:00 +0000"
        } catch (e: Exception) {
            logw("FluSkribilo", "nelegebla dato '$dato' — uzas 1970-01-01", e)
            "Thu, 01 Jan 1970 12:00:00 +0000"
        }
    }
}
