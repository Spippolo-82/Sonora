package io.ymusic.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Window
import io.sonora.ui.nowplaying.TrayPlayerCard
import io.ymusic.desktop.media.LinuxStatusNotifierItem
import io.ymusic.ui.AppGraph
import kmpcommon.log.Logger
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.Toolkit
import java.awt.TrayIcon
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener
import javax.swing.WindowConstants

/**
 * The tray's notification-style popup: a small always-on-top card near the tray corner with the
 * current media info and transport — art, title/artist, prev / play-pause / next, a seek bar,
 * "open the app", and ✕ = [onClose] (closes the popup; playback and the queue carry on). Dismisses
 * itself when it loses focus (click-away), like a system notification.
 */
@Composable
fun ApplicationScope.MiniPlayerWindow(
    graph: AppGraph,
    anchor: Point? = null,
    onOpenApp: () -> Unit,
    onClose: () -> Unit,
) {
    val currentOnClose by rememberUpdatedState(onClose)
    Window(
        create = {
            ComposeWindow().apply {
                // No taskbar button on Windows. The type can only be set before the window is shown.
                if (isWindows) type = java.awt.Window.Type.UTILITY
                title = DevInstance.appTitle
                isUndecorated = true
                isTransparent = true
                if (isWindows) followRendererTransparency()
                isResizable = false
                isAlwaysOnTop = true
                val position = miniPlayerPosition(anchor)
                setBounds(position.x, position.y, WIDTH_DP, HEIGHT_DP)
                defaultCloseOperation = WindowConstants.DO_NOTHING_ON_CLOSE
                addWindowListener(object : WindowAdapter() {
                    override fun windowClosing(e: WindowEvent) = currentOnClose()
                })
            }
        },
        dispose = ComposeWindow::dispose,
    ) {
        DisposableEffect(Unit) {
            val listener = object : WindowFocusListener {
                override fun windowGainedFocus(e: WindowEvent) = Unit

                override fun windowLostFocus(e: WindowEvent) = onClose()
            }
            window.addWindowFocusListener(listener)
            onDispose { window.removeWindowFocusListener(listener) }
        }
        TrayPlayerCard(graph, onOpenApp, onClose)
    }
}

/**
 * Beside the tray at [anchor] (else the top-right corner), inside the clicked monitor's work area:
 * against the edge the tray bar occupies — the inset edge nearest the click, or the nearest screen
 * edge when the bar auto-hides — and centered on the click along it.
 */
private fun miniPlayerPosition(anchor: Point?): Point {
    val env = GraphicsEnvironment.getLocalGraphicsEnvironment()
    val gc = anchor?.let { p -> env.screenDevices.map { it.defaultConfiguration }.firstOrNull { p in it.bounds } }
        ?: env.defaultScreenDevice.defaultConfiguration
    val bounds = gc.bounds
    val insets = Toolkit.getDefaultToolkit().getScreenInsets(gc)
    val left = bounds.x + insets.left
    val top = bounds.y + insets.top
    val right = bounds.x + bounds.width - insets.right
    val bottom = bounds.y + bounds.height - insets.bottom
    val p = anchor ?: Point(right, top)
    // (edge, click distance to it, inset it carries)
    val edges = listOf(
        Triple(TrayEdge.Top, p.y - bounds.y, insets.top),
        Triple(TrayEdge.Bottom, bounds.y + bounds.height - p.y, insets.bottom),
        Triple(TrayEdge.Left, p.x - bounds.x, insets.left),
        Triple(TrayEdge.Right, bounds.x + bounds.width - p.x, insets.right),
    )
    val edge = edges.filter { it.third > 0 }.ifEmpty { edges }.minBy { it.second }.first
    fun centered(at: Int, size: Int, from: Int, to: Int) =
        (at - size / 2).coerceIn(from + MARGIN_DP, maxOf(from + MARGIN_DP, to - size - MARGIN_DP))
    val (x, y) = when (edge) {
        TrayEdge.Top -> centered(p.x, WIDTH_DP, left, right) to top + MARGIN_DP
        TrayEdge.Bottom -> centered(p.x, WIDTH_DP, left, right) to bottom - HEIGHT_DP - MARGIN_DP
        TrayEdge.Left -> left + MARGIN_DP to centered(p.y, HEIGHT_DP, top, bottom)
        TrayEdge.Right -> right - WIDTH_DP - MARGIN_DP to centered(p.y, HEIGHT_DP, top, bottom)
    }
    return Point(x, y)
}

