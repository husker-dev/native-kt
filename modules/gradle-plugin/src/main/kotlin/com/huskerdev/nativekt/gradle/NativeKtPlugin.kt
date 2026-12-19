package com.huskerdev.nativekt.gradle

import com.huskerdev.nativekt.NativeKtInfo
import com.huskerdev.nativekt.TargetType
import com.huskerdev.stdlibx.Arch
import com.huskerdev.stdlibx.OS
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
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

        // Create JVM natives configuration
        val jvmNativesConfiguration = project.configurations.create(jvmNativesConfigurationName) {
            isCanBeConsumed = true
            isCanBeResolved = false
            attributes {
                attribute(Usage.USAGE_ATTRIBUTE, project.objects.named(Usage::class.java, Usage.JAVA_RUNTIME))
            }
        }

        // Create JVM natives configuration (tests)
        @Suppress("UnstableApiUsage")
        val jvmTestNativesConfiguration = project.configurations.create(jvmTestNativesConfigurationName) {
            isCanBeConsumed = false
            isCanBeResolved = false
            isCanBeDeclared = true
        }

        fun onAnyKotlinPlugin(singleSourceSet: Boolean) {
            extension = project.extensions.create(
                "natives",
                NativeKtExtension::class.java,
                project
            )
            configureKotlin(project, extension, singleSourceSet)
        }

        fun addJvmNativesTo(target: Configuration, vararg configurations: String) {
            project.afterEvaluate {
                configurations.forEach {
                    project.configurations.findByName(it)?.extendsFrom(target)
                }
            }
        }

        // Android (9.0.0+)
        project.plugins.withId("com.android.kotlin.multiplatform.library") {
            configureAndroid(project) { extension }
        }

        // Kotlin/Multiplatform
        project.plugins.withId("org.jetbrains.kotlin.multiplatform") {
            onAnyKotlinPlugin(false)

            addJvmNativesTo(
                target = jvmNativesConfiguration,
                "jvmRuntimeClasspath",
                "jvmTestRuntimeClasspath",
                "jvmMainRuntimeClasspath"
            )
            addJvmNativesTo(
                target = jvmTestNativesConfiguration,
                "jvmTestRuntimeClasspath"
            )
        }

        // Kotlin/JVM
        project.plugins.withId("org.jetbrains.kotlin.jvm") {
            onAnyKotlinPlugin(true)

            addJvmNativesTo(
                target = jvmNativesConfiguration,
                "runtimeClasspath",
                "testRuntimeClasspath",
                "mainRuntimeClasspath"
            )
            addJvmNativesTo(
                target = jvmTestNativesConfiguration,
                "testRuntimeClasspath"
            )
        }

        // Kotlin/JS (Legacy)
        project.plugins.withId("org.jetbrains.kotlin.js") {
            onAnyKotlinPlugin(true)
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
 * JVM natives configuration name
 */
const val jvmNativesConfigurationName: String = "nativeKtJvmNatives"

/**
 * JVM natives configuration name (tests)
 */
const val jvmTestNativesConfigurationName: String = "nativeKtJvmTestNatives"

/**
 * Adds dependency to the jvm natives configuration
 */
fun DependencyHandlerScope.jvmNatives(dependencyNotation: Any): org.gradle.api.artifacts.Dependency? =
    add(jvmNativesConfigurationName, dependencyNotation)

/**
 * Adds dependency to the jvm natives configuration
 */
fun DependencyHandlerScope.jvmNatives(dependencyNotation: Any, configureClosure: groovy.lang.Closure<Any>): org.gradle.api.artifacts.Dependency? =
    add(jvmNativesConfigurationName, dependencyNotation, configureClosure)

/**
 * Adds dependency to the jvm natives configuration (tests)
 */
fun DependencyHandlerScope.jvmTestNatives(dependencyNotation: Any): org.gradle.api.artifacts.Dependency? =
    add(jvmTestNativesConfigurationName, dependencyNotation)

/**
 * Adds dependency to the jvm natives configuration (tests)
 */
fun DependencyHandlerScope.jvmTestNatives(dependencyNotation: Any, configureClosure: groovy.lang.Closure<Any>): org.gradle.api.artifacts.Dependency? =
    add(jvmTestNativesConfigurationName, dependencyNotation, configureClosure)

/**
 * JVM natives publication component
 */
val Project.jvmNativesComponent: SoftwareComponent
    get() {
        val publishing = project.extensions.getByType(PublishingExtension::class.java)
        val configuration = project.configurations.getByName(jvmNativesConfigurationName)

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