package dk.nordfalk.esperanto.domain.player

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dk.nordfalk.esperanto.domain.model.LudantoInformo
import dk.nordfalk.esperanto.domain.model.LudantoStato
import dk.nordfalk.esperanto.domain.model.Sonfonto
import dk.nordfalk.esperanto.AppStato
import dk.nordfalk.esperanto.data.repository.Agadoj
import dk.nordfalk.esperanto.data.repository.nesentemaUrlIdentigilo
import dk.nordfalk.esperanto.data.repository.LudiElsendoReceivilo
import dk.nordfalk.esperanto.logd
import dk.nordfalk.esperanto.loge
import dk.nordfalk.esperanto.logi
import dk.nordfalk.esperanto.logw
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/**
 * Android-implemento de LudiloRegilo per Media3 MediaController.
 *
 * La vera ExoPlayer vivas en la MediaSessionService (`EsperantoLudadoServo` en la
 * `androidApp`-modulo — atingebla per [Agadoj.LUDADO_SERVO], ĉar `shared` ne povas
 * referenci la klason rekte). Tiu ĉi klaso estas maldika prokso: ĝi konektiĝas al la
 * servo per MediaController kaj plusendas komandojn. Tiel la ludado daŭras en la fono
 * eĉ kiam la Activity detruiĝas.
 *
 * Estas **unu instanco por la tuta procezo** ([akiru]) — ne po Activity. [AppStato] kaj
 * [dk.nordfalk.esperanto.domain.player.LudvicoRegilo] tenas referencon dum la tuta procezo;
 * se ĉiu Activity kreus propran instancon (kaj liberigus ĝin en onDestroy), post rekreo la
 * LudvicoRegilo sendus komandojn al malkonektita MediaController kaj la UI observus instancon
 * kiu ne scias kion la servo ludas.
 *
 * La nuna [Sonfonto] vojaĝas kun la MediaItem (en `MediaMetadata.extras`, vidu [SonfontoKodilo]),
 * do ĉi tiu klaso rekonas ludadon komencitan de alia MediaController (ekz. [LudiElsendoReceivilo]).
 */
class ExoPlayerLudiloRegilo private constructor(context: Context) : LudiloRegilo {

    companion object {
        @Volatile private var instanco: ExoPlayerLudiloRegilo? = null

        /** La procez-nivela instanco — kreita ĉe la unua voko. */
        fun akiru(context: Context): ExoPlayerLudiloRegilo =
            instanco ?: synchronized(this) {
                instanco ?: ExoPlayerLudiloRegilo(context.applicationContext).also { instanco = it }
            }
    }
    private val _stato = MutableStateFlow(LudantoInformo(stato = LudantoStato.Haltita))
    override val stato: StateFlow<LudantoInformo> = _stato.asStateFlow()

    private var nunaFonto: Sonfonto? = null

    private val ĉefaFadeno = Handler(Looper.getMainLooper())

    private val appContext = context.applicationContext
    private val sessionToken = SessionToken(appContext, ComponentName(appContext, Agadoj.LUDADO_SERVO))
    private val controllerFuture = MediaController.Builder(appContext, sessionToken).buildAsync()
    private var controller: MediaController? = null

