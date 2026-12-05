package spplagiarise.obfuscation.util

import spplagiarise.util.IRandomGenerator

import spplagiarise.config.Configuration

import org.eclipse.jdt.core.dom.IVariableBinding
import org.eclipse.jdt.core.dom.InfixExpression
import spplagiarise.analytics.IAnalyticContext
import spplagiarise.ast.KnownTypeLibrary
import spplagiarise.dst.*
import spplagiarise.obfuscation.DSTObfuscatorFilter
import jakarta.inject.Inject
import jakarta.inject.Singleton

@Singleton
class SwitchToIfFilter: DSTObfuscatorFilter {
    @Inject
    private lateinit var analyticContext: IAnalyticContext

    @Inject
    private lateinit var knownTypes: KnownTypeLibrary

    @Inject
    private lateinit var random: IRandomGenerator

    @Inject
    private lateinit var config: Configuration

    private class Group(val labels: List<DSTSwitchCase>, val body: List<DSTStatement>) {
        val isDefault get() = labels.any { it.isDefault }
    }

    /**
     * A switch whose cases each end by leaving it is a chain of ifs, as long as the value switched on can be
     * evaluated again. Strings are compared with equals. Switches on enums and boxes are left as they are.
     */
    override fun visitDSTSwitchStatement(node: DSTSwitchStatement) {
        val selector = node.expression
        if (!Rewriting.isRepeatable(selector)) return
        val type = when (selector) {
            is DSTExpression -> selector.typeBinding
            is DSTName -> (selector.binding as IVariableBinding).type
            else -> return
        }
        val isString = type.qualifiedName == "java.lang.String"
        if (!type.isPrimitive && !isString) return

        // Cases with arrows neither fall through nor break, and are left to be
        if (node.statements.any { it is DSTSwitchCase && it.isArrow }) return
        val groups = groups(node.statements) ?: return
        if (groups.none { !it.isDefault }) return
        // A default that is not last would be fallen into or out of in a way that the chain cannot do
        if (groups.dropLast(1).any { it.isDefault }) return

        val bodies = groups.mapIndexed { index, group -> leftBy(group.body, index == groups.size - 1) ?: return }
        if (!config.extreme && !random.randomBoolean()) return

        var chain: DSTStatement? = null
        for (index in groups.indices.reversed()) {
            val group = groups[index]
            val block = DSTBlockStatement(bodies[index])
            chain = if (group.isDefault) block else DSTIfStatement(condition(group, selector, isString), block, chain)
        }

        node.parent!!.replace(node, chain!!)
        analyticContext.makeModification(this::class)
    }

    /** The cases, with labels that have no statements of their own joined to those that follow. */
    private fun groups(statements: List<DSTStatement>): List<Group>? {
        val groups = mutableListOf<Group>()
        var labels = mutableListOf<DSTSwitchCase>()
        var body = mutableListOf<DSTStatement>()
        for (statement in statements) {
            if (statement is DSTSwitchCase) {
                if (body.isNotEmpty()) { groups.add(Group(labels, body)); labels = mutableListOf(); body = mutableListOf() }
                labels.add(statement)
            } else {
                if (labels.isEmpty()) return null
                body.add(statement)
            }
        }
        if (labels.isNotEmpty()) groups.add(Group(labels, body))
        return groups
    }

    /**
     * The statements of a case without the break that ends it, or null if they could fall through or break
     * from elsewhere. The last case may fall out of the switch.
     */
    private fun leftBy(body: List<DSTStatement>, isLast: Boolean): List<DSTStatement>? {
        val last = body.lastOrNull()
        val statements = when {
            last is DSTBreakStatement && last.label == null -> body.dropLast(1)
            last is DSTReturnStatement || last is DSTThrowStatement -> body
            isLast -> body
            else -> return null
        }
        val block = DSTBlockStatement(statements.map { it })
        if (Rewriting.hasJumpOut(block, includeContinue = false)) return null
        statements.forEach { it.parent = null }
        return statements
    }

    private fun condition(group: Group, selector: DSTExpressionOrName, isString: Boolean): DSTExpressionOrName {
        val comparisons = group.labels.flatMap { it.expressions }.map { value ->
            if (isString) {
                val equals = knownTypes.stringType.declaredMethods.single { it.name == "equals" && it.parameterTypes.size == 1 }
                DSTMethodCall(knownTypes.booleanType, DSTKnownSimpleName("equals", equals), listOf(value), emptyList(), selector.clone(), equals)
            } else {
                DSTSingleInfixExpression(knownTypes.booleanType, InfixExpression.Operator.EQUALS, selector.clone(), Rewriting.parenthesised(value))
            }
        }
        return if (comparisons.size == 1) comparisons.single()
        else DSTMultiInfixExpression(knownTypes.booleanType, InfixExpression.Operator.CONDITIONAL_OR, comparisons)
    }
}
