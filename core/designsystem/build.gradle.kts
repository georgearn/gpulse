plugins {
    alias(libs.plugins.pulse.android.library)
    alias(libs.plugins.pulse.android.compose)
}

android {
    namespace = "app.pulse.core.designsystem"
}

dependencies {
    implementation(project(":core:model"))
    implementation(libs.androidx.activity.compose)
}
