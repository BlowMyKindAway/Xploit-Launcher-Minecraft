package net.xploitlauncher.gradle

import org.gradle.api.Project
import org.gradle.api.file.*
import org.gradle.api.provider.*
import org.gradle.process.*
import java.io.*
import javax.inject.*

abstract class StdOutExecValueSource : ValueSource<String, StdOutExecValueSource.Parameters> {
    @get:Inject
    abstract val execOperations: ExecOperations

    override fun obtain(): String {
        val stdout = java.io.ByteArrayOutputStream()
        val failureResult = parameters.failureResult
        failureResult.finalizeValue()
        val execResult = execOperations.exec {
            commandLine(parameters.args.get())
            if (parameters.workingDir.isPresent) {
                workingDir(parameters.workingDir)
            }
            standardOutput = stdout
            errorOutput = OutputStream.nullOutputStream()
            isIgnoreExitValue = failureResult.isPresent
        }
        if (execResult.exitValue != 0) {
            return failureResult.get()
        }
        return stdout.toString(Charsets.UTF_8).trim()
    }

    interface Parameters : ValueSourceParameters {
        val args: ListProperty<String>
        val workingDir: DirectoryProperty
        val failureResult: Property<String>

        fun args(vararg args: String) {
            this.args.addAll(*args)
        }
    }
}

/**
 * Version of this build's own modules (common, utils, dbus transport). It comes
 * from `git describe`, so it changes with every commit. Tasks that copy those
 * artifacts must declare it as an input: otherwise Gradle keeps an output built
 * for the previous commit while the launcher meta already asks for the new
 * version, and the launcher then fails to find its libraries.
 */
fun Project.moduleVersionProvider(): org.gradle.api.provider.Provider<String> =
    providers.of(StdOutExecValueSource::class.java) {
        parameters {
            args("git", "describe", "--tags", "--always", "--match", "[0-9].*")
            failureResult.set("detached")
        }
    }
