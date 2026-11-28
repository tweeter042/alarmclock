package io.github.tweeter042.alarmclock.feature.missions.ui

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.model.alarm.MissionConfig
import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import io.github.tweeter042.alarmclock.core.model.alarm.MissionType
import io.github.tweeter042.alarmclock.core.model.entity.PhotoTarget
import io.github.tweeter042.alarmclock.core.model.entity.RegisteredCode
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.feature.missions.R
import io.github.tweeter042.alarmclock.feature.missions.logic.MemorySpec
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionLanguage
import io.github.tweeter042.alarmclock.feature.missions.logic.MissionRules

/** The themed icon of a mission type. */
val MissionType.icon: ImageVector
    @Composable @ReadOnlyComposable get() = when (this) {
        MissionType.MATH -> AppIcons.Math
        MissionType.SHAKE -> AppIcons.Shake
        MissionType.BARCODE -> AppIcons.QrCode
        MissionType.PHOTO -> AppIcons.Camera
        MissionType.STEPS -> AppIcons.Steps
        MissionType.TYPING -> AppIcons.Keyboard
        MissionType.MEMORY -> AppIcons.Memory
        MissionType.HANDWRITING -> AppIcons.Handwriting
    }

@get:StringRes
val MissionType.nameRes: Int
    get() = when (this) {
        MissionType.MATH -> R.string.mission_type_math
        MissionType.SHAKE -> R.string.mission_type_shake
        MissionType.BARCODE -> R.string.mission_type_barcode
        MissionType.PHOTO -> R.string.mission_type_photo
        MissionType.STEPS -> R.string.mission_type_steps
        MissionType.TYPING -> R.string.mission_type_typing
        MissionType.MEMORY -> R.string.mission_type_memory
        MissionType.HANDWRITING -> R.string.mission_type_handwriting
    }

@get:StringRes
val MissionType.descriptionRes: Int
    get() = when (this) {
        MissionType.MATH -> R.string.mission_type_math_desc
        MissionType.SHAKE -> R.string.mission_type_shake_desc
        MissionType.BARCODE -> R.string.mission_type_barcode_desc
        MissionType.PHOTO -> R.string.mission_type_photo_desc
        MissionType.STEPS -> R.string.mission_type_steps_desc
        MissionType.TYPING -> R.string.mission_type_typing_desc
        MissionType.MEMORY -> R.string.mission_type_memory_desc
        MissionType.HANDWRITING -> R.string.mission_type_handwriting_desc
    }

/** What the mission needs from the phone, shown in the "Add a mission" sheet (null = nothing). */
@get:StringRes
val MissionType.requirementRes: Int?
    get() = when (this) {
        MissionType.BARCODE, MissionType.PHOTO -> R.string.mission_requires_camera
        MissionType.STEPS -> R.string.mission_requires_activity
        MissionType.HANDWRITING -> R.string.mission_requires_ink_model
        else -> null
    }

@get:StringRes
val MissionDifficulty.labelRes: Int
    get() = when (this) {
        MissionDifficulty.EASY -> R.string.mission_difficulty_easy
        MissionDifficulty.MEDIUM -> R.string.mission_difficulty_medium
        MissionDifficulty.HARD -> R.string.mission_difficulty_hard
        MissionDifficulty.EXPERT -> R.string.mission_difficulty_expert
    }

/** Unit of [MissionConfig.count] ("3 problems"), or null when the count is not used. */
@get:PluralsRes
val MissionType.countPluralRes: Int?
    get() = when (this) {
        MissionType.MATH -> R.plurals.mission_count_problems
        MissionType.SHAKE -> R.plurals.mission_count_shakes
        MissionType.STEPS -> R.plurals.mission_count_steps
        MissionType.TYPING -> R.plurals.mission_count_sentences
        MissionType.MEMORY -> R.plurals.mission_count_rounds
        MissionType.HANDWRITING -> R.plurals.mission_count_words
        MissionType.BARCODE, MissionType.PHOTO -> null
    }

