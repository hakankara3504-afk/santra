package com.santra.domain

import kotlinx.serialization.Serializable

/** Desteklenen spor dalları. [key], sunucu ile konuşurken kullanılan addır. */
enum class Sport(val key: String, val title: String) {
    FOOTBALL("football", "Futbol"),
    BASKETBALL("basketball", "Basketbol"),
    TENNIS("tennis", "Tenis"),
    VOLLEYBALL("volleyball", "Voleybol"),
    HANDBALL("handball", "Hentbol"),
    HOCKEY("hockey", "Buz hokeyi"),
    AMERICAN_FOOTBALL("american-football", "Amerikan futbolu"),
    BASEBALL("baseball", "Beyzbol"),
    RUGBY("rugby", "Ragbi"),
    AFL("afl", "Avustralya futbolu"),
    MMA("mma", "Dövüş (MMA)");

    /** Yalnızca verisi gerçekten gelen sekmeler açılır; boş ekran bırakılmaz. */
    val hasStatistics get() = this == FOOTBALL || this == BASKETBALL || this == TENNIS || this == AMERICAN_FOOTBALL
    val hasLineups get() = this == FOOTBALL
    val hasRatings get() = this == FOOTBALL
    val hasScorers get() = this == FOOTBALL
    val hasPlayerPages get() = this == FOOTBALL
    /** Dövüşlerde lig tablosu ve takım listesi yoktur. */
    val hasTables get() = this != MMA
    val teamWord get() = when (this) { TENNIS -> "Oyuncu"; MMA -> "Dövüşçü"; else -> "Takım" }

    companion object {
        fun of(key: String?): Sport = entries.firstOrNull { it.key == key } ?: FOOTBALL
    }
}

@Serializable
enum class MatchStatus { SCHEDULED, LIVE, BREAK, FINISHED, POSTPONED, CANCELLED, SUSPENDED, ABANDONED, AWARDED }

@Serializable
data class League(
    val sport: String,
    val id: String,
    val name: String,
    val country: String = "",
    val logo: String? = null,
    val flag: String? = null,
    val season: String? = null,
    val round: String? = null,
    val priority: Int? = null,
)

@Serializable
data class Team(val id: String, val name: String, val logo: String? = null, val country: String? = null)

@Serializable
data class Period(val key: String, val home: Int? = null, val away: Int? = null)

@Serializable
data class Match(
    val sport: String,
    val id: String,
    val startTs: Long,
    val status: MatchStatus = MatchStatus.SCHEDULED,
    val code: String = "",
    val minute: Int? = null,
    val extra: Int? = null,
    val clock: String? = null,
    val league: League,
    val home: Team,
    val away: Team,
    val homeScore: Int? = null,
    val awayScore: Int? = null,
    val periods: List<Period> = emptyList(),
    val homeReds: Int = 0,
    val awayReds: Int = 0,
    val winner: String? = null,
) {
    val isLive: Boolean get() = status == MatchStatus.LIVE || status == MatchStatus.BREAK
    val isFinished: Boolean get() = status == MatchStatus.FINISHED || status == MatchStatus.AWARDED
    val isUpcoming: Boolean get() = status == MatchStatus.SCHEDULED
    val hasScore: Boolean get() = homeScore != null && awayScore != null
    val sportType: Sport get() = Sport.of(sport)
}

@Serializable
enum class EventType {
    GOAL, PENALTY_GOAL, OWN_GOAL, PENALTY_MISSED, YELLOW, SECOND_YELLOW, RED,
    SUBSTITUTION, VAR, SCORE, PENALTY_TIME, OTHER,
}

@Serializable
data class MatchEvent(
    val type: EventType = EventType.OTHER,
    val side: String,
    val shootout: Boolean = false,
    val minute: Int? = null,
    val extra: Int? = null,
    val period: String? = null,
    val player: String? = null,
    val playerId: String? = null,
    val assist: String? = null,
    val assistId: String? = null,
    val detail: String? = null,
    val homeScore: Int? = null,
    val awayScore: Int? = null,
) {
    val isHome: Boolean get() = side == "home"
}

@Serializable
data class Stat(val key: String, val home: String, val away: String)

@Serializable
data class LineupPlayer(
    val id: String? = null,
    val name: String,
    val number: Int? = null,
    val position: String? = null,
    val grid: String? = null,
)

@Serializable
data class Lineup(
    val side: String,
    val formation: String? = null,
    val coach: String? = null,
    val starters: List<LineupPlayer> = emptyList(),
    val substitutes: List<LineupPlayer> = emptyList(),
)

