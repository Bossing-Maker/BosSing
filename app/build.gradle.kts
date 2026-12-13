import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val localProps = Properties().apply {
    val propFile = rootProject.file("local.properties")
    if (propFile.exists()) {
        propFile.inputStream().use { load(it) }
    }
}

val gdriveSongPackId = (
    localProps.getProperty("GDRIVE_SONG_PACK_ID")
        ?: findProperty("GDRIVE_SONG_PACK_ID")?.toString()
        ?: System.getenv("GDRIVE_SONG_PACK_ID")
        ?: ""
).trim().replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "com.example.midikaraokeplayer"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.midikaraokeplayer"
        minSdk = 24
        targetSdk = 37
        versionCode = 3
        versionName = "1.0.3"
        buildConfigField("String", "GDRIVE_SONG_PACK_ID", "\"$gdriveSongPackId\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    signingConfigs {
        create("release") {
            val envPath = System.getenv("KEYSTORE_FILE")
            val ksPassword = System.getenv("KEYSTORE_PASSWORD")
            val ksAlias = System.getenv("KEY_ALIAS")
            val ksKeyPassword = System.getenv("KEY_PASSWORD")
            val ksFile = when {
                !envPath.isNullOrBlank() && File(envPath).isAbsolute -> File(envPath)
                !envPath.isNullOrBlank() && rootProject.file(envPath).exists() -> rootProject.file(envPath)
                !envPath.isNullOrBlank() && file(envPath).exists() -> file(envPath)
                else -> null
            }
            if (ksFile != null && ksFile.exists() &&
                !ksPassword.isNullOrBlank() && !ksAlias.isNullOrBlank() && !ksKeyPassword.isNullOrBlank()
            ) {
                storeFile = ksFile
                storePassword = ksPassword
                keyAlias = ksAlias
                keyPassword = ksKeyPassword
            }
        }
    }

    buildTypes {
        release {
            optimization {
                enable = true
            }
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile != null && releaseSigning.storeFile!!.exists()) {
                signingConfig = releaseSigning
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources {
        noCompress += listOf("mp4", "sf2")
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

val buildRust = (findProperty("buildRust") ?: findProperty("autoBuildRust"))?.toString()?.toBoolean() ?: true
val rustBuildModeOverride = findProperty("rustBuildMode")?.toString()?.trim()?.lowercase()
val isReleaseTaskRequested = gradle.startParameter.taskNames.any {
    it.contains("Release", ignoreCase = true) || it.contains("bundle", ignoreCase = true)
}
val effectiveRustBuildMode = when {
    rustBuildModeOverride == "release" || rustBuildModeOverride == "dev" -> rustBuildModeOverride
    isReleaseTaskRequested -> "release"
    else -> "dev"
}
val requiredRustAbis = if (effectiveRustBuildMode == "release") {
    listOf("arm64-v8a", "armeabi-v7a", "x86_64")
} else {
    listOf("arm64-v8a")
}

val buildRustCore = tasks.register<Exec>("buildRustCore") {
    group = "rust"
    description = "Incrementally compiles rust_core via rebuild_rust.ps1 into jniLibs when Rust inputs change"

    enabled = buildRust

    val root = rootProject.projectDir
    val rustCoreDir = File(root, "rust_core")
    val scriptFile = File(root, "rebuild_rust.ps1")
    val cargoToml = File(rustCoreDir, "Cargo.toml")
    val cargoLock = File(rustCoreDir, "Cargo.lock")

    inputs.dir(File(rustCoreDir, "src")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(cargoToml).withPathSensitivity(PathSensitivity.RELATIVE)
    if (cargoLock.exists()) {
        inputs.file(cargoLock).withPathSensitivity(PathSensitivity.RELATIVE)
    }
    inputs.file(scriptFile).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.property("buildMode", effectiveRustBuildMode)
    inputs.property("targetAbis", requiredRustAbis.joinToString(","))

    val outputLibs = requiredRustAbis.map { abi ->
        file("src/main/jniLibs/$abi/librust_core.so")
    }
    outputs.files(outputLibs)

    commandLine(
        "powershell",
        "-NoProfile",
        "-ExecutionPolicy",
        "Bypass",
        "-File",
        scriptFile.absolutePath,
        "-BuildMode",
        effectiveRustBuildMode
    )
}

val verifyRustLibraries = tasks.register("verifyRustLibraries") {
    group = "rust"
    description = "Verifies existence, non-empty size, and freshness of required native Rust libraries before APK packaging"

    dependsOn(buildRustCore)

    val rustCoreDir = File(rootProject.projectDir, "rust_core")
    val jniLibs = file("src/main/jniLibs")
    val isReleaseVerification = effectiveRustBuildMode == "release" || isReleaseTaskRequested
    val modeForError = effectiveRustBuildMode
    val abisToVerify = if (isReleaseVerification) {
        listOf("arm64-v8a", "armeabi-v7a", "x86_64")
    } else {
        requiredRustAbis
    }

    doLast {
        val rustSrcDir = File(rustCoreDir, "src")
        val cargoToml = File(rustCoreDir, "Cargo.toml")
        val cargoLock = File(rustCoreDir, "Cargo.lock")

        var latestRustSrcTime = cargoToml.lastModified()
        if (cargoLock.exists() && cargoLock.lastModified() > latestRustSrcTime) {
            latestRustSrcTime = cargoLock.lastModified()
        }
        if (rustSrcDir.exists()) {
            rustSrcDir.walkTopDown().filter { it.isFile }.forEach {
                if (it.lastModified() > latestRustSrcTime) {
                    latestRustSrcTime = it.lastModified()
                }
            }
        }

        abisToVerify.forEach { abi ->
            val abiLib = File(jniLibs, "$abi/librust_core.so")
            if (!abiLib.exists() || abiLib.length() < 1000) {
                throw GradleException(
                    "ERROR: Required Rust native library '$abi/librust_core.so' (${abiLib.absolutePath}) is missing or invalid (mode=$modeForError).\n" +
                    "To compile Rust native libraries, set 'buildRust=true' in gradle.properties or run './gradlew :app:buildRustCore -PrustBuildMode=$modeForError'."
                )
            }

            if (latestRustSrcTime > abiLib.lastModified()) {
                throw GradleException(
                    "ERROR: Rust native library '$abi/${abiLib.name}' in app/src/main/jniLibs/$abi/ is STALE.\n" +
                    "Rust source files in rust_core/ were modified after the native library was built.\n" +
                    "To re-compile fresh Rust native libraries, set 'buildRust=true' in gradle.properties or run './gradlew :app:buildRustCore -PrustBuildMode=$modeForError'."
                )
            }
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(buildRustCore)
    dependsOn(verifyRustLibraries)
}

val verifyHostRust = tasks.register<Exec>("verifyHostRust") {
    group = "rust"
    description = "Runs cargo check and cargo test for rust_core on host target"

    val scriptFile = File(rootProject.projectDir, "build_android_rust.ps1")
    commandLine(
        "powershell",
        "-NoProfile",
        "-ExecutionPolicy",
        "Bypass",
        "-File",
        scriptFile.absolutePath,
        "-CheckHost",
        "-TestHost",
        "-SkipAndroid"
    )
}

val buildAndroidRust = tasks.register<Exec>("buildAndroidRust") {
    group = "rust"
    description = "Builds librust_core.so for arm64-v8a and armeabi-v7a into app/src/main/jniLibs/"

    val scriptFile = File(rootProject.projectDir, "build_android_rust.ps1")
    commandLine(
        "powershell",
        "-NoProfile",
        "-ExecutionPolicy",
        "Bypass",
        "-File",
        scriptFile.absolutePath
    )
}

val launchDebug = tasks.register<Exec>("launchDebug") {
    group = "install"
    description = "Automatically launches MainActivity on connected Android devices after installDebug"
    isIgnoreExitValue = true

    val sdkRoot = localProps.getProperty("sdk.dir")
        ?: System.getenv("ANDROID_HOME")
        ?: System.getenv("ANDROID_SDK_ROOT")
        ?: System.getenv("LOCALAPPDATA")?.let { "$it/Android/Sdk" }
    val adbFile = sdkRoot?.let { File(it, "platform-tools/adb.exe") }
    val adbCmd = if (adbFile != null && adbFile.exists()) adbFile.absolutePath else "adb"

    commandLine(
        "powershell",
        "-NoProfile",
        "-ExecutionPolicy",
        "Bypass",
        "-Command",
        "& \"$adbCmd\" devices | Select-String '\\tdevice$' | ForEach-Object { \$s = (\$_ -split '\\t')[0].Trim(); if (\$s) { & \"$adbCmd\" -s \$s shell am start -n com.example.midikaraokeplayer/.MainActivity } }"
    )
}

tasks.matching { it.name == "installDebug" }.configureEach {
    finalizedBy(launchDebug)
}




dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation("com.google.zxing:core:3.5.3")
    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}