package dk.nordfalk.esperanto.data.parser

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Document
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.parser.Parser
import com.fleeksoft.ksoup.parser.StreamParser
import dk.nordfalk.esperanto.data.repository.ArchiveOrgDosiernomoKaŝo
import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.logd
import dk.nordfalk.esperanto.loge
import dk.nordfalk.esperanto.logw
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import dk.nordfalk.esperanto.data.repository.originoDe

/**
 * La ĝenerala RSS/Atom-parsilo. Traktas la sep parsregulojn.
 * Vidu docs/malnova/03_parsado_kaj_fontoj.md kaj docs/nova/04_parsado_kaj_arkivo.md.
 *
 * @param archiveOrgKaŝo persista kesto de archive.org-dosiernomoj (regulo P6.3);
 *   null = sen persisto (testoj)
 */
class RssParsilo(
    private val archiveOrgKaŝo: ArchiveOrgDosiernomoKaŝo? = null,
) {

    companion object {
        /** Maksimuma tempo por unu peto pri archive.org-metadatumoj (la respondo estas ~1-2 KB). */
        const val METADATUMOJ_LIMTEMPO_MS = 5_000L

        /** Maksimumo da samtempaj petoj pri archive.org-metadatumoj (PR #91). */
        const val PARALELA_PETO_LIMIGO = 8

        /**
         * Super tiu grandeco (en signoj de la jam dekodita ĉeno) arkivaj fluoj estas
         * parsataj fluoe. Tio limigas memor-uzon kaj ebligas cedi la UI-fadenon inter
         * elsendoj en wasmJs; la frost-kaŭzoj estis ankaŭ kostegaj regex-oj kaj
         * usklec-konverto de la tuta dokumento.
         */
        const val ARKIVA_FLUA_PARSADO_LIMO_SIGNOJ = 1_000_000

        /**
         * Minimuma bild-grando (bilderoj laŭ la width/height-atributoj) por ke
         * `<img>` el la priskribo-HTML taŭgu kiel elsendo-bildeto — preterpasas
         * ornamajn smiley-/emoji-bildetojn (ekz. la wp-smiley-oj de Kernpunkto).
         */
        const val MINIMUMA_BILDETA_GRANDECO_PX = 100

        /**
         * Regulo P6.1.4: eroj kies sola son-gastiganto estas nesubtenata (video-platformoj)
         * estas saltataj — tia "fluo" ne estis ludebla (PR #91). Devas esti konservita
         * el la malnova apo (AGENTS.md regulo A2).
         */
        internal val SALTAJ_GASTIGANTOJ = listOf(
            "youtube.com", "youtu.be", "soundcloud.com", "vimeo.com",
            "audioboom.com", "yourlisten.com", "vocaroo.com",
        )
    }

    /** Ĉu la URL pointas al nesubtenata (saltata) gastiganto? */
    internal fun estasSaltitaGastiganto(url: String): Boolean {
        val malalta = url.lowercase()
        return SALTAJ_GASTIGANTOJ.any { malalta.contains(it) }
    }

    /**
     * Aplikas la kanal-specifajn purigajn regex-modelojn al kruda HTML (regulo P6.6, (PR #91)).
     * La modeloj vivas en la kanalkonfiguro (`puriguModeloj`) — datum-movita, ne kodigita.
     * Nevalida regex estas protokolata kaj preterpasata (regulo A4: unu eraro ne paneigu la kanalon).
     */
    internal fun puriguPerModeloj(html: String, kanalo: Kanalo): String {
        if (kanalo.puriguModeloj.isEmpty()) return html
        var rezulto = html
        for (modelo in kanalo.puriguModeloj) {
            try {
                val regex = Regex(modelo, RegexOption.DOT_MATCHES_ALL)
                if (mankasNeprasLiteralo(modelo, rezulto)) continue
                rezulto = regex.replace(rezulto, "")
            } catch (e: Exception) {
                loge("RssParsilo", "Nevalida purig-modelo por ${kanalo.slug}: $modelo", e)
            }
        }
        return rezulto
    }

    /**
     * Ĉu [modelo] nepras literan parton, kiu mankas en [html]? Tiam ĝia matĉo estas
     * neeblas kaj la regex povas esti preterlasata. Tio evitas ke wasmJs blokiĝu en
     * temperitaj regex-oj kun `*?` kaj `(?!...)` (2026-12-29).
     */
    internal fun mankasNeprasLiteralo(modelo: String, html: String): Boolean =
        neprasLiteraloj(modelo)?.any { it !in html } == true

    /**
     * Redonas la literajn partojn (almenaŭ 4 signoj) ekster regex-grupoj, aŭ null se
     * la modelo estas tro komplika por sekura antaŭfiltrilo. Grupoj estas preterlasataj,
     * ĉar ili povas esti alternativaj aŭ nedevigaj; eskapitaj signoj, sign-klasoj, alternativoj,
     * krampoj kaj aliaj grup-specoj (ekz. usklecaj flagoj) same malŝaltas la filtrilon.
     */
    private fun neprasLiteraloj(modelo: String): List<String>? {
        val literaloj = mutableListOf<String>()
        val nuna = StringBuilder()
        var profundo = 0

        fun finisNunan() {
            if (nuna.length >= 4) literaloj.add(nuna.toString())
            nuna.clear()
        }

        for (i in modelo.indices) {
            val c = modelo[i]
            when (c) {
                '\\', '[', ']', '|', '{', '}' -> return null
                '(' -> {
                    if (modelo.startsWith("(?", i) &&
                        !modelo.startsWith("(?:", i) && !modelo.startsWith("(?!", i)
                    ) return null
                    finisNunan()
                    profundo++
                }
                ')' -> {
                    finisNunan()
                    if (profundo == 0) return null
                    profundo--
                }
                else -> if (profundo == 0) {
                    when {
                        c.isLetterOrDigit() || c == ' ' || c == '_' || c == '-' -> nuna.append(c)
                        c == '?' || c == '*' || c == '+' -> nuna.clear()
                        else -> finisNunan()
                    }
                }
            }
        }
        if (profundo != 0) return null
        finisNunan()
        return literaloj
    }

    /**
     * Elektas la bildeto-URL-on de elsendo el ĝia priskribo-HTML — la HTML mem
     * restas NETUŜITA (la bildo apartenas al sia priskriba teksto; la detala
     * ekrano deduobligas per montrado de la kanal-emblemo anstataŭ la epizoda
     * bildo, vidu `ElsendoEkrano`).
     *
     * Se [jamBildetoUrl] estas donita (ekz. el `<itunes:image>`), ĝi restas la
     * bildeto; alie la unua taŭga `<img>` de la HTML iĝas la bildeto (multaj
     * fluoj — ekz. Varsovia Vento — havas neniun apartan bildeto-kampon sed
     * bildon supre de la enhavo).
     *
     * @return la bildeto-URL, aŭ null se neniu taŭga bildo trovita
     */
    fun elektuBildeton(html: String, jamBildetoUrl: String? = null): String? {
        if (jamBildetoUrl != null) return jamBildetoUrl
        return unuaTaŭgaBildo(Ksoup.parse(html))
    }

    /**
     * La unua `<img>` de la enhavo, kiu taŭgas kiel bildeto: absoluta http(s)-URL,
     * ne emoji/smileyo (laŭ la class-atributo) kaj ne deklarita malgranda
     * (width/height-atributoj < [MINIMUMA_BILDETA_GRANDECO_PX]).
     */
    private fun unuaTaŭgaBildo(doc: Document): String? {
        for (img in doc.select("img")) {
            val klaso = img.attr("class").lowercase()
            if (klaso.contains("emoji") || klaso.contains("smiley")) continue
            val larĝo = img.attr("width").toIntOrNull()
            val alto = img.attr("height").toIntOrNull()
            if ((larĝo != null && larĝo < MINIMUMA_BILDETA_GRANDECO_PX) ||
                (alto != null && alto < MINIMUMA_BILDETA_GRANDECO_PX)
            ) continue
            return saniguRetUrlon(img.attr("src")) ?: continue
        }
        return null
    }

    suspend fun parsuRss(
        fluoTeksto: String,
        kanalo: Kanalo,
        /** Se difinita: anstataŭas la `podkasta_arkivo`-detekton — la deponejo scias, kiun URL-on ĝi uzis. */
        deArkivo: Boolean? = null,
        httpKliento: suspend (String) -> String = { "" },
    ): List<Elsendo> {
        logd("RssParsilo", "Parsas RSS por ${kanalo.slug} — ${fluoTeksto.length} signoj")
        val elArkivo = deArkivo ?: (kanalo.podkastaRssUrl?.contains("podkasta_arkivo") == true)

        val rezulto = if (elArkivo) {
            logd("RssParsilo", "${kanalo.slug}: uzas arkiv-parsilon")
            parsuArkivon(fluoTeksto, kanalo)
        } else {
            val doc = Ksoup.parseXml(fluoTeksto, "")
            when (kanalo.slug) {
                "varsoviavento" -> {
                    logd("RssParsilo", "${kanalo.slug}: uzas VarsoviaVento-parsilon")
                    parsuVarsoviaVento(doc, kanalo)
                }
                "peranto" -> {
                    logd("RssParsilo", "${kanalo.slug}: uzas Peranto-parsilon")
                    parsuPeranto(doc, kanalo, httpKliento)
                }
                "vinilkosmo" -> {
                    logd("RssParsilo", "${kanalo.slug}: uzas Vinilkosmo-parsilon")
                    parsuVinilkosmo(doc, kanalo)
                }
                else -> {
                    logd("RssParsilo", "${kanalo.slug}: uzas ĝeneralan parsilon")
                    parsuĜenerala(doc, kanalo, deArkivo = false)
                }
            }
        }

        logd("RssParsilo", "${kanalo.slug}: parsado kompleta — ${rezulto.size} elsendoj")
        return rezulto
    }

    fun leguNextLink(fluoTeksto: String): String? {
        val doc = Ksoup.parseXml(fluoTeksto, "")
        return doc.selectFirst("atom|link[rel=next]")?.attr("href")
            ?: doc.selectFirst("link[rel=next]")?.attr("href")
    }

    // === Regulo P6.1 — Ĝenerala ===

    /**
     * Parsas arkivan fluon. Grandaj fluoj estas legataj fluoe, por ke wasmJs povu
     * montri la uzant-interfacon dum la parsado kaj ne tenu ĉiujn XML-elementojn
     * samtempe en memoro. La konvertado de ĉiu ero restas komuna kun la DOM-vojo.
     * La element-elekto uzas [Element.normalName] por kongrui kun `doc.select("item, entry")`.
     * Cedo okazas po `item`/`entry`; unuopa tre granda ero povas ankoraŭ bloki la fadenon.
     */
    internal suspend fun parsuArkivon(
        fluoTeksto: String,
        kanalo: Kanalo,
        uzuFluanParsadon: Boolean = fluoTeksto.length > ARKIVA_FLUA_PARSADO_LIMO_SIGNOJ,
    ): List<Elsendo> {
        if (!uzuFluanParsadon) {
            return parsuĜenerala(Ksoup.parseXml(fluoTeksto, ""), kanalo, deArkivo = true)
        }

        logd("RssParsilo", "${kanalo.slug}: uzas fluan arkiv-parsilon")
        val rezulto = mutableListOf<Elsendo>()
        val fluaParsilo = StreamParser(Parser.xmlParser()).parse(fluoTeksto, "")
        try {
            for (ero in fluaParsilo.stream()) {
                val nomo = ero.normalName()
                if (nomo != "item" && nomo != "entry") continue
                parsuEroĜenerala(ero, kanalo, deArkivo = true)?.let(rezulto::add)
                ero.remove()
                yield()
            }
        } finally {
            fluaParsilo.close()
        }
        return rezulto
    }

    private fun parsuĜenerala(doc: Document, kanalo: Kanalo, deArkivo: Boolean): List<Elsendo> =
        doc.select("item, entry").mapNotNull { ero -> parsuEroĜenerala(ero, kanalo, deArkivo) }

    private fun parsuEroĜenerala(ero: Element, kanalo: Kanalo, deArkivo: Boolean): Elsendo? {
        val titolo = ero.selectFirst("title")?.text() ?: ""
        val priskriboKruda = ero.selectFirst("content|encoded")?.text()
            ?: ero.selectFirst("description")?.text()
            ?: ero.selectFirst("itunes|summary")?.text()
            ?: ""

        val pubDate = ero.selectFirst("pubDate")?.text()
            ?: ero.selectFirst("published")?.text()
            ?: ""
        val dato = normigiDaton(pubDate) ?: return null

        // Fluo: enclosure (RSS) aŭ <link rel="enclosure"> (Atom) aŭ <audio><source>
        // Preferu enclosure kun type="audio/…" (regulo P6.1.4); iuj fluoj metas bildon unue (PR #91)
        var fluo = ero.selectFirst("enclosure[type^=audio]")?.attr("url")
            ?: ero.selectFirst("enclosure")?.attr("url")
            ?: ""
        if (fluo.isEmpty()) {
            fluo = ero.selectFirst("link[rel=enclosure]")?.attr("href") ?: ""
        }
        if (fluo.isEmpty()) {
            // Regulo P6.1.4: la sono povas esti ene de la priskribo-HTML (CDATA/eskapita) —
            // serĉu en la HTML-enhavo, ne en la XML-dokumento (PR #91)
            fluo = Ksoup.parse(priskriboKruda).selectFirst("audio source")?.attr("src") ?: ""
        }
        // Kelkaj fluoj (ekz. malnovaj afiŝoj de pola-retradio.org) uzas relativajn
        // enclosure-URL-ojn (`/wp-content/...`) — solvu ilin kontraŭ la originon de la
        // kanala fluo, alie saniguRetUrlon rifuzus ilin (2026-12-01).
        fluo = solvuRelativan(fluo, kanalo)
        if (fluo.isEmpty()) return null
        // Nur http(s) permesataj — file://, content://, javascript:// ktp. el nefidinda RSS ne (PR #89)
        fluo = saniguRetUrlon(fluo) ?: return null
        // Saltu video-gastigantojn, kiujn ni ne povas ludi (PR #91)
        if (estasSaltitaGastiganto(fluo)) return null

        if (kanalo.slug == "kernpunkto" && fluo.startsWith("http://")) {
            fluo = "https://" + fluo.removePrefix("http://")
        }

        val daŭro = leguDaŭron(ero.selectFirst("itunes|duration")?.text())
        // Regulo P6.6: kanal-specifaj purigaj modeloj (reklamoj, enkonstruitaj ludiloj)
        val priskriboPurigita = puriguPerModeloj(priskriboKruda, kanalo)
        // Bildeto: el <itunes:image>, aŭ el la unua bildo de la priskribo-HTML
        // (la HTML mem restas netuŝita — la detala ekrano deduobligas)
        val bildoUrl = saniguRetUrlon(
            solvuRelativan(
                ero.selectFirst("itunes|image")?.attr("href")
                    ?: ero.selectFirst("image url")?.text()
                    ?: "", kanalo
            ).ifEmpty { null }
        ) ?: elektuBildeton(priskriboPurigita)
        val retpaĝoUrl = saniguRetUrlon(
            solvuRelativan(
                ero.selectFirst("link")?.text()?.ifEmpty { null }
                    ?: ero.selectFirst("link")?.attr("href")
                    ?: "", kanalo
            ).ifEmpty { null }
        )

        // Malnovaj afiŝoj sen priskribo derivus malplenan titolon — tiam rezervo
        // al la originala <title> (2026-12-20: 53 malnovaj 3ZZZ-elsendoj en la plena arkivo).
        val finaTitolo = if (kanalo.ignoruTitolon) derivuTitolon(priskriboPurigita).ifEmpty { titolo } else titolo

        // ID laŭ la dokumentita konvencio (docs/nova/04, "ID-konvencioj"):
        // la guid senŝanĝa se ĝi jam komencas per "<slug>:" (ĉiam por deArkivo —
        // la arkiva servilo skribas la jam finan ID-on kiel guid kaj re-prefiksigo
        // kreskus la ID-on ĉiun rondiron, rompante la inkrementan kunfandon)
        val guid = ero.selectFirst("guid")?.text() ?: ero.selectFirst("id")?.text()
        val id = konstruuId(kanalo, guid, dato, deArkivo)

        return Elsendo(
            id = id,
            kanaloSlug = kanalo.slug,
            kanaloNomo = kanalo.nomo,
            titolo = finaTitolo,
            priskribo = puriguHtml(priskriboPurigita),
            priskriboHtml = puriguHtmlKunEtikedojn(priskriboPurigita),
            bildoUrl = bildoUrl,
            dato = dato,
            daŭro = daŭro,
            fluo = fluo,
            retpaĝoUrl = retpaĝoUrl,
        )
    }

    // === Regulo P6.2 — Varsovia Vento ===

    private fun parsuVarsoviaVento(doc: Document, kanalo: Kanalo): List<Elsendo> {
        val rezulto = mutableListOf<Elsendo>()
        for (ero in doc.select("item, entry")) {
            val titolo = ero.selectFirst("title")?.text() ?: ""
            val pubDate = ero.selectFirst("pubDate")?.text()
                ?: ero.selectFirst("published")?.text() ?: ""
            val dato = normigiDaton(pubDate) ?: continue

            // La <audio>-elementoj estas ene de HTML-CDATA en <content:encoded>.
            // html() redonas la CDATA-markon (<![CDATA[...]]>) — uzu text() por
            // akiri la malkoditan HTML-enhavon.
            val htmlEnhavo = ero.getElementsByTag("content:encoded").firstOrNull()?.text()
                ?: ero.getElementsByTag("description").firstOrNull()?.text()
                ?: ""
            val htmlDoc = Ksoup.parse(htmlEnhavo)
            val audioj = htmlDoc.select("audio source")
            if (audioj.isEmpty()) continue

            // Regulo P6.6: la <audio>-ludiloj kaj reklamaj alineoj estas purigataj el la
            // PRISKRIBO — sed la fluo-ekstraktado supre uzas la KRUDAN enhavon (PR #91)
            val purigitaEnhavo = puriguPerModeloj(htmlEnhavo, kanalo)
            // Bildeto: la unua bildo supre de la enhavo (Varsovia Vento ne havas
            // <itunes:image>-ajn erojn) — la bildo restas en la HTML (ĝi apartenas
            // al sia priskriba teksto; la detala ekrano deduobligas)
            val bildoUrl = elektuBildeton(purigitaEnhavo)

            for ((i, source) in audioj.withIndex()) {
                val fluo = saniguRetUrlon(source.attr("src")) ?: continue
                rezulto.add(Elsendo(
                    id = "${kanalo.slug}:$dato:${i + 1}",
                    kanaloSlug = kanalo.slug,
                    kanaloNomo = kanalo.nomo,
                    titolo = "$titolo ${i + 1}a parto",
                    priskribo = puriguHtml(purigitaEnhavo),
                    priskriboHtml = puriguHtmlKunEtikedojn(purigitaEnhavo),
                    bildoUrl = bildoUrl,
                    dato = dato,
                    fluo = fluo,
                ))
            }
        }
        return rezulto
    }

    // === Regulo P6.3 — Peranto (Esperanta Retradio) ===

    /** Interrezulto de unu Peranto-ero dum la dufaza parsado. */
    private data class PerantoEro(
        val dato: String,
        val guid: String?,
        val titolo: String,
        val priskribo: String,
        val priskriboHtml: String,
        val bildoUrl: String?,
        val retpaĝoUrl: String?,
        /** Identigilo de archive.org-arkivaĵo, aŭ null se la fluo venas de alia gastiganto */
        val arkivaIdentigilo: String?,
        /** Fluvo-URL; por archive.org unue nur divenita, korektata en paŝo 2 */
        val fluo: String,
    )

    private suspend fun parsuPeranto(doc: Document, kanalo: Kanalo, httpKliento: suspend (String) -> String): List<Elsendo> {
        val malplenajDatoj = setOf("2019-11-08", "2019-09-29")

        // Paŝo 1: kolektu la erojn. Por archive.org la MP3-dosiernomo estas nur
        // divenita (identigilo + ".mp3") — la vera nomo estas demandata en paŝo 2.
        val eroj = doc.select("entry").mapNotNull { ero ->
            val published = ero.selectFirst("published")?.text() ?: return@mapNotNull null
            val dato = published.substringBefore("T").takeIf { it.length >= 10 } ?: return@mapNotNull null

            // Saltu konatajn malplenajn datojn
            if (dato in malplenajDatoj) return@mapNotNull null

            // La enhavo estas HTML-eskapita en <content type='html'>
            val htmlEsprimite = ero.selectFirst("content")?.text() ?: ""
            // Malkodu HTML-entitojn
            val htmlDoc = Ksoup.parse(htmlEsprimite)

            // Bildeto: la unua taŭga <img> de la enhavo — la bildo restas en la
            // priskribo-HTML (la detala ekrano deduobligas per kanal-emblemo)
            val bildoUrl = elektuBildeton(htmlEsprimite)

            // Forigu <img>, <iframe>, <div class="separator"> el priskribo
            htmlDoc.select("img").remove()
            htmlDoc.select("iframe").remove()
            htmlDoc.select("div.separator").remove()
            val priskribo = htmlDoc.text()

            // Trovu la unuan <iframe src>
            val iframeSrc = Ksoup.parse(htmlEsprimite).selectFirst("iframe")?.attr("src") ?: ""

            var arkivaIdentigilo: String? = null
            val fluo = when {
                // archive.org/embed/<nomo> → archive.org/download/<nomo>/<nomo>.mp3 (divenite)
                iframeSrc.contains("archive.org/embed/") -> {
                    val nomo = iframeSrc.substringAfter("archive.org/embed/").substringBefore("?").trimEnd('/')
                    // Korekto: orkestro_sklavidojj → orkestro_sklavidoj
                    val korektitaNomo = if (nomo == "orkestro_sklavidojj") "orkestro_sklavidoj" else nomo
                    arkivaIdentigilo = korektitaNomo
                    "https://archive.org/download/$korektitaNomo/$korektitaNomo.mp3"
                }
                // drive.google.com/file/d/<ID>/... → drive.google.com/u/1/uc?id=<ID>&export=download
                iframeSrc.contains("drive.google.com/file/d/") -> {
                    val id = iframeSrc.substringAfter("/file/d/").substringBefore("/")
                    "https://drive.google.com/u/1/uc?id=$id&export=download"
                }
                // Neniu iframe aŭ nesubtenata gastiganto → saltu (regulo P6.3: la komuna
                // salto-listo anstataŭas la iamajn unuopajn kontrolaĵojn, (PR #91))
                iframeSrc.isEmpty() -> return@mapNotNull null
                estasSaltitaGastiganto(iframeSrc) -> return@mapNotNull null
                else -> return@mapNotNull null
            }

            PerantoEro(
                dato = dato,
                guid = ero.selectFirst("id")?.text(),
                titolo = ero.selectFirst("title")?.text() ?: "",
                priskribo = priskribo,
                priskriboHtml = puriguHtmlKunEtikedojn(htmlEsprimite),
                bildoUrl = bildoUrl,
                retpaĝoUrl = saniguRetUrlon(ero.selectFirst("link[rel=alternate]")?.attr("href")),
                arkivaIdentigilo = arkivaIdentigilo,
                fluo = fluo,
            )
        }

        // Paŝo 2: demandu archive.org pri la veraj MP3-dosiernomoj (paralele, unufoje po
        // identigilo). La dosiernomo ne ĉiam egalas al la identigilo: ekz. `malapero-benda-3`
        // enhavas `Malapero_Benda3.mp3` — la divenita URL tiam redonus HTTP 404.
        // Limigu la paralelecon (Semaphore 8): centoj da samtempaj petoj al archive.org
        // ricevus 429/timumejon (PR #91).
        val identigiloj = eroj.mapNotNull { it.arkivaIdentigilo }.distinct()
        val semaforo = Semaphore(PARALELA_PETO_LIMIGO)
        val dosiernomoj: Map<String, String> = if (identigiloj.isEmpty()) emptyMap() else coroutineScope {
            identigiloj.map { id ->
                async { semaforo.withPermit { id to trovuArchiveOrgMp3Dosiernomon(id, httpKliento) } }
            }.awaitAll().toMap()
        }

        // Paŝo 3: konstruu la elsendojn kun la korektitaj fluo-URL-oj
        return eroj.map { ero ->
            val fluo = if (ero.arkivaIdentigilo != null) {
                val dosiernomo = dosiernomoj[ero.arkivaIdentigilo] ?: "${ero.arkivaIdentigilo}.mp3"
                "https://archive.org/download/${ero.arkivaIdentigilo}/${dosiernomo.encodeURLPathPart()}"
            } else ero.fluo
            val id = konstruuId(kanalo, ero.guid, ero.dato)

            Elsendo(
                id = id,
                kanaloSlug = kanalo.slug,
                kanaloNomo = kanalo.nomo,
                titolo = if (kanalo.ignoruTitolon) puriguHtml(ero.priskribo).take(200) else ero.titolo,
                priskribo = ero.priskribo,
                priskriboHtml = ero.priskriboHtml,
                bildoUrl = ero.bildoUrl,
                dato = ero.dato,
                fluo = fluo,
                retpaĝoUrl = ero.retpaĝoUrl,
            )
        }
    }

    /**
     * Trovas la veran MP3-dosiernomon ene de archive.org-arkivaĵo per la API de metadatumoj
     * (https://archive.org/metadata/&lt;identigilo&gt;). Se la metadatumoj ne estas
     * haveblaj (ekz. sen rete), retrofalas al la divenita nomo `<identigilo>.mp3`.
     */
    private suspend fun trovuArchiveOrgMp3Dosiernomon(identigilo: String, httpKliento: suspend (String) -> String): String {
        archiveOrgKaŝo?.leguDosiernomon(identigilo)?.let { return it }
        val divenita = "$identigilo.mp3"
        return try {
            // Limigu la peton pri metadatumoj: ĝi estas aldonaĵo al la RSS-parsado kaj ne
            // devas bloki ĝin longe (ekz. eksterrete, kiam nur retrofalas al la diveno).
            // Kun la sama kaŝo ĝi sukcesos poste.
            val teksto = withTimeoutOrNull(METADATUMOJ_LIMTEMPO_MS) {
                httpKliento("https://archive.org/metadata/$identigilo")
            }
            if (teksto == null) {
                logw("RssParsilo", "archive.org/$identigilo: peto pri metadatumoj translimis — uzas divenitan nomon $divenita")
                return divenita
            }
            val dosiernomo = eltiruMp3DosiernomonElMetadatumoj(teksto)
            if (dosiernomo == null) {
                logw("RssParsilo", "archive.org/$identigilo: neniu MP3 en la metadatumoj — uzas divenitan nomon $divenita")
                return divenita
            }
            logd("RssParsilo", "archive.org/$identigilo: vera MP3-dosiernomo estas $dosiernomo")
            archiveOrgKaŝo?.konservuDosiernomon(identigilo, dosiernomo)
            dosiernomo
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Throwable, ne Exception: la Js-motoro ĵetas kotlin.Error ĉe CORS/reteraroj.
            // Unu arkivaĵo ne devas panei la tutan kanal-fluon (regulo A4).
            logw("RssParsilo", "archive.org/$identigilo: peto pri metadatumoj malsukcesa — uzas divenitan nomon $divenita", e)
            divenita
        }
    }

    /** Elektas la unuan originalan MP3-dosieron el la metadatumoj-JSON de archive.org. */
    private fun eltiruMp3DosiernomonElMetadatumoj(teksto: String): String? {
        if (teksto.isBlank()) return null
        return try {
            val dosieroj = Json.parseToJsonElement(teksto).jsonObject["files"]?.jsonArray ?: return null
            var unuaMp3: String? = null
            for (dosiero in dosieroj) {
                val obj = dosiero.jsonObject
                val nomo = obj["name"]?.jsonPrimitive?.contentOrNull ?: continue
                if (!nomo.endsWith(".mp3", ignoreCase = true)) continue
                // Preferu originalan dosieron; derivaj (bildoj, spektrogramoj) ne taŭgas
                if (obj["source"]?.jsonPrimitive?.contentOrNull == "original") return nomo
                if (unuaMp3 == null) unuaMp3 = nomo
            }
            unuaMp3
        } catch (e: Exception) {
            loge("RssParsilo", "archive.org: malsukcesis analizi la metadatumoj-JSON", e)
            null
        }
    }

    // === Regulo P6.4 — Vinilkosmo ===

    private fun parsuVinilkosmo(doc: Document, kanalo: Kanalo): List<Elsendo> =
        doc.select("entry").mapNotNull { ero ->
            val published = ero.selectFirst("published")?.text() ?: return@mapNotNull null
            val dato = published.substringBefore("T").takeIf { it.length >= 10 } ?: return@mapNotNull null

            val fluo = saniguRetUrlon(ero.selectFirst("link[rel=enclosure][type=audio/mpeg]")?.attr("href"))
                ?: return@mapNotNull null
            val retpaĝoUrl = saniguRetUrlon(ero.selectFirst("link[type=text/html]")?.attr("href"))
            val priskriboKruda = ero.selectFirst("content")?.text() ?: ""
            // Regulo P6.6: forigu la "<p class='who'>VINILKOSMO … has posted:</p>"-alineon (PR #91)
            val priskriboPurigita = puriguPerModeloj(priskriboKruda, kanalo)
            // Bildeto el <link type="image/jpeg">; se neniu, el la enhavo-HTML
            val bildoUrl = saniguRetUrlon(ero.selectFirst("link[type=image/jpeg]")?.attr("href"))
                ?: elektuBildeton(priskriboPurigita)
            val id = "vk:${published.substringBefore("+").substringBefore("Z")}"

            Elsendo(
                id = id,
                kanaloSlug = kanalo.slug,
                kanaloNomo = kanalo.nomo,
                // La titolo venas el <title> de la ero — derivado el la enhavo produktis
                // "VINILKOSMO … has posted: …" (regreso kontraŭ la malnova apo, (PR #91))
                titolo = if (kanalo.ignoruTitolon) {
                    puriguHtml(priskriboPurigita).take(200).trim()
                } else {
                    ero.selectFirst("title")?.text()?.trim() ?: ""
                },
                priskribo = puriguHtml(priskriboPurigita),
                priskriboHtml = puriguHtmlKunEtikedojn(priskriboPurigita),
                bildoUrl = bildoUrl,
                dato = dato,
                fluo = fluo,
                retpaĝoUrl = retpaĝoUrl,
            )
        }

    // === Helpiloj ===

    /**
     * Konstruas la elsendo-ID-on laŭ la dokumentita konvencio (docs/nova/04, "ID-konvencioj";
     * G16-riparo):
     * - la guid senŝanĝa, se ĝi jam komencas per "<kanalSlug>:" — aŭ ĉiam por `deArkivo`
     *   (la arkiva servilo skribas la jam finan ID-on kiel guid; re-prefiksigo kreskus
     *   la ID-on ĉiun rondiron kaj rompus la inkrementan kunfandon de docs/nova/06);
     * - alie "<kanalSlug>:<guid>" (precize unu prefikso);
     * - sen guid: "<kanalSlug>:<dato>" (kiel la malnova RomePodcastParser.parseAndre).
     *
     * La ID ŝlosas uzantdatumojn (elŝutoj, ludpozicioj, plejŝatataj) kaj devas esti
     * STABILA: dufoja parsado de la sama fluo redonas la saman ID-on.
     */
    fun konstruuId(kanalo: Kanalo, guid: String?, dato: String, deArkivo: Boolean = false): String {
        if (guid != null) {
            return when {
                deArkivo -> guid
                guid.startsWith("${kanalo.slug}:") -> guid
                else -> "${kanalo.slug}:$guid"
            }
        }
        return "${kanalo.slug}:$dato"
    }

    /**
     * Validigas URL-on el nefidinda RSS-enhavo: nur `http://`/`https://` permesataj.
     *
     * Defendo kontraŭ skemoj kiel `file://`, `content://`, `javascript:`, `intent://`:
     * ExoPlayer/Coil denaske scipovas malfermi `file://` kaj `content://` — malica aŭ
     * difektita fluo devas ne igi nin ludi/montri lokan enhavon (PR #89).
     *
     * @return la URL sen ĉirkaŭaj spacetoj, aŭ null se la skemo ne estas permesata
     */
    /** Solvas relativan URL-on (`/wp-content/...` aŭ `//gastiganto/...`) kontraŭ la originon
     *  de la kanala fluo (`podkastaRssUrl`); absolutaj kaj aliaj URL-oj redoniĝas netuŝitaj. */
    private fun solvuRelativan(url: String, kanalo: Kanalo): String {
        if (url.isEmpty() || (!url.startsWith("/") && !url.startsWith("//"))) return url
        val bazo = kanalo.podkastaRssUrl ?: return url
        if (url.startsWith("//")) {
            val skemo = bazo.substringBefore(':').ifEmpty { "https" }
            return "$skemo:$url"
        }
        // Origino = ĝis la unua `/`, `?` aŭ `#` — demando-parametroj kiel
        // `https://ekzemplo.org?feed=rss2` ne apartenas al la origino; la skemo estas
        // usklec-neŭtrala (ankaŭ `HTTPS://…`) (2026-12-04, trovoj en la PR-recenzado #231)
        val origino = originoDe(bazo) ?: return url
        return origino + url
    }

    fun saniguRetUrlon(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val pura = url.trim()
        val malalta = pura.lowercase()
        return if (malalta.startsWith("http://") || malalta.startsWith("https://")) pura else null
    }

    fun normigiDaton(datStr: String?): String? {
        if (datStr.isNullOrBlank()) return null
        // Simpla dato sen tempo: "2024-01-05" ((PR #95) — antaŭe la tuta ero estis forĵetita)
        if (datStr.trim().matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return datStr.trim()
        if (datStr.contains("T")) {
            val dato = datStr.substringBefore("T")
            if (dato.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return dato
        }
        val korektita = datStr.replace(Regex("(\\+\\d{2}):(\\d{2})$"), "$1$2")
        // Malgrandaj ŝlosiloj: kelkaj fluoj (ankaŭ nia arkiva servilo iam) skribas la
        // monaton per grandaj literoj ("18 NOV 2026") — la serĉo do estas usklec-sensiva
        val monatoj = mapOf(
            "jan" to "01", "feb" to "02", "mar" to "03", "apr" to "04",
            "may" to "05", "jun" to "06", "jul" to "07", "aug" to "08",
            "sep" to "09", "oct" to "10", "nov" to "11", "dec" to "12"
        )
        // \w{3,4}: ankaŭ 4-literaj monataj mallongigoj kiel "Sept" (PR #95)
        val m = Regex("(\\d{1,2})\\s+(\\w{3,4})\\s+(\\d{4})").find(korektita) ?: return null
        val tago = m.groupValues[1].padStart(2, '0')
        val monato = monatoj[m.groupValues[2].take(3).lowercase()] ?: return null
        return "${m.groupValues[3]}-$monato-$tago"
    }

    fun leguDaŭron(teksto: String?): Long? {
        if (teksto.isNullOrBlank()) return null
        // substringBefore('.'): "00:51:17.47" — frakciaj sekundoj (PR #95)
        val partoj = teksto.trim().split(":").map { it.substringBefore('.') }
        return when (partoj.size) {
            1 -> partoj[0].toLongOrNull()
            2 -> (partoj[0].toLongOrNull() ?: return null) * 60 + (partoj[1].toLongOrNull() ?: return null)
            3 -> (partoj[0].toLongOrNull() ?: return null) * 3600 + (partoj[1].toLongOrNull() ?: return null) * 60 + (partoj[2].toLongOrNull() ?: return null)
            else -> null
        }
    }

    private fun derivuTitolon(priskribo: String): String {
        val pura = puriguHtml(priskribo).replace("\n", " ").trim()
        return if (pura.length > 200) pura.take(200) else pura
    }

    fun puriguHtml(html: String): String {
        val teksto = Ksoup.parse(html).text()
        // Se la rezulto ankoraŭ enhavas HTML-etikedojn (duoble-eskapita enhavo),
        // reprovu unu fojon
        return if (teksto.contains('<') && teksto.contains('>'))
            Ksoup.parse(teksto).text()
        else teksto
    }

    fun puriguHtmlKunEtikedojn(html: String): String {
        val doc = Ksoup.parse(html)
        // Forigu danĝerajn etikedojn
        doc.select("script, style, iframe, object, embed, form, input, button, meta, link").remove()
        // Forigu danĝerajn atributojn (event-handlers, javascript:-ligiloj).
        // BLANKA LISTO por href/src: nur http(s), mailto, #-ankroj kaj /-relativaj vojoj
        // permesataj — `intent://`, `data:`, `file://` kaj obfuskigita `java\tscript:`
        // (usklec-miksita) tiel ne trafluas (PR #89).
        for (el in doc.select("*")) {
            for (attr in el.attributes().asList()) {
                val ŝlosilo = attr.key.lowercase()
                val valoro = attr.value.trim()
                val malalta = valoro.lowercase()
                val danxeraAtributo = ŝlosilo.startsWith("on") ||
                    malalta.startsWith("javascript:") ||
                    malalta.startsWith("data:") ||
                    ((ŝlosilo == "href" || ŝlosilo == "src") && !(
                        malalta.startsWith("http://") || malalta.startsWith("https://") ||
                        malalta.startsWith("mailto:") || valoro.startsWith("#") || valoro.startsWith("/")
                    ))
                if (danxeraAtributo) {
                    el.removeAttr(attr.key)
                }
            }
        }
        return doc.body().html()
    }

    /**
     * Analizas RSS/Atom-fluon por la uzanto-aldono de propra fonto (la
     * fonto-redaktilo): legas la kanalajn metadatumojn (titolo, priskribo,
     * emblemo, retejo, retpoŝto — kiel proponoj por la redakteblaj kampoj) kaj
     * parsas la elsendojn per la ĝenerala parsilo, por montri kiom da ludeblaj
     * elsendoj la fluo entute havas.
     *
     * @param rssUrl la URL de la fluo — uzata por solvi relativajn URL-ojn en la fluo
     * @throws IllegalArgumentException se la teksto ne aspektas kiel RSS/Atom-fluo
     *   (ekz. HTML-erarpaĝo de la servilo kun HTTP 200)
     */
    suspend fun analizuFluon(fluoTeksto: String, rssUrl: String): FontoAnalizo {
        val doc = Ksoup.parseXml(fluoTeksto, "")
        // Kontrolu la RADIKAN elementon — ne subĉenon: „<rss“ en komento aŭ teksto
        // de HTML-paĝo ne sufiĉas (CodeRabbit-trovo en PR #239)
        val radiko = doc.children().firstOrNull { el ->
            val nomo = el.tagName().lowercase()
            nomo == "rss" || nomo == "feed" || nomo == "rdf" || nomo.endsWith(":rdf")
        }
        require(radiko != null) { "La respondo ne estas RSS/Atom-fluo" }
        // RSS: <rss><channel>…; Atom: <feed>… (la radiko mem estas la "kanalo")
        val bazo = doc.selectFirst("channel") ?: doc.selectFirst("feed") ?: doc
        // Nur REKTAJ infanoj de la kanala nivelo — selectFirst trovas ankaŭ ene de
        // <item>/<entry>, do kanalo sen propra priskribo/emblemo ne rajtas preni
        // la unuan elsendan (CodeRabbit-trovo en PR #239)
        fun infano(nomo: String): Element? =
            bazo.children().firstOrNull { it.tagName().equals(nomo, ignoreCase = true) }
        val titolo = infano("title")?.text()?.trim()?.ifEmpty { null }
        val priskriboKruda = infano("description")?.text()
            ?: infano("subtitle")?.text()
            ?: infano("itunes:summary")?.text()
            ?: ""
        // Plata teksto, blankaj signoj anstataŭigitaj per unu spaco, iom limigita (por la 2-linia listo-vido)
        val priskribo = puriguHtml(priskriboKruda).replace(Regex("\\s+"), " ").trim().take(400).ifEmpty { null }
        // Ligilo: RSS havas unu <link> kun teksto; Atom povas havi plurajn
        // <link href rel> — elektu rel="alternate" (aŭ sen rel), ne rel="self"
        val ligiloj = bazo.children().filter { it.tagName().equals("link", ignoreCase = true) }
        val linkEl = ligiloj.firstOrNull { it.attr("rel").equals("alternate", ignoreCase = true) }
            ?: ligiloj.firstOrNull { it.attr("rel").isBlank() }
            ?: ligiloj.firstOrNull()
        val linkTeksto = linkEl?.text()?.trim()
        val retejo = saniguRetUrlon(if (linkTeksto.isNullOrEmpty()) linkEl?.attr("href")?.trim() else linkTeksto)
        val emblemo = saniguRetUrlon(infano("image")?.selectFirst("url")?.text()?.trim())
            ?: saniguRetUrlon(infano("itunes:image")?.attr("href")?.trim())
            ?: saniguRetUrlon(infano("logo")?.text()?.trim())
            ?: saniguRetUrlon(infano("icon")?.text()?.trim())
        val retpoŝto = infano("itunes:owner")?.selectFirst("itunes|email")?.text()?.trim()?.ifEmpty { null }
            ?: infano("itunes:email")?.text()?.trim()?.ifEmpty { null }
            ?: infano("managingEditor")?.text()?.trim()?.substringBefore(' ')?.takeIf { it.contains('@') }
        // La elsendoj per la ĝenerala parsilo; provizora kanalo kun la RSS-URL
        // (por solvuRelativan) kaj slug, kiu ne trafas specialajn parsilojn
        val provizora = Kanalo(slug = "fonto-analizo", nomo = titolo ?: "fonto", podkastaRssUrl = rssUrl)
        val elsendoj = parsuRss(fluoTeksto, provizora, deArkivo = false, httpKliento = { "" })
        return FontoAnalizo(
            titolo = titolo,
            priskribo = priskribo,
            emblemoUrl = emblemo,
            retejoUrl = retejo,
            retpoŝto = retpoŝto,
            elsendoj = elsendoj,
        )
    }
}

/**
 * Analizo de RSS/Atom-fluo por la uzanto-aldono de propra fonto: la kanalaj
 * metadatumoj (kiel proponoj por la redakteblaj kampoj de la redaktilo) kaj la
 * jam parsitaj elsendoj (por montri, kiom da ludeblaj elsendoj la fluo havas).
 */
data class FontoAnalizo(
    val titolo: String?,
    val priskribo: String?,
    val emblemoUrl: String?,
    val retejoUrl: String?,
    val retpoŝto: String?,
    val elsendoj: List<Elsendo>,
) {
    /** La plej freŝa elsendo de la fluo (laŭ dato) — por la info-linio de la redaktilo. */
    val lastaElsendo: Elsendo? get() = elsendoj.maxByOrNull { it.dato }
}
