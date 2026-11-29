package io.github.tweeter042.alarmclock.feature.missions.logic

import io.github.tweeter042.alarmclock.core.model.alarm.MissionDifficulty
import kotlin.random.Random

/** Language of mission content (sentences, handwriting words): the app's UI language. */
enum class MissionLanguage { ENGLISH, THAI }

/**
 * Positive morning sentences for the TYPING mission, in English and Thai, grouped by difficulty
 * (longer sentences are harder). They contain no punctuation and no apostrophes, so the user only
 * has to type letters and spaces, and every sentence is already normalised (single spaces).
 */
object MorningSentences {

    private val english: Map<MissionDifficulty, List<String>> = mapOf(
        MissionDifficulty.EASY to listOf(
            "Good morning sunshine",
            "Today is a gift",
            "Rise and shine",
            "I feel fresh today",
            "Hello new day",
            "Smile and stretch",
            "Coffee time is near",
            "I am wide awake",
            "Small steps every day",
            "Open the curtains",
            "Breathe in fresh air",
            "This day is mine",
        ),
        MissionDifficulty.MEDIUM to listOf(
            "Every morning is a brand new start",
            "I will drink a big glass of water",
            "Today I choose to be kind and calm",
            "The sun is up and so am I",
            "A slow deep breath wakes up my mind",
            "Good things are waiting for me today",
            "I am ready to make today count",
            "My bed was cozy but the day calls",
            "Fresh air and sunlight make me smile",
            "I will stretch my arms up high",
            "Little wins add up to big days",
            "Happy thoughts make a happy morning",
        ),
        MissionDifficulty.HARD to listOf(
            "The early morning light is soft and full of quiet promise",
            "I am grateful for a new day and a fresh chance",
            "Today I will move my body and feed my mind well",
            "A warm breakfast and a calm plan make the day easier",
            "Birds are singing outside and the whole world is waking up",
            "I will do one thing at a time and do it well",
            "My future self will thank me for getting up right now",
            "Each sunrise reminds me that I can always begin again",
            "I have the energy to handle whatever today brings",
            "A short walk in the sun will clear my sleepy head",
            "Kind words and a big smile will brighten every room",
            "I am awake and ready to learn something new today",
        ),
        MissionDifficulty.EXPERT to listOf(
            "The best part of waking up early is the peaceful hour before the world gets busy",
            "Today I will drink enough water and take short breaks and go to bed on time",
            "I choose to start this morning with patience and gratitude and a little bit of courage",
            "Even if yesterday was hard this new morning gives me another chance to do my best",
            "A glass of water and some sunlight and a gentle stretch are the perfect way to begin",
            "I will greet the people I meet today with a warm smile and an open heart",
            "Great days are built from small good choices and the first one is getting out of bed",
            "The coffee is brewing and the sky is getting brighter and I am ready for today",
            "I am proud of myself for waking up and I will make this morning a good one",
            "Slow mornings are lovely but today I am up and moving with energy and purpose",
            "Every new sunrise brings fresh ideas and new friends and plenty of reasons to smile",
            "My plan for today is simple to be kind and stay curious and enjoy the little things",
        ),
    )

