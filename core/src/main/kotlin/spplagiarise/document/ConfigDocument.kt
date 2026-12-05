package spplagiarise.document

class ConfigDocument (
        val input: String,
        val output: String,
        val libs: String,
        val copies: Int,
        val extreme: Boolean,
        val seed: Long?,
        val l1: Boolean,
        val l2: Boolean,
        val l3: Boolean,
        val l4: Boolean,
        val l5: Boolean,
        val randomWeight: Int,
        /** The obfuscations to apply, by class name. If given, each of them is, rather than a random selection. */
        val filters: List<String>? = null,
        /** Where synonyms for identifiers come from: "online", or "cached" to only use those already in db.blob. */
        val synonyms: String = "online",
        /** Whether to keep only copies that compile, generating others in their place. */
        val verify: Boolean = true
)

