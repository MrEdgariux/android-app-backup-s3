package lt.mredgariux.mediatos3.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun SettingsScreen(onOpenRestore: () -> Unit = {}, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Storage settings", style = MaterialTheme.typography.headlineMedium)
        Text("Backblaze B2 and other S3-compatible providers are supported.")
        OutlinedTextField(state.deviceFriendlyName, viewModel::setDeviceFriendlyName, label = { Text("Device name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(state.endpoint, viewModel::setEndpoint, label = { Text("S3 endpoint") }, placeholder = { Text("https://s3.us-west-004.backblazeb2.com") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(state.region, viewModel::setRegion, label = { Text("Region") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(state.bucket, viewModel::setBucket, label = { Text("Bucket") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(state.accessKey, viewModel::setAccessKey, label = { Text("Access key (leave blank to keep saved)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(state.secretKey, viewModel::setSecretKey, label = { Text("Secret key (leave blank to keep saved)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
        state.result?.let { Text(it, color = if (state.success == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) }
        Button(viewModel::save, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("Save") }
        OutlinedButton(viewModel::testConnection, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { if (state.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Test connection") }
        HorizontalDivider()
        Text("Automatic backup", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Enable daily backup"); Switch(state.automaticBackup, viewModel::setAutomaticBackup) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Wi-Fi / unmetered only"); Switch(state.unmeteredOnly, viewModel::setUnmeteredOnly, enabled = state.automaticBackup) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Require charging"); Switch(state.chargingOnly, viewModel::setChargingOnly, enabled = state.automaticBackup) }
        Text("Save settings to apply updated scheduling constraints.", style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Text("Recovery tools", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(viewModel::publishIndex, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("Back up index now") }
        OutlinedButton(onOpenRestore, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("Restore index") }
        OutlinedButton(viewModel::rebuildIndex, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("Rebuild index from bucket") }
        Text("Keys are encrypted with an Android Keystore-backed master key and are never written to logs.", style = MaterialTheme.typography.bodySmall)
    }
}
