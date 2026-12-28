package com.santra.skor.ui.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SportsHockey
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.santra.domain.EventType
import com.santra.domain.Lineup
import com.santra.domain.LineupPlayer
import com.santra.domain.MatchDetail
import com.santra.domain.MatchEvent
import com.santra.domain.MatchText
import com.santra.domain.RatedPlayer
import com.santra.domain.Sport
import com.santra.domain.TurkishText
import com.santra.skor.ui.common.Crest
import com.santra.skor.ui.common.Message
import com.santra.skor.ui.common.Pill
import com.santra.skor.ui.common.SectionTitle
import com.santra.skor.ui.theme.Santra
import com.santra.skor.ui.theme.SantraType

/** Olaylar orta çizginin iki yanına dizilir: ev sahibi solda, deplasman sağda; en yeni en üstte. */
internal fun LazyListScope.timeline(d: MatchDetail, actions: DetailActions) {
    itemsIndexed(d.events.asReversed()) { _, e -> EventRow(e, d.match.sportType, actions) }
}

@Composable
private fun EventRow(e: MatchEvent, sport: Sport, actions: DetailActions) {
    val c = Santra.colors
    val open = e.playerId?.takeIf { sport.hasPlayerPages }?.let { id -> { actions.openPlayer(sport, id) } }
    Row(
        Modifier.fillMaxWidth().background(c.surface).let { if (open != null) it.clickable(onClick = open) else it }.height(IntrinsicSize.Min).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(start = 14.dp, top = 8.dp, bottom = 8.dp), contentAlignment = Alignment.CenterEnd) { if (e.isHome) EventText(e, TextAlign.End) }
        Box(Modifier.width(92.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Box(Modifier.width(1.5.dp).fillMaxHeight().background(c.line))
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).background(c.raised).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(MatchText.eventMinute(e), style = SantraType.number, color = c.text, maxLines = 1)
                EventIcon(e, sport)
            }
        }
        Box(Modifier.weight(1f).padding(end = 14.dp, top = 8.dp, bottom = 8.dp), contentAlignment = Alignment.CenterStart) { if (!e.isHome) EventText(e, TextAlign.Start) }
    }
}

@Composable
private fun EventIcon(e: MatchEvent, sport: Sport) {
    val c = Santra.colors
    val size = Modifier.size(16.dp)
    when (e.type) {
        EventType.GOAL, EventType.PENALTY_GOAL -> Icon(if (sport == Sport.HOCKEY) Icons.Rounded.SportsHockey else Icons.Rounded.SportsSoccer, "Gol", size, c.live)
        EventType.OWN_GOAL -> Icon(Icons.Rounded.SportsSoccer, "Kendi kalesine gol", size, c.redCard)
        EventType.PENALTY_MISSED -> Icon(Icons.Rounded.Close, "Kaçan penaltı", size, c.redCard)
        EventType.YELLOW -> Card(c.yellowCard)
        EventType.RED -> Card(c.redCard)
        EventType.SECOND_YELLOW -> Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { Card(c.yellowCard); Card(c.redCard) }
        EventType.SUBSTITUTION -> Icon(Icons.Rounded.SwapVert, "Oyuncu değişikliği", size, c.muted)
        EventType.VAR -> Icon(Icons.Rounded.Videocam, "VAR", size, c.text)
        EventType.PENALTY_TIME -> Icon(Icons.Rounded.Timer, "Ceza", size, c.yellowCard)
        EventType.SCORE -> Icon(Icons.Rounded.SportsScore, "Sayı", size, c.live)
        EventType.OTHER -> Unit
    }
}

@Composable
private fun Card(color: Color) = Box(Modifier.size(9.dp, 13.dp).clip(RoundedCornerShape(2.dp)).background(color))

