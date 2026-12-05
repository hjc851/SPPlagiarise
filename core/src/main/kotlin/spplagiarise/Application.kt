package spplagiarise
import spplagiarise.obfuscation.util.nameIdCounter
import spplagiarise.obfuscation.filters.syntheticVariableCounter
import spplagiarise.ast.ProgramFacts

import org.eclipse.jdt.core.dom.AST
import spplagiarise.ast.IdentifierVisitor
import spplagiarise.ast.KnownTypeLibrary
import spplagiarise.cdi.ObfuscatorContext
import spplagiarise.config.Configuration
import spplagiarise.document.ConfigDocument
import spplagiarise.document.ISerializer
import spplagiarise.dst.DSTProducer
import spplagiarise.dst.clone
import spplagiarise.naming.DeferredNameContext
import spplagiarise.obfuscation.DSTObfuscatorFilterFactory
import spplagiarise.obfuscation.Obfuscator
import spplagiarise.parser.BindingFinder
import spplagiarise.parser.Parser
import spplagiarise.printing.JavaOutputWriter
import spplagiarise.util.IFileUtils
import spplagiarise.util.IRandomGenerator
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.time.Instant
import javax.tools.ToolProvider
import jakarta.enterprise.inject.spi.BeanManager
import jakarta.enterprise.inject.spi.CDI
import jakarta.inject.Inject
import jakarta.inject.Singleton
import kotlin.streams.toList

@Singleton
class Application {

    @Inject
    lateinit var configuration: Configuration

    @Inject
    lateinit var serializer: ISerializer

    @Inject
    lateinit var fileUtils: IFileUtils

    @Inject
    lateinit var nameContext: DeferredNameContext

    @Inject
    lateinit var knownTypes: KnownTypeLibrary

    @Inject
    lateinit var idVisitor: IdentifierVisitor

    @Inject
    lateinit var filterFactory: DSTObfuscatorFilterFactory

    @Inject
    lateinit var javaWriter: JavaOutputWriter

    @Inject
    lateinit var obfContext: ObfuscatorContext

    @Inject
    lateinit var random: IRandomGenerator

    @Inject
    lateinit var facts: ProgramFacts

    private var seed: Long = 0

    /** Generates the copies, and gives how many of them could not be. */
    fun run(args: Array<String>): Int {
        if (args.count() != 1)
            throw IllegalArgumentException("Usage: JObfuscate <path to config file>")

        val arg = args[0]
        val configPath = Paths.get(arg)
        loadConfiguration(configPath)

        val sources = fileUtils.listFiles(configuration.inputRoot, ".java")
        require(sources.isNotEmpty()) { "There are no .java files in ${configuration.inputRoot}" }
        val directories = fileUtils.listDirectories(configuration.inputRoot)

        val cus = Parser.parse(sources, configuration.libs, directories)
        val problems = cus.flatMap { cu -> cu.cu.problems.filter { it.isError }.map { "${cu.sourcePath.fileName}:${it.sourceLineNumber}: ${it.message}" } }
        require(problems.isEmpty()) { "The input does not compile:\n" + problems.joinToString("\n") }

        val bindings = BindingFinder().find(cus.map { it.cu })
        cus.forEach { it.cu.accept(idVisitor) }
        facts.learn(cus.map { it.cu })
        loadKnownTypes(cus.first().cu.ast)

        var failed = 0
        for (index in 0 until configuration.copies) {
            val name = index.toString()
            var attempt = 0
            var reason: String? = null
            do {
                // Each copy, and each attempt at one, can be made again by itself
                random.setSeed(seed + index * ATTEMPTS + attempt)
                syntheticVariableCounter.set(0)
                nameIdCounter.set(0)
                reason = try {
                    obfContext.use {
                        val producer = DSTProducer(bindings, nameContext)
                        val dstcus = cus.map { producer.evaluateCompilationUnit(it.cu) }
                        Obfuscator(dstcus, filterFactory.produceObfuscators()).run()
                        javaWriter.write(dstcus, name)
                    }
                    if (configuration.verify) compilationErrors(configuration.outputRoot.resolve(name)) else null
                } catch (e: Exception) {
                    if (e is IllegalArgumentException && e.message?.startsWith("Unknown filters") == true) throw e
                    if (System.getProperty("spplagiarise.debug") != null) e.printStackTrace()
                    e.toString()
                }
                if (reason != null) delete(configuration.outputRoot.resolve(name))
            } while (reason != null && ++attempt < ATTEMPTS)

            if (reason == null) println("Generated clone ${index + 1} of ${configuration.copies}")
            else {
                failed++
                System.err.println("Could not generate clone ${index + 1} in $ATTEMPTS attempts: $reason")
            }
        }

        println("Done.")
        return failed
    }

