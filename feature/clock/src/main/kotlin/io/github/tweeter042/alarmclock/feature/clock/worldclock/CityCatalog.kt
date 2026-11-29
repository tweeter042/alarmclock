package io.github.tweeter042.alarmclock.feature.clock.worldclock

import androidx.compose.runtime.Immutable

/** A country name in both app languages. */
@Immutable
data class Country(val nameEn: String, val nameTh: String) {
    fun name(thai: Boolean): String = if (thai) nameTh else nameEn
}

/**
 * A city of the built-in world clock table: English and Thai names, its country and its
 * java.time zone. [aliases] are extra search terms (old names, common abbreviations).
 */
@Immutable
data class City(
    /** Stable key (lowercase ASCII). */
    val id: String,
    val nameEn: String,
    val nameTh: String,
    val country: Country,
    val zoneId: String,
    val aliases: List<String> = emptyList(),
) {
    fun name(thai: Boolean): String = if (thai) nameTh else nameEn
}

/**
 * The built-in city table (more than 200 major cities on every continent). Pure data, shared by
 * the add-city search, the list and the local-city line of the hero clock.
 *
 * Within one zone the first city listed is the zone's "primary" city: it names a world clock that
 * was saved without a label and the phone's own zone.
 */
object CityCatalog {

    val all: List<City> by lazy { buildList { addAll(asia); addAll(europe); addAll(africa); addAll(americas); addAll(oceania) } }

    private val byId: Map<String, City> by lazy { all.associateBy { it.id } }
    private val primaryByZone: Map<String, City> by lazy {
        LinkedHashMap<String, City>().apply { all.forEach { putIfAbsent(it.zoneId, it) } }
    }

    /** Every zone id the table covers. */
    val zoneIds: Set<String> get() = primaryByZone.keys

    fun byId(id: String): City? = byId[id]

    /** The first city listed for [zoneId] (e.g. "Asia/Tokyo" → Tokyo), or null. */
    fun primaryFor(zoneId: String): City? = primaryByZone[zoneId]

    /** The city a saved world clock refers to: [label] matched by English/Thai name or id within [zoneId]. */
    fun find(zoneId: String, label: String): City? {
        val wanted = label.trim()
        if (wanted.isEmpty()) return primaryFor(zoneId)
        return all.firstOrNull { city ->
            city.zoneId == zoneId &&
                (city.nameEn.equals(wanted, ignoreCase = true) || city.nameTh == wanted || city.id.equals(wanted, ignoreCase = true))
        }
    }

    // --- Countries --------------------------------------------------------------------------

