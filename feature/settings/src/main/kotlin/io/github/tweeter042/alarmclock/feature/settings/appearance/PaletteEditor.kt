package io.github.tweeter042.alarmclock.feature.settings.appearance

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.designsystem.theme.PaletteRules
import io.github.tweeter042.alarmclock.core.model.repository.SettingsRepository
import io.github.tweeter042.alarmclock.core.model.theme.CustomPalette
import io.github.tweeter042.alarmclock.core.model.theme.CustomPalettes
import io.github.tweeter042.alarmclock.core.model.theme.PaletteKey
import io.github.tweeter042.alarmclock.core.model.theme.ThemeCatalog
import io.github.tweeter042.alarmclock.core.model.theme.with
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What the palette editor shows: the palette being made and what keeps it from being saved. */
data class PaletteEditorState(
    val loaded: Boolean = false,
    /** The palette as it is now (its id carries its colours: previews render it directly). */
    val draft: CustomPalette? = null,
    /** The saved palette being edited; null for a new one. */
    val original: CustomPalette? = null,
    /** Rules the light colours break (empty for dark-only themes). */
    val lightProblems: List<PaletteRules.Problem> = emptyList(),
    val darkProblems: List<PaletteRules.Problem> = emptyList(),
    /** Saved or deleted: the editor is closing, and neither can happen again. */
    val finishing: Boolean = false,
) {
    val isNew: Boolean get() = original == null
    val supportsLight: Boolean get() = draft?.let { ThemeCatalog.theme(it.themeId).supportsLight } ?: true

    /** The areas to fix, light and dark together, in a stable order. */
    val problemAreas: List<PaletteRules.Area> get() = (lightProblems + darkProblems).map { it.area }.distinct().sorted()
    val canSave: Boolean get() = !finishing && draft != null && draft.name.isNotBlank() && lightProblems.isEmpty() && darkProblems.isEmpty()
    val canDelete: Boolean get() = !finishing && original != null
}

/** One-off results of the editor. */
enum class PaletteEditorEvent { SAVED, DELETED }

/**
 * Settings › Appearance › Create / Edit palette: a name and the theme's key colours
 * ([CustomPalettes.keysFor]) for light and dark; the theme's builder derives the rest and
 * [PaletteRules] (the rules every built-in palette keeps) decides whether it may be saved. Saving
 * selects it for its theme; whatever used the old version follows it: the settings
 * ([AppearanceAction.SavePalette]), the alarm defaults and, through [users], the alarms and the
 * calendar and location templates whose own ring look uses it. Deleting returns all of them to
 * the theme's default palette. Save and delete each happen once ([PaletteEditorState.finishing]);
 * once started they complete even if the screen closes meanwhile.
 *
 * @param paletteId a user palette to edit, or blank for a new one from the current palette.
 * @param newName the name a new palette starts with (localized by the screen).
 * @param users the alarms that can use the palette; null: only the settings follow.
 */
