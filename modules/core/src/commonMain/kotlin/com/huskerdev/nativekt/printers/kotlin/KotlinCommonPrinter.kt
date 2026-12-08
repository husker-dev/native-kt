package com.huskerdev.nativekt.printers.kotlin

import com.huskerdev.nativekt.*
import com.huskerdev.nativekt.utils.*
import com.huskerdev.stdlibx.fs.SyncPath
import com.huskerdev.webidl.*
import com.huskerdev.webidl.resolver.*

class KotlinCommonPrinter(
    val context: NativeModuleContext,
    target: SyncPath
) {
    init {
        target.parent!!.createDirectories()
        target.writeString(buildString {
            printHeader()
            printEnums(context)
            printDictionaries(
                context = context,
                expectActual = true,
                isCommon = true
            )
            printInterface()
            printCallbacks(context)
            printOperations()
        })
    }

    private fun StringBuilder.printHeader() {
        val loaderVisibility = if(context.module.internalLoader) "internal " else ""
        append("""
            @file:OptIn(ExperimentalUnsignedTypes::class)
            @file:Suppress("KotlinNoActualForExpect")
            
            package ${context.classPath}
            
            /**
             * Initializes the native library `${context.moduleName}` synchronously.
             * @throws UnsupportedOperationException When called in Kotlin/JS
             */
            @Throws(UnsupportedOperationException::class)
            ${loaderVisibility}expect fun ${syncLoadFunctionName(context)}()
            
            /**
             * Initializes the native library `${context.moduleName}` asynchronously.
             * @param onReady Invoked when the native library is loaded.
             */
            ${loaderVisibility}expect fun ${asyncLoadFunctionName(context)}(onReady: () -> Unit)
            
        """.trimIndent())
        if(context.module.useCoroutines) append("""
            
            /**
             * Initializes the native library `${context.moduleName}` asynchronously.
             */
            ${loaderVisibility}expect suspend fun ${asyncLoadFunctionName(context)}()
            
        """.trimIndent())

        append("""
            
            /**
             * Unloads the native library `${context.moduleName}`.
             */
            ${loaderVisibility}expect fun ${syncUnloadFunctionName(context)}()
            
            /**
             * Indicates when library `${context.moduleName}` is loaded
             */
            ${loaderVisibility}expect val ${loadFieldName(context)}: Boolean
            
        """.trimIndent())
    }

    private fun StringBuilder.printOperations() {
        if(context.operations.isEmpty())
            return

        printLabel("Functions")
        context.operations.forEach { operation ->
            val type = if(!operation.type.isVoid())
                ": ${operation.type.toKotlinType()}" else ""

            val args = operation.args.joinToString {
                "${it.kname}: ${it.type.toKotlinType()}${it.getDefaultValue()}"
            }

            printKotlinComment(operation.leadingComments)
            append("\n${operation.internalModifier()}expect fun ${operation.kname}($args)$type\n")
        }
    }

    private fun StringBuilder.printInterface() {
        if(context.interfaces.isEmpty())
            return

        printLabel("Interfaces")
        context.interfaces.forEach { inter ->
            printKotlinComment(inter.leadingComments)
            append("\n${inter.internalModifier()}expect class ${inter.kname}")

            listOfNotNull(
                inter.implements?.kname,
                "AutoCloseable"
            ).joinTo(this, prefix = ": ", postfix = " {")

            inter.constructors.forEach { constructor ->
                printKotlinComment(constructor.leadingComments, indent = "\t")
                append("\n\t${constructor.internalModifier()}constructor(")
                constructor.args.joinTo(this) {
                    "${it.kname}: ${it.type.toKotlinType()}${it.getDefaultValue()}"
                }
                append(")")
            }
            inter.operations.forEach { operation ->
                printKotlinComment(operation.leadingComments, indent = "\t")
                append("\n\t${operation.internalModifier()}fun ${operation.kname}(")
                operation.args.joinTo(this) {
                    "${it.kname}: ${it.type.toKotlinType()}${it.getDefaultValue()}"
                }
                append(")")
                if (!operation.type.isVoid())
                    append(": ${operation.type.toKotlinType()}")
            }
            append("\n\toverride fun close()")
            append("\n}\n")
        }
    }
}

internal fun StringBuilder.printEnums(context: NativeModuleContext) {
    if(context.enums.isEmpty())
        return

    printLabel("Enums")
    context.enums.forEach { enum ->
        printKotlinComment(enum.leadingComments)
        append("\n${enum.internalModifier()}enum class ${enum.kname} {")

        enum.elements.forEachIndexed { index, it ->
            printKotlinComment(enum.elementComments[it]!!, indent = "\t")
            append("\n\t${it.snakeCase().uppercase()}")
            if(index != enum.elements.lastIndex)
                append(",")
        }
        append("\n}\n")
    }
}

