package com.liar.jmcomicplus.data.update

import com.liar.jmcomicplus.data.network.appVersion
import com.liar.jmcomicplus.data.network.httpClient
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class UpdateRepository(
    private val client: HttpClient = httpClient {
        install(HttpTimeout) {
            requestTimeoutMillis = 30_000
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 30_000
        }
    },
) {

    private val mutex = Mutex()
    private var checkedOnce = false

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    suspend fun checkForUpdate(force: Boolean = false) {
        mutex.withLock {
            if (!force && checkedOnce) return
            checkedOnce = true
            _state.value = UpdateState.Checking

            val release = runCatching { fetchLatestRelease() }.getOrNull()
            if (release == null) {
                _state.value = if (force) UpdateState.Failed else UpdateState.Idle
                return
            }

            val current = SemVersion.parse(appVersion()) ?: SemVersion(parts = emptyList())
            val latest = SemVersion.parse(release.tag)
            _state.value = when {
                latest == null -> if (force) UpdateState.Failed else UpdateState.Idle
                latest > current -> UpdateState.Available(release)
                else -> UpdateState.UpToDate
            }
        }
    }

    private suspend fun fetchLatestRelease(): ReleaseInfo {
        val response = client.get(UpdateConstants.RELEASES_ATOM_URL) {
            header(HttpHeaders.UserAgent, "JMComicPlus/${appVersion()}")
            header(HttpHeaders.Accept, "application/atom+xml, application/xml;q=0.9, */*;q=0.8")
        }
        val feed = response.body<String>()
        return AtomFeedParser.parseLatestRelease(feed)
            ?: error("解析发布订阅源失败")
    }
}
