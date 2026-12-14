plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        maven("https://maven.fabricmc.net/")
        maven("https://maven.architectury.dev/")
        maven("https://maven.neoforged.net/releases/")
    }
}

rootProject.name = "lanthanum"

include(":lanthanum-core")
include(":common")
include(":fabric")
include(":neoforge")

project(":lanthanum-core").projectDir = file("modules/core")
