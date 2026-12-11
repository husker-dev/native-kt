package com.huskerdev.nativekt.gradle

import com.huskerdev.nativekt.NativeKtInfo
import com.huskerdev.nativekt.TargetType
import com.huskerdev.stdlibx.Arch
import com.huskerdev.stdlibx.OS
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.attributes.Usage
import org.gradle.api.component.SoftwareComponent
import org.gradle.api.publish.PublishingExtension
import org.gradle.kotlin.dsl.DependencyHandlerScope
import org.gradle.tooling.provider.model.ToolingModelBuilderRegistry
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.targets.js.dsl.KotlinJsTargetDsl
import javax.inject.Inject


internal const val NATIVE_TASK_GROUP = "natives"
internal const val RUNTIME_DEPENDENCY = "com.huskerdev:native-kt-runtime:${NativeKtInfo.VERSION}"
internal const val ANDROID_STUB_DEPENDENCY = "com.huskerdev:native-kt-android-critical-stub:1.0.0"
internal const val JVM_NATIVES_CONFIGURATION = "nativeKtJvmNatives"

@Suppress("unused")
abstract class NativeKtPlugin: Plugin<Project> {

    @get:Inject
    abstract val modelRegistry: ToolingModelBuilderRegistry

    /**
     * Here we wait for various plugins to load.
     * The Android plugin is expected to load after Kotlin,
     * so it uses the existing 'extension'.
     */
    override fun apply(project: Project) {
        var extension: NativeKtExtension? = null

        fun onAnyKotlinPlugin(singleSourceSet: Boolean) {
            extension = project.extensions.create(
                "natives",
                NativeKtExtension::class.java,
                project
            )
            configureKotlin(project, extension, singleSourceSet)
        }

        // Android (9.0.0+)
        project.plugins.withId("com.android.kotlin.multiplatform.library") {
            configureAndroid(project) { extension }
        }

        // Kotlin/Multiplatform
        project.plugins.withId("org.jetbrains.kotlin.multiplatform") {
            onAnyKotlinPlugin(false)
        }

        // Kotlin/JVM
        project.plugins.withId("org.jetbrains.kotlin.jvm") {
            onAnyKotlinPlugin(true)
        }

        // Kotlin/JS (Legacy)
        project.plugins.withId("org.jetbrains.kotlin.js") {
            onAnyKotlinPlugin(true)
        }

        // Register configuration
        val configuration = project.configurations.create(JVM_NATIVES_CONFIGURATION) {
            isCanBeConsumed = true
            isCanBeResolved = false
            attributes {
                attribute(Usage.USAGE_ATTRIBUTE, project.objects.named(Usage::class.java, Usage.JAVA_RUNTIME))
            }
        }.apply {
            // multi-target
            project.configurations.findByName("jvmRuntimeClasspath")?.extendsFrom(this)
            project.configurations.findByName("jvmTestRuntimeClasspath")?.extendsFrom(this)
            project.configurations.findByName("jvmMainRuntimeClasspath")?.extendsFrom(this)

            // jvm-only
            project.configurations.findByName("runtimeClasspath")?.extendsFrom(this)
            project.configurations.findByName("testRuntimeClasspath")?.extendsFrom(this)
            project.configurations.findByName("mainRuntimeClasspath")?.extendsFrom(this)
        }

        project.extensions.findByType(PublishingExtension::class.java)?.apply {
            val component = softwareComponentFactory.adhoc(JVM_NATIVES_CONFIGURATION)
            project.components.add(component)
            component.addVariantsFromConfiguration(configuration) {
                mapToMavenScope("runtime")
            }
        }

        // IDEA plugin integration
        modelRegistry.register(NativeKtModelBuilder())
    }
}


/**
 * Loads JS and WASM (web)
 */
fun KotlinMultiplatformExtension.webTargets(
    configure: KotlinJsTargetDsl.() -> Unit = {}
) {
    wasmJs(configure)
    js(configure)
}


/**
 * Loads Kotlin/Native desktop target for
 * the current platform: MinGW, Linux or macOS.
 */
