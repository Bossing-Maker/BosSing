package com.example.midikaraokeplayer.desktop.ui

import com.example.midikaraokeplayer.desktop.audio.DesktopPerformanceRecorder
import com.example.midikaraokeplayer.desktop.audio.DesktopVocalEqPreset
import com.example.midikaraokeplayer.desktop.audio.DesktopVocalPreset
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettings
import com.example.midikaraokeplayer.desktop.player.DesktopMidiPlayer
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.geom.RoundRectangle2D
import java.util.Locale

/**
 * Shared rendering & hit-testing helpers for Parity Phase 5 Audio Extras in DesktopStageWindow:
 * - Live top-right [REC MM:SS] pill using vector icons
 * - SETTINGS -> AUDIO Card 4: VOCAL FX & MIC STUDIO (Monitor, Mic Vol, Echo, Vocal Preset, Gate, Keypad Voice)
 * - SETTINGS -> AUDIO Card 4B: VOCAL EQUALIZER (3-Band EQ: Preset, Low 120Hz, Mid 1.25kHz, High 4.5kHz)
 * - SETTINGS -> AUDIO Card 5: PERFORMANCE RECORDER (Start/Stop, Open Folder, Play/Stop & Delete rows)
 */
object DesktopStageAudioExtrasDrawer {

    const val CARD4_VOCAL_FX_Y = 836f
    const val CARD4_VOCAL_FX_H = 314f
    const val CARD4B_VOCAL_EQ_Y = 1160f
    const val CARD4B_VOCAL_EQ_H = 234f
    const val CARD5_RECORDER_Y = 1404f
    const val CARD6_OUTPUT_DEVICE_H = 128f
    const val MAX_VISIBLE_RECORDINGS = 6

    private fun formatEqDb(db: Float): String {
        val rounded = (kotlin.math.round(db * 10.0f) / 10.0f)
        return when {
            kotlin.math.abs(rounded) < 0.05f -> "0.0 dB"
            rounded > 0f -> String.format(Locale.US, "+%.1f dB", rounded)
            else -> String.format(Locale.US, "%.1f dB", rounded)
        }
    }

    fun computeCard5RecorderHeight(recorder: DesktopPerformanceRecorder): Float {
        val visibleCount = recorder.listRecordings().size.coerceIn(1, MAX_VISIBLE_RECORDINGS)
        return 34f + 44f + (visibleCount * 42f) + 8f
    }

    fun computeCard6OutputDeviceY(recorder: DesktopPerformanceRecorder): Float {
        return CARD5_RECORDER_Y + computeCard5RecorderHeight(recorder) + 10f
    }

    fun computeAudioTabTotalBottom(recorder: DesktopPerformanceRecorder): Int {
        return (computeCard6OutputDeviceY(recorder) + CARD6_OUTPUT_DEVICE_H + 10f).toInt()
    }

    fun drawRecStatusPill(
        g2: Graphics2D,
        rightAnchorX: Float,
        pillY: Float,
        pillH: Float,
        recorder: DesktopPerformanceRecorder
    ): Float {
        if (!recorder.isRecording.get()) return rightAnchorX

        val elapsedSec = ((System.currentTimeMillis() - recorder.recordingStartMs).coerceAtLeast(0L) / 1000L)
        val recLabel = String.format(Locale.US, "REC %02d:%02d", elapsedSec / 60L, elapsedSec % 60L)
        g2.font = Font("Segoe UI", Font.BOLD, 12)
        val textW = g2.fontMetrics.stringWidth(recLabel)
        val pillW = maxOf(108f, textW + 38f)
        val pillX = rightAnchorX - 8f - pillW
        val isPulseOn = (System.currentTimeMillis() / 450L) % 2L == 0L

        g2.color = Color(0, 0, 0, 120)
        g2.fill(RoundRectangle2D.Float(pillX + 2f, pillY + 3f, pillW, pillH, 12f, 12f))

        g2.paint = GradientPaint(
            pillX, pillY, Color(0x4A, 0x10, 0x18),
            pillX, pillY + pillH, Color(0x28, 0x08, 0x0C)
        )
        g2.fill(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 12f, 12f))