    private val TH = Country("Thailand", "ไทย")
    private val JP = Country("Japan", "ญี่ปุ่น")
    private val KR = Country("South Korea", "เกาหลีใต้")
    private val KP = Country("North Korea", "เกาหลีเหนือ")
    private val CN = Country("China", "จีน")
    private val HK = Country("Hong Kong", "ฮ่องกง")
    private val MO = Country("Macao", "มาเก๊า")
    private val TW = Country("Taiwan", "ไต้หวัน")
    private val SG = Country("Singapore", "สิงคโปร์")
    private val MY = Country("Malaysia", "มาเลเซีย")
    private val ID = Country("Indonesia", "อินโดนีเซีย")
    private val PH = Country("Philippines", "ฟิลิปปินส์")
    private val VN = Country("Vietnam", "เวียดนาม")
    private val KH = Country("Cambodia", "กัมพูชา")
    private val LA = Country("Laos", "ลาว")
    private val MM = Country("Myanmar", "เมียนมา")
    private val BN = Country("Brunei", "บรูไน")
    private val TL = Country("Timor-Leste", "ติมอร์-เลสเต")
    private val MN = Country("Mongolia", "มองโกเลีย")
    private val IN = Country("India", "อินเดีย")
    private val PK = Country("Pakistan", "ปากีสถาน")
    private val BD = Country("Bangladesh", "บังกลาเทศ")
    private val NP = Country("Nepal", "เนปาล")
    private val BT = Country("Bhutan", "ภูฏาน")
    private val LK = Country("Sri Lanka", "ศรีลังกา")
    private val MV = Country("Maldives", "มัลดีฟส์")
    private val AF = Country("Afghanistan", "อัฟกานิสถาน")
    private val UZ = Country("Uzbekistan", "อุซเบกิสถาน")
    private val KZ = Country("Kazakhstan", "คาซัคสถาน")
    private val KG = Country("Kyrgyzstan", "คีร์กีซสถาน")
    private val TJ = Country("Tajikistan", "ทาจิกิสถาน")
    private val TM = Country("Turkmenistan", "เติร์กเมนิสถาน")
    private val IR = Country("Iran", "อิหร่าน")
    private val IQ = Country("Iraq", "อิรัก")
    private val KW = Country("Kuwait", "คูเวต")
    private val SA = Country("Saudi Arabia", "ซาอุดีอาระเบีย")
    private val QA = Country("Qatar", "กาตาร์")
    private val AE = Country("United Arab Emirates", "สหรัฐอาหรับเอมิเรตส์")
    private val OM = Country("Oman", "โอมาน")
    private val BH = Country("Bahrain", "บาห์เรน")
    private val JO = Country("Jordan", "จอร์แดน")
    private val LB = Country("Lebanon", "เลบานอน")
    private val SY = Country("Syria", "ซีเรีย")
    private val IL = Country("Israel", "อิสราเอล")
    private val AZ = Country("Azerbaijan", "อาเซอร์ไบจาน")
    private val GE = Country("Georgia", "จอร์เจีย")
    private val AM = Country("Armenia", "อาร์มีเนีย")
    private val TR = Country("Türkiye", "ตุรกี")
    private val RU = Country("Russia", "รัสเซีย")
    private val GB = Country("United Kingdom", "สหราชอาณาจักร")
    private val IE = Country("Ireland", "ไอร์แลนด์")
    private val PT = Country("Portugal", "โปรตุเกส")
    private val ES = Country("Spain", "สเปน")
    private val FR = Country("France", "ฝรั่งเศส")
    private val BE = Country("Belgium", "เบลเยียม")
    private val NL = Country("Netherlands", "เนเธอร์แลนด์")
    private val LU = Country("Luxembourg", "ลักเซมเบิร์ก")
    private val DE = Country("Germany", "เยอรมนี")
    private val CH = Country("Switzerland", "สวิตเซอร์แลนด์")
    private val AT = Country("Austria", "ออสเตรีย")
    private val IT = Country("Italy", "อิตาลี")
    private val CZ = Country("Czechia", "เช็กเกีย")
    private val PL = Country("Poland", "โปแลนด์")
    private val HU = Country("Hungary", "ฮังการี")
    private val DK = Country("Denmark", "เดนมาร์ก")
    private val SE = Country("Sweden", "สวีเดน")
    private val NO = Country("Norway", "นอร์เวย์")
    private val FI = Country("Finland", "ฟินแลนด์")
    private val IS = Country("Iceland", "ไอซ์แลนด์")
    private val GR = Country("Greece", "กรีซ")
    private val RO = Country("Romania", "โรมาเนีย")
    private val BG = Country("Bulgaria", "บัลแกเรีย")
    private val RS = Country("Serbia", "เซอร์เบีย")
    private val HR = Country("Croatia", "โครเอเชีย")
    private val UA = Country("Ukraine", "ยูเครน")
    private val BY = Country("Belarus", "เบลารุส")
    private val LT = Country("Lithuania", "ลิทัวเนีย")
    private val LV = Country("Latvia", "ลัตเวีย")
    private val EE = Country("Estonia", "เอสโตเนีย")
    private val MT = Country("Malta", "มอลตา")
    private val EG = Country("Egypt", "อียิปต์")
    private val MA = Country("Morocco", "โมร็อกโก")
    private val NG = Country("Nigeria", "ไนจีเรีย")
    private val GH = Country("Ghana", "กานา")
    private val KE = Country("Kenya", "เคนยา")
    private val ET = Country("Ethiopia", "เอธิโอเปีย")
    private val ZA = Country("South Africa", "แอฟริกาใต้")
    private val TN = Country("Tunisia", "ตูนิเซีย")
    private val DZ = Country("Algeria", "แอลจีเรีย")
    private val SN = Country("Senegal", "เซเนกัล")
    private val CD = Country("DR Congo", "สาธารณรัฐประชาธิปไตยคองโก")
    private val AO = Country("Angola", "แองโกลา")
    private val TZ = Country("Tanzania", "แทนซาเนีย")
    private val UG = Country("Uganda", "ยูกันดา")
    private val SD = Country("Sudan", "ซูดาน")
    private val LY = Country("Libya", "ลิเบีย")
    private val MU = Country("Mauritius", "มอริเชียส")
    private val MG = Country("Madagascar", "มาดากัสการ์")
    private val ZW = Country("Zimbabwe", "ซิมบับเว")
    private val RW = Country("Rwanda", "รวันดา")
    private val US = Country("United States", "สหรัฐอเมริกา")
    private val CA = Country("Canada", "แคนาดา")
    private val MX = Country("Mexico", "เม็กซิโก")
    private val CU = Country("Cuba", "คิวบา")
    private val PA = Country("Panama", "ปานามา")
    private val CR = Country("Costa Rica", "คอสตาริกา")
    private val GT = Country("Guatemala", "กัวเตมาลา")
    private val JM = Country("Jamaica", "จาเมกา")
    private val PR = Country("Puerto Rico", "เปอร์โตริโก")
    private val DO = Country("Dominican Republic", "สาธารณรัฐโดมินิกัน")
    private val CO = Country("Colombia", "โคลอมเบีย")
    private val PE = Country("Peru", "เปรู")
    private val EC = Country("Ecuador", "เอกวาดอร์")
    private val VE = Country("Venezuela", "เวเนซุเอลา")
    private val BO = Country("Bolivia", "โบลิเวีย")
    private val CL = Country("Chile", "ชิลี")
    private val AR = Country("Argentina", "อาร์เจนตินา")
    private val UY = Country("Uruguay", "อุรุกวัย")
    private val PY = Country("Paraguay", "ปารากวัย")
    private val BR = Country("Brazil", "บราซิล")
    private val GL = Country("Greenland", "กรีนแลนด์")
    private val CV = Country("Cabo Verde", "กาบูเวร์ดี")
    private val AU = Country("Australia", "ออสเตรเลีย")
    private val NZ = Country("New Zealand", "นิวซีแลนด์")
    private val FJ = Country("Fiji", "ฟีจี")
    private val PG = Country("Papua New Guinea", "ปาปัวนิวกินี")
    private val NC = Country("New Caledonia", "นิวแคลิโดเนีย")
    private val WS = Country("Samoa", "ซามัว")
    private val PF = Country("French Polynesia", "เฟรนช์โปลินีเซีย")
    private val GU = Country("Guam", "กวม")
    private val KI = Country("Kiribati", "คิริบาส")
    private val AS = Country("American Samoa", "อเมริกันซามัว")

