package com.example.midikaraokeplayer.desktop.ui

import com.example.midikaraokeplayer.desktop.model.DEFAULT_DESKTOP_ROULETTE_CHALLENGES
import com.example.midikaraokeplayer.desktop.model.DesktopPartyGameMode
import com.example.midikaraokeplayer.desktop.model.DesktopRouletteEngine
import com.example.midikaraokeplayer.desktop.model.DesktopRouletteSpinResult
import com.example.midikaraokeplayer.desktop.model.DesktopSongItem
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.Polygon
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.geom.Arc2D
import java.awt.geom.Ellipse2D
import java.awt.geom.RoundRectangle2D
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Shared state & spin animation controller for the Desktop Song Roulette / Mystery Wheel.
 * Synchronized across the Stage window overlay and the Smartphone Web Remote HTTP server.
 */
class DesktopRouletteController {
    @Volatile
    var isOpen: Boolean = false

    @Volatile
    var mode: DesktopPartyGameMode = DesktopPartyGameMode.ALL

    @Volatile
    var contestants: List<String> = listOf("Bossing", "Sing-Along Star", "Choir King", "Party Guest")

    @Volatile
    var customDareTitle: String = ""

    @Volatile
    var customDarePenalty: String = ""

    @Volatile
    var customTargetScore: Int = 80

    @Volatile
    var isSpinning: Boolean = false

    @Volatile
    var wheelAngleDeg: Float = 0f

    @Volatile
    var spinStartAngleDeg: Float = 0f

    @Volatile
    var spinTargetAngleDeg: Float = 0f

    @Volatile
    var spinStartTimeMs: Long = 0L

    @Volatile
    var spinDurationMs: Long = 3200L

    @Volatile
    var lastResult: DesktopRouletteSpinResult? = null

    fun open(modeOverride: DesktopPartyGameMode? = null) {
        if (modeOverride != null) {
            mode = modeOverride
        }
        isOpen = true
    }

    fun close() {
        isOpen = false
    }

    fun setContestantsCsv(csv: String) {
        val parsed = csv.split(",", "\n", ";")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        if (parsed.isNotEmpty()) {
            contestants = parsed
        }
    }

    fun startSpin(
        songs: List<DesktopSongItem>,
        modeOverride: DesktopPartyGameMode? = null,
        customTitle: String? = null,
        customPenalty: String? = null,
        customTarget: Int? = null,
        random: Random = Random.Default
    ): DesktopRouletteSpinResult {
        val effectiveMode = modeOverride ?: mode
        mode = effectiveMode

        val effTitle = customTitle?.trim()?.takeIf { it.isNotBlank() } ?: customDareTitle.trim().takeIf { it.isNotBlank() }
        val effPenalty = customPenalty?.trim()?.takeIf { it.isNotBlank() } ?: customDarePenalty.trim().takeIf { it.isNotBlank() }
        val effTarget = customTarget ?: customTargetScore

        val result = DesktopRouletteEngine.spin(
            mode = effectiveMode,
            contestants = contestants,
            songs = songs,
            customDareTitle = effTitle,
            customDarePenalty = effPenalty,
            customTargetScore = effTarget,
            random = random
        )

        val segCount = DEFAULT_DESKTOP_ROULETTE_CHALLENGES.size.coerceAtLeast(1)
        val segAngle = 360f / segCount.toFloat()
        val segCenterDeg = result.segmentIndex * segAngle + (segAngle / 2f)
        // Top pointer is at 270 deg in screen space (or 90 deg in Arc2D). Use consistent rotation:
        // Segment angle in Swing Graphics2D Arc2D: 0 is 3 o'clock, 90 is 12 o'clock (CCW).
        // We compute target delta so wheel lands cleanly on result.segmentIndex.
        val currentMod = ((wheelAngleDeg % 360f) + 360f) % 360f
        val desiredMod = ((270f - segCenterDeg) % 360f + 360f) % 360f
        val delta = ((desiredMod - currentMod) + 360f) % 360f
        val fullSpins = 360f * 5f

        spinStartAngleDeg = wheelAngleDeg
        spinTargetAngleDeg = wheelAngleDeg + fullSpins + delta
        spinStartTimeMs = System.currentTimeMillis()
        isSpinning = true
        lastResult = result
        return result
    }

