package spplagiarise

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.nio.file.Files

class SafetyTest {
    private val program = mapOf("p/Main.java" to "package p; public class Main { public static void main(String[] a) { int x = 1; x += 2; System.out.println(x); } }")

    private fun refused(config: Map<String, Any?>) {
        val root = Harness.project(program)
        Files.writeString(root.resolve("keep.txt"), "x")
        assertThrows(IllegalArgumentException::class.java) { Harness.generate(root, config) }
        assertTrue(Files.exists(root.resolve("keep.txt")))
        assertTrue(Files.exists(root.resolve("src/p/Main.java")))
    }

    @Test fun `the input is not taken for the output`() = refused(mapOf("output" to "src"))
    @Test fun `the folder of the configuration is not taken for the output`() = refused(mapOf("output" to ""))
    @Test fun `a folder above the input is not taken for the output`() = refused(mapOf("output" to "..", "input" to "src"))
    @Test fun `the output is not inside the input`() = refused(mapOf("output" to "src/out"))

    @Test
    fun `an output with other files is not emptied`() {
        val root = Harness.project(program)
        Files.createDirectories(root.resolve("out"))
        Files.writeString(root.resolve("out/mine.txt"), "x")
        assertThrows(IllegalArgumentException::class.java) { Harness.generate(root, emptyMap()) }
        assertTrue(Files.exists(root.resolve("out/mine.txt")))
    }

    @Test
    fun `its own output is replaced`() {
        val root = Harness.project(program)
        assertEquals(0, Harness.generate(root, mapOf("copies" to 3)).failed)
        assertEquals(0, Harness.generate(root, mapOf("copies" to 1)).failed)
        assertFalse(Files.exists(root.resolve("out/1")))
        assertTrue(Files.exists(root.resolve("out/0/p")))
    }

    @Test
    fun `an input that does not compile is refused`() {
        val root = Harness.project(mapOf("p/Main.java" to "package p; public class Main { void f() { undefined(); } }"))
        assertThrows(IllegalArgumentException::class.java) { Harness.generate(root, emptyMap()) }
    }

    @Test
    fun `unknown filters are refused`() {
        assertThrows(IllegalArgumentException::class.java) { Harness.only(program, "NoSuchFilter") }
    }

    @Test
    fun `the same seed gives the same copies`() {
        val sources = Files.walk(java.nio.file.Path.of("../../../example/src")).use { paths ->
            paths.filter { it.toString().endsWith(".java") }.toList().associate { java.nio.file.Path.of("../../../example/src").relativize(it).toString() to Files.readString(it) }
        }
        assertTrue(sources.size > 5)
        fun texts(): List<Map<String, String>> {
            val run = Harness.generate(Harness.project(sources), mapOf("copies" to 6, "seed" to 5))
            return (0 until 6).map { i -> Files.walk(run.copy(i)).use { p -> p.filter { Files.isRegularFile(it) }.toList().associate { run.copy(i).relativize(it).toString() to Files.readString(it) } } }
        }
        val first = texts()
        assertEquals(first, texts())
        assertEquals(6, first.toSet().size)
    }
}
