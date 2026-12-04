---
icon: simple/c
---

# C API

Include the generated `nativekt.h` header and implement the functions declared there. [CMake](../build_systems/cmake.md) adds the generated files to your build.

## Generated declarations

| NDL | C |
| --- | --- |
| Global function | A function you implement. Function and argument names use snake case. |
| Enum | A generated C enum with variants prefixed by the type name. |
| Dictionary | A generated struct with named fields and a helper to create an instance. Fields from a parent dictionary appear in the child struct. |
| Interface | A reference-counted handle to an object you implement. The header declares the constructor, method and cleanup functions you supply. |
| Callback | A reference-counted handle with a generated `_invoke` function. |

## Types in signatures

| NDL | C |
| --- | --- |
| Primitives | Fixed-width C types where applicable. `char` uses `uint16_t`. |
| `string` | `KString*`. Data is not always null-terminated. Read it using the byte count in `size`. |
| `Array<T>` | A typed array for non-null primitives and enum values, or `KArray*` for other elements. |
| `T?` | A pointer that may be `NULL`. Nullable primitives and enum values use boxed types. |

## Helper functions

For C, helper functions are generated for creating objects and arrays, as well as for invoking callbacks. These can be found in the header file.

It is not recommended to attempt to create built-in objects manually.

## Implementation notes

- **Constructors.** Implement the numbered constructor functions in the header. Each returns a pointer to your object. Implement the cleanup function to release the object when the last reference is gone.
- **Ownership.** Use the generated `free` helpers to release owned arguments when you are done, and pass an owned value when returning it. For an interface or callback, use the handle's `clone` and `free` operations to take and release references.
- **Critical calls.** Treat incoming strings and arrays as borrowed. Copy the contents to keep them and leave the original value untouched. See [Critical](../critical.md).

For the common rules, see [Memory model](../memory_model.md).
