package com.santra.skor.ui.entity

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.santra.domain.AlertType
import com.santra.domain.CountryNames
import com.santra.domain.Match
import com.santra.domain.MatchText
import com.santra.domain.PlayerDetail
import com.santra.domain.PlayerSeason
import com.santra.domain.Sport
import com.santra.domain.Team
import com.santra.domain.TeamDetail
import com.santra.domain.TurkishText
import com.santra.skor.data.FavoriteRepository
import com.santra.skor.data.Favorites
import com.santra.skor.data.Refresher
import com.santra.skor.data.Resource
import com.santra.skor.data.ScoreRepository
import com.santra.skor.data.local.Settings
import com.santra.skor.data.local.SettingsStore
import com.santra.skor.ui.common.Crest
import com.santra.skor.ui.common.ErrorMessage
import com.santra.skor.ui.common.Loading
import com.santra.skor.ui.common.MatchRow
import com.santra.skor.ui.common.Message
import com.santra.skor.ui.common.SantraTabs
import com.santra.skor.ui.common.ScreenBar
import com.santra.skor.ui.common.SectionTitle
import com.santra.skor.ui.common.StaleBar
import com.santra.skor.ui.common.StarButton
import com.santra.skor.ui.common.bottomPadding
import com.santra.skor.ui.detail.InfoRow
import com.santra.skor.ui.league.TeamRow
import com.santra.skor.ui.theme.Santra
import com.santra.skor.ui.theme.SantraType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TeamViewModel @Inject constructor(
    handle: SavedStateHandle,
    scores: ScoreRepository,
    private val favorites: FavoriteRepository,
    settings: SettingsStore,
) : ViewModel() {
    val sport: Sport = Sport.of(handle["sport"])
    val id: String = handle.get<String>("id").orEmpty()
    private val refresher = Refresher()

    val team: StateFlow<Resource<TeamDetail>> = scores.team(sport, id, refresher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Resource())
    val favoritesState: StateFlow<Favorites> = favorites.favorites.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Favorites())
    val settings: StateFlow<Settings> = settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Settings())

    fun refresh() = refresher.refresh()
    fun star(t: Team) { viewModelScope.launch { favorites.toggleTeam(sport, t) } }
    fun starMatch(m: Match) { viewModelScope.launch { favorites.toggleMatch(m) } }
    fun alerts(types: Set<AlertType>?) { viewModelScope.launch { favorites.setAlerts(sport, id, types) } }
}

@Composable
fun TeamScreen(onBack: () -> Unit, openMatch: (Match) -> Unit, openPlayer: (Sport, String) -> Unit, vm: TeamViewModel = hiltViewModel()) {
    val state by vm.team.collectAsStateWithLifecycle()
    val favorites by vm.favoritesState.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    var editAlerts by rememberSaveable { mutableStateOf(false) }
    val d = state.data
    val mine = favorites.teams.firstOrNull { it.sport == vm.sport && it.team.id == vm.id }
    Column(Modifier.fillMaxSize().background(Santra.colors.background)) {
        ScreenBar(d?.team?.name ?: vm.sport.teamWord, onBack, d?.country?.let(CountryNames::turkish)) {
            if (mine != null) {
                val off = !settings.alertsOn || mine.alerts?.isEmpty() == true
                IconButton({ editAlerts = true }) {
                    Icon(if (off) Icons.Rounded.NotificationsOff else Icons.Rounded.NotificationsActive, "Takım bildirimleri", tint = if (off) Santra.colors.muted else Santra.colors.live)
                }
            }
            if (d != null) StarButton(mine != null, vm.sport.teamWord, { vm.star(d.team.copy(country = d.country)) })
        }
        if (d == null) {
            if (state.error != null) ErrorMessage(state.error!!, vm::refresh) else Loading()
            return@Column
        }
        Row(Modifier.fillMaxWidth().background(Santra.colors.surface).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Crest(d.team.logo, d.team.name, 60.dp, round = vm.sport == Sport.TENNIS)
            Column {
                Text(d.team.name, style = SantraType.title, color = Santra.colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val facts = listOfNotNull(d.founded?.let { "Kuruluş $it" }, d.venue)
                if (facts.isNotEmpty()) Text(facts.joinToString(" · "), style = SantraType.small, color = Santra.colors.muted)
            }
        }
        val tabs = if (d.squad.isEmpty()) listOf("Maçlar") else listOf("Maçlar", "Kadro")
        SantraTabs(tabs, tab.coerceAtMost(tabs.lastIndex), { tab = it })
        StaleBar(state.error, d.stale, state.savedAt)
        PullToRefreshBox(state.loading, vm::refresh, Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomPadding())) {
                if (tab == 0 || d.squad.isEmpty()) {
                    if (d.upcoming.isEmpty() && d.recent.isEmpty()) item { Message("Maç bilgisi yok", "Sağlayıcıda yakın tarihli maç bulunamadı.") }
                    if (d.upcoming.isNotEmpty()) item(key = "next") { SectionTitle("Sıradaki maçlar") }
                    items(d.upcoming, key = { "u${it.id}" }) { m -> MatchRow(m, favorites.hasMatch(m), { openMatch(m) }, { vm.starMatch(m) }, showDate = true) }
                    if (d.recent.isNotEmpty()) item(key = "last") { SectionTitle("Son maçlar") }
                    items(d.recent, key = { "r${it.id}" }) { m -> MatchRow(m, favorites.hasMatch(m), { openMatch(m) }, { vm.starMatch(m) }, showDate = true) }
                } else {
                    d.squad.groupBy { MatchText.position(it.position).ifBlank { "Diğer" } }.forEach { (position, players) ->
                        item(key = "p$position") { SectionTitle(position) }
                        items(players, key = { "s${it.id}" }) { p ->
                            TeamRow(Team(p.id, p.name, p.photo), listOfNotNull(p.number?.let { "No $it" }, p.age?.let { "$it yaş" }).joinToString(" · "), false, "", { openPlayer(vm.sport, p.id) }, null)
                        }
                    }
                }
            }
        }
    }
    if (editAlerts && mine != null) TeamAlerts(mine.team.name, mine.alerts, settings, vm::alerts) { editAlerts = false }
}

