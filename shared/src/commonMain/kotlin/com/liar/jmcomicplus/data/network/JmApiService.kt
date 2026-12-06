package com.liar.jmcomicplus.data.network

import com.liar.jmcomicplus.data.network.dto.CategoryListDto
import com.liar.jmcomicplus.data.network.dto.CheckInResponseDto
import com.liar.jmcomicplus.data.network.dto.CommentListDto
import com.liar.jmcomicplus.data.network.dto.DailyCheckDto
import com.liar.jmcomicplus.data.network.dto.ComicDetailDto
import com.liar.jmcomicplus.data.network.dto.ComicDetailTransform
import com.liar.jmcomicplus.data.network.dto.ComicListDto
import com.liar.jmcomicplus.data.network.dto.FavoriteListDto
import com.liar.jmcomicplus.data.network.dto.HomeSectionDto
import com.liar.jmcomicplus.data.network.dto.WatchHistoryListDto
import com.liar.jmcomicplus.data.network.dto.LoginDto
import com.liar.jmcomicplus.data.network.dto.RemoteSettingDto
import com.liar.jmcomicplus.data.network.dto.WeekComicListDto
import com.liar.jmcomicplus.data.network.dto.WeekDataDto
import io.ktor.http.HttpMethod
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement

class JmApiService(
    private val client: JmApiClient,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false

        isLenient = true
        coerceInputValues = true
    }

    suspend fun getHomeSections(): ApiResult<List<HomeSectionDto>> =
        decode(client.request("promote"))

    suspend fun getComicDetail(id: Int): ApiResult<ComicDetailDto> {
        val envelope = client.request("album", query = mapOf("id" to id.toString()))
        if (!envelope.isSuccess) {
            return ApiResult.Error(envelope.errorMsg ?: "请求失败")
        }
        val data = envelope.data ?: return ApiResult.Error("返回数据为空")
        return try {
            ApiResult.Success(json.decodeFromJsonElement(ComicDetailTransform, data))
        } catch (e: Exception) {
            ApiResult.Error("数据解析失败：${e.message}")
        }
    }

    suspend fun searchComics(
        page: Int,
        order: String,
        searchContent: String,
        category: Int = 0,
        type: String = "photos",
    ): ApiResult<ComicListDto> =
        decode(
            client.request(
                "search",
                query = mapOf(
                    "page" to page.toString(),
                    "o" to order,
                    "search_query" to searchContent,
                    "main_tag" to category.toString(),
                    "search_type" to type,
                ),
            )
        )

    suspend fun getWeekData(): ApiResult<WeekDataDto> =
        decode(client.request("week"))

    suspend fun getMonthData(): ApiResult<WeekDataDto> =
        decode(client.request("month"))

    suspend fun getWeekComics(page: Int, categoryId: String, typeId: String): ApiResult<WeekComicListDto> =
        decode(
            client.request(
                "week/filter",
                query = mapOf(
                    "page" to page.toString(),
                    "id" to categoryId,
                    "type" to typeId,
                ),
            )
        )

    suspend fun getMonthComics(page: Int, categoryId: String, typeId: String): ApiResult<WeekComicListDto> =
        decode(
            client.request(
                "month/filter",
                query = mapOf(
                    "page" to page.toString(),
                    "id" to categoryId,
                    "type" to typeId,
                ),
            )
        )

    suspend fun getCategoryList(): ApiResult<CategoryListDto> =
        decode(client.request("categories"))

    suspend fun getComicFilterList(
        page: Int,
        category: String,
        order: String,
    ): ApiResult<ComicListDto> =
        decode(
            client.request(
                "categories/filter",
                query = mapOf(
                    "page" to page.toString(),
                    "c" to category,
                    "o" to order,
                ),
            )
        )

    suspend fun getFavorites(page: Int, order: String = "time"): ApiResult<FavoriteListDto> =
        decode(
            client.request(
                "favorite",
                query = mapOf(
                    "page" to page.toString(),
                    "o" to order,
                    "folder_id" to "0",
                ),
            )
        )

    suspend fun getWatchHistory(page: Int): ApiResult<WatchHistoryListDto> =
        decode(client.request("watch_list", query = mapOf("page" to page.toString())))

    suspend fun getDailyCheckInfo(userId: Int): ApiResult<DailyCheckDto> =
        decode(client.request("daily", query = mapOf("user_id" to userId.toString())))

    suspend fun checkIn(userId: Int, dailyId: Int): ApiResult<CheckInResponseDto> {

        val envelope = client.request(
            "daily_chk",
            method = HttpMethod.Post,
            form = mapOf(
                "user_id" to userId.toString(),
                "daily_id" to dailyId.toString(),
            ),
        )
        if (!envelope.isSuccess) {
            return ApiResult.Error(envelope.errorMsg ?: "签到失败,请稍后重试")
        }
        if (envelope.data == null) {
            return ApiResult.Error("签到未生效,请确认账号已登录后重试")
        }
        return decode(envelope)
    }

    suspend fun favoriteComic(id: Int): ApiResult<Unit> =
        plain(client.request("favorite", method = HttpMethod.Post, form = mapOf("aid" to id.toString())))

    suspend fun likeComic(id: Int): ApiResult<Unit> =
        plain(client.request("like", method = HttpMethod.Post, form = mapOf("id" to id.toString())))

    suspend fun getComments(page: Int, comicId: Int): ApiResult<CommentListDto> =
        decode(
            client.request(
                "forum",
                query = mapOf(
                    "page" to page.toString(),
                    "aid" to comicId.toString(),
                    "mode" to "manhua",
                ),
            )
        )

    suspend fun postComment(
        content: String,
        comicId: Int,
        commentId: Int? = null,
    ): ApiResult<Unit> {
        val form = buildMap {
            put("comment", content)
            put("aid", comicId.toString())
            put("status", "0")
            commentId?.let { put("comment_id", it.toString()) }
        }
        return plain(client.request("comment", method = HttpMethod.Post, form = form))
    }

    suspend fun login(username: String, password: String): ApiResult<LoginDto> =
        decode(
            client.request(
                "login",
                method = HttpMethod.Post,
                form = mapOf("username" to username, "password" to password),
            )
        )

    suspend fun getRemoteSetting(): ApiResult<RemoteSettingDto> =
        decode(client.request("setting"))

    suspend fun getChapterImages(chapterId: Long): ApiResult<ChapterImages> {
        val query = mapOf(
            "id" to chapterId.toString(),
            "app_img_shunt" to "1",
            "mode" to "vertical",
            "page" to "0",
            "express" to "off",
            "v" to currentEpochSeconds().toString(),
        )
        // 依次尝试各镜像域名，直到解析出图片列表（个别域名可能返回空 images）。
        val hosts: List<String?> = buildList {
            add(null) // null = 当前配置的 apiBaseUrl
            JmApiConstants.DefaultApiHosts.forEach { add(it) }
        }.distinct()

        var lastError = "章节图片解析失败"
        for (host in hosts) {
            val html = client.rawRequest(
                "chapter_view_template",
                query = query,
                tokenSecret = JmApiConstants.ChapterTokenSecret,
                baseUrl = host,
            )
            val parsed = ChapterHtmlParser.parse(html)
            if (parsed != null && parsed.urls.isNotEmpty()) {
                return ApiResult.Success(parsed)
            }
            lastError = ChapterHtmlParser.diagnose(html) ?: "章节图片解析失败"
        }
        return ApiResult.Error(lastError)
    }

    private inline fun <reified T> decode(envelope: ApiEnvelope): ApiResult<T> {
        if (!envelope.isSuccess) {
            return ApiResult.Error(envelope.errorMsg ?: "请求失败")
        }
        val data = envelope.data ?: return ApiResult.Error("返回数据为空")
        return try {
            ApiResult.Success(json.decodeFromJsonElement<T>(data))
        } catch (e: Exception) {
            ApiResult.Error("数据解析失败：${e.message}")
        }
    }

    private fun plain(envelope: ApiEnvelope): ApiResult<Unit> {
        return if (envelope.isSuccess) {
            ApiResult.Success(Unit)
        } else {
            ApiResult.Error(envelope.errorMsg ?: "请求失败")
        }
    }
}
