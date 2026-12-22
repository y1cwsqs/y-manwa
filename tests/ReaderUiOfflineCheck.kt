package com.liar.jmcomicplus.ui.reader

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.createGraph
import androidx.navigation.navArgument
import androidx.savedstate.read
import com.liar.jmcomicplus.data.download.DownloadedLibrary
import com.liar.jmcomicplus.data.model.AppSettings
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ChapterImages
import com.liar.jmcomicplus.data.network.ComicSourceApi
import com.liar.jmcomicplus.data.network.manwa.ManwaListPage
import com.liar.jmcomicplus.data.repository.ComicRepository
import com.liar.jmcomicplus.ui.manwa.ManwaTab
import com.liar.jmcomicplus.ui.manwa.ManwaViewModel
import com.liar.jmcomicplus.ui.navigation.Routes
import java.lang.reflect.Proxy
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield

private val chapter1 = ComicChapter(101, "第1话", sort = 1)
private val chapter2 = ComicChapter(102, "第2话", sort = 2)
private val chapter3 = ComicChapter(103, "第3话", sort = 3)
private val comic = JmComic(1, "Reader fixture", chapters = listOf(chapter1, chapter2, chapter3))

/** Runs the production UI ViewModels with only synthetic repository responses and local CBZ indexes. */
fun main() = runBlocking {
    val prefix = "reader-ui-check-"
    val owner = Files.createTempDirectory(Path.of("build"), prefix).toRealPath()
    try {
        withContext(Dispatchers.Main) {
            checkReader(owner)
            checkTransitionAnchor()
            checkStaleSearch()
            checkRoutes()
        }
        println("ReaderUiOfflineCheck passed")
    } finally {
        check(owner == owner.toRealPath() && owner.fileName.toString().startsWith(prefix))
        Files.walk(owner).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) } }
    }
}

