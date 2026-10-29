plugins {
    alias(libs.plugins.pulse.android.feature)
}

android {
    namespace = "app.pulse.feature.device"
}

dependencies {
    implementation(libs.androidx.activity.compose)
}
