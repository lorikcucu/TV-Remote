import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// The release key and its passwords stay out of the repository; see CONTRIBUTING.md.
val signingFile = rootProject.file("keystore.properties")

android {
    namespace = "win.lorin.tvremote"
    compileSdk = 37

    defaultConfig {
        applicationId = "win.lorin.tvremote"
        minSdk = 33 // typing and the arrow keys need the Android 13 accessibility APIs
        targetSdk = 36
        versionCode = 4
        versionName = "0.3.1"
    }

    if (signingFile.exists()) {
        val signing = Properties().apply { signingFile.inputStream().use(::load) }
        signingConfigs.create("release") {
            storeFile = rootProject.file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.zxing.core) // draws the QR code
    testImplementation(libs.junit4)
}
