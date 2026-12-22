package com.liar.jmcomicplus.data.network.noymanga

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject

/** Synthetic, offline test data only. This file never creates an HTTP client. */
fun main() {
    checkIdentifiersAndMedia()
    checkAuthEnvelopes()
    checkCatalog()
    checkSearch()
    checkDetail()
    runBlocking { checkSessionIdentity() }
    println("NoyAcg synthetic parser, ID, cover, and session checks passed")
}

private fun checkIdentifiersAndMedia() {
    for ((bookId, comicId) in listOf(1 to -400_000_001, 54321 to -400_054_321, 99_999_999 to -499_999_999)) {
        check(noyMangaComicId(bookId.toLong()) == comicId)
        check(noyMangaBookId(comicId.toLong()) == bookId)
    }
    for (invalid in listOf(-500_000_000L, -400_000_000L, -399_999_999L, 0, 1, Long.MAX_VALUE, Long.MIN_VALUE)) {
        check(noyMangaBookId(invalid) == null)
    }
    for (invalid in listOf(-1L, 0, 100_000_000L, Long.MIN_VALUE, Long.MAX_VALUE)) check(noyMangaComicId(invalid) == null)

    val cover = "https://img.noymanga.com/54321/m1.webp"
    check(noyMangaCoverUrl(cover) == cover)
    for (invalid in listOf(
        cover.replace("https:", "http:"),
        cover.replace(".com/", ".com.invalid/"),
        cover.replace(".com/", ".com@invalid.test/"),
        cover.replace(".com/", ".com:443/"),
        cover.replace("54321", "054321"),
        cover.replace("54321", "100000000"),
        cover.replace("54321", "54321%2F.."),
        cover.replace("m1.webp", "m2.webp"),
        "$cover?size=1", "$cover#abc", "$cover\n",
    )) check(noyMangaCoverUrl(invalid) == null)
    check(noyMangaMimeMatches("application/json;charset=utf-8", "application/json"))
    check(noyMangaMimeMatches("IMAGE/WEBP", "image/webp"))
    check(!noyMangaMimeMatches("text/html", "application/json"))
    check(!noyMangaMimeMatches("image/webp, text/html", "image/webp"))
    check(!noyMangaMimeMatches(null, "image/webp"))
}

private fun checkAuthEnvelopes() {
    val ok = json("""{"status":"ok"}""")
    val login = json("""{"status":"login","favDay":[]}""")
    check(noyMangaStatus(ok) == NoyMangaStatus.OK)
    check(noyMangaStatus(login) == NoyMangaStatus.LOGIN)
    check(noyMangaStatus(json("""{"status":true}""")) == NoyMangaStatus.UNKNOWN)
    expectIssue(NoyMangaPayloadIssue.LOGIN_REQUIRED) { parseNoyMangaHome(login, "favDay") }
    expectIssue(NoyMangaPayloadIssue.LOGIN_REQUIRED) { parseNoyMangaSearch(login, 1) }
    expectIssue(NoyMangaPayloadIssue.LOGIN_REQUIRED) { parseNoyMangaDetail(login, 1) }

    val token = "synthetic_token-42.abc=="
    val accepted = "NOY_SESSION=$token; Path=/; Expires=Tue, 07 Apr 2099 11:45:14 GMT; Max-Age=60"
    check(parseNoyMangaLoginToken(ok, listOf("test=anything; Path=/", accepted)) == token)
    for (badCookies in listOf(
        emptyList(),
        listOf("test=$token", "noy_session=$token"),
        listOf(accepted, "NOY_SESSION=second"),
        listOf("NOY_SESSION=; Path=/"),
        listOf("NOY_SESSION=quoted value; Path=/"),
        listOf("NOY_SESSION=invalid\r\nOther: value"),
        listOf("NOY_SESSION=bad, cookie"),
        listOf("NOY_SESSION=$token; Max-Age=0"),
        listOf("NOY_SESSION=$token; Max-Age=-1"),
        listOf("NOY_SESSION=${"a".repeat(4_097)}"),
    )) expectIssue(NoyMangaPayloadIssue.MALFORMED) { parseNoyMangaLoginToken(ok, badCookies) }
    for (status in listOf("error", "danger", "login")) {
        expectIssue(NoyMangaPayloadIssue.REJECTED) {
            parseNoyMangaLoginToken(json("""{"status":"$status","message":"ignore this"}"""), listOf(accepted))
        }
    }
    for (invalidJson in listOf("", "<html>test</html>", "[]", "null", "{", "{\"status\":\"ok\"} false")) {
        expectIssue(NoyMangaPayloadIssue.MALFORMED) { json(invalidJson) }
    }
    expectIssue(NoyMangaPayloadIssue.MALFORMED) {
        json("""{"status":"ok","nested":${"[".repeat(70)}null${"]".repeat(70)}}""")
    }
    expectIssue(NoyMangaPayloadIssue.MALFORMED) { json(" ".repeat(NOY_MANGA_MAX_JSON_BYTES.toInt() + 1)) }
    check(noyMangaStatus(json("""{"status":"ok","nested":"[}}\"]"}""")) == NoyMangaStatus.OK)
}

