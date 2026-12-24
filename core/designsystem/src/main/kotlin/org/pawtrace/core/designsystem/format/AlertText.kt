package org.pawtrace.core.designsystem.format

import android.content.Context
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.DistanceOrigin
import org.pawtrace.core.model.GeofenceTrigger
import java.util.Locale
import kotlin.time.Instant

/** What an alert says. */
data class AlertText(
    val title: String,
    /** What was measured, if the title does not say it. */
    val text: String? = null,
)

/**
 * The same in a notification and in the log.
 *
 * @param subjectName `null` if the alert is about the gateway.
 */
fun Context.alertText(
    event: AlertEvent,
    subjectName: String?,
    units: Units,
    now: Instant,
): AlertText =
    with(AlertWriter(this, units, now)) {
        if (subjectName == null) writeGateway(event.details) else write(event.details, subjectName)
    }

private class AlertWriter(
    private val context: Context,
    private val units: Units,
    private val now: Instant,
) {
    private val locale: Locale get() = context.resources.configuration.locales[0]

    fun writeGateway(details: AlertDetails?) =
        AlertText(
            context.getString(R.string.alert_gateway),
            (details as? AlertDetails.Silence)?.let {
                context.getString(R.string.alert_gateway_since, moment(it.since))
            },
        )

    fun write(
        details: AlertDetails?,
        name: String,
    ): AlertText =
        when (details) {
            is AlertDetails.Distance -> {
                AlertText(
                    context.getString(R.string.alert_leash, name),
                    details.sentence().withDoubt(details.isTimeApproximate),
                )
            }

            is AlertDetails.Silence -> {
                AlertText(
                    context.getString(R.string.alert_silence, name),
                    context.getString(R.string.alert_silence_since, moment(details.since)),
                )
            }

            is AlertDetails.BatteryLevel -> {
                AlertText(
                    context.getString(R.string.alert_battery, name),
                    context.getString(R.string.alert_battery_left, details.percent),
                )
            }

            is AlertDetails.Crossing -> {
                val title = if (details.trigger == GeofenceTrigger.EXIT) R.string.alert_exit else R.string.alert_enter
                AlertText(
                    context.getString(title, name, details.geofenceName),
                    "".withDoubt(details.isTimeApproximate).ifEmpty { null },
                )
            }

            is AlertDetails.Pace -> {
                AlertText(
                    context.getString(R.string.alert_speed, name),
                    context.getString(R.string.alert_speed_now, speed(details.kmh)),
                )
            }

            is AlertDetails.Stillness -> {
                AlertText(context.getString(R.string.alert_immobile, name), details.sentences())
            }

            null -> {
                AlertText(context.getString(R.string.alert_other, name))
            }
        }

    private fun AlertDetails.Distance.sentence(): String {
        val sentence =
            when (origin) {
                DistanceOrigin.PHONE -> R.string.alert_leash_from_phone
                DistanceOrigin.GATEWAY -> R.string.alert_leash_from_gateway
                DistanceOrigin.MARKER -> R.string.alert_leash_from_marker
            }
        return context.getString(sentence, distance(distanceM), distance(limitM))
    }

    /** It says the time and not how long, because a notification stays on the screen and its text does not change. */
    private fun AlertDetails.Stillness.sentences(): String =
        listOfNotNull(
            context.getString(R.string.alert_immobile_since, moment(since)),
            distanceM?.let { context.getString(R.string.alert_immobile_away, distance(it)) },
            context.getString(R.string.alert_immobile_why),
        ).joinToString(" ").withDoubt(isTimeApproximate)

    private fun String.withDoubt(isTimeApproximate: Boolean): String =
        if (isTimeApproximate) "$this ${context.getString(R.string.alert_approximate)}".trim() else this

    private fun distance(meters: Int): String = write(distanceQuantity(meters.toDouble(), units, locale))

    private fun speed(kmh: Int): String = write(speedQuantity(kmh, units))

    private fun write(quantity: Quantity): String =
        context.getString(R.string.quantity, quantity.value, context.getString(quantity.unit))

    private fun moment(at: Instant): String = context.momentText(at, now)
}
