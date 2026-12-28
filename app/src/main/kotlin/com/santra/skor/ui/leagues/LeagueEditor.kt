package com.santra.skor.ui.leagues

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.santra.domain.CountryNames
import com.santra.domain.League
import com.santra.domain.LeagueOrganizer
import com.santra.domain.LeaguePref
import com.santra.domain.LeagueScope
import com.santra.domain.Sport
import com.santra.skor.data.LeagueRepository
import com.santra.skor.data.remote.AppError
import com.santra.skor.ui.common.Crest
import com.santra.skor.ui.common.ErrorMessage
import com.santra.skor.ui.common.Flag
import com.santra.skor.ui.common.Loading
import com.santra.skor.ui.common.Message
import com.santra.skor.ui.common.Pill
import com.santra.skor.ui.common.SantraTabs
import com.santra.skor.ui.common.ScreenBar
import com.santra.skor.ui.common.StarButton
import com.santra.skor.ui.common.bottomPadding
import com.santra.skor.ui.common.icon
import com.santra.skor.ui.theme.Santra
import com.santra.skor.ui.theme.SantraType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EditorUi(
    val sport: Sport = Sport.FOOTBALL,
    val scope: LeagueScope = LeagueScope.MINE,
    val country: String? = null,
    val query: String = "",
    val rows: List<LeaguePref> = emptyList(),
    val countries: List<String> = emptyList(),
    val empty: Boolean = true,
    val loading: Boolean = true,
    val error: AppError? = null,
) {
    /** Süzülmüş listede sıra değiştirmek yanıltıcı olur; sürükleme yalnızca tam listede açıktır. */
    val canDrag: Boolean get() = scope == LeagueScope.MINE && country == null && query.isBlank()
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LeagueEditorViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val leagues: LeagueRepository,
) : ViewModel() {
    private data class Query(val scope: LeagueScope = LeagueScope.MINE, val country: String? = null, val text: String = "")
    private data class Sync(val loading: Boolean = true, val error: AppError? = null)

    private val sport = MutableStateFlow(Sport.of(handle["sport"]))
    private val query = MutableStateFlow(Query())
    private val sync = MutableStateFlow(Sync())

    val ui: StateFlow<EditorUi> = sport.flatMapLatest { s ->
        combine(leagues.prefs(s), query, sync) { all, q, y ->
            EditorUi(s, q.scope, q.country, q.text, LeagueOrganizer.view(all, q.scope, q.country, q.text), LeagueOrganizer.countries(all), all.isEmpty(), y.loading, y.error)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EditorUi())

    private var syncJob: Job? = null

    init { load(false) }

    fun load(force: Boolean) {
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            sync.value = Sync()
            sync.value = Sync(false, leagues.sync(sport.value, force))
        }
    }

    fun pick(s: Sport) { sport.value = s; query.value = Query(scope = query.value.scope); load(false) }
    fun pick(s: LeagueScope) { query.value = query.value.copy(scope = s) }
    fun country(c: String?) { query.value = query.value.copy(country = c) }
    fun search(t: String) { query.value = query.value.copy(text = t) }

    private fun edit(f: (List<LeaguePref>) -> List<LeaguePref>) { viewModelScope.launch { leagues.edit(sport.value, f) } }
    fun add(id: String) = edit { LeagueOrganizer.add(it, id) }
    fun remove(id: String) = edit { LeagueOrganizer.remove(it, id) }
    fun favorite(id: String, on: Boolean) = edit { LeagueOrganizer.setFavorite(it, id, on) }
    fun hide(id: String, on: Boolean) = edit { LeagueOrganizer.setHidden(it, id, on) }
    fun move(from: Int, to: Int) = edit { LeagueOrganizer.move(it, from, to) }
    fun reset() = edit { LeagueOrganizer.reset(it) }
}

