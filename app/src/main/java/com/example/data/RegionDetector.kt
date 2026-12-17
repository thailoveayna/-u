package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class MusicRegion(
    val code: String,
    val name: String,
    val flag: String,
    val ytTrendingQuery: String,
    val scTrendingQuery: String,
    val moodRegionTag: String
) {
    val languageCode: String
        get() = when (code.uppercase()) {
            "VN" -> "vi"
            "KR" -> "ko"
            "JP" -> "ja"
            "TH" -> "th"
            "ID" -> "id"
            "FR" -> "fr"
            "DE" -> "de"
            "BR" -> "pt"
            else -> "en"
        }

    val acceptLanguageHeader: String
        get() = when (code.uppercase()) {
            "VN" -> "vi-VN,vi;q=0.95,en;q=0.5"
            "KR" -> "ko-KR,ko;q=0.95,en;q=0.5"
            "JP" -> "ja-JP,ja;q=0.95,en;q=0.5"
            "TH" -> "th-TH,th;q=0.95,en;q=0.5"
            "ID" -> "id-ID,id;q=0.95,en;q=0.5"
            "FR" -> "fr-FR,fr;q=0.95,en;q=0.5"
            "DE" -> "de-DE,de;q=0.95,en;q=0.5"
            "BR" -> "pt-BR,pt;q=0.95,en;q=0.5"
            else -> "en-US,en;q=0.9"
        }
}

data class RegionDetectionResult(
    val region: MusicRegion,
    val fromLocation: Boolean,
    val message: String
)

object RegionCatalog {
    val GLOBAL = MusicRegion(
        code = "GLOBAL",
        name = "Global",
        flag = "\uD83C\uDF0D",
        ytTrendingQuery = "global trending music hits official audio",
        scTrendingQuery = "trending electronic pop remix",
        moodRegionTag = ""
    )

    val presets: List<MusicRegion> = listOf(
        MusicRegion(
            code = "VN",
            name = "Việt Nam",
            flag = "\uD83C\uDDFB\uD83C\uDDF3",
            ytTrendingQuery = "V-Pop nhạc trẻ Việt Nam thịnh hành official audio",
            scTrendingQuery = "vpop vietnam remix lofi hot",
            moodRegionTag = "Việt Nam"
        ),
        MusicRegion(
            code = "US",
            name = "United States",
            flag = "\uD83C\uDDFA\uD83C\uDDF8",
            ytTrendingQuery = "US top hits trending music official audio",
            scTrendingQuery = "us hip hop pop trending",
            moodRegionTag = "US"
        ),
        MusicRegion(
            code = "KR",
            name = "South Korea",
            flag = "\uD83C\uDDF0\uD83C\uDDF7",
            ytTrendingQuery = "K-Pop trending top hits official audio",
            scTrendingQuery = "kpop korea krnb trending",
            moodRegionTag = "Korea K-Pop"
        ),
        MusicRegion(
            code = "JP",
            name = "Japan",
            flag = "\uD83C\uDDEF\uD83C\uDDF5",
            ytTrendingQuery = "J-Pop trending hits Japan official audio",
            scTrendingQuery = "jpop japan city pop remix",
            moodRegionTag = "Japan J-Pop"
        ),
        MusicRegion(
            code = "GB",
            name = "United Kingdom",
            flag = "\uD83C\uDDEC\uD83C\uDDE7",
            ytTrendingQuery = "UK top charts trending music official audio",
            scTrendingQuery = "uk garage electronic pop trending",
            moodRegionTag = "UK"
        ),
        MusicRegion(
            code = "TH",
            name = "Thailand",
            flag = "\uD83C\uDDF9\uD83C\uDDED",
            ytTrendingQuery = "T-Pop Thailand trending hits official audio",
            scTrendingQuery = "thailand pop remix trending",
            moodRegionTag = "Thailand"
        ),
        MusicRegion(
            code = "ID",
            name = "Indonesia",
            flag = "\uD83C\uDDEE\uD83C\uDDE9",
            ytTrendingQuery = "Indonesia top hits trending music official audio",
            scTrendingQuery = "indonesia pop remix trending",
            moodRegionTag = "Indonesia"
        ),
        MusicRegion(
            code = "FR",
            name = "France",
            flag = "\uD83C\uDDEB\uD83C\uDDF7",
            ytTrendingQuery = "French pop rap top hits official audio",
            scTrendingQuery = "french house electro pop trending",
            moodRegionTag = "France"
        ),
        MusicRegion(
            code = "DE",
            name = "Germany",
            flag = "\uD83C\uDDE9\uD83C\uDDEA",
            ytTrendingQuery = "German charts trending music official audio",
            scTrendingQuery = "berlin techno pop germany trending",
            moodRegionTag = "Germany"
        ),
        MusicRegion(
            code = "BR",
            name = "Brazil",
            flag = "\uD83C\uDDE7\uD83C\uDDF7",
            ytTrendingQuery = "Brazil top hits pop sertanejo official audio",
            scTrendingQuery = "brazil funk phonk remix trending",
            moodRegionTag = "Brazil"
        ),
        GLOBAL
    )

