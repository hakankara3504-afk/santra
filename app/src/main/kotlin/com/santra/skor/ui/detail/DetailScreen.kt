package com.santra.skor.ui.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.santra.domain.HeadToHead
import com.santra.domain.League
import com.santra.domain.Match
import com.santra.domain.MatchDetail
import com.santra.domain.MatchText
import com.santra.domain.Period
import com.santra.domain.Sport
import com.santra.domain.Stat
import com.santra.domain.Team
import com.santra.domain.TurkishText
import com.santra.skor.data.Resource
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
import java.time.LocalDate
import java.time.ZoneId

enum class DetailTab(val title: String) { GENERAL("Genel"), STATS("İstatistikler"), LINEUPS("Kadro"), RATINGS("Puanlar"), H2H("H2H") }

private fun tabsFor(sport: Sport) = DetailTab.entries.filter {
    when (it) {
        DetailTab.STATS -> sport.hasStatistics
        DetailTab.LINEUPS -> sport.hasLineups
        DetailTab.RATINGS -> sport.hasRatings
        else -> true
    }
}

class DetailActions(
    val back: () -> Unit,
    val openTeam: (Sport, String) -> Unit,
    val openLeague: (League) -> Unit,
    val openMatch: (Match) -> Unit,
    val openPlayer: (Sport, String) -> Unit,
)

@Composable
fun DetailScreen(actions: DetailActions, vm: DetailViewModel = hiltViewModel()) {
    val state by vm.detail.collectAsStateWithLifecycle()
    val favorites by vm.favoritesState.collectAsStateWithLifecycle()
    val tabs = tabsFor(vm.sport)
    var tab by rememberSaveable { mutableStateOf(DetailTab.GENERAL) }
    val detail = state.data
    Column(Modifier.fillMaxSize().background(Santra.colors.background)) {
        ScreenBar(detail?.match?.league?.name ?: "Maç", actions.back, MatchText.round(detail?.match?.league?.round)) {
            if (detail != null) StarButton(favorites.hasMatch(detail.match), "Maçı", { vm.star(detail.match) })
        }
        when {
            detail != null -> {
                Scoreboard(detail.match, actions)
                SantraTabs(tabs.map { it.title }, tabs.indexOf(tab), { tab = tabs[it] })
                StaleBar(state.error, detail.stale, state.savedAt)
                PullToRefreshBox(state.loading, vm::refresh, Modifier.fillMaxSize()) {
                    if (tab == DetailTab.H2H) {
                        val h2h by vm.headToHead.collectAsStateWithLifecycle()
                        HeadToHeadTab(h2h, detail.match, actions, vm::refresh)
                    } else {
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomPadding())) {
                            when (tab) {
                                DetailTab.GENERAL -> general(detail, actions)
                                DetailTab.STATS -> statistics(detail)
                                DetailTab.LINEUPS -> lineups(detail, actions)
                                DetailTab.RATINGS -> ratings(detail, actions)
                                DetailTab.H2H -> Unit
                            }
                        }
                    }
                }
            }
            state.error != null -> ErrorMessage(state.error!!, vm::refresh)
            else -> Loading()
        }
    }
}

/** Skor tabelası: arkasında orta saha çizgisi ve santra yuvarlağı. */
@Composable
private fun Scoreboard(m: Match, actions: DetailActions) {
    val c = Santra.colors
    val zone = ZoneId.systemDefault()
    Box(Modifier.fillMaxWidth().background(c.surface).height(176.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 1.5.dp.toPx())
            drawCircle(c.line, radius = 82.dp.toPx(), style = stroke)
            drawLine(c.line, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height / 2 - 82.dp.toPx()), stroke.width)
            drawLine(c.line, Offset(size.width / 2, size.height / 2 + 82.dp.toPx()), Offset(size.width / 2, size.height), stroke.width)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TeamBadge(m.home, Modifier.weight(1f)) { actions.openTeam(m.sportType, m.home.id) }
            Column(Modifier.width(152.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (m.hasScore) {
                    val wide = (m.homeScore ?: 0) > 99 || (m.awayScore ?: 0) > 99
                    Text("${m.homeScore}-${m.awayScore}", style = if (wide) SantraType.hero.copy(fontSize = SantraType.hero.fontSize * 0.68f) else SantraType.hero, color = if (m.isLive) c.live else c.text, maxLines = 1)
                } else {
                    Text(if (m.isLive) "Canlı" else if (m.isFinished) "Bitti" else if (m.code == "TBD") "-" else TurkishText.time(m.startTs, zone), style = SantraType.hero.copy(fontSize = SantraType.hero.fontSize * 0.75f), color = c.text, maxLines = 1)
                }
                Text(
                    if (m.isUpcoming) TurkishText.relativeDay(TurkishText.date(m.startTs, zone), LocalDate.now()) else if (!m.hasScore && m.isFinished && m.winner != null) "Kazanan: ${if (m.winner == "home") m.home.name else m.away.name}" else MatchText.long(m, zone, LocalDate.now()),
                    style = SantraType.label, color = if (m.isLive) c.live else c.muted, textAlign = TextAlign.Center, maxLines = 2,
                )
            }
            TeamBadge(m.away, Modifier.weight(1f)) { actions.openTeam(m.sportType, m.away.id) }
        }
    }
}

