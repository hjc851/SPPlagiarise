package spplagiarise

import jakarta.enterprise.inject.se.SeContainerInitializer
import kotlin.system.exitProcess

/** Exits with 0 if every copy was generated, 1 if some could not be, and 2 if none could be attempted. */
fun main(args: Array<String>) {
    val failed = try {
        SeContainerInitializer.newInstance().initialize().use { container ->
            container.select(Application::class.java).get().run(args)
        }
    } catch (e: Exception) {
        System.err.println(e.message)
        e.printStackTrace()
        exitProcess(2)
    }
    exitProcess(if (failed == 0) 0 else 1)
}
