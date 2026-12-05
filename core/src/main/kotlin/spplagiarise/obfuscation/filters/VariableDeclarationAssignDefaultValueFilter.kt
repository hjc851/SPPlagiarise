package spplagiarise.obfuscation.filters
import org.eclipse.jdt.core.dom.IBinding
import spplagiarise.dst.visitor.walk
import spplagiarise.dst.visitor.DSTNodeVisitor

import org.eclipse.jdt.core.dom.ITypeBinding
import spplagiarise.analytics.IAnalyticContext
import spplagiarise.config.Configuration
import spplagiarise.dst.*
import spplagiarise.obfuscation.DSTObfuscatorFilter
import spplagiarise.util.IRandomGenerator
import jakarta.inject.Inject
import jakarta.inject.Singleton

@Singleton
class VariableDeclarationAssignDefaultValueFilter : DSTObfuscatorFilter {

    @Inject
    private lateinit var analyticContext: IAnalyticContext

    @Inject
    private lateinit var random: IRandomGenerator

    @Inject
    private lateinit var config: Configuration

    /** Locals that code in a lambda or class within its method refers to are left, as they have to stay effectively final. */
    override fun visitDSTLocalVariableDeclarationGroup(node: DSTLocalVariableDeclarationGroup) {
        if (node.isFinal) return
        if (!config.extreme && !random.randomBoolean()) return
        val captured = capturedIn(node)
        for (vardecl in node.variables) {
            if (vardecl.initialiser == null && vardecl.extraDimensions == 0 && vardecl.name.binding !in captured) {
                analyticContext.makeModification(this::class)
                vardecl.initialiser = defaultValueFor(node.type.binding).also { it.parent = vardecl }
            }
        }
    }

    /**
     * A field initialiser runs where it is written, so would undo anything assigned to the field before it:
     * by an initialiser or another field before it, or by a superclass's constructor.
     */
    override fun visitDSTFieldGroup(node: DSTFieldGroup) {
        val owner = node.parent as? DSTTypeDeclaration ?: return
        if (owner is DSTClassOrInterfaceTypeDeclaration && owner.extends != null) return
        val before = owner.bodyDeclarations.takeWhile { it !== node }
        if (before.any { it is DSTInitialiser || (it is DSTFieldGroup && it.fields.any { field -> field.initialiser != null && field.initialiser !is DSTLiteral }) }) return
        if (!config.extreme && !random.randomBoolean()) return
        for (field in node.fields) {
            if (field.initialiser == null && !node.modifiers.isFinal && field.extraDimensions == 0) {
                analyticContext.makeModification(this::class)
                field.initialiser = defaultValueFor(node.type.binding).also { it.parent = field }
            }
        }
    }

    private fun capturedIn(node: DSTNode): Set<IBinding> {
        var scope: DSTNode? = node.parent
        while (scope != null && scope !is DSTMethodDeclaration && scope !is DSTConstructorDeclaration && scope !is DSTInitialiser && scope !is DSTLambdaExpression) scope = scope.parent
        val captured = mutableSetOf<IBinding>()
        val root = scope ?: return captured
        root.walk(object : DSTNodeVisitor {
            override fun visitDSTDeferredSimpleName(node: DSTDeferredSimpleName) {
                var current = node.parent
                while (current != null && current !== root) {
                    if (current is DSTLambdaExpression || current is DSTAnonymousClassBody || current is DSTTypeDeclarationStatement) { captured.add(node.binding); return }
                    current = current.parent
                }
            }
        })
        return captured
    }

    private fun defaultValueFor(type: ITypeBinding): DSTLiteral {
        return when (type.qualifiedName) {
            "char" -> DSTCharLiteral(type, "'\\0'")
            "boolean" -> DSTBooleanLiteral(type, false)
            "byte", "short", "int" -> DSTNumberLiteral(type, "0")
            "long" -> DSTNumberLiteral(type, "0L")
            "float" -> DSTNumberLiteral(type, "0.0f")
            "double" -> DSTNumberLiteral(type, "0.0")
            else -> DSTNullLiteral(type)
        }
    }
}
