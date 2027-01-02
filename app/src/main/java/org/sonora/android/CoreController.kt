package org.sonora.android

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.runBlocking
import org.sonorahq.sonora.model.NativeHost
import org.sonorahq.sonora.core.Account
import org.sonorahq.sonora.core.AccountChoice
import org.sonorahq.sonora.core.EqualizerSound
import org.sonorahq.sonora.core.EqualizerPreset
import org.sonorahq.sonora.core.DownloadList
import org.sonorahq.sonora.core.DownloadsUnderway
import org.sonorahq.sonora.core.LyricsPreferences
import org.sonorahq.sonora.core.Listener
import org.sonorahq.sonora.core.LyricsAnswer
import org.sonorahq.sonora.core.LyricsListener
import org.sonorahq.sonora.core.LyricsLine
import org.sonorahq.sonora.core.Playback
import org.sonorahq.sonora.core.PlayerNotice
import org.sonorahq.sonora.core.Problem
import org.sonorahq.sonora.core.Queue
import org.sonorahq.sonora.core.Repeat
import org.sonorahq.sonora.core.Service
import org.sonorahq.sonora.core.SearchResults
import org.sonorahq.sonora.core.SearchSink
import org.sonorahq.sonora.core.SignInMethod
import org.sonorahq.sonora.core.SignInPrompt
import org.sonorahq.sonora.core.SignInPrompts
import org.sonorahq.sonora.core.SignInRequest
import org.sonorahq.sonora.core.Track
import org.sonorahq.sonora.core.SessionNotice
import org.sonorahq.sonora.core.Sonora
import org.sonorahq.sonora.core.SpectrumFeed
import org.sonorahq.sonora.core.Together
import java.io.File
import java.util.concurrent.Executors

/**
 * Owns the official Sonora Rust engine for the lifetime of the Android process.
 * Blocking startup and provider work always runs away from the UI thread.
 */
class CoreController(context: Context) : Listener {
    private val app = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor()

    var status by mutableStateOf("Iniciando motor oficial…")
        private set
    var error by mutableStateOf<String?>(null)
        private set
    /** Last startup stage from a previous process, retained when a native crash kills the app. */
    val previousStartupStage: String? = runCatching {
        File(app.filesDir, "sonora-startup-stage.txt").takeIf { it.isFile }?.readText()?.trim()
    }.getOrNull()?.takeIf { it.isNotBlank() }
    /** Last uncaught Kotlin/Java crash, saved by MainActivity before Android closes the process. */
    val previousCrashReport: String? = runCatching {
        File(app.filesDir, "sonora-crash-report.txt").takeIf { it.isFile }?.readText()?.trim()?.take(6000)
    }.getOrNull()?.takeIf { it.isNotBlank() }
    var playback by mutableStateOf<Playback?>(null)
        private set
    var positionMs by mutableStateOf(0L)
        private set
    var durationMs by mutableStateOf(0L)
    var queue by mutableStateOf<Queue?>(null)
    var equalizer by mutableStateOf<EqualizerSound?>(null)
        private set
    var lyricsPreferences by mutableStateOf<LyricsPreferences?>(null)
        private set
    var downloads by mutableStateOf<DownloadList?>(null)
        private set
    var downloadsUnderway by mutableStateOf<DownloadsUnderway?>(null)
        private set
    var downloadsProvider by mutableStateOf<String?>(null)
        private set
    var coverUrl by mutableStateOf<String?>(null)
        private set
    var lyricsLines by mutableStateOf<List<LyricsLine>>(emptyList())
        private set
    var lyricsSource by mutableStateOf("")
        private set
    var lyricsStatus by mutableStateOf("Las letras aparecerán al reproducir una canción.")
        private set
    private var lyricsTrackKey: String? = null
    val services = mutableStateListOf<Service>()
    val accounts = mutableStateListOf<Account>()
    val searchResults = mutableStateListOf<Track>()
    var searchMessage by mutableStateOf("Puede buscar como invitado en los servicios que lo permitan.")
    var downloadMessage by mutableStateOf("")
        private set

