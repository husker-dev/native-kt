---
icon: lucide/fast-forward
---

# Critical

A critical function is a short native operation that can use a faster calling path. It is intended for small functions that are called often. 

To enable critical calls, add the `[Critical]` attribute to the function declaration in the NDL file.

## Restrictions

- **Arguments**: Non-null primitives, enums, strings, interfaces, and arrays of non-null primitives or enum values.

- **Return value**: `void`, a non-null primitive, a non-null enum, or an interface reference.

!!! warning "Detailed info"
    For a more detailed description of the limitations, you can read the documentation for the `@CriticalNative` annotation from Android [here](https://developer.android.com/ndk/guides/jni-tips#faster_native_calls).

## Platform support

- **JVM.** The Foreign Function & Memory API and supported JVMCI configurations offer accelerated calls. The JNI path also handles critical strings and arrays differently from ordinary arguments.
- **Android.** With `critical_natives` enabled, eligible signatures use `@CriticalNative`. Other critical signatures use `@FastNative`.
- **Kotlin/Native, JS and Wasm.** Nothing changes.