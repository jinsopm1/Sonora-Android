package org.sonora.android

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage

@Composable
fun ImmersivePlayer(
    controller: CoreController,
    overlayAlpha: Float,
    spectrum: AudioSpectrumController,
    onOverlayAlpha: (Float) -> Unit,
    onToggleSpectrum: () -> Unit,
    isSaved: Boolean,
    onToggleSaved: () -> Unit,
    onClose: () -> Unit
) {
    val track = controller.playback?.track
    var scrubPosition by remember(track?.id) { mutableFloatStateOf(controller.positionMs.toFloat()) }
    var scrubbing by remember(track?.id) { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(false) }
    val duration = controller.durationMs.coerceAtLeast(1L)

    LaunchedEffect(controller.positionMs, scrubbing) {
        if (!scrubbing) scrubPosition = controller.positionMs.toFloat().coerceIn(0f, duration.toFloat())
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(Modifier.fillMaxSize().background(Color(0xFF0A0A0A))) {
            if (track != null) {
                AsyncImage(
                    model = controller.coverUrl ?: track.cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = (1f - overlayAlpha) * 0.12f), Color.Black.copy(alpha = (1f - overlayAlpha) * 0.22f), Color.Black.copy(alpha = (1f - overlayAlpha) * 0.34f))
                )
            ))
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Text("⌄", color = Color.White, fontSize = 30.sp) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("REPRODUCIENDO DESDE SONORA", color = Color.White.copy(alpha = 0.72f), fontSize = 9.sp, letterSpacing = 1.4.sp)
                        Text(track?.album ?: "Tu música", color = Color.White, fontSize = 12.sp, maxLines = 1)
                    }
                    IconButton(onClick = { showSettings = !showSettings }) { Text("⚙", color = Color.White, fontSize = 22.sp) }
                    IconButton(onClick = { showLyrics = !showLyrics }) {
                        Text(if (showLyrics) "♪" else "♫", color = Color.White, fontSize = 22.sp)
                    }
                }

                Spacer(Modifier.height(12.dp))
                if (track != null) {
                    AsyncImage(
                        model = controller.coverUrl ?: track.cover,
                        contentDescription = "Portada del álbum",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().weight(0.36f, fill = false).aspectRatio(1f).clip(RoundedCornerShape(20.dp))
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(track.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(track.artists, color = Color.White.copy(alpha = 0.72f), fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f)); IconButton(onClick = onToggleSaved) { Text(if (isSaved) "♥" else "♡", color = if (isSaved) Color(0xFFE56B75) else Color.White, fontSize = 28.sp) } }
                } else {
                    Text("No hay una canción reproduciéndose", color = Color.White, fontSize = 18.sp)
                }

                if (spectrum.levels.value.any { it > 0.05f }) {
                    SpectrumBars(spectrum.levels.value, Modifier.fillMaxWidth().height(62.dp).padding(top = 8.dp))
                } else {
                    Spacer(Modifier.height(12.dp))
                }

                if (showSettings) {
                    Column(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("CONFIGURACIÓN DEL REPRODUCTOR", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("Transparencia de la capa oscura · ${(overlayAlpha * 100).toInt()}%", color = Color.White, fontSize = 12.sp)
                        Slider(value = overlayAlpha.coerceIn(0.01f, 1f), onValueChange = { onOverlayAlpha(it.coerceIn(0.01f, 1f)) }, valueRange = 0.01f..1f, steps = 98)
                        Text("1 % · Imagen más oscura                 100 % · Imagen más clara", color = Color.White.copy(alpha = 0.68f), fontSize = 10.sp)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text("Ondas sonoras", color = Color.White, modifier = Modifier.weight(1f), fontSize = 12.sp); Button(onClick = onToggleSpectrum) { Text(if (spectrum.message.value.startsWith("Espectro activo")) "Apagar" else "Activar") } }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text("Aleatorio", color = Color.White, modifier = Modifier.weight(1f), fontSize = 12.sp); Switch(checked = controller.playback?.shuffle == true, onCheckedChange = { controller.setShuffle(it) }) }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text("Repetición", color = Color.White, modifier = Modifier.weight(1f), fontSize = 12.sp); Button(onClick = { val next = when (controller.playback?.repeat?.name) { "OFF" -> org.sonorahq.sonora.core.Repeat.ALL; "ALL" -> org.sonorahq.sonora.core.Repeat.ONE; else -> org.sonorahq.sonora.core.Repeat.OFF }; controller.setRepeat(next) }) { Text(when (controller.playback?.repeat?.name) { "ALL" -> "Lista"; "ONE" -> "Una canción"; else -> "Normal" }) } }
                    }
                }

                if (showLyrics) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("LETRA / KARAOKE", color = Color.White.copy(alpha = 0.72f), fontSize = 10.sp, letterSpacing = 1.3.sp)
                        Spacer(Modifier.weight(1f))
                        Text(controller.lyricsStatus, color = Color.White.copy(alpha = 0.65f), fontSize = 9.sp, maxLines = 1)
                    }
                    if (controller.lyricsLines.isNotEmpty()) {
                        val activeLine = controller.lyricsLines.indexOfLast { it.startMs.toLong() <= controller.positionMs }.coerceAtLeast(0)
                        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                        LaunchedEffect(activeLine) { listState.animateScrollToItem(activeLine) }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxWidth().weight(1f, fill = true).padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            itemsIndexed(controller.lyricsLines) { index, line ->
                                val activeWord = line.words.indexOfLast { it.startMs.toLong() <= controller.positionMs }
                                val lyric = buildAnnotatedString {
                                    if (line.words.isNotEmpty()) {
                                        line.words.forEachIndexed { wordIndex, word ->
                                            withStyle(SpanStyle(
                                                color = if (index == activeLine && wordIndex <= activeWord) Color(0xFFD9A323)
                                                    else if (index == activeLine) Color.White else Color.White.copy(alpha = 0.50f),
                                                fontWeight = if (index == activeLine) FontWeight.Bold else FontWeight.Medium
                                            )) { append(word.text) }
                                        }
                                    } else {
                                        withStyle(SpanStyle(color = if (index == activeLine) Color.White else Color.White.copy(alpha = 0.48f))) {
                                            append(line.text)
                                        }
                                    }
                                }
                                Text(
                                    lyric,
                                    fontSize = if (index == activeLine) 21.sp else 16.sp,
                                    lineHeight = if (index == activeLine) 28.sp else 22.sp,
                                    fontWeight = if (index == activeLine) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.fillMaxWidth().clickable { controller.seekTo(line.startMs.toLong()) }
                                )
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text(
                                controller.lyricsStatus.ifBlank { "No hay letras disponibles para esta canción." },
                                color = Color.White.copy(alpha = 0.78f), fontSize = 14.sp
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }

                Slider(
                    value = scrubPosition.coerceIn(0f, duration.toFloat()),
                    onValueChange = { scrubPosition = it; scrubbing = true },
                    onValueChangeFinished = { controller.seekTo(scrubPosition.toLong()); scrubbing = false },
                    valueRange = 0f..duration.toFloat(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth()) {
                    Text(formatImmersiveTime(if (scrubbing) scrubPosition.toLong() else controller.positionMs), color = Color.White, fontSize = 10.sp)
                    Spacer(Modifier.weight(1f))
                    Text(formatImmersiveTime(controller.durationMs), color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    val shuffleEnabled = controller.playback?.shuffle == true
                    IconButton(onClick = { controller.setShuffle(!shuffleEnabled) }) {
                        Text("🔀", color = if (shuffleEnabled) Color(0xFFD9A323) else Color.White.copy(alpha = 0.65f), fontSize = 21.sp)
                    }
                    val repeatMode = controller.playback?.repeat?.name ?: "OFF"
                    IconButton(onClick = {
                        val next = when (repeatMode) {
                            "OFF" -> org.sonorahq.sonora.core.Repeat.ALL
                            "ALL" -> org.sonorahq.sonora.core.Repeat.ONE
                            else -> org.sonorahq.sonora.core.Repeat.OFF
                        }
                        controller.setRepeat(next)
                    }) {
                        Text(
                            when (repeatMode) { "ALL" -> "🔁"; "ONE" -> "🔂"; else -> "↻" },
                            color = if (repeatMode == "OFF") Color.White.copy(alpha = 0.65f) else Color(0xFFD9A323),
                            fontSize = 22.sp
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { controller.previous() }) { Text("◀|", color = Color.White, fontSize = 20.sp) }
                    Button(onClick = { controller.togglePlay() }) {
                        Text(if (controller.playback?.status?.name == "PLAYING") "PAUSAR" else "REPRODUCIR")
                    }
                    IconButton(onClick = { controller.next() }) { Text("|▶", color = Color.White, fontSize = 20.sp) }
                }
            }
        }
    }
}

@Composable
private fun SpectrumBars(levels: List<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val gap = 3.dp.toPx()
        val barWidth = ((size.width - gap * (levels.size - 1)) / levels.size).coerceAtLeast(1f)
        levels.forEachIndexed { index, level ->
            val height = size.height * level.coerceIn(0.03f, 1f)
            val left = index * (barWidth + gap)
            drawRoundRect(
                color = Color(0xFFC9F5B8).copy(alpha = 0.55f + level.coerceIn(0f, 1f) * 0.45f),
                topLeft = androidx.compose.ui.geometry.Offset(left, (size.height - height) / 2f),
                size = androidx.compose.ui.geometry.Size(barWidth, height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
            )
        }
    }
}

private fun formatImmersiveTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds.coerceAtLeast(0L) / 1000L)
    return "%d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
