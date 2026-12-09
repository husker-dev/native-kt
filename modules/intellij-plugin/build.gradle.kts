import org.jetbrains.intellij.platform.gradle.tasks.PrepareSandboxTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("java")
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.intellij.platform)
}

group = "com.huskerdev"
version = projectDir.parentFile.parentFile.resolve("VERSION").readText().trim()

repositories {
    mavenCentral()
    gradlePluginPortal()

    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        intellijIdea("2026.2.3")

        bundledPlugin("org.jetbrains.kotlin")
        bundledPlugin("org.toml.lang")
        bundledPlugin("com.intellij.modules.json")
        bundledPlugin("com.intellij.gradle")
        plugin("com.jetbrains.rust:262.10968.75")
        plugin("com.intellij.cmake:262.10968.63")
        plugin("com.intellij.clion:262.10968.63")
    }

    val libraryVersion = projectDir.parentFile.parentFile.resolve("VERSION").readText().trim()
    implementation("$group:native-kt-core-compiler:$libraryVersion")
}

kotlin {
    compilerOptions {
        val version = org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_4
        languageVersion = version
        apiVersion = version
    }
}

tasks {
    // Set the JVM compatibility versions
    withType<JavaCompile> {
        sourceCompatibility = "21"
        targetCompatibility = "21"
    }
    withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_21)
    }

    patchPluginXml {
        sinceBuild.set("253")
        untilBuild = provider { null }
    }

    named<PrepareSandboxTask>("prepareSandbox_runIde") {
        disabledPlugins.add("com.intellij.kubernetes") // Throws an exception every run
    }

    signPlugin {
        certificateChain.set(System.getenv("CERTIFICATE_CHAIN"))
        privateKey.set(System.getenv("PRIVATE_KEY"))
        password.set(System.getenv("PRIVATE_KEY_PASSWORD"))
    }

    publishPlugin {
        token.set(System.getenv("PUBLISH_TOKEN"))
    }
}