    // Google sign-in state. Cookies are kept in memory only until the core accepts them.
    var youtubeSignInUrl by mutableStateOf<String?>(null)
        private set
    var youtubeSignInMessage by mutableStateOf("")
        private set
    val youtubeAccountChoices = mutableStateListOf<AccountChoice>()
    private var youtubeSignInSlug: String? = null
    @Volatile private var youtubeSignInReady = false
    @Volatile private var pendingYouTubeCookies: String? = null

    @Volatile
    private var engine: Sonora? = null
    @Volatile private var spectrumFeed: SpectrumFeed? = null

    init {
        worker.execute { start() }
    }

    private fun writeStartupStage(stage: String) {
        runCatching {
            File(app.filesDir, "sonora-startup-stage.txt").writeText(stage)
        }.onFailure { Log.w(TAG, "No se pudo guardar la etapa de inicio", it) }
    }

    private fun start() {
        try {
            writeStartupStage("Antes de cargar libsonora_core.so")
            System.loadLibrary("sonora_core")
            writeStartupStage("Biblioteca nativa cargada; antes de NativeHost.attach")
            NativeHost.attach(app, app.filesDir.absolutePath, app.cacheDir.absolutePath)
            writeStartupStage("JNI conectado; antes de Sonora.start")
            val instance = Sonora.start(
                File(app.cacheDir, "sonora.log").absolutePath,
                app.filesDir.absolutePath,
                this
            )
            writeStartupStage("Sonora.start terminó; consultando servicios")
            engine = instance
            val available = instance.services()
            val kept = instance.accounts()
            services.clear()
            services.addAll(available)
            equalizer = instance.preferences().equalizer
            lyricsPreferences = instance.lyricsPreferences()
            accounts.clear()
            accounts.addAll(kept)
            status = "Motor conectado · ${available.size} servicios disponibles"
            runCatching { File(app.filesDir, "sonora-startup-stage.txt").delete() }
            kept.forEach { account ->
                runCatching { runBlocking { instance.restore(account.slug) } }
                    .onFailure { Log.w(TAG, "No se pudo restaurar ${account.slug}", it) }
            }
            refreshAccounts()
        } catch (failure: Throwable) {
            Log.e(TAG, "No se pudo iniciar Sonora Core", failure)
            error = failure.message ?: failure.javaClass.simpleName
            writeStartupStage("Excepción Kotlin en el arranque: ${failure.javaClass.name}: ${failure.message}")
            status = "No se pudo iniciar el motor"
        }
    }

    /** Starts the official YouTube Music cookie sign-in described by the provider metadata. */
    fun connectYouTubeAccount() {
        worker.execute {
            val instance = engine ?: run {
                error = "El motor todavía no está disponible."
                return@execute
            }
            val service = services.firstOrNull { it.kind == "youtube" || it.slug == "youtube" }
            val web = service?.web
            if (service == null || web == null) {
                error = "El motor no publicó el acceso web de YouTube Music."
                return@execute
            }
            youtubeSignInSlug = service.slug
            youtubeSignInReady = false
            pendingYouTubeCookies = null
            youtubeAccountChoices.clear()
            youtubeSignInUrl = web.url
            youtubeSignInMessage = "Inicie sesión en Google. La sesión se entregará directamente al motor de Sonora."
            status = "Esperando el inicio de sesión de YouTube Music…"

            runCatching {
                runBlocking {
                    instance.signIn(service.slug, SignInRequest.Secret, object : SignInPrompts {
                        override fun prompt(prompt: SignInPrompt) {
                            // The provider first asks for the cookie header. If the user finished
                            // the web sign-in unusually quickly, deliver the buffered value now.
                            if (!youtubeSignInReady) {
                                youtubeSignInReady = true
                                pendingYouTubeCookies?.let { cookies ->
                                    pendingYouTubeCookies = null
                                    instance.answerSignIn(service.slug, cookies)
                                }
                            }
                            if (prompt is SignInPrompt.Accounts) {
                                youtubeAccountChoices.clear()
                                youtubeAccountChoices.addAll(prompt.choices)
                                youtubeSignInMessage = "Seleccione la cuenta o canal de Google que desea utilizar."
                            }
                        }
                    })
                }
            }.onSuccess {
                refreshAccounts()
                youtubeSignInUrl = null
                youtubeAccountChoices.clear()
                youtubeSignInMessage = "YouTube Music quedó conectado."
                status = "YouTube Music conectado"
                error = null
            }.onFailure { failure ->
                Log.w(TAG, "No se pudo vincular YouTube Music", failure)
                youtubeSignInUrl = null
                youtubeAccountChoices.clear()
                youtubeSignInMessage = "No se pudo completar el inicio de sesión."
                error = failure.message ?: "Error al conectar YouTube Music."
                status = "No se pudo conectar YouTube Music"
            }
        }
    }

