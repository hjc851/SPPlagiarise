package spplagiarise.obfuscation.util
import org.eclipse.jdt.core.dom.ITypeBinding
import org.eclipse.jdt.core.dom.PrefixExpression

import org.eclipse.jdt.core.dom.IVariableBinding
import spplagiarise.dst.*
import spplagiarise.dst.visitor.DSTNodeVisitor
import spplagiarise.dst.visitor.evaluate
import java.lang.reflect.Modifier
import jakarta.inject.Inject

class BlockExtractorValidator : DSTNodeVisitor {

    @Inject
    private lateinit var typeFactory: DSTTypeFactory

    private var methodsThrowExceptions = false

    fun blockCanBeExtracted(): Boolean {
        val assignsToButDoesntDeclare = assignedLocals.map { it.binding }.toSet() - declaredNames.map { it.binding }.toSet()

        // Generic types could not be named in the new method, and what lambdas refer to is not followed
        val generic = referencedNames.any { usesTypeVariable((it.binding as? IVariableBinding)?.type) }
        return (assignsToButDoesntDeclare.isEmpty() && !hasControlStatement && !methodsThrowExceptions && !generic && !hasUnsupported)
    }

    fun refactoredParameters(): List<DSTParameter> {

        val refNames = referencedNames.groupBy { it.binding }
                .map { it.value.first() }

        val decBindings = declaredNames.map { it.binding }
                .distinct()

        val parameters = refNames.filterNot { decBindings.contains(it.binding) }
                .filterNot { Modifier.isStatic(it.binding.modifiers) }
                .filterNot { (it.binding as IVariableBinding).isField }
                .filterNot { (it.binding as IVariableBinding).isEnumConstant }
                .map {
                    val binding = it.binding as IVariableBinding
                    typeFactory.produceTypeFromBinding(binding.type) to it.clone()
                }.map { DSTParameter(it.second, it.first, false, 0) }

        return parameters
    }

    private val assignedLocals = mutableSetOf<DSTSimpleName>()
    private val referencedNames = mutableSetOf<DSTSimpleName>()
    private val declaredNames = mutableSetOf<DSTSimpleName>()
    private var hasControlStatement = false
    private var hasUnsupported = false

    private fun usesTypeVariable(type: ITypeBinding?): Boolean = type != null &&
        (type.isTypeVariable || type.isWildcardType || type.isCapture || usesTypeVariable(type.elementType.takeIf { type.isArray }) || type.typeArguments.any { usesTypeVariable(it) })

    override fun visitDSTAssignment(node: DSTAssignment) {
        val assignee = node.assignee
        if (assignee is DSTSimpleName) {
            val binding = assignee.binding
            if (binding is IVariableBinding) {
                // A parameter is a local too, of which the extracted method would have a copy
                if (!binding.isEnumConstant && !binding.isField) {
                    assignedLocals.add(assignee)
                }
            }
        }
    }

    override fun visitDSTPrefixExpression(node: DSTPrefixExpression) {
        if (node.operator == PrefixExpression.Operator.INCREMENT || node.operator == PrefixExpression.Operator.DECREMENT) assigned(node.expression)
    }

    override fun visitDSTPostfixExpression(node: DSTPostfixExpression) = assigned(node.expression)

    private fun assigned(operand: DSTExpressionOrName) {
        val binding = (operand as? DSTSimpleName)?.binding as? IVariableBinding ?: return
        if (!binding.isEnumConstant && !binding.isField) assignedLocals.add(operand)
    }

    override fun visitDSTLambdaExpression(node: DSTLambdaExpression) {
        hasUnsupported = true
    }

    override fun visitDSTAnonymousClassBody(node: DSTAnonymousClassBody) {
        hasUnsupported = true
    }

    // What a local class refers to is not followed either
    override fun visitDSTTypeDeclarationStatement(node: DSTTypeDeclarationStatement) {
        hasUnsupported = true
    }

    override fun visitDSTMethodCall(node: DSTMethodCall) {
        if (node.binding.exceptionTypes.isNotEmpty())
            methodsThrowExceptions = true
    }

    //  Declarations

    override fun visitDSTLocalVariableDeclaration(node: DSTLocalVariableDeclaration) {
        declaredNames.add(node.name)
    }

    override fun visitDSTSingleVariableDeclaration(node: DSTSingleVariableDeclaration) {
        declaredNames.add(node.name)
    }

    override fun visitDSTInstanceOfExpression(node: DSTInstanceOfExpression) {
        node.pattern?.let { declaredNames.add(it) }
    }

    // Control Flow


    override fun visitDSTBreakStatement(node: DSTBreakStatement) {
        hasControlStatement = true
    }

    override fun visitDSTContinueStatement(node: DSTContinueStatement) {
        hasControlStatement = true
    }

    override fun visitDSTYieldStatement(node: DSTYieldStatement) {
        hasControlStatement = true
    }

    override fun visitDSTReturnStatement(node: DSTReturnStatement) {
        hasControlStatement = true
    }

    override fun visitDSTThrowStatement(node: DSTThrowStatement) {
        hasControlStatement = true
    }

    // Root block

    override fun visitDSTBlockStatement(node: DSTBlockStatement) {
        val referencedNames = node.evaluate(ExpressionBindingResolver)
        this.referencedNames.addAll(referencedNames)
    }
}