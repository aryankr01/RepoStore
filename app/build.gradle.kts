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
