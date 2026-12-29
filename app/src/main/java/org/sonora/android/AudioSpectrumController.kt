package org.sonora.android

import android.media.audiofx.Visualizer
import androidx.compose.runtime.mutableStateOf

/**
 * Reads the Android output-mix FFT. It never records or stores audio.
 * Android may deny output-mix capture on some devices; callers must handle unavailable state.
 */
class AudioSpectrumController {
    val levels = mutableStateOf(List(48) { 0f })
    val message = mutableStateOf("Visualizador desactivado")
    private var visualizer: Visualizer? = null

    @Synchronized
    fun start(): Boolean {
        stop()
        return try {
            val instance = Visualizer(0)
            instance.captureSize = Visualizer.getCaptureSizeRange()[1]
            instance.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(
                        visualizer: Visualizer?, waveform: ByteArray?, samplingRate: Int
                    ) = Unit

                    override fun onFftDataCapture(
                        visualizer: Visualizer?, fft: ByteArray?, samplingRate: Int
                    ) {
                        if (fft == null || fft.size < 4) return
                        val bins = 48
                        val next = MutableList(bins) { index ->
                            val bin = 2 + index * 2
                            if (bin + 1 >= fft.size) 0f else {
                                val real = fft[bin].toFloat()
                                val imaginary = fft[bin + 1].toFloat()
                                val magnitude = kotlin.math.sqrt(real * real + imaginary * imaginary)
                                (kotlin.math.ln(1f + magnitude) / 5.2f).coerceIn(0.04f, 1f)
                            }
                        }
                        levels.value = next
                    }
                },
                Visualizer.getMaxCaptureRate() / 2,
                false,
                true
            )
            instance.enabled = true
            visualizer = instance
            message.value = "Espectro de audio activo"
            true
        } catch (failure: Throwable) {
            message.value = "El dispositivo no permite capturar el espectro: ${failure.message ?: "función no disponible"}"
            levels.value = List(48) { 0f }
            false
        }
    }

    @Synchronized
    fun stop() {
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
        levels.value = List(48) { 0f }
        if (message.value == "Espectro de audio activo") message.value = "Visualizador desactivado"
    }
}
