package io.github.felipepoliszuk.sinreels

import android.content.Context

/** Las opciones que se eligen en la pantalla de la app. */
data class Options(
    /** Ocultar la pestaña de Reels de la barra de abajo. */
    val hideReelsTab: Boolean,
    /** Que la lupa abra directo el buscador, sin mostrar la grilla de explorar. */
    val searchOpensSearchBox: Boolean,
    /** Dejar ver un reel que alguien manda por mensaje directo. */
    val allowReelsFromChats: Boolean,
)

class Prefs(context: Context) {
    private val prefs = context.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    var hideReelsTab: Boolean
        get() = prefs.getBoolean(HIDE_REELS_TAB, true)
        set(value) = prefs.edit().putBoolean(HIDE_REELS_TAB, value).apply()

    var searchOpensSearchBox: Boolean
        get() = prefs.getBoolean(SEARCH_OPENS_SEARCH_BOX, true)
        set(value) = prefs.edit().putBoolean(SEARCH_OPENS_SEARCH_BOX, value).apply()

    var allowReelsFromChats: Boolean
        get() = prefs.getBoolean(ALLOW_REELS_FROM_CHATS, false)
        set(value) = prefs.edit().putBoolean(ALLOW_REELS_FROM_CHATS, value).apply()

    fun options() = Options(hideReelsTab, searchOpensSearchBox, allowReelsFromChats)

    private companion object {
        const val HIDE_REELS_TAB = "ocultar_pestana_reels"
        const val SEARCH_OPENS_SEARCH_BOX = "lupa_abre_buscador"
        const val ALLOW_REELS_FROM_CHATS = "permitir_reels_de_chats"
    }
}
