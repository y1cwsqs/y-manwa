package com.liar.jmcomicplus.data.network.nhentai

import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.ui.manwa.nhentaiNormalizeQuery
import com.liar.jmcomicplus.ui.manwa.nhentaiQueryLabel
import com.liar.jmcomicplus.ui.manwa.nhentaiTagLabel
import com.liar.jmcomicplus.ui.manwa.nhentaiTagQuery
import com.liar.jmcomicplus.ui.navigation.contentSourceEntries

/** Standalone offline assertions; compile against the shared module as a friend module. */
fun main() {
    check(nhentaiComicId(1) == -200_000_001)
    check(nhentaiComicId(99_999_999) == -299_999_999)
    check(listOf(Long.MIN_VALUE, -1L, 0L, 100_000_000L, Long.MAX_VALUE).all { nhentaiComicId(it) == null })
    check(listOf(Long.MIN_VALUE, -300_000_000L, -200_000_000L, 1L, Long.MAX_VALUE).all { nhentaiGalleryId(it) == null })
    check(nhentaiGalleryId(-200_000_001) == 1)
    check(nhentaiGalleryId(-299_999_999) == 99_999_999)

    val cards = """[
        {"id": 42,"media_id":"701","english_title":"Synthetic title","japanese_title":"原文サンプル",
         "thumbnail":"galleries/701/thumb.webp"},
        {"id": 42,"english_title":"Duplicate"},
        {"id": 100000000,"english_title":"Out of range"},
        {"id": 43,"media_id":"702","english_title":"Fallback title","thumbnail":"thumb.webp"}
    ]"""
    val listJson = """{"result":$cards,"num_pages":3,"per_page":25,"extra":"ignored"}"""
    val list = parseNhentaiList(listJson, page = 2)
    check(list.hasMore)
    check(!parseNhentaiList(listJson, page = 3).hasMore)
    check(list.comics.map { it.id } == listOf(-200_000_042, -200_000_043))
    check(list.comics.first().name == "原文サンプル")
    check(list.comics.last().name == "Fallback title")
    check(list.comics.map { it.coverUrl } == listOf(
        "https://t1.nhentai.net/galleries/701/thumb.webp",
        "https://t1.nhentai.net/galleries/702/thumb.webp",
    ))
    check(!parseNhentaiList(cards, page = 1, popular = true).hasMore)
    check(!parseNhentaiList("""{"result":[],"num_pages":0}""", page = 1).hasMore)
    check(runCatching { parseNhentaiList("""{"error":"denied"}""", page = 1) }.isFailure)
    check(runCatching { parseNhentaiList("<html>challenge</html>", page = 1) }.isFailure)

    val detail = """{
        "id":42,"media_id":"701","title":{"english":"Synthetic title","japanese":"原文サンプル","pretty":"Short"},
        "cover":{"path":"galleries/701/cover.jpg"},"thumbnail":{"path":"galleries/701/thumb.jpg"},
        "upload_date":1730000000,"num_pages":3,
        "tags":[{"type":"tag","name":"sample phrase"},{"type":"tag","name":"sample phrase"},
                {"type":"language","name":"chinese"},{"type":"category","name":"doujinshi"},
                {"type":"artist","name":"Sample Artist"},{"type":"parody","name":"Sample Series"},
                {"type":"character","name":"Sample Character"},{"type":"group","name":"Sample Group"}],
        "pages":[{"number":3,"path":"3.png"},{"number":1,"path":"galleries/701/1.jpg"},
                 {"number":2,"path":"https://i4.nhentai.net/galleries/701/2.jpg.webp"}]
    }"""
    val gallery = parseNhentaiGallery(detail, galleryId = 42)
    check(gallery.name == "原文サンプル" && gallery.createdAt == 1_730_000_000L)
    check(gallery.authorList == listOf("Sample Artist"))
    check(gallery.workList == listOf("Sample Series"))
    check(gallery.roleList == listOf("Sample Character"))
    check(gallery.tagList == listOf("sample phrase", "language:chinese", "category:doujinshi"))
    check(gallery.chapters.single().let { it.id == gallery.id.toLong() && it.pageCount == 3 && it.title == "全一篇" })
    check(nhentaiGalleryId(gallery.chapters.single().id) == 42)
    check(gallery.coverUrl == "https://t1.nhentai.net/galleries/701/cover.jpg")
    check(parseNhentaiGallery(detail.replace("galleries/701/cover.jpg", "http://invalid.example/cover.jpg"), 42)
        .coverUrl == "https://t1.nhentai.net/galleries/701/thumb.jpg")
    check(parseNhentaiPages(detail, galleryId = 42) == listOf(
        "https://i1.nhentai.net/galleries/701/1.jpg",
        "https://i4.nhentai.net/galleries/701/2.jpg.webp",
        "https://i1.nhentai.net/galleries/701/3.png",
    ))
    check(runCatching { parseNhentaiGallery(detail, galleryId = 41) }.exceptionOrNull() is NhentaiPayloadException)
    check(runCatching { parseNhentaiPages(detail.replace("\"num_pages\":3", "\"num_pages\":4"), 42) }
        .exceptionOrNull() is NhentaiPayloadException)
    check(runCatching { parseNhentaiPages(detail.replace("\"number\":2", "\"number\":3"), 42) }
        .exceptionOrNull() is NhentaiPayloadException)
    check(runCatching { parseNhentaiPages(detail.replace("3.png", "//invalid.example/3.png"), 42) }
        .exceptionOrNull() is NhentaiPayloadException)

    check(nhentaiImageUrl("https://I4.NHENTAI.NET:443/galleries/701/2.jpg.webp") ==
        "https://i4.nhentai.net/galleries/701/2.jpg.webp")
    check(nhentaiImageUrl("https://t.nhentai.net/galleries/701/thumb.png") != null)
    check(listOf(
        "http://i1.nhentai.net/galleries/701/1.jpg",
        "https://i1.nhentai.net.example/galleries/701/1.jpg",
        "https://i1.nhentai.net@invalid.example/galleries/701/1.jpg",
        "https://invalid.example@i1.nhentai.net/galleries/701/1.jpg",
        "https://i1.nhentai.net:444/galleries/701/1.jpg",
        "https://i1.nhentai.net/galleries/701/../1.jpg",
        "https://i1.nhentai.net/galleries/701/%2e%2e%2f1.jpg",
        "https://i1.nhentai.net/galleries/701/1.jpg?location=foreign",
        "https://i1.nhentai.net/galleries/701/1.jpg#fragment",
        "https://i1.nhentai.net/galleries/701/cover.svg",
    ).all { nhentaiImageUrl(it) == null })
    check(contentSourceEntries.single { it.id == ComicSources.NHENTAI }.let { it.available && it.domain == "nhentai.net" })
    check(ComicSources.keyForComicId(gallery.id) == ComicSources.NHENTAI)
    check(ComicSources.forChapterId(gallery.chapters.single().id) === NhentaiApi)
    check(ComicSources.displayReference(gallery.id) == "nhentai · #42")
    check(ComicSources.keyForComicId(42) == ComicSources.JM)
    check(ComicSources.keyForComicId(-42) == ComicSources.MANWA)
    check(ComicSources.keyForComicId(-2_000_042) == ComicSources.MANGA18FX)
    check(ComicSources.keyForComicId(-100_000_042) == ComicSources.WNACG)
    check(nhentaiTagLabel("language:chinese") == "中文")
    check(nhentaiTagLabel("category:doujinshi") == "同人志")
    check(nhentaiTagLabel("full color") == "全彩")
    check(nhentaiTagLabel("unmapped label") == "unmapped label")
    check(nhentaiTagQuery("unknown:label") == "tag:\"unknown:label\"")
    check(nhentaiTagQuery("full color") == "tag:\"full color\"")
    check(nhentaiTagQuery("language:chinese") == "language:\"chinese\"")
    check(nhentaiNormalizeQuery("  全彩 ") == "tag:\"full color\"")
    check(nhentaiNormalizeQuery("#42") == "#42")
    check(nhentaiQueryLabel("tag:\"full color\"") == "全彩")
    check(nhentaiQueryLabel("language:\"chinese\"") == "中文")
    check(nhentaiQueryLabel("tag:\"full color\" language:\"chinese\"") == "tag:\"full color\" language:\"chinese\"")
    println("nhentai synthetic payload, source routing and localized query checks passed (no network or images)")
}
