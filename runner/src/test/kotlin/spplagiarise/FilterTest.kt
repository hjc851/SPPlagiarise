package spplagiarise

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory

/** Each obfuscation applies, compiles and keeps what the program does, on several seeds. */
class FilterTest {
    /** Where the filter is right not to apply, as it could not without changing what the program does. */
    private val declined = setOf(
        "extract: return", "extract: throws", "extract: break", "extract: checked call", "extract: assigns local", "extract: increments",
        "switch default first", "switch fallthrough", "switch side effect", "switch inner loop break", "switch empty", "switch enum name", "switch enum call",
        "for continue", "for labelled continue", "constant: static init use", "compound side effect", "prefix inc index",
        "static import expr side effect", "access: overload private", "access: weaker override", "access: enum ctor",
        "default: field set in init block", "default: field set by super ctor", "default: capture", "move: before init block", "move: interface constant",
        "sync: deadlock", "extract: generic", "move: array extra dims", "default: extra dims", "sync: interface default", "start: constant switch", "start: scopes shadow", "constant: interface default", "constant: class literal",
        "static field ambiguous", "extract: in constructor", "static import method", "static import inherited", "qualify ambiguous", "shuffle: side effects", "shuffle: forward reference"
    )

    private fun check(case: Case) {
        val sources = mapOf("p/Main.java" to case.source)
        val expected = Harness.behaviour(Harness.project(sources).resolve("src"), "p.Main")
        assertNotNull(expected, "the original does not compile")
        val filters = if (case.filter.isEmpty()) emptyArray() else arrayOf(case.filter)
        val run = Harness.only(sources, *filters, copies = 3)
        assertEquals(0, run.failed, "copies that could not be made")
        for (i in 0 until 3) {
            if (case.filter.isNotEmpty() && case.name !in declined) assertTrue((run.analytics(i)[case.filter] ?: 0) > 0, "${case.filter} was not applied")
            assertEquals(expected, Harness.behaviour(run.copy(i), "p.Main"), "copy $i")
        }
    }

    private val only = System.getProperty("spplagiarise.cases")?.split(",")?.toSet()
    private fun List<Case>.chosen() = if (only == null) this else filter { it.name in only }

    @TestFactory
    fun filters(): List<DynamicTest> = filterCases.chosen().map { dynamicTest("${it.filter}: ${it.name}") { check(it) } }

    /** Every obfuscation at once, wherever it can be applied, on each of the programs that are round tripped. */
    @TestFactory
    fun `all filters`(): List<DynamicTest> = roundTripCases.chosen().map { case ->
        dynamicTest(case.name) {
            val sources = mapOf("p/Main.java" to case.source)
            val inputs = listOf(emptyList<String>() to "", listOf("1", "2") to "a 2 b 3 c\n")
            val expected = Harness.behaviour(Harness.project(sources).resolve("src"), "p.Main", inputs)
            assertNotNull(expected, "the original does not compile")
            for (seed in 1..2) {
                val run = Harness.only(sources, *ALL_FILTERS, seed = seed, copies = 2)
                assertEquals(0, run.failed, "copies that could not be made")
                for (i in 0 until 2) assertEquals(expected, Harness.behaviour(run.copy(i), "p.Main", inputs), "seed $seed copy $i")
            }
        }
    }

    @TestFactory
    fun `round trips`(): List<DynamicTest> = roundTripCases.chosen().map { dynamicTest(it.name) { check(it) } }

    private companion object {
        val ALL_FILTERS = filterCases.map { it.filter }.distinct().toTypedArray()
    }
}
