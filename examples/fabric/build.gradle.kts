plugins {
    id("dev.architectury.loom-no-remap")
    id("architectury-plugin")
}
architectury {
    platformSetupLoomIde()
    fabric()
}
repositories { maven("https://maven.fabricmc.net/") }
sourceSets.main { java.srcDir("../common/src/main/java") }
val lanthanumFabricJar = project(":fabric").tasks.named("shadowJar")
dependencies {
    minecraft("net.minecraft:minecraft:${rootProject.property("minecraft_version")}")
    implementation("net.fabricmc:fabric-loader:${rootProject.property("fabric_loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${rootProject.property("fabric_api_version")}")
    implementation("dev.architectury:architectury-fabric:${rootProject.property("architectury_api_version")}")
    implementation(files(lanthanumFabricJar))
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
        "fabric_loader_version" to rootProject.property("fabric_loader_version"),
        "fabric_api_version" to rootProject.property("fabric_api_version"),
        "minecraft_version" to rootProject.property("minecraft_version"),
        "architectury_api_version" to rootProject.property("architectury_api_version")
    )
    inputs.properties(properties)
    filesMatching("fabric.mod.json") { expand(properties) }
}
tasks.jar { archiveClassifier.set("") }

tasks.matching { it.name == "runClient" }.configureEach { dependsOn(":fabric:shadowJar") }