@Composable
private fun TeamBadge(team: Team, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Takım ayrıntısı", onClick = onClick).padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Crest(team.logo, team.name, 52.dp)
        Text(team.name, style = SantraType.bodyStrong, color = Santra.colors.text, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private fun LazyListScope.general(d: MatchDetail, actions: DetailActions) {
    val m = d.match
    if (m.periods.isNotEmpty()) item(key = "periods") { PeriodTable(m) }
    if (m.sportType.let { it == Sport.FOOTBALL || it == Sport.HOCKEY || it == Sport.AMERICAN_FOOTBALL }) {
        if (d.events.isNotEmpty()) {
            item(key = "events-title") { SectionTitle("Maç olayları") }
            timeline(d, actions)
        } else if (m.hasScore) {
            item(key = "no-events") { Message("Olay bilgisi yok", if (m.isLive) "İlk gol, kart veya değişiklik burada görünecek." else "Sağlayıcı bu maç için olay bilgisi vermiyor.") }
        }
    }
    item(key = "info-title") { SectionTitle("Maç bilgileri") }
    item(key = "info") { MatchInfo(d, actions) }
}

@Composable
private fun PeriodTable(m: Match) {
    val c = Santra.colors
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).background(c.surface).padding(vertical = 10.dp)) {
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text("", style = SantraType.small, modifier = Modifier.height(24.dp))
            Text(m.home.name, style = SantraType.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.height(28.dp))
            Text(m.away.name, style = SantraType.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.height(28.dp))
        }
        Row(Modifier.widthIn(max = 260.dp).horizontalScroll(rememberScrollState()).padding(end = 12.dp)) {
            m.periods.forEach { PeriodColumn(it, wide = it.key in setOf("H1", "H2", "ET", "ET2", "PEN", "OT")) }
        }
    }
}

@Composable
private fun PeriodColumn(p: Period, wide: Boolean) {
    val c = Santra.colors
    Column(Modifier.widthIn(min = if (wide) 58.dp else 32.dp).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(MatchText.periodTitle(p.key), style = SantraType.small, color = c.muted, maxLines = 1, modifier = Modifier.height(24.dp))
        Text("${p.home ?: "-"}", style = SantraType.score, color = c.text, modifier = Modifier.height(28.dp))
        Text("${p.away ?: "-"}", style = SantraType.score, color = c.text, modifier = Modifier.height(28.dp))
    }
}

@Composable
private fun MatchInfo(d: MatchDetail, actions: DetailActions) {
    val zone = ZoneId.systemDefault()
    val m = d.match
    Column(Modifier.fillMaxWidth().background(Santra.colors.surface)) {
        InfoRow("Tarih", TurkishText.fullDate(TurkishText.date(m.startTs, zone)))
        InfoRow("Başlangıç", if (m.code == "TBD") "Belli değil" else TurkishText.time(m.startTs, zone))
        InfoRow("Durum", MatchText.long(m, zone, LocalDate.now()))
        InfoRow("Lig", m.league.name) { actions.openLeague(m.league) }
        d.venue?.let { InfoRow("Stat", it) }
        d.referee?.let { InfoRow("Hakem", it) }
    }
}

