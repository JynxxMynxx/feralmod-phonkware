pluginManagement {
    repositories {
        maven { url = uri("https://maven.fabricmc.net/") }
        mavenCentral()
        gradlePluginPortal()
    }
    plugins {
        id("fabric-loom") version "1.14.10"
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_PROJECT)
    repositories {
        maven { url = uri("https://maven.meteordev.org/releases") }
        maven { url = uri("https://maven.meteordev.org/snapshots") }
        mavenCentral()
    }
}

rootProject.name = "feralmod-phonkware"
