package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import java.io.File
import kotlin.coroutines.CoroutineContext

internal class RoomMapRegionStore(
    private val database: PawTraceDatabase,
    private val io: CoroutineContext,
) : MapRegionStore {
    private val dao = database.regions()

    override val regions: Flow<List<OfflineRegion>> =
        dao.observeAll().distinctUntilChanged().map { rows -> rows.map { it.toModel() } }

    override suspend fun save(region: OfflineRegion): AppResult<Unit> =
        database.write("save region") {
            dao.upsert(region.toEntity())
            DONE
        }

    /** The file goes first: if it can not be deleted, the region stays and the user can try again. */
    override suspend fun delete(id: RegionId): AppResult<Unit> =
        guarded("delete region") {
            val region = dao.find(id.value)
            when {
                region == null -> notFound("region")
                !deleteFile(region.filePath) -> AppResult.Err(AppError.Storage("delete region"))
                else -> dao.delete(id.value).orNotFound("region")
            }
        }

    private suspend fun deleteFile(path: String?): Boolean =
        withContext(io) {
            val file = path?.let(::File)
            file == null || file.delete() || !file.exists()
        }
}
