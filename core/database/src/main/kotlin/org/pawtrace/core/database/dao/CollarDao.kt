package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.CollarAdministratorsEntity
import org.pawtrace.core.database.entity.CollarBluetoothEntity
import org.pawtrace.core.database.entity.OwnedCollarEntity

/** Whose each collar is, and which gateways it obeys. */
@Dao
internal interface CollarDao {
    @Query("SELECT * FROM owned_collar ORDER BY nodeNum")
    fun observeAll(): Flow<List<OwnedCollarEntity>>

    @Query("SELECT * FROM owned_collar WHERE nodeNum = :nodeNum")
    suspend fun find(nodeNum: Long): OwnedCollarEntity?

    @Upsert
    suspend fun upsert(collar: OwnedCollarEntity)

    @Query("SELECT * FROM collar_administrators")
    fun observeAdministrators(): Flow<List<CollarAdministratorsEntity>>

    @Upsert
    suspend fun upsertAdministrators(administrators: CollarAdministratorsEntity)

    @Query("SELECT * FROM collar_bluetooth")
    fun observeBluetooth(): Flow<List<CollarBluetoothEntity>>

    @Upsert
    suspend fun upsertBluetooth(bluetooth: CollarBluetoothEntity)
}
