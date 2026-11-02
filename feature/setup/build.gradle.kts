plugins {
    alias(libs.plugins.pulse.android.feature)
}

android {
    namespace = "app.pulse.feature.setup"
}

dependencies {
    implementation(libs.androidx.activity.compose)
}

android {
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(platform(libs.androidx.compose.bom))
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
