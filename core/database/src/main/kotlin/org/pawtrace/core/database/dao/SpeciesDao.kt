package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.SpeciesEntity

@Dao
internal interface SpeciesDao {
    @Query("SELECT * FROM species ORDER BY name")
    fun observeAll(): Flow<List<SpeciesEntity>>

    @Upsert
    suspend fun upsert(species: List<SpeciesEntity>)

    @Query("SELECT EXISTS (SELECT 1 FROM species WHERE id = :id)")
    suspend fun exists(id: String): Boolean

    @Query("SELECT EXISTS (SELECT 1 FROM subject WHERE speciesId = :id)")
    suspend fun isInUse(id: String): Boolean

    @Query("DELETE FROM species WHERE id = :id")
    suspend fun delete(id: String): Int
}
