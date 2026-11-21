package com.example.midikaraokeplayer.desktop.ui

import java.awt.GraphicsDevice
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import javax.swing.JFrame

/**
 * Manages dual-screen / multi-monitor routing for BosSingKaraokePC.
 * Handles HDMI TV auto-detection, borderless fullscreen, and display hotplugging.
 */
object DesktopDisplayManager {

    val screens: Array<GraphicsDevice>
        get() = try {
            GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices
        } catch (_: Exception) {
            emptyArray()
        }

    val screenCount: Int
        get() = screens.size

    val hasMultipleScreens: Boolean
        get() = screenCount > 1

    fun getScreenDevice(index: Int): GraphicsDevice? {
        val s = screens
        if (s.isEmpty()) return null
        return if (index in s.indices) s[index] else s[0]
    }

    fun getScreenBounds(index: Int): Rectangle {
        val dev = getScreenDevice(index)
        return dev?.defaultConfiguration?.bounds ?: Rectangle(0, 0, 1024, 600)
    }

    fun getScreenDescription(index: Int): String {
        val dev = getScreenDevice(index) ?: return "Screen $index"
        val b = dev.defaultConfiguration.bounds
        val isPrimary = (index == 0)
        val role = if (isPrimary) "Host PC (Screen 1)" else "HDMI TV (Screen ${index + 1})"
        return "$role [${b.width}x${b.height}]"
    }

    /**
     * Positions a window onto the requested screen device.
     * When fullscreen is true, renders in borderless fullscreen covering 100% of the display.
     */
    fun routeWindowToScreen(window: JFrame, screenIndex: Int, fullScreen: Boolean = true) {
        val dev = getScreenDevice(screenIndex) ?: return
        val bounds = dev.defaultConfiguration.bounds

        val wasVisible = window.isVisible
        window.dispose()
        window.isUndecorated = fullScreen

        if (fullScreen) {
            window.extendedState = JFrame.MAXIMIZED_BOTH
            window.bounds = bounds
        } else {
            window.extendedState = JFrame.NORMAL
            val targetW = (bounds.width * 0.72).toInt().coerceAtLeast(800)
            val targetH = (bounds.height * 0.72).toInt().coerceAtLeast(480)
            val targetX = bounds.x + (bounds.width - targetW) / 2
            val targetY = bounds.y + (bounds.height - targetH) / 2
            window.setBounds(targetX, targetY, targetW, targetH)
        }

        window.isVisible = wasVisible
        window.toFront()
        window.requestFocus()
    }
}
