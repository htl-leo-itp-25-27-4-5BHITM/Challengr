package com.challengrapp.challengr.battle

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.challengrapp.challengr.logic.LoudnessScore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlin.math.max

/** Lautstärke vom Mikrofon. Der Ton wird nur gemessen, nie gespeichert oder verschickt. */
object Microphone {
    private const val RATE = 44_100
    /** 50 ms pro Messung */
    private const val WINDOW = RATE / 20

    fun isAllowed(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Pegel in dB, solange jemand sammelt; ohne Erlaubnis oder ohne Mikrofon kommt nichts. */
    @SuppressLint("MissingPermission") // steht in isAllowed
    fun levels(context: Context): Flow<Double> = flow {
        if (!isAllowed(context)) return@flow
        val format = AudioFormat.ENCODING_PCM_16BIT
        val bytes = max(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, format), WINDOW * 4)
        // VOICE_RECOGNITION: ohne automatische Verstärkung und auf allen Handys ähnlich geeicht (Android-Vorgabe)
        val record = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, format, bytes)
        try {
            if (record.state != AudioRecord.STATE_INITIALIZED) return@flow
            record.startRecording()
            val samples = ShortArray(WINDOW)
            while (true) {
                val count = record.read(samples, 0, WINDOW)
                if (count <= 0) break
                emit(LoudnessScore.decibels(samples, count))
            }
        } finally {
            record.release()
        }
    }.flowOn(Dispatchers.IO)
}
