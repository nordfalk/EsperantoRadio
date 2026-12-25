package dk.nordfalk.esperanto.data.repository

import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.domain.model.ElŝutStato
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.writer
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Testoj por [KtorElŝutDeponejo] (desktopMain — la androidMain-dosiero estas preskaŭ identa).
 *
 * Ĉefa regres-testo: la komuna listo ([ElŝutDeponejo.observiElŝutojn]) devas montri
 * VIVAN progreson dum elŝuto. Antaŭe la map-ero restis frostita je la start-momentfoto
 * (0 %) ĝis kompletiĝo, do la ekrano «Elŝutoj» montris «Elŝutas… 0 %» kaj poste saltis
 * rekte al «Preta».
 *
 * La korpo estas duduona kaj regata per [CompletableDeferred]-oj, por ke la meza
 * stato estu determinisme observebla (ne vetkura).
 */
class KtorElŝutDeponejoTest {

    private val provizora: File = File.createTempFile("esperantoradio-elŝut-test", "").let { f ->
        f.delete()
        File(f.absolutePath + ".dir").apply { mkdirs() }
    }

    @AfterTest
    fun purigu() {
        provizora.deleteRecursively()
    }

    private val elsendo = Elsendo(
        id = "test:2024-01-01",
        kanaloSlug = "test",
        titolo = "Testa elsendo",
        fluo = "https://x.example/elsendo.mp3",
        dato = "2024-01-01"
    )

    /**
     * Korpo kiu unue skribas la unuan duonon, signalas [unuaDuonoSkribita], atendas
     * [lasuDuonon] kaj poste skribas la reston. Tiel la elŝuto ne povas kompletiĝi
     * antaŭ ol la testo liberigas ĝin.
     */
    private fun duonaKorpo(
        entute: Int,
        unuaDuonoSkribita: CompletableDeferred<Unit>,
        lasuDuonon: CompletableDeferred<Unit>
    ): ByteReadChannel {
        val duono = entute / 2
        val tasko = CoroutineScope(Dispatchers.IO).writer {
            channel.writeFully(ByteArray(duono))
            channel.flush()
            unuaDuonoSkribita.complete(Unit)
            lasuDuonon.await()
            channel.writeFully(ByteArray(entute - duono))
        }
        return tasko.channel
    }

    /** Atendas reale (ne virtual-tempe) ĝis la listo kontentigas [kondiĉo]. */
    private suspend fun atenduListanStaton(
        deponejo: KtorElŝutDeponejo,
        kondiĉo: (ElŝutStato?) -> Boolean
    ): ElŝutStato? {
        val viditaj = mutableListOf<String>()
        try {
            return withTimeout(10_000) {
                var stato: ElŝutStato? = null
                while (!kondiĉo(stato)) {
                    delay(10)
                    stato = deponejo.observiElŝutojn().value[elsendo.id]?.stato
                    if (viditaj.lastOrNull() != stato.toString()) viditaj.add(stato.toString())
                }
                stato
            }
        } catch (e: TimeoutCancellationException) {
            throw AssertionError("Tempolimo — viditaj listo-statoj: $viditaj", e)
        }
    }

    @Test
    fun listoMontrasVivanProgresonDumElŝuto() = runBlocking {
        val entute = 1_000_000
        val duono = (entute / 2).toLong()
        val unuaDuonoSkribita = CompletableDeferred<Unit>()
        val lasuDuonon = CompletableDeferred<Unit>()
        val motoro = MockEngine {
            respond(
                content = duonaKorpo(entute, unuaDuonoSkribita, lasuDuonon),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentLength, entute.toString())
            )
        }
        val deponejo = KtorElŝutDeponejo(HttpClient(motoro)) { provizora }

        deponejo.elŝuti(elsendo)
        unuaDuonoSkribita.await()

        // La listo devas montri la realan mezan progreson — ne frostitan je 0 %
        val meza = atenduListanStaton(deponejo) {
            it is ElŝutStato.Elŝutanta && it.elŝutitajBitokoj == duono
        }
        val mezaElŝutanta = assertIs<ElŝutStato.Elŝutanta>(meza)
        assertEquals(0.5f, mezaElŝutanta.progreso)
        assertEquals(entute.toLong(), mezaElŝutanta.totalajBitokoj)

        lasuDuonon.complete(Unit)

