package com.santra.skor.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.santra.domain.HeadToHead
import com.santra.domain.Match
import com.santra.domain.MatchDetail
import com.santra.domain.Sport
import com.santra.skor.data.FavoriteRepository
import com.santra.skor.data.Favorites
import com.santra.skor.data.Refresher
import com.santra.skor.data.Resource
import com.santra.skor.data.ScoreRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val scores: ScoreRepository,
    private val favorites: FavoriteRepository,
) : ViewModel() {
    val sport: Sport = Sport.of(handle["sport"])
    private val id: String = handle.get<String>("id").orEmpty()
    private val refresher = Refresher()

    val detail: StateFlow<Resource<MatchDetail>> = scores.match(sport, id, refresher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Resource())

    /** Yalnızca H2H sekmesi açılınca toplanır, gereksiz istek gitmez. */
    val headToHead: StateFlow<Resource<HeadToHead>> = detail.map { it.data?.match }.filterNotNull()
        .map { it.home.id to it.away.id }.distinctUntilChanged()
        .flatMapLatest { (home, away) -> scores.headToHead(sport, home, away, refresher) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Resource())

    val favoritesState: StateFlow<Favorites> = favorites.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Favorites())

    fun refresh() = refresher.refresh()
    fun star(m: Match) { viewModelScope.launch { favorites.toggleMatch(m) } }
}
