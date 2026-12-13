package io.github.felipepoliszuk.sinreels

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTest {
    // La barra de Instagram en un Pixel 9a: las pestañas van de x = 53 a x = 1027.
    private val left = 53
    private val right = 1027

    @Test
    fun losCuatroIconosQuedanSimetricos() {
        val centers = Layout.slotCenters(left, right, 4)
        assertEquals(4, centers.size)
        for (i in 0..3) {
            assertEquals((left + right).toFloat(), centers[i] + centers[3 - i], 0.01f)
        }
    }

    @Test
    fun losIconosQuedanALaMismaDistancia() {
        val centers = Layout.slotCenters(left, right, 4)
        val gaps = centers.zipWithNext { a, b -> b - a }
        gaps.forEach { assertEquals(gaps[0], it, 0.01f) }
    }

    @Test
    fun unToqueCaeEnElIconoDeAbajo() {
        Layout.slotCenters(left, right, 4).forEachIndexed { i, center ->
            assertEquals(i, Layout.slotAt(center, left, right, 4))
        }
    }

    @Test
    fun unToqueEnLasPuntasCuentaParaElIconoMasCercano() {
        assertEquals(0, Layout.slotAt(10f, left, right, 4))
        assertEquals(3, Layout.slotAt(1070f, left, right, 4))
    }

    @Test
    fun coloresParecidosYDistintos() {
        assertTrue(Layout.similarColor(0xFF191C1F.toInt(), 0xFF191D1F.toInt(), 8))
        assertFalse(Layout.similarColor(0xFF191C1F.toInt(), 0xFF24292E.toInt(), 8))
    }

    @Test
    fun elDeslizamientoEmpiezaYTermina() {
        assertEquals(0f, Layout.easeOut(0f), 0f)
        assertEquals(1f, Layout.easeOut(1f), 0f)
        assertEquals(1f, Layout.easeOut(2f), 0f)
        assertTrue(Layout.easeOut(0.5f) > 0.5f)
    }
}
