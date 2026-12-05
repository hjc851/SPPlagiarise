package spplagiarise.obfuscation.filters

import spplagiarise.obfuscation.util.Rewriting

import spplagiarise.analytics.IAnalyticContext
import spplagiarise.ast.KnownTypeLibrary
import spplagiarise.config.Configuration
import spplagiarise.dst.*
import spplagiarise.obfuscation.DSTObfuscatorFilter
import spplagiarise.util.IRandomGenerator
import jakarta.inject.Inject
import jakarta.inject.Singleton

@Singleton
class ForToWhileLoopFilter: DSTObfuscatorFilter {

    @Inject
    private lateinit var knownTypes: KnownTypeLibrary

    @Inject
    private lateinit var analyticContext: IAnalyticContext

    @Inject
    private lateinit var random: IRandomGenerator

    @Inject
    private lateinit var config: Configuration

    /**
     * `for (init; c; update) body` is `{ init; while (c) { body update } }`, unless the body continues,
     * which would skip the update, or the loop is labelled, as the label could no longer be continued.
     */
    override fun visitDSTForStatement(node: DSTForStatement) {
        if (node.parent is DSTLabeledStatement) return
        if (Rewriting.hasJumpOut(node.body, includeBreak = false)) return
        if (!config.extreme && !random.randomBoolean()) return
        val condition = node.condition ?: DSTBooleanLiteral(knownTypes.booleanType, true)

        val blockStatements = mutableListOf<DSTStatement>()
        blockStatements.addAll(node.initialisers.map { DSTExpressionStatement(it) })
        blockStatements.add(DSTWhileStatement(
                condition, DSTBlockStatement(mutableListOf<DSTStatement>(
                DSTBlockStatement(listOf(node.body))
            ).apply { node.updaters.forEach { this.add(DSTExpressionStatement(it)) } } )
        ))

        val block = DSTBlockStatement(blockStatements)
        node.parent!!.replace(node, block)
        analyticContext.makeModification(this::class)
    }
}