        g2.color = if (isPulseOn) Color(0xFF, 0x52, 0x52) else Color(0xD3, 0x2F, 0x2F)
        g2.stroke = BasicStroke(1.8f)
        g2.draw(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 12f, 12f))

        val dotRadius = if (isPulseOn) 5.5f else 4.5f
        val dotColor = if (isPulseOn) Color(0xFF, 0x52, 0x52) else Color(0xEF, 0x9A, 0x9A)
        DesktopIcons.drawRecordDotIcon(g2, pillX + 18f, pillY + pillH / 2f, dotRadius, dotColor)

        g2.font = Font("Segoe UI", Font.BOLD, 12)
        g2.color = Color(0xFF, 0xEB, 0xEE)
        g2.drawString(recLabel, pillX + 30f, pillY + (pillH / 2f) + 5f)

        return pillX
    }

    fun drawAudioExtrasCards(
        g2: Graphics2D,
        dx: Float,
        stageSettings: DesktopStageSettings,
        midiPlayer: DesktopMidiPlayer,
        drawSectionCard: (x: Float, y: Float, w: Float, h: Float, title: String, accent: Color, iconDrawer: (Float, Float) -> Unit) -> Unit,
        drawSliderRow: (y: Float, title: String, valueText: String, fraction: Float, accent: Color) -> Unit,
        drawCompactRow: (y: Float, title: String, valueText: String, valueColor: Color) -> Unit,
        drawActionRow: (y: Float, title: String, actionText: String, accent: Color) -> Unit,
        drawButton: (
            text: String,
            x: Float,
            y: Float,
            w: Float,
            h: Float,
            topColor: Color,
            bottomColor: Color,
            rimColor: Color,
            textColor: Color,
            fontSize: Int,
            cornerRadius: Float,
            iconSize: Float,
            iconDrawer: ((Float, Float, Float, Color) -> Unit)?
        ) -> Unit
    ) {
        // Section Card 4: VOCAL FX & MIC STUDIO (836..1150)
        drawSectionCard(dx + 10f, CARD4_VOCAL_FX_Y, 380f, CARD4_VOCAL_FX_H, "VOCAL FX & MIC STUDIO", Color(0xFF, 0x40, 0x81)) { ix, iy ->
            DesktopIcons.drawMicIcon(g2, ix, iy, 12f, Color(0xFF, 0x40, 0x81))
        }

        val monitorOn = midiPlayer.micFxEngine.isMonitorEnabled || stageSettings.isMicMonitorEnabled
        drawActionRow(
            870f,
            "Speaker Mic Monitor",
            if (monitorOn) "ON (LIVE)" else "OFF",
            if (monitorOn) Color(0x00, 0xE6, 0x76) else Color(140, 155, 175)
        )

        val micVolVal = midiPlayer.micFxEngine.micVolume.coerceIn(0f, 1.5f)
        val micVolPct = (micVolVal * 100f).toInt()
        drawSliderRow(
            914f,
            "Mic Volume",
            "$micVolPct%",
            (micVolVal / 1.5f).coerceIn(0f, 1f),
            Color(0x00, 0xF5, 0xA0)
        )

        val echoVal = midiPlayer.micFxEngine.echoLevel.coerceIn(0f, 1.0f)
        val echoPct = (echoVal * 100f).toInt()
        drawSliderRow(
            964f,
            "Vocal Echo Level",
            "$echoPct%",
            echoVal.coerceIn(0f, 1f),
            Color(0x00, 0xE5, 0xFF)
        )

        val preset = midiPlayer.micFxEngine.vocalPreset
        val presetColor = when (preset) {
            DesktopVocalPreset.DRY -> Color(165, 180, 200)
            DesktopVocalPreset.KARAOKE -> Color(0x00, 0xE6, 0x76)
            DesktopVocalPreset.CONCERT -> Color(0xFF, 0x40, 0x81)
            DesktopVocalPreset.STUDIO -> Color(0xFF, 0xD7, 0x00)
        }
        drawCompactRow(1014f, "Vocal Preset", preset.displayName.uppercase(Locale.US), presetColor)

        val gateOn = midiPlayer.micFxEngine.isNoiseGateEnabled
        drawActionRow(
            1058f,
            "Mic Noise Gate",
            if (gateOn) "ON" else "OFF",
            if (gateOn) Color(0x00, 0xF5, 0xFF) else Color(140, 155, 175)
        )

        val voiceSfxOn = midiPlayer.buttonVoiceManager.isEnabled
        drawActionRow(
            1102f,
            "Keypad Voice SFX",
            if (voiceSfxOn) "ON" else "OFF",
            if (voiceSfxOn) Color(0xFF, 0xE6, 0x00) else Color(140, 155, 175)
        )

        // Section Card 4B: VOCAL EQUALIZER (3-BAND EQ) (1160..1394)
        drawSectionCard(dx + 10f, CARD4B_VOCAL_EQ_Y, 380f, CARD4B_VOCAL_EQ_H, "VOCAL EQUALIZER (3-BAND EQ)", Color(0x00, 0xE5, 0xFF)) { ix, iy ->
            DesktopIcons.drawMicIcon(g2, ix, iy, 12f, Color(0x00, 0xE5, 0xFF))
        }

        drawButton(
            "Reset Flat",
            dx + 286f,
            CARD4B_VOCAL_EQ_Y + 6f,
            92f,
            22f,
            Color(0x28, 0x38, 0x54),
            Color(0x14, 0x1E, 0x30),
            Color(0x00, 0xE5, 0xFF),
            Color(0x00, 0xE5, 0xFF),
            10,
            5f,
            0f,
            null
        )

        val eqPreset = midiPlayer.micFxEngine.vocalEqPreset
        val eqPresetColor = when (eqPreset) {
            DesktopVocalEqPreset.FLAT -> Color(165, 180, 200)
            DesktopVocalEqPreset.WARM -> Color(0xFF, 0xB3, 0x00)
            DesktopVocalEqPreset.BRIGHT -> Color(0x00, 0xF5, 0xFF)
            DesktopVocalEqPreset.KARAOKE -> Color(0x00, 0xE6, 0x76)
            DesktopVocalEqPreset.PRESENCE -> Color(0xFF, 0x40, 0x81)
            DesktopVocalEqPreset.CUSTOM -> Color(0xE0, 0x40, 0xFB)
        }
        drawCompactRow(CARD4B_VOCAL_EQ_Y + 34f, "Vocal EQ Preset", eqPreset.displayName.uppercase(Locale.US), eqPresetColor)

        val eqLow = midiPlayer.micFxEngine.vocalEqLowDb.coerceIn(-12f, 12f)
        drawSliderRow(
            CARD4B_VOCAL_EQ_Y + 78f,
            "Vocal Low (120Hz)",
            formatEqDb(eqLow),
            ((eqLow + 12f) / 24f).coerceIn(0f, 1f),
            Color(0xFF, 0xB3, 0x00)
        )

        val eqMid = midiPlayer.micFxEngine.vocalEqMidDb.coerceIn(-12f, 12f)
        drawSliderRow(
            CARD4B_VOCAL_EQ_Y + 128f,
            "Vocal Mid (1.2kHz)",
            formatEqDb(eqMid),
            ((eqMid + 12f) / 24f).coerceIn(0f, 1f),
            Color(0x00, 0xE6, 0x76)
        )

        val eqHigh = midiPlayer.micFxEngine.vocalEqHighDb.coerceIn(-12f, 12f)
        drawSliderRow(
            CARD4B_VOCAL_EQ_Y + 178f,
            "Vocal High (4.5kHz)",
            formatEqDb(eqHigh),
            ((eqHigh + 12f) / 24f).coerceIn(0f, 1f),
            Color(0x00, 0xE5, 0xFF)
        )

        // Section Card 5: PERFORMANCE RECORDER (1404..)
        val recorder = midiPlayer.performanceRecorder
        val recordings = recorder.listRecordings().take(MAX_VISIBLE_RECORDINGS)
        val visibleRows = recordings.size.coerceAtLeast(1)
        val recCardH = 34f + 44f + (visibleRows * 42f) + 8f

        drawSectionCard(dx + 10f, CARD5_RECORDER_Y, 380f, recCardH, "PERFORMANCE RECORDER", Color(0xFF, 0x52, 0x52)) { ix, iy ->
            DesktopIcons.drawRecordDotIcon(g2, ix + 6f, iy + 6f, 5.5f, Color(0xFF, 0x52, 0x52))
        }

        drawButton(
            "Open Folder",
            dx + 286f,
            CARD5_RECORDER_Y + 6f,
            92f,
            22f,
            Color(0x28, 0x38, 0x54),
            Color(0x14, 0x1E, 0x30),
            Color(0x00, 0xF5, 0xFF),
            Color(0x00, 0xF5, 0xFF),
            10,
            5f,
            10f
        ) { ix, iy, sz, clr ->
            DesktopIcons.drawFolderIcon(g2, ix, iy, sz, clr)
        }

        val isRec = recorder.isRecording.get()
        val recTitle = if (isRec) {
            val sec = ((System.currentTimeMillis() - recorder.recordingStartMs).coerceAtLeast(0L) / 1000L)
            String.format(Locale.US, "REC LIVE %02d:%02d", sec / 60L, sec % 60L)
        } else {
            "Vocal Recording"
        }
        drawActionRow(
            CARD5_RECORDER_Y + 34f,
            recTitle,
            if (isRec) "STOP REC" else "START REC",
            if (isRec) Color(0xFF, 0x52, 0x52) else Color(0x00, 0xE6, 0x76)
        )

        val listStartY = CARD5_RECORDER_Y + 78f
        if (recordings.isEmpty()) {
            g2.font = Font("Segoe UI", Font.PLAIN, 11)
            g2.color = Color(145, 160, 185)
            g2.drawString("No .wav recordings yet - press START REC", dx + 22f, listStartY + 23f)
        } else {
            val activePlayPath = recorder.playingFilePath
            val isPlaying = recorder.isPlayingBack.get()
            for (i in recordings.indices) {
                val entry = recordings[i]
                val ry = listStartY + (i * 42f)
                val rowX = dx + 16f
                val rowW = 368f
                val rowH = 38f
                val isThisPlaying = isPlaying && activePlayPath == entry.file.absolutePath

                g2.color = Color(16, 24, 40)
                g2.fill(RoundRectangle2D.Float(rowX, ry, rowW, rowH, 8f, 8f))
                g2.color = if (isThisPlaying) Color(0x00, 0xE6, 0x76) else Color(35, 50, 75)
                g2.stroke = BasicStroke(1.1f)
                g2.draw(RoundRectangle2D.Float(rowX, ry, rowW, rowH, 8f, 8f))

                val cleanName = entry.name.removeSuffix(".wav").take(26)
                val durSec = entry.durationSeconds.toInt().coerceAtLeast(0)
                val subText = String.format(
                    Locale.US,
                    "%02d:%02d  |  %d KB",
                    durSec / 60,
                    durSec % 60,
                    (entry.sizeBytes / 1024L).coerceAtLeast(1L)
                )

                g2.font = Font("Segoe UI", Font.BOLD, 11)
                g2.color = if (isThisPlaying) Color(0x00, 0xF5, 0xA0) else Color(225, 235, 250)
                g2.drawString(cleanName, rowX + 10f, ry + 16f)

                g2.font = Font("Courier New", Font.PLAIN, 10)
                g2.color = Color(150, 165, 190)
                g2.drawString(subText, rowX + 10f, ry + 30f)

                // Play / Stop Button (x = dx + 306..340)
                drawButton(
                    "",
                    dx + 306f,
                    ry + 5f,
                    34f,
                    28f,
                    if (isThisPlaying) Color(0x8E, 0x24, 0xAA) else Color(0x00, 0x7E, 0x5C),
                    Color(0x10, 0x1A, 0x2A),
                    if (isThisPlaying) Color(0xFF, 0x80, 0xAB) else Color(0x00, 0xE6, 0x76),
                    if (isThisPlaying) Color(0xFF, 0x80, 0xAB) else Color(0x00, 0xF5, 0xA0),
                    10,
                    5f,
                    11f
                ) { ix, iy, sz, clr ->
                    if (isThisPlaying) {
                        DesktopIcons.drawStopIcon(g2, ix, iy, sz, clr)
                    } else {
                        DesktopIcons.drawPlayIcon(g2, ix, iy, sz, clr)
                    }
                }

                // Delete Button (x = dx + 344..378)
                drawButton(
                    "",
                    dx + 344f,
                    ry + 5f,
                    34f,
                    28f,
                    Color(0x52, 0x1D, 0x24),
                    Color(0x28, 0x0E, 0x12),
                    Color(0xFF, 0x52, 0x52),
                    Color(0xFF, 0x8A, 0x80),
                    10,
                    5f,
                    12f
                ) { ix, iy, sz, clr ->
                    DesktopIcons.drawTrashIcon(g2, ix, iy, sz, clr)
                }
            }
        }
        // Section Card 6: AUDIO OUTPUT DEVICE (Bluetooth / Speaker Routing)
        val card6Y = computeCard6OutputDeviceY(recorder)
        drawSectionCard(dx + 10f, card6Y, 380f, CARD6_OUTPUT_DEVICE_H, "AUDIO OUTPUT DEVICE", Color(0x00, 0xE5, 0xFF)) { ix, iy ->
            DesktopIcons.drawMusicNoteIcon(g2, ix, iy, 12f, Color(0x00, 0xE5, 0xFF))
        }

        val selectedOut = stageSettings.audioOutputDeviceName.trim()
        val routeLabel = if (selectedOut.isEmpty()) "AUTO (System)" else selectedOut.take(18)
        drawCompactRow(card6Y + 34f, "Output Route", routeLabel, Color(0x00, 0xF5, 0xA0))

        val activeOut = midiPlayer.getActiveOutputDeviceName().ifBlank { "System Default" }
        drawActionRow(card6Y + 78f, "Active Speaker", activeOut.take(20), Color(0x00, 0xE5, 0xFF))
    }

    fun handleAudioExtrasClick(
        x: Int,
        cy: Int,
        isLeft: Boolean,
        isRight: Boolean,
        isAction: Boolean,
        stageSettings: DesktopStageSettings,
        midiPlayer: DesktopMidiPlayer,
        updateSettings: ((DesktopStageSettings) -> DesktopStageSettings) -> Unit,
        onStartSliderDrag: (sliderId: String, x: Int) -> Unit,
        onRenderNeeded: () -> Unit
    ): Boolean {
        // Card 4: VOCAL FX & MIC STUDIO
        // Row 0: Live Mic Monitor (Y ~ 870..908)
        if (cy in 870..908 && (isLeft || isRight || isAction)) {
            val wantMonitor = !midiPlayer.micFxEngine.isMonitorEnabled
            val active = midiPlayer.setMicMonitorEnabled(wantMonitor)
            updateSettings { it.copy(isMicMonitorEnabled = active) }
            return true
        }
        // Row 1: Mic Volume Slider (Y ~ 914..958)
        if (cy in 914..958 && x in 24..376) {
            onStartSliderDrag("MIC_VOL", x)
            return true
        }
        // Row 2: Vocal Echo Level Slider (Y ~ 964..1008)
        if (cy in 964..1008 && x in 24..376) {
            onStartSliderDrag("ECHO_LEVEL", x)
            return true
        }
        // Row 3: Vocal Preset Stepper (Y ~ 1014..1052)
        if (cy in 1014..1052 && (isLeft || isRight || isAction)) {
            val presets = DesktopVocalPreset.entries
            val curIdx = presets.indexOf(midiPlayer.micFxEngine.vocalPreset).coerceAtLeast(0)
            val newIdx = if (isLeft) (curIdx - 1 + presets.size) % presets.size else (curIdx + 1) % presets.size
            val nextPreset = presets[newIdx]
            midiPlayer.setVocalPreset(nextPreset, applyDefaultEcho = true)
            val syncedEcho = midiPlayer.micFxEngine.echoLevel
            updateSettings { it.copy(vocalPreset = nextPreset.name, echoLevel = syncedEcho) }
            return true
        }
        // Row 4: Mic Noise Gate (Y ~ 1058..1096)
        if (cy in 1058..1096 && (isLeft || isRight || isAction)) {
            val next = !midiPlayer.micFxEngine.isNoiseGateEnabled
            midiPlayer.setNoiseGateEnabled(next)
            updateSettings { it.copy(isNoiseGateEnabled = next) }
            midiPlayer.showHudMessage("MIC NOISE GATE: ${if (next) "ON" else "OFF"}")
            return true
        }
        // Row 5: Keypad Voice SFX (Y ~ 1102..1140)
        if (cy in 1102..1140 && (isLeft || isRight || isAction)) {
            val next = !midiPlayer.buttonVoiceManager.isEnabled
            midiPlayer.setKeypadVoiceEnabled(next)
            updateSettings { it.copy(isKeypadVoiceEnabled = next) }
            midiPlayer.showHudMessage("KEYPAD VOICE SFX: ${if (next) "ON" else "OFF"}")
            return true
        }

        // Card 4B: VOCAL EQUALIZER (3-BAND EQ)
        val card4bY = CARD4B_VOCAL_EQ_Y.toInt()
        // Header Reset Flat button (Y ~ 1160..1190, X ~ 286..382)
        if (cy in card4bY..(card4bY + 30) && x in 286..382) {
            midiPlayer.resetVocalEq()
            updateSettings {
                it.copy(
                    vocalEqPreset = DesktopVocalEqPreset.FLAT.name,
                    vocalEqLowDb = 0.0f,
                    vocalEqMidDb = 0.0f,
                    vocalEqHighDb = 0.0f
                )
            }
            return true
        }
        // Row: Vocal EQ Preset Stepper (Y ~ 1194..1232)
        val eqPresetRowY = card4bY + 34
        if (cy in eqPresetRowY..(eqPresetRowY + 38) && (isLeft || isRight || isAction)) {
            val presets = DesktopVocalEqPreset.selectablePresets
            val curIdx = presets.indexOf(midiPlayer.micFxEngine.vocalEqPreset).let { if (it >= 0) it else 0 }
            val newIdx = if (isLeft) (curIdx - 1 + presets.size) % presets.size else (curIdx + 1) % presets.size
            val nextEqPreset = midiPlayer.setVocalEqPreset(presets[newIdx])
            updateSettings {
                it.copy(
                    vocalEqPreset = nextEqPreset.name,
                    vocalEqLowDb = nextEqPreset.lowDb,
                    vocalEqMidDb = nextEqPreset.midDb,
                    vocalEqHighDb = nextEqPreset.highDb
                )
            }
            return true
        }
        // Row: Vocal Low EQ Slider (Y ~ 1238..1282)
        val eqLowRowY = card4bY + 78
        if (cy in eqLowRowY..(eqLowRowY + 44) && x in 24..376) {
            onStartSliderDrag("VOCAL_EQ_LOW", x)
            return true
        }
        // Row: Vocal Mid EQ Slider (Y ~ 1288..1332)
        val eqMidRowY = card4bY + 128
        if (cy in eqMidRowY..(eqMidRowY + 44) && x in 24..376) {
            onStartSliderDrag("VOCAL_EQ_MID", x)
            return true
        }
        // Row: Vocal High EQ Slider (Y ~ 1338..1382)
        val eqHighRowY = card4bY + 178
        if (cy in eqHighRowY..(eqHighRowY + 44) && x in 24..376) {
            onStartSliderDrag("VOCAL_EQ_HIGH", x)
            return true
        }

        // Card 5: PERFORMANCE RECORDER
        val card5Y = CARD5_RECORDER_Y.toInt()
        // Header Open Folder button (Y ~ 1404..1434, X ~ 286..382)
        if (cy in card5Y..(card5Y + 30) && x in 286..382) {
            val opened = midiPlayer.performanceRecorder.openRecordingsFolder()
            midiPlayer.showHudMessage(
                if (opened) "OPENED RECORDINGS FOLDER" else "RECORDINGS: ${midiPlayer.performanceRecorder.getRecordingsDir().absolutePath}"
            )
            onRenderNeeded()
            return true
        }
        // Row: Start / Stop Recording (Y ~ 1438..1476)
        val recActionY = card5Y + 34
        if (cy in recActionY..(recActionY + 38) && (isLeft || isRight || isAction)) {
            midiPlayer.toggleRecording()
            onRenderNeeded()
            return true
        }

        // Recording List rows (Y ~ 1482 onwards, stride 42)
        val recordings = midiPlayer.performanceRecorder.listRecordings().take(MAX_VISIBLE_RECORDINGS)
        val listStartY = card5Y + 78
        for (i in recordings.indices) {
            val ry = listStartY + (i * 42)
            if (cy in ry..(ry + 38)) {
                val entry = recordings[i]
                if (x in 306..340) {
                    val isThisPlaying = midiPlayer.performanceRecorder.isPlayingBack.get() &&
                        midiPlayer.performanceRecorder.playingFilePath == entry.file.absolutePath
                    if (isThisPlaying) {
                        midiPlayer.performanceRecorder.stopPlayback()
                    } else {
                        midiPlayer.performanceRecorder.playRecording(entry.file)
                    }
                    onRenderNeeded()
                    return true
                }
                if (x in 344..382) {
                    val deleted = midiPlayer.performanceRecorder.deleteRecording(entry.file)
                    if (deleted) {
                        midiPlayer.showHudMessage("DELETED: ${entry.name}")
                    }
                    onRenderNeeded()
                    return true
                }
            }
        }

        // Card 6: AUDIO OUTPUT DEVICE
        val card6Y = computeCard6OutputDeviceY(midiPlayer.performanceRecorder).toInt()
        val routeRowY = card6Y + 34
        val activeRowY = card6Y + 78
        if (cy in routeRowY..(routeRowY + 38) && (isLeft || isRight || isAction)) {
            val dir = if (isLeft) -1 else 1
            val nextDevice = midiPlayer.cycleAudioOutputDevice(dir)
            updateSettings { it.copy(audioOutputDeviceName = nextDevice) }
            onRenderNeeded()
            return true
        }
        if (cy in activeRowY..(activeRowY + 38) && isAction) {
            java.util.concurrent.CompletableFuture.runAsync {
                midiPlayer.restartAudioStream()
                javax.swing.SwingUtilities.invokeLater { onRenderNeeded() }
            }
            return true
        }
        return false
    }
}
