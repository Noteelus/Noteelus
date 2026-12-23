package com.melanoxy.noteelus.data.services

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

// Runs a program of the system with its arguments, and writes input to its standard input, which
// no other process can read, unlike its command line. A test gives its own
fun interface CommandRunner {
    fun run(command: List<String>, input: String): CommandResult
}

// What a program gave: its exit code, -1 when it could not run or was stopped, then what it wrote
// on its standard output and on its standard error. Both can hold a secret, so neither is printed
class CommandResult(val exitCode: Int, val output: String, val errors: String) {
    override fun toString() = "CommandResult($exitCode)"
}

// The runner of the app. The arguments go to the program as they are, through no shell, so a name
// typed in a note is never read as a command. A program still running after timeout, like a
// keyring waiting to be unlocked, is stopped
class ProcessCommandRunner(private val timeout: Duration = 30.seconds) : CommandRunner {

    override fun run(command: List<String>, input: String): CommandResult {
        val process = try {
            ProcessBuilder(command).start()
        } catch (_: IOException) {
            return CommandResult(-1, "", "")
        } catch (_: RuntimeException) {
            return CommandResult(-1, "", "") // a security manager, a system that cannot start it
        }
        val output = StringBuilder()
        val errors = StringBuilder()
        // Both are read as they come, so that a program never waits for room to write one
        val readers = listOf(
            thread(isDaemon = true) { readInto(output) { process.inputStream.bufferedReader().readText() } },
            thread(isDaemon = true) { readInto(errors) { process.errorStream.bufferedReader().readText() } },
        )
        try {
            process.outputStream.use { it.write(input.encodeToByteArray()) }
        } catch (_: IOException) {
            // The program ended without reading it
        }
        val ended = try {
            process.waitFor(timeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
        if (!ended) {
            process.destroyForcibly()
            return CommandResult(-1, "", "")
        }
        readers.forEach { it.join() }
        return CommandResult(process.exitValue(), output.toString(), errors.toString())
    }

    // A stream closed by a stopped program gives nothing, and no exception for the crash net
    private fun readInto(text: StringBuilder, read: () -> String) {
        try {
            text.append(read())
        } catch (_: IOException) {
        }
    }
}
