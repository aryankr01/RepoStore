import java.io.IOException
import java.net.URI
import java.util.Properties

plugins {
    alias(libs.plugins.ksp)
    alias(libs.plugins.android)
    alias(libs.plugins.compose)
    alias(libs.plugins.serialization)
}

val local = Properties()
rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { local.load(it) }
val clientId = local.getProperty("GITHUB_CLIENT_ID", "").trim()
require(clientId.matches(Regex("[A-Za-z0-9_.-]*"))) { "Invalid GITHUB_CLIENT_ID in local.properties" }

android {
    namespace = "com.repostore.app"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.repostore.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 8
        versionName = "1.0.0"
        buildConfigField("String", "GITHUB_CLIENT_ID", "\"${clientId}\"")
    }
    buildTypes {
        debug { applicationIdSuffix = ".m1" }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation(libs.room)
    ksp(libs.processor)
    implementation(libs.work)
    implementation(libs.datastore)
    implementation(platform(libs.bom))
    implementation(libs.material)
    implementation(libs.foundation)
    implementation("dev.chrisbanes.haze:haze:1.5.4")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation(libs.activity)
    implementation(libs.lifecycle)
    implementation(libs.viewmodel)
    implementation(libs.navigation)
    implementation(libs.coil)
    implementation(libs.okhttp)
    implementation(libs.coroutines)
    implementation(libs.json)
    testImplementation(libs.junit)
}

// Both variants package the same fonts. AGP connects the asset merge tasks
// to this output through the Variant API.
abstract class PrepareStoreFonts : DefaultTask() {
    @get:OutputDirectory abstract val outputDir: DirectoryProperty
    @get:Input abstract val revision: Property<String>
    @get:Input abstract val offline: Property<Boolean>

    @TaskAction
    fun prepare() {
        val root = outputDir.get().dir("fonts").asFile
        root.mkdirs()
        for (family in listOf("SpaceGrotesk", "Manrope")) {
            val base = "https://raw.githubusercontent.com/google/fonts/${revision.get()}/ofl/${family.lowercase()}"
            for ((remote, localName) in listOf("OFL.txt" to "$family-OFL.txt",
                "$family%5Bwght%5D.ttf" to "$family.ttf")) {
                val file = root.resolve(localName)
                if (file.isFile && file.length() > 0) continue
                if (offline.get()) {
                    logger.warn("Missing $localName in offline mode. Using the system font for $family.")
                    break
                }
                try {
                    val connection = URI("$base/$remote").toURL().openConnection().apply {
                        connectTimeout = 15000
                        readTimeout = 30000
                    }
                    val bytes = connection.getInputStream().use { it.readBytes() }
                    val valid = if (localName.endsWith(".ttf")) {
                        bytes.size > 10000 && bytes.take(4) == listOf<Byte>(0, 1, 0, 0)
                    } else {
                        bytes.decodeToString().contains("SIL OPEN FONT LICENSE", ignoreCase = true)
                    }
                    if (!valid) throw IOException("Invalid $localName")
                    file.writeBytes(bytes)
                } catch (error: IOException) {
                    file.delete()
                    logger.warn("Could not bundle $localName (${error.message}). Using the system font for $family.")
                    break
                }
            }
        }
    }
}

val offlineBuild = gradle.startParameter.isOffline
val fontRevision = "85f52fd19ff9649d8d173a9401c289e0f59befab"
val fontAssets = layout.buildDirectory.dir("generated/repostoreFonts/$fontRevision")
val prepareStoreFonts = tasks.register<PrepareStoreFonts>("prepareStoreFonts") {
    outputDir.set(fontAssets)
    revision.set(fontRevision)
    offline.set(offlineBuild)
    // Retry on the next build if a network failure left a font unavailable.
    outputs.upToDateWhen {
        val fonts = outputDir.get().dir("fonts").asFile
        listOf("SpaceGrotesk", "Manrope").all { family ->
            fonts.resolve("$family.ttf").isFile && fonts.resolve("$family-OFL.txt").isFile
        }
    }
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(prepareStoreFonts, PrepareStoreFonts::outputDir)
    }
}
