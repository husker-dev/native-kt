---
icon: lucide/cloud-upload
---

# Publishing

Publish your Kotlin Multiplatform library to Maven as usual. 

For the JVM target, publish the native libraries as an additional Maven artifact. The main library and the native JAR must both be available at runtime.

## Publish JVM natives

The plugin provides a `packNativesJvm` task for the current OS and architecture. Use it as the artifact of a separate Maven publication. The task is available after Gradle evaluates the project.

```kotlin title="build.gradle.kts"
plugins {
    // Apply this alongside the Kotlin and native-kt plugins.
    `maven-publish`
}

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("jvmNatives") {
                artifactId = "${project.name}-jvm-natives"
                artifact(checkNotNull(natives.jvmNativesJarTask))
            }
        }
    }
}
```

Use the same Maven repository as the Kotlin publication. Build the native JAR on each platform you intend to support and publish the JARs with their OS and architecture classifiers, such as `macos-arm64`, `linux-x64` or `windows-x64`. Cross-compilation is not yet supported.

## Use the published library

Add the Kotlin library as usual and put the native JAR for the deployment platform on the JVM runtime classpath. This example uses `macos-arm64`.

```kotlin title="build.gradle.kts"
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("com.example:my-library:1.0.0")
        }
        jvmMain.dependencies {
            runtimeOnly("com.example:my-library-jvm-natives:1.0.0:macos-arm64")
        }
    }
}
```
