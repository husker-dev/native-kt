package com.huskerdev.nativekt.printers.kotlin

import com.huskerdev.nativekt.utils.*
import com.huskerdev.webidl.*
import com.huskerdev.webidl.parser.IdlValue
import com.huskerdev.webidl.resolver.*

val ResolvedIdlDeclaration.kname: String
    get() = when (this) {
        is ResolvedIdlEnum -> kname
        is ResolvedIdlDictionary -> kname
        is ResolvedIdlCallbackFunction -> kname
        is ResolvedIdlInterface -> kname
        else -> throw UnsupportedOperationException(this.toString())
    }

val ResolvedIdlOperation.kname: String
    get() = when {
        isInterfaceOperationFn() -> "_interface${interfaceName().upperCamelCase()}Fn${interfaceFunctionName().upperCamelCase()}"
        isInterfaceOperationConstructor() -> "_interface${interfaceName().upperCamelCase()}New${interfaceConstructorIndex()}"
        isInterfaceOperationFree() -> "_interface${interfaceName().upperCamelCase()}Free"
        isInterfaceOperationClone() -> "_interface${interfaceName().upperCamelCase()}Clone"
        isInterfaceOperationAddress() -> "_interface${interfaceName().upperCamelCase()}Address"
        else -> name.camelCase()
    }

val ResolvedIdlField.kname: String
    get() = name.camelCase()

val ResolvedIdlDictionary.kname: String
    get() = name.upperCamelCase()

val ResolvedIdlEnum.kname: String
    get() = name.upperCamelCase()

val ResolvedIdlCallbackFunction.kname: String
    get() = name.upperCamelCase()

val ResolvedIdlInterface.kname: String
    get() = name.upperCamelCase()

internal fun ResolvedIdlType.toKotlinType(
    stringAsBytes: Boolean = false,
    enumAsInt: Boolean = false,
    printNullable: Boolean = true,
    ignoreUnsigned: Boolean = false,
    smallUnsignedTypesAsInt: Boolean = false,
    interfaceAsLong: Boolean = false,
    rawInterfaceAsInt: Boolean = false
): String {
    val nullable = if(isNullable && printNullable) "?" else ""
    return when {
        isVoid() -> "Unit"
        isChar() -> "Char$nullable"
        isBoolean() -> "Boolean$nullable"
        isByte() -> "Byte$nullable"
        isUByte() -> if(smallUnsignedTypesAsInt) "Int$nullable" else if(ignoreUnsigned) "Byte$nullable" else "UByte$nullable"
        isShort() -> "Short$nullable"
        isUShort() -> if(smallUnsignedTypesAsInt) "Int$nullable" else if(ignoreUnsigned) "Short$nullable" else "UShort$nullable"
        isInt() -> "Int$nullable"
        isUInt() -> if(ignoreUnsigned) "Int$nullable" else "UInt$nullable"
        isLong() -> "Long$nullable"
        isULong() -> if(ignoreUnsigned) "Long$nullable" else "ULong$nullable"
        isFloat() -> "Float$nullable"
        isDouble() -> "Double$nullable"
        isString() -> if(stringAsBytes) "ByteArray$nullable" else "String$nullable"
        isEnum() -> if(enumAsInt) "Int$nullable" else "${declaration.kname}$nullable"
        isRawInterface() -> if(rawInterfaceAsInt) "Int" else "Long"
        isInterface() -> if(interfaceAsLong) "Long" else "${declaration.kname}$nullable"
        isArray() -> arrayType { type ->
            when {
                type.isPrimitive(isNullable = false) -> "${type.toKotlinType(ignoreUnsigned = ignoreUnsigned)}Array$nullable"
                type.isEnum(isNullable = false) && enumAsInt -> "IntArray$nullable"
                type.isInterface() && interfaceAsLong -> "LongArray"
                else -> "Array<${type.toKotlinType(stringAsBytes, enumAsInt, printNullable, interfaceAsLong = interfaceAsLong, ignoreUnsigned = ignoreUnsigned)}>$nullable"
            }
        }
        else -> "${(this as ResolvedIdlType.Default).declaration.kname}$nullable"
    }
}

internal fun castToSigned(
    type: ResolvedIdlType,
    content: String,
    smallTypesAsInt: Boolean = false
): String {
    val nullable = if(type.isNullable) "?" else ""
    return when {
        type.isUByte() ->
            if(smallTypesAsInt) "$content$nullable.toInt()$nullable.and(0x000000ff)"
            else "$content$nullable.toByte()"
        type.isUShort() ->
            if(smallTypesAsInt) "$content$nullable.toInt()$nullable.and(0x0000ffff)"
            else "$content$nullable.toShort()"
        type.isUInt() -> "$content$nullable.toInt()"
        type.isULong() -> "$content$nullable.toLong()"
        type.isArray() -> type.arrayType { type ->
            when {
                type.isUByte() -> "$content$nullable.asByteArray()"
                type.isUShort() -> "$content$nullable.asShortArray()"
                type.isUInt() -> "$content$nullable.asIntArray()"
                type.isULong() -> "$content$nullable.asLongArray()"
                else -> content
            }
        }
        else -> content
    }
}

internal fun castToUnsigned(type: ResolvedIdlType, content: String): String {
    val nullable = if(type.isNullable) "?" else ""
    return when {
        type.isUByte() -> "$content$nullable.toUByte()"
        type.isUShort() -> "$content$nullable.toUShort()"
        type.isUInt() -> "$content$nullable.toUInt()"
        type.isULong() -> "$content$nullable.toULong()"
        type.isArray() -> type.arrayType { type ->
            when {
                type.isUByte() -> "$content$nullable.asUByteArray()"
                type.isUShort() -> "$content$nullable.asUShortArray()"
                type.isUInt() -> "$content$nullable.asUIntArray()"
                type.isULong() -> "$content$nullable.asULongArray()"
                else -> content
            }
        }
        else -> content
    }
}

internal fun ResolvedIdlField.getDefaultValue(): String = when (val value = value) {
    is IdlValue.NullValue ->           " = null"
    is IdlValue.DictionaryInitValue -> " = ${(type as ResolvedIdlType.Default).declaration.kname}()"
    is IdlValue.StringValue ->         " = \"${value.text.escapeLiteral()}\""
    is IdlValue.BooleanValue ->        " = ${value.boolValue}"
    is IdlValue.IntValue ->            " = ${value.number}${if(type.isUnsigned()) "u" else ""}"
    is IdlValue.DecimalValue -> {
        var formated = value.number.toString()
        if("." !in formated)
            formated += ".0"
        if(type.isFloat() && formated.last() != 'f')
            formated += "f"
        " = $formated"
    }
    null -> ""
}

private fun String.escapeLiteral(): String = buildString(length) {
    for (ch in this@escapeLiteral) {
        when (ch) {
            '\\' -> append("\\\\")
            '\"' -> append("\\\"")
            '\'' -> append("\\'")
            '$' -> append("\\$")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            '\b' -> append("\\b")
            else -> {
                if (ch.code < 0x20 || ch.code == 0x7F) {
                    append("\\")
                    append("u")
                    append(ch.code.toString(16).padStart(4, '0'))
                } else append(ch)
            }
        }
    }
}