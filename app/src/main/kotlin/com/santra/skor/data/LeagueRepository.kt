package com.santra.skor.data

import com.santra.domain.LeagueOrganizer
import com.santra.domain.LeaguePref
import com.santra.domain.Sport
import com.santra.skor.data.local.LeaguePrefDao
import com.santra.skor.data.local.SettingsStore
import com.santra.skor.data.local.toEntity
import com.santra.skor.data.remote.AppError
import com.santra.skor.data.remote.NoServerException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Lig düzeninin kalıcı kaydı. Her değişiklik anında Room'a yazılır. */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class LeagueRepository @Inject constructor(
    private val dao: LeaguePrefDao,
    private val scores: ScoreRepository,
    private val settings: SettingsStore,
) {
    private val lock = Mutex()
    private val syncedAt = HashMap<String, Long>()

    private val space: Flow<String> = settings.settings.map { it.space }.distinctUntilChanged()

    fun prefs(sport: Sport): Flow<List<LeaguePref>> = space
        .flatMapLatest { dao.observe(it, sport.key) }
        .map { rows -> rows.map { it.toDomain() } }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    fun favorites(): Flow<List<LeaguePref>> = space
        .flatMapLatest { dao.favorites(it) }
        .map { rows -> rows.map { it.toDomain() } }

    /** Lig kataloğunu günde bir yeniler. Dönen değer yalnızca başarısızlıkta doludur. */
    suspend fun sync(sport: Sport, force: Boolean = false): AppError? = withContext(Dispatchers.IO) {
        val current = settings.settings.first()
        val key = "${current.space}|${current.serverUrl}|${sport.key}"
        val fresh = System.currentTimeMillis() - (syncedAt[key] ?: 0) < 86_400_000
        if (fresh && !force) return@withContext null
        try {
            if (!current.demo && current.serverUrl == null) throw NoServerException()
            val catalog = scores.source(current).leagues(sport)
            if (catalog.isNotEmpty()) {
                change(current.space, sport) { saved -> LeagueOrganizer.merge(catalog, saved) }
                syncedAt[key] = System.currentTimeMillis()
            }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppError.of(e)
        }
    }

    suspend fun edit(sport: Sport, transform: (List<LeaguePref>) -> List<LeaguePref>) =
        withContext(Dispatchers.IO) { change(settings.settings.first().space, sport, transform) }

    private suspend fun change(space: String, sport: Sport, transform: (List<LeaguePref>) -> List<LeaguePref>) = lock.withLock {
        val before = dao.all(space, sport.key)
        val known = before.associateBy { it.leagueId }
        val changed = transform(before.map { it.toDomain() }).map { it.toEntity(space) }.filter { known[it.leagueId] != it }
        if (changed.isNotEmpty()) dao.put(changed)
    }
}
