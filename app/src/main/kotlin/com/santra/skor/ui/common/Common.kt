package com.santra.skor.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.SportsBaseball
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.SportsFootball
import androidx.compose.material.icons.rounded.SportsHandball
import androidx.compose.material.icons.rounded.SportsHockey
import androidx.compose.material.icons.rounded.SportsMma
import androidx.compose.material.icons.rounded.SportsRugby
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.SportsTennis
import androidx.compose.material.icons.rounded.SportsVolleyball
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.santra.domain.Sport
import com.santra.domain.TurkishText
import com.santra.skor.data.remote.AppError
import com.santra.skor.ui.theme.Santra
import com.santra.skor.ui.theme.SantraType
import java.time.Instant
import java.time.ZoneId

/** Veri tasarrufu açıkken logolar indirilmez, yerlerinde harf rozeti kalır. */
val LocalShowImages = compositionLocalOf { true }

val Sport.icon: ImageVector
    get() = when (this) {
        Sport.FOOTBALL -> Icons.Rounded.SportsSoccer
        Sport.BASKETBALL -> Icons.Rounded.SportsBasketball
        Sport.TENNIS -> Icons.Rounded.SportsTennis
        Sport.VOLLEYBALL -> Icons.Rounded.SportsVolleyball
        Sport.HANDBALL -> Icons.Rounded.SportsHandball
        Sport.HOCKEY -> Icons.Rounded.SportsHockey
        Sport.AMERICAN_FOOTBALL -> Icons.Rounded.SportsFootball
        Sport.BASEBALL -> Icons.Rounded.SportsBaseball
        Sport.RUGBY -> Icons.Rounded.SportsRugby
        Sport.AFL -> Icons.Rounded.SportsFootball
        Sport.MMA -> Icons.Rounded.SportsMma
    }

private val hues = listOf(0xFF3E6B8A, 0xFF7A4E6D, 0xFF4F7352, 0xFF8A5F3C, 0xFF5A5A8C, 0xFF7D4444, 0xFF3F7370, 0xFF6F6A3A).map { Color(it) }

/** Takım, lig veya oyuncu görseli. Görsel yoksa ya da inmediyse addan üretilen rozet görünür. */
@Composable
fun Crest(url: String?, name: String, size: Dp, modifier: Modifier = Modifier, round: Boolean = false) {
    val show = LocalShowImages.current && !url.isNullOrBlank()
    var loaded by remember(url) { mutableStateOf(false) }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        if (!show || !loaded) {
            val color = hues[(name.hashCode() and 0x7fffffff) % hues.size]
            Box(
                Modifier.fillMaxSize().clip(if (round) CircleShape else RoundedCornerShape(size * 0.28f)).background(color),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    name.firstOrNull { it.isLetterOrDigit() }?.toString()?.uppercase(TurkishText.locale) ?: "?",
                    color = Color.White, style = SantraType.label, fontSize = (size.value * 0.5f).sp, lineHeight = (size.value * 0.6f).sp,
                )
            }
        }
        if (show) {
            AsyncImage(
                model = url, contentDescription = null, onSuccess = { loaded = true },
                contentScale = if (round) ContentScale.Crop else ContentScale.Fit,
                modifier = if (round) Modifier.fillMaxSize().clip(CircleShape) else Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun Flag(url: String?, modifier: Modifier = Modifier) {
    if (!LocalShowImages.current || url.isNullOrBlank()) return
    AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier.size(18.dp, 13.dp).clip(RoundedCornerShape(2.dp)))
}

@Composable
fun StarButton(on: Boolean, what: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick, modifier) {
        Icon(
            if (on) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            contentDescription = if (on) "$what favorilerden çıkar" else "$what favorilere ekle",
            tint = if (on) Santra.colors.star else Santra.colors.muted, modifier = Modifier.size(22.dp),
        )
    }
}

/** Alt ekranların başlığı: geri, ad, isteğe bağlı eylemler. */
@Composable
fun ScreenBar(title: String, onBack: (() -> Unit)?, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(Santra.colors.surface).statusBarsPadding().heightIn(min = 56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Geri", tint = Santra.colors.text) }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(title, style = SantraType.heading, color = Santra.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
            if (subtitle != null) Text(subtitle, style = SantraType.small, color = Santra.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

@Composable
fun SantraTabs(titles: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    if (titles.size < 2) return
    ScrollableTabRow(
        selectedTabIndex = selected, modifier = modifier.fillMaxWidth(), containerColor = Santra.colors.surface, contentColor = Santra.colors.text, edgePadding = 8.dp,
        indicator = { positions ->
            if (selected < positions.size) {
                TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(positions[selected]), height = 3.dp, color = Santra.colors.live)
            }
        },
        divider = { Box(Modifier.fillMaxWidth().height(1.dp).background(Santra.colors.line)) },
    ) {
        titles.forEachIndexed { i, t ->
            Tab(
                selected = i == selected, onClick = { onSelect(i) }, selectedContentColor = Santra.colors.text, unselectedContentColor = Santra.colors.muted,
                text = { Text(t, style = if (i == selected) SantraType.bodyStrong else SantraType.body, maxLines = 1) },
            )
        }
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, badge: Int? = null) {
    val c = Santra.colors
    Row(
        modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).background(if (selected) c.text else c.raised).clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        val fg = if (selected) c.background else c.text
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
        Text(text, style = SantraType.label, color = fg, maxLines = 1)
        if (badge != null && badge > 0) {
            Text(
                "$badge", style = SantraType.number, color = c.onLive,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(c.live).padding(horizontal = 5.dp),
            )
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = SantraType.heading, color = Santra.colors.text,
        modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp).semantics { heading() },
    )
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().heightIn(min = 240.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Santra.colors.live, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
    }
}

@Composable
fun Message(title: String, text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}, second: String? = null, onSecond: () -> Unit = {}) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = SantraType.heading, color = Santra.colors.text, textAlign = TextAlign.Center)
        Text(text, style = SantraType.body, color = Santra.colors.muted, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(8.dp))
            Button(onAction, shape = RoundedCornerShape(12.dp)) { Text(action) }
        }
        if (second != null) TextButton(onSecond) { Text(second) }
    }
}

@Composable
fun ErrorMessage(error: AppError, onRetry: () -> Unit, modifier: Modifier = Modifier) =
    Message(error.title, error.text, modifier, action = "Yeniden dene", onAction = onRetry)

/** Eldeki veri eskiyse söyler; skorlar güncelmiş gibi durmaz. */
@Composable
fun StaleBar(error: AppError?, stale: Boolean, savedAt: Long) {
    if (error == null && !stale) return
    val time = Instant.ofEpochMilli(savedAt).atZone(ZoneId.systemDefault())
    val clock = TurkishText.time(savedAt / 1000, ZoneId.systemDefault())
    val day = TurkishText.relativeDay(time.toLocalDate(), java.time.LocalDate.now())
    val reason = if (error == AppError.OFFLINE) "Çevrimdışı" else error?.title ?: "Veri gecikiyor"
    val last = if (savedAt > 0) " · Son güncelleme: $day $clock" else ""
    Text(
        reason + last, style = SantraType.small, color = Santra.colors.text, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().background(Santra.colors.raised).padding(horizontal = 16.dp, vertical = 7.dp),
    )
}

@Composable
fun bottomPadding(extra: Dp = 16.dp): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + extra
