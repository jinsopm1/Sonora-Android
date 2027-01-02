package org.sonora.android

import android.os.Bundle
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import coil.compose.AsyncImage
import org.sonorahq.sonora.core.SignInMethod

private val Background = Color(0xFF0A0A0A)
private val SurfaceColor = Color(0xFF171A18)
private val Accent = Color(0xFFD9A323)
private val Muted = Color(0xFFB8B2A5)
private val SonoraColorScheme = darkColorScheme(
    primary = Accent,
    onPrimary = Background,
    secondary = Color(0xFFD9A323),
    background = Background,
    surface = SurfaceColor,
    onSurface = Color(0xFFF3EBDD),
    onBackground = Color(0xFFF3EBDD)
)

private data class RecentTrackEntry(
    val provider: String,
    val id: String,
    val name: String,
    val artists: String,
    val cover: String?
)

class MainActivity : ComponentActivity() {
    private fun installPersistentCrashRecorder() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, failure ->
            runCatching {
                val report = buildString {
                    append("Hilo: ").append(thread.name).append('\n')
                    append(android.util.Log.getStackTraceString(failure))
                }
                java.io.File(filesDir, "sonora-crash-report.txt").writeText(report)
            }
            previous?.uncaughtException(thread, failure)
        }
    }
    private var controller: CoreController? = null
    private var localController: LocalAudioController? = null
    private var playlistController: LocalPlaylistController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installPersistentCrashRecorder()
        controller = CoreController(applicationContext)
        SonoraMediaService.callbacks = SonoraMediaService.Controls(
            play = { controller?.togglePlay() },
            pause = { controller?.togglePlay() },
            next = { controller?.next() },
            previous = { controller?.previous() },
            stop = { if (controller?.playback?.status?.name == "PLAYING") controller?.togglePlay() }
        )
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4108)
        }
        localController = LocalAudioController(applicationContext)
        playlistController = LocalPlaylistController(applicationContext)
        setContent {
            MaterialTheme(colorScheme = SonoraColorScheme) {
                SonoraApp(controller = controller, localController = localController, playlistController = playlistController)
            }
        }
    }

    override fun onDestroy() {
        controller?.shutdown()
        controller = null
        localController?.release()
        localController = null
        playlistController = null
        super.onDestroy()
    }
}

