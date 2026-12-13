package io.github.felipepoliszuk.sinreels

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
}
