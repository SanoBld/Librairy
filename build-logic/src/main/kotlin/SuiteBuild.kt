import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import java.util.Properties

private fun Project.props(path: String) = Properties().apply {
    // Read through Gradle, so a change of the file is noticed
    load(providers.fileContents(rootProject.layout.projectDirectory.file(path)).asText.get().reader())
}

/** One version for the whole suite (version.properties). CI can force it with -PversionName and -PversionCode. */
val Project.suiteVersionName: String
    get() = providers.gradleProperty("versionName").orNull ?: props("version.properties").getProperty("VERSION_NAME")

val Project.suiteVersionCode: Int
    get() = (providers.gradleProperty("versionCode").orNull ?: props("version.properties").getProperty("VERSION_CODE")).trim().toInt()

/** What apps/<id>/app.properties says about an app. */
class AppInfo(val id: String, p: Properties) {
    /** Name of the app and of its files, ASCII letters only ("Horloge"). */
    val name: String = p.getProperty("name")
    val description: String = p.getProperty("description")
    /** Id Windows uses to update the app in place. Never change it. */
    val windowsUuid: String = p.getProperty("windowsUuid")
    val macCategory: String = p.getProperty("macCategory", "public.app-category.utilities")
    val linuxCategory: String = p.getProperty("linuxCategory", "Utility")
    val packageName: String get() = "com.sanobld.suite.$id"
}

/** The app this module belongs to: apps/<id>, apps/<id>/android or apps/<id>/desktop. */
val Project.appInfo: AppInfo
    get() {
        val id = path.split(':')[2]
        return AppInfo(id, props("apps/$id/app.properties"))
    }

internal val Project.catalog: VersionCatalog get() = extensions.getByType(VersionCatalogsExtension::class.java).named("libs")

internal fun Project.lib(name: String) = catalog.findLibrary(name).get()
