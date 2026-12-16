package com.tourisain.onenotes.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class FavoriteIdsCodecTest {
    @Test
    fun emptyRawDecodesToEmptySet() {
        assertEquals(emptySet<String>(), FavoriteIdsCodec.decode(""))
        assertEquals(emptySet<String>(), FavoriteIdsCodec.decode(" , ,"))
    }

    @Test
    fun roundTripKeepsIds() {
        val ids = setOf("uuid-a", "uuid-b", "uuid-c")
        assertEquals(ids, FavoriteIdsCodec.decode(FavoriteIdsCodec.encode(ids)))
    }

    @Test
    fun decodeDropsBlankSegmentsAndTrims() {
        assertEquals(setOf("uuid-a", "uuid-b"), FavoriteIdsCodec.decode("uuid-a, , uuid-b ,"))
    }

    @Test
    fun encodeIsOrderIndependent() {
        assertEquals(
            FavoriteIdsCodec.encode(setOf("a", "b")),
            FavoriteIdsCodec.encode(setOf("b", "a")),
        )
    }
}
