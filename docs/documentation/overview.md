---
icon: lucide/file-sliders
---

# Overview

The **native-kt** project makes it easier to integrate native code into Kotlin projects.

For example, it automatically generates and packages JNI bindings for the JVM, `cinterop` for Native, and WASM for JS. It handles all the "pain" associated with such integrations for you.

It generates not just a C ABI, but native syntax for each language.

### Supported languages

[//]: # (Cards)
<div class="grid cards" markdown>

- :simple-cmake: &nbsp; **C**, **C++**, **Objective-C**
- :simple-rust: &nbsp; **Rust**
- :simple-swift: &nbsp; **Swift** (SPM)
</div>

### Workflow

The entire workflow for working with the project looks like this:

1. Initial setup
2. Editing the `.ndl` file as needed
3. Sync Gradle again or run the task that regenerates the bindings.

!!! tip "The native-kt IDEA plugin can update bindings in Cargo and CMake projects without another Gradle sync."

## IDEA Plugin

It is highly recommended to use the dedicated plugin when working with `native-kt`. It provides the following features:

- Advanced formatting capabilities for `.ndl` files
- Automatic generation upon interface modifications (compatible with Cargo and CMake)
- A special schema for `nativekt.toml`
- Syntax highlighting for native projects in the file tree

[Get from JetBrains Marketplace](https://plugins.jetbrains.com/plugin/31414-native-kt-utils){ .md-button .md-button--primary }

---

## Runtime

The project requires a small runtime library for Kotlin. It includes the functions needed for interop inside generated code. 

The Gradle plugin adds the runtime library automatically.


---

## Target details

#### JVM
`JNI` and `Foreign Function & Memory API` are used to interact with native code.

The FFM API supports critical functions.
Also, there is a `JVMCI` acceleration for critical functions in supported JVMs (e.g. GraalVM).

#### JS/Wasm
Kotlin JS interoperability is used to interop with Wasm code, compiled by [Emscripten](https://emscripten.org/).

Not every native program can be compiled to this target. See [Emscripten limitations](https://emscripten.org/docs/porting/guidelines/api_limitations.html) for details.

#### Native
`cinterop` is used to call native functions. For now, only static linking is supported.

#### Android
Uses `JNI` as JVM, but with [@CriticalNative](https://developer.android.com/reference/dalvik/annotation/optimization/CriticalNative) 
acceleration, as well as "!bang notation" for older Android versions


!!! note
    All generated code can be viewed in the `build/generated/natives` and `build/cmake` directories.<br>
    If you think the code isn't efficient enough and know how to improve it, please let me know in an issue on GitHub.