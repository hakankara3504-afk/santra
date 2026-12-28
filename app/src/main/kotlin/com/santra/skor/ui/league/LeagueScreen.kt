package com.santra.skor.ui.league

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.santra.domain.CountryNames
import com.santra.domain.League
import com.santra.domain.LeagueMatches
import com.santra.domain.LeagueOrganizer
import com.santra.domain.LeaguePref
import com.santra.domain.LeagueTeams
import com.santra.domain.Match
import com.santra.domain.Scorer
import com.santra.domain.Scorers
import com.santra.domain.Sport
import com.santra.domain.StandingRow
import com.santra.domain.Standings
import com.santra.domain.Team
import com.santra.domain.TurkishText
import com.santra.skor.data.FavoriteRepository
import com.santra.skor.data.Favorites
import com.santra.skor.data.LeagueRepository
import com.santra.skor.data.Refresher
import com.santra.skor.data.Resource
import com.santra.skor.data.ScoreRepository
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
import com.santra.skor.ui.theme.Santra
import com.santra.skor.ui.theme.SantraType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class LeagueViewModel @Inject constructor(
    handle: SavedStateHandle,
    scores: ScoreRepository,
    private val leagues: LeagueRepository,
    private val favorites: FavoriteRepository,
) : ViewModel() {
    val sport: Sport = Sport.of(handle["sport"])
    private val id: String = handle.get<String>("id").orEmpty()
    private val ref = League(sport.key, id, "")
    private val refresher = Refresher()

    private fun <T> Flow<Resource<T>>.keep(): StateFlow<Resource<T>> = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Resource())

    // Her sekme yalnızca açıkken toplanır.
    val matches: StateFlow<Resource<LeagueMatches>> = scores.leagueMatches(ref, refresher).keep()
    val standings: StateFlow<Resource<Standings>> = scores.standings(ref, refresher).keep()
    val scorers: StateFlow<Resource<Scorers>> = scores.scorers(ref, refresher).keep()
    val teams: StateFlow<Resource<LeagueTeams>> = scores.leagueTeams(ref, refresher).keep()

    val pref: StateFlow<LeaguePref?> = leagues.prefs(sport).map { all -> all.firstOrNull { it.league.id == id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val favoritesState: StateFlow<Favorites> = favorites.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Favorites())

    init { viewModelScope.launch { leagues.sync(sport) } }

    fun refresh() = refresher.refresh()
    fun starMatch(m: Match) { viewModelScope.launch { favorites.toggleMatch(m) } }
    fun starTeam(t: Team) { viewModelScope.launch { favorites.toggleTeam(sport, t) } }
    fun starLeague(on: Boolean) { viewModelScope.launch { leagues.edit(sport) { LeagueOrganizer.setFavorite(it, id, on) } } }
}

private enum class LeagueTab(val title: String) { FIXTURES("Fikstür"), STANDINGS("Puan durumu"), SCORERS("Gol krallığı"), TEAMS("Takımlar") }

