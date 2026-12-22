package com.liar.jmcomicplus.proxy

import java.text.Normalizer

/** Only explicit rate markers are inspected. Actual Mihomo node names are never rewritten. */
internal object ProxyRateFilter {
    private val minimumExcludedRate = "3".toBigDecimal()
    private const val NUMBER = "(?>[0-9]+(?:\\.[0-9]+)?)"
    private val suffix = Regex("""(?<![0-9.])($NUMBER)[\p{Zs}\t]*[x×倍](?![a-z0-9])""")
    private val prefix = Regex("""(?:×|(?<![a-z0-9])x)[\p{Zs}\t]*($NUMBER)(?![a-z0-9]|\.[0-9])""")

    fun isHighRate(name: String): Boolean {
        val normalized = Normalizer.normalize(name, Normalizer.Form.NFKC).lowercase()
        return sequenceOf(suffix, prefix).flatMap { it.findAll(normalized) }.any { match ->
            match.groupValues[1].toBigDecimalOrNull()?.let { it >= minimumExcludedRate } == true
        }
    }
}

internal object EmbeddedProxyConfig {
    const val GROUP = "JMCOMIC_FILTERED"
    const val PROVIDER = "jmcomic-filtered-local"

    private val proxiesKey = Regex("""^(?:proxies|'proxies'|"proxies"):(?=[ \t]|$)(.*)$""")
    private val sequenceEntry = Regex("""^-(?:[ \t]|$)""")

    // Extract only the payload of the standard root proxies key, not any subscription rules,
    // providers or groups. Mihomo itself parses the extracted YAML and supplies decoded names.
    fun proxiesPayload(subscription: String): List<String>? {
        val lines = subscription.removePrefix("\uFEFF").lineSequence().toList()
        val start = lines.indexOfFirst { proxiesKey.matches(it) }
        if (start < 0) return null
        return buildList {
            add(proxiesKey.matchEntire(lines[start])!!.groupValues[1])
            for (index in start + 1 until lines.size) {
                val line = lines[index]
                if (line.isNotBlank() && !line.startsWith(' ') && !line.startsWith('\t') &&
                    !line.startsWith('#') && !sequenceEntry.containsMatchIn(line)
                ) break
                add(line)
            }
        }
    }

    // The inline provider accepts a Go/RE2 regex. Escape data, including the provider's
    // backtick filter separator, so each alternative is an exact original name, not a pattern.
    fun exactNameFilter(names: List<String>): String = names.joinToString("|", "\\A(?:", ")\\z") { name ->
        buildString {
            for (char in name) {
                if (char in "\\.+*?^$()[]{}|`") append("\\x{").append(char.code.toString(16)).append('}')
                else append(char)
            }
        }
    }
}
