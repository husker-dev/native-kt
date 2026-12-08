package com.huskerdev.nativekt.printers.kotlin.jvm

import com.huskerdev.nativekt.*
import com.huskerdev.nativekt.printers.kotlin.*
import com.huskerdev.nativekt.utils.*
import com.huskerdev.webidl.*
import com.huskerdev.webidl.resolver.ResolvedIdlType

class KotlinJvmJniPrinter(
    val context: NativeModuleContext,
    builder: StringBuilder,
    name: String,
    parentClass: String? = null,
    val isAndroid: Boolean,
    indent: String = ""
) {
    private val isAndroidCriticalEnabled = isAndroid && context.module.android.useCriticalNative

    private val indent1 = indent + "\t"
    private val indent2 = indent1 + "\t"

    init {
        builder.apply {
            val private = if(!isAndroid) "private " else ""
            val parentClassName = if(parentClass != null) ": $parentClass" else ""

            append("$indent${private}class $name(libraryPath: String)$parentClassName {")

            append("\n${indent1}companion object {")
            printFunctions()
            val utils = printUtilFunctions()
            append("\n${indent1}}")

            printInit(utils)
            printFunctionLinks()

            if(!isAndroid) builder.append("""
                
                override fun _address(name: String): Long =
                    NativeKtUtils.findAddress(name)
            """.replaceIndent(indent1))

            builder.append("""
                
                ${if(parentClass != null) "override " else ""}fun _close() =
                    __unregister()
            """.replaceIndent(indent1))

            builder.append("\n${indent}}")
        }
    }

    private fun StringBuilder.printInit(utils: List<String>) {
        val methodNames = """
            val methods = this::class.java.declaredMethods
                .mapNotNull { method ->
                    method.getAnnotation(Marker::class.java)
                        ?.id?.let { it to method }
                }
                .sortedBy { it.first }
                .map { it.second }
        """.replaceIndent(indent2)

        val classes = (context.castedDictionaries + context.castedInterfaces)
            .filter { it in context.toKotlinDeclaration }
            .map { "${it.kname}::class.java" }
            .chunked(3)
            .joinListToString(prefix = "${indent2}val classes = listOf<Class<*>>(", postfix = ")", baseIndent = indent2) {
                it.joinToString()
            }

        val props = linkedMapOf(
            "class" to """this::class.java.canonicalName!!.replace(".", "/")""",
            "names" to """methods.joinToString(",") { it.name }""",
            "signatures" to """methods.joinToString(",") { JniUtils.getSignature(it) }""",
        )
        if(isAndroid) {
            props["critical"] = if (isAndroidCriticalEnabled)
                "if(android.os.Build.VERSION.SDK_INT >= 26) \"1\" else \"0\""
            else "\"0\""
        }

        // Instance methods
        append("\n${indent1}init {\n$methodNames\n$classes\n")
        props.forEach { (key, value) ->
            append("\n${indent2}System.setProperty(\"nativekt.${context.moduleName}.$key\", $value)")
        }
        append("\n${indent2}System.${if(isAndroid) "loadLibrary" else "load"}(libraryPath)")
        props.forEach { [key, _] ->
            append("\n${indent2}System.clearProperty(\"nativekt.${context.moduleName}.$key\")")
        }

        append("\n${indent2}__register(methods.toTypedArray(), classes.toTypedArray())")

        // Keep utils
        if(utils.isNotEmpty()) {
            utils.map { "::$it" }
                .chunked(4)
                .joinListTo(this, prefix = "\n${indent2}keep(", postfix = ")", baseIndent = indent2) {
                    it.joinToString()
                }
        }

        // End
        append("\n${indent1}}")
    }

    private fun StringBuilder.printFunctionLinks() {
        if(context.allOperations.isEmpty())
            return

        context.allOperations.forEach { function ->
            val isAndroidCriticalNative = isAndroidCriticalEnabled && function.isCritical() && function.isAndroidCriticalCapable()
            val type = when {
                isAndroidCriticalNative && function.type.isInterface() -> ": Long"
                !function.type.isVoid() -> ": ${function.type.toKotlinType()}"
                else -> ""
            }

            val args = function.args.joinToString {
                when {
                    isAndroidCriticalNative && it.type.isInterface() -> "${it.kname}: Long"
                    else -> "${it.kname}: ${it.type.toKotlinType()}"
                }
            }

            val casts = arrayListOf<String>()
            val castedArgs = function.args.joinToString {
                when {
                    it.type.isString() -> {
                        if(it.type.isNullable) {
                            casts += "val _${it.kname}_bytes = ${it.kname}?.encodeToByteArray()"
                            "_${it.kname}_bytes, _${it.kname}_bytes?.size ?: -1"
                        } else {
                            casts += "val _${it.kname}_bytes = ${it.kname}.encodeToByteArray()"
                            "_${it.kname}_bytes, _${it.kname}_bytes.size"
                        }
                    }
                    it.type.isPrimitiveArray() || it.type.isEnumArray() ->
                        if(it.type.isNullable) "${castToNative(it.type, it.kname)}, ${it.kname}?.size ?: -1"
                        else "${castToNative(it.type, it.kname)}, ${it.kname}.size"
                    else -> castToNative(it.type, it.kname)
                }
            }

            val override = if(isAndroid) "" else "override "

            val call = castToKotlin(function.type, "_${function.kname}($castedArgs)")

            append("\n$indent1${override}fun ${function.kname}($args)$type")

            if(casts.isNotEmpty()) {
                append(" {")
                casts.forEach { append("\n$indent2$it") }
                append("\n$indent2")
                if(!function.type.isVoid()) append("return ")
                append(call)
                append("\n$indent1}")
            } else append(" = $call")
        }
        append("\n")
    }

    private fun StringBuilder.printFunctions() {
        if(context.allOperations.isEmpty())
            return

        context.allOperations.forEachIndexed { i, function ->
            val isAndroidFastNative = isAndroidCriticalEnabled && function.isCritical() && !function.isAndroidCriticalCapable()
            val isAndroidCriticalNative = isAndroidCriticalEnabled && function.isCritical() && function.isAndroidCriticalCapable()

            val type = when {
                isAndroidCriticalNative && function.type.isInterface() -> ": Long"
                !function.type.isVoid() -> ": ${function.type.toJniKotlinType()}"
                else -> ""
            }

            val args = function.args.joinToString {
                when {
                    isAndroidCriticalNative && it.type.isInterface() -> "${it.kname}: Long"
                    it.type.isString() -> "${it.kname}: ${it.type.toJniKotlinType()}, _${it.kname}_size: Int"
                    it.type.isPrimitiveArray() || it.type.isEnumArray() ->
                        "${it.kname}: ${it.type.toJniKotlinType()}, _${it.kname}_length: Int"
                    else -> "${it.kname}: ${it.type.toJniKotlinType()}"
                }
            }

            val androidCritical = when {
                isAndroidFastNative -> "@FastNative "
                isAndroidCriticalNative -> "@CriticalNative "
                else -> ""
            }
            val modifiers = "@JvmStatic ${androidCritical}external"

            append("\n${indent2}@Marker($i) $modifiers fun _${function.kname}($args)$type")
        }
    }

    private fun StringBuilder.printUtilFunctions(): List<String> {
        // Util functions
        var i = context.allOperations.size
        val staticFunctions = arrayListOf<String>()

        // Register function
        staticFunctions += "__register"
        append("\n$indent2@Marker(${i++}) @JvmStatic external fun __register(methods: Array<java.lang.reflect.Method>, classes: Array<Class<*>>)")

        // Unregister function
        staticFunctions += "__unregister"
        append("\n$indent2@Marker(${i++}) @JvmStatic external fun __unregister()")

        // Dictionaries
        context.castedDictionaries.forEach { dictionary ->
            val fields = context.allFields[dictionary]!!
            val name = dictionary.kname
            val lower = dictionary.name.camelCase().lowercase()

            if(dictionary in context.toKotlinDeclaration) {
                val args = fields.joinToString {
                    "${it.kname}: ${it.type.toJniKotlinType()}"
                }
                val argNames = fields.joinToString {
                    castToKotlin(it.type, it.kname)
                }
                append("\n$indent2@Marker(${i++}) @JvmStatic fun _constructor_$lower($args) = ${dictionary.kname}($argNames)")
                staticFunctions += "_constructor_$lower"
            }
            if(dictionary in context.toNativeDeclaration) {
                fields.forEach {
                    val fieldLower = it.name.camelCase().lowercase()
                    append("\n$indent2@Marker(${i++}) @JvmStatic fun _field_${lower}_$fieldLower(of: $name) = ${castToNative(it.type, "of.${it.kname}")}")
                    staticFunctions += "_field_${lower}_$fieldLower"
                }
            }
        }

        // Interfaces
        if(context.hasInterface) {
            if(context.hasInterfaceToNative) {
                append("\n$indent2@Marker(${i++}) @JvmStatic fun _interface_ptr(of: NativeKtRcObject) = of.rcPtr")
                staticFunctions += "_interface_ptr"
            }
            context.castedInterfaces.forEach { inter ->
                if(inter in context.toNativeDeclaration) {
                    append("\n$indent2@Marker(${i++}) @JvmStatic fun _constructor_${inter.name.camelCase().lowercase()}(ptr: Long) = ${inter.kname}(Unit, ptr)")
                    staticFunctions += "_constructor_${inter.name.camelCase().lowercase()}"
                }
            }
        }

        // Callbacks
        if(context.hasCallback) {
            append("\n$indent2@Marker(${i++}) @JvmStatic fun _callback_equals(c1: Any, c2: Any) = c1 == c2")
            append("\n$indent2@Marker(${i++}) @JvmStatic fun _callback_hashCode(c: Any) = c.hashCode()")

            staticFunctions += "_callback_equals"
            staticFunctions += "_callback_hashCode"

            context.castedCallbacks.forEach { callback ->
                val lower = callback.name.camelCase().lowercase()
                val args = buildList {
                    add("of: ${callback.kname}")
                    callback.args.mapTo(this){
                        "${it.kname}: ${it.type.toJniKotlinType()}"
                    }
                }.joinToString()
                val argNames = callback.args.joinToString {
                    castToKotlin(it.type, it.kname)
                }

                append("\n$indent2@Marker(${i++}) @JvmStatic fun _invoke_$lower($args) = ${castToNative(callback.type, "of($argNames)")}")
                staticFunctions += "_invoke_$lower"
            }
        }
        return staticFunctions
    }

    private fun ResolvedIdlType.toJniKotlinType() =
        toKotlinType(stringAsBytes = true, ignoreUnsigned = true, enumAsInt = true)

    private fun castToNative(
        type: ResolvedIdlType,
        content: String
    ) = when {
        type.isPrimitive() && type.isUnsigned() -> castToSigned(type, content)
        type.isEnum() ->
            if(type.isNullable) "$content?.ordinal"
            else "$content.ordinal"
        type.isString() ->
            if(type.isNullable) "$content?.encodeToByteArray()"
            else "$content.encodeToByteArray()"
        type.isArray() -> type.arrayType { arrType ->
            when  {
                arrType.isPrimitive() && arrType.isUnsigned() -> castToSigned(type, content)
                arrType.isEnum() ->
                    if(type.isNullable) "enumToInts($content)"
                    else "enumToInts($content)!!"
                arrType.isString() ->
                    if(type.isNullable) "JniUtils.stringsToBytes($content)"
                    else "JniUtils.stringsToBytes($content)!!"
                else -> content
            }
        }
        else -> content
    }

    private fun castToKotlin(
        type: ResolvedIdlType,
        content: String
    ) = when {
        type.isPrimitive() && type.isUnsigned() -> castToUnsigned(type, content)
        type.isEnum() ->
            if(type.isNullable) "$content?.let { ${type.declaration.kname}.entries[it] }"
            else "${type.declaration.kname}.entries[$content]"
        type.isString() ->
            if(type.isNullable) "$content?.decodeToString()"
            else "$content.decodeToString()"
        type.isArray() -> type.arrayType { arrType ->
            when  {
                arrType.isPrimitive() && arrType.isUnsigned() -> castToUnsigned(type, content)
                arrType.isEnum() ->
                    if(type.isNullable) "JniUtils.intsToEnum($content, ${arrType.toKotlinType(printNullable = false)}::class.java)"
                    else "JniUtils.intsToEnum($content, ${arrType.toKotlinType(printNullable = false)}::class.java)!!"
                arrType.isString() ->
                    if(type.isNullable) "JniUtils.bytesToStrings($content)"
                    else "JniUtils.bytesToStrings($content)!!"
                else -> content
            }
        }
        else -> content
    }
}