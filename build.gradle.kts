plugins {
    alias(libs.plugins.android.application) apply false
    // Pins the Kotlin version that AGP 9's built-in Kotlin support uses in :app.
    alias(libs.plugins.kotlin.jvm) apply false
}
