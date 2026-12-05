package spplagiarise.obfuscation.util

import org.eclipse.jdt.core.dom.ITypeBinding
import org.eclipse.jdt.core.dom.IVariableBinding
import spplagiarise.dst.*
import spplagiarise.dst.visitor.DSTNodeVisitor
import spplagiarise.dst.visitor.walk

/** What a rewrite needs to know to keep what a program does. */
object Rewriting {
    /** Whether evaluating an expression again has no effect, and gives the same value as long as nothing is assigned. */
    fun isRepeatable(node: DSTNode?): Boolean = when (node) {
        is DSTName -> node.binding is IVariableBinding
        is DSTLiteral, is DSTThisExpression -> true
        is DSTParenthesisedExpression -> isRepeatable(node.expr)
        is DSTFieldAccessExpression -> node.scope == null || isRepeatable(node.scope)
        is DSTArrayAccess -> isRepeatable(node.array) && isRepeatable(node.index)
        else -> false
    }

    /** [expression] as a value of [type], in parentheses so that it can be an operand of anything. */
    fun castTo(type: ITypeBinding, expression: DSTExpressionOrName, types: DSTTypeFactory): DSTExpression =
        DSTParenthesisedExpression(type, DSTCastExpression(type, DSTParenthesisedExpression(type, expression), types.produceTypeFromBinding(type)))

    fun parenthesised(expression: DSTExpressionOrName): DSTExpressionOrName =
        if (expression is DSTName || expression is DSTLiteral || expression is DSTParenthesisedExpression) expression
        else DSTParenthesisedExpression((expression as? DSTExpression)?.typeBinding ?: expression.typeOrNull()!!, expression)

    private fun DSTExpressionOrName.typeOrNull(): ITypeBinding? = when (this) {
        is DSTExpression -> typeBinding
        is DSTName -> (binding as? IVariableBinding)?.type
        else -> null
    }

    /** The statements that a `break` or `continue` without a label leaves, so that those within them do not count. */
    fun isLoopOrSwitch(node: DSTNode) = node is DSTForStatement || node is DSTForEachStatement || node is DSTWhileStatement ||
        node is DSTDoWhileStatement || node is DSTSwitchStatement

    /** Whether a jump within [root] would leave it, other than by returning or throwing: a break, continue or yield. */
    fun hasJumpOut(root: DSTNode, includeContinue: Boolean = true, includeBreak: Boolean = true): Boolean {
        var found = false
        fun inside(node: DSTNode): Boolean {
            var current = node.parent
            while (current != null && current !== root) {
                if (isLoopOrSwitch(current)) return true
                current = current.parent
            }
            return false
        }
        root.walk(object : DSTNodeVisitor {
            override fun visitDSTBreakStatement(node: DSTBreakStatement) { if (includeBreak && (node.label != null || !inside(node))) found = true }
            override fun visitDSTContinueStatement(node: DSTContinueStatement) { if (includeContinue && (node.label != null || !inside(node))) found = true }
            override fun visitDSTYieldStatement(node: DSTYieldStatement) {
                var current = node.parent
                while (current != null && current !== root && current !is DSTSwitchExpression) current = current.parent
                if (current !is DSTSwitchExpression) found = true
            }
        })
        return found
    }

    /** The names of the methods, or of the fields, of the types in a file, including what they inherit, which a static import cannot be of. */
    fun memberNames(unit: DSTCompilationUnit, methods: Boolean): Set<String> {
        val names = mutableSetOf<String>()
        val seen = mutableSetOf<String>()
        fun add(type: ITypeBinding?) {
            if (type == null || !seen.add(type.erasure.key)) return
            if (methods) type.declaredMethods.forEach { names.add(it.name) } else type.declaredFields.forEach { names.add(it.name) }
            add(type.superclass)
            type.interfaces.forEach { add(it) }
        }
        // Which interfaces have as well
        if (methods) names.addAll(OBJECT_METHODS)
        unit.walk(object : DSTNodeVisitor {
            override fun visitDSTClassOrInterfaceTypeDeclaration(node: DSTClassOrInterfaceTypeDeclaration) = add(node.binding)
            override fun visitDSTEnumTypeDeclaration(node: DSTEnumTypeDeclaration) = add(node.binding)
            override fun visitDSTAnonymousClassBody(node: DSTAnonymousClassBody) = add(node.type)
        })
        return names
    }

    private val OBJECT_METHODS = setOf("equals", "hashCode", "toString", "getClass", "notify", "notifyAll", "wait", "clone", "finalize")

    /** Whether a static import of [name] from [owner] could be taken for that of another. */
    fun importClashes(unit: DSTCompilationUnit, owner: ITypeBinding, name: String, methods: Boolean): Boolean {
        if (name in memberNames(unit, methods)) return true
        return unit.imports.any { import ->
            when (import) {
                is DSTStaticMethodImportDeclaration -> methods && import.binding.name == name && !import.binding.declaringClass.erasure.isEqualTo(owner.erasure)
                is DSTStaticFieldImportDeclaration -> !methods && import.binding.name == name && !import.binding.declaringClass.erasure.isEqualTo(owner.erasure)
                is DSTStaticAsterixImportDeclaration -> !import.binding.erasure.isEqualTo(owner.erasure) &&
                    (if (methods) import.binding.declaredMethods.any { it.name == name } else import.binding.declaredFields.any { it.name == name })
                else -> false
            }
        }
    }
}