@Composable
private fun EventText(e: MatchEvent, align: TextAlign) {
    val c = Santra.colors
    val name = e.player ?: "Oyuncu bilgisi yok"
    val (main, sub) = when (e.type) {
        EventType.GOAL -> name to e.assist?.let { "Asist: $it" }
        EventType.PENALTY_GOAL -> name to if (e.shootout) "Seri penaltı: gol" else "Penaltı"
        EventType.OWN_GOAL -> name to "Kendi kalesine"
        EventType.PENALTY_MISSED -> name to if (e.shootout) "Seri penaltı: kaçtı" else "Penaltı kaçtı"
        EventType.YELLOW -> name to "Sarı kart"
        EventType.SECOND_YELLOW -> name to "İkinci sarıdan kırmızı"
        EventType.RED -> name to "Kırmızı kart"
        EventType.SUBSTITUTION -> (e.assist?.let { "Giren: $it" } ?: "Değişiklik") to "Çıkan: $name"
        EventType.VAR -> "VAR: ${MatchText.varText(e.detail)}" to e.player
        EventType.PENALTY_TIME -> name to listOfNotNull("Ceza", e.detail).joinToString(" · ")
        EventType.SCORE, EventType.OTHER -> (e.player ?: e.detail ?: "Olay") to e.detail.takeIf { e.player != null }
    }
    Column(horizontalAlignment = if (align == TextAlign.End) Alignment.End else Alignment.Start) {
        if (e.homeScore != null && e.awayScore != null) Text("${e.homeScore}-${e.awayScore}", style = SantraType.score, color = c.live)
        Text(main, style = SantraType.bodyStrong, color = c.text, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, style = SantraType.small, color = c.muted, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

internal fun LazyListScope.lineups(d: MatchDetail, actions: DetailActions) {
    val home = d.lineup("home")
    val away = d.lineup("away")
    if (home == null && away == null) {
        item {
            if (d.match.isUpcoming) Message("Kadrolar açıklanmadı", "İlk 11'ler genellikle maçtan kısa süre önce açıklanır.")
            else Message("Kadro bilgisi yok", "Sağlayıcı bu maç için kadro vermiyor.")
        }
        return
    }
    item(key = "lineups") { LineupPanel(d, home, away, actions) }
}

@Composable
private fun LineupPanel(d: MatchDetail, home: Lineup?, away: Lineup?, actions: DetailActions) {
    var side by rememberSaveable { mutableStateOf(if (home != null) "home" else "away") }
    val lineup = (if (side == "home") home else away) ?: return
    val open = { p: LineupPlayer -> p.id?.let { actions.openPlayer(d.match.sportType, it) } ?: Unit }
    val ratings = d.rating(side)?.players.orEmpty().filter { it.id != null }.associate { it.id to it.rating }
    Column {
        TeamSwitch(d, side, home != null, away != null) { side = it }
        InfoRow("Diziliş", lineup.formation ?: "Açıklanmadı")
        InfoRow("Teknik direktör", lineup.coach ?: "Bilgi yok")
        Pitch(lineup, ratings, open)
        SectionTitle("İlk 11")
        lineup.starters.forEach { PlayerRow(it, ratings[it.id], open) }
        if (lineup.substitutes.isNotEmpty()) SectionTitle("Yedekler")
        lineup.substitutes.forEach { PlayerRow(it, ratings[it.id], open) }
    }
}

@Composable
private fun TeamSwitch(d: MatchDetail, side: String, home: Boolean, away: Boolean, onPick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (home) Pill(d.match.home.name, side == "home", { onPick("home") }, Modifier.weight(1f, fill = false))
        if (away) Pill(d.match.away.name, side == "away", { onPick("away") }, Modifier.weight(1f, fill = false))
    }
}

/** Oyuncular sağlayıcının "satır:sütun" konumuna göre dizilir; kaleci altta. */
@Composable
private fun Pitch(lineup: Lineup, ratings: Map<String?, Double>, open: (LineupPlayer) -> Unit) {
    val rows = lineup.starters.filter { it.grid?.matches(Regex("\\d+:\\d+")) == true }
        .groupBy { it.grid!!.substringBefore(':').toInt() }.toSortedMap()
        .values.map { row -> row.sortedByDescending { it.grid!!.substringAfter(':').toInt() } }
    if (rows.size < 2) return
    val c = Santra.colors
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).aspectRatio(0.86f).clip(RoundedCornerShape(14.dp)).background(c.pitch)) {
        Canvas(Modifier.fillMaxSize()) {
            val s = Stroke(1.5.dp.toPx())
            val w = size.width
            val h = size.height
            drawArc(c.pitchLine, 0f, 180f, false, Offset(w * 0.32f, -w * 0.18f), Size(w * 0.36f, w * 0.36f), style = s)
            drawRect(c.pitchLine, Offset(w * 0.2f, h * 0.84f), Size(w * 0.6f, h * 0.17f), style = s)
            drawRect(c.pitchLine, Offset(w * 0.35f, h * 0.93f), Size(w * 0.3f, h * 0.08f), style = s)
        }
        Column(Modifier.fillMaxSize().padding(vertical = 8.dp), verticalArrangement = Arrangement.SpaceEvenly) {
            rows.asReversed().forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { p -> PitchPlayer(p, ratings[p.id], Modifier.weight(1f), open) }
                }
            }
        }
    }
}