@Composable
fun LeagueEditorScreen(onBack: () -> Unit, onOpenLeague: (League) -> Unit, vm: LeagueEditorViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var pickCountry by rememberSaveable { mutableStateOf(false) }
    // Arama kutusu kendi durumunu tutar; akışın gecikmesi yazarken harf kaybettirmez.
    var text by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(ui.sport) { if (ui.query.isEmpty()) text = "" }

    Column(Modifier.fillMaxSize().background(Santra.colors.background)) {
        ScreenBar("Ligleri düzenle", onBack, "Değişiklikler otomatik kaydedilir") {
            TextButton({ confirmReset = true }) { Text("Sıfırla", color = Santra.colors.text) }
        }
        LazyRow(Modifier.fillMaxWidth().background(Santra.colors.surface), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Sport.entries, key = { it.key }) { s -> Pill(s.title, s == ui.sport, { text = ""; vm.pick(s) }, icon = s.icon) }
        }
        SantraTabs(LeagueScope.entries.map { it.title }, ui.scope.ordinal, { vm.pick(LeagueScope.entries[it]) })
        OutlinedTextField(
            value = text, onValueChange = { text = it; vm.search(it) }, singleLine = true, shape = RoundedCornerShape(12.dp),
            placeholder = { Text("Lig veya ülke ara") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (text.isNotEmpty()) IconButton({ text = ""; vm.search("") }) { Icon(Icons.Rounded.Close, "Aramayı temizle") } },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(ui.country?.let(CountryNames::turkish) ?: "Tüm ülkeler", ui.country != null, { pickCountry = true }, icon = Icons.Rounded.Public)
            if (ui.country != null) Pill("Filtreyi kaldır", false, { vm.country(null) })
        }
        EditorList(ui, vm, onOpenLeague)
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false }, title = { Text("Varsayılan sıralamaya dön") },
            text = { Text("${ui.sport.title} listesi ilk hâline döner, gizlediğin ligler yeniden görünür. Favori yıldızların korunur.") },
            confirmButton = { TextButton({ vm.reset(); confirmReset = false }) { Text("Sıfırla") } },
            dismissButton = { TextButton({ confirmReset = false }) { Text("Vazgeç") } },
        )
    }
    if (pickCountry) CountryDialog(ui.countries, ui.country, { vm.country(it); pickCountry = false }, { pickCountry = false })
}

@Composable
private fun CountryDialog(countries: List<String>, selected: String?, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Ülkeye göre filtrele") },
        confirmButton = { TextButton(onDismiss) { Text("Kapat") } },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                item { CountryRow("Tüm ülkeler", selected == null) { onPick(null) } }
                items(countries, key = { it }) { c -> CountryRow(CountryNames.turkish(c), selected == c) { onPick(c) } }
            }
        },
    )
}

@Composable
private fun CountryRow(name: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
        Text(name, style = if (on) SantraType.bodyStrong else SantraType.body, color = if (on) Santra.colors.live else Santra.colors.text)
    }
}

@Composable
private fun EditorList(ui: EditorUi, vm: LeagueEditorViewModel, onOpenLeague: (League) -> Unit) {
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    // Sürüklerken ekrandaki sıra yerel tutulur, bırakınca tek yazmayla kaydedilir.
    var rows by remember { mutableStateOf(ui.rows) }
    val drag = remember(listState) { DragState(listState) }
    LaunchedEffect(ui.rows) { if (!drag.active) rows = ui.rows }
    LaunchedEffect(ui.scope, ui.sport) { listState.scrollToItem(0) }
    drag.count = rows.size
    drag.onSwap = { from, to -> rows = rows.toMutableList().apply { add(to, removeAt(from)) } }

    when {
        ui.empty && ui.loading -> Loading()
        ui.empty && ui.error != null -> ErrorMessage(ui.error, { vm.load(true) })
        ui.rows.isEmpty() && rows.isEmpty() -> EmptyEditor(ui, vm)
        else -> LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp), state = listState, contentPadding = PaddingValues(bottom = bottomPadding())) {
            itemsIndexed(rows, key = { _, p -> p.league.id }) { i, p ->
                EditorRow(
                    p, i, rows.size, ui.canDrag, drag, vm, { onOpenLeague(p.league) },
                    onLift = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                )
            }
        }
    }
}

@Composable
private fun EmptyEditor(ui: EditorUi, vm: LeagueEditorViewModel) = when {
    ui.query.isNotBlank() || ui.country != null -> Message("Eşleşen lig yok", "Aramayı ya da ülke filtresini değiştir.")
    ui.scope == LeagueScope.FAVORITES -> Message("Favori lig yok", "Bir ligin yıldızına dokununca burada görünür.", action = "Tüm ligleri aç", onAction = { vm.pick(LeagueScope.ALL) })
    ui.scope == LeagueScope.HIDDEN -> Message("Gizlenen lig yok", "Göz simgesiyle gizlediğin ligler burada durur.")
    else -> Message("Listen boş", "Listene eklediğin ligler ana ekranda en üstte, senin sıranla görünür.", action = "Lig ekle", onAction = { vm.pick(LeagueScope.ALL) })
}

/** Listede sürükle-bırak: tutamaç parmağı izler, komşunun ortasını geçince yer değiştirir, kenarda liste kayar. */
private class DragState(val list: LazyListState) {
    var index by mutableIntStateOf(-1)
    var offset by mutableFloatStateOf(0f)
    var from = -1
    var count = 0
    var onSwap: (Int, Int) -> Unit = { _, _ -> }
    val active get() = index >= 0

