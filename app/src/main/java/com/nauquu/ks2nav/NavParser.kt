package com.nauquu.ks2nav

/** Trich chi dan ngan tu thong bao Google Maps (tieng Viet + English). */
object NavParser {
    data class Cue(
        val contact: String,      // hien ngay: "Re trai 200m"
        val text: String,         // chi tiet khi cham
        val direction: String,    // khoa chong spam
        val street: String,
        val distanceM: Int?,      // met, null neu khong doc duoc
    )

    private val DIST = Regex("""(\d+(?:[.,]\d+)?)\s*(km|m|mi|ft)\b""", RegexOption.IGNORE_CASE)

    // (tu khoa -> nhan ngan) uu tien cum dai truoc
    private val DIRECTIONS = listOf(
        "quay đầu" to "Quay đầu", "u-turn" to "Quay đầu", "make a u-turn" to "Quay đầu",
        "rẽ trái" to "Rẽ trái", "turn left" to "Rẽ trái", "slight left" to "Chếch trái",
        "chếch trái" to "Chếch trái", "keep left" to "Giữ trái",
        "rẽ phải" to "Rẽ phải", "turn right" to "Rẽ phải", "slight right" to "Chếch phải",
        "chếch phải" to "Chếch phải", "keep right" to "Giữ phải",
        "vòng xuyến" to "Vòng xuyến", "roundabout" to "Vòng xuyến",
        "đi thẳng" to "Đi thẳng", "continue straight" to "Đi thẳng", "head " to "Đi thẳng",
        "lối ra" to "Lối ra", "take the exit" to "Lối ra", "exit" to "Lối ra",
        "đến nơi" to "Đến nơi", "arrive" to "Đến nơi", "destination" to "Đến nơi",
        "nhập làn" to "Nhập làn", "merge" to "Nhập làn",
    )

    private val ARROWS = mapOf(
        "Rẽ trái" to "<-", "Chếch trái" to "</", "Giữ trái" to "</",
        "Rẽ phải" to "->", "Chếch phải" to "/>", "Giữ phải" to "/>",
        "Quay đầu" to "U", "Đi thẳng" to "^", "Vòng xuyến" to "O",
        "Lối ra" to "/>", "Nhập làn" to "/>", "Đến nơi" to "*",
    )

    private val NOT_NAV = listOf(
        "đang điều hướng", "navigating", "tìm kiếm", "search",
        "đánh giá", "rate", "đóng góp", "contribute", "khám phá", "explore",
    )

    /**
     * Tra null neu khong phai thong bao dan duong.
     * title/text/subText/bigText lay tu extras cua notification.
     */
    fun parse(title: String?, text: String?, subText: String?, bigText: String?): Cue? {
        val parts = listOfNotNull(title, text, subText, bigText)
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (parts.isEmpty()) return null
        val joined = parts.joinToString(" · ")
        val lower = joined.lowercase()

        val dir = DIRECTIONS.firstOrNull { lower.contains(it.first) }?.second
        val distMatch = DIST.find(joined)
        val distanceM = distMatch?.let {
            val v = it.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@let null
            when (it.groupValues[2].lowercase()) {
                "km" -> (v * 1000).toInt()
                "mi" -> (v * 1609).toInt()
                "ft" -> (v * 0.3048).toInt()
                else -> v.toInt()
            }
        }
        // Khong co huong lan khoang cach -> khong phai dan duong
        if (dir == null && distanceM == null) return null
        // Thong bao trang thai chung chung, khong co chi dan cu the
        if (dir == null && NOT_NAV.any { lower.startsWith(it) }) return null

        val street = extractStreet(joined)
        val distLabel = distanceM?.let {
            if (it >= 1000) "${trimNum(it / 1000.0)}km" else "${it}m"
        }
        // Man hinh bat chi hien contact -> dua ca ten duong vao contact
        val head = listOfNotNull(dir?.let { ARROWS[it] ?: it }, distLabel).joinToString(" ")
        val contact = when {
            head.isEmpty() -> parts.first()
            street.isEmpty() -> head
            else -> "$head · $street"
        }
        val eta = extractEta(subText)
        val detail = if (eta.isEmpty()) joined else "$joined · $eta"
        return Cue(contact, detail, dir ?: "", street, distanceM)
    }

    private fun extractStreet(s: String): String {
        // "... vao Nguyen Trai", "... onto Nguyen Trai", "huong ve ..."
        val m = Regex(
            """(?:vào|vao|onto|toward|towards|hướng về|huong ve)\s+([^·,;]+)""",
            RegexOption.IGNORE_CASE
        ).find(s)
        return m?.groupValues?.get(1)?.trim()?.take(40) ?: ""
    }

    private fun extractEta(subText: String?): String {
        if (subText.isNullOrBlank()) return ""
        val bits = mutableListOf<String>()
        Regex("""(\d+)\s*(?:phút|min)""", RegexOption.IGNORE_CASE).find(subText)
            ?.let { bits.add("còn ${it.groupValues[1]} phút") }
        Regex("""(\d+(?:[.,]\d+)?)\s*km""", RegexOption.IGNORE_CASE).find(subText)
            ?.let { bits.add("${it.groupValues[1]} km") }
        Regex("""\b(\d{1,2}:\d{2})\b""").find(subText)
            ?.let { bits.add("đến ${it.groupValues[1]}") }
        return bits.joinToString(" · ")
    }

    private fun trimNum(v: Double): String =
        if (v == v.toInt().toDouble()) v.toInt().toString()
        else String.format("%.1f", v).trimEnd('0').trimEnd('.')
}
