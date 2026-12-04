---
icon: simple/kotlin
---

# Kotlin configuration

## Add the Gradle plugin

Apply the plugin in the Gradle module where you use Kotlin.

```kotlin title="build.gradle.kts"
plugins {
    kotlin("multiplatform")
    id("com.huskerdev.native-kt") version "<version>"
}
```

The Gradle plugin is available from the [Gradle Plugin Portal](https://plugins.gradle.org/plugin/com.huskerdev.native-kt).

## Add a native project

Declare at least one Kotlin target in `kotlin { }`. Then add the native project in the `natives` block.

=== "Under `natives/`"

    ```kotlin title="build.gradle.kts"
    natives {
        add("mylib")
    }
    ```

    This looks for `natives/mylib/nativekt.toml` in the Gradle module.

=== "Another directory"

    ```kotlin title="build.gradle.kts"
    natives {
        addDir(file("../mylib"))
    }
    ```

    This reads `nativekt.toml` from the directory you specify.

=== "A specific file"

    ```kotlin title="build.gradle.kts"
    natives {
        addFile(file("../mylib/nativekt.toml"))
    }
    ```

Repeat the call for each native project you want to add. Sync Gradle after changing the setup. The plugin generates the bindings and builds the library as required by the selected targets.

!!! note "Notes"
    The plugin adds the following runtime dependencies by default. You can disable each one individually.
    
    - `Native-kt runtime` - A set of general utility functions for loading and working with libraries. <br>Can be disabled via `applyRuntime = false`
    - `Android critical stub` - A library that adds `@CriticalNative` and `@FastNative` annotations to some Android versions that don't have them (Android 8-14, API 26-34). <br>Can be disabled via `applyAndroidCriticalStub = false`
    
## Load the library

Before using the library, you must call the initialization function. Failure to do so will result in a UB error.

For a module named `mylib`, the generated loaders are:

 - `loadLibMylibSync()` - synchronous.
 - `loadLibMylib { … }` - asynchronous with callback.

With `use_coroutines` enabled, you can also call suspend `loadLibMylib()` from a coroutine.

!!! warning "JS and Wasm do not support synchronous loading."
    

## Closing objects

Objects declared with `interface` in NDL have a `close()` method in Kotlin. Call it when you know you are done, or use `use { … }` to close the object at the end of a block. This lets you release the Kotlin reference promptly.

Calling `close()` is optional. On every supported Kotlin platform, automatic cleanup releases the reference after the wrapper is collected. The timing depends on the garbage collector. Once you close a wrapper, stop using it. Other owners may still hold references to the same native object. <br>See [Memory model](../memory_model.md).
    
## `nativekt.toml` settings

### `[kotlin]`

| Key | Description | Default |
| --- | --- | --- |
| `package` | Package for the generated Kotlin API. | Required |
| `use_coroutines` | Also generate a suspend library loader. Add `kotlinx-coroutines-core` to the Kotlin project when using this option. | `false` |
| `internal_loader` | Mark the library loaders and loaded flag as internal. | `false` |

### `[compilation]`

| Key | Description | Default |
| --- | --- | --- |
| `common_target` | Where to generate the common API. Use the source set name without `Main`, for example `common` for `commonMain`. | `"common"` |
| `targets` | Kotlin targets for which to build the native implementation. The corresponding Kotlin targets must already be declared in Gradle. | Supported targets declared in the project |
| `stubs` | Targets that get a placeholder implementation. Use this when the common code must compile on a target where the native library is unavailable. Calling a stub function throws an error. | `[]` |

!!! tip "Single target"
    It is possible to provide an implementation for only a single target. To do this, set `common_target` and `targets` to the same value (e.g. `common_target = "jvm"` and `targets = ["jvm"]` for jvm-only)

### `[jvm]`

| Key | Description | Default |
| --- | --- | --- |
| `backends` | Select `"jni"`, `"foreign"` and/or `"jvmci"`. If JNI and Foreign Function & Memory API are both enabled, the loader prefers the foreign backend when available. JVMCI can speed up critical calls on supported JVMs. | All three |
| `use_records` | Adds `@JvmRecord` to generated dictionary implementations with fields. Use a JVM target compatible with Java records. | `false` |

### `[js]`

Applies to both JS and WasmJS targets.

| Key | Description | Default |
| --- | --- | --- |
| `target` | Choose `"web"` for a browser or `"node"` for Node.js. Match the environment selected for the Kotlin target.<br/>Unfortunately, it is not currently possible to select two options at once. | `"web"` |
| `use_bigint` | Enable 64-bit integer arguments, results and fields.<br/>Requires Kotlin >= 2.2.20 and the following compiler options:<br/> "-Xes-long-as-bigint"<br/>"-XXLanguage:+JsAllowLongInExportedDeclarations"  | `false` |

### `[android]`

| Key | Description | Default |
| --- | --- | --- |
| `ndk_version` | NDK version installed in the Android SDK, or `"latest"` to select from installed versions. | `"latest"` |
| `sdk_version` | Android API level used to compile the native library. Choose a level compatible with the Android module's `minSdk`. | `"23"` |
| `targets` | List of ABIs to build.| `["arm64-v8a", "armeabi-v7a", "x86_64"]` |
| `critical_natives` | Use Android's fast and critical native annotations for eligible [critical functions](../critical.md). | `true` |

!!! warning "Only Android Gradle Plugin >= 9.0.0 is supported!"

### `[apple]`

Options for Apple targets.

| Key | Default |
| --- | --- |
| `min_ios` | `"15.0"` |
| `min_macos` | `"12.0"` |
| `min_tvos` | `"15.0"` |
| `min_watchos` | `"9.0"` |
