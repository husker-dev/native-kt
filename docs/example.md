# Step-by-step example

This example shows how to create a Kotlin application from scratch that calls C code to print "Hello World" to the console.

### 1. Prepare system

Use JDK 17 or newer for Gradle. Install CMake 3.24 or newer and a Clang toolchain for your host.

### 2. Project creation

Create a new Kotlin project in IntelliJ IDEA.

1. Select Gradle as a build system
2. Select Kotlin as a Gradle DSL
3. Uncheck "Add sample code"

![img.png](images/example/create_project.png)

### 3. Reconfigure to Multiplatform (optional)

!!! note
    By default, IDEA creates a Kotlin/JVM project.
    Since the plugin supports Multiplatform, further examples will use it.

    You can skip this step to use only Kotlin/JVM.

#### In `build.gradle.kts`

1. Change `kotlin("jvm")` to `kotlin("multiplatform")`
2. Remove `dependencies {}` and `tasks.test {}` blocks
3. Clean `kotlin {}` block and add `jvm()`

A minimal Multiplatform build looks like this.

```kotlin title="build.gradle.kts"
plugins {
    kotlin("multiplatform") version "2.4.21"
}

group = "org.example"
version = "1.0"

repositories {
    mavenCentral()
}

kotlin {
    jvm()
}
```

#### In the project

Create the `src/commonMain/kotlin/` directory.

### 4. Create and register the native module

In the directory that contains `build.gradle.kts`, create `natives/myNatives/` with the following files.

```toml title="natives/myNatives/nativekt.toml"
# $scheme:nativekt

[description]
name = "myNatives"
api_file = "api.ndl"

[cmake]
project_dir = "."
language = "c"

[kotlin]
package = "natives.myNatives"

[jvm]
backends = ["jni", "foreign", "jvmci"]

[compilation]
common_target = "common"
targets = ["jvm"]
```

For a Kotlin/JVM-only project, change `common_target` to `"jvm"`. Keep `targets = ["jvm"]`.

Declare the function in NDL. The same declaration produces `helloWorld()` in Kotlin and `hello_world()` in C.

```webidl title="natives/myNatives/api.ndl"
namespace global {
    void hello_world();
};
```

Implement the function using the generated header.

```c title="natives/myNatives/src/hello.c"
#include <nativekt.h>
#include <stdio.h>

void hello_world(void) {
    puts("Hello from C!");
    fflush(stdout);
}
```

Add the CMake integration and configure the library target.

```cmake title="natives/myNatives/CMakeLists.txt"
cmake_minimum_required(VERSION 3.24)
project(myNatives LANGUAGES C)

include(FetchContent)
FetchContent_Declare(nativekt
    GIT_REPOSITORY https://github.com/husker-dev/native-kt-cmake.git
    GIT_TAG <version>
)
FetchContent_MakeAvailable(nativekt)

add_library(myNatives OBJECT src/hello.c)
nativekt_configure(myNatives "nativekt.toml")
```

Add the native-kt Gradle plugin alongside the existing Kotlin plugin and register the directory with `natives.add`. Use the same native-kt release for the Gradle plugin version and the CMake tag. See [Kotlin configuration](documentation/kotlin/configuration.md#add-the-gradle-plugin) and [CMake integration](documentation/build_systems/cmake.md#add-native-kt).

```kotlin title="build.gradle.kts"
plugins {
    // Keep the existing Kotlin plugin declaration here.
    id("com.huskerdev.native-kt") version "<version>"
}

natives {
    add("myNatives")
}
```

Sync Gradle in IDEA. Gradle generates the Kotlin bindings and builds the native library when the run task needs it.

### 5. Call the C function from Kotlin

Save this as `src/jvmMain/kotlin/Main.kt` for Multiplatform or `src/main/kotlin/Main.kt` for a Kotlin/JVM-only project.

```kotlin title="Main.kt"
import natives.myNatives.helloWorld
import natives.myNatives.loadLibMyNativesSync

fun main() {
    loadLibMyNativesSync()
    helloWorld()
}
```

For Multiplatform, run the JVM target from the project directory.

```sh
./gradlew jvmRun -PjvmRun.mainClass=MainKt
```

For Kotlin/JVM only, add `application` to the `plugins` block and set the main class in `build.gradle.kts`.

```kotlin title="build.gradle.kts"
application {
    mainClass = "MainKt"
}
```

Then run `./gradlew run`.

The program prints `Hello from C!`.

### Further development

Edit `api.ndl` to add or change declarations, then update the C implementation to match the generated header. Run the application again to regenerate the bindings during the build.

!!! tip "IntelliJ IDEA"
    Install the [native-kt IDEA plugin](documentation/overview.md#idea-plugin) for NDL highlighting and formatting, completion in `nativekt.toml`, and automatic binding updates for CMake projects when you edit the NDL file.