    fun fromCode(rawCode: String?): MusicRegion {
        val code = rawCode?.trim()?.uppercase().orEmpty()
        if (code.isBlank() || code == "GLOBAL") return GLOBAL
        presets.firstOrNull { it.code.equals(code, ignoreCase = true) }?.let { return it }
        if (code.length == 2 && code.all { it in 'A'..'Z' }) {
            val displayName = Locale("", code).getDisplayCountry(Locale.getDefault())
                .ifBlank { code }
            return MusicRegion(
                code = code,
                name = displayName,
                flag = countryCodeToFlag(code),
                ytTrendingQuery = "$displayName top trending music hits official audio",
                scTrendingQuery = "$displayName trending music remix",
                moodRegionTag = displayName
            )
        }
        return GLOBAL
    }

    fun defaultDeviceRegion(context: Context): MusicRegion {
        val networkIso = runCatching {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            tm?.networkCountryIso?.takeIf { it.length == 2 }
                ?: tm?.simCountryIso?.takeIf { it.length == 2 }
        }.getOrNull()
        val localeIso = Locale.getDefault().country.takeIf { it.length == 2 }
        return fromCode(networkIso ?: localeIso ?: "GLOBAL")
    }

    private fun countryCodeToFlag(iso2: String): String {
        val first = Character.codePointAt(iso2, 0) - 0x41 + 0x1F1E6
        val second = Character.codePointAt(iso2, 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }
}

object RegionDetector {

    fun hasLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    suspend fun detectRegionFromLocation(context: Context): RegionDetectionResult = withContext(Dispatchers.IO) {
        if (!hasLocationPermission(context)) {
            val fallback = RegionCatalog.defaultDeviceRegion(context)
            return@withContext RegionDetectionResult(
                region = fallback,
                fromLocation = false,
                message = "Using device region: ${fallback.flag} ${fallback.name}"
            )
        }

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val location: Location? = locationManager?.let { lm ->
            getBestLastKnownLocation(lm) ?: requestSingleCurrentLocation(context, lm)
        }

        if (location != null) {
            val isoCode = reverseGeocodeCountryCode(context, location.latitude, location.longitude)
            if (!isoCode.isNullOrBlank()) {
                val resolved = RegionCatalog.fromCode(isoCode)
                return@withContext RegionDetectionResult(
                    region = resolved,
                    fromLocation = true,
                    message = "Location detected: ${resolved.flag} ${resolved.name}"
                )
            }
        }

        val fallback = RegionCatalog.defaultDeviceRegion(context)
        RegionDetectionResult(
            region = fallback,
            fromLocation = false,
            message = "Location signal unavailable — using ${fallback.flag} ${fallback.name}"
        )
    }

    @SuppressLint("MissingPermission")
    private fun getBestLastKnownLocation(lm: LocationManager): Location? {
        val providers = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
            LocationManager.GPS_PROVIDER
        )
        var best: Location? = null
        for (provider in providers) {
            val candidate = runCatching { lm.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (best == null || candidate.time > best.time) {
                best = candidate
            }
        }
        return best
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleCurrentLocation(
        context: Context,
        lm: LocationManager
    ): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val provider = when {
            runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
                LocationManager.NETWORK_PROVIDER
            runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
                LocationManager.GPS_PROVIDER
            else -> return null
        }

        return withTimeoutOrNull(4500L) {
            suspendCancellableCoroutine { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                try {
                    lm.getCurrentLocation(
                        provider,
                        signal,
                        ContextCompat.getMainExecutor(context)
                    ) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    private suspend fun reverseGeocodeCountryCode(
        context: Context,
        latitude: Double,
        longitude: Double
    ): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.getDefault())
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(4000L) {
                suspendCancellableCoroutine { cont ->
                    try {
                        geocoder.getFromLocation(latitude, longitude, 1) { addresses ->
                            val code = addresses.firstOrNull()?.countryCode
                            if (cont.isActive) cont.resume(code)
                        }
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        } else {
            runCatching {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()?.countryCode
            }.getOrNull()
        }
    }
}
