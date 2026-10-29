plugins {
    alias(libs.plugins.pulse.android.library)
    alias(libs.plugins.pulse.android.hilt)
}

android {
    namespace = "app.pulse.core.watch"
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
    implementation(libs.kotlinx.coroutines.android)
}
