package com.liar.jmcomicplus.data.update

@ConsistentCopyVisibility
internal data class SemVersion private constructor(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<SemVersion> {
    override fun compareTo(other: SemVersion): Int = compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    companion object {
        private val tagPattern = Regex("""[vV]?(0|[1-9][0-9]{0,9})\.(0|[1-9][0-9]{0,9})\.(0|[1-9][0-9]{0,9})""")

        fun parse(raw: String): SemVersion? {
            val match = tagPattern.matchEntire(raw) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patch = match.groupValues[3].toIntOrNull() ?: return null
            return SemVersion(major, minor, patch)
        }
    }
}
