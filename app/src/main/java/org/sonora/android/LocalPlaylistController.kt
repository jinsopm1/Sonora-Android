package org.sonora.android

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject

data class LocalPlaylist(
    val id: String,
    val name: String,
    val tracks: List<LocalAudioTrack>
)

/** Local playlists persisted on-device; M3U uses content URIs for same-device round trips. */
class LocalPlaylistController(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("sonora_local_playlists", Context.MODE_PRIVATE)
    val playlists = mutableStateListOf<LocalPlaylist>()

    init { load() }

    private fun load() {
        // Preferences are optional local data. A bad type or malformed JSON must
        // never prevent MainActivity from opening.
        val raw = runCatching { prefs.getString("items", "[]") ?: "[]" }.getOrDefault("[]")
        val loaded = runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    runCatching {
                        val item = array.optJSONObject(i) ?: return@runCatching
                        val tracks = mutableListOf<LocalAudioTrack>()
                        val ids = item.optJSONArray("tracks") ?: JSONArray()
                        for (j in 0 until ids.length()) {
                            val id = ids.optLong(j, -1L)
                            if (id >= 0) {
                                val uri = android.content.ContentUris.withAppendedId(
                                    android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id
                                )
                                tracks += LocalAudioTrack(id, uri, "", "", "", 0L)
                            }
                        }
                        add(LocalPlaylist(item.optString("id"), item.optString("name"), tracks))
                    }
                }
            }
        }.getOrDefault(emptyList())
        playlists.clear()
        playlists.addAll(loaded)
    }

    private fun persist() {
        val array = JSONArray()
        playlists.forEach { playlist ->
            val ids = JSONArray()
            playlist.tracks.forEach { ids.put(it.id) }
            array.put(JSONObject().put("id", playlist.id).put("name", playlist.name).put("tracks", ids))
        }
        prefs.edit().putString("items", array.toString()).apply()
    }

    fun create(name: String, tracks: List<LocalAudioTrack>) {
        val clean = name.trim()
        if (clean.isEmpty() || tracks.isEmpty()) return
        playlists.add(LocalPlaylist(java.util.UUID.randomUUID().toString(), clean, tracks.distinctBy { it.id }))
        persist()
    }

    fun addTrack(playlistId: String, track: LocalAudioTrack) {
        val index = playlists.indexOfFirst { it.id == playlistId }
        if (index < 0) return
        val old = playlists[index]
        if (old.tracks.any { it.id == track.id }) return
        playlists[index] = old.copy(tracks = old.tracks + track)
        persist()
    }

    fun delete(playlistId: String) {
        playlists.removeAll { it.id == playlistId }
        persist()
    }

    fun importM3u(uri: Uri, available: List<LocalAudioTrack>): String {
        val text = app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw IllegalStateException("No se pudo leer el archivo M3U.")
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val byUri = available.associateBy { it.uri.toString() }
        val byId = available.associateBy { it.id.toString() }
        val byTitle = available.groupBy { it.title.trim().lowercase() }
        val imported = lines.mapNotNull { line ->
            val parsed = Uri.parse(line)
            val tail = line.substringAfterLast('/').substringAfterLast('\\')
            byUri[line] ?: parsed.lastPathSegment?.let { byId[it] }
                ?: byTitle[tail.substringBeforeLast('.').trim().lowercase()]?.firstOrNull()
        }.distinctBy { it.id }.toList()
        val name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.ifBlank { "Lista importada" } ?: "Lista importada"
        if (imported.isEmpty()) return "No se encontraron canciones de esta lista en la biblioteca del teléfono."
        create(name, imported)
        return "Lista importada: $name (${imported.size} canciones)."
    }

    fun exportM3u(uri: Uri, playlist: LocalPlaylist) {
        app.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use { writer ->
            writer.appendLine("#EXTM3U")
            playlist.tracks.forEach { track ->
                writer.appendLine("#EXTINF:${track.durationMs / 1000},${track.artist} - ${track.title}")
                writer.appendLine(track.uri.toString())
            }
        } ?: throw IllegalStateException("No se pudo guardar el archivo M3U.")
    }
}