internal fun StringBuilder.printCallbacks(context: NativeModuleContext) {
    if(context.callbacks.isEmpty())
        return

    printLabel("Callbacks")
    val maxLength = context.callbacks.maxOf { it.kname.length }

    context.callbacks.forEach { callback ->
        val name = callback.kname
        val spaces = " ".repeat(maxLength - name.length)
        val args = callback.args.joinToString {
            "${it.kname}: ${it.type.toKotlinType()}"
        }
        val type = if(!callback.type.isVoid())
            ": ${callback.type.toKotlinType()}"
        else ""

        printKotlinComment(callback.leadingComments)
        append("\n${callback.internalModifier()}fun interface $name$spaces { operator fun invoke($args)$type }")
    }
    append("\n")
}

internal fun StringBuilder.printDictionaries(
    context: NativeModuleContext,
    expectActual: Boolean,
    isCommon: Boolean,
    isJvm: Boolean = false
) {
    if(context.dictionaries.isEmpty())
        return
    printLabel("Dictionaries")

    val printDefaults = isCommon || !expectActual

    context.dictionaries.forEach { dictionary ->
        val printImpl = !expectActual || !isCommon

        val actual1 = if(expectActual)
            if(isCommon) "expect " else "actual "
        else ""
        val actual2 = if(expectActual)
            if(isCommon) "" else "actual "
        else ""

        val name = dictionary.kname
        val parent = if (dictionary.implements != null)
            ": ${dictionary.implements!!.kname}"
        else ""

        val fields = context.allFields[dictionary]!!
        val args = fields.joinToString {
            "${it.kname}: ${it.type.toKotlinType()}${if(printDefaults) it.getDefaultValue() else ""}"
        }
        val argNames = fields.joinToString { it.kname }

        // Print
        printKotlinComment(dictionary.leadingComments)
        append("\n${dictionary.internalModifier()}${actual1}interface $name$parent {")

        // Interface fields
        dictionary.fields.forEach {
            printKotlinComment(it.leadingComments, indent = "\t")
            append("\n\t${it.internalModifier()}${actual2}val ${it.kname}: ${it.type.toKotlinType()}")
        }

        // Companion
        append("\n\n\t${actual2}companion object {\n\t\t")

        if(isJvm)
            append("@JvmStatic\n\t\t@JvmName(\"of\")\n\t\t")
        append("${actual2}operator fun invoke($args): ${dictionary.kname}")

        if(printImpl)
            append(" = \n\t\t\tImpl($argNames)")
        append("\n\t}")

        if(printImpl) {

            // Impl (data class)
            if (isJvm && context.module.jvm.useJvmRecord && fields.isNotEmpty())
                append("\n\t@JvmRecord")

            if (fields.isNotEmpty()) {
                append("\n\tdata class Impl(")
                fields.joinTo(this, separator = ",") { field ->
                    "\n\t\toverride val ${field.kname}: ${field.type.toKotlinType()}"
                }
                append("\n\t): ${dictionary.kname}")
            } else append("""
                
                class Impl: ${dictionary.kname} {
                    override fun equals(other: Any?): Boolean {
                        if (this === other) return true
                        if (other == null || this::class != other::class) return false
                        return true
                    }
                    override fun hashCode(): Int = this::class.hashCode()
                }
            """.replaceIndent("\t"))

            if (fields.any { it.type.isArray() }) {
                fun hashFunc(field: ResolvedIdlField.Declaration) = if (field.type.isArray())
                    "${field.kname}.contentHashCode()"
                else "${field.kname}.hashCode()"

                fun equalFunc(field: ResolvedIdlField.Declaration) = if (field.type.isArray())
                    "if (!${field.kname}.contentEquals(other.${field.kname})) return false"
                else "if (${field.kname} != other.${field.kname}) return false"

                append(" {\n")

                // equals
                append("""
                    override fun equals(other: Any?): Boolean {
                        if (this === other) return true
                        if (other == null || other !is Impl) return false
                        
                """.replaceIndent("\t\t"))
                fields.joinTo(this, separator = "") {
                    "\n\t\t\t${equalFunc(it)}"
                }
                append("\n\t\t\treturn true\n\t\t}\n\n")

                // hashCode
                append("""
                    override fun hashCode(): Int {
                        var result = ${hashFunc(fields[0])}
                """.replaceIndent("\t\t"))
                fields.drop(1).joinTo(this, separator = "") {
                    "\n\t\t\tresult = 31 * result + ${hashFunc(it)}"
                }
                append("\n\t\t\treturn result\n\t\t}")
                append("\n\t}")
            }
        }

        append("\n}\n")
    }
}