package dev.leonidaremote

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dev.leonidaremote.loader.isPrivateLanHost
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Proxy
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Read-only discovery on the directly connected Wi-Fi subnet. */
internal object ManagerLan {
    data class Wifi(val network: Network, val local: Long, val first: Long, val last: Long)

    private fun number(address: InetAddress): Long =
        address.address.fold(0L) { n, b -> (n shl 8) or (b.toLong() and 255) }

    private fun ip(n: Long): String = (3 downTo 0).joinToString(".") { ((n shr (it * 8)) and 255).toString() }

    private fun literal(host: String): Long? {
        if (!Regex("""\d{1,3}(\.\d{1,3}){3}""").matches(host) || !isPrivateLanHost(host)) return null
        val octets = host.split('.').map { it.toIntOrNull() ?: return null }
        if (octets.any { it !in 0..255 } || octets.first() == 127) return null
        return octets.fold(0L) { n, b -> (n shl 8) or b.toLong() }
    }

    fun wifi(context: Context): Wifi? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val network = (listOfNotNull(cm.activeNetwork) + cm.allNetworks.toList()).distinct().firstOrNull {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } ?: return null
        val link = cm.getLinkProperties(network)?.linkAddresses?.firstOrNull {
            it.address is Inet4Address && it.prefixLength in 1..30
        } ?: return null
        val local = number(link.address)
        if (literal(ip(local)) == null) return null
        val mask = (0xffffffffL shl (32 - link.prefixLength)) and 0xffffffffL
        val subnet = local and mask
        val broadcast = subnet or (mask xor 0xffffffffL)
        return Wifi(network, local, subnet + 1, broadcast - 1)
    }

    private fun client(wifi: Wifi, interactive: Boolean = false) = OkHttpClient.Builder()
        .socketFactory(wifi.network.socketFactory)
        .proxy(Proxy.NO_PROXY)
        .connectTimeout(if (interactive) 3000 else 450, TimeUnit.MILLISECONDS)
        .readTimeout(if (interactive) 5000 else 900, TimeUnit.MILLISECONDS)
        .callTimeout(if (interactive) 8000 else 1400, TimeUnit.MILLISECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build()

    private fun verify(wifi: Wifi, client: OkHttpClient, host: String, port: Int): Boolean {
        val n = literal(host) ?: return false
        if (n !in wifi.first..wifi.last || n == wifi.local || port !in 1..65535) return false
        val base = "http://$host:$port"
        fun read(path: String, max: Long): String? =
            client.newCall(Request.Builder().url(base + path).header("Connection", "close").get().build()).execute().use {
                if (!it.isSuccessful) null else {
                    val body = it.peekBody(max + 1).bytes()
                    if (body.size.toLong() > max) null else body.toString(Charsets.UTF_8)
                }
            }
        return runCatching {
            val version = read("/version", 80)?.trim() ?: return false
            if (!Regex("""[vV]?\d+\.\d+\.\d+(?:[-+][A-Za-z0-9.]+)?""").matches(version)) return false
            // The v0.6.3 server exposes these fields through /get_config.
            // Do not treat an arbitrary open HTTP port as a console.
            val cfg = JSONObject(read("/get_config", 131072) ?: return false)
            cfg.opt("AUTOLOAD_ENABLED") is Boolean &&
                cfg.opt("AUTOLOAD_LIST") is String &&
                cfg.opt("AUTOLOAD_DELAY") is Number &&
                cfg.opt("AUTO_BROWSER_OPEN") is Boolean
        }.getOrDefault(false)
    }

    fun onSubnet(context: Context, host: String): Boolean {
        val network = wifi(context) ?: return false
        val address = literal(host) ?: return false
        return address in network.first..network.last && address != network.local
    }

    fun verified(context: Context, host: String, port: Int): Boolean {
        val wifi = wifi(context) ?: return false
        val client = client(wifi, interactive = true)
        return try { verify(wifi, client, host, port) || verify(wifi, client, host, port) }
        finally { client.connectionPool.evictAll() }
    }

    /** Explicit user-initiated fallback, limited to at most 254 local addresses. */
    fun discover(context: Context, port: Int): List<String> {
        val wifi = wifi(context) ?: return emptyList()
        if (wifi.last - wifi.first + 1 > 254) return emptyList()
        val client = client(wifi)
        val pool = Executors.newFixedThreadPool(16)
        return try {
            val work = (wifi.first..wifi.last).filter { it != wifi.local }.map { n ->
                java.util.concurrent.Callable {
                    val host = ip(n)
                    host.takeIf { verify(wifi, client, it, port) }
                }
            }
            pool.invokeAll(work, 25, TimeUnit.SECONDS).mapNotNull {
                if (it.isCancelled) null else runCatching { it.get() }.getOrNull()
            }
        } finally {
            pool.shutdownNow()
            client.connectionPool.evictAll()
        }
    }
}
