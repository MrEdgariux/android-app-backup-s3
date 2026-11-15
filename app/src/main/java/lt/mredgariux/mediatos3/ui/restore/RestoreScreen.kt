package lt.mredgariux.mediatos3.ui.restore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun RestoreScreen(viewModel: RestoreViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val storage by viewModel.storage.collectAsStateWithLifecycle(initialValue = null)
    LaunchedEffect(storage, state.busy) {
        if (storage != null && !state.busy) viewModel.discover()
    }
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Restore backup index", style = MaterialTheme.typography.headlineMedium)
        Text("Choose a device namespace. The newest valid snapshot is used; corrupt snapshots automatically fall back to older history.")
        OutlinedButton(onClick = { viewModel.discover(forceRefresh = true) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("Refresh recovery indexes") }
        OutlinedButton(onClick = viewModel::rebuild, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("Rebuild index from bucket") }
        Text("Slower emergency fallback: lists only the app-owned media/ prefix when recovery snapshots are missing or unusable.", style = MaterialTheme.typography.bodySmall)
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            items(state.devices, key = { it.deviceId }) { device ->
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(device.friendlyName, style = MaterialTheme.typography.titleMedium)
                        Text(device.deviceId, style = MaterialTheme.typography.bodySmall)
                        device.latestSnapshotTime?.let { Text("Latest: $it", style = MaterialTheme.typography.bodySmall) }
                        Button(onClick = { viewModel.restore(device.deviceId) }, enabled = !state.busy) { Text("Restore this index") }
                    }
                }
            }
        }
    }
}
