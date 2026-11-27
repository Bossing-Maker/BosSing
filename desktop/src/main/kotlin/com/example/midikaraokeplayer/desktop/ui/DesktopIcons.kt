package com.example.midikaraokeplayer.desktop.ui

import javafx.scene.shape.SVGPath
import javafx.scene.paint.Color as FxColor
import java.awt.BasicStroke
import java.awt.Color as AwtColor
import java.awt.Graphics2D
import java.awt.Polygon
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.geom.RoundRectangle2D
import kotlin.math.cos
import kotlin.math.sin

/**
 * Scalable Vector Icon Library for BosSingKaraokePC (:desktop UI).
 * Provides high-DPI resolution-independent SVG paths for JavaFX components
 * and antialiased Graphics2D vector drawing primitives for Swing/AWT components,
 * eliminating missing-glyph replacement squares ('□') on Windows system fonts.
 */
object DesktopIcons {

    // =========================================================================
    // JAVAFX VECTOR SVG PATH GENERATORS
    // =========================================================================

    const val PATH_PLAY = "M 2 2 L 18 10 L 2 18 Z"
    const val PATH_PAUSE = "M 3 2 H 8 V 18 H 3 Z M 12 2 H 17 V 18 H 12 Z"
    const val PATH_STOP = "M 2 2 H 18 V 18 H 2 Z"
    const val PATH_NEXT = "M 2 2 L 14 10 L 2 18 Z M 14 2 H 18 V 18 H 14 Z"
    const val PATH_PREV = "M 2 2 H 6 V 18 H 2 Z M 6 10 L 18 2 V 18 Z"
    const val PATH_CLOSE = "M 3 3 L 17 17 M 17 3 L 3 17"
    const val PATH_SEARCH = "M 8 2 A 6 6 0 1 0 14 8 A 6 6 0 0 0 8 2 Z M 13 13 L 19 19"
    const val PATH_MIC = "M 8 2 A 4 4 0 0 0 4 6 V 10 A 4 4 0 0 0 12 10 V 6 A 4 4 0 0 0 8 2 Z M 2 10 A 6 6 0 0 0 14 10 M 8 16 V 20 M 5 20 H 11"
    const val PATH_COIN = "M 10 2 A 8 8 0 1 0 18 10 A 8 8 0 0 0 10 2 Z M 10 6 A 4 4 0 1 1 6 10 A 4 4 0 0 1 10 6 Z"
    const val PATH_REFRESH = "M 18 4 V 9 H 13 M 2 16 V 11 H 7 M 16.5 8 A 7 7 0 1 0 17 13"
    const val PATH_SETTINGS = "M 10 2 A 2 2 0 0 0 8 4 V 5 A 2 2 0 0 0 10 7 A 2 2 0 0 0 12 5 V 4 A 2 2 0 0 0 10 2 Z M 10 13 A 2 2 0 0 0 8 15 V 16 A 2 2 0 0 0 10 18 A 2 2 0 0 0 12 16 V 15 A 2 2 0 0 0 10 13 Z M 2 10 A 2 2 0 0 0 4 8 H 5 A 2 2 0 0 0 7 10 A 2 2 0 0 0 5 12 H 4 A 2 2 0 0 0 2 10 Z M 13 10 A 2 2 0 0 0 15 8 H 16 A 2 2 0 0 0 18 10 A 2 2 0 0 0 16 12 H 15 A 2 2 0 0 0 13 10 Z"
    const val PATH_MUSIC_NOTE = "M 8 16 A 3 3 0 1 1 8 10 A 3 3 0 0 1 8 16 Z M 11 13 V 3 L 18 5 V 9 L 11 7"
    const val PATH_LIST = "M 2 4 H 18 M 2 10 H 18 M 2 16 H 18"
    const val PATH_FILM = "M 2 3 H 18 V 17 H 2 Z M 5 3 V 17 M 15 3 V 17 M 2 7 H 5 M 2 13 H 5 M 15 7 H 18 M 15 13 H 18"
    const val PATH_PLUS = "M 10 3 V 17 M 3 10 H 17"
    const val PATH_STAR = "M 10 1 L 12.6 6.8 L 19 7.5 L 14.2 11.8 L 15.6 18 L 10 14.7 L 4.4 18 L 5.8 11.8 L 1 7.5 L 7.4 6.8 Z"
    const val PATH_FOLDER = "M 2 4 H 8 L 10 6 H 18 V 16 H 2 Z"
    const val PATH_CHECK = "M 3 10 L 8 15 L 17 5"
    const val PATH_QR = "M 2 2 H 8 V 8 H 2 Z M 4 4 V 6 H 6 V 4 Z M 12 2 H 18 V 8 H 12 Z M 14 4 V 6 H 16 V 4 Z M 2 12 H 8 V 18 H 2 Z M 4 14 V 16 H 6 V 14 Z M 12 12 H 15 V 15 H 12 Z M 16 12 H 18 V 14 H 16 Z M 12 16 H 14 V 18 H 12 Z M 15 15 H 18 V 18 H 15 Z"
    const val PATH_VOLUME = "M 2 7 H 6 L 11 3 V 17 L 6 13 H 2 Z M 14 6 A 5 5 0 0 1 14 14 M 16.5 3.5 A 9 9 0 0 1 16.5 16.5"
    const val PATH_MUTE = "M 2 7 H 6 L 11 3 V 17 L 6 13 H 2 Z M 14 7 L 19 13 M 19 7 L 14 13"
    const val PATH_COPY = "M 6 2 H 17 V 14 H 14 V 5 H 6 Z M 3 6 H 13 V 18 H 3 Z"
    const val PATH_POWER = "M 10 2 V 10 M 5.5 4.5 A 7 7 0 1 0 14.5 4.5"
    const val PATH_FIRE = "M 11 1 C 11 5 16 7 16 12 A 6 6 0 1 1 4 12 C 4 9 6 6 8 4 C 7.5 6.5 9 8 10 8 C 9 5.5 9.5 3 11 1 Z"
    const val PATH_HEART = "M 10 18 L 3 11 A 4.2 4.2 0 0 1 10 5.5 A 4.2 4.2 0 0 1 17 11 Z"
    const val PATH_CROWN = "M 2 15 L 4 5 L 8 10 L 10 4 L 12 10 L 16 5 L 18 15 Z M 3 17 H 17"
    const val PATH_HORN = "M 3 8 L 13 4 V 16 L 3 12 Z M 5 13 L 7 18 H 9 L 7.5 13 M 16 7 L 19 5 M 16 10 H 19 M 16 13 L 19 15"
    const val PATH_ENVELOPE = "M 2 4 H 18 V 16 H 2 Z M 2 5 L 10 11 L 18 5"
    const val PATH_USER = "M 10 2 A 3.5 3.5 0 1 1 10 9 A 3.5 3.5 0 0 1 10 2 Z M 3 18 C 3 13.5 6 11.5 10 11.5 C 14 11.5 17 13.5 17 18 Z"
    const val PATH_CLAP = "M 6 17 L 3 11 L 5 9 L 8 13 L 7 5 L 9.5 4.5 L 11 11 L 12.5 3.5 L 15 4 L 14 11 L 16.5 6 L 18 7.5 L 15 17 Z"
    const val PATH_LAUGH = "M 10 2 A 8 8 0 1 0 18 10 A 8 8 0 0 0 10 2 Z M 6 8 L 8 8 M 12 8 L 14 8 M 6 12 C 7 15 13 15 14 12 Z"
    const val PATH_PARTY = "M 3 17 L 7 7 L 13 13 Z M 11 4 L 13 2 M 16 7 L 18 5 M 16 12 L 19 12 M 8 3 L 8 5"
    const val PATH_THUMBS_DOWN = "M 4 3 H 13 L 15 10 H 11 V 16 C 11 17 9.5 17.5 9 16 L 7 10 H 4 Z M 16 3 H 18 V 11 H 16 Z"
    const val PATH_WHEEL = "M 10 2 A 8 8 0 1 0 18 10 A 8 8 0 0 0 10 2 Z M 10 7 A 3 3 0 1 1 7 10 A 3 3 0 0 1 10 7 Z M 10 2 V 7 M 10 13 V 18 M 2 10 H 7 M 13 10 H 18 M 4.3 4.3 L 7.9 7.9 M 12.1 12.1 L 15.7 15.7 M 15.7 4.3 L 12.1 7.9 M 7.9 12.1 L 4.3 15.7"
    const val PATH_SWORDS = "M 3 17 L 16 4 L 17 3 L 16 6 L 6 16 Z M 17 17 L 4 4 L 3 3 L 6 4 L 16 14 Z M 4 13 L 7 16 M 16 13 L 13 16"
    const val PATH_SHIELD = "M 10 2 L 17 5 V 10 C 17 14.5 13.8 17.5 10 19 C 6.2 17.5 3 14.5 3 10 V 5 Z"
    const val PATH_RECORD = "M 10 3 A 7 7 0 1 0 10 17 A 7 7 0 1 0 10 3 Z"
    const val PATH_TRASH = "M 4 5 H 16 M 7 5 V 3 H 13 V 5 M 6 5 L 7 17 H 13 L 14 5"

