package app.wadatefixer

import android.content.Intent
import androidx.core.net.toUri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.wadatefixer.ui.ApplyingScreen
import app.wadatefixer.ui.DoneScreen
import app.wadatefixer.ui.FailedScreen
import app.wadatefixer.ui.PermissionScreen
import app.wadatefixer.ui.PreviewScreen
import app.wadatefixer.ui.ScanningScreen
import java.time.ZoneId

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    viewModel.onResume(AndroidStorage.hasAllFilesAccess())
                }
                KeepScreenOn(state is UiState.Scanning || state is UiState.Applying)

                Scaffold(topBar = { TopAppBar(title = { Text("WhatsApp Date Fixer") }) }) { padding ->
                    val modifier = Modifier.padding(padding)
                    when (val s = state) {
                        UiState.NeedsPermission -> PermissionScreen(onGrant = ::openAllFilesAccessSettings, modifier = modifier)
                        is UiState.Scanning -> ScanningScreen(s, modifier)
                        is UiState.Preview -> PreviewScreen(
                            plan = s.plan,
                            zone = ZoneId.systemDefault(),
                            testRunSize = MainViewModel.TEST_RUN_SIZE,
                            onTestRun = viewModel::applyTest,
                            onApplyAll = viewModel::applyAll,
                            onRescan = viewModel::scan,
                            modifier = modifier,
                        )
                        is UiState.Applying -> ApplyingScreen(s, modifier)
                        is UiState.Done -> DoneScreen(s.run, s.wasTest, onRescan = viewModel::scan, modifier = modifier)
                        is UiState.Failed -> FailedScreen(s.message, onRetry = viewModel::scan, modifier = modifier)
                    }
                }
            }
        }
    }

    private fun openAllFilesAccessSettings() {
        val appSpecific = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, "package:$packageName".toUri())
        try {
            startActivity(appSpecific)
        } catch (e: android.content.ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    }
}

@Composable
private fun KeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(enabled) {
        view.keepScreenOn = enabled
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
private fun AppTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme = when {
        android.os.Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