private enum class TrayEdge { Top, Bottom, Left, Right }

/**
 * The tray icon, managed straight through AWT — NOT the compose `Tray`, which always attaches a
 * popup menu that macOS then opens on click instead of firing the action. Bare TrayIcon + mouse
 * listener = a plain click reaches [onClick] (with the click's screen point, to anchor the mini
 * player at the icon).
 *
 * The icon is a multi-resolution image of plain BufferedImages, one per display scale: a single
 * 1x raster is upscaled by the OS on HiDPI and turns soft, and Windows' tray peer draws Compose's
 * lazy `toAwtImage` PainterImage variants as nothing at all.
 */
@Composable
fun PlayerTray(icon: Painter, logger: Logger, menu: PopupMenu?, onClick: (screen: Point) -> Unit) {
    val currentOnClick by rememberUpdatedState(onClick)
    DisposableEffect(icon, menu) {
        val notifier = if (isLinux) {
            try {
                LinuxStatusNotifierItem(
                    DevInstance.appTitle,
                    SNI_SIZES.map { icon.rasterize(it) },
                    menu,
                    { point -> currentOnClick(point) },
                    logger,
                )
            } catch (e: Exception) {
                logger.log(Logger.Level.INFO, "no StatusNotifierItem tray, using the XEmbed one", e)
                null
            }
        } else {
            null
        }
        if (notifier != null) return@DisposableEffect onDispose { notifier.close() }
        val tray = if (SystemTray.isSupported()) SystemTray.getSystemTray() else null
        val trayIcon = tray?.let {
            val px = it.trayIconSize.width
            val image = if (isLinux) {
                linuxTrayImage(icon, px)
            } else {
                java.awt.image.BaseMultiResolutionImage(
                    *TRAY_SCALES.map { s -> icon.rasterize(kotlin.math.ceil(px * s).toInt()) }.toTypedArray(),
                )
            }
            TrayIcon(image, DevInstance.appTitle).apply {
                addMouseListener(
                    object : MouseAdapter() {
                        // TrayIcon events carry SCREEN coordinates (there is no component space).
                        override fun mousePressed(e: MouseEvent) {
                            if (e.button == MouseEvent.BUTTON1) currentOnClick(e.point)
                        }

                        override fun mouseReleased(e: MouseEvent) {
                            if (!isLinux) return
                            runCatching { clearAwtPointerAutoGrab() }
                                .onFailure { logger.log(Logger.Level.WARN, "tray pointer auto-grab clear failed", it) }
                        }
                    },
                )
                popupMenu = menu
                it.add(this)
            }
        }
        val embed = if (isLinux && trayIcon != null) linuxTrayEmbedFrame() else null
        val fit = object : java.awt.event.ComponentAdapter() {
            override fun componentResized(e: java.awt.event.ComponentEvent) {
                val px = minOf(e.component.width, e.component.height)
                if (px > 0) trayIcon?.image = linuxTrayImage(icon, px)
            }
        }
        embed?.let { frame ->
            frame.addComponentListener(fit)
            fit.componentResized(java.awt.event.ComponentEvent(frame, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
        }
        onDispose {
            embed?.removeComponentListener(fit)
            trayIcon?.let { t ->
                // remove() keeps the menu marked as taken, and the next TrayIcon's setPopupMenu throws.
                t.popupMenu = null
                tray?.remove(t)
            }
        }
    }
}

/** X11's tray peer paints transparent pixels in its own (white) background: the disc covers the cell. */
private fun linuxTrayImage(icon: Painter, px: Int) = icon.rasterize(px, scale = kotlin.math.sqrt(2f))

private val TRAY_SCALES = listOf(1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)

private val SNI_SIZES = listOf(16, 22, 24, 32, 48, 64)

private const val WIDTH_DP = 380
private const val HEIGHT_DP = 228
private const val MARGIN_DP = 8
