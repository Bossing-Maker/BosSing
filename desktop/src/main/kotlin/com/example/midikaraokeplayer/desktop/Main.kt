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
        } catch (e: Exception) {
            println("Headless or UI initialization warning: ${e.message}")
        }
    }

    Runtime.getRuntime().addShutdownHook(Thread {
        println("Stopping BosSing Desktop Server & Audio Player...")
        server.stop()
        midiPlayer.close()
    })
}
