package org.pawtrace.app.alerts

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import org.pawtrace.app.MainActivity
import org.pawtrace.core.designsystem.format.AlertText
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.notifications.AlertIntents
import org.pawtrace.feature.map.MapRequest
import javax.inject.Inject

/**
 * Each intent has its own address, because Android takes for the same those that only differ in their extras,
 * and the button of an alert would answer another one.
 */
class AppAlertIntents
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : AlertIntents {
        override fun acknowledge(id: AlertEventId): PendingIntent {
            val intent = Intent(context, AcknowledgeReceiver::class.java).setData(address(ALERT, id.value))
            return PendingIntent.getBroadcast(context, 0, intent, FLAGS)
        }

        override fun requestPosition(id: SubjectId): PendingIntent {
            val intent = Intent(context, RequestPositionReceiver::class.java).setData(address(ANIMAL, id.value))
            return PendingIntent.getBroadcast(context, 0, intent, FLAGS)
        }

        override fun showOnMap(id: SubjectId): PendingIntent = activity(mapIntent(context, id))

        override fun startSearch(id: SubjectId): PendingIntent =
            activity(intent<MainActivity>(context, address(SEARCH, id.value)))

        override fun fullScreen(
            id: AlertEventId,
            text: AlertText,
        ): PendingIntent =
            activity(
                intent<CriticalAlertActivity>(context, address(ALERT, id.value))
                    .putExtra(CriticalAlertActivity.TITLE, text.title)
                    .putExtra(CriticalAlertActivity.TEXT, text.text),
            )

        private fun activity(intent: Intent) = PendingIntent.getActivity(context, 0, intent, FLAGS)

        companion object {
            private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            private const val SCHEME = "pawtrace"
            private const val ALERT = "alert"
            private const val ANIMAL = "animal"
            private const val SEARCH = "search"

            fun mapIntent(
                context: Context,
                id: SubjectId,
            ): Intent = intent<MainActivity>(context, address(ANIMAL, id.value))

            /** The alert that the intent is about. */
            fun alertOf(intent: Intent): AlertEventId? = intent.idOf(ALERT)?.let(::AlertEventId)

            /** The animal that the intent is about. */
            fun animalOf(intent: Intent): SubjectId? = intent.idOf(ANIMAL)?.let(::SubjectId)

            /** What the map has to do. */
            fun mapRequestOf(intent: Intent): MapRequest? =
                animalOf(intent)?.let { MapRequest(it) }
                    ?: intent.idOf(SEARCH)?.let { MapRequest(SubjectId(it), isSearch = true) }

            private inline fun <reified T : Activity> intent(
                context: Context,
                address: Uri,
            ) = Intent(context, T::class.java)
                .setData(address)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)

            private fun address(
                kind: String,
                id: String,
            ): Uri = Uri.fromParts(SCHEME, kind, id)

            /** Any app can open the first screen with whatever it wants, so the address can be wrong. */
            private fun Intent.idOf(kind: String): String? =
                data
                    ?.takeIf { it.scheme == SCHEME && it.schemeSpecificPart == kind }
                    ?.fragment
                    ?.takeIf(String::isNotBlank)
        }
    }
