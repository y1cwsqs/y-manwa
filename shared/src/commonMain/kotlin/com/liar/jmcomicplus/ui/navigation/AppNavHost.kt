package com.liar.jmcomicplus.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.savedstate.read
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.common_back
import com.liar.jmcomicplus.generated.resources.common_cancel
import com.liar.jmcomicplus.generated.resources.common_delete
import com.liar.jmcomicplus.generated.resources.download_delete_confirm
import com.liar.jmcomicplus.generated.resources.download_selected_count_format
import com.liar.jmcomicplus.generated.resources.nav_about
import com.liar.jmcomicplus.generated.resources.nav_bookshelf
import com.liar.jmcomicplus.generated.resources.nav_category
import com.liar.jmcomicplus.generated.resources.nav_daily_check
import com.liar.jmcomicplus.generated.resources.nav_download
import com.liar.jmcomicplus.generated.resources.nav_history
import com.liar.jmcomicplus.generated.resources.nav_home
import com.liar.jmcomicplus.generated.resources.nav_licenses
import com.liar.jmcomicplus.generated.resources.nav_profile
import com.liar.jmcomicplus.generated.resources.nav_schedule
import com.liar.jmcomicplus.generated.resources.nav_search
import com.liar.jmcomicplus.generated.resources.nav_settings
import com.liar.jmcomicplus.generated.resources.login_register_hint
import com.liar.jmcomicplus.generated.resources.login_register_title
import com.liar.jmcomicplus.generated.resources.nav_update
import com.liar.jmcomicplus.generated.resources.update_home_notice
import org.jetbrains.compose.resources.stringResource
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.network.currentEpochSeconds
import com.liar.jmcomicplus.data.update.UpdateState
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.ui.adaptive.mouseDragPager
import com.liar.jmcomicplus.ui.about.AboutScreen
import com.liar.jmcomicplus.ui.bookshelf.BookshelfScreen
import com.liar.jmcomicplus.ui.bookshelf.BookshelfTab
import com.liar.jmcomicplus.ui.bookshelf.GroupEditorScreen
import com.liar.jmcomicplus.ui.category.CategoryScreen
import com.liar.jmcomicplus.ui.components.ComicCover
import com.liar.jmcomicplus.ui.detail.DetailLayout
import com.liar.jmcomicplus.ui.detail.DetailTransitionEasing
import com.liar.jmcomicplus.ui.detail.EXIT_DURATION_MILLIS
import com.liar.jmcomicplus.ui.detail.FlightCover
import com.liar.jmcomicplus.ui.detail.curvedCoverBounds
import com.liar.jmcomicplus.ui.detail.DetailScreen
import com.liar.jmcomicplus.ui.history.WatchHistoryScreen
import com.liar.jmcomicplus.ui.about.LicensesScreen
import com.liar.jmcomicplus.ui.home.HomeScreen
import com.liar.jmcomicplus.ui.login.LoginScreen
import com.liar.jmcomicplus.ui.profile.DailyCheckScreen
import com.liar.jmcomicplus.ui.profile.ManwaProfileScreen
import com.liar.jmcomicplus.ui.profile.ProfileScreen
import com.liar.jmcomicplus.ui.reader.ReaderScreen
import com.liar.jmcomicplus.ui.schedule.ScheduleScreen
import com.liar.jmcomicplus.ui.search.SearchScreen
import com.liar.jmcomicplus.ui.sourcepicker.ContentSourcePickerScreen
import com.liar.jmcomicplus.ui.manwa.ManwaScreen
import com.liar.jmcomicplus.ui.manwa.ManwaCategoryScreen
import com.liar.jmcomicplus.ui.manwa.ManwaHomeScreen
import com.liar.jmcomicplus.ui.manwa.SourceSwitch
import com.liar.jmcomicplus.ui.manwa.jm18Tabs
import com.liar.jmcomicplus.ui.manwa.manga18fxSearchTabs
import com.liar.jmcomicplus.ui.manwa.Manga18fxCatalogHome
import com.liar.jmcomicplus.ui.manwa.manwaMainTabs
import com.liar.jmcomicplus.ui.manwa.allManwaTabs
import com.liar.jmcomicplus.ui.manwa.nhentaiTabs
import com.liar.jmcomicplus.ui.manwa.WnacgHome
import com.liar.jmcomicplus.ui.manwa.wnacgCatalogTabs
import com.liar.jmcomicplus.data.network.nicecat.NiceCatApi
import com.liar.jmcomicplus.data.network.noymanga.NoyMangaApi
import com.liar.jmcomicplus.ui.nicecat.NiceCatNativeHome
import com.liar.jmcomicplus.ui.nicecat.NiceCatAgeNotice
import com.liar.jmcomicplus.ui.nicecat.OfficialWebContent
import com.liar.jmcomicplus.ui.nicecat.OfficialWebPage
import com.liar.jmcomicplus.ui.nicecat.OfficialWebSite
import com.liar.jmcomicplus.ui.nicecat.jmRegistrationPage
import com.liar.jmcomicplus.ui.nicecat.OptionalOfficialSource
import com.liar.jmcomicplus.ui.nicecat.niceCatTabs
import com.liar.jmcomicplus.ui.nicecat.NoyMangaNativeHome
import com.liar.jmcomicplus.ui.nicecat.NoyMangaSignInPane
import com.liar.jmcomicplus.ui.nicecat.NoyMangaSessionContent
import com.liar.jmcomicplus.ui.nicecat.noyMangaTabs
import com.liar.jmcomicplus.ui.nicecat.noyMangaOfficialBook
import com.liar.jmcomicplus.ui.nicecat.PicaWebHome
import com.liar.jmcomicplus.ui.manwa.baoziTabs
import com.liar.jmcomicplus.ui.manwa.hipmhTabs
import com.liar.jmcomicplus.ui.manwa.mangaballTabs
import com.liar.jmcomicplus.ui.settings.SettingsScreen
import com.liar.jmcomicplus.ui.wallpaper.AppWallpaperLayer
import com.liar.jmcomicplus.ui.wallpaper.LocalAppWallpaper
import com.liar.jmcomicplus.ui.wallpaper.WallpaperSettingsScreen
import com.liar.jmcomicplus.ui.wallpaper.supportsAppWallpaper
import com.liar.jmcomicplus.ui.wallpaper.wallpaperChromeColor
import com.liar.jmcomicplus.ui.wallpaper.wallpaperPageColor
import com.liar.jmcomicplus.ui.download.DownloadScreen
import com.liar.jmcomicplus.ui.download.DownloadViewModel
import com.liar.jmcomicplus.ui.update.UpdateScreen
import com.liar.jmcomicplus.ui.widget.other.LocalToastHost
import com.liar.jmcomicplus.ui.widget.other.ToastHost
import com.liar.jmcomicplus.ui.widget.other.rememberToastHostState
import com.liar.jmcomicplus.ui.widget.enhanced.EnhancedTopAppBar
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val LocalNiceCatAgeConfirmation = compositionLocalOf<MutableState<Boolean>> { error("Missing access state") }

