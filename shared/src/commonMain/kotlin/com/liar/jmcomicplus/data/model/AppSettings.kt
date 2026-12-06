package com.liar.jmcomicplus.data.model

import com.liar.jmcomicplus.data.network.JmApiConstants
import com.liar.jmcomicplus.proxy.ProxyDefaults
import kotlinx.serialization.Serializable

@Serializable
enum class NightMode(val label: String) {
    System("跟随系统"),
    Light("浅色"),
    Dark("深色")
}

@Serializable
enum class ReadMode(val label: String) {

    PageLTR("单页式（从左到右）"),

    PageRTL("单页式（从右到左）"),

    PageVertical("单页式（从上到下）"),

    Webtoon("条漫"),

    WebtoonGap("条漫（页间有空隙）");

    val isSinglePage: Boolean
        get() = this == PageLTR || this == PageRTL || this == PageVertical
}

@Serializable
enum class ReaderTheme(val label: String) {
    Auto("跟随系统"),
    White("白色"),
    Gray("灰色"),
    Black("黑色")
}

@Serializable
enum class AppLanguage(val languageTag: String?) {

    System(null),
    ZhCn("zh-CN"),
    ZhTw("zh-TW"),
    En("en-US")
}

@Serializable
data class UserProfile(
    val id: Int = 0,
    val username: String = "",
    val avatar: String = "",
    val level: Int = 0,
    val levelName: String = "",
    val jCoins: Int = 0,
    val experience: Int = 0,
    val nextLevelExperience: Int = 0,
    val experiencePercent: Float = 0f,
    val favoriteCount: Int = 0,
    val favoriteCapacity: Int = 0,
)

@Serializable
enum class ManwaCoverRate(val label: String, val ratio: Float) {
    Rate3x4("3X4", 3f / 4f),
    Square("1X1", 1f),
}

@Serializable
enum class ManwaViewMode(val label: String) {
    Cover("封面"),
    Info("详情"),
    TitleInCover("图文1"),
    TitleAndCover("图文2"),
}

@Serializable
enum class ManwaPagerMode(val label: String) {
    Stream("流式"),
    Pager("分页器"),
}

@Serializable
data class AppSettings(
    val nightMode: NightMode = NightMode.System,

    val dynamicColors: Boolean = false,

    val themeColor: Long = ThemeDefaults.PurpleSeed,

    val amoledMode: Boolean = false,

    val useFullscreenSettings: Boolean = false,

    val apiBaseUrl: String = JmApiConstants.DefaultApiHosts.first(),

    val imageSource: String = "",

    val remoteImageHost: String = "",
    val isLoggedIn: Boolean = false,
    val username: String = "",
    val userProfile: UserProfile? = null,

    val lastCheckInDate: String = "",

    val readMode: ReadMode = ReadMode.Webtoon,

    val showPageNumber: Boolean = false,

    val readerTheme: ReaderTheme = ReaderTheme.Auto,

    val doubleTapZoom: Boolean = true,

    val keepScreenOn: Boolean = false,

    val readerFullscreen: Boolean = false,

    val fontSize: Float = 1f,

    val borderWidth: Float = 0f,

    val autoCheckUpdate: Boolean = false,

    val language: AppLanguage = AppLanguage.System,

    val volumeKeyPaging: Boolean = false,

    val quickChapterSwitch: Boolean = true,

    val tapToTurnPage: Boolean = true,

    val autoResumeReading: Boolean = true,

    val autoCheckIn: Boolean = true,

    val favoritesSortMode: BookshelfSortMode = BookshelfSortMode.UPDATED,

    val favoritesSortReversed: Boolean = false,

    val downloadPath: String = "",

    /** 同时下载的章节数（章节级并发），上限见 DownloadEngine.MAX_CONCURRENCY_CEILING。 */
    val maxConcurrentDownloads: Int = 4,

    /** 单章内同时下载的图片数（图片级并发），上限见 DownloadEngine.MAX_IMAGE_CONCURRENCY_CEILING。 */
    val imageConcurrency: Int = 6,

    val downloadSpeedLimit: Int = 0,

    val proxyEnabled: Boolean = true,

    val proxySubscriptionUrl: String = ProxyDefaults.SUBSCRIPTION_URL,

    /** 默认线路：台湾家宽 2 直连节点（订阅里名字含「家宽2-直连」）。 */
    val proxySelectedNode: String = "台湾🚀家宽2-直连",

    /** 首次进入线路页时是否已自动套用默认节点（只执行一次，之后尊重手动选择）。 */
    val proxyDefaultApplied: Boolean = false,

    /** 当前书源：manwa。 */
    val activeSource: String = "manwa",

    /** 各内容源的累计使用时长（秒），key 为源 id。 */
    val sourceUsageSeconds: Map<String, Long> = emptyMap(),

    /** 漫蛙直连线路（base url），空 = 启动时自动选可用线路。 */
    val manwaHost: String = "",

    /** 自动优选线路：开启后始终用当前延迟最低的线路（持久化，跨启动生效）。 */
    val manwaAutoSelect: Boolean = false,

    /** 漫蛙是否走内置代理（true 时忽略 manwaHost 直连，改用代理节点）。默认走代理。 */
    val manwaUseProxy: Boolean = true,

    /** 展示节点信息：开启后在选线路界面显示线路延迟数值。 */
    val visualDelayEffect: Boolean = false,

    /** 漫蛙首页每行漫画数。 */
    val manwaColumnCount: Int = 4,

    /** 漫蛙首页封面比例。 */
    val manwaCoverRate: ManwaCoverRate = ManwaCoverRate.Rate3x4,

    /** 漫蛙首页展现形式。 */
    val manwaViewMode: ManwaViewMode = ManwaViewMode.TitleInCover,

    /** 漫蛙首页分页模式。 */
    val manwaPagerMode: ManwaPagerMode = ManwaPagerMode.Stream,
)

object ThemeDefaults {

    const val PurpleSeed: Long = 0xFF6750A4

    val themeColors: List<ThemeColorOption> = listOf(
        ThemeColorOption("紫色", 0xFF6750A4),
        ThemeColorOption("红色", 0xFFB3261E),
        ThemeColorOption("橙色", 0xFFE65100),
        ThemeColorOption("琥珀", 0xFFF9A825),
        ThemeColorOption("绿色", 0xFF2E7D32),
        ThemeColorOption("青绿", 0xFF00897B),
        ThemeColorOption("青色", 0xFF00ACC1),
        ThemeColorOption("蓝色", 0xFF1E88E5),
        ThemeColorOption("靛蓝", 0xFF3949AB),
        ThemeColorOption("品红", 0xFFD81B60),
        ThemeColorOption("粉红", 0xFFF06292),
        ThemeColorOption("棕色", 0xFF8D6E63),
        ThemeColorOption("蓝灰", 0xFF546E7A),
    )
}

data class ThemeColorOption(
    val name: String,
    val argb: Long,
)
