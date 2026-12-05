package spplagiarise.dst

import java.util.List as JList

fun DSTNode.replace(node: DSTNode, with: DSTNode) {

    val fields = this::class.java.declaredFields

    for (field in fields) {
        field.isAccessible = true
        val value = field.get(this)

        if (value is DSTNode && value == node) {
            field.set(this, with)
            with.parent = this
            return

        } else if (value is JList<*>) {
            // By identity, and into a list of its own, as lists can be immutable or shared
            val index = value.indexOfFirst { it === node }
            if (index >= 0) {
                field.set(this, value.toMutableList().also { it[index] = with })
                with.parent = this
                return
            }
        }
    }

    throw IllegalArgumentException("Cannot replace child ${node} of ${this} with ${with}")
}
