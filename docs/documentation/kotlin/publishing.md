---
icon: lucide/cloud-upload
---

# Publishing

Publishing a Kotlin Multiplatform library to Maven works as usual.

For the JVM target, publish the native libraries as additional Maven artifacts, one for each platform. Both the main library and the native artifacts are required at runtime.

## Publish JVM natives

The plugin creates the `nativeKtJvmNatives` configuration and makes it available as the `jvmNativesComponent` publication component. The component already includes the native JAR if you have any natives.

To publish the component as a separate Maven publication, apply `maven-publish` and add:

```kotlin title="build.gradle.kts"
import com.huskerdev.nativekt.gradle.*

plugins {
    // Apply this alongside the Kotlin and native-kt plugins.
    `maven-publish`
}

publishing {
    publications.register<MavenPublication>("jvmNatives") {
        artifactId = jvmNativesArtifactName
        from(jvmNativesComponent)
    }
}
```

`jvmNativesArtifactName` derives the artifact ID from the project name and the current platform, for example `my-library-jvm-macos-arm64`, `my-library-jvm-linux-x64`, or `my-library-jvm-windows-x64`. Each platform produces its own artifact, so classifiers are not used.

Build and publish the native artifact on every platform you support, using the same Maven repository as for the Kotlin publication. Cross-compilation is not supported yet.

### Custom artifact ID

The default artifact ID is made up of two plugin values:

- `jvmNativesTargetName` - the current platform and architecture, such as `macos-arm64`, `linux-x64`, or `windows-x64`.
- `jvmNativesArtifactName` - `${project.name}-jvm-${jvmNativesTargetName}`.

If you need a different artifact ID, compose it from `jvmNativesTargetName`. For example, if the Gradle module is called `core` but the library is published as `my-library`:

```kotlin title="build.gradle.kts"
publishing {
    publications.register<MavenPublication>("jvmNatives") {
        artifactId = "my-library-jvm-$jvmNativesTargetName"
        from(jvmNativesComponent)
    }
}
```

Keep the `-jvm-` segment in front of the platform name. This follows the Kotlin Multiplatform publishing convention, where the JVM target is published as `<library>-jvm`, and makes the artifact easy to distinguish from artifacts for other targets.

## Combine native dependencies

A library may depend on libraries that publish their own native artifacts. Instead of asking consumers to add every platform artifact manually, you can publish a single combined native artifact. This is what the `jvmNatives` helper is for: every dependency you add to `nativeKtJvmNatives` becomes a runtime dependency of the published component.

```kotlin title="build.gradle.kts"
import com.huskerdev.nativekt.gradle.*

plugins {
    id("com.huskerdev.native-kt") version "<version>"
    `maven-publish`
}

dependencies {
    jvmNatives("com.example:my-library-core-jvm-$jvmNativesTargetName:1.0.0")
    jvmNatives("com.example:my-library-codec-jvm-$jvmNativesTargetName:1.0.0")
}

publishing {
    publications.register<MavenPublication>("jvmNatives") {
        artifactId = "my-library-jvm-$jvmNativesTargetName"
        from(jvmNativesComponent)
    }
}
```

The aggregating module does not need any native code of its own. You can also apply the plugin to a parent project that has no `natives { }` block and no Kotlin targets, purely to combine child platform artifacts with `jvmNatives` and publish them as a single artifact.

Consumers then add only the combined artifact, as described in [Use the published library](#use-the-published-library).

## Use the published library

Add the Kotlin library as usual, then put the native artifact for the deployment platform on the runtime classpath. This example targets `macos-arm64`:

```kotlin title="build.gradle.kts"
import com.huskerdev.nativekt.gradle.*

plugins {
    kotlin("multiplatform")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("com.example:my-library:1.0.0")
        }
        jvmMain.dependencies {
            runtimeOnly("com.example:my-library-jvm-macos-arm64:1.0.0")
        }
    }
}
```