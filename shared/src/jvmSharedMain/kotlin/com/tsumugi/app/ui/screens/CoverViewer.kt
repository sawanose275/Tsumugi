package com.tsumugi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import com.tsumugi.app.platform.LocalAppContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.tsumugi.app.data.local.CoverFiles
import com.tsumugi.app.platform.rememberPlatformImagePicker
import com.tsumugi.app.platform.rememberPlatformStorageAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun CoverViewer(id: String, title: String, original: String?, close: () -> Unit) {
    val s = com.tsumugi.app.ui.theme.LocalTsumugiStrings.current
    val palette = com.tsumugi.app.ui.theme.LocalTsumugiPalette.current
    val ctx = LocalAppContext.current
    val scope = rememberCoroutineScope()
    val custom = CoverFiles.custom(id)
    val url = custom ?: original
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    fun perform(success: String = "", action: suspend () -> Unit) {
        if (busy) return
        busy = true
        note = ""
        scope.launch {
            try {
                action()
                note = success
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { note = s.coverFailure }
            finally { busy = false }
        }
    }
    val pickImage = rememberPlatformImagePicker { path ->
        if (path != null) perform { CoverFiles.replacePath(ctx, id, path) }
    }
    fun save() {
        if (url != null) perform("${s.coverSaved} · Tsumugi/Capas") { CoverFiles.save(ctx, title, url) }
    }
    val saveWithPermission = rememberPlatformStorageAction { save() }
    Dialog(onDismissRequest = { if (!busy) close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(palette.bg).safeDrawingPadding().padding(horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = close, enabled = !busy) { Icon(Icons.Outlined.Close, s.close, tint = palette.label) }
                Text(title, Modifier.weight(1f), color = palette.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (custom != null) IconButton(onClick = { confirm = true }, enabled = !busy) {
                    Icon(Icons.Outlined.Restore, s.resetCover, tint = palette.label)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
                key(url) {
                    var zoom by remember { mutableFloatStateOf(1f) }
                    var pan by remember { mutableStateOf(Offset.Zero) }
                    var bounds by remember { mutableStateOf(IntSize.Zero) }
                    var error by remember { mutableStateOf(false) }
                    var loading by remember { mutableStateOf(!url.isNullOrBlank()) }
                    val state = rememberTransformableState { scale, delta, _ ->
                        zoom = (zoom * scale).coerceIn(1f, 5f)
                        val x = bounds.width * (zoom - 1) / 2
                        val y = bounds.height * (zoom - 1) / 2
                        pan = Offset((pan.x + delta.x).coerceIn(-x, x), (pan.y + delta.y).coerceIn(-y, y))
                    }
                    if (!url.isNullOrBlank()) {
                        AsyncImage(url, "Capa de $title",
                            modifier = Modifier.fillMaxSize().pointerInput(url) {
                                bounds = size
                                detectTapGestures(onDoubleTap = {
                                    zoom = if (zoom > 1f) 1f else 2.5f
                                    pan = Offset.Zero
                                })
                            }.transformable(state).graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = pan.x
                                translationY = pan.y
                            },
                            contentScale = ContentScale.Fit,
                            onSuccess = { loading = false; error = false },
                            onError = { loading = false; error = true })
                    }
                    if (error || url.isNullOrBlank()) Text(s.loadError, color = palette.labelSecondary)
                    if (busy || loading) CircularProgressIndicator(color = com.tsumugi.app.ui.theme.LocalTsumugiPalette.current.accentOnDark)
                }
            }
            if (note.isNotEmpty()) Text(note, Modifier.padding(8.dp), color = palette.label, style = com.tsumugi.app.ui.theme.TsumugiType.caption)
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(modifier = Modifier.weight(1f), enabled = !busy && !url.isNullOrBlank(), onClick = {
                    saveWithPermission()
                }, contentPadding = PaddingValues(10.dp)) {
                    Icon(Icons.Outlined.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.saveAction)
                }
                Button(modifier = Modifier.weight(1f), enabled = !busy, onClick = {
                    pickImage()
                }, contentPadding = PaddingValues(10.dp)) {
                    Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.changeCover)
                }
            }
        }
        if (confirm) AlertDialog(onDismissRequest = { confirm = false },
            title = { Text(s.resetCover) },
            text = { Text(s.originalKept) },
            confirmButton = { TextButton(onClick = {
                confirm = false
                perform { CoverFiles.replace(ctx, id, null) }
            }) { Text(s.restore) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(s.cancel) } })
    }
}
