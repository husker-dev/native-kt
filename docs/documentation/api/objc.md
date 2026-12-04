---
icon: simple/apple
---

# Objective-C API

Import the generated `nativekt.h` header. Build the project with ARC and Foundation as described in [CMake](../build_systems/cmake.md).

## Generated declarations

| NDL | Objective-C |
| --- | --- |
| Global function | A class method you implement on `NativeKt`. Follow the generated selector. |
| Enum | A generated `NS_ENUM`. |
| Dictionary | A generated class with properties. A child dictionary inherits the parent class and its properties. |
| Interface | An Objective-C class declaration. Implement the class and its instance methods. |
| Callback | A generated class with an `invoke` selector. |

## Types in signatures

| NDL | Objective-C |
| --- | --- |
| Primitives | Objective-C and fixed-width integer types. `char` uses `unichar`, and `bool` uses `BOOL`. |
| `string` | `KTString*` |
| `Array<T>` | A specialized array class for non-null primitives and enum values, or `KTArray*` for other elements. |
| `T?` | A nullable object reference. Nullable primitives and enum values use `NSNumber*`. |

## Implementation notes

- **Constructors.** Implement the class methods declared in the header. The default names are `create0`, `create1` and so on. Use `[Name=...]` to give a constructor a name in NDL.
- **Ownership.** ARC manages the generated objects. Keep a strong reference if you need an interface or callback after the call.
- **Critical calls.** Treat critical input data as read-only. Copy any string or array data you need to use independently of the call. See [Critical](../critical.md).

For the common rules, see [Memory model](../memory_model.md).
