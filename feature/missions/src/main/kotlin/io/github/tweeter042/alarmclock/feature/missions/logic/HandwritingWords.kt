package io.github.tweeter042.alarmclock.feature.missions.logic

import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import kotlin.random.Random

/**
 * Words to write in the HANDWRITING (S Pen) mission. Harder levels use longer words, and EXPERT
 * short phrases. English uses the "en-US" recognition model, Thai the "th" model.
 */
object HandwritingWords {

    private val english: Map<MissionDifficulty, List<String>> = mapOf(
        MissionDifficulty.EASY to listOf("sun", "tea", "sky", "joy", "day", "wake", "rise", "bird", "milk", "glow", "hope", "kind"),
        MissionDifficulty.MEDIUM to listOf("smile", "coffee", "bright", "happy", "sunny", "breeze", "toast", "dream", "music", "garden", "cloud", "spring"),
        MissionDifficulty.HARD to listOf("morning", "sunshine", "sunrise", "rainbow", "awesome", "kindness", "pancake", "birdsong", "stretch", "journey", "blossom", "cheerful"),
        MissionDifficulty.EXPERT to listOf(
            "breakfast", "wonderful", "adventure", "beautiful", "good morning", "fresh start",
            "rise and shine", "new day", "sunny side", "big smile", "deep breath", "hello world",
        ),
    )

    private val thai: Map<MissionDifficulty, List<String>> = mapOf(
        MissionDifficulty.EASY to listOf("ฟ้า", "ยิ้ม", "ตื่น", "น้ำ", "ข้าว", "ดี", "ใจ", "แดด", "ลม", "นก", "ดาว", "ชา"),
        MissionDifficulty.MEDIUM to listOf("กาแฟ", "สดใส", "แสงแดด", "ตอนเช้า", "ยิ้มแย้ม", "อากาศ", "ดอกไม้", "สายลม", "ท้องฟ้า", "ความฝัน", "เสียงนก", "ขนมปัง"),
        MissionDifficulty.HARD to listOf("อรุณสวัสดิ์", "ความสุข", "พลังบวก", "เริ่มต้นใหม่", "ยามเช้า", "สดชื่น", "กำลังใจ", "รอยยิ้ม", "แสงอรุณ", "อาหารเช้า", "ออกกำลังกาย", "วันที่ดี"),
        MissionDifficulty.EXPERT to listOf(
            "วันใหม่ที่สดใส", "ตื่นเช้าอย่างมีความสุข", "พร้อมลุยวันนี้", "เช้านี้อากาศดี", "ยิ้มรับวันใหม่", "ขอให้เป็นวันที่ดี",
            "แสงแดดยามเช้า", "ดื่มน้ำสักแก้ว", "สูดหายใจลึก", "เริ่มต้นวันด้วยรอยยิ้ม", "ลุกขึ้นมาสู้", "เช้าวันใหม่",
        ),
    )

    fun all(language: MissionLanguage, difficulty: MissionDifficulty): List<String> =
        (if (language == MissionLanguage.THAI) thai else english).getValue(difficulty)

    fun pick(language: MissionLanguage, difficulty: MissionDifficulty, random: Random, avoid: Collection<String> = emptyList()): String {
        val pool = all(language, difficulty)
        return pool.filterNot { it in avoid }.ifEmpty { pool }.random(random)
    }

    /**
     * True if any recognition candidate is the [target] word. Handwriting has no reliable spaces,
     * so spaces are ignored (as well as case, zero-width characters and Thai mark order).
     */
    fun matches(candidates: List<String>, target: String): Boolean {
        val wanted = compact(target)
        return candidates.any { compact(it) == wanted }
    }

    private fun compact(text: String): String = TextNormalizer.normalize(text).replace(" ", "")
}