private fun checkCatalog() {
    val valid = """{"Bid":54321,"Adult":0,"Bookname":"Synthetic","Author":"Example","Ptag":"comedy   school comedy","Time":1792832711,"Views":24,"Favorites":3,"cover":"https://invalid.test/not-a-cover"}"""
    val invalid = listOf(
        """{"Bid":1,"Adult":1,"Bookname":"Rejected"}""",
        """{"Bid":2,"Bookname":"Missing classification"}""",
        """{"Bid":3,"Adult":"0","Bookname":"Wrong type"}""",
        """{"Bid":4,"Adult":false,"Bookname":"Wrong type"}""",
        """{"Bid":5,"Adult":0.0,"Bookname":"Wrong type"}""",
        """{"Bid":6,"Adult":0,"Bookname":" "}""",
        """{"Bid":"7","Adult":0,"Bookname":"Invalid ID"}""",
        """{"Bid":100000000,"Adult":0,"Bookname":"Out of range"}""",
        """{"Bid":-54321,"Adult":0,"Bookname":"Negative ID"}""",
        "false",
    ).joinToString(",")
    for (tag in listOf("favDay", "readDay", "fs", "proportion")) {
        check(isNoyMangaHomeTag(tag))
        val page = parseNoyMangaHome(json("""{"status":"ok","$tag":[$valid,$invalid,$valid]}"""), tag)
        val comic = page.comics.single()
        check(!page.hasMore)
        check(comic.id == -400_054_321 && comic.name == "Synthetic" && comic.authorList == listOf("Example"))
        check(comic.tagList == listOf("comedy", "school"))
        check(comic.readCount == 24 && comic.likeCount == 3 && comic.updateAt == 1792832711L)
        check(comic.coverUrl == "https://img.noymanga.com/54321/m1.webp" && comic.chapters.isEmpty())
    }
    check(!isNoyMangaHomeTag("stream"))
    expectIssue(NoyMangaPayloadIssue.MALFORMED) { parseNoyMangaHome(json("""{"status":"ok","stream":[]}"""), "stream") }
    expectIssue(NoyMangaPayloadIssue.MALFORMED) { parseNoyMangaHome(json("""{"status":"ok","favDay":true}"""), "favDay") }
    expectIssue(NoyMangaPayloadIssue.REJECTED) { parseNoyMangaHome(json("""{"status":"error","favDay":[]}"""), "favDay") }
}

private fun checkSearch() {
    val valid = """{"id":54321,"source":"book","adult":0,"name":"Synthetic","description":"Test description","tags":["adventure", "adventure", false, 1, null, "friendship"]}"""
    val invalid = listOf(
        """{"id":1,"source":"stream","adult":0,"name":"Not a book"}""",
        """{"id":2,"adult":0,"name":"Missing source"}""",
        """{"id":3,"source":"book","adult":8,"name":"Not safe"}""",
        """{"id":4,"source":"book","adult":null,"name":"Not safe"}""",
        """{"id":5,"source":"book","name":"Unclassified"}""",
    ).joinToString(",")
    fun page(count: String, rows: String = valid, index: Int = 1) =
        parseNoyMangaSearch(json("""{"status":"ok","count":$count,"data":[$rows]}"""), index)

    val first = page("21", "$valid,$invalid,$valid")
    val match = first.comics.single()
    check(first.hasMore && match.id == -400_054_321 && match.description == "Test description")
    check(match.tagList == listOf("adventure", "friendship") && match.chapters.isEmpty())
    check(!page("20").hasMore)
    check(!page("21", index = 2).hasMore && page("41", index = 2).hasMore)
    check(page("9223372036854775807").hasMore)
    check(!page("9223372036854775807", index = NOY_MANGA_MAX_SEARCH_PAGE).hasMore)
    check(!page("9999", invalid).hasMore)
    check(page("0", "").comics.isEmpty() && !page("0", "").hasMore)
    check(page("20", "", 2).comics.isEmpty() && !page("20", "", 2).hasMore)
    for (badCount in listOf("-1", "null", "true", "0", "1.0", "\"20\"", "9223372036854775808")) {
        expectIssue(NoyMangaPayloadIssue.MALFORMED) { page(badCount) }
    }
    expectIssue(NoyMangaPayloadIssue.MALFORMED) { page("50", List(21) { valid }.joinToString(",")) }
    expectIssue(NoyMangaPayloadIssue.MALFORMED) { page("20", index = 2) }
    expectIssue(NoyMangaPayloadIssue.MALFORMED) { page("20", index = 0) }
    expectIssue(NoyMangaPayloadIssue.MALFORMED) { page("20", index = NOY_MANGA_MAX_SEARCH_PAGE + 1) }
}

