package org.pawtrace.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.format.intervalText
import org.pawtrace.core.domain.search.SearchQuestion
import org.pawtrace.core.domain.search.SearchRequest

/** Explains what a search costs before the first one (SDD §14.6). Without a [question], nothing. */
@Composable
fun SearchQuestionSheet(
    question: SearchQuestion?,
    onRequest: (SearchRequest) -> Unit,
) {
    if (question != null) {
        QuestionSheet(onClose = { onRequest(SearchRequest.Decline) }) { SearchQuestionText(question, onRequest) }
    }
}

@Composable
fun SearchQuestionText(
    question: SearchQuestion,
    onRequest: (SearchRequest) -> Unit,
) {
    val isForAll = question.target == null
    val pace = if (isForAll) R.string.search_question_pace_all else R.string.search_question_pace_one
    val explained =
        CostQuestion(
            stringResource(if (isForAll) R.string.search_question_all else R.string.search_question_one),
            stringResource(pace, intervalText(question.cost.interval), durationText(question.duration)),
            if (isForAll) R.string.search_battery_all else R.string.search_battery_one,
            R.string.search_start,
            R.drawable.ic_search_mode,
        )
    CostQuestionText(explained, question.cost, isUrgent = true) { isYes ->
        onRequest(if (isYes) SearchRequest.Accept else SearchRequest.Decline)
    }
}
