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
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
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
import com.liar.jmcomicplus.generated.resources.nav_favorites
import com.liar.jmcomicplus.generated.resources.nav_history
import com.liar.jmcomicplus.generated.resources.nav_home
import com.liar.jmcomicplus.generated.resources.nav_licenses
import com.liar.jmcomicplus.generated.resources.nav_login
import com.liar.jmcomicplus.generated.resources.nav_profile
import com.liar.jmcomicplus.generated.resources.nav_schedule
import com.liar.jmcomicplus.generated.resources.nav_search
import com.liar.jmcomicplus.generated.resources.nav_settings
import com.liar.jmcomicplus.generated.resources.nav_update
import org.jetbrains.compose.resources.stringResource
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.network.currentEpochSeconds
import com.liar.jmcomicplus.data.update.UpdateState
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.ui.adaptive.mouseDragPager
import com.liar.jmcomicplus.ui.about.AboutScreen
import com.liar.jmcomicplus.ui.bookshelf.BookshelfScreen
import com.liar.jmcomicplus.ui.bookshelf.GroupEditorScreen
import com.liar.jmcomicplus.ui.category.CategoryScreen
import com.liar.jmcomicplus.ui.components.ComicCover
import com.liar.jmcomicplus.ui.detail.DetailLayout
import com.liar.jmcomicplus.ui.detail.DetailTransitionEasing
import com.liar.jmcomicplus.ui.detail.EXIT_DURATION_MILLIS
import com.liar.jmcomicplus.ui.detail.FlightCover
import com.liar.jmcomicplus.ui.detail.curvedCoverBounds
import com.liar.jmcomicplus.ui.detail.DetailScreen
import com.liar.jmcomicplus.ui.favorite.FavoriteScreen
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
import com.liar.jmcomicplus.ui.manwa.manwaMainTabs
import com.liar.jmcomicplus.ui.settings.SettingsScreen
import com.liar.jmcomicplus.ui.download.DownloadScreen
import com.liar.jmcomicplus.ui.download.DownloadViewModel
import com.liar.jmcomicplus.ui.update.UpdateScreen
import com.liar.jmcomicplus.ui.widget.other.LocalToastHost
import com.liar.jmcomicplus.ui.widget.other.ToastHost
import com.liar.jmcomicplus.ui.widget.other.rememberToastHostState
import com.liar.jmcomicplus.ui.widget.enhanced.EnhancedTopAppBar
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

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

