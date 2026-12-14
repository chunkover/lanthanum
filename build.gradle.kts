plugins {
    id("base")
}

allprojects {
    group = "dev.chunkover.lanthanum"
    version = "0.1.0-SNAPSHOT"

    repositories {
        mavenCentral()
    }
}

tasks.register("checkAll") {
    group = "verification"
    description = "Runs verification tasks for every project."
    dependsOn(subprojects.map { it.tasks.named("check") })
}
