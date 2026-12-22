package com.liar.jmcomicplus.data.update

import com.liar.jmcomicplus.data.network.appVersion
import com.liar.jmcomicplus.data.network.httpClientDirect
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.head
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class UpdateRepository {
    private val client = httpClientDirect {
        expectSuccess = false
        followRedirects = false
        install(HttpTimeout) {
            requestTimeoutMillis = 12_000
            connectTimeoutMillis = 6_000
            socketTimeoutMillis = 8_000
        }
    }

    private val mutex = Mutex()
    private var checkedOnce = false

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    suspend fun checkForUpdate(force: Boolean = false) {
        // Both manual entry points and the automatic check share an in-flight result.
        if (_state.value == UpdateState.Checking) return
        mutex.withLock {
            if (!force && checkedOnce) return
            val previous = _state.value
            _state.value = UpdateState.Checking
            val result = try {
                val current = checkNotNull(SemVersion.parse(appVersion()))
                checkRelease(current, automatic = !force)
            } catch (error: CancellationException) {
                _state.value = previous
                throw error
            } catch (_: Exception) {
                UpdateState.Failed()
            }
            checkedOnce = true
            _state.value = result
        }
    }

    private suspend fun checkRelease(current: SemVersion, automatic: Boolean): UpdateState {
        val failure = try {
            return fetchFromApi(current, automatic)
        } catch (error: CancellationException) {
            throw error
        } catch (error: ReleasesApiException) {
            UpdateState.Failed(error.status, error.rateLimited)
        } catch (_: Exception) {
            UpdateState.Failed()
        }

        // The web fallback can prove a newer stable release, but cannot compare older pages.
        // Never infer "up to date" or "no release" from a failed or incomplete API result.
        val fallback = try {
            fetchFromLatestPage(current)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        return fallback?.let { UpdateState.Available(it, automatic) } ?: failure
    }

    private suspend fun fetchFromApi(current: SemVersion, automatic: Boolean): UpdateState {
        val catalog = ReleaseCatalog()
        for (page in 1..MAX_PAGES) {
            val response = client.get(UpdateConstants.RELEASES_API_URL) {
                header(HttpHeaders.UserAgent, USER_AGENT)
                header(HttpHeaders.Accept, "application/vnd.github+json")
                header("X-GitHub-Api-Version", "2022-11-28")
                parameter("per_page", PAGE_SIZE)
                parameter("page", page)
            }
            val status = response.status.value
            if (status != 200) {
                val rateLimited = status == 429 || status == 403 && (
                    response.headers["X-RateLimit-Remaining"] == "0" || response.headers["Retry-After"] != null
                )
                throw ReleasesApiException(status, rateLimited)
            }

            val parsed = GitHubReleaseParser.parsePage(response.bodyAsText())
            catalog.add(parsed)
            if (parsed.itemCount < PAGE_SIZE) return catalog.compareWith(current, automatic)
        }
        error("Releases exceeded the pagination limit")
    }

    private suspend fun fetchFromLatestPage(current: SemVersion): ReleaseInfo? {
        // GitHub controls this redirect and excludes drafts and pre-releases from /releases/latest.
        val latest = client.head(UpdateConstants.LATEST_RELEASE_PAGE_URL) { header(HttpHeaders.UserAgent, USER_AGENT) }
        if (!UpdateConstants.isRedirect(latest.status.value)) return null
        val tag = latest.headers.getAll(HttpHeaders.Location)?.singleOrNull()
            ?.let(UpdateConstants::latestReleaseTag) ?: return null
        if (checkNotNull(SemVersion.parse(tag)) <= current) return null

        val asset = client.head(UpdateConstants.downloadUrl(tag)) { header(HttpHeaders.UserAgent, USER_AGENT) }
        if (!UpdateConstants.isRedirect(asset.status.value)) return null
        val location = asset.headers.getAll(HttpHeaders.Location)?.singleOrNull()
            ?.takeIf(UpdateConstants::isTrustedAssetRedirect) ?: return null
        val payload = client.head(location) {
            header(HttpHeaders.UserAgent, USER_AGENT)
            header(HttpHeaders.AcceptEncoding, "identity")
        }
        if (payload.status.value != 200) return null
        val size = payload.headers.getAll(HttpHeaders.ContentLength)?.singleOrNull()?.toLongOrNull() ?: return null
        if (size !in 1L..UpdateConstants.MAX_APK_BYTES) return null
        return ReleaseInfo(tag, notes = "", apkSize = size)
    }

    private class ReleasesApiException(val status: Int, val rateLimited: Boolean) : Exception()

    private companion object {
        const val USER_AGENT = "Y-Manwa-Updater"
        const val PAGE_SIZE = 30
        const val MAX_PAGES = 20
    }
}
