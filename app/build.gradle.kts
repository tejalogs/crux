import org.crux.buildlogic.crux
import java.util.Properties

plugins {
    id("org.crux.android-application")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.koin.compiler)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.aboutlibraries)
    id("kotlin-parcelize")
}

crux {
    namespace = "org.crux"
    applicationId = "org.crux.social"
}

kotlin {
    compilerOptions {
        optIn.add("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
        freeCompilerArgs.add("-Xconsistent-data-class-copy-visibility")
    }
}

android {
    val fdroid = rootProject.file("fdroid.properties")
    val fdroidProp = Properties()
    fdroidProp.load(fdroid.inputStream())

    defaultConfig {
        versionCode =
            System.getenv("BUILD_NUMBER")?.toIntOrNull() ?: fdroidProp.getProperty("versionCode")
                ?.toIntOrNull() ?: 1
        versionName =
            System.getenv("BUILD_VERSION") ?: fdroidProp.getProperty("versionName") ?: "0.0.0"
    }

    val file = rootProject.file("signing.properties")
    val hasSigningProps = file.exists()

    signingConfigs {
        if (hasSigningProps) {
            create("crux") {
                val signingProp = Properties()
                signingProp.load(file.inputStream())
                storeFile = rootProject.file(signingProp.getProperty("storeFile"))
                storePassword = signingProp.getProperty("storePassword")
                keyAlias = signingProp.getProperty("keyAlias")
                keyPassword = signingProp.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Installs next to the release app, so on-phone tests never touch the user's data.
            applicationIdSuffix = ".debug"
            if (hasSigningProps) {
                signingConfig = signingConfigs.getByName("crux")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Keep release APKs lean for real Android devices; debug builds keep x86_64 for emulators.
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            optimization {
                enable = true
            }
            // CI release builds stay unsigned so no build code ever sees the keystore; the
            // workflow signs the finished APK with apksigner in a separate step. Without the
            // keystore (F-Droid's build server, a contributor's machine) the APK stays unsigned too:
            // a debug-signed "release" could be mistaken for a real one.
            signingConfig =
                when {
                    providers.environmentVariable("CRUX_UNSIGNED_RELEASE").orNull == "true" -> null
                    hasSigningProps -> signingConfigs.getByName("crux")
                    else -> null
                }
        }
    }

    packaging {
        // Store native libraries compressed: LiteRT-LM's 22.7 MB library shrinks to about 10 MB, so
        // the APK people download drops from about 31 MB to about 19 MB. Android unpacks it once at
        // install (more storage, same speed at run time).
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "DebugProbesKt.bin",
                "org/fusesource/jansi/**",
                "META-INF/INDEX.LIST",
                "META-INF/io.netty.versions.properties",
            )
        }
    }

    testOptions {
        unitTests {
            // Screens are drawn on the JVM with the app's real strings and icons (see ui/picture).
            isIncludeAndroidResources = true
        }
    }

    // Reproducible, F-Droid friendly: no signing-block dependency metadata.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.bundles.compose)
    implementation(libs.bundles.kotlinx)
    implementation(platform(libs.koin.bom))
    implementation(libs.bundles.koin)
    implementation(libs.koin.annotations)
    implementation(libs.bundles.coil3)
    implementation(libs.bundles.coil3.extensions)
    implementation(libs.bundles.ktor)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.molecule.runtime)
    implementation(libs.ksoup)
    implementation(libs.readability)
    implementation(libs.compose.placeholder)
    implementation(libs.bundles.accompanist)
    lintChecks(libs.compose.lint.checks)
    implementation(libs.composeIcons.fontAwesome)
    implementation(libs.datastore)
    implementation(libs.datastore.core.okio)
    implementation(libs.okio)
    implementation(libs.kotlinx.serialization.protobuf)
    implementation(libs.reorderable)
    implementation(libs.androidx.window)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(libs.compose.webview)
    implementation(libs.androidx.splash)
    implementation(libs.materialKolor)
    implementation(libs.colorpicker.compose)
    implementation(libs.material.motion.compose)
    implementation(libs.precompose.molecule)
    implementation(libs.webkit)
    implementation(libs.swiperefreshlayout)
    implementation(libs.bundles.navigation3)
    implementation(libs.richtext.ui.material3)
    implementation(libs.richtext.commonmark)
    implementation(libs.litertlm.android)

    testImplementation(libs.junit)
    testImplementation(kotlin("test-junit"))
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.ui.test.junit4)
    debugImplementation(libs.ui.tooling)
    debugImplementation(libs.ui.test.manifest)
}