@Composable
private fun SonoraApp(controller: CoreController?, localController: LocalAudioController?, playlistController: LocalPlaylistController?) {
    val context = LocalContext.current
    val uiPrefs = remember { context.getSharedPreferences("sonora_ui", android.content.Context.MODE_PRIVATE) }
    var playerOverlayAlpha by remember { mutableFloatStateOf(runCatching { uiPrefs.getFloat("player_overlay_alpha", 0.85f) }.getOrDefault(0.85f).coerceIn(0.01f, 1f)) }
    var showImmersivePlayer by remember { mutableStateOf(false) }
    val likedPrefs = remember { context.getSharedPreferences("sonora_liked_tracks", android.content.Context.MODE_PRIVATE) }
    var likedTrackKeys by remember { mutableStateOf(runCatching { likedPrefs.getStringSet("keys", emptySet())?.toSet() ?: emptySet() }.getOrDefault(emptySet())) }
    LaunchedEffect(likedTrackKeys) { likedPrefs.edit().putStringSet("keys", likedTrackKeys).apply() }
    val historyPrefs = remember { context.getSharedPreferences("sonora_history", android.content.Context.MODE_PRIVATE) }
    val recentTracks = remember {
        androidx.compose.runtime.mutableStateListOf<RecentTrackEntry>().apply {
            // Local history is non-critical: corrupt or oversized preferences must not block startup.
            runCatching {
                val raw = historyPrefs.getString("tracks", "[]") ?: "[]"
                val stored = org.json.JSONArray(raw)
                val first = (stored.length() - 500).coerceAtLeast(0)
                for (index in first until stored.length()) {
                    runCatching {
                        val item = stored.optJSONObject(index) ?: return@runCatching
                        val provider = item.optString("provider")
                        val id = item.optString("id")
                        if (provider.isNotBlank() && id.isNotBlank()) {
                            add(RecentTrackEntry(provider, id, item.optString("name"), item.optString("artists"), item.optString("cover").takeUnless { it == "null" || it.isBlank() }))
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(controller?.playback?.track?.id, controller?.playback?.status, controller?.durationMs, controller?.coverUrl) {
        val track = controller?.playback?.track
        if (track != null) {
            SonoraMediaService.publish(
                context = context,
                title = track.name,
                artist = track.artists,
                cover = controller.coverUrl ?: track.cover,
                playing = controller.playback?.status?.name == "PLAYING",
                duration = controller.durationMs,
                position = controller.positionMs
            )
        }
    }
    LaunchedEffect(controller?.playback?.track?.id) {
        controller?.playback?.track?.let { track ->
            val entry = RecentTrackEntry(track.provider, track.id, track.name, track.artists, track.cover)
            if (recentTracks.firstOrNull()?.let { it.provider == entry.provider && it.id == entry.id } != true) {
                recentTracks.removeAll { it.provider == entry.provider && it.id == entry.id }
                recentTracks.add(0, entry)
                while (recentTracks.size > 500) recentTracks.removeAt(recentTracks.lastIndex)
                val json = org.json.JSONArray().apply {
                    recentTracks.forEach { item ->
                        put(org.json.JSONObject().put("provider", item.provider).put("id", item.id).put("name", item.name).put("artists", item.artists).put("cover", item.cover))
                    }
                }
                historyPrefs.edit().putString("tracks", json.toString()).apply()
            }
        }
    }
    val spectrum = remember { AudioSpectrumController { controller?.spectrumFrame().orEmpty() } }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { spectrum.stop() } }
    LaunchedEffect(playerOverlayAlpha) { uiPrefs.edit().putFloat("player_overlay_alpha", playerOverlayAlpha).apply() }
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Inicio", "Buscar", "Biblioteca", "Historial", "Ajustes")
    val icons = listOf(Icons.Default.Home, Icons.Default.Search, Icons.Default.LibraryMusic, Icons.Default.History, Icons.Default.Settings)
    val toggleSpectrum: () -> Unit = {
        if (spectrum.message.value.startsWith("Espectro activo")) spectrum.stop()
        else spectrum.start()
    }
    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SONORA", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                        Text(tabs[selectedTab], color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(modifier = Modifier.background(SurfaceColor, CircleShape).padding(horizontal = 13.dp, vertical = 9.dp)) { Text("ANDROID", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp) }
                }
                when (selectedTab) {
                    0 -> HomeScreen(controller, recentTracks, { showImmersivePlayer = true }) { selectedTab = 3 }
                    1 -> SearchScreen(controller) { showImmersivePlayer = true }
                    2 -> LibraryScreen(controller, localController, playlistController)
                    3 -> HistoryScreen(controller, recentTracks) { showImmersivePlayer = true }
                    else -> SettingsScreen(controller, playerOverlayAlpha, { value -> playerOverlayAlpha = value.coerceIn(0.01f, 1f); uiPrefs.edit().putFloat("player_overlay_alpha", value.coerceIn(0.01f, 1f)).apply() }, toggleSpectrum, spectrum.message.value)
                }
                if (controller?.youtubeSignInUrl != null) YouTubeLoginPanel(controller)
            }
            NavigationBar(containerColor = SurfaceColor) {
                tabs.forEachIndexed { index, label -> NavigationBarItem(selected = selectedTab == index, onClick = { selectedTab = index }, icon = { Icon(icons[index], contentDescription = label) }, label = { Text(label) }) }
            }
        }
    }
    if (showImmersivePlayer && controller != null) {
        val activeTrack = controller.playback?.track
        val activeKey = activeTrack?.let { it.provider + ":" + it.id }
        ImmersivePlayer(
            controller = controller,
            overlayAlpha = playerOverlayAlpha,
            spectrum = spectrum,
            onOverlayAlpha = { value ->
                val safeValue = value.coerceIn(0.01f, 1f)
                playerOverlayAlpha = safeValue
                uiPrefs.edit().putFloat("player_overlay_alpha", safeValue).apply()
            },
            onToggleSpectrum = toggleSpectrum,
            isSaved = activeKey != null && activeKey in likedTrackKeys,
            onToggleSaved = {
                if (activeKey != null) {
                    likedTrackKeys = likedTrackKeys.toMutableSet().apply {
                        if (contains(activeKey)) remove(activeKey) else add(activeKey)
                    }
                }
            },
            onClose = { showImmersivePlayer = false }
        )
    }
}
@Composable
private fun HistoryScreen(controller: CoreController?, recentTracks: List<RecentTrackEntry>, onOpenPlayer: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Tu historial de reproducción", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text("${recentTracks.size} canciones recientes", color = Muted, fontSize = 12.sp)
        if (recentTracks.isEmpty()) {
            Text("Las canciones que reproduzcas aparecerán aquí.", color = Muted, fontSize = 13.sp)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(recentTracks, key = { "${it.provider}:${it.id}" }) { track ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable {
                            controller?.play(track.provider, track.id)
                            onOpenPlayer()
                        }.padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AsyncImage(model = track.cover, contentDescription = "Portada", modifier = Modifier.size(52.dp).clip(RoundedCornerShape(9.dp)))
                        Column(Modifier.weight(1f)) {
                            Text(track.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(track.artists, color = Muted, fontSize = 11.sp, maxLines = 1)
                        }
                        Text("▶", color = Accent, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(controller: CoreController?, recentTracks: List<RecentTrackEntry>, onOpenPlayer: () -> Unit, onOpenHistory: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceColor),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Tu música, en un solo lugar", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Text(controller?.status ?: "Preparando el motor…", color = Accent, fontSize = 13.sp)
            controller?.previousStartupStage?.let {
                Text("Diagnóstico del inicio anterior: $it", color = Color(0xFFFFB4AB), fontSize = 12.sp, lineHeight = 17.sp)
            }
            controller?.previousCrashReport?.let {
                Text("Detalle del cierre anterior (copiar para soporte):\n$it", color = Color(0xFFFFB4AB), fontSize = 10.sp, lineHeight = 14.sp)
            }
            controller?.error?.let { Text(it, color = Color(0xFFFFB4AB), fontSize = 12.sp) }
            Text(
                "Conecte sus servicios o escuche como invitado. Las cuentas se guardan de forma privada en este teléfono.",
                color = Muted, fontSize = 13.sp, lineHeight = 20.sp
            )
        }
    }

    if (recentTracks.isNotEmpty()) {
        Card(colors = CardDefaults.cardColors(containerColor = SurfaceColor), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ESCUCHADAS RECIENTEMENTE", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, modifier = Modifier.weight(1f))
                    Text("Ver todo →", color = Muted, fontSize = 11.sp, modifier = Modifier.clickable { onOpenHistory() })
                }
                recentTracks.take(6).forEach { recent ->
                    Row(modifier = Modifier.fillMaxWidth().clickable { controller?.play(recent.provider, recent.id); onOpenPlayer() }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AsyncImage(model = recent.cover, contentDescription = "Portada", modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)))
                        Column(Modifier.weight(1f)) { Text(recent.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1); Text(recent.artists, color = Muted, fontSize = 11.sp, maxLines = 1) }
                        Text("▶", color = Accent, fontSize = 14.sp)
                    }
                }
            }
        }
    }

    controller?.playback?.track?.let { track ->
        var scrubPosition by remember(track.id) { mutableFloatStateOf(controller.positionMs.toFloat()) }
        var scrubbing by remember(track.id) { mutableStateOf(false) }
        val duration = controller.durationMs.coerceAtLeast(0L)
        LaunchedEffect(controller.positionMs, scrubbing) {
            if (!scrubbing) scrubPosition = controller.positionMs.toFloat().coerceIn(0f, duration.toFloat().coerceAtLeast(1f))
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceColor),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("REPRODUCIENDO AHORA", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    AsyncImage(
                        model = controller.coverUrl ?: track.cover,
                        contentDescription = "Portada de ${track.album}",
                        modifier = Modifier.size(132.dp)
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(track.name, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 3, lineHeight = 23.sp)
                        Text(track.artists, color = Muted, fontSize = 13.sp, maxLines = 2)
                        Text(track.album, color = Muted, fontSize = 11.sp, maxLines = 2)
                    }
                }

                Button(onClick = onOpenPlayer, modifier = Modifier.fillMaxWidth()) {
                    Text("ABRIR REPRODUCTOR INMERSIVO")
                }
                Slider(
                    value = scrubPosition.coerceIn(0f, duration.toFloat().coerceAtLeast(1f)),
                    onValueChange = {
                        scrubbing = true
                        scrubPosition = it
                    },
                    onValueChangeFinished = {
                        controller.seekTo(scrubPosition.toLong())
                        scrubbing = false
                    },
                    valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
                    enabled = duration > 0L
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatPlaybackTime(if (scrubbing) scrubPosition.toLong() else controller.positionMs), color = Color.White, fontSize = 11.sp)
                    Spacer(Modifier.weight(1f))
                    Text(formatPlaybackTime(duration), color = Muted, fontSize = 11.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { controller.previous() },
                        enabled = controller.playback?.hasPrevious == true
                    ) { Text("Anterior") }
                    Button(onClick = { controller.togglePlay() }) {
                        Text(if (controller.playback?.status?.name == "PLAYING") "Pausar" else "Reproducir")
                    }
                    Button(
                        onClick = { controller.next() },
                        enabled = controller.playback?.hasNext == true
                    ) { Text("Siguiente") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ALEATORIO", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { controller.setShuffle(controller.playback?.shuffle != true) }) {
                        Text(if (controller.playback?.shuffle == true) "Activado" else "Desactivado")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("REPETIR", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Button(onClick = {
                        val nextRepeat = when (controller.playback?.repeat?.name) {
                            "OFF" -> org.sonorahq.sonora.core.Repeat.ALL
                            "ALL" -> org.sonorahq.sonora.core.Repeat.ONE
                            else -> org.sonorahq.sonora.core.Repeat.OFF
                        }
                        controller.setRepeat(nextRepeat)
                    }) {
                        Text(controller.playback?.repeat?.name?.lowercase() ?: "off")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("AUTOREPRODUCCIÓN", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { controller.setAutoplay(controller.playback?.autoplay != true) }) {
                        Text(if (controller.playback?.autoplay == true) "Activada" else "Desactivada")
                    }
                }

                HorizontalDivider(color = Color(0xFF34423A))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("LETRA", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Spacer(Modifier.weight(1f))
                    Text(controller.lyricsSource, color = Muted, fontSize = 10.sp)
                }
                Text(controller.lyricsStatus, color = Muted, fontSize = 11.sp)
                if (controller.lyricsLines.isNotEmpty()) {
                    val active = controller.lyricsLines.indexOfLast {
                        it.startMs.toLong() <= controller.positionMs
                    }.coerceAtLeast(0)
                    val lyricsListState = rememberLazyListState()
                    LaunchedEffect(active) {
                        lyricsListState.animateScrollToItem(active)
                    }
                    LazyColumn(
                        state = lyricsListState,
                        modifier = Modifier.fillMaxWidth().height(250.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(controller.lyricsLines.size) { index ->
                            val line = controller.lyricsLines[index]
                            val activeWord = line.words.indexOfLast {
                                it.startMs.toLong() <= controller.positionMs
                            }
                            val karaokeText = if (line.words.isNotEmpty()) {
                                buildAnnotatedString {
                                    line.words.forEachIndexed { wordIndex, word ->
                                        withStyle(
                                            SpanStyle(
                                                color = if (index == active && wordIndex == activeWord) Accent
                                                    else if (index == active) Color.White else Muted,
                                                fontWeight = if (index == active && wordIndex == activeWord) FontWeight.ExtraBold
                                                    else if (index == active) FontWeight.Bold else FontWeight.Medium
                                            )
                                        ) {
                                            append(word.text)
                                        }
                                    }
                                }
                            } else {
                                buildAnnotatedString { append(line.text) }
                            }
                            Text(
                                karaokeText,
                                modifier = Modifier.clickable {
                                    controller.seekTo(line.startMs.toLong())
                                },
                                color = if (index == active) Color.White else Muted,
                                fontSize = if (index == active) 22.sp else 16.sp,
                                fontWeight = if (index == active) FontWeight.Bold else FontWeight.Medium,
                                lineHeight = 29.sp
                            )
                            line.under?.let { Text(it.text, color = Muted, fontSize = 12.sp) }
                            line.backing.forEach { voice ->
                                Text(
                                    voice.text,
                                    color = if (index == active) Accent.copy(alpha = 0.8f) else Muted,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }
                } else {
                    Text("La letra se mostrará aquí cuando el servicio disponga de ella.", color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
                }

                HorizontalDivider(color = Color(0xFF34423A))
                Text("A CONTINUACIÓN", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                val upcoming = controller.queue?.upcoming.orEmpty()
                if (upcoming.isEmpty()) {
                    Text("No hay canciones en espera.", color = Muted, fontSize = 12.sp)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${upcoming.size} canciones en cola", color = Muted, fontSize = 11.sp)
                        Spacer(Modifier.weight(1f))
                        Text(
                            "Vaciar",
                            color = Accent,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable { controller.clearUpcoming() }.padding(6.dp)
                        )
                    }
                    upcoming.take(8).forEachIndexed { index, queued ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                controller.jumpToQueueItem(queued.uid)
                            }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${index + 1}", color = Accent, fontSize = 12.sp)
                            Spacer(Modifier.size(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(queued.track.name, color = Color.White, fontSize = 13.sp, maxLines = 1)
                                Text(queued.track.artists, color = Muted, fontSize = 11.sp, maxLines = 1)
                            }
                            Text(
                                "↑",
                                color = if (index > 0) Accent else Muted.copy(alpha = 0.35f),
                                fontSize = 17.sp,
                                modifier = Modifier.clickable(enabled = index > 0) {
                                    controller.moveUpcoming(index, index - 1)
                                }.padding(horizontal = 5.dp)
                            )
                            Text(
                                "↓",
                                color = if (index < upcoming.size - 1) Accent else Muted.copy(alpha = 0.35f),
                                fontSize = 17.sp,
                                modifier = Modifier.clickable(enabled = index < upcoming.size - 1) {
                                    controller.moveUpcoming(index, index + 1)
                                }.padding(horizontal = 5.dp)
                            )
                            Text(
                                "Quitar",
                                color = Muted,
                                fontSize = 10.sp,
                                modifier = Modifier.clickable { controller.removeQueued(queued.uid) }.padding(8.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    Text("SERVICIOS DISPONIBLES", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
    if (controller == null || controller.services.isEmpty()) {
        Text("Cargando catálogo de servicios…", color = Muted, fontSize = 13.sp)
    } else {
        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(controller.services, key = { it.slug }) { service ->
                Column(
                    modifier = Modifier.fillMaxWidth().background(SurfaceColor, RoundedCornerShape(14.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(service.name, color = Color.White, fontWeight = FontWeight.Medium)
                            Text(service.methods.joinToString(" · ") { it.name.lowercase() }, color = Muted, fontSize = 11.sp)
                        }
                        if (service.methods.contains(SignInMethod.ANONYMOUS)) {
                            Button(onClick = { controller.connectAnonymous(service.slug) }) { Text("Invitado") }
                        }
                    }
                    if (service.kind == "youtube" && service.methods.contains(SignInMethod.SECRET)) {
                        Button(onClick = { controller.connectYouTubeAccount() }, modifier = Modifier.fillMaxWidth()) {
                            Text("Vincular cuenta de Google")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YouTubeLoginPanel(controller: CoreController) {
    val loginUrl = controller.youtubeSignInUrl ?: return

    // Google sign-in needs the full available screen: the old fixed 390dp panel
    // was too short on phones and the keyboard covered the email field.
    Dialog(
        onDismissRequest = { controller.cancelYouTubeSignIn() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Background
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("VINCULAR YOUTUBE MUSIC", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text(controller.youtubeSignInMessage, color = Muted, fontSize = 12.sp)
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.loadsImagesAutomatically = true
                            isFocusable = true
                            isFocusableInTouchMode = true
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webChromeClient = WebChromeClient()
                            var submitted = false
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView, url: String) {
                                    super.onPageFinished(view, url)
                                    if (submitted) return
                                    CookieManager.getInstance().flush()
                                    val cookies = CookieManager.getInstance().getCookie("https://music.youtube.com").orEmpty()
                                    val signedIn = cookies.contains("SAPISID=") || cookies.contains("__Secure-3PAPISID=")
                                    if (signedIn) {
                                        submitted = true
                                        controller.submitYouTubeCookies(cookies)
                                    }
                                }
                            }
                            loadUrl(loginUrl)
                            requestFocus()
                        }
                    },
                    update = { }
                )
                if (controller.youtubeAccountChoices.isNotEmpty()) {
                    Text("Seleccione la cuenta o canal:", color = Color.White, fontWeight = FontWeight.SemiBold)
                    controller.youtubeAccountChoices.forEach { choice ->
                        Button(onClick = { controller.chooseYouTubeAccount(choice) }, modifier = Modifier.fillMaxWidth()) {
                            Text(choice.name + (choice.detail?.let { " · $it" } ?: ""))
                        }
                    }
                }
                Button(onClick = { controller.cancelYouTubeSignIn() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Cancelar")
                }
                Text("La contraseña se introduce en la página de Google. Sonora recibe la cookie de sesión necesaria y la guarda localmente; no la envía a un servidor de Sonora.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
            }
        }
    }
}

@Composable
private fun SearchScreen(controller: CoreController?, onOpenPlayer: () -> Unit) {
    var query by remember { androidx.compose.runtime.mutableStateOf("") }
    // Render an immutable snapshot: search callbacks can clear and refill the
    // SnapshotStateList while LazyColumn is still requesting visible items.
    val visibleResults = controller?.searchResults?.toList().orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("BUSCAR EN TUS SERVICIOS", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Canción, artista o álbum") })
        Button(onClick = { controller?.search(query) }, modifier = Modifier.fillMaxWidth()) { Text("Buscar música") }
        Text(controller?.searchMessage ?: "El motor se está iniciando…", color = Muted, fontSize = 12.sp)
        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(visibleResults, key = { "${it.provider}:${it.id}" }) { track ->
                Row(
                    modifier = Modifier.fillMaxWidth().background(SurfaceColor, RoundedCornerShape(14.dp))
                        .clickable(enabled = track.playable) { controller?.play(track); onOpenPlayer() }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AsyncImage(model = track.cover, contentDescription = "Portada", modifier = Modifier.size(58.dp).clip(RoundedCornerShape(8.dp)))
                    Column(Modifier.weight(1f)) {
                        Text(track.name, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 2)
                        Text(track.artists, color = Muted, fontSize = 12.sp, maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("▶", color = Accent, fontSize = 20.sp)
                        Text("Descargar", color = Muted, fontSize = 10.sp, modifier = Modifier.clickable { controller?.download(track) })
                    }
                }

            }
        }
        controller?.downloadMessage?.takeIf { it.isNotBlank() }?.let {
            Text(it, color = Accent, fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun LibraryScreen(controller: CoreController?, localController: LocalAudioController?, playlistController: LocalPlaylistController?) {
    var selectedProvider by remember(controller?.accounts?.firstOrNull()?.slug) {
        mutableStateOf(controller?.accounts?.firstOrNull()?.slug)
    }
    val context = LocalContext.current
    val audioPermission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    var hasAudioPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasAudioPermission = granted
        if (granted) localController?.scan()
        else localController?.message?.let { it.value = "El permiso de audio es necesario para mostrar los archivos locales." }
    }
    var playlistName by remember { mutableStateOf("") }
    var playlistMessage by remember { mutableStateOf("") }
    var exportPlaylist by remember { mutableStateOf<LocalPlaylist?>(null) }
    val importPlaylistLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && localController != null && playlistController != null) {
            playlistMessage = runCatching { playlistController.importM3u(uri, localController.tracks.toList()) }
                .getOrElse { "No se pudo importar la lista: ${it.message ?: "error"}" }
        }
    }
    val exportPlaylistLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        val selected = exportPlaylist
        if (uri != null && selected != null && playlistController != null) {
            playlistMessage = runCatching {
                playlistController.exportM3u(uri, selected)
                "Lista exportada: ${selected.name}"
            }.getOrElse { "No se pudo exportar: ${it.message ?: "error"}" }
        }
        exportPlaylist = null
    }
    LaunchedEffect(hasAudioPermission) {
        if (hasAudioPermission) localController?.scan()
    }
    LaunchedEffect(localController?.isPlaying?.value) {
        while (localController?.isPlaying?.value == true) {
            delay(500)
            localController?.refreshPosition()
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("MÚSICA DEL TELÉFONO", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Text(localController?.message?.value ?: "Biblioteca local no disponible.", color = Muted, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                if (hasAudioPermission) localController?.scan() else permissionLauncher.launch(audioPermission)
            }) { Text(if (hasAudioPermission) "Actualizar música" else "Permitir acceso") }
            if (hasAudioPermission) {
                Button(onClick = { localController?.previous() }) { Text("Anterior") }
                Button(onClick = { localController?.toggle() }) { Text(if (localController?.isPlaying?.value == true) "Pausar" else "Play/Pausa") }
                Button(onClick = { localController?.next() }) { Text("Siguiente") }
            }
        }
        localController?.let { local ->
            local.currentTrackState.value?.let { current ->
                Text("REPRODUCIENDO · ${current.title}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("${current.artist} · ${formatPlaybackTime(local.positionMs.value.toLong())} / ${formatPlaybackTime(local.durationMs.value.toLong())}", color = Muted, fontSize = 11.sp)
            }
        }
        if (hasAudioPermission && localController != null) {
            localController.tracks.take(100).forEach { track ->
                Row(
                    modifier = Modifier.fillMaxWidth().background(SurfaceColor, RoundedCornerShape(12.dp))
                        .clickable { localController.play(track) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(track.title, color = Color.White, fontSize = 13.sp, maxLines = 1)
                        Text("${track.artist} · ${track.album}", color = Muted, fontSize = 11.sp, maxLines = 1)
                    }
                    Text(if (localController.currentTrackState.value?.id == track.id && localController.isPlaying.value) "▶" else "Play", color = Accent, fontSize = 12.sp)
                }
            }
        }
        HorizontalDivider(color = Color(0xFF34423A))
        Text("PLAYLISTS LOCALES", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        OutlinedTextField(
            value = playlistName,
            onValueChange = { playlistName = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Nombre de la nueva playlist") },
            singleLine = true
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val tracks = localController?.tracks?.toList().orEmpty()
                    if (tracks.isEmpty()) playlistMessage = "Primero permita el acceso y cargue música local."
                    else {
                        playlistController?.create(playlistName, tracks)
                        playlistMessage = "Playlist creada con ${tracks.size} canciones."
                        playlistName = ""
                    }
                },
                enabled = playlistName.isNotBlank()
            ) { Text("Crear con toda la música") }
            Button(onClick = { importPlaylistLauncher.launch(arrayOf("*/*")) }) { Text("Importar M3U") }
        }
        if (playlistMessage.isNotBlank()) Text(playlistMessage, color = Muted, fontSize = 12.sp)
        playlistController?.playlists?.forEach { playlist ->
            Row(
                modifier = Modifier.fillMaxWidth().background(SurfaceColor, RoundedCornerShape(12.dp)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(playlist.name, color = Color.White, fontSize = 13.sp, maxLines = 1)
                    Text("${playlist.tracks.size} canciones", color = Muted, fontSize = 11.sp)
                }
                Button(onClick = {
                    exportPlaylist = playlist.copy(tracks = playlist.tracks.mapNotNull { saved -> localController?.tracks?.firstOrNull { it.id == saved.id } })
                    exportPlaylistLauncher.launch("${playlist.name}.m3u")
                }) { Text("Exportar") }
                Text("×", color = Muted, fontSize = 20.sp, modifier = Modifier.clickable {
                    playlistController?.delete(playlist.id)
                    playlistMessage = "Playlist eliminada."
                }.padding(horizontal = 8.dp))
            }
            playlist.tracks.take(3).forEach { saved ->
                val actual = localController?.tracks?.firstOrNull { it.id == saved.id }
                if (actual != null) {
                    Text(
                        "   ${actual.title} · ${actual.artist}",
                        color = Muted,
                        fontSize = 11.sp,
                        modifier = Modifier.fillMaxWidth().clickable { localController?.play(actual) }.padding(vertical = 4.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = Color(0xFF34423A))
        Text("CUENTAS CONECTADAS", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        if (controller == null || controller.accounts.isEmpty()) {
            Text("Todavía no hay cuentas conectadas. Puede probar servicios invitados desde Inicio.", color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
        } else {
            controller.accounts.forEach { account ->
                val chosen = selectedProvider == account.slug
                Row(
                    modifier = Modifier.fillMaxWidth().background(
                        if (chosen) Color(0xFF293A31) else SurfaceColor,
                        RoundedCornerShape(14.dp)
                    ).clickable {
                        selectedProvider = account.slug
                        controller.refreshDownloads(account.slug)
                    }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(account.service, color = Color.White, fontWeight = FontWeight.Medium)
                        Text(account.name, color = Muted, fontSize = 12.sp)
                    }
                    Text(if (chosen) "Seleccionada" else "Ver biblioteca", color = Accent, fontSize = 11.sp)
                }
            }
            selectedProvider?.let { provider ->
                HorizontalDivider(color = Color(0xFF34423A))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("DESCARGAS Y MODO SIN CONEXIÓN", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                    Button(onClick = { controller.refreshDownloads(provider) }) { Text("Actualizar") }
                }
                val underway = controller.downloadsUnderway
                if (controller.downloadsProvider == provider && underway?.active?.isNotEmpty() == true) {
                    Text("En proceso: ${underway.active.size} elementos", color = Color.White, fontSize = 13.sp)
                    Text("${underway.left?.songs ?: 0} canciones pendientes", color = Muted, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { controller.retryDownloads(provider) }) { Text("Reintentar") }
                        Button(onClick = { controller.cancelDownloads(provider) }) { Text("Cancelar") }
                    }
                }
                if (controller.downloadsProvider != provider) {
                    Text("Pulse Actualizar para consultar las descargas guardadas por este servicio.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                } else {
                    val saved = controller.downloads?.songs.orEmpty()
                    Text("${saved.size} canciones descargadas", color = Color.White, fontSize = 13.sp)
                    if (saved.isEmpty()) {
                        Text("Todavía no hay canciones descargadas para esta cuenta.", color = Muted, fontSize = 12.sp)
                    } else {
                        saved.forEach { track ->
                            Row(
                                modifier = Modifier.fillMaxWidth().background(SurfaceColor, RoundedCornerShape(12.dp)).padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(track.name, color = Color.White, fontSize = 13.sp, maxLines = 1)
                                    Text(track.artists, color = Muted, fontSize = 11.sp, maxLines = 1)
                                }
                                Button(onClick = { controller.play(track) }, enabled = track.playable) { Text("Play") }
                                Text("×", color = Muted, fontSize = 20.sp, modifier = Modifier.clickable {
                                    controller.removeDownloadedTrack(provider, track.id)
                                }.padding(horizontal = 8.dp))
                            }
                        }
                    }
                }
                Text("Las descargas sin conexión dependen de que el proveedor permita conservar esa pista. La disponibilidad puede cambiar según el servicio.", color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
    }
}

@Composable
private fun SettingsScreen(controller: CoreController?, overlayAlpha: Float, onOverlayAlpha: (Float) -> Unit, onEnableSpectrum: () -> Unit, spectrumStatus: String) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Card(colors = CardDefaults.cardColors(containerColor = SurfaceColor), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("APARIENCIA DEL REPRODUCTOR", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text("Transparencia del fondo · ${(overlayAlpha * 100).toInt()}%", color = Color.White, fontSize = 13.sp)
            Slider(value = overlayAlpha.coerceIn(0.01f, 1f), onValueChange = { onOverlayAlpha(it.coerceIn(0.01f, 1f)) }, valueRange = 0.01f..1f, steps = 98)
            Text("Ajuste continuo de 1 a 100 %. El fondo se actualiza al mover el control y la preferencia queda guardada en este teléfono.", color = Muted, fontSize = 11.sp)
            HorizontalDivider(color = Color(0xFF34423A))
            Text("VISUALIZADOR DE FRECUENCIAS", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(spectrumStatus, color = Muted, fontSize = 11.sp)
            Button(onClick = onEnableSpectrum, modifier = Modifier.fillMaxWidth()) { Text(if (spectrumStatus.startsWith("Espectro activo")) "DESACTIVAR ESPECTRO" else "ACTIVAR ESPECTRO DE AUDIO") }
            Text("Captura el sonido ambiente con el micrófono y calcula 48 bandas. No guarda ni transmite audio. Para que reaccione, reproduce música por el altavoz y concede el permiso de micrófono; con auriculares puede no captar el sonido.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
        }
    }
    Text("ESTADO DEL MOTOR", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
    Text(controller?.status ?: "No iniciado", color = Color.White, fontSize = 15.sp)
    Text("Sonora Core · Rust + UniFFI", color = Muted, fontSize = 12.sp)

    val equalizer = controller?.equalizer
    if (controller != null && equalizer != null) {
        var bass by remember(equalizer.bass) { mutableFloatStateOf(equalizer.bass.toFloat().coerceIn(-12f, 12f)) }
        var treble by remember(equalizer.treble) { mutableFloatStateOf(equalizer.treble.toFloat().coerceIn(-12f, 12f)) }
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceColor),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ECUALIZADOR", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                        Text(if (equalizer.on) "Activado" else "Desactivado", color = Muted, fontSize = 12.sp)
                    }
                    Button(onClick = { controller.setEqualizer(!equalizer.on) }) {
                        Text(if (equalizer.on) "Apagar" else "Encender")
                    }
                }
                Text("Graves · ${"%.1f".format(bass)} dB", color = Color.White, fontSize = 13.sp)
                Slider(
                    value = bass,
                    onValueChange = { bass = it },
                    valueRange = -12f..12f,
                    onValueChangeFinished = { controller.setTone(bass.toDouble(), treble.toDouble()) },
                    enabled = equalizer.on
                )
                Text("Agudos · ${"%.1f".format(treble)} dB", color = Color.White, fontSize = 13.sp)
                Slider(
                    value = treble,
                    onValueChange = { treble = it },
                    valueRange = -12f..12f,
                    onValueChangeFinished = { controller.setTone(bass.toDouble(), treble.toDouble()) },
                    enabled = equalizer.on
                )
                Text("Ajuste básico de graves y agudos. Los perfiles y las 10 bandas quedan para la siguiente etapa.", color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
    } else {
        Text("El ecualizador se habilitará cuando el motor termine de cargar.", color = Muted, fontSize = 12.sp)
    }

    if (controller != null && equalizer != null) {
        var bandGains by remember(equalizer.gains) {
            mutableStateOf(equalizer.gains.map { it.toFloat().coerceIn(-12f, 12f) })
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceColor),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("ECUALIZADOR GRÁFICO · 10 BANDAS", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text("Ajuste cada banda entre −12 y +12 dB. Los cambios se guardan en Sonora Core.", color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { controller.setEqualizerPreset(org.sonorahq.sonora.core.EqualizerPreset.FLAT) }) { Text("Plano") }
                    Button(onClick = { controller.setEqualizerPreset(org.sonorahq.sonora.core.EqualizerPreset.ROCK) }) { Text("Rock") }
                    Button(onClick = { controller.setEqualizerPreset(org.sonorahq.sonora.core.EqualizerPreset.POP) }) { Text("Pop") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { controller.setEqualizerPreset(org.sonorahq.sonora.core.EqualizerPreset.JAZZ) }) { Text("Jazz") }
                    Button(onClick = { controller.setEqualizerPreset(org.sonorahq.sonora.core.EqualizerPreset.BASS_BOOST) }) { Text("Graves+") }
                    Button(onClick = { controller.setEqualizerPreset(org.sonorahq.sonora.core.EqualizerPreset.VOCAL) }) { Text("Voz") }
                }
                val frequencies = listOf("31", "63", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
                frequencies.forEachIndexed { index, frequency ->
                    val gain = bandGains.getOrElse(index) { 0f }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(frequency, color = Muted, fontSize = 11.sp, modifier = Modifier.size(width = 34.dp, height = 20.dp))
                        Slider(
                            value = gain,
                            onValueChange = { value ->
                                bandGains = bandGains.toMutableList().also { it[index] = value }
                            },
                            onValueChangeFinished = { controller.setCurve(bandGains) },
                            valueRange = -12f..12f,
                            enabled = equalizer.on,
                            modifier = Modifier.weight(1f)
                        )
                        Text("${gain.toInt()} dB", color = Color.White, fontSize = 10.sp, modifier = Modifier.size(width = 38.dp, height = 20.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Limitador anti-saturación", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Switch(checked = equalizer.limiter, onCheckedChange = { controller.setLimiter(it) }, enabled = equalizer.on)
                }
            }
        }
    }

    val lyrics = controller?.lyricsPreferences
    if (controller != null && lyrics != null) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceColor),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("LETRAS Y KARAOKE", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Mostrar y buscar letras", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Switch(checked = lyrics.on, onCheckedChange = { controller.setLyricsEnabled(it) })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Resaltado karaoke por palabra", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Switch(checked = lyrics.karaoke, onCheckedChange = { controller.setKaraoke(it) }, enabled = lyrics.on)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Romanización", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Switch(checked = lyrics.romanized, onCheckedChange = { controller.setRomanizedLyrics(it) }, enabled = lyrics.on)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Preferir letras sincronizadas", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Switch(checked = lyrics.wordedFirst, onCheckedChange = { controller.setWordSyncedFirst(it) }, enabled = lyrics.on)
                }
                Text("Las letras, la sincronización y la romanización dependen de la fuente disponible para cada canción.", color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
    }

    Text("CUENTAS Y PRIVACIDAD", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
    Text("No es obligatorio vincular Google para abrir la aplicación. La búsqueda anónima depende de los servicios compatibles.", color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
    Text("Los datos de sesión y biblioteca se guardan en el almacenamiento privado de esta aplicación.", color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
    }
}

private fun formatPlaybackTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
