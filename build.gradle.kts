import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import javax.inject.Inject

// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
}

abstract class LocalStackExecTask @Inject constructor(
    private val execOperations: ExecOperations
) : DefaultTask() {

    @get:InputFile
    abstract val scriptFile: RegularFileProperty

    @TaskAction
    fun executeScript() {
        execOperations.exec {
            commandLine("bash", scriptFile.get().asFile.absolutePath)
        }
    }
}

tasks.register<LocalStackExecTask>("startSecureRouteLocalBackend") {
    group = "secureroute"
    description = "Starts PostgreSQL 16 (if stopped) and detached local dev backend, waiting until /actuator/health is UP."
    dependsOn(":backend:bootJar")
    scriptFile.set(layout.projectDirectory.file("infra/local/start-local-stack.sh"))
    outputs.upToDateWhen { false }
}

tasks.register<LocalStackExecTask>("stopSecureRouteLocalBackend") {
    group = "secureroute"
    description = "Stops the detached local SecureRoute Spring Boot backend process."
    scriptFile.set(layout.projectDirectory.file("infra/local/stop-local-stack.sh"))
    outputs.upToDateWhen { false }
}
