package spplagiarise.ast

import jakarta.inject.Singleton
import org.eclipse.jdt.core.dom.*

/** What obfuscations have to know of the whole program, which one file does not say. */
@Singleton
class ProgramFacts {
    /** Keys of the methods that a method of the program overrides. */
    var overridden: Set<String> = emptySet()
        private set

    /** Whether the program could run code concurrently, so that what methods synchronise on matters. */
    var usesThreads = false
        private set

    fun learn(units: List<CompilationUnit>) {
        val overridden = mutableSetOf<String>()
        var threads = false
        for (unit in units) unit.accept(object : ASTVisitor() {
            override fun visit(node: MethodDeclaration): Boolean {
                val method = node.resolveBinding() ?: return true
                for (type in supertypes(method.declaringClass)) for (other in type.declaredMethods)
                    if (method.overrides(other)) overridden.add(other.methodDeclaration.key)
                return true
            }

            override fun visit(node: SimpleName): Boolean {
                val type = when (val binding = node.resolveBinding()) {
                    is ITypeBinding -> binding
                    is IMethodBinding -> binding.declaringClass.also { if (binding.name in MONITOR_METHODS) threads = true }
                    is IVariableBinding -> binding.type
                    else -> null
                }?.erasure
                val name = type?.qualifiedName ?: return true
                if (name == "java.lang.Thread" || name.startsWith("java.util.concurrent") || name.startsWith("java.util.Timer")) threads = true
                return true
            }
        })
        this.overridden = overridden
        this.usesThreads = threads
    }

    private fun supertypes(type: ITypeBinding): List<ITypeBinding> {
        val result = mutableListOf<ITypeBinding>()
        val pending = ArrayDeque(listOfNotNull(type.superclass) + type.interfaces)
        while (pending.isNotEmpty()) {
            val next = pending.removeFirst()
            if (result.any { it.isEqualTo(next) }) continue
            result.add(next)
            pending.addAll(listOfNotNull(next.superclass) + next.interfaces)
        }
        return result
    }

    private companion object {
        val MONITOR_METHODS = setOf("wait", "notify", "notifyAll")
    }
}
