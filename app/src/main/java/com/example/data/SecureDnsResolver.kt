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

    private val cache = ConcurrentHashMap<String, CachedEntry>()

    // Bootstrap client always uses system DNS to resolve the DoH host itself (avoids recursion)
    private val dohBootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(Dns.SYSTEM)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    fun configure(preset: SecureDnsPreset, customUrl: String) {
        val cleanCustom = customUrl.trim()
        if (activePreset != preset || activeCustomUrl != cleanCustom) {
            activePreset = preset
            activeCustomUrl = cleanCustom
            cache.clear()
        }
    }

    fun resolveActiveEndpoint(): String? = when (activePreset) {
        SecureDnsPreset.SYSTEM -> null
        SecureDnsPreset.CUSTOM -> activeCustomUrl.takeIf { it.startsWith("https://") }
        else -> activePreset.dohUrl
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val endpoint = resolveActiveEndpoint() ?: return Dns.SYSTEM.lookup(hostname)
        // Avoid recursive lookup on the DoH host itself
        if (endpoint.contains(hostname, ignoreCase = true)) {
            return Dns.SYSTEM.lookup(hostname)
        }
        val now = System.currentTimeMillis()
        cache[hostname]?.let { cached ->
            if (cached.expiresAtMs > now && cached.addresses.isNotEmpty()) {
                return cached.addresses
            }
        }

        val resolved = queryDohJson(endpoint, hostname)
        if (resolved.isNotEmpty()) {
            cache[hostname] = CachedEntry(resolved, now + 300_000L)
            return resolved
        }
        return Dns.SYSTEM.lookup(hostname)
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
 * and data-saving artwork sizing.
 */
object NetworkQualityHelper {
    @Volatile
    var smallArtworkOnMobileData: Boolean = false

    @Volatile
    var lastKnownMeteredMobile: Boolean = false

    fun isOnMobileData(context: Context): Boolean {
        val metered = runCatching {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        }.getOrDefault(false)
        lastKnownMeteredMobile = metered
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
