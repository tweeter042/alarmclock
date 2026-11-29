package io.github.tweeter042.alarmclock.feature.settings.about

import android.content.Context
import android.content.res.AssetManager
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.model.font.FontCatalog
import io.github.tweeter042.alarmclock.feature.settings.R
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale

/** A bundled font family and where its licence text is (assets/licenses/fonts/<id>.txt, from core:designsystem). */
data class FontLicense(
    val id: String,
    val familyName: String,
    /** SPDX id, e.g. "OFL-1.1". */
    val license: String,
    /** The copyright line at the top of the licence file. */
    val copyright: String?,
    val assetPath: String,
)

/** The full text of a licence for the detail sheet. */
data class LicenseText(val title: String, val text: String)

/** A third-party component and its licence. */
data class LibraryNotice(
    @param:StringRes val name: Int,
    @param:StringRes val description: Int,
    val license: LibraryLicense,
)

enum class LibraryLicense(val spdx: String, val assetPath: String?, @param:StringRes val notice: Int?) {
    APACHE_2(spdx = "Apache-2.0", assetPath = "licenses/settings/apache-2.0.txt", notice = null),
    ML_KIT_TERMS(spdx = "ML Kit Terms of Service", assetPath = null, notice = R.string.settings_licenses_mlkit_notice),
    GOOGLE_APIS_TERMS(spdx = "Android SDK License", assetPath = null, notice = R.string.settings_licenses_play_notice),
}

/** Everything the licences screen lists (pure; font files are read by [LicenseAssets]). */
object LicenseCatalog {
    const val FONTS_DIRECTORY = "licenses/fonts"

    val libraries: List<LibraryNotice> = listOf(
        LibraryNotice(R.string.settings_lib_androidx, R.string.settings_lib_androidx_desc, LibraryLicense.APACHE_2),
        LibraryNotice(R.string.settings_lib_compose, R.string.settings_lib_compose_desc, LibraryLicense.APACHE_2),
        LibraryNotice(R.string.settings_lib_kotlin, R.string.settings_lib_kotlin_desc, LibraryLicense.APACHE_2),
        LibraryNotice(R.string.settings_lib_material_icons, R.string.settings_lib_material_icons_desc, LibraryLicense.APACHE_2),
        LibraryNotice(R.string.settings_lib_media3, R.string.settings_lib_media3_desc, LibraryLicense.APACHE_2),
        LibraryNotice(R.string.settings_lib_camerax, R.string.settings_lib_camerax_desc, LibraryLicense.APACHE_2),
        LibraryNotice(R.string.settings_lib_mlkit, R.string.settings_lib_mlkit_desc, LibraryLicense.ML_KIT_TERMS),
        LibraryNotice(R.string.settings_lib_play_services, R.string.settings_lib_play_services_desc, LibraryLicense.GOOGLE_APIS_TERMS),
        LibraryNotice(R.string.settings_lib_health_connect, R.string.settings_lib_health_connect_desc, LibraryLicense.APACHE_2),
        LibraryNotice(R.string.settings_lib_okhttp, R.string.settings_lib_okhttp_desc, LibraryLicense.APACHE_2),
        LibraryNotice(R.string.settings_lib_osmdroid, R.string.settings_lib_osmdroid_desc, LibraryLicense.APACHE_2),
        LibraryNotice(R.string.settings_lib_wear, R.string.settings_lib_wear_desc, LibraryLicense.APACHE_2),
        LibraryNotice(R.string.settings_lib_guava, R.string.settings_lib_guava_desc, LibraryLicense.APACHE_2),
    )

    /** "my_font" -> "My Font" for licence files without a catalog entry. */
    fun prettyName(id: String): String =
        id.split('_').filter { it.isNotEmpty() }.joinToString(" ") { part -> part.replaceFirstChar { it.titlecase(Locale.ROOT) } }

    /** The font licence entries for the files in [FONTS_DIRECTORY], sorted by family name. */
    fun fonts(files: List<String>, firstLine: (String) -> String?): List<FontLicense> =
        files.filter { it.endsWith(".txt") }
            .map { file ->
                val id = file.removeSuffix(".txt")
                val info = FontCatalog.byId(id)
                val path = "$FONTS_DIRECTORY/$file"
                FontLicense(
                    id = id,
                    familyName = info?.displayName ?: prettyName(id),
                    license = info?.license ?: "OFL-1.1",
                    copyright = firstLine(path)?.trim()?.takeIf { it.isNotEmpty() },
                    assetPath = path,
                )
            }
            .sortedBy { it.familyName.lowercase(Locale.ROOT) }
}

/** Reads licence texts from the merged app assets. */
internal class LicenseAssets(context: Context) {
    private val assets: AssetManager = (context.applicationContext ?: context).assets

    fun fontFiles(): List<String> = try {
        assets.list(LicenseCatalog.FONTS_DIRECTORY)?.toList().orEmpty()
    } catch (e: IOException) {
        emptyList()
    }

    fun firstLine(path: String): String? = try {
        assets.open(path).bufferedReader().use { it.readLine() }
    } catch (e: IOException) {
        null
    }

    fun read(path: String): String? = try {
        assets.open(path).bufferedReader().use { it.readText() }
    } catch (e: IOException) {
        Log.w("AlarmClock/Settings", "Licence text missing: $path")
        null
    }
}

data class LicensesUiState(
    val loaded: Boolean = false,
    val fonts: List<FontLicense> = emptyList(),
    /** The licence text being shown, if any. */
    val open: LicenseText? = null,
)

class LicensesViewModel internal constructor(
    private val assets: LicenseAssets,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val mutableState = MutableStateFlow(LicensesUiState())
    val state: StateFlow<LicensesUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            val fonts = withContext(io) { LicenseCatalog.fonts(assets.fontFiles(), assets::firstLine) }
            mutableState.update { it.copy(loaded = true, fonts = fonts) }
        }
    }

    /** Shows the text of the asset at [path] under [title] (or [fallback] when it cannot be read). */
    fun open(title: String, path: String?, fallback: String) {
        viewModelScope.launch {
            val text = path?.let { withContext(io) { assets.read(it) } } ?: fallback
            mutableState.update { it.copy(open = LicenseText(title, text)) }
        }
    }

    fun showText(title: String, text: String) = mutableState.update { it.copy(open = LicenseText(title, text)) }

    fun close() = mutableState.update { it.copy(open = null) }
}
