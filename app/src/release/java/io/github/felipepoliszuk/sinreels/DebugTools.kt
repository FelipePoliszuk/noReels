package io.github.felipepoliszuk.sinreels

import android.accessibilityservice.AccessibilityService

/** En la versión final no hay herramientas de inspección. */
object DebugTools {
    fun attach(service: AccessibilityService) = Unit

    fun detach() = Unit

    fun log(message: String) = Unit
}
