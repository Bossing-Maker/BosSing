import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipInputStream
import javax.inject.Inject
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

plugins {
    kotlin("jvm")
    application
}

kotlin {
    jvmToolchain(17)
}

application {
    mainClass.set("com.example.midikaraokeplayer.desktop.MainKt")
    applicationDefaultJvmArgs = listOf("-Xms128m", "-Xmx1024m", "-Dsun.java2d.d3d=false", "-Dsun.java2d.noddraw=true")
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.1")
    implementation("com.google.zxing:core:3.5.3")
    implementation("org.json:json:20240303")
    implementation("org.xerial:sqlite-jdbc:3.46.0.0")
    implementation("javazoom:jlayer:1.0.1")
    implementation("net.java.dev.jna:jna:5.19.1")
    implementation("org.openjfx:javafx-base:17.0.10:win")
    implementation("org.openjfx:javafx-graphics:17.0.10:win")
    implementation("org.openjfx:javafx-controls:17.0.10:win")
    implementation("org.openjfx:javafx-media:17.0.10:win")
    implementation("org.openjfx:javafx-swing:17.0.10:win")
    testImplementation("junit:junit:4.13.2")
}

tasks.register<Exec>("compileWindowsLauncher") {
    dependsOn("installDist")
    val csc = File("C:/Windows/Microsoft.NET/Framework64/v4.0.30319/csc.exe")
    val src = file("src/main/csharp/Launcher.cs")
    val dest = file("build/install/desktop/BosSingKaraokePC.exe")
    val icon = file("kara.ico")

    if (icon.exists()) {
        commandLine(csc.absolutePath, "/target:winexe", "/out:${dest.absolutePath}", "/win32icon:${icon.absolutePath}", src.absolutePath)
    } else {
        commandLine(csc.absolutePath, "/target:winexe", "/out:${dest.absolutePath}", src.absolutePath)
    }

    doLast {
        val legacyDest = File(dest.parentFile, "BosSingKaraoke.exe")
        if (dest.exists()) {
            Files.copy(dest.toPath(), legacyDest.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

tasks.register<Exec>("compileWindowsInstaller") {
    dependsOn("compileWindowsLauncher")
    val csc = File("C:/Windows/Microsoft.NET/Framework64/v4.0.30319/csc.exe")
    val src = file("src/main/csharp/Installer.cs")
    val dest = file("build/install/desktop/BosSingKaraokePC_Setup.exe")
    val icon = file("kara.ico")

    if (icon.exists()) {
        commandLine(csc.absolutePath, "/target:winexe", "/out:${dest.absolutePath}", "/win32icon:${icon.absolutePath}", src.absolutePath)
    } else {
        commandLine(csc.absolutePath, "/target:winexe", "/out:${dest.absolutePath}", src.absolutePath)
    }

    doLast {
        val legacyDest = File(dest.parentFile, "BosSingKaraoke_Setup.exe")
        if (dest.exists()) {
            Files.copy(dest.toPath(), legacyDest.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

object DesktopRuntimeResolver {
    data class DesktopJavaRuntimeInfo(
        val dir: File,
        val majorVersion: Int?,
        val osName: String?,
        val osArch: String?,
        val javaExeArch: String?,
        val javawExeArch: String?,
        val hasWindowsExe: Boolean
    )

    private fun inspectPeExecutableArchitecture(exeFile: File): String? {
        if (!exeFile.exists() || !exeFile.isFile || exeFile.length() < 512) return null
        return try {
            RandomAccessFile(exeFile, "r").use { raf ->
                val magic0 = raf.readByte().toInt() and 0xFF
                val magic1 = raf.readByte().toInt() and 0xFF
                if (magic0 != 0x4D || magic1 != 0x5A) return null // Must start with 'MZ'

                raf.seek(0x3C)
                val peOffset = Integer.reverseBytes(raf.readInt()) // PE header pointer
                if (peOffset <= 0 || peOffset + 24 > raf.length()) return null

                raf.seek(peOffset.toLong())
                val peSig = Integer.reverseBytes(raf.readInt())
                if (peSig != 0x4550) return null // Must be 'PE\0\0' (0x4550)

                val rawShort = raf.readShort().toInt() and 0xFFFF
                val machine = ((rawShort and 0xFF) shl 8) or ((rawShort ushr 8) and 0xFF)
                when (machine) {
                    0x8664 -> "x86_64" // AMD64 / Intel 64-bit
                    0x014C -> "x86"    // 32-bit x86
                    0xAA64 -> "aarch64"// ARM 64-bit
                    else -> "unknown_0x" + Integer.toHexString(machine)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun inspectDesktopJavaRuntime(dir: File): DesktopJavaRuntimeInfo {
        var majorVer: Int? = null
        var osName: String? = null
        var osArch: String? = null

        val releaseFile = File(dir, "release")
        if (releaseFile.exists()) {
            try {
                val lines = releaseFile.readLines()
                for (line in lines) {
                    val trimmed = line.trim()
                    if (trimmed.startsWith("JAVA_VERSION=")) {
                        val verStr = trimmed.substringAfter("=").trim('"')
                        val parts = verStr.split(".")
                        val first = parts.firstOrNull()?.toIntOrNull()
                        majorVer = if (first == 1 && parts.size > 1) {
                            parts[1].toIntOrNull()
                        } else {
                            first
                        }
                    } else if (trimmed.startsWith("OS_NAME=")) {
                        osName = trimmed.substringAfter("=").trim('"')
                    } else if (trimmed.startsWith("OS_ARCH=")) {
                        osArch = trimmed.substringAfter("=").trim('"')
                    }
                }
            } catch (_: Exception) {}
        }

        val javaWinExe = File(dir, "bin/java.exe")
        val javawWinExe = File(dir, "bin/javaw.exe")
        val hasWinExe = javaWinExe.exists() || javawWinExe.exists()

        val javaExeArch = if (javaWinExe.exists()) inspectPeExecutableArchitecture(javaWinExe) else null
        val javawExeArch = if (javawWinExe.exists()) inspectPeExecutableArchitecture(javawWinExe) else null

        val resolvedOsName = osName ?: if (hasWinExe) "Windows" else null
        val peArch = javaExeArch ?: javawExeArch
        val resolvedOsArch = osArch ?: peArch

        return DesktopJavaRuntimeInfo(
            dir = dir,
            majorVersion = majorVer,
            osName = resolvedOsName,
            osArch = resolvedOsArch,
            javaExeArch = javaExeArch,
            javawExeArch = javawExeArch,
            hasWindowsExe = hasWinExe
        )
    }

    fun validateDesktopJavaRuntime(dir: File, label: String = "Candidate"): DesktopJavaRuntimeInfo {
        if (!dir.exists() || !dir.isDirectory) {
            throw GradleException("ERROR [$label]: Runtime path does not exist or is not a directory: ${dir.absolutePath}")
        }
        val info = inspectDesktopJavaRuntime(dir)

        if (!info.hasWindowsExe) {
            throw GradleException("ERROR [$label]: Runtime path '${dir.absolutePath}' missing bin/java.exe or bin/javaw.exe for Windows.")
        }
        if (info.majorVersion != 17) {
            val foundVer = info.majorVersion?.toString() ?: "unknown"
            throw GradleException("ERROR [$label]: Runtime path '${dir.absolutePath}' is Java $foundVer. Strict Java 17 is required.")
        }
        val osName = info.osName
        if (osName == null || !osName.contains("Windows", ignoreCase = true)) {
            throw GradleException("ERROR [$label]: Runtime path '${dir.absolutePath}' OS metadata '${osName ?: "unknown"}' is invalid. Windows OS required.")
        }

        // Validate PE executable binary machine types explicitly
        val javaExe = File(dir, "bin/java.exe")
        val javawExe = File(dir, "bin/javaw.exe")

        if (javaExe.exists() && info.javaExeArch != "x86_64") {
            throw GradleException("ERROR [$label]: Executable '${javaExe.absolutePath}' PE machine type is '${info.javaExeArch ?: "invalid/unreadable"}'. Strict x64 (0x8664) required.")
        }
        if (javawExe.exists() && info.javawExeArch != "x86_64") {
            throw GradleException("ERROR [$label]: Executable '${javawExe.absolutePath}' PE machine type is '${info.javawExeArch ?: "invalid/unreadable"}'. Strict x64 (0x8664) required.")
        }
        if (info.javaExeArch != null && info.javawExeArch != null && info.javaExeArch != info.javawExeArch) {
            throw GradleException("ERROR [$label]: Architecture mismatch between java.exe (${info.javaExeArch}) and javaw.exe (${info.javawExeArch}) in '${dir.absolutePath}'.")
        }

        val osArch = info.osArch
        if (osArch == null || !setOf("x86_64", "amd64", "x64").any { osArch.contains(it, ignoreCase = true) }) {
            throw GradleException("ERROR [$label]: Runtime path '${dir.absolutePath}' architecture metadata '${osArch ?: "unknown"}' is invalid. x64 architecture required.")
        }

        return info
    }

    fun resolveDesktopJavaRuntime(explicitPath: String? = null, userHome: String = ""): Pair<File, String> {
        val explicitProp = if (!explicitPath.isNullOrBlank()) explicitPath else System.getenv("DESKTOP_RUNTIME_PATH")
        if (!explicitProp.isNullOrBlank()) {
            val expFile = File(explicitProp)
            val info = validateDesktopJavaRuntime(expFile, "Explicit Property/ENV (DESKTOP_RUNTIME_PATH)")
            println("✅ Selected Explicit Java 17 Windows x64 Runtime for BosSingKaraokePC: ${expFile.absolutePath}")
            return Pair(expFile, "Explicit Property/ENV (DESKTOP_RUNTIME_PATH)")
        }

        val candidateSources = mutableListOf<Pair<String, File>>()

        val javaHome = System.getenv("JAVA_HOME")
        if (!javaHome.isNullOrBlank()) {
            candidateSources.add(Pair("JAVA_HOME environment variable", File(javaHome)))
        }

        val currentJvm = System.getProperty("java.home")
        if (!currentJvm.isNullOrBlank()) {
            candidateSources.add(Pair("Current Gradle JVM (java.home)", File(currentJvm)))
        }

        val effectiveUserHome = if (userHome.isNotBlank()) userHome else (System.getProperty("user.home") ?: "")
        val gradleJdksDir = File(effectiveUserHome, ".gradle/jdks")
        if (gradleJdksDir.exists() && gradleJdksDir.isDirectory) {
            gradleJdksDir.listFiles { f -> f.isDirectory && f.name.contains("17") }?.forEach { jdkDir ->
                candidateSources.add(Pair("Gradle Auto-Provisioned Toolchain (${jdkDir.name})", jdkDir))
            }
        }

        candidateSources.add(Pair("System JDK 17 (C:/Program Files/Java/jdk-17)", File("C:/Program Files/Java/jdk-17")))
        candidateSources.add(Pair("Android Studio Default JBR (C:/Program Files/Android/Android Studio/jbr)", File("C:/Program Files/Android/Android Studio/jbr")))
        System.getenv("ANDROID_STUDIO_JBR")?.takeIf { it.isNotBlank() }?.let { jbrPath ->
            candidateSources.add(Pair("ANDROID_STUDIO_JBR environment variable", File(jbrPath)))
        }

        val diagnostics = mutableListOf<String>()

        for (candidate in candidateSources) {
            val label = candidate.first
            val dir = candidate.second
            if (!dir.exists() || !dir.isDirectory) {
                diagnostics.add(" • [$label] Path does not exist: ${dir.absolutePath}")
                continue
            }
            try {
                val info = validateDesktopJavaRuntime(dir, label)
                println("✅ Selected Java 17 Windows x64 Runtime for BosSingKaraokePC [$label]: ${dir.absolutePath}")
                return Pair(dir, label)
            } catch (e: Exception) {
                diagnostics.add(" • [$label] ${dir.absolutePath} -> ${e.message}")
            }
        }

        val summary = diagnostics.joinToString("\n")
        throw GradleException(
            "ERROR: No compatible Java 17 Windows x64 runtime found for bundling BosSingKaraokePC.\n" +
            "Strict Requirements: Java 17, Windows OS, x64 architecture, with bin/java.exe present.\n" +
            "Checked Candidates Summary:\n$summary\n\n" +
            "Please specify a valid Java 17 installation using -PdesktopRuntimePath=\"/path/to/jdk-17\" or set JAVA_HOME environment variable."
        )
    }
}

abstract class BundleDesktopRuntimeTask : DefaultTask() {
    @get:Inject
    abstract val fs: FileSystemOperations

    @get:Input
    @get:Optional
    abstract val runtimePropPath: Property<String>

    @get:Input
    abstract val userHome: Property<String>

    @get:OutputDirectory
    abstract val runtimeDestDir: DirectoryProperty

    @TaskAction
    fun bundle() {
        val destDir = runtimeDestDir.get().asFile
        val propPath = runtimePropPath.orNull
        val uHome = userHome.get()

        val (srcDir, label) = DesktopRuntimeResolver.resolveDesktopJavaRuntime(propPath, uHome)
        println("📦 Bundling Desktop Runtime from [$label]: ${srcDir.absolutePath}")

        fs.sync {
            from(srcDir)
            into(destDir)
        }

        println("🔍 Validating copied desktop runtime destination: ${destDir.absolutePath}")
        val destInfo = DesktopRuntimeResolver.validateDesktopJavaRuntime(destDir, "Copied Destination Runtime")
        println("✅ Bundled Desktop Runtime Destination Verified: ${destDir.absolutePath} (Java ${destInfo.majorVersion}, ${destInfo.osName} ${destInfo.osArch})")
    }
}

tasks.named<CreateStartScripts>("startScripts") {
    doLast {
        val batFile = windowsScript
        if (batFile.exists()) {
            var content = batFile.readText(Charsets.UTF_8)
            content = content.replace(
                "for %%i in (\"%APP_HOME%\") do set APP_HOME=%%~fi",
                "for %%i in (\"%APP_HOME%\") do set APP_HOME=%%~fi\r\ncd /d \"%APP_HOME%\""
            )
            content = content.replace(
                "set DEFAULT_JVM_OPTS=\"-Xms128m\" \"-Xmx1024m\" \"-Dsun.java2d.d3d=false\" \"-Dsun.java2d.noddraw=true\"",
                "set DEFAULT_JVM_OPTS=\"-Xms128m\" \"-Xmx1024m\" \"-Dsun.java2d.d3d=false\" \"-Dsun.java2d.noddraw=true\" \"-Dbossing.app.dir=%APP_HOME%\""
            )
            content = content.replace(
                "@rem Find java.exe\r\nif defined JAVA_HOME goto findJavaFromJavaHome",
                "@rem Find java.exe (prefer portable bundled runtime first)\r\n" +
                    "if exist \"%APP_HOME%\\runtime\\bin\\java.exe\" (\r\n" +
                    "    set \"JAVA_EXE=%APP_HOME%\\runtime\\bin\\java.exe\"\r\n" +
                    "    goto execute\r\n" +
                    ")\r\n" +
                    "if defined JAVA_HOME goto findJavaFromJavaHome"
            )
            content = content.replace(
                "@rem Find java.exe\nif defined JAVA_HOME goto findJavaFromJavaHome",
                "@rem Find java.exe (prefer portable bundled runtime first)\r\n" +
                    "if exist \"%APP_HOME%\\runtime\\bin\\java.exe\" (\r\n" +
                    "    set \"JAVA_EXE=%APP_HOME%\\runtime\\bin\\java.exe\"\r\n" +
                    "    goto execute\r\n" +
                    ")\r\n" +
                    "if defined JAVA_HOME goto findJavaFromJavaHome"
            )
            content = content.replace(
                "echo ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH. 1>&2",
                "echo ERROR: Bundled runtime (%APP_HOME%\\runtime\\bin\\java.exe) not found, JAVA_HOME is not set, and no 'java' command could be found in your PATH. 1>&2"
            )
            batFile.writeText(content, Charsets.UTF_8)
        }
    }
}

val rustReleaseDir = layout.projectDirectory.dir("../rust_core/target/release")
val bassLibsDir = layout.projectDirectory.dir("libs/x64")
val bassRootDir = layout.projectDirectory

distributions {
    main {
        contents {
            from(rustReleaseDir) {
                include("rust_core.dll", "librust_core.so", "librust_core.dylib")
            }
            from(rustReleaseDir) {
                include("rust_core.dll", "librust_core.so", "librust_core.dylib")
                into("bin")
            }
            from(bassLibsDir) {
                include("bass.dll", "bassmidi.dll", "libbass.so", "libbassmidi.so", "libbass.dylib", "libbassmidi.dylib")
            }
            from(bassLibsDir) {
                include("bass.dll", "bassmidi.dll", "libbass.so", "libbassmidi.so", "libbass.dylib", "libbassmidi.dylib")
                into("bin")
            }
            from(bassRootDir) {
                include("bass.dll", "bassmidi.dll")
            }
            from(bassRootDir) {
                include("bass.dll", "bassmidi.dll")
                into("bin")
            }
        }
    }
}

val buildRustDesktop = tasks.register<Exec>("buildRustDesktop") {
    group = "rust"
    description = "Compiles rust_core for Windows host in release mode when Rust sources change"

    val rustDir = rustReleaseDir.asFile.parentFile.parentFile
    workingDir = rustDir

    inputs.dir(File(rustDir, "src"))
    inputs.file(File(rustDir, "Cargo.toml"))
    val cargoLock = File(rustDir, "Cargo.lock")
    if (cargoLock.exists()) {
        inputs.file(cargoLock)
    }

    val outputDll = File(rustDir, "target/release/rust_core.dll")
    outputs.file(outputDll)

    val cargoBin = File(System.getProperty("user.home"), ".cargo/bin/cargo.exe")
    val cargoCmd = if (cargoBin.exists()) cargoBin.absolutePath else "cargo"

    commandLine(cargoCmd, "build", "--release")
}

val copyRustDll = tasks.register<Copy>("copyRustDll") {
    dependsOn(buildRustDesktop)
    from(rustReleaseDir)
    include("rust_core.dll", "librust_core.so", "librust_core.dylib")
    into(layout.buildDirectory.dir("install/desktop"))
    into(layout.buildDirectory.dir("install/desktop/bin"))
}

val copyBassDlls = tasks.register<Copy>("copyBassDlls") {
    into(layout.buildDirectory.dir("install/desktop"))
    from(bassLibsDir) {
        include("bass.dll", "bassmidi.dll", "libbass.so", "libbassmidi.so", "libbass.dylib", "libbassmidi.dylib")
    }
    from(bassRootDir) {
        include("bass.dll", "bassmidi.dll")
    }
    into("bin") {
        from(bassLibsDir) {
            include("bass.dll", "bassmidi.dll", "libbass.so", "libbassmidi.so", "libbass.dylib", "libbassmidi.dylib")
        }
        from(bassRootDir) {
            include("bass.dll", "bassmidi.dll")
        }
    }
}

tasks.register("fetchBassDlls") {
    group = "audio"
    description = "Downloads official Un4seen Win64 bass.dll and bassmidi.dll into desktop/libs/x64/"
    val targetLibsDir = bassLibsDir.asFile

    doLast {
        val outDir = targetLibsDir
        outDir.mkdirs()

        fun isWin64Pe(bytes: ByteArray): Boolean {
            if (bytes.size < 512) return false
            if ((bytes[0].toInt() and 0xFF) != 0x4D || (bytes[1].toInt() and 0xFF) != 0x5A) return false
            val peOff = (bytes[0x3C].toInt() and 0xFF) or
                ((bytes[0x3D].toInt() and 0xFF) shl 8) or
                ((bytes[0x3E].toInt() and 0xFF) shl 16) or
                ((bytes[0x3F].toInt() and 0xFF) shl 24)
            if (peOff <= 0 || peOff + 6 >= bytes.size) return false
            if (bytes[peOff] != 'P'.code.toByte() || bytes[peOff + 1] != 'E'.code.toByte() || bytes[peOff + 2] != 0.toByte() || bytes[peOff + 3] != 0.toByte()) return false
            val machine = (bytes[peOff + 4].toInt() and 0xFF) or ((bytes[peOff + 5].toInt() and 0xFF) shl 8)
            return machine == 0x8664
        }

        fun fetchDllFromZip(zipUrl: String, dllName: String) {
            val destFile = File(outDir, dllName)
            println("Downloading $dllName from $zipUrl ...")
            val conn = (URI(zipUrl).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("User-Agent", "BosSingKaraokePC-Gradle/1.0")
            }
            conn.inputStream.use { rawIn ->
                ZipInputStream(rawIn).use { zis ->
                    var entry = zis.nextEntry
                    var found = false
                    while (entry != null) {
                        val norm = entry.name.replace('\\', '/').trimStart('/')
                        if (!entry.isDirectory && norm.equals("x64/$dllName", ignoreCase = true)) {
                            val bytes = zis.readBytes()
                            if (!isWin64Pe(bytes)) {
                                throw GradleException("Extracted $norm is not a valid Windows x64 (0x8664) PE DLL!")
                            }
                            destFile.writeBytes(bytes)
                            println("✅ Installed Win64 $dllName (${bytes.size / 1024} KB) -> ${destFile.absolutePath}")
                            found = true
                            break
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                    if (!found) {
                        throw GradleException("Could not find x64/$dllName inside $zipUrl")
                    }
                }
            }
        }

        fetchDllFromZip("https://www.un4seen.com/files/bass24.zip", "bass.dll")
        fetchDllFromZip("https://www.un4seen.com/files/bassmidi24.zip", "bassmidi.dll")
    }
}

tasks.named<Test>("test") {
    dependsOn(copyRustDll, copyBassDlls)
}

tasks.named<Sync>("installDist") {
    dependsOn(buildRustDesktop)
    finalizedBy(copyRustDll, copyBassDlls)
    val checkDll = rustReleaseDir.file("rust_core.dll").asFile
    doFirst {
        if (!checkDll.exists()) {
            logger.warn("⚠️ WARNING [installDist]: rust_core.dll not found at ${checkDll.absolutePath}. Portable distribution may lack native Rust audio engine!")
        }
    }
    preserve {
        include("Assets/**")
        include("runtime/**")
        include("*.dll")
        include("*.exe")
    }
    exclude("**/preview_unpacked/**")
}

val desktopRuntimePropPath = (findProperty("desktopRuntimePath") ?: findProperty("desktop.runtime.path"))?.toString()
val desktopUserHome = System.getProperty("user.home") ?: ""

tasks.register<BundleDesktopRuntimeTask>("bundleRuntime") {
    group = "distribution"
    description = "Bundles Java 17 Windows x64 Runtime for BosSingKaraokePC"
    dependsOn("installDist")
    runtimePropPath.set(desktopRuntimePropPath)
    userHome.set(desktopUserHome)
    runtimeDestDir.set(layout.buildDirectory.dir("install/desktop/runtime"))
}

tasks.register("packageExe") {
    dependsOn("installDist", "bundleRuntime", "copyRustDll", "copyBassDlls", "compileWindowsLauncher", "compileWindowsInstaller")
}






