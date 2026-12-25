import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

// Signing: ONEAPP_KEY is the path of a properties file outside the repository, with storeFile, storePassword, keyAlias and keyPassword.
// Unset, the release build is unsigned. No key is made or kept here; see docs/releasing.md.
val releaseKey: Properties? = System.getenv("ONEAPP_KEY")?.let { path ->
    Properties().apply { File(path).inputStream().use { load(it) } }
}
android {
    namespace = "dev.oneapp.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "dev.oneapp.phone"
        minSdk = 33
        targetSdk = 37
        val build = System.getenv("ONEAPP_BUILD")?.toInt()   // the number of the release on GitHub; each has to be higher than the one before
        versionCode = build ?: 1
        versionName = "0.1.${build ?: 0}"
    }
    signingConfigs {
        if (releaseKey != null) create("release") {
            storeFile = file(releaseKey.getProperty("storeFile"))
            storePassword = releaseKey.getProperty("storePassword")
            keyAlias = releaseKey.getProperty("keyAlias")
            keyPassword = releaseKey.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            if (releaseKey != null) signingConfig = signingConfigs.getByName("release")
            ndk { abiFilters += setOf("arm64-v8a", "armeabi-v7a") }   // what phones have; the libraries for emulators would only make the file bigger
        }
    }
    buildFeatures { compose = true }
    packaging { resources { excludes += setOf("META-INF/LICENSE.md", "META-INF/NOTICE.md", "META-INF/LICENSE-notice.md", "META-INF/DEPENDENCIES") } }   // both mail libraries carry them
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.maxHeapSize = "2g" } } }   // the screen tests outgrew the default 512 MB
}
dependencies {
    implementation(project(":core"))
    implementation(project(":data"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.work.runtime)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.service)
    implementation(libs.documentfile)
    implementation(libs.coil.compose)
    implementation(libs.mlkit.text)
    implementation(libs.mlkit.text.devanagari)
    testImplementation(libs.junit)
    testImplementation(libs.android.mail)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.work.testing)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
}

// The made-up data of the tests lies in :core, so every module can use it. It has no place in the app I use.
androidComponents { onVariants(selector().withBuildType("release")) { it.packaging.resources.excludes.add("made/**") } }
