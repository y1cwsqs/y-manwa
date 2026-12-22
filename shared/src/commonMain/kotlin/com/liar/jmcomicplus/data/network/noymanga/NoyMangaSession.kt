package com.liar.jmcomicplus.data.network.noymanga

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject

internal const val NOY_MANGA_SESSION_COOKIE = "NOY_SESSION"

/** Process-local only; ticket identity, not an opaque token's value, guards stale responses. */
internal class NoyMangaSessionStore {
    class Session(val token: String)
    class LoginAttempt(val precedingLogout: Deferred<Unit>?)
    class LogoutAttempt(val session: Session, val completion: CompletableDeferred<Unit>)

    private val mutex = Mutex()
    private val _signedIn = MutableStateFlow(false)
    private val _sessionVersion = MutableStateFlow(0L)
    val signedIn: StateFlow<Boolean> = _signedIn.asStateFlow()
    val sessionVersion: StateFlow<Long> = _sessionVersion.asStateFlow()

    private var session: Session? = null
    private var pendingLogin: LoginAttempt? = null
    private var precedingLogout: Deferred<Unit>? = null

    suspend fun current(): Session? = mutex.withLock { session }

    suspend fun isCurrent(expected: Session): Boolean = mutex.withLock { session === expected }

    suspend fun beginLogin(): LoginAttempt = mutex.withLock {
        LoginAttempt(precedingLogout).also { pendingLogin = it }
    }

    suspend fun isCurrent(attempt: LoginAttempt): Boolean = mutex.withLock { pendingLogin === attempt }

    suspend fun completeLogin(attempt: LoginAttempt, token: String): Boolean = mutex.withLock {
        if (pendingLogin !== attempt) return@withLock false
        pendingLogin = null
        update(Session(token))
        true
    }

    suspend fun beginLogout(): LogoutAttempt? = mutex.withLock {
        pendingLogin = null
        val previous = session ?: return@withLock null
        update(null)
        val completion = CompletableDeferred<Unit>()
        precedingLogout = completion
        LogoutAttempt(previous, completion)
    }

    suspend fun expire(expected: Session): Boolean = mutex.withLock {
        if (session !== expected) return@withLock false
        update(null)
        true
    }

    private fun update(value: Session?) {
        session = value
        _signedIn.value = value != null
        _sessionVersion.value += 1
    }
}

internal fun parseNoyMangaLoginToken(payload: JsonObject, setCookie: List<String>): String = when (noyMangaStatus(payload)) {
    NoyMangaStatus.OK -> parseSessionCookie(setCookie)
        ?: throw NoyMangaPayloadException(NoyMangaPayloadIssue.MALFORMED)
    NoyMangaStatus.LOGIN, NoyMangaStatus.REJECTED -> throw NoyMangaPayloadException(NoyMangaPayloadIssue.REJECTED)
    NoyMangaStatus.UNKNOWN -> throw NoyMangaPayloadException(NoyMangaPayloadIssue.MALFORMED)
}

/** Read just one exact, non-expired session cookie. Never forward the raw Set-Cookie header. */
private fun parseSessionCookie(headers: List<String>): String? {
    val header = headers.singleOrNull {
        it.substringBefore(';').substringBefore('=').trim() == NOY_MANGA_SESSION_COOKIE
    } ?: return null
    if (header.length > 8_192) return null
    val parts = header.split(';')
    val prefix = "$NOY_MANGA_SESSION_COOKIE="
    val pair = parts.first().trimStart()
    if (!pair.startsWith(prefix)) return null
    val token = pair.removePrefix(prefix)
    if (token.length !in 1..4_096 || !token.all(::isCookieOctet)) return null
    for (part in parts.drop(1)) {
        val attribute = part.trim()
        if (attribute.substringBefore('=').equals("Max-Age", ignoreCase = true) &&
            attribute.substringAfter('=', "").toLongOrNull()?.let { it > 0 } != true
        ) return null
    }
    return token
}

private fun isCookieOctet(char: Char): Boolean =
    char == '!' || char in '#'..'+' || char in '-'..':' || char in '<'..'[' || char in ']'..'~'
