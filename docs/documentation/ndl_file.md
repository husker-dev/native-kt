---
icon: lucide/file-code
---

# NDL file

An NDL file describes the functions and types shared by Kotlin and the native project. Both sides generate their bindings from the same file.

The NDL format is a modification of the [WebIDL standard](https://webidl.spec.whatwg.org/). It does not impose strict naming conventions for declarations, so you are free to use whatever style you prefer - camelCase or snake_case. During generation, the appropriate style for the target language is selected automatically (for example, camelCase is used for Kotlin, while snake_case is used for C).

Describing this file is somewhat similar to that of a C header file. It defines an interface for interaction, but the actual invocation and implementation reside in other files.

!!! tip
    The [native-kt IDEA plugin](overview.md#idea-plugin) adds highlighting, formatting and inspections for `.ndl` files. It can also update bindings after edits (for Cargo and CMake projects).

## Declarations

### Functions

Global functions that can be called from Kotlin are declared within the `global` namespace block. All other namespaces are ignored.

```webidl title="api.ndl"
namespace global { 
    void hello_world();
    i32 ping(i32 arg1, i32 arg2 = 100);
};
```

### Enum

Enums are defined as strings, but they must not contain spaces.

```webidl title="api.ndl"
enum Name { 
    "FIRST", 
    "SECOND"
};
```

### Data objects

Data classes are declared as `dictionaries`. They function like standard structures. 
When they are passed across the native boundary, all their values are copied. You should avoid using them to transfer large amounts of data.

```webidl title="api.ndl"
dictionary Name { 
    i32 field1;
    i32 field2 = 100;
};

dictionary Extended : Name { 
    i32 field3;
}
```

### Objects

Objects are declared as `interface`. They can exist simultaneously in both Kotlin and the native environment. Such objects may contain functions, but they do not have fields. 

Under the hood, reference counting is used: when an object is no longer referenced, it is destroyed. Therefore, it is important to remember to release these references.

Such objects can be passed across the native boundary with almost zero overhead.

```webidl title="api.ndl"
interface Name { 
    i32 func();
    i32 func2();
};

interface Extended : Name { 
    i32 func3();
}
```

### Callbacks

Callbacks let native code call Kotlin code.

```webidl title="api.ndl"
callback MyCallback = void (i32 arg);

// Usage:
// void func(MyCallback callback);
```

## Types

| NDL | Kotlin | Description |
| --- | --- | --- |
| `void` | `Unit` | A function or callback with no result. |
| `bool` | `Boolean` | A true or false value. |
| `char` | `Char` | UTF-16 code unit. |
| `i8`/`u8` | `Byte`/`UByte` | 8-bit integer. |
| `i16`/`u16` | `Short`/`UShort` | 16-bit integer. |
| `i32`/`u32` | `Int`/`UInt` | 32-bit integer. |
| `i64`/`u64` | `Long`/`ULong` | 64-bit integer. |
| `f32` | `Float` | 32-bit floating-point number. |
| `f64` | `Double` | 64-bit floating-point number. |
| `string` | `String` | Text. An empty string is a valid value. |
| `Array<T>` | `Array<T>` or a primitive array such as `IntArray` | A sequence of values of one type. An empty array is a valid value. |
| `enum` | An enum class | One of the declared values. |
| `dictionary` | An interface with read-only fields and a factory | A group of values passed together. |
| `interface` | An `AutoCloseable` class | A reference to a native object. |
| `callback` | A `fun interface` | A callable Kotlin value. |
| `T?` | `T?` | A value that can be absent. |

!!! note
    The placement of `?` matters. `Array<i32>?` makes the whole array nullable. `Array<i32?>` allows individual elements to be null.

!!! warning "Enable [BigInt support](kotlin/configuration.md#js-and-wasm) to use `i64` or `u64` in JS or Wasm."

## Default values

Use `= value` to declare a default value for a dictionary field or a global function argument. It will appear in the generated Kotlin API. 

Use `= {}` to initialize a dictionary with its default values. Every field must have a default value.

```webidl title="api.ndl"
dictionary MyData { 
    i32 int_field = 100;
    f32 float_field = 100.0;
    i32? nullable_field = null;
    string string_field = "";
};

namespace global {
    void hello_world(MyData arg = {});
};
```

## Attributes

Attributes are specified before functions and declarations, much like annotations in Kotlin. If there are multiple declarations, they are separated by commas. Letter casing does not matter.

| Attribute | Purpose |
| --- | --- |
| `[Internal]` | Marks a generated Kotlin declaration as internal. |
| `[Name=identifier]` | Names a constructor in native code. |
| `[Default=VALUE]` | Selects the default enum value for Rust when `VALUE` matches a declared variant. |
| `[Critical]` | Enables the [critical calling path](critical.md) for a supported signature. |

## Unsupported features

- Maps and WebIDL `record` types.
- Unions, arbitrary objects and `any`.
- Exception declarations and automatic exception translation between Kotlin and native code.
- Promises and asynchronous function declarations. A callback can be used to deliver a result later.
- Nested arrays and arrays of callbacks.
- Variadic arguments. Use an array to pass several values.
- WebIDL `typedef` aliases and interface attributes. Use the underlying type or declare a method for a property.
- Function and method overloading. Constructors can have different signatures.
- Additional named namespaces.