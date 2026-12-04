---
icon: simple/swift
---

# Swift Package Manager

Use Swift Package Manager for a Swift implementation. Add the native-kt build tool plugin to the target that implements the NDL file.

## Add native-kt

Add the [native-kt Swift package](https://github.com/husker-dev/native-kt-swift) to `Package.swift`. Use the version from the same native-kt release as the Gradle plugin. Put `nativekt.toml` next to `Package.swift` so the Swift plugin can find it.

```swift title="Package.swift"
// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "MyLib",
    products: [
        .library(name: "MyLibStatic", type: .static, targets: ["MyLib"]),
        .library(name: "MyLibDynamic", type: .dynamic, targets: ["MyLib"]),
    ],
    dependencies: [
        .package(url: "https://github.com/husker-dev/native-kt-swift.git",
                 from: "<version>"),
    ],
    targets: [
        .target(
            name: "MyLib",
            plugins: [.plugin(name: "NativeKtPlugin", package: "native-kt-swift")]
        ),
    ]
)
```

Provide static and dynamic library products and put their names in `nativekt.toml`. The Gradle plugin selects the product it needs for the target. See [Swift API](../api/swift.md) for what to implement.

!!! note "Platform support"
    Use Xcode and the relevant SDK when building for Apple devices. For Android, install the Swift SDK for Android. The Kotlin JVM integration for Swift is available on macOS and Linux. JS and Wasm builds are unavailable.

## `nativekt.toml` settings

### `[spm]`

| Key | Description | Default |
| --- | --- | --- |
| `project_dir` | Directory containing `Package.swift`. Use `"."` when the configuration is in the same directory. | Required |
| `static_lib_name` | Name of the static library product in `Package.swift`. | Required |
| `dynamic_lib_name` | Name of the dynamic library product in `Package.swift`. | Required |
| `build_type` | `"release"` or `"debug"` for builds started by Gradle. | `"release"` |

## Regenerate the bindings

Run `swift build` from the package directory. The plugin runs before compilation and SwiftPM adds the generated Swift file to the target. Rebuild the package after editing the NDL file.
