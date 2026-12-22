package com.liar.jmcomicplus.data.update

import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.core.content.FileProvider
import com.liar.jmcomicplus.data.network.AndroidAppContext
import java.io.File
import java.io.IOException
import java.net.Proxy
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

actual fun supportsApkInstall(): Boolean = "arm64-v8a" in Build.SUPPORTED_ABIS

actual suspend fun performApkUpdate(
    release: ReleaseInfo,
    onProgress: (Float?) -> Unit,
): ApkUpdateResult {
    if (!supportsApkInstall()) return ApkUpdateResult.Failed(ApkUpdateFailure.NO_INSTALLER)
    if (SemVersion.parse(release.tag) == null || release.apkSize !in 1L..UpdateConstants.MAX_APK_BYTES) {
        return ApkUpdateResult.Failed(ApkUpdateFailure.UNTRUSTED_SOURCE)
    }

    var apkFile: File? = null
    var handedOff = false
    try {
        val prepared = withContext(Dispatchers.IO) {
            val context = AndroidAppContext.context
            if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
                return@withContext ApkUpdateResult.Failed(ApkUpdateFailure.INSTALL_PERMISSION)
            }
            val dir = File(context.filesDir, APK_DIR)
            if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Cannot create APK directory")
            // The system installer might still be reading a previous APK. Only prune stale files.
            val cutoff = System.currentTimeMillis() - STAGING_TTL_MS
            dir.listFiles { file ->
                file.name.startsWith(STAGING_PREFIX) && file.name.endsWith(".apk") && file.lastModified() < cutoff
            }?.forEach { it.delete() }
            val file = File.createTempFile(STAGING_PREFIX, ".apk", dir)
            apkFile = file
            downloadApk(release, file, onProgress) ?: validateApk(file)
        }
        if (prepared != null) return prepared
        return withContext(Dispatchers.Main) {
            requestInstall(checkNotNull(apkFile)).also { handedOff = it == ApkUpdateResult.InstallRequested }
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        return ApkUpdateResult.Failed(ApkUpdateFailure.DOWNLOAD)
    } finally {
        if (!handedOff) apkFile?.delete()
    }
}

private suspend fun downloadApk(
    release: ReleaseInfo,
    target: File,
    onProgress: (Float?) -> Unit,
): ApkUpdateResult.Failed? {
    val location = get(release.apkUrl).use { response ->
        if (!UpdateConstants.isRedirect(response.code)) {
            return ApkUpdateResult.Failed(ApkUpdateFailure.DOWNLOAD, response.code)
        }
        response.headers.values("Location").singleOrNull()?.takeIf(UpdateConstants::isTrustedAssetRedirect)
            ?: return ApkUpdateResult.Failed(ApkUpdateFailure.UNTRUSTED_SOURCE)
    }
    coroutineContext.ensureActive()
    return get(location).use { response ->
        if (UpdateConstants.isRedirect(response.code)) return ApkUpdateResult.Failed(ApkUpdateFailure.UNTRUSTED_SOURCE)
        if (response.code != 200) return ApkUpdateResult.Failed(ApkUpdateFailure.DOWNLOAD, response.code)
        val body = response.body
        if (body.contentLength() >= 0 && body.contentLength() != release.apkSize) {
            return ApkUpdateResult.Failed(ApkUpdateFailure.INVALID_APK)
        }
        var downloaded = 0L
        var lastPercent = -1
        body.byteStream().use { input ->
            target.outputStream().buffered().use { output ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    coroutineContext.ensureActive()
                    val count = input.read(buffer)
                    if (count == -1) break
                    downloaded += count
                    if (downloaded > release.apkSize) return ApkUpdateResult.Failed(ApkUpdateFailure.INVALID_APK)
                    output.write(buffer, 0, count)
                    val percent = (downloaded * 100 / release.apkSize).toInt()
                    if (lastPercent != percent) {
                        lastPercent = percent
                        onProgress(percent / 100f)
                    }
                }
            }
        }
        if (downloaded == release.apkSize) null else ApkUpdateResult.Failed(ApkUpdateFailure.INVALID_APK)
    }
}

