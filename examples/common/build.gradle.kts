plugins {
    id("dev.architectury.loom-no-remap")
    id("architectury-plugin")
}
architectury {
    common(listOf("fabric", "neoforge"))
}
dependencies {
    minecraft("net.minecraft:minecraft:${rootProject.property("minecraft_version")}")
    implementation(project(":common"))
    implementation(project(":lanthanum-core"))
    implementation("dev.architectury:architectury:${rootProject.property("architectury_api_version")}")
}
java {
    toolchain { languageVersion.set(JavaLanguageVersion.of(25)) }
    withSourcesJar()
}
tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}
