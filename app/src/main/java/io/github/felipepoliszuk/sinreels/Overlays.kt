package io.github.felipepoliszuk.sinreels

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView

/** Las ventanas que se dibujan encima de Instagram y se tragan los toques. */
class Overlays(private val context: Context) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val shown = HashMap<String, Shown>()

    private class Shown(val view: View, val params: WindowManager.LayoutParams, var cover: Cover)

    fun show(covers: List<Cover>) {
        val wanted = covers.filter { !it.rect.isEmpty }.associateBy { it.key }
        shown.keys.filter { it !in wanted }.forEach(::remove)
        for (cover in wanted.values) {
            val current = shown[cover.key]
            when {
                current == null -> add(cover)
                current.cover == cover -> Unit
                current.cover.label != cover.label || current.cover.color != cover.color ||
                    current.cover.cap != cover.cap || current.cover.capColor != cover.capColor -> {
                    remove(cover.key)
                    add(cover)
                }
                else -> move(current, cover)
            }
        }
    }

    val isEmpty: Boolean get() = shown.isEmpty()

    fun clear() {
        shown.keys.toList().forEach(::remove)
    }

    private fun add(cover: Cover) {
        val view = makeView(cover)
        val params = WindowManager.LayoutParams(
            cover.rect.width(),
            cover.rect.height(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = cover.rect.left
            y = cover.rect.top
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
            windowAnimations = 0
            title = "SinReels ${cover.key}"
        }
        runCatching { windowManager.addView(view, params) }
            .onSuccess { shown[cover.key] = Shown(view, params, cover) }
    }

    private fun move(current: Shown, cover: Cover) {
        current.params.x = cover.rect.left
        current.params.y = cover.rect.top
        current.params.width = cover.rect.width()
        current.params.height = cover.rect.height()
        current.cover = cover
        runCatching { windowManager.updateViewLayout(current.view, current.params) }
    }

    private fun remove(key: String) {
        val current = shown.remove(key) ?: return
        runCatching { windowManager.removeViewImmediate(current.view) }
    }

    private fun makeView(cover: Cover): View {
        val view = if (cover.cap != Cap.NONE) {
            CapView(context, cover.cap, cover.capColor)
        } else if (cover.label == null) {
            View(context)
        } else {
            TextView(context).apply {
                text = cover.label
                gravity = Gravity.CENTER
                textSize = 16f
                setTextColor(if (isDark(cover.color)) 0xFF9AA0A6.toInt() else 0xFF5F6368.toInt())
            }
        }
        view.setBackgroundColor(cover.color)
        // Sin esto el toque igual se consume, pero así queda explícito: nada pasa a la app de abajo.
        view.isClickable = true
        return view
    }

    private fun isDark(color: Int): Boolean =
        ((color shr 16) and 0xFF) + ((color shr 8) and 0xFF) + (color and 0xFF) < 384

    /**
     * Fondo liso con la punta redondeada de la barra flotante en un costado, para tapar lo que
     * se ve alrededor de la curva sin que la barra pierda su forma.
     */
    private class CapView(context: Context, private val cap: Cap, capColor: Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = capColor }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val r = h / 2
            val cx = if (cap == Cap.LEFT) w else 0f
            canvas.drawCircle(cx, r, r, paint)
        }
    }
}
