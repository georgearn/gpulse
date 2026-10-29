plugins {
    alias(libs.plugins.pulse.android.library)
    alias(libs.plugins.pulse.android.hilt)
}

android {
    namespace = "app.pulse.core.common"
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
}