class PaletteEditorViewModel(
    private val settings: SettingsRepository,
    paletteId: String,
    newName: String,
    private val users: PaletteUsers? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(PaletteEditorState())
    val state: StateFlow<PaletteEditorState> = _state.asStateFlow()

    private val _events = Channel<PaletteEditorEvent>(Channel.BUFFERED)
    val events: Flow<PaletteEditorEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch {
            val appearance = settings.current().appearance
            val editing = CustomPalettes.parse(paletteId.takeIf { it.isNotBlank() })
            val draft = editing ?: CustomPalettes.startFrom(
                appearance.themeId,
                appearance.paletteIdFor(appearance.themeId),
                uniqueName(newName, appearance.customPalettes.map { it.name }),
            )
            _state.value = evaluate(PaletteEditorState(loaded = true, draft = draft, original = editing))
        }
    }

    fun setName(name: String) = edit { it.copy(name = name.take(CustomPalettes.MAX_NAME_LENGTH)) }

    /** Sets [key] in the dark colours ([dark]) or the light ones; dark-only themes keep both equal. */
    fun setColor(dark: Boolean, key: PaletteKey, argb: Long) = edit { palette ->
        val color = argb or OPAQUE
        when {
            !ThemeCatalog.theme(palette.themeId).supportsLight ->
                palette.copy(light = palette.light.with(key, color), dark = palette.dark.with(key, color))
            dark -> palette.copy(dark = palette.dark.with(key, color))
            else -> palette.copy(light = palette.light.with(key, color))
        }
    }

    fun save() {
        val current = _state.value
        val draft = current.draft?.takeIf { current.canSave } ?: return
        val palette = draft.copy(name = draft.name.trim())
        // The id carries the colours and the name: a changed palette has a new one.
        val previousId = current.original?.id?.takeIf { it != palette.id }
        finish(PaletteEditorEvent.SAVED) {
            settings.update { s ->
                s.copy(
                    appearance = AppearanceReducer.reduce(s.appearance, AppearanceAction.SavePalette(current.original?.id, palette)),
                    alarmDefaults = previousId?.let { s.alarmDefaults.followPalette(it, palette.id) } ?: s.alarmDefaults,
                )
            }
            if (previousId != null) moveUsers(previousId, palette.id)
        }
    }

    fun delete() {
        val current = _state.value
        val original = current.original?.takeIf { current.canDelete } ?: return
        finish(PaletteEditorEvent.DELETED) {
            settings.update { s ->
                s.copy(
                    appearance = AppearanceReducer.reduce(s.appearance, AppearanceAction.DeletePalette(original.id)),
                    alarmDefaults = s.alarmDefaults.followPalette(original.id, null),
                )
            }
            moveUsers(original.id, null)
        }
    }

    /**
     * Runs [write] once ([PaletteEditorState.finishing] blocks a second save or delete, e.g. a
     * double tap while the screen closes) and then reports [event]. The writes complete even if
     * the screen is closed meanwhile (which cancels this ViewModel's scope).
     */
    private fun finish(event: PaletteEditorEvent, write: suspend () -> Unit) {
        _state.update { it.copy(finishing = true) }
        viewModelScope.launch {
            withContext(NonCancellable) { write() }
            _events.send(event)
        }
    }

    /** Moves the alarms that use [previousId]; a failure leaves them as they are (they still ring). */
    private suspend fun moveUsers(previousId: String, newId: String?) {
        val users = users ?: return
        try {
            users.replace(previousId, newId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Alarms using a changed palette were not updated (${e.javaClass.simpleName})")
        }
    }

    private fun edit(transform: (CustomPalette) -> CustomPalette) {
        _state.update { state -> state.draft?.takeUnless { state.finishing }?.let { evaluate(state.copy(draft = transform(it))) } ?: state }
    }

    private fun evaluate(state: PaletteEditorState): PaletteEditorState {
        val draft = state.draft ?: return state
        val spec = CustomPalettes.spec(draft)
        val light = if (state.supportsLight) PaletteRules.problems(draft.themeId, spec.light, dark = false) else emptyList()
        return state.copy(lightProblems = light, darkProblems = PaletteRules.problems(draft.themeId, spec.dark, dark = true))
    }

    private companion object {
        const val TAG = "AlarmClock/Settings"
        const val OPAQUE = 0xFF000000L

        /** "My palette", then "My palette 2", … */
        fun uniqueName(base: String, taken: List<String>): String {
            if (base !in taken) return base
            var n = 2
            while ("$base $n" in taken) n++
            return "$base $n"
        }
    }
}

/** A colour as hue (0–360), saturation and value (0–1), for the colour picker's sliders. */
data class Hsv(val hue: Float, val saturation: Float, val value: Float) {

    /** Opaque ARGB. */
    fun toArgb(): Long {
        val h = ((hue % 360f) + 360f) % 360f / 60f
        val c = value * saturation
        val x = c * (1 - kotlin.math.abs(h % 2 - 1))
        val (r, g, b) = when (h.toInt()) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val m = value - c
        fun channel(v: Float) = ((v + m) * 255f).roundToInt().coerceIn(0, 255).toLong()
        return 0xFF000000L or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
    }

    companion object {
        fun of(argb: Long): Hsv {
            val r = ((argb shr 16) and 0xFF) / 255f
            val g = ((argb shr 8) and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f
            val max = max(r, max(g, b))
            val min = min(r, min(g, b))
            val delta = max - min
            val hue = when {
                delta == 0f -> 0f
                max == r -> 60f * (((g - b) / delta) % 6f)
                max == g -> 60f * ((b - r) / delta + 2f)
                else -> 60f * ((r - g) / delta + 4f)
            }.let { if (it < 0f) it + 360f else it }
            return Hsv(hue, if (max == 0f) 0f else delta / max, max)
        }
    }
}

/** "#RRGGBB" of an ARGB colour. */
fun hexOf(argb: Long): String = "#%06X".format(java.util.Locale.ROOT, argb and 0xFFFFFF)

/** The colour of "#RRGGBB" / "RRGGBB" (opaque ARGB), or null. */
fun parseHex(text: String): Long? {
    val hex = text.trim().removePrefix("#")
    if (hex.length != 6 || hex.any { it !in '0'..'9' && it.lowercaseChar() !in 'a'..'f' }) return null
    return 0xFF000000L or hex.toLong(16)
}
