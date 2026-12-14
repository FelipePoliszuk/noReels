package io.github.felipepoliszuk.noreels

import android.accessibilityservice.AccessibilityService
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

class BlockerService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var overlays: Overlays? = null
    private var tabBar: TabBar? = null
    private lateinit var prefs: Prefs
    private var scanPending = false
    private var lastScanAt = 0L
    private var lastActionAt = 0L
    private val scanTask = Runnable {
        scanPending = false
        lastScanAt = SystemClock.uptimeMillis()
        scan()
    }

    override fun onServiceConnected() {
        overlays = Overlays(this)
        tabBar = TabBar(this, onReady = { requestScan(0) }, onTap = ::tapTab)
        prefs = Prefs(this)
        DebugTools.attach(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val fromInstagram = event.packageName?.toString() == Rules.INSTAGRAM
        // Lo que pasa en otras apps solo importa para sacar los tapados al salir de Instagram.
        // Si no hay ninguno, el evento se ignora sin leer nada de esa app.
        if (!fromInstagram && overlays?.isEmpty != false && tabBar?.isShowing != true) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> requestScan(0)
            // Con una hoja encima de la barra se mira enseguida, para volver a dibujarla apenas se va.
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ->
                if (fromInstagram) requestScan(if (tabBar?.isCovered == true) 0 else CONTENT_DELAY_MS)
        }
    }

    /**
     * Pide mirar la pantalla. Un cambio después de un rato quieto se mira enseguida; mientras
     * siguen llegando cambios, se mira como mucho una vez cada [delayMs].
     */
    private fun requestScan(delayMs: Long) {
        if (scanPending && delayMs > 0) return
        handler.removeCallbacks(scanTask)
        scanPending = true
        val wait = (lastScanAt + delayMs - SystemClock.uptimeMillis()).coerceIn(0, delayMs)
        handler.postDelayed(scanTask, wait)
    }

    private fun scan() {
        val overlays = overlays ?: return
        val tabBar = tabBar ?: return
        val windows = windows
        val app = windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isActive }
            ?: windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val root = app?.root
        if (app == null || root == null || root.packageName?.toString() != Rules.INSTAGRAM || systemUiOnTop(windows, app)) {
            overlays.clear()
            tabBar.clear()
            return
        }
        val screen = Rect().also { app.getBoundsInScreen(it) }
        // Nunca tapar la barra de navegación del sistema (atrás, inicio, recientes).
        navigationBarTop(windows, screen)?.let { screen.bottom = minOf(screen.bottom, it) }
        val result = Rules.scan(root, screen, isNight(), resources.displayMetrics.density, prefs.options())
        // Con la barra redibujada en pantalla, el hueco de la pestaña de Reels ya no hace falta.
        val barShown = tabBar.update(result.bar, app)
        overlays.show(if (barShown) result.covers.filter { it.key != Rules.REELS_TAB_COVER } else result.covers)
        // Mientras la barra se acomoda, se vuelve a mirar enseguida hasta que se queda quieta.
        if (tabBar.needsFollow) requestScan(FOLLOW_MS)
        if (result.leaveViewer) {
            goBack()
        } else {
            result.click?.let(::click)
        }
    }

    /** Una ventana del sistema angosta pegada al borde de abajo: la barra de navegación. */
    private fun navigationBarTop(windows: List<AccessibilityWindowInfo>, screen: Rect): Int? =
        windows.filter { it.type == AccessibilityWindowInfo.TYPE_SYSTEM }
            .map { Rect().also { r -> it.getBoundsInScreen(r) } }
            .filter { it.bottom >= screen.bottom && it.top > screen.top && it.height() < screen.height() / 4 }
            .minOfOrNull { it.top }

    /** La cortina de notificaciones u otra ventana del sistema tapa casi toda la app. */
    private fun systemUiOnTop(windows: List<AccessibilityWindowInfo>, app: AccessibilityWindowInfo): Boolean {
        val appRect = Rect().also { app.getBoundsInScreen(it) }
        for (window in windows) {
            if (window == app) return false
            if (window.type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
            val rect = Rect().also { window.getBoundsInScreen(it) }
            if (rect.height() > appRect.height() / 2) return true
        }
        return false
    }

    private fun goBack() {
        if (actionTooSoon()) return
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    private fun click(node: AccessibilityNodeInfo) {
        if (actionTooSoon()) return
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    /** Un toque en la barra redibujada: se lo pasa al botón real de Instagram. */
    private fun tapTab(id: String, long: Boolean) {
        val root = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .mapNotNull { it.root }
            .firstOrNull { it.packageName?.toString() == Rules.INSTAGRAM } ?: return
        val node = root.findAccessibilityNodeInfosByViewId("${Rules.INSTAGRAM}:id/$id").firstOrNull() ?: return
        node.performAction(if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK)
    }

    /** Entre una acción y la siguiente hay que darle tiempo a la app a cambiar de pantalla. */
    private fun actionTooSoon(): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - lastActionAt < ACTION_INTERVAL_MS) return true
        lastActionAt = now
        return false
    }

    private fun isNight(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacks(scanTask)
        DebugTools.detach()
        overlays?.clear()
        overlays = null
        tabBar?.destroy()
        tabBar = null
        super.onDestroy()
    }

    private companion object {
        const val CONTENT_DELAY_MS = 80L
        const val FOLLOW_MS = 30L
        const val ACTION_INTERVAL_MS = 800L
    }
}
