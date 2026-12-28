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
import uniffi.sonora_core.SearchResults
import uniffi.sonora_core.SearchSink
import uniffi.sonora_core.SignInMethod
import uniffi.sonora_core.SignInPrompt
import uniffi.sonora_core.SignInPrompts
import uniffi.sonora_core.SignInRequest
import uniffi.sonora_core.Track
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
    val searchResults = mutableStateListOf<Track>()
    var searchMessage by mutableStateOf("Conecte una cuenta para buscar música.")
        private set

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

    fun connectAnonymous(slug: String) {
        worker.execute {
            val instance = engine ?: return@execute
            status = "Conectando servicio…"
            runCatching {
                runBlocking {
                    instance.signIn(slug, SignInRequest.Anonymous, object : SignInPrompts {
                        override fun prompt(prompt: SignInPrompt) {
                            Log.i(TAG, "El proveedor solicitó un paso adicional: $prompt")
                        }
                    })
                }
            }.onSuccess {
                refreshAccounts()
                status = "Cuenta invitada conectada"
            }.onFailure {
                Log.w(TAG, "No se pudo conectar $slug", it)
                error = it.message
                status = "No se pudo conectar el servicio"
            }
        }
    }

    fun search(query: String) {
        val asked = query.trim()
        if (asked.isEmpty()) {
            searchResults.clear()
            searchMessage = "Escriba el nombre de una canción, artista o álbum."
            return
        }
        worker.execute {
            val instance = engine ?: run {
                searchMessage = "El motor todavía no está disponible."
                return@execute
            }
            val provider = accounts.firstOrNull { !it.away }?.slug ?: accounts.firstOrNull()?.slug
            if (provider == null) {
                searchResults.clear()
                searchMessage = "Conecte una cuenta de música para iniciar la búsqueda."
                return@execute
            }
            searchMessage = "Buscando en ${accounts.firstOrNull { it.slug == provider }?.service ?: provider}…"
            runCatching {
                runBlocking {
                    instance.search(provider, asked, object : SearchSink {
                        override fun results(results: SearchResults) {
                            searchResults.clear()
                            searchResults.addAll(results.tracks)
                            searchMessage = if (results.tracks.isEmpty()) "No se encontraron canciones." else "${results.tracks.size} canciones encontradas."
                        }
                    })
                }
            }.onFailure {
                Log.w(TAG, "Falló la búsqueda", it)
                searchMessage = it.message ?: "No se pudo completar la búsqueda."
            }
        }
    }

    fun togglePlay() {
        worker.execute {
            runCatching { engine?.togglePlay() }
                .onFailure { error = it.message }
        }
    }

    fun play(track: Track) {
        worker.execute {
            val instance = engine ?: return@execute
            runCatching { instance.play(track.provider, listOf(track.id), 0u, null) }
                .onFailure {
                    Log.w(TAG, "No se pudo reproducir ${track.name}", it)
                    error = it.message
                }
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
