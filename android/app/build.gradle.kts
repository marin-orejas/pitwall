import java.util.Properties

plugins {
    id("pitwall.android.application")
    id("pitwall.android.compose")
    id("pitwall.hilt")
    alias(libs.plugins.google.services)
}

val signingFile = rootProject.file("keystore.properties")
val signing = Properties().apply {
    if (signingFile.isFile) signingFile.inputStream().use(::load)
}

tasks.matching { it.name == "validateSigningRelease" }.configureEach {
    val signingFileExists = signingFile.isFile
    doFirst {
        check(signingFileExists) {
            "The release build needs android/keystore.properties with storeFile, storePassword and keyAlias."
        }
    }
}

android {
    namespace = "hr.foi.pitwall"

    defaultConfig {
        applicationId = "hr.foi.pitwall"
        versionCode = 1
        versionName = "0.2.0"
    }

    signingConfigs {
        create("release") {
            storeFile = signing.getProperty("storeFile")?.let(::file)
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = storePassword
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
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