fun KotlinMultiplatformExtension.currentNativeDesktopTargets(
    configure: KotlinNativeTarget.() -> Unit = {}
) = currentNativeTargets(listOf(
    TargetType.MINGW_X64,
    TargetType.MACOS_ARM64,
    TargetType.LINUX_X64,
    TargetType.LINUX_ARM64
), configure)

/**
 * Loads all Kotlin/Native targets supported by
 * the current platform (except Android native).
 */
fun KotlinMultiplatformExtension.currentNativeTargets(
    available: List<TargetType> = listOf(
        TargetType.MINGW_X64,
        TargetType.MACOS_ARM64,
        TargetType.IOS_ARM64,
        TargetType.IOS_SIMULATOR_ARM64,
        TargetType.WATCHOS_ARM64,
        TargetType.WATCHOS_DEVICE_ARM64,
        TargetType.WATCHOS_SIMULATOR_ARM64,
        TargetType.TVOS_ARM64,
        TargetType.TVOS_SIMULATOR_ARM64,
        TargetType.LINUX_X64,
        TargetType.LINUX_ARM64
    ),
    configure: KotlinNativeTarget.() -> Unit = {}
) {
    when(OS.current) {
        OS.WINDOWS -> when {
            TargetType.MINGW_X64 in available -> mingwX64(configure)
        }
        OS.MACOS -> {
            if(TargetType.MACOS_ARM64 in available)             macosArm64(configure)
            if(TargetType.IOS_ARM64 in available)               iosArm64(configure)
            if(TargetType.IOS_SIMULATOR_ARM64 in available)     iosSimulatorArm64(configure)
            if(TargetType.WATCHOS_ARM64 in available)           watchosArm64(configure)
            if(TargetType.WATCHOS_DEVICE_ARM64 in available)    watchosDeviceArm64(configure)
            if(TargetType.WATCHOS_SIMULATOR_ARM64 in available) watchosSimulatorArm64(configure)
            if(TargetType.TVOS_ARM64 in available)              tvosArm64(configure)
            if(TargetType.TVOS_SIMULATOR_ARM64 in available)    tvosSimulatorArm64(configure)
        }
        OS.LINUX -> when (Arch.current) {
            Arch.X64 if TargetType.LINUX_X64 in available -> linuxX64(configure)
            Arch.ARM64 if TargetType.LINUX_ARM64 in available -> linuxArm64(configure)
            else -> Unit
        }
        else -> throw UnsupportedOperationException()
    }
}

/**
 * Adds dependency to the jvm natives configuration (JVM_NATIVES_CONFIGURATION)
 */
fun DependencyHandlerScope.jvmNatives(dependencyNotation: Any): org.gradle.api.artifacts.Dependency? =
    add(JVM_NATIVES_CONFIGURATION, dependencyNotation)

/**
 * Adds dependency to the jvm natives configuration (JVM_NATIVES_CONFIGURATION)
 */
fun DependencyHandlerScope.jvmNatives(dependencyNotation: Any, configureClosure: groovy.lang.Closure<Any>): org.gradle.api.artifacts.Dependency? =
    add(JVM_NATIVES_CONFIGURATION, dependencyNotation, configureClosure)

/**
 * Jvm natives publication component
 */
val Project.jvmNativesComponent: SoftwareComponent
    get() {
        val publishing = project.extensions.getByType(PublishingExtension::class.java)
        val configuration = project.configurations.getByName(JVM_NATIVES_CONFIGURATION)

        return publishing.softwareComponentFactory.adhoc(configuration.name).apply {
            project.components.add(this)
            addVariantsFromConfiguration(configuration) {
                mapToMavenScope("runtime")
            }
        }
    }

/**
 * Current target name. (e.g. macos-arm64, windows-x86, linux-x86)
 */
val jvmNativesTargetName: String
    get() {
        val libArch = Arch.current.name.lowercase()
        val platformName = when(OS.current) {
            OS.WINDOWS -> "windows"
            OS.MACOS -> "macos"
            OS.LINUX -> "linux"
            else -> throw UnsupportedOperationException()
        }
        return "$platformName-$libArch"
    }

/**
 * Fully constructed artifact name by the following pattern:
 * `"${project.name}-jvm-$jvmNativesTargetName"`
 */
val Project.jvmNativesArtifactName: String
    get() = "${project.name}-jvm-$jvmNativesTargetName"