        val fina = atenduListanStaton(deponejo) { it is ElŝutStato.Preta }
        assertIs<ElŝutStato.Preta>(fina)
        val ero = deponejo.observiElŝutojn().value[elsendo.id]!!
        assertEquals(entute.toLong(), ero.dosierGrando)
        assertEquals(entute.toLong(), File(ero.dosieroVojo).length())
    }

    @Test
    fun listoMontrasVivanBitoknombronSenContentLength() = runBlocking {
        // Sen Content-Length la procento restas 0, sed la bitok-nombro devas vivi
        val entute = 1_000_000
        val duono = (entute / 2).toLong()
        val unuaDuonoSkribita = CompletableDeferred<Unit>()
        val lasuDuonon = CompletableDeferred<Unit>()
        val motoro = MockEngine {
            respond(
                content = duonaKorpo(entute, unuaDuonoSkribita, lasuDuonon),
                status = HttpStatusCode.OK
            )
        }
        val deponejo = KtorElŝutDeponejo(HttpClient(motoro)) { provizora }

        deponejo.elŝuti(elsendo)
        unuaDuonoSkribita.await()

        val meza = atenduListanStaton(deponejo) {
            it is ElŝutStato.Elŝutanta && it.elŝutitajBitokoj == duono
        }
        val mezaElŝutanta = assertIs<ElŝutStato.Elŝutanta>(meza)
        assertEquals(0f, mezaElŝutanta.progreso)
        assertEquals(0L, mezaElŝutanta.totalajBitokoj)

        lasuDuonon.complete(Unit)

        val fina = atenduListanStaton(deponejo) { it is ElŝutStato.Preta }
        assertEquals(ElŝutStato.Preta, fina)
    }

    @Test
    fun haltigoDumElŝutoLasasPauzita() = runBlocking {
        // Granda korpo, kiun la verkisto provizas kiel eble plej rapide: la leganto
        // (diska skribo) preskaŭ neniam atendas datumojn, do la nuligo trafas la
        // leg-buklon mem — ĝuste la kazo, kiun ensureActive() kaj la garditaj
        // update{} devas kapti (alie la elŝuto fariĝus "Eraro" aŭ "Preta").
        val entute = 256 * 1024 * 1024
        val verkistaSkopo = CoroutineScope(Dispatchers.IO)
        val motoro = MockEngine {
            respond(
                content = verkistaSkopo.writer {
                    val peco = ByteArray(1024 * 1024)
                    var skribitaj = 0
                    while (skribitaj < entute) {
                        channel.writeFully(peco)
                        skribitaj += peco.size
                    }
                }.channel,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentLength, entute.toString())
            )
        }
        val deponejo = KtorElŝutDeponejo(HttpClient(motoro)) { provizora }
        try {
            deponejo.elŝuti(elsendo)
            // Atendu, ke la legado vere kuru, poste haltigu tuj
            withTimeout(10_000) {
                while (true) {
                    val s = deponejo.observiElŝutojn().value[elsendo.id]?.stato
                    if (s is ElŝutStato.Elŝutanta && s.elŝutitajBitokoj > 0) break
                    delay(2)
                }
            }
            deponejo.haltigi(elsendo.id)
            // Atendu, ke la elŝuta korutino finu — signo: la parta dosiero forigiĝis
            val dosiernomo = sanigiDosiernomon(elsendo.id)
            val mp3 = File(provizora, "$dosiernomo.mp3")
            withTimeout(10_000) {
                while (mp3.exists()) delay(20)
            }
            delay(50) // marĝeno por eventuala lasta skribo
            assertEquals(ElŝutStato.Paŭzita, deponejo.observiElŝutojn().value[elsendo.id]?.stato)
            assertEquals(ElŝutStato.Paŭzita, deponejo.observiElŝutStaton(elsendo.id).value)
            // Neniu JSON-metadatumoj — parta dosiero ne estu konservita kiel kompleta
            assertTrue(!File(provizora, "$dosiernomo.json").exists())
        } finally {
            verkistaSkopo.cancel()
        }
    }

    @Test
    fun erareFermitaKanaloNeFariĝasPreta() = runBlocking {
        // Sen Content-Length kaj kun erare fermita korpo-kanalo la elŝuto devas
        // finiĝi per "Eraro" (kaj la parta dosiero forigiĝi), ne per "Preta".
        val unuaDuonoSkribita = CompletableDeferred<Unit>()
        val motoro = MockEngine {
            respond(
                content = CoroutineScope(Dispatchers.IO).writer {
                    channel.writeFully(ByteArray(500_000))
                    channel.flush()
                    unuaDuonoSkribita.complete(Unit)
                    // Ĵeto en la verkisto fermas la kanalon KUN la kaŭzo
                    throw IOException("simulita eraro")
                }.channel,
                status = HttpStatusCode.OK
            )
        }
        val deponejo = KtorElŝutDeponejo(HttpClient(motoro)) { provizora }
        deponejo.elŝuti(elsendo)
        unuaDuonoSkribita.await()
        val fina = atenduListanStaton(deponejo) { it is ElŝutStato.Eraro || it is ElŝutStato.Preta }
        assertIs<ElŝutStato.Eraro>(fina)
        val dosiernomo = sanigiDosiernomon(elsendo.id)
        assertTrue(!File(provizora, "$dosiernomo.json").exists())
        assertTrue(!File(provizora, "$dosiernomo.mp3").exists())
    }
}
