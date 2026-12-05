package spplagiarise.obfuscation.filters
import spplagiarise.ast.ProgramFacts

import spplagiarise.analytics.IAnalyticContext
import spplagiarise.config.Configuration
import spplagiarise.dst.*
import spplagiarise.obfuscation.DSTObfuscatorFilter
import spplagiarise.util.IRandomGenerator
import spplagiarise.util.searchOverridenMethod
import jakarta.inject.Inject
import jakarta.inject.Singleton

@Singleton
class ChangeAccessModifiersFilter : DSTObfuscatorFilter {

    @Inject
    private lateinit var analyticContext: IAnalyticContext

    @Inject
    private lateinit var random: IRandomGenerator
    
    @Inject
    private lateinit var config: Configuration

    @Inject
    private lateinit var facts: ProgramFacts

    override fun visitDSTClassOrInterfaceTypeDeclaration(node: DSTClassOrInterfaceTypeDeclaration) {
        if (!config.extreme && !random.randomBoolean()) return

        if (node.accessModifier != AccessModifier.PUBLIC) {
            if (node.parent is DSTCompilationUnit) {
                val parent = node.parent as DSTCompilationUnit
                if (parent.types.size == 1) {
                    node.accessModifier = AccessModifier.PUBLIC
                    analyticContext.makeModification(this::class)
                }
            }
        }
    }

    override fun visitDSTEnumTypeDeclaration(node: DSTEnumTypeDeclaration) {
        if (!config.extreme && !random.randomBoolean()) return
        if (node.accessModifier != AccessModifier.PUBLIC) {
            node.accessModifier = AccessModifier.PUBLIC
            analyticContext.makeModification(this::class)
        }
    }

    override fun visitDSTAnnotationTypeDeclaration(node: DSTAnnotationTypeDeclaration) {
        if (!config.extreme && !random.randomBoolean()) return
        if (node.accessModifier != AccessModifier.PUBLIC) {
            node.accessModifier = AccessModifier.PUBLIC
            analyticContext.makeModification(this::class)
        }
    }

    override fun visitDSTFieldGroup(node: DSTFieldGroup) {
        if (!config.extreme && !random.randomBoolean()) return
        if (node.accessModifier != AccessModifier.PUBLIC) {
            node.accessModifier = AccessModifier.PUBLIC
            analyticContext.makeModification(this::class)
        }
    }

    override fun visitDSTConstructorDeclaration(node: DSTConstructorDeclaration) {
        // Those of an enum cannot be public
        if (node.parent is DSTEnumTypeDeclaration) return
        if (!config.extreme && !random.randomBoolean()) return
        if (node.accessModifier != AccessModifier.PUBLIC) {
            node.accessModifier = AccessModifier.PUBLIC
            analyticContext.makeModification(this::class)
        }
    }

    override fun visitDSTMethodDeclaration(node: DSTMethodDeclaration) {
        if (!config.extreme && !random.randomBoolean()) return
        // A private method that became public could be overridden, and one that is overridden would have to be
        // overridden by public ones
        if (node.accessModifier == AccessModifier.PRIVATE) return
        if (node.binding.methodDeclaration.key in facts.overridden) return
        if (node.accessModifier != AccessModifier.PUBLIC && node.binding.searchOverridenMethod() == null && !node.modifiers.isAbstract) {
            node.accessModifier = AccessModifier.PUBLIC
            analyticContext.makeModification(this::class)
        }
    }
}