kotlin {
    sourceSets {
        all {
            languageSettings {
                optIn("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
            }
        }
    }
}

// Crux ships without Google Play code. A library can bring it in indirectly (LiteRT 2.4.0 pulled in
// Play AI delivery, Play Services and WorkManager, whose startup crashed the v2.0.8 release), so the
// release build fails if any such module reaches the release runtime classpath.
// Built from pieces so F-Droid's source scanner, which matches these names as plain text, does not
// mistake the guard for a use of them.
val googleAndroid = "com.google" + ".android"
val proprietaryGroups = listOf("$googleAndroid.gms", "$googleAndroid.play", "com.google" + ".firebase", "androidx" + ".work")
val verifyNoProprietaryDeps by tasks.registering {
    val classpath = configurations.named("releaseRuntimeClasspath")
    inputs.files(classpath)
    doLast {
        val offending =
            classpath.get().incoming.resolutionResult.allComponents
                .mapNotNull { it.moduleVersion }
                .filter { module -> proprietaryGroups.any { module.group == it || module.group.startsWith("$it.") } }
                .map { "${it.group}:${it.name}:${it.version}" }
                .sorted()
        check(offending.isEmpty()) {
            "Non-FOSS or Play modules in the release build (find the parent with ':app:dependencies'):\n" +
                offending.joinToString("\n")
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(verifyNoProprietaryDeps) }

// ------------------------------------------------------------------------------------------------
// Brave's ad-block engine, for Crux's own browser only (docs/ADBLOCK_ENGINE.md). It is a small Rust
// library built here from native/adblock and never fetched as a finished binary. Everything it needs
// from Gradle stands in this last part of the file.

/**
 * Runs cargo on native/adblock and puts the finished libraries into [outputDir]. Without Rust or the
 * Android NDK it either fails or, where [required] is off, warns and leaves the folder empty: the
 * app then blocks with its built-in host list.
 */
@UntrackedTask(because = "cargo itself knows what is out of date, and is quick to say so")
abstract class CargoBuild
    @Inject
    constructor(
        private val processes: ExecOperations,
    ) : DefaultTask() {
        @get:Internal
        abstract val crate: DirectoryProperty

        /** Android's name for each kind of processor and Rust's name for it. Empty: this computer. */
        @get:Input
        abstract val targets: MapProperty<String, String>

        @get:Input
        abstract val profile: Property<String>

        @get:Input
        abstract val minSdk: Property<Int>

        @get:Input
        abstract val required: Property<Boolean>

        @get:Internal
        abstract val androidSdk: DirectoryProperty

        @get:OutputDirectory
        abstract val outputDir: DirectoryProperty

        @TaskAction
        fun build() {
            val out = outputDir.get().asFile
            out.deleteRecursively()
            out.mkdirs()
            val cargo = findCargo() ?: return missing("Rust's cargo was not found (https://rustup.rs)")
            if (targets.get().isEmpty()) {
                val name = System.mapLibraryName("cruxadblock")
                run(cargo)
                built(name).copyTo(out.resolve(name))
                return
            }
            val absent = targets.get().values.filterNot { hasTarget(cargo, it) }
            if (absent.isNotEmpty()) return missing("Rust cannot build for Android yet: rustup target add ${absent.joinToString(" ")}")
            val ndk = findNdk() ?: return missing("no Android NDK was found in ANDROID_NDK_HOME or in the SDK's ndk folder")
            logger.lifecycle("Building the ad-block engine with the NDK in $ndk")
            targets.get().forEach { (abi, target) ->
                run(cargo, target, linker(ndk, target))
                built("libcruxadblock.so", target).copyTo(out.resolve("$abi/libcruxadblock.so"))
            }
        }

        private fun missing(what: String) {
            val message = "The ad-block engine of Crux's own browser was not built: $what."
            if (required.get()) {
                throw GradleException(
                    "$message\nA release needs it. -Pcrux.withoutAdblock=true builds one that has only the built-in host list.",
                )
            }
            logger.warn("w: $message Without it that browser uses the built-in host list.")
        }

        private fun findCargo(): File? {
            val folders =
                listOfNotNull(System.getenv("CARGO_HOME")?.let { "$it/bin" }) +
                    System.getenv("PATH").orEmpty().split(File.pathSeparator) +
                    "${System.getProperty("user.home")}/.cargo/bin"
            return folders.map { File(it, "cargo") }.firstOrNull { it.canExecute() }
        }

        private fun hasTarget(
            cargo: File,
            target: String,
        ): Boolean {
            val rustc = cargo.resolveSibling("rustc").path
            val asked =
                ProcessBuilder(rustc, "--print", "target-libdir", "--target", target)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
            val folder = asked.inputStream.bufferedReader().use { it.readLine().orEmpty() }
            return asked.waitFor() == 0 && File(folder).isDirectory
        }

        /** The one the environment names, or else the newest in the SDK; it must know our lowest Android version. */
        private fun findNdk(): File? {
            val named = listOf("ANDROID_NDK_HOME", "ANDROID_NDK_ROOT").mapNotNull { System.getenv(it) }.map(::File)
            val sdk = androidSdk.orNull?.asFile
            val inSdk = sdk?.resolve("ndk")?.listFiles().orEmpty()
            // 27.3.13750724 before 9.1.2: compared number by number, not letter by letter.
            val newestFirst = inSdk.sortedByDescending { ndk -> ndk.name.split('.').joinToString(".") { it.padStart(10, '0') } }
            return (named + newestFirst).firstOrNull { ndk -> targets.get().values.all { linker(ndk, it).isFile } }
        }

        private fun linker(
            ndk: File,
            target: String,
        ): File {
            val computers = ndk.resolve("toolchains/llvm/prebuilt").listFiles().orEmpty()
            val tools = computers.firstOrNull { it.isDirectory } ?: ndk
            // The NDK calls 32-bit ARM armv7a where Rust says armv7.
            return tools.resolve("bin/${target.replace("armv7-", "armv7a-")}${minSdk.get()}-clang")
        }

        private fun built(
            file: String,
            target: String? = null,
        ): File = crate.get().asFile.resolve(listOfNotNull("target", target, profile.get(), file).joinToString("/"))

        private fun run(
            cargo: File,
            target: String? = null,
            linker: File? = null,
        ) {
            val folder = crate.get().asFile
            val cargoHome = System.getenv("CARGO_HOME") ?: "${System.getProperty("user.home")}/.cargo"
            // File paths end up in the library. Under neutral names every machine builds the same bytes,
            // and nobody's home folder is shipped.
            val flags = listOf("--remap-path-prefix=$cargoHome=/cargo", "--remap-path-prefix=$folder=/crux-adblock")
            val arguments = mutableListOf(cargo.path, "build", "--locked", "--lib", "--profile", profile.get())
            if (target != null) arguments += listOf("--target", target)
            // On a developer's machine Gradle and Kotlin want memory at the same time.
            if (System.getenv("CI") != "true") arguments += "-j2"
            processes.exec {
                workingDir = folder
                commandLine(arguments)
                environment("CARGO_ENCODED_RUSTFLAGS", flags.joinToString("\u001f"))
                environment("CARGO_TARGET_DIR", folder.resolve("target").path)
                if (target != null && linker != null) {
                    environment("CARGO_TARGET_${target.uppercase().replace('-', '_')}_LINKER", linker.path)
                }
            }
        }
    }

/** The processors a release is built for (see `abiFilters`). Another one is one more line here. */
val adblockTargets = mapOf("arm64-v8a" to "aarch64-linux-android", "armeabi-v7a" to "armv7-linux-androideabi")
val withoutAdblock = providers.gradleProperty("crux.withoutAdblock").map { it.toBoolean() }.orElse(false)

tasks.withType<CargoBuild>().configureEach { crate.set(rootProject.layout.projectDirectory.dir("native/adblock")) }

androidComponents {
    onVariants { variant ->
        val build =
            tasks.register<CargoBuild>("build${variant.name.replaceFirstChar(Char::uppercase)}Adblock") {
                targets.set(adblockTargets)
                minSdk.set(variant.minSdk.apiLevel)
                androidSdk.set(sdkComponents.sdkDirectory)
                profile.set("release")
                required.set(withoutAdblock.map { !it && variant.buildType != "debug" })
            }
        variant.sources.jniLibs?.addGeneratedSourceDirectory(build, CargoBuild::outputDir)
    }
}

// The JVM tests in org.crux.data.adblock ask the real engine, built for this computer. Without Rust
// they are skipped, except on CI, where they fail (see RealEngine.kt).
val buildAdblockForTests by tasks.registering(CargoBuild::class) {
    targets.set(emptyMap())
    minSdk.set(0)
    profile.set("quick")
    required.set(false)
    outputDir.set(layout.buildDirectory.dir("adblock-for-tests"))
}
tasks.withType<Test>().configureEach {
    inputs.files(buildAdblockForTests).withPropertyName("adblockLibrary").withPathSensitivity(PathSensitivity.NAME_ONLY)
    val library = layout.buildDirectory.file("adblock-for-tests/${System.mapLibraryName("cruxadblock")}")
    systemProperty("crux.adblock.library", library.get().asFile.path)
}
