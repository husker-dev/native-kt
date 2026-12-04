---
icon: simple/cplusplus
---

# C++ API

Include the generated `nativekt.hpp` header and implement the functions and classes it describes. [CMake](../build_systems/cmake.md) adds the generated files to your build.

## Generated declarations

| NDL | C++ |
| --- | --- |
| Global function | A function you implement. Function and argument names use snake case. |
| Enum | A generated C++ enum. |
| Dictionary | A generated struct with a constructor. A child dictionary inherits from its parent struct. |
| Interface | A generated abstract base class with an `I` prefix. Implement its virtual methods in a derived class. Interface values use `std::shared_ptr<T>`. |
| Callback | A generated class held in a `std::shared_ptr<T>`. Call its `invoke` method. |

## Types in signatures

| NDL | C++ |
| --- | --- |
| Primitives | Fixed-width C++ types where applicable. `char` uses `std::uint16_t`. |
| `string` | `KString` |
| `Array<T>` | `KArray<T>` |
| `T?` | `KOptional<T>` |

## Implementation notes

- **Constructors.** Implement the static factories on the generated base class. The default name is `_create`, and `[Name=...]` supplies a different name. The factory returns a pointer to a new instance of your implementation.
- **Ownership.** Values are released when they go out of scope. Copy a `std::shared_ptr` if you need to keep an interface or callback.
- **Critical calls.** Check the signature in the generated header. Global critical functions receive strings and arrays by const reference. Copy the data if you need it after the call. See [Critical](../critical.md).

For the common rules, see [Memory model](../memory_model.md).
