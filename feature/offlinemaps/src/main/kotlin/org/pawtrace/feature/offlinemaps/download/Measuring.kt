package org.pawtrace.feature.offlinemaps.download

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.map.MapEstimate
import org.pawtrace.core.domain.map.MapPlanner
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.MapSource

/** @property attempt to ask the same once more, after an error. */
internal data class Question(
    val area: BoundingBox,
    val sources: List<MapSource>,
    val maxZoom: Int = Int.MAX_VALUE,
    val attempt: Int = 0,
)

internal class Answer(
    private val question: Question,
    /** `null` while it is measured. */
    private val result: AppResult<MapEstimate>? = null,
) {
    fun isAbout(
        area: BoundingBox,
        sources: List<MapSource>,
    ): Boolean = question.area == area && question.sources == sources

    fun at(maxZoom: Int): Estimate =
        when (result) {
            null -> if (question.sources.isEmpty()) Estimate.Nothing else Estimate.Measuring
            is AppResult.Ok -> Estimate.Ready(result.value.at(maxZoom))
            is AppResult.Err -> Estimate.Failed(result.error)
        }
}

/** Measures what is asked, over the network. A new question makes the previous one pointless. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun Flow<Question?>.answeredBy(planner: MapPlanner): Flow<Answer?> =
    distinctUntilChanged().flatMapLatest { question ->
        flow {
            emit(question?.let { Answer(it) })
            if (question != null && question.sources.isNotEmpty()) {
                emit(Answer(question, with(question) { planner.estimate(area, sources, maxZoom) }))
            }
        }
    }
