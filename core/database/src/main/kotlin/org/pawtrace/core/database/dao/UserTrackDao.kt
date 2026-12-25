package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.UserTrackPointEntity

@Dao
internal interface UserTrackDao {
    @Query("SELECT * FROM user_track_point WHERE outingId = :outingId ORDER BY time")
    fun observe(outingId: String): Flow<List<UserTrackPointEntity>>

    @Query("SELECT MAX(id) FROM user_track_point WHERE outingId = :outingId")
    fun observeLast(outingId: String): Flow<Long?>

    @Query("SELECT * FROM user_track_point WHERE outingId = :outingId AND id > :after ORDER BY id")
    suspend fun after(
        outingId: String,
        after: Long,
    ): List<UserTrackPointEntity>

    /** Nothing happens with those of a moment that it already has. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(points: List<UserTrackPointEntity>)

    /** By the primary key, so each page costs the same. */
    @Query("SELECT * FROM user_track_point WHERE id > :after ORDER BY id LIMIT :limit")
    suspend fun page(
        after: Long,
        limit: Int,
    ): List<UserTrackPointEntity>
}