    fun tickAnimation(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!isSpinning) return false
        val elapsed = (nowMs - spinStartTimeMs).coerceAtLeast(0L)
        val t = (elapsed.toFloat() / spinDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        val eased = 1f - (1f - t) * (1f - t) * (1f - t)
        wheelAngleDeg = spinStartAngleDeg + (spinTargetAngleDeg - spinStartAngleDeg) * eased
        if (t >= 1f) {
            wheelAngleDeg = ((spinTargetAngleDeg % 360f) + 360f) % 360f
            isSpinning = false
        }
        return true
    }

    fun activeRevealResult(): DesktopRouletteSpinResult? {
        return if (!isSpinning) lastResult else null
    }
}

sealed class DesktopRouletteClickAction {
    object None : DesktopRouletteClickAction()
    object Close : DesktopRouletteClickAction()
    object Spin : DesktopRouletteClickAction()
    object Queue : DesktopRouletteClickAction()
    object PlayNow : DesktopRouletteClickAction()
    object EditContestants : DesktopRouletteClickAction()
    object EditDare : DesktopRouletteClickAction()
    data class SelectMode(val mode: DesktopPartyGameMode) : DesktopRouletteClickAction()
}

/**
 * High-DPI Neon Song Roulette / Mystery Wheel Graphics2D overlay renderer & hit-tester.
 * Renders cleanly on both JavaFX (via StageCanvas overlay buffer) and Swing fallback.
 */
class DesktopRouletteOverlayRenderer {

    private var modalBounds: Rectangle = Rectangle()
    private var closeBtnBounds: Rectangle = Rectangle()
    private var spinBtnBounds: Rectangle = Rectangle()
    private var queueBtnBounds: Rectangle = Rectangle()
    private var playNowBtnBounds: Rectangle = Rectangle()
    private var editContestantsBounds: Rectangle = Rectangle()
    private var editDareBounds: Rectangle = Rectangle()
    private val modeTabBounds = mutableListOf<Pair<DesktopPartyGameMode, Rectangle>>()

    fun handleClick(x: Int, y: Int, controller: DesktopRouletteController): DesktopRouletteClickAction {
        if (!controller.isOpen) return DesktopRouletteClickAction.None
        if (closeBtnBounds.contains(x, y)) return DesktopRouletteClickAction.Close
        if (!modalBounds.contains(x, y)) return DesktopRouletteClickAction.Close

        for ((mode, rect) in modeTabBounds) {
            if (rect.contains(x, y)) {
                return DesktopRouletteClickAction.SelectMode(mode)
            }
        }
        if (spinBtnBounds.contains(x, y)) return DesktopRouletteClickAction.Spin
        if (editContestantsBounds.contains(x, y)) return DesktopRouletteClickAction.EditContestants
        if (editDareBounds.contains(x, y)) return DesktopRouletteClickAction.EditDare

        val revealed = controller.activeRevealResult()
        if (revealed != null) {
            if (queueBtnBounds.contains(x, y)) return DesktopRouletteClickAction.Queue
            if (playNowBtnBounds.contains(x, y)) return DesktopRouletteClickAction.PlayNow
        }
        return DesktopRouletteClickAction.None
    }

