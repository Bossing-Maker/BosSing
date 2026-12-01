package com.example.midikaraokeplayer.desktop

import com.example.midikaraokeplayer.desktop.library.DesktopBlobSongLibraryRepository
import com.example.midikaraokeplayer.desktop.player.DesktopMidiPlayer
import com.example.midikaraokeplayer.desktop.server.DesktopKaraokeHttpServer
import java.io.File
import javax.swing.SwingUtilities

/**
 * Resolves the portable application root directory reliably across EXE, BAT, shortcut, and IDE launches.
 * Priority Order:
 * 1. Explicit launcher system property (-Dbossing.app.dir=...)
 * 2. Application JAR / classes code-source location (parent of lib/ when packaged, or directory containingAssets)
 * 3. Current working directory (user.dir / File(".").absoluteFile) fallback
 */
object DesktopAppDirectoryResolver {
    fun resolveAppRootDir(
        explicitPropOverride: String? = null,
        codeSourceFileOverride: File? = null,
        workingDirOverride: File? = null
    ): File {
        // 1. Explicit launcher property (-Dbossing.app.dir=...)
        val prop = (explicitPropOverride ?: System.getProperty("bossing.app.dir"))?.trim()?.trim('"')
        if (!prop.isNullOrBlank()) {
            val dir = File(prop).canonicalOrAbsoluteFile()
            if (dir.exists() && dir.isDirectory) {
                return dir
            }
        }

        // 2. Application JAR / class code-source location
        val codeSourceFile = codeSourceFileOverride ?: runCatching {
            val uri = DesktopAppDirectoryResolver::class.java.protectionDomain?.codeSource?.location?.toURI()
            if (uri != null) File(uri) else null
        }.getOrNull()

        if (codeSourceFile != null && codeSourceFile.exists()) {
            val resolvedFromCodeSource = resolveRootFromCodeSource(codeSourceFile.canonicalOrAbsoluteFile())
            if (resolvedFromCodeSource != null) {
                return resolvedFromCodeSource
            }
        }

        // 3. Working-directory fallback
        val workDir = (workingDirOverride ?: File(System.getProperty("user.dir") ?: ".")).canonicalOrAbsoluteFile()
        if (workDir.name.equals("bin", ignoreCase = true)) {
            val parent = workDir.parentFile
            if (parent != null && isLikelyPortableRoot(parent)) {
                return parent
            }
        }
        return workDir
    }

    internal fun resolveRootFromCodeSource(source: File): File? {
        if (source.isFile && source.name.endsWith(".jar", ignoreCase = true)) {
            val jarDir = source.parentFile ?: return null
            // Packaged distribution layout: <appRoot>/lib/desktop.jar
            if (jarDir.name.equals("lib", ignoreCase = true)) {
                val appRoot = jarDir.parentFile
                if (appRoot != null && appRoot.exists()) {
                    return appRoot
                }
            }
            if (isLikelyPortableRoot(jarDir)) {
                return jarDir
            }
        } else if (source.isDirectory) {
            // Gradle compiled classes layout: desktop/build/classes/kotlin/main -> walk up to check for build/install/desktop
            var cur: File? = source
            repeat(6) {
                val d = cur ?: return@repeat
                if (isLikelyPortableRoot(d)) return d
                val installDist = File(d, "build/install/desktop")
                if (isLikelyPortableRoot(installDist)) return installDist
                cur = d.parentFile
            }
        }
        return null
    }

    private fun isLikelyPortableRoot(dir: File): Boolean {
        if (!dir.exists() || !dir.isDirectory) return false
        return File(dir, "Assets").isDirectory ||
            File(dir, "Data").isDirectory ||
            File(dir, "BosSingKaraokePC.exe").isFile ||
            (File(dir, "lib").isDirectory && File(dir, "bin").isDirectory)
    }

    private fun File.canonicalOrAbsoluteFile(): File =
        runCatching { this.canonicalFile }.getOrElse { this.absoluteFile }
}

/**
 * Main application launcher for BosSingKaraokePC — Host Edition.
 */
fun main(args: Array<String>) {
    // Prevent Java2D Direct3D9/DirectDraw from contending with JavaFX Prism hardware pipeline on Windows
    if (System.getProperty("sun.java2d.d3d") == null) {
        System.setProperty("sun.java2d.d3d", "false")
    }
    if (System.getProperty("sun.java2d.noddraw") == null) {
        System.setProperty("sun.java2d.noddraw", "true")
    }

    println("==================================================")
    println("🎤 Starting BosSingKaraokePC — Host Edition")
    println("==================================================")

    val appDir = DesktopAppDirectoryResolver.resolveAppRootDir()
    val candidateDirs = listOf(
        File(appDir, "Assets"),
        File(appDir, "Data"),
        File(System.getenv("LOCALAPPDATA") ?: "", "BosSingKaraokePC/Assets"),
        File(System.getProperty("user.home") ?: "", "Documents/BosSing/Assets"),
        File("E:/BosSingKaraokePC/Assets")
    )
    val defaultDir = candidateDirs.firstOrNull { it.exists() } ?: File(appDir, "Assets")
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
        midiPlayer.loadSoundFontAsync(sf) { ok ->
            if (ok) println("🎹 SoundFont bank loaded: ${sf.name} (${sf.length() / 1024 / 1024} MB)")
        }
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
