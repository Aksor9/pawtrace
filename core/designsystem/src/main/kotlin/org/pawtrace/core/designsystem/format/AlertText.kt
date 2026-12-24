package org.pawtrace.core.designsystem.format

import android.content.Context
import android.text.format.DateUtils
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.DistanceOrigin
import org.pawtrace.core.model.GeofenceTrigger
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlin.time.toJavaInstant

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

    private fun String.withDoubt(isTimeApproximate: Boolean): String =
        if (isTimeApproximate) "$this ${context.getString(R.string.alert_approximate)}".trim() else this

    private fun distance(meters: Int): String = write(distanceQuantity(meters.toDouble(), units, locale))

    private fun speed(kmh: Int): String =
        write(
            if (units == Units.METRIC) {
                Quantity("$kmh", R.string.unit_kmh)
            } else {
                Quantity("${(kmh * METERS_PER_KILOMETER / METERS_PER_MILE).roundToInt()}", R.string.unit_mph)
            },
        )

    private fun write(quantity: Quantity): String =
        context.getString(R.string.quantity, quantity.value, context.getString(quantity.unit))

    /** The time, as the phone writes it, and the day too if it is not today. An age would get old on screen. */
    private fun moment(at: Instant): String {
        val day = if (at.toLocalDate() == now.toLocalDate()) 0 else DateUtils.FORMAT_SHOW_DATE
        return DateUtils.formatDateTime(context, at.toEpochMilliseconds(), DateUtils.FORMAT_SHOW_TIME or day)
    }

    private fun Instant.toLocalDate(): LocalDate = toJavaInstant().atZone(ZoneId.systemDefault()).toLocalDate()
}
