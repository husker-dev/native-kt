package com.huskerdev.nativekt.printers.kotlin

import com.huskerdev.nativekt.*
import com.huskerdev.nativekt.printers.kotlin.jvm.*
import com.huskerdev.nativekt.utils.*
import com.huskerdev.stdlibx.fs.SyncPath
import com.huskerdev.webidl.*
import com.huskerdev.webidl.resolver.*


class KotlinAndroidPrinter(
    val context: NativeModuleContext,
    target: SyncPath,
    val expectActual: Boolean
) {
    private val criticalEnabled = context.module.android.useCriticalNative

    private val jniClassName = "${context.moduleName.upperCamelCase()}JNI"
    private val actual = if(expectActual) "actual " else ""

    init {
        target.parent!!.createDirectories()
        target.writeString(buildString {
            printHeader()
            if(!expectActual) {
                printEnums(context)
                printCallbacks(context)
            }
            printDictionaries(context, expectActual, isCommon = false)
            printJvmInterfaces(context, expectActual)
            printFunction()

            append("\n")
            KotlinJvmJniPrinter(context, this,
                name = jniClassName,
                parentClass = null,
                isAndroid = true
            )
        })
    }

    private fun StringBuilder.printHeader() {
        val isLibLoadedField = loadFieldName(context)
        val loaderVisibility = if(context.module.internalLoader) "internal " else ""

        appendLine("""
            @file:OptIn(ExperimentalUnsignedTypes::class)
            
            package ${context.classPath}
            
            import com.huskerdev.nativekt.*
            import com.huskerdev.nativekt.jvm.*
        """.trimIndent())

        if(criticalEnabled)
            appendLine("import dalvik.annotation.optimization.*")

        appendLine("""
            
            private lateinit var _instance: $jniClassName
            private var _$isLibLoadedField = false

            $loaderVisibility${actual}val $isLibLoadedField: Boolean
                get() = _$isLibLoadedField
            
            @Throws(UnsupportedOperationException::class)
            $loaderVisibility${actual}fun ${syncLoadFunctionName(context)}() {
                if(_$isLibLoadedField) return
                _instance = $jniClassName("${context.moduleName}")
                _$isLibLoadedField = true
            }
            
            $loaderVisibility${actual}fun ${asyncLoadFunctionName(context)}(onReady: () -> Unit) {
                ${syncLoadFunctionName(context)}()
                onReady()
            }
        """.trimIndent())

        if(context.module.useCoroutines) appendLine("""
            
            $loaderVisibility${actual}suspend fun ${asyncLoadFunctionName(context)}() =
                ${syncLoadFunctionName(context)}()
        """.trimIndent())

        appendLine("""
            
            $loaderVisibility${actual}fun ${syncUnloadFunctionName(context)}() {
                if(!_$isLibLoadedField) return
                _instance._close()
                _$isLibLoadedField = false
            }
        """.trimIndent())
    }

    private fun StringBuilder.printFunction() {
        if(context.allOperations.isEmpty())
            return
        printLabel("Functions")

        context.allOperations.forEach { operation ->
            val isCritical = criticalEnabled && operation.isCritical() && operation.isAndroidCriticalCapable()

            val name = operation.kname
            val args = operation.args.joinToString {
                val value = if(!expectActual) it.getDefaultValue() else ""
                "${it.kname}: ${it.type.toKotlinType()}$value"
            }
            val argNames = operation.args.joinToString {
                when {
                    isCritical && it.type.isInterface() && !it.type.isRawInterface() ->
                        if(it.type.isNullable) "${it.kname}?.rcPtr ?: 0"
                        else "${it.kname}.rcPtr"
                    else -> it.kname
                }
            }

            val modifiers = if(operation.isInterfaceOperation())
                "private " else "${operation.internalModifier()}$actual"

            val call = "_instance.$name($argNames)"
            val casted = when {
                isCritical && operation.type.isInterface() && !operation.isInterfaceOperationConstructor() ->
                    "${(operation.type as ResolvedIdlType.Default).declaration.kname}(Unit, $call)"
                else -> call
            }

            append("\n${modifiers}fun $name($args) = $casted")
        }
        append("\n")
    }
}