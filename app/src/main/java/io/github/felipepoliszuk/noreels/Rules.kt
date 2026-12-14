package io.github.felipepoliszuk.noreels

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/** De qué lado dibujar la punta redondeada de una barra flotante. */
enum class Cap { NONE, LEFT, RIGHT }

/**
 * Un rectángulo de pantalla que hay que tapar. Sin [label] se pinta liso, como un hueco.
 * Con [cap] se dibuja además, del color [capColor], la punta redondeada de la barra de abajo.
 */
data class Cover(
    val key: String,
    val rect: Rect,
    val color: Int,
    val label: String? = null,
    val cap: Cap = Cap.NONE,
    val capColor: Int = 0,
)

class ScanResult {
    val covers = mutableListOf<Cover>()

    /** Se abrió un Reel por otro camino: hay que volver atrás. */
    var leaveViewer = false

    /** Un botón de Instagram que hay que tocar, por ejemplo el buscador de la lupa. */
    var click: AccessibilityNodeInfo? = null

    /** La barra de abajo, para redibujarla sin la pestaña de Reels. */
    var bar: Bar? = null
}

/** Colores de fondo de Instagram, medidos en un Pixel 9a con Instagram 458 en modo oscuro. */
private data class Palette(val page: Int, val bar: Int)

/**
 * Qué tapar en Instagram. Los nombres de las vistas salen de la app de Instagram y cambian
 * cuando se actualiza, así que están todos acá. La app no toca ninguna otra app.
 */
object Rules {
    const val INSTAGRAM = "com.instagram.android"

    private const val NO_REELS = "noReels"

    /** El hueco que tapa la pestaña de Reels hasta que la barra redibujada está lista. */
    const val REELS_TAB_COVER = "tab"
    private const val REELS_TAB = "clips_tab"

    private val tabs = listOf("feed_tab", "clips_tab", "direct_tab", "search_tab", "profile_tab")

    /** Hasta cuántas vistas de una hoja abierta se revisan. */
    private const val MAX_SHEET_NODES = 300

    /** Si la última pantalla de Instagram fue la de escribir una búsqueda. */
    private var wasTyping = false

    /**
     * Un reel abierto desde un chat muestra quién lo mandó y la barra para responder. Cuando se
     * desliza hacia reels sugeridos aparece un título de sugerencias: esos ya no cuentan.
     */
    private val chatReelIds = listOf("sender_username_or_fullname", "sender_timestamp", "reply_bar_edittext")
    private const val SUGGESTED_TITLE = "suggested_title"

    fun scan(root: AccessibilityNodeInfo, screen: Rect, night: Boolean, density: Float, options: Options): ScanResult {
        val result = ScanResult()
        val p = if (night) {
            Palette(page = 0xFF0C1014.toInt(), bar = 0xFF191C1F.toInt())
        } else {
            // Modo claro: todavía sin medir.
            Palette(page = 0xFFFFFFFF.toInt(), bar = 0xFFFFFFFF.toInt())
        }

        // Red de seguridad: el visor de Reels abierto desde un mensaje, el feed o un link.
        if (root.visibleById("clips_viewer_view_pager").isNotEmpty()) {
            if (options.allowReelsFromChats && isReelFromChat(root)) return result
            result.covers += Cover("viewer", screen, p.page, NO_REELS)
            result.leaveViewer = true
            return result
        }

        // Pestaña de Reels de la barra flotante de abajo.
        if (options.hideReelsTab) {
            val nodes = tabs.mapNotNull { id -> root.visibleById(id).firstOrNull()?.let { id to it } }
            val clips = nodes.firstOrNull { it.first == REELS_TAB }?.second
            if (clips != null) {
                val covered = behindSheet(root, nodes.map { it.second })
                // Encima de una hoja de Instagram no se pinta nada.
                if (!covered) result.covers += Cover(REELS_TAB_COVER, clips.screenRect(), p.bar)
                result.bar = bar(nodes, density, night, covered)
            }
        }
        if (!options.searchOpensSearchBox) return result

        // La pantalla para escribir una búsqueda: el buscador es un campo de texto de verdad.
        val searchField = root.visibleById("action_bar_search_edit_text").firstOrNull()
        if (searchField?.className?.toString() == "android.widget.EditText") {
            wasTyping = true
            return result
        }

        // Lupa: la barra de búsqueda de arriba solo existe en la grilla de explorar.
        val exploreBar = root.visibleById("explore_action_bar").firstOrNull()
        if (exploreBar == null) {
            wasTyping = false
            return result
        }
        // La grilla no se muestra nunca: al llegar se abre el buscador, y si se vuelve atrás
        // desde el buscador se va al inicio.
        result.click = if (wasTyping) {
            root.visibleById("feed_tab").firstOrNull()
        } else {
            searchField?.clickableAncestor()
        }
        // Mientras tanto, la grilla queda tapada.
        val top = exploreBar.screenRect().bottom
        val pill = pill(root, density)
        if (pill == null || pill.top <= top) {
            result.covers += Cover("explore", Rect(screen.left, top, screen.right, screen.bottom), p.page, NO_REELS)
            return result
        }
        // La barra de abajo flota sobre la grilla: se tapa todo alrededor sin tapar sus botones.
        val r = pill.height() / 2
        result.covers += Cover("explore", Rect(screen.left, top, screen.right, pill.top), p.page, NO_REELS)
        result.covers += Cover("explore_left", Rect(screen.left, pill.top, pill.left + r, pill.bottom), p.page, cap = Cap.LEFT, capColor = p.bar)
        result.covers += Cover("explore_right", Rect(pill.right - r, pill.top, screen.right, pill.bottom), p.page, cap = Cap.RIGHT, capColor = p.bar)
        result.covers += Cover("explore_bottom", Rect(screen.left, pill.bottom, screen.right, screen.bottom), p.page)
        return result
    }

