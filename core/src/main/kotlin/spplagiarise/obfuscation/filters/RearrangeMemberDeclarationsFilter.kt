package spplagiarise.obfuscation.filters
import spplagiarise.dst.*

import spplagiarise.analytics.IAnalyticContext
import spplagiarise.config.Configuration
import spplagiarise.dst.DSTClassOrInterfaceTypeDeclaration
import spplagiarise.obfuscation.DSTObfuscatorFilter
import spplagiarise.util.IRandomGenerator
import jakarta.inject.Inject
import jakarta.inject.Singleton

@Singleton
class RearrangeMemberDeclarationsFilter : DSTObfuscatorFilter {

    @Inject
    private lateinit var analyticContext: IAnalyticContext

    @Inject
    private lateinit var random: IRandomGenerator

    @Inject
    private lateinit var config: Configuration

    override fun visitDSTClassOrInterfaceTypeDeclaration(node: DSTClassOrInterfaceTypeDeclaration) {
        if (!config.extreme && !random.randomBoolean()) return

        // Fields and initialisers are run in the order they are written, so keep theirs
        fun isOrdered(declaration: DSTBodyDeclaration) = declaration is DSTFieldGroup || declaration is DSTInitialiser || declaration is DSTSyntheticField
        val ordered = node.bodyDeclarations.filter { isOrdered(it) }.iterator()
        node.bodyDeclarations = random.shuffle(node.bodyDeclarations).map { if (isOrdered(it)) ordered.next() else it }
        analyticContext.makeModification(this::class)
    }
}