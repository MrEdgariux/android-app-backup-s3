package lt.mredgariux.mediatos3.ui.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun HomeScreen(viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val permissions = if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO) else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants -> if (grants.values.any { it }) viewModel.scan() }
    LaunchedEffect(Unit) { launcher.launch(permissions) }
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Your backup", style = MaterialTheme.typography.headlineMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Photos", state.photos, Modifier.weight(1f)); StatCard("Videos", state.videos, Modifier.weight(1f))
        }
        Text(if (state.scanning) "Scanning MediaStore…" else "Ready", style = MaterialTheme.typography.titleMedium)
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        OutlinedButton(onClick = { launcher.launch(permissions) }, modifier = Modifier.fillMaxWidth()) { Text("Grant media access / rescan") }
        Text("Configure your S3-compatible bucket in Settings. Upload is introduced in the next implementation phase.", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable private fun StatCard(label: String, value: Int, modifier: Modifier) { ElevatedCard(modifier) { Column(Modifier.padding(12.dp)) { Text(value.toString(), style = MaterialTheme.typography.headlineSmall); Text(label, style = MaterialTheme.typography.labelMedium) } } }
