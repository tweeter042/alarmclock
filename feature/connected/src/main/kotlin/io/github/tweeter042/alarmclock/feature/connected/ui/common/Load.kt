package io.github.tweeter042.alarmclock.feature.connected.ui.common

/** Something the screen loads: not asked for yet, loading, there, or failed. */
internal sealed interface Load<out T> {
    data object Idle : Load<Nothing>
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data class Failed(val error: Throwable) : Load<Nothing>

    val valueOrNull: T? get() = (this as? Ready<T>)?.value
}
