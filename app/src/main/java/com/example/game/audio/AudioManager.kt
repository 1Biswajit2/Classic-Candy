package com.example.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.game.diagnostics.ErrorHandler
import com.example.game.diagnostics.ErrorSeverity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Original multi-instrument procedural AudioManager for Classic Candy – Premium Edition.
 *
 * Background Music:
 * - Cheerful, relaxing 8-bar original candy-fantasy composition in C Major / A Minor pentatonic
 * - Layered synthesis: soft electric piano chords, warm woody marimba lead, sparkling celesta bells,
 *   warm rounded sine-sub bass, and gentle soft percussion (muffled kick + airy brush shaker)
 * - Seamless loop boundary crossfade with smooth fade-in and scene-aware volume ducking
 *
 * Sound Effects (14 dedicated polished sounds):
 * - Button click, Candy selection, Candy swap, Invalid swap, Match success, 4-candy combination,
 *   5-candy combination, Special candy activation, Rainbow bomb, Combo chain reaction,
 *   Level complete, Star celebration, Game over, Daily reward collection, Coin collection.
 */
class AudioManager(
    initialSoundEnabled: Boolean = true,
    initialMusicEnabled: Boolean = true,
    initialMusicVolume: Float = 0.75f,
    initialSoundVolume: Float = 0.85f
) {
    companion object {
        private const val SAMPLE_RATE = 22050
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    var soundEnabled: Boolean = initialSoundEnabled
        private set

    @Volatile
    var musicEnabled: Boolean = initialMusicEnabled
        private set

    @Volatile
    var musicVolume: Float = initialMusicVolume.coerceIn(0f, 1f)
        private set

    @Volatile
    var soundVolume: Float = initialSoundVolume.coerceIn(0f, 1f)
        private set

    @Volatile
    private var sceneMusicMultiplier: Float = 1.0f

    @Volatile
    private var currentAppliedMusicGain: Float = 0.0f

    @Volatile
    private var isAppPaused: Boolean = false

    private var musicJob: Job? = null
    private var fadeJob: Job? = null
    private var bgmTrack: AudioTrack? = null

    // Cached rendered 8-bar seamless PCM music buffer so restarts are instantaneous and zero-GC
    @Volatile
    private var cachedBgmPcm: ShortArray? = null

    fun configure(
        soundEnabled: Boolean,
        musicEnabled: Boolean,
        musicVolume: Float,
        soundVolume: Float
    ) {
        this.soundEnabled = soundEnabled
        this.musicVolume = musicVolume.coerceIn(0f, 1f)
        this.soundVolume = soundVolume.coerceIn(0f, 1f)
        setMusicEnabled(musicEnabled)
        animateMusicVolumeTo(targetEffectiveMusicGain())
    }

    fun setSoundEnabled(enabled: Boolean) {
        soundEnabled = enabled
    }

    fun setSoundVolume(volume: Float) {
        soundVolume = volume.coerceIn(0f, 1f)
    }

    fun setMusicEnabled(enabled: Boolean) {
        musicEnabled = enabled
        if (enabled && !isAppPaused) {
            startMusic()
            animateMusicVolumeTo(targetEffectiveMusicGain())
        } else {
            stopMusicSmoothly()
        }
    }

    fun setMusicVolume(volume: Float) {
        musicVolume = volume.coerceIn(0f, 1f)
        animateMusicVolumeTo(targetEffectiveMusicGain())
    }

    /**
     * Smoothly transitions music intensity between scenes (e.g., vibrant on Home, gently relaxed in Gameplay).
     */
    fun onSceneChanged(isGameplay: Boolean) {
        sceneMusicMultiplier = if (isGameplay) 0.72f else 1.0f
        if (musicEnabled && !isAppPaused) {
            animateMusicVolumeTo(targetEffectiveMusicGain(), durationMs = 450L)
        }
    }

    fun onAppPause() {
        isAppPaused = true
        stopMusicImmediately()
    }

    fun onAppResume() {
        isAppPaused = false
        if (musicEnabled) {
            startMusic()
        }
    }

    fun release() {
        fadeJob?.cancel()
        stopMusicImmediately()
        scope.cancel()
    }

    private fun targetEffectiveMusicGain(): Float {
        return if (musicEnabled && !isAppPaused) {
            (musicVolume * sceneMusicMultiplier).coerceIn(0f, 1f)
        } else {
            0f
        }
    }

    private fun animateMusicVolumeTo(targetGain: Float, durationMs: Long = 350L) {
        fadeJob?.cancel()
        fadeJob = scope.launch {
            val steps = 14
            val stepDelay = (durationMs / steps).coerceAtLeast(15L)
            val startGain = currentAppliedMusicGain
            for (i in 1..steps) {
                if (!isActive) break
                val t = i.toFloat() / steps.toFloat()
                val interpolated = startGain + (targetGain - startGain) * t
                currentAppliedMusicGain = interpolated
                try {
                    bgmTrack?.setVolume(interpolated)
                } catch (_: Throwable) {
                }
                delay(stepDelay)
            }
        }
    }

    // =========================================================================
    // 14 POLISHED SOUND EFFECTS
    // =========================================================================

    fun playButtonClick() {
        if (!canPlaySfx()) return
        playSfxAsync {
            mixSamples(
                synthesizePluck(freqHz = 740.0, durationMs = 48, volume = 0.28f, decay = 32.0),
                synthesizeTone(freqHz = 1110.0, durationMs = 35, volume = 0.12f, decay = 40.0)
            )
        }
    }

    fun playCandySelect() {
        if (!canPlaySfx()) return
        playSfxAsync {
            synthesizeBell(freqHz = 880.0, durationMs = 70, volume = 0.24f)
        }
    }

    fun playSwap() {
        if (!canPlaySfx()) return
        playSfxAsync {
            synthesizeSweep(startHz = 340.0, endHz = 640.0, durationMs = 85, volume = 0.26f)
        }
    }

    fun playInvalidSwap() {
        if (!canPlaySfx()) return
        playSfxAsync {
            synthesizeArpeggio(
                frequencies = doubleArrayOf(270.0, 210.0),
                noteDurationMs = 65,
                volume = 0.26f,
                instrument = Instrument.MARIMBA
            )
        }
    }

    fun playMatch(comboLevel: Int = 1) {
        if (!canPlaySfx()) return
        val semitoneShift = (comboLevel - 1).coerceIn(0, 12)
        val base = 523.25 * Math.pow(2.0, semitoneShift / 12.0)
        playSfxAsync {
            synthesizeChord(
                frequencies = doubleArrayOf(base, base * 1.25, base * 1.5),
                durationMs = 175,
                volume = 0.30f,
                bellOvertones = true
            )
        }
    }

    fun playFourCandyMatch() {
        if (!canPlaySfx()) return
        playSfxAsync {
            synthesizeArpeggio(
                frequencies = doubleArrayOf(587.33, 739.99, 880.0, 1174.66),
                noteDurationMs = 52,
                volume = 0.32f,
                instrument = Instrument.BELL
            )
        }
    }

    fun playFiveCandyMatch() {
        if (!canPlaySfx()) return
        playSfxAsync {
            synthesizeArpeggio(
                frequencies = doubleArrayOf(523.25, 659.25, 783.99, 1046.50, 1318.51, 1567.98),
                noteDurationMs = 50,
                volume = 0.34f,
                instrument = Instrument.BELL
            )
        }
    }

    fun playSpecialCandy() {
        if (!canPlaySfx()) return
        playSfxAsync {
            mixSamples(
                synthesizeSweep(startHz = 420.0, endHz = 1280.0, durationMs = 220, volume = 0.24f),
                synthesizeArpeggio(
                    frequencies = doubleArrayOf(659.25, 880.0, 1046.5, 1318.51),
                    noteDurationMs = 55,
                    volume = 0.28f,
                    instrument = Instrument.BELL
                )
            )
        }
    }

    fun playRainbowBomb() {
        if (!canPlaySfx()) return
        playSfxAsync {
            mixSamples(
                synthesizeSweep(startHz = 280.0, endHz = 1760.0, durationMs = 340, volume = 0.22f),
                synthesizeArpeggio(
                    frequencies = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.0, 1046.5, 1318.51, 1567.98),
                    noteDurationMs = 42,
                    volume = 0.30f,
                    instrument = Instrument.BELL
                )
            )
        }
    }

    fun playComboChain(comboLevel: Int) {
        if (!canPlaySfx()) return
        val shift = (comboLevel - 1).coerceIn(0, 12)
        val root = 587.33 * Math.pow(2.0, shift / 12.0)
        playSfxAsync {
            synthesizeArpeggio(
                frequencies = doubleArrayOf(root, root * 1.25, root * 1.5, root * 2.0),
                noteDurationMs = 45,
                volume = 0.31f,
                instrument = Instrument.BELL
            )
        }
    }

    fun playLevelComplete() {
        if (!canPlaySfx()) return
        playSfxAsync {
            synthesizeArpeggio(
                frequencies = doubleArrayOf(523.25, 659.25, 783.99, 1046.50, 987.77, 1046.50, 1318.51),
                noteDurationMs = 90,
                volume = 0.34f,
                instrument = Instrument.PIANO
            )
        }
    }

    fun playStarCelebration(starNumber: Int = 3) {
        if (!canPlaySfx()) return
        val pitchScale = 1.0 + (starNumber.coerceIn(1, 3) - 1) * 0.18
        playSfxAsync {
            synthesizeArpeggio(
                frequencies = doubleArrayOf(880.0 * pitchScale, 1108.73 * pitchScale, 1318.51 * pitchScale),
                noteDurationMs = 60,
                volume = 0.32f,
                instrument = Instrument.BELL
            )
        }
    }

    fun playGameOver() {
        if (!canPlaySfx()) return
        playSfxAsync {
            synthesizeArpeggio(
                frequencies = doubleArrayOf(440.0, 392.0, 349.23, 329.63, 261.63),
                noteDurationMs = 135,
                volume = 0.28f,
                instrument = Instrument.PIANO
            )
        }
    }

    fun playDailyReward() {
        if (!canPlaySfx()) return
        playSfxAsync {
            synthesizeArpeggio(
                frequencies = doubleArrayOf(523.25, 659.25, 783.99, 1046.50, 1318.51, 1567.98),
                noteDurationMs = 70,
                volume = 0.33f,
                instrument = Instrument.BELL
            )
        }
    }

    fun playCoinCollect() {
        if (!canPlaySfx()) return
        playSfxAsync {
            synthesizeArpeggio(
                frequencies = doubleArrayOf(987.77, 1318.51),
                noteDurationMs = 55,
                volume = 0.30f,
                instrument = Instrument.BELL
            )
        }
    }

    private fun canPlaySfx(): Boolean = soundEnabled && soundVolume > 0.01f

    // =========================================================================
    // SEAMLESS ORIGINAL CANDY FANTASY BACKGROUND MUSIC
    // =========================================================================

    fun startMusic() {
        if (!musicEnabled || isAppPaused || musicJob?.isActive == true) return
        musicJob = scope.launch {
            try {
                val pcm = cachedBgmPcm ?: composeCandyFantasyLoop().also { cachedBgmPcm = it }
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0) return@launch

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(maxOf(minBuf * 2, SAMPLE_RATE / 2))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                bgmTrack = track
                currentAppliedMusicGain = 0f
                track.setVolume(0f)
                track.play()

                // Smooth 750ms fade-in when music begins
                animateMusicVolumeTo(targetEffectiveMusicGain(), durationMs = 750L)

                // Stream in responsive chunks so pause/stop reacts promptly with zero glitches
                val chunkSize = 4096
                var offset = 0
                while (isActive && musicEnabled && !isAppPaused) {
                    val remaining = pcm.size - offset
                    val toWrite = minOf(chunkSize, remaining)
                    track.write(pcm, offset, toWrite)
                    offset += toWrite
                    if (offset >= pcm.size) {
                        offset = 0
                    }
                }
            } catch (e: Throwable) {
                ErrorHandler.reportError(
                    category = "AudioManager",
                    message = "BGM playback unavailable in current environment: ${e.message}",
                    severity = ErrorSeverity.INFO
                )
            } finally {
                releaseBgmTrack()
            }
        }
    }

    private fun stopMusicSmoothly() {
        scope.launch {
            animateMusicVolumeTo(0f, durationMs = 240L)
            delay(260L)
            if (!musicEnabled || isAppPaused) {
                stopMusicImmediately()
            }
        }
    }

    private fun stopMusicImmediately() {
        musicJob?.cancel()
        musicJob = null
        releaseBgmTrack()
    }

    private fun releaseBgmTrack() {
        try {
            bgmTrack?.let {
                if (it.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    it.stop()
                }
                it.release()
            }
        } catch (_: Throwable) {
        } finally {
            bgmTrack = null
            currentAppliedMusicGain = 0f
        }
    }

    /**
     * Composes a rich, cheerful, relaxing 8-bar (~16 second) seamless loop at 116 BPM:
     * Progression: Cmaj7 -> Am7 -> Fmaj7 -> G6 -> Em7 -> Am7 -> Dm7 -> G9
     * Layers:
     * 1. Warm rounded sub-bass root pulse
     * 2. Soft electric piano sustained chords
     * 3. Playful woody marimba melody (non-repetitive 8-bar phrasing)
     * 4. Sparkling celesta bells on accented offbeats
     * 5. Gentle soft percussion (muffled thump + soft airy shaker)
     */
    private fun composeCandyFantasyLoop(): ShortArray {
        val bpm = 116.0
        val beatSamples = (SAMPLE_RATE * 60.0 / bpm).toInt()
        val eighthSamples = beatSamples / 2
        val totalEighths = 64 // 8 bars * 8 eighth-notes per bar
        val totalSamples = totalEighths * eighthSamples
        val mix = FloatArray(totalSamples)

        // Chord table per bar (frequencies in Hz)
        val bassRoots = doubleArrayOf(
            130.81, // Bar 1: C3
            110.00, // Bar 2: A2
            174.61, // Bar 3: F3
            196.00, // Bar 4: G3
            164.81, // Bar 5: E3
            110.00, // Bar 6: A2
            146.83, // Bar 7: D3
            196.00  // Bar 8: G3
        )
        val pianoChords = arrayOf(
            doubleArrayOf(261.63, 329.63, 392.00, 493.88), // Cmaj7
            doubleArrayOf(220.00, 261.63, 329.63, 392.00), // Am7
            doubleArrayOf(261.63, 349.23, 440.00, 523.25), // Fmaj7
            doubleArrayOf(246.94, 293.66, 392.00, 440.00), // G6
            doubleArrayOf(246.94, 329.63, 392.00, 493.88), // Em7
            doubleArrayOf(220.00, 261.63, 329.63, 440.00), // Am
            doubleArrayOf(261.63, 293.66, 349.23, 440.00), // Dm7
            doubleArrayOf(246.94, 293.66, 392.00, 440.00)  // G6 resolve
        )

        // Original 8-bar cheerful marimba melody (0.0 = rest)
        val melody = doubleArrayOf(
            // Bar 1 (Cmaj7)
            523.25, 0.0, 659.25, 783.99, 0.0, 659.25, 587.33, 523.25,
            // Bar 2 (Am7)
            440.00, 0.0, 523.25, 659.25, 0.0, 523.25, 493.88, 0.0,
            // Bar 3 (Fmaj7)
            523.25, 587.33, 659.25, 880.00, 0.0, 783.99, 659.25, 0.0,
            // Bar 4 (G6)
            587.33, 0.0, 659.25, 783.99, 0.0, 659.25, 587.33, 0.0,
            // Bar 5 (Em7)
            659.25, 0.0, 783.99, 987.77, 0.0, 880.00, 783.99, 659.25,
            // Bar 6 (Am7)
            523.25, 0.0, 659.25, 880.00, 0.0, 783.99, 659.25, 0.0,
            // Bar 7 (Dm7)
            587.33, 659.25, 783.99, 659.25, 587.33, 0.0, 523.25, 587.33,
            // Bar 8 (G6 -> C turnaround)
            783.99, 0.0, 659.25, 587.33, 523.25, 0.0, 587.33, 0.0
        )

        // Layer 1 & 2: Warm bass & soft electric piano pad per bar
        val barSamples = eighthSamples * 8
        for (bar in 0 until 8) {
            val barStart = bar * barSamples
            // Bass on beats 1 and 3
            addWarmBass(mix, barStart, beatSamples * 2, bassRoots[bar], 0.14f)
            addWarmBass(mix, barStart + beatSamples * 2, beatSamples * 2, bassRoots[bar] * 1.5, 0.10f)

            // Soft electric piano chord shimmer
            val chord = pianoChords[bar]
            for (note in chord) {
                addSoftElectricPiano(mix, barStart, barSamples, note, 0.048f)
            }
        }

        // Layer 3 & 4: Playful marimba lead + sparkling bells
        for (step in 0 until totalEighths) {
            val freq = melody[step]
            val start = step * eighthSamples
            if (freq > 0.0) {
                addMarimbaNote(mix, start, (eighthSamples * 1.6).toInt(), freq, 0.15f)
                // Add magical celesta bell sparkle on key melodic peaks
                if (step % 8 == 3 || step % 16 == 11) {
                    addBellNote(mix, start, (eighthSamples * 2.4).toInt(), freq * 2.0, 0.055f)
                }
            }
        }

        // Layer 5: Gentle soft percussion (warm muted kick on beat 1/3 + light shaker on offbeats)
        val noiseRng = Random(2026)
        for (step in 0 until totalEighths) {
            val start = step * eighthSamples
            if (step % 4 == 0) {
                addSoftKick(mix, start, (SAMPLE_RATE * 0.09).toInt(), 0.11f)
            } else if (step % 2 == 1) {
                addSoftShaker(mix, start, (SAMPLE_RATE * 0.035).toInt(), 0.025f, noiseRng)
            }
        }

        // Smooth edge taper (15ms) so looping boundary has zero click
        val taperSamples = (SAMPLE_RATE * 0.015).toInt()
        for (i in 0 until taperSamples) {
            val fade = i.toFloat() / taperSamples.toFloat()
            mix[i] *= fade
            mix[totalSamples - 1 - i] *= fade
        }

        // Soft limiter to prevent any clipping
        return ShortArray(totalSamples) { i ->
            val clamped = mix[i].coerceIn(-0.92f, 0.92f)
            (clamped * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun addWarmBass(buf: FloatArray, start: Int, len: Int, freq: Double, amp: Float) {
        val end = minOf(buf.size, start + len)
        for (i in start until end) {
            val t = (i - start).toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-28.0 * t)) * exp(-2.4 * t)
            val s = (0.85 * sin(2.0 * PI * freq * t) + 0.15 * sin(4.0 * PI * freq * t)) * env * amp
            buf[i] += s.toFloat()
        }
    }

    private fun addSoftElectricPiano(buf: FloatArray, start: Int, len: Int, freq: Double, amp: Float) {
        val end = minOf(buf.size, start + len)
        for (i in start until end) {
            val t = (i - start).toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-22.0 * t)) * exp(-1.15 * t)
            val s = (0.78 * sin(2.0 * PI * freq * t) + 0.16 * sin(4.0 * PI * freq * t) + 0.06 * sin(6.0 * PI * freq * t)) * env * amp
            buf[i] += s.toFloat()
        }
    }

    private fun addMarimbaNote(buf: FloatArray, start: Int, len: Int, freq: Double, amp: Float) {
        val end = minOf(buf.size, start + len)
        for (i in start until end) {
            val t = (i - start).toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-120.0 * t)) * exp(-7.5 * t)
            val overtoneEnv = exp(-18.0 * t)
            val s = (0.82 * sin(2.0 * PI * freq * t) + 0.18 * sin(8.0 * PI * freq * t) * overtoneEnv) * env * amp
            buf[i] += s.toFloat()
        }
    }

    private fun addBellNote(buf: FloatArray, start: Int, len: Int, freq: Double, amp: Float) {
        val end = minOf(buf.size, start + len)
        for (i in start until end) {
            val t = (i - start).toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-150.0 * t)) * exp(-5.0 * t)
            val s = (0.75 * sin(2.0 * PI * freq * t) + 0.25 * sin(6.0 * PI * freq * t) * exp(-9.0 * t)) * env * amp
            buf[i] += s.toFloat()
        }
    }

    private fun addSoftKick(buf: FloatArray, start: Int, len: Int, amp: Float) {
        val end = minOf(buf.size, start + len)
        var phase = 0.0
        for (i in start until end) {
            val t = (i - start).toDouble() / SAMPLE_RATE
            val freq = 52.0 + 75.0 * exp(-35.0 * t)
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = exp(-26.0 * t)
            buf[i] += (sin(phase) * env * amp).toFloat()
        }
    }

    private fun addSoftShaker(buf: FloatArray, start: Int, len: Int, amp: Float, rng: Random) {
        val end = minOf(buf.size, start + len)
        var prev = 0.0
        for (i in start until end) {
            val t = (i - start).toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-180.0 * t)) * exp(-70.0 * t)
            val white = rng.nextDouble(-1.0, 1.0)
            // High-pass difference for soft silky shaker
            val hp = white - prev * 0.7
            prev = white
            buf[i] += (hp * env * amp).toFloat()
        }
    }

    // =========================================================================
    // SFX SYNTHESIS HELPERS
    // =========================================================================

    private enum class Instrument { MARIMBA, BELL, PIANO }

    private fun playSfxAsync(samplesProvider: () -> ShortArray) {
        val vol = soundVolume
        if (!soundEnabled || vol <= 0.01f) return
        scope.launch {
            try {
                val samples = samplesProvider()
                val byteSize = samples.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(maxOf(byteSize, 2048))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.setVolume(vol)
                track.play()
                delay((samples.size * 1000L / SAMPLE_RATE) + 45L)
                track.stop()
                track.release()
            } catch (_: Throwable) {
                // Gracefully silent when AudioTrack is unsupported (e.g., headless tests)
            }
        }
    }

    private fun mixSamples(a: ShortArray, b: ShortArray): ShortArray {
        val size = maxOf(a.size, b.size)
        return ShortArray(size) { i ->
            val va = if (i < a.size) a[i].toInt() else 0
            val vb = if (i < b.size) b[i].toInt() else 0
            (va + vb).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun synthesizeTone(freqHz: Double, durationMs: Int, volume: Float, decay: Double): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-decay * t)
            val sample = sin(2.0 * PI * freqHz * t) * env * volume
            (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun synthesizePluck(freqHz: Double, durationMs: Int, volume: Float, decay: Double): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-220.0 * t)) * exp(-decay * t)
            val s = (0.75 * sin(2.0 * PI * freqHz * t) + 0.25 * sin(4.0 * PI * freqHz * t)) * env * volume
            (s * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun synthesizeBell(freqHz: Double, durationMs: Int, volume: Float): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-180.0 * t)) * exp(-14.0 * t)
            val s = (0.72 * sin(2.0 * PI * freqHz * t) + 0.28 * sin(6.0 * PI * freqHz * t) * exp(-22.0 * t)) * env * volume
            (s * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun synthesizeSweep(startHz: Double, endHz: Double, durationMs: Int, volume: Float): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        var phase = 0.0
        return ShortArray(count) { i ->
            val progress = i.toDouble() / count.coerceAtLeast(1)
            val freq = startHz + (endHz - startHz) * progress
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = sin(PI * progress)
            val sample = sin(phase) * env * volume
            (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun synthesizeChord(
        frequencies: DoubleArray,
        durationMs: Int,
        volume: Float,
        bellOvertones: Boolean = false
    ): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-9.5 * t) * (1.0 - exp(-110.0 * t))
            var mix = 0.0
            for (f in frequencies) {
                mix += sin(2.0 * PI * f * t)
                if (bellOvertones) {
                    mix += 0.22 * sin(4.0 * PI * f * t) * exp(-18.0 * t)
                }
            }
            val sample = (mix / frequencies.size) * env * volume
            (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun synthesizeArpeggio(
        frequencies: DoubleArray,
        noteDurationMs: Int,
        volume: Float,
        instrument: Instrument
    ): ShortArray {
        val perNote = (SAMPLE_RATE * noteDurationMs) / 1000
        val out = ShortArray(perNote * frequencies.size)
        for (n in frequencies.indices) {
            val freq = frequencies[n]
            val offset = n * perNote
            for (i in 0 until perNote) {
                val t = i.toDouble() / SAMPLE_RATE
                val attack = 1.0 - exp(-140.0 * t)
                val decay = when (instrument) {
                    Instrument.MARIMBA -> exp(-11.0 * t)
                    Instrument.BELL -> exp(-8.5 * t)
                    Instrument.PIANO -> exp(-6.0 * t)
                }
                val wave = when (instrument) {
                    Instrument.MARIMBA -> 0.80 * sin(2.0 * PI * freq * t) + 0.20 * sin(8.0 * PI * freq * t) * exp(-25.0 * t)
                    Instrument.BELL -> 0.72 * sin(2.0 * PI * freq * t) + 0.28 * sin(6.0 * PI * freq * t) * exp(-15.0 * t)
                    Instrument.PIANO -> 0.76 * sin(2.0 * PI * freq * t) + 0.18 * sin(4.0 * PI * freq * t) + 0.06 * sin(6.0 * PI * freq * t)
                }
                val sample = wave * attack * decay * volume
                out[offset + i] = (sample * Short.MAX_VALUE)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
        }
        return out
    }
}
