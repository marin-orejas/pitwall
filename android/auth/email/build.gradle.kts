plugins {
    id("pitwall.android.library")
    id("pitwall.android.compose")
    id("pitwall.hilt")
}

dependencies {
    implementation(project(":core:auth"))
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.lifecycle.viewmodel)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
}