private val downloadClient by lazy {
    OkHttpClient.Builder()
        .proxy(Proxy.NO_PROXY)
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.MINUTES)
        .build()
}

private fun get(url: String): Response = downloadClient.newCall(
    Request.Builder().url(url)
        .header("User-Agent", "Y-Manwa-Updater")
        .header("Accept-Encoding", "identity")
        .get().build(),
).execute()

@Suppress("DEPRECATION") // The int-overload also supports devices older than API 33.
private fun validateApk(apk: File): ApkUpdateResult.Failed? {
    val context = AndroidAppContext.context
    val manager = context.packageManager
    val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    return try {
        val installed = manager.getPackageInfo(context.packageName, flags)
        val candidate = manager.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: return ApkUpdateResult.Failed(ApkUpdateFailure.INVALID_APK)
        if (candidate.packageName != installed.packageName) return ApkUpdateResult.Failed(ApkUpdateFailure.WRONG_PACKAGE)
        if (candidate.installedVersionCode() <= installed.installedVersionCode()) {
            return ApkUpdateResult.Failed(ApkUpdateFailure.NOT_NEWER)
        }
        // Compare current signer sets, not an arbitrary match in certificate history. Fail
        // closed for key rotations: public SigningInfo does not expose rotation capabilities.
        val installedSigners = installed.currentSigners()
        val candidateSigners = candidate.currentSigners()
        if (installedSigners.isEmpty() || installedSigners != candidateSigners) {
            return ApkUpdateResult.Failed(ApkUpdateFailure.WRONG_SIGNATURE)
        }
        null
    } catch (_: Exception) {
        ApkUpdateResult.Failed(ApkUpdateFailure.INVALID_APK)
    }
}

@Suppress("DEPRECATION")
private fun PackageInfo.installedVersionCode(): Long = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()

@Suppress("DEPRECATION")
private fun PackageInfo.currentSigners(): Set<Signature> =
    (if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners else signatures)?.toSet().orEmpty()

@Suppress("DEPRECATION")
private fun requestInstall(apkFile: File): ApkUpdateResult = try {
    val context = AndroidAppContext.context
    val manager = context.packageManager
    if (Build.VERSION.SDK_INT >= 26 && !manager.canRequestPackageInstalls()) {
        ApkUpdateResult.Failed(ApkUpdateFailure.INSTALL_PERMISSION)
    } else {
        val activity = AndroidAppContext.activity
        val apkUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, APK_MIME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val flags = PackageManager.MATCH_DEFAULT_ONLY or
            (if (Build.VERSION.SDK_INT >= 24) PackageManager.MATCH_SYSTEM_ONLY else 0)
        val candidates = manager.queryIntentActivities(installIntent, flags)
            .mapNotNull { it.activityInfo?.systemComponent() }.distinct()
        val resolved = manager.resolveActivity(installIntent, flags)?.activityInfo?.systemComponent()
        val installer = resolved?.takeIf { it in candidates } ?: candidates.singleOrNull()
        if (installer == null) {
            ApkUpdateResult.Failed(ApkUpdateFailure.NO_INSTALLER)
        } else {
            installIntent.component = installer
            (activity ?: context).startActivity(installIntent)
            ApkUpdateResult.InstallRequested
        }
    }
} catch (_: Exception) {
    ApkUpdateResult.Failed(ApkUpdateFailure.NO_INSTALLER)
}

private fun ActivityInfo.systemComponent(): ComponentName? =
    if (exported && applicationInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0) {
        ComponentName(packageName, name)
    } else null

private const val APK_DIR = "apk"
private const val APK_MIME = "application/vnd.android.package-archive"
private const val STAGING_PREFIX = "update-"
private const val STAGING_TTL_MS = 24 * 60 * 60 * 1000L
