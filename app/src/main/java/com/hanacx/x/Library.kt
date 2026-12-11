package com.hanacx.x

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

data class Track(val uri: String, val title: String, val folder: String)

private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "mka", "amr")

fun isAudioFile(name: String, mime: String?): Boolean =
    mime?.startsWith("audio/") == true && !mime.endsWith("mpegurl") && !mime.endsWith("x-scpls") ||
        name.substringAfterLast('.', "").lowercase() in AUDIO_EXTENSIONS

fun formatTime(ms: Long): String {
    val s = (ms.coerceAtLeast(0) / 1000)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

fun Track.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(uri)
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(Uri.parse(uri)).build())
    .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(folder).build())
    .build()

/** The folders the user picked. Persisted through Android's own URI permissions, so there is nothing else to get out of sync. */
object Library {
    fun addFolder(context: Context, tree: Uri) {
        context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    fun folders(context: Context): List<Uri> =
        context.contentResolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri }

    fun removeAll(context: Context) = folders(context).forEach {
        context.contentResolver.releasePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /** Blocking: call from a background dispatcher. */
    fun scan(context: Context): List<Track> {
        val out = LinkedHashMap<String, Track>()
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        for (tree in folders(context)) {
            val pending = ArrayDeque<Pair<String, String>>()
            val visited = HashSet<String>()
            try {
                val root = DocumentsContract.getTreeDocumentId(tree)
                pending.add(root to root.substringAfterLast(':').substringAfterLast('/'))
            } catch (e: Exception) {
                Log.w("Library", "bad folder $tree", e)
            }
            while (pending.isNotEmpty()) {
                val (dir, dirName) = pending.removeFirst()
                if (!visited.add(dir)) continue
                try {   // one unreadable subfolder must not hide the rest
                    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, dir)
                    context.contentResolver.query(children, columns, null, null, null)?.use { c ->
                        while (c.moveToNext()) {
                            val id = c.getString(0) ?: continue
                            val name = c.getString(1) ?: continue
                            val mime = c.getString(2)
                            if (mime == Document.MIME_TYPE_DIR) pending.add(id to name)
                            else if (isAudioFile(name, mime)) {
                                val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id).toString()
                                out[id] = Track(uri, name.substringBeforeLast('.'), dirName)
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w("Library", "skipped $dirName", e)
                }
            }
        }
        return out.values.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, Track::title))
    }
}