    /** Pleniĝas kiam la MediaController sukcese konektiĝis al la servo. */
    private val konektita = CompletableDeferred<Unit>()

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) { updateState() }
        override fun onIsPlayingChanged(isPlaying: Boolean) { updateState() }
        override fun onPlayerErrorChanged(error: PlaybackException?) {
            if (error != null) {
                // error.message povas enhavi la krudan fluo-URL-on (eble kun token) — nur loka logd;
                // al Sentry (logw) nur la klaso de la escepto
                logd("Ludilo", "Ludanta eraro: ${error::class.simpleName}: ${error.message}")
                logw("Ludilo", "Ludanta eraro: ${error::class.simpleName}")
            }
            updateState()
        }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // Alia MediaController (ekz. la sciigo "Ludi") eble ŝanĝis la ludatan aĵon
            val fonto = fontoDe(mediaItem)
            if (fonto != null && fonto != nunaFonto) {
                logi("Ludilo", "Ludata aĵo ŝanĝiĝis ekstere — nun: ${fonto::class.simpleName}")
                nunaFonto = fonto
                IcyTitoloRegistro.titolo = null
            }
            updateState()
        }
    }

    /** Legas la Sonfonton el la ekstraĵoj de MediaItem (null se mankas — ekz. malnova aĵo). */
    private fun fontoDe(mediaItem: MediaItem?): Sonfonto? =
        SonfontoKodilo.malkodigu(mediaItem?.mediaMetadata?.extras?.getString(SonfontoKodilo.ŜLOSILO))

    init {
        controllerFuture.addListener({
            try {
                val c = controllerFuture.get()
                controller = c
                c.addListener(listener)
                // La servo eble jam ludas (ekz. komencita de la sciigo) — rekonu kion
                if (nunaFonto == null) {
                    nunaFonto = fontoDe(c.currentMediaItem)
                    nunaFonto?.let { logi("Ludilo", "Servo jam ludas: ${it::class.simpleName}") }
                }
                updateState()
                konektita.complete(Unit)
                logi("Ludilo", "MediaController konektita al servo")
            } catch (e: Exception) {
                logw("Ludilo", "Malsukcesis konekti MediaController", e)
                konektita.completeExceptionally(e)
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    private fun getStreamUrl(fonto: Sonfonto): String = when (fonto) {
        is Sonfonto.RektaKanalo -> fonto.kanalo.rektaElsendaSonoUrl ?: ""
        is Sonfonto.ElsendoFonto -> fonto.elsendo.fluo
        is Sonfonto.LokaElsendo -> "file://${fonto.dosieroVojo}"
    }

    /**
     * Konstruas MediaMetadata por la sciigo (titolo + emblemo).
     */
    private fun getMediaMetadata(fonto: Sonfonto): MediaMetadata {
        val builder = MediaMetadata.Builder()
            .setExtras(Bundle().apply { putString(SonfontoKodilo.ŜLOSILO, SonfontoKodilo.kodigu(fonto)) })
        when (fonto) {
            is Sonfonto.RektaKanalo -> {
                builder.setTitle(fonto.kanalo.nomo)
                fonto.kanalo.emblemoUrl?.let { builder.setArtworkUri(Uri.parse(it)) }
            }
            is Sonfonto.ElsendoFonto -> {
                builder.setTitle(fonto.elsendo.titolo)
                fonto.elsendo.kanaloNomo?.let { builder.setArtist(it) }
                fonto.elsendo.bildoUrl?.let { builder.setArtworkUri(Uri.parse(it)) }
            }
            is Sonfonto.LokaElsendo -> {
                builder.setTitle(fonto.elsendo.titolo)
                fonto.elsendo.kanaloNomo?.let { builder.setArtist(it) }
                fonto.elsendo.bildoUrl?.let { builder.setArtworkUri(Uri.parse(it)) }
            }
        }
        return builder.build()
    }

    private fun updateState() {
        val c = controller ?: return
        // Se eraro ekzistas, konservu Eraro-staton — onPlaybackStateChanged(STATE_IDLE)
        // vokas updateState() tuj post onPlayerErrorChanged kaj povus superskribi Eraro per Haltita.
        // StateFlow estas conflated, do la kolektanto povus maltrafi Eraro se ni ne gardas ĝin ĉi tie.
        // Escepto: post halti() (stop + clearMediaItems) la playerError RESTAS — Media3 1.5.1
        // ne nuligas ĝin (nur prepare() faras) — kaj onMediaItemTransition(null) vokus updateState().
        // Sen la mediaItemCount-gardilo la stato iĝus Eraro anstataŭ Haltita, kaj LudvicoRegilo
        // reprovo-lanĉus: la muziko rekomenciĝus post ol la uzanto premis "Halti" (PR #89).
        val error = c.playerError
        val ludantoStato = if (c.mediaItemCount == 0) {
            LudantoStato.Haltita
        } else if (error != null) {
            LudantoStato.Eraro(error.message ?: "Nekonata eraro", reprovebla = estasReproveblaEraro(error))
        } else when (c.playbackState) {
            Player.STATE_READY -> if (c.isPlaying) LudantoStato.Ludas else LudantoStato.Haltita
            Player.STATE_BUFFERING -> LudantoStato.Konektas
            Player.STATE_ENDED -> LudantoStato.Finita
            Player.STATE_IDLE -> LudantoStato.Haltita
            else -> LudantoStato.Haltita
        }
        // Stato IĜIS Haltita (ekz. halto el la ludada sciigo — Media3 direktas
        // CMD_STOP al la player, preter nia halti()) → ankaŭ haltigu rezervan alarm-sonon.
        // Nur ĉe TRANSICIO al Haltita: ĉe la unua updateState() post la konekto
        // la stato estas Haltita kun malplena ludlisto — se rezerva vokosono
        // ĵus startis (freŝa procezo, pura-rezerva-kazo de la vekhorloĝo), ĝi
        // tiam estus ĉesigita kaj la alarmo restus silenta.
        if (ludantoStato is LudantoStato.Haltita && _stato.value.stato !is LudantoStato.Haltita) haltuAlarmVokosonon()
        _stato.value = LudantoInformo(
            stato = ludantoStato,
            nunaFonto = nunaFonto,
            pozicioMs = c.currentPosition,
            daŭroMs = if (c.duration > 0) c.duration else 0,
            estasRekta = nunaFonto is Sonfonto.RektaKanalo,
            // La ICY StreamTitle de rekta elsendo venas de la servo per la procez-nivela
            // registro (la MediaSession ne plusendas onMetadata al la MediaController);
            // la ĉiusekunda enketado vokas updateState(), do la titolo aperas ene de ~1 s.
            nunLudataTitolo = if (nunaFonto is Sonfonto.RektaKanalo) IcyTitoloRegistro.titolo else null,
        )
    }

    override suspend fun fiksiFonton(fonto: Sonfonto, komencoPozicioMs: Long) = withContext(Dispatchers.Main) {
        nunaFonto = fonto
        IcyTitoloRegistro.titolo = null
        konektita.await()
        val url = getStreamUrl(fonto)
        logi("Ludilo", "Fiksas fonton al: ${nesentemaUrlIdentigilo(url)}")
        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .setMediaMetadata(getMediaMetadata(fonto))
            .build()
        controller?.setMediaItem(mediaItem, komencoPozicioMs)
        controller?.prepare()
        _stato.value = LudantoInformo(
            stato = LudantoStato.Konektas,
            nunaFonto = fonto,
            pozicioMs = komencoPozicioMs,
            daŭroMs = 0,
            estasRekta = fonto is Sonfonto.RektaKanalo,
        )
    }

    override fun ludi() { ĉefaFadeno.post { controller?.play() } }
    override fun paŭzigi() { ĉefaFadeno.post { controller?.pause() } }
    override fun halti() {
        ĉefaFadeno.post {
            controller?.stop()
            controller?.clearMediaItems()
        }
        nunaFonto = null
        IcyTitoloRegistro.titolo = null
        // Ankaŭ haltigu rezervan alarm-sonon — en la pura-rezerva-kazo la
        // ExoPlayer neniam startis, do nur ĉi tiu hoko povas haltigi la sonon.
        haltuAlarmVokosonon()
        _stato.value = LudantoInformo(stato = LudantoStato.Haltita)
    }
    override fun saltiAl(pozicioMs: Long) { ĉefaFadeno.post { controller?.seekTo(pozicioMs) } }

    /**
     * La laŭteco-regilo uzas la **sisteman** muzikfluan laŭtecon (AudioManager.STREAM_MUSIC),
     * kiel en la malnova apo — ne la ludilan laŭtecon de ExoPlayer. Tiel la montrilo
     * kongruas kun tio, kion faras la hardvaraj laŭteco-klavoj.
     */
    private val audioManager get() = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /** Frakcio (0..1) de la sistema muzikflua laŭteco. */
    private fun leguSistemanLaŭtecon(): Float {
        val maks = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (maks <= 0) return 1f
        return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maks
    }

    private val skopo = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _laŭteco = MutableStateFlow(leguSistemanLaŭtecon())
    override val laŭteco: StateFlow<Float> = _laŭteco.asStateFlow()
    private var laŭtecoEnketoJob: Job? = null
    private var pozicioEnketoJob: Job? = null

    init {
        // Enketu la sisteman laŭtecon ĉiun sekundon dum la UI observas ĝin,
        // por ke la regilo sekvu ŝanĝojn de la hardvaraj klavoj (kiel la malnova apo).
        skopo.launch {
            _laŭteco.subscriptionCount.collect { n ->
                if (n > 0 && laŭtecoEnketoJob == null) {
                    laŭtecoEnketoJob = skopo.launch {
                        while (isActive) {
                            _laŭteco.value = leguSistemanLaŭtecon()
                            delay(1000)
                        }
                    }
                } else if (n == 0) {
                    laŭtecoEnketoJob?.cancel()
                    laŭtecoEnketoJob = null
                }
            }
        }

        // Pozicio-ĝisdatigo: updateState() vokiĝas nur ĉe ludant-eventoj, do dum
        // normala ludado la pozicio frostus. Enketu ĉiun sekundon dum la UI observas
        // la staton kaj la ludilo ludas — tio movigas la ŝovilon kaj ankaŭ
        // ĝustigas la pozicio-persistigon de LudvicoRegilo (ĉiu 5 s).
        skopo.launch {
            _stato.subscriptionCount.collect { n ->
                if (n > 0 && pozicioEnketoJob == null) {
                    pozicioEnketoJob = skopo.launch {
                        while (isActive) {
                            ĉefaFadeno.post { if (controller?.isPlaying == true) updateState() }
                            delay(1000)
                        }
                    }
                } else if (n == 0) {
                    pozicioEnketoJob?.cancel()
                    pozicioEnketoJob = null
                }
            }
        }
    }

    override fun fiksiLaŭtecon(volumeno: Float) {
        val frakcio = volumeno.coerceIn(0f, 1f)
        ĉefaFadeno.post {
            try {
                val maks = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audioManager.setStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    (frakcio * maks).roundToInt(),
                    AudioManager.FLAG_SHOW_UI,
                )
            } catch (e: Exception) {
                loge("Ludilo", "Ne eblis agordi la sisteman laŭtecon", e)
            }
        }
        _laŭteco.value = frakcio
    }
}

/**
 * Procez-nivela registro de la ICY `StreamTitle` de la ludata rekta elsendo.
 *
 * La servo (EsperantoLudadoServo) ricevas la ICY-metadatumojn rekte de la ExoPlayer
 * (`Player.Listener.onMetadata` → [androidx.media3.extractor.metadata.icy.IcyInfo]),
 * sed la MediaSession ne plusendas la krudan `onMetadata`-eventon al la MediaController.
 * Tial la servo skribas la titolon ĉi tien, kaj [ExoPlayerLudiloRegilo] legas ĝin
 * en sia ĉiusekunda `updateState()`.
 */
object IcyTitoloRegistro {
    @Volatile
    var titolo: String? = null
}
