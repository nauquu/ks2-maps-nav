package com.nauquu.ks2nav

/**
 * Dong goi protocol IDO V3 cho Kieslect Ks2 (xem ../../PROTOCOL.md).
 * Khung: DA AD DA AD | 01 | len u16 LE (=payload+11) | cmd u16 LE | seq u16 LE
 *        | payload | CRC16-CCITT-FALSE tren DA..payload, luu LE.
 * Moi BLE write = 0x33 + toi da 19 byte khung (tx_mtu mac dinh 20).
 */
object PacketBuilder {
    const val CMD_DYNAMIC = 0x60
    const val CMD_NOTICE_STATE = 0x3C
    const val NOTIFY_TYPE_MAPS = 4417

    /** Tong payload an toan: len field <= 0x54 da hien tren dong ho that,
     *  0x5C/0x5F khong hien -> payload <= 0x54-11 = 73 byte. */
    const val MAX_PAYLOAD = 73

    fun crc16(data: ByteArray): Int {
        var crc = 0xFFFF
        for (b in data) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if (crc and 0x8000 != 0) ((crc shl 1) xor 0x1021) and 0xFFFF
                      else (crc shl 1) and 0xFFFF
            }
        }
        return crc
    }

    fun frame(cmd: Int, seq: Int, payload: ByteArray): ByteArray {
        val body = ByteArray(4 + 1 + 2 + 2 + 2 + payload.size)
        byteArrayOf(0xDA.toByte(), 0xAD.toByte(), 0xDA.toByte(), 0xAD.toByte(), 0x01)
            .copyInto(body, 0)
        putU16(body, 5, payload.size + 11)
        putU16(body, 7, cmd)
        putU16(body, 9, seq)
        payload.copyInto(body, 11)
        val crc = crc16(body)
        return body + byteArrayOf((crc and 0xFF).toByte(), ((crc shr 8) and 0xFF).toByte())
    }

    /** Cat khung thanh cac BLE write, moi write mo dau 0x33. */
    fun writes(cmd: Int, seq: Int, payload: ByteArray): List<ByteArray> {
        val pkt = frame(cmd, seq, payload)
        val out = mutableListOf<ByteArray>()
        var i = 0
        while (i < pkt.size) {
            val n = minOf(19, pkt.size - i)
            out.add(byteArrayOf(0x33) + pkt.copyOfRange(i, i + n))
            i += n
        }
        return out
    }

    /**
     * Thong bao dynamic cmd 0x60. contact hien ngay o man hinh dau,
     * text phai cham moi thay. Tu cat ngan de tong payload <= MAX_PAYLOAD:
     * giu contact (toi da 30 byte), text lay phan con lai.
     */
    fun dynamicWrites(
        seq: Int,
        contact: String,
        text: String,
        items: List<Pair<Int, String>> = listOf(2 to "Maps", 26 to "Maps"),
        notifyType: Int = NOTIFY_TYPE_MAPS,
    ): List<ByteArray> {
        val itemsBytes = items.sumOf { 2 + it.second.toByteArray(Charsets.UTF_8).size }
        val fixed = 17 + itemsBytes
        var c = truncateUtf8(foldHorn(contact), MAX_PAYLOAD - fixed)
        var t = truncateUtf8(text, MAX_PAYLOAD - fixed - c.size)
        val payload = ByteArray(fixed + c.size + t.size)
        payload[0] = 1          // version
        payload[1] = 1          // os_platform = Android
        payload[2] = 0
        payload[3] = 1          // evt_type
        putU16(payload, 4, notifyType)
        // msg_ID u32 @6 = 0
        putU16(payload, 10, c.size)
        putU16(payload, 12, 0)  // phone_len
        putU16(payload, 14, t.size)
        payload[16] = items.size.toByte()
        var pos = 17
        for ((lang, name) in items) {
            val n = name.toByteArray(Charsets.UTF_8)
            payload[pos++] = n.size.toByte()
            payload[pos++] = lang.toByte()
            n.copyInto(payload, pos); pos += n.size
        }
        c.copyInto(payload, pos); pos += c.size
        t.copyInto(payload, pos)
        return writes(CMD_DYNAMIC, seq, payload)
    }

    /** Notice-state version 0x20 bat tat ca (da chay tren dong ho that). */
    fun noticeStateAllOnWrites(seq: Int): List<ByteArray> {
        val payload = byteArrayOf(
            0x20, 0x01, 0x00, 0x01, 0xAA.toByte(), 0x01, 0x00,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0
        )
        return writes(CMD_NOTICE_STATE, seq, payload)
    }


    /** Font Ks2 thieu glyph o/u co moc (o, u): "Den noi" hien "Den n i".
     *  Bo moc, giu dau thanh: o->o, u->u (ca hoa/thuong). */
    fun foldHorn(s: String): String {
        val map = mapOf(
            'ơ' to 'o', 'ớ' to 'ó', 'ờ' to 'ò', 'ở' to 'ỏ', 'ỡ' to 'õ', 'ợ' to 'ọ',
            'Ơ' to 'O', 'Ớ' to 'Ó', 'Ờ' to 'Ò', 'Ở' to 'Ỏ', 'Ỡ' to 'Õ', 'Ợ' to 'Ọ',
            'ư' to 'u', 'ứ' to 'ú', 'ừ' to 'ù', 'ử' to 'ủ', 'ữ' to 'ũ', 'ự' to 'ụ',
            'Ư' to 'U', 'Ứ' to 'Ú', 'Ừ' to 'Ù', 'Ử' to 'Ủ', 'Ữ' to 'Ũ', 'Ự' to 'Ụ',
        )
        return s.map { map[it] ?: it }.joinToString("")
    }

    /** Cat chuoi theo byte UTF-8, khong cat giua ky tu. */
    fun truncateUtf8(s: String, maxBytes: Int): ByteArray {
        if (maxBytes <= 0) return ByteArray(0)
        val full = s.toByteArray(Charsets.UTF_8)
        if (full.size <= maxBytes) return full
        var end = maxBytes
        while (end > 0 && (full[end].toInt() and 0xC0) == 0x80) end--
        return full.copyOf(end)
    }

    private fun putU16(a: ByteArray, off: Int, v: Int) {
        a[off] = (v and 0xFF).toByte()
        a[off + 1] = ((v shr 8) and 0xFF).toByte()
    }

    fun hex(b: ByteArray): String = b.joinToString("") { "%02X".format(it) }
}
