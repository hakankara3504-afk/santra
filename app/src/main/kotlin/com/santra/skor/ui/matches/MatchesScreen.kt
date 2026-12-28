package com.santra.skor.ui.matches

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.santra.domain.League
import com.santra.domain.LeagueOrganizer
import com.santra.domain.LeaguePref
import com.santra.domain.LeagueSection
import com.santra.domain.Match
import com.santra.domain.MatchBoard
import com.santra.domain.MatchFilter
import com.santra.domain.MatchList
import com.santra.domain.Sport
import com.santra.domain.TurkishText
import com.santra.skor.R
import com.santra.skor.data.FavoriteRepository
import com.santra.skor.data.Favorites
import com.santra.skor.data.LeagueRepository
import com.santra.skor.data.Refresher
import com.santra.skor.data.Resource
import com.santra.skor.data.ScoreRepository
import com.santra.skor.data.local.NoticeDao
import com.santra.skor.data.local.SettingsStore
import com.santra.skor.data.remote.AppError
import com.santra.skor.ui.common.ErrorMessage
import com.santra.skor.ui.common.LeagueHeader
import com.santra.skor.ui.common.Loading
import com.santra.skor.ui.common.MatchRow
import com.santra.skor.ui.common.Message
import com.santra.skor.ui.common.Pill
import com.santra.skor.ui.common.StaleBar
import com.santra.skor.ui.common.icon
import com.santra.skor.ui.theme.Santra
import com.santra.skor.ui.theme.SantraType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject

