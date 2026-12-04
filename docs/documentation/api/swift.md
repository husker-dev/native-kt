---
icon: simple/swift
---

# Swift API

Add your implementation to the same target as the generated Swift source. The [Swift Package Manager plugin](../build_systems/spm.md) makes the generated declarations available in that target.

## Generated declarations

| NDL | Swift |
| --- | --- |
| Global function | A top-level function you implement. Function names and argument labels use camel case. |
| Enum | A generated Swift enum with integer raw values. |
| Dictionary | A generated struct with named properties, including any inherited fields. |
| Interface | A class you define with the declared initializers and methods. |
| Callback | A generated callable class. Can be invoked using function call syntax. |

## Types in signatures

| NDL | Swift |
| --- | --- |
| Primitives | Swift primitives of the same width. `char` uses `UInt16`. |
| `string` | `String` |
| `Array<T>` | `[T]` |
| `T?` | An optional `T?`. |

## Implementation notes

- **Constructors.** Implement the corresponding `init` for each NDL constructor. The generated adapter calls it using the declared argument labels.
- **Ownership.** Use ordinary Swift values. ARC keeps class instances alive while they have strong references, including interfaces and callbacks you keep for later use.
- **Critical calls.** The generated code gives your implementation Swift strings and arrays. Keep those values through normal Swift operations. See [Critical](../critical.md).

For the common rules, see [Memory model](../memory_model.md).