    fun draw(
        g2: Graphics2D,
        stageW: Int,
        stageH: Int,
        controller: DesktopRouletteController,
        isTrackPlaying: Boolean
    ) {
        if (!controller.isOpen) return

        val origHints = g2.renderingHints
        val origColor = g2.color
        val origFont = g2.font
        val origStroke = g2.stroke

        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

        // Dim backdrop
        g2.color = Color(5, 8, 18, 195)
        g2.fillRect(0, 0, stageW, stageH)

        val mw = min(920, (stageW * 0.88f).toInt()).coerceAtLeast(620)
        val mh = min(590, (stageH * 0.86f).toInt()).coerceAtLeast(450)
        val mx = (stageW - mw) / 2
        val my = (stageH - mh) / 2
        modalBounds = Rectangle(mx, my, mw, mh)

        // Neon modal shell
        g2.paint = GradientPaint(
            mx.toFloat(), my.toFloat(), Color(14, 18, 38, 248),
            mx.toFloat(), (my + mh).toFloat(), Color(10, 12, 26, 250)
        )
        g2.fill(RoundRectangle2D.Float(mx.toFloat(), my.toFloat(), mw.toFloat(), mh.toFloat(), 24f, 24f))

        val accent = parseHexColor(controller.mode.accentHex, Color(0, 229, 255))
        g2.color = Color(accent.red, accent.green, accent.blue, 180)
        g2.stroke = BasicStroke(2.2f)
        g2.draw(RoundRectangle2D.Float(mx.toFloat(), my.toFloat(), mw.toFloat(), mh.toFloat(), 24f, 24f))

        // Header
        val pad = 22
        DesktopIcons.drawRouletteWheelIcon(g2, (mx + pad + 14).toFloat(), (my + 30).toFloat(), 24f, accent)
        g2.font = Font("Segoe UI", Font.BOLD, 20)
        g2.color = Color.WHITE
        g2.drawString("PARTY ROULETTE & MYSTERY WHEEL", mx + pad + 36, my + 36)

        // Badge pill
        val badgeText = controller.mode.badge
        g2.font = Font("Segoe UI", Font.BOLD, 11)
        val badgeFm = g2.fontMetrics
        val badgeW = badgeFm.stringWidth(badgeText) + 18
        val badgeX = mx + mw - pad - 44 - badgeW
        g2.color = Color(accent.red, accent.green, accent.blue, 45)
        g2.fill(RoundRectangle2D.Float(badgeX.toFloat(), (my + 18).toFloat(), badgeW.toFloat(), 24f, 12f, 12f))
        g2.color = accent
        g2.drawString(badgeText, badgeX + 9, my + 34)

        // Close button
        val closeSize = 32
        closeBtnBounds = Rectangle(mx + mw - pad - closeSize, my + 14, closeSize, closeSize)
        g2.color = Color(255, 255, 255, 24)
        g2.fillOval(closeBtnBounds.x, closeBtnBounds.y, closeSize, closeSize)
        g2.color = Color(255, 130, 150)
        g2.stroke = BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g2.drawLine(closeBtnBounds.x + 10, closeBtnBounds.y + 10, closeBtnBounds.x + 22, closeBtnBounds.y + 22)
        g2.drawLine(closeBtnBounds.x + 22, closeBtnBounds.y + 10, closeBtnBounds.x + 10, closeBtnBounds.y + 22)

        // Mode Tabs Bar
        val tabY = my + 58
        val tabH = 34
        val modes = DesktopPartyGameMode.entries
        val totalTabW = mw - (pad * 2)
        val tabGap = 8
        val singleTabW = (totalTabW - tabGap * (modes.size - 1)) / modes.size
        modeTabBounds.clear()
        for ((idx, m) in modes.withIndex()) {
            val tx = mx + pad + idx * (singleTabW + tabGap)
            val rect = Rectangle(tx, tabY, singleTabW, tabH)
            modeTabBounds.add(m to rect)
            val isSelected = m == controller.mode
            val mAccent = parseHexColor(m.accentHex, Color.CYAN)
            if (isSelected) {
                g2.color = Color(mAccent.red, mAccent.green, mAccent.blue, 60)
                g2.fill(RoundRectangle2D.Float(tx.toFloat(), tabY.toFloat(), singleTabW.toFloat(), tabH.toFloat(), 10f, 10f))
                g2.color = mAccent
                g2.stroke = BasicStroke(1.8f)
                g2.draw(RoundRectangle2D.Float(tx.toFloat(), tabY.toFloat(), singleTabW.toFloat(), tabH.toFloat(), 10f, 10f))
            } else {
                g2.color = Color(255, 255, 255, 14)
                g2.fill(RoundRectangle2D.Float(tx.toFloat(), tabY.toFloat(), singleTabW.toFloat(), tabH.toFloat(), 10f, 10f))
                g2.color = Color(255, 255, 255, 40)
                g2.stroke = BasicStroke(1f)
                g2.draw(RoundRectangle2D.Float(tx.toFloat(), tabY.toFloat(), singleTabW.toFloat(), tabH.toFloat(), 10f, 10f))
            }
            g2.font = Font("Segoe UI", Font.BOLD, 12)
            g2.color = if (isSelected) Color.WHITE else Color(195, 208, 232)
            val fm = g2.fontMetrics
            val labelW = fm.stringWidth(m.title)
            g2.drawString(m.title, tx + (singleTabW - labelW) / 2, tabY + 22)
        }

        // Body Columns: Left = Wheel + Spin CTA, Right = Config + Result Card
        val bodyTop = tabY + tabH + 16
        val bodyH = (my + mh) - bodyTop - 20
        val leftW = (mw * 0.44f).toInt()
        val rightX = mx + pad + leftW + 18
        val rightW = (mx + mw - pad) - rightX

        // Left: Animated Wheel
        val wheelCx = mx + pad + leftW / 2f
        val wheelCy = bodyTop + (bodyH - 64) / 2f + 6f
        val wheelRadius = (min(leftW.toFloat(), (bodyH - 76).toFloat()) * 0.46f).coerceIn(95f, 155f)
        drawWheel(g2, wheelCx, wheelCy, wheelRadius, controller.wheelAngleDeg, accent)

        // Spin CTA button below wheel
        val spinW = min(260, leftW - 12)
        val spinH = 44
        val spinX = (wheelCx - spinW / 2f).toInt()
        val spinY = my + mh - 20 - spinH
        spinBtnBounds = Rectangle(spinX, spinY, spinW, spinH)
        g2.paint = GradientPaint(
            spinX.toFloat(), spinY.toFloat(), accent,
            (spinX + spinW).toFloat(), spinY.toFloat(), Color(0, 229, 255)
        )
        g2.fill(RoundRectangle2D.Float(spinX.toFloat(), spinY.toFloat(), spinW.toFloat(), spinH.toFloat(), 14f, 14f))
        g2.font = Font("Segoe UI", Font.BOLD, 14)
        g2.color = Color(10, 14, 24)
        val spinLabel = if (controller.isSpinning) "SPINNING..." else "SPIN THE WHEEL!"
        val sfm = g2.fontMetrics
        g2.drawString(spinLabel, spinX + (spinW - sfm.stringWidth(spinLabel)) / 2, spinY + 27)

        // Right Column: Setup Controls & Result Card
        var curY = bodyTop

        // Mode description
        g2.font = Font("Segoe UI", Font.PLAIN, 12)
        g2.color = Color(175, 195, 225)
        g2.drawString(truncateToWidth(g2, controller.mode.description, rightW), rightX, curY + 13)
        curY += 22

        // Contestants pill row (for SINGER, DARE, BATTLE, ALL)
        editContestantsBounds = Rectangle()
        if (controller.mode != DesktopPartyGameMode.SONG) {
            val rowH = 38
            g2.color = Color(255, 255, 255, 16)
            g2.fill(RoundRectangle2D.Float(rightX.toFloat(), curY.toFloat(), rightW.toFloat(), rowH.toFloat(), 10f, 10f))
            g2.color = Color(255, 215, 0, 80)
            g2.stroke = BasicStroke(1f)
            g2.draw(RoundRectangle2D.Float(rightX.toFloat(), curY.toFloat(), rightW.toFloat(), rowH.toFloat(), 10f, 10f))

            g2.font = Font("Segoe UI", Font.BOLD, 12)
            g2.color = Color(255, 215, 0)
            val listText = "CONTESTANTS (${controller.contestants.size}): ${controller.contestants.joinToString(", ")}"
            g2.drawString(truncateToWidth(g2, listText, rightW - 96), rightX + 12, curY + 24)

            val editW = 74
            editContestantsBounds = Rectangle(rightX + rightW - editW - 8, curY + 6, editW, 26)
            g2.color = Color(255, 215, 0, 40)
            g2.fill(RoundRectangle2D.Float(editContestantsBounds.x.toFloat(), editContestantsBounds.y.toFloat(), editW.toFloat(), 26f, 8f, 8f))
            g2.color = Color(255, 230, 120)
            g2.font = Font("Segoe UI", Font.BOLD, 11)
            g2.drawString("EDIT", editContestantsBounds.x + 22, editContestantsBounds.y + 17)

            curY += rowH + 8
        }

        // Dare config pill row (for DARE, ALL)
        editDareBounds = Rectangle()
        if (controller.mode == DesktopPartyGameMode.DARE || controller.mode == DesktopPartyGameMode.ALL) {
            val rowH = 42
            g2.color = Color(255, 82, 82, 24)
            g2.fill(RoundRectangle2D.Float(rightX.toFloat(), curY.toFloat(), rightW.toFloat(), rowH.toFloat(), 10f, 10f))
            g2.color = Color(255, 82, 82, 110)
            g2.stroke = BasicStroke(1f)
            g2.draw(RoundRectangle2D.Float(rightX.toFloat(), curY.toFloat(), rightW.toFloat(), rowH.toFloat(), 10f, 10f))

            g2.font = Font("Segoe UI", Font.BOLD, 12)
            g2.color = Color(255, 160, 160)
            val titleDisplay = controller.customDareTitle.trim().ifBlank { "Random Party Dare" }
            val penaltyDisplay = controller.customDarePenalty.trim().ifBlank { "Default Shot/Penalty" }
            g2.drawString(
                truncateToWidth(g2, "DARE STAKES (TARGET ${controller.customTargetScore}+ PTS): $titleDisplay", rightW - 96),
                rightX + 12,
                curY + 17
            )
            g2.font = Font("Segoe UI", Font.PLAIN, 11)
            g2.color = Color(220, 200, 205)
            g2.drawString(truncateToWidth(g2, "Penalty: $penaltyDisplay", rightW - 96), rightX + 12, curY + 34)

            val editW = 74
            editDareBounds = Rectangle(rightX + rightW - editW - 8, curY + 8, editW, 26)
            g2.color = Color(255, 82, 82, 55)
            g2.fill(RoundRectangle2D.Float(editDareBounds.x.toFloat(), editDareBounds.y.toFloat(), editW.toFloat(), 26f, 8f, 8f))
            g2.color = Color.WHITE
            g2.font = Font("Segoe UI", Font.BOLD, 11)
            g2.drawString("DARE", editDareBounds.x + 20, editDareBounds.y + 17)

            curY += rowH + 10
        }

        // Result / Reveal Card
        val resCardH = (my + mh - 20) - curY
        val resRect = Rectangle(rightX, curY, rightW, resCardH.coerceAtLeast(140))
        g2.color = Color(8, 12, 24, 220)
        g2.fill(RoundRectangle2D.Float(resRect.x.toFloat(), resRect.y.toFloat(), resRect.width.toFloat(), resRect.height.toFloat(), 16f, 16f))
        g2.color = Color(accent.red, accent.green, accent.blue, 120)
        g2.stroke = BasicStroke(1.5f)
        g2.draw(RoundRectangle2D.Float(resRect.x.toFloat(), resRect.y.toFloat(), resRect.width.toFloat(), resRect.height.toFloat(), 16f, 16f))

        queueBtnBounds = Rectangle()
        playNowBtnBounds = Rectangle()

        val result = controller.lastResult
        when {
            controller.isSpinning -> {
                g2.font = Font("Segoe UI", Font.BOLD, 18)
                g2.color = accent
                val msg = "SPINNING THE WHEEL..."
                val fm = g2.fontMetrics
                g2.drawString(msg, resRect.x + (resRect.width - fm.stringWidth(msg)) / 2, resRect.y + resRect.height / 2)
            }
            result != null -> {
                var ry = resRect.y + 26
                val chColor = parseHexColor(result.challenge.accentHex, accent)
                g2.font = Font("Segoe UI", Font.BOLD, 12)
                g2.color = chColor
                g2.drawString("${result.mode.badge}  •  ${result.challenge.title.uppercase()}", resRect.x + 16, ry)
                ry += 24

                if (result.mode == DesktopPartyGameMode.BATTLE && result.battleP1 != null && result.battleP2 != null) {
                    DesktopIcons.drawSwordsIcon(g2, (resRect.x + 26).toFloat(), (ry - 6).toFloat(), 18f, Color(255, 145, 0))
                    g2.font = Font("Segoe UI", Font.BOLD, 17)
                    g2.color = Color(255, 200, 90)
                    g2.drawString(truncateToWidth(g2, "DUEL: ${result.battleP1} VS ${result.battleP2}", resRect.width - 54), resRect.x + 44, ry)
                    ry += 26
                } else if (result.mode != DesktopPartyGameMode.SONG) {
                    DesktopIcons.drawCrownIcon(g2, (resRect.x + 26).toFloat(), (ry - 6).toFloat(), 16f, Color(255, 215, 0))
                    g2.font = Font("Segoe UI", Font.BOLD, 17)
                    g2.color = Color(255, 224, 102)
                    g2.drawString(truncateToWidth(g2, "SINGER: ${result.singer}", resRect.width - 54), resRect.x + 44, ry)
                    ry += 26
                }

                // Song line
                g2.font = Font("Segoe UI", Font.BOLD, 18)
                g2.color = Color.WHITE
                g2.drawString(
                    truncateToWidth(g2, "#${result.song.songNumber}  ${result.song.title}", resRect.width - 32),
                    resRect.x + 16,
                    ry
                )
                ry += 20
                g2.font = Font("Segoe UI", Font.PLAIN, 13)
                g2.color = Color(165, 185, 220)
                g2.drawString(truncateToWidth(g2, result.song.artist, resRect.width - 32), resRect.x + 16, ry)
                ry += 22

                // Dare card
                result.dare?.let { d ->
                    val dareBoxH = 56
                    g2.color = Color(255, 82, 82, 34)
                    g2.fill(RoundRectangle2D.Float((resRect.x + 14).toFloat(), ry.toFloat(), (resRect.width - 28).toFloat(), dareBoxH.toFloat(), 10f, 10f))
                    g2.color = Color(255, 110, 110, 140)
                    g2.stroke = BasicStroke(1.2f)
                    g2.draw(RoundRectangle2D.Float((resRect.x + 14).toFloat(), ry.toFloat(), (resRect.width - 28).toFloat(), dareBoxH.toFloat(), 10f, 10f))
                    DesktopIcons.drawShieldIcon(g2, (resRect.x + 30).toFloat(), (ry + 18).toFloat(), 16f, Color(255, 105, 105))
                    g2.font = Font("Segoe UI", Font.BOLD, 12)
                    g2.color = Color(255, 160, 160)
                    g2.drawString(truncateToWidth(g2, "DARE: ${d.title} (TARGET ${d.targetScore}+ PTS)", resRect.width - 66), resRect.x + 46, ry + 20)
                    g2.font = Font("Segoe UI", Font.PLAIN, 11)
                    g2.color = Color(245, 220, 220)
                    g2.drawString(truncateToWidth(g2, "Fail Penalty: ${d.penaltyDesc}", resRect.width - 44), resRect.x + 22, ry + 42)
                }

                // Bottom Queue + Play Now CTA row
                val btnH = 40
                val btnY = resRect.y + resRect.height - btnH - 14
                val gap = 12
                val halfW = (resRect.width - 32 - gap) / 2
                queueBtnBounds = Rectangle(resRect.x + 16, btnY, halfW, btnH)
                playNowBtnBounds = Rectangle(resRect.x + 16 + halfW + gap, btnY, halfW, btnH)

                g2.color = Color(0, 230, 118)
                g2.fill(RoundRectangle2D.Float(queueBtnBounds.x.toFloat(), queueBtnBounds.y.toFloat(), halfW.toFloat(), btnH.toFloat(), 12f, 12f))
                g2.font = Font("Segoe UI", Font.BOLD, 13)
                g2.color = Color(8, 16, 12)
                val qLbl = "QUEUE SONG"
                g2.drawString(qLbl, queueBtnBounds.x + (halfW - g2.fontMetrics.stringWidth(qLbl)) / 2, btnY + 25)

                g2.color = Color(0, 229, 255)
                g2.fill(RoundRectangle2D.Float(playNowBtnBounds.x.toFloat(), playNowBtnBounds.y.toFloat(), halfW.toFloat(), btnH.toFloat(), 12f, 12f))
                g2.color = Color(8, 14, 24)
                val pLbl = if (isTrackPlaying) "PLAY NOW (INTERRUPT)" else "PLAY NOW"
                g2.drawString(pLbl, playNowBtnBounds.x + (halfW - g2.fontMetrics.stringWidth(pLbl)) / 2, btnY + 25)
            }
            else -> {
                g2.font = Font("Segoe UI", Font.BOLD, 15)
                g2.color = Color(205, 220, 245)
                val l1 = "Pick a Party Mode above and spin the wheel!"
                val l2 = "Result can be queued or played immediately."
                g2.drawString(l1, resRect.x + (resRect.width - g2.fontMetrics.stringWidth(l1)) / 2, resRect.y + resRect.height / 2 - 8)
                g2.font = Font("Segoe UI", Font.PLAIN, 12)
                g2.color = Color(145, 165, 200)
                g2.drawString(l2, resRect.x + (resRect.width - g2.fontMetrics.stringWidth(l2)) / 2, resRect.y + resRect.height / 2 + 14)
            }
        }

        g2.color = origColor
        g2.font = origFont
        g2.stroke = origStroke
        g2.setRenderingHints(origHints)
    }

