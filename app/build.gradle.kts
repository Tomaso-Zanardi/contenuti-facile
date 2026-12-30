import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// La chiave di firma sta fuori dal progetto. Chi non ce l'ha costruisce con la chiave di prova.
val firma = Properties().apply {
    val f = file(System.getProperty("user.home") + "/.android-keys/contenuti-facile/keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "it.contenutifacile"
    compileSdk = 35

    defaultConfig {
        applicationId = "it.contenutifacile"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }
    signingConfigs {
        if (firma.isNotEmpty()) create("release") {
            storeFile = file(firma.getProperty("storeFile"))
            storePassword = firma.getProperty("storePassword")
            keyAlias = firma.getProperty("keyAlias")
            keyPassword = firma.getProperty("keyPassword")
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.getByName(if (firma.isNotEmpty()) "release" else "debug") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("robolectric.pixelCopyRenderMode", "hardware") // ScreenshotTest
                it.environment("LIVE", System.getenv("LIVE") ?: "") // LiveTest: solo su richiesta
                it.testLogging.showStandardStreams = true
            }
        }
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.core)
    implementation(libs.kotlinx.coroutines)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test)
}
