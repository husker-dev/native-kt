---
icon: lucide/file-cog
---

# Configuration

To use native-kt, you need a Gradle project and a native project. The Gradle project uses the native-kt plugin to generate Kotlin bindings and build the native library. Each native project also needs the native-kt integration for its own build system.

## Configuration file

A `nativekt.toml` file describes one native module. Both the Kotlin project and the native project use this file.

Each module must contain the name and path of the NDL file specified in the `[description]` block.

| Key | Description |
| --- | --- |
| `name` | Required. The module name is used to name the generated library and Kotlin loading functions. Use letters, digits and underscores. Start with a letter and end with a letter or digit. |
| `api_file` | Required. Relative path to the `.ndl` file. |

The Kotlin and platform options are listed in [Kotlin configuration](kotlin/configuration.md#nativekttoml-settings). The build system options are listed on the corresponding page above.

??? "Full configuration example for Rust"
    
    ```toml
    # $scheme:nativekt
    
    [description]
    name = "test"
    api_file = "api.ndl"
    
    [cargo]
    project_dir = "."
    lib_name = "test_lib"
    profile = "release"
    
    [kotlin]
    package = "natives.test"
    use_coroutines = true
    
    [jvm]
    use_records = true
    backends = ["jni", "foreign", "jvmci"]
    
    [js]
    use_bigint = true
    target = "web"
    
    [android]
    ndk_version = "latest"
    sdk_version = "23"
    abis = ["arm64-v8a", "armeabi-v7a", "x86_64"]
    critical_natives = true
    
    [apple]
    min_ios = "15.0"
    min_macos = "12.0"
    min_tvos = "15.0"
    min_watchos = "9.0"
    
    [compilation]
    common_target = "common"
    targets = [
        "jvm",
        "android",
    
        "js",
        "wasmJs",
    
        "mingwX64",
    
        "macosArm64",
        "macosX64",
    
        "linuxArm64",
        "linuxX64",
    
        "iosArm64",
        "iosX64",
        "iosSimulatorArm64",
    
        "watchosX64",
        "watchosArm32",
        "watchosArm64",
        "watchosDeviceArm64",
        "watchosSimulatorArm64",
    
        "tvosX64",
        "tvosArm64",
        "tvosSimulatorArm64",
    
        "androidNativeX64",
        "androidNativeX86",
        "androidNativeArm32",
        "androidNativeArm64"
    ]
    stubs = []
    ```

!!! tip
    The [native-kt IDEA plugin](overview.md#idea-plugin) provides a schema for `nativekt.toml`, including completion for its settings.
