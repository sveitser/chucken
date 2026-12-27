package dev.canto

import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assume.assumeTrue

/** A model in proofs/ as a program that answers questions, one a line. Lean comes with `nix develop`; without it the test is skipped. */
class Lean(model: String) : AutoCloseable {
    private val process: Process
    private val input get() = process.outputWriter()
    private val output get() = process.inputReader()

    init {
        val lean = System.getenv("PATH").split(File.pathSeparator).map { File(it, "lean") }.find { it.canExecute() }
        assumeTrue("No Lean here", lean != null)
        process = ProcessBuilder(lean!!.path, "--run", "../proofs/$model.lean").redirectError(ProcessBuilder.Redirect.INHERIT).start()
        while (line() != "ready") Unit
    }

    private fun line() = output.readLine() ?: error("Lean ended")

    fun ask(question: String): String {
        input.write(question + "\n")
        input.flush()
        return line()
    }

    override fun close() {
        input.close()
        if (!process.waitFor(5, TimeUnit.SECONDS)) process.destroy()
    }
}

/** How many random cases to compare with a model: as many as HISTORIES says in the environment, or [usual]. */
internal fun cases(usual: Int) = System.getenv("HISTORIES")?.toInt() ?: usual
