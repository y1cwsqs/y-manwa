package com.liar.jmcomicplus.data.network.nicecat

import java.io.File
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Offline by default. Pass a directory of already fetched HTML files to also exercise live shapes. */
fun main(args: Array<String>) {
    val uid = "SampleWebId_123"
    val cover = "https://file.ik34.lol/comic-posters/1700000000000/sample"
    val card = NiceCatCard(uid, "漫画 & 漫画", cover)
    val related = NiceCatCard("AnotherWebId", "推荐", "")
    val fixture = PayloadFixture()
    val uidRef = fixture.text(uid)
    val coverRef = fixture.text(cover)
    val nameRef = fixture.text(card.name)
    val alternateRef = fixture.text("別名")
    val artistRef = fixture.obj("name" to fixture.text("作者"))
    val characterRef = fixture.obj("name" to fixture.text("角色"))
    val tagRef = fixture.obj("name" to fixture.text("标签"))
    val relatedRef = fixture.obj(
        "uid" to fixture.text(related.webId),
        "en_name" to fixture.text(related.name),
        "image" to fixture.text("https://file.ik34.lol.evil.invalid/comic-posters/1700000000000/sample"),
    )
    val comicRef = fixture.obj("uid" to uidRef, "en_name" to nameRef, "image" to coverRef)
    val userRef = fixture.obj("uid" to fixture.text("WebsiteUser"), "name" to fixture.text("非漫画"))
    val tagsRef = fixture.obj(
        "artist" to fixture.refs(artistRef, artistRef),
        "character" to fixture.refs(characterRef),
        "language" to fixture.refs(tagRef),
    )
    val detailRef = fixture.obj(
        "uid" to uidRef,
        "image" to coverRef,
        "name_one" to nameRef,
        "name_two" to alternateRef,
        "tagData" to tagsRef,
        "uploader" to fixture.obj("name" to fixture.text("上传者")),
        "recommendComic" to fixture.refs(relatedRef, comicRef, relatedRef),
    )
    fixture.data(
        "search.all.漫画" to fixture.refs(userRef, comicRef, comicRef),
        "search.all.empty-search" to fixture.refs(),
        "search.all.users-only" to fixture.refs(userRef),
        "ComicInfo.info.$uid" to fixture.obj("comicData" to detailRef),
        "ComicInfo.info.OtherID" to fixture.obj("comicData" to detailRef),
    )
    val link = """<a class="test" href="/comic/info/id.$uid">${card.name}</a>"""
    val html = fixture.html(link + link + """<a href="https://bad.invalid/comic/info/id.AnotherWebId">外部</a>""")
    check(parseNiceCatCatalog(html) == listOf(card))
    check(parseNiceCatSearch(html, "漫画") == listOf(card))
    check(parseNiceCatSearch(html, "empty-search") == null) // Comic markup disagrees with the payload.
    check(parseNiceCatSearch(fixture.html(), "漫画") == null)
    check(parseNiceCatSearch(fixture.html(), "empty-search") == emptyList<NiceCatCard>())
    check(parseNiceCatSearch(fixture.html(), "users-only") == emptyList<NiceCatCard>())
    check(parseNiceCatSearch(fixture.html(), "wrong-keyword") == null)
    check(parseNiceCatSearch("<title>NiceCat</title>", "漫画") == null)
    check(parseNiceCatCatalog("<script id='__NUXT_DATA__'>invalid</script>") == null)
    check(parseNiceCatDetail(html, uid) == NiceCatDetail(
        card = card,
        alternateName = "別名",
        artists = listOf("作者"),
        tags = listOf("标签"),
        characters = listOf("角色"),
        works = emptyList(),
        uploader = "上传者",
        related = listOf(related),
    ))
    check(parseNiceCatDetail(html, "OtherID") == null) // Requested id must match this payload.
    check(niceCatCatalogPath(1, "home") == "/")
    check(niceCatCatalogPath(1, "comics") == "/comic/category/list/2")
    check(niceCatCatalogPath(1, "doujin") == "/comic/category/list/1")
    check(niceCatCatalogPath(2, "comics") == null)
    check(niceCatCatalogPath(1, "unknown") == null)
    check(niceCatDetailPath(uid) == "/comic/info/id.$uid")
    check(niceCatReaderPath(uid) == "/comic/book/reader/id.$uid")
    for (invalid in listOf("", "../", "foo?x", "foo#x", "foo%2Fbar", "foo/bar", "foo\\bar", "a".repeat(129))) {
        check(niceCatDetailPath(invalid) == null && niceCatReaderPath(invalid) == null)
    }
    check(isNiceCatId(-300_000_001L) && isNiceCatId(-399_999_999L))
    check(!isNiceCatId(-300_000_000L) && !isNiceCatId(-400_000_000L) && !isNiceCatId(1L))
    check(niceCatPosterUrl(cover) == cover)
    check(niceCatPosterUrl(cover.replace("/comic-posters", "//comic-posters")) != null)
    for (invalid in listOf(
        cover.replace("https:", "http:"), cover.replace(".lol", ".lol.evil.invalid"),
        cover.replace(".lol", ".lol:8443"), cover.replace(".lol", ".lol@evil.invalid"),
        cover.replace("comic-posters", "comic-pages"), "$cover?redirect=https://evil.invalid/",
        "$cover#other", "$cover/../secret", "$cover%2fsecret",
    )) check(niceCatPosterUrl(invalid) == null)
    for (chunk in listOf("VP8 ", "VP8L", "VP8X")) {
        val webp = "RIFF\u0010\u0000\u0000\u0000WEBP${chunk}\u0004\u0000\u0000\u0000data".encodeToByteArray()
        check(niceCatHasWebpHeader(webp))
        check(!niceCatHasWebpHeader(webp.copyOf(12)))
    }
    check(!niceCatHasWebpHeader("RIFF....WAVEfmt ....data".encodeToByteArray()))
    check(!niceCatHasWebpHeader("RIFF....WEBPbogus payload".encodeToByteArray()))
    check(!niceCatHasWebpHeader("<html>not an image</html>".encodeToByteArray()))
    if (args.isNotEmpty()) checkLiveHtml(File(args.single()))
    println("NiceCat native parser, ID range and poster URL checks passed")
}

