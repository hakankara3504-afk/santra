package com.santra.skor.ui.profile

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
import android.provider.Settings.EXTRA_APP_PACKAGE
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.santra.domain.AlertType
import com.santra.domain.RefreshPolicy
import com.santra.domain.TurkishText
import com.santra.skor.BuildConfig
import com.santra.skor.data.ScoreRepository
import com.santra.skor.data.local.Settings
import com.santra.skor.data.local.SettingsStore
import com.santra.skor.data.local.ThemeMode
import com.santra.skor.notify.Notifier
import com.santra.skor.notify.firebaseReady
import com.santra.skor.ui.common.ScreenBar
import com.santra.skor.ui.common.SectionTitle
import com.santra.skor.ui.detail.InfoRow
import com.santra.skor.ui.entity.AlertSwitch
import com.santra.skor.ui.theme.Santra
import com.santra.skor.ui.theme.SantraType
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@OptIn(ExperimentalCoilApi::class)
@HiltViewModel
class ProfileViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: SettingsStore,
    private val scores: ScoreRepository,
    private val notifier: Notifier,
) : ViewModel() {
    val settings: StateFlow<Settings?> = store.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val cacheBytes = MutableStateFlow(0L)
    val allowed = MutableStateFlow(true)
    val push: Boolean = firebaseReady(context)

    fun onResume() {
        allowed.value = notifier.allowed()
        viewModelScope.launch { measure() }
    }

    private suspend fun measure() {
        cacheBytes.value = withContext(Dispatchers.IO) { scores.cacheSize() + (context.imageLoader.diskCache?.size ?: 0L) }
    }

    fun clearCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                scores.clearCache()
                context.imageLoader.diskCache?.clear()
            }
            context.imageLoader.memoryCache?.clear()
            measure()
        }
    }

    fun edit(block: suspend SettingsStore.() -> Unit) { viewModelScope.launch { store.block() } }

    fun saveServer(url: String, onResult: (Boolean) -> Unit) { viewModelScope.launch { onResult(store.setServerUrl(url)) } }
}

@Composable
fun ProfileScreen(openServer: Boolean = false, vm: ProfileViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val cache by vm.cacheBytes.collectAsStateWithLifecycle()
    val allowed by vm.allowed.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf(if (openServer) "server" else "") }
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.onResume()
        // İzin kalıcı reddedildiyse sistem penceresi açılmaz; ayar ekranına yönlendirilir.
        if (!granted) context.startActivity(Intent(ACTION_APP_NOTIFICATION_SETTINGS).putExtra(EXTRA_APP_PACKAGE, context.packageName))
    }
    LifecycleResumeEffect(Unit) {
        vm.onResume()
        onPauseOrDispose { }
    }
    Column(Modifier.fillMaxSize().background(Santra.colors.background)) {
        ScreenBar("Profil", null)
        val s = settings ?: return@Column
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            UserCard(s.userName) { dialog = "name" }

            SectionTitle("Görünüm")
            Block {
                Choice("Tema", s.theme.title) { dialog = "theme" }
                InfoRow("Dil", "Türkçe")
            }

            SectionTitle("Canlı skor")
            Block {
                Choice("Yenileme sıklığı", refreshTitle(s.refreshSeconds)) { dialog = "refresh" }
                Toggle("Veri tasarrufu", "Logoları indirmez, yenileme aralığını iki katına çıkarır.", s.dataSaver) { on -> vm.edit { setDataSaver(on) } }
            }

            SectionTitle("Bildirimler")
            Block {
                Toggle("Bildirimlere izin ver", "Favori takımların ve maçların için.", s.alertsOn) { on -> vm.edit { setAlertsOn(on) } }
                if (s.alertsOn && !allowed) {
                    Notice("Telefon bu uygulamanın bildirimlerini engelliyor.", "İzin ver") {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else context.startActivity(Intent(ACTION_APP_NOTIFICATION_SETTINGS).putExtra(EXTRA_APP_PACKAGE, context.packageName))
                    }
                }
                if (s.alertsOn && !vm.push) Notice("Bu sürümde Firebase kurulu değil. Bildirimler yalnızca uygulama açıkken gelir.", null) {}
                Column(Modifier.padding(horizontal = 16.dp)) {
                    AlertType.entries.forEach { t ->
                        AlertSwitch(t.title, t in s.alertTypes, s.alertsOn) { on -> vm.edit { setAlertTypes(if (on) s.alertTypes + t else s.alertTypes - t) } }
                    }
                }
                Text("Bir takıma özel ayar için takım sayfasındaki zile dokun.", style = SantraType.small, color = Santra.colors.muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
            }

            SectionTitle("Veri")
            Block {
                Choice("Veri sunucusu", s.serverUrl?.removePrefix("https://")?.trimEnd('/') ?: "Bağlı değil") { dialog = "server" }
                Toggle("Demo verisi", "Kurgu takımlar ve maçlar gösterir. Gerçek skor değildir.", s.demo) { on -> vm.edit { setDemo(on) } }
                Choice("Önbelleği temizle", "%.1f MB".format(TurkishText.locale, cache / 1_048_576.0)) { dialog = "cache" }
            }

            SectionTitle("Uygulama")
            Block {
                Choice("Hakkında", "Santra") { dialog = "about" }
                InfoRow("Sürüm", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            }
            Spacer(Modifier.height(32.dp))
        }
        val close = { dialog = "" }
        when (dialog) {
            "name" -> TextDialog("Adın", s.userName, "Yalnızca bu telefonda saklanır.", "Kaydet", close) { v, _ -> vm.edit { setUserName(v) }; close() }
            "theme" -> PickDialog("Tema", ThemeMode.entries, s.theme, { it.title }, close) { v -> vm.edit { setTheme(v) } }
            "refresh" -> PickDialog("Yenileme sıklığı", RefreshPolicy.OPTIONS, s.refreshSeconds, ::refreshTitle, close) { v -> vm.edit { setRefreshSeconds(v) } }
            "server" -> TextDialog("Veri sunucusu", s.serverUrl.orEmpty(), "Santra sunucunun https:// ile başlayan adresi.", "Bağlan", close, KeyboardType.Uri) { v, fail ->
                vm.saveServer(v) { ok -> if (ok) close() else fail("Geçerli bir https:// adresi yaz.") }
            }
            "cache" -> AlertDialog(
                onDismissRequest = close, title = { Text("Önbellek temizlensin mi?") },
                text = { Text("Kayıtlı maçlar ve logolar silinir, internet gelince yeniden indirilir. Favorilerin ve lig düzenin korunur.") },
                confirmButton = { TextButton({ vm.clearCache(); close() }) { Text("Temizle") } }, dismissButton = { TextButton(close) { Text("Vazgeç") } },
            )
            "about" -> AlertDialog(
                onDismissRequest = close, title = { Text("Santra ${BuildConfig.VERSION_NAME}") },
                text = {
                    Text(
                        "On bir spor dalında canlı skor takibi.\n\nSkorlar, kendi Santra sunucun üzerinden API-Sports ve API-Tennis'ten gelir. " +
                            "Takım ve lig logoları sahiplerine aittir.\n\nHesap açılmaz; ayarların ve favorilerin bu telefonda kalır.\n\nYazı tipi: Fira Sans (SIL Open Font License 1.1).",
                    )
                },
                confirmButton = { TextButton(close) { Text("Kapat") } },
            )
        }
    }
}

