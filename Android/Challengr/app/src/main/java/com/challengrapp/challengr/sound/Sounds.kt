package com.challengrapp.challengr.sound

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.media.MediaPlayer
import android.media.SoundPool
import androidx.annotation.RawRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.challengrapp.challengr.R
import java.util.concurrent.ConcurrentHashMap

/** Gleiche Töne wie iOS `SoundEffect`; die Dateien liegen in `res/raw`. */
enum class SoundEffect(@param:RawRes val file: Int) {
    TAP(R.raw.sfx_tap),
    CLICK(R.raw.sfx_click),
    CHALLENGE_SENT(R.raw.sfx_challenge_sent),
    CHALLENGE_INCOMING(R.raw.sfx_challenge_incoming),
    CHALLENGE_ACCEPTED(R.raw.sfx_challenge_accepted),
    /** Abgelehnt, zurückgezogen, nicht möglich, falsche Quiz-Antwort */
    CHALLENGE_CLOSED(R.raw.sfx_challenge_closed),
    BATTLE_START(R.raw.sfx_battle_start),
    COUNTDOWN_TICK(R.raw.sfx_countdown_tick),
    COUNTDOWN_GO(R.raw.sfx_countdown_go),
    WIN(R.raw.sfx_win),
    LOSE(R.raw.sfx_lose),
    CORRECT(R.raw.sfx_correct),
    GIFT_SENT(R.raw.sfx_gift_sent),
    GIFT_CLAIMED(R.raw.sfx_gift_claimed),
    FRIEND_ACCEPTED(R.raw.sfx_friend_accepted),
}

/**
 * Töne und Musik der App (wie iOS `SoundManager`). Mischt sich mit Musik aus anderen Apps, statt sie anzuhalten;
 * die eigene Hintergrundmusik startet dann gar nicht. Alle Aufrufe auf dem Main-Thread.
 */
object Sounds {
    private const val MUSIC_VOLUME = 0.25f
    private const val EFFECTS_KEY = "soundEnabled"
    private const val MUSIC_KEY = "musicEnabled"

    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val pool by lazy { SoundPool.Builder().setMaxStreams(6).setAudioAttributes(attributes).build() }
    private val loaded = ConcurrentHashMap<SoundEffect, Int>()
    private var music: MediaPlayer? = null
    private var active = false
    private var recording = false

    var effectsEnabled by mutableStateOf(true)
        private set
    var musicEnabled by mutableStateOf(true)
        private set

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        prefs = app.getSharedPreferences("app", Context.MODE_PRIVATE)
        effectsEnabled = prefs.getBoolean(EFFECTS_KEY, true)
        musicEnabled = prefs.getBoolean(MUSIC_KEY, true)
        val byId = SoundEffect.entries.associateBy { pool.load(app, it.file, 1) }
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) byId[id]?.let { loaded[it] = id } }
    }

    fun play(effect: SoundEffect) {
        if (!effectsEnabled || !active || recording) return
        loaded[effect]?.let { pool.play(it, 1f, 1f, 1, 0, 1f) }
    }

    fun setEffects(on: Boolean) {
        effectsEnabled = on
        prefs.edit { putBoolean(EFFECTS_KEY, on) }
    }

    fun setMusic(on: Boolean) {
        musicEnabled = on
        prefs.edit { putBoolean(MUSIC_KEY, on) }
        updateMusic()
    }

    /** App im Vordergrund oder nicht: Im Hintergrund bleibt es still. */
    fun setAppActive(isActive: Boolean) {
        active = isActive
        updateMusic()
    }

    /** Solange das Mikrofon misst, bleibt die App still, sonst misst es den eigenen Lautsprecher. */
    fun setRecording(on: Boolean) {
        if (recording == on) return
        recording = on
        updateMusic()
    }

    private val manager by lazy { app.getSystemService(AudioManager::class.java) }

    /** Startet jemand danach andere Musik oder nimmt einen Anruf an, macht die eigene Pause. */
    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener({ change ->
                if (change == AudioManager.AUDIOFOCUS_GAIN) updateMusic()
                else if (change != AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) music?.takeIf { it.isPlaying }?.pause()
            }, main).build()
    }

    private val main = Handler(Looper.getMainLooper())
    private val retry = Runnable { updateMusic(lastTry = true) }

    private fun updateMusic(lastTry: Boolean = false) {
        main.removeCallbacks(retry)
        if (!musicEnabled || !active || recording) {
            music?.takeIf { it.isPlaying }?.pause()
            manager.abandonAudioFocusRequest(focus)
            return
        }
        if (music?.isPlaying == true) return
        // Läuft schon Musik einer anderen App, nicht drüberspielen
        if (manager.isMusicActive) {
            // Kurz nach dem Verlassen zählt noch die eigene, gerade angehaltene Musik dazu: einmal später nachsehen
            if (!lastTry) main.postDelayed(retry, 4_000)
            return
        }
        if (manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return // z. B. Telefonat
        val player = music ?: MediaPlayer.create(app, R.raw.music_background, attributes, AudioManager.AUDIO_SESSION_ID_GENERATE)?.also {
            it.isLooping = true
            it.setVolume(MUSIC_VOLUME, MUSIC_VOLUME)
            music = it
        }
        player?.start()
    }
}
