package org.pawtrace.core.maps.catalogue

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.domain.repository.SecretName
import org.pawtrace.core.domain.repository.SecretStore
import org.pawtrace.core.model.DatedAddress
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import java.net.URLEncoder
import java.time.ZoneOffset
import kotlin.time.toJavaInstant

/**
 * One of the places where a source is, today. It is not a data class, because `toString` would show the key.
 *
 * @property name the address without the key of the user, so it can be stored.
 */
class SourceAddress internal constructor(
    val name: String,
    key: String,
) {
    /** It can have the key of the user, so it must not go to a log. */
    val url: String = name.replace(MapSource.KEY_PLACE, key)
}

/** Finds where a source can be downloaded from now, because its first address does not always work (REV-18). */
class SourceAddresses(
    private val secrets: SecretStore,
    private val clock: Clock,
) {
    /**
     * Tries the addresses of [source] in order until one works.
     *
     * @param preferred the name of the address where a download began. If it only fails for a moment, the others
     * are not tried, because the download would have to start again.
     */
    suspend fun <T> firstThatWorks(
        source: MapSource,
        preferred: String? = null,
        attempt: suspend (SourceAddress) -> AppResult<T>,
    ): AppResult<T> =
        keyOf(source).flatMap { key ->
            val began = preferred?.let { attempt(SourceAddress(it, key)) }
            if (began == null || (began.isOfOneAddress() && began != INTERRUPTED)) {
                tryAll(source) { attempt(SourceAddress(it, key)) }
            } else {
                began
            }
        }

    private suspend fun <T> tryAll(
        source: MapSource,
        attempt: suspend (String) -> AppResult<T>,
    ): AppResult<T> {
        val errors = ArrayList<AppError>()
        return source.urls.firstNotNullOfOrNull { url ->
            attemptDates(url, source.date, attempt)
                .takeUnless { it is AppResult.Err && it.isOfOneAddress() && errors.add(it.error) }
        } ?: AppResult.Err(errors.mostHopeful())
    }

    private fun AppResult<*>.isOfOneAddress() = this is AppResult.Err && error in OF_ONE_ADDRESS

    /** If something failed for a moment, that is what the user has to know: later it can work. */
    private fun List<AppError>.mostHopeful(): AppError = find { it == AppError.MapDownloadInterrupted } ?: first()

    /** If the address has a date, it tries the newest version that the server has. */
    private suspend fun <T> attemptDates(
        url: String,
        date: DatedAddress?,
        attempt: suspend (String) -> AppResult<T>,
    ): AppResult<T> {
        val today =
            clock
                .now()
                .toJavaInstant()
                .atOffset(ZoneOffset.UTC)
                .toLocalDate()
        val missing = AppResult.Err(AppError.MapNotAvailable)
        val days = date?.from(today)?.takeIf { DatedAddress.PLACE in url } ?: listOf("")
        return days.firstNotNullOfOrNull { day ->
            attempt(url.replace(DatedAddress.PLACE, day)).takeIf { it != missing }
        } ?: missing
    }

    private suspend fun keyOf(source: MapSource): AppResult<String> =
        if (source.policy.requiresApiKey) {
            secrets.read(secretName(source.id)).flatMap { secret ->
                val key = secret?.revealText()?.let { URLEncoder.encode(it, "UTF-8") }
                if (key == null) AppResult.Err(AppError.MapAccessDenied) else AppResult.Ok(key)
            }
        } else {
            AppResult.Ok("")
        }

    companion object {
        private val INTERRUPTED = AppResult.Err(AppError.MapDownloadInterrupted)

        /** Errors that another address may not have. */
        private val OF_ONE_ADDRESS =
            setOf(
                AppError.MapNotAvailable,
                AppError.MapAccessDenied,
                AppError.MapRangesNotAllowed,
                AppError.MapDownloadInterrupted,
                AppError.MapFileDamaged,
                AppError.MapFileUnsupported,
            )

        /** Where the key of the user for a source is kept. */
        fun secretName(id: MapSourceId): SecretName = SecretName("map-source-key.${id.value}")
    }
}
