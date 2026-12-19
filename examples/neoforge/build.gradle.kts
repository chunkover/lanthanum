plugins {
    id("dev.architectury.loom-no-remap")
    id("architectury-plugin")
}
architectury {
    platformSetupLoomIde()
    neoForge()
}
val lanthanumNeoForgeProject = project(":neoforge")
val lanthanumNeoForgeJar = lanthanumNeoForgeProject.tasks.named("shadowJar")
val lanthanumNeoForgeCompileClasspath = lanthanumNeoForgeProject.configurations.getByName("compileClasspath")
val neoForgeDependencyConfiguration = configurations.maybeCreate("neoForge")
configurations {
    compileClasspath.get().extendsFrom(neoForgeDependencyConfiguration)
    runtimeClasspath.get().extendsFrom(neoForgeDependencyConfiguration)
    named("developmentNeoForge").get().extendsFrom(neoForgeDependencyConfiguration)
}
repositories { maven("https://maven.neoforged.net/releases/") }
sourceSets.main { java.srcDir("../common/src/main/java") }
dependencies {
    minecraft("net.minecraft:minecraft:${rootProject.property("minecraft_version")}")
    add(neoForgeDependencyConfiguration.name, "net.neoforged:neoforge:${rootProject.property("neoforge_version")}")
    compileOnly(files(lanthanumNeoForgeCompileClasspath))
    implementation("dev.architectury:architectury-neoforge:${rootProject.property("architectury_api_version")}")
    implementation(files(lanthanumNeoForgeJar))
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
tasks.jar { archiveClassifier.set("") }

tasks.matching { it.name == "runClient" }.configureEach { dependsOn(":neoforge:shadowJar") }
