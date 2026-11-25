package com.example.midikaraokeplayer.desktop

import com.example.midikaraokeplayer.desktop.library.DesktopBlobSongLibraryRepository
import com.example.midikaraokeplayer.desktop.player.DesktopMidiPlayer
import com.example.midikaraokeplayer.desktop.server.DesktopKaraokeHttpServer
import com.example.midikaraokeplayer.desktop.ui.DesktopKaraokeWindow
import java.io.File
import javax.swing.SwingUtilities

/**
 * Main application launcher for BosSingKaraokePC — Host Edition.
 */
fun main(args: Array<String>) {
    println("==================================================")
    println("🎤 Starting BosSingKaraokePC — Host Edition")
    println("==================================================")

    val defaultDir = if (File("E:/BosSingKaraokePC/Assets").exists()) File("E:/BosSingKaraokePC/Assets")
        else if (File("E:/BosSingKaraokePC").exists()) File("E:/BosSingKaraokePC")
        else File("E:/BosSing")
    val customDir = args.firstOrNull()?.let { File(it) } ?: if (defaultDir.exists()) defaultDir else null
    val repository = DesktopBlobSongLibraryRepository(customDir)
    val loaded = repository.initialize()
    if (loaded) {
        println("✅ Binary song repository loaded: ${repository.totalSongCount} songs indexed.")
    } else {
        println("ℹ️ No songs.idx / songs.blob found in default paths. Standby mode active.")
    }

    val midiPlayer = DesktopMidiPlayer()
    val sf = repository.findSoundFontFile()
    if (sf != null) {
        val ok = midiPlayer.loadSoundFont(sf)
        if (ok) println("🎹 SoundFont bank loaded: ${sf.name} (${sf.length() / 1024 / 1024} MB)")
    }

    val server = DesktopKaraokeHttpServer(port = 8080, repository = repository, midiPlayer = midiPlayer)
    server.start()
        .onSuccess { url ->
            println("🌐 Web Remote Server online: $url")
            println("📱 Scan QR code or open browser at: $url")
        }
        .onFailure { e ->
            println("⚠️ Could not start Web Remote Server: ${e.message}")
        }

    SwingUtilities.invokeLater {
        try {
            val stageWindow = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(
                repository = repository,
                midiPlayer = midiPlayer,
                server = server
            )
            stageWindow.isVisible = true
            println("🖥️ BosSingKaraokePC Master Videoke Console active.")
            writeStartupHandshakeSignal()
        } catch (e: Exception) {
            println("Headless or UI initialization warning: ${e.message}")
            writeStartupHandshakeSignal()
        }
    }

    Runtime.getRuntime().addShutdownHook(Thread {
        println("Stopping BosSing Desktop Server & Audio Player...")
        server.stop()
        midiPlayer.close()
    })
}

fun writeStartupHandshakeSignal() {
    try {
        val appDataDir = File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "BosSingKaraokePC")
        appDataDir.mkdirs()

        val launchGuid = System.getProperty("bossing.launch.guid")?.trim()

        if (!launchGuid.isNullOrBlank()) {
            val tmpFile = File(appDataDir, "startup_$launchGuid.tmp")
            val readyFile = File(appDataDir, "startup_$launchGuid.ready")

            tmpFile.writeText("READY $launchGuid ${System.currentTimeMillis()}")

            try {
                java.nio.file.Files.move(
                    tmpFile.toPath(),
                    readyFile.toPath(),
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: Exception) {
                java.nio.file.Files.move(
                    tmpFile.toPath(),
                    readyFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
                )
            }
        } else {
            val tmpFile = File(appDataDir, "startup.tmp")
            val readyFile = File(appDataDir, "startup.ready")
            tmpFile.writeText("READY ${System.currentTimeMillis()}")
            try {
                java.nio.file.Files.move(
                    tmpFile.toPath(),
                    readyFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: Exception) {}
        }
    } catch (_: Exception) {}
}
