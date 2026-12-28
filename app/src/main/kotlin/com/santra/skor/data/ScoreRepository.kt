package com.santra.skor.data

import com.santra.domain.HeadToHead
import com.santra.domain.League
import com.santra.domain.LeagueMatches
import com.santra.domain.LeagueTeams
import com.santra.domain.LiveCounts
import com.santra.domain.MatchDetail
import com.santra.domain.MatchList
import com.santra.domain.PlayerDetail
import com.santra.domain.RefreshPolicy
import com.santra.domain.Scorers
import com.santra.domain.SearchResult
import com.santra.domain.Sport
import com.santra.domain.Standings
import com.santra.domain.TeamDetail
import com.santra.skor.data.local.PayloadDao
import com.santra.skor.data.local.PayloadEntity
import com.santra.skor.data.local.Settings
import com.santra.skor.data.local.SettingsStore
import com.santra.skor.data.remote.AppError
import com.santra.skor.data.remote.DemoSource
import com.santra.skor.data.remote.HttpSource
import com.santra.skor.data.remote.NetworkMonitor
import com.santra.skor.data.remote.NoServerException
import com.santra.skor.data.remote.RemoteSource
import com.santra.skor.notify.LocalAlertEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bir ekranın veri durumu. [data] hata olsa da son bilinen değeri taşır,
 * böylece bağlantı kesilince ekran boşalmaz.
 */
data class Resource<T>(
    val data: T? = null,
    val savedAt: Long = 0,
    val loading: Boolean = true,
    val error: AppError? = null,
) {
    val firstLoad: Boolean get() = data == null && loading
}

