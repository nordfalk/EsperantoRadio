package dk.nordfalk.esperanto.server

import dk.nordfalk.esperanto.logw
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Inkrementa stato de la arkiv-konstruilo (unu rulo = unu aktualigo). */
@Serializable
data class Stato(
    val lastaRulo: String = "",
    val kanaloj: Map<String, KanalStato> = emptyMap(),
)

@Serializable
data class KanalStato(
    val lastaSukceso: String = "",
    val nombroDaElsendoj: Int = 0,
    val lastaEraro: String = "",
    /** Ĉu la lasta kolekto de paginacio-fluo establis KOMpletan kovron de la fluo
     *  (legita ĝis la fino sen paĝ-eraro). Nur tiam rajtas la sekva kuro frue haltigi
     *  post 3 tute arkivitaj paĝoj — alie parta arkivo neniam kompletiĝus (2026-12-05). */
    val paginacioKompleta: Boolean = false,
)

object StatoLeganto {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun legu(dosiero: File): Stato =
        if (dosiero.isFile) runCatching { json.decodeFromString<Stato>(dosiero.readText()) }
            .getOrElse { e ->
                // Koruptita stato.json ne estu silente nuligita (A8) — startu malplena.
                logw("StatoLeganto", "neledebla ${dosiero.name} — uzas malplenan staton", e)
                Stato()
            }
        else Stato()

    fun skribu(dosiero: File, stato: Stato) {
        dosiero.parentFile.mkdirs()
        dosiero.writeText(json.encodeToString(stato))
    }
}
