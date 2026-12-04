---
icon: simple/rust
---

# Cargo

Use Cargo when your native project is written in Rust. The `nativekt` crate provides a build helper and a macro to include the generated Rust code.

## Add native-kt

Add `nativekt` to your Cargo project. Use the version from the same native-kt release as the Gradle plugin. 

The `build` feature runs the generator and the `macro` feature makes its output available in your crate. See [nativekt on crates.io](https://crates.io/crates/nativekt).

```toml title="Cargo.toml"
[package]
name = "mylib"
version = "0.1.0"
edition = "2021"

[lib]
name = "mylib"
crate-type = ["staticlib", "cdylib"]

[dependencies]
nativekt = { version = "<version>", features = ["macro"] }

[build-dependencies]
nativekt = { version = "<version>", features = ["build"] }
```

Generate: 
```rust title="build.rs"
fn main() {
    nativekt::generate("nativekt.toml")
        .expect("Native-kt generation failed");
}
```

Include the generated bindings in `src/lib.rs`.

```rust title="src/lib.rs"
mod bindings {
    nativekt::include_source!("mylib");
}
```

The string passed to `include_source!` is the [module name](../configuration.md#description) converted to snake case. It matches the generated source file. See [Rust API](../api/rust.md) for what to implement.

## `nativekt.toml` settings

### `[cargo]`

| Key | Description | Default |
| --- | --- | --- |
| `project_dir` | Directory containing `Cargo.toml`. Use `"."` if the two files are next to each other. | Required |
| `lib_name` | Rust library name from `[lib].name`. | Required |
| `build_type` | `"release"` or `"debug"` for builds started by Gradle. | `"release"` |

## Regenerate the bindings

Run `cargo build` from the crate directory. Cargo runs the build script again when the configuration or NDL file changes. The generated Rust file is in Cargo's build output.

In IDEA, the [native-kt plugin](../overview.md#idea-plugin) can update bindings while you edit the NDL file.
