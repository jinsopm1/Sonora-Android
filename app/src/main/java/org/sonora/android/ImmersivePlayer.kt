package org.sonora.android

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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

private val PlayerGold = Color(0xFFD9A323)
private val PlayerCream = Color(0xFFF3EBDD)
private val PlayerMuted = Color(0xFFB8B2A5)
private val PlayerPanel = Color(0xD9101010)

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
    val repeatMode = controller.playback?.repeat?.name ?: "OFF"
    val shuffleEnabled = controller.playback?.shuffle == true
    val playing = controller.playback?.status?.name == "PLAYING"

    LaunchedEffect(controller.positionMs, scrubbing) {
        if (!scrubbing) scrubPosition = controller.positionMs.toFloat().coerceIn(0f, duration.toFloat())
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF080909))) {
            if (track != null) {
                AsyncImage(
                    model = controller.coverUrl ?: track.cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xE6000000),
                            Color.Black.copy(alpha = 0.48f + (1f - overlayAlpha.coerceIn(0.01f, 1f)) * 0.42f),
                            Color(0xF0000000)
                        )
                    )
                )
            )
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Text("⌄", color = PlayerCream, fontSize = 30.sp) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("SONORA", color = PlayerGold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                        Text("REPRODUCIENDO AHORA", color = PlayerCream.copy(alpha = 0.72f), fontSize = 9.sp, letterSpacing = 1.5.sp)
                    }
                    IconButton(onClick = { showLyrics = !showLyrics }) {
                        Text(if (showLyrics) "♫" else "♪", color = PlayerCream, fontSize = 23.sp)
                    }
                    IconButton(onClick = { showSettings = !showSettings }) {
                        Text("⚙", color = PlayerCream, fontSize = 22.sp)
                    }
                }

                if (track == null) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text("No hay una canción reproduciéndose", color = PlayerCream)
                    }
                } else {
                    BoxWithConstraints(Modifier.fillMaxWidth().weight(if (showLyrics) 0.48f else 0.58f), contentAlignment = Alignment.Center) {
                        val artworkSize = (maxHeight * 0.94f).coerceAtMost(maxWidth * 0.82f).coerceAtMost(330.dp)
                        AsyncImage(
                            model = controller.coverUrl ?: track.cover,
                            contentDescription = "Portada de ${track.album}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(artworkSize).clip(RoundedCornerShape(22.dp))
                        )
                    }

                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(track.name, color = PlayerCream, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, lineHeight = 25.sp)
                            Text(track.artists, color = PlayerMuted, fontSize = 13.sp, maxLines = 1)
                        }
                        IconButton(onClick = onToggleSaved) {
                            Text(if (isSaved) "♥" else "♡", color = if (isSaved) PlayerGold else PlayerCream, fontSize = 30.sp)
                        }
                    }

                    if (showSettings) {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(PlayerPanel).padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("AJUSTES DEL REPRODUCTOR", color = PlayerGold, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                            Text("Transparencia · ${(overlayAlpha * 100).toInt()}%", color = PlayerCream, fontSize = 12.sp)
                            Slider(value = overlayAlpha.coerceIn(0.01f, 1f), onValueChange = { onOverlayAlpha(it.coerceIn(0.01f, 1f)) }, valueRange = 0.01f..1f, steps = 98)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Ondas sonoras", color = PlayerCream, modifier = Modifier.weight(1f), fontSize = 12.sp)
                                Switch(checked = spectrum.message.value.startsWith("Espectro activo"), onCheckedChange = { onToggleSpectrum() })
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Reproducción aleatoria", color = PlayerCream, modifier = Modifier.weight(1f), fontSize = 12.sp)
                                Switch(checked = shuffleEnabled, onCheckedChange = { controller.setShuffle(it) })
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Repetición", color = PlayerCream, modifier = Modifier.weight(1f), fontSize = 12.sp)
                                Text(when (repeatMode) { "ALL" -> "Lista"; "ONE" -> "Una canción"; else -> "Desactivada" }, color = PlayerGold, fontSize = 12.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                        controller.setRepeat(when (repeatMode) {
                                            "OFF" -> org.sonorahq.sonora.core.Repeat.ALL
                                            "ALL" -> org.sonorahq.sonora.core.Repeat.ONE
                                            else -> org.sonorahq.sonora.core.Repeat.OFF
                                        })
                                    }.padding(8.dp))
                            }
                        }
                    } else if (spectrum.levels.value.any { it > 0.05f }) {
                        SpectrumBars(spectrum.levels.value, Modifier.fillMaxWidth().height(34.dp).padding(top = 4.dp))
                    }

                    if (showLyrics) {
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("LETRA", color = PlayerGold, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                            Spacer(Modifier.weight(1f))
                            Text(controller.lyricsStatus, color = PlayerMuted, fontSize = 9.sp, maxLines = 1)
                        }
                        if (controller.lyricsLines.isNotEmpty()) {
                            val activeLine = controller.lyricsLines.indexOfLast { it.startMs.toLong() <= controller.positionMs }.coerceAtLeast(0)
                            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                            LaunchedEffect(activeLine) { listState.animateScrollToItem(activeLine) }
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxWidth().weight(0.52f).clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.22f)).padding(horizontal = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                itemsIndexed(controller.lyricsLines) { index, line ->
                                    val activeWord = line.words.indexOfLast { it.startMs.toLong() <= controller.positionMs }
                                    val lyric = buildAnnotatedString {
                                        if (line.words.isNotEmpty()) {
                                            line.words.forEachIndexed { wordIndex, word ->
                                                withStyle(SpanStyle(
                                                    color = if (index == activeLine && wordIndex <= activeWord) PlayerGold
                                                    else if (index == activeLine) PlayerCream else PlayerCream.copy(alpha = 0.48f),
                                                    fontWeight = if (index == activeLine) FontWeight.Bold else FontWeight.Medium
                                                )) { append(word.text) }
                                            }
                                        } else {
                                            withStyle(SpanStyle(color = if (index == activeLine) PlayerCream else PlayerCream.copy(alpha = 0.48f))) { append(line.text) }
                                        }
                                    }
                                    Text(lyric, fontSize = if (index == activeLine) 19.sp else 14.sp,
                                        lineHeight = if (index == activeLine) 25.sp else 19.sp,
                                        fontWeight = if (index == activeLine) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.fillMaxWidth().clickable { controller.seekTo(line.startMs.toLong()) })
                                }
                            }
                        } else {
                            Box(Modifier.fillMaxWidth().weight(0.52f), contentAlignment = Alignment.Center) {
                                Text(controller.lyricsStatus.ifBlank { "No hay letras disponibles para esta canción." }, color = PlayerMuted, fontSize = 13.sp)
                            }
                        }
                    } else {
                        Spacer(Modifier.weight(0.52f))
                    }

                    Slider(
                        value = scrubPosition.coerceIn(0f, duration.toFloat()),
                        onValueChange = { scrubPosition = it; scrubbing = true },
                        onValueChangeFinished = { controller.seekTo(scrubPosition.toLong()); scrubbing = false },
                        valueRange = 0f..duration.toFloat(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(formatImmersiveTime(if (scrubbing) scrubPosition.toLong() else controller.positionMs), color = PlayerMuted, fontSize = 10.sp)
                        Spacer(Modifier.weight(1f))
                        Text(formatImmersiveTime(controller.durationMs), color = PlayerMuted, fontSize = 10.sp)
                    }

                    Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        PlayerControl("⇄", "ALEATORIO", shuffleEnabled) { controller.setShuffle(!shuffleEnabled) }
                        PlayerControl(when (repeatMode) { "ALL" -> "↻"; "ONE" -> "↻¹"; else -> "↻" }, when (repeatMode) { "ALL" -> "REPETIR LISTA"; "ONE" -> "REPETIR UNA"; else -> "REPETIR" }, repeatMode != "OFF") {
                            controller.setRepeat(when (repeatMode) {
                                "OFF" -> org.sonorahq.sonora.core.Repeat.ALL
                                "ALL" -> org.sonorahq.sonora.core.Repeat.ONE
                                else -> org.sonorahq.sonora.core.Repeat.OFF
                            })
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { controller.previous() }) { Text("Ⅱ◀", color = PlayerCream, fontSize = 22.sp) }
                        Button(
                            onClick = { controller.togglePlay() },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = PlayerGold, contentColor = Color(0xFF101010)),
                            modifier = Modifier.size(68.dp)
                        ) { Text(if (playing) "Ⅱ" else "▶", fontSize = 24.sp, fontWeight = FontWeight.Bold) }
                        IconButton(onClick = { controller.next() }) { Text("▶Ⅱ", color = PlayerCream, fontSize = 22.sp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerControl(symbol: String, label: String, active: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 4.dp)) {
        Text(symbol, color = if (active) PlayerGold else PlayerCream.copy(alpha = 0.72f), fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
        Text(label, color = if (active) PlayerGold else PlayerMuted, fontSize = 8.sp, letterSpacing = 0.8.sp)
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
                color = PlayerGold.copy(alpha = 0.5f + level.coerceIn(0f, 1f) * 0.5f),
                topLeft = androidx.compose.ui.geometry.Offset(left, (size.height - height) / 2f),
                size = androidx.compose.ui.geometry.Size(barWidth, height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
            )
        }
    }
}

private fun formatImmersiveTime(milliseconds: Long): String {
    val totalSeconds = milliseconds.coerceAtLeast(0L) / 1000L
    return "%d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
