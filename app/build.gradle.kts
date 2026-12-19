import groovy.json.JsonSlurper
import java.net.URI
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.mutqan.hadith"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.mutqan.hadith"
        minSdk = 30
        targetSdk = 37
        versionCode = 20102
        versionName = "2.1.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Release signing: the key is used only when KEYSTORE_PASSWORD, KEY_ALIAS and KEY_PASSWORD
    // are set in the environment and a keystore is found, first of: $KEYSTORE_FILE,
    // app/keystore/release.keystore, ~/.android/mutqan-hadith-release.keystore. Nothing secret
    // lives in the repository. Otherwise the release build is signed with the debug key, so
    // `assembleRelease` still yields an installable APK locally.
    fun env(name: String) = System.getenv(name)?.takeIf { it.isNotBlank() }
    val releaseKeystore = listOfNotNull(
        env("KEYSTORE_FILE")?.let { file(it) },
        file("keystore/release.keystore"),
        file(System.getProperty("user.home") + "/.android/mutqan-hadith-release.keystore"),
    ).firstOrNull { it.exists() }.takeIf {
        env("KEYSTORE_PASSWORD") != null && env("KEY_ALIAS") != null && env("KEY_PASSWORD") != null
    }

    if (releaseKeystore != null) {
        signingConfigs {
            create("release") {
                storeFile = releaseKeystore
                storePassword = env("KEYSTORE_PASSWORD")
                keyAlias = env("KEY_ALIAS")
                keyPassword = env("KEY_PASSWORD")
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
            signingConfig = if (releaseKeystore != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    buildFeatures {
        compose = true
    }
    androidResources {
        // The bundled library is gzipped already (see prepareLibrary below).
        noCompress += "gzip"
    }
}

// ------------------------------------------------------------------------------------------ the bundled library
// The library (sunnah.com's hadith table, packed by tools/import_sunnah.py) is ~93 MB, so it is not in git:
// library.json pins the packed file, gzipped, as published on a GitHub release of this repository (url + sha256). The
// build downloads it once into Gradle's cache, checks it and puts it in the APK still gzipped (24 MB, against 31 MB
// for the APK's own compression) as assets/library/library.db.gzip, which LibraryDatabase unzips into place. To build with a file packed on this machine instead, set the Gradle property
// mutqan.libraryFile (-Pmutqan.libraryFile=build/sunnah/library.db) or the environment variable MUTQAN_LIBRARY_FILE.
// Either way the file's SQLite user_version must equal LibraryDatabase.VERSION.

abstract class PrepareLibrary : DefaultTask() {
    @get:Input abstract val url: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:Input abstract val version: Property<Int>
    @get:Optional @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val localFile: RegularFileProperty
    @get:Internal abstract val cacheDir: DirectoryProperty
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** SQLite keeps user_version big-endian at offset 60 of the header. */
    private fun userVersion(gzipped: File): Int {
        val header = ByteArray(64)
        GZIPInputStream(gzipped.inputStream()).use { input ->
            var read = 0
            while (read < 64) {
                val n = input.read(header, read, 64 - read)
                if (n < 0) throw GradleException("$gzipped does not hold a SQLite database")
                read += n
            }
        }
        if (String(header, 0, 15, Charsets.US_ASCII) != "SQLite format 3") throw GradleException("$gzipped does not hold a SQLite database")
        return ((header[60].toInt() and 0xff) shl 24) or ((header[61].toInt() and 0xff) shl 16) or
            ((header[62].toInt() and 0xff) shl 8) or (header[63].toInt() and 0xff)
    }

    @TaskAction
    fun prepare() {
        // `.gzip`, not `.gz`: the asset merger treats `x.gz` as `x`.
        outputDir.get().asFile.deleteRecursively()
        val target = outputDir.get().file("library/library.db.gzip").asFile
        target.parentFile.mkdirs()
        val local = localFile.orNull?.asFile
        if (local != null) {
            logger.warn("Bundling the library from $local, not the file library.json pins.")
            val gzip = object : GZIPOutputStream(target.outputStream(), 1 shl 16) {
                init { def.setLevel(Deflater.BEST_COMPRESSION) }
            }
            local.inputStream().use { input -> gzip.use { input.copyTo(it) } }
        } else {
            val expected = sha256.get().lowercase()
            if (!url.get().startsWith("https://") || expected.length != 64) {
                throw GradleException("library.json pins no published library yet: set mutqan.libraryFile to a file packed by tools/import_sunnah.py")
            }
            val cached = cacheDir.get().file("$expected.db.gz").asFile
            if (!cached.exists() || sha256Of(cached) != expected) {
                cached.parentFile.mkdirs()
                val partial = File(cached.path + ".part")
                logger.lifecycle("Downloading the library from ${url.get()}")
                URI(url.get()).toURL().openStream().use { input -> partial.outputStream().use { input.copyTo(it) } }
                val actual = sha256Of(partial)
                if (actual != expected) {
                    partial.delete()
                    throw GradleException("The downloaded library's sha256 is $actual, library.json pins $expected")
                }
                partial.renameTo(cached)
            }
            cached.copyTo(target, overwrite = true)
        }
        val fileVersion = userVersion(target)
        if (fileVersion != version.get()) {
            throw GradleException("The library file is version $fileVersion, LibraryDatabase.VERSION is ${version.get()}")
        }
    }
}

@Suppress("UNCHECKED_CAST")
val libraryPin = JsonSlurper().parse(rootProject.file("library.json")) as Map<String, Any>
val libraryVersion = Regex("""const val VERSION = (\d+)""")
    .find(file("src/main/java/com/mutqan/hadith/data/library/LibraryDatabase.kt").readText())!!
    .groupValues[1].toInt()
val localLibrary = (findProperty("mutqan.libraryFile") as String?) ?: System.getenv("MUTQAN_LIBRARY_FILE")

val prepareLibrary = tasks.register<PrepareLibrary>("prepareLibrary") {
    url.set(libraryPin["url"] as String)
    sha256.set(libraryPin["sha256"] as String)
    version.set(libraryVersion)
    if (!localLibrary.isNullOrBlank()) localFile.set(rootProject.file(localLibrary))
    cacheDir.set(File(gradle.gradleUserHomeDir, "caches/mutqan-library"))
    outputDir.set(layout.buildDirectory.dir("generated/library"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(prepareLibrary, PrepareLibrary::outputDir)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.google.id)
    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.coroutines.play.services)
    testImplementation(libs.junit)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}