    private fun drawWheel(
        g2: Graphics2D,
        cx: Float,
        cy: Float,
        radius: Float,
        angleDeg: Float,
        accent: Color
    ) {
        val segs = DEFAULT_DESKTOP_ROULETTE_CHALLENGES
        val segCount = segs.size.coerceAtLeast(1)
        val sweep = 360f / segCount.toFloat()

        // Outer neon rim glow
        g2.color = Color(accent.red, accent.green, accent.blue, 55)
        g2.fill(Ellipse2D.Float(cx - radius - 8f, cy - radius - 8f, (radius + 8f) * 2f, (radius + 8f) * 2f))

        for (i in 0 until segCount) {
            val ch = segs[i]
            val segColor = parseHexColor(ch.accentHex, accent)
            val startDeg = -(angleDeg + i * sweep)
            val arc = Arc2D.Float(
                cx - radius, cy - radius, radius * 2f, radius * 2f,
                startDeg, -sweep, Arc2D.PIE
            )
            g2.color = Color(segColor.red, segColor.green, segColor.blue, 210)
            g2.fill(arc)
            g2.color = Color(12, 16, 30)
            g2.stroke = BasicStroke(2f)
            g2.draw(arc)

            // Label along mid-angle
            val midRad = Math.toRadians((angleDeg + i * sweep + sweep / 2f).toDouble())
            val tx = cx + (radius * 0.60f * cos(midRad)).toFloat()
            val ty = cy + (radius * 0.60f * sin(midRad)).toFloat()
            val shortTitle = ch.title.split(" ").take(2).joinToString(" ")
            g2.font = Font("Segoe UI", Font.BOLD, 10)
            val fm = g2.fontMetrics
            val lw = fm.stringWidth(shortTitle)
            g2.color = Color(10, 12, 24, 185)
            g2.drawString(shortTitle, tx - lw / 2f + 1f, ty + 4f)
            g2.color = Color.WHITE
            g2.drawString(shortTitle, tx - lw / 2f, ty + 3f)
        }

        // Rim border
        g2.color = Color(255, 255, 255, 190)
        g2.stroke = BasicStroke(3f)
        g2.draw(Ellipse2D.Float(cx - radius, cy - radius, radius * 2f, radius * 2f))

        // Center hub
        val hubR = radius * 0.24f
        g2.color = Color(14, 18, 36)
        g2.fill(Ellipse2D.Float(cx - hubR, cy - hubR, hubR * 2f, hubR * 2f))
        g2.color = accent
        g2.stroke = BasicStroke(2.6f)
        g2.draw(Ellipse2D.Float(cx - hubR, cy - hubR, hubR * 2f, hubR * 2f))
        g2.font = Font("Segoe UI", Font.BOLD, 11)
        g2.color = Color.WHITE
        val hubLbl = "SPIN"
        g2.drawString(hubLbl, cx - g2.fontMetrics.stringWidth(hubLbl) / 2f, cy + 4f)

        // Top Gold Pointer Triangle
        val ptrY = cy - radius - 4f
        val ptr = Polygon().apply {
            addPoint((cx - 12).toInt(), (ptrY - 12).toInt())
            addPoint((cx + 12).toInt(), (ptrY - 12).toInt())
            addPoint(cx.toInt(), (ptrY + 12).toInt())
        }
        g2.color = Color(255, 215, 0)
        g2.fillPolygon(ptr)
        g2.color = Color(15, 20, 35)
        g2.stroke = BasicStroke(1.8f)
        g2.drawPolygon(ptr)
    }

    private fun truncateToWidth(g2: Graphics2D, text: String, maxW: Int): String {
        val fm = g2.fontMetrics
        if (fm.stringWidth(text) <= maxW) return text
        var s = text
        while (s.length > 3 && fm.stringWidth("$s...") > maxW) {
            s = s.dropLast(1)
        }
        return "$s..."
    }

    private fun parseHexColor(hex: String, fallback: Color): Color {
        return try {
            Color.decode(hex.trim())
        } catch (_: Exception) {
            fallback
        }
    }
}
