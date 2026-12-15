package com.example.labflow

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import java.io.IOException
import kotlin.math.abs
import kotlin.math.log10

internal fun Context.hasLightSensor(): Boolean =
    getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_LIGHT) != null

internal fun lightReadings(context: Context) = callbackFlow<Double> {
    val manager = context.getSystemService(SensorManager::class.java)
    val sensor = manager?.getDefaultSensor(Sensor.TYPE_LIGHT)
    if (sensor == null) {
        close(IOException("Ambient light sensor unavailable."))
        return@callbackFlow
    }
    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val value = event.values[0].toDouble()
            if (value.isFinite() && value >= 0.0) trySend(value)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    if (!manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)) {
        close(IOException("Ambient light sensor unavailable."))
        return@callbackFlow
    }
    awaitClose { manager.unregisterListener(listener) }
}.conflate()

internal fun Context.canRecordMeasurementAudio(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission")
internal fun acousticReadings(context: Context) = flow<Double?> {
    if (!context.canRecordMeasurementAudio()) throw SecurityException("Microphone permission required.")
    val sampleRate = 16_000
    val channelMask = AudioFormat.CHANNEL_IN_MONO
    val encoding = AudioFormat.ENCODING_PCM_16BIT
    val sampleBuffer = ShortArray(sampleRate / 10)
    val minimumBytes = AudioRecord.getMinBufferSize(sampleRate, channelMask, encoding)
    if (minimumBytes <= 0) throw IOException("Microphone unavailable.")
    val recorder = AudioRecord.Builder()
        .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
        .setAudioFormat(
            AudioFormat.Builder().setSampleRate(sampleRate).setChannelMask(channelMask).setEncoding(encoding).build()
        )
        .setBufferSizeInBytes(maxOf(minimumBytes, sampleBuffer.size * Short.SIZE_BYTES * 2))
        .build()
    try {
        if (recorder.state != AudioRecord.STATE_INITIALIZED) throw IOException("Microphone unavailable.")
        recorder.startRecording()
        while (currentCoroutineContext().isActive) {
            val count = recorder.read(sampleBuffer, 0, sampleBuffer.size, AudioRecord.READ_BLOCKING)
            if (count < 0) throw IOException("Microphone read failed.")
            var peak = 0
            for (index in 0 until count) {
                peak = maxOf(peak, abs(sampleBuffer[index].toInt()))
            }
            // Digital full scale is a relative level, not a calibrated sound pressure reading.
            val level = if (peak == 0) null else 20 * log10(peak / 32_768.0)
            emit(level)
        }
    } finally {
        if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
            runCatching { recorder.stop() }
        }
        recorder.release()
    }
}.flowOn(Dispatchers.IO)
