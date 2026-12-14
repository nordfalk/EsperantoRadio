package dk.nordfalk.esperanto.data.repository

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dk.nordfalk.esperanto.data.config.IntentŜlosilo
import dk.nordfalk.esperanto.data.config.KanalAgordoLeganto
import dk.nordfalk.esperanto.data.config.alKanalo
import dk.nordfalk.esperanto.data.config.appContext
import dk.nordfalk.esperanto.data.config.kreuSettings
import dk.nordfalk.esperanto.data.config.leguAgordonKunRezervo
import dk.nordfalk.esperanto.data.config.leguPakititanKanalkonfiguron
import dk.nordfalk.esperanto.data.parser.RssParsilo
import dk.nordfalk.esperanto.domain.model.Elsendo
import dk.nordfalk.esperanto.domain.model.Kanalo
import dk.nordfalk.esperanto.logi
import dk.nordfalk.esperanto.loge
import dk.nordfalk.esperanto.logw
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.delay

/**
 * Fona Worker kiu periode kontrolas ŝatatajn kanalojn por novaj elsendoj.
 *
 * Skedita per WorkManager ĉe 7:00 kaj 16:00 (±1h). Por ĉiu ŝatata kanalo:
 * 1. Elŝutas la RSS-fluon
 * 2. Filtras novajn elsendojn (ne viditaj)
 * 3. Kreas sciigon por ĉiu nova elsendo
 *
 * La sciigo havas du agojn:
 * - Klako sur la sciigo → malfermas la elsendon en la apo
 * - "Ludi" butono → komencas ludi la elsendon rekte
 */
class NovajElsendojKontroloWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    companion object {
        const val SCIIGO_KANALO_ID = "novaj_elsendoj"
        const val EXTRA_ELSENDO_ID = "elsendo_id"
        const val EXTRA_ELSENDO_TITOLO = "elsendo_titolo"
        const val EXTRA_ELSENDO_FLUO = "elsendo_fluo"
        const val EXTRA_ELSENDO_DATO = "elsendo_dato"
        const val EXTRA_ELSENDO_PRISKRIBO = "elsendo_priskribo"
        const val EXTRA_KANALO_SLUG = "kanalo_slug"
        const val EXTRA_KANALO_NOMO = "kanalo_nomo"
        const val EXTRA_BILDO_URL = "bildo_url"
        const val ACTION_LUDI_ELSENDON = "dk.nordfalk.esperanto.LUDI_ELSENDON"
        const val ACTION_MALFERMI_ELSENDON = "dk.nordfalk.esperanto.MALFERMI_ELSENDON"
        private const val VIDITAJ_KEY = SettingsKeys.VIDITAJ_ELSENDOJ
        private const val VIDITAJ_FLUOJ_KEY = SettingsKeys.VIDITAJ_FLUOJ
        private const val MAKS_VIDITAJ = 500

        /**
         * Enprocesa gardilo: la du planitaj laboroj (7:00/16:00) povas starti
         * samtempe; sen gardilo ambaŭ legus la saman viditan staton kaj sendus
         * duoblajn sciigojn (2026-12-14).
         */
        private val gardilo = NovajElsendojGardilo()