    private val thai: Map<MissionDifficulty, List<String>> = mapOf(
        MissionDifficulty.EASY to listOf(
            "อรุณสวัสดิ์",
            "ตื่นแล้วจ้า",
            "วันนี้อากาศดี",
            "ยิ้มรับวันใหม่",
            "สดชื่นแจ่มใส",
            "เช้านี้สดใส",
            "ลุกขึ้นเถอะ",
            "ดื่มน้ำสักแก้ว",
            "ยืดเส้นยืดสาย",
            "วันใหม่มาแล้ว",
            "พร้อมลุยแล้ว",
            "เปิดม่านรับแดด",
        ),
        MissionDifficulty.MEDIUM to listOf(
            "เช้านี้ฉันตื่นมาพร้อมรอยยิ้ม",
            "ดื่มน้ำเปล่าสักแก้วให้สดชื่น",
            "แสงแดดยามเช้าช่วยให้ตาสว่าง",
            "วันนี้จะเป็นวันที่ดีแน่นอน",
            "ลุกจากเตียงแล้วยืดเส้นยืดสาย",
            "เสียงนกร้องบอกว่าเช้าแล้ว",
            "ฉันพร้อมเริ่มต้นวันใหม่แล้ว",
            "อากาศยามเช้าสดชื่นที่สุด",
            "กาแฟหอมกรุ่นรออยู่ในครัว",
            "เริ่มวันด้วยความคิดที่ดี",
            "ทุกเช้าคือโอกาสครั้งใหม่",
            "วันนี้ฉันจะใจดีกับตัวเอง",
        ),
        MissionDifficulty.HARD to listOf(
            "เช้านี้ท้องฟ้าแจ่มใส และฉันก็พร้อมออกไปลุยแล้ว",
            "ขอบคุณสำหรับวันใหม่ที่เต็มไปด้วยโอกาส",
            "ดื่มน้ำหนึ่งแก้วแล้วสูดอากาศบริสุทธิ์ยามเช้า",
            "วันนี้ฉันจะทำทีละอย่างอย่างตั้งใจที่สุด",
            "แสงแรกของวันเตือนให้ฉันเริ่มต้นใหม่ได้เสมอ",
            "อาหารเช้าที่อร่อยช่วยให้ร่างกายมีแรง",
            "ตัวฉันในอนาคตจะขอบคุณที่ลุกขึ้นตอนนี้",
            "ฉันมีพลังมากพอที่จะรับมือกับทุกเรื่องในวันนี้",
            "เดินรับแดดสักนิดแล้วความง่วงจะหายไป",
            "รอยยิ้มของฉันจะทำให้วันนี้สดใสขึ้น",
            "นกน้อยร้องเพลงอยู่ข้างนอก โลกกำลังตื่นขึ้นมา",
            "เช้านี้ฉันตื่นแล้ว และพร้อมเรียนรู้สิ่งใหม่",
        ),
        MissionDifficulty.EXPERT to listOf(
            "ช่วงเวลาที่ดีที่สุดของการตื่นเช้า คือความสงบก่อนที่โลกจะวุ่นวาย",
            "วันนี้ฉันจะดื่มน้ำให้พอ พักสายตาบ้าง และเข้านอนให้ตรงเวลา",
            "ฉันเลือกเริ่มต้นเช้านี้ด้วยความอดทน ความขอบคุณ และความกล้า",
            "ถึงเมื่อวานจะเหนื่อย แต่เช้าวันใหม่ให้โอกาสฉันทำให้ดีที่สุดอีกครั้ง",
            "น้ำหนึ่งแก้ว แสงแดดยามเช้า และการยืดตัวสักนิด คือการเริ่มวันที่สมบูรณ์แบบ",
            "ฉันจะทักทายทุกคนที่เจอวันนี้ด้วยรอยยิ้มที่อบอุ่นและใจที่เปิดกว้าง",
            "วันที่ดีเริ่มจากการตัดสินใจเรื่องเล็ก และเรื่องแรกคือการลุกจากเตียง",
            "กาแฟกำลังหอม ท้องฟ้ากำลังสว่าง และฉันก็พร้อมสำหรับวันนี้แล้ว",
            "ฉันภูมิใจในตัวเองที่ตื่นขึ้นมาได้ และจะทำให้เช้านี้เป็นเช้าที่ดี",
            "เช้าที่เนิบช้าก็น่ารัก แต่วันนี้ฉันจะลุกขึ้นมาอย่างมีพลังและมีเป้าหมาย",
            "แสงอาทิตย์ยามเช้าพาความคิดใหม่ เพื่อนใหม่ และเหตุผลมากมายให้ยิ้มได้",
            "แผนของฉันวันนี้ง่ายมาก คือใจดี อยากรู้อยากเห็น และมีความสุขกับสิ่งเล็กน้อย",
        ),
    )

    /** Every sentence for [language] and [difficulty]. */
    fun all(language: MissionLanguage, difficulty: MissionDifficulty): List<String> =
        bank(language).getValue(difficulty)

    /** Every sentence for [language], all difficulties. */
    fun all(language: MissionLanguage): List<String> = bank(language).values.flatten()

    /**
     * A random sentence for [difficulty], avoiding [avoid] (the sentences already shown in this
     * mission) while others are left.
     */
    fun pick(language: MissionLanguage, difficulty: MissionDifficulty, random: Random, avoid: Collection<String> = emptyList()): String {
        val pool = all(language, difficulty)
        val fresh = pool.filterNot { it in avoid }
        return (fresh.ifEmpty { pool }).random(random)
    }

    private fun bank(language: MissionLanguage) = if (language == MissionLanguage.THAI) thai else english
}