    private fun c(id: String, en: String, th: String, country: Country, zone: String, vararg aliases: String) =
        City(id, en, th, country, zone, aliases.toList())

    // --- Cities (the primary city of each zone comes first) -----------------------------------

    private val asia = listOf(
        c("bangkok", "Bangkok", "กรุงเทพฯ", TH, "Asia/Bangkok", "Krung Thep", "กรุงเทพมหานคร"),
        c("chiang_mai", "Chiang Mai", "เชียงใหม่", TH, "Asia/Bangkok"),
        c("phuket", "Phuket", "ภูเก็ต", TH, "Asia/Bangkok"),
        c("khon_kaen", "Khon Kaen", "ขอนแก่น", TH, "Asia/Bangkok"),
        c("tokyo", "Tokyo", "โตเกียว", JP, "Asia/Tokyo"),
        c("osaka", "Osaka", "โอซากา", JP, "Asia/Tokyo"),
        c("kyoto", "Kyoto", "เกียวโต", JP, "Asia/Tokyo"),
        c("sapporo", "Sapporo", "ซัปโปโร", JP, "Asia/Tokyo"),
        c("fukuoka", "Fukuoka", "ฟูกูโอกะ", JP, "Asia/Tokyo"),
        c("seoul", "Seoul", "โซล", KR, "Asia/Seoul"),
        c("busan", "Busan", "ปูซาน", KR, "Asia/Seoul", "Pusan"),
        c("pyongyang", "Pyongyang", "เปียงยาง", KP, "Asia/Pyongyang"),
        c("shanghai", "Shanghai", "เซี่ยงไฮ้", CN, "Asia/Shanghai"),
        c("beijing", "Beijing", "ปักกิ่ง", CN, "Asia/Shanghai", "Peking"),
        c("guangzhou", "Guangzhou", "กวางโจว", CN, "Asia/Shanghai", "Canton"),
        c("shenzhen", "Shenzhen", "เซินเจิ้น", CN, "Asia/Shanghai"),
        c("chengdu", "Chengdu", "เฉิงตู", CN, "Asia/Shanghai"),
        c("kunming", "Kunming", "คุนหมิง", CN, "Asia/Shanghai"),
        c("xian", "Xi'an", "ซีอาน", CN, "Asia/Shanghai", "Xian"),
        c("hong_kong", "Hong Kong", "ฮ่องกง", HK, "Asia/Hong_Kong"),
        c("macao", "Macao", "มาเก๊า", MO, "Asia/Macau", "Macau"),
        c("taipei", "Taipei", "ไทเป", TW, "Asia/Taipei"),
        c("kaohsiung", "Kaohsiung", "เกาสง", TW, "Asia/Taipei"),
        c("singapore", "Singapore", "สิงคโปร์", SG, "Asia/Singapore"),
        c("kuala_lumpur", "Kuala Lumpur", "กัวลาลัมเปอร์", MY, "Asia/Kuala_Lumpur", "KL"),
        c("penang", "Penang", "ปีนัง", MY, "Asia/Kuala_Lumpur", "George Town"),
        c("kuching", "Kuching", "กูชิง", MY, "Asia/Kuching"),
        c("kota_kinabalu", "Kota Kinabalu", "โกตากินาบาลู", MY, "Asia/Kuching"),
        c("jakarta", "Jakarta", "จาการ์ตา", ID, "Asia/Jakarta"),
        c("bali", "Bali", "บาหลี", ID, "Asia/Makassar", "Denpasar"),
        c("jayapura", "Jayapura", "จายาปูรา", ID, "Asia/Jayapura"),
        c("manila", "Manila", "มะนิลา", PH, "Asia/Manila"),
        c("cebu", "Cebu", "เซบู", PH, "Asia/Manila"),
        c("ho_chi_minh_city", "Ho Chi Minh City", "นครโฮจิมินห์", VN, "Asia/Ho_Chi_Minh", "Saigon", "ไซ่ง่อน"),
        c("hanoi", "Hanoi", "ฮานอย", VN, "Asia/Ho_Chi_Minh"),
        c("da_nang", "Da Nang", "ดานัง", VN, "Asia/Ho_Chi_Minh"),
        c("phnom_penh", "Phnom Penh", "พนมเปญ", KH, "Asia/Phnom_Penh"),
        c("siem_reap", "Siem Reap", "เสียมราฐ", KH, "Asia/Phnom_Penh", "เสียมเรียบ"),
        c("vientiane", "Vientiane", "เวียงจันทน์", LA, "Asia/Vientiane"),
        c("luang_prabang", "Luang Prabang", "หลวงพระบาง", LA, "Asia/Vientiane"),
        c("yangon", "Yangon", "ย่างกุ้ง", MM, "Asia/Yangon", "Rangoon"),
        c("mandalay", "Mandalay", "มัณฑะเลย์", MM, "Asia/Yangon"),
        c("bandar_seri_begawan", "Bandar Seri Begawan", "บันดาร์เสรีเบกาวัน", BN, "Asia/Brunei"),
        c("dili", "Dili", "ดิลี", TL, "Asia/Dili"),
        c("ulaanbaatar", "Ulaanbaatar", "อูลานบาตอร์", MN, "Asia/Ulaanbaatar", "Ulan Bator"),
        c("kolkata", "Kolkata", "โกลกาตา", IN, "Asia/Kolkata", "Calcutta"),
        c("new_delhi", "New Delhi", "นิวเดลี", IN, "Asia/Kolkata", "Delhi"),
        c("mumbai", "Mumbai", "มุมไบ", IN, "Asia/Kolkata", "Bombay"),
        c("bengaluru", "Bengaluru", "เบงคลูรู", IN, "Asia/Kolkata", "Bangalore", "บังกาลอร์"),
        c("chennai", "Chennai", "เจนไน", IN, "Asia/Kolkata", "Madras"),
        c("hyderabad", "Hyderabad", "ไฮเดอราบาด", IN, "Asia/Kolkata"),
        c("karachi", "Karachi", "การาจี", PK, "Asia/Karachi"),
        c("lahore", "Lahore", "ลาฮอร์", PK, "Asia/Karachi"),
        c("islamabad", "Islamabad", "อิสลามาบาด", PK, "Asia/Karachi"),
        c("dhaka", "Dhaka", "ธากา", BD, "Asia/Dhaka", "Dacca"),
        c("kathmandu", "Kathmandu", "กาฐมาณฑุ", NP, "Asia/Kathmandu"),
        c("thimphu", "Thimphu", "ทิมพู", BT, "Asia/Thimphu"),
        c("colombo", "Colombo", "โคลัมโบ", LK, "Asia/Colombo"),
        c("male", "Malé", "มาเล", MV, "Indian/Maldives", "Male"),
        c("kabul", "Kabul", "คาบูล", AF, "Asia/Kabul"),
        c("tashkent", "Tashkent", "ทาชเคนต์", UZ, "Asia/Tashkent"),
        c("almaty", "Almaty", "อัลมาตี", KZ, "Asia/Almaty"),
        c("astana", "Astana", "อัสตานา", KZ, "Asia/Almaty"),
        c("bishkek", "Bishkek", "บิชเคก", KG, "Asia/Bishkek"),
        c("dushanbe", "Dushanbe", "ดูชานเบ", TJ, "Asia/Dushanbe"),
        c("ashgabat", "Ashgabat", "อาชกาบัต", TM, "Asia/Ashgabat"),
        c("tehran", "Tehran", "เตหะราน", IR, "Asia/Tehran"),
        c("baghdad", "Baghdad", "แบกแดด", IQ, "Asia/Baghdad"),
        c("kuwait_city", "Kuwait City", "คูเวตซิตี", KW, "Asia/Kuwait"),
        c("riyadh", "Riyadh", "ริยาด", SA, "Asia/Riyadh"),
        c("jeddah", "Jeddah", "เจดดาห์", SA, "Asia/Riyadh"),
        c("mecca", "Mecca", "มักกะฮ์", SA, "Asia/Riyadh", "Makkah", "เมกกะ"),
        c("doha", "Doha", "โดฮา", QA, "Asia/Qatar"),
        c("dubai", "Dubai", "ดูไบ", AE, "Asia/Dubai"),
        c("abu_dhabi", "Abu Dhabi", "อาบูดาบี", AE, "Asia/Dubai"),
        c("muscat", "Muscat", "มัสกัต", OM, "Asia/Muscat"),
        c("manama", "Manama", "มานามา", BH, "Asia/Bahrain"),
        c("amman", "Amman", "อัมมาน", JO, "Asia/Amman"),
        c("beirut", "Beirut", "เบรุต", LB, "Asia/Beirut"),
        c("damascus", "Damascus", "ดามัสกัส", SY, "Asia/Damascus"),
        c("jerusalem", "Jerusalem", "เยรูซาเลม", IL, "Asia/Jerusalem"),
        c("tel_aviv", "Tel Aviv", "เทลอาวีฟ", IL, "Asia/Jerusalem"),
        c("baku", "Baku", "บากู", AZ, "Asia/Baku"),
        c("tbilisi", "Tbilisi", "ทบิลีซี", GE, "Asia/Tbilisi"),
        c("yerevan", "Yerevan", "เยเรวาน", AM, "Asia/Yerevan"),
        c("vladivostok", "Vladivostok", "วลาดีวอสตอค", RU, "Asia/Vladivostok"),
        c("novosibirsk", "Novosibirsk", "โนโวซีบีสค์", RU, "Asia/Novosibirsk"),
        c("yekaterinburg", "Yekaterinburg", "เยคาเตรินบุร์ก", RU, "Asia/Yekaterinburg"),
    )

