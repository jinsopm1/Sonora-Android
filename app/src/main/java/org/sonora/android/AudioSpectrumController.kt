package org.sonora.android

import androidx.compose.runtime.mutableStateOf

/**
 * Reads the spectrum published by Sonora's own playback engine.
 * No microphone, recording permission, audio capture, or network access is used.
 */
class AudioSpectrumController(
    private val readFrame: () -> List<Float>
) {
    val levels = mutableStateOf(List(48) { 0f })
    val message = mutableStateOf("Visualizador desactivado")
    @Volatile private var running = false
    private var captureThread: Thread? = null

    @Synchronized
    fun start(): Boolean {
        stop()
        running = true
        message.value = "Espectro activo · señal del reproductor"
        captureThread = Thread({
            while (running) {
                val frame = runCatching { readFrame() }.getOrDefault(emptyList())
                if (frame.isNotEmpty()) {
                    val next = MutableList(48) { index ->
                        val sourceIndex = if (frame.size <= 1) 0
                            else (index.toFloat() * (frame.size - 1) / 47f).toInt()
                        frame.getOrElse(sourceIndex) { 0f }.coerceIn(0f, 1f)
                    }
                    levels.value = next
                } else {
                    levels.value = List(48) { 0f }
                }
                try {
                    Thread.sleep(40)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }, "Sonora-Core-Spectrum").apply { isDaemon = true; start() }
        return true
    }

    @Synchronized
    fun stop() {
        running = false
        captureThread?.interrupt()
        runCatching { captureThread?.join(300) }
        captureThread = null
        levels.value = List(48) { 0f }
        if (message.value.startsWith("Espectro activo")) {
            message.value = "Visualizador desactivado"
        }
    }
}
