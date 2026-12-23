package com.huskerdev.nativekt.gradle.configurators

import com.huskerdev.nativekt.*
import com.huskerdev.nativekt.configurators.compileJvm
import com.huskerdev.nativekt.configurators.prepareJvm
import com.huskerdev.nativekt.gradle.*
import com.huskerdev.nativekt.utils.*
import com.huskerdev.stdlibx.fs.file
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.TaskProvider
import org.gradle.jvm.tasks.Jar
import org.gradle.process.ExecOperations
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet
import java.io.File
import javax.inject.Inject


private val JNI_INCLUDE_FILES = listOf(
    "darwin/jawt_md.h",
    "darwin/jni_md.h",
    "linux/jawt_md.h",
    "linux/jni_md.h",
    "win32/jawt_md.h",
    "win32/jni_md.h",
    "win32/bridge/AccessBridgeCallbacks.h",
    "win32/bridge/AccessBridgeCalls.h",
    "win32/bridge/AccessBridgePackages.h",
    "classfile_constants.h",
    "jawt.h",
    "jdwpTransport.h",
    "jni.h",
    "jvmti.h",
    "jvmticmlr.h"
).associateWith { "/com/huskerdev/nativekt/include/$it" }

internal fun configureJvm(
    project: Project,
    commonTask: TaskProvider<*>?,
    context: NativeModuleContext,
    sourceSet: KotlinSourceSet,
    expectActual: Boolean
) {
    val layout = DirectoryLayout.of(context, TargetType.JVM)

    if(!context.module.jvm.useJNI &&
        !context.module.jvm.useForeignApi &&
        !context.module.jvm.useJVMCI
    ) throw UnsupportedOperationException("All JVM native implementation are disabled (JNI, Foreign, JVMCI)")

    // ====================
    //     Prepare task
    // ====================

    val prepareTask = project.tasks.register(
        "prepareNatives${context.moduleName.upperCamelCase()}Jvm",
        PrepareNativesJvm::class.java
    )
    prepareTask.get().let {
        it.inputs.dir(context.module.buildSystem.projectDir.file)
        it.inputs.file(context.module.apiFile.file)
        it.outputs.file(layout.kotlinSourceFile.file)
        it.outputs.dirs(layout.nativeSourcesDir.file)

        it.context         = context.serialize()
        it.useExpectActual = expectActual
    }
    if(commonTask != null)
        prepareTask.get().dependsOn(commonTask)
    prepareTask.get().dependsOnProjectReload()

    sourceSet.kotlin.srcDirs(prepareTask.map { layout.kotlinSourcesDir.file })

    // ====================
    //   Compilation task
    // ====================

    val compileTask = project.tasks.register(
        "compileNatives${context.moduleName.upperCamelCase()}Jvm",
        CompileNativesJvm::class.java
    )
    compileTask.get().let {
        it.inputs.dir(context.module.buildSystem.projectDir.file)
        it.inputs.file(context.module.apiFile.file)
        it.inputs.file(layout.kotlinSourceFile.file)
        it.inputs.dir(layout.nativeSourcesDir.file)
        it.outputs.dirs(layout.nativeBuildDir.file, layout.kotlinResourcesDir!!.file)

        it.context = context.serialize()
    }
    compileTask.get().dependsOn(prepareTask)

    // ====================
    //      Pack task
    // ====================

    val testOnly = context.module.testOnly
    val taskName = if(testOnly) "packTestNativesJvm" else "packNativesJvm"
    val configurationName = if(testOnly) jvmTestNativesConfigurationName else jvmNativesConfigurationName

    val packNativeJar = project.tasks.findByName(taskName) as Jar?
        ?: project.tasks.register(taskName, Jar::class.java) {
            group = NATIVE_TASK_GROUP

            project.dependencies.add(configurationName, project.files(this@register))

            project.configurations.getByName(configurationName)
                .outgoing.artifact(this@register)

            destinationDirectory.set(project.layout.buildDirectory.dir("libs/jvm-natives"))

            if (testOnly)
                archiveClassifier.set("test")
        }.get()

    packNativeJar.dependsOn(compileTask)
    packNativeJar.from(layout.kotlinResourcesDir!!.file)
}

private abstract class PrepareNativesJvm @Inject constructor(
    private val execOps: ExecOperations,
): DefaultTask(), NativeKtPrepareTask {
    @get:Input abstract var context: String
    @get:Input abstract var useExpectActual: Boolean

    @TaskAction
    fun action() {
        val context = NativeModuleContext.deserialize(
            json = context,
            executor = GradleTaskExecutor(execOps),
            logger = GradlePluginLogger(logger)
        )
        val layout = DirectoryLayout.of(context, TargetType.JVM)

        prepareJvm(context, useExpectActual)

        // unpack jni headers
        if (context.module.jvm.useJNI) {
            val includeDir = File(layout.nativeSourcesDir.file, "jni/include")
            if (!includeDir.exists()) {
                JNI_INCLUDE_FILES.forEach { (name, path) ->
                    this::class.java.getResourceAsStream(path).use { ins ->
                        if (ins == null)
                            throw NullPointerException("Can not find header: $name")
                        val file = File(includeDir, name)
                        file.parentFile.mkdirs()
                        file.outputStream().use { ins.copyTo(it) }
                    }
                }
            }
        }
    }
}

private abstract class CompileNativesJvm @Inject constructor(
    private val execOps: ExecOperations,
): DefaultTask(), NativeKtCompileTask {
    @get:Input abstract var context: String

    init {
        group = NATIVE_TASK_GROUP
    }

    @TaskAction
    fun action() {
        val context = NativeModuleContext.deserialize(
            json = context,
            executor = GradleTaskExecutor(execOps),
            logger = GradlePluginLogger(logger)
        )
        val layout = DirectoryLayout.of(context, TargetType.JVM)

        compileJvm(
            context = context,
            existingJdkIncludeDir = layout.nativeSourcesDir.resolve("jni/include")
        )
    }
}