package com.santra.skor.data.remote

import com.santra.domain.HeadToHead
import com.santra.domain.LeagueList
import com.santra.domain.LeagueMatches
import com.santra.domain.LeagueTeams
import com.santra.domain.LiveCounts
import com.santra.domain.MatchDetail
import com.santra.domain.MatchList
import com.santra.domain.PlayerDetail
import com.santra.domain.Scorers
import com.santra.domain.SearchResult
import com.santra.domain.ServerMeta
import com.santra.domain.Standings
import com.santra.domain.TeamDetail
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/** Santra sunucusunun uç noktaları. Uygulama veri sağlayıcısıyla hiçbir zaman doğrudan konuşmaz. */
interface SantraApi {
    @GET("v1/meta")
    suspend fun meta(): ServerMeta

    @GET("v1/live-counts")
    suspend fun liveCounts(@Query("tz") tz: String): LiveCounts

    @GET("v1/matches")
    suspend fun matches(@Query("sport") sport: String, @Query("date") date: String, @Query("tz") tz: String): MatchList

    @GET("v1/match/{sport}/{id}")
    suspend fun match(@Path("sport") sport: String, @Path("id") id: String): MatchDetail

    @GET("v1/h2h")
    suspend fun headToHead(@Query("sport") sport: String, @Query("home") home: String, @Query("away") away: String): HeadToHead

    @GET("v1/leagues")
    suspend fun leagues(@Query("sport") sport: String): LeagueList

    @GET("v1/league/{sport}/{id}/standings")
    suspend fun standings(@Path("sport") sport: String, @Path("id") id: String): Standings

    @GET("v1/league/{sport}/{id}/matches")
    suspend fun leagueMatches(@Path("sport") sport: String, @Path("id") id: String): LeagueMatches

    @GET("v1/league/{sport}/{id}/teams")
    suspend fun leagueTeams(@Path("sport") sport: String, @Path("id") id: String): LeagueTeams

    @GET("v1/league/{sport}/{id}/scorers")
    suspend fun scorers(@Path("sport") sport: String, @Path("id") id: String): Scorers

    @GET("v1/team/{sport}/{id}")
    suspend fun team(@Path("sport") sport: String, @Path("id") id: String): TeamDetail

    @GET("v1/player/{sport}/{id}")
    suspend fun player(@Path("sport") sport: String, @Path("id") id: String): PlayerDetail

    @GET("v1/search")
    suspend fun search(@Query("sport") sport: String, @Query("q") query: String): SearchResult
}
