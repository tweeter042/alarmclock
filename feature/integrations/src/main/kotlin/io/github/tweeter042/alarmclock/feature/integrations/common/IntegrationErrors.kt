package io.github.tweeter042.alarmclock.feature.integrations.common

import androidx.annotation.StringRes
import io.github.tweeter042.alarmclock.core.model.util.LocalizedError
import io.github.tweeter042.alarmclock.feature.integrations.R
import java.io.IOException

/**
 * Failures of the integrations, returned inside `Result.failure`. Each carries a localized,
 * user-facing explanation ([messageRes]) that any UI module can show with `stringResource`.
 * The technical message is for logs only (never personal data).
 */
open class IntegrationException(
    @StringRes override val messageRes: Int,
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause), LocalizedError

/** Weather is switched off in Settings › Weather. */
class WeatherDisabledException : IntegrationException(R.string.integ_error_weather_disabled, "Weather is disabled")

/** Device location is needed but the location permission is not granted. */
class LocationPermissionException : IntegrationException(R.string.integ_error_location_permission, "Location permission missing")

/** No position could be determined (location off, no fix, no last known position). */
class LocationUnavailableException : IntegrationException(R.string.integ_error_location_unavailable, "No location available")

/** Manual location mode without a chosen place. */
class NoPlaceChosenException : IntegrationException(R.string.integ_error_no_place, "No manual place set")

/** The request could not reach the server (offline, DNS, TLS, connection reset). */
class OfflineException(cause: Throwable? = null) : IntegrationException(R.string.integ_error_offline, "Network unavailable", cause)

/** The server answered with an error status or an unusable body. */
class ServerException(val code: Int) : IntegrationException(R.string.integ_error_server, "HTTP $code")

/** The response could not be parsed. */
class ParseException(cause: Throwable? = null) : IntegrationException(R.string.integ_error_parse, "Unparseable response", cause)

/** An operation did not finish in time. */
class TimeoutException : IntegrationException(R.string.integ_error_timeout, "Timed out")

/** No news feed URL is configured (Settings › Morning routine). */
class NewsNotConfiguredException : IntegrationException(R.string.integ_error_news_not_configured, "No news feed configured")

/** The document at the feed URL is neither RSS 2.0 nor Atom. */
class NotAFeedException : IntegrationException(R.string.integ_error_news_feed, "Not an RSS or Atom feed")

/** READ_CALENDAR is not granted. */
class CalendarPermissionException : IntegrationException(R.string.integ_error_calendar_permission, "Calendar permission missing")
