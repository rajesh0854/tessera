package tessera.guard

/** What can be known about a call from a number that isn't in the contacts. None of it proves a scam. */
enum class Sign { HIDDEN, FAILED, ABROAD, UNKNOWN }

data class CallRules(val on: Set<Sign> = setOf(Sign.HIDDEN, Sign.FAILED, Sign.ABROAD), val warn: Boolean = true, val silence: Boolean = false)

/** [region] is the country the number belongs to, as two letters, when that can be told. */
data class Caller(val sign: Sign, val region: String? = null, val end: String = "")

object Calls {
    /**
     * @param number as the network gave it, or null when it was withheld. @param failed the network checked the number and
     * it didn't hold up. @param home the country of the phone's own number, as two letters.
     * From Android 11 on it only asks about numbers that aren't in the contacts, so every call that gets here is from someone unknown.
     */
    fun of(number: String?, failed: Boolean, home: String): Caller {
        val n = number?.filter { it.isDigit() || it == '+' }.orEmpty(); val end = n.filter { it.isDigit() }.takeLast(3)
        if (n.none { it.isDigit() }) return Caller(Sign.HIDDEN)
        val full = when { n.startsWith("+") -> n.drop(1); n.startsWith("00") && n.length > 10 -> n.drop(2); n.startsWith("011") && code(home) == "1" && n.length > 12 -> n.drop(3); else -> null }
        val where = full?.let(::region)
        val abroad = full != null && where != null && code(where) != code(home)
        return Caller(if (failed) Sign.FAILED else if (abroad) Sign.ABROAD else Sign.UNKNOWN, where.takeIf { abroad }, end)
    }
    /** Whether the person wants to hear about this one. "Anyone unknown" covers every other sign too. Where Android also asks about calls from contacts, an ordinary number says nothing. */
    fun counts(c: Caller, r: CallRules, strangersOnly: Boolean = true) = if (strangersOnly) c.sign in r.on || Sign.UNKNOWN in r.on else c.sign != Sign.UNKNOWN && (c.sign in r.on || Sign.UNKNOWN in r.on)

    fun region(full: String): String? = (minOf(4, full.length) downTo 1).firstNotNullOfOrNull { byCode[full.take(it)] }
    fun code(region: String): String? = codes[region.uppercase()]

    /** Calling codes from the ITU's list. Where countries share one, the largest stands for it. */
    private val codes: Map<String, String> = ("US1 CA1 RU7 KZ7 EG20 ZA27 GR30 NL31 BE32 FR33 ES34 HU36 IT39 VA39 RO40 CH41 AT43 GB44 GG44 IM44 JE44 DK45 SE46 NO47 SJ47 PL48 DE49 PE51 MX52 CU53 AR54 BR55 CL56 CO57 VE58 MY60 AU61 CX61 CC61 ID62 PH63 NZ64 SG65 TH66 JP81 KR82 VN84 CN86 TR90 IN91 PK92 AF93 LK94 MM95 IR98 " +
        "SS211 MA212 EH212 DZ213 TN216 LY218 GM220 SN221 MR222 ML223 GN224 CI225 BF226 NE227 TG228 BJ229 MU230 LR231 SL232 GH233 NG234 TD235 CF236 CM237 CV238 ST239 GQ240 GA241 CG242 CD243 AO244 GW245 IO246 SC248 SD249 RW250 ET251 SO252 DJ253 KE254 TZ255 UG256 BI257 MZ258 ZM260 MG261 RE262 YT262 ZW263 NA264 MW265 LS266 BW267 SZ268 KM269 SH290 ER291 AW297 FO298 GL299 " +
        "GI350 PT351 LU352 IE353 IS354 AL355 MT356 CY357 FI358 AX358 BG359 LT370 LV371 EE372 MD373 AM374 BY375 AD376 MC377 SM378 UA380 RS381 ME382 XK383 HR385 SI386 BA387 MK389 CZ420 SK421 LI423 FK500 BZ501 GT502 SV503 HN504 NI505 CR506 PA507 PM508 HT509 GP590 BL590 MF590 BO591 GY592 EC593 GF594 PY595 MQ596 SR597 UY598 CW599 BQ599 " +
        "TL670 NF672 BN673 NR674 PG675 TO676 SB677 VU678 FJ679 PW680 WF681 CK682 NU683 WS685 KI686 NC687 TV688 PF689 TK690 FM691 MH692 KP850 HK852 MO853 KH855 LA856 BD880 TW886 MV960 LB961 JO962 SY963 IQ964 KW965 SA966 YE967 OM968 PS970 AE971 IL972 BH973 QA974 BT975 MN976 NP977 TJ992 TM993 AZ994 GE995 KG996 UZ998").split(' ').associate { it.take(2) to it.drop(2) }
    private val byCode: Map<String, String> = HashMap<String, String>().also { m -> for ((r, c) in codes) m.putIfAbsent(c, r); for ((c, r) in listOf("1" to "US", "7" to "RU", "39" to "IT", "44" to "GB", "47" to "NO", "61" to "AU", "212" to "MA", "262" to "RE", "358" to "FI", "590" to "GP", "599" to "CW")) m[c] = r }
}
