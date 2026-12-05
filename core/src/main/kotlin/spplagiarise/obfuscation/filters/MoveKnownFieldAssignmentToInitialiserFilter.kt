package spplagiarise.obfuscation.filters

import org.eclipse.jdt.core.dom.Assignment
import spplagiarise.analytics.IAnalyticContext
import spplagiarise.config.Configuration
import spplagiarise.dst.*
import spplagiarise.obfuscation.DSTObfuscatorFilter
import spplagiarise.util.IRandomGenerator
import jakarta.inject.Inject
import jakarta.inject.Singleton

@Singleton
class MoveKnownFieldAssignmentToInitialiserFilter : DSTObfuscatorFilter {

    @Inject
    private lateinit var analyticContext: IAnalyticContext

    @Inject
    private lateinit var random: IRandomGenerator

    @Inject
    private lateinit var config: Configuration

    /**
     * `int x = e;` is `int x; { x = e; }`, the initialiser just after the field, so that everything is
     * initialised in the same order. Not of interfaces, whose fields are constants.
     */
    override fun visitDSTClassOrInterfaceTypeDeclaration(node: DSTClassOrInterfaceTypeDeclaration) {
        if (node.declarationType == TypeDeclarationType.INTERFACE) return
        if (!config.extreme && !random.randomBoolean()) return

        val declarations = mutableListOf<DSTBodyDeclaration>()
        for (declaration in node.bodyDeclarations) {
            declarations.add(declaration)
            if (declaration !is DSTFieldGroup || declaration.modifiers.isFinal || declaration.type.binding.isArray) continue

            val assignments = mutableListOf<DSTStatement>()
            for (field in declaration.fields) {
                val initialiser = field.initialiser ?: continue
                if (field.extraDimensions > 0 || initialiser is DSTArrayInitialiser) continue
                field.initialiser = null
                assignments.add(DSTExpressionStatement(DSTAssignment(declaration.type.binding, Assignment.Operator.ASSIGN, field.name.clone(), initialiser)))
                analyticContext.makeModification(this::class)
            }
            if (assignments.isNotEmpty()) declarations.add(DSTInitialiser(declaration.modifiers.isStatic, DSTBlockStatement(assignments)).also { it.parent = node })
        }
        node.bodyDeclarations = declarations
    }
}
