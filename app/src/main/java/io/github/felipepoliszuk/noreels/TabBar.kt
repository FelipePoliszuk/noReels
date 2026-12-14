package io.github.felipepoliszuk.noreels

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityWindowInfo
import java.util.concurrent.Executors

/** Una pestaña de la barra de abajo. [look] cambia cuando cambia su ícono, por ejemplo con un aviso. */
data class Tab(val id: String, val rect: Rect, val selected: Boolean, val look: String) {
    /** Cómo se ve el ícono: elegido o no, con o sin avisos. */
    val key: String get() = "$id|$selected|$look"
}

/**
 * La barra flotante de abajo de Instagram: su contorno y sus pestañas, de izquierda a derecha.
 * [covered] dice si una hoja de Instagram, como los comentarios, está encima de la barra.
 */
data class Bar(val pill: Rect, val tabs: List<Tab>, val hidden: String, val night: Boolean, val covered: Boolean = false) {
    /** Las pestañas que quedan a la vista. */
    val shown: List<Tab> get() = tabs.filter { it.id != hidden }

    /** La forma de la barra, sin importar en qué lugar de la pantalla está. */
    fun geometry(): List<Any> = listOf(pill.width(), pill.height(), night) + tabs.map {
        listOf(it.id, it.rect.left - pill.left, it.rect.top - pill.top, it.rect.width(), it.rect.height())
    }

    /** La forma más cómo se ve cada ícono. */
    fun state(): List<Any> = geometry() + tabs.map { it.key }

    /** Dónde va cada pestaña visible en la barra redibujada: centros repartidos parejos. */
    fun slotCenters(): List<Float> =
        Layout.slotCenters(tabs.minOf { it.rect.left } - pill.left, tabs.maxOf { it.rect.right } - pill.left, shown.size)

    /** La pestaña que queda en el lugar [x] de la barra redibujada, contado desde su borde izquierdo. */
    fun tabAt(x: Float): Tab? {
        val shown = shown
        if (shown.isEmpty()) return null
        return shown[Layout.slotAt(x + pill.left, tabs.minOf { it.rect.left }, tabs.maxOf { it.rect.right }, shown.size)]
    }
}

/**
 * Redibuja la barra de abajo de Instagram sin la pestaña de Reels, con los íconos que quedan
 * repartidos parejos. Los íconos salen de imágenes de la ventana de Instagram: de cada una se
 * guarda solo la barra, recortada ícono por ícono, y nada sale de la memoria. Con los íconos ya
 * guardados la barra se arma al instante, sin esperar una imagen nueva.
 *
 * Al abrir Instagram la barra entra con un zoom que no se puede seguir de cerca: mientras tanto
 * queda el hueco, y cuando la barra se queda quieta los íconos se deslizan a su lugar.
 * Los toques pasan a los botones reales de Instagram.
 *
 * Cuando Instagram abre una hoja encima de la barra, como los comentarios, no se dibuja nada y
 * no se sacan imágenes: saldría la hoja en vez de los íconos.
 */
