package dk.nordfalk.esperanto.server

import dk.nordfalk.esperanto.data.config.KanalAgordoLeganto
import dk.nordfalk.esperanto.logd
import dk.nordfalk.esperanto.logw
import dk.nordfalk.esperanto.data.config.alKanalo
import dk.nordfalk.esperanto.data.parser.HtmlFontoParsilo
import dk.nordfalk.esperanto.data.parser.RssParsilo
import dk.nordfalk.esperanto.data.parser.analizuRezumon
import dk.nordfalk.esperanto.data.parser.kuniguPriskribonKunRezumo
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import dk.nordfalk.esperanto.data.repository.RespondoTroGrandaException
import io.ktor.client.request.get
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.readAvailable
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Arkiv-konstruilo (fazo 1): ruliĝas regule (cron/systemd), elŝutas la podkastajn
 * fluojn, poste parsas ilin per la SAMA RssParsilo kiel la apo (unu loko por la
 * parsreguloj, regulo A2), riĉigas erojn sen priskribo per rezumo el kaŝita
 * transskribo (STT-kaŝo en server/data/privata/transkriptoj/ (privata, ne publikigita) kaj skribas la riĉigitajn
 * RSS-dosierojn sur disko: server/data/publika/kanaloj/<slug>.xml
 *
 * Uzo:
 *   ./gradlew :server:arkivKonstruilo                      — ĉiuj kanaloj
 *   ./gradlew :server:arkivKonstruilo --args="radiovatikana" — nur unu kanalo
 *   ./gradlew :server:arkivKonstruilo --args="--kaŝo radiovatikana" — el kaŝo (sen reto)
 */
/** Regex por elĉerpi la guid-ojn el kruda RSS (kun opcia CDATA). */
private val GUID_REGEX = Regex("<guid>(?:<!\\[CDATA\\[)?([^<\\]]+)")

object ArkivKonstruilo {

    private val RADIKO = File("server/data")
    private val PUBLIKA = File(RADIKO, "publika")
    private val PRIVATA = File(RADIKO, "privata")
    private val KONFIGO = File("shared/src/commonMain/resources/esperantoradio_konfiguro.json")
    // Sufiĉas por la arkivo: krome la konstruilo ĉesas frue kiam ĝi atingas la plej
    // novan elsendon jam en la arkivo (vidu kolektuElsendojn) — pli grandaj fluoj nur
    // ŝarĝus la dosierojn (kaj la app-klientojn) sen nova enhavo.
    private const val MAKS_PAĜOJ = 10
    // HTML-fontoj (mediatheko sen RSS, ekz. radiofrei): pli da paĝoj kaj eroj ol RSS
    private const val MAKS_HTML_PAĜOJ = 30
    private const val MAKS_HTML_EROJ = 300
    // La publika arkiva fluo kanaloj/<slug>.xml limiĝas al la 100 plej novaj elsendoj
    // — konstanto por ĈIUJ kanaloj (2026-12-03: pli malpeza elŝuto/parsado en la apo).
    // Se la kolektita listo estas pli longa, la plena listo skribiĝas al <slug>_plena.xml.
    private const val MAKS_ELSENDOJ_EN_ARKIVO = 100
    // Spegulata bildo (kanal-emblemo aŭ elsenda bildeto): sufiĉe por kovrilo aŭ
    // kontribuaĵo-foto, tro por erarpaĝo aŭ kaŝvestitaĵo (C56 — la bildoj estas
    // servataj samdevene por la retversio). La legado ĉesas fluante ĉe transpaso
    // (vidu leguBitokojnLimigite) — neniam senlima enmemorigo de la korpo.
    private const val MAKS_BILDA_GRANDECO_BITOKOJ = 5L * 1024 * 1024

    private val rezumMotoro: RezumMotoro = EkstraktaRezumMotoro()

    /**
     * Kliento por BILDO-elŝutoj (emblemoj kaj elsendlaj bildetoj):
     * - SENVOLA — alidirektoj (3xx) estas „nenormalaj" kaj rifuzataj
     *   (posedanto-decido 2026-11-25);
     * - OkHttp-motoro kun [Emblemoj.SekuraBildaDns]: la konekto povas atingi NUR
     *   publikajn adresojn — la DNS-rebinding-fenestro (CWE-918) estas fermita
     *   konstruite, sen propra TLS-kodo (SNI-kapo kaj atestokontrolo restas de
     *   OkHttp laŭ la originala gastiganto-nomo).
     */
    private val bildaHttp: HttpClient = HttpClient(OkHttp) {
        followRedirects = false
        engine {
            // config-locale ricevas la OkHttpClient.Builder kiel this
            config {
                dns(Emblemoj.SekuraBildaDns)
                // NENIU prokurilo: kun HTTP-prokurilo OkHttp solvas la prokurilon
                // per la Dns-hoko kaj la prokurilo mem solvas la celon — la
                // valida rezolvo tiel ne plu kontrolias la vojon al la celo.
                proxy(java.net.Proxy.NO_PROXY)
            }
        }
    }

    /**
     * Priskriboj ĝis tiu longo ricevas AI-rezumon (aldonatan sub la originalo);
     * pli longaj priskriboj estas jam sufiĉe informaj kaj restas senŝanĝaj
     * (decido de la posedanto, 2026-11-25 — la limo konserveme super la analizo,
     * kie la originaj priskriboj ekportas aŭtorojn, gastojn kaj ligilojn).
     */
    private const val AI_PRISKRIBO_JE_LONGO_MALPLI_OL = 150

    /**
     * Rezulto de elŝutuEmblemojn: la URL-mapigo por la resskribo plus la nova
     * dosiernomo po kanalo-slug. La purigado de arkaikaj speguloj bezonas ĝin
     * (ĝi okazas POSTE, en la ĉefa ciklo — vidu puriguArkaikajnEmblemojn).
     */
    private data class EmblemaRezulto(
        val mapigo: Map<String, String>,
        val novaNomoLaŭSlug: Map<String, String>,
    )

    @JvmStatic
    fun main(args: Array<String>) {
        val nurTiuj = args.filter { !it.startsWith("--") }.toSet()
        val uzuKaŝon = "--kaŝo" in args

        val agordo = KanalAgordoLeganto().legu(KONFIGO.readText())
        val ĉiujKanaloj = agordo.kanaloj.map { it.alKanalo() }
        val kanaloj = ĉiujKanaloj
            .filter { it.havasPodkastojn }
            .filter { nurTiuj.isEmpty() || it.slug in nurTiuj }

        println("Arkiv-konstruilo: ${kanaloj.size} podkastaj kanaloj (${Instant.now()})")

        // La kromprogramo HttpTimeout DEVAS esti instalita en la kliento: sen ĝi la
        // per-request-a `timeout {}`-agordo malsupre estas ignorata kaj pendanta paĝo
        // blokus la konstruilon por ĉiam (2026-12-04: pr9 pendis 1 h — la retejo akceptis
        // la konekton sed neniam respondis).
        val http = HttpClient(CIO) {
            install(HttpTimeout)
        }
        val parsilo = RssParsilo()
        var stato = StatoLeganto.legu(File(PRIVATA, "stato.json"))
        val novajStatoj = stato.kanaloj.toMutableMap()

        // FAROTA C56: spegulu la emblemojn al publika/bildoj/ kaj resskribu iliajn URL-ojn
        // en la publikigota konfiguro (kaj en la fluoj) al la arkivaj URL-oj — la
        // retversio gastigas samdevene kaj ne povas ŝargi bildojn el la originalaj gastigantoj (CORS).
        val emblemoj = elŝutuEmblemojn(ĉiujKanaloj, agordo.arkivoBazoUrl, retumado = !uzuKaŝon)

        // Arkiv-kontoj (D, N) por la publikigata konfiguro — vidu ArkivKontoj.
        // Novaj kontoj de ĉi tiu rulo; la malnovaj transpreniĝas sube ĉe la publikigo.
        val novajArkivKontoj = mutableMapOf<String, Pair<String, Int>>()
        // Kanaloj, kiujn ĉi tiu rulo SUKCESE prilaboris kaj kiuj ne plu estas
        // limigitaj: iliaj malnovaj kontoj forviŝiĝu (la arkivo ŝrumpis sub la limon).
        val forigindajArkivKontoj = mutableSetOf<String>()

        for (kanalo in kanaloj) {
            try {
                val antaŭeKompleta = stato.kanaloj[kanalo.slug]?.paginacioKompleta == true
                val rezulto = if (kanalo.podkastaRssUrl.isNullOrBlank() && !kanalo.htmlFontoUrl.isNullOrBlank()) {
                    kolektuElHtmlFonto(kanalo, parsilo, http, uzuKaŝon, antaŭeKompleta)
                } else {
                    kolektuElsendojn(
                        kanalo, parsilo, http, uzuKaŝon,
                        antaŭeKompleta = antaŭeKompleta,
                    )
                }
                val elsendoj = rezulto.elsendoj
                val (priskriboj, titoloj) = riĉigu(kanalo, elsendoj)
                // Elsendaj bildetoj speguliĝas antaŭ la skribo — la fluo ricevas
                // samdevenan URL-on kiel <itunes:image> (C56: CORS blokas eksterajn
                // bildojn en la retversio; FluSkribilo skribas ĝin po ero).
                val spegulitajElsendoj = speguluElsendajnBildetojn(elsendoj, http, agordo.arkivoBazoUrl, parsilo, retumado = !uzuKaŝon)
                // La fluo ankaŭ portu la spegulitan emblemo-URL-on (eksteraj legitimiloj)
                val skriboKanalo = kanalo.emblemoUrl
                    ?.let { malnova -> emblemoj.mapigo[malnova]?.let { kanalo.copy(emblemoUrl = it) } }
                    ?: kanalo
                // La publika fluo <slug>.xml ricevas nur la MAKS_ELSENDOJ_EN_ARKIVO plej
                // novajn elsendojn; se la plena listo estas pli longa, ĝi skribiĝas al
                // <slug>_plena.xml (2026-12-03).
                val limigita = if (spegulitajElsendoj.size > MAKS_ELSENDOJ_EN_ARKIVO) {
                    spegulitajElsendoj.take(MAKS_ELSENDOJ_EN_ARKIVO)
                } else spegulitajElsendoj
                val fluoLimigita = limigita.size < spegulitajElsendoj.size
                // Arkiv-konto (D, N) por la publikigata konfiguro: el ĝi la apo
                // kalkulas la REALAN totalon da elsendoj (vidu ArkivKontoj).
                // Noto NUR kiam la kolekto atingis la naturan finon de la fluo:
                // paĝa fiasko, paĝ-lima elĉerpo aŭ kaŝa reĝimo(--kaŝo) povus lasi
                // la liston nekompleta — ĉe freŝa arkivo N estus tro malgranda kaj
                // la apo montrus malĝustan totalon. Nefidinda
                // kolekto nek aldonas nek forigas malnovan konton (ĝi transpreniĝas).
                // La registro okazas nur POST la sukcesaj flu-skriboj sube
                // (CodeRabbit, PR #271): fiaskinta skribo lasu la malnovan konton.
                val kontoFidinda = !uzuKaŝon && !rezulto.paĝaFiasko && !rezulto.atingisPaĝlimon
                val novaKonto = if (kontoFidinda) {
                    ArkivKontoj.kalkulu(
                        spegulitajElsendoj.map { it.dato }, fluoLimigita, LocalDate.now(ZoneOffset.UTC),
                    )
                } else null
                // Se la publika fluo estas parta, ĝi ricevas atom:link rel="alternate"
                // al la plena arkivo (2026-12-04).
                // arkivoBazoUrl finiĝas per "/kanaloj/" (vidu la agordon)
                val plenaFluoUrl = agordo.arkivoBazoUrl?.plus("${kanalo.slug}_plena.xml")
                val plenaDosiero = File(PUBLIKA, "kanaloj/${kanalo.slug}_plena.xml")
                // Skribu la plenan arkivon kiam la publika fluo estas limigita, kaj ankaŭ
                // kiam la plena dosiero ekzistas kaj la kolekto NE estas fidinda (ekz. --kaŝo:
                // ĝi estas la bazo por la kunfando de la sekva rulo — ne lasu ĝin malnova).
                // Fidinda kolekto sub la limo forigas ĝin poste aparte (malsupre).
                val skribuPlenan = fluoLimigita || (plenaDosiero.exists() && !kontoFidinda)
                if (skribuPlenan) {
                    // Unue la plena arkivo, poste la limigita publika fluo: fiasko de la
                    // plena skribo tiam ne lasas nur la 100-era dosiero kiel bazo (2026-12-04).
                    FluSkribilo.skribu(
                        skriboKanalo, spegulitajElsendoj, priskriboj, titoloj, plenaDosiero,
                    )
                }
                FluSkribilo.skribu(
                    skriboKanalo, limigita, priskriboj, titoloj,
                    File(PUBLIKA, "kanaloj/${kanalo.slug}.xml"),
                    plenaFluoUrl = if (fluoLimigita) plenaFluoUrl else null,
                )
                // La arkivo ŝrumpis sub la limon kaj la kolekto estas fidinda — neniu fluo plu
                // referencas _plena.xml: forigu la kadukan dosieron, sed nur POST sukcesa skribo
                // de <slug>.xml, por ke fiaskinta publika skribo ne perdigu la plenan arkivon
                // (2026-12-30; CodeRabbit PR #277: aparta forigo — ene de la supra if-branĉo ĝi
                // estus neatingebla).
                if (!fluoLimigita && kontoFidinda && plenaDosiero.exists()) {
                    if (plenaDosiero.delete()) {
                        logd("ArkivKonstruilo", "${kanalo.slug}: forigis kadukan ${plenaDosiero.name}")
                    } else {
                        logw("ArkivKonstruilo", "${kanalo.slug}: kaduka ${plenaDosiero.name} NE forigeblas (permesoj?)")
                    }
                }
                // Nur post sukcesaj skriboj registru la konton (CodeRabbit, PR #271):
                // skribo-fiasko ĵetis supren kaj la malnova konto transpreniĝas.
                if (kontoFidinda) {
                    novaKonto?.let { novajArkivKontoj[kanalo.slug] = it }
                    // Fidinda kolekto, kiu ne plu estas limigita: la arkivo
                    // ŝrumpis sub la limon → malnova konto forviŝiĝu.
                    if (!fluoLimigita) forigindajArkivKontoj += kanalo.slug
                }
                // Nur NUN la arkiva fluo de tiu kanalo referencas la novan spegulon —
                // sekure forigi arkaikajn (aliajn sufiksojn). Parta rulo (--args=slug)
                // ne tuŝas la dosierojn de aliaj kanaloj.
                puriguArkaikajnEmblemojn(kanalo.slug, emblemoj.novaNomoLaŭSlug[kanalo.slug])
                novajStatoj[kanalo.slug] = KanalStato(
                    lastaSukceso = Instant.now().toString(),
                    nombroDaElsendoj = elsendoj.size,
                    // Paĝa fiasko ne rajtas lasi malplenan lastaEraro — alie
                    // parta kolekto ŝajnus pura sukceso en stato.json (2026-12-25,
                    // CodeRabbit-reago en PR #253).
                    lastaEraro = if (rezulto.paĝaFiasko) "paĝa fiasko dum kolektado — kolekto nekompleta" else "",
                    paginacioKompleta = rezulto.kompleta,
                )
                println(
                    "  ${kanalo.slug}: ${elsendoj.size} elsendoj (${limigita.size} en la publika fluo), " +
                        "${priskriboj.size} novaj rezultoj -> kanaloj/${kanalo.slug}.xml" +
                        (if (skribuPlenan) " + kanaloj/${kanalo.slug}_plena.xml" else "")
                )
            } catch (e: Exception) {
                // Regulo A4: unu kanalo ne haltigas la aliajn; regulo A8: neniam silente engluti
                logw("ArkivKonstruilo", "kanalo ${kanalo.slug} fiaskis", e)
                novajStatoj[kanalo.slug] = KanalStato(
                    lastaSukceso = stato.kanaloj[kanalo.slug]?.lastaSukceso ?: "",
                    nombroDaElsendoj = stato.kanaloj[kanalo.slug]?.nombroDaElsendoj ?: 0,
                    lastaEraro = "${e::class.simpleName}: ${e.message}",
                    paginacioKompleta = stato.kanaloj[kanalo.slug]?.paginacioKompleta ?: false,
                )
                println("  ${kanalo.slug}: ERARO — ${e::class.simpleName}: ${e.message}")
            }
        }

        // la kanalkonfiguro estas publika: la apo elŝutas ĝin de la sama servilo.
        // Publikiĝas PURIGITA versio (sen JSONC-komentoj) — tiel striktaj JSON-legiloj
        // (ankaŭ eksteraj) povas legi ĝin rekte. La emblemo-URL-oj montras al la
        // spegulitaj bildoj sur ĉi tiu servilo (C56) — la retversio gastigas samdevene.
        val leganto = KanalAgordoLeganto()
        val puraKonfiguro = leganto.striptiguKomentojn(KONFIGO.readText())
        val publikigaDosiero = File(PUBLIKA, "esperantoradio_konfiguro.json")
        // Arkiv-kontoj (D, N): transprenu la malnovajn de la kanaloj, kiujn ĉi tiu
        // rulo ne sukcese prilaboris (partaj ruloj, kolektaj fiaskoj) — iliaj
        // arkivoj ne ŝanĝiĝis, do iliaj kontoj restas validaj. Forigu la kontojn
        // de kanaloj, kiuj ne plu estas limigitaj; la novaj venkas ĉe konflikto.
        val malnovajKontoj = if (publikigaDosiero.exists()) {
            // Koruptita (ekz. parte skribita) konfiguro ne mortigu la tutan rulon (A4/A8)
            try {
                ArkivKontoj.elprenu(publikigaDosiero.readText())
            } catch (e: Exception) {
                logw("ArkivKonstruilo", "nelegebla publikigita konfiguro — la malnovaj kontoj ne transpreniĝas", e)
                emptyMap()
            }
        } else emptyMap()
        val fintajKontoj = (malnovajKontoj - forigindajArkivKontoj) + novajArkivKontoj
        // La catch kovras nur la ENHAV-konstruadon: unu kanalo kun neatendata ankro-formato
        // ne rajtas nuligi la tutan rulon (A4/A8) — tiam la antaŭa publikigita konfiguro restas.
        // La skribo mem okazas ekster la catch: I/O-fiasko (ekz. parta skribo) tiam propagiĝas
        // anstataŭ ŝajnigi, ke la malnova konfiguro restis sendifekta (2026-12-31, CodeRabbit PR #277).
        val novaKonfiguro = try {
            ArkivKontoj.enmetu(
                Emblemoj.resskribuEmblemojn(puraKonfiguro, emblemoj.mapigo),
                fintajKontoj,
            )
        } catch (e: Exception) {
            logw("ArkivKonstruilo", "ArkivKontoj.enmetu fiaskis — la publikigita konfiguro restas la malnova", e)
            println("  AVERTO: arkiv-kontoj ne enmetitaj (${e.message}) — la publikigita konfiguro restas la malnova")
            null
        }
        // Atomika skribo (provizora .PID.part + renameTo) kiel ĉe la bildoj: interrompita
        // skribo ne lasu parte skribitan konfiguron, kiun la sekva rulo ne povus re-parsi
        // (2026-12-31, mem-revizio de PR #277).
        novaKonfiguro?.let { skribuTransakcie(PUBLIKA, it.toByteArray(Charsets.UTF_8), publikigaDosiero) }
        stato = stato.copy(lastaRulo = Instant.now().toString(), kanaloj = novajStatoj)
        StatoLeganto.skribu(File(PRIVATA, "stato.json"), stato)
        http.close()
        bildaHttp.close()
        println(" preta. Stato: server/data/privata/stato.json")
    }

    /**
     * Skriba transakcio por spegulata bildo: unue al <nomo>.<PID>.part, poste
     * alinumo al la fina dosiero — interrompita skribo ne lasu koruptitan
     * dosieron servotan, kaj la PID-sufikso malebligas ke du paralelaj ruloj
     * (permana + cron) interfrapu la saman provizoran dosieron.
     */
    private fun skribuTransakcie(bildujo: File, enhavo: ByteArray, dosiero: File) {
        val provizora = File(bildujo, "${dosiero.name}.${ProcessHandle.current().pid()}.part")
        try {
            provizora.writeBytes(enhavo)
            if (!provizora.renameTo(dosiero)) {
                throw IllegalStateException("ne eblis alinumi ${provizora.name} al ${dosiero.name}")
            }
        } finally {
            // post sukcesa renomo la .part ne plu ekzistas (delete senefika);
            // post fiaskinta skribo aŭ renomo la restinta .part foriĝas
            provizora.delete()
        }
    }

    /**
     * Elŝutas la emblemojn de ĈIUJ kanaloj (ankaŭ la ne-podkastaj — la kanalaro
     * montras ĉiujn) kaj spegulas ilin al `publika/bildoj/<slug>.<sufikso>`.
     * Redonas mapigon malnova URL → arkiva URL por la resskribo en la publikigota
     * konfiguro kaj la fluoj (EmblemaRezulto.mapigo) plus la nova dosiernomo po
     * slug (EmblemaRezulto.novaNomoLaŭSlug) por la prokrastita purigado.
     * Fiaskinta emblemo simple restas sen mapigo (A4: ne haltigas la konstruadon;
     * sur Android/Desktop la originala URL plu funkcias). La forigo de arkaikaj
     * speguloj okazas NE ĉi tie sed nur post sukcesa FluSkribilo.skribu (vidu
     * puriguArkaikajnEmblemojn) — alie parta rulo (--args=slug) forigus dosierojn
     * kiujn la ne-rekonstruitaj fluoj ankoraŭ referencas.
     */
    private fun elŝutuEmblemojn(
        kanaloj: List<dk.nordfalk.esperanto.domain.model.Kanalo>,
        arkivoBazoUrl: String?,
        retumado: Boolean,
    ): EmblemaRezulto {
        if (arkivoBazoUrl.isNullOrBlank()) return EmblemaRezulto(emptyMap(), emptyMap())
        val bazo = Emblemoj.bazaBildaUrl(arkivoBazoUrl)
        val bildujo = File(PUBLIKA, "bildoj").apply { mkdirs() }
        val mapigo = mutableMapOf<String, String>()
        val novaNomoLaŭSlug = mutableMapOf<String, String>()
        for (kanalo in kanaloj) {
            val url = kanalo.emblemoUrl ?: continue
            if (!retumado) {
                // Kaŝreĝimo (--kaŝo, sen reto): reuzu spegulon jam sur disko;
                // mankanta emblemo restas sencela — la konfiguro/fluo tenas la
                // originalan URL-on ĝis la venonta reta rulo (neniu lanco en la reto).
                bildujo.listFiles()
                    ?.firstOrNull { it.isFile && it.nameWithoutExtension == kanalo.slug }
                    ?.let {
                        mapigo[url] = "$bazo/bildoj/${it.name}"
                        novaNomoLaŭSlug[kanalo.slug] = it.name
                    }
                continue
            }
            val ekzistanta = bildujo.listFiles()
                ?.firstOrNull { it.isFile && it.nameWithoutExtension == kanalo.slug }
            if (ekzistanta != null && !Emblemoj.troGranda(ekzistanta)) {
                // jam spegulita kaj sufiĉe malgranda — ne re-elŝutu ĝin (2026-12-14)
                mapigo[url] = "$bazo/bildoj/${ekzistanta.name}"
                novaNomoLaŭSlug[kanalo.slug] = ekzistanta.name
                continue
            }
            try {
                val nova = runBlocking {
                    val enhavo = elŝutuBildonKunŜirmo(url)
                    // XSS-ŝirmo (CWE-79, PR #210): la formato estas determinata laŭ
                    // la ENHAVO de la bildo (magiaj signoj), ne laŭ Content-Type aŭ
                    // dosiernomo kaj validigata per VERA malkodado (ImageIO). Nur malkodatablaj
                    // PNG/JPEG/GIF speguliĝas; SVG
                    // (skript-ruligebla samdevene), HTML kaj erar-paĝoj estas rifuzataj
                    // — la emblemo restas ĉe la originala URL (A4).
                    val formato = Emblemoj.formatoSeLegebla(enhavo)
                        ?: throw IllegalStateException("enhavo ne estas malkodebla PNG/JPEG/GIF (eble SVG/HTML/koruptita) — ne spegulata")
                    // (tro grandaj bildoj estas ŝrumpataj de la cron per mogrify, 2026-12-14)
                    if (ekzistanta != null && ekzistanta.extension != formato) ekzistanta.delete()
                    val dosiero = File(bildujo, "${kanalo.slug}.$formato")
                    skribuTransakcie(bildujo, enhavo, dosiero)
                    "$bazo/bildoj/${dosiero.name}"
                }
                mapigo[url] = nova
                novaNomoLaŭSlug[kanalo.slug] = nova.substringAfterLast('/')
                println("  emblemo ${kanalo.slug} -> bildoj/${nova.substringAfterLast('/')}")
            } catch (e: Exception) {
                // A4: unu fiaskinta emblemo ne haltigas la konstruadon; A8: protokolu kun stacktrace
                logw("ArkivKonstruilo", "emblemo de ${kanalo.slug} ($url) ne elŝuteblis — la konfiguro tenas la originalan URL-on", e)
            }
        }
        println("  emblemoj: ${mapigo.size}/${kanaloj.count { it.emblemoUrl != null }} spegulitaj al publika/bildoj/")
        return EmblemaRezulto(mapigo, novaNomoLaŭSlug)
    }

    /**
     * Forigas arkaikajn emblemo-spegulojn de unu kanalo (sama slug, alia dosiernomo
     * – ekz. malnova .jpg post ŝanĝo al .png). Vokata NUR post sukcesa skribo de la
     * arkiva fluo de tiu kanalo, por ke neniu publika fluo/konfiguro plu referencas
     * la forigotan dosieron (partaj ruloj --args=slug lasas aliajn kanalojn netuŝitaj).
     * novaNomo == null (emblemo fiaskis aŭ estis rifuzita, ekz. SVG) forigas ĈIUJN
     * spegulojn de la slug.
     */
    private fun puriguArkaikajnEmblemojn(slug: String, novaNomo: String?) {
        val bildujo = File(PUBLIKA, "bildoj")
        // novaNomo == null → la emblemo ne mapigis (fiasko aŭ rifuzita SVG):
        // la eventuala spegulo de tiu slug ne plu estas referencata de la
        // ĵus skribita fluo — forigu ĝin (malhelpas samdevenan SVG-reston).
        bildujo.listFiles()
            ?.filter { it.isFile && it.nameWithoutExtension == slug && (novaNomo == null || it.name != novaNomo) }
            ?.forEach { it.delete() }
    }

    /**
     * Spegulas la elsendlajn bildetojn ([dk.nordfalk.esperanto.domain.model.Elsendo.bildoUrl]
     * : la `RssParsilo` elektas ĝin kiel la unuan `<img>` el la priskribo) al
     * `publika/bildoj/elsendoj/<kanalo-slug>/<kanalo-slug>_<dato>_<md5(id)[:8]>.<ekst>`
     * ([bildetoRadiko]; legible kaj nature laŭdate ordigita) kaj redonas
     * la elsendojn kun samdevena URL-o (C56: la retversio ne povas ŝargi eksterajn
     * bildojn — CORS). La nomo devenas de la FINA elsendo-id, do estas determinisma
     * kaj rekomputebla eĉ kiam la spegula dosiero perdiĝis; ĉar (mezurite 2026-12-12)
     * ĉiu epizodo havas propran bildeton, neniu enhav-dedup perdiĝas, kaj orfoj
     * purigeblas je kanala nivelo (forigi `elsendoj/<slug>/`).
     * Dum la transito la malnovaj sha1-nomitaj dosieroj (PR #214) restas en
     * `elsendoj/`-radiko kaj daŭre serviceblas — la resanig-logiko translokigas ilin
     * al la nova nomo nur kiam la malnova dosiero ne plu ekzistas.
     * Jam spegulita bildeto (ekzistanta dosiero kun la sama nom-radiko) ne re-elŝutiĝas.
     * Fiaskinta elŝuto (reta eraro, tro granda, ne malkodebla enhavo) lasas la
     * ORIGINALAN URL-on (regulo A4) — sur Android/Desktop ĝi plu funkcias; la
     * retversio tiam ne montras la bildeton.
     */
    internal fun speguluElsendajnBildetojn(
        elsendoj: List<dk.nordfalk.esperanto.domain.model.Elsendo>,
        http: HttpClient,
        arkivoBazoUrl: String?,
        parsilo: RssParsilo,
        retumado: Boolean,
        // injektebla nur por testoj; la produktada vojo uzas la publikan dosierujon
        bildujo: File = File(PUBLIKA, "bildoj/elsendoj").apply { mkdirs() },
    ): List<dk.nordfalk.esperanto.domain.model.Elsendo> {
        if (arkivoBazoUrl.isNullOrBlank()) return elsendoj
        val bazo = Emblemoj.bazaBildaUrl(arkivoBazoUrl)

        fun novaUrl(dosiero: java.io.File): String = "$bazo/bildoj/elsendoj/${dosiero.parentFile.name}/${dosiero.name}"

        /** Spegula dosiero kun la MALNOVA nomo (sha1 de la URL, antaŭ 2026-12).
         *  FORIGOTA ĉe C64 (2027-02-15) kiam la transito finiĝas — ankaŭ forigi
         *  la vokon de ĉi tiu funkcio kaj la malnovan URL-kontrolon en la mapo. */
        fun malnovaSpegulo(url: String): java.io.File? {
            val radiko = java.security.MessageDigest.getInstance("SHA-1")
                .digest(url.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
            return bildujo.listFiles()?.firstOrNull {
                it.isFile && (it.name == "$radiko.png" || it.name == "$radiko.jpg" || it.name == "$radiko.gif")
            }
        }

        fun spegulu(url: String, elsendo: dk.nordfalk.esperanto.domain.model.Elsendo): String? {
            // Jam spegulita en pli frua rulo → reuzu la ekzistantan dosieron.
            // Neniu prefikso-kongruo: .part-restaĵo de interrompita skribo ne reuzu.
            val radiko = bildetoRadiko(elsendo)
            File(bildujo, elsendo.kanaloSlug).listFiles()?.firstOrNull {
                it.isFile && (it.name == "$radiko.png" || it.name == "$radiko.jpg" || it.name == "$radiko.gif")
            }?.let { return novaUrl(it) }
            malnovaSpegulo(url)?.let { return "$bazo/bildoj/elsendoj/${it.name}" }
            if (!retumado) return null // kaŝreĝimo: neniu reto — mankanta bildeto ne elŝutiĝas nun
            return try {
                val enhavo = runBlocking { elŝutuBildonKunŜirmo(url) }
                val formato = Emblemoj.formatoSeLegebla(enhavo)
                    ?: throw IllegalStateException("ne malkodebla PNG/JPEG/GIF (eble SVG/HTML): $url")
                val kanalaDosierujo = File(bildujo, elsendo.kanaloSlug).apply { mkdirs() }
                val dosiero = File(kanalaDosierujo, "$radiko.$formato")
                skribuTransakcie(kanalaDosierujo, enhavo, dosiero)
                novaUrl(dosiero)
            } catch (fiasko: Exception) {
                // A4: unu fiaskinta bildeto ne haltigas la kanalon; A8: protokolu
                logw("ArkivKonstruilo", "elsenda bildeto ne spegulebla: $url — la originala URL restas", fiasko)
                null
            }
        }

        var spegulitaj = 0
        val rezulto = elsendoj.map { e ->
            val bildo = e.bildoUrl ?: return@map e
            if (bildo.startsWith("$bazo/")) {
                // ALIA samdevena URL (ekz. kanal-emblemo kiel <itunes:image>, aŭ
                // bildo gastigata ĉe nia servilo) restas SENŜANĜE — la retversio
                // ŝargas ĝin sen CORS; re-spegulado estus nenecesa kaj povus anstataŭigi
                // ĝin per alia bildo.
                if (!bildo.startsWith("$bazo/bildoj/elsendoj/")) return@map e
                // Jam samdevena (pli frua rulo) — sed KONTROLU la dosieron: se la
                // spegulo perdiĝis, la fluo portas mortintan ligilon kaj la normala
                // prefikso-kontrolo eterne preterlasus ĝin (la originalo ne plu estas
                // eltrovebla el la fluo). Resanigu per la originala <img> el la
                // priskribo (RssParsilo.elektuBildeton — A2: la elekto-logiko en unu loko).
                // LIMIGO (akceptita de la posedanto 2026-11-26): por bildetoj kies
                // fonto estis NUR <itunes:image> de la originala fluo, la fonta URL
                // ne konserviĝas en la arkivo — la resanigo povas uzi nur priskriban
                // <img>, kiu por tiaj eroj povas esti alia bildo (aŭ neniu).
                // Vojo ene de bildoj/elsendoj/ (inkluzive la subdosierujon <slug>/ —
                // ekde 2026-12 la novstilaj speguloj loĝas tie, ne en la radiko; 2026-12-31).
                if (File(bildujo, bildo.substringAfter("bildoj/elsendoj/")).isFile) return@map e
                val originalo = parsilo.elektuBildeton(e.priskriboHtml ?: e.priskribo.orEmpty())
                if (originalo == null || originalo.startsWith("$bazo/")) {
                    // A8: protokolu — la priskribo ne plu portas uzigeblan originalon
                    logw("ArkivKonstruilo", "spegulita bildeto perdiĝis kaj la priskribo ne portas originalon: $bildo")
                    return@map e
                }
                // Fiasko de la spegulado → la ORIGINALO (ne la mortinta samdevena URL):
                // Android/Desktop povas ŝargi ĝin, la retversio simple ne montras bildeton
                e.copy(bildoUrl = spegulu(originalo, e) ?: originalo)
            }
            else {
                spegulitaj++
                e.copy(bildoUrl = spegulu(bildo, e) ?: bildo)
            }
        }
        if (spegulitaj > 0) logd("ArkivKonstruilo", "elsendaj bildetoj: $spegulitaj eksteraj bildetoj traktataj")
        return rezulto
    }

    /**
     * Elŝutas la bildo-korpon kun permes-lista ŝirmo kaj fluanta grandec-limo.
     * Regulo de la posedanto (2026-11-25): ĉio nenormala → rifuzu; la bildo
     * restas ĉe la originala URL (regulo A4 — la fluo/kanalo daŭras):
     * - frua rifuzo de nenormalaj celoj (skemo, haveno, IP-literalo —
     *   [Emblemoj.ĉuAkcepteblaBildaCelo]) kaj DECIDA filtrado de la konekta
     *   rezolvo al publikaj adresoj ([Emblemoj.SekuraBildaDns] — la Dns-hoko
     *   de la OkHttp-motoro; SSRF-ŝirmo CWE-918, inkluzive DNS-rebinding);
     * - NENIU alidirekto: [bildaHttp] estas senvola kaj ĉiu 3xx estas rifuzata
     *   kiel nenormala — bildoj gastigitaj malantaŭ alidirekto ne speguliĝas;
     * - la korpo legiĝas FLUE per prepareGet-execute (HttpClient.get enmemorigus
     *   la tutan korpon antaŭ kontrolo — Ktor 3.6, HttpStatement) kaj la legado
     *   ĉesas tuj ĉe transpaso de la limo (leguBitokojnLimigite).
     */
    private suspend fun elŝutuBildonKunŜirmo(url: String): ByteArray {
        check(Emblemoj.ĉuAkcepteblaBildaCelo(url)) { "rifuzita bildo-celo (permes-listo): $url" }
        return bildaHttp.prepareGet(url).execute { respondo ->
            check(respondo.status.value in 200..299) { "HTTP ${respondo.status.value}: $url" }
            leguBitokojnLimigite(respondo, MAKS_BILDA_GRANDECO_BITOKOJ)
        }
    }

    /**
     * Fluanta korpo-legado kun grandec-limo (la G45-skemo el KorpaLegilo, bitokoj):
     * antaŭkontrolo de Content-Length KAJ ĉesigo dum la flu-legado — neniam
     * senlima enmemorigo (OutOfMemoryError ne estas kaptata de catch(Exception)).
     */
    internal suspend fun leguBitokojnLimigite(respondo: HttpResponse, limo: Long): ByteArray {
        val deklarita = respondo.headers[HttpHeaders.ContentLength]?.toLongOrNull()
        if (deklarita != null && deklarita > limo) throw RespondoTroGrandaException(deklarita, limo)
        val kanalo = respondo.bodyAsChannel()
        val pecoj = mutableListOf<ByteArray>()
        val buf = ByteArray(64 * 1024)
        var totalo = 0L
        while (true) {
            val n = kanalo.readAvailable(buf)
            if (n <= 0) break
            totalo += n
            if (totalo > limo) throw RespondoTroGrandaException(totalo, limo)
            pecoj.add(buf.copyOf(n))
        }
        val ĉiuj = ByteArray(totalo.toInt())
        var pozicio = 0
        for (peco in pecoj) {
            peco.copyInto(ĉiuj, pozicio)
            pozicio += peco.size
        }
        return ĉiuj
    }

    /** La arkiva dosiero de kanalo: se ekzistas plena arkivo (`<slug>_plena.xml`, skribita
     *  kiam la listo superas MAKS_ELSENDOJ_EN_ARKIVO), ĝi servas kiel bazo por la kunfando;
     *  alie `<slug>.xml`. */
    private fun arkivaDosiero(kanalo: dk.nordfalk.esperanto.domain.model.Kanalo, publika: File = PUBLIKA): File {
        val plena = File(publika, "kanaloj/${kanalo.slug}_plena.xml")
        return if (plena.isFile) plena else File(publika, "kanaloj/${kanalo.slug}.xml")
    }

    /** Rezulto de [kolektuElsendojn]: la kolektitaj elsendoj, ĉu la kolekto estas
     *  kompleta (por `paginacioKompleta`), kaj ĉu reta paĝo fiaskis dum la kolekto
     *  (por `lastaEraro` en stato.json — paĝa fiasko ne rajtas ŝajni pura sukceso,
     *  2026-12-25, CodeRabbit-reago en PR #253). */
    internal data class KolektoRezulto(
        val elsendoj: List<dk.nordfalk.esperanto.domain.model.Elsendo>,
        val kompleta: Boolean = true,
        val paĝaFiasko: Boolean = false,
        /** Ĉu la paĝigo ĉesis pro la paĝ-limo (maksPaĝoj) anstataŭ natura fino aŭ frua
         *  halto. Ĉe freŝa (malplena) arkivo la listo tiam povas esti nekompleta — la
         *  arkiv-konto (N) ne rajtas esti kalkulita el ĝi (vidu main). */
        val atingisPaĝlimon: Boolean = false,
    )

    /** Ĉu la korpo aspektas kiel RSS-/Atom-fluo — jes por valida (eble malplena)
     *  fluo, ne por HTML-erarpaĝo. WordPress redonas HTTP 404 KUN valida malplena
     *  RSS post la lasta paĝo de `?paged=`-fluo: tio estas la atendata fino, ne
     *  fiasko (2026-12-25, CodeRabbit-reago en PR #253). */
    internal fun aspektasKielFluo(korpo: String): Boolean {
        val komenco = korpo.trimStart().take(500)
        return komenco.contains("<rss") || komenco.contains("<feed")
    }

    /** Elŝutas la fluon (aŭ legas kaŝon) kaj sekvas la sekvan paĝon ĝis maksPaĝoj
     *  (po-kanala `maksPaĝoj`, defaŭlte MAKS_PAĜOJ) — per la `paginacio`-ŝablono el la agordo
     *  (`%d` = paĝnumero) aŭ per rel="next" el la fluo mem.
     *  Ĉe rel="next"-fluoj ĉesas frue kiam oni atingas jam arkivitan eron — sed nur
     *  se `antaŭeKompleta` (post paĝa fiasko la marko estas false kaj la sekva kuro
     *  daŭrigu la paĝigon anstataŭ frue halti; 2026-12-26, PR #260).
     *  Ĉe `paginacio`-fluoj (plena arkivo) ĉesas post 3 sinsekvaj tute arkivitaj paĝoj
     *  — sed nur se `antaŭeKompleta` (la antaŭa kuro legis la fluon ĝis la fino; tiam parta
     *  arkivo povas kompletiĝi en la sekva kuro) — aŭ post 2 sinsekvaj tute malplenaj
     *  paĝoj (fino de la fluo — WordPress markas ĝin per HTTP 404 kun valida
     *  malplena RSS, vidu [aspektasKielFluo]). Se la arkivo iam venis el alia fluo, forigu
     *  kanaloj/<slug>*.xml por devigi plenan re-kolekton (2026-12-04/05).
     *  Redonas [KolektoRezulto] kun la listo, la kompleta-flagon (por
     *  `paginacioKompleta`) kaj ĉu paĝo fiaskis (por `lastaEraro`). */
    internal fun kolektuElsendojn(
        kanalo: dk.nordfalk.esperanto.domain.model.Kanalo,
        parsilo: RssParsilo,
        http: HttpClient,
        uzuKaŝon: Boolean,
        antaŭeKompleta: Boolean = false,
        privata: File = PRIVATA,
        publika: File = PUBLIKA,
    ): KolektoRezulto {
        val kaŝo = File(privata, "kaŝo/${kanalo.slug}.xml")
        // Kaŝa reĝimo legas ĉiam la saman paĝon-1-kaŝon: ĝi ne paĝigu kaj ne
        // deklaru la kolekton kompleta — konservu la antaŭan valoron, alie posta
        // reta rulo povus frue halti antaŭ la mankanta historio (2026-12-20,
        // CodeRabbit-trovo en PR #253).
        val legasElKaŝo = uzuKaŝon && kaŝo.isFile
        var fluoUrl = kanalo.podkastaRssUrl!!
        val novaj = mutableListOf<dk.nordfalk.esperanto.domain.model.Elsendo>()
        // La malnova arkivo: ĝiaj eroj restas (kunfandataj sube), ĝiaj ID-oj markas la
        // punkton, kie la paĝigo ĉesu (la guid en la arkiva fluo estas la fina ID).
        // Se la kanalo havas plenan arkivon (<slug>_plena.xml), tiu servas kiel bazo por la
        // kunfando — la publika <slug>.xml povas esti limigita al la 100 plej novaj (2026-12-03).
        val arkivaDosiero = arkivaDosiero(kanalo, publika)
        val arkivaTeksto = if (arkivaDosiero.isFile) arkivaDosiero.readText() else null
        val arkivitaj = arkivaTeksto?.let { t ->
            GUID_REGEX.findAll(t).map { it.groupValues[1].trim() }.toSet()
        } ?: emptySet()
        val konataj = arkivitaj.toMutableSet()
        // Po-kanalaj agordoj: maksPaĝoj kaj paginacio (ekz. WordPress-kategorio kun ?paged=%d)
        val maksPaĝoj = kanalo.maksPaĝoj ?: MAKS_PAĜOJ
        val uzuPaginacion = kanalo.paginacio != null
        var paĝoj = 0
        var malplenajSinsekvaj = 0
        var konatajSinsekvaj = 0
        var haltisProEraro = false
        while (fluoUrl.isNotBlank() && paĝoj < maksPaĝoj) {
            paĝoj++
            val teksto = if (legasElKaŝo) {
                kaŝo.readText()
            } else {
                // Malgranda prokrasto inter paĝoj (afabla al la gastiganto); la vera
                // protekto estas la tempolimo + re-provo sube (2026-12-04: la ŝajna
                // rifuzo de rapidaj petoj ĉe pola-retradio.org montriĝis fakte manko
                // de HttpTimeout).
                if (paĝoj > 1) runBlocking { delay(1_000) }
                var t: String? = null
                var eraro: Exception? = null
                repeat(2) { provo ->
                    if (t != null) return@repeat
                    if (provo > 0) runBlocking { delay(10_000) }
                    try {
                        t = runBlocking {
                            // Tempolimo: paĝo, kiu pendas, ne rajtas bloki la tutan
                            // konstruilon (2026-12-01: sen timeout ĝi pendis 30 min).
                            // HTTP-statuso DEVAS esti kontrolata (2026-12-20/25,
                            // CodeRabbit en PR #253): vera erarpaĝo (HTML k.s.)
                            // alie estus parsita kiel «malplena paĝo» kaj post 2
                            // sinsekvaj haltigus la paĝigon kun kompleta=true.
                            // Sed ne-2xx KUN flu-aspekta korpo estas normala paĝo —
                            // WordPress redonas HTTP 404 kun valida malplena RSS
                            // post la lasta paĝo: la atendata fino, ne fiasko
                            // (vidu aspektasKielFluo).
                            http.prepareGet(fluoUrl) {
                                timeout {
                                    requestTimeoutMillis = 60_000
                                    connectTimeoutMillis = 30_000
                                    socketTimeoutMillis = 60_000
                                }
                            }.execute { respondo ->
                                val korpo = respondo.bodyAsText()
                                if (respondo.status.value !in 200..299 && !aspektasKielFluo(korpo)) {
                                    throw IllegalStateException("HTTP ${respondo.status.value}: $fluoUrl")
                                }
                                korpo
                            }.also {
                                if (paĝoj == 1) { kaŝo.parentFile.mkdirs(); kaŝo.writeText(it) }
                            }
                        }
                    } catch (e: Exception) {
                        eraro = e
                    }
                }
                if (t == null) {
                    if (paĝoj == 1) {
                        // La unua paĝo fiaskis eĉ post re-provo: NULigu la kolekton per
                        // escepto — alie la kunfando sube povus publikigi partie tranĉitan
                        // arkivon kaj registri "sukceson" (2026-12-04, trovo en la PR-recenzado #231).
                        throw eraro!!
                    }
                    // Pli posta paĝo: ne mortigu la kanalon — traktu kiel finan paĝon,
                    // sed marku la kolekton ne kompleta (la sekva kuro ne rajtas frue halti)
                    haltisProEraro = true
                    logw("ArkivKonstruilo", "${kanalo.slug}: paĝo $paĝoj malsukcesa ($fluoUrl) — ĉesas paĝigon", eraro!!)
                    break
                }
                t
            }
            val novajElPaĝo = runBlocking {
                parsilo.parsuRss(teksto, kanalo) { url ->
                    // Tempolimo por la archive.org-metadatumoj: pendanta gastiganto ne rajtas
                    // bloki la konstruilon (regulo: pendanta paĝo ne haltigas la rulon).
                    runBlocking { http.get(url) { timeout { requestTimeoutMillis = 15_000 } }.bodyAsText() }
                }
            }
            // Kolektu ĈIujn nekonatajn erojn de la paĝo (ne nur la unuajn antaŭ la unua
            // konata): la paĝo povas komenciĝi per jam arkivitaj eroj kaj daŭri kun novaj
            // (ekz. kiam la malnova arkivo venis el alia fluo — 2026-12-01 polaretradio).
            val nekonataj = novajElPaĝo.filter { it.id !in konataj }
            if (uzuPaginacion) {
                // Plena arkivo. Ĉesu post 2 sinsekvaj paĝoj sen ajna kruda <item> —
                // WordPress redonas tute malplenan fluon post la lasta paĝo. Kaj frua
                // halto post 3 sinsekvaj tute arkivitaj paĝoj: tiam la arkivo jam
                // enhavas la plenan prefikson de la fluo, kaj pli profunde (plej-novaj-
                // unue ordigita) nenio nova povas aperi — tiel regula rulo kostas ~30 s
                // anstataŭ ~15 min (2026-12-04). ATENTU: se la arkivo iam venis el ALIA
                // fluo (ne-prefiksa subaro), forigu kanaloj/<slug>*.xml por devigi plenan
                // re-kolekton. Paĝo kun eroj SEN <enclosure> (nur-tekstaj afiŝoj) ne
                // estas "malplena" nek "tute konata" — ĝi donas 0 novajn elsendojn sed
                // ne haltigas (2026-12-01 polaretradio: paĝoj 65-67 miksiĝas tiaj afiŝoj).
                val krudajEroj = Regex("<item[\\s>]").findAll(teksto).count()
                if (krudajEroj == 0) {
                    malplenajSinsekvaj++
                    konatajSinsekvaj = 0
                    if (malplenajSinsekvaj >= 2) break // vera fino de la fluo
                } else {
                    malplenajSinsekvaj = 0
                    // Nur paĝo KUN analizitaj eroj, kies eroj ĈIUJ jam estas arkivitaj,
                    // rajtas pliigi la fruan halton. Paĝo nur kun sen-sonaj afiŝoj
                    // (novajElPaĝo malplena) NE rajtas — ĝi ne signifas kompletan kovron
                    // (2026-12-05, PR-recenzado #231).
                    if (novajElPaĝo.isNotEmpty() && nekonataj.isEmpty()) {
                        konatajSinsekvaj++
                        if (konatajSinsekvaj >= 3 && antaŭeKompleta) break
                    } else konatajSinsekvaj = 0
                }
            } else if (antaŭeKompleta && nekonataj.isEmpty() && (paĝoj > 1 || arkivitaj.isNotEmpty())) {
                // Ĉesu kiam la tuta paĝo estas jam arkivita (aŭ mankas eroj) — ĉe
                // plej-novaj-unue ordigitaj fluoj pli profunde tiam nenio nova povas aperi.
                // Nur se la antaŭa kuro estis kompleta (antaŭeKompleta): post paĝa fiasko
                // la marko estas false, kaj la sekva kuro daŭrigu la paĝigon anstataŭ frue
                // halti ĉe paĝo 1 (2026-12-26, CodeRabbit-trovo en PR #260).
                break
            }
            novaj.addAll(nekonataj)
            nekonataj.forEach { konataj.add(it.id) }
            // Kaŝa reĝimo: la kaŝo enhavas nur la unuan paĝon — ne paĝigu
            // (ĉiu posta paĝo legus la saman dosieron denove).
            if (legasElKaŝo) break
            // Sekva paĝo: paginacio-ŝablono el la agordo (la nombrilo paĝoj jam montras la sekvan paĝon),
            // aliokaze nur rel="next" el la fluo mem.
            fluoUrl = kanalo.paginacio?.replace("%d", (paĝoj + 1).toString())
                ?: parsilo.leguNextLink(teksto)
                ?: ""
        }
        // Kunfandu kun la malnova arkivo kaj limigu la grandecon: maks. ~maksPaĝoj paĝoj da eroj
        val malnovaj = arkivaTeksto?.let { t ->
            runBlocking { parsilo.parsuRss(t, kanalo, deArkivo = true) }
        } ?: emptyList()
        // NENIU tranĉo laŭ la unua paĝo: la kunfandita listo devas ĉiam enhavi la plenan
        // historion (la plena arkivo `<slug>_plena.xml` ricevas ĝin, kaj la publika fluo
        // estas limigita al MAKS_ELSENDOJ_EN_ARKIVO nur dum la skribo) —tranĉo ĉi tie
        // povus forigi pli malnovajn erojn, se la unua paĝo iĝus pli malgranda
        // (2026-12-04, trovoj en la PR-recenzado #231).
        val listo = (novaj + malnovaj).distinctBy { it.id }.sortedByDescending { it.dato }
        // Ĉu la ciklo finis pro la PAĜ-LIMO (maksPaĝoj) anstataŭ natura fino, frua
        // halto aŭ eraro? Ĉe freŝa arkivo la listo tiam povas esti nekompleta
        // (la fluo havas pli da paĝoj ol la limo) — la arkiv-konto ne rajtas esti
        // kalkulita el ĝi (vidu main). Falsaj pozitivoj (natura fino ĝuste je la
        // limo) estas sekuraj: ili nur lasas malnovan/nulan konton.
        val atingisPaĝlimon = paĝoj >= maksPaĝoj && fluoUrl.isNotBlank() && !haltisProEraro
        // Kompleteco: nur se neniu paĝo fiaskis KAJ la paĝ-limo ne estis atingita —
        // por ĈIUJ fluoj, ankaŭ rel="next" (antaŭe rel="next"-fluoj ĉiam ricevis true,
        // eĉ post paĝa fiasko; la sekva kuro tiam frue haltis ĉe paĝo 1 kaj lasis
        // partan arkivon «kompleta» — 2026-12-26, CodeRabbit-trovo en PR #260).
        // Ankaŭ paĝ-lima elĉerpo NE estu «kompleta» (CodeRabbit, PR #271): alie la
        // sekva rulo frue haltus ĉe jam arkivitaj paĝoj, ne atingus la limon kaj
        // publikigus ankro-konton el la nekompleta arkivo. Frua halto okazas nur kun
        // `antaŭeKompleta` = true, do tiam la kolekto restas kompleta.
        // Kaŝa reĝimo konservas la antaŭan valoron — ĝi ne rajtas deklari kompletan
        // kolekton el paĝon-1-kaŝo (2026-12-20, CodeRabbit-trovo en PR #253).
        val kompleta = if (legasElKaŝo) antaŭeKompleta else !haltisProEraro && !atingisPaĝlimon
        return KolektoRezulto(listo, kompleta, haltisProEraro, atingisPaĝlimon)
    }

    /**
     * HTML-fonto (kanalo sen RSS, sed kun `elsendojHtmlUrl` — ekz. radiofrei ekde 2026-11-22):
     * tiras la filtritan list-paĝon (pPAGE=1…), poste por ĉiu nova artikolo ĝian paĝon kaj
     * el ĝi la unuan mp3-URL-on. Frua halto ĉe jam arkivitaj id-oj NUR se la antaŭa rulo
     * estis kompleta ([antaŭeKompleta] — kiel kolektuElsendojn; CodeRabbit, PR #271).
     * La kruda HTML restas en la kaŝo (privata/kaŝo/) por `--kaŝo`-ruloj kaj testoj.
     *
     * Redonas [KolektoRezulto] kun fiask-/limflagoj kiel la RSS-vojo: artikol-fiasko
     * (paĝaFiasko) aŭ atingio de la HTML-limoj (30 list-paĝoj / 300 eroj —
     * atingisPaĝlimon) markas la kolekton nekompleta, por ke la arkiv-konto en main
     * ne estu kalkulita el nekompleta arkivo (CodeRabbit, PR #271).
     */
    internal fun kolektuElHtmlFonto(
        kanalo: dk.nordfalk.esperanto.domain.model.Kanalo,
        parsilo: RssParsilo,
        http: HttpClient,
        uzuKaŝon: Boolean,
        antaŭeKompleta: Boolean = false,
        privata: File = PRIVATA,
        publika: File = PUBLIKA,
    ): KolektoRezulto {
        val htmlFonto = HtmlFontoParsilo()
        val bazo = kanalo.htmlFontoUrl!!
        val kaŝoDir = File(privata, "kaŝo").apply { mkdirs() }
        val arkivaDosiero = arkivaDosiero(kanalo, publika)
        val arkivaTeksto = if (arkivaDosiero.isFile) arkivaDosiero.readText() else null
        val konataj = arkivaTeksto?.let { t ->
            GUID_REGEX.findAll(t).map { it.groupValues[1].trim() }.toSet()
        }?.toMutableSet() ?: mutableSetOf()

        fun elŝutu(url: String, kaŝNomo: String): String {
            val kaŝo = File(kaŝoDir, kaŝNomo)
            if (uzuKaŝon && kaŝo.isFile) return kaŝo.readText()
            // HTTP-statuso DEVAS esti kontrolata (CodeRabbit, PR #271): erarpaĝo
            // (ekz. HTTP 500 kun HTML sen artikol-ligiloj) alie estus parsata kiel
            // malplena paĝo = natura fino, kaj parta kolekto markus sin kompleta.
            // Radio-frei redonas HTTP 200 kun malplena listo post la lasta paĝo
            // (kontrolita 2026-12-27 ĉe pPAGE=50/99), do strikta ne-2xx-kontrolo
            // estas sekura. Ĵeto propagas: list-paĝo → kanala eraro en main,
            // artikol-paĝo → la pokapa artikol-kapto markas paĝaFiasko.
            val bytes = runBlocking {
                http.prepareGet(url) {
                    timeout {
                        requestTimeoutMillis = 60_000
                        connectTimeoutMillis = 30_000
                        socketTimeoutMillis = 60_000
                    }
                }.execute { respondo ->
                    if (respondo.status.value !in 200..299) {
                        throw IllegalStateException("HTTP ${respondo.status.value}: $url")
                    }
                    respondo.bodyAsBytes()
                }
            }
            kaŝo.writeBytes(bytes)
            return String(bytes, Charsets.UTF_8)
        }

        val novaj = mutableListOf<dk.nordfalk.esperanto.domain.model.Elsendo>()
        var artikolFiasko = false
        var paĝo = 1
        while (paĝo <= MAKS_HTML_PAĜOJ) {
            val url = if (paĝo == 1) bazo else "$bazo${if ('?' in bazo) '&' else '?'}pPAGE=$paĝo"
            val html = elŝutu(url, "${kanalo.slug}-listo-$paĝo.html")
            val eroj = htmlFonto.parsuListon(html, kanalo.slug, bazo)
            if (eroj.isEmpty()) break // natura fino (malplena list-paĝo)
            // Sen kompleta antaŭa rulo kolektu ĈIUJ-n nekonatan eron de la paĝo
            // (filter anstataŭ takeWhile) kaj ne haltu frue — alie la arkiv-konto
            // estus kalkulita el nekompleta arkivo (CodeRabbit, PR #271).
            val novajEroj = if (antaŭeKompleta) eroj.takeWhile { it.id !in konataj }
            else eroj.filter { it.id !in konataj }
            if (novajEroj.isEmpty()) {
                if (antaŭeKompleta) break // ĉio jam arkivita — frua halto
                paĝo++
                continue
            }
            for (ero in novajEroj) {
                try {
                    val artikolo = elŝutu(ero.retpaĝoUrl, "${kanalo.slug}-artikolo-${ero.id.substringAfter(':')}.html")
                    val fluo = htmlFonto.eltiruFluon(artikolo)
                    if (fluo == null) {
                        // A8: neniam silente — la ero simple ne aperos en la fluo
                        logw("ArkivKonstruilo", "${kanalo.slug}: ${ero.id} (“${ero.titolo}”) — neniu mp3 trovita, preterlasita")
                        continue
                    }
                    novaj.add(
                        dk.nordfalk.esperanto.domain.model.Elsendo(
                            id = ero.id,
                            kanaloSlug = kanalo.slug,
                            kanaloNomo = kanalo.nomo,
                            titolo = ero.titolo,
                            priskribo = ero.priskribo,
                            dato = ero.dato ?: "1970-01-01",
                            fluo = fluo,
                            retpaĝoUrl = ero.retpaĝoUrl,
                        )
                    )
                    konataj.add(ero.id)
                } catch (e: Exception) {
                    // Regulo A4: unu artikolo ne haltigas la aliajn — sed la kolekto
                    // estas nekompleta (paĝaFiasko), do neniu arkiv-konto el ĝi
                    artikolFiasko = true
                    logw("ArkivKonstruilo", "${kanalo.slug}: artikolo ${ero.id} fiaskis — daŭrigas kun la sekva", e)
                }
            }
            // Frua halto ĉe jam arkivitaj eroj nur kun kompleta antaŭa rulo (supre)
            if (novajEroj.size < eroj.size && antaŭeKompleta) break
            paĝo++
        }
        // Kunfandu kun la malnova arkivo (kiel kolektuElsendojn)
        val malnovaj = arkivaTeksto?.let { t ->
            runBlocking { parsilo.parsuRss(t, kanalo, deArkivo = true) }
        } ?: emptyList()
        val kunfanditaj = (novaj + malnovaj).distinctBy { it.id }.sortedByDescending { it.dato }
        // Ĉu la kolekto atingis la HTML-limojn? Tiam ĝi povas esti nekompleta —
        // la arkiv-konto ne rajtas esti kalkulita el ĝi (CodeRabbit, PR #271).
        val atingisPaĝlimon = paĝo > MAKS_HTML_PAĜOJ || kunfanditaj.size > MAKS_HTML_EROJ
        val kompleta = !artikolFiasko && !atingisPaĝlimon
        return KolektoRezulto(kunfanditaj.take(MAKS_HTML_EROJ), kompleta, artikolFiasko, atingisPaĝlimon)
    }

    /**
     * Riĉigas erojn per AI-rezulto: la originala priskribo restas unue (ĝi ĉiam
     * videbla), poste la kursivigita averto pri la AI-fonto kaj la rezumo mem.
     * Prioritato: preta rezumo el la rezumo-kaŝo (privata/rezumoj/ — LLM-prilaborita);
     * tia rezumo ĉiam uziĝas (ankaŭ ĉe longa originala priskribo, 2026-12-14).
     * Se mankas, ekstrakta rezumo el la kaŝita transskribo (privata/transkriptoj/)
     * nur ĉe priskribo malplena aŭ maks. [AI_PRISKRIBO_JE_LONGO_MALPLI_OL] signoj longa.
     * Transskriboj kaj rezumoj estas PRIVATAJ — la publika fluo ricevas nur la pretan
     * rezumon, konvertitan al HTML (legebla kiel la priskriboj de aliaj elsendoj).
     * Redonas: priskriboj (HTML) kaj titoloj (anstataŭaĵoj laŭ id — ekz. se la
     * originala titolo estas nur „<kanalo> <dato>“, oni uzas la temon el la rezumo).
     */
    internal fun riĉigu(
        kanalo: dk.nordfalk.esperanto.domain.model.Kanalo,
        elsendoj: List<dk.nordfalk.esperanto.domain.model.Elsendo>,
        privata: File = PRIVATA,
    ): Pair<Map<String, String>, Map<String, String>> {
        val priskriboj = mutableMapOf<String, String>()
        val titoloj = mutableMapOf<String, String>()
        for (e in elsendoj) {
            val krudaPriskribo = e.priskribo.orEmpty().trim()
            val nomo = transkriptoDosieroNomo(e.id)
            val rezumoDosiero = File(privata, "rezumoj/${kanalo.slug}/$nomo.txt")
            // (malplena 0-bajta rezumo-dosiero ne estas "preta" — tiaokaze uzu la transskripton)
            val rezumoPreta = rezumoDosiero.isFile && rezumoDosiero.length() > 0
            val jamEnArkivo = krudaPriskribo.contains(AI_AVERTO)
            // Jam riĉigita priskribo (re-legita el la arkivo) ne riĉiĝu duan fojon —
            // krom se preta rezumo el la rezumo-kaŝo anstataŭu la malnovan AI-sekcion (2026-12-15)
            if (jamEnArkivo && !rezumoPreta) continue
            // Longectesto validas nur por la ekstrahta vojo: preta rezumo el la
            // rezumo-kaŝo (2026-12-14) ĉiam anstataŭas/suplementas eĉ longan
            // originalan priskribon — ĝi estis intence prilaborita de la posedanto/agento.
            if (!rezumoPreta && !jamEnArkivo && krudaPriskribo.length > AI_PRISKRIBO_JE_LONGO_MALPLI_OL) continue
            val transkriptoDosiero = File(privata, "transkriptoj/${kanalo.slug}/$nomo.txt")
            var elRezumoKaŝo = false
            val kruda = when {
                rezumoPreta -> { elRezumoKaŝo = true; rezumoDosiero.readText() }
                transkriptoDosiero.isFile -> rezumMotoro.rezumu(transkriptoDosiero.readText(), e.titolo)
                else -> {
                    if (krudaPriskribo.isEmpty()) println("    ${e.id}: sen priskribo kaj sen transskribo — rezulto ne generita")
                    null
                }
            }
            if (!kruda.isNullOrBlank()) {
                // el la rezumo-kaŝo la unua linio estas la temo (titolo-stila), el la ekstrakta
                // rezumo ĝi estas nur la unua frazo de fluanta teksto
                val analizita = analizuRezumon(kruda, e.titolo, AI_AVERTO, unuaLinioTitolo = elRezumoKaŝo)
                // Se la ero jam estas arkivita kun AI-sekcio, forigu la malnovan averton+rezumon,
                // por ke la nova rezumo anstataŭu ĝin sen duobligi la originalan priskribon
                val originala = if (jamEnArkivo) foriguMalnovanAiBlokon(e) else (e.priskriboHtml ?: e.priskribo)
                // priskriboHtml jam estas HTML — transdonu ĝin tute senŝanĝe (ankaŭ etikedoj
                // ekster la blanklisto, ekz. <figure>); nur plata teksto iĝu <p>…</p>
                priskriboj[e.id] = kuniguPriskribonKunRezumo(originala, AI_AVERTO, analizita.priskriboHtml,
                    originalaJamHtml = e.priskriboHtml != null)
                analizita.titolo?.let { titoloj[e.id] = it }
            }
        }
        return priskriboj to titoloj
    }

    /**
     * Forigas la malnovan AI-blokon (averto + rezumo — ĉiam la lasta parto de la
     * priskribo) el arkivita ero, por ke nova rezumo el la rezumo-kaŝo anstataŭu ĝin.
     */
    private fun foriguMalnovanAiBlokon(e: dk.nordfalk.esperanto.domain.model.Elsendo): String {
        val html = e.priskriboHtml ?: e.priskribo.orEmpty()
        val i = html.indexOf(AI_AVERTO)
        if (i < 0) return html
        // en HTML la averto staras en sia propra <p><em>…</em></p> — forigu de tie ĝis la fino
        val p = html.lastIndexOf("<p>", i)
        return (if (p >= 0) html.substring(0, p) else html.substring(0, i)).trim()
    }

    /**
     * Dosiernomo por transskribo: la id (`<slug>:<guid>`) enhavas `/` kaj `:`, do
     * sanitarigita + 8-signa haketo (md5) por unikeco. La STT-flanko (Python) uzas la saman regulon.
     */
    fun transkriptoDosieroNomo(id: String): String {
        val sanitarigita = id.replace(Regex("[^A-Za-z0-9._-]"), "_").take(60)
        val haketo = java.security.MessageDigest.getInstance("MD5").digest(id.toByteArray())
            .joinToString("") { "%02x".format(it) }.take(8)
        return "${sanitarigita}_$haketo"
    }

    /**
     * Dosiernoma radiko por spegulata elsenda bildeto (ekde 2026-12):
     * `<kanalo-slug>_<dato>_<md5(id)[:8]>` — legebla kaj nature laŭdate
     * ordigita en la kanala dosierujo; la md5-finaĵo garantias unikecon
     * eĉ se du epizodoj dividas la saman nomon aŭ la fonto korektas sian daton.
     */
    fun bildetoRadiko(elsendo: dk.nordfalk.esperanto.domain.model.Elsendo): String =
        "${elsendo.kanaloSlug}_${elsendo.dato}_" + java.security.MessageDigest.getInstance("MD5")
            .digest(elsendo.id.toByteArray())
            .joinToString("") { "%02x".format(it) }.take(8)
}
