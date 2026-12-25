package org.pawtrace.feature.outings.summary

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.domain.activity.ActivityStats
import org.pawtrace.core.domain.outing.OutingSummary
import org.pawtrace.feature.outings.R

/** Somebody with numbers to compare. */
internal class Compared(
    val name: String,
    val stats: ActivityStats,
)

/** The animals and the user, without those that have no numbers. */
@Composable
internal fun OutingSummary.compared(): List<Compared> {
    val all = animals.map { it.subject.name to it.stats } + (stringResource(R.string.summary_you) to user)
    return all.mapNotNull { (name, stats) -> stats?.takeIf { it.hasWay }?.let { Compared(name, it) } }
}
