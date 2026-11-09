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
        // CI numbers every build: the run number is the version code, so each APK installs over the last, and the name
        // is the tag's version for a release tag, else the base version with the run number.
        val baseVersion = "0.2.0"
        val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
        versionCode = run ?: 1
        versionName = System.getenv("APP_VERSION")?.takeIf { it.isNotBlank() } ?: if (run != null) "$baseVersion.$run" else baseVersion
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
