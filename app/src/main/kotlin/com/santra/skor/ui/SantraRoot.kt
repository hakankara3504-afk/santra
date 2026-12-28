package com.santra.skor.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.santra.domain.League
import com.santra.domain.Match
import com.santra.domain.Sport
import com.santra.skor.data.local.Settings
import com.santra.skor.ui.common.LocalShowImages
import com.santra.skor.ui.detail.DetailActions
import com.santra.skor.ui.detail.DetailScreen
import com.santra.skor.ui.entity.PlayerScreen
import com.santra.skor.ui.entity.TeamScreen
import com.santra.skor.ui.favorites.FavoritesScreen
import com.santra.skor.ui.league.LeagueScreen
import com.santra.skor.ui.leagues.LeagueEditorScreen
import com.santra.skor.ui.matches.MatchesActions
import com.santra.skor.ui.matches.MatchesScreen
import com.santra.skor.ui.notifications.NotificationsScreen
import com.santra.skor.ui.profile.ProfileScreen
import com.santra.skor.ui.search.SearchScreen
import com.santra.skor.ui.theme.Santra
import com.santra.skor.ui.theme.SantraType

/** Alt menü: yalnızca bu üç bölüm. */
private enum class Section(val route: String, val title: String, val icon: ImageVector) {
    MATCHES("matches", "Maçlar", Icons.Rounded.SportsScore),
    FAVORITES("favorites", "Favoriler", Icons.Rounded.Star),
    PROFILE("profile", "Profil", Icons.Rounded.Person),
}

private const val SERVER_SETUP = "server-setup"

/** Bildirimden gelen maç; bir kez açılıp tüketilir. */
data class OpenMatch(val sport: String, val id: String)

@Composable
fun SantraRoot(settings: Settings, pending: OpenMatch?, onConsumed: () -> Unit, onExitDemo: () -> Unit) {
    val nav = rememberNavController()
    LaunchedEffect(pending) {
        if (pending != null) {
            nav.navigate("match/${pending.sport}/${pending.id}") { launchSingleTop = true }
            onConsumed()
        }
    }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    CompositionLocalProvider(LocalShowImages provides !settings.dataSaver) {
        Column(Modifier.fillMaxSize().background(Santra.colors.background)) {
            Box(Modifier.weight(1f)) { Screens(nav) }
            if (settings.demo) DemoBar(onExitDemo)
            if (Section.entries.any { it.route == route }) BottomMenu(nav, route)
            else if (settings.demo) Box(Modifier.fillMaxWidth().background(Santra.colors.demo).windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

/** Demo açıkken her ekranda görünür; kurgu skorlar gerçek sanılmasın. */
@Composable
private fun DemoBar(onExit: () -> Unit) {
    val c = Santra.colors
    Row(Modifier.fillMaxWidth().background(c.demo).padding(start = 16.dp, end = 4.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("DEMO VERİSİ · Gerçek skor değildir", style = SantraType.label, color = c.onDemo, modifier = Modifier.weight(1f))
        TextButton(onExit) { Text("Kapat", style = SantraType.label, color = c.onDemo) }
    }
}

@Composable
private fun BottomMenu(nav: NavHostController, route: String?) {
    val c = Santra.colors
    NavigationBar(containerColor = c.surface, tonalElevation = 0.dp) {
        Section.entries.forEach { s ->
            NavigationBarItem(
                selected = route == s.route, onClick = { nav.openSection(s.route) },
                icon = { Icon(s.icon, null) }, label = { Text(s.title, style = SantraType.small) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = c.live, selectedTextColor = c.text, indicatorColor = c.liveSoft, unselectedIconColor = c.muted, unselectedTextColor = c.muted,
                ),
            )
        }
    }
}

private fun NavHostController.openSection(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
private fun Screens(nav: NavHostController) {
    val back: () -> Unit = { nav.popBackStack() }
    val openMatch: (Match) -> Unit = { nav.navigate("match/${it.sport}/${it.id}") }
    val openLeague: (League) -> Unit = { nav.navigate("league/${it.sport}/${it.id}") }
    val openTeam: (Sport, String) -> Unit = { s, id -> nav.navigate("team/${s.key}/$id") }
    val openPlayer: (Sport, String) -> Unit = { s, id -> if (s.hasPlayerPages) nav.navigate("player/${s.key}/$id") else nav.navigate("team/${s.key}/$id") }
    val ids = listOf(navArgument("sport") { type = NavType.StringType }, navArgument("id") { type = NavType.StringType })

    NavHost(
        nav, startDestination = Section.MATCHES.route, modifier = Modifier.fillMaxSize(),
        enterTransition = { slideInHorizontally(tween(240)) { it / 6 } + fadeIn(tween(180)) },
        exitTransition = { fadeOut(tween(120)) },
        popEnterTransition = { fadeIn(tween(180)) },
        popExitTransition = { slideOutHorizontally(tween(220)) { it / 6 } + fadeOut(tween(160)) },
    ) {
        val fade = fadeIn(tween(150))
        composable(Section.MATCHES.route, enterTransition = { fade }) {
            MatchesScreen(object : MatchesActions {
                override fun openMatch(m: Match) = openMatch(m)
                override fun openLeague(l: League) = openLeague(l)
                override fun openSearch() = nav.navigate("search")
                override fun openNotifications() = nav.navigate("notifications")
                override fun openLeagueEditor(s: Sport) = nav.navigate("leagues/${s.key}")
                override fun openServerSetup() = nav.navigate(SERVER_SETUP)
            })
        }
        composable(Section.FAVORITES.route, enterTransition = { fade }) { FavoritesScreen(openMatch, openTeam, openLeague, openPlayer, { nav.navigate("search") }) }
        composable(Section.PROFILE.route, enterTransition = { fade }) { ProfileScreen() }
        composable(SERVER_SETUP) { ProfileScreen(openServer = true) }
        composable("match/{sport}/{id}", ids) { DetailScreen(DetailActions(back, openTeam, openLeague, openMatch, openPlayer)) }
        composable("league/{sport}/{id}", ids) { LeagueScreen(back, openMatch, openTeam, openPlayer) }
        composable("team/{sport}/{id}", ids) { TeamScreen(back, openMatch, openPlayer) }
        composable("player/{sport}/{id}", ids) { PlayerScreen(back, openTeam) }
        composable("leagues/{sport}", listOf(navArgument("sport") { type = NavType.StringType })) { LeagueEditorScreen(back, openLeague) }
        composable("search") { SearchScreen(back, openTeam, openLeague, openPlayer) }
        composable("notifications") { NotificationsScreen(back, { nav.openSection(Section.PROFILE.route) }, { s, id -> nav.navigate("match/${s.key}/$id") }) }
    }
}
