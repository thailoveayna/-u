package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.model.AudioQuality
import com.example.model.NetworkQualityPrefs
import com.example.model.SecureDnsPreset
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Runtime-configurable DNS-over-HTTPS (DoH) resolver supporting Cloudflare, Google,
 * AdGuard, Quad9, and custom DoH servers with TTL caching and instant fail-safe
 * fallback to Android's system resolver.
 */
object SecureDnsBus : Dns {

    private data class CachedEntry(val addresses: List<InetAddress>, val expiresAtMs: Long)

    @Volatile
    private var activePreset: SecureDnsPreset = SecureDnsPreset.SYSTEM

    @Volatile
    private var activeCustomUrl: String = ""

    @Volatile
    private var dohCooldownUntilMs: Long = 0L

    private val cache = ConcurrentHashMap<String, CachedEntry>()

    // Bootstrap client always uses system DNS to resolve the DoH host itself (avoids recursion)
    private val dohBootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(Dns.SYSTEM)
            .connectionPool(okhttp3.ConnectionPool(4, 5, TimeUnit.MINUTES))
            .connectTimeout(1_800, TimeUnit.MILLISECONDS)
            .readTimeout(2_200, TimeUnit.MILLISECONDS)
            .callTimeout(2_800, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun configure(preset: SecureDnsPreset, customUrl: String) {
        val cleanCustom = customUrl.trim()
        if (activePreset != preset || activeCustomUrl != cleanCustom) {
            activePreset = preset
            activeCustomUrl = cleanCustom
            dohCooldownUntilMs = 0L
            cache.clear()
        }
    }

    fun resolveActiveEndpoint(): String? = when (activePreset) {
        SecureDnsPreset.SYSTEM -> null
        SecureDnsPreset.CUSTOM -> activeCustomUrl.takeIf { it.startsWith("https://") }
        else -> activePreset.dohUrl
    }

    private fun putCache(hostname: String, addresses: List<InetAddress>, ttlMs: Long) {
        if (addresses.isEmpty()) return
        if (cache.size > 160) {
            val now = System.currentTimeMillis()
            cache.entries.removeIf { it.value.expiresAtMs <= now }
            if (cache.size > 160) {
                cache.keys.take(40).forEach { cache.remove(it) }
            }
        }
        cache[hostname] = CachedEntry(addresses, System.currentTimeMillis() + ttlMs)
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val now = System.currentTimeMillis()
        cache[hostname]?.let { cached ->
            if (cached.expiresAtMs > now && cached.addresses.isNotEmpty()) {
                return cached.addresses
            }
        }

        val endpoint = resolveActiveEndpoint()
        if (endpoint != null && now >= dohCooldownUntilMs && !endpoint.contains(hostname, ignoreCase = true)) {
            val resolved = queryDohJson(endpoint, hostname)
            if (resolved.isNotEmpty()) {
                putCache(hostname, resolved, ttlMs = 300_000L)
                return resolved
            } else {
                // Fast circuit-breaker: if DoH fails/times out, bypass for 45s so audio streaming never stalls
                dohCooldownUntilMs = System.currentTimeMillis() + 45_000L
            }
        }

        val systemResolved = Dns.SYSTEM.lookup(hostname)
        if (systemResolved.isNotEmpty()) {
            putCache(hostname, systemResolved, ttlMs = 120_000L)
        }
        return systemResolved
    }

    private fun queryDohJson(endpoint: String, hostname: String): List<InetAddress> {
        return runCatching {
            val sep = if (endpoint.contains("?")) "&" else "?"
            val url = "$endpoint${sep}name=$hostname&type=A"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/dns-json")
                .header("User-Agent", "AuraMusic/2.9")
                .build()
            dohBootstrapClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return emptyList()
                val answers = JSONObject(body).optJSONArray("Answer") ?: return emptyList()
                val results = ArrayList<InetAddress>()
                for (i in 0 until answers.length()) {
                    val ans = answers.optJSONObject(i) ?: continue
                    val type = ans.optInt("type", -1)
                    if (type == 1 || type == 28) {
                        val ip = ans.optString("data", "").trim()
                        if (ip.isNotEmpty()) {
                            runCatching { InetAddress.getByName(ip) }.getOrNull()?.let { results.add(it) }
                        }
                    }
                }
                results
            }
        }.getOrDefault(emptyList())
    }
}

/**
 * Resolves live network transport (Wi-Fi vs Metered Mobile Data) for granular media quality
 * and data-saving artwork sizing. Uses a lightweight 5s TTL snapshot so UI taps never block on
 * ConnectivityManager Binder IPC.
 */
object NetworkQualityHelper {
    @Volatile
    var smallArtworkOnMobileData: Boolean = false

    @Volatile
    var lastKnownMeteredMobile: Boolean = false

    @Volatile
    private var lastNetworkCheckRealtimeMs: Long = 0L

    @Volatile
    private var lastTransportSignature: String = ""

    /** Returns a compact transport signature ("WIFI", "CELL", "OTHER", "NONE") to detect Wi-Fi <-> 5G handoffs. */
    fun currentTransportSignature(context: Context): String {
        return runCatching {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return "NONE"
            val active = cm.activeNetwork ?: return "NONE"
            val caps = cm.getNetworkCapabilities(active) ?: return "NONE"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELL"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETH"
                else -> "OTHER"
            }
        }.getOrDefault("NONE").also { lastTransportSignature = it }
    }

    fun isOnMobileData(context: Context): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        if (lastNetworkCheckRealtimeMs != 0L && now - lastNetworkCheckRealtimeMs < 5_000L) {
            return lastKnownMeteredMobile
        }
        val metered = runCatching {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            val sig = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELL"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETH"
                else -> "OTHER"
            }
            lastTransportSignature = sig
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        }.getOrDefault(false)
        lastKnownMeteredMobile = metered
        lastNetworkCheckRealtimeMs = now
        return metered
    }

    fun resolveStreamingQuality(context: Context, prefs: NetworkQualityPrefs): AudioQuality {
        return if (isOnMobileData(context)) prefs.mobileQuality else prefs.wifiQuality
    }

    fun effectiveStreamingQuality(context: Context, prefs: NetworkQualityPrefs): AudioQuality =
        resolveStreamingQuality(context, prefs)

    fun shouldUseCompactArtwork(context: Context): Boolean {
        if (!smallArtworkOnMobileData) return false
        return isOnMobileData(context)
    }
}