    private val europe = listOf(
        c("london", "London", "ลอนดอน", GB, "Europe/London"),
        c("manchester", "Manchester", "แมนเชสเตอร์", GB, "Europe/London"),
        c("edinburgh", "Edinburgh", "เอดินบะระ", GB, "Europe/London"),
        c("dublin", "Dublin", "ดับลิน", IE, "Europe/Dublin"),
        c("lisbon", "Lisbon", "ลิสบอน", PT, "Europe/Lisbon", "Lisboa"),
        c("madrid", "Madrid", "มาดริด", ES, "Europe/Madrid"),
        c("barcelona", "Barcelona", "บาร์เซโลนา", ES, "Europe/Madrid"),
        c("paris", "Paris", "ปารีส", FR, "Europe/Paris"),
        c("nice", "Nice", "นีซ", FR, "Europe/Paris"),
        c("brussels", "Brussels", "บรัสเซลส์", BE, "Europe/Brussels", "Bruxelles"),
        c("amsterdam", "Amsterdam", "อัมสเตอร์ดัม", NL, "Europe/Amsterdam"),
        c("luxembourg", "Luxembourg", "ลักเซมเบิร์ก", LU, "Europe/Luxembourg"),
        c("berlin", "Berlin", "เบอร์ลิน", DE, "Europe/Berlin"),
        c("munich", "Munich", "มิวนิก", DE, "Europe/Berlin", "München"),
        c("frankfurt", "Frankfurt", "แฟรงก์เฟิร์ต", DE, "Europe/Berlin"),
        c("hamburg", "Hamburg", "ฮัมบูร์ก", DE, "Europe/Berlin"),
        c("zurich", "Zurich", "ซูริก", CH, "Europe/Zurich", "Zürich", "ซือริช"),
        c("geneva", "Geneva", "เจนีวา", CH, "Europe/Zurich", "Genève"),
        c("vienna", "Vienna", "เวียนนา", AT, "Europe/Vienna", "Wien"),
        c("rome", "Rome", "โรม", IT, "Europe/Rome", "Roma"),
        c("milan", "Milan", "มิลาน", IT, "Europe/Rome", "Milano"),
        c("venice", "Venice", "เวนิส", IT, "Europe/Rome", "Venezia"),
        c("prague", "Prague", "ปราก", CZ, "Europe/Prague", "Praha"),
        c("warsaw", "Warsaw", "วอร์ซอ", PL, "Europe/Warsaw", "Warszawa"),
        c("budapest", "Budapest", "บูดาเปสต์", HU, "Europe/Budapest"),
        c("copenhagen", "Copenhagen", "โคเปนเฮเกน", DK, "Europe/Copenhagen", "København"),
        c("stockholm", "Stockholm", "สตอกโฮล์ม", SE, "Europe/Stockholm"),
        c("oslo", "Oslo", "ออสโล", NO, "Europe/Oslo"),
        c("helsinki", "Helsinki", "เฮลซิงกิ", FI, "Europe/Helsinki"),
        c("reykjavik", "Reykjavík", "เรคยาวิก", IS, "Atlantic/Reykjavik", "Reykjavik"),
        c("athens", "Athens", "เอเธนส์", GR, "Europe/Athens"),
        c("bucharest", "Bucharest", "บูคาเรสต์", RO, "Europe/Bucharest"),
        c("sofia", "Sofia", "โซเฟีย", BG, "Europe/Sofia"),
        c("belgrade", "Belgrade", "เบลเกรด", RS, "Europe/Belgrade"),
        c("zagreb", "Zagreb", "ซาเกร็บ", HR, "Europe/Zagreb"),
        c("kyiv", "Kyiv", "เคียฟ", UA, "Europe/Kyiv", "Kiev"),
        c("moscow", "Moscow", "มอสโก", RU, "Europe/Moscow", "Moskva"),
        c("saint_petersburg", "Saint Petersburg", "เซนต์ปีเตอร์สเบิร์ก", RU, "Europe/Moscow", "St Petersburg", "Leningrad"),
        c("minsk", "Minsk", "มินสก์", BY, "Europe/Minsk"),
        c("vilnius", "Vilnius", "วิลนีอุส", LT, "Europe/Vilnius"),
        c("riga", "Riga", "รีกา", LV, "Europe/Riga"),
        c("tallinn", "Tallinn", "ทาลลินน์", EE, "Europe/Tallinn"),
        c("valletta", "Valletta", "วัลเลตตา", MT, "Europe/Malta"),
        c("istanbul", "Istanbul", "อิสตันบูล", TR, "Europe/Istanbul"),
        c("ankara", "Ankara", "อังการา", TR, "Europe/Istanbul"),
    )

