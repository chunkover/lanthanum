pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        maven("https://maven.fabricmc.net/")
        maven("https://maven.architectury.dev/")
        maven("https://maven.neoforged.net/releases/")
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
rootProject.name = "lanthanum"
include(":lanthanum-core", ":common", ":fabric", ":neoforge")
include(":examples:common", ":examples:fabric", ":examples:neoforge")
project(":lanthanum-core").projectDir = file("modules/core")
