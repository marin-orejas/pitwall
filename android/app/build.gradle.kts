plugins {
    id("pitwall.android.application")
    id("pitwall.android.compose")
    id("pitwall.hilt")
    alias(libs.plugins.google.services)
}

android {
    namespace = "hr.foi.pitwall"

    defaultConfig {
        applicationId = "hr.foi.pitwall"
        versionCode = 1
        versionName = "0.2.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:ui"))
    implementation(project(":core:auth"))
    implementation(project(":feature:races"))
    implementation(project(":feature:leagues"))
    implementation(project(":feature:settings"))
    rootDir.resolve("auth").listFiles().orEmpty()
        .filter { it.resolve("build.gradle.kts").isFile }
        .forEach { implementation(project(":auth:${it.name}")) }
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.work.runtime)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testDebugImplementation(libs.robolectric)
    testDebugImplementation(platform(libs.androidx.compose.bom))
    testDebugImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
