package com.santra.skor.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.santra.domain.CountryNames
import com.santra.domain.League
import com.santra.domain.SearchResult
import com.santra.domain.Sport
import com.santra.domain.Team
import com.santra.skor.data.FavoriteRepository
import com.santra.skor.data.Favorites
import com.santra.skor.data.ScoreRepository
import com.santra.skor.data.local.SettingsStore
import com.santra.skor.data.remote.AppError
import com.santra.skor.ui.common.ErrorMessage
import com.santra.skor.ui.common.LeagueHeader
import com.santra.skor.ui.common.Loading
import com.santra.skor.ui.common.Message
import com.santra.skor.ui.common.Pill
import com.santra.skor.ui.common.SectionTitle
import com.santra.skor.ui.common.bottomPadding
import com.santra.skor.ui.common.icon
import com.santra.skor.ui.league.TeamRow
import com.santra.skor.ui.theme.Santra
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface SearchState {
    data object Idle : SearchState
    data object Busy : SearchState
    data class Done(val query: String, val result: SearchResult) : SearchState
    data class Failed(val error: AppError) : SearchState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val scores: ScoreRepository,
    private val favorites: FavoriteRepository,
    settings: SettingsStore,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val attempt = MutableStateFlow(0)
    val sport = MutableStateFlow(Sport.FOOTBALL)

    val state: StateFlow<SearchState> = combine(query, sport, attempt) { q, s, _ -> q.trim() to s }.transformLatest { (q, s) ->
        if (q.length < 3) {
            emit(SearchState.Idle)
        } else {
            emit(SearchState.Busy)
            delay(450) // her harfte istek gitmesin
            emit(
                try {
                    SearchState.Done(q, scores.search(s, q))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    SearchState.Failed(AppError.of(e))
                },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchState.Idle)

    val favoritesState: StateFlow<Favorites> = favorites.favorites.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Favorites())

    init { viewModelScope.launch { sport.value = settings.settings.first().sport } }

    fun type(q: String) { query.value = q }
    fun retry() { attempt.value++ }
    fun star(t: Team) { viewModelScope.launch { favorites.toggleTeam(sport.value, t) } }
}

@Composable
fun SearchScreen(onBack: () -> Unit, openTeam: (Sport, String) -> Unit, openLeague: (League) -> Unit, openPlayer: (Sport, String) -> Unit, vm: SearchViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val sport by vm.sport.collectAsStateWithLifecycle()
    val favorites by vm.favoritesState.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { vm.type(text); if (text.isEmpty()) focus.requestFocus() }

    Column(Modifier.fillMaxSize().background(Santra.colors.background)) {
        Row(Modifier.fillMaxWidth().background(Santra.colors.surface).statusBarsPadding().padding(end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Geri", tint = Santra.colors.text) }
            OutlinedTextField(
                value = text, onValueChange = { text = it; vm.type(it) }, singleLine = true, shape = RoundedCornerShape(12.dp),
                placeholder = { Text("Takım, lig veya oyuncu ara") },
                trailingIcon = { if (text.isNotEmpty()) IconButton({ text = ""; vm.type("") }) { Icon(Icons.Rounded.Close, "Aramayı temizle") } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
        }
        LazyRow(Modifier.fillMaxWidth().background(Santra.colors.surface), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Sport.entries, key = { it.key }) { s -> Pill(s.title, s == sport, { vm.sport.value = s }, icon = s.icon) }
        }
        when (val s = state) {
            SearchState.Idle -> Message("${sport.title} içinde ara", "En az 3 harf yaz.")
            SearchState.Busy -> Loading()
            is SearchState.Failed -> ErrorMessage(s.error, vm::retry)
            is SearchState.Done -> {
                val r = s.result
                if (r.teams.isEmpty() && r.leagues.isEmpty() && r.players.isEmpty()) Message("“${s.query}” bulunamadı", "Yazımı kontrol et ya da başka bir spor dalı seç.")
                else LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(bottom = bottomPadding())) {
                    if (r.leagues.isNotEmpty()) item(key = "tl") { SectionTitle("Ligler") }
                    items(r.leagues, key = { "l${it.id}" }) { l -> LeagueHeader(l, false, { openLeague(l) }, null) }
                    if (r.teams.isNotEmpty()) item(key = "tt") { SectionTitle(if (sport == Sport.TENNIS) "Oyuncular" else "Takımlar") }
                    items(r.teams, key = { "t${it.id}" }) { t ->
                        TeamRow(t, t.country?.let(CountryNames::turkish), favorites.hasTeam(sport.key, t.id), sport.teamWord, { openTeam(sport, t.id) }, { vm.star(t) })
                    }
                    if (r.players.isNotEmpty()) item(key = "tp") { SectionTitle("Oyuncular") }
                    items(r.players, key = { "p${it.id}" }) { p ->
                        TeamRow(Team(p.id, p.name, p.photo), p.country?.let(CountryNames::turkish), false, "", { openPlayer(sport, p.id) }, null)
                    }
                }
            }
        }
    }
}
