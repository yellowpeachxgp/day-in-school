import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.testing.Test

plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

dependencies {
    api(project(":core:model"))
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
}

val contracts = rootProject.layout.projectDirectory.dir("contracts")

tasks.withType<Test>().configureEach {
    inputs.dir(contracts.dir("fixtures/plugins")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(contracts.file("compatibility/host-api-matrix.yaml")).withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("campus.repo.root", rootDir.absolutePath)
}
