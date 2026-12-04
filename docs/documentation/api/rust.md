---
icon: simple/rust
---

# Rust API

Include the generated source with `nativekt::include_source!` as shown in [Cargo](../build_systems/cargo.md). Implement the functions and objects in your crate.

## Generated declarations

| NDL | Rust |
| --- | --- |
| Global function | A function you implement in the crate root. Function and argument names use snake case. |
| Enum | A generated Rust enum. |
| Dictionary | A generated struct with named fields, including any inherited fields. |
| Interface | A struct or other type you define in the crate root with the declared constructors and methods. Values passed across the boundary use `Arc<T>`. |
| Callback | A generated type held in an `Arc<T>`. Call its `invoke` method. |

## Types in signatures

| NDL | Rust |
| --- | --- |
| Primitives | Rust primitives of the same width. `char` uses `u16`, and `void` uses `()`. |
| `string` | `String` |
| `Array<T>` | `Vec<T>` |
| `T?` | `Option<T>` |

## Implementation notes

- **Constructors.** Implement `new` or the function named by `[Name=...]`. Return the new value. The generated code puts it in an `Arc`.
- **Ownership.** Ordinary arguments follow Rust ownership. Keep an `Arc` clone when you need an additional reference to an interface or callback. Use `Drop` if an object needs custom cleanup.
- **Critical calls.** The generated code can pass strings, arrays and interface references by reference. Copy data or clone the shared reference to keep it after the call. See [Critical](../critical.md).

For the common rules, see [Memory model](../memory_model.md).
