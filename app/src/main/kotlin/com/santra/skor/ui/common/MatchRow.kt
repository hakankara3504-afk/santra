package com.santra.skor.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.santra.domain.CountryNames
import com.santra.domain.League
import com.santra.domain.Match
import com.santra.domain.MatchText
import com.santra.domain.Sport
import com.santra.domain.Team
import com.santra.domain.TurkishText
import com.santra.skor.ui.theme.Santra
import com.santra.skor.ui.theme.SantraType
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId

/**
 * Tek maç satırı. Solda zaman rayı (canlıysa yeşil çizgi ve dakika), ortada takımlar, sağda skor.
 * Skor değişince satır kısa süre yeşile döner.
 */
@Composable
fun MatchRow(match: Match, favorite: Boolean, onOpen: () -> Unit, onStar: () -> Unit, modifier: Modifier = Modifier, showDate: Boolean = false) {
    val c = Santra.colors
    val zone = remember { ZoneId.systemDefault() }
    val score = match.homeScore to match.awayScore
    var shown by remember(match.id) { mutableStateOf(score) }
    var flash by remember(match.id) { mutableStateOf(false) }
    LaunchedEffect(score) {
        if (shown != score) {
            shown = score
            if (match.isLive) { flash = true; delay(1_600); flash = false }
        }
    }
    val background by animateColorAsState(if (flash) c.liveSoft else c.surface, tween(350), label = "skor")
    val status = MatchText.short(match, zone)
    val spoken = MatchText.long(match, zone, LocalDate.now())
    val opens = match.id.isNotBlank()

    Row(
        modifier.fillMaxWidth().background(background).height(IntrinsicSize.Min).heightIn(min = 64.dp)
            .clickable(enabled = opens, onClickLabel = "Maç ayrıntısı", onClick = onOpen)
            .semantics(mergeDescendants = false) {
                contentDescription = "${match.home.name} ${match.homeScore ?: ""}, ${match.away.name} ${match.awayScore ?: ""}. $spoken"
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().padding(vertical = 8.dp).background(if (match.isLive) c.live else background))
        Column(Modifier.width(62.dp).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (showDate) {
                val d = TurkishText.date(match.startTs, zone)
                Text("${d.dayOfMonth}.${"%02d".format(d.monthValue)}.${"%02d".format(d.year % 100)}", style = SantraType.small, color = c.muted, maxLines = 1)
            }
            Text(status, style = SantraType.number, color = if (match.isLive) c.live else c.muted, maxLines = 1, textAlign = TextAlign.Center)
            val ht = match.periods.firstOrNull { it.key == "H1" }
            if (!showDate && match.sportType == Sport.FOOTBALL && ht != null && match.code != "HT" && match.code != "1H") {
                Text("İY ${ht.home}-${ht.away}", style = SantraType.small, color = c.muted, maxLines = 1)
            }
        }
        Column(Modifier.weight(1f).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TeamLine(match.home, match.homeReds, lost = match.winner == "away" && match.isFinished)
            TeamLine(match.away, match.awayReds, lost = match.winner == "home" && match.isFinished)
        }
        if (match.sportType == Sport.TENNIS || match.sportType == Sport.VOLLEYBALL) {
            match.periods.takeLast(5).forEach { p ->
                Column(Modifier.width(22.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${p.home ?: "-"}", style = SantraType.number, color = c.muted, modifier = Modifier.heightIn(min = 20.dp))
                    Text("${p.away ?: "-"}", style = SantraType.number, color = c.muted, modifier = Modifier.heightIn(min = 20.dp))
                }
            }
        }
        Column(Modifier.width(38.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val color = if (match.isLive) c.live else c.text
            // Skoru olmayan dövüşlerde kazananın yanında "G" (galip) yazar.
            Text(if (match.hasScore) "${match.homeScore}" else if (match.isFinished && match.winner == "home") "G" else "", style = SantraType.score, color = color)
            Text(if (match.hasScore) "${match.awayScore}" else if (match.isFinished && match.winner == "away") "G" else "", style = SantraType.score, color = color)
        }
        StarButton(favorite, "Maçı", onStar)
    }
}

@Composable
private fun TeamLine(team: Team, reds: Int, lost: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Crest(team.logo, team.name, 20.dp)
        Text(
            team.name, style = SantraType.body, color = if (lost) Santra.colors.muted else Santra.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        repeat(reds.coerceAtMost(3)) { Box(Modifier.size(8.dp, 11.dp).clip(RoundedCornerShape(1.5.dp)).background(Santra.colors.redCard)) }
    }
}

@Composable
fun LeagueHeader(league: League, favorite: Boolean, onOpen: () -> Unit, onStar: (() -> Unit)?, modifier: Modifier = Modifier) {
    val c = Santra.colors
    Row(
        modifier.fillMaxWidth().background(c.background).clickable(onClickLabel = "Lig ayrıntısı", onClick = onOpen).padding(start = 14.dp, top = 6.dp, bottom = 2.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Crest(league.logo, league.name, 26.dp)
        Column(Modifier.weight(1f)) {
            Text(league.name, style = SantraType.bodyStrong, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Flag(league.flag)
                val round = MatchText.round(league.round)
                Text(listOfNotNull(CountryNames.turkish(league.country).ifBlank { null }, round).joinToString(" · "), style = SantraType.small, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onStar != null) StarButton(favorite, "Ligi", onStar)
    }
}