    private val africa = listOf(
        c("cairo", "Cairo", "ไคโร", EG, "Africa/Cairo"),
        c("casablanca", "Casablanca", "คาซาบลังกา", MA, "Africa/Casablanca"),
        c("marrakesh", "Marrakesh", "มาร์ราเกช", MA, "Africa/Casablanca", "Marrakech"),
        c("lagos", "Lagos", "ลากอส", NG, "Africa/Lagos"),
        c("accra", "Accra", "อักกรา", GH, "Africa/Accra"),
        c("nairobi", "Nairobi", "ไนโรบี", KE, "Africa/Nairobi"),
        c("addis_ababa", "Addis Ababa", "แอดดิสอาบาบา", ET, "Africa/Addis_Ababa"),
        c("johannesburg", "Johannesburg", "โจฮันเนสเบิร์ก", ZA, "Africa/Johannesburg"),
        c("cape_town", "Cape Town", "เคปทาวน์", ZA, "Africa/Johannesburg"),
        c("tunis", "Tunis", "ตูนิส", TN, "Africa/Tunis"),
        c("algiers", "Algiers", "แอลเจียร์", DZ, "Africa/Algiers"),
        c("dakar", "Dakar", "ดาการ์", SN, "Africa/Dakar"),
        c("kinshasa", "Kinshasa", "กินชาซา", CD, "Africa/Kinshasa"),
        c("luanda", "Luanda", "ลูอันดา", AO, "Africa/Luanda"),
        c("dar_es_salaam", "Dar es Salaam", "ดาร์เอสซาลาม", TZ, "Africa/Dar_es_Salaam"),
        c("kampala", "Kampala", "กัมปาลา", UG, "Africa/Kampala"),
        c("khartoum", "Khartoum", "คาร์ทูม", SD, "Africa/Khartoum"),
        c("tripoli", "Tripoli", "ตริโปลี", LY, "Africa/Tripoli"),
        c("port_louis", "Port Louis", "พอร์ตหลุยส์", MU, "Indian/Mauritius"),
        c("antananarivo", "Antananarivo", "อันตานานารีโว", MG, "Indian/Antananarivo"),
        c("harare", "Harare", "ฮาราเร", ZW, "Africa/Harare"),
        c("kigali", "Kigali", "คิกาลี", RW, "Africa/Kigali"),
    )

