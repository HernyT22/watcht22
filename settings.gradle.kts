pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); mavenCentral() }
}
rootProject.name = "watch-t22"
include(":protocol")
// El modulo Android solo se incluye si hay un SDK configurado.
if (System.getenv("ANDROID_HOME") != null || file("local.properties").exists()) include(":app")
