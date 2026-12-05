package spplagiarise.config

import java.nio.file.Path
import jakarta.inject.Singleton

@Singleton
class Configuration {
    lateinit var root: Path
    lateinit var inputRoot: Path
    lateinit var outputRoot: Path
    lateinit var libs: List<Path>
    var copies: Int = 1
    var extreme: Boolean = false
    var l1: Boolean = true
    var l2: Boolean = true
    var l3: Boolean = true
    var l4: Boolean = true
    var l5: Boolean = true
    var filters: List<String>? = null
    var cachedSynonymsOnly: Boolean = false
    var verify: Boolean = true
}