    private val americas = listOf(
        c("new_york", "New York", "นิวยอร์ก", US, "America/New_York", "NYC"),
        c("washington", "Washington, D.C.", "วอชิงตัน ดี.ซี.", US, "America/New_York", "Washington DC"),
        c("boston", "Boston", "บอสตัน", US, "America/New_York"),
        c("miami", "Miami", "ไมแอมี", US, "America/New_York"),
        c("atlanta", "Atlanta", "แอตแลนตา", US, "America/New_York"),
        c("detroit", "Detroit", "ดีทรอยต์", US, "America/Detroit"),
        c("chicago", "Chicago", "ชิคาโก", US, "America/Chicago"),
        c("houston", "Houston", "ฮิวสตัน", US, "America/Chicago"),
        c("dallas", "Dallas", "ดัลลัส", US, "America/Chicago"),
        c("new_orleans", "New Orleans", "นิวออร์ลีนส์", US, "America/Chicago"),
        c("denver", "Denver", "เดนเวอร์", US, "America/Denver"),
        c("phoenix", "Phoenix", "ฟีนิกซ์", US, "America/Phoenix"),
        c("los_angeles", "Los Angeles", "ลอสแอนเจลิส", US, "America/Los_Angeles", "LA"),
        c("san_francisco", "San Francisco", "ซานฟรานซิสโก", US, "America/Los_Angeles", "SF"),
        c("seattle", "Seattle", "ซีแอตเทิล", US, "America/Los_Angeles"),
        c("las_vegas", "Las Vegas", "ลาสเวกัส", US, "America/Los_Angeles"),
        c("anchorage", "Anchorage", "แองเคอเรจ", US, "America/Anchorage"),
        c("honolulu", "Honolulu", "โฮโนลูลู", US, "Pacific/Honolulu", "Hawaii", "ฮาวาย"),
        c("toronto", "Toronto", "โทรอนโต", CA, "America/Toronto"),
        c("montreal", "Montreal", "มอนทรีออล", CA, "America/Toronto", "Montréal"),
        c("ottawa", "Ottawa", "ออตตาวา", CA, "America/Toronto"),
        c("vancouver", "Vancouver", "แวนคูเวอร์", CA, "America/Vancouver"),
        c("calgary", "Calgary", "แคลกะรี", CA, "America/Edmonton"),
        c("winnipeg", "Winnipeg", "วินนิเพก", CA, "America/Winnipeg"),
        c("halifax", "Halifax", "แฮลิแฟกซ์", CA, "America/Halifax"),
        c("st_johns", "St. John's", "เซนต์จอห์นส์", CA, "America/St_Johns", "Saint John's"),
        c("mexico_city", "Mexico City", "เม็กซิโกซิตี", MX, "America/Mexico_City", "CDMX"),
        c("cancun", "Cancún", "แคนคูน", MX, "America/Cancun", "Cancun"),
        c("havana", "Havana", "ฮาวานา", CU, "America/Havana", "La Habana"),
        c("panama_city", "Panama City", "ปานามาซิตี", PA, "America/Panama"),
        c("san_jose_cr", "San José", "ซานโฮเซ", CR, "America/Costa_Rica", "San Jose"),
        c("guatemala_city", "Guatemala City", "กัวเตมาลาซิตี", GT, "America/Guatemala"),
        c("kingston", "Kingston", "คิงส์ตัน", JM, "America/Jamaica"),
        c("san_juan", "San Juan", "ซานฮวน", PR, "America/Puerto_Rico"),
        c("santo_domingo", "Santo Domingo", "ซานโตโดมิงโก", DO, "America/Santo_Domingo"),
        c("bogota", "Bogotá", "โบโกตา", CO, "America/Bogota", "Bogota"),
        c("lima", "Lima", "ลิมา", PE, "America/Lima"),
        c("quito", "Quito", "กีโต", EC, "America/Guayaquil"),
        c("caracas", "Caracas", "การากัส", VE, "America/Caracas"),
        c("la_paz", "La Paz", "ลาปาซ", BO, "America/La_Paz"),
        c("santiago", "Santiago", "ซานติอาโก", CL, "America/Santiago"),
        c("buenos_aires", "Buenos Aires", "บัวโนสไอเรส", AR, "America/Argentina/Buenos_Aires"),
        c("montevideo", "Montevideo", "มอนเตวิเดโอ", UY, "America/Montevideo"),
        c("asuncion", "Asunción", "อาซุนซิออน", PY, "America/Asuncion", "Asuncion"),
        c("sao_paulo", "São Paulo", "เซาเปาลู", BR, "America/Sao_Paulo", "Sao Paulo"),
        c("rio_de_janeiro", "Rio de Janeiro", "รีโอเดจาเนโร", BR, "America/Sao_Paulo", "Rio"),
        c("brasilia", "Brasília", "บราซีเลีย", BR, "America/Sao_Paulo", "Brasilia"),
        c("manaus", "Manaus", "มาเนาส์", BR, "America/Manaus"),
        c("nuuk", "Nuuk", "นุก", GL, "America/Nuuk", "Godthåb"),
        c("praia", "Praia", "ไปรอา", CV, "Atlantic/Cape_Verde", "Cape Verde"),
        c("ponta_delgada", "Ponta Delgada", "ปอนตาเดลกาดา", PT, "Atlantic/Azores", "Azores", "อะโซร์ส"),
        c("las_palmas", "Las Palmas", "ลัสปัลมัส", ES, "Atlantic/Canary", "Canary Islands", "หมู่เกาะคานารี"),
    )

