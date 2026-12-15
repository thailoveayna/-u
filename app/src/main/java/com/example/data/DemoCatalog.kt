package com.example.data

import android.content.Context
import android.net.Uri
import androidx.compose.ui.graphics.Color
import com.example.R
import com.example.model.AmbientPalette
import com.example.model.MoodCategory
import com.example.model.Track
import com.example.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object DemoCatalog {

    const val COVER_NEON_HORIZON = "drawable://neon_horizon"
    const val COVER_VELVET_ECHO = "drawable://velvet_echo"
    const val COVER_SOLAR_DRIFT = "drawable://solar_drift"
    const val COVER_ARCTIC_PULSE = "drawable://arctic_pulse"

    fun drawableResForKey(key: String): Int? = when (key) {
        COVER_NEON_HORIZON -> R.drawable.img_album_neon_horizon_1797306503939
        COVER_VELVET_ECHO -> R.drawable.img_album_velvet_echo_1797306503751
        COVER_SOLAR_DRIFT -> R.drawable.img_album_solar_drift_1797306503192
        COVER_ARCTIC_PULSE -> R.drawable.img_album_arctic_pulse_1797306504084
        else -> null
    }

    val tracks: List<Track> = listOf(
        Track(
            id = "demo_neon_horizon",
            title = "Neon Horizon",
            artist = "Kairo Vance",
            thumbnailUrl = COVER_NEON_HORIZON,
            durationSec = 42,
            sourceType = TrackSource.DEMO,
            moodTag = MoodCategory.LATE_NIGHT,
            ambientPalette = AmbientPalette(
                primary = Color(0xFF9333EA),
                secondary = Color(0xFF06B6D4),
                tertiary = Color(0xFF4F46E5)
            )
        ),
        Track(
            id = "demo_velvet_rain",
            title = "Velvet Rain in Shibuya",
            artist = "Mina Sol",
            thumbnailUrl = COVER_VELVET_ECHO,
            durationSec = 44,
            sourceType = TrackSource.DEMO,
            moodTag = MoodCategory.CHILL,
            ambientPalette = AmbientPalette(
                primary = Color(0xFFDB2777),
                secondary = Color(0xFF6366F1),
                tertiary = Color(0xFFF59E0B)
            )
        ),
        Track(
            id = "demo_solar_drift",
            title = "Solar Drift",
            artist = "Halcyon Dunes",
            thumbnailUrl = COVER_SOLAR_DRIFT,
            durationSec = 40,
            sourceType = TrackSource.DEMO,
            moodTag = MoodCategory.INDIE,
            ambientPalette = AmbientPalette(
                primary = Color(0xFFF97316),
                secondary = Color(0xFFFB7185),
                tertiary = Color(0xFF7C3AED)
            )
        ),
        Track(
            id = "demo_arctic_pulse",
            title = "Arctic Pulse",
            artist = "Nordic Echo",
            thumbnailUrl = COVER_ARCTIC_PULSE,
            durationSec = 42,
            sourceType = TrackSource.DEMO,
            moodTag = MoodCategory.FOCUS,
            ambientPalette = AmbientPalette(
                primary = Color(0xFF10B981),
                secondary = Color(0xFF0EA5E9),
                tertiary = Color(0xFF6366F1)
            )
        ),
        Track(
            id = "demo_prism_runner",
            title = "Prism Runner",
            artist = "Vektor Blue",
            thumbnailUrl = COVER_NEON_HORIZON,
            durationSec = 38,
            sourceType = TrackSource.DEMO,
            moodTag = MoodCategory.WORKOUT,
            ambientPalette = AmbientPalette(
                primary = Color(0xFF3B82F6),
                secondary = Color(0xFFA855F7),
                tertiary = Color(0xFF22D3EE)
            )
        ),
        Track(
            id = "demo_midnight_glass",
            title = "Midnight Through Frosted Glass",
            artist = "Sora & The Waves",
            thumbnailUrl = COVER_VELVET_ECHO,
            durationSec = 44,
            sourceType = TrackSource.DEMO,
            moodTag = MoodCategory.CHILL,
            ambientPalette = AmbientPalette(
                primary = Color(0xFF8B5CF6),
                secondary = Color(0xFFEC4899),
                tertiary = Color(0xFF3B82F6)
            )
        ),
        Track(
            id = "demo_golden_mirage",
            title = "Golden Mirage",
            artist = "Aurelia Sky",
            thumbnailUrl = COVER_SOLAR_DRIFT,
            durationSec = 40,
            sourceType = TrackSource.DEMO,
            moodTag = MoodCategory.ENERGIZE,
            ambientPalette = AmbientPalette(
                primary = Color(0xFFEAB308),
                secondary = Color(0xFFEF4444),
                tertiary = Color(0xFFA855F7)
            )
        ),
        Track(
            id = "demo_crystal_tide",
            title = "Crystal Tide",
            artist = "Subzero Bloom",
            thumbnailUrl = COVER_ARCTIC_PULSE,
            durationSec = 42,
            sourceType = TrackSource.DEMO,
            moodTag = MoodCategory.FOCUS,
            ambientPalette = AmbientPalette(
                primary = Color(0xFF14B8A6),
                secondary = Color(0xFF38BDF8),
                tertiary = Color(0xFF818CF8)
            )
        )
    )

    private val demoLrcMap: Map<String, String> = mapOf(
        "demo_neon_horizon" to """
            [00:01.00]City lights bend across the ocean glass
            [00:06.50]Violet shadows fading as the midnight passes
            [00:12.00]Hold the frequency, let the skyline glow
            [00:18.00]Drifting weightless where the quiet currents flow
            [00:24.00]Prism beams cutting through the silver haze
            [00:30.00]Lost inside the rhythm of the neon horizon
            [00:36.00]Stay until the morning turns the dark to gold
        """.trimIndent(),
        "demo_velvet_rain" to """
            [00:01.50]Raindrops tracing slow constellations on the pane
            [00:07.00]Soft neon bokeh melting in the Tokyo lane
            [00:13.00]Warm tape crackle and a quiet midnight cup
            [00:19.00]Every velvet chord is lifting heavy memories up
            [00:25.50]Listen to the thunder turn into a lullaby
            [00:32.00]Beneath the frosted window where the moments fly
            [00:38.00]Breathing in the stillness till the sky turns bright
        """.trimIndent(),
        "demo_solar_drift" to """
            [00:01.00]Amber rings floating over obsidian sand
            [00:06.50]Warm light spilling like a ribbon through your hand
            [00:12.50]Chase the twilight echo past the canyon rim
            [00:18.50]Every quiet heartbeat glowing soft and dim
            [00:24.50]Solar drift carrying our silhouettes away
            [00:31.00]Dancing in the afterglow of yesterday
        """.trimIndent(),
        "demo_arctic_pulse" to """
            [00:01.00]Emerald ribbons painting up the northern dark
            [00:07.00]Crystalline reflections catching every spark
            [00:13.00]Steady pulse beneath the frozen harbor glass
            [00:19.00]Clear and focused while the quiet minutes pass
            [00:25.00]Aurora shimmer folding into deep blue waves
            [00:32.00]Find the calm horizon that the silence saves
        """.trimIndent()
    )

    fun lyricsForDemo(trackId: String): String {
        return demoLrcMap[trackId] ?: """
            [00:01.00]Soft frosted waves glowing in the midnight room
            [00:07.00]Ambient colors shifting through the velvet gloom
            [00:13.00]Close your eyes and let the stereo shimmer roll
            [00:19.50]Every crystal note brings stillness to the soul
            [00:26.00]Floating in the aura as the tempo breathes
            [00:33.00]Luminous horizons where the night recedes
        """.trimIndent()
    }

    /**
     * Synthesizes a lush, distinct polyphonic warm ambient/synth stereo WAV file for any demo track
     * and caches it in the app's cacheDir so fallback playback ALWAYS plays real music smoothly
     * with ExoPlayer, seek bar, playback speed, and lock-screen controls even completely offline.
     */
    suspend fun ensurePlayableDemoUri(context: Context, track: Track): Uri = withContext(Dispatchers.Default) {
        val dir = File(context.cacheDir, "demo_audio").apply { mkdirs() }
        val wavFile = File(dir, "${track.id}_v2.wav")
        if (!wavFile.exists() || wavFile.length() < 4096L) {
            generateWarmSynthWav(wavFile, track)
        }
        Uri.fromFile(wavFile)
    }

    private fun generateWarmSynthWav(target: File, track: Track) {
        val sampleRate = 22050
        val durationSec = track.durationSec.coerceIn(30, 48)
        val totalSamples = sampleRate * durationSec
        val channels = 2
        val bitsPerSample = 16
        val dataSize = totalSamples * channels * (bitsPerSample / 8)

        // Distinct chord progressions and tempos per demo track
        val idx = tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        val progressions = listOf(
            // Neon Horizon: Am9 - Fmaj7 - Cmaj7 - G6
            listOf(
                doubleArrayOf(220.0, 261.63, 329.63, 392.0, 493.88),
                doubleArrayOf(174.61, 220.0, 261.63, 329.63, 392.0),
                doubleArrayOf(130.81, 196.0, 246.94, 329.63, 392.0),
                doubleArrayOf(196.0, 246.94, 293.66, 329.63, 440.0)
            ),
            // Velvet Rain: Dm9 - Bbmaj7 - Gm9 - A7sus4
            listOf(
                doubleArrayOf(146.83, 220.0, 261.63, 329.63, 349.23),
                doubleArrayOf(116.54, 174.61, 220.0, 293.66, 349.23),
                doubleArrayOf(196.0, 233.08, 293.66, 349.23, 440.0),
                doubleArrayOf(220.0, 293.66, 329.63, 392.0, 440.0)
            ),
            // Solar Drift: Em9 - Cmaj9 - Gmaj7 - Dadd9
            listOf(
                doubleArrayOf(164.81, 246.94, 293.66, 369.99, 392.0),
                doubleArrayOf(130.81, 196.0, 246.94, 293.66, 329.63),
                doubleArrayOf(196.0, 246.94, 293.66, 369.99, 493.88),
                doubleArrayOf(146.83, 220.0, 293.66, 329.63, 369.99)
            ),
            // Arctic Pulse: Fm9 - Dbmaj7 - Abmaj7 - Eb6
            listOf(
                doubleArrayOf(174.61, 207.65, 261.63, 311.13, 392.0),
                doubleArrayOf(138.59, 207.65, 261.63, 349.23, 415.30),
                doubleArrayOf(207.65, 261.63, 311.13, 392.0, 466.16),
                doubleArrayOf(155.56, 233.08, 261.63, 311.13, 392.0)
            )
        )
        val chords = progressions[idx % progressions.size]
        val bpm = when (idx % 4) {
            0 -> 96.0
            1 -> 78.0
            2 -> 88.0
            else -> 112.0
        }
        val beatSec = 60.0 / bpm
        val barSec = beatSec * 4.0

        val buffer = ByteArray(44 + dataSize)
        val header = ByteBuffer.wrap(buffer, 0, 44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(sampleRate * channels * (bitsPerSample / 8))
        header.putShort((channels * (bitsPerSample / 8)).toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray())
        header.putInt(dataSize)

        var offset = 44
        val twoPi = 2.0 * PI
        val transpose = if (idx >= 4) 1.12246 else 1.0 // whole step up for tracks 5..8

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val barIdx = (t / barSec).toInt() % chords.size
            val barPos = t % barSec
            val beatPos = t % beatSec
            val eighthIdx = (t / (beatSec * 0.5)).toInt()
            val eighthPos = t % (beatSec * 0.5)

            val chord = chords[barIdx]
            // Smooth pad envelope per bar
            val padEnv = (sin((barPos / barSec) * PI).coerceAtLeast(0.0)) * 0.55 + 0.45

            // Warm stereo synth pad
            var padL = 0.0
            var padR = 0.0
            for (n in chord.indices) {
                val freq = chord[n] * transpose
                val detuneL = sin(twoPi * (freq * 0.9985) * t)
                val detuneR = sin(twoPi * (freq * 1.0015) * t)
                val overtone = 0.22 * sin(twoPi * (freq * 2.0) * t)
                padL += (detuneL + overtone) * 0.11
                padR += (detuneR + overtone) * 0.11
            }

            // Deep warm sub-bass root
            val bassFreq = (chord[0] * 0.5) * transpose
            val bassEnv = exp(-beatPos * 2.4) * 0.65 + 0.35
            val bass = sin(twoPi * bassFreq * t) * 0.26 * bassEnv

            // Glass bell arpeggio pluck
            val arpNote = chord[eighthIdx % chord.size] * 2.0 * transpose
            val arpEnv = exp(-eighthPos * 8.5)
            val arp = (sin(twoPi * arpNote * t) + 0.3 * sin(twoPi * arpNote * 3.0 * t)) * 0.14 * arpEnv
            val pan = 0.5 + 0.35 * sin(t * 0.8)

            // Soft lo-fi kick on beats 1 and 3
            val beatInBar = ((t / beatSec).toInt()) % 4
            var kick = 0.0
            if ((beatInBar == 0 || beatInBar == 2) && beatPos < 0.18) {
                val kickFreq = 52.0 + 95.0 * exp(-beatPos * 28.0)
                kick = sin(twoPi * kickFreq * beatPos) * exp(-beatPos * 16.0) * 0.28
            }

            // Gentle master fade-in / fade-out with clear, audible gain
            val fadeIn = (t / 0.6).coerceIn(0.0, 1.0)
            val fadeOut = ((durationSec - t) / 2.0).coerceIn(0.0, 1.0)
            val master = fadeIn * fadeOut * 1.25

            val left = ((padL * padEnv + bass + kick + arp * (1.0 - pan)) * master).coerceIn(-0.95, 0.95)
            val right = ((padR * padEnv + bass + kick + arp * pan) * master).coerceIn(-0.95, 0.95)

            val sL = (left * 32767.0).toInt().toShort()
            val sR = (right * 32767.0).toInt().toShort()

            buffer[offset++] = (sL.toInt() and 0xFF).toByte()
            buffer[offset++] = ((sL.toInt() shr 8) and 0xFF).toByte()
            buffer[offset++] = (sR.toInt() and 0xFF).toByte()
            buffer[offset++] = ((sR.toInt() shr 8) and 0xFF).toByte()
        }

        FileOutputStream(target).use { it.write(buffer) }
    }
}
