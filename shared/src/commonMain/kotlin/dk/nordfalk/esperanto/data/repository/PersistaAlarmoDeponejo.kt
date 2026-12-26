package dk.nordfalk.esperanto.data.repository

import dk.nordfalk.esperanto.domain.model.Alarmo
import dk.nordfalk.esperanto.domain.repository.AlarmoDeponejo
import dk.nordfalk.esperanto.loge
import dk.nordfalk.esperanto.logi
import dk.nordfalk.esperanto.logw
import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Persista AlarmoDeponejo. Uzas multiplatform-settings kun JSON-serializo.
 *
 * - Se persistitaj alarmoj ekzistas, ili estas ŝargitaj ĉe starto.
 * - Se ne, la sugestoj estas montritaj (malaktivaj).
 * - Ĉiu ŝanĝo estas tuj persistita.
 */
class PersistaAlarmoDeponejo(
    private val settings: Settings,
    sugestoj: List<Alarmo> = emptyList(),
    private val skedilo: AlarmoSkedilo? = null,
) : AlarmoDeponejo {

    private val json = Json { ignoreUnknownKeys = true }

    private val sugestoj = sugestoj.map { it.copy(aktiva = false) }
    private var nextId = 1000

    private val _alarmoj = MutableStateFlow<List<Alarmo>>(legu())

    override fun observiAlarmojn(): StateFlow<List<Alarmo>> = _alarmoj.asStateFlow()

    private fun legu(): List<Alarmo> {
        val str = settings.getString(SettingsKeys.ALARMOJ, "")
        if (str.isBlank()) {
            // Unua fojo — montru sugestojn
            if (sugestoj.isNotEmpty()) {
                // Certigu unikajn ID-ojn
                val uzitajIdj = mutableSetOf<Int>()
                val unikaj = sugestoj.map { s ->
                    var id = s.id
                    while (id in uzitajIdj) {
                        logi("AlarmoDeponejo", "ID-kolizio por $s — atribuas novan")
                        id = nextId++
                    }
                    uzitajIdj.add(id)
                    s.copy(id = id)
                }
                nextId = maxOf(nextId, (uzitajIdj.maxOrNull() ?: 0) + 1)
                logi("AlarmoDeponejo", "Montras ${unikaj.size} sugestojn (malaktivaj, nenio persistita)")
                return unikaj
            }
            return emptyList()
        }
        return try {
            val alarmoj = json.decodeFromString(ListSerializer(Alarmo.serializer()), str)
            nextId = maxOf(nextId, (alarmoj.maxOfOrNull { it.id } ?: 0) + 1)
            logi("AlarmoDeponejo", "Sarĝis ${alarmoj.size} persistitajn alarmojn")
            alarmoj
        } catch (e: Exception) {
            loge("AlarmoDeponejo", "Ne eblis legi persistitajn alarmojn", e)
            // (PR #95) konservu la krudan valoron kiel rezervon — sen tio la sekvaj
            // persistu()-vokoj (ekigis/krei/ŝalti) anstataŭigas ĝin kaj la uzantaj
            // alarmoj estas definitive perditaj. Kun la rezervo ili estas reakireblaj.
            try {
                settings.putString(SettingsKeys.ALARMOJ_REZERVO, str)
            } catch (e2: Exception) {
                loge("AlarmoDeponejo", "Ne eblis skribi la alarman rezervon", e2)
            }
            sugestoj
        }
    }

    private fun persistu() {
        val str = json.encodeToString(ListSerializer(Alarmo.serializer()), _alarmoj.value)
        settings.putString(SettingsKeys.ALARMOJ, str)
    }

    /**
     * JSON-formo de unu alarmo (la sama kampo-ordo kaj nomoj kiel en la
     * konfiguracio „sugestoj_por_alarmoj“) — por la informaj protokoloj ĉe
     * alarm-ŝanĝoj (krei/ĝisdatigi/baskuli/forigi). Interna por testoj.
     */
    internal fun alarmJson(alarmo: Alarmo): String =
        json.encodeToString(Alarmo.serializer(), alarmo)

    override suspend fun krei(alarmo: Alarmo) {
        val nova = alarmo.copy(id = nextId++)
        _alarmoj.value = _alarmoj.value + nova
        persistu()
        skedilo?.skedi(nova)
        logi("AlarmoDeponejo", "Kreis: ${nova.tempoTeksto} ${nova.ripetoTeksto} → ${nova.kanaloSlug} (nova id=${nova.id})")
        logi("AlarmoDeponejo", "Alarmo-JSON: ${alarmJson(nova)}")
    }

    override suspend fun ĝisdatigi(alarmo: Alarmo) {
        skedilo?.malplani(alarmo.id)
        _alarmoj.value = _alarmoj.value.map { if (it.id == alarmo.id) alarmo else it }
        persistu()
        if (alarmo.aktiva) skedilo?.skedi(alarmo) else skedilo?.malplani(alarmo.id)
        logi("AlarmoDeponejo", "Ĝisdatigis: id=${alarmo.id} tempo=${alarmo.tempoTeksto}")
        logi("AlarmoDeponejo", "Alarmo-JSON: ${alarmJson(alarmo)}")
    }

    override suspend fun forigi(alarmoId: Int) {
        val antaŭa = _alarmoj.value.find { it.id == alarmoId }
        skedilo?.malplani(alarmoId)
        _alarmoj.value = _alarmoj.value.filter { it.id != alarmoId }
        persistu()
        logi("AlarmoDeponejo", "Forigis: id=$alarmoId tempo=${antaŭa?.tempoTeksto} — restas ${_alarmoj.value.size} alarmoj")
    }

    override suspend fun baskuliAktivon(alarmoId: Int) {
        _alarmoj.value = _alarmoj.value.map {
            if (it.id == alarmoId) it.copy(aktiva = !it.aktiva) else it
        }
        persistu()
        val alarmo = _alarmoj.value.find { it.id == alarmoId }
        if (alarmo != null) {
            if (alarmo.aktiva) skedilo?.skedi(alarmo) else skedilo?.malplani(alarmoId)
        }
        logi("AlarmoDeponejo", "Baskulis: id=$alarmoId tempo=${alarmo?.tempoTeksto} → ${if (alarmo?.aktiva == true) "aktiva" else "malaktiva"}")
        if (alarmo != null) logi("AlarmoDeponejo", "Alarmo-JSON: ${alarmJson(alarmo)}")
    }

    /**
     * Vokata kiam alarmo ĵus ekigis (el AlarmoReceivilo).
     * - Unufoja alarmo (ripeto == 0): malaktivigita kaj persistita — alie la UI montrus ĝin kiel ŝaltitan.
     * - Ripetanta alarmo: skedita por la sekva okazo (AlarmManager-alarmoj estas unufojaj).
     *
     * Ne `suspend` — vokebla sinkrone el BroadcastReceiver.onReceive.
     */
    fun ekigis(alarmoId: Int) {
        val alarmo = _alarmoj.value.find { it.id == alarmoId }
        when {
            alarmo == null -> logw(
                "AlarmoDeponejo",
                "Ekigis nekonatan aŭ forigitan alarmon $alarmoId — la ludado daŭras; probable stale re-deliverita alarmo",
            )
            !alarmo.aktiva -> logi("AlarmoDeponejo", "Ekigis malaktivan alarmon $alarmoId — nenio farenda")
            alarmo.ripeto == 0 -> {
                _alarmoj.value = _alarmoj.value.map { if (it.id == alarmoId) it.copy(aktiva = false) else it }
                persistu()
                logi("AlarmoDeponejo", "Unufoja alarmo $alarmoId ekigis — malaktivigita")
            }
            else -> {
                skedilo?.skedi(alarmo)
                logi("AlarmoDeponejo", "Ripetanta alarmo $alarmoId ekigis — skedita por la sekva okazo")
            }
        }
    }
}
