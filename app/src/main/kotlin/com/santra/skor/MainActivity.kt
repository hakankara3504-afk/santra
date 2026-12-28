package com.santra.skor

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.santra.skor.data.FavoriteRepository
import com.santra.skor.data.local.Settings
import com.santra.skor.data.local.SettingsStore
import com.santra.skor.notify.Notifier
import com.santra.skor.ui.OpenMatch
import com.santra.skor.ui.SantraRoot
import com.santra.skor.ui.theme.SantraTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RootViewModel @Inject constructor(private val store: SettingsStore) : ViewModel() {
    val settings: StateFlow<Settings?> = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val pending = MutableStateFlow<OpenMatch?>(null)
    fun exitDemo() { viewModelScope.launch { store.setDemo(false) } }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var favorites: FavoriteRepository
    @Inject lateinit var notifier: Notifier
    private val root: RootViewModel by viewModels()
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { root.settings.value == null }
        enableEdgeToEdge()
        preferHighRefreshRate()
        if (savedInstanceState == null) readIntent(intent)
        setContent {
            val settings by root.settings.collectAsStateWithLifecycle()
            val pending by root.pending.collectAsStateWithLifecycle()
            settings?.let { s ->
                SantraTheme(s.theme) { SantraRoot(s, pending, { root.pending.value = null }, root::exitDemo) }
            }
        }
        askWhenUseful()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent?) {
        val sport = intent?.getStringExtra(Notifier.EXTRA_SPORT) ?: return
        val id = intent.getStringExtra(Notifier.EXTRA_MATCH) ?: return
        // Kimlik adres parçasına girer; dışarıdan gelen değer yalnızca rakam olabilir.
        if (id.isNotEmpty() && id.all { it.isDigit() } && sport.all { it.isLetter() || it == '-' }) root.pending.value = OpenMatch(sport, id)
    }

    /** Bildirim izni ilk açılışta değil, bildirim gelecek ilk favori eklendiğinde istenir. */
    private fun askWhenUseful() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || notifier.allowed()) return
        lifecycleScope.launch {
            favorites.targets.first { it.isNotEmpty() }
            if (!notifier.allowed()) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** Aynı çözünürlükteki en yüksek yenileme hızını ister (Vivo X300'de 120 Hz). */
    private fun preferHighRefreshRate() {
        val screen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else @Suppress("DEPRECATION") windowManager.defaultDisplay
        val current = screen?.mode ?: return
        val best = screen.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
    }
}
