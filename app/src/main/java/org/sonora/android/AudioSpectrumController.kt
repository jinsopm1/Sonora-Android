package org.sonora.android

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.compose.runtime.mutableStateOf
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Captures ambient sound through the microphone and calculates a 48-band Goertzel spectrum.
 * This is a fallback for devices that reject Android's output-mix Visualizer session (error -3).
 * It does not save or transmit the captured samples.
 */
class AudioSpectrumController {
    val levels = mutableStateOf(List(48) { 0f })
    val message = mutableStateOf("Visualizador desactivado")
    @Volatile private var running = false
    private var recorder: AudioRecord? = null
    private var captureThread: Thread? = null

    @Synchronized
    fun start(): Boolean {
        stop()
        return try {
            val sampleRate = 22050
            val frameSize = 2048
            val minBuffer = AudioRecord.getMinBufferSize(
                sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuffer <= 0) error("El micrófono no está disponible")
            val instance = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer, frameSize * 2)
            )
            check(instance.state == AudioRecord.STATE_INITIALIZED) { "No se pudo iniciar el micrófono" }
            instance.startRecording()
            recorder = instance
            running = true
            captureThread = Thread({
                val samples = ShortArray(frameSize)
                val bins = IntArray(48) { index ->
                    val low = (2.0 * Math.pow(1.105, index.toDouble())).toInt().coerceAtLeast(2)
                    low.coerceAtMost(frameSize / 2 - 1)
                }
                while (running) {
                    val count = runCatching { instance.read(samples, 0, frameSize) }.getOrDefault(0)
                    if (count <= 0) continue
                    val next = MutableList(48) { index ->
                        val k = bins[index]
                        val omega = 2.0 * PI * k / frameSize
                        val coeff = 2.0 * cos(omega)
                        var q1 = 0.0
                        var q2 = 0.0
                        for (i in 0 until count) {
                            val sample = samples[i].toDouble() / 32768.0
                            val q0 = sample + coeff * q1 - q2
                            q2 = q1
                            q1 = q0
                        }
                        val power = (q1 * q1 + q2 * q2 - coeff * q1 * q2).coerceAtLeast(0.0)
                        val magnitude = sqrt(power) / count
                        (ln(1.0 + magnitude * 900.0) / 6.8).toFloat().coerceIn(0.02f, 1f)
                    }
                    levels.value = next
                }
            }, "Sonora-Mic-Spectrum").apply { isDaemon = true; start() }
            message.value = "Espectro activo · captura por micrófono"
            true
        } catch (failure: Throwable) {
            running = false
            runCatching { recorder?.release() }
            recorder = null
            message.value = "No se pudo iniciar la captura: ${failure.message ?: "micrófono no disponible"}"
            levels.value = List(48) { 0f }
            false
        }
    }

    @Synchronized
    fun stop() {
        running = false
        runCatching { recorder?.stop() }
        runCatching { captureThread?.join(300) }
        runCatching { recorder?.release() }
        recorder = null
        captureThread = null
        levels.value = List(48) { 0f }
        if (message.value.startsWith("Espectro activo")) message.value = "Visualizador desactivado"
    }
}
