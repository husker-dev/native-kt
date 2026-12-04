# JVM Benchmark

Tested:

| Library| Version |
|:-------------------------------------------------|:------------------|
| [BoltFFI](https://github.com/boltffi/boltffi)| 0.31.0|
| [Gobley/UniFFI](https://github.com/gobley/gobley)| 0.29.4|
| native-kt | latest|
| JVM| GraalVM 23|

Cases:

- Empty function
- Sum of two integers
- Pass string

# Results

Time in nanoseconds.

### Apple M4 Pro (macOS, arm64)

|                                  | BoltFFI |Gobley |  native-kt |  JVM |
|----------------------------------|------------------:|------------------:|-----------:|-------:|
| 🔸 **empty** |         **2,253** | **2490,096** | **1,249** |   |
| ⠀⠀⠀⠀jni|         2,253 | 2490,096 | 2,499 |   |
| ⠀⠀⠀⠀foreign|         - | - | 3,408 |   |
| ⠀⠀⠀⠀foreign + critical|         - | - | 3,000 |   |
| ⠀⠀⠀⠀jvmci|         - | - | 1,249 |   |
| 🔸 **add** |       **2,253** | **2951,996** |  **1,254** |  0,348 |
| ⠀⠀⠀⠀jni|         2,253 | 2951,996 | 2,522 |   |
| ⠀⠀⠀⠀foreign|         - | - | 3,753 |   |
| ⠀⠀⠀⠀foreign + critical|         - | - | 3,254 |   |
| ⠀⠀⠀⠀jvmci|         - | - | 1,254 |   |
| 🔸 **string**    | **78,223** |      **7155,289** |  **2,998** |   |
| ⠀⠀⠀⠀jni|         78,223 | 78,223 | 52,576 |   |
| ⠀⠀⠀⠀jni + critical|         - | - | 36,366 |   |
| ⠀⠀⠀⠀foreign|         - | - | 26,302 |   |
| ⠀⠀⠀⠀foreign + critical|         - | - | 7,403 |   |
| ⠀⠀⠀⠀jvmci|         - | - | 2,998 |   |

### Ryzen AI 9 HX 370 (Windows, x86-64)

|                                  | BoltFFI |Gobley |  native-kt |  JVM |
|----------------------------------|------------------:|------------------:|-----------:|-------:|
| 🔸 **empty** |         **6,130** | **4653,434** | **1,007** |   |
| ⠀⠀⠀⠀jni|         6,130 | 4653,434 | 6,112 |   |
| ⠀⠀⠀⠀foreign|         - | - | 6,979 |   |
| ⠀⠀⠀⠀foreign + critical|         - | - | 3,053 |   |
| ⠀⠀⠀⠀jvmci|         - | - | 1,007 |   |
| 🔸 **add** |       **6,180** | **4769,567** |  **1,217** |  0,348 |
| ⠀⠀⠀⠀jni|         6,180 | 4769,567 | 6,046 |   |
| ⠀⠀⠀⠀foreign|         - | - | 6,979 |   |
| ⠀⠀⠀⠀foreign + critical|         - | - | 3,066 |   |
| ⠀⠀⠀⠀jvmci|         - | - | 1,217 |   |
| 🔸 **string**    | **34,885** |      **11746,325** |  **2,548** |   |
| ⠀⠀⠀⠀jni|         34,885 | 11746,325 | 52,273 |   |
| ⠀⠀⠀⠀jni + critical|         - | - | 18,412 |   |
| ⠀⠀⠀⠀foreign|         - | - | 49,330 |   |
| ⠀⠀⠀⠀foreign + critical|         - | - | 7,763 |   |
| ⠀⠀⠀⠀jvmci|         - | - | 2,548 |   |