@Composable
private fun TeamAlerts(team: String, own: Set<AlertType>?, settings: Settings, onChange: (Set<AlertType>?) -> Unit, onClose: () -> Unit) {
    val current = own ?: settings.alertTypes
    AlertDialog(
        onDismissRequest = onClose, title = { Text("$team bildirimleri") },
        confirmButton = { TextButton(onClose) { Text("Tamam") } },
        dismissButton = { if (own != null) TextButton({ onChange(null) }) { Text("Genel ayara dön") } },
        text = {
            Column {
                Text(
                    if (!settings.alertsOn) "Bildirimler Profil ekranında kapalı. Seçimlerin açınca geçerli olur." else if (own == null) "Şu anda genel bildirim ayarı kullanılıyor." else "Bu takım için özel ayar kullanılıyor.",
                    style = SantraType.small, color = Santra.colors.muted, modifier = Modifier.padding(bottom = 8.dp),
                )
                AlertType.entries.forEach { t -> AlertSwitch(t.title, t in current) { on -> onChange(if (on) current + t else current - t) } }
            }
        },
    )
}

@Composable
fun AlertSwitch(title: String, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!on) }.heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = SantraType.body, color = if (enabled) Santra.colors.text else Santra.colors.muted, modifier = Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = onChange, enabled = enabled)
    }
}

@HiltViewModel
class PlayerViewModel @Inject constructor(
    handle: SavedStateHandle,
    scores: ScoreRepository,
    private val favorites: FavoriteRepository,
) : ViewModel() {
    val sport: Sport = Sport.of(handle["sport"])
    val id: String = handle.get<String>("id").orEmpty()
    private val refresher = Refresher()
    val player: StateFlow<Resource<PlayerDetail>> = scores.player(sport, id, refresher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Resource())
    val favoritesState: StateFlow<Favorites> = favorites.favorites.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Favorites())

    fun refresh() = refresher.refresh()
    fun star(p: PlayerDetail) { viewModelScope.launch { favorites.togglePlayer(sport, p.id, p.name, p.photo, p.seasons.firstOrNull()?.team?.name) } }
}

@Composable
fun PlayerScreen(onBack: () -> Unit, openTeam: (Sport, String) -> Unit, vm: PlayerViewModel = hiltViewModel()) {
    val state by vm.player.collectAsStateWithLifecycle()
    val favorites by vm.favoritesState.collectAsStateWithLifecycle()
    val p = state.data
    val starred = favorites.players.any { it.sport == vm.sport && it.id == vm.id }
    Column(Modifier.fillMaxSize().background(Santra.colors.background)) {
        ScreenBar(p?.name ?: "Oyuncu", onBack) { if (p != null) StarButton(starred, "Oyuncuyu", { vm.star(p) }) }
        if (p == null) {
            if (state.error != null) ErrorMessage(state.error!!, vm::refresh) else Loading()
            return@Column
        }
        StaleBar(state.error, p.stale, state.savedAt)
        PullToRefreshBox(state.loading, vm::refresh, Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomPadding())) {
                item {
                    Row(Modifier.fillMaxWidth().background(Santra.colors.surface).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Crest(p.photo, p.name, 72.dp, round = true)
                        Column {
                            Text(p.name, style = SantraType.title, color = Santra.colors.text)
                            Text(MatchText.position(p.position), style = SantraType.body, color = Santra.colors.muted)
                        }
                    }
                    Column(Modifier.background(Santra.colors.surface)) {
                        p.nationality?.let { InfoRow("Ülke", CountryNames.turkish(it)) }
                        p.age?.let { InfoRow("Yaş", "$it") }
                        p.height?.let { InfoRow("Boy", it) }
                        p.weight?.let { InfoRow("Kilo", it) }
                    }
                    SectionTitle("Sezon istatistikleri")
                    if (p.seasons.isEmpty()) Message("Sezon verisi yok", "Oyuncunun bu sezon kayıtlı maçı bulunamadı.")
                }
                items(p.seasons) { s -> SeasonRow(s) { openTeam(vm.sport, s.team.id) } }
            }
        }
    }
}

@Composable
private fun SeasonRow(s: PlayerSeason, onTeam: () -> Unit) {
    val c = Santra.colors
    Column(Modifier.fillMaxWidth().background(c.surface).clickable(onClick = onTeam).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Crest(s.team.logo, s.team.name, 26.dp)
            Column(Modifier.weight(1f)) {
                Text(s.league, style = SantraType.bodyStrong, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${s.team.name} · ${s.season}", style = SantraType.small, color = c.muted)
            }
        }
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Fact("Maç", "${s.played}"); Fact("Gol", "${s.goals}"); Fact("Asist", "${s.assists}")
            Fact("Sarı", "${s.yellow}"); Fact("Kırmızı", "${s.red}")
            Fact("Puan", s.rating?.let { "%.2f".format(TurkishText.locale, it) } ?: "-")
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Column(Modifier.width(50.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = SantraType.score, color = Santra.colors.text)
        Text(label, style = SantraType.small, color = Santra.colors.muted, textAlign = TextAlign.Center, maxLines = 1)
    }
}
