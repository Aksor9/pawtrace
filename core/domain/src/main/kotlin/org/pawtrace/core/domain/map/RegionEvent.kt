package org.pawtrace.core.domain.map

import org.pawtrace.core.common.AppError
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionStatus
import org.pawtrace.core.model.RegionStatus.CANCELLED
import org.pawtrace.core.model.RegionStatus.COMPLETED
import org.pawtrace.core.model.RegionStatus.DOWNLOADING
import org.pawtrace.core.model.RegionStatus.FATAL_ERROR
import org.pawtrace.core.model.RegionStatus.OUTDATED
import org.pawtrace.core.model.RegionStatus.PAUSED
import org.pawtrace.core.model.RegionStatus.QUEUED
import org.pawtrace.core.model.RegionStatus.RETRYABLE_ERROR
import org.pawtrace.core.model.RegionStatus.VERIFYING
import kotlin.time.Instant

/**
 * What can happen to a map region: the arrows of SDD §11.5.
 *
 * @param from the only states where it can happen.
 */
public sealed class RegionEvent(
    vararg from: RegionStatus,
) {
    private val origins = from.toSet()

    /** [region] after this, or `null` if it can not happen to it now. */
    internal fun on(region: OfflineRegion): OfflineRegion? = region.takeIf { it.status in origins }?.let(::change)

    protected abstract fun change(region: OfflineRegion): OfflineRegion?

    /** The user wants it: again, after a pause, or in its new version. */
    public data object Requested : RegionEvent(PAUSED, RETRYABLE_ERROR, FATAL_ERROR, CANCELLED, OUTDATED) {
        override fun change(region: OfflineRegion): OfflineRegion = region.copy(status = QUEUED, errorCode = null)
    }

    /**
     * What stopped it is over. It can also happen to a region that seems to be downloading, because nobody
     * writes down the death of the process.
     */
    public data object Unblocked : RegionEvent(PAUSED, RETRYABLE_ERROR, DOWNLOADING, VERIFYING) {
        override fun change(region: OfflineRegion): OfflineRegion? =
            region.copy(status = QUEUED).takeUnless { region.isPausedByUser }
    }

    public data object Started : RegionEvent(QUEUED) {
        override fun change(region: OfflineRegion): OfflineRegion = region.copy(status = DOWNLOADING)
    }

    public data object PausedByUser : RegionEvent(QUEUED, DOWNLOADING, RETRYABLE_ERROR, PAUSED) {
        override fun change(region: OfflineRegion): OfflineRegion = region.copy(status = PAUSED, errorCode = null)
    }

    /** Android stopped it, because there is no network or because it has worked for too long. */
    public data object Interrupted : RegionEvent(DOWNLOADING, VERIFYING) {
        override fun change(region: OfflineRegion): OfflineRegion =
            region.copy(status = PAUSED, errorCode = AppError.MapDownloadInterrupted.code)
    }

    /** All its content is here. */
    public data object Received : RegionEvent(DOWNLOADING) {
        override fun change(region: OfflineRegion): OfflineRegion = region.copy(status = VERIFYING)
    }

    /** From now on, [map] is the one that is drawn. */
    public data class Installed(
        val map: InstalledMap,
        val at: Instant,
    ) : RegionEvent(VERIFYING) {
        override fun change(region: OfflineRegion): OfflineRegion =
            region.copy(
                status = COMPLETED,
                filePath = map.path,
                sizeBytes = map.sizeBytes,
                version = map.version,
                downloadedAt = at,
                errorCode = null,
            )
    }

    public data class Failed(
        val error: AppError,
    ) : RegionEvent(DOWNLOADING, VERIFYING) {
        override fun change(region: OfflineRegion): OfflineRegion =
            region.copy(
                status =
                    when {
                        error == AppError.MapDownloadInterrupted -> RETRYABLE_ERROR

                        // Once can be bad luck. Twice means that the map of the source is wrong.
                        error == AppError.MapFileDamaged && region.errorCode != error.code -> QUEUED

                        else -> FATAL_ERROR
                    },
                errorCode = error.code,
            )
    }

    /** The source has a newer map. */
    public data object Superseded : RegionEvent(COMPLETED) {
        override fun change(region: OfflineRegion): OfflineRegion = region.copy(status = OUTDATED)
    }

    /** If it was going to replace a map, that one stays. */
    public data object Cancelled : RegionEvent(QUEUED, DOWNLOADING, PAUSED, VERIFYING, RETRYABLE_ERROR, FATAL_ERROR) {
        override fun change(region: OfflineRegion): OfflineRegion =
            region.copy(status = if (region.filePath == null) CANCELLED else OUTDATED, errorCode = null)
    }
}

public val OfflineRegion.isPausedByUser: Boolean
    get() = status == PAUSED && errorCode == null

/** The download goes on by itself, now or when it can. */
public val OfflineRegion.isPending: Boolean
    get() = status in setOf(QUEUED, DOWNLOADING, VERIFYING, RETRYABLE_ERROR) || (status == PAUSED && !isPausedByUser)

/** What stopped the last download, for the message. */
public val OfflineRegion.error: AppError?
    get() = errorCode?.let { code -> ERRORS.find { it.code == code } ?: AppError.Storage("map") }

private val ERRORS =
    listOf(
        AppError.MapFileDamaged,
        AppError.MapFileUnsupported,
        AppError.MapRangesNotAllowed,
        AppError.MapDownloadInterrupted,
        AppError.MapNotAvailable,
        AppError.MapAreaEmpty,
        AppError.MapAreaTooBig,
        AppError.MapAccessDenied,
        AppError.MapNoSpace,
        AppError.MapStorageFull,
    )
