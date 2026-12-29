package com.huskerdev.nativekt.printers.kotlin

import com.huskerdev.nativekt.*
import com.huskerdev.nativekt.printers.c.*
import com.huskerdev.nativekt.utils.*
import com.huskerdev.stdlibx.fs.SyncPath
import com.huskerdev.webidl.*
import com.huskerdev.webidl.resolver.*

class KotlinJsPrinter(
    private val context: NativeModuleContext,
    target: SyncPath,
    private val expectActual: Boolean,
    private val isWasm: Boolean
) {
    private val fileName = "./lib${context.moduleName}.mjs"

    private val actual = if(expectActual) "actual " else ""

    init {
        target.parent!!.createDirectories()
        target.writeString(buildString {
            printHeader()
            printBasicCasts()
            if(!expectActual) {
                printEnums(context)
                printCallbacks(context)
            }
            printCallbacks()
            printModuleApi()
            printDictionaries(context, expectActual, isCommon = false)
            printDictionaryCasts()
            printFunctions()
            printInterfaces()
        })
    }

    private fun StringBuilder.printHeader() {
        val isLibLoadedField = loadFieldName(context)
        val loaderVisibility = if(context.module.internalLoader) "internal " else ""

        appendLine("""
            @file:OptIn(ExperimentalWasmJsInterop::class, ExperimentalUnsignedTypes::class)
            @file:Suppress("SpellCheckingInspection", "ACTUAL_ANNOTATIONS_NOT_MATCH_EXPECT", "LocalVariableName", "FunctionName", "PropertyName", "ObjectPropertyName")
            
            package ${context.classPath}
            
            import com.huskerdev.nativekt.*
            import com.huskerdev.nativekt.web.*
            import kotlin.js.*
        """.trimIndent())

        if(context.module.useCoroutines) {
            appendLine("""
                import kotlinx.coroutines.suspendCancellableCoroutine
                import kotlin.coroutines.resume
            """.trimIndent())
        }

        when (context.language) {
            Language.RUST -> appendLine("""
                
                private var _module: RustLib? = null
                private var _wasmMemory: WebAssemblyMemory? = null
                
                private val _memory: ArrayBuffer
                    get() = _wasmMemory!!.buffer
            """.trimIndent())
            else -> appendLine("""
                
                private val _lib = EmscriptenLib
                private var _module: EmscriptenModule? = null
                private var _wasmMemory: WebAssemblyMemory? = null
                
                private val _memory: ArrayBuffer
                    get() = _wasmMemory!!.buffer
            """.trimIndent())
        }

        appendLine("""
            
            private var _$isLibLoadedField: Boolean = false
            $loaderVisibility${actual}val $isLibLoadedField: Boolean
                get() = _$isLibLoadedField
            
            $loaderVisibility${actual}fun ${syncLoadFunctionName(context)}(): Unit = 
                throw UnsupportedOperationException("Synchronous library loading is not supported in JS")
                
            $loaderVisibility${actual}fun ${asyncLoadFunctionName(context)}(onReady: () -> Unit) {
                if($isLibLoadedField) {
                    onReady()
                    return
                }
                
        """.trimIndent())

        when (context.language) {
            Language.RUST -> appendLine("""
                @Suppress("RETURN_VALUE_NOT_USED")
                compileWasmFromFileAsync("${context.moduleName}").then { wasmModule ->
                    _module = RustLib
                    _wasmMemory = _module!!.initSync(wrapModule(wasmModule)).memory
                    _$isLibLoadedField = true
                    onReady()
                    wasmModule
                }
            """.replaceIndent("\t"))
            else -> {
                appendLine("""
                    @Suppress("RETURN_VALUE_NOT_USED")
                    _lib.default().then {
                        _module = it
                        _wasmMemory = it.wasmMemory
                """.replaceIndent("\t"))
                if(context.hasCallback)
                    append("\t\t_initializeCallbacks()\n")
                appendLine("""
                        _$isLibLoadedField = true
                        onReady()
                        _lib
                    }
                """.replaceIndent("\t"))
            }
        }
        append("}\n")

        // Unload function
        when (context.language) {
            Language.RUST -> append("""
                
                $loaderVisibility${actual}fun ${syncUnloadFunctionName(context)}() {
                    if(!_$isLibLoadedField) return
                    _module!!.unloadSync()
                    _module = null
                    _wasmMemory = null
                    _$isLibLoadedField = false
            """.trimIndent())
            else -> append("""
                
                $loaderVisibility${actual}fun ${syncUnloadFunctionName(context)}() {
                    if(!_$isLibLoadedField) return
                    _module = null
                    _wasmMemory = null
                    _$isLibLoadedField = false
            """.trimIndent())
        }
        if(context.hasCallback)
            append("\n\t_callbacks.clear()")
        append("\n}\n")

        if(context.module.useCoroutines) {
            appendLine("""
                
                $loaderVisibility${actual}suspend fun ${asyncLoadFunctionName(context)}() {
                    if($isLibLoadedField)
                        return
                    suspendCancellableCoroutine { continuation ->
                        ${asyncLoadFunctionName(context)} {
                            continuation.resume(Unit)
                        }
                    }
                }
            """.trimIndent())
        }

        if(context.hasInterface) {
            appendLine("""
                
                @Suppress("UNCHECKED_CAST_TO_EXTERNAL_INTERFACE", "unchecked_cast")
                private val _finalizationRegistry = _createFinalizationRegistry {
                    (it as JsReference<AtomicHandleReleaser<Long>>).get().release()
                }
                
                @Suppress("UNUSED_PARAMETER")
                private fun _createFinalizationRegistry(callback: (JsAny) -> Unit): JsAny =
                    js("new FinalizationRegistry(callback)")
        
                @Suppress("UNUSED_PARAMETER")
                private fun _registryRegister(registry: JsAny, target: JsReference<*>, heldValue: JsAny, token: JsAny): Unit =
                    js("registry.register(target, heldValue, token)")
                
                @Suppress("UNUSED_PARAMETER")
                private fun _registryUnregister(registry: JsAny, token: JsReference<*>): Boolean =
                    js("registry.unregister(token)")
            """.trimIndent())
        }
    }

    private fun StringBuilder.printBasicCasts() {
        if(context.hasString) {
            printLabel("String")

            if (context.hasStringToNative) appendLine("""
                
                private fun toNativeString(of: String?): Int {
                    if(of == null) return 0
                    val bytes = of.encodeToByteArray()
                    val data = _module!!.alloc(bytes.size)
                    bytes.forEachIndexed(Int8Array(_memory, data, bytes.size)::set)
                    return _module!!.string_new(data, bytes.size, false)
                }
            """.trimIndent())
            if (context.hasStringToKotlin) appendLine("""
                
                private fun toKotlinString(of: Int, free: Boolean): String? {
                    if(of == 0) return null
                    val size = _module!!.string_size(of)
                    val bytes = ByteArray(size, Int8Array(_memory, _module!!.string_data(of), size)::get)
                    if(free) _module!!.string_free(of)
                    return bytes.decodeToString()
                }
            """.trimIndent())
        }

        if(context.hasPrimitiveNullable || context.hasEnumNullable) {
            printLabel("Nullable primitives")

            listOf(
                Triple("Char", context.hasCharNullableToNative, context.hasCharNullableToKotlin),
                Triple("Boolean", context.hasBooleanNullableToNative, context.hasBooleanNullableToKotlin),
                Triple("Byte",
                    context.hasByteNullableToNative || context.hasUByteNullableToNative,
                    context.hasByteNullableToKotlin || context.hasUByteNullableToKotlin),
                Triple("Short",
                    context.hasShortNullableToNative || context.hasUShortNullableToNative,
                    context.hasShortNullableToKotlin || context.hasUShortNullableToKotlin),
                Triple("Int",
                    context.hasIntNullableToNative || context.hasUIntNullableToNative || context.hasEnumNullableToNative,
                    context.hasIntNullableToKotlin || context.hasUIntNullableToKotlin || context.hasEnumNullableToKotlin),
                Triple("Long",
                    context.hasLongNullableToNative || context.hasULongNullableToNative,
                    context.hasLongNullableToKotlin || context.hasULongNullableToKotlin),
                Triple("Float", context.hasFloatNullableToNative, context.hasFloatNullableToKotlin),
                Triple("Double", context.hasDoubleNullableToNative, context.hasDoubleNullableToKotlin),
            ).forEach { [name, hasToNative, hasToKotlin] ->
                val lower = name.lowercase()
                val castToNative = when (name) {
                    "Boolean" -> ".toInt()"
                    else -> ""
                }
                val castToKotlin = when (name) {
                    "Char" -> ".code.toChar()"
                    "Boolean" -> ".toBoolean()"
                    "Float" -> ".truncF32()"
                    else -> ""
                }

                appendLine("\n// $name")
                if(hasToNative) appendLine("""
                    
                    private fun toNative${name}(of: $name?): Int {
                        if(of == null) return 0
                        return _module!!.${lower}_new(of$castToNative)
                    }
                """.trimIndent())
                if(hasToKotlin) appendLine("""
                    
                    private fun toKotlin${name}(of: Int, free: Boolean): $name? {
                        if(of == 0) return null
                        return _module!!.${lower}_get(of, free)$castToKotlin
                    }
                """.trimIndent())
            }
        }

        if(context.hasPrimitiveArray) {
            printLabel("Primitive arrays")

            if (context.hasCharArrayToNative) appendLine("""
                
                private fun toNativeCharArray(of: CharArray?, pure: Boolean = false): Int {
                    if(of == null) return 0
                    val data = _module!!.alloc(of.size * Char.SIZE_BYTES)
                    of.forEachIndexed(Uint16Array(_memory, data, of.size)::set)
                    if(pure) return data
                    return _module!!.chararray_new(data, of.size, false)
                }
            """.trimIndent())
            if (context.hasCharArrayToKotlin) appendLine("""
                
                private fun toKotlinCharArray(of: Int, free: Boolean): CharArray? {
                    if(of == 0) return null
                    val length = _module!!.chararray_length(of)
                    return CharArray(length, Uint16Array(_memory, _module!!.chararray_elements(of), length)::get)
                        .also { if(free) _module!!.chararray_free(of) }
                }
            """.trimIndent())
            if (context.hasBooleanArrayToNative) appendLine("""
                
                private fun toNativeBooleanArray(of: BooleanArray?, pure: Boolean = false): Int {
                    if(of == null) return 0
                    val data = _module!!.alloc(of.size)
                    of.forEachIndexed(Int8Array(_memory, data, of.size)::set)
                    if(pure) return data
                    return _module!!.booleanarray_new(data, of.size, false)
                }
            """.trimIndent())
            if (context.hasBooleanArrayToKotlin) appendLine("""
                
                private fun toKotlinBooleanArray(of: Int, free: Boolean): BooleanArray? {
                    if(of == 0) return null
                    val length = _module!!.booleanarray_length(of)
                    return BooleanArray(length, Int8Array(_memory, _module!!.booleanarray_elements(of), length)::getBoolean)
                        .also { if(free) _module!!.booleanarray_free(of) }
                }
            """.trimIndent())
            if (context.hasByteArrayToNative || context.hasUByteArrayToNative ||
                context.hasCriticalString || context.hasCriticalStringOpt) appendLine("""
                
                private fun toNativeByteArray(of: ByteArray?, pure: Boolean = false): Int {
                    if(of == null) return 0
                    val data = _module!!.alloc(of.size * Byte.SIZE_BYTES)
                    of.forEachIndexed(Int8Array(_memory, data, of.size)::set)
                    if(pure) return data
                    return _module!!.bytearray_new(data, of.size, false)
                }
            """.trimIndent())
            if (context.hasByteArrayToKotlin || context.hasUByteArrayToKotlin) appendLine("""
                
                private fun toKotlinByteArray(of: Int, free: Boolean): ByteArray? {
                    if(of == 0) return null
                    val length = _module!!.bytearray_length(of)
                    return ByteArray(length, Int8Array(_memory, _module!!.bytearray_elements(of), length)::get)
                        .also { if(free) _module!!.bytearray_free(of) }
                }
            """.trimIndent())
            if (context.hasShortArrayToNative || context.hasUShortArrayToNative) appendLine("""
                
                private fun toNativeShortArray(of: ShortArray?, pure: Boolean = false): Int {
                    if(of == null) return 0
                    val data = _module!!.alloc(of.size * Short.SIZE_BYTES)
                    of.forEachIndexed(Int16Array(_memory, data, of.size)::set)
                    if(pure) return data
                    return _module!!.shortarray_new(data, of.size, false)
                }
            """.trimIndent())
            if (context.hasShortArrayToKotlin || context.hasUShortArrayToKotlin) appendLine("""
                
                private fun toKotlinShortArray(of: Int, free: Boolean): ShortArray? {
                    if(of == 0) return null
                    val length = _module!!.shortarray_length(of)
                    return ShortArray(length, Int16Array(_memory, _module!!.shortarray_elements(of), length)::get)
                        .also { if(free) _module!!.shortarray_free(of) }
                }
            """.trimIndent())
            if (context.hasIntArrayToNative || context.hasUIntArrayToNative || context.hasEnumArrayToNative) appendLine("""
                
                private fun toNativeIntArray(of: IntArray?, pure: Boolean = false): Int {
                    if(of == null) return 0
                    val data = _module!!.alloc(of.size * Int.SIZE_BYTES)
                    of.forEachIndexed(Int32Array(_memory, data, of.size)::set)
                    if(pure) return data
                    return _module!!.intarray_new(data, of.size, false)
                }
            """.trimIndent())
            if (context.hasIntArrayToKotlin || context.hasUIntArrayToKotlin || context.hasEnumArrayToKotlin) appendLine("""
                
                private fun toKotlinIntArray(of: Int, free: Boolean): IntArray? {
                    if(of == 0) return null
                    val length = _module!!.intarray_length(of)
                    return IntArray(length, Int32Array(_memory, _module!!.intarray_elements(of), length)::get)
                        .also { if(free) _module!!.intarray_free(of) }
                }
            """.trimIndent())
            if (context.hasLongArrayToNative || context.hasULongArrayToNative) appendLine("""
                
                private fun toNativeLongArray(of: LongArray?, pure: Boolean = false): Int {
                    if(of == null) return 0
                    val data = _module!!.alloc(of.size * Long.SIZE_BYTES)
                    of.forEachIndexed(BigInt64Array(_memory, data, of.size)::set)
                    if(pure) return data
                    return _module!!.longarray_new(data, of.size, false)
                }
            """.trimIndent())
            if (context.hasLongArrayToKotlin || context.hasULongArrayToKotlin) appendLine("""
                
                private fun toKotlinLongArray(of: Int, free: Boolean): LongArray? {
                    if(of == 0) return null
                    val length = _module!!.longarray_length(of)
                    return LongArray(length, BigInt64Array(_memory, _module!!.longarray_elements(of), length)::get)
                        .also { if(free) _module!!.longarray_free(of) }
                }
            """.trimIndent())
            if (context.hasFloatArrayToNative) appendLine("""
                
                private fun toNativeFloatArray(of: FloatArray?, pure: Boolean = false): Int {
                    if(of == null) return 0
                    val data = _module!!.alloc(of.size * Float.SIZE_BYTES)
                    of.forEachIndexed(Float32Array(_memory, data, of.size)::set)
                    if(pure) return data
                    return _module!!.floatarray_new(data, of.size, false)
                }
            """.trimIndent())
            if (context.hasFloatArrayToKotlin) appendLine("""
                
                private fun toKotlinFloatArray(of: Int, free: Boolean): FloatArray? {
                    if(of == 0) return null
                    val length = _module!!.floatarray_length(of)
                    return FloatArray(length, Float32Array(_memory, _module!!.floatarray_elements(of), length)::get)
                        .also { if(free) _module!!.floatarray_free(of) }
                }
            """.trimIndent())
            if (context.hasDoubleArrayToNative) appendLine("""
                
                private fun toNativeDoubleArray(of: DoubleArray?, pure: Boolean = false): Int {
                    if(of == null) return 0
                    val data = _module!!.alloc(of.size * Double.SIZE_BYTES)
                    of.forEachIndexed(Float64Array(_memory, data, of.size)::set)
                    if(pure) return data
                    return _module!!.doublearray_new(data, of.size, false)
                }
            """.trimIndent())
            if (context.hasDoubleArrayToKotlin) appendLine("""
                
                private fun toKotlinDoubleArray(of: Int, free: Boolean): DoubleArray? {
                    if(of == 0) return null
                    val length = _module!!.doublearray_length(of)
                    return DoubleArray(length, Float64Array(_memory, _module!!.doublearray_elements(of), length)::get)
                        .also { if(free) _module!!.doublearray_free(of) }
                }
            """.trimIndent())
        }

        // Typed arrays
        if(context.hasObjectArrays || context.hasPrimitiveNullableArray || context.hasEnumNullableArray) {
            printLabel("Typed arrays")
            buildList {
                context.dictionaries.mapTo(this) { dictionary ->
                    Triple(dictionary.kname,
                        dictionary in context.usedObjectArrayToNative,
                        dictionary in context.usedObjectArrayToKotlin)
                }
                context.interfaces.mapTo(this) { inter ->
                    Triple(inter.kname,
                        inter in context.usedObjectArrayToNative,
                        inter in context.usedObjectArrayToKotlin)
                }
                add(Triple("String", context.hasStringArrayToNative, context.hasStringArrayToKotlin))
                add(Triple("Char", context.hasCharNullableArrayToNative, context.hasCharNullableArrayToKotlin))
                add(Triple("Boolean", context.hasBooleanNullableArrayToNative, context.hasBooleanNullableArrayToKotlin))
                add(Triple("Byte",
                    context.hasByteNullableArrayToNative || context.hasUByteNullableArrayToNative,
                    context.hasByteNullableArrayToKotlin || context.hasUByteNullableArrayToKotlin))
                add(Triple("Short",
                    context.hasShortNullableArrayToNative || context.hasUShortNullableArrayToNative,
                    context.hasShortNullableArrayToKotlin || context.hasUShortNullableArrayToKotlin))
                add(Triple("Int",
                    context.hasIntNullableArrayToNative || context.hasUIntNullableArrayToNative || context.hasEnumNullableArrayToNative,
                    context.hasIntNullableArrayToKotlin || context.hasUIntNullableArrayToKotlin || context.hasEnumNullableArrayToKotlin))
                add(Triple("Long",
                    context.hasLongNullableArrayToNative || context.hasULongNullableArrayToNative,
                    context.hasLongNullableArrayToKotlin || context.hasULongNullableArrayToKotlin))
                add(Triple("Float", context.hasFloatNullableArrayToNative, context.hasFloatNullableArrayToKotlin))
                add(Triple("Double", context.hasDoubleNullableArrayToNative, context.hasDoubleNullableArrayToKotlin))
            }.forEach { [name, hasToNativeCast, hasToKotlinCast] ->
                val lower = name.lowercase()

                if (hasToNativeCast) appendLine("""
                    
                    private fun toNativeArrayOf${name}(of: Array<$name?>?, nullableElements: Boolean): Int {
                        if(of == null) return 0
                        val arr = _module!!.array_${lower}_new(of.size, nullableElements)
                        of.forEach { _module!!.array_${lower}_push(arr, toNative$name(it), nullableElements) }
                        return arr
                    }
                    
                    @Suppress("unchecked_cast", "unused") private fun toNativeArrayOf${name}(of: Array<$name>?): Int =
                        toNativeArrayOf${name}(of as Array<${name}?>?, false)
                """.trimIndent())
                if (hasToKotlinCast) appendLine("""
                    
                    private fun toKotlinArrayOf${name}(of: Int, free: Boolean, nullableElements: Boolean): Array<$name?>? {
                        if(of == 0) return null
                        return Array(_module!!.array_${lower}_length(of, nullableElements)) {
                            toKotlin$name(_module!!.array_${lower}_get(of, it, nullableElements), false)
                        }.also { if(free) _module!!.array_${lower}_free(of, nullableElements) }
                    }
                    
                    @Suppress("unchecked_cast", "unused") private fun toKotlinArrayOf${name}(of: Int, free: Boolean): Array<$name>? =
                        toKotlinArrayOf${name}(of, free, false) as Array<${name}>?
                """.trimIndent())
            }
        }
    }

    private fun StringBuilder.printCallbacks() {
        if(!context.hasCallback)
            return
        printLabel("Callbacks")

        data class CallbackDesc(
            val callback: ResolvedIdlCallbackFunction,
            val name: String,
            val args: String,
            val castedArgs: String,
            val argTypes: String,
            val descriptor: String,
            val hasToNative: Boolean,
            val hasToKotlin: Boolean
        )

        val callbackDescriptions = context.castedCallbacks.map { callback ->
            CallbackDesc(
                callback = callback,
                name = callback.kname,
                args = buildList {
                    add("_self: Int")
                    callback.args.mapTo(this) {
                        "${it.kname}: ${it.type.toKtJsType()}"
                    }
                }.joinToString(),
                castedArgs = callback.args.joinToString {
                    castToKotlin(it.type, it.kname, free = true)
                },
                argTypes = buildList {
                    add("Int")
                    callback.args.mapTo(this) { it.type.toKtJsType() }
                }.joinToString(),
                descriptor = buildString {
                    append(callback.type.toInternalDesc())
                    append("i")
                    callback.args.joinTo(this, separator = "") { it.type.toInternalDesc() }
                },
                hasToNative = callback in context.toNativeDeclaration,
                hasToKotlin = callback in context.toKotlinDeclaration
            )
        }

        if(context.language != Language.RUST) {
            appendLine("""
                
                private fun _initializeCallbacks() {
                    _equals = _module!!.addFunction(_create_equals { self: Int, second: Int ->
                        (toKotlinCallback<Any>(self) == toKotlinCallback(second)).toInt()
                    }, "iii")
                    _free = _module!!.addFunction(_create_free { self: Int ->
                        _callbacks -= self
                    }, "vi")
            """.trimIndent())
            callbackDescriptions
                .filter { it.hasToNative }
                .forEach {
                    val name = it.name
                    appendLine("""
                        _invoke$name = _module!!.addFunction(_create$name { ${it.args} ->
                            ${castToNative(it.callback.type, "toKotlinCallback<$name>(_self)(${it.castedArgs})")}
                        }, "${it.descriptor}")
                    """.replaceIndent("\t"))
                }
            append("\n}\n")
        }

        append("""
            
            private val _callbacks = hashMapOf<Int, Any>()
            private var _counter = Int.MIN_VALUE
            
            @Suppress("unchecked_cast")
            private fun <T: Any> toKotlinCallback(id: Int): T =
                _callbacks[id] as T
                
            private fun _saveCallback(obj: Any): Int {
                do {
                    if(_counter == Int.MAX_VALUE)
                        _counter = Int.MIN_VALUE
                    _counter++
                } while (_counter in _callbacks)
                _callbacks[_counter] = obj
                return _counter
            }
            
        """.trimIndent())

        when (context.language) {
            Language.RUST -> appendLine("""
                
                private val _equals = { self: Int, second: Int ->
                    toKotlinCallback<Any>(self) == toKotlinCallback(second)
                }
                
                private val _free = { self: Int ->
                    _callbacks -= self
                }
            """.trimIndent())
            else -> appendLine("""

                private fun _create_equals(@Suppress("unused") callback: (Int, Int) -> Int): JsAny = js("callback")
                private var _equals = 0

                private fun _create_free(@Suppress("unused") callback: (Int) -> Unit): JsAny = js("callback")
                private var _free = 0
            """.trimIndent())
        }

        callbackDescriptions.forEach {
            val name = it.name
            val lower = name.lowercase()

            if(it.hasToNative) {
                when (context.language) {
                    Language.RUST -> appendLine("""
                        
                        private val _invoke$name = { ${it.args} ->
                            ${castToNative(it.callback.type, "toKotlinCallback<$name>(_self)(${it.castedArgs})")}
                        }
                    """.trimIndent())
                    else -> {
                        appendLine("""
                            
                            private fun _create$name(@Suppress("unused") callback: (${it.argTypes}) -> ${it.callback.type.toKtJsType()}): JsAny = js("callback")
                            private var _invoke$name = 0
                        """.trimIndent())
                    }
                }
                appendLine("""
                    
                    private fun toNative$name(of: $name?): Int {
                        if(of == null) return 0
                        return _module!!.${lower}_new(_saveCallback(of), of.hashCode(), _invoke$name, _equals, _free)
                    }
                """.trimIndent())
            }
            if(it.hasToKotlin) {
                appendLine("""
                    
                    private fun toKotlin$name(of: Int, free: Boolean): $name? {
                        if(of == 0) return null
                        return toKotlinCallback<$name>(_module!!.${lower}_id(of))
                            .also { if(free) _module!!.${lower}_free(of) }
                    }
                """.trimIndent())
            }
        }
    }

    private fun StringBuilder.printModuleApi() {
        printLabel("Module API")

        val prefix = if(context.language == Language.RUST) "" else "_"
        fun jsMangle(key: String) = prefix + context.jsMangle[key]

        when (context.language) {
            Language.RUST -> {
                appendLine("""
                    
                    private external interface InitOutput: JsAny {
                        val memory: WebAssemblyMemory
                    }
                    
                    @JsModule("$fileName") ${if(isWasm) "" else "@JsNonModule"}
                    private external object RustLib: JsAny {
                        fun initSync(module: JsAny): InitOutput
                        fun unloadSync()
                """.trimIndent())
            }
            else -> appendLine("""
                
                @JsModule("$fileName") ${if (isWasm) "" else "@JsNonModule"}
                private external object EmscriptenLib: JsAny {
                    fun default(): Promise<EmscriptenModule>
                }
                
                private external interface EmscriptenModule: JsAny {
                    val wasmMemory: WebAssemblyMemory
                    fun addFunction(func: JsAny, signature: String): Int
            """.trimIndent())
        }

        if(context.needsAllocFunctions) append("""
            
            @JsName("${jsMangle("alloc")}") fun alloc(size: Int): Int
            @JsName("${jsMangle("dealloc")}") fun dealloc(ptr: Int, size: Int)
        """.replaceIndent("\t"))

        // Boxed primitives
        listOf(
            Triple("Char" to "char", context.hasCharNullableToNative, context.hasCharNullableToKotlin),
            Triple("Int" to "boolean", context.hasBooleanNullableToNative, context.hasBooleanNullableToKotlin),
            Triple("Byte" to "byte",
                context.hasByteNullableToNative || context.hasUByteNullableToNative,
                context.hasByteNullableToKotlin || context.hasUByteNullableToKotlin),
            Triple("Short" to "short",
                context.hasShortNullableToNative || context.hasUShortNullableToNative,
                context.hasShortNullableToKotlin || context.hasUShortNullableToKotlin),
            Triple("Int" to "int",
                context.hasIntNullableToNative || context.hasUIntNullableToNative || context.hasEnumNullableToNative,
                context.hasIntNullableToKotlin || context.hasUIntNullableToKotlin || context.hasEnumNullableToKotlin),
            Triple("Long" to "long",
                context.hasLongNullableToNative || context.hasULongNullableToNative,
                context.hasLongNullableToKotlin || context.hasULongNullableToKotlin),
            Triple("Float" to "float", context.hasFloatNullableToNative, context.hasFloatNullableToKotlin),
            Triple("Double" to "double", context.hasDoubleNullableToNative, context.hasDoubleNullableToKotlin)
        ).forEach { [names, hasToNativeCast, hasToKotlinCast] ->
            val [type, name] = names

            if(hasToNativeCast) append("""
                
                @JsName("${jsMangle("${name}_new")}") fun ${name}_new(value: $type): Int
            """.replaceIndent("\t"))
            if(hasToKotlinCast) append("""
                
                @JsName("${jsMangle("${name}_get")}") fun ${name}_get(self: Int, free: Boolean): $type
            """.replaceIndent("\t"))
        }

        // String
        if(context.hasString) {
            if(context.hasStringToNative) append("""
                
                @JsName("${jsMangle("string_new")}") fun string_new(data: Int, size: Int, makeCopy: Boolean): Int
            """.replaceIndent("\t"))
            if(context.hasStringToKotlin) append("""
                
                @JsName("${jsMangle("string_data")}") fun string_data(self: Int): Int
                @JsName("${jsMangle("string_size")}") fun string_size(self: Int): Int
                @JsName("${jsMangle("string_free")}") fun string_free(self: Int)
            """.replaceIndent("\t"))
        }

        // Primitive arrays
        buildList {
            add(Triple("char",
                context.hasCharArrayToNative,
                context.hasCharArrayToKotlin))
            add(Triple("boolean",
                context.hasBooleanArrayToNative,
                context.hasBooleanArrayToKotlin))
            add(Triple("byte",
                context.hasByteArrayToNative || context.hasUByteArrayToNative || context.hasCriticalString || context.hasCriticalStringOpt,
                context.hasByteArrayToKotlin || context.hasUByteArrayToKotlin))
            add(Triple("short",
                context.hasShortArrayToNative || context.hasUShortArrayToNative,
                context.hasShortArrayToKotlin || context.hasUShortArrayToKotlin))
            add(Triple("int",
                context.hasIntArrayToNative || context.hasUIntArrayToNative || context.hasEnumArrayToNative,
                context.hasIntArrayToKotlin || context.hasUIntArrayToKotlin || context.hasEnumArrayToKotlin))
            add(Triple("long",
                context.hasLongArrayToNative || context.hasULongArrayToNative,
                context.hasLongArrayToKotlin || context.hasULongArrayToKotlin))
            add(Triple("float", context.hasFloatArrayToNative, context.hasFloatArrayToKotlin))
            add(Triple("double", context.hasDoubleArrayToNative, context.hasDoubleArrayToKotlin))
        }.forEach { [name, hasToNativeCast, hasToKotlinCast] ->
            val name = "${name}array"
            if(hasToNativeCast) append("""
                
                @JsName("${jsMangle("${name}_new")}") fun ${name}_new(elements: Int, length: Int, makeCopy: Boolean): Int
            """.replaceIndent("\t"))
            if(hasToKotlinCast) append("""
                
                @JsName("${jsMangle("${name}_elements")}") fun ${name}_elements(self: Int): Int
                @JsName("${jsMangle("${name}_length")}") fun ${name}_length(self: Int): Int
                @JsName("${jsMangle("${name}_free")}") fun ${name}_free(self: Int)
            """.replaceIndent("\t"))
        }

        // Types arrays
        buildList {
            context.dictionaries.mapTo(this) { dictionary ->
                Triple(dictionary.name.camelCase().lowercase(),
                    dictionary in context.usedObjectArrayToNative,
                    dictionary in context.usedObjectArrayToKotlin)
            }
            context.interfaces.mapTo(this) { inter ->
                Triple(inter.name.camelCase().lowercase(),
                    inter in context.usedObjectArrayToNative,
                    inter in context.usedObjectArrayToKotlin)
            }
            add(Triple("string", context.hasStringArrayToNative, context.hasStringArrayToKotlin))
            add(Triple("char", context.hasCharNullableArrayToNative, context.hasCharNullableArrayToKotlin))
            add(Triple("boolean", context.hasBooleanNullableArrayToNative, context.hasBooleanNullableArrayToKotlin))
            add(Triple("byte",
                context.hasByteNullableArrayToNative || context.hasUByteNullableArrayToNative,
                context.hasByteNullableArrayToKotlin || context.hasUByteNullableArrayToKotlin))
            add(Triple("short",
                context.hasShortNullableArrayToNative || context.hasUShortNullableArrayToNative,
                context.hasShortNullableArrayToKotlin || context.hasUShortNullableArrayToKotlin))
            add(Triple("int",
                context.hasIntNullableArrayToNative || context.hasUIntNullableArrayToNative || context.hasEnumNullableArrayToNative,
                context.hasIntNullableArrayToKotlin || context.hasUIntNullableArrayToKotlin || context.hasEnumNullableArrayToKotlin))
            add(Triple("long",
                context.hasLongNullableArrayToNative || context.hasULongNullableArrayToNative,
                context.hasLongNullableArrayToKotlin || context.hasULongNullableArrayToKotlin))
            add(Triple("float", context.hasFloatNullableArrayToNative, context.hasFloatNullableArrayToKotlin))
            add(Triple("double", context.hasDoubleNullableArrayToNative, context.hasDoubleNullableArrayToKotlin))
        }.forEach { [name, hasToNativeCast, hasToKotlinCast] ->
            if(hasToNativeCast) append("""
                
                @JsName("${jsMangle("array_${name}_new")}") fun array_${name}_new(capacity: Int, nullable_elements: Boolean): Int
                @JsName("${jsMangle("array_${name}_push")}") fun array_${name}_push(arr: Int, element: Int, nullable_elements: Boolean)
            """.replaceIndent("\t"))
            if(hasToKotlinCast) append("""
                
                @JsName("${jsMangle("array_${name}_length")}") fun array_${name}_length(arr: Int, nullable_elements: Boolean): Int
                @JsName("${jsMangle("array_${name}_get")}") fun array_${name}_get(arr: Int, index: Int, nullable_elements: Boolean): Int
                @JsName("${jsMangle("array_${name}_free")}") fun array_${name}_free(self: Int, nullable_elements: Boolean)
            """.replaceIndent("\t"))
        }

        // Dictionaries
        context.castedDictionaries.forEach { dictionary ->
            val fields = context.allFields[dictionary]!!
            val args = fields.joinToString { "${it.kname}: ${it.type.toKtJsType()}" }

            if(dictionary in context.toNativeDeclaration) append("""
                
                @JsName("${jsMangle(dictionary.subCFunc("new"))}") fun ${dictionary.subCFunc("new")}($args): Int
            """.replaceIndent("\t"))
            if(dictionary in context.toKotlinDeclaration) {
                append("""
                    
                    @JsName("${jsMangle(dictionary.subCFunc("free"))}") fun ${dictionary.subCFunc("free")}(self: Int)
                """.replaceIndent("\t"))
                fields.forEach {
                    val name = dictionary.subFieldCFunc(it)
                    append("\n\t@JsName(\"${jsMangle(name)}\") fun $name(self: Int): ${it.type.toKtJsType()}")
                }
            }
        }

        // Callbacks
        context.castedCallbacks.forEach { callback ->
            val name = callback.name.camelCase().lowercase()
            val useFuncDesc = context.language == Language.RUST

            val invoke = if(useFuncDesc) buildString {
                buildList {
                    add("Int")
                    callback.args.mapTo(this) { it.type.toKtJsType() }
                }.joinTo(this, prefix = "(", postfix = ") -> ")
                append(callback.type.toKtJsType())
            } else "Int"
            val equals = if(useFuncDesc) "(Int, Int) -> Boolean" else "Int"
            val free = if(useFuncDesc) "(Int) -> Unit" else "Int"

            if(callback in context.toNativeDeclaration) {
                append("""
                    
                    @JsName("${jsMangle("${name}_new")}") fun ${name}_new(id: Int, hash_code: Int, invoke: $invoke, equals: $equals, free: $free): Int
                """.replaceIndent("\t"))
            }
            if(callback in context.toKotlinDeclaration) {
                append("""
                    @JsName("${jsMangle("${name}_id")}") fun ${name}_id(self: Int): Int
                    @JsName("${jsMangle("${name}_free")}") fun ${name}_free(self: Int): Int
                """.replaceIndent("\t"))
            }
        }

        // Operations
        context.allOperations.forEach { operation ->
            val name = operation.cname
            val type = when {
                operation.isInterfaceOperationAddress() -> ": Int"
                !operation.type.isVoid() -> ": ${operation.type.toKtJsType()}"
                else -> ""
            }
            val critical = operation.isCritical()
            val args = operation.args.joinToString {
                when {
                    critical && it.type.isString() -> "${it.kname}: ${it.type.toKtJsType()}, _${it.kname}_size: Int"
                    critical && it.type.isArray() -> "${it.kname}: ${it.type.toKtJsType()}, _${it.kname}_length: Int"
                    else -> "${it.kname}: ${it.type.toKtJsType()}"
                }
            }
            append("\n\t@JsName(\"${jsMangle(name)}\") fun $name($args)$type")
        }
        append("\n}\n")
    }

    private fun StringBuilder.printDictionaryCasts() {
        if(!context.hasDictionary)
            return
        printLabel("Dictionaries")

        context.castedDictionaries.forEach { dictionary ->
            val name = dictionary.kname
            val fields = context.allFields[dictionary]!!

            if(dictionary in context.toNativeDeclaration) {
                append("""
                    
                    private fun toNative$name(of: $name?) = of?.run {
                        _module!!.${dictionary.subCFunc("new")}(
                """.trimIndent())
                fields.forEachIndexed { i, it ->
                    append("\n\t\t")
                    append(castToNative(it.type, it.kname)).append(",")
                    if(i == fields.lastIndex)
                        append("\n\t")
                }
                append(")\n} ?: 0\n")
            }
            if(dictionary in context.toKotlinDeclaration) {
                append("""
                    
                    private fun toKotlin$name(of: Int, free: Boolean): $name? {
                        if(of == 0) return null
                        return $name(
                """.trimIndent())
                fields.forEachIndexed { i, it ->
                    append("\n\t\t")
                    val free = it.type.isEnumArray() && !context.language.supportsEnumIntArray
                    append(castToKotlin(it.type, "_module!!.${dictionary.subFieldCFunc(it)}(of)", free = free)).append(",")
                    if(i == fields.lastIndex)
                        append("\n\t")
                }
                append(").also { if(free) _module!!.${dictionary.subCFunc("free")}(of) }\n}\n")
            }
        }
    }

    private fun StringBuilder.printFunctions() {
        if(context.allOperations.isEmpty())
            return
        printLabel("Functions")

        context.allOperations.forEach { function ->
            val critical = function.isCritical()
            val isInterface = function.isInterfaceOperation()

            val args = function.args.joinToString {
                val value = if(!expectActual) it.getDefaultValue() else ""
                "${it.kname}: ${it.type.toKotlinType(rawInterfaceAsInt = true)}$value"
            }

            val type = when {
                function.isInterfaceOperationAddress() -> ": Int"
                function.type.isVoid() -> ""
                else -> ": ${function.type.toKotlinType(rawInterfaceAsInt = true)}"
            }

            val castedArgs = function.args.joinToString {
                val name = it.kname
                when {
                    critical && it.type.isString() ->
                        if(it.type.isNullable) "_${name}_native, _${name}_bytes?.size ?: -1"
                        else "_${name}_native, _${name}_bytes.size"
                    critical && it.type.isArray() ->
                        if(it.type.isNullable) "_${name}_native, $name?.size ?: -1"
                        else "_${name}_native, $name.size"
                    else -> castToNative(it.type, name)
                }
            }

            val call = "_module!!.${function.cname}($castedArgs)"

            val casts = arrayListOf<String>()
            val releases = arrayListOf<String>()

            if(critical) {
                function.args.forEach {
                    val name = it.kname
                    val native = "_${name}_native"
                    when {
                        it.type.isString() -> {
                            casts += if (it.type.isNullable) """
                                
                                val _${name}_bytes = $name?.encodeToByteArray()
                                val $native = toNativeByteArray(_${name}_bytes, pure = true)
                            """.replaceIndent("\t")
                            else """
                                
                                val _${name}_bytes = $name.encodeToByteArray()
                                val $native = toNativeByteArray(_${name}_bytes, pure = true)
                            """.replaceIndent("\t")
                            releases += "\n\t${if(it.type.isNullable) "if(_${it.kname}_bytes != null) " else "" }" +
                                "_module!!.dealloc(_${it.kname}_native, _${it.kname}_bytes.size)"
                        }
                        it.type.isArray() ->
                        casts += "\n\tval $native = ${castToNative(it.type, name, pureArrayData = true)}"
                    }
                    if(it.type.isArray()) {
                        val type = it.type.arrayTypeOrNull()!!
                        val typeSize = when {
                            type.isChar() || type.isShort() || type.isUShort() -> 2
                            type.isBoolean() || type.isByte() || type.isUByte() -> 1
                            type.isInt() || type.isUInt() || type.isFloat() || type.isEnum() || type.isInterface() -> 4
                            type.isLong() || type.isULong() || type.isDouble() -> 8
                            else -> throw UnsupportedOperationException(type.declaration.toString())
                        }
                        releases += "\n\t${if(it.type.isNullable) "if(${it.kname} != null) " else "" }" +
                            "_module!!.dealloc(_${it.kname}_native, ${it.kname}.size * $typeSize)"
                    }
                }
            }

            // === Print ===

            append('\n')
            if(function.isInternal() && !isInterface)
                append("internal ")
            if(expectActual && !isInterface)
                append("actual ")
            if(isInterface)
                append("private ")

            append("fun ${function.kname}(${args})$type ")
            append(if(casts.isNotEmpty() || function.type.isVoid()) "{" else "=")
            casts.forEach { append(it) }

            if(function.type.isVoid()) {
                append("\n\t")
                append(call)
                releases.forEach { append(it) }
                append("\n}\n")
            } else {
                append(if(releases.isNotEmpty()) "\n\tval result = " else "\n\t")
                append(castToKotlin(function.type, call, free = true))

                releases.forEach { append(it) }

                append(if(releases.isNotEmpty()) "\n\treturn result\n}\n" else "\n")
            }
        }
    }

    private fun StringBuilder.printInterfaces() {
        if(context.castedInterfaces.isEmpty())
            return
        printLabel("Interfaces")

        context.interfaces.forEach { inter ->
            val name = inter.kname

            if(inter in context.toNativeDeclaration) appendLine("""
                
                private fun toNative$name(obj: $name?): Int {
                    if(obj == null) return 0
                	return _interface${name}Clone(obj._ptr)
                }
            """.trimIndent())
            if(inter in context.toKotlinDeclaration) appendLine("""
                
                private fun toKotlin$name(ptr: Int, free: Boolean): $name? {
                    if(ptr == 0) return null
                	return $name(_module!!, _interface${name}Clone(ptr))
                        .also { if(free) _module!!._interface_${name.lowercase()}_free(ptr) }
                }
            """.trimIndent())

            append("""
                
                ${inter.internalModifier()}${actual}class $name internal constructor(m: JsAny, val _intHandle: Int): NativeKtRcObject(_intHandle.toLong(), { _interface${name}Free(it.toInt()) }) {
                    private val _thisJsReference = this.toJsReference()
                    private val _releaserJsReference = releaser.toJsReference()
                    
                    val _ptr: Int
                        get() {
                            check(!isClosed) { "Object is already closed" }
                            return _intHandle
                        }
    
                    init {
                        _registryRegister(_finalizationRegistry, _thisJsReference, _releaserJsReference, _thisJsReference)
                    }
                    
                    ${actual}override fun close() {
                        _registryUnregister(_finalizationRegistry, _thisJsReference)
                        super.close()
                    }
                    
                    override fun _address(): Long = _interface${name}Address(_ptr).toLong()

            """.trimIndent())

            inter.toOperations().forEach { operation ->
                val args = operation.args.map {
                    val value = if(!expectActual) it.getDefaultValue() else ""
                    "${it.kname}: ${it.type.toKotlinType()}$value"
                }
                val argNames = operation.args.map { it.kname }
                val kname = operation.kname

                append(when {
                    operation.isInterfaceOperationConstructor() ->
                        "\n\t${operation.internalModifier()}${actual}constructor(${args.joinToString()}): this(_module!!, $kname(${argNames.joinToString()}))"

                    operation.isInterfaceOperationFn() -> {
                        val args = args.drop(1).joinToString()
                        val argNames = argNames.toMutableList()
                            .apply { set(0, "_ptr") }
                            .joinToString()
                        "\n\t${operation.internalModifier()}${actual}fun ${operation.interfaceFunctionName().camelCase()}($args) = $kname($argNames)"
                    }
                    else -> return@forEach
                })
            }
            append("\n}\n")
        }
    }

    private fun castToNative(
        type: ResolvedIdlType,
        content: String,
        pureArrayData: Boolean = false
    ): String {
        val isRust = context.language == Language.RUST
        val pure = if(pureArrayData) ", pure = true" else ""
        return when {
            type.isPrimitive(isNullable = true) ->
                "toNative${type.toKotlinType(ignoreUnsigned = true, printNullable = false)}(${castToSigned(type, content)})"
            type.isEnum() ->
                if(type.isNullable) "toNativeInt($content?.ordinal)"
                else "$content.ordinal"
            !isRust && type.isBoolean() -> "$content.toInt()"
            isRust && type.isUInt() -> "$content.toDouble()"
            type.isUByte() || type.isUShort() -> castToSigned(type, content, smallTypesAsInt = true)
            type.isPrimitive() && type.isUnsigned() -> castToNative(type.toSignedType(), castToSigned(type, content), pureArrayData)
            type.isChar() -> "$content.code"
            type.isByte() || type.isUByte() ||
                    type.isShort() || type.isUShort() ||
                    type.isUInt() -> "$content.toInt()"
            type.isULong() -> "$content.toLong()"
            type.isEnum() -> "$content.ordinal"
            type.isString() -> "toNativeString($content)"
            type.isRawInterface() -> content
            type.isCallback() || type.isDictionary() || type.isInterface() ->
                "toNative${type.declaration.kname}($content)"
            type.isArray() -> type.arrayType { arrType ->
                val nullable = if(arrType.isNullable) ", nullableElements = true" else ""
                when {
                    arrType.isPrimitive(isNullable = false) -> "toNative${arrType.toKotlinType(ignoreUnsigned = true)}Array(${castToSigned(type, content)}$pure)"
                    arrType.isEnum(isNullable = false) -> "toNativeIntArray(enumToInts($content)$pure)"
                    arrType.isPrimitive(isNullable = true) -> "toNativeArrayOf${arrType.toKotlinType(ignoreUnsigned = true, printNullable = false)}(${castToSigned(type, content)}$nullable)"
                    arrType.isEnum(isNullable = true) -> "toNativeArrayOfInt(enumToInts($content)$nullable)"
                    arrType.isString() -> "toNativeArrayOfString($content$nullable)"
                    else -> "toNativeArrayOf${arrType.declaration.kname}($content$nullable)"
                }
            }
            else -> content
        }
    }

    private fun castToKotlin(
        type: ResolvedIdlType,
        content: String,
        free: Boolean = false
    ): String {
        val isRust = context.language == Language.RUST
        val assert = if(type.isNullable) "" else "!!"
        return when {
            type.isPrimitive(isNullable = true) ->
                castToUnsigned(type, "toKotlin${type.toKotlinType(ignoreUnsigned = true, printNullable = false)}($content, free = $free)")
            type.isEnum() ->
                if(type.isNullable) "toKotlinInt($content, free = $free)?.let { ${type.declaration.kname}.entries[it] }"
                else "${type.declaration.kname}.entries[$content]"
            !isRust && type.isBoolean() -> "$content.toBoolean()"
            isRust && type.isULong() -> "$content.fromUnsignedBigInt()"
            type.isPrimitive() && type.isUnsigned() -> castToUnsigned(type, castToKotlin(type.toSignedType(), content, free))
            type.isChar() -> "$content.toChar()"
            type.isByte() -> "$content.toByte()"
            type.isUByte() -> "$content.toUByte()"
            type.isShort() -> "$content.toShort()"
            type.isUShort() -> "$content.toUShort()"
            type.isUInt() -> "$content.toUInt()"
            type.isULong() -> "$content.toULong()"
            type.isFloat() -> "$content.truncF32()"
            type.isEnum() -> "${type.declaration.name}.entries[$content]"
            type.isString() -> "toKotlinString($content, free = $free)$assert"
            type.isRawInterface() -> content
            type.isCallback() || type.isDictionary() || type.isInterface() ->
                "toKotlin${type.declaration.kname}($content, free = $free)$assert"
            type.isArray() -> type.arrayType { arrType ->
                val nullable = if(arrType.isNullable) ", nullableElements = true" else ""
                when {
                    arrType.isPrimitive(isNullable = false) -> castToUnsigned(type, "toKotlin${arrType.toKotlinType(ignoreUnsigned = true)}Array($content, free = $free)$assert")
                    arrType.isEnum(isNullable = false) -> "intsToEnum<${arrType.declaration.name}>(toKotlinIntArray($content, free = $free))$assert"
                    arrType.isPrimitive(isNullable = true) -> castToUnsigned(type, "toKotlinArrayOf${arrType.toKotlinType(ignoreUnsigned = true, printNullable = false)}($content, free = $free$nullable)$assert")
                    arrType.isEnum(isNullable = true) -> "intsToEnum<${arrType.declaration.name}>(toKotlinArrayOfInt($content, free = $free$nullable))$assert"
                    arrType.isString() -> "toKotlinArrayOfString($content, free = $free$nullable)$assert"
                    else -> "toKotlinArrayOf${arrType.declaration.kname}($content, free = $free$nullable)$assert"
                }
            }
            else -> content
        }
    }

    private fun ResolvedIdlType.toKtJsType(): String {
        val isRust = context.language == Language.RUST
        return when {
            (isPrimitive() || isEnum()) && isNullable -> "Int"
            isRust && isUInt() -> "Double"
            isRust && isBoolean() -> "Boolean"
            isVoid() -> "Unit"
            isFloat() -> "Float"
            isDouble() -> "Double"
            isLong() || isULong() -> "Long"
            else -> "Int"
        }
    }

    private fun ResolvedIdlType.toInternalDesc(): String = when {
        isVoid() -> "v"
        (isPrimitive() || isEnum()) && isNullable -> "i"
        isFloat() -> "f"
        isDouble() -> "d"
        isLong() || isULong() -> "j"
        isEnum() || isChar() || isBoolean() ||
                isByte() || isUByte() ||
                isShort() || isUShort() ||
                isInt() || isUInt() -> "i"
        else -> "p"
    }
}