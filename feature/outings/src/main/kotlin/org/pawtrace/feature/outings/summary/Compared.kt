package org.pawtrace.feature.outings.summary

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.domain.activity.ActivityStats
import org.pawtrace.core.domain.outing.OutingSummary
import org.pawtrace.core.model.Subject
import org.pawtrace.feature.outings.R

/**
 * Somebody with numbers to compare.
 *
 * @property subject `null` for the user.
 */
internal class Compared(
    val name: String,
    val stats: ActivityStats,
    val subject: Subject? = null,
)

/** The animals and the user, without those that have no numbers. */
@Composable
internal fun OutingSummary.compared(): List<Compared> {
    val you = user?.let { Compared(stringResource(R.string.summary_you), it) }
    val all = animals.mapNotNull { (subject, stats) -> stats?.let { Compared(subject.name, it, subject) } } + you
    return all.filterNotNull().filter { it.stats.hasWay }
}
