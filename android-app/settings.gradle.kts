pluginManagement {
    repositories {
        google { content { includeGroupByRegex("com[.]android.*|com[.]google[.]testing.*|androidx.*") } }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google { content { includeGroupByRegex("com[.]android.*|com[.]google[.]android.*|androidx.*") } }
        mavenCentral()
    }
}
rootProject.name = "G612"
include(":app")