private suspend fun checkReader(owner: Path) {
    val folder = Files.createDirectory(owner.resolve("JM1"))
    fun writeArchive(chapterId: Long) {
        ZipOutputStream(Files.newOutputStream(folder.resolve("$chapterId.cbz"))).use { zip ->
            zip.putNextEntry(ZipEntry("page.jpg"))
            zip.write(byteArrayOf(1)) // Only the archive directory is used; no image decoding is invoked.
            zip.closeEntry()
        }
    }
    writeArchive(chapter2.id)
    writeArchive(chapter3.id)
    val library = DownloadedLibrary { owner.toString() }
    library.saveChapterIndex(comic.id, comic.chapters.map { it.id to it.title })

    val detail = CompletableDeferred<ApiResult<JmComic>>()
    val repository = ReaderRepository(autoResume = true) { detail.await() }
    ReaderViewModel(1, chapter1.id, repository, library).let { vm ->
        try {
            // Other chapters have CBZs; neither those nor this delayed detail may steal the entry.
            val first = vm.await { it.currentSource is ChapterSourceState.Ready }
            check(first.currentChapter?.id == chapter1.id && first.resumePageIndex == 2)
            detail.complete(ApiResult.Success(comic))
            val hydrated = vm.await { it.chapters == comic.chapters && it.sources[chapter2.id] is ChapterSourceState.Ready }
            check(hydrated.currentChapter == chapter1)
            check((hydrated.sources[chapter2.id] as ChapterSourceState.Ready).source is ChapterPageSource.LocalArchive)
            vm.switchChapter(chapter2.id)
            check(vm.await { it.currentChapter == chapter2 }.resumePageIndex == null)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    val offline = ReaderRepository(autoResume = false) { error("offline book read requested remote detail") }
    ReaderViewModel(1, chapter3.id, offline, library, downloadedEntry = true).let { vm ->
        try {
            val state = vm.await { it.chapters.size == 2 && it.currentSource is ChapterSourceState.Ready }
            check(state.currentChapter?.id == chapter3.id && state.resumePageIndex == null)
            check(state.chapters.map { it.title } == listOf(chapter2.title, chapter3.title))
            check(offline.detailCalls == 0 && offline.pageCalls.isEmpty())
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    ReaderViewModel(1, 104, offline, library, downloadedEntry = true).let { vm ->
        try {
            check(vm.await { it.currentSource is ChapterSourceState.Failed }.currentChapter?.id == 104L)
            writeArchive(104)
            vm.retryCurrent()
            val recovered = vm.await { it.currentSource is ChapterSourceState.Ready }
            check(recovered.currentChapter?.id == 104L && offline.detailCalls == 0 && offline.pageCalls.isEmpty())
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    ReaderViewModel(1, 0, offline, library).let { vm ->
        try {
            check(vm.await { it.currentSource is ChapterSourceState.Failed }.currentPageCount == 0)
            check(offline.detailCalls == 0 && offline.pageCalls.isEmpty())
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    val retry = ReaderRepository(autoResume = false) { ApiResult.Error("fixture detail not available") }
    retry.failNextPages = true
    ReaderViewModel(1, chapter1.id, retry, library).let { vm ->
        try {
            val failure = vm.await { it.currentSource is ChapterSourceState.Failed }
            check((failure.currentSource as ChapterSourceState.Failed).message.isNotBlank())
            vm.retryCurrent()
            val recovered = vm.await { it.currentSource is ChapterSourceState.Ready }
            check(recovered.currentChapter?.id == chapter1.id && recovered.resumePageIndex == null)
            check(retry.pageCalls == listOf(chapter1.id, chapter1.id))
        } finally {
            vm.viewModelScope.cancel()
        }
    }
}

private fun checkTransitionAnchor() {
    val reader = ReaderUiState(
        chapters = listOf(chapter1, chapter2),
        currentIndex = 0,
        resumePageIndex = 1,
        sources = mapOf(chapter1.id to ChapterSourceState.Ready(
            ChapterPageSource.Network(ChapterImages(List(4) { "fixture/$it.jpg" }, Int.MAX_VALUE, "")),
        )),
    )
    val sequence = buildReaderItems(reader)
    val transition = sequence.last() as ReaderItem.TransitionNext
    val lastPage = sequence[sequence.lastIndex - 1] as ReaderItem.Page
    val anchor = transition.pageAnchor(lastPage.pageAnchor(null))
    val pagesOnly = buildReaderItems(reader.copy(quickChapterSwitch = false))
    val restored = anchorTargetIndex(pagesOnly, anchor, chapter1.id, reader.resumePageIndex)
    check(pagesOnly[restored] == ReaderItem.Page(chapter1, 3))
}

private suspend fun ReaderViewModel.await(predicate: (ReaderUiState) -> Boolean): ReaderUiState =
    withTimeout(5_000) { uiState.first(predicate) }

private class ReaderRepository(
    autoResume: Boolean,
    val detail: suspend () -> ApiResult<JmComic>,
) : ComicRepository by (Proxy.newProxyInstance(
    ComicRepository::class.java.classLoader,
    arrayOf(ComicRepository::class.java),
    { _, method, _ -> error("unexpected repository call: ${method.name}") },
) as ComicRepository) {
    override val settings = MutableStateFlow(AppSettings(autoResumeReading = autoResume))
    var detailCalls = 0
    val pageCalls = mutableListOf<Long>()
    var failNextPages = false
    override fun recordComicRead(comicId: Int) = Unit
    override fun recordLocalWatchHistory(comic: JmComic) = Unit
    override fun loadChapterProgress(comicId: Int, chapterId: Long): Int = 2
    override suspend fun loadComicDetail(id: Int): ApiResult<JmComic> {
        detailCalls++
        return detail()
    }
    override suspend fun loadChapterImages(chapterId: Long): ApiResult<ChapterImages> {
        pageCalls += chapterId
        val urls = if (failNextPages) emptyList() else List(4) { "fixture/$it.jpg" }
        failNextPages = false
        return ApiResult.Success(ChapterImages(urls, Int.MAX_VALUE, ""))
    }
}

private suspend fun checkStaleSearch() {
    val started = CompletableDeferred<Unit>()
    val release = CompletableDeferred<Unit>()
    val finished = CompletableDeferred<Unit>()
    val popular = JmComic(3, "Current list")
    val api = object : ComicSourceApi {
        override val title = "fixture"
        override suspend fun homeList(page: Int, tag: String, sort: String): ApiResult<ManwaListPage> {
            if (tag == "old") {
                started.complete(Unit)
                withContext(NonCancellable) { release.await() }
                finished.complete(Unit)
                return ApiResult.Error("obsolete cancellation error")
            }
            return ApiResult.Success(ManwaListPage(listOf(popular, popular), false))
        }
        override suspend fun searchComics(keyword: String, page: Int): ApiResult<ManwaListPage> = error("not used")
        override suspend fun loadDetail(comicId: Int): ApiResult<JmComic> = error("not used")
        override suspend fun loadChapterImages(chapterId: Long): ApiResult<List<String>> = error("not used")
        override suspend fun loadImage(url: String): ApiResult<ImageBitmap> = error("not used")
    }
    val vm = ManwaViewModel(api, listOf(ManwaTab("old", "旧", "", "old"), ManwaTab("new", "新", "", "new")))
    try {
        withTimeout(5_000) { started.await() }
        vm.selectTab(1)
        withTimeout(5_000) { vm.uiState.first { !it.isLoading } }
        release.complete(Unit)
        withTimeout(5_000) { finished.await() }
        yield()
        check(vm.uiState.value.let { it.selectedKey == "new" && it.comics == listOf(popular) && it.errorMsg.isBlank() })
    } finally {
        release.complete(Unit)
        vm.viewModelScope.cancel()
    }
}

private fun checkRoutes() {
    val queryArg = navArgument(Routes.ARG_QUERY) { type = NavType.StringType; nullable = true; defaultValue = null }
    val nav = NavController().apply {
        navigatorProvider.addNavigator(ComposeNavigator())
        graph = createGraph(Routes.HOME) {
            composable(Routes.HOME) {}
            composable(Routes.SEARCH, listOf(queryArg)) {}
            composable(Routes.SOURCE_BROWSE, listOf(
                navArgument(Routes.ARG_SOURCE_ID) { type = NavType.StringType },
                navArgument(Routes.ARG_OPEN_SEARCH) { type = NavType.BoolType; defaultValue = false }, queryArg,
            )) {}
            composable(Routes.READER, listOf(
                navArgument(Routes.ARG_COMIC_ID) { type = NavType.LongType },
                navArgument(Routes.ARG_CHAPTER_ID) { type = NavType.LongType },
                navArgument(Routes.ARG_DOWNLOADED) { type = NavType.BoolType; defaultValue = false },
            )) {}
        }
    }
    val query = "第 3 话 / #12 & tag+name?"
    nav.navigate(Routes.search(query))
    val previousSearch = nav.currentBackStackEntry!!
    nav.navigate(Routes.sourceBrowse("mangaball", openSearch = true))
    nav.currentBackStackEntry!!.arguments!!.read {
        check(getString(Routes.ARG_SOURCE_ID) == "mangaball" && getBoolean(Routes.ARG_OPEN_SEARCH))
        check(getStringOrNull(Routes.ARG_QUERY) == null)
    }
    nav.navigate(Routes.sourceBrowse("hipmh", query = query))
    nav.currentBackStackEntry!!.arguments!!.read {
        check(getString(Routes.ARG_SOURCE_ID) == "hipmh" && getStringOrNull(Routes.ARG_QUERY) == query)
    }
    check(previousSearch.arguments!!.read { getString(Routes.ARG_QUERY) == query })
    nav.navigate(Routes.reader(-700_000_001L, -700_000_044L, downloaded = true))
    nav.currentBackStackEntry!!.arguments!!.read {
        check(getLong(Routes.ARG_COMIC_ID) == -700_000_001L && getLong(Routes.ARG_CHAPTER_ID) == -700_000_044L)
        check(getBoolean(Routes.ARG_DOWNLOADED))
    }
    nav.navigate(Routes.reader(1L, 101L))
    check(nav.currentBackStackEntry!!.arguments!!.read { !getBoolean(Routes.ARG_DOWNLOADED) })
}