        /** Prefikso de la grup-ŝlosilo per-kanala: sciigoj de sama kanalo faldiĝas kune. */
        private const val GRUPA_PREFIKSO = "kanalo_"
    }

    /** La sciig-ID-oj senditaj de ĉi tiu rulo — protektas la registrejon kontraŭ la asinkrona notify() (vidu senduSciigon). */
    private val sciigojDeĈiRulo = mutableSetOf<Int>()

    override suspend fun doWork(): Result {
        if (!gardilo.provuEkpreni()) {
            logw("NovajElsendoj", "Alia Worker-rulo jam aktivas en ĉi tiu procezo — ĉi tiu rulo rezignas por eviti duoblajn sciigojn")
            return Result.success()
        }
        logi("NovajElsendoj", "=== Worker komencis ===")
        return try {
            val settings = kreuSettings()

            // Kontrolu ĉu sciigoj estas ŝaltitaj
            val sciigoj = settings.getBoolean(SettingsKeys.SCIIGOJ, true)
            if (!sciigoj) {
                logi("NovajElsendoj", "Sciigoj malŝaltitaj en agordoj — finas sen kontroli")
                return Result.success()
            }

            // Kontrolu sciigpermeson (Android 13+)
            if (!sciigPermesoDonita()) {
                logw("NovajElsendoj", "Sciigpermeso (POST_NOTIFICATIONS) mankas — aŭtomate malŝaltas sciigojn")
                settings.putBoolean(SettingsKeys.SCIIGOJ, false)
                return Result.success()
            }

            val plejStr = settings.getString(SettingsKeys.PLEJŜATATAJ_KANALOJ, "")
            if (plejStr.isBlank()) {
                logi("NovajElsendoj", "Neniu ŝatata kanalo — finas")
                return Result.success()
            }
            val plejŝatataj = plejStr.split(",").toSet()
            logi("NovajElsendoj", "Kontrolas ${plejŝatataj.size} ŝatatajn kanalojn: $plejŝatataj")

            val kanaloj = leguAgordonKunRezervo(KanalAgordoLeganto(), ::leguPakititanKanalkonfiguron).kanaloj
                .map { it.alKanalo() }
                // + la persistigitaj PROPRAJ fontoj (el Settings — AppStato ne estas
                // inicialigita en la Worker-procezo; sen tio ŝatata propra kanalo
                // neniam ricevus sciigon pri novaj elsendoj)
                .plus(PersistaProprajFontojDeponejo(settings).observiProprajnFontojn().value)
                .distinctBy { it.slug }
                .filter { it.slug in plejŝatataj && it.podkastaRssUrl != null }
            if (kanaloj.isEmpty()) {
                logi("NovajElsendoj", "Neniu ŝatata kanalo kun RSS-fluo — finas")
                return Result.success()
            }
            logi("NovajElsendoj", "${kanaloj.size} kanaloj kun RSS-fluo: ${kanaloj.map { it.slug }}")

            val viditajIdoj = settings.getString(VIDITAJ_KEY, "")
                .let { if (it.isBlank()) mutableSetOf() else it.split(",").toMutableSet() }
            val viditajFluoj = settings.getString(VIDITAJ_FLUOJ_KEY, "")
                .let { if (it.isBlank()) mutableSetOf() else it.split(",").toMutableSet() }
            val unuaRulo = viditajIdoj.isEmpty()
            logi("NovajElsendoj", "${viditajIdoj.size} jam viditaj elsendoj (unuaRulo=$unuaRulo)")

            // CIO tra httpMotoro — sama motoro kiel la cetero de la apo.
            // AVERTO: se network_security_config iam re-havos domajno-esceptojn,
            // CIO paneigas por ĉiuj https-petoj (vidu HttpMotoro.android.kt).
            val httpKliento = HttpClient(httpMotoro) {
                install(HttpTimeout) { requestTimeoutMillis = 30_000; connectTimeoutMillis = 10_000 }
                // (PR #89) fiaskpaĝo (4xx/5xx) ne estu parsata kiel fluo —
                // la per-kanala catch sube protokolas kaj daŭrigas kun la aliaj kanaloj
                expectSuccess = true
            }
            val parsilo = RssParsilo(ArchiveOrgDosiernomoKaŝo(settings))
            var totalNovaj = 0

            for (kanalo in kanaloj) {
                try {
                    // nur la nesentema identigilo (gastiganto) — la URL povas enhavi sekretojn (PR #239)
                    logi("NovajElsendoj", "Kontrolas ${kanalo.slug}: ${nesentemaUrlIdentigilo(kanalo.podkastaRssUrl)}")
                    val respondo = httpKliento.get(kanalo.podkastaRssUrl!!).leguKorponLimigite()
                    logi("NovajElsendoj", "${kanalo.slug}: RSS-elŝuto kompleta — ${respondo.length} signoj")
                    val elsendoj = parsilo.parsuRss(respondo, kanalo) { httpKliento.get(it).bodyAsText() }
                    logi("NovajElsendoj", "${kanalo.slug}: ${elsendoj.size} elsendoj en RSS-fluo")
                    val plejNovaj = elsendoj.take(5)
                    // Unua rulo: semu viditajn SEN sciigi (evitas sciigo-ŝprucon pri ĉiuj ekzistantaj elsendoj)
                    if (unuaRulo) {
                        NovajElsendojLogiko.markuViditajn(plejNovaj, viditajIdoj, viditajFluoj)
                        persistuViditajn(settings, viditajIdoj, viditajFluoj)
                        logi("NovajElsendoj", "${kanalo.slug}: unua rulo — semas ${plejNovaj.size} viditajn, ne sciigas")
                        continue
                    }
                    val novaj = NovajElsendojLogiko.filtruNovajn(plejNovaj, viditajIdoj, viditajFluoj)
                    logi("NovajElsendoj", "${kanalo.slug}: ${novaj.size} novaj el ${plejNovaj.size} kontrolitaj")
                    for (elsendo in novaj) {
                        // Marku + persistu ANTAŬ ol sciigi: tiel eĉ kraŝo/retry
                        // ne produktas duoblan sciigon pri la sama elsendo.
                        NovajElsendojLogiko.markuViditajn(listOf(elsendo), viditajIdoj, viditajFluoj)
                        persistuViditajn(settings, viditajIdoj, viditajFluoj)
                        senduSciigon(elsendo, kanalo)
                        totalNovaj++
                        delay(200)
                    }
                    if (novaj.isEmpty()) NovajElsendojLogiko.markuViditajn(plejNovaj, viditajIdoj, viditajFluoj)
                    persistuViditajn(settings, viditajIdoj, viditajFluoj)
                } catch (e: Exception) {
                    logw("NovajElsendoj", "${kanalo.slug}: eraro dum kontrolado", e)
                }
            }

            httpKliento.close()
            if (viditajIdoj.size > MAKS_VIDITAJ) {
                viditajIdoj.retainAll(viditajIdoj.toList().takeLast(MAKS_VIDITAJ).toSet())
            }
            if (viditajFluoj.size > MAKS_VIDITAJ) {
                viditajFluoj.retainAll(viditajFluoj.toList().takeLast(MAKS_VIDITAJ).toSet())
            }
            persistuViditajn(settings, viditajIdoj, viditajFluoj)
            logi("NovajElsendoj", "=== Worker finis — $totalNovaj novaj elsendoj, ${viditajIdoj.size} viditaj total ===")
            Result.success()
        } catch (e: Exception) {
            loge("NovajElsendoj", "=== Worker paneis ===", e)
            Result.retry()
        } finally {
            gardilo.lasu()
        }
    }

    /** Persistas la viditajn arojn (id + fluo) — vokata antaŭ ĉiu sciigo kaj post ĉiu kanalo. */
    private fun persistuViditajn(settings: com.russhwolf.settings.Settings, idoj: Set<String>, fluoj: Set<String>) {
        settings.putString(VIDITAJ_KEY, idoj.joinToString(","))
        settings.putString(VIDITAJ_FLUOJ_KEY, fluoj.joinToString(","))
    }

    /** Kreskanta, persistita sciig-ID (PR #93) — komencas je 1000 por eviti kolizion kun aliaj ID-oj. */
    private fun novaSciigId(): Int {
        val settings = kreuSettings()
        // sekvaSciigId saltas la rezervitan zonon de la alarma sciigo (4710–4711) —
        // vidu SciigLimoj.kt; la serio povus iam atingi ĝin (plibonigo, 2026-10-24).
        val id = sekvaSciigId(settings.getInt(SettingsKeys.SCIIG_ID, 1000))
        settings.putInt(SettingsKeys.SCIIG_ID, id)
        return id
    }

    private suspend fun senduSciigon(elsendo: Elsendo, kanalo: Kanalo) {
        val ctx = appContext
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(SCIIGO_KANALO_ID, "Novaj elsendoj", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "Sciigoj pri novaj elsendoj el ŝatataj kanaloj" }
            )
        }

        fun pleniguEkstraĵojn(intent: Intent) = intent.apply {
            putExtra(EXTRA_ELSENDO_ID, elsendo.id)
            putExtra(EXTRA_ELSENDO_TITOLO, elsendo.titolo)
            putExtra(EXTRA_ELSENDO_FLUO, elsendo.fluo)
            putExtra(EXTRA_ELSENDO_DATO, elsendo.dato)
            putExtra(EXTRA_ELSENDO_PRISKRIBO, elsendo.priskribo)
            putExtra(EXTRA_KANALO_SLUG, kanalo.slug)
            putExtra(EXTRA_KANALO_NOMO, kanalo.nomo)
            putExtra(EXTRA_BILDO_URL, elsendo.bildoUrl)
        }

        // (PR #93) kreskanta persistita ID anstataŭ elsendo.id.hashCode() —
        // kolizio inter du ID-oj anstataŭigus la sciigon kaj la "Ludi"-PendingIntent
        // tiel estus direktita al la alia elsendo. Ĉiu sciigo estas unika okazo.
        val sciigId = novaSciigId()

        // Sciiglimoj (maks. 7 samtempaj, maks. 3 po kanalo): la plej malnovaj
        // malaperas. Perado kontraŭ nm.activeNotifications forigas el la
        // registrejo la sciigojn kiujn la uzanto jam forigis aŭ kiuj malaperis
        // (ekz. post restarto) — alikaze forigitaj sciigoj okupus la limojn.
        val settings = kreuSettings()
        // notify() kaj cancel() estas asinkronaj — la ĵus-sendota sciigo (kaj la
        // frato-sciigoj senditaj en la sama rulo, 200 ms inter ili) povas ankoraŭ ne
        // aperi en activeNotifications, kaj la ĵus-forigitaj povas ankoraŭ aperi.
        // Do: la registrejo filtrilo aldonas eksplikite ĉiujn ID-ojn de ĉi tiu rulo,
        // kaj la orfa-purigo ekskludas la ĵus-nuligitajn.
        val aktivajIdj = nm.activeNotifications.map { it.id }.toSet() + sciigojDeĈiRulo + sciigId
        sciigojDeĈiRulo.add(sciigId)
        val registrejo = leguSciigRegistrejon(settings).filter { it.sciigId in aktivajIdj }
        val limaRezulto = limiguSciigojn(registrejo, SciigRegistrejoEro(sciigId, kanalo.slug))
        limaRezulto.forigotaj.forEach { nm.cancel(it) }
        if (limaRezulto.forigotaj.isNotEmpty()) {
            logi("NovajElsendoj", "Sciiglimoj: forigas ${limaRezulto.forigotaj.size} malnovajn sciigojn (${limaRezulto.forigotaj})")
        }
        skribuSciigRegistrejon(settings, limaRezulto.aktivaj)
        puriguOrfajnGrupSumojn(nm, limaRezulto.forigotaj.toSet())

        val malfermiPI = PendingIntent.getActivity(
            ctx, sciigId,
            pleniguEkstraĵojn(
                Intent(ctx, Class.forName(Agadoj.CHEFA_AGADO)).apply {
                    action = ACTION_MALFERMI_ELSENDON
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    // (PR #89) la eksportita Activity kontrolas la nonce-on — sen ĝi
                    // iu ajn apliko povus forĝi la ekstraĵojn (phishing, ludi ajnan URI-on)
                    IntentŜlosilo.aldonuNomon(this)
                }
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val ludiPI = PendingIntent.getBroadcast(
            ctx, sciigId + 1,
            pleniguEkstraĵojn(
                Intent(ctx, LudiElsendoReceivilo::class.java).apply { action = ACTION_LUDI_ELSENDON }
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        nm.notify(
            sciigId,
            NotificationCompat.Builder(ctx, SCIIGO_KANALO_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(kanalo.nomo)
                .setContentText(elsendo.titolo)
                .setStyle(NotificationCompat.BigTextStyle().bigText(elsendo.titolo))
                .setAutoCancel(true)
                .setContentIntent(malfermiPI)
                .addAction(android.R.drawable.ic_media_play, "Ludi", ludiPI)
                .setGroup(grupoŜlosiloPor(kanalo.slug))
                .build()
        )
        logi("NovajElsendoj", "Sciigo sendita (${sciigId}): ${kanalo.nomo} — ${elsendo.titolo}")
        // La nombro de infanoj venas el la registrejo (ĝisdatigita supre), ne el
        // activeNotifications — tiu ĉi lasta povas ne speguli la ĵusan notify()
        // (asinkrona), kio povus lasi la unuan sciigon de kanalo sen suma sciigo.
        aktualiguGrupSumon(nm, settings, kanalo, limaRezulto.aktivaj.count { it.kanaloSlug == kanalo.slug })
    }

    /** Grup-ŝlosilo per-kanala: sciigoj de sama kanalo faldiĝas kune en la sciigoj. */
    private fun grupoŜlosiloPor(slug: String) = GRUPA_PREFIKSO + slug

    /**
     * Kreas aŭ ĝisdatigas la grup-suman sciigon de [kanalo] ("N novaj elsendoj") —
     * la kanala nomo montriĝas unufoje, kaj ĉiuj sciigoj de la kanalo faldiĝas sub ĝi.
     * La ID estas stabila po kanalo ([sumoSciigIdPorKanalo]), do la sumo ĝisdatiĝas
     * anstataŭ stakiĝi. Kiam la grupo ne plu havas infanojn ([nInfanoj] == 0),
     * la sumo foriĝas.
     */
    private suspend fun aktualiguGrupSumon(
        nm: NotificationManager,
        settings: com.russhwolf.settings.Settings,
        kanalo: Kanalo,
        nInfanoj: Int,
    ) {
        val ctx = appContext
        val grupoŜlosilo = grupoŜlosiloPor(kanalo.slug)
        val sumoId = sumoSciigIdPorKanalo(settings, kanalo.slug)
        if (nInfanoj == 0) {
            nm.cancel(sumoId)
            logi("NovajElsendoj", "Grupa sumo forigita (neniuj infanoj): ${kanalo.nomo}")
            return
        }
        val teksto = if (nInfanoj == 1) "1 nova elsendo" else "$nInfanoj novaj elsendoj"
        val malfermiApion = PendingIntent.getActivity(
            ctx,
            sumoId,
            Intent(ctx, Class.forName(Agadoj.CHEFA_AGADO))
                .apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        nm.notify(
            sumoId,
            NotificationCompat.Builder(ctx, SCIIGO_KANALO_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(kanalo.nomo)
                .setContentText(teksto)
                .setGroup(grupoŜlosilo)
                .setGroupSummary(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(malfermiApion)
                .build(),
        )
        logi("NovajElsendoj", "Grupa sumo ĝisdatigita ($nInfanoj infanoj): ${kanalo.nomo}")
    }

    /**
     * Forigas orfajn grup-sumajn sciigojn — kanalajn sumojn, kiuj ne plu havas
     * infanojn (ekz. post la sciiglimoj forigis la lastajn sciigojn de kanalo).
     * [ĵusNuligitajIdj] estas la sciigoj ĵus nuligitaj per `nm.cancel()` —
     * cancel() estas asinkrona, do ili povas ankoraŭ aperi en activeNotifications
     * kaj devas esti ekskluditaj el la infan-nombrado.
     */
    private fun puriguOrfajnGrupSumojn(nm: NotificationManager, ĵusNuligitajIdj: Set<Int>) {
        val aktivaj = nm.activeNotifications.filter { it.id !in ĵusNuligitajIdj }
        val estasKanalaSciigo = { sbn: android.service.notification.StatusBarNotification ->
            NotificationCompat.getGroup(sbn.notification)?.startsWith(GRUPA_PREFIKSO) == true
        }
        val infanajGrupoj = aktivaj
            .filter { estasKanalaSciigo(it) && (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
            .mapTo(mutableSetOf()) { NotificationCompat.getGroup(it.notification)!! }
        aktivaj
            .filter { estasKanalaSciigo(it) && (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0 }
            .filter { it.notification.group !in infanajGrupoj }
            .forEach {
                nm.cancel(it.id)
                logi("NovajElsendoj", "Orfa grup-suma sciigo forigita (id=${it.id}, grupo=${it.notification.group})")
            }
    }

}