@Composable
fun InfoRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    val c = Santra.colors
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(label, style = SantraType.body, color = c.muted)
        Text(value, style = SantraType.bodyStrong, color = if (onClick != null) c.live else c.text, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

private fun LazyListScope.statistics(d: MatchDetail) {
    if (d.statistics.isEmpty()) {
        item {
            if (d.match.isUpcoming) Message("Maç henüz başlamadı", "İstatistikler maç başlayınca burada görünecek.")
            else Message("İstatistik yok", "Sağlayıcı bu maç için istatistik vermiyor.")
        }
        return
    }
    item { Box(Modifier.height(8.dp)) }
    items(d.statistics, key = { it.key }) { StatRow(it) }
}

@Composable
private fun StatRow(s: Stat) {
    val c = Santra.colors
    val home = MatchText.statValue(s.home)
    val away = MatchText.statValue(s.away)
    val total = home + away
    val share = if (total <= 0) 0.5f else (home / total).toFloat()
    Column(Modifier.fillMaxWidth().background(c.surface).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.home, style = SantraType.score, color = if (home >= away) c.text else c.muted, modifier = Modifier.width(72.dp))
            Text(MatchText.statTitle(s.key), style = SantraType.label, color = c.muted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Text(s.away, style = SantraType.score, color = if (away >= home) c.text else c.muted, textAlign = TextAlign.End, modifier = Modifier.width(72.dp))
        }
        // Çubuklar ortadan dışa doğru uzar; ortası santra çizgisidir.
        Row(Modifier.fillMaxWidth().height(5.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Bar(share, total > 0 && home >= away, Alignment.CenterEnd, Modifier.weight(1f))
            Bar(1 - share, total > 0 && away >= home, Alignment.CenterStart, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Bar(share: Float, strong: Boolean, align: Alignment, modifier: Modifier) {
    val c = Santra.colors
    Box(modifier.fillMaxSize().clip(RoundedCornerShape(3.dp)).background(c.raised), contentAlignment = align) {
        Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).height(5.dp).clip(RoundedCornerShape(3.dp)).background(if (strong) c.text else c.muted))
    }
}

@Composable
private fun HeadToHeadTab(state: Resource<HeadToHead>, m: Match, actions: DetailActions, onRetry: () -> Unit) {
    val c = Santra.colors
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomPadding())) {
        val h = state.data
        when {
            h == null && state.error != null -> item { ErrorMessage(state.error, onRetry) }
            h == null -> item { Loading() }
            h.matches.isEmpty() -> item { Message("Geçmiş karşılaşma yok", "Bu iki tarafın kayıtlı bir maçı bulunamadı.") }
            else -> {
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp).background(c.surface).padding(vertical = 18.dp)) {
                        Tally(h.homeWins, m.home.name, Modifier.weight(1f))
                        Tally(h.draws, "Beraberlik", Modifier.weight(1f))
                        Tally(h.awayWins, m.away.name, Modifier.weight(1f))
                    }
                }
                item { SectionTitle("Önceki maçlar") }
                items(h.matches) { past -> MatchRowPlain(past) { actions.openMatch(past) } }
            }
        }
    }
}

@Composable
private fun Tally(count: Int, label: String, modifier: Modifier) {
    Column(modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$count", style = SantraType.title, color = Santra.colors.text)
        Text(label, style = SantraType.small, color = Santra.colors.muted, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Geçmiş maç satırı: tarih, takımlar ve sonuç. */
@Composable
fun MatchRowPlain(m: Match, onOpen: () -> Unit) {
    val c = Santra.colors
    val d = TurkishText.date(m.startTs, ZoneId.systemDefault())
    Row(
        Modifier.fillMaxWidth().background(c.surface).clickable(enabled = m.id.isNotBlank(), onClick = onOpen).heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.width(72.dp)) {
            Text(TurkishText.dayMonth(d), style = SantraType.small, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${d.year}", style = SantraType.small, color = c.muted)
        }
        Column(Modifier.weight(1f)) {
            Text(m.home.name, style = if (m.winner == "home") SantraType.bodyStrong else SantraType.body, color = if (m.winner == "away") c.muted else c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(m.away.name, style = if (m.winner == "away") SantraType.bodyStrong else SantraType.body, color = if (m.winner == "home") c.muted else c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(m.homeScore?.toString() ?: "-", style = SantraType.score, color = c.text)
            Text(m.awayScore?.toString() ?: "-", style = SantraType.score, color = c.text)
        }
    }
}
