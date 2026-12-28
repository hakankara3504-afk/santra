package com.santra.skor.data

import com.santra.domain.AlertTarget
import com.santra.domain.AlertType
import com.santra.domain.Match
import com.santra.domain.Sport
import com.santra.domain.Team
import com.santra.skor.data.local.FavoriteDao
import com.santra.skor.data.local.FavoriteEntity
import com.santra.skor.data.local.FavoriteKind
import com.santra.skor.data.local.Settings
import com.santra.skor.data.local.SettingsStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

data class FavoriteTeam(val sport: Sport, val team: Team, val alerts: Set<AlertType>?)
data class FavoritePlayer(val sport: Sport, val id: String, val name: String, val photo: String?, val team: String?)
data class FavoriteMatch(val match: Match, val alerts: Set<AlertType>?)

data class Favorites(
    val teams: List<FavoriteTeam> = emptyList(),
    val players: List<FavoritePlayer> = emptyList(),
    val matches: List<FavoriteMatch> = emptyList(),
) {
    private val teamKeys = teams.mapTo(HashSet()) { it.sport.key to it.team.id }
    private val matchKeys = matches.mapTo(HashSet()) { it.match.sport to it.match.id }

    fun hasTeam(sport: String, id: String) = (sport to id) in teamKeys
    fun hasMatch(m: Match) = (m.sport to m.id) in matchKeys
    fun follows(m: Match) = hasMatch(m) || hasTeam(m.sport, m.home.id) || hasTeam(m.sport, m.away.id)
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class FavoriteRepository @Inject constructor(
    private val dao: FavoriteDao,
    private val settings: SettingsStore,
    private val json: Json,
) {
    val favorites: Flow<Favorites> = settings.settings.map { it.space }.distinctUntilChanged()
        .flatMapLatest { dao.observe(it) }
        .map { rows ->
            Favorites(
                teams = rows.filter { it.kind == FavoriteKind.TEAM }
                    .map { FavoriteTeam(Sport.of(it.sport), Team(it.id, it.title, it.image), it.alerts?.let(AlertType::decode)) },
                players = rows.filter { it.kind == FavoriteKind.PLAYER }
                    .map { FavoritePlayer(Sport.of(it.sport), it.id, it.title, it.image, it.subtitle) },
                matches = rows.filter { it.kind == FavoriteKind.MATCH }.mapNotNull { row ->
                    row.snapshot?.let { s -> runCatching { json.decodeFromString(Match.serializer(), s) }.getOrNull() }
                        ?.let { FavoriteMatch(it, row.alerts?.let(AlertType::decode)) }
                },
            )
        }

    /** Bildirim gönderilecek hedefler; genel ayar kapalıysa ya da demo açıksa boştur. */
    val targets: Flow<List<AlertTarget>> = combine(favorites, settings.settings) { f, s -> targets(f, s) }.distinctUntilChanged()

    private fun targets(f: Favorites, s: Settings): List<AlertTarget> {
        if (!s.alertsOn || s.demo) return emptyList()
        val recent = System.currentTimeMillis() / 1000 - 2 * 86_400
        return f.teams.map { AlertTarget(it.sport.key, it.team.id, AlertTarget.Kind.TEAM, it.alerts ?: s.alertTypes) } +
            f.matches.filter { it.match.startTs > recent }
                .map { AlertTarget(it.match.sport, it.match.id, AlertTarget.Kind.MATCH, it.alerts ?: s.alertTypes) }
    }

    suspend fun toggleTeam(sport: Sport, team: Team) =
        toggle(FavoriteKind.TEAM, sport.key, team.id, team.name, team.country, team.logo)

    suspend fun togglePlayer(sport: Sport, id: String, name: String, photo: String?, team: String?) =
        toggle(FavoriteKind.PLAYER, sport.key, id, name, team, photo)

    suspend fun toggleMatch(m: Match) = toggle(
        FavoriteKind.MATCH, m.sport, m.id, "${m.home.name} - ${m.away.name}", m.league.name, null,
        m.startTs, json.encodeToString(Match.serializer(), m),
    )

    suspend fun setAlerts(sport: Sport, teamId: String, types: Set<AlertType>?) =
        dao.setAlerts(space(), FavoriteKind.TEAM, sport.key, teamId, types?.let(AlertType::encode))

    suspend fun updateSnapshot(m: Match) =
        dao.setSnapshot(space(), m.sport, m.id, json.encodeToString(Match.serializer(), m), m.startTs)

    private suspend fun space() = settings.settings.first().space

    private suspend fun toggle(
        kind: String, sport: String, id: String, title: String, subtitle: String?, image: String?,
        startTs: Long = 0, snapshot: String? = null,
    ) {
        val space = space()
        if (dao.get(space, kind, sport, id) != null) {
            dao.delete(space, kind, sport, id)
        } else {
            dao.put(FavoriteEntity(space, kind, sport, id, title, subtitle, image, startTs, System.currentTimeMillis(), null, snapshot))
        }
    }
}
