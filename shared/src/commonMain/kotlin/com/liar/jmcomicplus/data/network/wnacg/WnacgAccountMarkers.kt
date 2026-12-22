package com.liar.jmcomicplus.data.network.wnacg

internal enum class WnacgAccountMarkers { SIGNED_IN, SIGNED_OUT, UNRECOGNIZED }

internal const val WNACG_MEMBER_CENTER_PATH = "/users-index.html"

internal data class WnacgAccountProbe(val markers: WnacgAccountMarkers, val albumsHtml: String?)

/** Both fetches are ordinary first-party pages using the same account session as the gallery. */
internal suspend fun probeWnacgAccount(
    origin: String,
    fetchPage: suspend (String) -> String?,
): WnacgAccountProbe {
    val albums = fetchPage("/albums.html")
    val menu = albums?.let { parseWnacgAccountMarkers(it, origin) } ?: WnacgAccountMarkers.UNRECOGNIZED
    if (menu == WnacgAccountMarkers.SIGNED_IN) return WnacgAccountProbe(menu, albums)

    val center = fetchPage(WNACG_MEMBER_CENTER_PATH)
    val profile = center?.let { parseWnacgMemberCenter(it, origin) } ?: WnacgAccountMarkers.UNRECOGNIZED
    return WnacgAccountProbe(if (profile == WnacgAccountMarkers.UNRECOGNIZED) menu else profile, albums)
}

/** Only use this on the verified same-origin member-center URL. Never read account names or identifiers. */
internal fun parseWnacgMemberCenter(html: String, origin: String): WnacgAccountMarkers {
    val markup = inertMarkup.replace(html, "")
    if (tag.findAll(markup).any { it.groupValues[1].isEmpty() && it.groupValues[2].equals("base", true) }) {
        return WnacgAccountMarkers.UNRECOGNIZED
    }
    val menu = parseWnacgAccountMarkers(markup, origin)
    val heading = profileHeading.findAll(markup).any { heading ->
        val fields = accountAttributes(heading.groupValues[2])
        val headingTag = heading.groupValues[1].lowercase()
        (headingTag != "div" || fields["id"] == "comicName" || fields["class"].orEmpty().split(labelWhitespace).any {
            it.equals("BarTit", ignoreCase = true)
        }) && !isInertControl(heading.groupValues[2], fields) && profileTitle.matches(accountLabel(heading.groupValues[3]))
    }
    val text = accountLabel(markup)
    val logout = profileControl.findAll(markup).any { control ->
        val fields = accountAttributes(control.groupValues[2])
        val target = fields["href"].orEmpty().trim()
        val canLogOut = target.isEmpty() || target.startsWith('#') || target.startsWith("javascript:", true) ||
            accountPath(target, origin) in signOutPaths
        !isInertControl(control.groupValues[2], fields) && canLogOut && signOutLabel.matches(accountLabel(control.groupValues[3]))
    } || profileInput.findAll(markup).any { input ->
        val fields = accountAttributes(input.groupValues[1])
        !isInertControl(input.groupValues[1], fields) && fields["type"]?.lowercase() in setOf("button", "submit") &&
            signOutLabel.matches(accountLabel(fields["value"].orEmpty()))
    }
    val profile = heading && logout && personalInfo.containsMatchIn(text) &&
        (bookshelfLabel.containsMatchIn(text) || historyLabel.containsMatchIn(text))
    val denied = memberDenied.containsMatchIn(text)
    return when {
        profile && (denied || menu == WnacgAccountMarkers.SIGNED_OUT) -> WnacgAccountMarkers.UNRECOGNIZED
        profile -> WnacgAccountMarkers.SIGNED_IN
        denied -> WnacgAccountMarkers.SIGNED_OUT
        else -> menu
    }
}

// The desktop gallery has #settings_person; the Android WebView UA can get an alternate
// mobile template with an unlabeled .header a.icon.head in its place. Ignore inert content
// and album links, and require either an account label or that specific account icon.
internal fun parseWnacgAccountMarkers(html: String, origin: String): WnacgAccountMarkers {
    val markup = inertMarkup.replace(html, "")
    val accountMenu = accountMenu(markup) ?: return WnacgAccountMarkers.UNRECOGNIZED
    var signIn = false
    var signOut = false
    var userCenter = false
    for (link in accountAnchor.findAll(accountMenu.contents)) {
        val fields = accountAttributes(link.groupValues[1])
        val href = fields["href"]?.let { accountPath(it, origin) } ?: continue
        val label = accountLabel(link.groupValues[2])
        val accessibleLabel = fields["aria-label"].orEmpty().replace(labelWhitespace, "")
        val title = fields["title"].orEmpty().replace(labelWhitespace, "")
        fun hasLabel(pattern: Regex) = pattern.matches(label) || pattern.matches(title) || pattern.matches(accessibleLabel)
        val mobileAccountIcon = accountMenu.mobile && fields["class"].orEmpty().split(labelWhitespace).let {
            "icon" in it && "head" in it
        }
        when {
            href == "/users-login.html" && (mobileAccountIcon || hasLabel(signInLabel)) -> signIn = true
            href in signOutPaths && (mobileAccountIcon || hasLabel(signOutLabel)) -> signOut = true
            href in userCenterPaths && (mobileAccountIcon || hasLabel(userCenterLabel)) -> userCenter = true
        }
    }
    return when {
        signIn && !signOut && !userCenter -> WnacgAccountMarkers.SIGNED_OUT
        !signIn && (signOut || userCenter) -> WnacgAccountMarkers.SIGNED_IN
        else -> WnacgAccountMarkers.UNRECOGNIZED
    }
}

