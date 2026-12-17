package com.ks.zipextractor.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.ks.zipextractor.ui.MIN_WINDOW_HEIGHT_DP
import com.ks.zipextractor.ui.MIN_WINDOW_WIDTH_DP
import java.awt.Dimension

/**
 * Remembers window placement, size, position, and native bounds before entering full screen
 * and restores them cleanly (including maximized windows and two-step SwingUtilities.invokeLater nudge
 * to avoid `Reentry into ignoringRedrawRequests` crashes).
 */
internal class FullScreenMemory {
    private var placement: WindowPlacement? = null
    private var size = DpSize.Unspecified
    private var position: WindowPosition = WindowPosition.PlatformDefault
    private var frame: java.awt.Rectangle? = null
    private var normal: java.awt.Rectangle? = null

    fun noteNormal(access: WindowAccess) {
        normal = access.bounds
    }

    fun enter(state: WindowState, access: WindowAccess? = null) {
        if (state.placement != WindowPlacement.Fullscreen) {
            placement = state.placement
            size = state.size
            position = state.position
            frame = access?.bounds
        }
        state.placement = WindowPlacement.Fullscreen
    }

    fun leave(state: WindowState) {
        if (size.isSpecified && placement != WindowPlacement.Maximized) state.size = size
        if (position.isSpecified && placement != WindowPlacement.Maximized) state.position = position
        state.placement = WindowPlacement.Floating
    }

    suspend fun settle(
        state: WindowState,
        access: WindowAccess,
        pause: suspend () -> Unit = { kotlinx.coroutines.delay(150) },
    ) {
        val wasMaximized = placement == WindowPlacement.Maximized
        val target = if (wasMaximized) normal else frame
        placement = null
        pause()
        if (target != null && access.bounds != target) access.bounds = target
        if (wasMaximized) {
            state.placement = WindowPlacement.Maximized
            pause()
            if (!access.maximized) access.maximized = true
        } else if (target != null) {
            access.post { access.nudgeUp(); access.post { access.nudgeDown() } }
        }
    }
}

internal interface WindowAccess {
    var bounds: java.awt.Rectangle
    var maximized: Boolean
    fun post(block: () -> Unit)
    fun nudgeUp()
    fun nudgeDown()
}

internal class FrameAccess(private val frame: java.awt.Frame) : WindowAccess {
    override var bounds: java.awt.Rectangle
        get() = frame.bounds
        set(value) { frame.bounds = value }

    override var maximized: Boolean
        get() = frame.extendedState and java.awt.Frame.MAXIMIZED_BOTH == java.awt.Frame.MAXIMIZED_BOTH
        set(value) {
            frame.extendedState = if (value) {
                frame.extendedState or java.awt.Frame.MAXIMIZED_BOTH
            } else {
                frame.extendedState and java.awt.Frame.MAXIMIZED_BOTH.inv()
            }
        }

    override fun post(block: () -> Unit) = javax.swing.SwingUtilities.invokeLater(block)

    private var nudged: java.awt.Rectangle? = null

    override fun nudgeUp() {
        val b = frame.bounds
        nudged = b
        frame.setSize(b.width + 1, b.height)
    }

    override fun nudgeDown() {
        nudged?.let { frame.setSize(it.width, it.height) }
        nudged = null
    }
}

/**
 * The smallest window, in the window's own units. Java counts window sizes in scaled units on every system (points on
 * macOS, display pixels divided by the scale on Windows), so one unit is one dp and the display's scale never applies:
 * multiplying by it made the minimum 600x450 dp on a Windows display at 125% (ZE-008), and 960x720 on a Retina Mac (ZE-005).
 */
internal val MINIMUM_WINDOW = Dimension(MIN_WINDOW_WIDTH_DP, MIN_WINDOW_HEIGHT_DP)

/** Windows may hold the frame itself to less than [MINIMUM_WINDOW] at a scale above 100%, so the size is raised here too. */
internal fun atLeastMinimum(size: DpSize): DpSize =
    DpSize(size.width.coerceAtLeast(MIN_WINDOW_WIDTH_DP.dp), size.height.coerceAtLeast(MIN_WINDOW_HEIGHT_DP.dp))

internal fun windowShortcutHandler(ownMenuBar: Boolean, menus: () -> List<TopMenu>): (KeyEvent) -> Boolean =
    { event -> ownMenuBar && handleMenuShortcut(menus(), event) }

internal fun windowShortcut(ownMenuBar: Boolean, menus: List<TopMenu>, key: Key): Boolean =
    ownMenuBar && runMenuShortcut(menus, key, ctrl = false, shift = false, alt = false, meta = false)