/** What a difficulty means for this type ("Two-digit sums and the times tables."), with the user's numerals. */
@Composable
fun difficultyExplanation(type: MissionType, difficulty: MissionDifficulty): String {
    val formatters = rememberUiFormatters()
    return when (type) {
        MissionType.MATH -> when (difficulty) {
            MissionDifficulty.EASY -> stringResource(R.string.mission_level_math_easy, formatters.time.number(EASY_MATH_LIMIT))
            MissionDifficulty.MEDIUM -> stringResource(R.string.mission_level_math_medium)
            MissionDifficulty.HARD -> stringResource(R.string.mission_level_math_hard)
            MissionDifficulty.EXPERT -> stringResource(R.string.mission_level_math_expert)
        }
        MissionType.SHAKE -> stringResource(
            when (difficulty) {
                MissionDifficulty.EASY -> R.string.mission_level_shake_easy
                MissionDifficulty.MEDIUM -> R.string.mission_level_shake_medium
                MissionDifficulty.HARD -> R.string.mission_level_shake_hard
                MissionDifficulty.EXPERT -> R.string.mission_level_shake_expert
            },
        )
        MissionType.BARCODE -> stringResource(R.string.mission_level_barcode)
        MissionType.PHOTO -> stringResource(
            when (difficulty) {
                MissionDifficulty.EASY -> R.string.mission_level_photo_easy
                MissionDifficulty.MEDIUM -> R.string.mission_level_photo_medium
                MissionDifficulty.HARD -> R.string.mission_level_photo_hard
                MissionDifficulty.EXPERT -> R.string.mission_level_photo_expert
            },
        )
        MissionType.STEPS -> stringResource(R.string.mission_level_steps)
        MissionType.TYPING -> stringResource(
            when (difficulty) {
                MissionDifficulty.EASY -> R.string.mission_level_typing_easy
                MissionDifficulty.MEDIUM -> R.string.mission_level_typing_medium
                MissionDifficulty.HARD -> R.string.mission_level_typing_hard
                MissionDifficulty.EXPERT -> R.string.mission_level_typing_expert
            },
        )
        MissionType.MEMORY -> {
            val spec = MemorySpec.of(difficulty)
            val fast = difficulty == MissionDifficulty.HARD || difficulty == MissionDifficulty.EXPERT
            stringResource(
                if (fast) R.string.mission_level_memory_fast else R.string.mission_level_memory,
                formatters.time.number(spec.gridSize),
                formatters.time.number(spec.startLength),
            )
        }
        MissionType.HANDWRITING -> stringResource(
            when (difficulty) {
                MissionDifficulty.EASY -> R.string.mission_level_ink_easy
                MissionDifficulty.MEDIUM -> R.string.mission_level_ink_medium
                MissionDifficulty.HARD -> R.string.mission_level_ink_hard
                MissionDifficulty.EXPERT -> R.string.mission_level_ink_expert
            },
        )
    }
}

/** EASY math uses numbers up to this. */
private const val EASY_MATH_LIMIT = 20

/** "3 problems", with the user's numerals. */
@Composable
fun countText(type: MissionType, count: Int): String? {
    val res = type.countPluralRes ?: return null
    val formatters = rememberUiFormatters()
    return pluralStringResource(res, count, formatters.time.number(count))
}

/**
 * One-line summary for the mission card: "3 problems · Medium", "Bathroom QR",
 * "2 words · Hard · S Pen only".
 */
@Composable
fun missionSummary(mission: MissionConfig, codes: List<RegisteredCode>, photos: List<PhotoTarget>): String {
    val formatters = rememberUiFormatters()
    val difficulty = stringResource(mission.difficulty.labelRes)
    val count = MissionRules.count(mission)
    val parts = mutableListOf<String>()
    when (mission.type) {
        MissionType.BARCODE -> {
            val chosen = codes.filter { it.id in mission.targetIds }
            parts += when {
                mission.targetIds.isEmpty() || chosen.isEmpty() -> stringResource(R.string.mission_summary_any_code)
                chosen.size == 1 -> chosen.first().label.ifBlank { stringResource(R.string.mission_code_unnamed) }
                else -> pluralStringResource(R.plurals.mission_summary_codes, chosen.size, formatters.time.number(chosen.size))
            }
        }
        MissionType.PHOTO -> {
            val chosen = photos.filter { it.id in mission.targetIds }
            parts += when {
                mission.targetIds.isEmpty() || chosen.isEmpty() -> stringResource(R.string.mission_summary_any_object)
                chosen.size == 1 -> chosen.first().label.ifBlank { stringResource(R.string.mission_object_unnamed) }
                else -> pluralStringResource(R.plurals.mission_summary_objects, chosen.size, formatters.time.number(chosen.size))
            }
            parts += difficulty
        }
        MissionType.MEMORY -> {
            parts += countText(mission.type, count).orEmpty()
            val grid = MemorySpec.of(mission.difficulty).gridSize
            parts += stringResource(R.string.mission_summary_grid, formatters.time.number(grid))
        }
        MissionType.STEPS -> parts += countText(mission.type, count).orEmpty()
        else -> {
            parts += countText(mission.type, count).orEmpty()
            parts += difficulty
        }
    }
    if (mission.type == MissionType.HANDWRITING && mission.stylusOnly) parts += stringResource(R.string.mission_summary_stylus_only)
    return parts.filter { it.isNotBlank() }.joinToString(stringResource(R.string.mission_summary_separator))
}

/** The language of the UI right now (mission sentences and handwriting words follow it). */
@Composable
@ReadOnlyComposable
fun currentMissionLanguage(): MissionLanguage {
    val tag = LocalResources.current.getString(R.string.mission_language_tag)
    return if (tag == "th") MissionLanguage.THAI else MissionLanguage.ENGLISH
}
