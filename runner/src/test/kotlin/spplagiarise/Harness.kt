package spplagiarise

import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.enterprise.inject.se.SeContainerInitializer
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import javax.tools.ToolProvider

/** Generates copies of programs, and runs them to compare what they do. */
object Harness {
    class Run(val root: Path, val failed: Int) {
        fun copy(index: Int): Path = root.resolve("out").resolve(index.toString())
        fun analytics(index: Int): Map<String, Int> =
            @Suppress("UNCHECKED_CAST")
            (ObjectMapper().readValue(copy(index).resolve("analytics.json").toFile(), Map::class.java)["modifications"] as Map<String, Int>)
                .mapKeys { it.key.substringAfterLast('.') }
    }

    fun project(sources: Map<String, String>): Path {
        val root = Files.createTempDirectory("spp")
        for ((path, source) in sources) {
            val file = root.resolve("src").resolve(path)
            Files.createDirectories(file.parent)
            Files.writeString(file, source)
        }
        Files.createDirectories(root.resolve("lib"))
        return root
    }

    fun generate(root: Path, config: Map<String, Any?>): Run {
        val document = mapOf(
            "input" to "src", "output" to "out", "libs" to "lib", "extreme" to false, "seed" to 1, "copies" to 1,
            "l1" to false, "l2" to true, "l3" to true, "l4" to true, "l5" to true, "randomWeight" to 50, "synonyms" to "cached"
        ) + config
        val path = root.resolve("config.json")
        ObjectMapper().writeValue(path.toFile(), document)
        val failed = SeContainerInitializer.newInstance().initialize().use { it.select(Application::class.java).get().run(arrayOf(path.toString())) }
        return Run(root, failed)
    }

    /**
     * Applies the given filters wherever they can be. Without [verify], a copy that does not compile is kept
     * rather than made again, so that it is noticed.
     */
    fun only(sources: Map<String, String>, vararg filters: String, seed: Int = 1, copies: Int = 1, verify: Boolean = false) =
        generate(project(sources), mapOf("filters" to filters.toList(), "extreme" to true, "randomWeight" to 100, "seed" to seed, "copies" to copies, "verify" to verify))

    /** What the program does, for each of a few inputs, or null if it does not compile. */
    fun behaviour(directory: Path, main: String, inputs: List<Pair<List<String>, String>> = listOf(emptyList<String>() to "")): List<String>? {
        val classes = Files.createTempDirectory("classes")
        val files = Files.walk(directory).use { it.filter { f -> f.toString().endsWith(".java") }.map { f -> f.toString() }.toList() }
        if (ToolProvider.getSystemJavaCompiler().run(null, null, System.err, "-proc:none", "-nowarn", "-d", classes.toString(), *files.toTypedArray()) != 0) return null
        return inputs.map { (args, input) ->
            val process = ProcessBuilder(listOf(ProcessHandle.current().info().command().get(), "-cp", classes.toString(), main) + args).redirectErrorStream(true).start()
            process.outputStream.use { it.write(input.toByteArray()) }
            if (!process.waitFor(10, TimeUnit.SECONDS)) { process.destroyForcibly(); "timeout" }
            else process.inputStream.readAllBytes().decodeToString().replace(Regex("\\tat .*\\n"), "") + "|" + process.exitValue()
        }
    }
}