class TabBar(
    private val service: AccessibilityService,
    private val onReady: () -> Unit,
    private val onTap: (id: String, long: Boolean) -> Unit,
) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val shotToken = Any()

    private var bar: Bar? = null
    private var windowId = -1
    private val windowRect = Rect()
    private var openedAt = 0L

    /**
     * Lo aprendido de la última imagen buena: la barra vacía y cada ícono, en su tamaño final.
     * Afuera de la forma de la barra todo es transparente.
     */
    private class Reference(var bar: Bar, var base: Bitmap) {
        val crops = HashMap<String, Bitmap>()
        val latest = HashMap<String, Bitmap>()
    }

    private var ref: Reference? = null
    private var failures = 0

    private var view: BarView? = null
    private var params: WindowManager.LayoutParams? = null

    private var lastShotAt = 0L
    private var shooting = false
    private var again = false

    /** Para qué estado de la barra ya se pidieron imágenes. */
    private var wantedState: List<Any>? = null

    /** Cuántas veces se abrió una hoja encima de la barra: una imagen sacada antes de una de esas no sirve. */
    private var coverings = 0

    /** Si los íconos ya se deslizaron desde que se abrió Instagram: la barra vuelve sin animación. */
    private var appeared = false

    /** Las imágenes de una sola ventana existen desde Android 14. Antes queda el hueco. */
    private val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    val isShowing: Boolean get() = view != null

    /** Instagram tiene una hoja abierta encima de la barra. */
    val isCovered: Boolean get() = bar?.covered == true

    /** La barra todavía se está acomodando: hay que volver a mirar en un momento. */
    var needsFollow = false
        private set

    /** Devuelve true si la barra redibujada está en pantalla, y entonces el hueco de Reels no hace falta. */
    fun update(bar: Bar?, window: AccessibilityWindowInfo?): Boolean {
        needsFollow = false
        if (!supported || bar == null || window == null) {
            clear()
            return false
        }
        val now = SystemClock.uptimeMillis()
        val previous = this.bar
        if (previous == null) openedAt = now
        this.bar = bar
        windowId = window.id
        window.getBoundsInScreen(windowRect)
        if (bar.covered) {
            // Con una hoja encima, una imagen mostraría la hoja en vez de los íconos. Al cerrarse se vuelve a mirar.
            if (previous?.covered != true) coverings++
            handler.removeCallbacksAndMessages(shotToken)
            wantedState = null
        } else if (bar.state() != wantedState) {
            scheduleShots(now, if (previous?.covered == true) UNCOVERED_MS else 0)
            wantedState = bar.state()
        }

        // Hasta la primera imagen buena queda el hueco.
        val ref = ref?.takeIf { it.bar.night == bar.night } ?: run {
            hide()
            return false
        }
        // Con una hoja encima no se dibuja nada, así se ve la hoja y los toques le llegan.
        if (bar.covered) {
            hide()
            return false
        }
        val current = view
        if (current == null) {
            // Aparece recién cuando la barra está quieta en su lugar: mientras entra con zoom queda el hueco.
            val settled = bar.pill == ref.bar.pill || bar.pill == previous?.pill
            if (!settled) {
                needsFollow = true
                return false
            }
            add(look(ref, bar), bar, slide = !appeared)
            appeared = true
        } else {
            current.setLook(look(ref, bar))
            move(current, bar.pill)
        }
        return true
    }

    fun clear() {
        bar = null
        wantedState = null
        appeared = false
        handler.removeCallbacksAndMessages(shotToken)
        hide()
    }

    fun destroy() {
        clear()
        worker.shutdown()
    }

    /** Qué dibujar: la barra vacía y cada ícono, con dónde estaba en la barra de Instagram y dónde va. */
    private class Look(val ref: Reference, val crops: List<Bitmap>, val from: List<Float>, val to: List<Float>) {
        val key = listOf(System.identityHashCode(ref.base)) + crops.map { System.identityHashCode(it) }
    }

    /** Arma la barra con los íconos guardados y el estado de ahora: qué pestaña está elegida y qué avisos hay. */
    private fun look(ref: Reference, bar: Bar): Look {
        val now = bar.tabs.associateBy { it.id }
        val g = ref.bar
        val crops = ArrayList<Bitmap>()
        val from = ArrayList<Float>()
        val to = ArrayList<Float>()
        g.shown.zip(g.slotCenters()).forEach { (refTab, center) ->
            val tab = now[refTab.id] ?: refTab
            val crop = ref.crops[tab.key]
                ?: ref.latest["${tab.id}|${tab.selected}"]
                ?: ref.latest["${tab.id}|${!tab.selected}"]
                ?: return@forEach
            crops += crop
            from += (refTab.rect.left - g.pill.left).toFloat()
            to += center - crop.width / 2f
        }
        return Look(ref, crops, from, to)
    }

    /**
     * Las imágenes se sacan cuando la barra deja de cambiar, y otra vez un poco después por si el
     * ícono elegido todavía estaba en su animación. Al abrir Instagram se saca otra más tarde,
     * por si recién entonces carga la foto de perfil. Con [extra] se espera además a que termine
     * de irse la hoja que estaba encima de la barra.
     */
    private fun scheduleShots(now: Long, extra: Long) {
        handler.removeCallbacksAndMessages(shotToken)
        handler.postDelayed(shoot, shotToken, extra + STABLE_MS)
        handler.postDelayed(shoot, shotToken, extra + STABLE_MS + SETTLE_MS)
        val late = openedAt + OPEN_LATE_MS - now
        if (late > extra + STABLE_MS + SETTLE_MS + MIN_SHOT_INTERVAL_MS) handler.postDelayed(shoot, shotToken, late)
    }

    private val shoot = object : Runnable {
        override fun run() {
            val wait = lastShotAt + MIN_SHOT_INTERVAL_MS - SystemClock.uptimeMillis()
            when {
                bar == null || bar?.covered == true -> Unit
                shooting -> again = true
                wait > 0 -> handler.postDelayed(this, shotToken, wait)
                else -> takeShot()
            }
        }
    }

    private fun takeShot() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val bar = bar ?: return
        val window = Rect(windowRect)
        val coverings = coverings
        shooting = true
        lastShotAt = SystemClock.uptimeMillis()
        service.takeScreenshotOfWindow(windowId, worker, object : AccessibilityService.TakeScreenshotCallback {
            override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                val learned = runCatching { learn(result, bar, window) }.getOrNull()
                handler.post { finished(bar, learned, coverings) }
            }

            override fun onFailure(errorCode: Int) {
                DebugTools.log("imagen rechazada: $errorCode")
                handler.post { finished(bar, null, coverings) }
            }
        })
    }

    private class Learned(val base: Bitmap, val crops: Map<String, Bitmap>)

    private fun finished(shotBar: Bar, learned: Learned?, shotCoverings: Int) {
        shooting = false
        if (learned == null) {
            failures++
            if (failures < MAX_FAILURES) handler.postDelayed(shoot, shotToken, RETRY_MS)
        } else {
            // Una hoja puede aparecer en pantalla un instante antes de que se sepa que está ahí:
            // la imagen se usa recién si un momento después sigue sin haber una hoja encima de la barra.
            handler.postDelayed({ accept(shotBar, learned, shotCoverings) }, shotToken, CONFIRM_MS)
        }
        if (again) {
            again = false
            handler.post(shoot)
        }
    }

    private fun accept(shotBar: Bar, learned: Learned, shotCoverings: Int) {
        val bar = bar
        when {
            // Si la barra cambió mientras tanto, ya hay otra imagen en camino.
            bar == null || bar.state() != shotBar.state() -> DebugTools.log("imagen vieja, descartada")
            bar.covered || coverings != shotCoverings -> DebugTools.log("imagen con una hoja encima de la barra, descartada")
            else -> {
                failures = 0
                val current = ref
                val target = if (current != null && current.bar.geometry() == shotBar.geometry()) {
                    current.also {
                        it.bar = shotBar
                        it.base = learned.base
                    }
                } else {
                    Reference(shotBar, learned.base)
                }
                if (target.crops.size > MAX_CROPS) target.crops.clear()
                target.crops.putAll(learned.crops)
                for (tab in shotBar.shown) {
                    learned.crops[tab.key]?.let { target.latest["${tab.id}|${tab.selected}"] = it }
                }
                ref = target
                DebugTools.log("imagen buena: ${shotBar.tabs.filter { it.selected }.map { it.id }}")
                onReady()
            }
        }
    }

    /** Recorta de la imagen de Instagram la barra vacía y cada ícono. Corre fuera del hilo principal. */
    private fun learn(result: AccessibilityService.ScreenshotResult, bar: Bar, window: Rect): Learned? {
        val buffer = result.hardwareBuffer
        val shot = try {
            val wrapped = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace) ?: return null
            wrapped.copy(Bitmap.Config.ARGB_8888, false).also { wrapped.recycle() }
        } finally {
            buffer.close()
        }
        val pill = Rect(bar.pill).apply { offset(-window.left, -window.top) }
        if (pill.left < 0 || pill.top < 0 || pill.right > shot.width || pill.bottom > shot.height) return null
        val w = pill.width()
        val h = pill.height()
        val crop = Bitmap.createBitmap(shot, pill.left, pill.top, w, h)
        shot.recycle()

        // Entre dos pestañas sin elegir la barra es lisa: de ahí sale el fondo. Si ahí no se ve
        // lisa, Instagram estaba en medio de una animación y la imagen no sirve.
        val ox = bar.pill.left
        val gaps = bar.tabs.zipWithNext().filter { (a, b) -> !a.selected && !b.selected }.map { it.second.rect.left - ox }
        val blank = gaps.firstOrNull() ?: return null
        val color = crop.getPixel(blank, h / 2)
        val probes = gaps.map { it to h / 2 } + listOf(blank to h / 4, blank to h * 3 / 4)
        if (probes.any { (x, y) -> !Layout.similarColor(crop.getPixel(x, y), color, TOLERANCE) }) {
            DebugTools.log("imagen a mitad de una animación, descartada")
            return null
        }

        // Solo la forma de la barra: lo de atrás queda transparente, así al correr los íconos de
        // las puntas no se arrastran pedazos del contenido de Instagram.
        val clean = stadiumOf(crop)
        crop.recycle()
        val left = bar.tabs.minOf { it.rect.left } - ox
        val right = bar.tabs.maxOf { it.rect.right } - ox
        val empty = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(empty).apply {
            drawBitmap(clean, 0f, 0f, null)
            drawBitmap(clean, Rect(blank, 0, blank + 1, h), Rect(left, 0, right, h), null)
        }
        val base = stadiumOf(empty)
        empty.recycle()
        val crops = bar.shown.associate { it.key to Bitmap.createBitmap(clean, it.rect.left - ox, 0, it.rect.width(), h) }
        clean.recycle()
        return Learned(base, crops)
    }

    /** Recorta la forma de la barra, con los bordes suaves. Afuera queda transparente. */
    private fun stadiumOf(content: Bitmap): Bitmap {
        val w = content.width
        val h = content.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(content, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        Canvas(out).drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), h / 2f, h / 2f, paint)
        return out
    }

    private fun move(current: BarView, rect: Rect) {
        val params = params ?: return
        if (params.x == rect.left && params.y == rect.top && params.width == rect.width() && params.height == rect.height()) return
        params.x = rect.left
        params.y = rect.top
        params.width = rect.width()
        params.height = rect.height()
        runCatching { windowManager.updateViewLayout(current, params) }
    }

    private fun add(look: Look, bar: Bar, slide: Boolean) {
        val rect = bar.pill
        val newView = BarView(service, look, slide)
        val newParams = WindowManager.LayoutParams(
            rect.width(),
            rect.height(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = rect.left
            y = rect.top
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
            windowAnimations = 0
            title = "noReels bar"
        }
        runCatching { windowManager.addView(newView, newParams) }.onSuccess {
            view = newView
            params = newParams
        }
    }

    private fun hide() {
        val current = view ?: return
        view = null
        params = null
        runCatching { windowManager.removeViewImmediate(current) }
    }

    /**
     * Dibuja la barra. La primera vez que aparece, los íconos arrancan donde los pone Instagram,
     * con el hueco de Reels, y se deslizan hasta quedar repartidos parejos. Cuando vuelve, por
     * ejemplo al cerrarse una hoja, aparece directamente con los íconos en su lugar.
     */
    @SuppressLint("ViewConstructor")
    private inner class BarView(context: Context, private var look: Look, slide: Boolean) : View(context) {
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val startedAt = if (slide) SystemClock.uptimeMillis() else 0L

        private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                bar?.tabAt(e.x)?.let { onTap(it.id, false) }
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                bar?.tabAt(e.x)?.let { onTap(it.id, true) }
            }
        })

        fun setLook(next: Look) {
            if (next.key == look.key) return
            look = next
            invalidate()
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            gestures.onTouchEvent(event)
            return true
        }

        override fun onDraw(canvas: Canvas) {
            val look = look
            val base = look.ref.base
            val t = ((SystemClock.uptimeMillis() - startedAt) / SLIDE_MS.toFloat()).coerceIn(0f, 1f)
            val eased = Layout.easeOut(t)
            canvas.save()
            // Mientras la barra cambia de tamaño, se estira la imagen guardada.
            canvas.scale(width / base.width.toFloat(), height / base.height.toFloat())
            canvas.drawBitmap(base, 0f, 0f, paint)
            look.crops.forEachIndexed { i, crop ->
                canvas.drawBitmap(crop, look.from[i] + (look.to[i] - look.from[i]) * eased, 0f, paint)
            }
            canvas.restore()
            if (t < 1f) postInvalidateOnAnimation()
        }
    }

    private companion object {
        const val MIN_SHOT_INTERVAL_MS = 350L
        const val STABLE_MS = 200L
        const val SETTLE_MS = 500L
        const val OPEN_LATE_MS = 2500L
        const val RETRY_MS = 300L
        const val MAX_FAILURES = 3
        const val MAX_CROPS = 40
        const val TOLERANCE = 8
        const val SLIDE_MS = 220L
        const val CONFIRM_MS = 150L
        const val UNCOVERED_MS = 500L
    }
}
