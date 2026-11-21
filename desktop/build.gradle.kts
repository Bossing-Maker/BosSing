import java.nio.file.Files
import java.nio.file.StandardCopyOption

plugins {
    kotlin("jvm")
    application
}

kotlin {
    jvmToolchain(17)
}

application {
    mainClass.set("com.example.midikaraokeplayer.desktop.MainKt")
    applicationDefaultJvmArgs = listOf("-Xms128m", "-Xmx1024m")
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.1")
    implementation("com.google.zxing:core:3.5.3")
    implementation("org.json:json:20240303")
    implementation("org.xerial:sqlite-jdbc:3.46.0.0")
    implementation("javazoom:jlayer:1.0.1")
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

tasks.register<Copy>("bundleRuntime") {
    dependsOn("installDist")
    from("E:/Android Studio/jbr")
    into("build/install/desktop/runtime")
}

tasks.register("packageExe") {
    dependsOn("installDist", "bundleRuntime", "compileWindowsLauncher", "compileWindowsInstaller")
}