data class MatchesUi(
    val sport: Sport = Sport.FOOTBALL,
    val date: LocalDate = LocalDate.now(),
    val filter: MatchFilter = MatchFilter.ALL,
    val onlyMine: Boolean = false,
    val sections: List<LeagueSection> = emptyList(),
    val total: Int = 0,
    val liveCount: Int = 0,
    val list: Resource<MatchList> = Resource(),
    val favorites: Favorites = Favorites(),
    val today: LocalDate = LocalDate.now(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MatchesViewModel @Inject constructor(
    private val scores: ScoreRepository,
    private val leagues: LeagueRepository,
    private val favorites: FavoriteRepository,
    private val settings: SettingsStore,
    notices: NoticeDao,
) : ViewModel() {
    private val refresher = Refresher()
    private val date = MutableStateFlow(LocalDate.now())
    private val today = MutableStateFlow(LocalDate.now())
    private val filter = MutableStateFlow(MatchFilter.ALL)
    private val sport = settings.settings.map { it.sport }.distinctUntilChanged()

    private data class View(val filter: MatchFilter, val onlyMine: Boolean, val today: LocalDate)

    val ui: StateFlow<MatchesUi> = combine(sport, date) { s, d -> s to d }.flatMapLatest { (s, d) ->
        combine(
            scores.matches(s, d, refresher),
            leagues.prefs(s),
            combine(filter, settings.settings.map { it.onlyMine }.distinctUntilChanged(), today) { f, m, t -> View(f, m, t) },
            favorites.favorites,
        ) { list, prefs, view, favs ->
            val all = list.data?.matches.orEmpty()
            val hidden = prefs.filter { it.hidden }.mapTo(HashSet()) { it.league.id }
            val visible = all.filter { it.league.id !in hidden }
            MatchesUi(s, d, view.filter, view.onlyMine, MatchBoard.sections(all, prefs, view.filter, view.onlyMine), visible.size, visible.count { it.isLive }, list, favs, view.today)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MatchesUi())

    val liveCounts: StateFlow<Map<String, Int>> = scores.liveCounts(refresher).map { it.data?.counts.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val unseen: StateFlow<Int> = notices.unseen().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    init {
        viewModelScope.launch {
            combine(sport, settings.settings.map { it.space to it.serverUrl }.distinctUntilChanged()) { s, _ -> s }.collect { leagues.sync(it) }
        }
    }

    fun refresh() = refresher.refresh()
    fun pick(d: LocalDate) { date.value = d }
    fun pick(f: MatchFilter) { filter.value = f }
    fun pick(s: Sport) { viewModelScope.launch { settings.setSport(s) } }
    fun toggleMine() { viewModelScope.launch { settings.setOnlyMine(!settings.settings.first().onlyMine) } }
    fun useDemo() { viewModelScope.launch { settings.setDemo(true) } }
    fun starMatch(m: Match) { viewModelScope.launch { favorites.toggleMatch(m) } }
    fun starLeague(l: League, on: Boolean) {
        viewModelScope.launch {
            val sport = Sport.of(l.sport)
            leagues.sync(sport)
            leagues.edit(sport) { all ->
                val known = if (all.any { it.league.id == l.id }) all else all + LeaguePref(l)
                LeagueOrganizer.setFavorite(known, l.id, on)
            }
        }
    }

    /** Uygulama gece yarısını açık geçirdiyse "Bugün" kendiliğinden kayar. */
    fun onResume() {
        val now = LocalDate.now()
        if (now != today.value) {
            if (date.value == today.value) date.value = now
            today.value = now
        }
    }
}

interface MatchesActions {
    fun openMatch(m: Match)
    fun openLeague(l: League)
    fun openSearch()
    fun openNotifications()
    fun openLeagueEditor(s: Sport)
    fun openServerSetup()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchesScreen(actions: MatchesActions, vm: MatchesViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val counts by vm.liveCounts.collectAsStateWithLifecycle()
    val unseen by vm.unseen.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        vm.onResume()
        onPauseOrDispose { }
    }
    Column(Modifier.fillMaxSize().background(Santra.colors.background)) {
        Header(unseen, ui.sport, actions)
        SportStrip(ui.sport, counts, ui.liveCount.takeIf { ui.date == ui.today }, vm::pick)
        DateStrip(ui.date, ui.today, vm::pick)
        FilterStrip(ui, vm)
        StaleBar(ui.list.error.takeIf { ui.list.data != null }, ui.list.data?.stale == true, ui.list.savedAt)
        PullToRefreshBox(isRefreshing = ui.list.loading && ui.list.data != null, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
            MatchListBody(ui, vm, actions)
        }
    }
}

@Composable
private fun MatchListBody(ui: MatchesUi, vm: MatchesViewModel, actions: MatchesActions) {
    val state = rememberLazyListState()
    LaunchedEffect(ui.sport, ui.date, ui.filter) { state.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(bottom = 24.dp)) {
        val error = ui.list.error
        when {
            ui.list.firstLoad -> item { Loading() }
            ui.list.data == null && error == AppError.NO_SERVER -> item {
                Message(error.title, error.text, action = "Sunucu adresini gir", onAction = actions::openServerSetup, second = "Demo verisiyle gez", onSecond = vm::useDemo)
            }
            ui.list.data == null && error != null -> item { ErrorMessage(error, vm::refresh) }
            ui.sections.isEmpty() -> item { EmptyDay(ui, vm) }
            else -> ui.sections.forEach { section ->
                stickyHeader(key = "l${section.league.id}", contentType = "league") {
                    LeagueHeader(section.league, section.favorite, { actions.openLeague(section.league) }, { vm.starLeague(section.league, !section.favorite) })
                }
                itemsIndexed(section.matches, key = { _, m -> m.id }, contentType = { _, _ -> "match" }) { i, m ->
                    if (i > 0) Box(Modifier.fillMaxWidth().background(Santra.colors.surface).padding(start = 65.dp).height(1.dp).background(Santra.colors.line))
                    MatchRow(m, ui.favorites.hasMatch(m), { actions.openMatch(m) }, { vm.starMatch(m) })
                }
            }
        }
    }
}

@Composable
private fun EmptyDay(ui: MatchesUi, vm: MatchesViewModel) {
    when {
        ui.total == 0 -> Message("Bu gün maç yok", "${ui.sport.title} için ${TurkishText.relativeDay(ui.date, ui.today)} programında maç görünmüyor.")
        ui.onlyMine -> Message("Listendeki liglerde maç yok", "Listende olmayan liglerde ${ui.total} maç var.", action = "Tüm ligleri göster", onAction = vm::toggleMine)
        else -> Message(
            if (ui.filter == MatchFilter.LIVE) "Şu anda canlı maç yok" else "Bu filtrede maç yok", "Günün programında ${ui.total} maç var.",
            action = "Tümünü göster", onAction = { vm.pick(MatchFilter.ALL) },
        )
    }
}

@Composable
private fun Header(unseen: Int, sport: Sport, actions: MatchesActions) {
    val c = Santra.colors
    Row(
        Modifier.fillMaxWidth().background(c.surface).statusBarsPadding().height(56.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_mark), null, tint = c.live, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(9.dp))
        Text("Santra", style = SantraType.title, color = c.text, modifier = Modifier.weight(1f))
        IconButton(actions::openSearch) { Icon(Icons.Rounded.Search, "Ara", tint = c.text) }
        IconButton(actions::openNotifications) {
            BadgedBox(badge = { if (unseen > 0) Badge(containerColor = c.live, contentColor = c.onLive) { Text(if (unseen > 9) "9+" else "$unseen") } }) {
                Icon(Icons.Rounded.NotificationsNone, "Bildirimler", tint = c.text)
            }
        }
        IconButton({ actions.openLeagueEditor(sport) }) { Icon(Icons.Rounded.Tune, "Ligleri düzenle", tint = c.text) }
    }
}

@Composable
private fun SportStrip(selected: Sport, counts: Map<String, Int>, current: Int?, onPick: (Sport) -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(selected) { state.animateScrollToItem(maxOf(0, selected.ordinal - 1)) }
    LazyRow(
        Modifier.fillMaxWidth().background(Santra.colors.surface), state = state, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(Sport.entries, key = { it.key }) { s ->
            val live = if (s == selected && current != null) current else counts[s.key]
            Pill(s.title, s == selected, { onPick(s) }, icon = s.icon, badge = live)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateStrip(selected: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit) {
    val c = Santra.colors
    // Takvimden uzak bir gün seçilirse şerit o günün çevresini gösterir.
    val near = selected in today.minusDays(7)..today.plusDays(7)
    val center = if (near) today else selected
    val days = remember(center) { (-7L..7L).map { center.plusDays(it) } }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = 5)
    var calendar by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(selected, center) { state.animateScrollToItem(maxOf(0, days.indexOf(selected) - 2)) }
    Row(Modifier.fillMaxWidth().background(c.surface), verticalAlignment = Alignment.CenterVertically) {
        LazyRow(Modifier.weight(1f), state = state, contentPadding = PaddingValues(horizontal = 8.dp)) {
            items(days, key = { it.toEpochDay() }) { d ->
                val on = d == selected
                Column(
                    Modifier.width(64.dp).height(54.dp).clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = TurkishText.dayMonth(d)) { onPick(d) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text(if (d == today) "Bugün" else TurkishText.shortDay(d), style = SantraType.small, color = if (on) c.live else c.muted, textAlign = TextAlign.Center)
                    Text("${d.dayOfMonth}.${"%02d".format(d.monthValue)}", style = SantraType.number, color = if (on) c.live else c.text)
                    Box(Modifier.padding(top = 3.dp).size(20.dp, 2.dp).background(if (on) c.live else c.surface))
                }
            }
        }
        IconButton({ calendar = true }) { Icon(Icons.Rounded.CalendarMonth, "Takvimden tarih seç", tint = c.text) }
    }
    if (calendar) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = selected.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { calendar = false },
            confirmButton = {
                TextButton({
                    picker.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    calendar = false
                }) { Text("Seç") }
            },
            dismissButton = { TextButton({ calendar = false }) { Text("Vazgeç") } },
        ) { DatePicker(picker) }
    }
}

@Composable
private fun FilterStrip(ui: MatchesUi, vm: MatchesViewModel) {
    val c = Santra.colors
    LazyRow(
        Modifier.fillMaxWidth().background(c.background), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        items(MatchFilter.entries, key = { it.name }) { f ->
            FilterText(if (f == MatchFilter.LIVE && ui.liveCount > 0) "${f.title} (${ui.liveCount})" else f.title, ui.filter == f, f == MatchFilter.LIVE) { vm.pick(f) }
        }
        item(key = "mine") { FilterText("Yalnızca listem", ui.onlyMine, false, vm::toggleMine) }
    }
}

@Composable
private fun FilterText(text: String, on: Boolean, live: Boolean, onClick: () -> Unit) {
    val c = Santra.colors
    Box(
        Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = if (on) SantraType.bodyStrong else SantraType.body, color = if (on || (live && "(" in text)) c.live else c.muted)
    }
}
