package com.alxmobileapps.flowerfever.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import kotlin.math.max
import kotlin.random.Random

/**
 * The game's sounds. The effects are the original Web Audio sounds, recorded once from the current game
 * (assets/sfx, every variant), the voice clips and music are the same files. Same rules as the original:
 * pops at most every 40 ms, a voice waits for the one playing, the music dips while a voice speaks.
 */
class Sound(private val ctx: Context) {
    var soundOn = true; var musicOn = true; var hapticsOn = true; var voiceStyle = "emotion"
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val pool = SoundPool.Builder().setMaxStreams(24).setAudioAttributes(attrs).build()
    private val ids = HashMap<String, Int>()
    private val voiceIds = HashMap<String, Int>(); private val voiceMs = HashMap<String, Long>()
    private val main = Handler(Looper.getMainLooper())
    private var lastPop = 0L
    private val vib = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    init {
        ctx.assets.list("sfx")?.forEach { f -> ctx.assets.openFd("sfx/$f").use { ids[f.substringBefore('.')] = pool.load(it, 1) } }
        for (style in listOf("calm", "emotion", "female", "male")) ctx.assets.list("voice/$style")?.forEach { f ->
            val key = "$style/${f.substringBefore('.')}"
            ctx.assets.openFd("voice/$style/$f").use { fd ->
                voiceIds[key] = pool.load(fd, 1)
                try { val m = MediaMetadataRetriever(); m.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length); voiceMs[key] = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 1000; m.release() } catch (e: Exception) { voiceMs[key] = 1000 }
            }
        }
    }
    private fun play(name: String, vol: Float = 1f) { if (!soundOn) return; ids[name]?.let { pool.play(it, vol, vol, 1, 0, 1f) } }

    fun sfx(name: String, n: Int = 1) {
        mapOf("swap" to "swap", "bad" to "bad", "pop" to "pop", "beam" to "beam", "boom" to "boom", "bomb" to "big", "buzz" to "pop", "create" to "pop")[name]?.let { haptic(it) }
        if (!soundOn) return
        when (name) {
            "pop" -> { val t = SystemClock.uptimeMillis(); if (t - lastPop < 40) return; lastPop = t; play("pop_" + (((if (n < 1) 1 else n) - 1) * 2 + Random.nextInt(3)).coerceIn(0, 11)) }
            "convert" -> play("convert_" + ((n % 8) + 8) % 8)
            "land" -> play("land_" + Random.nextInt(5))
            "fever" -> play("fever_" + n.coerceIn(1, 9))
            "star" -> play("star_" + n.coerceIn(0, 2))
            else -> play(name)
        }
    }
    private var lastBuzz = 0L
    fun haptic(kind: String) {
        if (!hapticsOn || vib == null) return
        val t = SystemClock.uptimeMillis(); if (kind != "big" && t - lastBuzz < 60) return; lastBuzz = t
        val pattern: LongArray = when (kind) { "tap" -> longArrayOf(8); "swap" -> longArrayOf(14); "bad" -> longArrayOf(20, 40, 20); "pop" -> longArrayOf(10); "beam" -> longArrayOf(28); "boom" -> longArrayOf(40); "big" -> longArrayOf(40, 30, 60); else -> longArrayOf(10) }
        // like the current app: phones barely feel pulses under ~20 ms, so each pulse is at least 20 ms; a pattern is buzz, pause, buzz
        fun buzz(ms: Long) { try { val d = max(20L, ms)
            if (Build.VERSION.SDK_INT >= 26) vib.vibrate(VibrationEffect.createOneShot(d, VibrationEffect.DEFAULT_AMPLITUDE)) else @Suppress("DEPRECATION") vib.vibrate(d) } catch (_: Exception) {} }
        var at = 0L; pattern.forEachIndexed { i, d -> if (i % 2 == 0) { if (at == 0L) buzz(d) else main.postDelayed({ buzz(d) }, at) }; at += d }
    }

    // ---- voices (say / playClip) ----
    val VOICE_FOR = mapOf("Unbelievable!" to "unbeliev", "Amazing!" to "amazing", "Magnificent!" to "magnif", "Phenomenal!" to "phenom", "Lovely!" to "lovely", "Blooming!" to "blooming", "Gorgeous!" to "gorgeous", "Dazzling!" to "dazzling", "Petal Storm!" to "storm", "Buzzing!" to "buzzing", "Flower Shower!" to "shower", "Shuffle!" to "shuffle", "In full bloom!" to "win", "So close!" to "lose", "Let's bloom!" to "go", "Wow!" to "wow", "Hurry!" to "hurry")
    private var voiceEndAt = 0L; private var voiceStream = 0; private var queued: Runnable? = null
    /** how long the voice for this word lasts (ms), or 0 */
    fun voiceDuration(text: String): Long = VOICE_FOR[text]?.let { voiceMs["$voiceStyle/$it"] } ?: 0
    fun say(text: String) { if (!soundOn) return; val key = VOICE_FOR[text] ?: return; playClip(key) }
    private fun playClip(key: String) {
        val id = voiceIds["$voiceStyle/$key"] ?: return; val dur = voiceMs["$voiceStyle/$key"] ?: 1000
        val t = SystemClock.uptimeMillis()
        if (voiceStream != 0 && t < voiceEndAt) { queued?.let { main.removeCallbacks(it) }; queued = Runnable { queued = null; voiceStream = 0; playClip(key) }.also { main.postDelayed(it, voiceEndAt - t + 60) }; return }
        if (voiceStream != 0) pool.stop(voiceStream)
        voiceEndAt = t + dur + 150
        duckMusic(dur / 1000f)
        main.postDelayed({ voiceStream = pool.play(id, .9f, .9f, 2, 0, 1f) }, 80)
    }

    // ---- music ----
    private var bgm: MediaPlayer? = null; private var bgmKey = "day"; private var wanted = false
    private val BGM_VOL = .55f; private var vol = 0f
    fun pick(levelIdx: Int) { val k = if (levelIdx >= 1000) "night" else "day"; if (k == bgmKey) return; stopMusic(); bgmKey = k; if (wanted) music(true) }
    fun music(on0: Boolean) {
        val on = on0 && soundOn && musicOn; wanted = on
        if (!on) { bgm?.pause(); return }
        if (bgm == null) bgm = MediaPlayer().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            ctx.assets.openFd(if (bgmKey == "night") "audio/frost-waltz.mp3" else "art/bgm_src.mp3").use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            isLooping = true; prepare()
        }
        if (bgm?.isPlaying == false) { setVol(0f); bgm?.start(); ramp(BGM_VOL, 1500) }
    }
    fun stopMusic() { bgm?.release(); bgm = null }
    private fun setVol(v: Float) { vol = v; bgm?.setVolume(v, v) }
    private var rampJob: Runnable? = null
    private fun ramp(to: Float, ms: Long, after: (() -> Unit)? = null) {
        rampJob?.let { main.removeCallbacks(it) }; val from = vol; val t0 = SystemClock.uptimeMillis()
        val r = object : Runnable { override fun run() { val k = ((SystemClock.uptimeMillis() - t0).toFloat() / ms).coerceIn(0f, 1f); setVol(from + (to - from) * k); if (k < 1) main.postDelayed(this, 16) else after?.invoke() } }
        rampJob = r; main.post(r)
    }
    private fun duckMusic(sec: Float) { if (bgm == null) return; ramp(BGM_VOL * .4f, 120) { main.postDelayed({ ramp(BGM_VOL, 600) }, (sec * 1000).toLong()) } }
    fun pause() { bgm?.pause(); pool.autoPause() }
    fun resume() { pool.autoResume(); if (wanted) music(true) }
}
