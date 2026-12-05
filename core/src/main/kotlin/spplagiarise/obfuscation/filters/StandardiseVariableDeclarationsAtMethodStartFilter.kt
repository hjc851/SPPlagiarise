package spplagiarise.obfuscation.filters
import spplagiarise.dst.visitor.walk
import spplagiarise.dst.visitor.DSTNodeVisitor

import org.eclipse.jdt.core.dom.Assignment
import org.eclipse.jdt.core.dom.IVariableBinding
import spplagiarise.analytics.IAnalyticContext
import spplagiarise.config.Configuration
import spplagiarise.dst.*
import spplagiarise.obfuscation.DSTObfuscatorFilter
import spplagiarise.util.IRandomGenerator
import jakarta.inject.Inject
import jakarta.inject.Singleton

@Singleton
class StandardiseVariableDeclarationsAtMethodStartFilter :
    DSTObfuscatorFilter {

    @Inject
    private lateinit var analyticContext: IAnalyticContext

    @Inject
    private lateinit var random: IRandomGenerator

    @Inject
    private lateinit var config: Configuration

    override fun visitDSTBlockStatement(node: DSTBlockStatement) {
        if (!config.extreme && !random.randomBoolean()) return
        // A local type would be used before it is declared
        if (node.statements.any { it is DSTTypeDeclarationStatement }) return
        val statementsCopy = node.statements.toMutableList()
        val decls = mutableListOf<DSTLocalVariableDeclarationGroup>()

        // Not those of constants, which would no longer be, nor those of names declared within a block that
        // they would then be in scope of
        val inner = declaredWithin(node)
        val indicies = mutableListOf<Int>()
        node.statements.forEachIndexed { index, dstStatement ->
            if (dstStatement is DSTLocalVariableDeclarationGroup && !dstStatement.type.binding.isArray && !dstStatement.isFinal && !dstStatement.type.isVar &&
                dstStatement.variables.none { it.name.binding.name in inner })
                indicies.add(index)
        }

        indicies.reversed().forEach { index ->
            val decl = statementsCopy.removeAt(index) as DSTLocalVariableDeclarationGroup

            // Insert the original assignments at the original position
            for (variable in decl.variables.reversed()) {
                val initialiser = variable.initialiser
                if (initialiser != null && initialiser !is DSTArrayInitialiser) {
                    val type = if (initialiser is DSTName) (initialiser.binding as IVariableBinding).type else if (initialiser is DSTExpression) initialiser.typeBinding else TODO()
                    val assignment = DSTAssignment(type, Assignment.Operator.ASSIGN, variable.name.clone(), variable.initialiser!!)
                    variable.initialiser = null
                    statementsCopy.add(index, DSTExpressionStatement(assignment))
                }
            }

            decls.add(decl)
            analyticContext.makeModification(this::class)
        }

        decls.forEach {
            statementsCopy.add(0, it)
        }

        node.statements = statementsCopy
        statementsCopy.forEach { it.parent = node }
    }

    override fun visitDSTClassOrInterfaceTypeDeclaration(node: DSTClassOrInterfaceTypeDeclaration) {
        if (!config.extreme && !random.randomBoolean()) return
        val declsCopy = node.bodyDeclarations.toMutableList()
        val decls = mutableListOf<DSTFieldGroup>()

        val indicies = mutableListOf<Int>()
        // Only fields without initialisers, which run in the order they are written
        node.bodyDeclarations.forEachIndexed { index, dstBodyDeclaration ->
            if (dstBodyDeclaration is DSTFieldGroup && !dstBodyDeclaration.type.binding.isArray && dstBodyDeclaration.fields.all { it.initialiser == null })
                indicies.add(index)
        }

        indicies.reversed().forEach {
            decls.add(declsCopy.removeAt(it) as DSTFieldGroup)
        }

        decls.reversed().forEach {
            declsCopy.add(0, it)
        }

        node.bodyDeclarations = declsCopy
        analyticContext.makeModification(this::class)
    }

    /** The names of the variables that are declared in blocks within [block], rather than by its own statements. */
    private fun declaredWithin(block: DSTBlockStatement): Set<String> {
        val names = mutableSetOf<String>()
        for (statement in block.statements) {
            if (statement is DSTLocalVariableDeclarationGroup) continue
            statement.walk(object : DSTNodeVisitor {
                override fun visitDSTLocalVariableDeclaration(node: DSTLocalVariableDeclaration) { names.add(node.name.binding.name) }
                override fun visitDSTSingleVariableDeclaration(node: DSTSingleVariableDeclaration) { names.add(node.name.binding.name) }
                override fun visitDSTParameter(node: DSTParameter) { names.add(node.name.binding.name) }
                override fun visitDSTInstanceOfExpression(node: DSTInstanceOfExpression) { node.pattern?.let { names.add(it.binding.name) } }
            })
        }
        return names
    }
}
