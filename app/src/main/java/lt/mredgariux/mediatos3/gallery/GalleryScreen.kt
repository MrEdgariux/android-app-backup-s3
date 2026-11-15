package lt.mredgariux.mediatos3.gallery

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import lt.mredgariux.mediatos3.domain.model.MediaType

@Composable
internal fun GalleryScreen(viewModel: GalleryViewModel = hiltViewModel()) {
    val items by viewModel.items.collectAsStateWithLifecycle(initialValue = null)
    val viewer by viewModel.viewer.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text("Backed-up media", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(vertical = 16.dp))
        notice?.let { Text(it, modifier = Modifier.padding(bottom = 12.dp)) }
        val current = items
        when {
            current == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            current.isEmpty() -> Text("No backed-up photos or videos in your index yet.")
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(120.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(current, key = { it.id }) { item ->
                    val thumbnail by produceState<android.graphics.Bitmap?>(null, item) {
                        value = viewModel.thumbnail(item)
                    }
                    Card(Modifier.clickable { viewModel.open(item) }) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                            thumbnail?.let {
                                Image(it.asImageBitmap(), contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            }
                            if (thumbnail == null || item.mediaType == MediaType.VIDEO) {
                                val video = item.mediaType == MediaType.VIDEO
                                Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 3.dp) {
                                    Icon(
                                        if (video) Icons.Default.PlayCircle else Icons.Default.Image,
                                        contentDescription = if (video) "Video" else "Photo",
                                        modifier = Modifier.padding(8.dp).size(32.dp)
                                    )
                                }
                            }
                        }
                        Text(item.filename, modifier = Modifier.padding(8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    viewer?.let { MediaViewer(it, viewModel) }
}

@Composable
private fun MediaViewer(state: GalleryViewer, viewModel: GalleryViewModel) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var playbackError by remember(state.source) { mutableStateOf(false) }
    val systemDelete = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        viewModel.systemDeleteResult(it.resultCode == Activity.RESULT_OK)
    }
    val legacyWritePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) viewModel.delete() else viewModel.deletePermissionDenied()
    }
    val restoreFile = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) it.data?.data?.let { uri -> viewModel.restore(uri) }
    }

    LaunchedEffect(state.systemDelete) {
        state.systemDelete?.let {
            viewModel.systemDeleteLaunched()
            systemDelete.launch(IntentSenderRequest.Builder(it).build())
        }
    }

    Dialog(onDismissRequest = viewModel::close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = viewModel::close, enabled = !state.busy) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close viewer")
                    }
                    Column(Modifier.weight(1f)) {
                        Text(state.item.filename, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        state.source?.let { Text(if (it.temporaryFile == null) "On this phone" else "From backup bucket", style = MaterialTheme.typography.bodySmall) }
                    }
                    Box {
                        IconButton(onClick = { menu = true }, enabled = !state.busy) {
                            Icon(Icons.Default.MoreVert, "Media actions")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Restore to phone") }, onClick = {
                                menu = false
                                if (Build.VERSION.SDK_INT >= 29 || state.source?.temporaryFile == null && state.source != null) {
                                    viewModel.restore()
                                } else {
                                    restoreFile.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                        addCategory(Intent.CATEGORY_OPENABLE)
                                        type = state.item.mimeType
                                        putExtra(Intent.EXTRA_TITLE, BackupGallery.safeFilename(state.item.filename))
                                    })
                                }
                            })
                            DropdownMenuItem(text = { Text("Delete permanently") }, onClick = {
                                menu = false
                                confirmDelete = true
                            })
                        }
                    }
                }
                state.message?.let { Text(it, modifier = Modifier.padding(8.dp)) }
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val source = state.source
                    val photo = state.photo
                    when {
                        photo != null -> Image(photo.asImageBitmap(), state.item.filename, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        source != null && !playbackError && !state.busy -> key(source.uri) {
                            AndroidView(
                                factory = { videoContext ->
                                    VideoView(videoContext).apply {
                                        setMediaController(MediaController(videoContext))
                                        setOnErrorListener { _, _, _ -> playbackError = true; true }
                                        setVideoURI(source.uri)
                                        setOnPreparedListener { start() }
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                                onReset = null,
                                onRelease = { it.stopPlayback() },
                                update = {}
                            )
                        }
                        playbackError -> Text("This video could not be played on this phone.")
                        state.message == null && !state.busy -> CircularProgressIndicator()
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete permanently?") },
            text = { Text("Delete ${state.item.filename} from this phone if present, and delete all versions of this backup from the bucket? This cannot be undone.") },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    if (Build.VERSION.SDK_INT <= 28 && ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) {
                        legacyWritePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    } else {
                        viewModel.delete()
                    }
                }) { Text("Delete both copies") }
            }
        )
    }
}
