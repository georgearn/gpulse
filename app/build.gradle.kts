plugins {
    alias(libs.plugins.pulse.android.application)
    alias(libs.plugins.pulse.android.compose)
    alias(libs.plugins.pulse.android.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.pulse"

    defaultConfig {
        applicationId = "app.pulse.companion"
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:data"))
    implementation(project(":feature:home"))
    implementation(project(":feature:training"))
    implementation(project(":feature:calendar"))
    implementation(project(":feature:metrics"))
    implementation(project(":feature:setup"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
}
