package org.pawtrace.app.world

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.database.PawTraceStorage
import org.pawtrace.core.location.PhoneHeadingSource
import org.pawtrace.core.location.PhoneLocationSource
import javax.inject.Inject
import javax.inject.Singleton

/** The animals of the user. It lasts as long as the process, because the database is opened only once. */
@Singleton
class CollarWorld
    @Inject
    constructor(
        @ApplicationContext context: Context,
        dispatchers: DispatcherProvider,
        clock: Clock,
    ) {
        private val phone = PhoneLocationSource(context)

        val world =
            World(
                id = "collars",
                storage = PawTraceStorage.open(context, dispatchers.io),
                gateway = NoGateway,
                locations = phone,
                headings = PhoneHeadingSource(context, phone::lastKnown, clock),
                isSimulated = false,
            )
    }
