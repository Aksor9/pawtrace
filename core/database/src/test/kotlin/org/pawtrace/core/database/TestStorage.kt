package org.pawtrace.core.database

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import org.pawtrace.core.model.Node
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryPhotoStore

internal fun inMemoryDatabase(): PawTraceDatabase =
    Room
        .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), PawTraceDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()

internal fun PawTraceDatabase.storage() = PawTraceStorage(this, InMemoryPhotoStore(), Dispatchers.IO)

/** The subjects that the contracts mention. The database, unlike a fake, needs them to exist. */
internal suspend fun PawTraceStorage.withSubjects(): PawTraceStorage = with("nala", "bimba")

/** So that anybody else does not exist. */
internal suspend fun PawTraceStorage.withNala(): PawTraceStorage = with("nala")

private suspend fun PawTraceStorage.with(vararg names: String): PawTraceStorage {
    subjects.saveSpecies(Samples.DOG)
    names.forEach { subjects.save(Samples.subject(name = it)) }
    return this
}

/** A command needs the node that it is for. */
internal suspend fun PawTraceStorage.withNode(): PawTraceStorage = also { nodes.update(Node(Samples.NODE)) }