private class PayloadFixture {
    private val values = mutableListOf<JsonElement>(JsonArray(emptyList()), JsonObject(emptyMap()))

    private fun add(value: JsonElement): Int = values.size.also { values += value }
    fun text(value: String): Int = add(JsonPrimitive(value))
    fun refs(vararg refs: Int): Int = add(JsonArray(refs.map { JsonPrimitive(it) }))
    fun obj(vararg refs: Pair<String, Int>): Int = add(JsonObject(refs.associate { it.first to JsonPrimitive(it.second) }))

    fun data(vararg refs: Pair<String, Int>) {
        val data = obj(*refs)
        val wrapper = add(JsonArray(listOf(JsonPrimitive("ShallowReactive"), JsonPrimitive(data))))
        values[0] = JsonArray(listOf(JsonPrimitive("ShallowReactive"), JsonPrimitive(1)))
        values[1] = JsonObject(mapOf("data" to JsonPrimitive(wrapper)))
    }

    fun html(body: String = ""): String = "$body<script type='application/json' id='__NUXT_DATA__'>${JsonArray(values)}</script>"
}

private fun checkLiveHtml(dir: File) {
    for (file in listOf("home.html", "comics.html", "doujin.html")) {
        val cards = checkNotNull(parseNiceCatCatalog(File(dir, file).readText()))
        check(cards.isNotEmpty() && cards.distinctBy { it.webId }.size == cards.size)
        check(cards.count { it.poster.isNotEmpty() } >= cards.size / 2)
        println("$file: ${cards.size} distinct comic links")
    }
    for ((file, term) in listOf("search.html" to "test", "unicode.html" to "漫画")) {
        val cards = checkNotNull(parseNiceCatSearch(File(dir, file).readText(), term))
        check(cards.isNotEmpty() && cards.any { it.poster.isNotEmpty() })
        println("$file: ${cards.size} comic links")
    }
    check(parseNiceCatSearch(File(dir, "empty.html").readText(), "abcxyz987placeholder") == emptyList<NiceCatCard>())
    val webId = File(dir, "detail-id.txt").readText().trim()
    val detail = checkNotNull(parseNiceCatDetail(File(dir, "detail.html").readText(), webId))
    check(detail.card.webId == webId && detail.card.name.isNotBlank() && detail.card.poster.isNotBlank())
    check(File(dir, "detail.html").readText().contains(checkNotNull(niceCatReaderPath(webId))))
    File(dir, "nicecat-poster.bin").takeIf(File::isFile)?.let { check(niceCatHasWebpHeader(it.readBytes())) }
    println("detail.html: title, poster and official reader link validated")
}
