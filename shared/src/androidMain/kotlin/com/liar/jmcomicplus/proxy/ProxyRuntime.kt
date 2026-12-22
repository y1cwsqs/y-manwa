package com.liar.jmcomicplus.proxy

import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

/**
 * 全局代理选择器：内核运行期间把 App 的网络请求转发到本地 mixed-port，其余时间直连。
 */
object ProxyRuntime {

    @Volatile
    private var activePort: Int = 0

    val selector: ProxySelector = object : ProxySelector() {
        override fun select(uri: URI?): List<Proxy> {
            val port = activePort
            val host = uri?.host.orEmpty()
            if (port <= 0 || isLoopback(host)) {
                return listOf(Proxy.NO_PROXY)
            }
            return listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", port)))
        }

        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
    }

    val requiredSelector: ProxySelector = object : ProxySelector() {
        override fun select(uri: URI?): List<Proxy> {
            val port = activePort
            if (port !in 1..65535) throw IOException("内置代理未连接")
            return listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", port)))
        }

        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
    }

    private fun isLoopback(host: String): Boolean =
        host.equals("127.0.0.1", true) ||
            host.equals("localhost", true) ||
            host == "::1" ||
            host == "[::1]"

    /** 必须在创建任何 HttpClient 之前调用。 */
    fun install() {
        ProxySelector.setDefault(selector)
    }

    fun setActivePort(port: Int) {
        activePort = port
        if (port > 0) {
            System.setProperty("http.proxyHost", "127.0.0.1")
            System.setProperty("http.proxyPort", port.toString())
            System.setProperty("https.proxyHost", "127.0.0.1")
            System.setProperty("https.proxyPort", port.toString())
        } else {
            clearSystemProperties()
        }
    }

    fun clear() {
        activePort = 0
        clearSystemProperties()
    }

    /** 当前内核代理端口，0 表示未运行。 */
    fun activePortValue(): Int = activePort

    private fun clearSystemProperties() {
        System.clearProperty("http.proxyHost")
        System.clearProperty("http.proxyPort")
        System.clearProperty("https.proxyHost")
        System.clearProperty("https.proxyPort")
    }
}

/** Android 端在 MainActivity.onCreate 里调用，保证早于业务 HttpClient 的创建。 */
fun installProxyRuntime() {
    ProxyRuntime.install()
}
