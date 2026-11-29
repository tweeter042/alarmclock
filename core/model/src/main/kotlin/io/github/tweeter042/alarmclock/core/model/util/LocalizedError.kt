package io.github.tweeter042.alarmclock.core.model.util

/**
 * An error that carries a localized, user-facing explanation as an Android string resource id.
 *
 * Resource ids are global in the merged app, so UI modules can show the message with
 * `stringResource(error.messageRes)` without depending on the module that defined the string.
 * Example: core:data's BackupException subclasses implement this.
 */
interface LocalizedError {
    val messageRes: Int

    /**
     * True when trying again cannot work until the user acts: a token or sign-in that expired or
     * was revoked, missing access. False (the default) when the failure may pass by itself
     * (offline, server busy) or the module does not say. Lets code that only sees the error, like
     * the health check, tell the two apart.
     */
    val needsUserAction: Boolean get() = false
}
