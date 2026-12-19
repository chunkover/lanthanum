plugins {
    id("dev.architectury.loom-no-remap")
    id("architectury-plugin")
    id("com.gradleup.shadow")
}
architectury {
    platformSetupLoomIde()
    neoForge()
}
val commonBundle = configurations.maybeCreate("commonBundle")
val shadowCommon = configurations.maybeCreate("shadowCommon")
val lanthanumNeoForgeJar = project(":neoforge").tasks.named("shadowJar")
val neoForgeDependencyConfiguration = configurations.maybeCreate("neoForge")
configurations {
    compileClasspath.get().extendsFrom(commonBundle, neoForgeDependencyConfiguration)
    runtimeClasspath.get().extendsFrom(commonBundle, neoForgeDependencyConfiguration)
    named("developmentNeoForge").get().extendsFrom(commonBundle, neoForgeDependencyConfiguration)
}
repositories { maven("https://maven.neoforged.net/releases/") }
dependencies {
    minecraft("net.minecraft:minecraft:${rootProject.property("minecraft_version")}")
    add(neoForgeDependencyConfiguration.name, "net.neoforged:neoforge:${rootProject.property("neoforge_version")}")
    implementation("dev.architectury:architectury-neoforge:${rootProject.property("architectury_api_version")}")
    implementation(files(lanthanumNeoForgeJar))
    add("commonBundle", project(":examples:common")) { isTransitive = false }
    add("shadowCommon", project(path = ":examples:common", configuration = "transformProductionNeoForge")) { isTransitive = false }
}
java {
    toolchain { languageVersion.set(JavaLanguageVersion.of(25)) }
    withSourcesJar()
}
tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}
tasks.processResources {
    val properties = mapOf(
        "version" to project.version,
        "neoforge_version" to rootProject.property("neoforge_version"),
        "minecraft_version" to rootProject.property("minecraft_version")
    )
    inputs.properties(properties)
    filesMatching("META-INF/neoforge.mods.toml") { expand(properties) }
}
tasks.shadowJar {
    configurations = listOf(shadowCommon)
    archiveClassifier.set("")
    exclude("fabric.mod.json", "architectury.common.json")
}
tasks.jar { archiveClassifier.set("dev") }
tasks.build { dependsOn(tasks.shadowJar) }
tasks.matching { it.name == "runClient" }.configureEach { dependsOn(":neoforge:shadowJar") }