/** Elle yenileme isteklerini ekranlardan veri akışına taşır. */
class Refresher {
    internal val signal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    fun refresh() { signal.tryEmit(Unit) }
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ScoreRepository @Inject constructor(
    private val http: HttpSource,
    private val demo: DemoSource,
    private val payloads: PayloadDao,
    private val settings: SettingsStore,
    private val network: NetworkMonitor,
    private val alerts: LocalAlertEngine,
    private val json: Json,
) {
    private data class Origin(val space: String, val url: String?, val refresh: Int, val saver: Boolean)

    private val origin: Flow<Origin> = settings.settings
        .map { Origin(it.space, it.serverUrl, it.refreshSeconds, it.dataSaver) }
        .distinctUntilChanged()

    fun source(s: Settings): RemoteSource = if (s.demo) demo else http

    private suspend fun source(o: Origin): RemoteSource = when {
        o.space == "demo" -> demo
        o.url == null -> throw NoServerException()
        else -> http
    }

    fun matches(sport: Sport, date: LocalDate, refresher: Refresher): Flow<Resource<MatchList>> =
        stream("matches|${sport.key}|$date", MatchList.serializer(), refresher,
            wait = { o, list -> RefreshPolicy.delaySeconds(o.refresh, o.saver, list?.matches.orEmpty().any { it.isLive }, date == LocalDate.now()) },
            onFresh = { old, new -> if (date == LocalDate.now()) alerts.onMatches(old?.matches.orEmpty(), new.matches) },
        ) { it.matches(sport, date) }

    fun match(sport: Sport, id: String, refresher: Refresher): Flow<Resource<MatchDetail>> =
        stream("match|${sport.key}|$id", MatchDetail.serializer(), refresher,
            wait = { o, d ->
                val m = d?.match
                val soon = m != null && m.isUpcoming && m.startTs * 1000 - System.currentTimeMillis() < 3_600_000
                RefreshPolicy.delaySeconds(o.refresh, o.saver, m?.isLive == true, m?.isLive == true || soon)
            },
        ) { it.match(sport, id) }

    fun liveCounts(refresher: Refresher): Flow<Resource<LiveCounts>> =
        stream("live-counts", LiveCounts.serializer(), refresher,
            wait = { o, _ -> if (o.refresh == RefreshPolicy.MANUAL) null else if (o.saver) 180 else 60 },
        ) { it.liveCounts() }

    fun headToHead(sport: Sport, home: String, away: String, refresher: Refresher): Flow<Resource<HeadToHead>> =
        stream("h2h|${sport.key}|$home|$away", HeadToHead.serializer(), refresher) { it.headToHead(sport, home, away) }

    fun standings(league: League, refresher: Refresher): Flow<Resource<Standings>> =
        stream("standings|${league.sport}|${league.id}", Standings.serializer(), refresher) { it.standings(league) }

    fun leagueMatches(league: League, refresher: Refresher): Flow<Resource<LeagueMatches>> =
        stream("league-matches|${league.sport}|${league.id}", LeagueMatches.serializer(), refresher) { it.leagueMatches(league) }

    fun leagueTeams(league: League, refresher: Refresher): Flow<Resource<LeagueTeams>> =
        stream("league-teams|${league.sport}|${league.id}", LeagueTeams.serializer(), refresher) { it.leagueTeams(league) }

    fun scorers(league: League, refresher: Refresher): Flow<Resource<Scorers>> =
        stream("scorers|${league.sport}|${league.id}", Scorers.serializer(), refresher) { it.scorers(league) }

    fun team(sport: Sport, id: String, refresher: Refresher): Flow<Resource<TeamDetail>> =
        stream("team|${sport.key}|$id", TeamDetail.serializer(), refresher) { it.team(sport, id) }

    fun player(sport: Sport, id: String, refresher: Refresher): Flow<Resource<PlayerDetail>> =
        stream("player|${sport.key}|$id", PlayerDetail.serializer(), refresher) { it.player(sport, id) }

    suspend fun search(sport: Sport, query: String): SearchResult = withContext(Dispatchers.IO) {
        source(origin.first()).search(sport, query)
    }

    suspend fun matchOnce(sport: Sport, id: String): MatchDetail? = withContext(Dispatchers.IO) {
        try {
            source(origin.first()).match(sport, id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    suspend fun cacheSize(): Long = payloads.size()
    suspend fun clearCache() = payloads.clear()

    /** Üç haftadan eski yanıtlar açılışta silinir. */
    suspend fun trim() = payloads.deleteOlder(System.currentTimeMillis() - 21L * 86_400_000)

    /**
     * Önce kayıtlı yanıtı, sonra tazesini yayar ve [wait] saniyede bir yeniler. Akış yalnızca ekran
     * görünürken toplandığı için arka planda istek gitmez. İnternet geri gelince hemen yenilenir.
     */
    private fun <T> stream(
        key: String,
        serializer: KSerializer<T>,
        refresher: Refresher,
        wait: (Origin, T?) -> Int? = { _, _ -> null },
        onFresh: suspend (old: T?, new: T) -> Unit = { _, _ -> },
        fetch: suspend (RemoteSource) -> T,
    ): Flow<Resource<T>> = origin.flatMapLatest { o ->
        flow {
            val cacheKey = "${o.space}|$key"
            val cached = read(cacheKey, serializer)
            var state = Resource(cached?.first, cached?.second ?: 0)
            emit(state)
            val manual = refresher.signal.map { true }
            val reconnected = network.online.drop(1).filter { it }.map { false }
            while (true) {
                state = try {
                    val value = fetch(source(o))
                    val old = state.data
                    write(cacheKey, serializer, value)
                    onFresh(old, value)
                    Resource(value, System.currentTimeMillis(), loading = false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    state.copy(loading = false, error = AppError.of(e))
                }
                emit(state)
                val seconds = wait(o, state.data)
                val signals = merge(manual, reconnected)
                val byHand = if (seconds == null) signals.first() else withTimeoutOrNull(seconds * 1000L) { signals.first() }
                if (byHand == true) emit(state.copy(loading = true))
            }
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun <T> read(key: String, serializer: KSerializer<T>): Pair<T, Long>? =
        payloads.get(key)?.let { p -> runCatching { json.decodeFromString(serializer, p.json) to p.savedAt }.getOrNull() }

    private suspend fun <T> write(key: String, serializer: KSerializer<T>, value: T) =
        payloads.put(PayloadEntity(key, json.encodeToString(serializer, value), System.currentTimeMillis()))
}
