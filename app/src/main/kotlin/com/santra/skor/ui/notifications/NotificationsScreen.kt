package com.santra.skor.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.santra.domain.Sport
import com.santra.domain.TurkishText
import com.santra.skor.data.local.NoticeDao
import com.santra.skor.data.local.NoticeEntity
import com.santra.skor.ui.common.Message
import com.santra.skor.ui.common.ScreenBar
import com.santra.skor.ui.common.bottomPadding
import com.santra.skor.ui.theme.Santra
import com.santra.skor.ui.theme.SantraType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class NotificationsViewModel @Inject constructor(private val dao: NoticeDao, private val appScope: CoroutineScope) : ViewModel() {
    val notices: StateFlow<List<NoticeEntity>?> = dao.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Ekran kapanırken çağrılır; ViewModel ile birlikte iptal olmasın diye uygulama kapsamında çalışır. */
    fun markSeen() { appScope.launch { dao.markSeen() } }
    fun clear() { viewModelScope.launch { dao.clear() } }
}

@Composable
fun NotificationsScreen(onBack: () -> Unit, openSettings: () -> Unit, openMatch: (Sport, String) -> Unit, vm: NotificationsViewModel = hiltViewModel()) {
    val notices by vm.notices.collectAsStateWithLifecycle()
    val c = Santra.colors
    val zone = ZoneId.systemDefault()
    DisposableEffect(Unit) { onDispose { vm.markSeen() } }
    Column(Modifier.fillMaxSize().background(c.background)) {
        ScreenBar("Bildirimler", onBack) {
            if (!notices.isNullOrEmpty()) IconButton(vm::clear) { Icon(Icons.Rounded.DeleteSweep, "Tümünü sil", tint = c.text) }
            IconButton(openSettings) { Icon(Icons.Rounded.Settings, "Bildirim ayarları", tint = c.text) }
        }
        val list = notices ?: return@Column
        if (list.isEmpty()) {
            Message("Henüz bildirim yok", "Favori takımlarının ve maçlarının gol, kart ve sonuç bildirimleri burada birikir.", action = "Bildirim ayarları", onAction = openSettings)
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding())) {
            items(list, key = { it.id }) { n ->
                Row(
                    Modifier.fillMaxWidth().background(c.surface).clickable { openMatch(Sport.of(n.sport), n.matchId) }.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (n.seen) c.surface else c.live))
                    Column(Modifier.weight(1f)) {
                        Text(n.title, style = SantraType.bodyStrong, color = c.text)
                        if (n.body.isNotBlank()) Text(n.body, style = SantraType.small, color = c.muted)
                    }
                    val ts = n.at / 1000
                    val day = TurkishText.date(ts, zone)
                    Text(if (day == LocalDate.now()) TurkishText.time(ts, zone) else TurkishText.relativeDay(day, LocalDate.now()), style = SantraType.small, color = c.muted)
                }
            }
        }
    }
}
