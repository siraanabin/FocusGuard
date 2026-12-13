pluginManagement {
    repositories {
        // Plugin markers live on the portal; AGP/Kotlin transitive
        // dependencies (groovy, kotlin-stdlib, httpclient) come from
        // google()/mavenCentral(). Keep all three.
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "FocusGuard"
include(":app")
