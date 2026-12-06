package com.liar.jmcomicplus.data.update

data class SemVersion(
    val parts: List<Int>,
    val prerelease: String? = null,
) : Comparable<SemVersion> {

    override fun compareTo(other: SemVersion): Int {
        val maxSize = maxOf(parts.size, other.parts.size)
        for (index in 0 until maxSize) {
            val left = parts.getOrElse(index) { 0 }
            val right = other.parts.getOrElse(index) { 0 }
            if (left != right) return left.compareTo(right)
        }
        return when {
            prerelease == null && other.prerelease == null -> 0
            prerelease == null -> 1
            other.prerelease == null -> -1
            else -> prerelease.compareTo(other.prerelease)
        }
    }

    companion object {

        fun parse(raw: String): SemVersion? {
            var core = raw.trim().removePrefix("v").removePrefix("V")
            val dashIndex = core.indexOf('-')
            val prerelease = if (dashIndex >= 0) core.substring(dashIndex + 1) else null
            if (dashIndex >= 0) core = core.substring(0, dashIndex)
            val parts = core
                .split('.')
                .map { part -> part.takeWhile(Char::isDigit).toIntOrNull() }
                .takeWhile { it != null }
                .map { it!! }
            if (parts.isEmpty()) return null
            return SemVersion(parts = parts, prerelease = prerelease?.takeIf(String::isNotBlank))
        }
    }
}
