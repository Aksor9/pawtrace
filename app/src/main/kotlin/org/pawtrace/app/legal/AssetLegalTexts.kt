package org.pawtrace.app.legal

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.domain.legal.LegalTexts
import org.pawtrace.core.domain.legal.ThirdPartyWork
import java.io.IOException
import javax.inject.Inject

/**
 * The libraries come from the report that the build writes with the real dependencies of the app, so nobody has
 * to keep a list. `works.json` has the rest: fonts, icons and what a library does not say.
 */
class AssetLegalTexts
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val dispatchers: DispatcherProvider,
    ) : LegalTexts {
        private val assets = context.assets
        private val json = Json { ignoreUnknownKeys = true }

        override val appLicense: String = textOf("GPL-3.0")

        override suspend fun works(): AppResult<List<ThirdPartyWork>> =
            reading {
                val notices = assets.list(NOTICES).orEmpty().toSet()
                val libraries = json.decodeFromString<List<Library>>(open(LIBRARIES)).map { it.work(notices) }
                val others = json.decodeFromString<List<OtherWork>>(open(OTHERS)).map(OtherWork::work)
                // A library with one part for all the platforms and another one for Android is only one.
                (libraries + others)
                    .distinctBy { it.name to it.version }
                    .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, ThirdPartyWork::name))
            }

        override suspend fun read(text: String): AppResult<String> = reading { open(text) }

        private fun open(path: String): String = assets.open(path).bufferedReader().use { it.readText() }

        private suspend fun <T> reading(block: () -> T): AppResult<T> =
            withContext(dispatchers.io) {
                try {
                    AppResult.Ok(block())
                } catch (_: IOException) {
                    AppResult.Err(AppError.Storage("licenses"))
                } catch (_: SerializationException) {
                    AppResult.Err(AppError.Storage("licenses"))
                }
            }
    }

private const val LIBRARIES = "legal/libraries.json"
private const val OTHERS = "legal/works.json"
internal const val NOTICES = "legal/notices"

internal fun textOf(license: String) = "legal/$license.txt"
