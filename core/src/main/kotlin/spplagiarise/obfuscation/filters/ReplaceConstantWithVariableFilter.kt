package spplagiarise.obfuscation.filters
import spplagiarise.dst.TypeDeclarationType

import org.eclipse.jdt.core.dom.SwitchCase
import spplagiarise.analytics.IAnalyticContext
import spplagiarise.config.Configuration
import spplagiarise.dst.*
import spplagiarise.obfuscation.DSTObfuscatorFilter
import spplagiarise.obfuscation.util.DSTTypeFactory
import spplagiarise.util.IRandomGenerator
import java.util.concurrent.atomic.AtomicInteger
import jakarta.inject.Inject

/** Numbers the fields that are added, starting again with each copy. */
val syntheticVariableCounter = AtomicInteger(0)

class ReplaceConstantWithVariableFilter: DSTObfuscatorFilter {
    @Inject
    private lateinit var analyticContext: IAnalyticContext

    @Inject
    private lateinit var typeFactory: DSTTypeFactory

    @Inject
    private lateinit var random: IRandomGenerator

    @Inject
    private lateinit var config: Configuration

    /**
     * The type to declare a constant in for a literal in a method, from where it is. Not for one in an inner class,
     * whose fields could not be static, an interface, whose fields cannot be private, or in what initialises an
     * enum constant, which cannot refer to a static field.
     */
    private fun target(literal: DSTNode): DSTTypeDeclaration? {
        var inMethod = false
        var node = literal.parent ?: return null
        while (node !is DSTTypeDeclaration) {
            if (node is DSTEnumConstant) return null
            if (node is DSTMethodDeclaration) inMethod = true
            node = node.parent ?: return null
        }
        if (!inMethod || node.binding.declaringClass != null) return null
        return when (node) {
            is DSTClassOrInterfaceTypeDeclaration -> node.takeIf { it.declarationType == TypeDeclarationType.CLASS }
            is DSTEnumTypeDeclaration -> node
            else -> null
        }
    }

    //  Literals

    override fun visitDSTBooleanLiteral(node: DSTBooleanLiteral) {
        val currentType = target(node) ?: return
        if (node.parent is DSTSyntheticField) return
        if (!config.extreme && !random.randomBoolean()) return

        val name = DSTSyntheticName("syn" + "X" + syntheticVariableCounter.getAndIncrement() + node.typeBinding.name, node.typeBinding)
        val field = DSTSyntheticField(name.clone(), typeFactory.produceTypeFromBinding(node.typeBinding), node.clone())

        node.parent!!.replace(node, name)
        val body = currentType.bodyDeclarations.toMutableList()
        body.add(0, field)
        currentType.bodyDeclarations = body
        analyticContext.makeModification(this::class)
    }

    override fun visitDSTCharLiteral(node: DSTCharLiteral) {
        val currentType = target(node) ?: return
        if (node.parent is DSTSyntheticField) return
        if (!config.extreme && !random.randomBoolean()) return
//        if (node.parent is SwitchCase) return

        val name = DSTSyntheticName("syn" + "X" + syntheticVariableCounter.getAndIncrement() + node.typeBinding.name, node.typeBinding)
        val field = DSTSyntheticField(name.clone(), typeFactory.produceTypeFromBinding(node.typeBinding), node.clone())

        node.parent!!.replace(node, name)
        val body = currentType.bodyDeclarations.toMutableList()
        body.add(0, field)
        currentType.bodyDeclarations = body
        analyticContext.makeModification(this::class)
    }

    override fun visitDSTNumberLiteral(node: DSTNumberLiteral) {
        val currentType = target(node) ?: return
        if (node.parent is DSTSyntheticField) return
        if (!config.extreme && !random.randomBoolean()) return
//        if (node.parent is SwitchCase) return

        val name = DSTSyntheticName("syn" + "X" + syntheticVariableCounter.getAndIncrement() + node.typeBinding.name, node.typeBinding)
        val field = DSTSyntheticField(name.clone(), typeFactory.produceTypeFromBinding(node.typeBinding), node.clone())

        node.parent!!.replace(node, name)
        val body = currentType.bodyDeclarations.toMutableList()
        body.add(0, field)
        currentType.bodyDeclarations = body
        analyticContext.makeModification(this::class)
    }

    override fun visitDSTStringLiteral(node: DSTStringLiteral) {
        val currentType = target(node) ?: return
        if (node.parent is DSTSyntheticField) return
        if (!config.extreme && !random.randomBoolean()) return
//        if (node.parent is SwitchCase) return

        val name = DSTSyntheticName("syn" + "X" + syntheticVariableCounter.getAndIncrement() + node.typeBinding.name, node.typeBinding)
        val field = DSTSyntheticField(name.clone(), typeFactory.produceTypeFromBinding(node.typeBinding), node.clone())

        node.parent!!.replace(node, name)
        val body = currentType.bodyDeclarations.toMutableList()
        body.add(0, field)
        currentType.bodyDeclarations = body
        analyticContext.makeModification(this::class)
    }

}