private fun refreshTitle(seconds: Int) = when (seconds) {
    RefreshPolicy.MANUAL -> "Yalnızca elle"
    60 -> "1 dakika"
    else -> "$seconds saniye"
}

@Composable
private fun UserCard(name: String, onEdit: () -> Unit) {
    val c = Santra.colors
    Row(
        Modifier.fillMaxWidth().background(c.surface).clickable(onClickLabel = "Adını değiştir", onClick = onEdit).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(c.raised), contentAlignment = Alignment.Center) {
            Text(name.firstOrNull()?.toString()?.uppercase(TurkishText.locale) ?: "S", style = SantraType.title, color = c.text)
        }
        Column {
            Text(name.ifBlank { "Adını ekle" }, style = SantraType.heading, color = c.text)
            Text("Hesap gerekmez, bilgilerin telefonda kalır", style = SantraType.small, color = c.muted)
        }
    }
}

@Composable
private fun Block(content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().background(Santra.colors.surface)) { content() }

@Composable
private fun Choice(title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(title, style = SantraType.body, color = Santra.colors.text)
        Text(value, style = SantraType.label, color = Santra.colors.muted, textAlign = TextAlign.End, maxLines = 2, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun Toggle(title: String, text: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        AlertSwitch(title, on, onChange = onChange)
        Text(text, style = SantraType.small, color = Santra.colors.muted, modifier = Modifier.padding(bottom = 8.dp, end = 64.dp))
    }
}

@Composable
private fun Notice(text: String, action: String?, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Santra.colors.raised).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text, style = SantraType.small, color = Santra.colors.text, modifier = Modifier.weight(1f))
        if (action != null) TextButton(onAction) { Text(action) }
    }
}

@Composable
private fun <T> PickDialog(title: String, options: List<T>, selected: T, label: (T) -> String, onClose: () -> Unit, onPick: (T) -> Unit) {
    AlertDialog(
        onDismissRequest = onClose, title = { Text(title) }, confirmButton = { TextButton(onClose) { Text("Kapat") } },
        text = {
            Column {
                options.forEach { o ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(o); onClose() }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = o == selected, onClick = null)
                        Text(label(o), style = SantraType.body, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
    )
}

@Composable
private fun TextDialog(title: String, initial: String, hint: String, action: String, onClose: () -> Unit, keyboard: KeyboardType = KeyboardType.Text, onSave: (String, (String) -> Unit) -> Unit) {
    var value by rememberSaveable { mutableStateOf(initial) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onClose, title = { Text(title) },
        confirmButton = { TextButton({ onSave(value) { error = it } }) { Text(action) } }, dismissButton = { TextButton(onClose) { Text("Vazgeç") } },
        text = {
            OutlinedTextField(
                value = value, onValueChange = { value = it; error = null }, singleLine = true, isError = error != null,
                supportingText = { Text(error ?: hint) }, keyboardOptions = KeyboardOptions(keyboardType = keyboard), modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}
