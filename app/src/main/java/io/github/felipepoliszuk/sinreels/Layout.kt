package io.github.felipepoliszuk.sinreels

import kotlin.math.abs

/** Las cuentas de la barra redibujada. No usan nada de Android, así se pueden probar con tests. */
object Layout {
    /** Los centros de [count] lugares iguales entre [left] y [right]. */
    fun slotCenters(left: Int, right: Int, count: Int): List<Float> {
        val slot = (right - left) / count.toFloat()
        return (0 until count).map { left + slot * (it + 0.5f) }
    }

    /** En cuál de los [count] lugares entre [left] y [right] cae [x]. Afuera cuenta el lugar más cercano. */
    fun slotAt(x: Float, left: Int, right: Int, count: Int): Int {
        val slot = (right - left) / count.toFloat()
        return ((x - left) / slot).toInt().coerceIn(0, count - 1)
    }

    /** Si dos colores se parecen: ningún canal difiere en más de [tolerance]. */
    fun similarColor(a: Int, b: Int, tolerance: Int): Boolean =
        abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)) <= tolerance &&
            abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)) <= tolerance &&
            abs((a and 0xFF) - (b and 0xFF)) <= tolerance

    /** Para el deslizamiento de los íconos: arranca rápido y frena al llegar. */
    fun easeOut(t: Float): Float {
        val clamped = t.coerceIn(0f, 1f)
        return 1 - (1 - clamped) * (1 - clamped)
    }
}
