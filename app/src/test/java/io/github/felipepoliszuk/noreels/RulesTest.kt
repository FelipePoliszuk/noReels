package io.github.felipepoliszuk.noreels

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private val chatReel = setOf("sender_username_or_fullname", "sender_timestamp", "reply_bar_edittext")

    @Test
    fun unReelQueTeMandanPorChat() {
        assertTrue(Rules.isReelFromChat { it in chatReel })
    }

    @Test
    fun sinLaBarraParaResponderNoEsDeUnChat() {
        val visible = chatReel - "reply_bar_edittext"
        assertFalse(Rules.isReelFromChat { it in visible })
    }

    @Test
    fun losReelsSugeridosNoCuentanComoDelChat() {
        val visible = chatReel + "suggested_title"
        assertFalse(Rules.isReelFromChat { it in visible })
    }

    // Las cinco pestañas de la barra: si Instagram las esconde o no.
    private val allHidden = List(5) { true }

    @Test
    fun conUnaHojaAbiertaLaBarraEstaTapada() {
        assertTrue(Rules.behindSheet(allHidden) { true })
    }

    @Test
    fun alCerrarseLaHojaLaBarraVuelveAntesDeQueInstagramLaMuestre() {
        assertFalse(Rules.behindSheet(allHidden) { false })
    }

    @Test
    fun conLaBarraALaVistaNoHaceFaltaMirarLaHoja() {
        var looked = false
        assertFalse(Rules.behindSheet(List(5) { false }) { looked = true; true })
        assertFalse(Rules.behindSheet(listOf(true, false, true, true, true)) { looked = true; true })
        assertFalse(looked)
    }
}
