package spplagiarise.obfuscation.filters
import spplagiarise.dst.TypeDeclarationType
import spplagiarise.dst.DSTClassOrInterfaceTypeDeclaration
import spplagiarise.ast.ProgramFacts

import spplagiarise.analytics.IAnalyticContext
import spplagiarise.config.Configuration
import spplagiarise.dst.DSTMethodDeclaration
import spplagiarise.obfuscation.DSTObfuscatorFilter
import spplagiarise.util.IRandomGenerator
import jakarta.inject.Inject
import jakarta.inject.Singleton

@Singleton
class SynchroniserObfuscatorFilter : DSTObfuscatorFilter {

    @Inject
    private lateinit var analyticContext: IAnalyticContext

    @Inject
    private lateinit var random: IRandomGenerator

    @Inject
    private lateinit var config: Configuration

    @Inject
    private lateinit var facts: ProgramFacts

    /** Only where there is one thread, as otherwise what a method waits for and holds onto could change. */
    override fun visitDSTMethodDeclaration(node: DSTMethodDeclaration) {
        if (facts.usesThreads) return
        if (node.modifiers.isDefault || (node.parent as? DSTClassOrInterfaceTypeDeclaration)?.declarationType == TypeDeclarationType.INTERFACE) return
        if (!config.extreme && !random.randomBoolean()) return
        val body = node.body
        if (body != null) {
            analyticContext.makeModification(this::class)
            node.modifiers.isSynchronised = true
        }
    }
}