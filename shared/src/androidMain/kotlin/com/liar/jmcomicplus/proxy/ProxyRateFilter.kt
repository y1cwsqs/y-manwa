package com.liar.jmcomicplus.proxy

import java.text.Normalizer
import kotlinx.serialization.json.JsonPrimitive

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
    const val PROVIDER_FILE = "filtered-proxies.yaml"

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

    // Mihomo's provider filter uses regexp2. Escape data, including its backtick separator,
    // so each alternative is an exact original name, not a pattern.
    fun exactNameFilter(names: List<String>): String = names.joinToString("|", "\\A(?:", ")\\z") { name ->
        buildString {
            for (char in name) {
                if (char in "\\.+*?^$()[]{}|`" || char.isISOControl() || char == '\u2028' || char == '\u2029') {
                    append("\\x{").append(char.code.toString(16)).append('}')
                }
                else append(char)
            }
        }
    }

    fun providerConfig(payload: List<String>): String = buildString {
        require(payload.isNotEmpty())
        appendLine("proxies:${payload.first()}")
        for (line in payload.drop(1)) appendLine(line)
    }

    fun probeConfig(payload: List<String>, controlPort: Int, secret: String): String = buildString {
        appendCoreSettings(0, controlPort, secret)
        append(providerConfig(payload))
        appendLine("rules: ['MATCH,REJECT']")
    }

    fun filteredConfig(
        controlPort: Int,
        secret: String,
        mixedPort: Int,
        names: List<String>,
        providerFile: String = PROVIDER_FILE,
    ): String = buildString {
        require(names.isNotEmpty())
        require(providerFile.matches(Regex("[A-Za-z0-9._-]+\\.yaml")))
        appendCoreSettings(mixedPort, controlPort, secret)
        appendLine("proxy-providers:")
        appendLine("  $PROVIDER:")
        // A file provider preserves the normal YAML proxy decoder. Inline providers first
        // convert payload into typed maps, rejecting optional null fields accepted by probing.
        appendLine("    type: file")
        appendLine("    path: ${JsonPrimitive(providerFile)}")
        appendLine("    filter: ${JsonPrimitive(exactNameFilter(names))}")
        appendLine("    health-check: {enable: false}")
        appendLine("proxy-groups:")
        appendLine("  - name: $GROUP")
        appendLine("    type: select")
        appendLine("    use: [$PROVIDER]")
        appendLine("    empty-fallback: REJECT")
        appendLine("rules: ['MATCH,$GROUP']")
    }

    private fun StringBuilder.appendCoreSettings(mixedPort: Int, controlPort: Int, secret: String) {
        appendLine("mixed-port: $mixedPort")
        appendLine("allow-lan: false")
        appendLine("bind-address: 127.0.0.1")
        appendLine("mode: rule")
        appendLine("log-level: silent")
        appendLine("external-controller: 127.0.0.1:$controlPort")
        appendLine("secret: ${JsonPrimitive(secret)}")
        appendLine("unified-delay: true")
        appendLine("tcp-concurrent: true")
        appendLine("profile:")
        appendLine("  store-selected: false")
        appendLine("dns:")
        appendLine("  enable: false")
    }
}
