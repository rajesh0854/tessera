pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories { google(); mavenCentral() }
}
rootProject.name = "tessera"

// The rules and comparisons have no Android in them, so they build and test on any computer.
includeBuild("core")
include(":reader", ":ui", ":photos", ":app", ":guardian", ":probe", ":fixture", ":bait")
