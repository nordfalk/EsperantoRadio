package dk.nordfalk.esperanto.data.parser

import dk.nordfalk.esperanto.domain.model.Kanalo
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RssParsiloProtokoloTest {

    @Test
    fun nevalidaModeloAperasEnProtokoloEĉKiamLiteraloMankas() {
        val originalaEraro = System.err
        val kapto = ByteArrayOutputStream()
        try {
            System.setErr(PrintStream(kapto, true, "UTF-8"))
            val kanalo = Kanalo(
                slug = "ekzemplo",
                nomo = "Ekzemplo",
                puriguModeloj = listOf("?*ekzemplo"),
            )

            assertEquals("nenio", RssParsilo().puriguPerModeloj("nenio", kanalo))
        } finally {
            System.setErr(originalaEraro)
        }

        assertTrue(
            kapto.toString("UTF-8").contains("Nevalida purig-modelo por ekzemplo: ?*ekzemplo"),
            "Nevalida regex devas aperi en la protokolo eĉ kiam la antaŭfiltrilo preterlasus ĝin: $kapto",
        )
    }
}
