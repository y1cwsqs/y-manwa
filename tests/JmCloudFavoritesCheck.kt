package com.liar.jmcomicplus.data.repository

import com.liar.jmcomicplus.data.model.AppSettings
import com.liar.jmcomicplus.data.model.CheckInRecord
import com.liar.jmcomicplus.data.model.DailyCheckInfo
import com.liar.jmcomicplus.data.model.FavoritePage
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.jmFavoriteQuery
import com.liar.jmcomicplus.data.network.parseJmFavoritePage
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

fun main() = runBlocking {
    fun parse(input: String) = parseJmFavoritePage(Json.parseToJsonElement(input), "https://cdn.example", accountId = 100)
    check(jmFavoriteQuery(2) == mapOf("page" to "2", "folder_id" to "0", "o" to "mr"))
    val favorite = (parse("""{"total":"1","list":[{"id":"7","name":"A","category":[],"author":["甲","乙"]}]}""") as ApiResult.Success).data
    val a = favorite.comics.single()
    check(a.id == 7 && a.authorList == listOf("甲", "乙") && a.isFavorite)
    check(a.coverUrl == "https://cdn.example/media/albums/7_3x4.jpg")
    check(favorite.completeRows && favorite.reportedTotal == 1)
    val unknown = (parse("""{"list":[{"id":8,"title":"B","author":"Artist"},{"id":-3}]}""") as ApiResult.Success).data
    val b = unknown.comics.single()
    check(b.id == 8 && b.name == "B" && b.authorList == listOf("Artist"))
    check(unknown.reportedTotal == null && !unknown.completeRows)
    check(parse("""{"total":0}""") is ApiResult.Error)
    check(parse("""{"total":1,"list":[{"id":-7}]}""") is ApiResult.Error)
    check(parse("""{"msg":"请登录","status":"login"}""") is ApiResult.Error)
    check(parse("""{"list":[{"id":"7","name":"A"}],"folder_list":[{"UID":"101"}],"total":"1"}""") is ApiResult.Error)
    check(parse("""{"list":[{"id":"7","name":"A"}],"folder_list":[{"UID":"100"}],"total":"1"}""") is ApiResult.Success)

    val imported = mutableListOf<JmComic>()
    val all = fetchJmFavoriteSnapshot({ true }, { imported.addAll(it) }) { page ->
        check(imported.size == page - 1)
        ApiResult.Success(FavoritePage(listOf(if (page == 1) a else b), 2))
    }
    check(all == ApiResult.Success(listOf(a, b)) && imported == listOf(a, b))
    imported.clear()
    check(fetchJmFavoriteSnapshot({ true }, { imported.addAll(it) }) { page ->
        ApiResult.Success(when (page) {
            1 -> FavoritePage(listOf(a), 3)
            2 -> FavoritePage(listOf(a, b), 2)
            else -> FavoritePage(emptyList(), 2)
        })
    } is ApiResult.Error && imported == listOf(a, b))
    check(fetchJmFavoriteSnapshot({ true }) { ApiResult.Success(FavoritePage(emptyList(), 0, null)) } is ApiResult.Error)
    check(fetchJmFavoriteSnapshot({ true }) { ApiResult.Success(FavoritePage(emptyList(), 0)) } == ApiResult.Success(emptyList<JmComic>()))
    var current = true
    check(fetchJmFavoriteSnapshot({ current }, { error("Switched account received favorites") }) {
        current = false
        ApiResult.Success(favorite)
    } is ApiResult.Error)

    val today = "2026-12-22"
    var checked = 0
    var reads = 0
    var submitted = 0
    suspend fun auto(
        enabled: Boolean = true,
        last: String = "",
        info: DailyCheckInfo = DailyCheckInfo(dailyId = 42),
        canContinue: () -> Boolean = { true },
        outcome: ApiResult<String> = ApiResult.Success("OK"),
    ) = runJmAutomaticCheckIn(enabled, today, last, canContinue,
        loadInfo = { reads++; ApiResult.Success(info) },
        recordExisting = { checked++; true },
        submit = { event -> check(event == 42); submitted++; outcome },
    )
    check(AppSettings().autoCheckIn)
    check(!auto(enabled = false) && !auto(last = today) && reads == 0)
    check(auto(info = DailyCheckInfo(records = listOf(CheckInRecord("2026-12-22 00:00", true, false)))))
    check(checked == 1 && submitted == 0)
    check(!auto(info = DailyCheckInfo(dailyId = 0)))
    val before = reads
    check(!auto(canContinue = { reads == before }) && submitted == 0)
    check(!auto(outcome = ApiResult.Error("Offline")))
    check(auto() && submitted == 2)
    println("JM favorite formats, progressive pagination, account isolation and silent daily check-in passed")
}
