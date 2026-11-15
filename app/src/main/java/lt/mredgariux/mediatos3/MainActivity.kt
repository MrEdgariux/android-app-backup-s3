package lt.mredgariux.mediatos3

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import dagger.hilt.android.AndroidEntryPoint
import lt.mredgariux.mediatos3.ui.home.HomeScreen
import lt.mredgariux.mediatos3.gallery.GalleryScreen
import lt.mredgariux.mediatos3.ui.restore.RestoreScreen
import lt.mredgariux.mediatos3.ui.restore.RestoreViewModel
import lt.mredgariux.mediatos3.ui.settings.SettingsScreen
import lt.mredgariux.mediatos3.ui.theme.MediaToS3Theme
import lt.mredgariux.mediatos3.ui.AppRootViewModel
import lt.mredgariux.mediatos3.ui.onboarding.OnboardingScreen
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); enableEdgeToEdge()
        setContent { MediaToS3Theme { AppRoot() } }
    }
}

@Composable
private fun AppRoot(viewModel: AppRootViewModel = hiltViewModel()) {
    when (viewModel.onboardingComplete.collectAsState().value) {
        true -> AppNavigation()
        false -> OnboardingScreen()
        null -> Unit
    }
}

private data class Destination(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
fun AppNavigation(restoreViewModel: RestoreViewModel = hiltViewModel()) {
    val navController = rememberNavController()
    val destinations = listOf(
        Destination("home", "Home", Icons.Outlined.Home),
        Destination("gallery", "Gallery", Icons.Outlined.PhotoLibrary),
        Destination("settings", "Settings", Icons.Outlined.Settings),
        Destination("restore", "Restore", Icons.Outlined.CloudDownload)
    )
    val entry by navController.currentBackStackEntryAsState(); val current = entry?.destination?.route
    Scaffold(bottomBar = {
        NavigationBar { destinations.forEach { item -> NavigationBarItem(selected = current == item.route, onClick = { navController.navigate(item.route) { popUpTo(navController.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true } }, icon = { Icon(item.icon, item.label) }, label = { Text(item.label) }) } }
    }) { padding ->
        NavHost(navController, startDestination = "home", modifier = Modifier.padding(padding)) {
            composable("home") { HomeScreen() }
            composable("gallery") { GalleryScreen() }
            composable("settings") { SettingsScreen(onOpenRestore = { navController.navigate("restore") }) }
            composable("restore") { RestoreScreen(restoreViewModel) }
        }
    }
}
