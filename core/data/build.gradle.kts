plugins {
    alias(libs.plugins.pulse.android.library)
    alias(libs.plugins.pulse.android.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.pulse.core.data"
}

dependencies {
    api(project(":core:model"))
    api(project(":core:garmin"))
    implementation(project(":core:common"))
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
}

android {
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}
