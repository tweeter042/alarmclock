plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.tweeter042.alarmclock.feature.alarms"

    testOptions {
        unitTests.all {
            // Roborazzi without its Gradle plugin: always record, PNGs go to build/screenshots-out/.
            it.systemProperty("roborazzi.test.record", "true")
            // Hardware-accelerated pixel copy so elevation and blur render like on a device.
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            it.maxHeapSize = "3g"
        }
    }
}

dependencies {
    implementation(project(":core:ui"))
    // ToneUris: the bundled tones' URIs for the sound picker's previews.
    implementation(project(":core:alarm"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(project(":feature:missions"))
    implementation(project(":feature:connected"))
    implementation(project(":feature:integrations"))
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.turbine)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    debugImplementation(libs.compose.ui.test.manifest)
}
