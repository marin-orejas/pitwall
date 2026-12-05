plugins {
    id("pitwall.android.application")
    id("pitwall.android.compose")
    id("pitwall.hilt")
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
}
