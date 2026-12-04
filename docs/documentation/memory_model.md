---
icon: lucide/memory-stick
---

# Memory model

Ownership tells you who is responsible for a value after a call. The same rules apply to all supported native languages. 

In C owned values must be released explicitly. In the other languages, the usual language rules take care of them when they are no longer held.

!!! tip "The ownership system fully complies with the [RAII](https://en.wikipedia.org/wiki/Resource_acquisition_is_initialization) (e.g. Rust)."

## Passing values

When a native function is called from Kotlin, all passed arguments are copied. The caller retains ownership of the original values. The native code is responsible for releasing the copies it receives. In the case of `interface` and `callback`, references are copied, not the objects themselves.

You can keep a value you own or pass its ownership on. If you still need an owned value after passing it on, make a copy or keep another reference first.

An array or dictionary owns the values you put into it. If you take a field or element out to use it after the container is gone, copy the value or keep a separate reference. Reusing an object in multiple containers requires a reference for each container.

!!! warning "Critical calls"
    String and array arguments in [critical calls](critical.md) are borrowed for the duration of the call. Treat them as read-only. Copy the contents if you need them later. Leave the original buffer to the caller.
    
    It is important to remember this, because in some languages, such as C, you cannot pass an argument by reference.

## Releasing in Kotlin

Kotlin releases a wrapper’s reference to the native object when the garbage collector collects the wrapper. Call `close()` to release that reference promptly.
