package lt.mredgariux.mediatos3.ui.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.DateFormat
import java.util.Date

@Composable
fun HomeScreen(viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val permissions = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants -> if (grants.values.any { it }) viewModel.scan() }
    var initialScanRequested by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!initialScanRequested) {
            initialScanRequested = true
            launcher.launch(permissions)
        }
    }
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Your backup", style = MaterialTheme.typography.headlineMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Photos", state.photos, Modifier.weight(1f)); StatCard("Videos", state.videos, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard("Uploaded", state.uploaded, Modifier.weight(1f)); StatCard("Pending", state.pending, Modifier.weight(1f)); StatCard("Failed", state.failed, Modifier.weight(1f))
        }
        Text(state.status, style = MaterialTheme.typography.titleMedium)
        state.currentItem?.let { Text(it, maxLines = 1) }
        if (state.total > 0) LinearProgressIndicator(progress = { state.completed.toFloat() / state.total }, modifier = Modifier.fillMaxWidth())
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        Text("Last successful backup: ${state.lastBackupEpochMs?.let { DateFormat.getDateTimeInstance().format(Date(it)) } ?: "Never"}")
        Text("Last recovery index: ${state.lastIndexEpochMs?.let { DateFormat.getDateTimeInstance().format(Date(it)) } ?: "Never"}")
        Button(onClick = viewModel::backupNow, enabled = !state.busy && state.canBackup, modifier = Modifier.fillMaxWidth()) { Text("Backup now") }
        OutlinedButton(onClick = { launcher.launch(permissions) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("Grant media access / rescan") }
        if (state.missingLocal > 0) Text("${state.missingLocal} backed-up item(s) are no longer on this device. Remote copies were not deleted.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable private fun StatCard(label: String, value: Int, modifier: Modifier) { ElevatedCard(modifier) { Column(Modifier.padding(12.dp)) { Text(value.toString(), style = MaterialTheme.typography.headlineSmall); Text(label, style = MaterialTheme.typography.labelMedium) } } }