@Composable
fun AppNavHost(
    modifier: Modifier = Modifier,
    updateState: UpdateState = UpdateState.Idle,
) {
    val navController = rememberNavController()
    val detailTransitionStore = remember { DetailTransitionStore() }
    val navScope = rememberCoroutineScope()
    var pendingSearchQuery by rememberSaveable { mutableStateOf<String?>(null) }

    var updateNavigated by rememberSaveable { mutableStateOf(false) }

    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()

    // 按源累计使用时长：进入主页开始计时，切换源/退出主页时把上一段时长累加进对应源。
    DisposableEffect(settings.activeSource) {
        val source = settings.activeSource
        val startedAt = currentEpochSeconds()
        onDispose {
            val elapsed = currentEpochSeconds() - startedAt
            if (elapsed > 0 && source.isNotBlank()) {
                AppContainer.repository.updateSettings {
                    val prev = it.sourceUsageSeconds[source] ?: 0L
                    it.copy(sourceUsageSeconds = it.sourceUsageSeconds + (source to (prev + elapsed)))
                }
            }
        }
    }

    LaunchedEffect(updateState) {
        if (!updateNavigated && updateState is UpdateState.Available) {
            updateNavigated = true
            navController.navigate(Routes.UPDATE)
        }
    }

    LaunchedEffect(Unit) {
        runCatching { AppContainer.repository.autoCheckInIfNeeded() }
    }

    fun openDetail(comic: JmComic, bounds: Rect?) {
        detailTransitionStore.open(comic, bounds)
        navController.navigate(Routes.detail(comic.id))
    }

    var rootBounds by remember { mutableStateOf<Rect?>(null) }
    val toastHostState = rememberToastHostState()
    CompositionLocalProvider(LocalToastHost provides toastHostState) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { rootBounds = it.boundsInWindow() },
    ) {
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
                // HOME 是 NavHost 栈底：不再拦截返回键，交由系统直接退出应用。
                TopLevelTabs(
                    onComicClick = ::openDetail,
                    onNavigateToSchedule = { navController.navigate(Routes.SCHEDULE) },
                    onNavigateToDownload = { navController.navigate(Routes.DOWNLOAD) },
                    onNavigateToSearch = {
                        pendingSearchQuery = null
                        navController.navigate(Routes.SEARCH)
                    },
                    onNavigateToCategory = { navController.navigate(Routes.MANWA_CATEGORY) },
                    onNavigateToManwa = { navController.navigate(Routes.MANWA) },
                    onNavigateToSettings = { navController.navigate(Routes.SETTINGS) },
                    onNavigateToLogin = { navController.navigate(Routes.LOGIN) },
                    onNavigateToHistory = { navController.navigate(Routes.HISTORY) },
                    onNavigateToFavorites = { navController.navigate(Routes.FAVORITES) },
                    onNavigateToDailyCheck = { navController.navigate(Routes.DAILY_CHECK) },
                    onNavigateToAbout = { navController.navigate(Routes.ABOUT) },
                    onOpenGroupEditor = { groupId ->
                        navController.navigate(Routes.groupEditor(groupId))
                    },
                )
            }
            composable(Routes.SEARCH) {
                SearchScreen(
                    onBack = { navController.popBackStack() },
                    onComicClick = ::openDetail,
                    initialQuery = pendingSearchQuery,
                    onInitialQueryConsumed = { pendingSearchQuery = null },
                )
            }
            composable(Routes.MANWA) {
                ManwaScreen(
                    onBack = { navController.popBackStack() },
                    onComicClick = { comic ->
                        navController.navigate(Routes.detail(comic.id))
                    },
                    initialSearchOpen = true,
                    api = com.liar.jmcomicplus.data.network.ComicSources.byKey(
                        AppContainer.repository.settings.value.activeSource,
                    ),
                )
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
                        pendingSearchQuery = query
                        navController.navigate(Routes.SEARCH)
                    },
                )
            }
            composable(Routes.SETTINGS) {
                NestedScaffold(stringResource(Res.string.nav_settings), onBack = { navController.popBackStack() }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        SettingsScreen(
                            onCheckUpdate = {

                                navScope.launch {
                                    AppContainer.updateRepository.checkForUpdate(force = true)
                                }
                                navController.navigate(Routes.UPDATE)
                            },
                        )
                    }
                }
            }
            composable(Routes.LOGIN) {
                NestedScaffold(stringResource(Res.string.nav_login), onBack = { navController.popBackStack() }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        LoginScreen(onLoggedIn = { navController.popBackStack() })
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
            composable(Routes.FAVORITES) {
                NestedScaffold(stringResource(Res.string.nav_favorites), onBack = { navController.popBackStack() }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        FavoriteScreen(onComicClick = ::openDetail)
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
                var showDownloadDeleteConfirm by rememberSaveable { mutableStateOf(false) }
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
                                onClick = { showDownloadDeleteConfirm = true },
                                enabled = downloadUiState.selectedComicIds.isNotEmpty(),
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
                if (showDownloadDeleteConfirm) {
                    AlertDialog(
                        onDismissRequest = { showDownloadDeleteConfirm = false },
                        title = { Text(stringResource(Res.string.common_delete)) },
                        text = {
                            Text(
                                stringResource(
                                    Res.string.download_delete_confirm,
                                    downloadUiState.selectedComicIds.size,
                                ),
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    downloadViewModel.deleteSelected()
                                    showDownloadDeleteConfirm = false
                                },
                            ) {
                                Text(
                                    stringResource(Res.string.common_delete),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDownloadDeleteConfirm = false }) {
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
                val initialComic = detailTransitionStore.sourceComic?.takeIf { it.id == comicId }
                DetailScreen(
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
                    onRequireLogin = { navController.navigate(Routes.LOGIN) },
                    onOpenRelated = { relatedId ->
                        detailTransitionStore.clear()
                        navController.navigate(Routes.detail(relatedId))
                    },
                    onSearchTag = { tag ->
                        pendingSearchQuery = tag
                        navController.navigate(Routes.SEARCH)
                    },
                )
            }
            composable(
                route = Routes.READER,
                arguments = listOf(
                    navArgument(Routes.ARG_COMIC_ID) { type = NavType.LongType },
                    navArgument(Routes.ARG_CHAPTER_ID) { type = NavType.LongType },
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
    onComicClick: (JmComic, Rect?) -> Unit,
    onNavigateToSchedule: () -> Unit,
    onNavigateToDownload: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToCategory: () -> Unit,
    onNavigateToManwa: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onNavigateToDailyCheck: () -> Unit,
    onNavigateToAbout: () -> Unit,
    onOpenGroupEditor: (Long?) -> Unit,
) {
    val destinations = TopLevelDestination.entries
    val pagerState = rememberPagerState(pageCount = { destinations.size })
    val scope = rememberCoroutineScope()
    val selectedIndex = pagerState.currentPage

    val density = LocalDensity.current
    val windowInfo = LocalWindowInfo.current
    val isWideScreen = with(density) {
        windowInfo.containerSize.width.toDp() >= WIDE_SCREEN_BREAKPOINT.dp
    }
    if (isWideScreen) {
        Row(modifier = Modifier.fillMaxSize()) {
            NavigationRail(
                modifier = Modifier.fillMaxHeight(),
                containerColor = MaterialTheme.colorScheme.surface,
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
                pagerState = pagerState,
                destinations = destinations,
                onComicClick = onComicClick,
                onNavigateToSchedule = onNavigateToSchedule,
                onNavigateToDownload = onNavigateToDownload,
                onNavigateToSearch = onNavigateToSearch,
                onNavigateToCategory = onNavigateToCategory,
                onNavigateToManwa = onNavigateToManwa,
                onNavigateToSettings = onNavigateToSettings,
                onNavigateToLogin = onNavigateToLogin,
                onNavigateToHistory = onNavigateToHistory,
                onNavigateToFavorites = onNavigateToFavorites,
                onNavigateToDailyCheck = onNavigateToDailyCheck,
                onNavigateToAbout = onNavigateToAbout,
                onOpenGroupEditor = onOpenGroupEditor,
                modifier = Modifier.weight(1f),
            )
        }
    } else {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                NavigationBar {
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
                pagerState = pagerState,
                destinations = destinations,
                onComicClick = onComicClick,
                onNavigateToSchedule = onNavigateToSchedule,
                onNavigateToDownload = onNavigateToDownload,
                onNavigateToSearch = onNavigateToSearch,
                onNavigateToCategory = onNavigateToCategory,
                onNavigateToManwa = onNavigateToManwa,
                onNavigateToSettings = onNavigateToSettings,
                onNavigateToLogin = onNavigateToLogin,
                onNavigateToHistory = onNavigateToHistory,
                onNavigateToFavorites = onNavigateToFavorites,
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
    pagerState: PagerState,
    destinations: List<TopLevelDestination>,
    onComicClick: (JmComic, Rect?) -> Unit,
    onNavigateToSchedule: () -> Unit,
    onNavigateToDownload: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToCategory: () -> Unit,
    onNavigateToManwa: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onNavigateToDailyCheck: () -> Unit,
    onNavigateToAbout: () -> Unit,
    onOpenGroupEditor: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    HorizontalPager(
        state = pagerState,
        modifier = modifier.mouseDragPager(pagerState, Orientation.Horizontal),
        beyondViewportPageCount = 1,
    ) { page ->
        when (destinations[page]) {
            TopLevelDestination.Home -> HomeTab(
                onComicClick = onComicClick,
                onNavigateToCategory = onNavigateToCategory,
                onNavigateToManwa = onNavigateToManwa,
                onNavigateToSearch = onNavigateToSearch,
                onNavigateToSchedule = onNavigateToSchedule,
            )
            TopLevelDestination.Bookshelf -> BookshelfScreen(
                onComicClick = onComicClick,
            )
            TopLevelDestination.Profile -> ProfileTab(
                onNavigateToSettings = onNavigateToSettings,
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
private fun HomeTab(
    onComicClick: (JmComic, Rect?) -> Unit,
    onNavigateToCategory: () -> Unit,
    onNavigateToManwa: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToSchedule: () -> Unit,
) {
    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    var showSourcePicker by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        // 该抽屉是漫蛙专用的（线路测速 + 内代理），禁漫等其他源不应弹出，否则会看到漫蛙线路。
        gesturesEnabled = settings.activeSource == ComicSources.MANWA,
        drawerContent = {
            SourceDrawer(
                onClose = { scope.launch { drawerState.close() } },
            )
        },
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                EnhancedTopAppBar(
                    title = { Text(contentSourceName(settings.activeSource)) },
                    actions = {
                        // 搜索按当前源分发：漫蛙走漫蛙搜索页，禁漫走通用搜索页（禁漫数据）。
                        IconButton(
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
                ManwaHomeScreen(
                    onComicClick = { comic -> onComicClick(comic, null) },
                    onOpenCategory = onNavigateToCategory,
                    api = ComicSources.byKey(settings.activeSource),
                    tabs = if (settings.activeSource == ComicSources.JM) {
                        jm18Tabs
                    } else {
                        manwaMainTabs
                    },
                )
            }
        }

    if (showSourcePicker) {
        ContentSourcePickerScreen(
            currentSourceId = settings.activeSource,
            onConfirm = { id ->
                AppContainer.repository.updateSettings { it.copy(activeSource = id) }
                showSourcePicker = false
            },
            onDismiss = { showSourcePicker = false },
            usage = settings.sourceUsageSeconds,
        )
    }
    }
    }
}

@Composable
private fun ProfileTab(
    onNavigateToSettings: () -> Unit,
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
                // 漫蛙与禁漫都支持账号体系；ManwaProfileScreen 内部按 activeSource 区分展示。
                "manwa", "jm18" -> ManwaProfileScreen(
                    onNavigateToSettings = onNavigateToSettings,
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