    /** Called by the login WebView after it sees Google's signed-in YouTube proof cookie. */
    fun submitYouTubeCookies(cookieHeader: String) {
        val slug = youtubeSignInSlug ?: return
        val cleaned = cookieHeader.trim()
        if (cleaned.isEmpty()) return
        youtubeSignInMessage = "Verificando la sesión con YouTube Music…"
        if (youtubeSignInReady) {
            engine?.answerSignIn(slug, cleaned)
        } else {
            pendingYouTubeCookies = cleaned
        }
    }

    fun chooseYouTubeAccount(choice: AccountChoice) {
        val slug = youtubeSignInSlug ?: return
        engine?.answerSignIn(slug, choice.id)
        youtubeAccountChoices.clear()
        youtubeSignInMessage = "Conectando la cuenta seleccionada…"
    }

    fun cancelYouTubeSignIn() {
        val slug = youtubeSignInSlug
        if (slug != null) engine?.cancelSignIn(slug)
        youtubeSignInSlug = null
        youtubeSignInReady = false
        pendingYouTubeCookies = null
        youtubeSignInUrl = null
        youtubeAccountChoices.clear()
        youtubeSignInMessage = "Inicio de sesión cancelado."
        status = "Conexión cancelada"
    }

    fun connectAnonymous(slug: String) {
        worker.execute {
            val instance = engine ?: return@execute
            status = "Conectando servicio como invitado…"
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

            // Prefer an existing session. If there is none, try a provider's
            // official anonymous/guest mode instead of forcing Google sign-in.
            var provider = accounts.firstOrNull { !it.away }?.slug
                ?: accounts.firstOrNull()?.slug

            if (provider == null) {
                val guestService = services.firstOrNull {
                    it.methods.contains(SignInMethod.ANONYMOUS)
                }
                if (guestService == null) {
                    searchResults.clear()
                    searchMessage = "Ningún servicio disponible permite buscar sin iniciar sesión. Puede vincular uno desde Inicio."
                    return@execute
                }

                searchMessage = "Conectando como invitado a ${guestService.name}…"
                val guestResult = runCatching {
                    runBlocking {
                        instance.signIn(
                            guestService.slug,
                            SignInRequest.Anonymous,
                            object : SignInPrompts {
                                override fun prompt(prompt: SignInPrompt) {
                                    Log.i(TAG, "El modo invitado solicitó un paso adicional: $prompt")
                                }
                            }
                        )
                    }
                }
                if (guestResult.isFailure) {
                    searchResults.clear()
                    val reason = guestResult.exceptionOrNull()?.message
                    searchMessage = reason?.let { "No se pudo iniciar el modo invitado: $it" }
                        ?: "Este servicio no permitió el acceso como invitado."
                    return@execute
                }
                refreshAccounts()
                provider = guestService.slug
            }

            val selectedProvider = provider ?: run {
                searchResults.clear()
                searchMessage = "No hay un servicio disponible para buscar."
                return@execute
            }
            val serviceName = services.firstOrNull { it.slug == selectedProvider }?.name
                ?: accounts.firstOrNull { it.slug == selectedProvider }?.service
                ?: selectedProvider
            searchMessage = "Buscando en $serviceName…"
            runCatching {
                runBlocking {
                    instance.search(selectedProvider, asked, object : SearchSink {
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

    private fun loadTrackDetails(track: Track) {
        val key = "${track.provider}:${track.id}"
        if (lyricsTrackKey == key) return
        lyricsTrackKey = key
        lyricsLines = emptyList()
        lyricsSource = ""
        lyricsStatus = "Buscando letras…"
        worker.execute {
            val instance = engine ?: return@execute
            val largeCover = track.cover?.let { original ->
                runCatching { instance.coverLarge(track.provider, original) }.getOrNull() ?: original
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (lyricsTrackKey == key) coverUrl = largeCover
            }
            runCatching {
                runBlocking {
                    instance.lyrics(track.provider, track.id, object : LyricsListener {
                        override fun early(answer: LyricsAnswer) { applyLyrics(answer, key) }
                    })
                }
            }.onFailure { failure ->
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    if (lyricsTrackKey == key) lyricsStatus = "No se pudieron cargar las letras."
                }
                Log.i(TAG, "No se encontraron letras para ${track.name}", failure)
            }.onSuccess { answer -> applyLyrics(answer, key) }
        }
    }

    private fun applyLyrics(answer: LyricsAnswer, key: String) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            if (lyricsTrackKey != key) return@post
            when (answer) {
                is LyricsAnswer.Found -> {
                    lyricsLines = answer.lyrics.lines
                    lyricsSource = answer.lyrics.source
                    lyricsStatus = if (answer.lyrics.synced) "Letras sincronizadas" else "Letras disponibles · sin sincronización"
                }
                LyricsAnswer.Instrumental -> {
                    lyricsLines = emptyList()
                    lyricsStatus = "Esta canción es instrumental."
                }
                LyricsAnswer.Missing -> {
                    lyricsLines = emptyList()
                    lyricsStatus = "No hay letras disponibles para esta canción."
                }
            }
        }
    }

    fun refreshPreferences() {
        worker.execute {
            runCatching {
                val instance = engine ?: return@execute
                equalizer = instance.preferences().equalizer
                lyricsPreferences = instance.lyricsPreferences()
            }.onFailure { error = it.message ?: "No se pudieron leer los ajustes." }
        }
    }

    fun setCurve(gains: List<Float>) {
        worker.execute {
            runCatching {
                engine?.drawCurve(gains.map { it.toDouble() }, true)
                equalizer = engine?.preferences()?.equalizer
            }.onFailure { error = it.message ?: "No se pudo aplicar el ecualizador gráfico." }
        }
    }

    fun setEqualizerPreset(preset: EqualizerPreset) {
        worker.execute {
            runCatching {
                engine?.playPreset(preset)
                equalizer = engine?.preferences()?.equalizer
            }.onFailure { error = it.message ?: "No se pudo aplicar el perfil de sonido." }
        }
    }

    fun setLimiter(enabled: Boolean) {
        worker.execute {
            runCatching {
                engine?.setLimiter(enabled)
                equalizer = engine?.preferences()?.equalizer
            }.onFailure { error = it.message ?: "No se pudo cambiar el limitador." }
        }
    }

    fun setLyricsEnabled(enabled: Boolean) {
        worker.execute {
            runCatching {
                engine?.setLyrics(enabled)
                lyricsPreferences = engine?.lyricsPreferences()
            }.onFailure { error = it.message ?: "No se pudo cambiar la configuración de letras." }
        }
    }

    fun setKaraoke(enabled: Boolean) {
        worker.execute {
            runCatching {
                engine?.setKaraoke(enabled)
                lyricsPreferences = engine?.lyricsPreferences()
            }.onFailure { error = it.message ?: "No se pudo cambiar el modo karaoke." }
        }
    }

    fun setRomanizedLyrics(enabled: Boolean) {
        worker.execute {
            runCatching {
                engine?.setRomanizedLyrics(enabled)
                lyricsPreferences = engine?.lyricsPreferences()
            }.onFailure { error = it.message ?: "No se pudo cambiar la romanización." }
        }
    }

    fun setWordSyncedFirst(enabled: Boolean) {
        worker.execute {
            runCatching {
                engine?.setWordedLyricsFirst(enabled)
                lyricsPreferences = engine?.lyricsPreferences()
            }.onFailure { error = it.message ?: "No se pudo cambiar la prioridad de letras." }
        }
    }

    fun refreshDownloads(provider: String) {
        worker.execute {
            runCatching {
                val instance = engine ?: return@execute
                downloads = instance.downloads(provider)
                downloadsUnderway = instance.downloadsUnderway(provider)
                downloadsProvider = provider
            }.onFailure { error = it.message ?: "No se pudieron cargar las descargas." }
        }
    }

    fun removeDownloadedTrack(provider: String, trackId: String) {
        worker.execute {
            runCatching {
                engine?.removeDownloadedTracks(provider, listOf(trackId))
                val instance = engine ?: return@execute
                downloads = instance.downloads(provider)
                downloadsUnderway = instance.downloadsUnderway(provider)
            }.onFailure { error = it.message ?: "No se pudo eliminar la descarga." }
        }
    }

    fun retryDownloads(provider: String) {
        worker.execute {
            runCatching {
                engine?.retryDownloads(provider)
                val instance = engine ?: return@execute
                downloadsUnderway = instance.downloadsUnderway(provider)
            }.onFailure { error = it.message ?: "No se pudieron reintentar las descargas." }
        }
    }

    fun cancelDownloads(provider: String) {
        worker.execute {
            runCatching {
                engine?.cancelDownloads(provider)
                val instance = engine ?: return@execute
                downloadsUnderway = instance.downloadsUnderway(provider)
            }.onFailure { error = it.message ?: "No se pudieron cancelar las descargas." }
        }
    }

    fun setEqualizer(enabled: Boolean) {
        worker.execute {
            runCatching {
                engine?.setEqualizer(enabled)
                equalizer = engine?.preferences()?.equalizer
            }.onFailure { error = it.message ?: "No se pudo actualizar el ecualizador." }
        }
    }

    fun setTone(bass: Double, treble: Double) {
        worker.execute {
            runCatching {
                engine?.setTone(bass, treble, true)
                equalizer = engine?.preferences()?.equalizer
            }.onFailure { error = it.message ?: "No se pudo ajustar el sonido." }
        }
    }

    fun next() {
        worker.execute {
            runCatching { engine?.next() }
                .onFailure { error = it.message ?: "No se pudo avanzar a la siguiente canción." }
        }
    }

    fun previous() {
        worker.execute {
            runCatching { engine?.previous() }
                .onFailure { error = it.message ?: "No se pudo volver a la canción anterior." }
        }
    }

    fun jumpToQueueItem(uid: String) {
        worker.execute {
            runCatching { engine?.jump(uid) }
                .onFailure { error = it.message ?: "No se pudo abrir esa canción de la cola." }
        }
    }

    fun removeQueued(uid: String) {
        worker.execute {
            runCatching { engine?.removeQueued(uid) }
                .onFailure { error = it.message ?: "No se pudo quitar la canción de la cola." }
        }
    }

    fun moveUpcoming(from: Int, gap: Int) {
        if (from < 0 || gap < 0) return
        worker.execute {
            runCatching { engine?.moveUpcoming(from.toUInt(), gap.toUInt()) }
                .onFailure { error = it.message ?: "No se pudo reordenar la cola." }
        }
    }

    fun clearUpcoming() {
        worker.execute {
            runCatching { engine?.clearUpcoming() }
                .onFailure { error = it.message ?: "No se pudo vaciar la cola." }
        }
    }

    fun setRepeat(repeat: Repeat) {
        worker.execute {
            runCatching { engine?.setRepeat(repeat) }
                .onFailure { error = it.message ?: "No se pudo cambiar la repetición." }
        }
    }

    fun setAutoplay(enabled: Boolean) {
        worker.execute {
            runCatching { engine?.setAutoplay(enabled) }
                .onFailure { error = it.message ?: "No se pudo cambiar la reproducción automática." }
        }
    }

    fun setShuffle(enabled: Boolean) {
        worker.execute {
            runCatching { engine?.setShuffle(enabled) }
                .onFailure { error = it.message ?: "No se pudo cambiar el modo aleatorio." }
        }
    }

    /** Returns the stereo spectrum already calculated by the official playback engine. */
    fun spectrumFrame(): List<Float> {
        val instance = engine ?: return emptyList()
        val feed = spectrumFeed ?: synchronized(this) {
            spectrumFeed ?: runCatching { instance.spectrumFeed() }
                .getOrNull()
                ?.also { spectrumFeed = it }
        } ?: return emptyList()
        return runCatching {
            val frame = feed.frame()
            val left = frame.left
            val right = frame.right
            val count = maxOf(left.size, right.size)
            if (count == 0) emptyList()
            else List(count) { index ->
                maxOf(left.getOrElse(index) { 0f }, right.getOrElse(index) { 0f })
                    .coerceIn(0f, 1f)
            }
        }.getOrDefault(emptyList())
    }

    fun togglePlay() {
        worker.execute {
            runCatching { engine?.togglePlay() }
                .onFailure { error = it.message }
        }
    }

    fun download(track: Track) {
        worker.execute {
            val instance = engine ?: return@execute
            runCatching { instance.downloadTracks(track.provider, listOf(track.id)) }
                .onSuccess { count ->
                    downloadMessage = if (count > 0u) "Descarga iniciada para ${track.name}." else "El servicio no aceptó la descarga de ${track.name}."
                }
                .onFailure { failure ->
                    downloadMessage = failure.message ?: "No se pudo descargar la canción."
                }
        }
    }

    fun play(provider: String, trackId: String) {
        worker.execute {
            val instance = engine ?: return@execute
            runCatching { instance.play(provider, listOf(trackId), 0u, null) }
                .onFailure {
                    Log.w(TAG, "No se pudo reproducir la pista guardada", it)
                    error = it.message
                }
        }
    }

    fun play(track: Track) = play(track.provider, track.id)

    fun refresh() {
        worker.execute { refreshAccounts() }
    }

    private fun refreshAccounts() {
        val instance = engine ?: return
        runCatching { instance.preferences().equalizer }.onSuccess { equalizer = it }
        runCatching { instance.lyricsPreferences() }.onSuccess { lyricsPreferences = it }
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
        positionMs = playback.positionMs.toLong()
        durationMs = playback.durationMs.toLong()
        playback.track?.let { loadTrackDetails(it) }
    }

    override fun progress(positionMs: ULong, durationMs: ULong) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            this.positionMs = positionMs.toLong()
            this.durationMs = durationMs.toLong()
        }
    }

    fun seekTo(position: Long) {
        val safePosition = position.coerceAtLeast(0L)
        worker.execute {
            runCatching { engine?.seek(safePosition.toULong()) }
                .onFailure { error = it.message ?: "No se pudo cambiar la posición." }
        }
    }
    override fun queue(queue: Queue) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            this.queue = queue
        }
    }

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
