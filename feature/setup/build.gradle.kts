plugins {
    alias(libs.plugins.pulse.android.feature)
}

android {
    namespace = "app.pulse.feature.setup"
}

dependencies {
    implementation(libs.androidx.activity.compose)
}
