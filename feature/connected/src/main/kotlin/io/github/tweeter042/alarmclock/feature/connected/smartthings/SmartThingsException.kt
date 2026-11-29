package io.github.tweeter042.alarmclock.feature.connected.smartthings

import io.github.tweeter042.alarmclock.core.model.util.LocalizedError
import io.github.tweeter042.alarmclock.feature.connected.R

/**
 * Every SmartThings failure, with a localized explanation ([LocalizedError]) so any screen can
 * show it in English or Thai (`ErrorState(error)` in core:ui).
 */
class SmartThingsException(
    val kind: Kind,
    val httpCode: Int? = null,
    cause: Throwable? = null,
) : Exception("SmartThings ${kind.name}" + (httpCode?.let { " (HTTP $it)" } ?: ""), cause), LocalizedError {

    enum class Kind {
        /** No token (or the integration is switched off). */
        NOT_CONFIGURED,
        /** HTTP 401: the token is wrong or expired (personal tokens may expire after 24 hours). */
        UNAUTHORIZED,
        /** OAuth: the refresh token was rejected; the user has to sign in again. */
        AUTH_EXPIRED,
        /** HTTP 403: the token lacks a scope (devices, scenes or locations). */
        FORBIDDEN,
        NOT_FOUND,
        RATE_LIMITED,
        SERVER,
        NETWORK,
        INVALID_RESPONSE,
        /** A pasted token, code or URL that cannot be used. */
        INVALID_INPUT,
        /** The OAuth redirect carried another sign-in attempt's state. */
        STATE_MISMATCH,
        /** OAuth client id, secret or redirect URI missing. */
        MISSING_CLIENT,
        /** HTTP 422: the device does not support the command. */
        UNSUPPORTED_COMMAND,
    }

    override val messageRes: Int
        get() = when (kind) {
            Kind.NOT_CONFIGURED -> R.string.conn_st_error_not_configured
            Kind.UNAUTHORIZED -> R.string.conn_st_error_unauthorized
            Kind.AUTH_EXPIRED -> R.string.conn_st_error_auth_expired
            Kind.FORBIDDEN -> R.string.conn_st_error_forbidden
            Kind.NOT_FOUND -> R.string.conn_st_error_not_found
            Kind.RATE_LIMITED -> R.string.conn_st_error_rate_limited
            Kind.SERVER -> R.string.conn_st_error_server
            Kind.NETWORK -> R.string.conn_st_error_network
            Kind.INVALID_RESPONSE -> R.string.conn_st_error_invalid_response
            Kind.INVALID_INPUT -> R.string.conn_st_error_invalid_input
            Kind.STATE_MISMATCH -> R.string.conn_st_error_state_mismatch
            Kind.MISSING_CLIENT -> R.string.conn_st_error_missing_client
            Kind.UNSUPPORTED_COMMAND -> R.string.conn_st_error_unsupported
        }

    /** Credentials problems: retrying will not help until the user acts. */
    val isAuthProblem: Boolean
        get() = kind == Kind.UNAUTHORIZED || kind == Kind.AUTH_EXPIRED || kind == Kind.FORBIDDEN || kind == Kind.NOT_CONFIGURED

    /** [isAuthProblem]: the health check reports these as errors that only connecting again fixes. */
    override val needsUserAction: Boolean get() = isAuthProblem

    companion object {
        /** The kind for an HTTP status of the SmartThings API. */
        fun kindForStatus(code: Int): Kind = when (code) {
            401 -> Kind.UNAUTHORIZED
            403 -> Kind.FORBIDDEN
            404 -> Kind.NOT_FOUND
            422 -> Kind.UNSUPPORTED_COMMAND
            429 -> Kind.RATE_LIMITED
            in 500..599 -> Kind.SERVER
            else -> Kind.INVALID_RESPONSE
        }
    }
}

/** The SmartThings kind of any failure ([SmartThingsException] or anything else = network). */
internal fun Throwable.smartThingsKind(): SmartThingsException.Kind =
    (this as? SmartThingsException)?.kind ?: SmartThingsException.Kind.NETWORK
