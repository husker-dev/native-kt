---
icon: simple/cmake
---

# CMake

Use CMake for C, C++ or Objective-C. You need CMake 3.24 or newer and a Clang toolchain for the target you want to build.

## Add native-kt

Add the [native-kt CMake integration](https://github.com/husker-dev/native-kt-cmake) to your project, then call `nativekt_configure` for the library target. Use a tag for the same native-kt release as the Gradle plugin.

```cmake title="CMakeLists.txt"
cmake_minimum_required(VERSION 3.24)
project(mylib LANGUAGES C)

include(FetchContent)
FetchContent_Declare(nativekt
    GIT_REPOSITORY https://github.com/husker-dev/native-kt-cmake.git
    GIT_TAG <version>
)
FetchContent_MakeAvailable(nativekt)

add_library(mylib OBJECT src/bindings.c)
nativekt_configure(mylib "nativekt.toml")
```

For C++, enable C++ in your project and use C++17 or newer. For Objective-C, enable Objective-C, compile with ARC and link Foundation. See [C API](../api/c.md), [C++ API](../api/cpp.md) and [Objective-C API](../api/objc.md) for what to implement.

## `nativekt.toml` settings

### `[cmake]`

| Key | Description | Default |
| --- | --- | --- |
| `project_dir` | Directory containing `CMakeLists.txt`. | Required |
| `language` | `"c"`, `"cpp"` or `"objc"`. | Required unless a host-specific language is set |
| `language-windows`, `language-linux`, `language-macos` | Language to use on the given build host when `language` is omitted. | Unset |
| `namespace`                                  | Generated code namespace (e.g. in C++)                           | Unset      |
| `build_type` | `"Debug"`, `"Release"`, `"RelWithDebInfo"` or `"MinSizeRel"`. | `"Release"` |
| `args` | Additional arguments passed to CMake as a list of strings. | `[]` |

## Regenerate the bindings

Reconfigure with CMake. 

In IDEA, the [native-kt plugin](../overview.md#idea-plugin) can update the bindings directly.
