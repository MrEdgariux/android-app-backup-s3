package lt.mredgariux.mediatos3.ui.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun OnboardingScreen(viewModel: OnboardingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val permissions = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        viewModel.permissionResult(result.values.any { it })
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Set up Media to S3", style = MaterialTheme.typography.headlineMedium)
        Text("Step ${state.step + 1} of 3")
        when (state.step) {
            0 -> {
                Text("Allow access to photos and videos so the app can discover media through Android MediaStore.")
                Button(onClick = { permissionLauncher.launch(permissions) }, modifier = Modifier.fillMaxWidth()) { Text("Grant media access") }
                OutlinedButton(onClick = { viewModel.permissionResult(false) }, modifier = Modifier.fillMaxWidth()) { Text("Configure storage first") }
            }
            1 -> {
                Text("Connect a dedicated, least-privilege S3-compatible bucket.")
                OutlinedTextField(state.deviceName, viewModel::setDeviceName, label = { Text("Device name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state.endpoint, viewModel::setEndpoint, label = { Text("S3 endpoint") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state.region, viewModel::setRegion, label = { Text("Region") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state.bucket, viewModel::setBucket, label = { Text("Bucket") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state.accessKey, viewModel::setAccessKey, label = { Text("Access key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state.secretKey, viewModel::setSecretKey, label = { Text("Secret key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                Button(onClick = viewModel::testAndContinue, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("Test connection and continue") }
            }
            else -> {
                Text("Prior recovery indexes")
                state.devices.forEach { device ->
                    OutlinedButton(onClick = { viewModel.restore(device.deviceId) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("Restore ${device.friendlyName}") }
                }
                Button(onClick = viewModel::startFresh, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text(if (state.devices.isEmpty()) "Finish setup" else "Start as a new device") }
            }
        }
        if (state.busy) CircularProgressIndicator()
        state.message?.let { Text(it, color = if (state.success == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
        Text("Credentials are encrypted with Android Keystore and are never written to logs.", style = MaterialTheme.typography.bodySmall)
    }
}