class DetailTransitionStore {
    var sourceComic: JmComic? by mutableStateOf(null)
    var sourceBounds: Rect? by mutableStateOf(null)

    var flyingCover: FlightCover? by mutableStateOf(null)

    fun open(comic: JmComic, bounds: Rect?) {
        sourceComic = comic
        sourceBounds = bounds
        flyingCover = null
    }

    fun clear() {
        sourceComic = null
        sourceBounds = null
    }

    fun beginFlight(comic: JmComic, start: Rect, end: Rect) {
        flyingCover = FlightCover(comic, start, end)
    }

    fun endFlight() {
        flyingCover = null
    }
}

@Composable
private fun GlobalCoverFlight(
    flight: FlightCover,
    rootBounds: Rect?,
    onFinished: () -> Unit,
) {
    val density = LocalDensity.current
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(EXIT_DURATION_MILLIS, easing = DetailTransitionEasing),
        )
        onFinished()
    }
    val progressValue by remember { derivedStateOf { progress.value } }
    val currentBounds = curvedCoverBounds(
        start = flight.start,
        end = flight.end,
        progress = progressValue,
        maxBend = with(density) { 120.dp.toPx() },
    )

    val originX = rootBounds?.left ?: 0f
    val originY = rootBounds?.top ?: 0f
    val endWidth = flight.end.width.coerceAtLeast(1f)
    val endHeight = flight.end.height.coerceAtLeast(1f)
    val requestSize = with(density) {
        val width = DetailLayout.CoverWidthDp.dp.toPx().roundToInt()
        IntSize(width * 2, width * 8 / 3)
    }
    ComicCover(
        comic = flight.comic,
        requestSize = requestSize,
        modifier = Modifier
            .zIndex(100f)
            .offset {
                IntOffset(
                    x = (flight.end.left - originX).roundToInt(),
                    y = (flight.end.top - originY).roundToInt(),
                )
            }
            .size(
                width = with(density) { endWidth.toDp() },
                height = with(density) { endHeight.toDp() },
            )
            .graphicsLayer {
                translationX = currentBounds.left - flight.end.left
                translationY = currentBounds.top - flight.end.top
                scaleX = currentBounds.width / endWidth
                scaleY = currentBounds.height / endHeight
            },
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AppNavHost(
    onReturnToSourcePicker: () -> Unit,
    onSelectSource: (String) -> Unit,
    modifier: Modifier = Modifier,
    updateState: UpdateState = UpdateState.Idle,
    onAutomaticUpdateAnnounced: () -> Unit = {},
) {
    val navController = rememberNavController()
    val currentEntry by navController.currentBackStackEntryAsState()
    val route = currentEntry?.destination?.route
    val wallpaper = when (route) {
        Routes.READER, Routes.NICECAT_READER, Routes.NOYMANGA_READER, Routes.LOGIN, Routes.JM_REGISTER -> null
        else -> LocalAppWallpaper.current
    }
    var wallpaperPreviewScrim by remember { mutableStateOf<Int?>(null) }
    // Only the source's root leaves this graph. Child destinations keep their normal back stack.
    BackHandler(enabled = currentEntry?.destination?.route == Routes.HOME) {
        if (navController.currentDestination?.route == Routes.HOME) onReturnToSourcePicker()
    }

    val detailTransitionStore = remember { DetailTransitionStore() }

    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()

    // 按源累计使用时长：每 30 秒落一次增量，切源/离开时补最后一段。
    // 原实现只在 DisposableEffect 的 onDispose 里累加，用户一直待在同源不会写盘 → 界面永远显示"尚未使用"。
    LaunchedEffect(settings.activeSource) {
        val source = settings.activeSource
        if (source.isBlank()) return@LaunchedEffect
        val startedAt = currentEpochSeconds()
        var saved = 0L
        fun commit() {
            val delta = currentEpochSeconds() - startedAt - saved
            if (delta > 0) {
                AppContainer.repository.updateSettings {
                    val prev = it.sourceUsageSeconds[source] ?: 0L
                    it.copy(sourceUsageSeconds = it.sourceUsageSeconds + (source to (prev + delta)))
                }
                saved += delta
            }
        }
        try {
            while (true) {
                delay(30_000)
                commit()
            }
        } finally {
            commit()
        }
    }

    fun openUpdate() {
        onAutomaticUpdateAnnounced()
        navController.navigate(Routes.UPDATE) { launchSingleTop = true }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val checkInAccount = settings.userProfile?.id?.takeIf { settings.isLoggedIn && settings.autoCheckIn && it > 0 }
    LaunchedEffect(lifecycle, checkInAccount) {
        if (checkInAccount != null) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                AppContainer.repository.autoCheckInIfNeeded()
                delay(15 * 60_000L) // Also handles midnight or a transient connection failure while open.
            }
        }
    }

    fun openDetail(comic: JmComic, bounds: Rect?) {
        detailTransitionStore.open(comic, bounds)
        navController.navigate(Routes.detail(comic.id))
    }

    var rootBounds by remember { mutableStateOf<Rect?>(null) }
    val toastHostState = rememberToastHostState()
    val autoRelease = (updateState as? UpdateState.Available)?.takeIf { it.automatic }?.release
    val updateNotice = autoRelease?.let { stringResource(Res.string.update_home_notice, it.tag) }
    LaunchedEffect(route, lifecycle, settings.autoCheckUpdate, updateNotice) {
        if (route == Routes.HOME && settings.autoCheckUpdate && updateNotice != null) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                try {
                    toastHostState.showToast(updateNotice)
                } finally {
                    onAutomaticUpdateAnnounced()
                }
            }
        }
    }
    val niceCatAccess = rememberSaveable { mutableStateOf(false) }
    CompositionLocalProvider(LocalToastHost provides toastHostState, LocalAppWallpaper provides wallpaper, LocalNiceCatAgeConfirmation provides niceCatAccess) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { rootBounds = it.boundsInWindow() },
    ) {
        AppWallpaperLayer(Modifier.matchParentSize(), previewScrim = wallpaperPreviewScrim.takeIf { route == Routes.WALLPAPER })
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.fillMaxSize(),
        ) {
            composable(
                Routes.HOME,

                popEnterTransition = { fadeIn(tween(90)) },
                popExitTransition = { fadeOut(tween(90)) },
            ) {
                TopLevelTabs(
                    onSelectSource = onSelectSource,
                    onComicClick = ::openDetail,
                    onReadDownloadedChapter = { comicId, chapterId ->
                        navController.navigate(Routes.reader(comicId.toLong(), chapterId, downloaded = true))
                    },
                    onNavigateToSchedule = { navController.navigate(Routes.SCHEDULE) },
                    onNavigateToDownload = { navController.navigate(Routes.DOWNLOAD) },
                    onNavigateToSearch = {
                        val sourceId = settings.activeSource
                        navController.navigate(
                            if (sourceId == ComicSources.JM) Routes.search() else Routes.sourceBrowse(sourceId, openSearch = true),
                        )
                    },
                    onNavigateToCategory = {
                        val route = when (settings.activeSource) {
                            ComicSources.JM -> Routes.CATEGORY
                            ComicSources.MANGA18FX, ComicSources.WNACG, ComicSources.NHENTAI, ComicSources.NOYMANGA,
                            ComicSources.BAOZI, ComicSources.HIPMH, ComicSources.MANGABALL -> Routes.sourceBrowse(settings.activeSource)
                            else -> Routes.MANWA_CATEGORY
                        }
                        navController.navigate(route)
                    },
                    onNavigateToManwa = {
                        navController.navigate(Routes.sourceBrowse(ComicSources.MANWA, openSearch = true))
                    },
                    onNavigateToSettings = { navController.navigate(Routes.SETTINGS) },
                    onCheckUpdate = ::openUpdate,
                    onNavigateToLogin = { navController.navigate(Routes.LOGIN) },
                    onNavigateToHistory = { navController.navigate(Routes.HISTORY) },
                    onNavigateToDailyCheck = { navController.navigate(Routes.DAILY_CHECK) },
                    onNavigateToAbout = { navController.navigate(Routes.ABOUT) },
                    onOpenGroupEditor = { groupId ->
                        navController.navigate(Routes.groupEditor(groupId))
                    },
                )
            }
            composable(
                Routes.SEARCH,
                arguments = listOf(navArgument(Routes.ARG_QUERY) { type = NavType.StringType; nullable = true; defaultValue = null }),
            ) { entry ->
                var consumed by rememberSaveable { mutableStateOf(false) }
                SearchScreen(
                    onBack = { navController.popBackStack() },
                    onComicClick = ::openDetail,
                    initialQuery = if (consumed) null else entry.arguments?.read { getStringOrNull(Routes.ARG_QUERY) },
                    onInitialQueryConsumed = { consumed = true },
                )
            }
            composable(
                Routes.SOURCE_BROWSE,
                arguments = listOf(
                    navArgument(Routes.ARG_SOURCE_ID) { type = NavType.StringType },
                    navArgument(Routes.ARG_OPEN_SEARCH) { type = NavType.BoolType; defaultValue = false },
                    navArgument(Routes.ARG_QUERY) { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { entry ->
                val sourceId = entry.arguments?.read { getString(Routes.ARG_SOURCE_ID) }.orEmpty()
                val api = ComicSources.registered(sourceId)
                if (api == null) {
                    NestedScaffold("无法打开目录", onBack = { navController.popBackStack() }) { padding ->
                        Text("该书源没有原生目录。请返回首页选择书源。", Modifier.padding(padding).padding(16.dp))
                    }
                    return@composable
                }
                if (sourceId == ComicSources.NICECAT && !niceCatAccess.value) {
                    NestedScaffold("NiceCat", onBack = { navController.popBackStack() }) { padding ->
                        Box(Modifier.fillMaxSize().padding(padding)) { NiceCatAgeNotice(onConfirm = { niceCatAccess.value = true }) }
                    }
                    return@composable
                }
                if (sourceId == ComicSources.NOYMANGA) {
                    val signedIn by NoyMangaApi.signedIn.collectAsStateWithLifecycle()
                    if (!signedIn) {
                        NestedScaffold("NoyAcg", onBack = { navController.popBackStack() }) { padding ->
                            Box(Modifier.fillMaxSize().padding(padding)) { NoyMangaSignInPane() }
                        }
                        return@composable
                    }
                }
                var consumed by rememberSaveable { mutableStateOf(false) }
                WithSourceSession(sourceId) { ManwaScreen(
                    onBack = { navController.popBackStack() },
                    onComicClick = { comic -> openDetail(comic, null) },
                    initialSearchOpen = !consumed && entry.arguments?.read { getBoolean(Routes.ARG_OPEN_SEARCH) } == true,
                    initialQuery = if (consumed) null else entry.arguments?.read { getStringOrNull(Routes.ARG_QUERY) },
                    onInitialQueryConsumed = { consumed = true },
                    api = api,
                    tabs = when (sourceId) {
                        ComicSources.NHENTAI -> nhentaiTabs
                        ComicSources.MANGA18FX -> manga18fxSearchTabs
                        ComicSources.WNACG -> wnacgCatalogTabs.filter { it.key == "latest" || it.key == "rank-week-0" }
                        ComicSources.NICECAT -> niceCatTabs
                        ComicSources.NOYMANGA -> noyMangaTabs
                        ComicSources.BAOZI -> baoziTabs
                        ComicSources.HIPMH -> hipmhTabs
                        ComicSources.MANGABALL -> mangaballTabs
                        else -> allManwaTabs
                    },
                    searchScope = when (sourceId) {
                        ComicSources.NICECAT -> "搜索 NiceCat 官网 · 显示官网对外提供的结果"
                        ComicSources.NOYMANGA -> "搜索 NoyAcg 全年龄漫画"
                        else -> null
                    },
                ) }
            }
            composable(Routes.MANWA_CATEGORY) {
                ManwaCategoryScreen(
                    onBack = { navController.popBackStack() },
                    onComicClick = { comic ->
                        navController.navigate(Routes.detail(comic.id))
                    },
                )
            }
            composable(Routes.CATEGORY) {
                CategoryScreen(
                    onBack = { navController.popBackStack() },
                    onComicClick = ::openDetail,
                    onSearch = { query ->
                        navController.navigate(Routes.search(query))
                    },
                )
            }
            composable(Routes.SETTINGS) {
                NestedScaffold(stringResource(Res.string.nav_settings), onBack = { navController.popBackStack() }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        SettingsScreen(
                            onOpenWallpaper = if (supportsAppWallpaper) ({ navController.navigate(Routes.WALLPAPER) }) else null,
                            onCheckUpdate = ::openUpdate,
                        )
                    }
                }
            }
            composable(Routes.WALLPAPER) {
                NestedScaffold("应用壁纸", onBack = { navController.popBackStack() }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        WallpaperSettingsScreen { wallpaperPreviewScrim = it }
                    }
                }
            }
            composable(Routes.LOGIN) {
                NestedScaffold("登录禁漫账号", onBack = { navController.popBackStack() }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        LoginScreen(
                            onLoggedIn = { navController.popBackStack() },
                            onRegister = { navController.navigate(Routes.JM_REGISTER) { launchSingleTop = true } },
                        )
                    }
                }
            }
            composable(Routes.JM_REGISTER) { registrationEntry ->
                val activeEntry by navController.currentBackStackEntryAsState()
                NestedScaffold(stringResource(Res.string.login_register_title), onBack = { navController.popBackStack() }) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding)) {
                        Text(
                            stringResource(Res.string.login_register_hint),
                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (activeEntry == registrationEntry) {
                            OfficialWebContent(
                                jmRegistrationPage,
                                requestVersion = 0,
                                isTopmost = true,
                                modifier = Modifier.fillMaxWidth().weight(1f),
                            )
                        }
                    }
                }
            }
            composable(Routes.HISTORY) {
                NestedScaffold(stringResource(Res.string.nav_history), onBack = { navController.popBackStack() }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        WatchHistoryScreen(
                            onComicClick = ::openDetail,
                            onNavigateToLogin = { navController.navigate(Routes.LOGIN) },
                        )
                    }
                }
            }
            composable(Routes.SCHEDULE) {
                NestedScaffold(stringResource(Res.string.nav_schedule), onBack = { navController.popBackStack() }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        ScheduleScreen(onComicClick = ::openDetail)
                    }
                }
            }
            composable(Routes.DOWNLOAD) {
                val downloadViewModel: DownloadViewModel = viewModel { DownloadViewModel() }
                val downloadUiState by downloadViewModel.uiState.collectAsStateWithLifecycle()
                var pendingDownloadRemoval by remember {
                    mutableStateOf<com.liar.jmcomicplus.data.download.DownloadedSnapshot?>(null)
                }
                NestedScaffold(
                    title = stringResource(Res.string.nav_download),
                    onBack = { navController.popBackStack() },
                    actions = {
                        if (downloadUiState.editMode) {
                            Text(
                                text = stringResource(
                                    Res.string.download_selected_count_format,
                                    downloadUiState.selectedComicIds.size,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 4.dp),
                            )
                            IconButton(
                                onClick = { pendingDownloadRemoval = downloadUiState.removalRequest(downloadUiState.selectedComicIds) },
                                enabled = downloadUiState.selectedComicIds.isNotEmpty() && !downloadUiState.removing,
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = stringResource(Res.string.common_delete),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                            IconButton(onClick = downloadViewModel::exitEditMode) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(Res.string.common_cancel),
                                )
                            }
                        }
                    },
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        DownloadScreen(
                            viewModel = downloadViewModel,
                            onComicClick = ::openDetail,
                        )
                    }
                }
                pendingDownloadRemoval?.let { request ->
                    AlertDialog(
                        onDismissRequest = { pendingDownloadRemoval = null },
                        title = { Text(stringResource(Res.string.common_delete)) },
                        text = {
                            Text(
                                stringResource(
                                    Res.string.download_delete_confirm,
                                    request.comics.size,
                                ),
                            )
                        },
                        confirmButton = {
                            TextButton(
                                enabled = !downloadUiState.removing,
                                onClick = {
                                    pendingDownloadRemoval = null
                                    downloadViewModel.removeDownloaded(request)
                                },
                            ) {
                                Text(
                                    stringResource(Res.string.common_delete),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingDownloadRemoval = null }) {
                                Text(stringResource(Res.string.common_cancel))
                            }
                        },
                    )
                }
            }
            composable(Routes.DAILY_CHECK) {
                NestedScaffold(stringResource(Res.string.nav_daily_check), onBack = { navController.popBackStack() }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        DailyCheckScreen(onNavigateToLogin = { navController.navigate(Routes.LOGIN) })
                    }
                }
            }
            composable(
                route = Routes.GROUP_EDITOR,
                arguments = listOf(navArgument("groupId") { type = NavType.LongType; defaultValue = -1L }),
            ) {
                GroupEditorScreen(

                    groupId = it.arguments?.read { getLong("groupId") }?.takeIf { id -> id >= 0 },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.ABOUT) {
                NestedScaffold(stringResource(Res.string.nav_about), onBack = { navController.popBackStack() }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        AboutScreen(
                            onNavigateToLicenses = { navController.navigate(Routes.LICENSES) },
                        )
                    }
                }
            }
            composable(Routes.UPDATE) {
                NestedScaffold(stringResource(Res.string.nav_update), onBack = { navController.popBackStack() }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        UpdateScreen(onDismiss = { navController.popBackStack() })
                    }
                }
            }
            composable(Routes.LICENSES) {
                NestedScaffold(stringResource(Res.string.nav_licenses), onBack = { navController.popBackStack() }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) { LicensesScreen() }
                }
            }
            composable(
                route = Routes.DETAIL,
                arguments = listOf(navArgument(Routes.ARG_COMIC_ID) { type = NavType.IntType }),

                enterTransition = { fadeIn(tween(90)) },
                exitTransition = { fadeOut(tween(90)) },
                popEnterTransition = { fadeIn(tween(90)) },
                popExitTransition = { fadeOut(tween(30)) },
            ) { entry ->
                val comicId = entry.arguments?.read { getInt(Routes.ARG_COMIC_ID) } ?: 0
                val comicSource = ComicSources.keyForComicId(comicId)
                if (comicSource == ComicSources.NICECAT && !niceCatAccess.value) {
                    NestedScaffold("NiceCat", onBack = { navController.popBackStack() }) { padding ->
                        Box(Modifier.fillMaxSize().padding(padding)) { NiceCatAgeNotice(onConfirm = { niceCatAccess.value = true }) }
                    }
                    return@composable
                }
                if (comicSource == ComicSources.NOYMANGA) {
                    val signedIn by NoyMangaApi.signedIn.collectAsStateWithLifecycle()
                    if (!signedIn) {
                        NestedScaffold("NoyAcg", onBack = { navController.popBackStack() }) { padding ->
                            Box(Modifier.fillMaxSize().padding(padding)) { NoyMangaSignInPane() }
                        }
                        return@composable
                    }
                }
                val initialComic = detailTransitionStore.sourceComic?.takeIf { it.id == comicId }
                WithSourceSession(comicSource) { DetailScreen(
                    comicId = comicId,
                    initialComic = initialComic,
                    sourceBounds = detailTransitionStore.sourceBounds,
                    onBack = {
                        val popped = navController.popBackStack()
                        if (popped) detailTransitionStore.clear()
                    },
                    onStartExitFlight = { comic, start, end ->
                        detailTransitionStore.beginFlight(comic, start, end)
                    },
                    onStartReading = { _, chapterId ->
                        navController.navigate(Routes.reader(comicId.toLong(), chapterId))
                    },
                    onOpenOfficialReader = when (comicSource) {
                        ComicSources.NICECAT -> { { navController.navigate(Routes.niceCatReader(comicId)) } }
                        ComicSources.NOYMANGA -> { { navController.navigate(Routes.noyMangaReader(comicId)) } }
                        else -> null
                    },
                    onRequireLogin = { navController.navigate(Routes.LOGIN) },
                    onOpenRelated = { relatedId ->
                        detailTransitionStore.clear()
                        navController.navigate(Routes.detail(relatedId))
                    },
                    onSearchTag = { tag ->
                        val sourceId = ComicSources.keyForComicId(comicId)
                        navController.navigate(
                            if (sourceId == ComicSources.JM) Routes.search(tag) else Routes.sourceBrowse(sourceId, query = tag),
                        )
                    },
                ) }
            }
            composable(
                route = Routes.NICECAT_READER,
                arguments = listOf(navArgument(Routes.ARG_COMIC_ID) { type = NavType.IntType }),
            ) { entry ->
                val comicId = entry.arguments?.read { getInt(Routes.ARG_COMIC_ID) } ?: 0
                val page = remember(comicId) {
                    NiceCatApi.readerUrl(comicId)?.let { OfficialWebPage(OfficialWebSite.NiceCat, "官网阅读", it) }
                }
                NestedScaffold("NiceCat 官网阅读", onBack = { navController.popBackStack() }) { padding ->
                    if (!niceCatAccess.value) {
                        Box(Modifier.fillMaxSize().padding(padding)) { NiceCatAgeNotice(onConfirm = { niceCatAccess.value = true }) }
                    } else if (page != null) {
                        OfficialWebContent(page, requestVersion = 0, isTopmost = true, modifier = Modifier.fillMaxSize().padding(padding))
                    } else {
                        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                            Text("没有找到这部作品的官网地址，请返回目录重新打开。")
                        }
                    }
                }
            }
            composable(
                route = Routes.NOYMANGA_READER,
                arguments = listOf(navArgument(Routes.ARG_COMIC_ID) { type = NavType.IntType }),
            ) { entry ->
                val comicId = entry.arguments?.read { getInt(Routes.ARG_COMIC_ID) } ?: 0
                val page = remember(comicId) { noyMangaOfficialBook(comicId) }
                NestedScaffold("NoyAcg 官网阅读", onBack = { navController.popBackStack() }) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding)) {
                        if (page != null) {
                            Text("官网可能要求重新登录；App 与网页会话分开。", Modifier.padding(12.dp))
                            OfficialWebContent(page, requestVersion = 0, isTopmost = true, modifier = Modifier.fillMaxWidth().weight(1f))
                        } else Text("未找到有效的 NoyAcg 作品地址。", Modifier.padding(16.dp))
                    }
                }
            }
            composable(
                route = Routes.READER,
                arguments = listOf(
                    navArgument(Routes.ARG_COMIC_ID) { type = NavType.LongType },
                    navArgument(Routes.ARG_CHAPTER_ID) { type = NavType.LongType },
                    navArgument(Routes.ARG_DOWNLOADED) { type = NavType.BoolType; defaultValue = false },
                ),
                enterTransition = { fadeIn(tween(90)) },
                exitTransition = { fadeOut(tween(90)) },
                popEnterTransition = { fadeIn(tween(90)) },
                popExitTransition = { fadeOut(tween(90)) },
            ) { entry ->
                val comicId = entry.arguments?.read { getLong(Routes.ARG_COMIC_ID) } ?: 0L
                val chapterId = entry.arguments?.read { getLong(Routes.ARG_CHAPTER_ID) } ?: 0L
                ReaderScreen(
                    comicId = comicId,
                    chapterId = chapterId,
                    onBack = { navController.popBackStack() },
                    downloadedEntry = entry.arguments?.read { getBoolean(Routes.ARG_DOWNLOADED) } == true,
                )
            }
        }

        detailTransitionStore.flyingCover?.let { flight ->
            GlobalCoverFlight(
                flight = flight,
                rootBounds = rootBounds,
                onFinished = { detailTransitionStore.endFlight() },
            )
        }

        ToastHost(hostState = toastHostState)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopLevelTabs(
    onSelectSource: (String) -> Unit,
    onComicClick: (JmComic, Rect?) -> Unit,
    onReadDownloadedChapter: (Int, Long) -> Unit,
    onNavigateToSchedule: () -> Unit,
    onNavigateToDownload: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToCategory: () -> Unit,
    onNavigateToManwa: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onCheckUpdate: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToDailyCheck: () -> Unit,
    onNavigateToAbout: () -> Unit,
    onOpenGroupEditor: (Long?) -> Unit,
) {
    val destinations = TopLevelDestination.entries
    val pagerState = rememberPagerState(pageCount = { destinations.size })
    val scope = rememberCoroutineScope()
    val selectedIndex = pagerState.currentPage
    // 普通切页保留书架子页；仅「我的收藏」快捷入口主动切到收藏。
    var bookshelfTabIndex by rememberSaveable { mutableIntStateOf(BookshelfTab.Favorites.ordinal) }
    val onBookshelfTabChange: (BookshelfTab) -> Unit = { bookshelfTabIndex = it.ordinal }
    val openBookshelfFavorites: () -> Unit = {
        onBookshelfTabChange(BookshelfTab.Favorites)
        scope.launch { pagerState.animateScrollToPage(destinations.indexOf(TopLevelDestination.Bookshelf)) }
    }

    val density = LocalDensity.current
    val windowInfo = LocalWindowInfo.current
    val isWideScreen = with(density) {
        windowInfo.containerSize.width.toDp() >= WIDE_SCREEN_BREAKPOINT.dp
    }
    if (isWideScreen) {
        Row(modifier = Modifier.fillMaxSize()) {
            NavigationRail(
                modifier = Modifier.fillMaxHeight(),
                containerColor = wallpaperChromeColor(MaterialTheme.colorScheme.surface),
            ) {
                destinations.forEachIndexed { index, destination ->
                    NavigationRailItem(
                        selected = selectedIndex == index,
                        onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                        icon = {
                            Icon(
                                imageVector = if (selectedIndex == index) destination.selectedIcon else destination.unselectedIcon,
                                contentDescription = destination.localizedLabel(),
                            )
                        },
                        label = { Text(destination.localizedLabel()) },
                    )
                }
            }
            TopLevelPager(
                onSelectSource = onSelectSource,
                pagerState = pagerState,
                destinations = destinations,
                bookshelfTab = BookshelfTab.entries[bookshelfTabIndex],
                onBookshelfTabChange = onBookshelfTabChange,
                onComicClick = onComicClick,
                onReadDownloadedChapter = onReadDownloadedChapter,
                onNavigateToSchedule = onNavigateToSchedule,
                onNavigateToDownload = onNavigateToDownload,
                onNavigateToSearch = onNavigateToSearch,
                onNavigateToCategory = onNavigateToCategory,
                onNavigateToManwa = onNavigateToManwa,
                onNavigateToSettings = onNavigateToSettings,
                onCheckUpdate = onCheckUpdate,
                onNavigateToLogin = onNavigateToLogin,
                onNavigateToHistory = onNavigateToHistory,
                onNavigateToFavorites = openBookshelfFavorites,
                onNavigateToDailyCheck = onNavigateToDailyCheck,
                onNavigateToAbout = onNavigateToAbout,
                onOpenGroupEditor = onOpenGroupEditor,
                modifier = Modifier.weight(1f),
            )
        }
    } else {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = wallpaperPageColor(),
            contentColor = MaterialTheme.colorScheme.onSurface,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                NavigationBar(containerColor = wallpaperChromeColor(MaterialTheme.colorScheme.surfaceContainer)) {
                    destinations.forEachIndexed { index, destination ->
                        NavigationBarItem(
                            selected = selectedIndex == index,
                            onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                            icon = {
                                Icon(
                                    imageVector = if (selectedIndex == index) destination.selectedIcon else destination.unselectedIcon,
                                    contentDescription = destination.localizedLabel(),
                                )
                            },
                            label = { Text(destination.localizedLabel()) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            TopLevelPager(
                onSelectSource = onSelectSource,
                pagerState = pagerState,
                destinations = destinations,
                bookshelfTab = BookshelfTab.entries[bookshelfTabIndex],
                onBookshelfTabChange = onBookshelfTabChange,
                onComicClick = onComicClick,
                onReadDownloadedChapter = onReadDownloadedChapter,
                onNavigateToSchedule = onNavigateToSchedule,
                onNavigateToDownload = onNavigateToDownload,
                onNavigateToSearch = onNavigateToSearch,
                onNavigateToCategory = onNavigateToCategory,
                onNavigateToManwa = onNavigateToManwa,
                onNavigateToSettings = onNavigateToSettings,
                onCheckUpdate = onCheckUpdate,
                onNavigateToLogin = onNavigateToLogin,
                onNavigateToHistory = onNavigateToHistory,
                onNavigateToFavorites = openBookshelfFavorites,
                onNavigateToDailyCheck = onNavigateToDailyCheck,
                onNavigateToAbout = onNavigateToAbout,
                onOpenGroupEditor = onOpenGroupEditor,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        }
    }
}

@Composable
private fun TopLevelPager(
    onSelectSource: (String) -> Unit,
    pagerState: PagerState,
    destinations: List<TopLevelDestination>,
    bookshelfTab: BookshelfTab,
    onBookshelfTabChange: (BookshelfTab) -> Unit,
    onComicClick: (JmComic, Rect?) -> Unit,
    onReadDownloadedChapter: (Int, Long) -> Unit,
    onNavigateToSchedule: () -> Unit,
    onNavigateToDownload: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToCategory: () -> Unit,
    onNavigateToManwa: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onCheckUpdate: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onNavigateToDailyCheck: () -> Unit,
    onNavigateToAbout: () -> Unit,
    onOpenGroupEditor: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()
    val useWebGestures = isOfficialWebSource(settings.activeSource)
    HorizontalPager(
        state = pagerState,
        modifier = if (useWebGestures) modifier else modifier.mouseDragPager(pagerState, Orientation.Horizontal),
        beyondViewportPageCount = 1,
        userScrollEnabled = !useWebGestures,
    ) { page ->
        when (destinations[page]) {
            TopLevelDestination.Home -> HomeTab(
                onSelectSource = onSelectSource,
                isSelected = pagerState.settledPage == page,
                onComicClick = onComicClick,
                onNavigateToCategory = onNavigateToCategory,
                onNavigateToManwa = onNavigateToManwa,
                onNavigateToSearch = onNavigateToSearch,
                onNavigateToSchedule = onNavigateToSchedule,
            )
            TopLevelDestination.Bookshelf -> BookshelfScreen(
                tab = bookshelfTab,
                onTabChange = onBookshelfTabChange,
                isVisible = pagerState.settledPage == page,
                activeSource = settings.activeSource,
                onComicClick = onComicClick,
                onReadDownloadedChapter = onReadDownloadedChapter,
                onOpenGroupEditor = onOpenGroupEditor,
            )
            TopLevelDestination.Profile -> ProfileTab(
                onNavigateToSettings = onNavigateToSettings,
                onCheckUpdate = onCheckUpdate,
                onNavigateToHistory = onNavigateToHistory,
                onNavigateToFavorites = onNavigateToFavorites,
                onNavigateToDailyCheck = onNavigateToDailyCheck,
                onNavigateToDownload = onNavigateToDownload,
                onNavigateToAbout = onNavigateToAbout,
                onNavigateToLogin = onNavigateToLogin,
            )
        }
    }
}

@Composable
private fun WithSourceSession(sourceId: String, content: @Composable () -> Unit) {
    if (sourceId == ComicSources.NOYMANGA) NoyMangaSessionContent(content) else content()
}

@Composable
private fun HomeTab(
    onSelectSource: (String) -> Unit,
    isSelected: Boolean,
    onComicClick: (JmComic, Rect?) -> Unit,
    onNavigateToCategory: () -> Unit,
    onNavigateToManwa: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToSchedule: () -> Unit,
) {
    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()
    val useOfficialSearch = isOfficialWebSource(settings.activeSource)
    val noyMangaSignedIn by NoyMangaApi.signedIn.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    var showSourcePicker by remember { mutableStateOf(false) }
    var niceCatAccessConfirmed by LocalNiceCatAgeConfirmation.current

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = wallpaperPageColor(),
            contentColor = MaterialTheme.colorScheme.onSurface,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                EnhancedTopAppBar(
                    title = { Text(contentSourceName(settings.activeSource)) },
                    actions = {
                        // 切换内容源：点开「选择内容」页，选中即热切换（原来没有入口，只能退出重进）。
                        IconButton(onClick = { showSourcePicker = true }) {
                            Icon(Icons.Outlined.AutoStories, contentDescription = "切换内容源")
                        }
                        // 搜索按当前源分发：漫蛙走漫蛙搜索页，禁漫走通用搜索页（禁漫数据）。
                        if (!useOfficialSearch &&
                            (settings.activeSource != ComicSources.NICECAT || niceCatAccessConfirmed) &&
                            (settings.activeSource != ComicSources.NOYMANGA || noyMangaSignedIn)
                        ) IconButton(
                            onClick = if (settings.activeSource == ComicSources.MANWA) {
                                onNavigateToManwa
                            } else {
                                onNavigateToSearch
                            },
                        ) {
                            Icon(Icons.Outlined.Search, contentDescription = "搜索")
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                // 以源为 key 强制重建整棵首页：切换源后立刻加载新源数据，无需退出 App。
                // 只靠 ManwaHomeScreen 内部的 viewModel(key=api.title) 在部分场景不会重建（Pager 缓存页）。
                key(settings.activeSource) {
                    when (settings.activeSource) {
                        ComicSources.NICECAT -> NiceCatNativeHome(
                            isTopmost = isSelected && !showSourcePicker,
                            accessConfirmed = niceCatAccessConfirmed,
                            onConfirmAccess = { niceCatAccessConfirmed = true },
                            onComicClick = { comic -> onComicClick(comic, null) },
                        )
                        ComicSources.NOYMANGA -> NoyMangaNativeHome(
                            isTopmost = isSelected && !showSourcePicker,
                            onComicClick = { comic -> onComicClick(comic, null) },
                        )
                        PICA_WEB_SOURCE -> OptionalOfficialSource(
                            title = "哔咔漫画",
                            reason = "未接入原生目录和阅读。可按需通过 App 内置代理打开网页选线。",
                            isTopmost = isSelected && !showSourcePicker,
                        ) { PicaWebHome(isTopmost = isSelected && !showSourcePicker) }
                        ComicSources.MANGA18FX -> Manga18fxCatalogHome(onComicClick = { comic -> onComicClick(comic, null) })
                        ComicSources.WNACG -> WnacgHome(onComicClick = { comic -> onComicClick(comic, null) })
                        else -> ManwaHomeScreen(
                            onComicClick = { comic -> onComicClick(comic, null) },
                            onOpenCategory = onNavigateToCategory,
                            api = ComicSources.byKey(settings.activeSource),
                            tabs = when (settings.activeSource) {
                                ComicSources.JM -> jm18Tabs
                                ComicSources.NHENTAI -> nhentaiTabs
                                ComicSources.BAOZI -> baoziTabs
                                ComicSources.HIPMH -> hipmhTabs
                                ComicSources.MANGABALL -> mangaballTabs
                                else -> manwaMainTabs
                            },
                        )
                    }
                }
            }
        }

        if (showSourcePicker) {
            ContentSourcePickerScreen(
                currentSourceId = settings.activeSource,
                onConfirm = { id ->
                    showSourcePicker = false
                    onSelectSource(id)
                },
                onDismiss = { showSourcePicker = false },
                usage = settings.sourceUsageSeconds,
                sourceOrder = settings.sourceOrder,
                onSourceOrderChange = { order -> AppContainer.repository.updateSettings { it.copy(sourceOrder = order) } },
            )
        }
    }
}

@Composable
private fun ProfileTab(
    onNavigateToSettings: () -> Unit,
    onCheckUpdate: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onNavigateToDailyCheck: () -> Unit,
    onNavigateToDownload: () -> Unit,
    onNavigateToAbout: () -> Unit,
    onNavigateToLogin: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = wallpaperPageColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            EnhancedTopAppBar(
                title = { Text(stringResource(Res.string.nav_profile)) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (settings.activeSource) {
                ComicSources.MANWA, ComicSources.JM, ComicSources.MANGA18FX, ComicSources.WNACG, ComicSources.NHENTAI,
                ComicSources.NICECAT, ComicSources.NOYMANGA, PICA_WEB_SOURCE, BAOZI_MANGA_SOURCE,
                ComicSources.HIPMH, ComicSources.MANGABALL -> ManwaProfileScreen(
                    onNavigateToSettings = onNavigateToSettings,
                    onCheckUpdate = onCheckUpdate,
                    onNavigateToAbout = onNavigateToAbout,
                    onNavigateToLogin = onNavigateToLogin,
                    onNavigateToFavorites = onNavigateToFavorites,
                    onNavigateToHistory = onNavigateToHistory,
                    onNavigateToDailyCheck = onNavigateToDailyCheck,
                )
                else -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "该内容源暂未接入账号体系",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun NestedScaffold(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = wallpaperPageColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            EnhancedTopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.common_back))
                    }
                },
                actions = actions,
                scrollBehavior = scrollBehavior,
            )
        },
        content = { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 880.dp),
                ) {
                    content(PaddingValues(0.dp))
                }
            }
        },
    )
}

@Composable
private fun TopLevelDestination.localizedLabel(): String = when (this) {
    TopLevelDestination.Home -> stringResource(Res.string.nav_home)
    TopLevelDestination.Bookshelf -> stringResource(Res.string.nav_bookshelf)
    TopLevelDestination.Profile -> stringResource(Res.string.nav_profile)
}

private const val WIDE_SCREEN_BREAKPOINT = 840
