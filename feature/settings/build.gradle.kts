plugins {
    alias(libs.plugins.pulse.android.feature)
}

android {
    namespace = "app.pulse.feature.settings"
}

dependencies {
    implementation(libs.androidx.activity.compose)
}
