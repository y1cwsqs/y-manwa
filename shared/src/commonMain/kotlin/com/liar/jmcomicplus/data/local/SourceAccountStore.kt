package com.liar.jmcomicplus.data.local

import app.cash.sqldelight.db.SqlDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase

/** 某个内容源在 App 内的登录态。 */
data class SourceAccount(
    val source: String,
    val username: String,
    val credential: String,
    val updatedAt: Long,
)

/** 内容源账号登录态存储(source_account 表)。 */
class SourceAccountStore(
    driver: SqlDriver,
) {
    private val queries = AppDatabase(driver).appDatabaseQueries

    fun save(account: SourceAccount) {
        queries.upsertSourceAccount(
            account.source,
            account.username,
            account.credential,
            account.updatedAt,
        )
    }

    fun load(source: String): SourceAccount? = try {
        queries.selectSourceAccount(source).executeAsOneOrNull()?.let { row ->
            SourceAccount(
                source = row.source,
                username = row.username,
                credential = row.credential,
                updatedAt = row.updatedAt,
            )
        }
    } catch (e: Exception) {
        null
    }

    fun loadAll(): List<SourceAccount> = try {
        queries.selectSourceAccounts().executeAsList().map { row ->
            SourceAccount(
                source = row.source,
                username = row.username,
                credential = row.credential,
                updatedAt = row.updatedAt,
            )
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun delete(source: String) {
        queries.deleteSourceAccount(source)
    }
}
