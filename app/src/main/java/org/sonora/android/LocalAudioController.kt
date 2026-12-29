package org.sonora.android

import android.content.ContentUris
import android.content.Context
import android.media.MediaPlayer
import android.provider.MediaStore
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf

data class LocalAudioTrack(
    val id: Long,
    val uri: android.net.Uri,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long
)

/**
 * Android MediaStore-backed local music library.
 * This is deliberately separate from provider tracks: local files are not
 * falsely represented as Sonora-provider IDs.
 */
class LocalAudioController(context: Context) {
    private val app = context.applicationContext
    val tracks = mutableStateListOf<LocalAudioTrack>()
    val currentTrackState = mutableStateOf<LocalAudioTrack?>(null)
    val isPlaying = mutableStateOf(false)
    val positionMs = mutableStateOf(0)
    val durationMs = mutableStateOf(0)
    val message = mutableStateOf("Permita el acceso a audio para explorar la música del teléfono.")
    private var player: MediaPlayer? = null
    private var currentIndex = -1

    fun scan() {
        val found = mutableListOf<LocalAudioTrack>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        runCatching {
            app.contentResolver.query(
                collection, projection, selection, null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    found += LocalAudioTrack(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id),
                        title = cursor.getString(titleCol) ?: "Audio sin título",
                        artist = cursor.getString(artistCol)?.takeUnless { it == "<unknown>" } ?: "Artista desconocido",
                        album = cursor.getString(albumCol)?.takeUnless { it == "<unknown>" } ?: "Álbum desconocido",
                        durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                    )
                }
            }
        }.onFailure {
            message.value = "No se pudo leer la biblioteca: ${it.message ?: "error de almacenamiento"}"
            return
        }
        tracks.clear()
        tracks.addAll(found)
        message.value = if (found.isEmpty()) "No se encontraron archivos de música en este teléfono." else "${found.size} canciones locales encontradas."
    }

    fun play(track: LocalAudioTrack) {
        currentIndex = tracks.indexOfFirst { it.id == track.id }
        runCatching {
            player?.release()
            player = MediaPlayer().apply {
                setDataSource(app, track.uri)
                setOnPreparedListener {
                    it.start()
                    currentTrackState.value = track
                    this@LocalAudioController.isPlaying.value = true
                    this@LocalAudioController.durationMs.value = it.duration
                    this@LocalAudioController.positionMs.value = 0
                }
                setOnCompletionListener { next() }
                setOnErrorListener { _, what, extra ->
                    message.value = "No se pudo reproducir este archivo (audio $what/$extra)."
                    this@LocalAudioController.isPlaying.value = false
                    true
                }
                prepareAsync()
            }
            message.value = "Cargando: ${track.title}"
        }.onFailure {
            message.value = "No se pudo abrir el archivo: ${it.message ?: "formato no compatible"}"
            isPlaying.value = false
        }
    }

    fun toggle() {
        val active = player ?: return
        runCatching {
            if (active.isPlaying) {
                active.pause()
                isPlaying.value = false
            } else {
                active.start()
                isPlaying.value = true
            }
        }
    }

    fun seekTo(position: Int) {
        runCatching {
            player?.seekTo(position.coerceAtLeast(0))
            positionMs.value = position.coerceAtLeast(0)
        }
    }

    fun refreshPosition() {
        runCatching {
            player?.let {
                if (currentTrackState.value != null) {
                    positionMs.value = it.currentPosition
                    durationMs.value = it.duration
                    isPlaying.value = it.isPlaying
                }
            }
        }
    }

    fun next() {
        if (tracks.isEmpty()) return
        val nextIndex = if (currentIndex < 0) 0 else (currentIndex + 1) % tracks.size
        play(tracks[nextIndex])
    }

    fun previous() {
        if (tracks.isEmpty()) return
        val previousIndex = if (currentIndex <= 0) tracks.lastIndex else currentIndex - 1
        play(tracks[previousIndex])
    }

    fun release() {
        runCatching { player?.release() }
        player = null
        isPlaying.value = false
    }
}