    private fun item(i: Int) = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == i }

    fun start(i: Int) { index = i; from = i; offset = 0f }

    fun drag(dy: Float) {
        if (!active) return
        offset += dy
        settle()
    }

    fun settle() {
        val current = item(index) ?: return
        val middle = current.offset + offset + current.size / 2f
        val target = list.layoutInfo.visibleItemsInfo.firstOrNull {
            it.index != index && it.index in 0 until count && middle > it.offset && middle < it.offset + it.size
        } ?: return
        // Hedefin ortasını geçmeden değiştirme; farklı yükseklikte satırlar titremesin.
        val center = target.offset + target.size / 2f
        if ((target.index > index && middle < center) || (target.index < index && middle > center)) return
        // Görünen ilk satır yer değiştirirse liste onu izleyip kaymasın.
        val first = list.firstVisibleItemIndex
        if (index == first || target.index == first) list.requestScrollToItem(first, list.firstVisibleItemScrollOffset)
        onSwap(index, target.index)
        offset += (current.offset - target.offset).toFloat()
        index = target.index
    }

    /** Kenara yaklaşınca saniyede değil karede kaydırılacak piksel. */
    fun edgeSpeed(): Float {
        val current = item(index) ?: return 0f
        val top = current.offset + offset
        val bottom = top + current.size
        val info = list.layoutInfo
        return when {
            top < info.viewportStartOffset -> (top - info.viewportStartOffset).coerceAtLeast(-40f) * 0.35f
            bottom > info.viewportEndOffset -> (bottom - info.viewportEndOffset).coerceAtMost(40f) * 0.35f
            else -> 0f
        }
    }

    fun end(): Pair<Int, Int>? {
        val result = if (active && from != index) from to index else null
        index = -1; offset = 0f; from = -1
        return result
    }
}

@Composable
private fun LazyItemScope.EditorRow(
    p: LeaguePref, index: Int, total: Int, canDrag: Boolean, drag: DragState, vm: LeagueEditorViewModel, onOpen: () -> Unit, onLift: () -> Unit,
) {
    val c = Santra.colors
    val dragging = drag.index == index
    val latest by rememberUpdatedState(index)
    val scope = rememberCoroutineScope()
    Row(
        (if (dragging) Modifier.zIndex(1f).graphicsLayer { translationY = drag.offset }.shadow(8.dp) else Modifier.animateItem())
            .fillMaxWidth().background(if (dragging) c.raised else c.surface).clickable(onClickLabel = "Lig ayrıntısı", onClick = onOpen).heightIn(min = 64.dp).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Crest(p.league.logo, p.league.name, 30.dp)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(p.league.name, style = SantraType.bodyStrong, color = if (p.hidden) c.muted else c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Flag(p.league.flag)
                Text(CountryNames.turkish(p.league.country) + if (p.hidden) " · Gizli" else "", style = SantraType.small, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val slim = Modifier.size(42.dp, 48.dp)
        StarButton(p.favorite, p.league.name, { vm.favorite(p.league.id, !p.favorite) }, slim)
        IconButton({ vm.hide(p.league.id, !p.hidden) }, slim) {
            Icon(if (p.hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (p.hidden) "${p.league.name} ligini göster" else "${p.league.name} ligini gizle", Modifier.size(21.dp), c.muted)
        }
        if (p.added) {
            IconButton({ vm.remove(p.league.id) }, slim) { Icon(Icons.Rounded.RemoveCircleOutline, "${p.league.name} ligini listeden kaldır", Modifier.size(21.dp), c.redCard) }
        } else {
            IconButton({ vm.add(p.league.id) }, slim) { Icon(Icons.Rounded.Add, "${p.league.name} ligini listeye ekle", Modifier.size(23.dp), c.live) }
        }
        if (canDrag) {
            Box(
                Modifier.size(44.dp, 56.dp)
                    .semantics {
                        contentDescription = "${p.league.name} sırasını değiştir"
                        customActions = listOfNotNull(
                            if (index > 0) CustomAccessibilityAction("Yukarı taşı") { vm.move(index, index - 1); true } else null,
                            if (index < total - 1) CustomAccessibilityAction("Aşağı taşı") { vm.move(index, index + 1); true } else null,
                        )
                    }
                    .pointerInput(p.league.id) {
                        var scroller: Job? = null
                        fun finish() { scroller?.cancel(); drag.end()?.let { (a, b) -> vm.move(a, b) } }
                        detectDragGestures(
                            onDragStart = {
                                drag.start(latest)
                                onLift()
                                scroller = scope.launch {
                                    while (isActive) {
                                        val speed = drag.edgeSpeed()
                                        if (speed != 0f) {
                                            val moved = drag.list.scrollBy(speed)
                                            drag.offset += moved
                                            drag.settle()
                                        }
                                        delay(8)
                                    }
                                }
                            },
                            onDragEnd = { finish() },
                            onDragCancel = { finish() },
                            onDrag = { change, amount -> change.consume(); drag.drag(amount.y) },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.DragHandle, null, tint = c.muted) }
        } else {
            Box(Modifier.size(8.dp, 1.dp))
        }
    }
}
