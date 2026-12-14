plugins {
    id("dev.architectury.loom-no-remap")
    id("architectury-plugin")
    id("com.gradleup.shadow")
}

architectury {
    platformSetupLoomIde()
    fabric()
}

repositories {
    maven("https://maven.fabricmc.net/")
}

val commonBundle = configurations.maybeCreate("commonBundle")
val shadowCommon = configurations.maybeCreate("shadowCommon")

configurations {
    compileClasspath.get().extendsFrom(commonBundle)
    runtimeClasspath.get().extendsFrom(commonBundle)
    named("developmentFabric").get().extendsFrom(commonBundle)
}

dependencies {
    minecraft("net.minecraft:minecraft:${rootProject.property("minecraft_version")}")
    implementation("net.fabricmc:fabric-loader:${rootProject.property("fabric_loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${rootProject.property("fabric_api_version")}")
    implementation("dev.architectury:architectury-fabric:${rootProject.property("architectury_api_version")}")

    add("commonBundle", project(":common")) {
        isTransitive = false
    }
    add("commonBundle", project(":lanthanum-core")) {
        isTransitive = false
    }
    add("shadowCommon", project(path = ":common", configuration = "transformProductionFabric")) {
        isTransitive = false
    }
    add("shadowCommon", project(":lanthanum-core")) {
        isTransitive = false
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}

tasks.processResources {
    val properties = mapOf(
        "version" to project.version,
        "mod_id" to rootProject.property("mod_id"),
        "mod_name" to rootProject.property("mod_name"),
        "mod_description" to rootProject.property("mod_description"),
        "mod_license" to rootProject.property("mod_license"),
        "minecraft_version" to rootProject.property("minecraft_version"),
        "fabric_loader_version" to rootProject.property("fabric_loader_version"),
        "fabric_api_version" to rootProject.property("fabric_api_version"),
        "fabric_api_version" to rootProject.property("fabric_api_version"),
        "architectury_api_version" to rootProject.property("architectury_api_version")
    )
    inputs.properties(properties)
    filesMatching("fabric.mod.json") {
        expand(properties)
    }
}

tasks.shadowJar {
    configurations = listOf(shadowCommon)
    archiveClassifier.set("")
    exclude("architectury.common.json")
}

tasks.jar {
    archiveClassifier.set("dev")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}