    fun createSvgIcon(pathData: String, size: Double = 16.0, color: FxColor = FxColor.WHITE): SVGPath {
        return SVGPath().apply {
            content = pathData
            fill = color
            stroke = color
            strokeWidth = 1.2
            scaleX = size / 20.0
            scaleY = size / 20.0
        }
    }

    fun createPlayIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_PLAY, size, color)
    fun createPauseIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_PAUSE, size, color)
    fun createStopIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_STOP, size, color)
    fun createNextIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_NEXT, size, color)
    fun createPrevIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_PREV, size, color)
    fun createCloseIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_CLOSE, size, color)
    fun createSearchIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_SEARCH, size, color)
    fun createMicIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_MIC, size, color)
    fun createCoinIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_COIN, size, color)
    fun createRefreshIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_REFRESH, size, color)
    fun createMusicNoteIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_MUSIC_NOTE, size, color)
    fun createListIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_LIST, size, color)
    fun createFilmIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_FILM, size, color)
    fun createPlusIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_PLUS, size, color)
    fun createStarIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_STAR, size, color)
    fun createFolderIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_FOLDER, size, color)
    fun createCheckIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_CHECK, size, color)
    fun createQrIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_QR, size, color)
    fun createVolumeIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_VOLUME, size, color)
    fun createMuteIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_MUTE, size, color)
    fun createCopyIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_COPY, size, color)
    fun createPowerIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_POWER, size, color)
    fun createFireIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_FIRE, size, color)
    fun createHeartIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_HEART, size, color)
    fun createCrownIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_CROWN, size, color)
    fun createHornIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_HORN, size, color)
    fun createEnvelopeIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_ENVELOPE, size, color)
    fun createUserIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_USER, size, color)
    fun createClapIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_CLAP, size, color)
    fun createLaughIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_LAUGH, size, color)
    fun createPartyIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_PARTY, size, color)
    fun createThumbsDownIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_THUMBS_DOWN, size, color)
    fun createWheelIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_WHEEL, size, color)
    fun createSwordsIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_SWORDS, size, color)
    fun createShieldIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_SHIELD, size, color)
    fun createRecordIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_RECORD, size, color)
    fun createTrashIcon(size: Double = 16.0, color: FxColor = FxColor.WHITE) = createSvgIcon(PATH_TRASH, size, color)

    // =========================================================================
    // GRAPHICS2D AWT VECTOR DRAWING PRIMITIVES (FOR STAGE & ARCADE CONSOLE)
    // =========================================================================

    fun drawPlayIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color

        val p = Polygon()
        p.addPoint(x.toInt(), y.toInt())
        p.addPoint((x + size).toInt(), (y + size / 2f).toInt())
        p.addPoint(x.toInt(), (y + size).toInt())
        g2.fillPolygon(p)

        g2.color = origColor
        g2.setRenderingHints(origHints)
    }

    fun drawPauseIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color

        val barW = size * 0.32f
        val gap = size * 0.36f
        g2.fill(RoundRectangle2D.Float(x, y, barW, size, 2f, 2f))
        g2.fill(RoundRectangle2D.Float(x + barW + gap, y, barW, size, 2f, 2f))

        g2.color = origColor
        g2.setRenderingHints(origHints)
    }

    fun drawStopIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color

        g2.fill(RoundRectangle2D.Float(x, y, size, size, 3f, 3f))

        g2.color = origColor
        g2.setRenderingHints(origHints)
    }

    fun drawNextIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color

        val triW = size * 0.70f
        val barW = size * 0.22f
        val p = Polygon()
        p.addPoint(x.toInt(), y.toInt())
        p.addPoint((x + triW).toInt(), (y + size / 2f).toInt())
        p.addPoint(x.toInt(), (y + size).toInt())
        g2.fillPolygon(p)
        g2.fill(RoundRectangle2D.Float(x + triW + size * 0.08f, y, barW, size, 2f, 2f))

        g2.color = origColor
        g2.setRenderingHints(origHints)
    }

    fun drawPrevIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color

        val barW = size * 0.22f
        val triOffset = size * 0.30f
        g2.fill(RoundRectangle2D.Float(x, y, barW, size, 2f, 2f))

        val p = Polygon()
        p.addPoint((x + size).toInt(), y.toInt())
        p.addPoint((x + triOffset).toInt(), (y + size / 2f).toInt())
        p.addPoint((x + size).toInt(), (y + size).toInt())
        g2.fillPolygon(p)

        g2.color = origColor
        g2.setRenderingHints(origHints)
    }

    fun drawCloseIcon(g2: Graphics2D, cx: Float, cy: Float, radius: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        g2.stroke = BasicStroke((radius * 0.35f).coerceAtLeast(1.8f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)

        val r = radius * 0.65f
        g2.drawLine((cx - r).toInt(), (cy - r).toInt(), (cx + r).toInt(), (cy + r).toInt())
        g2.drawLine((cx + r).toInt(), (cy - r).toInt(), (cx - r).toInt(), (cy + r).toInt())

        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    fun drawSearchIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color

        val strokeW = (size * 0.18f).coerceAtLeast(1.5f)
        g2.stroke = BasicStroke(strokeW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)

        val lensR = size * 0.62f
        g2.draw(Ellipse2D.Float(x, y, lensR, lensR))
        val hX1 = x + lensR * 0.75f
        val hY1 = y + lensR * 0.75f
        val hX2 = x + size
        val hY2 = y + size
        g2.drawLine(hX1.toInt(), hY1.toInt(), hX2.toInt(), hY2.toInt())

        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    fun drawMicIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color

        val strokeW = (size * 0.15f).coerceAtLeast(1.2f)
        g2.stroke = BasicStroke(strokeW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)

        // Mic capsule
        val capW = size * 0.45f
        val capH = size * 0.65f
        val capX = x + (size - capW) / 2f
        g2.fill(RoundRectangle2D.Float(capX, y, capW, capH, capW, capW))

        // U-stand
        val uY = y + capH * 0.4f
        val uH = capH * 0.6f
        val uPath = Path2D.Float()
        uPath.moveTo(capX - size * 0.1f, uY)
        uPath.lineTo(capX - size * 0.1f, uY + uH)
        uPath.quadTo(x + size / 2f, y + size * 0.85f, capX + capW + size * 0.1f, uY + uH)
        uPath.lineTo(capX + capW + size * 0.1f, uY)
        g2.draw(uPath)

        // Base line
        val cX = x + size / 2f
        g2.drawLine(cX.toInt(), (y + size * 0.82f).toInt(), cX.toInt(), (y + size).toInt())
        g2.drawLine((cX - size * 0.25f).toInt(), (y + size).toInt(), (cX + size * 0.25f).toInt(), (y + size).toInt())

        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    fun drawCoinIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color

        val strokeW = (size * 0.14f).coerceAtLeast(1.2f)
        g2.stroke = BasicStroke(strokeW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)

        // Outer coin ring
        g2.draw(Ellipse2D.Float(x, y, size, size))
        // Inner coin ring
        val innerMargin = size * 0.22f
        g2.draw(Ellipse2D.Float(x + innerMargin, y + innerMargin, size - innerMargin * 2f, size - innerMargin * 2f))

        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    fun drawStarIcon(g2: Graphics2D, cx: Float, cy: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color

        val outerR = size / 2f
        val innerR = outerR * 0.42f
        val path = Path2D.Float()

        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = Math.toRadians((i * 36 - 90).toDouble())
            val px = cx + (r * cos(angle)).toFloat()
            val py = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.closePath()
        g2.fill(path)

        g2.color = origColor
        g2.setRenderingHints(origHints)
    }

    fun drawTrophyIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color

        val cupW = size * 0.65f
        val cupH = size * 0.55f
        val cupX = x + (size - cupW) / 2f

        val cup = Path2D.Float()
        cup.moveTo(cupX, y)
        cup.lineTo(cupX + cupW, y)
        cup.lineTo(cupX + cupW * 0.85f, y + cupH * 0.6f)
        cup.quadTo(x + size / 2f, y + cupH, cupX + cupW * 0.15f, y + cupH * 0.6f)
        cup.closePath()
        g2.fill(cup)

        // Pedestal base
        val baseW = size * 0.50f
        val baseH = size * 0.18f
        val baseX = x + (size - baseW) / 2f
        val baseY = y + size - baseH
        g2.fill(RoundRectangle2D.Float(baseX, baseY, baseW, baseH, 2f, 2f))
        g2.fillRect((x + size / 2f - size * 0.08f).toInt(), (y + cupH).toInt(), (size * 0.16f).toInt(), (baseY - (y + cupH)).toInt())

        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    fun drawPadIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color

        val dotSize = size * 0.22f
        val gap = size * 0.16f
        for (r in 0..2) {
            for (c in 0..2) {
                val dx = x + c * (dotSize + gap)
                val dy = y + r * (dotSize + gap)
                g2.fill(RoundRectangle2D.Float(dx, dy, dotSize, dotSize, 1.5f, 1.5f))
            }
        }

        g2.color = origColor
        g2.setRenderingHints(origHints)
    }

    fun drawQrIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color

        val boxS = size * 0.38f
        // Top-left
        g2.fillRect(x.toInt(), y.toInt(), boxS.toInt(), boxS.toInt())
        // Top-right
        g2.fillRect((x + size - boxS).toInt(), y.toInt(), boxS.toInt(), boxS.toInt())
        // Bottom-left
        g2.fillRect(x.toInt(), (y + size - boxS).toInt(), boxS.toInt(), boxS.toInt())

        val innerS = boxS * 0.45f
        val offset = (boxS - innerS) / 2f
        g2.color = AwtColor.BLACK
        g2.fillRect((x + offset).toInt(), (y + offset).toInt(), innerS.toInt(), innerS.toInt())
        g2.fillRect((x + size - boxS + offset).toInt(), (y + offset).toInt(), innerS.toInt(), innerS.toInt())
        g2.fillRect((x + offset).toInt(), (y + size - boxS + offset).toInt(), innerS.toInt(), innerS.toInt())

        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    fun drawMusicNoteIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        val sw = (size * 0.14f).coerceAtLeast(1.4f)
        g2.stroke = BasicStroke(sw, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)

        // Beamed eighth notes
        val headW = size * 0.30f
        val headH = size * 0.24f
        val y1 = y + size * 0.70f
        val y2 = y + size * 0.62f
        val x1 = x + size * 0.08f
        val x2 = x + size * 0.58f

        g2.fill(Ellipse2D.Float(x1, y1, headW, headH))
        g2.fill(Ellipse2D.Float(x2, y2, headW, headH))

        val stem1X = x1 + headW - sw * 0.35f
        val stem2X = x2 + headW - sw * 0.35f
        val top1Y = y + size * 0.18f
        val top2Y = y + size * 0.10f

        g2.drawLine(stem1X.toInt(), (y1 + headH * 0.4f).toInt(), stem1X.toInt(), top1Y.toInt())
        g2.drawLine(stem2X.toInt(), (y2 + headH * 0.4f).toInt(), stem2X.toInt(), top2Y.toInt())

        g2.stroke = BasicStroke((size * 0.18f).coerceAtLeast(2.0f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g2.drawLine(stem1X.toInt(), top1Y.toInt(), stem2X.toInt(), top2Y.toInt())

        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    fun drawListIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color

        val barH = (size * 0.17f).coerceAtLeast(1.8f)
        val dotW = barH * 1.1f
        val lineX = x + dotW + size * 0.16f
        val lineW = (x + size) - lineX
        for (i in 0..2) {
            val ry = y + size * (0.14f + i * 0.31f)
            g2.fill(RoundRectangle2D.Float(x, ry, dotW, barH, barH, barH))
            g2.fill(RoundRectangle2D.Float(lineX, ry, lineW, barH, barH, barH))
        }

        g2.color = origColor
        g2.setRenderingHints(origHints)
    }

    fun drawFilmIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        val sw = (size * 0.12f).coerceAtLeast(1.3f)
        g2.stroke = BasicStroke(sw, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)

        val fy = y + size * 0.12f
        val fh = size * 0.76f
        g2.draw(RoundRectangle2D.Float(x, fy, size, fh, 2.5f, 2.5f))

        // Vertical film rail lines
        val railL = x + size * 0.22f
        val railR = x + size * 0.78f
        g2.drawLine(railL.toInt(), fy.toInt(), railL.toInt(), (fy + fh).toInt())
        g2.drawLine(railR.toInt(), fy.toInt(), railR.toInt(), (fy + fh).toInt())

        // Sprocket dividers
        val midY = fy + fh * 0.5f
        g2.drawLine(x.toInt(), midY.toInt(), railL.toInt(), midY.toInt())
        g2.drawLine(railR.toInt(), midY.toInt(), (x + size).toInt(), midY.toInt())

        // Center mini play triangle
        val p = Polygon()
        p.addPoint((x + size * 0.42f).toInt(), (fy + fh * 0.28f).toInt())
        p.addPoint((x + size * 0.66f).toInt(), midY.toInt())
        p.addPoint((x + size * 0.42f).toInt(), (fy + fh * 0.72f).toInt())
        g2.fillPolygon(p)

        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    fun drawPlusIcon(g2: Graphics2D, cx: Float, cy: Float, radius: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        g2.stroke = BasicStroke((radius * 0.36f).coerceAtLeast(1.8f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)

        val r = radius * 0.75f
        g2.drawLine((cx - r).toInt(), cy.toInt(), (cx + r).toInt(), cy.toInt())
        g2.drawLine(cx.toInt(), (cy - r).toInt(), cx.toInt(), (cy + r).toInt())

        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    fun drawFolderIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color

        val path = Path2D.Float()
        path.moveTo(x, y + size * 0.18f)
        path.lineTo(x + size * 0.40f, y + size * 0.18f)
        path.lineTo(x + size * 0.52f, y + size * 0.32f)
        path.lineTo(x + size, y + size * 0.32f)
        path.lineTo(x + size, y + size * 0.86f)
        path.lineTo(x, y + size * 0.86f)
        path.closePath()
        g2.fill(path)

        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    fun drawRefreshIcon(g2: Graphics2D, cx: Float, cy: Float, radius: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        val sw = (radius * 0.28f).coerceAtLeast(1.6f)
        g2.stroke = BasicStroke(sw, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)

        val d = radius * 1.5f
        g2.drawArc((cx - d / 2f).toInt(), (cy - d / 2f).toInt(), d.toInt(), d.toInt(), 30, 290)
        // Arrowhead near top-right
        val ax = (cx + radius * 0.65f).toInt()
        val ay = (cy - radius * 0.35f).toInt()
        g2.fillPolygon(
            intArrayOf(ax - 3, ax + 3, ax + 1),
            intArrayOf(ay - 2, ay - 2, ay + 4),
            3
        )

        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    fun drawCheckIcon(g2: Graphics2D, cx: Float, cy: Float, radius: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        g2.stroke = BasicStroke((radius * 0.36f).coerceAtLeast(1.8f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)

        val p = Path2D.Float()
        p.moveTo(cx - radius * 0.7f, cy + radius * 0.05f)
        p.lineTo(cx - radius * 0.15f, cy + radius * 0.60f)
        p.lineTo(cx + radius * 0.75f, cy - radius * 0.55f)
        g2.draw(p)

        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    fun drawArrowUpIcon(g2: Graphics2D, cx: Float, cy: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        val half = size * 0.5f
        val p = Polygon()
        p.addPoint(cx.toInt(), (cy - half * 0.85f).toInt())
        p.addPoint((cx + half).toInt(), (cy + half * 0.75f).toInt())
        p.addPoint((cx - half).toInt(), (cy + half * 0.75f).toInt())
        g2.fillPolygon(p)
        g2.color = origColor
        g2.setRenderingHints(origHints)
    }

    fun drawArrowDownIcon(g2: Graphics2D, cx: Float, cy: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        val half = size * 0.5f
        val p = Polygon()
        p.addPoint((cx - half).toInt(), (cy - half * 0.75f).toInt())
        p.addPoint((cx + half).toInt(), (cy - half * 0.75f).toInt())
        p.addPoint(cx.toInt(), (cy + half * 0.85f).toInt())
        g2.fillPolygon(p)
        g2.color = origColor
        g2.setRenderingHints(origHints)
    }

    fun drawArrowLeftIcon(g2: Graphics2D, cx: Float, cy: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        val half = size * 0.5f
        val p = Polygon()
        p.addPoint((cx + half * 0.75f).toInt(), (cy - half).toInt())
        p.addPoint((cx + half * 0.75f).toInt(), (cy + half).toInt())
        p.addPoint((cx - half * 0.85f).toInt(), cy.toInt())
        g2.fillPolygon(p)
        g2.color = origColor
        g2.setRenderingHints(origHints)
    }

    fun drawArrowRightIcon(g2: Graphics2D, cx: Float, cy: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        val half = size * 0.5f
        val p = Polygon()
        p.addPoint((cx - half * 0.75f).toInt(), (cy - half).toInt())
        p.addPoint((cx + half * 0.85f).toInt(), cy.toInt())
        p.addPoint((cx - half * 0.75f).toInt(), (cy + half).toInt())
        g2.fillPolygon(p)
        g2.color = origColor
        g2.setRenderingHints(origHints)
    }

    fun drawFireIcon(g2: Graphics2D, cx: Float, cy: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        val r = size * 0.5f
        val p = Path2D.Float()
        p.moveTo(cx, cy - r)
        p.curveTo(cx + r * 0.7f, cy - r * 0.3f, cx + r, cy + r * 0.35f, cx, cy + r)
        p.curveTo(cx - r, cy + r * 0.35f, cx - r * 0.7f, cy - r * 0.1f, cx - r * 0.25f, cy - r * 0.55f)
        p.curveTo(cx - r * 0.2f, cy - r * 0.2f, cx + r * 0.1f, cy - r * 0.2f, cx, cy - r)
        p.closePath()
        g2.fill(p)
        g2.color = origColor
        g2.setRenderingHints(origHints)
    }

    fun drawHeartIcon(g2: Graphics2D, cx: Float, cy: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        val r = size * 0.5f
        val p = Path2D.Float()
        p.moveTo(cx, cy + r * 0.9f)
        p.curveTo(cx - r * 1.15f, cy + r * 0.2f, cx - r * 0.95f, cy - r * 0.85f, cx, cy - r * 0.3f)
        p.curveTo(cx + r * 0.95f, cy - r * 0.85f, cx + r * 1.15f, cy + r * 0.2f, cx, cy + r * 0.9f)
        p.closePath()
        g2.fill(p)
        g2.color = origColor
        g2.setRenderingHints(origHints)
    }

    fun drawCrownIcon(g2: Graphics2D, cx: Float, cy: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        val r = size * 0.5f
        val p = Polygon()
        p.addPoint((cx - r * 0.9f).toInt(), (cy + r * 0.6f).toInt())
        p.addPoint((cx - r * 0.8f).toInt(), (cy - r * 0.5f).toInt())
        p.addPoint((cx - r * 0.3f).toInt(), (cy + r * 0.05f).toInt())
        p.addPoint(cx.toInt(), (cy - r * 0.7f).toInt())
        p.addPoint((cx + r * 0.3f).toInt(), (cy + r * 0.05f).toInt())
        p.addPoint((cx + r * 0.8f).toInt(), (cy - r * 0.5f).toInt())
        p.addPoint((cx + r * 0.9f).toInt(), (cy + r * 0.6f).toInt())
        g2.fillPolygon(p)
        g2.color = origColor
        g2.setRenderingHints(origHints)
    }

    fun drawEnvelopeIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        g2.stroke = BasicStroke((size * 0.14f).coerceAtLeast(1.4f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        val ey = y + size * 0.16f
        val eh = size * 0.68f
        g2.draw(RoundRectangle2D.Float(x, ey, size, eh, 2.5f, 2.5f))
        g2.drawLine(x.toInt(), (ey + 2f).toInt(), (x + size * 0.5f).toInt(), (ey + eh * 0.55f).toInt())
        g2.drawLine((x + size).toInt(), (ey + 2f).toInt(), (x + size * 0.5f).toInt(), (ey + eh * 0.55f).toInt())
        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    fun drawRouletteWheelIcon(g2: Graphics2D, cx: Float, cy: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        val strokeW = (size * 0.11f).coerceAtLeast(1.5f)
        g2.stroke = BasicStroke(strokeW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        val r = size * 0.44f
        g2.draw(Ellipse2D.Float(cx - r, cy - r, r * 2f, r * 2f))
        for (i in 0 until 6) {
            val angle = Math.toRadians(i * 60.0)
            val x2 = cx + (r * cos(angle)).toFloat()
            val y2 = cy + (r * sin(angle)).toFloat()
            g2.drawLine(cx.toInt(), cy.toInt(), x2.toInt(), y2.toInt())
        }
        val hubR = r * 0.28f
        g2.fill(Ellipse2D.Float(cx - hubR, cy - hubR, hubR * 2f, hubR * 2f))
        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    fun drawSwordsIcon(g2: Graphics2D, cx: Float, cy: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        val r = size * 0.42f
        g2.stroke = BasicStroke((size * 0.13f).coerceAtLeast(1.6f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g2.drawLine((cx - r).toInt(), (cy + r).toInt(), (cx + r).toInt(), (cy - r).toInt())
        g2.drawLine((cx + r).toInt(), (cy + r).toInt(), (cx - r).toInt(), (cy - r).toInt())
        g2.drawLine((cx - r * 0.85f).toInt(), (cy + r * 0.35f).toInt(), (cx - r * 0.35f).toInt(), (cy + r * 0.85f).toInt())
        g2.drawLine((cx + r * 0.85f).toInt(), (cy + r * 0.35f).toInt(), (cx + r * 0.35f).toInt(), (cy + r * 0.85f).toInt())
        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    fun drawShieldIcon(g2: Graphics2D, cx: Float, cy: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        val r = size * 0.46f
        val p = Path2D.Float()
        p.moveTo(cx, cy - r)
        p.lineTo(cx + r * 0.85f, cy - r * 0.6f)
        p.lineTo(cx + r * 0.85f, cy + r * 0.05f)
        p.curveTo(cx + r * 0.8f, cy + r * 0.55f, cx + r * 0.35f, cy + r * 0.85f, cx, cy + r)
        p.curveTo(cx - r * 0.35f, cy + r * 0.85f, cx - r * 0.8f, cy + r * 0.55f, cx - r * 0.85f, cy + r * 0.05f)
        p.lineTo(cx - r * 0.85f, cy - r * 0.6f)
        p.closePath()
        g2.fill(p)
        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    fun drawRecordDotIcon(g2: Graphics2D, cx: Float, cy: Float, radius: Float, color: AwtColor) {
        val origColor = g2.color
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        g2.fill(Ellipse2D.Float(cx - radius, cy - radius, radius * 2f, radius * 2f))
        g2.color = origColor
        g2.setRenderingHints(origHints)
    }

    fun drawTrashIcon(g2: Graphics2D, x: Float, y: Float, size: Float, color: AwtColor) {
        val origColor = g2.color
        val origStroke = g2.stroke
        val origHints = g2.renderingHints
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color
        g2.stroke = BasicStroke((size * 0.13f).coerceAtLeast(1.3f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g2.drawLine((x + size * 0.15f).toInt(), (y + size * 0.25f).toInt(), (x + size * 0.85f).toInt(), (y + size * 0.25f).toInt())
        g2.draw(RoundRectangle2D.Float(x + size * 0.35f, y + size * 0.10f, size * 0.30f, size * 0.15f, 1.5f, 1.5f))
        val body = Path2D.Float()
        body.moveTo(x + size * 0.25f, y + size * 0.28f)
        body.lineTo(x + size * 0.32f, y + size * 0.90f)
        body.lineTo(x + size * 0.68f, y + size * 0.90f)
        body.lineTo(x + size * 0.75f, y + size * 0.28f)
        g2.draw(body)
        g2.drawLine((x + size * 0.43f).toInt(), (y + size * 0.42f).toInt(), (x + size * 0.45f).toInt(), (y + size * 0.78f).toInt())
        g2.drawLine((x + size * 0.57f).toInt(), (y + size * 0.42f).toInt(), (x + size * 0.55f).toInt(), (y + size * 0.78f).toInt())
        g2.color = origColor
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }
}
