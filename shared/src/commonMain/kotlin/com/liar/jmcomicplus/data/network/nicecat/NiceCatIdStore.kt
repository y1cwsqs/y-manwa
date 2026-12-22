package com.liar.jmcomicplus.data.network.nicecat

import app.cash.sqldelight.db.SqlDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.di.AppContainer

private const val NICECAT_ID_OFFSET = 300_000_000L
private const val NICECAT_ID_LIMIT = 99_999_999L

internal object NiceCatIdStore {
    private val store by lazy { NiceCatIds(AppContainer.databaseDriver) }

    fun comicIdFor(webId: String): Int = store.comicIdFor(webId)
    fun webIdFor(comicId: Int): String? = store.webIdFor(comicId)
}

internal class NiceCatIds(driver: SqlDriver) {
    private val queries = AppDatabase(driver).niceCatIdsQueries

    fun comicIdFor(webId: String): Int {
        require(webId.length in 1..128 && webId.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "-_" })
        val local = queries.findId(webId).executeAsOneOrNull() ?: queries.transactionWithResult {
            queries.findId(webId).executeAsOneOrNull() ?: run {
                queries.putWebId(webId)
                queries.findId(webId).executeAsOneOrNull() ?: error("NiceCat 书架索引空间不足")
            }
        }
        return -(NICECAT_ID_OFFSET + local).toInt()
    }

    fun webIdFor(comicId: Int): String? {
        val local = -comicId.toLong() - NICECAT_ID_OFFSET
        return if (local in 1..NICECAT_ID_LIMIT) queries.findWebId(local).executeAsOneOrNull() else null
    }
}
