package com.santra.skor.data.remote

import com.santra.domain.DemoData
import com.santra.domain.HeadToHead
import com.santra.domain.League
import com.santra.domain.LeagueMatches
import com.santra.domain.LeagueTeams
import com.santra.domain.LiveCounts
import com.santra.domain.MatchDetail
import com.santra.domain.MatchList
import com.santra.domain.PlayerDetail
import com.santra.domain.Scorers
import com.santra.domain.SearchResult
import com.santra.domain.Sport
import com.santra.domain.Standings
import com.santra.domain.TeamDetail
import java.time.LocalDate
import java.time.ZoneId

/** Ekranların veri kaynağı: gerçek sunucu ya da açıkça etiketlenen demo verisi. */
interface RemoteSource {
    suspend fun liveCounts(): LiveCounts
    suspend fun matches(sport: Sport, date: LocalDate): MatchList
    suspend fun match(sport: Sport, id: String): MatchDetail
    suspend fun headToHead(sport: Sport, home: String, away: String): HeadToHead
    suspend fun leagues(sport: Sport): List<League>
    suspend fun standings(league: League): Standings
    suspend fun leagueMatches(league: League): LeagueMatches
    suspend fun leagueTeams(league: League): LeagueTeams
    suspend fun scorers(league: League): Scorers
    suspend fun team(sport: Sport, id: String): TeamDetail
    suspend fun player(sport: Sport, id: String): PlayerDetail
    suspend fun search(sport: Sport, query: String): SearchResult
}

class HttpSource(private val api: SantraApi) : RemoteSource {
    private val tz: String get() = ZoneId.systemDefault().id

    override suspend fun liveCounts() = api.liveCounts(tz)
    override suspend fun matches(sport: Sport, date: LocalDate) = api.matches(sport.key, date.toString(), tz)
    override suspend fun match(sport: Sport, id: String) = api.match(sport.key, id)
    override suspend fun headToHead(sport: Sport, home: String, away: String) = api.headToHead(sport.key, home, away)
    override suspend fun leagues(sport: Sport) = api.leagues(sport.key).leagues
    override suspend fun standings(league: League) = api.standings(league.sport, league.id)
    override suspend fun leagueMatches(league: League) = api.leagueMatches(league.sport, league.id)
    override suspend fun leagueTeams(league: League) = api.leagueTeams(league.sport, league.id)
    override suspend fun scorers(league: League) = api.scorers(league.sport, league.id)
    override suspend fun team(sport: Sport, id: String) = api.team(sport.key, id)
    override suspend fun player(sport: Sport, id: String) = api.player(sport.key, id)
    override suspend fun search(sport: Sport, query: String) = api.search(sport.key, query)
}

class DemoSource(private val demo: DemoData) : RemoteSource {
    override suspend fun liveCounts() = demo.liveCounts()
    override suspend fun matches(sport: Sport, date: LocalDate) =
        MatchList(updatedAt = System.currentTimeMillis(), matches = demo.matches(sport, date))
    override suspend fun match(sport: Sport, id: String) = demo.detail(sport, id) ?: throw NotFoundException()
    override suspend fun headToHead(sport: Sport, home: String, away: String) = demo.headToHead(sport, home, away)
    override suspend fun leagues(sport: Sport) = demo.leagues(sport)
    override suspend fun standings(league: League) = demo.standings(league)
    override suspend fun leagueMatches(league: League) = demo.leagueMatches(league)
    override suspend fun leagueTeams(league: League) = demo.leagueTeams(league)
    override suspend fun scorers(league: League) = demo.scorers(league)
    override suspend fun team(sport: Sport, id: String) = demo.team(sport, id) ?: throw NotFoundException()
    override suspend fun player(sport: Sport, id: String) = demo.player(id) ?: throw NotFoundException()
    override suspend fun search(sport: Sport, query: String) = demo.search(sport, query)
}
