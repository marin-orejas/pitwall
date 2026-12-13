package hr.foi.pitwall.feature.races

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val localTimeFormat = DateTimeFormatter.ofPattern("EEEE d.M. HH:mm", Locale.forLanguageTag("hr"))

internal fun formatLocalTime(instant: Instant, zone: ZoneId): String = localTimeFormat.format(instant.atZone(zone))
