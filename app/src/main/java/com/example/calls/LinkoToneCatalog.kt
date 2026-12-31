package com.example.calls

/**
 * Shared catalog of LINKO built-in ringtones, caller tunes, and vibration patterns.
 * All synthesized tones are generated offline via [LinkoToneSynthesizer] so they
 * work reliably with zero external links or downloads.
 */
data class RingtoneOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val isBuiltInSynth: Boolean = true
)

data class CallerTuneOption(
    val id: String,
    val title: String,
    val mood: String,
    val subtitle: String,
    val accentHex: String
)

data class VibrationPreset(
    val id: String,
    val label: String,
    val pattern: LongArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VibrationPreset) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}

object LinkoToneCatalog {
    const val RINGTONE_DEVICE_DEFAULT = "device_default"
    const val RINGTONE_SILENT = "silent"
    const val RINGTONE_CUSTOM = "custom_audio"
    const val CALLER_TUNE_CUSTOM = "custom_audio"
    const val DEFAULT_CALLER_TUNE = "classic_ringback"

    val ringtones: List<RingtoneOption> = listOf(
        RingtoneOption(RINGTONE_DEVICE_DEFAULT, "Device Default", "Follows your phone's ringtone", isBuiltInSynth = false),
        RingtoneOption("linko_pulse", "LINKO Pulse", "Crisp minimalist glyph chime"),
        RingtoneOption("neon_chime", "Neon Chime", "Bright ascending glass bells"),
        RingtoneOption("minimal_dot", "Minimal Dot", "Subtle crisp studio double-tap"),
        RingtoneOption("classic_bell", "Classic Bell", "Warm vintage telephone ring"),
        RingtoneOption("aurora_harp", "Aurora Harp", "Soft shimmering arpeggio"),
        RingtoneOption("midnight_synth", "Midnight Synth", "Deep futuristic call pulse"),
        RingtoneOption("velvet_marimba", "Velvet Marimba", "Clean rhythmic wooden notes"),
        RingtoneOption(RINGTONE_CUSTOM, "Custom Audio File", "Pick any MP3, M4A, or WAV from phone", isBuiltInSynth = false),
        RingtoneOption(RINGTONE_SILENT, "Silent (Vibrate Only)", "No ringtone sound when called", isBuiltInSynth = false)
    )

    val callerTunes: List<CallerTuneOption> = listOf(
        CallerTuneOption(
            id = "classic_ringback",
            title = "Classic Ringback",
            mood = "Standard",
            subtitle = "Clean twin-tone calling ring",
            accentHex = "#A1A1AA"
        ),
        CallerTuneOption(
            id = "lofi_midnight",
            title = "Lo-Fi Midnight",
            mood = "Chill",
            subtitle = "Warm Rhodes chords & gentle swing",
            accentHex = "#EF4444"
        ),
        CallerTuneOption(
            id = "chill_pulse",
            title = "Chill Pulse",
            mood = "Electronic",
            subtitle = "Smooth downtempo synth groove",
            accentHex = "#3B82F6"
        ),
        CallerTuneOption(
            id = "synth_horizon",
            title = "Synth Horizon",
            mood = "Synthwave",
            subtitle = "Airy retro pad & dreamy arpeggio",
            accentHex = "#A855F7"
        ),
        CallerTuneOption(
            id = "acoustic_breeze",
            title = "Acoustic Breeze",
            mood = "Acoustic",
            subtitle = "Light plucked melody in C major",
            accentHex = "#22C55E"
        ),
        CallerTuneOption(
            id = "ambient_orbit",
            title = "Ambient Orbit",
            mood = "Ambient",
            subtitle = "Floating harmonic space chime",
            accentHex = "#06B6D4"
        ),
        CallerTuneOption(
            id = "piano_rain",
            title = "Piano Rain",
            mood = "Piano",
            subtitle = "Soft melancholic keys loop",
            accentHex = "#F59E0B"
        ),
        CallerTuneOption(
            id = "retro_dial",
            title = "Retro Dial",
            mood = "Retro",
            subtitle = "Nostalgic arcade call motif",
            accentHex = "#EC4899"
        )
    )

    val vibrationPresets: List<VibrationPreset> = listOf(
        VibrationPreset("standard", "Standard", longArrayOf(0, 800, 700, 800, 1200)),
        VibrationPreset("pulse", "Pulse", longArrayOf(0, 220, 180, 220, 180, 220, 900)),
        VibrationPreset("heartbeat", "Heartbeat", longArrayOf(0, 140, 110, 240, 800)),
        VibrationPreset("rapid", "Rapid", longArrayOf(0, 120, 120, 120, 120, 120, 420)),
        VibrationPreset("off", "Off", longArrayOf())
    )

    fun findRingtone(id: String): RingtoneOption =
        ringtones.firstOrNull { it.id == id } ?: ringtones.first()

    fun findCallerTune(id: String): CallerTuneOption =
        callerTunes.firstOrNull { it.id == id } ?: callerTunes.first()

    fun findVibration(id: String): VibrationPreset =
        vibrationPresets.firstOrNull { it.id == id } ?: vibrationPresets.first()
}
