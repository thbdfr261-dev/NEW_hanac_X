package com.hanacx.x

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val Accent = Color(0xFFFF4D00)
private val Scheme = darkColorScheme(
    primary = Accent, onPrimary = Color.White, secondaryContainer = Color(0x33FF4D00),
    background = Color(0xFF08080A), surface = Color(0xFF101014), surfaceVariant = Color(0xFF18181E),
    onBackground = Color(0xFFF2F2F2), onSurface = Color(0xFFF2F2F2), onSurfaceVariant = Color(0xFF9A9AA5),
)

private data class Now(
    val id: String? = null, val title: String = "", val artist: String = "",
    val playing: Boolean = false, val position: Long = 0, val duration: Long = 0,
    val shuffle: Boolean = false, val repeat: Int = Player.REPEAT_MODE_OFF,
    val queue: List<Pair<String, String>> = emptyList(), val index: Int = 0, val error: String? = null,
)

private fun MediaController.snapshot() = Now(
    id = currentMediaItem?.mediaId,
    title = mediaMetadata.title?.toString().orEmpty(),
    artist = mediaMetadata.artist?.toString().orEmpty(),
    playing = playWhenReady && playbackState != Player.STATE_ENDED && playbackState != Player.STATE_IDLE,
    position = currentPosition, duration = duration.coerceAtLeast(0),
    shuffle = shuffleModeEnabled, repeat = repeatMode,
    queue = List(mediaItemCount) { getMediaItemAt(it).mediaMetadata.title.toString() to getMediaItemAt(it).mediaId },
    index = currentMediaItemIndex,
    error = playerError?.let { "${PlaybackException.getErrorCodeName(it.errorCode)}: ${it.message}" },
)

@Composable
fun HanacApp(controller: MediaController?) = MaterialTheme(colorScheme = Scheme) {
    val context = LocalContext.current
    var tracks by remember { mutableStateOf(emptyList<Track>()) }
    var scanning by remember { mutableStateOf(true) }
    var revision by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var now by remember { mutableStateOf(Now()) }

    LaunchedEffect(revision) {
        scanning = true
        tracks = withContext(Dispatchers.IO) { Library.scan(context.applicationContext) }
        scanning = false
    }
    LaunchedEffect(controller) {
        while (controller != null) { now = controller.snapshot(); delay(300) }
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) { Library.addFolder(context, tree); revision++ }
    }
    val shown = remember(tracks, query) {
        tracks.filter { it.title.contains(query, true) || it.folder.contains(query, true) }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("HANAC-X", Modifier.weight(1f), color = Accent, fontSize = 22.sp, fontWeight = FontWeight.Black)
                IconButton(onClick = { revision++ }) { Icon(Icons.Default.Refresh, "สแกนใหม่") }
                IconButton(onClick = { pickFolder.launch(null) }) { Icon(Icons.Default.CreateNewFolder, "เพิ่มโฟลเดอร์") }
                IconButton(onClick = { Library.removeAll(context); revision++ }) { Icon(Icons.Default.FolderOff, "ล้างโฟลเดอร์") }
            }
            TabRow(selectedTabIndex = tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text("คลังเพลง (${tracks.size})") })
                Tab(tab == 1, { tab = 1 }, text = { Text("คิว (${now.queue.size})") })
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (tab == 0) Column {
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(12.dp), singleLine = true,
                        placeholder = { Text("ค้นหาเพลง") }, leadingIcon = { Icon(Icons.Default.Search, null) })
                    when {
                        scanning -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        tracks.isEmpty() -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                            Text("ยังไม่มีเพลง", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = { pickFolder.launch(null) }, Modifier.padding(top = 12.dp)) { Text("เลือกโฟลเดอร์เพลง") }
                        }
                    }
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(shown, key = { it.uri }) { track ->
                            TrackRow(track.title, track.folder, track.uri == now.id,
                                onClick = {
                                    controller?.run {
                                        setMediaItems(shown.map { it.toMediaItem() }, shown.indexOf(track), 0L)
                                        prepare(); play()
                                    }
                                },
                                onAdd = { controller?.run { addMediaItem(track.toMediaItem()); if (mediaItemCount == 1) prepare() } })
                        }
                    }
                } else LazyColumn(Modifier.fillMaxSize()) {
                    items(now.queue.size) { i ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                TrackRow(now.queue[i].first, "", i == now.index,
                                    onClick = { controller?.run { seekTo(i, 0L); prepare(); play() } }, onAdd = null)
                            }
                            IconButton(onClick = { controller?.removeMediaItem(i) }) { Icon(Icons.Default.Close, "เอาออกจากคิว") }
                        }
                    }
                }
            }
            if (controller != null && now.id != null) PlayerBar(controller, now)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackRow(title: String, subtitle: String, active: Boolean, onClick: () -> Unit, onAdd: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onAdd).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (active) Accent else Color.Unspecified)
            if (subtitle.isNotEmpty()) Text(subtitle, maxLines = 1, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onAdd != null) IconButton(onClick = onAdd) { Icon(Icons.Default.PlaylistAdd, "เพิ่มเข้าคิว") }
    }
}

@Composable
private fun PlayerBar(player: MediaController, now: Now) {
    var drag by remember(now.id) { mutableStateOf<Float?>(null) }
    Column(Modifier.background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(now.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
        Text(now.error ?: now.artist, maxLines = 2, fontSize = 12.sp,
            color = if (now.error != null) Color(0xFFFF6B6B) else MaterialTheme.colorScheme.onSurfaceVariant)
        val max = now.duration.coerceAtLeast(1).toFloat()
        Slider(
            value = (drag ?: now.position.toFloat()).coerceIn(0f, max), valueRange = 0f..max, enabled = now.duration > 0,
            onValueChange = { drag = it },
            onValueChangeFinished = { drag?.let { player.seekTo(it.toLong()) }; drag = null },
        )
        Row {
            Text(formatTime(drag?.toLong() ?: now.position), fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text(formatTime(now.duration), fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            IconButton(onClick = { player.shuffleModeEnabled = !now.shuffle }) {
                Icon(Icons.Default.Shuffle, "สุ่ม", tint = if (now.shuffle) Accent else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { player.seekToPrevious() }) { Icon(Icons.Default.SkipPrevious, "ก่อนหน้า") }
            FilledIconButton(
                onClick = {
                    if (now.playing) player.pause() else {
                        if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
                        player.prepare(); player.play()
                    }
                },
                modifier = Modifier.size(56.dp),
            ) { Icon(if (now.playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (now.playing) "พัก" else "เล่น") }
            IconButton(onClick = { player.seekToNext() }) { Icon(Icons.Default.SkipNext, "ถัดไป") }
            IconButton(onClick = { player.repeatMode = (now.repeat + 2) % 3 }) {   // off -> all -> one -> off
                Icon(if (now.repeat == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat, "เล่นซ้ำ",
                    tint = if (now.repeat == Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.onSurfaceVariant else Accent)
            }
        }
    }
}