private fun checkDetail() {
    fun detail(fields: String, expectedId: Int = 54321) = parseNoyMangaDetail(
        json("""{"status":"ok","book":{"info":{$fields},"recommend":[{"bid":3}]},"chapters":{"data":{"5":[{"id":777,"name":"chapter"}]}},"points":{"user_balance":"0"}}"""),
        expectedId,
    )
    val basicInfo = "\"Bid\":54321,\"Bookname\":\"Synthetic\",\"Description\":\"Test\""
    val comic = detail("$basicInfo,\"Adult\":0")
    check(comic.chapters.isEmpty() && comic.relatedComics.isEmpty() && comic.name == "Synthetic")
    expectIssue(NoyMangaPayloadIssue.UNAVAILABLE) { detail(basicInfo) }
    expectIssue(NoyMangaPayloadIssue.UNAVAILABLE) { detail("$basicInfo,\"Adult\":0", expectedId = 54322) }
    for (notAllAges in listOf("1", "-1", "true", "false", "null", "0.0", "\"0\"")) {
        expectIssue(NoyMangaPayloadIssue.UNAVAILABLE) { detail("$basicInfo,\"Adult\":$notAllAges") }
    }
    expectIssue(NoyMangaPayloadIssue.MALFORMED) { parseNoyMangaDetail(json("""{"status":"ok","book":null}"""), 54321) }
}

private suspend fun checkSessionIdentity() {
    val store = NoyMangaSessionStore()
    val token = "synthetic-reused-token"
    check(store.current() == null && !store.signedIn.value && store.sessionVersion.value == 0L)
    val initial = store.beginLogin()
    check(store.isCurrent(initial) && store.completeLogin(initial, token))
    val oldSession = checkNotNull(store.current())
    check(store.signedIn.value && store.sessionVersion.value == 1L)

    val staleAttempt = store.beginLogin()
    val logout = checkNotNull(store.beginLogout())
    check(logout.session === oldSession && !store.signedIn.value && store.current() == null)
    check(!store.completeLogin(staleAttempt, token))
    check(!store.expire(oldSession) && store.sessionVersion.value == 2L)
    val freshAttempt = store.beginLogin()
    check(freshAttempt.precedingLogout === logout.completion && !logout.completion.isCompleted)
    logout.completion.complete(Unit)
    freshAttempt.precedingLogout?.await()
    check(store.completeLogin(freshAttempt, token))
    val active = checkNotNull(store.current())
    check(active !== oldSession && active.token == oldSession.token)
    check(!store.isCurrent(oldSession) && !store.expire(oldSession) && store.isCurrent(active))
    check(store.signedIn.value && store.sessionVersion.value == 3L)

    val superseded = store.beginLogin()
    val replacement = store.beginLogin()
    check(!store.isCurrent(superseded) && !store.completeLogin(superseded, token))
    check(store.completeLogin(replacement, token) && store.signedIn.value && store.sessionVersion.value == 4L)
    check(!store.expire(active))
    check(store.expire(checkNotNull(store.current())) && !store.signedIn.value && store.sessionVersion.value == 5L)
    val beforeLogoutWhileUnsigned = store.beginLogin()
    check(store.beginLogout() == null && !store.completeLogin(beforeLogoutWhileUnsigned, token))
    check(store.sessionVersion.value == 5L)
}

private fun json(text: String): JsonObject = parseNoyMangaResponse(text)

private fun expectIssue(expected: NoyMangaPayloadIssue, block: () -> Unit) {
    val failure = runCatching(block).exceptionOrNull() as? NoyMangaPayloadException
    check(failure?.issue == expected) { "Expected NoyAcg parser issue $expected" }
}