@Serializable
data class RatedPlayer(
    val id: String? = null,
    val name: String,
    val photo: String? = null,
    val number: Int? = null,
    val position: String? = null,
    val rating: Double,
    val minutes: Int? = null,
    val goals: Int = 0,
    val assists: Int = 0,
)

@Serializable
data class TeamRatings(val side: String, val average: Double? = null, val players: List<RatedPlayer> = emptyList())

@Serializable
data class MatchList(val updatedAt: Long = 0, val stale: Boolean = false, val matches: List<Match> = emptyList())

@Serializable
data class MatchDetail(
    val updatedAt: Long = 0,
    val stale: Boolean = false,
    val match: Match,
    val venue: String? = null,
    val referee: String? = null,
    val events: List<MatchEvent> = emptyList(),
    val statistics: List<Stat> = emptyList(),
    val lineups: List<Lineup> = emptyList(),
    val ratings: List<TeamRatings> = emptyList(),
) {
    fun lineup(side: String) = lineups.firstOrNull { it.side == side }
    fun rating(side: String) = ratings.firstOrNull { it.side == side }

    /** Maçın en iyisi: en yüksek puanlı oyuncu, eşitlikte gol ve asist katkısı belirler. */
    val bestPlayer: Pair<String, RatedPlayer>?
        get() = ratings.flatMap { t -> t.players.map { t.side to it } }
            .maxWithOrNull(compareBy({ it.second.rating }, { it.second.goals * 2 + it.second.assists }))
}

@Serializable
data class HeadToHead(
    val homeWins: Int = 0,
    val draws: Int = 0,
    val awayWins: Int = 0,
    val matches: List<Match> = emptyList(),
)

@Serializable
data class LeagueList(val leagues: List<League> = emptyList())

@Serializable
data class StandingRow(
    val rank: Int = 0,
    val team: Team,
    val played: Int? = null,
    val win: Int? = null,
    val draw: Int? = null,
    val lose: Int? = null,
    val scored: Int? = null,
    val conceded: Int? = null,
    val points: String? = null,
    val form: String? = null,
    val note: String? = null,
)

@Serializable
data class StandingGroup(val name: String = "", val rows: List<StandingRow> = emptyList())

@Serializable
data class Standings(val league: League, val groups: List<StandingGroup> = emptyList())

@Serializable
data class LeagueMatches(
    val league: League,
    val updatedAt: Long = 0,
    val stale: Boolean = false,
    val matches: List<Match> = emptyList(),
)

@Serializable
data class LeagueTeams(val league: League, val teams: List<Team> = emptyList())

@Serializable
data class Scorer(
    val id: String,
    val name: String,
    val photo: String? = null,
    val team: Team,
    val goals: Int = 0,
    val assists: Int = 0,
    val penalties: Int = 0,
    val played: Int = 0,
)

@Serializable
data class Scorers(val league: League, val scorers: List<Scorer> = emptyList())

@Serializable
data class SquadPlayer(
    val id: String,
    val name: String,
    val photo: String? = null,
    val number: Int? = null,
    val position: String? = null,
    val age: Int? = null,
)

@Serializable
data class TeamDetail(
    val updatedAt: Long = 0,
    val stale: Boolean = false,
    val team: Team,
    val country: String? = null,
    val founded: Int? = null,
    val venue: String? = null,
    val recent: List<Match> = emptyList(),
    val upcoming: List<Match> = emptyList(),
    val squad: List<SquadPlayer> = emptyList(),
)

@Serializable
data class PlayerSeason(
    val league: String,
    val season: String = "",
    val team: Team,
    val played: Int = 0,
    val goals: Int = 0,
    val assists: Int = 0,
    val yellow: Int = 0,
    val red: Int = 0,
    val rating: Double? = null,
)

@Serializable
data class PlayerDetail(
    val updatedAt: Long = 0,
    val stale: Boolean = false,
    val id: String,
    val name: String,
    val photo: String? = null,
    val nationality: String? = null,
    val age: Int? = null,
    val height: String? = null,
    val weight: String? = null,
    val position: String? = null,
    val seasons: List<PlayerSeason> = emptyList(),
)

@Serializable
data class PlayerRef(val id: String, val name: String, val photo: String? = null, val country: String? = null)

@Serializable
data class SearchResult(
    val teams: List<Team> = emptyList(),
    val players: List<PlayerRef> = emptyList(),
    val leagues: List<League> = emptyList(),
)

@Serializable
data class LiveCounts(val counts: Map<String, Int> = emptyMap())

@Serializable
data class SportInfo(val key: String, val available: Boolean = false)

@Serializable
data class ServerMeta(
    val sports: List<SportInfo> = emptyList(),
    val notifications: Boolean = false,
    val liveSeconds: Int = 20,
)
