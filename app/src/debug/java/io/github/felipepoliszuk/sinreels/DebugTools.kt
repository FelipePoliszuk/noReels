package io.github.felipepoliszuk.sinreels

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Solo en la versión de prueba. Con
 * adb shell am broadcast -a io.github.felipepoliszuk.sinreels.DUMP -p io.github.felipepoliszuk.sinreels
 * escribe en logcat (etiqueta SinReelsDump) cómo está armada la pantalla, tal como la ve el servicio.
 */
object DebugTools {
    private const val ACTION = "io.github.felipepoliszuk.sinreels.DUMP"
    private const val TAG = "SinReelsDump"
    private var receiver: BroadcastReceiver? = null
    private var owner: AccessibilityService? = null

    fun attach(service: AccessibilityService) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = dump(service)
        }
        service.registerReceiver(r, IntentFilter(ACTION), Context.RECEIVER_EXPORTED)
        receiver = r
        owner = service
    }

    /** Para seguir en logcat (etiqueta SinReelsBar) qué pasa con la barra redibujada. */
    fun log(message: String) {
        Log.i("SinReelsBar", message)
    }

    fun detach() {
        receiver?.let { r -> owner?.runCatching { unregisterReceiver(r) } }
        receiver = null
        owner = null
    }

    private fun dump(service: AccessibilityService) {
        // Incluir también las vistas que la app marca como poco importantes para accesibilidad.
        service.serviceInfo = service.serviceInfo.apply {
            flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
        }
        Log.i(TAG, "BEGIN")
        for (window in service.windows) {
            val bounds = Rect().also { window.getBoundsInScreen(it) }
            Log.i(TAG, "WINDOW type=${window.type} active=${window.isActive} layer=${window.layer} $bounds title=${window.title}")
            if (window.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                window.root?.let { node(it, 0, intArrayOf(0)) }
            }
        }
        Log.i(TAG, "END")
    }

    private fun node(n: AccessibilityNodeInfo, depth: Int, count: IntArray) {
        if (count[0]++ > 4000) return
        val r = Rect().also { n.getBoundsInScreen(it) }
        val flags = buildString {
            if (n.isClickable) append('C')
            if (n.isSelected) append('S')
            if (n.isFocused) append('F')
            if (n.isScrollable) append('R')
            if (!n.isVisibleToUser) append('h')
        }
        val id = n.viewIdResourceName?.substringAfter(":id/") ?: ""
        val text = n.text?.toString()?.take(60)?.replace('\n', ' ') ?: ""
        val desc = n.contentDescription?.toString()?.take(80)?.replace('\n', ' ') ?: ""
        Log.i(TAG, "${" ".repeat(minOf(depth, 30))}${n.className?.toString()?.substringAfterLast('.')} id=$id t='$text' d='$desc' $flags ${r.toShortString()}")
        for (i in 0 until n.childCount) n.getChild(i)?.let { node(it, depth + 1, count) }
    }
}