@Composable
private fun PitchPlayer(p: LineupPlayer, rating: Double?, modifier: Modifier, open: (LineupPlayer) -> Unit) {
    val c = Santra.colors
    Column(modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = p.id != null) { open(p) }.padding(vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(c.text), contentAlignment = Alignment.Center) {
            Text("${p.number ?: "-"}", style = SantraType.score, color = c.background)
        }
        Text(p.name.substringAfterLast(' '), style = SantraType.small, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        if (rating != null) RatingBadge(rating)
    }
}

@Composable
private fun RatingBadge(rating: Double) {
    val c = Santra.colors
    val strong = rating >= 7.5
    Text(
        "%.1f".format(TurkishText.locale, rating), style = SantraType.number, color = if (strong) c.onLive else c.text,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(if (strong) c.live else c.raised).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

@Composable
private fun PlayerRow(p: LineupPlayer, rating: Double?, open: (LineupPlayer) -> Unit) {
    val c = Santra.colors
    Row(
        Modifier.fillMaxWidth().background(c.surface).clickable(enabled = p.id != null) { open(p) }.heightIn(min = 52.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("${p.number ?: "-"}", style = SantraType.score, color = c.muted, textAlign = TextAlign.End, modifier = Modifier.width(26.dp))
        Text(p.name, style = SantraType.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(MatchText.position(p.position), style = SantraType.small, color = c.muted)
        if (rating != null) RatingBadge(rating)
    }
}

internal fun LazyListScope.ratings(d: MatchDetail, actions: DetailActions) {
    if (d.ratings.isEmpty()) {
        item {
            if (d.match.isUpcoming) Message("Maç henüz başlamadı", "Oyuncu puanları maç sırasında oluşur.")
            else Message("Puan bilgisi yok", "Sağlayıcı bu maç için oyuncu puanı vermiyor.")
        }
        return
    }
    d.bestPlayer?.let { (side, p) -> item(key = "best") { BestPlayer(p, if (side == "home") d.match.home.name else d.match.away.name, d.match.isLive) { p.id?.let { actions.openPlayer(d.match.sportType, it) } } } }
    item(key = "teams") {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).background(Santra.colors.surface).padding(16.dp)) {
            TeamAverage(d.match.home.name, d.rating("home")?.average, Alignment.Start, Modifier.weight(1f))
            TeamAverage(d.match.away.name, d.rating("away")?.average, Alignment.End, Modifier.weight(1f))
        }
    }
    item(key = "players") { RatedPlayers(d, actions) }
}

@Composable
private fun BestPlayer(p: RatedPlayer, team: String, live: Boolean, onClick: () -> Unit) {
    val c = Santra.colors
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).background(c.surface).clickable(enabled = p.id != null, onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Crest(p.photo, p.name, 52.dp, round = true)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.Star, null, Modifier.size(15.dp), c.star)
                Text(if (live) "Şu ana kadarki en iyi oyuncu" else "Maçın en iyi oyuncusu", style = SantraType.small, color = c.muted)
            }
            Text(p.name, style = SantraType.heading, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(team, style = SantraType.small, color = c.muted, maxLines = 1)
        }
        Text("%.1f".format(TurkishText.locale, p.rating), style = SantraType.title, color = c.live)
    }
}

@Composable
private fun TeamAverage(name: String, average: Double?, align: Alignment.Horizontal, modifier: Modifier) {
    Column(modifier, horizontalAlignment = align) {
        Text(average?.let { "%.2f".format(TurkishText.locale, it) } ?: "-", style = SantraType.title, color = Santra.colors.text)
        Text("$name ortalaması", style = SantraType.small, color = Santra.colors.muted, maxLines = 2, textAlign = if (align == Alignment.End) TextAlign.End else TextAlign.Start)
    }
}

@Composable
private fun RatedPlayers(d: MatchDetail, actions: DetailActions) {
    val c = Santra.colors
    var side by rememberSaveable { mutableStateOf(d.ratings.first().side) }
    Column {
        TeamSwitch(d, side, d.rating("home") != null, d.rating("away") != null) { side = it }
        d.rating(side)?.players.orEmpty().forEach { p ->
            Row(
                Modifier.fillMaxWidth().background(c.surface).clickable(enabled = p.id != null) { p.id?.let { actions.openPlayer(d.match.sportType, it) } }
                    .heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Crest(p.photo, p.name, 36.dp, round = true)
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = SantraType.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val facts = listOfNotNull(
                        MatchText.position(p.position).ifBlank { null }, p.minutes?.let { "$it dk" },
                        p.goals.takeIf { it > 0 }?.let { "$it gol" }, p.assists.takeIf { it > 0 }?.let { "$it asist" },
                    )
                    Text(facts.joinToString(" · "), style = SantraType.small, color = c.muted, maxLines = 1)
                }
                RatingBadge(p.rating)
            }
        }
    }
}
