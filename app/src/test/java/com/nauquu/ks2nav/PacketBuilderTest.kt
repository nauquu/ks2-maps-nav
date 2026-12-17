package com.nauquu.ks2nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketBuilderTest {

    private fun hexes(writes: List<ByteArray>) = writes.map { PacketBuilder.hex(it) }

    /** Goi V1 da chay tren dong ho that 2026-12-17 (PROTOCOL.md muc 3). */
    @Test
    fun v1MatchesRealWatchPacket() {
        val got = hexes(PacketBuilder.dynamicWrites(2, "MAPS", "RE OK"))
        assertEquals(
            listOf(
                "33DAADDAAD013100600002000101000141110000",
                "3300000400000005000204024D617073041A4D61",
                "3370734D4150535245204F4B4141",
            ), got
        )
    }

    /** Goi E da hien tren dong ho that: contact tieng Viet, text trong, seq 10. */
    @Test
    fun eMatchesRealWatchPacket() {
        val got = hexes(PacketBuilder.dynamicWrites(10, "Rẽ trái 200m", ""))
        assertEquals(
            listOf(
                "33DAADDAAD01370060000A000101000141110000",
                "3300000F00000000000204024D617073041A4D61",
                "33707352E1BABD207472C3A169203230306D3BF0",
            ), got
        )
    }

    @Test
    fun noticeStateMatchesRealWatchPacket() {
        val got = hexes(PacketBuilder.noticeStateAllOnWrites(1))
        assertEquals(
            listOf(
                "33DAADDAAD011C003C00010020010001AA010000",
                "3300000000000000000008A6",
            ), got
        )
    }

    @Test
    fun longTextIsTruncatedToSafePayload() {
        val writes = PacketBuilder.dynamicWrites(
            7, "Rẽ trái 200m",
            "Rẽ trái vào Nguyễn Trãi sau 200 m rồi đi thẳng qua cầu vượt"
        )
        val frameLen = writes.sumOf { it.size - 1 }
        // khung = payload + 13 (header 11 + CRC 2); payload <= 73
        assertTrue("frameLen=$frameLen", frameLen <= PacketBuilder.MAX_PAYLOAD + 13)
        assertTrue(writes.all { it.size <= 20 && it[0] == 0x33.toByte() })
    }

    @Test
    fun truncateUtf8DoesNotSplitChar() {
        val b = PacketBuilder.truncateUtf8("Rẽ", 2) // R + 1 byte cua e
        assertEquals("R", String(b, Charsets.UTF_8))
    }
}