@Composable
fun LeagueScreen(onBack: () -> Unit, openMatch: (Match) -> Unit, openTeam: (Sport, String) -> Unit, openPlayer: (Sport, String) -> Unit, vm: LeagueViewModel = hiltViewModel()) {
    val pref by vm.pref.collectAsStateWithLifecycle()
    val favorites by vm.favoritesState.collectAsStateWithLifecycle()
    val tabs = remember { LeagueTab.entries.filter {
        when (it) {
            LeagueTab.FIXTURES -> true
            LeagueTab.SCORERS -> vm.sport.hasScorers
            LeagueTab.STANDINGS, LeagueTab.TEAMS -> vm.sport.hasTables
        }
    } }
    var tab by rememberSaveable { mutableStateOf(LeagueTab.FIXTURES) }
    val league = pref?.league
    Column(Modifier.fillMaxSize().background(Santra.colors.background)) {
        ScreenBar(league?.name ?: "Lig", onBack, league?.let { listOfNotNull(CountryNames.turkish(it.country).ifBlank { null }, it.season?.let { s -> "Sezon $s" }).joinToString(" · ") }) {
            pref?.let { p -> StarButton(p.favorite, "Ligi", { vm.starLeague(!p.favorite) }) }
        }
        SantraTabs(
            tabs.map { if (vm.sport == Sport.TENNIS) when (it) { LeagueTab.STANDINGS -> "Dünya sıralaması"; LeagueTab.TEAMS -> "Oyuncular"; else -> it.title } else it.title },
            tabs.indexOf(tab), { tab = tabs[it] },
        )
        when (tab) {
            LeagueTab.FIXTURES -> Body(vm.matches, vm::refresh, { it.matches.isEmpty() }, "Fikstür yok", { it.stale }) { FixtureList(it.matches, favorites, vm, openMatch) }
            LeagueTab.STANDINGS -> Body(vm.standings, vm::refresh, { it.groups.all { g -> g.rows.isEmpty() } }, "Puan durumu yok") { StandingsTable(it, vm.sport) { id -> openTeam(vm.sport, id) } }
            LeagueTab.SCORERS -> Body(vm.scorers, vm::refresh, { it.scorers.isEmpty() }, "Gol krallığı yok") { s ->
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding())) {
                    itemsIndexed(s.scorers, key = { _, x -> x.id }) { i, x -> ScorerRow(i + 1, x) { openPlayer(vm.sport, x.id) } }
                }
            }
            LeagueTab.TEAMS -> Body(vm.teams, vm::refresh, { it.teams.isEmpty() }, if (vm.sport == Sport.TENNIS) "Oyuncu listesi yok" else "Takım listesi yok") { t ->
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding())) {
                    items(t.teams, key = { it.id }) { x -> TeamRow(x, null, favorites.hasTeam(vm.sport.key, x.id), vm.sport.teamWord, { openTeam(vm.sport, x.id) }, { vm.starTeam(x) }) }
                }
            }
        }
    }
}

@Composable
private fun <T> Body(flow: StateFlow<Resource<T>>, onRefresh: () -> Unit, empty: (T) -> Boolean, emptyTitle: String, stale: (T) -> Boolean = { false }, content: @Composable (T) -> Unit) {
    val state by flow.collectAsStateWithLifecycle()
    val data = state.data
    Column {
        if (data != null) StaleBar(state.error, stale(data), state.savedAt)
        when {
            data != null && !empty(data) -> PullToRefreshBox(state.loading, onRefresh, Modifier.fillMaxSize()) { content(data) }
            data != null -> Message(emptyTitle, "Sağlayıcı bu lig için henüz bilgi yayımlamadı.", action = "Yenile", onAction = onRefresh)
            state.error != null -> ErrorMessage(state.error!!, onRefresh)
            else -> Loading()
        }
    }
}

@Composable
private fun FixtureList(matches: List<Match>, favorites: Favorites, vm: LeagueViewModel, openMatch: (Match) -> Unit) {
    val zone = remember { ZoneId.systemDefault() }
    val today = LocalDate.now()
    val days = remember(matches) { matches.groupBy { TurkishText.date(it.startTs, zone) }.toSortedMap().toList() }
    // Liste ilk açılışta bugüne ya da sıradaki maç gününe konumlanır.
    val start = remember(days.size) {
        val target = days.indexOfFirst { it.first >= today }.let { if (it < 0) days.lastIndex else it }
        days.take(target.coerceAtLeast(0)).sumOf { it.second.size + 1 }
    }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = start)
    var placed by rememberSaveable { mutableIntStateOf(start) }
    LaunchedEffect(start) { if (placed != start) { placed = start; state.scrollToItem(start) } }
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(bottom = bottomPadding())) {
        days.forEach { (day, list) ->
            stickyHeader(key = day.toEpochDay()) { SectionTitle(TurkishText.relativeDay(day, today), Modifier.background(Santra.colors.background)) }
            items(list, key = { it.id }) { m -> MatchRow(m, favorites.hasMatch(m), { openMatch(m) }, { vm.starMatch(m) }) }
        }
    }
}

@Composable
private fun StandingsTable(s: Standings, sport: Sport, onTeam: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomPadding())) {
        s.groups.forEachIndexed { g, group ->
            if (group.name.isNotBlank() && (s.groups.size > 1 || sport == Sport.TENNIS)) item(key = "g$g") { SectionTitle(group.name) }
            if (sport != Sport.TENNIS) item(key = "h$g") { TableHeader(group.rows.any { it.points != null }) }
            items(group.rows, key = { "$g-${it.team.id}-${it.rank}" }) { StandingLine(it, group.rows.any { r -> r.points != null }) { onTeam(it.team.id) } }
        }
        val notes = s.groups.flatMap { it.rows }.mapNotNull { it.note }.distinct()
        if (notes.isNotEmpty()) item(key = "notes") {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                notes.forEach { Text("${noteMark(it)}  ${noteText(it)}", style = SantraType.small, color = Santra.colors.muted) }
            }
        }
    }
}