    private fun isReelFromChat(root: AccessibilityNodeInfo): Boolean =
        isReelFromChat { root.visibleById(it).isNotEmpty() }

    /** Si el reel en pantalla vino de un chat, según qué vistas de Instagram se ven. */
    fun isReelFromChat(isVisible: (String) -> Boolean): Boolean =
        chatReelIds.all(isVisible) && !isVisible(SUGGESTED_TITLE)

    /** La barra de abajo con sus pestañas, si están todas en una misma fila. */
    private fun bar(nodes: List<Pair<String, AccessibilityNodeInfo>>, density: Float, night: Boolean, covered: Boolean): Bar? {
        val found = nodes.map { (id, node) ->
            val rect = node.screenRect()
            Tab(id, rect, node.isSelected, node.look(rect))
        }.sortedBy { it.rect.left }
        if (found.size < 3 || found.none { it.id == REELS_TAB } ||
            found.any { it.rect.top != found[0].rect.top || it.rect.bottom != found[0].rect.bottom }
        ) {
            DebugTools.log("barra no reconocida: ${found.map { it.id.removeSuffix("_tab") + it.rect.toShortString() }}")
            return null
        }
        return Bar(pill(found.map { it.rect }, density), found, REELS_TAB, night, covered)
    }

    /**
     * Si una hoja de Instagram, como "In this photo", los comentarios o compartir, está encima de
     * la barra. Con una hoja abierta, Instagram esconde para accesibilidad todo lo que queda detrás:
     * los botones de la barra igual aparecen al buscarlos por nombre, pero marcados como escondidos,
     * y en el árbol queda solo la hoja. Al cerrarse, la hoja desaparece un momento antes de que
     * Instagram vuelva a mostrar la barra: desde ahí la barra ya cuenta como destapada.
     */
    private fun behindSheet(root: AccessibilityNodeInfo, tabNodes: List<AccessibilityNodeInfo>): Boolean {
        val covered = behindSheet(tabNodes.map { !it.isImportantForAccessibility }) {
            hasVisibleLeaf(root, intArrayOf(MAX_SHEET_NODES))
        }
        if (covered) DebugTools.log("barra detrás de una hoja")
        return covered
    }

    /**
     * La regla de [behindSheet], sin nada de Android para poder probarla: la barra está tapada si
     * Instagram esconde todos sus botones y en pantalla queda algo de la hoja.
     */
    fun behindSheet(tabsHidden: List<Boolean>, sheetShowsSomething: () -> Boolean): Boolean =
        tabsHidden.isNotEmpty() && tabsHidden.all { it } && sheetShowsSomething()

    /** Si se ve algo que no sea solo un contenedor vacío. */
    private fun hasVisibleLeaf(node: AccessibilityNodeInfo, budget: IntArray): Boolean {
        // Si hay demasiado para revisar, mejor suponer que sí.
        if (budget[0]-- <= 0) return true
        if (!node.isVisibleToUser) return false
        if (node.childCount == 0) return true
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (hasVisibleLeaf(child, budget)) return true
        }
        return false
    }

    /** Lo que muestra el ícono de una pestaña, por ejemplo un aviso nuevo o la foto de perfil. */
    private fun AccessibilityNodeInfo.look(origin: Rect): String = buildString {
        append(contentDescription)
        fun walk(node: AccessibilityNodeInfo, depth: Int) {
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                if (!child.isVisibleToUser) continue
                val r = child.screenRect().apply { offset(-origin.left, -origin.top) }
                append('|').append(child.viewIdResourceName?.substringAfter('/')).append(r.toShortString())
                append(child.isSelected).append(child.contentDescription).append(child.text)
                if (depth < 3) walk(child, depth + 1)
            }
        }
        walk(this@look, 0)
    }

    /** El contorno de la barra flotante: los botones más un margen de 4 dp a cada lado. */
    private fun pill(root: AccessibilityNodeInfo, density: Float): Rect? {
        val rects = tabs.mapNotNull { root.visibleById(it).firstOrNull()?.screenRect() }
        return if (rects.isEmpty()) null else pill(rects, density)
    }

    private fun pill(rects: List<Rect>, density: Float): Rect {
        val margin = (4 * density).toInt()
        return Rect(
            rects.minOf { it.left } - margin,
            rects.minOf { it.top },
            rects.maxOf { it.right } + margin,
            rects.maxOf { it.bottom },
        )
    }

    private fun AccessibilityNodeInfo.visibleById(id: String): List<AccessibilityNodeInfo> =
        findAccessibilityNodeInfosByViewId("$INSTAGRAM:id/$id").filter { it.isVisibleToUser }

    private fun AccessibilityNodeInfo.clickableAncestor(): AccessibilityNodeInfo? {
        var node: AccessibilityNodeInfo? = this
        repeat(5) {
            if (node?.isClickable == true) return node
            node = node?.parent
        }
        return null
    }

    private fun AccessibilityNodeInfo.screenRect(): Rect = Rect().also { getBoundsInScreen(it) }
}
