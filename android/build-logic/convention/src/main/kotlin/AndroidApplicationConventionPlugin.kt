import com.android.build.api.dsl.ApplicationExtension
import hr.foi.pitwall.configureAndroidDefaults
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.application")
            extensions.configure<ApplicationExtension> {
                configureAndroidDefaults(this)
                defaultConfig.targetSdk = 37
            }
        }
    }
}