    /** The first error of compiling a copy, if there is one. */
    private fun compilationErrors(copy: Path): String? {
        val compiler = ToolProvider.getSystemJavaCompiler() ?: throw IllegalStateException("Verifying copies needs a JDK")
        val classes = Files.createTempDirectory("spplagiarise")
        try {
            val files = fileUtils.listFiles(copy, ".java").map { it.toString() }
            val classpath = configuration.libs.joinToString(File.pathSeparator)
            val errors = ByteArrayOutputStream()
            val options = listOf("-proc:none", "-nowarn", "-encoding", "UTF-8", "-d", classes.toString()) + (if (classpath.isEmpty()) emptyList() else listOf("-cp", classpath))
            val status = compiler.run(null, OutputStream.nullOutputStream(), errors, *(options + files).toTypedArray())
            return if (status == 0) null else errors.toString().lineSequence().firstOrNull { "error:" in it }?.substringAfter("error: ") ?: "does not compile"
        } finally {
            delete(classes)
        }
    }

    private fun delete(path: Path) {
        if (Files.exists(path)) Files.walk(path).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) } }
    }

    private fun loadConfiguration(configPath: Path) {
        if (!Files.exists(configPath))
            throw IllegalArgumentException("Config file '${configPath}' does not exist")

        val configDocument = serializer.read(configPath, ConfigDocument::class)
        require(configDocument.copies >= 0) { "copies must not be negative" }
        require(configDocument.randomWeight in 0..100) { "randomWeight must be from 0 to 100" }
        require(configDocument.synonyms == "online" || configDocument.synonyms == "cached") { "synonyms must be online or cached" }

        val root = configPath.toAbsolutePath().normalize().parent

        val inputRoot = root.resolve(configDocument.input).normalize()
        val outputRoot = root.resolve(configDocument.output).normalize()

        val libRoot = root.resolve(configDocument.libs)
        val libs = if (Files.isDirectory(libRoot)) fileUtils.listFiles(libRoot, ".jar") else emptyList()

        if (!Files.exists(inputRoot) || !Files.isDirectory(inputRoot))
            throw IllegalArgumentException("The input root must be folder")

        // As it is emptied first, the output must be nothing else
        require(!inputRoot.startsWith(outputRoot) && !outputRoot.startsWith(inputRoot)) { "The output must be apart from the input" }
        require(!root.startsWith(outputRoot)) { "The output must not contain the configuration" }
        val marker = outputRoot.resolve(MARKER)
        if (Files.exists(outputRoot)) {
            val empty = Files.list(outputRoot).use { it.findAny().isEmpty }
            require(empty || Files.exists(marker)) { "The output $outputRoot has files that SPPlagiarise did not make, so is not emptied" }
            delete(outputRoot)
        }

        Files.createDirectories(outputRoot)
        Files.createFile(marker)

        configuration.apply {
            this.root = root

            this.inputRoot = inputRoot
            this.outputRoot = outputRoot
            this.libs = libs

            this.copies = configDocument.copies
            this.extreme = configDocument.extreme

            this.l1 = configDocument.l1
            this.l2 = configDocument.l2
            this.l3 = configDocument.l3
            this.l4 = configDocument.l4
            this.l5 = configDocument.l5
            this.filters = configDocument.filters
            this.cachedSynonymsOnly = configDocument.synonyms == "cached"
            this.verify = configDocument.verify
        }

        seed = configDocument.seed ?: Instant.now().epochSecond
        random.setWeight(configDocument.randomWeight)
    }

    private companion object {
        const val ATTEMPTS = 10
        const val MARKER = ".spplagiarise"
    }

    private fun loadKnownTypes(ast: AST) {
        knownTypes.charType = ast.resolveWellKnownType("char")
        knownTypes.doubleType = ast.resolveWellKnownType("double")
        knownTypes.intType = ast.resolveWellKnownType("int")
        knownTypes.stringType = ast.resolveWellKnownType("java.lang.String")
        knownTypes.voidType = ast.resolveWellKnownType("void")
        knownTypes.booleanType = ast.resolveWellKnownType("boolean")
    }
}