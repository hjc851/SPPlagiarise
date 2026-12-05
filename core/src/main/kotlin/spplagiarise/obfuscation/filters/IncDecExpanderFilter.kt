package spplagiarise.obfuscation.filters

import org.eclipse.jdt.core.dom.PostfixExpression

import spplagiarise.obfuscation.util.Rewriting

import spplagiarise.obfuscation.util.DSTTypeFactory

import org.eclipse.jdt.core.dom.Assignment
import org.eclipse.jdt.core.dom.InfixExpression
import org.eclipse.jdt.core.dom.PrefixExpression
import spplagiarise.analytics.IAnalyticContext
import spplagiarise.ast.KnownTypeLibrary
import spplagiarise.config.Configuration
import spplagiarise.dst.*
import spplagiarise.obfuscation.DSTObfuscatorFilter
import spplagiarise.util.IRandomGenerator
import jakarta.inject.Inject
import jakarta.inject.Singleton

@Singleton
class IncDecExpanderFilter: DSTObfuscatorFilter {

    @Inject
    private lateinit var analyticContext: IAnalyticContext

    @Inject
    private lateinit var knownTypeLibrary: KnownTypeLibrary

    @Inject
    private lateinit var random: IRandomGenerator

    @Inject
    private lateinit var config: Configuration

    @Inject
    private lateinit var types: DSTTypeFactory

    override fun visitDSTPrefixExpression(node: DSTPrefixExpression) {
        when (node.operator) {
            PrefixExpression.Operator.INCREMENT -> expand(node, node.expression, InfixExpression.Operator.PLUS)
            PrefixExpression.Operator.DECREMENT -> expand(node, node.expression, InfixExpression.Operator.MINUS)
            else -> {}
        }
    }

    override fun visitDSTPostfixExpression(node: DSTPostfixExpression) {
        when (node.operator) {
            PostfixExpression.Operator.INCREMENT -> expand(node, node.expression, InfixExpression.Operator.PLUS)
            PostfixExpression.Operator.DECREMENT -> expand(node, node.expression, InfixExpression.Operator.MINUS)
            else -> {}
        }
    }

    /** `x++` and `++x` are `x = (T) (x + 1)` where their value is not used, and as long as x can be evaluated twice. */
    private fun expand(node: DSTExpression, operand: DSTExpressionOrName, operator: InfixExpression.Operator) {
        val parent = node.parent
        if (parent !is DSTExpressionStatement) return
        if (!Rewriting.isRepeatable(operand)) return
        if (!config.extreme && !random.randomBoolean()) return

        val type = node.typeBinding
        val sum = DSTSingleInfixExpression(type, operator, operand.clone(), DSTNumberLiteral(knownTypeLibrary.intType, "1"))
        parent.replace(node, DSTAssignment(type, Assignment.Operator.ASSIGN, operand, Rewriting.castTo(type, sum, types)))
        analyticContext.makeModification(this::class)
    }
}