private val htmlOptions = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
private val inertMarkup = Regex(
    """<!--.*?(?:-->|$)|<(script|style|template|noscript|textarea|xmp)\b[^>]*>.*?(?:</\1\s*>|$)""",
    htmlOptions,
)
private const val attributesPattern = """([^"'<>]*(?:(?:"[^"]*"|'[^']*')[^"'<>]*)*)"""
private val tag = Regex("""<(/?)([a-z][a-z0-9:-]*)(?=[\s/>])$attributesPattern>""", htmlOptions)
private val accountAnchor = Regex("""<a(?=[\s/>])$attributesPattern>(.*?)</a\s*>""", htmlOptions)
private val profileHeading = Regex("""<(h[1-3]|div)(?=[\s/>])$attributesPattern>((?:[^<]|</?(?:span|b|strong)\b[^>]*>)*)</\1\s*>""", htmlOptions)
private val profileControl = Regex("""<(a|button)(?=[\s/>])$attributesPattern>(.*?)</\1\s*>""", htmlOptions)
private val profileInput = Regex("""<input(?=[\s/>])$attributesPattern>""", htmlOptions)
private val attribute = Regex("""\s+([\w:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""")
private val labelWhitespace = Regex("""[\s\u00a0\u3000]+""")
private val htmlEntity = Regex("""&(#(?:[xX][0-9a-fA-F]+|[0-9]+)|amp|nbsp);""")
private val signInLabel = Regex("""(?:用[戶户]|[帳账賬][戶户號号])?登[錄录入]""")
private val signOutLabel = Regex("""(?:退出(?:登[錄录入])?|登出|[註注][銷销])""")
private val userCenterLabel = Regex("""(?:用[戶户]|會[員员]|会[員员]|[個个]人|[帳账賬][戶户號号])中心""")
private val profileTitle = Regex("""我的空[間间]""")
private val personalInfo = Regex("""[個个]人[資资]料""")
private val bookshelfLabel = Regex("""我的[書书]架""")
private val historyLabel = Regex("""[閱阅][讀读][歷历]史""")
private val memberDenied = Regex("""您[沒没]有[權权]限[，,]?需要登[錄录入]""")
private val signOutPaths = setOf("/users-logout.html", "/logout.html")
private val userCenterPaths = setOf("/users-index.html", "/users-center.html", "/users-usercenter.html", "/my.html")

private data class AccountMenu(val contents: String, val mobile: Boolean)

private fun accountMenu(html: String): AccountMenu? {
    var start = -1
    var depth = 0
    var end = -1
    var mobile = false
    for (element in tag.findAll(html)) {
        val name = element.groupValues[2]
        val closing = element.groupValues[1].isNotEmpty()
        // A foreign base URL would alter even root-relative links. Do not classify such documents.
        if (!closing && name.equals("base", ignoreCase = true) && "href" in accountAttributes(element.groupValues[3])) {
            return null
        }
        if (!name.equals("div", ignoreCase = true)) continue
        val fields = if (closing) emptyMap() else accountAttributes(element.groupValues[3])
        val desktopMenu = fields["id"] == "settings_person"
        val mobileHeader = fields["class"]?.trim() == "header"
        if (desktopMenu || mobileHeader) {
            if (start >= 0) return null
            start = element.range.last + 1
            depth = 1
            mobile = mobileHeader && !desktopMenu
        } else if (depth > 0) {
            depth += if (closing) -1 else 1
            if (depth == 0) end = element.range.first
        }
    }
    return if (start >= 0 && end >= start) AccountMenu(html.substring(start, end), mobile) else null
}

private fun accountPath(value: String, origin: String): String? {
    val href = value.trim()
    val schemeRelativeOrigin = origin.removePrefix("https:")
    val path = when {
        href.startsWith("$origin/", ignoreCase = true) -> href.substring(origin.length)
        href.startsWith("$schemeRelativeOrigin/", ignoreCase = true) -> href.substring(schemeRelativeOrigin.length)
        href.startsWith('/') && !href.startsWith("//") -> href
        href.startsWith("users-") || href in setOf("my.html", "logout.html") -> "/$href"
        else -> return null
    }
    return path.substringBefore('#').substringBefore('?')
}

private fun accountAttributes(fields: String): Map<String, String> = buildMap {
    for (entry in attribute.findAll(fields)) {
        val key = entry.groupValues[1].lowercase()
        val value = (entry.groups[2] ?: entry.groups[3] ?: entry.groups[4])!!.value
        if (key !in this) put(key, decodeAccountEntities(value))
    }
}

private val inertControl = Regex("""(?:^|\s)(?:hidden|disabled|inert)(?=[\s=/]|$)""", RegexOption.IGNORE_CASE)

private fun isInertControl(raw: String, fields: Map<String, String>): Boolean = inertControl.containsMatchIn(raw) ||
    fields["aria-hidden"].equals("true", true) ||
    fields["style"].orEmpty().replace(labelWhitespace, "").lowercase().let {
        "display:none" in it || "visibility:hidden" in it
    }

private fun accountLabel(text: String): String = decodeAccountEntities(tag.replace(text, ""))
    .replace(labelWhitespace, "")

private fun decodeAccountEntities(text: String): String = htmlEntity.replace(text) { match ->
    val value = match.groupValues[1]
    when (value) {
        "amp" -> "&"
        "nbsp" -> " "
        else -> {
            val digits = value.drop(1)
            val code = if (digits.startsWith('x', ignoreCase = true)) digits.drop(1).toIntOrNull(16)
            else digits.toIntOrNull()
            code?.takeIf { it in 1..0xFFFF && it !in 0xD800..0xDFFF }?.toChar()?.toString() ?: match.value
        }
    }
}
