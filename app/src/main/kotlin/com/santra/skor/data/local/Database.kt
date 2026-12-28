package com.santra.skor.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import com.santra.domain.League
import com.santra.domain.LeaguePref
import kotlinx.coroutines.flow.Flow

/** Çevrimdışı gösterim için sunucudan alınan son yanıtlar. */
@Entity(tableName = "payload")
data class PayloadEntity(@PrimaryKey val key: String, val json: String, val savedAt: Long)

/** [space], gerçek veri ile demo verisinin tercihlerini birbirinden ayırır. */
@Entity(tableName = "league_pref", primaryKeys = ["space", "sport", "leagueId"])
data class LeaguePrefEntity(
    val space: String,
    val sport: String,
    val leagueId: String,
    val name: String,
    val country: String,
    val logo: String?,
    val flag: String?,
    val season: String?,
    val priority: Int?,
    val added: Boolean,
    val favorite: Boolean,
    val hidden: Boolean,
    val position: Int,
) {
    fun toDomain() = LeaguePref(
        League(sport, leagueId, name, country, logo, flag, season, null, priority), added, favorite, hidden, position,
    )
}

fun LeaguePref.toEntity(space: String) = LeaguePrefEntity(
    space, league.sport, league.id, league.name, league.country, league.logo, league.flag, league.season,
    league.priority, added, favorite, hidden, position,
)

object FavoriteKind {
    const val TEAM = "team"
    const val PLAYER = "player"
    const val MATCH = "match"
}

/**
 * [alerts]: virgülle ayrılmış bildirim türleri; `null` genel ayarı kullanır, boş metin bildirimi kapatır.
 * [snapshot]: favori maçın son bilinen hâli (JSON).
 */
@Entity(tableName = "favorite", primaryKeys = ["space", "kind", "sport", "id"])
data class FavoriteEntity(
    val space: String,
    val kind: String,
    val sport: String,
    val id: String,
    val title: String,
    val subtitle: String?,
    val image: String?,
    val startTs: Long,
    val addedAt: Long,
    val alerts: String?,
    val snapshot: String?,
)

@Entity(tableName = "notice")
data class NoticeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val title: String,
    val body: String,
    val sport: String,
    val matchId: String,
    val at: Long,
    val seen: Boolean,
)

@Dao
interface PayloadDao {
    @Query("SELECT * FROM payload WHERE `key` = :key")
    suspend fun get(key: String): PayloadEntity?

    @Upsert
    suspend fun put(entity: PayloadEntity)

    @Query("DELETE FROM payload WHERE savedAt < :before")
    suspend fun deleteOlder(before: Long)

    @Query("DELETE FROM payload")
    suspend fun clear()

    @Query("SELECT COALESCE(SUM(LENGTH(json)), 0) FROM payload")
    suspend fun size(): Long
}

@Dao
interface LeaguePrefDao {
    @Query("SELECT * FROM league_pref WHERE space = :space AND sport = :sport")
    fun observe(space: String, sport: String): Flow<List<LeaguePrefEntity>>

    @Query("SELECT * FROM league_pref WHERE space = :space AND sport = :sport")
    suspend fun all(space: String, sport: String): List<LeaguePrefEntity>

    @Query("SELECT * FROM league_pref WHERE space = :space AND favorite = 1 ORDER BY sport, position, name")
    fun favorites(space: String): Flow<List<LeaguePrefEntity>>

    @Upsert
    suspend fun put(entities: List<LeaguePrefEntity>)
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorite WHERE space = :space ORDER BY addedAt DESC")
    fun observe(space: String): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorite WHERE space = :space AND kind = :kind AND sport = :sport AND id = :id")
    suspend fun get(space: String, kind: String, sport: String, id: String): FavoriteEntity?

    @Upsert
    suspend fun put(entity: FavoriteEntity)

    @Query("DELETE FROM favorite WHERE space = :space AND kind = :kind AND sport = :sport AND id = :id")
    suspend fun delete(space: String, kind: String, sport: String, id: String)

    @Query("UPDATE favorite SET alerts = :alerts WHERE space = :space AND kind = :kind AND sport = :sport AND id = :id")
    suspend fun setAlerts(space: String, kind: String, sport: String, id: String, alerts: String?)

    @Query("UPDATE favorite SET snapshot = :snapshot, startTs = :startTs WHERE space = :space AND kind = 'match' AND sport = :sport AND id = :id")
    suspend fun setSnapshot(space: String, sport: String, id: String, snapshot: String, startTs: Long)
}

@Dao
interface NoticeDao {
    @Query("SELECT * FROM notice ORDER BY at DESC, id DESC LIMIT 200")
    fun observe(): Flow<List<NoticeEntity>>

    @Query("SELECT COUNT(*) FROM notice WHERE seen = 0")
    fun unseen(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(entity: NoticeEntity)

    @Query("UPDATE notice SET seen = 1 WHERE seen = 0")
    suspend fun markSeen()

    @Query("DELETE FROM notice")
    suspend fun clear()

    @Query("DELETE FROM notice WHERE at < :before")
    suspend fun deleteOlder(before: Long)
}

@Database(
    entities = [PayloadEntity::class, LeaguePrefEntity::class, FavoriteEntity::class, NoticeEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class SantraDatabase : RoomDatabase() {
    abstract fun payloads(): PayloadDao
    abstract fun leaguePrefs(): LeaguePrefDao
    abstract fun favorites(): FavoriteDao
    abstract fun notices(): NoticeDao
}
