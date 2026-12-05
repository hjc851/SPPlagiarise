package spplagiarise.obfuscation.filters

import spplagiarise.obfuscation.util.Rewriting

import spplagiarise.obfuscation.util.DSTTypeFactory

import org.eclipse.jdt.core.dom.Assignment
import org.eclipse.jdt.core.dom.InfixExpression
import spplagiarise.analytics.IAnalyticContext
import spplagiarise.config.Configuration
import spplagiarise.dst.DSTAssignment
import spplagiarise.dst.DSTExpressionStatement
import spplagiarise.dst.DSTSingleInfixExpression
import spplagiarise.dst.clone
import spplagiarise.obfuscation.DSTObfuscatorFilter
import spplagiarise.util.IRandomGenerator
import jakarta.inject.Inject
import jakarta.inject.Singleton

@Singleton
class CombinedAssignmentExpanderFilter: DSTObfuscatorFilter {

    @Inject
    private lateinit var analyticContext: IAnalyticContext

    @Inject
    private lateinit var random: IRandomGenerator

    @Inject
    private lateinit var config: Configuration

    @Inject
    private lateinit var types: DSTTypeFactory

    /** `x op= e` is `x = (T) (x op (e))`, where x is evaluated only once, so only if it can be twice. */
    override fun visitDSTAssignment(node: DSTAssignment) {
        if (node.parent == null || node.parent !is DSTExpressionStatement) return
        if (node.operator == Assignment.Operator.ASSIGN) return
        val equivalentOp = equivalentBinaryOperatorFor(node.operator) ?: return
        if (!Rewriting.isRepeatable(node.assignee)) return
        if (!config.extreme && !random.randomBoolean()) return

        val type = node.typeBinding
        val operation = DSTSingleInfixExpression(type, equivalentOp, node.assignee.clone(), Rewriting.parenthesised(node.expression))
        val value = if (type.isPrimitive) Rewriting.castTo(type, operation, types) else operation
        node.operator = Assignment.Operator.ASSIGN
        node.expression = value
        value.parent = node
        analyticContext.makeModification(this::class)
    }

    private fun equivalentBinaryOperatorFor(op: Assignment.Operator): InfixExpression.Operator? {
        return when (op) {
            Assignment.Operator.PLUS_ASSIGN -> InfixExpression.Operator.PLUS
            Assignment.Operator.MINUS_ASSIGN -> InfixExpression.Operator.MINUS
            Assignment.Operator.TIMES_ASSIGN -> InfixExpression.Operator.TIMES
            Assignment.Operator.DIVIDE_ASSIGN -> InfixExpression.Operator.DIVIDE
            Assignment.Operator.BIT_AND_ASSIGN -> InfixExpression.Operator.AND
            Assignment.Operator.BIT_OR_ASSIGN -> InfixExpression.Operator.OR
            Assignment.Operator.BIT_XOR_ASSIGN -> InfixExpression.Operator.XOR
            Assignment.Operator.REMAINDER_ASSIGN -> InfixExpression.Operator.REMAINDER
            Assignment.Operator.LEFT_SHIFT_ASSIGN -> InfixExpression.Operator.LEFT_SHIFT
            Assignment.Operator.RIGHT_SHIFT_SIGNED_ASSIGN -> InfixExpression.Operator.RIGHT_SHIFT_SIGNED
            Assignment.Operator.RIGHT_SHIFT_UNSIGNED_ASSIGN -> InfixExpression.Operator.RIGHT_SHIFT_UNSIGNED
            else -> null
        }
    }
}