private fun noteText(raw: String): String = when {
    raw.contains("Champions League", true) -> "Şampiyonlar Ligi"
    raw.contains("Europa League", true) -> "Avrupa Ligi"
    raw.contains("Conference League", true) -> "Konferans Ligi"
    raw.contains("Relegation", true) -> "Küme düşme"
    raw.contains("Promotion", true) -> "Üst lige çıkma"
    raw.contains("Playoff", true) || raw.contains("Play-off", true) || raw.contains("Play Offs", true) -> "Play-off"
    else -> raw
} + if (raw.contains("Qualif", true)) " (ön eleme)" else ""

private fun noteMark(raw: String): String = if (raw.contains("Relegation", true)) "▼" else "▲"

@Composable
private fun TableHeader(points: Boolean) {
    val c = Santra.colors
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).background(c.surface).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("#", style = SantraType.small, color = c.muted, modifier = Modifier.width(38.dp))
        Text("Takım", style = SantraType.small, color = c.muted, modifier = Modifier.weight(1f))
        listOf("O", "G", "B", "M", "Av").forEach { Text(it, style = SantraType.small, color = c.muted, textAlign = TextAlign.Center, modifier = Modifier.width(if (it == "Av") 40.dp else 27.dp)) }
        if (points) Text("P", style = SantraType.small, color = c.muted, textAlign = TextAlign.End, modifier = Modifier.width(34.dp))
    }
}

@Composable
private fun StandingLine(r: StandingRow, points: Boolean, onClick: () -> Unit) {
    val c = Santra.colors
    val table = r.played != null
    Row(
        Modifier.fillMaxWidth().background(c.surface).clickable(onClick = onClick).heightIn(min = 50.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${r.rank}", style = SantraType.score, color = c.text, modifier = Modifier.width(24.dp))
        Text(r.note?.let(::noteMark).orEmpty(), style = SantraType.small, color = if (r.note?.contains("Relegation", true) == true) c.redCard else c.live, modifier = Modifier.width(14.dp))
        Row(Modifier.weight(1f).padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Crest(r.team.logo, r.team.name, 22.dp)
            Text(r.team.name, style = SantraType.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (table) {
            listOf(r.played, r.win, r.draw, r.lose).forEach { Text("${it ?: "-"}", style = SantraType.number, color = c.muted, textAlign = TextAlign.Center, modifier = Modifier.width(27.dp)) }
            val diff = if (r.scored != null && r.conceded != null) r.scored!! - r.conceded!! else null
            Text(diff?.let { if (it > 0) "+$it" else "$it" } ?: "-", style = SantraType.number, color = c.muted, textAlign = TextAlign.Center, modifier = Modifier.width(40.dp))
        }
        if (points) Text(r.points ?: "-", style = SantraType.score, color = c.text, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(if (table) 34.dp else 72.dp))
    }
}

@Composable
private fun ScorerRow(rank: Int, s: Scorer, onClick: () -> Unit) {
    val c = Santra.colors
    Row(
        Modifier.fillMaxWidth().background(c.surface).clickable(onClick = onClick).heightIn(min = 62.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("$rank", style = SantraType.score, color = c.muted, modifier = Modifier.width(24.dp))
        Crest(s.photo, s.name, 38.dp, round = true)
        Column(Modifier.weight(1f)) {
            Text(s.name, style = SantraType.bodyStrong, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${s.team.name} · ${s.played} maç · ${s.assists} asist · ${s.penalties} penaltı", style = SantraType.small, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("${s.goals}", style = SantraType.title, color = c.text)
    }
}

@Composable
fun TeamRow(t: Team, subtitle: String?, favorite: Boolean, word: String, onOpen: () -> Unit, onStar: (() -> Unit)?) {
    val c = Santra.colors
    Row(
        Modifier.fillMaxWidth().background(c.surface).clickable(onClick = onOpen).heightIn(min = 58.dp).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Crest(t.logo, t.name, 30.dp)
        Column(Modifier.weight(1f)) {
            Text(t.name, style = SantraType.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = SantraType.small, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onStar != null) StarButton(favorite, word, onStar)
    }
}
