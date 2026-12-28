package org.sonora.android

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.runBlocking
import org.sonorahq.sonora.model.NativeHost
import uniffi.sonora_core.Account
import uniffi.sonora_core.Listener
import uniffi.sonora_core.Playback
import uniffi.sonora_core.PlayerNotice
import uniffi.sonora_core.Problem
import uniffi.sonora_core.Queue
import uniffi.sonora_core.Service
import uniffi.sonora_core.SessionNotice
import uniffi.sonora_core.Sonora
import uniffi.sonora_core.Together
import java.io.File
import java.util.concurrent.Executors

/**
 * Owns the official Sonora Rust engine for the lifetime of the Android process.
 * All blocking startup and restore work runs away from the UI thread.
 */
class CoreController(context: Context) : Listener {
    private val app = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor()

    var status by mutableStateOf("Iniciando motor oficial…")
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var playback by mutableStateOf<Playback?>(null)
        private set
    val services = mutableStateListOf<Service>()
    val accounts = mutableStateListOf<Account>()

    @Volatile
    private var engine: Sonora? = null

    init {
        worker.execute { start() }
    }

    private fun start() {
        try {
            System.loadLibrary("sonora_core")
            NativeHost.attach(app, app.filesDir.absolutePath, app.cacheDir.absolutePath)
            val instance = Sonora.start(
                File(app.cacheDir, "sonora.log").absolutePath,
                app.filesDir.absolutePath,
                this
            )
            engine = instance
            val available = instance.services()
            val kept = instance.accounts()
            services.clear()
            services.addAll(available)
            accounts.clear()
            accounts.addAll(kept)
            status = "Motor conectado · ${available.size} servicios disponibles"
            // Restore saved sessions in the background; credentials remain inside Sonora Core.
            kept.forEach { account ->
                runCatching { runBlocking { instance.restore(account.slug) } }
                    .onFailure { Log.w(TAG, "No se pudo restaurar ${account.slug}", it) }
            }
            refreshAccounts()
        } catch (failure: Throwable) {
            Log.e(TAG, "No se pudo iniciar Sonora Core", failure)
            error = failure.message ?: failure.javaClass.simpleName
            status = "No se pudo iniciar el motor"
        }
    }

    fun refresh() {
        worker.execute { refreshAccounts() }
    }

    private fun refreshAccounts() {
        val instance = engine ?: return
        runCatching { instance.accounts() }
            .onSuccess { latest ->
                accounts.clear()
                accounts.addAll(latest)
                status = "Motor conectado · ${services.size} servicios · ${latest.size} cuentas"
            }
            .onFailure {
                Log.w(TAG, "No se pudieron actualizar las cuentas", it)
                error = it.message
            }
    }

    override fun playback(playback: Playback) {
        this.playback = playback
    }

    override fun progress(positionMs: ULong, durationMs: ULong) {
        // Playback snapshots carry the full state; progress-only updates are intentionally light.
    }

    override fun queue(queue: Queue) = Unit

    override fun problem(problem: Problem) {
        error = problem.toString()
    }

    override fun notice(notice: PlayerNotice) = Unit

    override fun session(together: Together) = Unit

    override fun sessionNotice(notice: SessionNotice) = Unit

    override fun sessionFollows(slug: String) = Unit

    fun shutdown() {
        worker.shutdown()
    }

    companion object {
        private const val TAG = "SonoraCore"
    }
}
