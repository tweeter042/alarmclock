package io.github.tweeter042.alarmclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The phone app draws its symbols through core:designsystem's `AppIcons` (or `AppIcons.themed` for
 * a symbol it lacks), so every design language gets its own icons: its icon style, and pixel art
 * in the Pixel theme. A stock Material icon used anywhere else looks the same in every theme (the
 * math mission's backspace key was one). The watch app has its own UI and is not checked.
 */
class ThemedIconsTest {

    @Test
    fun onlyTheDesignSystemsIconsUseStockMaterialIcons() {
        // Unit tests run in the module directory (app/).
        val root = File("..").canonicalFile
        val modules = PHONE_MODULES.map { File(root, it) }
        modules.forEach { assertTrue("$it not found (tests run in the app module directory)", File(it, "src/main").isDirectory) }
        val offenders = modules
            .flatMap { module -> File(module, "src/main").walk().filter { it.isFile && it.extension == "kt" }.toList() }
            .filter { file -> file.readLines().any { it.startsWith("import androidx.compose.material.icons") } }
            .map { it.relativeTo(root).invariantSeparatorsPath }
            .filter { it != APP_ICONS }
        assertEquals("Use AppIcons (core:designsystem) instead of stock Material icons", emptyList<String>(), offenders)
    }

    private companion object {
        const val APP_ICONS = "core/designsystem/src/main/kotlin/io/github/tweeter042/alarmclock/core/designsystem/icon/AppIcons.kt"

        val PHONE_MODULES = listOf(
            "app",
            "core/alarm",
            "core/designsystem",
            "core/ui",
            "feature/alarms",
            "feature/clock",
            "feature/connected",
            "feature/integrations",
            "feature/missions",
            "feature/ringing",
            "feature/settings",
            "feature/sleep",
            "feature/widgets",
        )
    }
}
