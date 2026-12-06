package com.liar.jmcomicplus

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.liar.jmcomicplus.data.network.AndroidAppContext
import com.liar.jmcomicplus.proxy.installProxyRuntime
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {

        CrashLog.install(applicationContext)
        AndroidAppContext.init(applicationContext)
        AndroidAppContext.attachActivity(this)

        installProxyRuntime()

        installSplashScreen()
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(

            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),

            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )

        setContent {
            App()
        }
    }

    override fun onDestroy() {
        AndroidAppContext.detachActivity(this)
        super.onDestroy()
    }
}

object CrashLog {

    private const val TAG = "JMComicPlus"
    private const val DIR_NAME = "crash_logs"
    private const val FILE_PREFIX = "crash_"
    private const val FILE_SUFFIX = ".log"

    @Volatile
    private var installed = false

    @Synchronized
    fun install(context: Context) {
        if (installed) return
        installed = true

        val appContext = context.applicationContext
        val originalHandler = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            writeCrash(appContext, thread, throwable)
            originalHandler?.uncaughtException(thread, throwable)
                ?: Runtime.getRuntime().exit(1)
        }
    }

    private fun writeCrash(context: Context, thread: Thread, throwable: Throwable) {
        try {
            val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
            val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss_SSS", Locale.US).format(Date())
            val file = File(dir, "$FILE_PREFIX$timestamp$FILE_SUFFIX")

            PrintWriter(FileWriter(file, true)).use { writer ->
                writer.println("Time: $timestamp")
                writer.println("Thread: ${thread.name} (id=${thread.id})")
                writer.println("Package: ${context.packageName}")
                writer.println("Version: ${appVersion(context)}")
                writer.println()
                throwable.printStackTrace(writer)
                var cause = throwable.cause
                while (cause != null) {
                    writer.println()
                    writer.println("Caused by:")
                    cause.printStackTrace(writer)
                    cause = cause.cause
                }
            }

            Log.e(TAG, "Crash log saved to ${file.absolutePath}", throwable)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write crash log", e)
        }
    }

    private fun appVersion(context: Context): String {
        return try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            "${info.versionName} ($code)"
        } catch (_: Exception) {
            "unknown"
        }
    }
}
