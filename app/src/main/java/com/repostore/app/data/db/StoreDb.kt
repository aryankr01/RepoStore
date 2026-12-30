package com.repostore.app.data.db

import androidx.room.*
import com.repostore.app.domain.*
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity data class RepoEntity(
    @PrimaryKey val id: String, val description: String?, val stars: Long,
    val license: String?, val pushedAt: String?, val avatar: String,
    val status: ApkStatus = ApkStatus.Unknown, val checkedAt: Long = 0
)
@Entity(primaryKeys = ["repoId","tag"])
data class ReleaseEntity(
    val repoId: String, val tag: String, val name: String?, val body: String?,
    val publishedAt: String?, val prerelease: Boolean, val assetsJson: String
) {
    fun release() = Release(tag, Json.decodeFromString(assetsJson), name, body, publishedAt, prerelease)
}
@Entity data class InstalledAppEntity(@PrimaryKey val repoId: String, val packageName: String,
    val installedTag: String, val installedAt: Long)
@Entity data class SearchHistoryEntity(@PrimaryKey val query: String, val time: Long)
@Entity data class EtagEntity(@PrimaryKey val url: String, val etag: String?, val body: String, val time: Long)
@Entity data class AppPrefEntity(@PrimaryKey val repoId: String, val skipped: String? = null, val ignored: Boolean = false)
@Entity data class PendingInstall(@PrimaryKey val sessionId: Int, val repoId: String, val packageName: String, val tag: String)

@Dao abstract class StoreDao {
    @Query("SELECT * FROM RepoEntity") abstract fun repos(): Flow<List<RepoEntity>>
    @Query("SELECT * FROM RepoEntity WHERE id=:id") abstract suspend fun repo(id: String): RepoEntity?
    @Query("SELECT * FROM InstalledAppEntity ORDER BY installedAt DESC") abstract fun installed(): Flow<List<InstalledAppEntity>>
    @Query("SELECT * FROM AppPrefEntity") abstract fun prefs(): Flow<List<AppPrefEntity>>
    @Query("SELECT * FROM ReleaseEntity ORDER BY publishedAt DESC") abstract fun releases(): Flow<List<ReleaseEntity>>
    @Query("SELECT * FROM SearchHistoryEntity ORDER BY time DESC LIMIT 10") abstract fun history(): Flow<List<SearchHistoryEntity>>
    @Query("SELECT * FROM EtagEntity WHERE url=:url") abstract suspend fun cached(url: String): EtagEntity?
    @Query("SELECT * FROM PendingInstall WHERE sessionId=:id") abstract suspend fun pending(id: Int): PendingInstall?
    @Query("DELETE FROM PendingInstall WHERE sessionId=:id") abstract suspend fun finish(id: Int)
    @Query("DELETE FROM ReleaseEntity WHERE repoId=:id") abstract suspend fun removeReleases(id: String)
    @Query("DELETE FROM SearchHistoryEntity WHERE query NOT IN (SELECT query FROM SearchHistoryEntity ORDER BY time DESC LIMIT 10)")
    abstract suspend fun trim()
    @Query("DELETE FROM SearchHistoryEntity") abstract suspend fun clearHistory()
    @Query("DELETE FROM EtagEntity") abstract suspend fun clearCache()
    @Query("DELETE FROM RepoEntity WHERE id NOT IN (SELECT repoId FROM InstalledAppEntity)") abstract suspend fun clearRepos()
    @Query("DELETE FROM ReleaseEntity WHERE repoId NOT IN (SELECT repoId FROM InstalledAppEntity)") abstract suspend fun clearReleases()
    @Upsert abstract suspend fun put(row: InstalledAppEntity)
    @Upsert abstract suspend fun put(row: PendingInstall)
    @Upsert abstract suspend fun put(row: SearchHistoryEntity)
    @Upsert abstract suspend fun put(row: EtagEntity)
    @Upsert abstract suspend fun put(row: RepoEntity)
    @Upsert abstract suspend fun put(row: AppPrefEntity)
    @Upsert abstract suspend fun putReleases(rows: List<ReleaseEntity>)

    @Transaction open suspend fun clear() {
        clearHistory()
        clearCache()
        clearRepos()
        clearReleases()
    }

    @Transaction open suspend fun merge(rows: List<RepoEntity>) {
        for (row in rows) {
            val old = repo(row.id)
            put(if (old == null) row else row.copy(status = old.status, checkedAt = old.checkedAt))
        }
    }

    @Transaction open suspend fun classify(id: String, rows: List<ReleaseEntity>, apk: Boolean) {
        val old = repo(id) ?: return
        removeReleases(id)
        putReleases(rows)
        put(old.copy(status = if (apk) ApkStatus.HasApk else ApkStatus.NoApk, checkedAt = System.currentTimeMillis()))
    }
}

@Database(entities = [RepoEntity::class, ReleaseEntity::class, InstalledAppEntity::class,
    SearchHistoryEntity::class, EtagEntity::class, AppPrefEntity::class, PendingInstall::class],
    version = 1, exportSchema = false)
abstract class StoreDb : RoomDatabase() { abstract fun dao(): StoreDao }
