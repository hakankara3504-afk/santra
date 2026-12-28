package com.santra.skor.ui.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.santra.domain.League
import com.santra.domain.LeagueOrganizer
import com.santra.domain.LeaguePref
import com.santra.domain.Match
import com.santra.domain.Sport
import com.santra.domain.Team
import com.santra.skor.data.FavoriteRepository
import com.santra.skor.data.Favorites
import com.santra.skor.data.LeagueRepository
import com.santra.skor.data.Refresher
import com.santra.skor.data.ScoreRepository
import com.santra.skor.data.remote.AppError
import com.santra.skor.ui.common.LeagueHeader
import com.santra.skor.ui.common.MatchRow
import com.santra.skor.ui.common.Message
import com.santra.skor.ui.common.SantraTabs
import com.santra.skor.ui.common.ScreenBar
import com.santra.skor.ui.common.SectionTitle
import com.santra.skor.ui.common.StaleBar
import com.santra.skor.ui.league.TeamRow
import com.santra.skor.ui.theme.Santra
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class FavoritesUi(
    val favorites: Favorites = Favorites(),
    val live: List<Match> = emptyList(),
    val upcoming: List<Match> = emptyList(),
    val finished: List<Match> = emptyList(),
    val loading: Boolean = false,
    val error: AppError? = null,
    val savedAt: Long = 0,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val scores: ScoreRepository,
    private val leagues: LeagueRepository,
    private val favorites: FavoriteRepository,
) : ViewModel() {
    private val refresher = Refresher()

    /** Yalnızca favorisi olan sporların bugünkü listesi çekilir. */
    private val today = favorites.favorites
        .map { f -> (f.teams.map { it.sport } + f.matches.map { it.match.sportType }).toSet() }
        .distinctUntilChanged()
        .flatMapLatest { sports ->
            if (sports.isEmpty()) flowOf(emptyList())
            else combine(sports.map { scores.matches(it, LocalDate.now(), refresher) }) { it.toList() }
        }

    val ui: StateFlow<FavoritesUi> = combine(favorites.favorites, today) { f, lists ->
        val fresh = lists.flatMap { it.data?.matches.orEmpty() }
        val freshKeys = fresh.mapTo(HashSet()) { it.sport to it.id }
        val all = fresh.filter { f.follows(it) } + f.matches.map { it.match }.filter { (it.sport to it.id) !in freshKeys }
        FavoritesUi(
            f, all.filter { it.isLive }.sortedBy { it.startTs }, all.filter { it.isUpcoming }.sortedBy { it.startTs },
            all.filter { !it.isLive && !it.isUpcoming }.sortedByDescending { it.startTs },
            lists.any { it.loading }, lists.firstNotNullOfOrNull { it.error }, lists.minOfOrNull { it.savedAt } ?: 0,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FavoritesUi())

    val favoriteLeagues: StateFlow<List<LeaguePref>> = leagues.favorites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        // Bugünün listesinde olmayan, başlamış ama sonucu kaydedilmemiş favori maçların son hâli alınır.
        viewModelScope.launch {
            val now = System.currentTimeMillis() / 1000
            favorites.favorites.first().matches.map { it.match }
                .filter { (it.isLive || it.isUpcoming) && it.startTs < now }.take(10)
                .forEach { m -> scores.matchOnce(m.sportType, m.id)?.let { favorites.updateSnapshot(it.match) } }
        }
    }

    fun refresh() = refresher.refresh()
    fun starMatch(m: Match) { viewModelScope.launch { favorites.toggleMatch(m) } }
    fun starTeam(s: Sport, t: Team) { viewModelScope.launch { favorites.toggleTeam(s, t) } }
    fun removePlayer(s: Sport, id: String) { viewModelScope.launch { favorites.togglePlayer(s, id, "", null, null) } }
    fun removeLeague(l: League) { viewModelScope.launch { leagues.edit(Sport.of(l.sport)) { LeagueOrganizer.setFavorite(it, l.id, false) } } }
}

private enum class FavTab(val title: String) { MATCHES("Maçlar"), TEAMS("Takımlar"), LEAGUES("Ligler"), PLAYERS("Oyuncular") }

@Composable
fun FavoritesScreen(
    openMatch: (Match) -> Unit, openTeam: (Sport, String) -> Unit, openLeague: (League) -> Unit, openPlayer: (Sport, String) -> Unit, openSearch: () -> Unit,
    vm: FavoritesViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val leagues by vm.favoriteLeagues.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(FavTab.MATCHES) }
    Column(Modifier.fillMaxSize().background(Santra.colors.background)) {
        ScreenBar("Favoriler", null)
        SantraTabs(FavTab.entries.map { it.title }, tab.ordinal, { tab = FavTab.entries[it] })
        if (tab == FavTab.MATCHES) StaleBar(ui.error, false, ui.savedAt)
        PullToRefreshBox(tab == FavTab.MATCHES && ui.loading && ui.savedAt > 0, vm::refresh, Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                when (tab) {
                    FavTab.MATCHES -> {
                        if (ui.live.isEmpty() && ui.upcoming.isEmpty() && ui.finished.isEmpty()) item {
                            if (ui.favorites.teams.isEmpty()) Message("Henüz favori maçın yok", "Bir takımı favorilere ekle, maçları burada toplansın. Tek bir maçı da yıldızıyla ekleyebilirsin.", action = "Takım ara", onAction = openSearch)
                            else Message("Bugün favori maçın yok", "Favori takımlarının maç günü maçları burada görünür.")
                        }
                        group("Canlı", ui.live, ui.favorites, vm, openMatch)
                        group("Başlayacak", ui.upcoming, ui.favorites, vm, openMatch)
                        group("Bitenler", ui.finished, ui.favorites, vm, openMatch)
                    }
                    FavTab.TEAMS -> {
                        if (ui.favorites.teams.isEmpty()) item { Message("Favori takım yok", "Takım sayfasındaki yıldıza dokunarak ekleyebilirsin.", action = "Takım ara", onAction = openSearch) }
                        items(ui.favorites.teams, key = { "${it.sport.key}-${it.team.id}" }) { t ->
                            TeamRow(t.team, t.sport.title, true, t.sport.teamWord, { openTeam(t.sport, t.team.id) }, { vm.starTeam(t.sport, t.team) })
                        }
                    }
                    FavTab.LEAGUES -> {
                        if (leagues.isEmpty()) item { Message("Favori lig yok", "Lig başlığındaki yıldıza dokununca lig burada görünür.") }
                        items(leagues, key = { "${it.league.sport}-${it.league.id}" }) { p -> LeagueHeader(p.league, true, { openLeague(p.league) }, { vm.removeLeague(p.league) }) }
                    }
                    FavTab.PLAYERS -> {
                        if (ui.favorites.players.isEmpty()) item { Message("Favori oyuncu yok", "Oyuncu sayfasındaki yıldıza dokunarak ekleyebilirsin.", action = "Oyuncu ara", onAction = openSearch) }
                        items(ui.favorites.players, key = { "${it.sport.key}-${it.id}" }) { p ->
                            TeamRow(Team(p.id, p.name, p.photo), p.team, true, "Oyuncuyu", { openPlayer(p.sport, p.id) }, { vm.removePlayer(p.sport, p.id) })
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.group(title: String, matches: List<Match>, f: Favorites, vm: FavoritesViewModel, open: (Match) -> Unit) {
    if (matches.isEmpty()) return
    item(key = title) { SectionTitle(title) }
    items(matches, key = { "${it.sport}-${it.id}" }) { m -> MatchRow(m, f.hasMatch(m), { open(m) }, { vm.starMatch(m) }) }
}
