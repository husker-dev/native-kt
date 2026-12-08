import org.gradle.api.Plugin
import org.gradle.api.Project

class PluginStub: Plugin<Project> {
    override fun apply(target: Project) = Unit
}