    private val oceania = listOf(
        c("sydney", "Sydney", "ซิดนีย์", AU, "Australia/Sydney"),
        c("canberra", "Canberra", "แคนเบอร์รา", AU, "Australia/Sydney"),
        c("melbourne", "Melbourne", "เมลเบิร์น", AU, "Australia/Melbourne"),
        c("brisbane", "Brisbane", "บริสเบน", AU, "Australia/Brisbane"),
        c("gold_coast", "Gold Coast", "โกลด์โคสต์", AU, "Australia/Brisbane"),
        c("perth", "Perth", "เพิร์ท", AU, "Australia/Perth"),
        c("adelaide", "Adelaide", "แอดิเลด", AU, "Australia/Adelaide"),
        c("darwin", "Darwin", "ดาร์วิน", AU, "Australia/Darwin"),
        c("hobart", "Hobart", "โฮบาร์ต", AU, "Australia/Hobart"),
        c("auckland", "Auckland", "โอ๊คแลนด์", NZ, "Pacific/Auckland"),
        c("wellington", "Wellington", "เวลลิงตัน", NZ, "Pacific/Auckland"),
        c("christchurch", "Christchurch", "ไครสต์เชิร์ช", NZ, "Pacific/Auckland"),
        c("suva", "Suva", "ซูวา", FJ, "Pacific/Fiji", "Fiji"),
        c("port_moresby", "Port Moresby", "พอร์ตมอร์สบี", PG, "Pacific/Port_Moresby"),
        c("noumea", "Nouméa", "นูเมอา", NC, "Pacific/Noumea", "Noumea"),
        c("apia", "Apia", "อาปีอา", WS, "Pacific/Apia"),
        c("papeete", "Papeete", "ปาเปเอเต", PF, "Pacific/Tahiti", "Tahiti", "ตาฮีตี"),
        c("hagatna", "Hagåtña", "ฮากัตญา", GU, "Pacific/Guam", "Guam", "Hagatna"),
        c("kiritimati", "Kiritimati", "คิริทิมาตี", KI, "Pacific/Kiritimati", "Christmas Island"),
        c("pago_pago", "Pago Pago", "ปาโกปาโก", AS, "Pacific/Pago_Pago"),
    )
}
